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
}

data class ParsedAgentReply(
    val spokenText: String,
    val actions: List<AgentAction>
)

data class ActionExecutionResult(
    val executed: Boolean,
    val summary: String,
    val needsAccessibility: Boolean = false
)

/**
 * Voice Command Router & Structured JSON Action Parser for Nexus AI Jarvis Mode.
 *
 * Instructs Gemini to output compact JSON action tags alongside its warm human-like reply,
 * strips all JSON tags cleanly before TTS / UI display, and executes real Android system actions
 * via [NexusAccessibilityService] and Android Intents.
 */
object VoiceCommandRouter {

    const val JARVIS_ACTION_DIRECTIVE =
        "ANDROID SYSTEM AGENT CAPABILITIES (JARVIS MODE):\n" +
            "You can control the user's Android phone hands-free whenever they explicitly ask you to perform a device action. " +
            "When the user asks for one of the actions below, reply warmly and naturally in their language (Hindi, Hinglish, or English) in 1-2 short sentences AND append ONE compact JSON tag at the very end wrapped inside <NEXUS_ACTION>...</NEXUS_ACTION>:\n" +
            "- Play song/video on YouTube: <NEXUS_ACTION>{\"action\":\"PLAY_YOUTUBE\",\"query\":\"exact song or video name\"}</NEXUS_ACTION>\n" +
            "- Open any Android app: <NEXUS_ACTION>{\"action\":\"OPEN_APP\",\"app\":\"app name\"}</NEXUS_ACTION>\n" +
            "- Tap/click a button or text on screen: <NEXUS_ACTION>{\"action\":\"CLICK_TEXT\",\"target\":\"button or text label\"}</NEXUS_ACTION>\n" +
            "- Scroll screen (down, up, left, right): <NEXUS_ACTION>{\"action\":\"SCROLL\",\"direction\":\"down\"}</NEXUS_ACTION>\n" +
            "- Type text into active search bar/input: <NEXUS_ACTION>{\"action\":\"TYPE_TEXT\",\"text\":\"text to type\",\"submit\":true}</NEXUS_ACTION>\n" +
            "- Navigate Back or Home: <NEXUS_ACTION>{\"action\":\"GO_BACK\"}</NEXUS_ACTION> or <NEXUS_ACTION>{\"action\":\"GO_HOME\"}</NEXUS_ACTION>\n" +
            "- Read/analyze the user's current screen if no screenshot was attached yet: <NEXUS_ACTION>{\"action\":\"READ_SCREEN\"}</NEXUS_ACTION>\n" +
            "RULES: Only output <NEXUS_ACTION> when the user genuinely wants that device action executed. Never mention JSON, XML, or tags in your spoken reply. If a live screen screenshot or visible UI tree is already attached to the user's prompt, answer their question directly using what you see without emitting READ_SCREEN."

    private val taggedActionRegex = Regex(
        "<NEXUS_ACTION>\\s*(\\{[\\s\\S]*?\\})\\s*</NEXUS_ACTION>",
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
     * Proactively detects Hindi, Hinglish, and English queries asking Nexus AI to look at,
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
            "screen read",
            "read my screen",
            "read the screen",
            "see my screen",
            "look at my screen",
            "what is on my screen",
            "what's on my screen",
            "whats on my screen",
            "what is on screen",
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
     * Parses Gemini's raw reply, extracting any structured JSON actions while producing
     * spotless, human-ready spoken/chat text with all tags removed.
     */
    fun parseReply(rawText: String): ParsedAgentReply {
        val actions = mutableListOf<AgentAction>()
        var cleaned = rawText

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

        // Collapse excessive whitespace after stripping action tags
        val finalText = cleaned
            .replace(Regex("[ \\t]{2,}"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()

        return ParsedAgentReply(
            spokenText = finalText,
            actions = actions.distinct()
        )
    }

    private fun parseSingleActionJson(jsonString: String): AgentAction? {
        if (jsonString.isBlank()) return null
        return try {
            val obj = JSONObject(jsonString)
            when (obj.optString("action", "").trim().uppercase()) {
                "PLAY_YOUTUBE" -> {
                    val query = obj.optString("query").ifBlank { obj.optString("target") }.trim()
                    if (query.isNotEmpty()) AgentAction.PlayYouTube(query) else null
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
    fun executeAction(context: Context, action: AgentAction): ActionExecutionResult {
        val accessibility = NexusAccessibilityService.instance

        return when (action) {
            is AgentAction.PlayYouTube -> {
                val launched = NexusAccessibilityService.launchYouTubeSearchAndAutoPlay(context, action.query)
                if (launched) {
                    val msg = if (accessibility != null) {
                        "Playing \"${action.query}\" on YouTube"
                    } else {
                        "Opened YouTube search for \"${action.query}\" (enable Accessibility for auto-click)"
                    }
                    AgentStateHub.updateLastActionSummary(msg)
                    ActionExecutionResult(
                        executed = true,
                        summary = msg,
                        needsAccessibility = accessibility == null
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
                        summary = "Enable MAXA AI Accessibility Service to press Back.",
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
                        summary = "Enable MAXA AI Accessibility Service to go Home.",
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
                // Handled upstream by Live Screen Vision flow
                ActionExecutionResult(true, "Reading current screen")
            }
        }
    }
}
