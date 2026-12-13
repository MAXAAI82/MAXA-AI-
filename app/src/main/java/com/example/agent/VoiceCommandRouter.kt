package com.example.agent

import android.content.Context
import org.json.JSONObject

sealed interface AgentAction {
    data class PlayYouTube(val query: String) : AgentAction
    data class ReadScreen(val question: String = "") : AgentAction
    data class ClickText(val target: String) : AgentAction
    data class Scroll(val direction: String) : AgentAction
    data class TypeText(val text: String, val submit: Boolean = false) : AgentAction
    data object GoBack : AgentAction
    data object GoHome : AgentAction
    data class OpenApp(val app: String) : AgentAction
    data class SendWhatsApp(val recipient: String, val message: String) : AgentAction
    data class ToggleFlashlight(val enabled: Boolean?) : AgentAction
    data class OpenSystemSettings(val target: String) : AgentAction
}

data class ExtractedMemoryFact(
    val category: String,
    val fact: String
)

data class ParsedAgentReply(
    val spokenText: String,
    val actions: List<AgentAction>,
    val memories: List<ExtractedMemoryFact> = emptyList()
)

data class ActionExecutionResult(
    val executed: Boolean,
    val summary: String,
    val needsAccessibility: Boolean = false,
    val pendingYouTubeQuery: String? = null
)

/**
 * Voice Command Router, Structured Action Parser & Personal Memory Extractor for MAXA AI.
 *
 * Instructs Gemini to output compact JSON action tags and optional personal memory tags
 * alongside its warm human-like reply, strips all tags cleanly before TTS / UI display,
 * and executes real Android system actions via [NexusAccessibilityService] and Android Intents.
 */
object VoiceCommandRouter {

    const val JARVIS_ACTION_DIRECTIVE =
        "ANDROID SYSTEM AGENT CAPABILITIES (MAXA PRO MODE):\n" +
            "You can control the user's Android phone hands-free whenever they explicitly ask you to perform a device action. " +
            "When the user asks for one of the actions below, reply warmly and naturally in their language (Hindi, Hinglish, or English) in 1-2 short sentences AND append ONE compact JSON tag at the very end wrapped inside <NEXUS_ACTION>...</NEXUS_ACTION>:\n" +
            "- Play song/video on YouTube (put ONLY the clean song/artist/video title in query, e.g. \"Sidhu Moose Wala song\" or \"Kesariya\"): <NEXUS_ACTION>{\"action\":\"PLAY_YOUTUBE\",\"query\":\"clean song or video title\"}</NEXUS_ACTION>\n" +
            "- Open any installed Android app by name (e.g. Instagram, WhatsApp, Chrome, Maps, Spotify): <NEXUS_ACTION>{\"action\":\"OPEN_APP\",\"app\":\"app name\"}</NEXUS_ACTION>\n" +
            "- Send a WhatsApp message hands-free to a contact name or phone number: <NEXUS_ACTION>{\"action\":\"SEND_WHATSAPP\",\"recipient\":\"contact name or phone number\",\"message\":\"exact message text\"}</NEXUS_ACTION>\n" +
            "- Toggle phone Flashlight / Torch ON or OFF: <NEXUS_ACTION>{\"action\":\"TOGGLE_FLASHLIGHT\",\"enabled\":true}</NEXUS_ACTION> (use false to turn off)\n" +
            "- Open Wi-Fi Settings: <NEXUS_ACTION>{\"action\":\"OPEN_WIFI_SETTINGS\"}</NEXUS_ACTION>\n" +
            "- Open Bluetooth Settings: <NEXUS_ACTION>{\"action\":\"OPEN_BLUETOOTH_SETTINGS\"}</NEXUS_ACTION>\n" +
            "- Tap/click a button or text on screen: <NEXUS_ACTION>{\"action\":\"CLICK_TEXT\",\"target\":\"button or text label\"}</NEXUS_ACTION>\n" +
            "- Scroll screen (down, up, left, right): <NEXUS_ACTION>{\"action\":\"SCROLL\",\"direction\":\"down\"}</NEXUS_ACTION>\n" +
            "- Type text into active search bar/input: <NEXUS_ACTION>{\"action\":\"TYPE_TEXT\",\"text\":\"text to type\",\"submit\":true}</NEXUS_ACTION>\n" +
            "- Navigate Back or Home: <NEXUS_ACTION>{\"action\":\"GO_BACK\"}</NEXUS_ACTION> or <NEXUS_ACTION>{\"action\":\"GO_HOME\"}</NEXUS_ACTION>\n" +
            "- Read/analyze the user's current screen if no screenshot was attached yet: <NEXUS_ACTION>{\"action\":\"READ_SCREEN\"}</NEXUS_ACTION>\n" +
            "\n" +
            "PERSISTENT PERSONAL MEMORY:\n" +
            "Whenever the user shares a lasting personal fact about themselves (their name, preferences, favorite games/music, profession/study, personal goals, or explicitly asks you to remember something), ALSO append a compact memory tag at the end:\n" +
            "<MAXA_MEMORY>{\"category\":\"name|preference|goal|fact\",\"fact\":\"Concise personal fact (max 140 chars)\"}</MAXA_MEMORY>\n" +
            "RULES: Only output <NEXUS_ACTION> when the user genuinely wants that device action executed. Only output <MAXA_MEMORY> for genuine lasting user facts (never for one-off commands or questions). Never mention JSON, XML, or tags in your spoken reply. If a live screen screenshot or visible UI tree is already attached to the user's prompt, answer their question directly using what you see without emitting READ_SCREEN."

    private val taggedActionRegex = Regex(
        "<NEXUS_ACTION>\\s*(\\{[\\s\\S]*?\\})\\s*</NEXUS_ACTION>",
        RegexOption.IGNORE_CASE
    )

    private val taggedMemoryRegex = Regex(
        "<MAXA_MEMORY>\\s*(\\{[\\s\\S]*?\\})\\s*</MAXA_MEMORY>",
        RegexOption.IGNORE_CASE
    )

    private val fencedJsonActionRegex = Regex(
        "```(?:json)?\\s*(\\{\\s*\"action\"[\\s\\S]*?\\})\\s*```",
        RegexOption.IGNORE_CASE
    )

    private val bareJsonActionRegex = Regex(
        "\\{\\s*\"action\"\\s*:\\s*\"[A-Z_]+\"[^{}]*\\}",
        RegexOption.IGNORE_CASE
    )

    /**
     * Proactively detects Hindi, Hinglish, and English queries asking MAXA AI to look at,
     * read, solve, or explain what is currently displayed on the user's phone screen.
     */
    fun isScreenVisionQuery(rawInput: String): Boolean {
        val lower = rawInput.trim().lowercase()
        if (lower.isEmpty()) return false

        val screenPatterns = listOf(
            "meri screen",
            "mere screen",
            "screen par kya",
            "screen pe kya",
            "screen mein kya",
            "screen me kya",
            "screen dekho",
            "screen dekh kar",
            "screen dekhkar",
            "screen dekh ke",
            "screen dekhke",
            "screen batao",
            "screen read",
            "read my screen",
            "read the screen",
            "see my screen",
            "look at my screen",
            "look at screen",
            "analyze my screen",
            "analyse my screen",
            "ask about screen",
            "what is on my screen",
            "what's on my screen",
            "whats on my screen",
            "what is on screen",
            "what's on screen",
            "whats on screen",
            "yeh solve karo",
            "ye solve karo",
            "isko solve karo",
            "is question ko solve",
            "solve this on screen",
            "solve this",
            "is page ko samjhao",
            "is page ko explain",
            "explain this page",
            "explain this screen",
            "summarize this page",
            "summarize this screen",
            "kya dikh raha hai",
            "kya likha hai",
            "what does this say",
            "translate this screen",
            "translate this page"
        )
        return screenPatterns.any { lower.contains(it) }
    }

    /**
     * Fallback detector for direct Hindi/Hinglish/English device commands in case Gemini
     * replies conversationally without attaching a <NEXUS_ACTION> tag.
     */
    fun detectDirectDeviceAction(rawInput: String): AgentAction? {
        val text = rawInput.trim()
        val lower = text.lowercase()
        if (lower.length < 3) return null

        // 1. Flashlight / Torch ON / OFF
        if (lower.contains("flashlight") || lower.contains("flash light") || lower.contains("torch")) {
            return when {
                lower.contains("off") || lower.contains("band") || lower.contains("close") || lower.contains("bujha") ->
                    AgentAction.ToggleFlashlight(false)
                lower.contains("on") || lower.contains("jala") || lower.contains("chalu") || lower.contains("start") || lower.contains("open") ->
                    AgentAction.ToggleFlashlight(true)
                else -> AgentAction.ToggleFlashlight(null)
            }
        }

        // 2. Wi-Fi & Bluetooth Settings
        if ((lower.contains("wifi") || lower.contains("wi-fi")) &&
            (lower.contains("setting") || lower.contains("open") || lower.contains("khol") || lower.contains("on") || lower.contains("off"))
        ) {
            return AgentAction.OpenSystemSettings("wifi")
        }
        if (lower.contains("bluetooth") &&
            (lower.contains("setting") || lower.contains("open") || lower.contains("khol") || lower.contains("on") || lower.contains("off"))
        ) {
            return AgentAction.OpenSystemSettings("bluetooth")
        }

        // 3. Hands-Free WhatsApp Message
        detectDirectWhatsAppIntent(text)?.let { return it }

        // 4. YouTube Play
        detectDirectYouTubePlayIntent(text)?.let { return it }

        // 5. Navigation & Scrolling
        when {
            lower == "go back" || lower == "back jao" || lower == "peeche jao" || lower == "piche jao" ->
                return AgentAction.GoBack
            lower == "go home" || lower == "home screen" || lower == "home screen pe jao" || lower == "home jao" ->
                return AgentAction.GoHome
            lower == "scroll down" || lower.contains("neeche scroll") || lower.contains("niche scroll") ->
                return AgentAction.Scroll("down")
            lower == "scroll up" || lower.contains("upar scroll") ->
                return AgentAction.Scroll("up")
        }

        // 6. Direct Open App (e.g., "Instagram kholo", "WhatsApp kholo", "Chrome kholo", "open Instagram")
        detectDirectOpenAppIntent(text)?.let { return it }

        return null
    }

    private fun detectDirectWhatsAppIntent(text: String): AgentAction.SendWhatsApp? {
        // English: "send whatsapp message to Rahul saying hello brother"
        val engRegex = Regex(
            "(?:send\\s+(?:a\\s+)?)?whatsapp\\s+(?:message\\s+)?to\\s+([a-zA-Z0-9+ ._'-]{2,32})\\s+(?:saying|that|message|:)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        )
        engRegex.find(text)?.let { m ->
            val recipient = m.groupValues[1].trim()
            val msg = m.groupValues[2].trim()
            if (recipient.isNotEmpty() && msg.isNotEmpty()) {
                return AgentAction.SendWhatsApp(recipient, msg)
            }
        }

        // Hinglish: "WhatsApp par/pe Rahul ko 'hello' bhej do" / "Rahul ko whatsapp par hello bhej do"
        val hinglish1 = Regex(
            "whatsapp\\s+(?:par|pe|mein|me)\\s+([a-zA-Z0-9+ ._'-]{2,32})\\s+ko\\s+(.+?)\\s+(?:message\\s+)?(?:bhej\\s*do|bhejo|send\\s*karo|send\\s*kar\\s*do)$",
            RegexOption.IGNORE_CASE
        )
        hinglish1.find(text)?.let { m ->
            val recipient = m.groupValues[1].trim()
            val msg = m.groupValues[2].trim().trim('"', '\'')
            if (recipient.isNotEmpty() && msg.isNotEmpty()) {
                return AgentAction.SendWhatsApp(recipient, msg)
            }
        }

        val hinglish2 = Regex(
            "^([a-zA-Z0-9+ ._'-]{2,32})\\s+ko\\s+whatsapp\\s+(?:par|pe|mein|me)?\\s*(.+?)\\s+(?:message\\s+)?(?:bhej\\s*do|bhejo|send\\s*karo|send\\s*kar\\s*do)$",
            RegexOption.IGNORE_CASE
        )
        hinglish2.find(text)?.let { m ->
            val recipient = m.groupValues[1].trim()
            val msg = m.groupValues[2].trim().trim('"', '\'')
            if (recipient.isNotEmpty() && msg.isNotEmpty()) {
                return AgentAction.SendWhatsApp(recipient, msg)
            }
        }
        return null
    }

    private fun detectDirectOpenAppIntent(text: String): AgentAction.OpenApp? {
        val hinglishOpen = Regex(
            "^([a-zA-Z0-9 ]{2,26})\\s+(?:app\\s+)?(?:kholo|khol\\s*do|open\\s*karo|open\\s*kar\\s*do|chalu\\s*karo)$",
            RegexOption.IGNORE_CASE
        )
        hinglishOpen.find(text)?.groupValues?.getOrNull(1)?.trim()?.let { appName ->
            val l = appName.lowercase()
            if (!l.contains("wifi") && !l.contains("bluetooth") && !l.contains("screen")) {
                return AgentAction.OpenApp(appName)
            }
        }

        val englishOpen = Regex(
            "^(?:please\\s+)?(?:open|launch|start)\\s+(?:the\\s+)?([a-zA-Z0-9 ]{2,26})(?:\\s+app)?$",
            RegexOption.IGNORE_CASE
        )
        englishOpen.find(text)?.groupValues?.getOrNull(1)?.trim()?.let { appName ->
            val l = appName.lowercase()
            if (!l.contains("wifi") && !l.contains("bluetooth") && !l.contains("flashlight") && !l.contains("torch")) {
                return AgentAction.OpenApp(appName)
            }
        }
        return null
    }

    /**
     * Fallback detector for direct Hindi/Hinglish/English YouTube music/video play requests
     * in case Gemini replies conversationally without attaching a <NEXUS_ACTION> tag.
     */
    fun detectDirectYouTubePlayIntent(rawInput: String): AgentAction.PlayYouTube? {
        val text = rawInput.trim()
        val lower = text.lowercase()
        if (lower.length < 4) return null

        val explicitYouTube = Regex(
            "(?:youtube\\s+(?:par|pe|mein|me)|on\\s+youtube)\\s+(.+?)(?:\\s+(?:chala\\s*do|chalao|baja\\s*do|bajao|play\\s*karo|play\\s*kar\\s*do|sunao))?$",
            RegexOption.IGNORE_CASE
        )
        explicitYouTube.find(text)?.groupValues?.getOrNull(1)?.let { match ->
            val cleaned = NexusAccessibilityService.sanitizeYouTubeQuery(match)
            if (cleaned.length >= 2) return AgentAction.PlayYouTube(cleaned)
        }

        val playOnYouTube = Regex(
            "^(?:please\\s+)?(?:play|chala\\s*do|chalao|baja\\s*do|sunao)\\s+(.+?)\\s+(?:on\\s+youtube|youtube\\s+(?:par|pe|mein|me))$",
            RegexOption.IGNORE_CASE
        )
        playOnYouTube.find(text)?.groupValues?.getOrNull(1)?.let { match ->
            val cleaned = NexusAccessibilityService.sanitizeYouTubeQuery(match)
            if (cleaned.length >= 2) return AgentAction.PlayYouTube(cleaned)
        }

        val hinglishSongPlay = Regex(
            "^(.+?)\\s+(?:ka\\s+gana|ka\\s+gaana|ka\\s+song|ke\\s+gane|ke\\s+gaane|song|gana|gaana|video)\\s+(?:chala\\s*do|chalao|baja\\s*do|bajao|sunao|play\\s*karo|play\\s*kar\\s*do|laga\\s*do)$",
            RegexOption.IGNORE_CASE
        )
        hinglishSongPlay.find(text)?.groupValues?.getOrNull(1)?.let { match ->
            val cleaned = NexusAccessibilityService.sanitizeYouTubeQuery(match)
            if (cleaned.length >= 2) return AgentAction.PlayYouTube("$cleaned song")
        }

        val directPlaySong = Regex(
            "^(?:play|baja\\s*do|chala\\s*do|sunao)\\s+(?:song|gana|gaana|music|video)?\\s*(.+)$",
            RegexOption.IGNORE_CASE
        )
        if (lower.contains("song") || lower.contains("gana") || lower.contains("gaana") ||
            lower.contains("music") || lower.contains("youtube")
        ) {
            directPlaySong.find(text)?.groupValues?.getOrNull(1)?.let { match ->
                val cleaned = NexusAccessibilityService.sanitizeYouTubeQuery(match)
                if (cleaned.length >= 2) return AgentAction.PlayYouTube(cleaned)
            }
        }

        return null
    }

    /**
     * Heuristic fallback extractor for explicit user memory statements (name, remember that, yaad rakhna).
     */
    fun detectExplicitUserMemory(rawInput: String): ExtractedMemoryFact? {
        val text = rawInput.trim()
        if (text.length < 5 || text.length > 260) return null

        val nameRegex = Regex(
            "(?:my\\s+name\\s+is|mera\\s+naam|call\\s+me|mujhe\\s+bulao)\\s+([a-zA-Z\\u0900-\\u097F][a-zA-Z\\u0900-\\u097F .-]{1,30}?)(?:\\s+hai\\b|[.,!?]|$)",
            RegexOption.IGNORE_CASE
        )
        nameRegex.find(text)?.groupValues?.getOrNull(1)?.trim()?.let { name ->
            if (name.length in 2..30 && !name.equals("kya", ignoreCase = true)) {
                return ExtractedMemoryFact(category = "name", fact = "User's name is $name")
            }
        }

        val rememberRegex = Regex(
            "(?:remember\\s+that|please\\s+remember|yaad\\s+rakhna\\s+(?:ki\\s+)?|yaad\\s+rakho\\s+(?:ki\\s+)?)(.{5,180})",
            RegexOption.IGNORE_CASE
        )
        rememberRegex.find(text)?.groupValues?.getOrNull(1)?.trim()?.let { note ->
            val clean = note.trimEnd('.', '!', '?')
            if (clean.length >= 5) {
                return ExtractedMemoryFact(category = "fact", fact = clean)
            }
        }

        return null
    }

    /**
     * Parses Gemini's raw reply, extracting any structured JSON actions and personal memory tags
     * while producing spotless, human-ready spoken/chat text with all tags removed.
     */
    fun parseReply(rawText: String): ParsedAgentReply {
        val actions = mutableListOf<AgentAction>()
        val memories = mutableListOf<ExtractedMemoryFact>()
        var cleaned = rawText

        // Extract and strip <MAXA_MEMORY> tags first
        taggedMemoryRegex.findAll(cleaned).forEach { match ->
            val jsonCandidate = match.groupValues.getOrNull(1)?.trim().orEmpty()
            parseSingleMemoryJson(jsonCandidate)?.let { memories.add(it) }
        }
        cleaned = taggedMemoryRegex.replace(cleaned, " ")

        fun extractMatches(regex: Regex, groupIndex: Int) {
            regex.findAll(cleaned).forEach { match ->
                val jsonCandidate = match.groupValues.getOrNull(groupIndex)?.trim().orEmpty()
                parseSingleActionJson(jsonCandidate)?.let { actions.add(it) }
            }
            cleaned = regex.replace(cleaned, " ")
        }

        extractMatches(taggedActionRegex, 1)
        extractMatches(fencedJsonActionRegex, 1)
        extractMatches(bareJsonActionRegex, 0)

        // Strip any <MAXA_GENERATE_IMAGE> tags (complete or partial during SSE streaming)
        cleaned = ImageIntentRouter.stripImageTag(cleaned)

        // Also strip any incomplete trailing tag during SSE streaming so raw tags never flash on screen
        cleaned = cleaned
            .replace(Regex("<(?:NEXUS_ACTION|MAXA_MEMORY|MAXA_GENERATE_IMAGE)[\\s\\S]*$", RegexOption.IGNORE_CASE), "")

        val finalText = cleaned
            .replace(Regex("[ \\t]{2,}"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()

        return ParsedAgentReply(
            spokenText = finalText,
            actions = actions.distinct(),
            memories = memories.distinct()
        )
    }

    private fun parseSingleMemoryJson(jsonString: String): ExtractedMemoryFact? {
        if (jsonString.isBlank()) return null
        return try {
            val obj = JSONObject(jsonString)
            val fact = obj.optString("fact").trim().take(280)
            if (fact.length < 3) return null
            val rawCategory = obj.optString("category", "fact").trim().lowercase()
            val category = when (rawCategory) {
                "name", "preference", "goal", "fact" -> rawCategory
                else -> "fact"
            }
            ExtractedMemoryFact(category = category, fact = fact)
        } catch (_: Exception) {
            null
        }
    }

    private fun parseSingleActionJson(jsonString: String): AgentAction? {
        if (jsonString.isBlank()) return null
        return try {
            val obj = JSONObject(jsonString)
            when (obj.optString("action", "").trim().uppercase()) {
                "PLAY_YOUTUBE" -> {
                    val query = obj.optString("query").ifBlank { obj.optString("target") }.trim()
                    val cleanQuery = NexusAccessibilityService.sanitizeYouTubeQuery(query)
                    if (cleanQuery.isNotEmpty()) AgentAction.PlayYouTube(cleanQuery) else null
                }

                "READ_SCREEN" -> AgentAction.ReadScreen(obj.optString("question", "").trim())

                "CLICK_TEXT" -> {
                    val target = obj.optString("target").ifBlank { obj.optString("text") }.trim()
                    if (target.isNotEmpty()) AgentAction.ClickText(target) else null
                }

                "SCROLL" -> {
                    val dir = obj.optString("direction", "down").trim().lowercase()
                    AgentAction.Scroll(dir)
                }

                "TYPE_TEXT" -> {
                    val text = obj.optString("text").ifBlank { obj.optString("query") }.trim()
                    val submit = obj.optBoolean("submit", false)
                    if (text.isNotEmpty()) AgentAction.TypeText(text, submit) else null
                }

                "GO_BACK", "BACK" -> AgentAction.GoBack

                "GO_HOME", "HOME" -> AgentAction.GoHome

                "OPEN_APP" -> {
                    val app = obj.optString("app").ifBlank { obj.optString("target") }.trim()
                    if (app.isNotEmpty()) AgentAction.OpenApp(app) else null
                }

                "SEND_WHATSAPP" -> {
                    val recipient = obj.optString("recipient")
                        .ifBlank { obj.optString("contact") }
                        .ifBlank { obj.optString("to") }
                        .trim()
                    val message = obj.optString("message")
                        .ifBlank { obj.optString("text") }
                        .trim()
                    if (recipient.isNotEmpty() && message.isNotEmpty()) {
                        AgentAction.SendWhatsApp(recipient, message)
                    } else null
                }

                "TOGGLE_FLASHLIGHT", "FLASHLIGHT" -> {
                    val enabled = if (obj.has("enabled")) obj.optBoolean("enabled") else null
                    AgentAction.ToggleFlashlight(enabled)
                }

                "OPEN_WIFI_SETTINGS", "WIFI_SETTINGS" -> AgentAction.OpenSystemSettings("wifi")

                "OPEN_BLUETOOTH_SETTINGS", "BLUETOOTH_SETTINGS" -> AgentAction.OpenSystemSettings("bluetooth")

                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Executes a parsed [AgentAction] on the Android device using [NexusAccessibilityService]
     * and Android Intents.
     */
    fun executeAction(
        context: Context,
        action: AgentAction,
        requireAccessibilityForYouTubeAutoPlay: Boolean = false
    ): ActionExecutionResult {
        val accessibility = NexusAccessibilityService.instance

        return when (action) {
            is AgentAction.PlayYouTube -> {
                val cleanQuery = NexusAccessibilityService.sanitizeYouTubeQuery(action.query)
                if (accessibility == null && requireAccessibilityForYouTubeAutoPlay) {
                    val msg = "Enable MAXA AI Accessibility to auto-play \"$cleanQuery\" on YouTube hands-free."
                    AgentStateHub.updateLastActionSummary(msg)
                    return ActionExecutionResult(
                        executed = false,
                        summary = msg,
                        needsAccessibility = true,
                        pendingYouTubeQuery = cleanQuery
                    )
                }

                val launched = NexusAccessibilityService.launchYouTubeSearchAndAutoPlay(context, cleanQuery)
                if (launched) {
                    val msg = if (accessibility != null) {
                        "Playing \"$cleanQuery\" on YouTube"
                    } else {
                        "Opened YouTube search for \"$cleanQuery\" (enable Accessibility for auto-play)"
                    }
                    AgentStateHub.updateLastActionSummary(msg)
                    ActionExecutionResult(
                        executed = true,
                        summary = msg,
                        needsAccessibility = accessibility == null,
                        pendingYouTubeQuery = if (accessibility == null) cleanQuery else null
                    )
                } else {
                    ActionExecutionResult(false, "Couldn't open YouTube on this device.")
                }
            }

            is AgentAction.OpenApp -> {
                val opened = NexusAccessibilityService.openAppByName(context, action.app)
                val msg = if (opened) "Opened ${action.app}" else "Couldn't find app \"${action.app}\""
                AgentStateHub.updateLastActionSummary(msg)
                ActionExecutionResult(opened, msg)
            }

            is AgentAction.SendWhatsApp -> {
                val isPhone = action.recipient.replace(Regex("[\\s()\\-+]"), "").let { digits ->
                    digits.length >= 7 && digits.all { it.isDigit() }
                }
                if (accessibility == null && !isPhone) {
                    val msg = "Enable MAXA AI Accessibility to search \"${action.recipient}\" and auto-send WhatsApp messages hands-free."
                    AgentStateHub.updateLastActionSummary(msg)
                    return ActionExecutionResult(
                        executed = false,
                        summary = msg,
                        needsAccessibility = true
                    )
                }
                val launched = NexusAccessibilityService.launchWhatsAppAndAutoSend(
                    context = context,
                    recipient = action.recipient,
                    message = action.message
                )
                val msg = when {
                    !launched -> "WhatsApp is not installed on this device."
                    accessibility != null -> "Sending WhatsApp message to ${action.recipient}…"
                    else -> "Opened WhatsApp for ${action.recipient} (enable Accessibility for auto-send)"
                }
                AgentStateHub.updateLastActionSummary(msg)
                ActionExecutionResult(
                    executed = launched,
                    summary = msg,
                    needsAccessibility = launched && accessibility == null
                )
            }

            is AgentAction.ToggleFlashlight -> {
                val (ok, msg) = NexusAccessibilityService.toggleFlashlight(context, action.enabled)
                AgentStateHub.updateLastActionSummary(msg)
                ActionExecutionResult(ok, msg)
            }

            is AgentAction.OpenSystemSettings -> {
                val ok = NexusAccessibilityService.openSystemSettings(context, action.target)
                val label = when (action.target.lowercase()) {
                    "wifi" -> "Wi-Fi Settings"
                    "bluetooth" -> "Bluetooth Settings"
                    else -> "Android Settings"
                }
                val msg = if (ok) "Opened $label" else "Couldn't open $label"
                AgentStateHub.updateLastActionSummary(msg)
                ActionExecutionResult(ok, msg)
            }

            is AgentAction.ClickText -> {
                if (accessibility == null) {
                    ActionExecutionResult(
                        executed = false,
                        summary = "Enable MAXA AI Accessibility Service to click buttons hands-free.",
                        needsAccessibility = true
                    )
                } else {
                    val ok = accessibility.clickByText(action.target)
                    val msg = if (ok) "Clicked \"${action.target}\"" else "Couldn't find \"${action.target}\" on screen"
                    AgentStateHub.updateLastActionSummary(msg)
                    ActionExecutionResult(ok, msg)
                }
            }

            is AgentAction.Scroll -> {
                if (accessibility == null) {
                    ActionExecutionResult(
                        executed = false,
                        summary = "Enable MAXA AI Accessibility Service to scroll hands-free.",
                        needsAccessibility = true
                    )
                } else {
                    val ok = accessibility.scrollScreen(action.direction)
                    val msg = if (ok) "Scrolled ${action.direction}" else "Scroll gesture failed"
                    AgentStateHub.updateLastActionSummary(msg)
                    ActionExecutionResult(ok, msg)
                }
            }

            is AgentAction.TypeText -> {
                if (accessibility == null) {
                    ActionExecutionResult(
                        executed = false,
                        summary = "Enable MAXA AI Accessibility Service to type text hands-free.",
                        needsAccessibility = true
                    )
                } else {
                    val ok = accessibility.typeIntoActiveInput(action.text, action.submit)
                    val msg = if (ok) "Typed \"${action.text}\"" else "No active input field found on screen"
                    AgentStateHub.updateLastActionSummary(msg)
                    ActionExecutionResult(ok, msg)
                }
            }

            AgentAction.GoBack -> {
                if (accessibility == null) {
                    ActionExecutionResult(
                        executed = false,
                        summary = "Enable MAXA AI Accessibility Service to press Back hands-free.",
                        needsAccessibility = true
                    )
                } else {
                    val ok = accessibility.goBack()
                    val msg = if (ok) "Navigated Back" else "Couldn't go back"
                    AgentStateHub.updateLastActionSummary(msg)
                    ActionExecutionResult(ok, msg)
                }
            }

            AgentAction.GoHome -> {
                if (accessibility == null) {
                    ActionExecutionResult(
                        executed = false,
                        summary = "Enable MAXA AI Accessibility Service to go Home hands-free.",
                        needsAccessibility = true
                    )
                } else {
                    val ok = accessibility.goHome()
                    val msg = if (ok) "Returned to Home screen" else "Couldn't navigate Home"
                    AgentStateHub.updateLastActionSummary(msg)
                    ActionExecutionResult(ok, msg)
                }
            }

            is AgentAction.ReadScreen -> {
                ActionExecutionResult(true, "Reading current screen")
            }
        }
    }
}
