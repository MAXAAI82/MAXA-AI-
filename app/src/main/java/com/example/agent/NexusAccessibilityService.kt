package com.example.agent

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.net.URLEncoder
import kotlin.math.max
import kotlin.math.min

/**
 * Jarvis Hands-Free Android UI Control & Screen Reading Accessibility Service.
 *
 * Capabilities:
 * - Reads structured active screen text & interactive UI elements for Gemini Vision/Context
 * - YouTube Auto-Search & Auto-Play (launches YouTube search, waits for results, clicks first video)
 * - Voice-driven clicking by visible text/description, directional scrolling, typing, Back/Home/Recents
 * - Launching any installed app by natural name
 */
class NexusAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var pendingYouTubeQuery: String? = null

    @Volatile
    private var pendingYouTubeDeadlineMs: Long = 0L

    private var youtubePollRunnable: Runnable? = null

    companion object {
        private const val YOUTUBE_PACKAGE = "com.google.android.youtube"

        @Volatile
        var instance: NexusAccessibilityService? = null
            private set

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
                val settingsIntent = Intent(android.provider.Settings.ACTION_SETTINGS).apply {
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
            val cleaned = query.trim()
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
                    // Use YouTube's ACTION_SEARCH intent to jump straight to search results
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
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        AgentStateHub.setAccessibilityConnected(true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val activeQuery = pendingYouTubeQuery ?: return
        val pkg = event?.packageName?.toString().orEmpty()
        if (System.currentTimeMillis() > pendingYouTubeDeadlineMs) {
            cancelYouTubeAutoPlay()
            return
        }
        if (pkg == YOUTUBE_PACKAGE) {
            attemptClickFirstYouTubeResult(activeQuery)
        }
    }

    override fun onInterrupt() {
        cancelYouTubeAutoPlay()
    }

    override fun onDestroy() {
        cancelYouTubeAutoPlay()
        if (instance === this) {
            instance = null
        }
        AgentStateHub.setAccessibilityConnected(false)
        super.onDestroy()
    }

    /**
     * Arms a timed watcher that waits for YouTube search results to render,
     * then automatically taps the first genuine video result.
     */
    fun armYouTubeAutoPlay(query: String) {
        cancelYouTubeAutoPlay()
        pendingYouTubeQuery = query
        pendingYouTubeDeadlineMs = System.currentTimeMillis() + 7500L

        val poller = object : Runnable {
            override fun run() {
                val activeQuery = pendingYouTubeQuery ?: return
                if (System.currentTimeMillis() > pendingYouTubeDeadlineMs) {
                    cancelYouTubeAutoPlay()
                    return
                }
                val clicked = attemptClickFirstYouTubeResult(activeQuery)
                if (!clicked) {
                    mainHandler.postDelayed(this, 550L)
                }
            }
        }
        youtubePollRunnable = poller
        // Give YouTube ~1.3s to open and populate search results before first click attempt
        mainHandler.postDelayed(poller, 1300L)
    }

    private fun cancelYouTubeAutoPlay() {
        pendingYouTubeQuery = null
        pendingYouTubeDeadlineMs = 0L
        youtubePollRunnable?.let { mainHandler.removeCallbacks(it) }
        youtubePollRunnable = null
    }

    private fun attemptClickFirstYouTubeResult(query: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val rootPkg = root.packageName?.toString().orEmpty()
        if (rootPkg != YOUTUBE_PACKAGE) return false

        val displayMetrics = resources.displayMetrics
        val screenH = displayMetrics.heightPixels
        val screenW = displayMetrics.widthPixels

        // If already on the video watch/player screen, stop waiting
        val alreadyPlaying = findNodes(root, maxNodes = 160) { node ->
            val id = node.viewIdResourceName?.lowercase().orEmpty()
            id.contains("player_view") || id.contains("watch_player") || id.contains("player_control_play_pause")
        }.isNotEmpty()
        if (alreadyPlaying) {
            cancelYouTubeAutoPlay()
            return true
        }

        val queryTokens = query.lowercase()
            .split(Regex("\\s+"))
            .filter { it.length >= 3 }

        val candidates = mutableListOf<Pair<Int, AccessibilityNodeInfo>>()
        val allNodes = collectNodes(root, maxNodes = 260)

        for (node in allNodes) {
            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            val width = bounds.width()
            val height = bounds.height()

            // Must be visibly positioned inside the main results viewport (below search bar & filter chips)
            if (bounds.top < (screenH * 0.16f).toInt() || bounds.top > (screenH * 0.80f).toInt()) {
                continue
            }
            if (width < (screenW * 0.35f).toInt() || height < 50) continue

            val viewId = node.viewIdResourceName?.lowercase().orEmpty()
            val text = node.text?.toString().orEmpty()
            val desc = node.contentDescription?.toString().orEmpty()
            val combined = "$text $desc".trim()
            val lower = combined.lowercase()

            // Skip ads, sponsored tiles, search boxes, shorts shelves, and navigation chrome
            if (lower.contains("sponsored") ||
                lower.contains("ad ·") ||
                lower.contains("visit advertiser") ||
                lower.contains("search youtube") ||
                viewId.contains("search") ||
                viewId.contains("chip") ||
                viewId.contains("bottom_bar")
            ) {
                continue
            }

            var score = 0
            if (viewId.contains("video_title") || viewId.contains("thumbnail") || viewId.contains("video_info")) {
                score += 65
            }
            if (desc.contains("views", ignoreCase = true) ||
                desc.contains("minutes", ignoreCase = true) ||
                desc.contains("seconds", ignoreCase = true) ||
                desc.contains("ago", ignoreCase = true) ||
                desc.contains("play video", ignoreCase = true)
            ) {
                score += 55
            }
            if (combined.length >= 16 && height >= (screenH * 0.08f).toInt()) {
                score += 25
            }
            // Boost if title/description contains tokens from the requested song/video
            val matchedTokens = queryTokens.count { token -> lower.contains(token) }
            score += matchedTokens * 18

            // Prefer items higher up in the results list
            val verticalBonus = ((screenH - bounds.top) * 20 / max(1, screenH))
            score += verticalBonus

            if (score >= 60) {
                val clickTarget = findClickableAncestor(node) ?: node
                candidates.add(score to clickTarget)
            }
        }

        val bestTarget = candidates.maxByOrNull { it.first }?.second ?: return false
        val clicked = clickNodeOrGesture(bestTarget)
        if (clicked) {
            cancelYouTubeAutoPlay()
            AgentStateHub.updateLastActionSummary("Auto-playing \"$query\" on YouTube")
        }
        return clicked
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

    private fun findNodes(
        root: AccessibilityNodeInfo,
        maxNodes: Int,
        predicate: (AccessibilityNodeInfo) -> Boolean
    ): List<AccessibilityNodeInfo> {
        return collectNodes(root, maxNodes).filter(predicate)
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
