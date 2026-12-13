package com.example.agent

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.net.URLEncoder
import kotlin.math.max
import kotlin.math.min

/**
 * MAXA AI Hands-Free Android UI Control & Screen Reading Accessibility Service.
 *
 * Capabilities:
 * - Reads structured active screen text & interactive UI elements for Gemini Vision/Context
 * - Reliable YouTube Auto-Search & Auto-Play (launches YouTube search, waits for results,
 *   skips channel headers / Shorts shelves / ads, and taps the first playable video card)
 * - Voice-driven clicking by visible text/description, directional scrolling, typing, Back/Home/Recents
 * - Launching any installed app by natural name
 */
class NexusAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var pendingYouTubeQuery: String? = null

    @Volatile
    private var pendingYouTubeDeadlineMs: Long = 0L

    @Volatile
    private var lastYouTubeAttemptAtMs: Long = 0L

    @Volatile
    private var youtubeScrollAttempts: Int = 0

    private var youtubePollRunnable: Runnable? = null

    // Hands-free WhatsApp Auto-Send state machine
    private enum class WhatsAppStage {
        IDLE,
        WAIT_DEEP_LINK_SEND,
        OPEN_SEARCH,
        TYPE_CONTACT_QUERY,
        SELECT_CONTACT_ROW,
        TYPE_AND_SEND
    }

    @Volatile
    private var waStage: WhatsAppStage = WhatsAppStage.IDLE

    @Volatile
    private var waTargetContact: String = ""

    @Volatile
    private var waMessageText: String = ""

    @Volatile
    private var waDeadlineMs: Long = 0L

    @Volatile
    private var waLastStepAtMs: Long = 0L

    private var waPollRunnable: Runnable? = null

    companion object {
        private const val YOUTUBE_PACKAGE = "com.google.android.youtube"
        private const val WHATSAPP_PACKAGE = "com.whatsapp"
        private const val WHATSAPP_BUSINESS_PACKAGE = "com.whatsapp.w4b"
        private const val YOUTUBE_WATCH_TIMEOUT_MS = 13500L
        private const val YOUTUBE_EVENT_DEBOUNCE_MS = 420L
        private const val WHATSAPP_TIMEOUT_MS = 16500L

        private val DURATION_REGEX = Regex("\\b\\d{1,2}:\\d{2}(?::\\d{2})?\\b")

        @Volatile
        private var lastKnownTorchState: Boolean = false

        @Volatile
        var instance: NexusAccessibilityService? = null
            private set

        /**
         * Opens Android Accessibility Settings with component-highlight extras pointing directly
         * to MAXA AI System Agent where supported by the device OEM.
         */
        fun openAccessibilitySettings(context: Context): Boolean {
            val componentName = ComponentName(
                context.packageName,
                NexusAccessibilityService::class.java.name
            ).flattenToString()

            val highlightBundle = Bundle().apply {
                putString(":settings:fragment_args_key", componentName)
            }

            val directIntent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                putExtra(":settings:fragment_args_key", componentName)
                putExtra(":settings:show_fragment_args", highlightBundle)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            return try {
                context.startActivity(directIntent)
                true
            } catch (_: Exception) {
                try {
                    val fallback = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(fallback)
                    true
                } catch (_: Exception) {
                    false
                }
            }
        }

        /**
         * Strips Hindi, Hinglish, and English voice filler words around a song/video request
         * so YouTube returns crisp video search results.
         */
        fun sanitizeYouTubeQuery(rawQuery: String): String {
            var q = rawQuery.trim()
            if (q.isEmpty()) return ""

            val fillerPatterns = listOf(
                Regex("^(please|hey maxa|maxa|ok maxa|jarvis)\\s+", RegexOption.IGNORE_CASE),
                Regex("^(play|start|chala\\s*do|chalao|baja\\s*do|bajao|sunao)\\s+", RegexOption.IGNORE_CASE),
                Regex("\\s+(on|in|pe|par|mein|me)\\s+youtube\\b.*$", RegexOption.IGNORE_CASE),
                Regex("\\s+youtube\\s+(par|pe|mein|me)\\b.*$", RegexOption.IGNORE_CASE),
                Regex("\\s+(chala\\s*do|chalao|baja\\s*do|bajao|sunao|play\\s*karo|play\\s*kar\\s*do|laga\\s*do)\\s*$", RegexOption.IGNORE_CASE),
                Regex("\\s+ka\\s+(gana|gaana|song|video)\\s*$", RegexOption.IGNORE_CASE),
                Regex("\\s+ke\\s+(gane|gaane|songs|videos)\\s*$", RegexOption.IGNORE_CASE)
            )

            for (pattern in fillerPatterns) {
                val updated = pattern.replace(q, " ").trim()
                if (updated.isNotBlank()) {
                    q = updated
                }
            }

            return q.replace(Regex("\\s{2,}"), " ").trim().ifBlank { rawQuery.trim() }
        }

        /**
         * Launches an installed app by natural spoken name (e.g., "YouTube", "WhatsApp", "Chrome", "Settings").
         * Works even if AccessibilityService is not yet enabled.
         */
        fun openAppByName(context: Context, rawAppName: String): Boolean {
            val query = rawAppName.trim().lowercase()
            if (query.isEmpty()) return false

            val pm = context.packageManager

            // Fast-path common aliases for instant launching
            val aliasPackages = mapOf(
                "youtube" to YOUTUBE_PACKAGE,
                "yt" to YOUTUBE_PACKAGE,
                "whatsapp" to "com.whatsapp",
                "instagram" to "com.instagram.android",
                "insta" to "com.instagram.android",
                "chrome" to "com.android.chrome",
                "browser" to "com.android.chrome",
                "maps" to "com.google.android.apps.maps",
                "google maps" to "com.google.android.apps.maps",
                "gmail" to "com.google.android.gm",
                "spotify" to "com.spotify.music",
                "telegram" to "org.telegram.messenger",
                "play store" to "com.android.vending",
                "settings" to "com.android.settings",
                "setting" to "com.android.settings",
                "calculator" to "com.google.android.calculator",
                "clock" to "com.google.android.deskclock",
                "camera" to "com.android.camera",
                "photos" to "com.google.android.apps.photos",
                "messages" to "com.google.android.apps.messaging",
                "phone" to "com.google.android.dialer"
            )

            aliasPackages[query]?.let { pkg ->
                val launch = pm.getLaunchIntentForPackage(pkg)
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launch)
                    return true
                }
            }

            if (query == "settings" || query == "setting") {
                val settingsIntent = Intent(Settings.ACTION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(settingsIntent)
                return true
            }

            // Query all launcher activities and fuzzy-match against display label or package name
            val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val activities = pm.queryIntentActivities(launcherIntent, 0)
            var bestMatchPackage: String? = null
            var bestScore = 0

            for (info in activities) {
                val label = info.loadLabel(pm)?.toString()?.trim()?.lowercase().orEmpty()
                val pkg = info.activityInfo.packageName
                val score = when {
                    label == query -> 100
                    label.startsWith(query) -> 80
                    label.contains(query) -> 60
                    query.contains(label) && label.length >= 3 -> 50
                    pkg.lowercase().contains(query) -> 35
                    else -> 0
                }
                if (score > bestScore) {
                    bestScore = score
                    bestMatchPackage = pkg
                }
            }

            if (bestMatchPackage != null) {
                val intent = pm.getLaunchIntentForPackage(bestMatchPackage)
                if (intent != null) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    return true
                }
            }
            return false
        }

        /**
         * Launches YouTube search for [query] and, if [NexusAccessibilityService] is connected,
         * arms the automatic first-video clicker so playback begins hands-free.
         */
        fun launchYouTubeSearchAndAutoPlay(context: Context, query: String): Boolean {
            val cleaned = sanitizeYouTubeQuery(query)
            if (cleaned.isEmpty()) return false

            val pm = context.packageManager
            val youtubeInstalled = try {
                pm.getLaunchIntentForPackage(YOUTUBE_PACKAGE) != null
            } catch (_: Exception) {
                false
            }

            // Arm the AccessibilityService auto-click watcher before launching YouTube
            instance?.armYouTubeAutoPlay(cleaned)

            return try {
                if (youtubeInstalled) {
                    val searchIntent = Intent(Intent.ACTION_SEARCH).apply {
                        setPackage(YOUTUBE_PACKAGE)
                        putExtra(SearchManager.QUERY, cleaned)
                        putExtra("query", cleaned)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    }
                    try {
                        context.startActivity(searchIntent)
                        true
                    } catch (_: Exception) {
                        val encoded = URLEncoder.encode(cleaned, "UTF-8")
                        val webFallback = Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("https://www.youtube.com/results?search_query=$encoded")
                        ).apply {
                            setPackage(YOUTUBE_PACKAGE)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(webFallback)
                        true
                    }
                } else {
                    val encoded = URLEncoder.encode(cleaned, "UTF-8")
                    val browserIntent = Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://www.youtube.com/results?search_query=$encoded")
                    ).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(browserIntent)
                    true
                }
            } catch (_: Exception) {
                false
            }
        }

        /**
         * Toggles the device Flashlight / Torch via [CameraManager.setTorchMode].
         * Requires ZERO runtime CAMERA permission on Android 6.0+.
         */
        fun toggleFlashlight(context: Context, enable: Boolean?): Pair<Boolean, String> {
            return try {
                val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
                    ?: return false to "Flashlight is not available on this device."
                val cameraId = cm.cameraIdList.firstOrNull { id ->
                    val chars = cm.getCameraCharacteristics(id)
                    val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                    val isBack = chars.get(CameraCharacteristics.LENS_FACING) ==
                        CameraCharacteristics.LENS_FACING_BACK
                    hasFlash && isBack
                } ?: cm.cameraIdList.firstOrNull { id ->
                    cm.getCameraCharacteristics(id)
                        .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                } ?: return false to "No flashlight hardware found on this device."

                val targetState = enable ?: !lastKnownTorchState
                cm.setTorchMode(cameraId, targetState)
                lastKnownTorchState = targetState
                val msg = if (targetState) "Flashlight turned ON" else "Flashlight turned OFF"
                true to msg
            } catch (_: Exception) {
                false to "Could not toggle flashlight right now."
            }
        }

        /**
         * Opens Wi-Fi, Bluetooth, or main Android Settings (zero permissions needed).
         */
        fun openSystemSettings(context: Context, target: String): Boolean {
            val action = when (target.trim().lowercase()) {
                "wifi", "wi-fi" -> Settings.ACTION_WIFI_SETTINGS
                "bluetooth", "bt" -> Settings.ACTION_BLUETOOTH_SETTINGS
                else -> Settings.ACTION_SETTINGS
            }
            return try {
                val intent = Intent(action).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            } catch (_: Exception) {
                false
            }
        }

        /**
         * Opens WhatsApp for [recipient] (phone number or contact name) with [message] and
         * arms [NexusAccessibilityService] to automatically complete typing & tapping Send.
         */
        fun launchWhatsAppAndAutoSend(
            context: Context,
            recipient: String,
            message: String
        ): Boolean {
            val cleanRecipient = recipient.trim()
            val cleanMessage = message.trim()
            if (cleanRecipient.isEmpty() || cleanMessage.isEmpty()) return false

            val pm = context.packageManager
            val waPkg = when {
                pm.getLaunchIntentForPackage(WHATSAPP_PACKAGE) != null -> WHATSAPP_PACKAGE
                pm.getLaunchIntentForPackage(WHATSAPP_BUSINESS_PACKAGE) != null -> WHATSAPP_BUSINESS_PACKAGE
                else -> return false
            }

            val strippedDigits = cleanRecipient.replace(Regex("[\\s()\\-+]"), "")
            val isPhoneNumber = strippedDigits.length >= 7 && strippedDigits.all { it.isDigit() }

            return try {
                if (isPhoneNumber) {
                    val encodedMsg = URLEncoder.encode(cleanMessage, "UTF-8")
                    val uri = Uri.parse("https://api.whatsapp.com/send?phone=$strippedDigits&text=$encodedMsg")
                    instance?.armWhatsAppDeepLinkSend(cleanRecipient, cleanMessage)
                    val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                        setPackage(waPkg)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    true
                } else {
                    instance?.armWhatsAppContactFlow(cleanRecipient, cleanMessage)
                    val launch = pm.getLaunchIntentForPackage(waPkg)?.apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    } ?: return false
                    context.startActivity(launch)
                    true
                }
            } catch (_: Exception) {
                false
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        AgentStateHub.setAccessibilityConnected(true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val now = System.currentTimeMillis()
        val pkg = event?.packageName?.toString().orEmpty()

        // 1. WhatsApp Hands-Free Auto-Send state machine
        if (waStage != WhatsAppStage.IDLE) {
            if (now > waDeadlineMs) {
                cancelWhatsAppFlow()
            } else if (pkg == WHATSAPP_PACKAGE || pkg == WHATSAPP_BUSINESS_PACKAGE) {
                if (now - waLastStepAtMs >= 450L) {
                    waLastStepAtMs = now
                    processWhatsAppStep()
                }
            }
        }

        // 2. YouTube Auto-Play state machine
        val activeQuery = pendingYouTubeQuery ?: return
        if (now > pendingYouTubeDeadlineMs) {
            cancelYouTubeAutoPlay()
            return
        }
        if (pkg != YOUTUBE_PACKAGE) return
        if (now - lastYouTubeAttemptAtMs < YOUTUBE_EVENT_DEBOUNCE_MS) return

        // Wait at least 1.1s from arming before reacting to events so search results can populate
        val armedAtMs = pendingYouTubeDeadlineMs - YOUTUBE_WATCH_TIMEOUT_MS
        if (now - armedAtMs < 1100L) return

        lastYouTubeAttemptAtMs = now
        attemptClickFirstYouTubeResult(activeQuery)
    }

    override fun onInterrupt() {
        cancelYouTubeAutoPlay()
        cancelWhatsAppFlow()
    }

    override fun onDestroy() {
        cancelYouTubeAutoPlay()
        cancelWhatsAppFlow()
        if (instance === this) {
            instance = null
        }
        AgentStateHub.setAccessibilityConnected(false)
        super.onDestroy()
    }

    /**
     * Arms a timed watcher that waits for YouTube search results to render,
     * skips channel headers & Shorts shelves, and automatically taps the first genuine video card.
     */
    fun armYouTubeAutoPlay(query: String) {
        cancelYouTubeAutoPlay()
        pendingYouTubeQuery = query
        pendingYouTubeDeadlineMs = System.currentTimeMillis() + YOUTUBE_WATCH_TIMEOUT_MS
        lastYouTubeAttemptAtMs = 0L
        youtubeScrollAttempts = 0

        val poller = object : Runnable {
            override fun run() {
                val activeQuery = pendingYouTubeQuery ?: return
                val now = System.currentTimeMillis()
                if (now > pendingYouTubeDeadlineMs) {
                    cancelYouTubeAutoPlay()
                    return
                }
                lastYouTubeAttemptAtMs = now
                val clicked = attemptClickFirstYouTubeResult(activeQuery)
                if (!clicked) {
                    mainHandler.postDelayed(this, 500L)
                }
            }
        }
        youtubePollRunnable = poller
        // Give YouTube ~1.5s to launch and load search results before first click attempt
        mainHandler.postDelayed(poller, 1500L)
    }

    private fun cancelYouTubeAutoPlay() {
        pendingYouTubeQuery = null
        pendingYouTubeDeadlineMs = 0L
        lastYouTubeAttemptAtMs = 0L
        youtubeScrollAttempts = 0
        youtubePollRunnable?.let { mainHandler.removeCallbacks(it) }
        youtubePollRunnable = null
    }

    // -------------------------------------------------------------------------
    // WhatsApp Hands-Free Auto-Send State Machine
    // -------------------------------------------------------------------------

    fun armWhatsAppDeepLinkSend(recipient: String, message: String) {
        cancelWhatsAppFlow()
        waTargetContact = recipient
        waMessageText = message
        waStage = WhatsAppStage.WAIT_DEEP_LINK_SEND
        waDeadlineMs = System.currentTimeMillis() + WHATSAPP_TIMEOUT_MS
        startWhatsAppPoller(initialDelayMs = 1100L)
    }

    fun armWhatsAppContactFlow(contactName: String, message: String) {
        cancelWhatsAppFlow()
        waTargetContact = contactName
        waMessageText = message
        waStage = WhatsAppStage.OPEN_SEARCH
        waDeadlineMs = System.currentTimeMillis() + WHATSAPP_TIMEOUT_MS
        startWhatsAppPoller(initialDelayMs = 1100L)
    }

    private fun startWhatsAppPoller(initialDelayMs: Long) {
        val poller = object : Runnable {
            override fun run() {
                if (waStage == WhatsAppStage.IDLE) return
                val now = System.currentTimeMillis()
                if (now > waDeadlineMs) {
                    cancelWhatsAppFlow()
                    return
                }
                waLastStepAtMs = now
                processWhatsAppStep()
                if (waStage != WhatsAppStage.IDLE) {
                    mainHandler.postDelayed(this, 650L)
                }
            }
        }
        waPollRunnable = poller
        mainHandler.postDelayed(poller, initialDelayMs)
    }

    private fun cancelWhatsAppFlow() {
        waStage = WhatsAppStage.IDLE
        waTargetContact = ""
        waMessageText = ""
        waDeadlineMs = 0L
        waLastStepAtMs = 0L
        waPollRunnable?.let { mainHandler.removeCallbacks(it) }
        waPollRunnable = null
    }

    private fun processWhatsAppStep() {
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString().orEmpty()
        if (pkg != WHATSAPP_PACKAGE && pkg != WHATSAPP_BUSINESS_PACKAGE) return

        val allNodes = collectNodes(root, maxNodes = 320)

        when (waStage) {
            WhatsAppStage.WAIT_DEEP_LINK_SEND -> {
                if (tryClickWhatsAppSendButton(allNodes)) {
                    val who = waTargetContact
                    cancelWhatsAppFlow()
                    AgentStateHub.updateLastActionSummary("Sent WhatsApp message to $who")
                }
            }

            WhatsAppStage.OPEN_SEARCH -> {
                // If WhatsApp search box is already open, jump directly to typing
                val searchInput = findWhatsAppSearchInput(allNodes)
                if (searchInput != null) {
                    waStage = WhatsAppStage.TYPE_CONTACT_QUERY
                    processWhatsAppStep()
                    return
                }
                val searchBtn = allNodes.firstOrNull { node ->
                    val id = node.viewIdResourceName?.lowercase().orEmpty()
                    val desc = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
                    val text = node.text?.toString()?.trim()?.lowercase().orEmpty()
                    id.contains("menuitem_search") ||
                        id.contains("my_search_bar") ||
                        id.contains("search_bar") ||
                        desc == "search" ||
                        text.startsWith("ask meta ai or search") ||
                        text == "search"
                }
                if (searchBtn != null) {
                    val target = findClickableAncestor(searchBtn) ?: searchBtn
                    if (clickNodeOrGesture(target)) {
                        waStage = WhatsAppStage.TYPE_CONTACT_QUERY
                    }
                }
            }

            WhatsAppStage.TYPE_CONTACT_QUERY -> {
                val searchInput = findWhatsAppSearchInput(allNodes) ?: return
                searchInput.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                searchInput.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                val args = Bundle().apply {
                    putCharSequence(
                        AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                        waTargetContact
                    )
                }
                if (searchInput.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
                    waStage = WhatsAppStage.SELECT_CONTACT_ROW
                }
            }

            WhatsAppStage.SELECT_CONTACT_ROW -> {
                val needle = waTargetContact.trim().lowercase()
                val screenH = resources.displayMetrics.heightPixels
                val bestContactNode = allNodes
                    .filter { node ->
                        if (node.isEditable) return@filter false
                        val bounds = Rect()
                        node.getBoundsInScreen(bounds)
                        if (bounds.top < (screenH * 0.14f).toInt() || bounds.top > (screenH * 0.85f).toInt()) {
                            return@filter false
                        }
                        val id = node.viewIdResourceName?.lowercase().orEmpty()
                        val txt = node.text?.toString()?.trim()?.lowercase().orEmpty()
                        val matchesName = txt == needle || txt.startsWith(needle) || txt.contains(needle)
                        matchesName && (id.contains("contact") || id.contains("conversations_row") || txt.length <= 45)
                    }
                    .sortedBy { node ->
                        val txt = node.text?.toString()?.trim()?.lowercase().orEmpty()
                        when {
                            txt == needle -> 0
                            txt.startsWith(needle) -> 1
                            else -> 2
                        }
                    }
                    .firstOrNull()

                if (bestContactNode != null) {
                    val clickable = findClickableAncestor(bestContactNode) ?: bestContactNode
                    if (clickNodeOrGesture(clickable)) {
                        waStage = WhatsAppStage.TYPE_AND_SEND
                    }
                }
            }

            WhatsAppStage.TYPE_AND_SEND -> {
                val messageInput = allNodes.firstOrNull { node ->
                    val id = node.viewIdResourceName?.lowercase().orEmpty()
                    node.isEditable && (id.contains("entry") || id.contains("message") || !id.contains("search"))
                } ?: return

                val currentText = messageInput.text?.toString()?.trim().orEmpty()
                if (!currentText.equals(waMessageText, ignoreCase = false)) {
                    messageInput.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                    messageInput.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    val args = Bundle().apply {
                        putCharSequence(
                            AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                            waMessageText
                        )
                    }
                    messageInput.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                    return
                }

                if (tryClickWhatsAppSendButton(allNodes)) {
                    val who = waTargetContact
                    cancelWhatsAppFlow()
                    AgentStateHub.updateLastActionSummary("Sent WhatsApp message to $who")
                }
            }

            WhatsAppStage.IDLE -> Unit
        }
    }

    private fun findWhatsAppSearchInput(allNodes: List<AccessibilityNodeInfo>): AccessibilityNodeInfo? {
        return allNodes.firstOrNull { node ->
            if (!node.isEditable) return@firstOrNull false
            val id = node.viewIdResourceName?.lowercase().orEmpty()
            val hint = node.hintText?.toString()?.lowercase().orEmpty()
            id.contains("search") || hint.contains("search") || hint.contains("ask meta ai")
        }
    }

    private fun tryClickWhatsAppSendButton(allNodes: List<AccessibilityNodeInfo>): Boolean {
        val sendNode = allNodes.firstOrNull { node ->
            val id = node.viewIdResourceName?.lowercase().orEmpty()
            val desc = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
            (id.endsWith(":id/send") || id.contains("/send") || desc == "send") &&
                !id.contains("voice") &&
                !desc.contains("voice")
        } ?: return false

        val target = findClickableAncestor(sendNode) ?: sendNode
        return clickNodeOrGesture(target)
    }

    private data class VideoCandidate(
        val score: Int,
        val top: Int,
        val node: AccessibilityNodeInfo,
        val bounds: Rect
    )

    private fun attemptClickFirstYouTubeResult(query: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val rootPkg = root.packageName?.toString().orEmpty()
        if (rootPkg != YOUTUBE_PACKAGE) return false

        val displayMetrics = resources.displayMetrics
        val screenH = displayMetrics.heightPixels
        val screenW = displayMetrics.widthPixels
        if (screenH <= 0 || screenW <= 0) return false

        val allNodes = collectNodes(root, maxNodes = 360)

        // Verify we are NOT already on an expanded full video watch screen.
        // Explicitly ignore minimized bottom mini-players (which sit near the bottom with small height).
        val expandedWatchPlayerVisible = allNodes.any { node ->
            val id = node.viewIdResourceName?.lowercase().orEmpty()
            val isWatchPlayerId = id.contains("watch_player") ||
                id.contains("player_control_play_pause") ||
                id.contains("watch_while_time_bar_view") ||
                (id.contains("player_view") && !id.contains("mini"))
            if (!isWatchPlayerId) return@any false
            val rect = Rect()
            node.getBoundsInScreen(rect)
            rect.height() >= (screenH * 0.20f).toInt() && rect.top < (screenH * 0.35f).toInt()
        }

        // Only treat expanded player as "already playing" after we've actually given search results
        // time to appear (avoid false abort if YouTube had a previous video open right before search).
        val elapsedMs = System.currentTimeMillis() - (pendingYouTubeDeadlineMs - YOUTUBE_WATCH_TIMEOUT_MS)
        if (expandedWatchPlayerVisible && elapsedMs > 2800L) {
            val hasSearchBar = allNodes.any { node ->
                val id = node.viewIdResourceName?.lowercase().orEmpty()
                id.contains("search_edit_text") || id.contains("search_query")
            }
            if (!hasSearchBar) {
                cancelYouTubeAutoPlay()
                return true
            }
        }

        val queryTokens = query.lowercase()
            .split(Regex("[^a-z0-9\\u0900-\\u097F]+"))
            .filter { it.length >= 2 }

        val candidates = mutableListOf<VideoCandidate>()
        val seenBounds = HashSet<String>()
        var sawChannelOrShortsOnly = false

        for (node in allNodes) {
            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            val width = bounds.width()
            val height = bounds.height()

            // Must be visibly positioned inside the main results viewport (below search bar & filter chips)
            if (bounds.top < (screenH * 0.14f).toInt() || bounds.top > (screenH * 0.86f).toInt()) {
                continue
            }
            if (bounds.bottom <= bounds.top || width < (screenW * 0.42f).toInt()) continue
            if (height < (screenH * 0.06f).toInt() || height > (screenH * 0.60f).toInt()) continue

            val viewId = node.viewIdResourceName?.lowercase().orEmpty()
            if (isChromeOrAdViewId(viewId)) continue

            // Resolve the clickable card/row container and gather its combined visible text
            val clickTarget = findVideoCardClickableTarget(node, screenW, screenH) ?: node
            val targetBounds = Rect()
            clickTarget.getBoundsInScreen(targetBounds)
            if (targetBounds.top < (screenH * 0.13f).toInt() ||
                targetBounds.width() < (screenW * 0.42f).toInt() ||
                targetBounds.height() < (screenH * 0.06f).toInt() ||
                targetBounds.height() > (screenH * 0.62f).toInt()
            ) {
                continue
            }

            // Skip overflow menu buttons on far right edge
            if (targetBounds.left > (screenW * 0.78f).toInt() && targetBounds.width() < (screenW * 0.25f).toInt()) {
                continue
            }

            val boundsKey = "${targetBounds.left},${targetBounds.top},${targetBounds.right},${targetBounds.bottom}"
            if (!seenBounds.add(boundsKey)) continue

            val cardText = collectCardSubtreeText(clickTarget, maxDepth = 4, maxNodes = 32)
            val lower = cardText.lowercase()
            val targetViewId = clickTarget.viewIdResourceName?.lowercase().orEmpty()

            if (isChromeOrAdViewId(targetViewId) || isAdOrSponsoredText(lower)) {
                continue
            }

            // Explicitly skip Channel Header cards (e.g., Artist Official Channel with Subscribe button)
            if (isChannelHeaderCard(lower, targetViewId, clickTarget)) {
                sawChannelOrShortsOnly = true
                continue
            }

            // Explicitly skip Shorts shelves & individual vertical Shorts cards
            if (isShortsCard(lower, targetViewId, targetBounds, clickTarget)) {
                sawChannelOrShortsOnly = true
                continue
            }

            // Calculate playable video confidence score
            val hasDuration = DURATION_REGEX.containsMatchIn(cardText) ||
                lower.contains("minutes") ||
                lower.contains("seconds") ||
                lower.contains("minute,") ||
                lower.contains("second") ||
                lower.contains("hours")

            val hasVideoMeta = lower.contains("views") ||
                lower.contains("view") ||
                lower.contains("ago") ||
                lower.contains("watching") ||
                lower.contains("play video") ||
                lower.contains("streamed")

            val hasVideoViewId = targetViewId.contains("video") ||
                targetViewId.contains("thumbnail") ||
                viewId.contains("video_title") ||
                viewId.contains("thumbnail") ||
                viewId.contains("video_info")

            var score = 0
            if (hasDuration) score += 80
            if (hasVideoMeta) score += 65
            if (hasVideoViewId) score += 55
            if (cardText.length >= 18 && targetBounds.height() >= (screenH * 0.11f).toInt()) {
                score += 25
            }

            // Reject items that have neither duration/video-metadata nor known video view IDs
            if (!hasDuration && !hasVideoMeta && !hasVideoViewId) {
                continue
            }

            // Slightly penalize mixes/playlists when a direct single video is available
            if (lower.contains("mix -") || lower.contains("full playlist") || lower.contains("view full playlist")) {
                score -= 30
            }

            val matchedTokens = queryTokens.count { token -> lower.contains(token) }
            score += matchedTokens * 22

            // Strong preference for the topmost playable video card in search results
            val verticalBonus = ((screenH - targetBounds.top) * 48 / max(1, screenH))
            score += verticalBonus

            if (score >= 75) {
                candidates.add(
                    VideoCandidate(
                        score = score,
                        top = targetBounds.top,
                        node = clickTarget,
                        bounds = targetBounds
                    )
                )
            }
        }

        if (candidates.isEmpty()) {
            // If top of viewport is filled only by a Channel Header + Shorts shelf, scroll down once
            if (sawChannelOrShortsOnly && youtubeScrollAttempts < 2 && elapsedMs > 2600L) {
                youtubeScrollAttempts++
                scrollScreen("down")
            }
            return false
        }

        // Prefer the highest-scoring playable video card; break close ties in favor of the higher-up card
        val bestCandidate = candidates
            .sortedWith(compareByDescending<VideoCandidate> { it.score }.thenBy { it.top })
            .first()

        val clicked = clickVideoCardSafely(bestCandidate.node, bestCandidate.bounds)
        if (clicked) {
            cancelYouTubeAutoPlay()
            AgentStateHub.updateLastActionSummary("Auto-playing \"$query\" on YouTube")
        }
        return clicked
    }

    private fun isChromeOrAdViewId(viewId: String): Boolean {
        if (viewId.isEmpty()) return false
        return viewId.contains("search") ||
            viewId.contains("chip") ||
            viewId.contains("filter") ||
            viewId.contains("bottom_bar") ||
            viewId.contains("pivot_bar") ||
            viewId.contains("mini_player") ||
            viewId.contains("floaty_bar") ||
            viewId.contains("overflow") ||
            viewId.contains("menu_button") ||
            viewId.contains("ad_badge") ||
            viewId.contains("promoted")
    }

    private fun isAdOrSponsoredText(lower: String): Boolean {
        return lower.contains("sponsored") ||
            lower.contains("ad ·") ||
            lower.contains("· ad") ||
            lower.contains("visit advertiser") ||
            lower.contains("search youtube") ||
            lower.contains("voice search") ||
            lower.contains("navigate up") ||
            lower.contains("filters")
    }

    private fun isChannelHeaderCard(
        lowerText: String,
        viewId: String,
        node: AccessibilityNodeInfo
    ): Boolean {
        if (viewId.contains("channel") || viewId.contains("subscribe") || viewId.contains("artist_header")) {
            return true
        }
        val hasDuration = DURATION_REGEX.containsMatchIn(lowerText) ||
            lowerText.contains("minutes") ||
            lowerText.contains("seconds")

        // Channel headers explicitly advertise subscribers / subscribe / go to channel without video duration
        val hasChannelKeywords = lowerText.contains("subscribers") ||
            lowerText.contains("subscriber") ||
            lowerText.contains("official artist channel") ||
            lowerText.contains("go to channel") ||
            lowerText.contains("view channel") ||
            (lowerText.contains("subscribe") && !hasDuration) ||
            (lowerText.contains("subscribed") && !hasDuration)

        if (hasChannelKeywords && !hasDuration) return true

        // Also inspect immediate descendant view IDs for a Subscribe button inside this card
        if (!hasDuration && hasDescendantMatching(node, maxNodes = 24) { child ->
                val cid = child.viewIdResourceName?.lowercase().orEmpty()
                val ctxt = "${child.text?.toString().orEmpty()} ${child.contentDescription?.toString().orEmpty()}".lowercase()
                cid.contains("subscribe") || ctxt.trim() == "subscribe" || ctxt.trim() == "subscribed"
            }
        ) {
            return true
        }
        return false
    }

    private fun isShortsCard(
        lowerText: String,
        viewId: String,
        bounds: Rect,
        node: AccessibilityNodeInfo
    ): Boolean {
        if (viewId.contains("reel") || viewId.contains("shorts") || viewId.contains("short_shelf")) {
            return true
        }
        if (lowerText.contains("shorts") ||
            lowerText.contains("play short") ||
            lowerText.contains("#short")
        ) {
            return true
        }
        // Check ancestors up to 3 levels for a Shorts shelf / horizontal reel RecyclerView
        var parent = node.parent
        var depth = 0
        while (parent != null && depth < 3) {
            val pid = parent.viewIdResourceName?.lowercase().orEmpty()
            val pdesc = "${parent.text?.toString().orEmpty()} ${parent.contentDescription?.toString().orEmpty()}".lowercase()
            if (pid.contains("reel") || pid.contains("shorts") || pdesc.contains("shorts")) {
                return true
            }
            parent = parent.parent
            depth++
        }
        // Tall narrow portrait tile is typically a Shorts card inside a carousel
        val isPortraitTile = bounds.height() > (bounds.width() * 1.28f)
        if (isPortraitTile && !DURATION_REGEX.containsMatchIn(lowerText)) {
            return true
        }
        return false
    }

    private fun findVideoCardClickableTarget(
        node: AccessibilityNodeInfo,
        screenW: Int,
        screenH: Int
    ): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 5) {
            val rect = Rect()
            current.getBoundsInScreen(rect)
            // Never climb up to the entire RecyclerView / full-screen container
            if (rect.height() > (screenH * 0.68f).toInt()) {
                break
            }
            if (current.isClickable && rect.width() >= (screenW * 0.40f).toInt()) {
                return current
            }
            current = current.parent
            depth++
        }
        return null
    }

    private fun collectCardSubtreeText(
        root: AccessibilityNodeInfo,
        maxDepth: Int,
        maxNodes: Int
    ): String {
        val sb = StringBuilder()
        val queue = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
        queue.add(root to 0)
        var visited = 0
        while (queue.isNotEmpty() && visited < maxNodes) {
            val (curr, depth) = queue.removeFirst()
            visited++
            val t = curr.text?.toString()?.trim().orEmpty()
            val d = curr.contentDescription?.toString()?.trim().orEmpty()
            if (t.isNotEmpty()) {
                if (sb.isNotEmpty()) sb.append(' ')
                sb.append(t)
            }
            if (d.isNotEmpty() && !d.equals(t, ignoreCase = true)) {
                if (sb.isNotEmpty()) sb.append(' ')
                sb.append(d)
            }
            if (depth < maxDepth) {
                val count = curr.childCount
                for (i in 0 until count) {
                    val child = curr.getChild(i)
                    if (child != null) {
                        queue.add(child to (depth + 1))
                    }
                }
            }
        }
        return sb.toString()
    }

    private fun hasDescendantMatching(
        root: AccessibilityNodeInfo,
        maxNodes: Int,
        predicate: (AccessibilityNodeInfo) -> Boolean
    ): Boolean {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < maxNodes) {
            val curr = queue.removeFirst()
            visited++
            if (curr !== root && predicate(curr)) return true
            for (i in 0 until curr.childCount) {
                curr.getChild(i)?.let { queue.add(it) }
            }
        }
        return false
    }

    /**
     * Clicks a YouTube video card safely — tapping the thumbnail/left-center area via gesture
     * if ACTION_CLICK isn't directly supported, so we never hit the right-side 3-dot menu button.
     */
    private fun clickVideoCardSafely(node: AccessibilityNodeInfo, bounds: Rect): Boolean {
        if (node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true
        }
        if (bounds.isEmpty) return false
        val screenW = resources.displayMetrics.widthPixels.toFloat()
        val screenH = resources.displayMetrics.heightPixels.toFloat()
        // Aim at ~38% across the card and ~42% down (directly on the video thumbnail / title)
        val tapX = (bounds.left + bounds.width() * 0.38f).coerceIn(2f, screenW - 2f)
        val tapY = (bounds.top + bounds.height() * 0.42f).coerceIn(2f, screenH - 2f)
        val path = Path().apply { moveTo(tapX, tapY) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 95L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    /**
     * Clicks a visible button, link, or UI element matching [targetText] (text or contentDescription).
     */
    fun clickByText(targetText: String): Boolean {
        val needle = targetText.trim().lowercase()
        if (needle.isEmpty()) return false

        val root = rootInActiveWindow ?: return false
        val allNodes = collectNodes(root, maxNodes = 320)

        var bestNode: AccessibilityNodeInfo? = null
        var bestScore = 0

        for (node in allNodes) {
            val text = node.text?.toString()?.trim()?.lowercase().orEmpty()
            val desc = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
            val score = when {
                text == needle || desc == needle -> 100
                text.startsWith(needle) || desc.startsWith(needle) -> 80
                text.contains(needle) || desc.contains(needle) -> 60
                needle.contains(text) && text.length >= 3 -> 45
                needle.contains(desc) && desc.length >= 3 -> 45
                else -> 0
            }
            if (score > bestScore) {
                bestScore = score
                bestNode = node
            }
        }

        val chosen = bestNode ?: return false
        val clickable = findClickableAncestor(chosen) ?: chosen
        return clickNodeOrGesture(clickable)
    }

    /**
     * Smoothly scrolls the active screen in the requested direction ("down", "up", "left", "right").
     */
    fun scrollScreen(direction: String): Boolean {
        val dir = direction.trim().lowercase()
        val dm = resources.displayMetrics
        val w = dm.widthPixels.toFloat()
        val h = dm.heightPixels.toFloat()

        val (startX, startY, endX, endY) = when (dir) {
            "up" -> listOf(w * 0.5f, h * 0.28f, w * 0.5f, h * 0.76f)
            "left" -> listOf(w * 0.22f, h * 0.5f, w * 0.80f, h * 0.5f)
            "right" -> listOf(w * 0.80f, h * 0.5f, w * 0.22f, h * 0.5f)
            else -> listOf(w * 0.5f, h * 0.76f, w * 0.5f, h * 0.26f) // default: scroll down
        }

        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 360L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    /**
     * Types [textToType] into the currently focused editable field (or first EditText on screen).
     */
    fun typeIntoActiveInput(textToType: String, submit: Boolean = false): Boolean {
        val root = rootInActiveWindow ?: return false
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        val target = if (focused != null && focused.isEditable) {
            focused
        } else {
            collectNodes(root, maxNodes = 260).firstOrNull { node ->
                node.isEditable || node.className?.toString()?.contains("EditText", ignoreCase = true) == true
            }
        } ?: return false

        target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        target.performAction(AccessibilityNodeInfo.ACTION_CLICK)

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, textToType)
        }
        val setOk = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (submit && setOk) {
            mainHandler.postDelayed({
                clickByText("Search") || clickByText("Send") || clickByText("Go")
            }, 350L)
        }
        return setOk
    }

    fun goBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)

    fun goHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    fun openRecents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)

    /**
     * Extracts a clean, concise summary of the visible UI tree on the user's current screen
     * so Gemini understands exact text, buttons, inputs, and app context alongside MediaProjection vision.
     */
    fun extractScreenContextText(maxChars: Int = 3500): String {
        val root = rootInActiveWindow ?: return ""
        val pkg = root.packageName?.toString().orEmpty()
        val lines = LinkedHashSet<String>()
        val allNodes = collectNodes(root, maxNodes = 220)

        for (node in allNodes) {
            val txt = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val label = when {
                txt.isNotEmpty() && desc.isNotEmpty() && !desc.equals(txt, ignoreCase = true) ->
                    "$txt ($desc)"
                txt.isNotEmpty() -> txt
                desc.isNotEmpty() -> desc
                else -> ""
            }
            if (label.isNotEmpty()) {
                val prefix = when {
                    node.isEditable -> "[Input] "
                    node.isClickable -> "[Button] "
                    else -> ""
                }
                lines.add("$prefix$label")
            }
            if (lines.size >= 75) break
        }

        if (lines.isEmpty()) return ""
        return buildString {
            appendLine("Active App Package: $pkg")
            appendLine("Visible Screen Elements:")
            for (line in lines) {
                if (length + line.length + 2 > maxChars) break
                appendLine("- $line")
            }
        }.trim()
    }

    private fun clickNodeOrGesture(node: AccessibilityNodeInfo): Boolean {
        if (node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true
        }
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (bounds.isEmpty) return false

        val cx = ((bounds.left + bounds.right) * 0.5f).coerceIn(1f, resources.displayMetrics.widthPixels - 1f)
        val cy = ((bounds.top + bounds.bottom) * 0.5f).coerceIn(1f, resources.displayMetrics.heightPixels - 1f)
        val path = Path().apply { moveTo(cx, cy) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 90L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    private fun findClickableAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 6) {
            if (current.isClickable) return current
            current = current.parent
            depth++
        }
        return null
    }

    private fun collectNodes(
        root: AccessibilityNodeInfo,
        maxNodes: Int = 240
    ): List<AccessibilityNodeInfo> {
        val result = ArrayList<AccessibilityNodeInfo>(min(maxNodes, 128))
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty() && result.size < maxNodes) {
            val current = queue.removeFirst()
            result.add(current)
            val count = current.childCount
            for (i in 0 until count) {
                val child = current.getChild(i)
                if (child != null) {
                    queue.add(child)
                }
            }
        }
        return result
    }
}
