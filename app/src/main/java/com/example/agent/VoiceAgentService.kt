package com.example.agent

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.ChatImageManager
import com.example.network.GeminiApiEngine
import com.example.network.StreamResult
import com.example.ui.components.OrbVoiceState
import com.example.voice.TtsManager
import com.example.voice.VoiceInputLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Persistent Background MAXA AI Voice & Live Screen Vision Foreground Service.
 *
 * Keeps MAXA AI listening, speaking, reading the screen via [ScreenCaptureManager]
 * + [NexusAccessibilityService], and executing hands-free Android commands even when
 * the app is minimized or the user switches to YouTube, Chrome, WhatsApp, or Home.
 */
class VoiceAgentService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var windowManager: WindowManager
    private lateinit var ttsManager: TtsManager
    private lateinit var geminiEngine: GeminiApiEngine

    private var overlayView: FloatingOrbView? = null
    private var overlayParams: WindowManager.LayoutParams? = null
    private var quickMenuView: LinearLayout? = null
    private var quickMenuParams: WindowManager.LayoutParams? = null
    private var isQuickMenuVisible = false
    private var speechRecognizer: SpeechRecognizer? = null

    private var activeVoiceState: OrbVoiceState = OrbVoiceState.IDLE
    private var isMediaProjectionForegroundActive = false
    private var isContinuousCallActive = false
    private var isForegroundAppOwningMic = false
    private var selectedLanguageTag: String = VoiceInputLanguage.HINGLISH.bcp47Tag
    private var activeRequestJob: Job? = null
    private var relistenRunnable: Runnable? = null

    // Short background conversational memory (last 8 turns)
    private val backgroundMemory = ArrayDeque<Pair<String, String>>()

    companion object {
        private const val NOTIFICATION_CHANNEL_ID = "nexus_jarvis_voice_agent"
        private const val NOTIFICATION_ID = 7009

        const val ACTION_START = "com.example.agent.ACTION_START"
        const val ACTION_STOP = "com.example.agent.ACTION_STOP"
        const val ACTION_TOGGLE_LISTEN = "com.example.agent.ACTION_TOGGLE_LISTEN"
        const val ACTION_REFRESH_OVERLAY = "com.example.agent.ACTION_REFRESH_OVERLAY"
        const val ACTION_ENABLE_SCREEN_VISION = "com.example.agent.ACTION_ENABLE_SCREEN_VISION"
        const val ACTION_PREPARE_LIVE_CALL = "com.example.agent.ACTION_PREPARE_LIVE_CALL"
        const val ACTION_HANDOFF_BACKGROUND = "com.example.agent.ACTION_HANDOFF_BACKGROUND"
        const val ACTION_PAUSE_BACKGROUND_MIC = "com.example.agent.ACTION_PAUSE_BACKGROUND_MIC"
        const val ACTION_END_LIVE_CALL = "com.example.agent.ACTION_END_LIVE_CALL"
        const val ACTION_TRIGGER_SCREEN_VISION = "com.example.agent.ACTION_TRIGGER_SCREEN_VISION"

        const val EXTRA_PROJECTION_RESULT_CODE = "extra_projection_result_code"
        const val EXTRA_PROJECTION_DATA = "extra_projection_data"
        const val EXTRA_VOICE_LANGUAGE = "extra_voice_language"

        private fun dispatchServiceIntent(context: Context, intent: Intent) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {
                try {
                    context.startService(intent)
                } catch (_: Exception) {
                }
            }
        }

        fun startService(context: Context) {
            val intent = Intent(context, VoiceAgentService::class.java).apply {
                action = ACTION_START
            }
            dispatchServiceIntent(context, intent)
        }

        fun stopService(context: Context) {
            val intent = Intent(context, VoiceAgentService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
            }
        }

        /**
         * Arms the persistent Foreground Service + floating 3D mini-orb when the user starts
         * Live Voice Call inside MAXA AI so switching apps never interrupts the call.
         */
        fun prepareLiveCall(context: Context, languageTag: String = VoiceInputLanguage.HINGLISH.bcp47Tag) {
            val intent = Intent(context, VoiceAgentService::class.java).apply {
                action = ACTION_PREPARE_LIVE_CALL
                putExtra(EXTRA_VOICE_LANGUAGE, languageTag)
            }
            dispatchServiceIntent(context, intent)
        }

        /**
         * Hands continuous listening & speaking seamlessly to the background Foreground Service
         * + floating 3D orb whenever the user switches to YouTube, WhatsApp, or Home.
         */
        fun handoffToBackground(context: Context, languageTag: String = VoiceInputLanguage.HINGLISH.bcp47Tag) {
            val intent = Intent(context, VoiceAgentService::class.java).apply {
                action = ACTION_HANDOFF_BACKGROUND
                putExtra(EXTRA_VOICE_LANGUAGE, languageTag)
            }
            dispatchServiceIntent(context, intent)
        }

        /**
         * Pauses only the background SpeechRecognizer when MAXA AI returns to the foreground
         * so foreground LiveVoiceStage and background service never contend for the mic.
         */
        fun pauseBackgroundMic(context: Context) {
            if (!AgentStateHub.isServiceRunning.value) return
            val intent = Intent(context, VoiceAgentService::class.java).apply {
                action = ACTION_PAUSE_BACKGROUND_MIC
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
            }
        }

        fun endLiveCall(context: Context) {
            if (!AgentStateHub.isServiceRunning.value) return
            val intent = Intent(context, VoiceAgentService::class.java).apply {
                action = ACTION_END_LIVE_CALL
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
            }
        }

        fun enableScreenVision(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, VoiceAgentService::class.java).apply {
                action = ACTION_ENABLE_SCREEN_VISION
                putExtra(EXTRA_PROJECTION_RESULT_CODE, resultCode)
                putExtra(EXTRA_PROJECTION_DATA, data)
            }
            dispatchServiceIntent(context, intent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        ttsManager = TtsManager(applicationContext)
        val adminRepo = AgentStateHub.getOrCreateAdminRepository(applicationContext)
        val memoryRepo = AgentStateHub.getOrCreateMemoryRepository(applicationContext)
        geminiEngine = GeminiApiEngine(
            adminRepository = adminRepo,
            imageManager = ChatImageManager(applicationContext),
            memoryPromptProvider = { memoryRepo.buildPromptMemoryBlock() }
        )

        createNotificationChannel()
        initSpeechRecognizer()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.getStringExtra(EXTRA_VOICE_LANGUAGE)?.takeIf { it.isNotBlank() }?.let {
            selectedLanguageTag = it
        }

        when (intent?.action) {
            ACTION_STOP, ACTION_END_LIVE_CALL -> {
                stopAgentAndSelf()
                return START_NOT_STICKY
            }

            ACTION_PREPARE_LIVE_CALL -> {
                isContinuousCallActive = true
                isForegroundAppOwningMic = true
                AgentStateHub.setContinuousCallActive(true)
                promoteToForeground(includeMediaProjection = isMediaProjectionForegroundActive)
                AgentStateHub.setServiceRunning(true)
                ensureOverlayAttached()
                // Hide floating mini-orb while user is inside full-screen LiveVoiceStage in-app
                setOverlayVisibility(visible = false)
                cancelPendingRelisten()
                stopListeningInternal()
                setVoiceState(OrbVoiceState.IDLE)
                return START_STICKY
            }

            ACTION_HANDOFF_BACKGROUND -> {
                isContinuousCallActive = true
                isForegroundAppOwningMic = false
                AgentStateHub.setContinuousCallActive(true)
                promoteToForeground(includeMediaProjection = isMediaProjectionForegroundActive)
                AgentStateHub.setServiceRunning(true)
                ensureOverlayAttached()
                setOverlayVisibility(visible = true)
                // Delay slightly so foreground Activity's SpeechRecognizer releases the audio focus cleanly
                scheduleBackgroundRelisten(380L)
                return START_STICKY
            }

            ACTION_PAUSE_BACKGROUND_MIC -> {
                isForegroundAppOwningMic = true
                cancelPendingRelisten()
                activeRequestJob?.cancel()
                stopListeningInternal()
                ttsManager.stop()
                setOverlayVisibility(visible = false)
                setVoiceState(OrbVoiceState.IDLE)
                return START_STICKY
            }

            ACTION_TOGGLE_LISTEN -> {
                isForegroundAppOwningMic = false
                promoteToForeground(includeMediaProjection = isMediaProjectionForegroundActive)
                AgentStateHub.setServiceRunning(true)
                ensureOverlayAttached()
                setOverlayVisibility(visible = true)
                toggleListening()
                return START_STICKY
            }

            ACTION_REFRESH_OVERLAY -> {
                promoteToForeground(includeMediaProjection = isMediaProjectionForegroundActive)
                AgentStateHub.setServiceRunning(true)
                ensureOverlayAttached()
                setOverlayVisibility(visible = !isForegroundAppOwningMic)
                return START_STICKY
            }

            ACTION_TRIGGER_SCREEN_VISION -> {
                isForegroundAppOwningMic = false
                promoteToForeground(includeMediaProjection = isMediaProjectionForegroundActive)
                AgentStateHub.setServiceRunning(true)
                ensureOverlayAttached()
                setOverlayVisibility(visible = true)
                triggerScreenVisionFromOrb()
                return START_STICKY
            }

            ACTION_ENABLE_SCREEN_VISION -> {
                val resultCode = intent.getIntExtra(EXTRA_PROJECTION_RESULT_CODE, Activity.RESULT_CANCELED)
                val projectionData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_PROJECTION_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_PROJECTION_DATA)
                }

                // Android 14+ requires starting foreground with MEDIA_PROJECTION type BEFORE getMediaProjection
                isMediaProjectionForegroundActive = (resultCode == Activity.RESULT_OK && projectionData != null)
                promoteToForeground(includeMediaProjection = isMediaProjectionForegroundActive)
                AgentStateHub.setServiceRunning(true)
                ensureOverlayAttached()
                setOverlayVisibility(visible = !isForegroundAppOwningMic)

                if (resultCode == Activity.RESULT_OK && projectionData != null) {
                    val ok = ScreenCaptureManager.initializeFromConsent(applicationContext, resultCode, projectionData)
                    if (ok) {
                        AgentStateHub.updateLastActionSummary("Live Screen Vision is now active")
                    }
                }
                return START_STICKY
            }

            else -> {
                isForegroundAppOwningMic = false
                promoteToForeground(includeMediaProjection = isMediaProjectionForegroundActive)
                AgentStateHub.setServiceRunning(true)
                ensureOverlayAttached()
                setOverlayVisibility(visible = true)
                return START_STICKY
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        cancelPendingRelisten()
        activeRequestJob?.cancel()
        stopListeningInternal()
        try {
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
        removeOverlay()
        ttsManager.shutdown()
        ScreenCaptureManager.release()
        isContinuousCallActive = false
        AgentStateHub.setServiceRunning(false)
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun stopAgentAndSelf() {
        isContinuousCallActive = false
        isForegroundAppOwningMic = false
        cancelPendingRelisten()
        activeRequestJob?.cancel()
        stopListeningInternal()
        ttsManager.stop()
        removeOverlay()
        ScreenCaptureManager.release()
        AgentStateHub.setServiceRunning(false)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun promoteToForeground(includeMediaProjection: Boolean) {
        val notification = buildNotification(activeVoiceState)
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            var types = 0
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && AgentStateHub.hasRecordAudioPermission(this)) {
                types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            if (includeMediaProjection) {
                types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            }
            types
        } else {
            0
        }

        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
        } catch (_: SecurityException) {
            try {
                ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, 0)
            } catch (_: Exception) {
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                getString(R.string.jarvis_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Persistent MAXA AI voice assistant & floating 3D mini-orb"
                setShowBadge(false)
            }
            mgr.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(state: OrbVoiceState): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openAppPending = PendingIntent.getActivity(
            this,
            101,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleListenIntent = Intent(this, VoiceAgentService::class.java).apply {
            action = ACTION_TOGGLE_LISTEN
        }
        val toggleListenPending = PendingIntent.getService(
            this,
            102,
            toggleListenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, VoiceAgentService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            103,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val statusText = when (state) {
            OrbVoiceState.LISTENING -> getString(R.string.jarvis_notification_listening)
            OrbVoiceState.THINKING -> getString(R.string.jarvis_notification_thinking)
            OrbVoiceState.SPEAKING -> getString(R.string.jarvis_notification_speaking)
            OrbVoiceState.IDLE -> if (isContinuousCallActive) {
                "Live Voice Call active — ready across all apps"
            } else {
                getString(R.string.jarvis_notification_idle)
            }
        }

        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.jarvis_notification_title))
            .setContentText(statusText)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openAppPending)
            .addAction(
                android.R.drawable.ic_btn_speak_now,
                if (state == OrbVoiceState.LISTENING) "Pause Mic" else "Listen",
                toggleListenPending
            )
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "End",
                stopPending
            )
            .build()
    }

    private fun refreshNotification() {
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        mgr.notify(NOTIFICATION_ID, buildNotification(activeVoiceState))
    }

    private fun setVoiceState(newState: OrbVoiceState) {
        activeVoiceState = newState
        AgentStateHub.setAgentVoiceState(newState)
        mainHandler.post {
            overlayView?.updateVoiceState(newState)
            refreshNotification()
        }
    }

    private fun setOverlayVisibility(visible: Boolean) {
        mainHandler.post {
            if (!visible) {
                hideQuickMenu()
            }
            overlayView?.visibility = if (visible) View.VISIBLE else View.GONE
            AgentStateHub.setOverlayVisible(visible && overlayView != null)
        }
    }

    private fun ensureOverlayAttached() {
        if (overlayView != null) return
        if (!Settings.canDrawOverlays(this)) {
            AgentStateHub.setOverlayVisible(false)
            return
        }

        val dm = resources.displayMetrics
        val orbSizePx = (74 * dm.density).toInt()
        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            orbSizePx,
            orbSizePx,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dm.widthPixels - orbSizePx - (14 * dm.density).toInt()
            y = (dm.heightPixels * 0.44f).toInt()
        }

        val orb = FloatingOrbView(
            context = this,
            onSingleTap = { onFloatingOrbTapped() },
            onLongPressOpenApp = {
                hideQuickMenu()
                openMainApp()
            },
            onDragMove = { dx, dy ->
                hideQuickMenu()
                val p = overlayParams ?: return@FloatingOrbView
                val screenW = resources.displayMetrics.widthPixels
                val screenH = resources.displayMetrics.heightPixels
                p.x = (p.x + dx).coerceIn(0, (screenW - orbSizePx).coerceAtLeast(0))
                p.y = (p.y + dy).coerceIn((24 * dm.density).toInt(), (screenH - orbSizePx).coerceAtLeast(0))
                try {
                    windowManager.updateViewLayout(overlayView, p)
                } catch (_: Exception) {
                }
            }
        )
        orb.updateVoiceState(activeVoiceState)

        try {
            windowManager.addView(orb, params)
            overlayView = orb
            overlayParams = params
            AgentStateHub.setOverlayVisible(true)
        } catch (_: Exception) {
            overlayView = null
            overlayParams = null
            AgentStateHub.setOverlayVisible(false)
        }
    }

    private fun onFloatingOrbTapped() {
        when (activeVoiceState) {
            OrbVoiceState.IDLE -> toggleQuickMenu()
            OrbVoiceState.LISTENING,
            OrbVoiceState.SPEAKING,
            OrbVoiceState.THINKING -> {
                hideQuickMenu()
                toggleListening()
            }
        }
    }

    private fun toggleQuickMenu() {
        if (isQuickMenuVisible) {
            hideQuickMenu()
        } else {
            showQuickMenu()
        }
    }

    private fun showQuickMenu() {
        hideQuickMenu()
        val orbParams = overlayParams ?: return
        val dm = resources.displayMetrics
        val d = dm.density

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val padH = (8 * d).toInt()
            val padV = (6 * d).toInt()
            setPadding(padH, padV, padH, padV)
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    Color.parseColor("#F019263D"),
                    Color.parseColor("#F5111827"),
                    Color.parseColor("#FA0B111E")
                )
            ).apply {
                cornerRadius = 26f * d
                setStroke((1.3f * d).toInt(), Color.parseColor("#CC22D3EE"))
            }
            elevation = 14f * d
        }

        fun createQuickActionChip(
            label: String,
            accentHex: String,
            bgHex: String,
            onClick: () -> Unit
        ): TextView {
            return TextView(this).apply {
                text = label
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                val hp = (11 * d).toInt()
                val vp = (8 * d).toInt()
                setPadding(hp, vp, hp, vp)
                background = GradientDrawable().apply {
                    setColor(Color.parseColor(bgHex))
                    cornerRadius = 18f * d
                    setStroke((1f * d).toInt(), Color.parseColor(accentHex))
                }
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = (6 * d).toInt()
                }
                layoutParams = lp
                setOnClickListener {
                    hideQuickMenu()
                    onClick()
                }
            }
        }

        container.addView(
            createQuickActionChip("Mic", "#34D399", "#2610B981") {
                toggleListening()
            }
        )
        container.addView(
            createQuickActionChip("Screen Vision", "#22D3EE", "#2B2563EB") {
                triggerScreenVisionFromOrb()
            }
        )
        container.addView(
            createQuickActionChip("Open", "#60A5FA", "#221E293B") {
                openMainApp()
            }
        )
        val stopChip = createQuickActionChip("X", "#FB7185", "#2EE11D48") {
            stopAgentAndSelf()
        }.apply {
            (layoutParams as? LinearLayout.LayoutParams)?.marginEnd = 0
        }
        container.addView(stopChip)

        container.measure(
            View.MeasureSpec.makeMeasureSpec(dm.widthPixels, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(dm.heightPixels, View.MeasureSpec.AT_MOST)
        )
        val menuW = container.measuredWidth
        val menuH = container.measuredHeight
        val orbSizePx = orbParams.width
        val gapPx = (8 * d).toInt()
        val orbCenterX = orbParams.x + orbSizePx / 2
        val menuX = if (orbCenterX > dm.widthPixels / 2) {
            (orbParams.x - menuW - gapPx).coerceAtLeast((8 * d).toInt())
        } else {
            (orbParams.x + orbSizePx + gapPx).coerceAtMost((dm.widthPixels - menuW - (8 * d).toInt()).coerceAtLeast(0))
        }
        val menuY = (orbParams.y + (orbSizePx - menuH) / 2)
            .coerceIn((28 * d).toInt(), (dm.heightPixels - menuH - (28 * d).toInt()).coerceAtLeast(0))

        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = menuX
            y = menuY
        }

        try {
            windowManager.addView(container, params)
            quickMenuView = container
            quickMenuParams = params
            isQuickMenuVisible = true
        } catch (_: Exception) {
            quickMenuView = null
            quickMenuParams = null
            isQuickMenuVisible = false
        }
    }

    private fun hideQuickMenu() {
        val view = quickMenuView ?: return
        try {
            windowManager.removeView(view)
        } catch (_: Exception) {
        }
        quickMenuView = null
        quickMenuParams = null
        isQuickMenuVisible = false
    }

    /**
     * Triggered from the floating mini-orb "Screen Vision" quick action button:
     * captures a single screenshot frame via MediaProjection (plus Accessibility tree),
     * sends it directly to `gemini-2.5-flash`, and immediately speaks + displays the answer.
     */
    private fun triggerScreenVisionFromOrb() {
        hideQuickMenu()
        if (!ScreenCaptureManager.isReady && NexusAccessibilityService.instance == null) {
            AgentStateHub.requestScreenVisionFromOverlay()
            openMainApp()
            return
        }
        handleSpokenCommand("What is on my screen right now? Explain clearly and concisely.")
    }

    private fun removeOverlay() {
        hideQuickMenu()
        val view = overlayView ?: return
        try {
            windowManager.removeView(view)
        } catch (_: Exception) {
        }
        overlayView = null
        overlayParams = null
        AgentStateHub.setOverlayVisible(false)
    }

    private fun openMainApp() {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        startActivity(intent)
    }

    private fun cancelPendingRelisten() {
        relistenRunnable?.let { mainHandler.removeCallbacks(it) }
        relistenRunnable = null
    }

    private fun scheduleBackgroundRelisten(delayMs: Long) {
        cancelPendingRelisten()
        if (!isContinuousCallActive || isForegroundAppOwningMic) return
        val runnable = Runnable {
            relistenRunnable = null
            if (isContinuousCallActive &&
                !isForegroundAppOwningMic &&
                AgentStateHub.isServiceRunning.value
            ) {
                startListeningInternal()
            }
        }
        relistenRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    private fun initSpeechRecognizer() {
        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(this)) return@post
            try {
                val recognizer = SpeechRecognizer.createSpeechRecognizer(this)
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        setVoiceState(OrbVoiceState.LISTENING)
                    }

                    override fun onBeginningOfSpeech() = Unit

                    override fun onRmsChanged(rmsdB: Float) {
                        val level = ((rmsdB + 2f) / 11f).coerceIn(0f, 1f)
                        overlayView?.updateAudioLevel(level)
                    }

                    override fun onBufferReceived(buffer: ByteArray?) = Unit

                    override fun onEndOfSpeech() {
                        overlayView?.updateAudioLevel(0f)
                    }

                    override fun onError(error: Int) {
                        overlayView?.updateAudioLevel(0f)
                        if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                            isContinuousCallActive = false
                            AgentStateHub.setContinuousCallActive(false)
                            setVoiceState(OrbVoiceState.IDLE)
                            return
                        }
                        if (isContinuousCallActive && !isForegroundAppOwningMic && activeVoiceState == OrbVoiceState.LISTENING) {
                            val retryDelay = when (error) {
                                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 850L
                                SpeechRecognizer.ERROR_NO_MATCH,
                                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 550L
                                else -> 1000L
                            }
                            scheduleBackgroundRelisten(retryDelay)
                        } else if (activeVoiceState == OrbVoiceState.LISTENING) {
                            setVoiceState(OrbVoiceState.IDLE)
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        overlayView?.updateAudioLevel(0f)
                        val spoken = results
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            ?.trim()
                            .orEmpty()
                        if (spoken.isNotEmpty()) {
                            handleSpokenCommand(spoken)
                        } else if (isContinuousCallActive && !isForegroundAppOwningMic) {
                            scheduleBackgroundRelisten(480L)
                        } else {
                            setVoiceState(OrbVoiceState.IDLE)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            ?.trim()
                            .orEmpty()
                        if (partial.isNotEmpty()) {
                            AgentStateHub.updateLastTranscript(partial)
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })
                speechRecognizer = recognizer
            } catch (_: Exception) {
                speechRecognizer = null
            }
        }
    }

    private fun toggleListening() {
        when (activeVoiceState) {
            OrbVoiceState.LISTENING -> {
                isContinuousCallActive = false
                AgentStateHub.setContinuousCallActive(false)
                cancelPendingRelisten()
                stopListeningInternal()
                setVoiceState(OrbVoiceState.IDLE)
            }

            OrbVoiceState.SPEAKING -> {
                isContinuousCallActive = true
                AgentStateHub.setContinuousCallActive(true)
                ttsManager.stop()
                startListeningInternal()
            }

            OrbVoiceState.THINKING -> {
                isContinuousCallActive = true
                AgentStateHub.setContinuousCallActive(true)
                activeRequestJob?.cancel()
                startListeningInternal()
            }

            OrbVoiceState.IDLE -> {
                isContinuousCallActive = true
                AgentStateHub.setContinuousCallActive(true)
                startListeningInternal()
            }
        }
    }

    private fun startListeningInternal() {
        if (isForegroundAppOwningMic) return
        if (!AgentStateHub.hasRecordAudioPermission(this)) {
            speakReply("Please allow microphone permission inside MAXA AI first.", autoRelisten = false)
            return
        }
        mainHandler.post {
            if (isForegroundAppOwningMic) return@post
            if (speechRecognizer == null) {
                initSpeechRecognizer()
            }
            val recognizer = speechRecognizer ?: run {
                speakReply("Speech recognition is not available on this device.", autoRelisten = false)
                return@post
            }
            ttsManager.stop()
            setVoiceState(OrbVoiceState.LISTENING)
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, selectedLanguageTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, selectedLanguageTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1450L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1100L)
            }
            try {
                recognizer.cancel()
                recognizer.startListening(intent)
            } catch (_: Exception) {
                if (isContinuousCallActive) {
                    scheduleBackgroundRelisten(900L)
                } else {
                    setVoiceState(OrbVoiceState.IDLE)
                }
            }
        }
    }

    private fun stopListeningInternal() {
        mainHandler.post {
            try {
                speechRecognizer?.cancel()
            } catch (_: Exception) {
            }
            overlayView?.updateAudioLevel(0f)
        }
    }

    private fun handleSpokenCommand(spoken: String) {
        cancelPendingRelisten()
        AgentStateHub.updateLastTranscript(spoken)
        setVoiceState(OrbVoiceState.THINKING)

        activeRequestJob?.cancel()
        activeRequestJob = serviceScope.launch {
            val isScreenQuery = VoiceCommandRouter.isScreenVisionQuery(spoken)
            var capturedFrameBase64: String? = null
            var screenTreeText: String? = NexusAccessibilityService.instance?.extractScreenContextText()

            if (isScreenQuery) {
                if (ScreenCaptureManager.isReady) {
                    capturedFrameBase64 = captureCleanScreenFrame()
                }
                if (capturedFrameBase64 == null && screenTreeText.isNullOrBlank()) {
                    speakReply(
                        "Please enable Screen Vision or Accessibility inside MAXA AI so I can see your screen.",
                        autoRelisten = isContinuousCallActive
                    )
                    return@launch
                }
            }

            // Refresh engine repo & personal memory provider in case user signed in / updated memory
            val latestRepo = AgentStateHub.getOrCreateAdminRepository(applicationContext)
            val latestMemoryRepo = AgentStateHub.getOrCreateMemoryRepository(applicationContext)
            geminiEngine = GeminiApiEngine(
                adminRepository = latestRepo,
                imageManager = ChatImageManager(applicationContext),
                memoryPromptProvider = { latestMemoryRepo.buildPromptMemoryBlock() }
            )

            // Save any explicit memory cues immediately
            VoiceCommandRouter.detectExplicitUserMemory(spoken)?.let { fact ->
                latestMemoryRepo.saveFact(fact.category, fact.fact)
            }

            val result = geminiEngine.generateAgentReplyWithVision(
                userPrompt = spoken,
                recentTurns = backgroundMemory.toList(),
                screenJpegBase64 = capturedFrameBase64,
                screenAccessibilityTree = screenTreeText
            )

            when (result) {
                StreamResult.NoActiveKeys -> {
                    speakReply(
                        "AI service is currently being configured. Please add an active Gemini API key in the Admin Panel.",
                        autoRelisten = false
                    )
                    return@launch
                }

                is StreamResult.AllKeysFailed -> {
                    speakReply(
                        "Sorry, I couldn't connect right now. Please try again in a moment.",
                        autoRelisten = isContinuousCallActive
                    )
                    return@launch
                }

                is StreamResult.Success -> {
                    var parsed = VoiceCommandRouter.parseReply(result.fullText)

                    // If Gemini requested READ_SCREEN and we hadn't attached a screenshot yet, capture now!
                    val requestedScreenRead = parsed.actions.any { it is AgentAction.ReadScreen }
                    if (requestedScreenRead && capturedFrameBase64 == null) {
                        if (ScreenCaptureManager.isReady) {
                            capturedFrameBase64 = captureCleanScreenFrame()
                        }
                        screenTreeText = NexusAccessibilityService.instance?.extractScreenContextText()
                        if (capturedFrameBase64 != null || !screenTreeText.isNullOrBlank()) {
                            val visionResult = geminiEngine.generateAgentReplyWithVision(
                                userPrompt = spoken,
                                recentTurns = backgroundMemory.toList(),
                                screenJpegBase64 = capturedFrameBase64,
                                screenAccessibilityTree = screenTreeText
                            )
                            if (visionResult is StreamResult.Success) {
                                parsed = VoiceCommandRouter.parseReply(visionResult.fullText)
                            }
                        } else {
                            speakReply(
                                "I need Screen Share or Accessibility permission enabled in MAXA AI to read your screen.",
                                autoRelisten = isContinuousCallActive
                            )
                            return@launch
                        }
                    }

                    // Persist any <MAXA_MEMORY> facts returned by Gemini
                    for (mem in parsed.memories) {
                        latestMemoryRepo.saveFact(mem.category, mem.fact)
                    }

                    // Fallback: detect direct device commands (YouTube, WhatsApp, Flashlight, Wi-Fi/BT, Open App, etc.)
                    val actionsToRun = if (parsed.actions.isEmpty()) {
                        listOfNotNull(VoiceCommandRouter.detectDirectDeviceAction(spoken))
                    } else {
                        parsed.actions
                    }

                    // Execute all real Android device actions returned by the Voice Command Router
                    var launchedMediaPlayback = false
                    var needsAccessibilityHint = false
                    for (action in actionsToRun) {
                        if (action is AgentAction.ReadScreen) continue
                        val outcome = VoiceCommandRouter.executeAction(
                            context = applicationContext,
                            action = action,
                            requireAccessibilityForYouTubeAutoPlay = false
                        )
                        if (action is AgentAction.PlayYouTube) {
                            launchedMediaPlayback = true
                        }
                        if (outcome.needsAccessibility) {
                            needsAccessibilityHint = true
                            AgentStateHub.requestAccessibilityPrompt(
                                reason = outcome.summary,
                                pendingYouTubeQuery = outcome.pendingYouTubeQuery
                            )
                        }
                    }

                    val replyToSpeak = buildString {
                        val base = parsed.spokenText.ifBlank {
                            AgentStateHub.lastActionSummary.value.ifBlank { "Done." }
                        }
                        append(base)
                        if (needsAccessibilityHint && !base.contains("Accessibility", ignoreCase = true)) {
                            append(" Turn on MAXA AI Accessibility in Settings for full hands-free tapping.")
                        }
                    }

                    // Keep compact conversation memory
                    backgroundMemory.addLast("user" to spoken)
                    backgroundMemory.addLast("model" to replyToSpeak)
                    while (backgroundMemory.size > 8) {
                        backgroundMemory.removeFirst()
                    }

                    AgentStateHub.updateLastSpokenReply(replyToSpeak)
                    // Keep continuous hands-free voice call active across apps (pause mic only while YouTube plays)
                    speakReply(
                        text = replyToSpeak,
                        autoRelisten = !launchedMediaPlayback && isContinuousCallActive && !isForegroundAppOwningMic
                    )
                }
            }
        }
    }

    /**
     * Briefly hides the floating mini-orb while grabbing a single MediaProjection frame
     * so the orb never blocks text or buttons on the user's screen.
     */
    private suspend fun captureCleanScreenFrame(): String? {
        val orb = overlayView
        if (orb != null && orb.visibility == android.view.View.VISIBLE) {
            orb.visibility = android.view.View.INVISIBLE
            delay(110L)
        }
        return try {
            ScreenCaptureManager.captureScreenJpegBase64(applicationContext)
        } finally {
            if (orb != null && !isForegroundAppOwningMic) {
                orb.visibility = android.view.View.VISIBLE
            }
        }
    }

    private fun speakReply(text: String, autoRelisten: Boolean) {
        val clean = TtsManager.stripMarkdownForSpeech(text)
        if (clean.isBlank()) {
            if (autoRelisten) {
                scheduleBackgroundRelisten(350L)
            } else {
                setVoiceState(OrbVoiceState.IDLE)
            }
            return
        }
        setVoiceState(OrbVoiceState.SPEAKING)
        ttsManager.speakForLiveVoice(
            messageId = "jarvis_bg_${System.currentTimeMillis()}",
            rawMarkdown = clean
        ) {
            if (autoRelisten && isContinuousCallActive && !isForegroundAppOwningMic && AgentStateHub.isServiceRunning.value) {
                scheduleBackgroundRelisten(340L)
            } else {
                setVoiceState(OrbVoiceState.IDLE)
            }
        }
    }
}
