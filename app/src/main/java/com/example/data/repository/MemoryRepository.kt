package com.example.data.repository

import android.content.Context
import com.example.data.remote.UserMemoryDoc
import com.example.data.remote.UserMemoryItem
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Persistent Personal Memory Repository for MAXA AI.
 * Stores key user facts (name, preferences, goals, general facts) per user UID in Cloud Firestore
 * (with local SharedPreferences persistence for Guest Mode) and formats them cleanly for Gemini's
 * system prompt on future sessions.
 */
interface MemoryRepository {
    fun observeMemories(): Flow<List<UserMemoryItem>>
    suspend fun getMemories(): List<UserMemoryItem>
    suspend fun saveFact(category: String, fact: String): Boolean
    suspend fun deleteMemory(memoryId: String)
    suspend fun clearAllMemories()
    suspend fun buildPromptMemoryBlock(): String
}

private fun normalizeMemoryCategory(raw: String): String {
    return when (raw.trim().lowercase()) {
        "name", "preference", "goal", "fact" -> raw.trim().lowercase()
        else -> "fact"
    }
}

private fun formatMemoryBlockForPrompt(items: List<UserMemoryItem>): String {
    if (items.isEmpty()) return ""
    return buildString {
        appendLine("PERSISTENT USER MEMORY (Remembered facts about this user from past conversations — use naturally when relevant):")
        for (item in items.take(25)) {
            val tag = item.category.uppercase()
            appendLine("- [$tag] ${item.fact}")
        }
    }.trim()
}

class LocalMemoryRepository(context: Context) : MemoryRepository {

    private val prefs = context.applicationContext.getSharedPreferences(
        "maxa_user_memory_local",
        Context.MODE_PRIVATE
    )
    private val _memories = MutableStateFlow(loadFromPrefs())

    override fun observeMemories(): Flow<List<UserMemoryItem>> = _memories.asStateFlow()

    override suspend fun getMemories(): List<UserMemoryItem> = _memories.value

    override suspend fun saveFact(category: String, fact: String): Boolean {
        val cleanFact = fact.trim().take(280)
        if (cleanFact.length < 2) return false
        val normCat = normalizeMemoryCategory(category)
        val now = System.currentTimeMillis()

        val current = _memories.value.toMutableList()
        val duplicateIdx = current.indexOfFirst { existing ->
            existing.fact.equals(cleanFact, ignoreCase = true) ||
                (normCat == "name" && existing.category == "name")
        }

        if (duplicateIdx >= 0) {
            val existing = current[duplicateIdx]
            if (existing.fact.equals(cleanFact, ignoreCase = true) && existing.category == normCat) {
                return false
            }
            current[duplicateIdx] = existing.copy(
                category = normCat,
                fact = cleanFact,
                updatedAtMs = now
            )
        } else {
            current.add(
                0,
                UserMemoryItem(
                    id = UUID.randomUUID().toString(),
                    userId = "guest",
                    category = normCat,
                    fact = cleanFact,
                    createdAtMs = now,
                    updatedAtMs = now
                )
            )
        }

        val sorted = current.sortedByDescending { it.updatedAtMs }.take(40)
        _memories.value = sorted
        saveToPrefs(sorted)
        return true
    }

    override suspend fun deleteMemory(memoryId: String) {
        val updated = _memories.value.filterNot { it.id == memoryId }
        _memories.value = updated
        saveToPrefs(updated)
    }

    override suspend fun clearAllMemories() {
        _memories.value = emptyList()
        prefs.edit().remove(KEY_ITEMS_JSON).apply()
    }

    override suspend fun buildPromptMemoryBlock(): String {
        return formatMemoryBlockForPrompt(_memories.value)
    }

    private fun loadFromPrefs(): List<UserMemoryItem> {
        val raw = prefs.getString(KEY_ITEMS_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val fact = obj.optString("fact").trim()
                    if (fact.isNotEmpty()) {
                        add(
                            UserMemoryItem(
                                id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                                userId = obj.optString("userId", "guest"),
                                category = normalizeMemoryCategory(obj.optString("category", "fact")),
                                fact = fact,
                                createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
                                updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis())
                            )
                        )
                    }
                }
            }.sortedByDescending { it.updatedAtMs }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveToPrefs(items: List<UserMemoryItem>) {
        val arr = JSONArray()
        for (item in items) {
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("userId", item.userId)
                    put("category", item.category)
                    put("fact", item.fact)
                    put("createdAtMs", item.createdAtMs)
                    put("updatedAtMs", item.updatedAtMs)
                }
            )
        }
        prefs.edit().putString(KEY_ITEMS_JSON, arr.toString()).apply()
    }

    companion object {
        private const val KEY_ITEMS_JSON = "memory_items_json"
    }
}

class FirestoreMemoryRepository(
    private val firestore: FirebaseFirestore,
    private val userId: String
) : MemoryRepository {

    private fun memoryCollection() = firestore
        .collection("users")
        .document(userId)
        .collection("user_memory")

    @Volatile
    private var cachedMemories: List<UserMemoryItem> = emptyList()

    override fun observeMemories(): Flow<List<UserMemoryItem>> = callbackFlow {
        val registration = memoryCollection()
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) return@addSnapshotListener
                val items = snapshot?.documents
                    ?.mapNotNull { doc ->
                        try {
                            doc.toObject(UserMemoryDoc::class.java)?.toModel()
                        } catch (_: Exception) {
                            null
                        }
                    }
                    ?.filter { it.fact.isNotBlank() }
                    ?: emptyList()
                cachedMemories = items
                trySend(items)
            }
        awaitClose { registration.remove() }
    }

    override suspend fun getMemories(): List<UserMemoryItem> {
        if (cachedMemories.isNotEmpty()) return cachedMemories
        return try {
            val snap = memoryCollection()
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(35)
                .get()
                .await()
            val items = snap.documents
                .mapNotNull { it.toObject(UserMemoryDoc::class.java)?.toModel() }
                .filter { it.fact.isNotBlank() }
            cachedMemories = items
            items
        } catch (_: Exception) {
            cachedMemories
        }
    }

    override suspend fun saveFact(category: String, fact: String): Boolean {
        val cleanFact = fact.trim().take(280)
        if (cleanFact.length < 2) return false
        val normCat = normalizeMemoryCategory(category)

        return try {
            val existing = getMemories()
            val duplicate = existing.firstOrNull { item ->
                item.fact.equals(cleanFact, ignoreCase = true) ||
                    (normCat == "name" && item.category == "name")
            }

            if (duplicate != null) {
                if (duplicate.fact.equals(cleanFact, ignoreCase = true) && duplicate.category == normCat) {
                    return false
                }
                memoryCollection().document(duplicate.id).update(
                    mapOf(
                        "category" to normCat,
                        "fact" to cleanFact,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                true
            } else {
                val docRef = memoryCollection().document()
                val payload = mapOf(
                    "userId" to userId,
                    "category" to normCat,
                    "fact" to cleanFact,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    override suspend fun deleteMemory(memoryId: String) {
        try {
            memoryCollection().document(memoryId).delete().await()
        } catch (_: Exception) {
        }
    }

    override suspend fun clearAllMemories() {
        try {
            val snap = memoryCollection().get().await()
            if (snap.isEmpty) return
            val batch = firestore.batch()
            for (doc in snap.documents) {
                batch.delete(doc.reference)
            }
            batch.commit().await()
            cachedMemories = emptyList()
        } catch (_: Exception) {
        }
    }

    override suspend fun buildPromptMemoryBlock(): String {
        val items = getMemories()
        return formatMemoryBlockForPrompt(items)
    }
}
