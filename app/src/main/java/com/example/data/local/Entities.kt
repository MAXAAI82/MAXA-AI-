package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.model.ApiKeyStatus
import java.util.UUID

@Entity(tableName = "chat_sessions")
data class ChatSessionEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val modeId: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = ChatSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["sessionId"])]
)
data class ChatMessageEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val sessionId: String,
    val role: String, // "user" or "model"
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isError: Boolean = false,
    val imagePath: String? = null,
    val imageMimeType: String? = null
)

@Entity(
    tableName = "api_keys",
    indices = [Index(value = ["keyValue"], unique = true)]
)
data class ApiKeyEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val keyValue: String,
    val isActive: Boolean = true,
    val status: String = ApiKeyStatus.UNTESTED.code,
    val usageCount: Int = 0,
    val errorCount: Int = 0,
    val lastError: String? = null,
    val lastUsedAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
) {
    val parsedStatus: ApiKeyStatus
        get() = ApiKeyStatus.fromCode(status)

    fun maskedKey(): String {
        val trimmed = keyValue.trim()
        return when {
            trimmed.length <= 8 -> "•".repeat(trimmed.length)
            trimmed.length <= 14 -> "${trimmed.take(4)}...${trimmed.takeLast(3)}"
            else -> "${trimmed.take(6)}...${trimmed.takeLast(4)}"
        }
    }
}
