package com.example.data.remote

import com.example.data.local.AdminSettings
import com.example.data.local.AdminSettingsStore
import com.example.data.local.ApiKeyEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatSessionEntity
import com.example.data.repository.AdminRepository
import com.example.data.repository.ChatRepository
import com.example.model.ApiKeyStatus
import com.example.model.AssistantMode
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Cloud Firestore implementation of [ChatRepository], scoped strictly to `users/{uid}/chats`.
 */
class FirestoreChatRepository(
    private val db: FirebaseFirestore,
    private val userId: String
) : ChatRepository {

    private val chatsRef = db
        .collection(FirebaseConfig.COLLECTION_USERS)
        .document(userId)
        .collection(FirebaseConfig.SUBCOLLECTION_CHATS)

    private val chatsPath = "${FirebaseConfig.COLLECTION_USERS}/$userId/${FirebaseConfig.SUBCOLLECTION_CHATS}"

    // Maps messageId -> sessionId so updateMessage/deleteMessage always know the exact subcollection path.
    private val messageSessionIndex = ConcurrentHashMap<String, String>()

    override fun observeSessions(): Flow<List<ChatSessionEntity>> {
        return chatsRef
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(ChatSessionDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.toEntity()
                }
            }
            .catch { cause ->
                val fsEx = (cause as? FirebaseFirestoreException) ?: (cause.cause as? FirebaseFirestoreException)
                if (cause is CancellationException && fsEx == null) throw cause
                logFirestoreError(fsEx ?: Exception(cause), OperationType.LIST, chatsPath)
                emit(emptyList())
            }
    }

    override fun observeMessages(sessionId: String): Flow<List<ChatMessageEntity>> {
        val messagesPath = "$chatsPath/$sessionId/${FirebaseConfig.SUBCOLLECTION_MESSAGES}"
        return chatsRef.document(sessionId)
            .collection(FirebaseConfig.SUBCOLLECTION_MESSAGES)
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    val entity = doc.toObject(
                        ChatMessageDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )?.toEntity()
                    if (entity != null) {
                        messageSessionIndex[entity.id] = sessionId
                    }
                    entity
                }
            }
            .catch { cause ->
                val fsEx = (cause as? FirebaseFirestoreException) ?: (cause.cause as? FirebaseFirestoreException)
                if (cause is CancellationException && fsEx == null) throw cause
                logFirestoreError(fsEx ?: Exception(cause), OperationType.LIST, messagesPath)
                emit(emptyList())
            }
    }

    override suspend fun getMessages(sessionId: String): List<ChatMessageEntity> {
        val messagesPath = "$chatsPath/$sessionId/${FirebaseConfig.SUBCOLLECTION_MESSAGES}"
        return try {
            val snapshot = chatsRef.document(sessionId)
                .collection(FirebaseConfig.SUBCOLLECTION_MESSAGES)
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .get()
                .await()
            snapshot.documents.mapNotNull { doc ->
                val entity = doc.toObject(
                    ChatMessageDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )?.toEntity()
                if (entity != null) {
                    messageSessionIndex[entity.id] = sessionId
                }
                entity
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logFirestoreError(e, OperationType.LIST, messagesPath)
            emptyList()
        }
    }

    override suspend fun createSession(
        mode: AssistantMode,
        initialTitle: String
    ): ChatSessionEntity {
        val docRef = chatsRef.document()
        val safeTitle = initialTitle.trim().take(160).ifEmpty { "New Chat" }
        val payload = mapOf(
            "title" to safeTitle,
            "modeId" to mode.id,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        try {
            docRef.set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logFirestoreError(e, OperationType.CREATE, "$chatsPath/${docRef.id}")
        }
        val now = System.currentTimeMillis()
        return ChatSessionEntity(
            id = docRef.id,
            title = safeTitle,
            modeId = mode.id,
            createdAt = now,
            updatedAt = now
        )
    }

    override suspend fun renameSession(sessionId: String, newTitle: String) {
        val trimmed = newTitle.trim().take(160)
        if (trimmed.isEmpty()) return
        try {
            chatsRef.document(sessionId).update(
                mapOf(
                    "title" to trimmed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logFirestoreError(e, OperationType.UPDATE, "$chatsPath/$sessionId")
        }
    }

    override suspend fun updateSessionMode(sessionId: String, mode: AssistantMode) {
        try {
            chatsRef.document(sessionId).update(
                mapOf(
                    "modeId" to mode.id,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logFirestoreError(e, OperationType.UPDATE, "$chatsPath/$sessionId")
        }
    }

    override suspend fun deleteSession(sessionId: String) {
        clearSessionMessages(sessionId)
        try {
            chatsRef.document(sessionId).delete().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logFirestoreError(e, OperationType.DELETE, "$chatsPath/$sessionId")
        }
    }

    override suspend fun addMessage(message: ChatMessageEntity) {
        messageSessionIndex[message.id] = message.sessionId
        val msgPath = "$chatsPath/${message.sessionId}/${FirebaseConfig.SUBCOLLECTION_MESSAGES}/${message.id}"
        val rawPayload = mutableMapOf<String, Any?>(
            "sessionId" to message.sessionId,
            "role" to message.role,
            "content" to message.content.take(32000),
            "hasError" to message.isError,
            "imagePath" to message.imagePath?.take(500),
            "imageMimeType" to message.imageMimeType?.take(100),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val payload = rawPayload.filterValues { it != null }
        try {
            chatsRef.document(message.sessionId)
                .collection(FirebaseConfig.SUBCOLLECTION_MESSAGES)
                .document(message.id)
                .set(payload)
                .await()
            chatsRef.document(message.sessionId)
                .update("updatedAt", FieldValue.serverTimestamp())
                .await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logFirestoreError(e, OperationType.CREATE, msgPath)
        }
    }

    override suspend fun updateMessage(messageId: String, content: String, isError: Boolean) {
        val sessionId = messageSessionIndex[messageId] ?: return
        val msgPath = "$chatsPath/$sessionId/${FirebaseConfig.SUBCOLLECTION_MESSAGES}/$messageId"
        try {
            chatsRef.document(sessionId)
                .collection(FirebaseConfig.SUBCOLLECTION_MESSAGES)
                .document(messageId)
                .update(
                    mapOf(
                        "content" to content.take(32000),
                        "hasError" to isError,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            chatsRef.document(sessionId)
                .update("updatedAt", FieldValue.serverTimestamp())
                .await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logFirestoreError(e, OperationType.UPDATE, msgPath)
        }
    }

    override suspend fun updateMessageWithImage(
        messageId: String,
        content: String,
        imagePath: String?,
        imageMimeType: String?,
        isError: Boolean
    ) {
        val sessionId = messageSessionIndex[messageId] ?: return
        val msgPath = "$chatsPath/$sessionId/${FirebaseConfig.SUBCOLLECTION_MESSAGES}/$messageId"
        val updates = mutableMapOf<String, Any?>(
            "content" to content.take(32000),
            "hasError" to isError,
            "imagePath" to imagePath?.take(500),
            "imageMimeType" to imageMimeType?.take(100),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null }
        try {
            chatsRef.document(sessionId)
                .collection(FirebaseConfig.SUBCOLLECTION_MESSAGES)
                .document(messageId)
                .update(updates)
                .await()
            chatsRef.document(sessionId)
                .update("updatedAt", FieldValue.serverTimestamp())
                .await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logFirestoreError(e, OperationType.UPDATE, msgPath)
        }
    }

    override suspend fun deleteMessage(messageId: String) {
        val sessionId = messageSessionIndex.remove(messageId) ?: return
        val msgPath = "$chatsPath/$sessionId/${FirebaseConfig.SUBCOLLECTION_MESSAGES}/$messageId"
        try {
            chatsRef.document(sessionId)
                .collection(FirebaseConfig.SUBCOLLECTION_MESSAGES)
                .document(messageId)
                .delete()
                .await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logFirestoreError(e, OperationType.DELETE, msgPath)
        }
    }

    override suspend fun clearSessionMessages(sessionId: String) {
        val messagesPath = "$chatsPath/$sessionId/${FirebaseConfig.SUBCOLLECTION_MESSAGES}"
        try {
            val snapshot = chatsRef.document(sessionId)
                .collection(FirebaseConfig.SUBCOLLECTION_MESSAGES)
                .get()
                .await()
            val docs = snapshot.documents
            if (docs.isEmpty()) return
            // Batch delete in chunks of 450 to stay safely below Firestore's 500-op batch limit.
            docs.chunked(450).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { doc ->
                    messageSessionIndex.remove(doc.id)
                    batch.delete(doc.reference)
                }
                batch.commit().await()
            }
            chatsRef.document(sessionId)
                .update("updatedAt", FieldValue.serverTimestamp())
                .await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logFirestoreError(e, OperationType.DELETE, messagesPath)
        }
    }
}

/**
 * Real-time Cloud Firestore Admin Repository connected to `app_config/ai_settings`.
 *
 * - All signed-in users listen to `app_config/ai_settings` in real time to fetch active Gemini
 *   API keys for round-robin rotation/failover (raw keys are never displayed on user screens).
 * - Admin mutations write directly to `app_config/ai_settings` in Firestore.
 * - Per-session round-robin pointer and transient runtime status overlays stay local so
 *   regular users never write to the protected admin config document.
 */
class FirestoreAdminRepository(
    private val db: FirebaseFirestore,
    private val userId: String,
    private val settingsStore: AdminSettingsStore
) : AdminRepository {

    private val configRef = db
        .collection(FirebaseConfig.COLLECTION_APP_CONFIG)
        .document(FirebaseConfig.DOC_AI_SETTINGS)

    private val configPath = "${FirebaseConfig.COLLECTION_APP_CONFIG}/${FirebaseConfig.DOC_AI_SETTINGS}"

    // Local runtime status overlay (usage counts / 429 status during active session)
    private val localTelemetryOverlay = MutableStateFlow<Map<String, RuntimeKeyTelemetry>>(emptyMap())

    // Latest cloud snapshot cache for synchronous getters & admin edits
    @Volatile
    private var cachedSettings: AdminSettings = AdminSettings()

    @Volatile
    private var cachedKeys: List<ApiKeyEntity> = emptyList()

    @Volatile
    private var existingCreatedAt: Timestamp? = null

    @Volatile
    private var verifiedPasscode: String? = null

    @Volatile
    private var isAdminEnrolled: Boolean = false

    private val _lastCloudSyncError = MutableStateFlow<String?>(null)
    val lastCloudSyncError: StateFlow<String?> = _lastCloudSyncError.asStateFlow()

    /**
     * Registers the signed-in user's UID in `admins/{uid}` using the verified admin passcode
     * so `app_config/ai_settings` writes succeed immediately without permission errors.
     */
    suspend fun authorizeAdminWithPasscode(passcode: String) {
        verifiedPasscode = passcode
        ensureAdminEnrolled(passcode)
    }

    private suspend fun ensureAdminEnrolled(passcode: String) {
        if (isAdminEnrolled) return
        val adminRef = db.collection(FirebaseConfig.COLLECTION_ADMINS).document(userId)
        val adminPath = "${FirebaseConfig.COLLECTION_ADMINS}/$userId"
        try {
            val snap = adminRef.get().await()
            if (snap.exists()) {
                isAdminEnrolled = true
                return
            }
            adminRef.set(
                mapOf(
                    "role" to "admin",
                    "passcode" to passcode,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            isAdminEnrolled = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logFirestoreError(e, OperationType.CREATE, adminPath)
        }
    }

    data class RuntimeKeyTelemetry(
        val status: String,
        val usageDelta: Int = 0,
        val errorDelta: Int = 0,
        val lastError: String? = null,
        val lastUsedAt: Long = 0L
    )

    private val cloudConfigFlow: Flow<Pair<AdminSettings, List<ApiKeyEntity>>> = configRef
        .snapshots()
        .map { snapshot ->
            if (snapshot.exists()) {
                existingCreatedAt = snapshot.getTimestamp(
                    "createdAt",
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                val parsed = RemoteApiKeyMapper.parseSettings(snapshot.data)
                cachedSettings = parsed.first
                cachedKeys = parsed.second
                parsed
            } else {
                existingCreatedAt = null
                val defaults = AdminSettings() to emptyList<ApiKeyEntity>()
                cachedSettings = defaults.first
                cachedKeys = defaults.second
                defaults
            }
        }
        .catch { cause ->
            val fsEx = (cause as? FirebaseFirestoreException) ?: (cause.cause as? FirebaseFirestoreException)
            if (cause is CancellationException && fsEx == null) throw cause
            logFirestoreError(fsEx ?: Exception(cause), OperationType.GET, configPath)
            emit(cachedSettings to cachedKeys)
        }

    override fun observeApiKeys(): Flow<List<ApiKeyEntity>> {
        return combine(cloudConfigFlow, localTelemetryOverlay) { (_, keys), overlay ->
            mergeWithTelemetry(keys, overlay)
        }
    }

    override fun observeSettings(): Flow<AdminSettings> {
        return combine(cloudConfigFlow, settingsStore.settingsFlow) { (cloudSettings, _), localPrefs ->
            cloudSettings.copy(roundRobinIndex = localPrefs.roundRobinIndex)
        }
    }

    override suspend fun getAllKeys(): List<ApiKeyEntity> {
        refreshCloudSnapshotIfNeeded()
        return mergeWithTelemetry(cachedKeys, localTelemetryOverlay.value)
    }

    override suspend fun getActiveKeys(): List<ApiKeyEntity> {
        return getAllKeys().filter { it.isActive }
    }

    override suspend fun getSettings(): AdminSettings {
        refreshCloudSnapshotIfNeeded()
        val localPrefs = settingsStore.getCurrentSettings()
        return cachedSettings.copy(roundRobinIndex = localPrefs.roundRobinIndex)
    }

    override suspend fun addApiKey(rawKey: String): Boolean {
        val cleaned = rawKey.trim()
        if (cleaned.isEmpty()) return false
        refreshCloudSnapshotIfNeeded()
        if (cachedKeys.any { it.keyValue == cleaned }) return false
        if (cachedKeys.size >= 50) {
            _lastCloudSyncError.value = "Maximum of 50 API keys reached."
            return false
        }
        val updatedKeys = cachedKeys + ApiKeyEntity(
            id = UUID.randomUUID().toString(),
            keyValue = cleaned
        )
        return writeCloudConfig(cachedSettings, updatedKeys)
    }

    override suspend fun addApiKeysBulk(rawMultilineInput: String): Int {
        refreshCloudSnapshotIfNeeded()
        val existingValues = cachedKeys.map { it.keyValue }.toHashSet()
        val incomingKeys = rawMultilineInput
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && it !in existingValues }
            .distinct()
            .take((50 - cachedKeys.size).coerceAtLeast(0))
            .map { ApiKeyEntity(id = UUID.randomUUID().toString(), keyValue = it) }
            .toList()

        if (incomingKeys.isEmpty()) return 0
        val updatedKeys = cachedKeys + incomingKeys
        return if (writeCloudConfig(cachedSettings, updatedKeys)) incomingKeys.size else 0
    }

    override suspend fun setKeyActive(id: String, active: Boolean) {
        refreshCloudSnapshotIfNeeded()
        val updatedKeys = cachedKeys.map { if (it.id == id) it.copy(isActive = active) else it }
        writeCloudConfig(cachedSettings, updatedKeys)
    }

    override suspend fun deleteApiKey(id: String) {
        refreshCloudSnapshotIfNeeded()
        val updatedKeys = cachedKeys.filterNot { it.id == id }
        writeCloudConfig(cachedSettings, updatedKeys)
    }

    override suspend fun recordKeySuccess(id: String) {
        val currentMap = localTelemetryOverlay.value.toMutableMap()
        val prev = currentMap[id]
        currentMap[id] = RuntimeKeyTelemetry(
            status = ApiKeyStatus.WORKING.code,
            usageDelta = (prev?.usageDelta ?: 0) + 1,
            errorDelta = prev?.errorDelta ?: 0,
            lastError = null,
            lastUsedAt = System.currentTimeMillis()
        )
        localTelemetryOverlay.value = currentMap
    }

    override suspend fun recordKeyFailure(id: String, status: ApiKeyStatus, errorMessage: String?) {
        val currentMap = localTelemetryOverlay.value.toMutableMap()
        val prev = currentMap[id]
        currentMap[id] = RuntimeKeyTelemetry(
            status = status.code,
            usageDelta = prev?.usageDelta ?: 0,
            errorDelta = (prev?.errorDelta ?: 0) + 1,
            lastError = errorMessage?.take(160),
            lastUsedAt = System.currentTimeMillis()
        )
        localTelemetryOverlay.value = currentMap
    }

    override suspend fun updateKeyTestStatus(id: String, status: ApiKeyStatus, errorMessage: String?) {
        val currentMap = localTelemetryOverlay.value.toMutableMap()
        val prev = currentMap[id]
        currentMap[id] = RuntimeKeyTelemetry(
            status = status.code,
            usageDelta = prev?.usageDelta ?: 0,
            errorDelta = prev?.errorDelta ?: 0,
            lastError = errorMessage?.take(160),
            lastUsedAt = System.currentTimeMillis()
        )
        localTelemetryOverlay.value = currentMap

        val updatedKeys = cachedKeys.map {
            if (it.id == id) it.copy(status = status.code, lastError = errorMessage?.take(160)) else it
        }
        writeCloudConfig(cachedSettings, updatedKeys, silentPermissionFailure = true)
    }

    override suspend fun updateSelectedModel(modelId: String) {
        refreshCloudSnapshotIfNeeded()
        val nextSettings = cachedSettings.copy(selectedModel = modelId)
        writeCloudConfig(nextSettings, cachedKeys)
    }

    override suspend fun updateCustomSystemPrompt(prompt: String) {
        refreshCloudSnapshotIfNeeded()
        val nextSettings = cachedSettings.copy(customSystemPrompt = prompt.take(4000))
        writeCloudConfig(nextSettings, cachedKeys)
    }

    override suspend fun advanceRoundRobinIndex(nextIndex: Int) {
        settingsStore.updateRoundRobinIndex(nextIndex)
    }

    fun clearSyncError() {
        _lastCloudSyncError.value = null
    }

    private suspend fun refreshCloudSnapshotIfNeeded() {
        try {
            val snap = configRef.get().await()
            if (snap.exists()) {
                existingCreatedAt = snap.getTimestamp(
                    "createdAt",
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                val parsed = RemoteApiKeyMapper.parseSettings(snap.data)
                cachedSettings = parsed.first
                cachedKeys = parsed.second
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logFirestoreError(e, OperationType.GET, configPath)
        }
    }

    private suspend fun writeCloudConfig(
        settings: AdminSettings,
        keys: List<ApiKeyEntity>,
        silentPermissionFailure: Boolean = false
    ): Boolean {
        verifiedPasscode?.let { ensureAdminEnrolled(it) }

        val serializedKeys = keys.take(50).map { RemoteApiKeyMapper.toMap(it) }
        val existingCreated = existingCreatedAt
        return try {
            if (existingCreated == null) {
                val createPayload = mapOf(
                    "selectedModel" to settings.selectedModel.take(100),
                    "customSystemPrompt" to settings.customSystemPrompt.take(4000),
                    "apiKeys" to serializedKeys,
                    "updatedBy" to userId,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                configRef.set(createPayload).await()
            } else {
                val updatePayload = mapOf(
                    "selectedModel" to settings.selectedModel.take(100),
                    "customSystemPrompt" to settings.customSystemPrompt.take(4000),
                    "apiKeys" to serializedKeys,
                    "updatedBy" to userId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                configRef.update(updatePayload).await()
            }
            cachedSettings = settings
            cachedKeys = keys
            _lastCloudSyncError.value = null
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logFirestoreError(
                e,
                if (existingCreated == null) OperationType.CREATE else OperationType.UPDATE,
                configPath
            )
            if (!silentPermissionFailure) {
                _lastCloudSyncError.value = e.message ?: "Failed to sync Admin config to Firestore."
            }
            false
        }
    }

    private fun mergeWithTelemetry(
        keys: List<ApiKeyEntity>,
        overlay: Map<String, RuntimeKeyTelemetry>
    ): List<ApiKeyEntity> {
        if (overlay.isEmpty()) return keys
        return keys.map { key ->
            val t = overlay[key.id] ?: return@map key
            key.copy(
                status = t.status,
                usageCount = key.usageCount + t.usageDelta,
                errorCount = key.errorCount + t.errorDelta,
                lastError = t.lastError ?: key.lastError,
                lastUsedAt = maxOf(key.lastUsedAt, t.lastUsedAt)
            )
        }
    }
}

/**
 * Cloud Firestore repository for syncing signed-in User Profiles (`users/{uid}`).
 */
class FirestoreUserProfileRepository(
    private val db: FirebaseFirestore
) {
    /**
     * Upserts the signed-in user's private profile at `users/{uid}`.
     */
    suspend fun syncUserProfile(user: AuthUserInfo) {
        if (user.isGuest) return
        val docRef = db.collection(FirebaseConfig.COLLECTION_USERS).document(user.uid)
        val path = "${FirebaseConfig.COLLECTION_USERS}/${user.uid}"
        val safeName = user.displayName.trim().take(100).ifEmpty { "MAXA User" }
        try {
            val snap = docRef.get().await()
            if (snap.exists()) {
                val updates = mutableMapOf<String, Any?>(
                    "displayName" to safeName,
                    "photoUrl" to user.photoUrl?.take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(updates).await()
            } else {
                val payload = mutableMapOf<String, Any?>(
                    "userId" to user.uid,
                    "displayName" to safeName,
                    "photoUrl" to user.photoUrl?.take(500),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logFirestoreError(e, OperationType.WRITE, path)
        }
    }
}
