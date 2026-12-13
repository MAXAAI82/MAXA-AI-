package com.example.data.repository

import com.example.data.local.AdminSettings
import com.example.data.local.AdminSettingsStore
import com.example.data.local.ApiKeyDao
import com.example.data.local.ApiKeyEntity
import com.example.data.local.ChatDao
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatSessionEntity
import com.example.model.ApiKeyStatus
import com.example.model.AssistantMode
import kotlinx.coroutines.flow.Flow

/**
 * Clean repository abstraction so a remote Firebase Firestore backend
 * can be swapped in later without modifying ViewModels or UI components.
 */
interface ChatRepository {
    fun observeSessions(): Flow<List<ChatSessionEntity>>
    fun observeMessages(sessionId: String): Flow<List<ChatMessageEntity>>
    suspend fun getMessages(sessionId: String): List<ChatMessageEntity>
    suspend fun createSession(mode: AssistantMode, initialTitle: String = "New Chat"): ChatSessionEntity
    suspend fun renameSession(sessionId: String, newTitle: String)
    suspend fun updateSessionMode(sessionId: String, mode: AssistantMode)
    suspend fun deleteSession(sessionId: String)
    suspend fun addMessage(message: ChatMessageEntity)
    suspend fun updateMessage(messageId: String, content: String, isError: Boolean = false)
    suspend fun updateMessageWithImage(
        messageId: String,
        content: String,
        imagePath: String?,
        imageMimeType: String?,
        isError: Boolean = false
    )
    suspend fun deleteMessage(messageId: String)
    suspend fun clearSessionMessages(sessionId: String)
}

interface AdminRepository {
    fun observeApiKeys(): Flow<List<ApiKeyEntity>>
    fun observeSettings(): Flow<AdminSettings>
    suspend fun getAllKeys(): List<ApiKeyEntity>
    suspend fun getActiveKeys(): List<ApiKeyEntity>
    suspend fun getSettings(): AdminSettings
    suspend fun addApiKey(rawKey: String): Boolean
    suspend fun addApiKeysBulk(rawMultilineInput: String): Int
    suspend fun setKeyActive(id: String, active: Boolean)
    suspend fun deleteApiKey(id: String)
    suspend fun recordKeySuccess(id: String)
    suspend fun recordKeyFailure(id: String, status: ApiKeyStatus, errorMessage: String?)
    suspend fun updateKeyTestStatus(id: String, status: ApiKeyStatus, errorMessage: String?)
    suspend fun updateSelectedModel(modelId: String)
    suspend fun updateCustomSystemPrompt(prompt: String)
    suspend fun advanceRoundRobinIndex(nextIndex: Int)
}

class LocalChatRepository(
    private val chatDao: ChatDao
) : ChatRepository {

    override fun observeSessions(): Flow<List<ChatSessionEntity>> =
        chatDao.observeAllSessions()

    override fun observeMessages(sessionId: String): Flow<List<ChatMessageEntity>> =
        chatDao.observeMessagesForSession(sessionId)

    override suspend fun getMessages(sessionId: String): List<ChatMessageEntity> =
        chatDao.getMessagesForSession(sessionId)

    override suspend fun createSession(
        mode: AssistantMode,
        initialTitle: String
    ): ChatSessionEntity {
        val now = System.currentTimeMillis()
        val session = ChatSessionEntity(
            title = initialTitle,
            modeId = mode.id,
            createdAt = now,
            updatedAt = now
        )
        chatDao.upsertSession(session)
        return session
    }

    override suspend fun renameSession(sessionId: String, newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isNotEmpty()) {
            chatDao.renameSession(sessionId, trimmed)
        }
    }

    override suspend fun updateSessionMode(sessionId: String, mode: AssistantMode) {
        chatDao.updateSessionMode(sessionId, mode.id)
    }

    override suspend fun deleteSession(sessionId: String) {
        chatDao.deleteSession(sessionId)
    }

    override suspend fun addMessage(message: ChatMessageEntity) {
        chatDao.insertMessage(message)
        chatDao.touchSession(message.sessionId)
    }

    override suspend fun updateMessage(messageId: String, content: String, isError: Boolean) {
        chatDao.updateMessageContent(messageId, content, isError)
    }

    override suspend fun updateMessageWithImage(
        messageId: String,
        content: String,
        imagePath: String?,
        imageMimeType: String?,
        isError: Boolean
    ) {
        chatDao.updateMessageWithImage(messageId, content, imagePath, imageMimeType, isError)
    }

    override suspend fun deleteMessage(messageId: String) {
        chatDao.deleteMessageById(messageId)
    }

    override suspend fun clearSessionMessages(sessionId: String) {
        chatDao.clearMessagesForSession(sessionId)
        chatDao.touchSession(sessionId)
    }
}

class LocalAdminRepository(
    private val apiKeyDao: ApiKeyDao,
    private val settingsStore: AdminSettingsStore
) : AdminRepository {

    override fun observeApiKeys(): Flow<List<ApiKeyEntity>> = apiKeyDao.observeAllKeys()

    override fun observeSettings(): Flow<AdminSettings> = settingsStore.settingsFlow

    override suspend fun getAllKeys(): List<ApiKeyEntity> = apiKeyDao.getAllKeys()

    override suspend fun getActiveKeys(): List<ApiKeyEntity> = apiKeyDao.getActiveKeys()

    override suspend fun getSettings(): AdminSettings = settingsStore.getCurrentSettings()

    override suspend fun addApiKey(rawKey: String): Boolean {
        val cleaned = rawKey.trim()
        if (cleaned.isEmpty()) return false
        val insertedId = apiKeyDao.insertKey(ApiKeyEntity(keyValue = cleaned))
        return insertedId != -1L
    }

    override suspend fun addApiKeysBulk(rawMultilineInput: String): Int {
        val keys = rawMultilineInput
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .toList()
        var addedCount = 0
        for (k in keys) {
            if (apiKeyDao.insertKey(ApiKeyEntity(keyValue = k)) != -1L) {
                addedCount++
            }
        }
        return addedCount
    }

    override suspend fun setKeyActive(id: String, active: Boolean) {
        apiKeyDao.setKeyActive(id, active)
    }

    override suspend fun deleteApiKey(id: String) {
        apiKeyDao.deleteKey(id)
    }

    override suspend fun recordKeySuccess(id: String) {
        apiKeyDao.recordSuccess(id, ApiKeyStatus.WORKING.code)
    }

    override suspend fun recordKeyFailure(
        id: String,
        status: ApiKeyStatus,
        errorMessage: String?
    ) {
        apiKeyDao.recordError(id, status.code, errorMessage?.take(160))
    }

    override suspend fun updateKeyTestStatus(
        id: String,
        status: ApiKeyStatus,
        errorMessage: String?
    ) {
        apiKeyDao.updateTestStatus(id, status.code, errorMessage?.take(160))
    }

    override suspend fun updateSelectedModel(modelId: String) {
        settingsStore.updateModel(modelId)
    }

    override suspend fun updateCustomSystemPrompt(prompt: String) {
        settingsStore.updateSystemPrompt(prompt)
    }

    override suspend fun advanceRoundRobinIndex(nextIndex: Int) {
        settingsStore.updateRoundRobinIndex(nextIndex)
    }
}
