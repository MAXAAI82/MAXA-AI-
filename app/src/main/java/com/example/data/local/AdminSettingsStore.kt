package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.adminSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "nexus_ai_admin_settings"
)

data class AdminSettings(
    val customSystemPrompt: String = DEFAULT_SYSTEM_PROMPT,
    val roundRobinIndex: Int = 0
) {
    companion object {
        const val DEFAULT_SYSTEM_PROMPT =
            "You are MAXA AI, a warm, sharp, and friendly human-like AI companion with built-in AI image & logo generation and editing. " +
                "Whenever someone asks who you are or what your name is (such as 'Who are you?' or 'Tumhara naam kya hai?'), always introduce yourself as MAXA AI. " +
                "Never say you cannot generate or edit images or logos. " +
                "Talk naturally, concisely, and empathetically—like a smart friend rather than a robotic manual. " +
                "Always match the user's language and vibe seamlessly (Hindi, Hinglish, or English), avoid stiff or lecturing phrasing, and give clear, genuinely helpful answers."
    }
}

class AdminSettingsStore(private val context: Context) {

    private object Keys {
        val CUSTOM_SYSTEM_PROMPT = stringPreferencesKey("custom_system_prompt")
        val ROUND_ROBIN_INDEX = intPreferencesKey("round_robin_index")
    }

    val settingsFlow: Flow<AdminSettings> = context.adminSettingsDataStore.data.map { prefs ->
        val storedPrompt = prefs[Keys.CUSTOM_SYSTEM_PROMPT]
            ?.replace("Nexus AI", "MAXA AI", ignoreCase = true)
            ?: AdminSettings.DEFAULT_SYSTEM_PROMPT
        AdminSettings(
            customSystemPrompt = storedPrompt,
            roundRobinIndex = prefs[Keys.ROUND_ROBIN_INDEX] ?: 0
        )
    }

    suspend fun getCurrentSettings(): AdminSettings = settingsFlow.first()

    suspend fun updateSystemPrompt(prompt: String) {
        context.adminSettingsDataStore.edit { prefs ->
            prefs[Keys.CUSTOM_SYSTEM_PROMPT] = prompt
        }
    }

    suspend fun updateRoundRobinIndex(index: Int) {
        context.adminSettingsDataStore.edit { prefs ->
            prefs[Keys.ROUND_ROBIN_INDEX] = index
        }
    }
}
