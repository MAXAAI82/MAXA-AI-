package com.example.agent

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.text.TextUtils
import androidx.core.content.ContextCompat
import com.example.data.local.AdminSettingsStore
import com.example.data.local.AppDatabase
import com.example.data.repository.AdminRepository
import com.example.data.repository.LocalAdminRepository
import com.example.data.repository.LocalMemoryRepository
import com.example.data.repository.MemoryRepository
import com.example.ui.components.OrbVoiceState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AccessibilityPromptRequest(
    val reason: String,
    val pendingYouTubeQuery: String? = null
)

/**
 * Process-wide reactive bridge between [VoiceAgentService], [NexusAccessibilityService],
 * [ScreenCaptureManager], [MainViewModel], and the Compose UI.
 */
object AgentStateHub {

    private val _isServiceRunning = MutableStateFlow(false)
    val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

    private val _isOverlayVisible = MutableStateFlow(false)
    val isOverlayVisible: StateFlow<Boolean> = _isOverlayVisible.asStateFlow()

    private val _isContinuousCallActive = MutableStateFlow(false)
    val isContinuousCallActive: StateFlow<Boolean> = _isContinuousCallActive.asStateFlow()

    private val _isScreenVisionReady = MutableStateFlow(false)
    val isScreenVisionReady: StateFlow<Boolean> = _isScreenVisionReady.asStateFlow()

    private val _isAccessibilityConnected = MutableStateFlow(false)
    val isAccessibilityConnected: StateFlow<Boolean> = _isAccessibilityConnected.asStateFlow()

    private val _agentVoiceState = MutableStateFlow(OrbVoiceState.IDLE)
    val agentVoiceState: StateFlow<OrbVoiceState> = _agentVoiceState.asStateFlow()

    private val _lastTranscript = MutableStateFlow("")
    val lastTranscript: StateFlow<String> = _lastTranscript.asStateFlow()

    private val _lastActionSummary = MutableStateFlow("")
    val lastActionSummary: StateFlow<String> = _lastActionSummary.asStateFlow()

    private val _lastSpokenReply = MutableStateFlow("")
    val lastSpokenReply: StateFlow<String> = _lastSpokenReply.asStateFlow()

    private val _accessibilityPrompt = MutableStateFlow<AccessibilityPromptRequest?>(null)
    val accessibilityPrompt: StateFlow<AccessibilityPromptRequest?> = _accessibilityPrompt.asStateFlow()

    private val _pendingScreenVisionCapture = MutableStateFlow(false)
    val pendingScreenVisionCapture: StateFlow<Boolean> = _pendingScreenVisionCapture.asStateFlow()

    @Volatile
    private var sharedAdminRepository: AdminRepository? = null

    @Volatile
    private var sharedMemoryRepository: MemoryRepository? = null

    fun attachAdminRepository(repository: AdminRepository) {
        sharedAdminRepository = repository
    }

    fun attachMemoryRepository(repository: MemoryRepository) {
        sharedMemoryRepository = repository
    }

    fun getOrCreateAdminRepository(context: Context): AdminRepository {
        sharedAdminRepository?.let { return it }
        val appCtx = context.applicationContext
        val fallback = LocalAdminRepository(
            apiKeyDao = AppDatabase.getInstance(appCtx).apiKeyDao(),
            settingsStore = AdminSettingsStore(appCtx)
        )
        sharedAdminRepository = fallback
        return fallback
    }

    fun getOrCreateMemoryRepository(context: Context): MemoryRepository {
        sharedMemoryRepository?.let { return it }
        val fallback = LocalMemoryRepository(context.applicationContext)
        sharedMemoryRepository = fallback
        return fallback
    }

    fun requestScreenVisionFromOverlay() {
        _pendingScreenVisionCapture.value = true
    }

    fun consumePendingScreenVisionRequest() {
        _pendingScreenVisionCapture.value = false
    }

    fun setServiceRunning(running: Boolean) {
        _isServiceRunning.value = running
        if (!running) {
            _isOverlayVisible.value = false
            _isContinuousCallActive.value = false
            _agentVoiceState.value = OrbVoiceState.IDLE
        }
    }

    fun setOverlayVisible(visible: Boolean) {
        _isOverlayVisible.value = visible
    }

    fun setContinuousCallActive(active: Boolean) {
        _isContinuousCallActive.value = active
    }

    fun setScreenVisionReady(ready: Boolean) {
        _isScreenVisionReady.value = ready
    }

    fun setAccessibilityConnected(connected: Boolean) {
        _isAccessibilityConnected.value = connected
        if (connected) {
            // If user just enabled Accessibility while a prompt was showing, keep pending query ready
        }
    }

    fun setAgentVoiceState(state: OrbVoiceState) {
        _agentVoiceState.value = state
    }

    fun updateLastTranscript(text: String) {
        _lastTranscript.value = text
    }

    fun updateLastActionSummary(summary: String) {
        _lastActionSummary.value = summary
    }

    fun updateLastSpokenReply(reply: String) {
        _lastSpokenReply.value = reply
    }

    fun requestAccessibilityPrompt(reason: String, pendingYouTubeQuery: String? = null) {
        _accessibilityPrompt.value = AccessibilityPromptRequest(
            reason = reason,
            pendingYouTubeQuery = pendingYouTubeQuery
        )
    }

    fun dismissAccessibilityPrompt() {
        _accessibilityPrompt.value = null
    }

    fun canDrawOverlays(context: Context): Boolean {
        return Settings.canDrawOverlays(context)
    }

    fun hasRecordAudioPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isAccessibilityEnabled(context: Context): Boolean {
        if (NexusAccessibilityService.instance != null) {
            _isAccessibilityConnected.value = true
            return true
        }
        val expectedComponent = ComponentName(context, NexusAccessibilityService::class.java)
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            val componentString = splitter.next()
            val enabledComponent = ComponentName.unflattenFromString(componentString)
            if (enabledComponent == expectedComponent) {
                _isAccessibilityConnected.value = true
                return true
            }
        }
        _isAccessibilityConnected.value = false
        return false
    }
}
