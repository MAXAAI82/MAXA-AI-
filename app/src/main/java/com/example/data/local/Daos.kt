package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_sessions ORDER BY updatedAt DESC")
    fun observeAllSessions(): Flow<List<ChatSessionEntity>>

    @Query("SELECT * FROM chat_sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getSessionById(sessionId: String): ChatSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: ChatSessionEntity)

    @Query("UPDATE chat_sessions SET title = :newTitle, updatedAt = :updatedAt WHERE id = :sessionId")
    suspend fun renameSession(sessionId: String, newTitle: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE chat_sessions SET modeId = :modeId, updatedAt = :updatedAt WHERE id = :sessionId")
    suspend fun updateSessionMode(sessionId: String, modeId: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE chat_sessions SET updatedAt = :updatedAt WHERE id = :sessionId")
    suspend fun touchSession(sessionId: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM chat_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: String)

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    fun observeMessagesForSession(sessionId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    suspend fun getMessagesForSession(sessionId: String): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity)

    @Query("UPDATE chat_messages SET content = :content, isError = :isError WHERE id = :messageId")
    suspend fun updateMessageContent(messageId: String, content: String, isError: Boolean = false)

    @Query(
        "UPDATE chat_messages SET content = :content, isError = :isError, " +
            "imagePath = :imagePath, imageMimeType = :imageMimeType WHERE id = :messageId"
    )
    suspend fun updateMessageWithImage(
        messageId: String,
        content: String,
        imagePath: String?,
        imageMimeType: String?,
        isError: Boolean = false
    )

    @Query("DELETE FROM chat_messages WHERE id = :messageId")
    suspend fun deleteMessageById(messageId: String)

    @Query("DELETE FROM chat_messages WHERE sessionId = :sessionId")
    suspend fun clearMessagesForSession(sessionId: String)
}

@Dao
interface ApiKeyDao {
    @Query("SELECT * FROM api_keys ORDER BY createdAt ASC")
    fun observeAllKeys(): Flow<List<ApiKeyEntity>>

    @Query("SELECT * FROM api_keys ORDER BY createdAt ASC")
    suspend fun getAllKeys(): List<ApiKeyEntity>

    @Query("SELECT * FROM api_keys WHERE isActive = 1 ORDER BY createdAt ASC")
    suspend fun getActiveKeys(): List<ApiKeyEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertKey(key: ApiKeyEntity): Long

    @Query("UPDATE api_keys SET isActive = :isActive WHERE id = :id")
    suspend fun setKeyActive(id: String, isActive: Boolean)

    @Query(
        "UPDATE api_keys SET status = :status, usageCount = usageCount + 1, " +
            "lastError = NULL, lastUsedAt = :usedAt WHERE id = :id"
    )
    suspend fun recordSuccess(id: String, status: String, usedAt: Long = System.currentTimeMillis())

    @Query(
        "UPDATE api_keys SET status = :status, errorCount = errorCount + 1, " +
            "lastError = :error, lastUsedAt = :usedAt WHERE id = :id"
    )
    suspend fun recordError(
        id: String,
        status: String,
        error: String?,
        usedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE api_keys SET status = :status, lastError = :error WHERE id = :id")
    suspend fun updateTestStatus(id: String, status: String, error: String?)

    @Query("DELETE FROM api_keys WHERE id = :id")
    suspend fun deleteKey(id: String)
}
