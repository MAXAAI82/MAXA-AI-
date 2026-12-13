package com.example.data.remote

import androidx.annotation.Keep
import com.example.data.local.AdminSettings
import com.example.data.local.ApiKeyEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatSessionEntity
import com.example.model.ApiKeyStatus
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

/**
 * Represents the active session user in Nexus AI (either Google Cloud account or Guest Mode).
 */
data class AuthUserInfo(
    val uid: String,
    val displayName: String,
    val email: String? = null,
    val photoUrl: String? = null,
    val isGuest: Boolean = false
) {
    val initials: String
        get() = displayName
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "G" }

    companion object {
        val GUEST = AuthUserInfo(
            uid = "guest",
            displayName = "Guest User",
            email = null,
            photoUrl = null,
            isGuest = true
        )
    }
}

// ---------------------------------------------------------------------------
// Firestore DTO Models (@Keep + @IgnoreExtraProperties + zero-arg defaults)
// No `is`-prefixed Boolean properties to avoid JavaBean serialization drift.
// ---------------------------------------------------------------------------

@Keep
@IgnoreExtraProperties
data class UserProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatSessionDoc(
    @DocumentId val id: String = "",
    val title: String = "New Chat",
    val modeId: String = "general",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toEntity(): ChatSessionEntity = ChatSessionEntity(
        id = id,
        title = title.ifBlank { "New Chat" },
        modeId = modeId.ifBlank { "general" },
        createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis(),
        updatedAt = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
    )
}

@Keep
@IgnoreExtraProperties
data class ChatMessageDoc(
    @DocumentId val id: String = "",
    val sessionId: String = "",
    val role: String = "user",
    val content: String = "",
    val hasError: Boolean = false,
    val imagePath: String? = null,
    val imageMimeType: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toEntity(): ChatMessageEntity = ChatMessageEntity(
        id = id,
        sessionId = sessionId,
        role = role,
        content = content,
        timestamp = createdAt?.toDate()?.time ?: System.currentTimeMillis(),
        isError = hasError,
        imagePath = imagePath,
        imageMimeType = imageMimeType
    )
}

data class UserMemoryItem(
    val id: String = "",
    val userId: String = "",
    val category: String = "fact",
    val fact: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Keep
@IgnoreExtraProperties
data class UserMemoryDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val category: String = "fact",
    val fact: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toModel(): UserMemoryItem = UserMemoryItem(
        id = id,
        userId = userId,
        category = category.ifBlank { "fact" },
        fact = fact.trim(),
        createdAtMs = createdAt?.toDate()?.time ?: System.currentTimeMillis(),
        updatedAtMs = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
    )
}

/**
 * Helper to serialize/deserialize `app_config/ai_settings` apiKeys array cleanly
 * with safe numeric coercion (`(map["field"] as? Number)?.toInt() ?: 0`).
 */
object RemoteApiKeyMapper {

    fun toMap(entity: ApiKeyEntity): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>(
            "id" to entity.id,
            "keyValue" to entity.keyValue,
            "active" to entity.isActive,
            "status" to entity.status,
            "usageCount" to entity.usageCount,
            "errorCount" to entity.errorCount,
            "lastError" to entity.lastError,
            "lastUsedAt" to entity.lastUsedAt,
            "createdAt" to entity.createdAt
        )
        return raw.filterValues { it != null }.mapValues { it.value!! }
    }

    fun fromMap(map: Map<*, *>): ApiKeyEntity? {
        val id = (map["id"] as? String)?.trim().orEmpty()
        val keyValue = (map["keyValue"] as? String)?.trim().orEmpty()
        if (id.isEmpty() || keyValue.isEmpty()) return null

        val active = (map["active"] as? Boolean) ?: true
        val status = (map["status"] as? String)?.takeIf { it.isNotBlank() }
            ?: ApiKeyStatus.UNTESTED.code
        val usageCount = (map["usageCount"] as? Number)?.toInt() ?: 0
        val errorCount = (map["errorCount"] as? Number)?.toInt() ?: 0
        val lastError = map["lastError"] as? String
        val lastUsedAt = (map["lastUsedAt"] as? Number)?.toLong() ?: 0L
        val createdAt = (map["createdAt"] as? Number)?.toLong() ?: System.currentTimeMillis()

        return ApiKeyEntity(
            id = id,
            keyValue = keyValue,
            isActive = active,
            status = status,
            usageCount = usageCount,
            errorCount = errorCount,
            lastError = lastError,
            lastUsedAt = lastUsedAt,
            createdAt = createdAt
        )
    }

    fun parseSettings(data: Map<String, Any>?): Pair<AdminSettings, List<ApiKeyEntity>> {
        if (data == null) {
            return AdminSettings(
                customSystemPrompt = AdminSettings.DEFAULT_SYSTEM_PROMPT
            ) to emptyList()
        }
        val customSystemPrompt = (data["customSystemPrompt"] as? String)
            ?.replace("Nexus AI", "MAXA AI", ignoreCase = true)
            ?: AdminSettings.DEFAULT_SYSTEM_PROMPT
        val rawKeys = data["apiKeys"] as? List<*> ?: emptyList<Any>()
        val parsedKeys = rawKeys.mapNotNull { item ->
            (item as? Map<*, *>)?.let { fromMap(it) }
        }
        return AdminSettings(
            customSystemPrompt = customSystemPrompt
        ) to parsedKeys
    }
}
