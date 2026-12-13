package com.example.agent

import com.example.data.local.ChatMessageEntity
import org.json.JSONObject

data class ImageIntentDecision(
    val shouldGenerateImage: Boolean,
    val effectivePrompt: String,
    val referenceImagePath: String? = null,
    val referenceMimeType: String? = null
)

/**
 * Context-aware English, Hindi, and Hinglish Image & Logo Generation / Editing Intent Router.
 *
 * Ensures MAXA AI ALWAYS routes image/logo creation and editing requests — including short
 * conversational follow-ups like "tum bana kar do", "bana do", "edit this", or "make it neon" —
 * directly to `gemini-2.5-flash-image:generateContent` enriched with recent chat context.
 */
object ImageIntentRouter {

    const val IMAGE_CAPABILITY_SYSTEM_OVERRIDE =
        "BUILT-IN AI IMAGE & LOGO STUDIO (CRITICAL RULE):\n" +
            "You HAVE full native AI image generation, logo design, and photo editing built directly into MAXA AI (powered by gemini-2.5-flash-image). " +
            "NEVER say 'I cannot generate images', 'I can't edit images', 'main images generate ya edit nahi kar sakta', or anything claiming you cannot create/edit visuals. " +
            "NEVER tell the user to open Chrome, Canva, Photoshop, or any external app to create or edit an image/logo. " +
            "If the user is asking you to create, draw, design, generate, or edit ANY image, logo, poster, banner, thumbnail, wallpaper, avatar, or photo, " +
            "output a short warm confirmation AND append: <MAXA_GENERATE_IMAGE>{\"prompt\":\"rich, detailed English visual prompt describing the exact image/logo to generate or edit including any context from the chat\"}</MAXA_GENERATE_IMAGE>"

    private val imageTagRegex = Regex(
        "<MAXA_GENERATE_IMAGE>\\s*(\\{[\\s\\S]*?\\})\\s*</MAXA_GENERATE_IMAGE>",
        RegexOption.IGNORE_CASE
    )

    private val visualAssetNounRegex = Regex(
        "(?:\\b(?:image|images|picture|pictures|photo|photos|pic|pics|logo|logos|poster|posters|banner|banners|thumbnail|thumbnails|wallpaper|wallpapers|avatar|avatars|icon|icons|artwork|art|illustration|portrait|mascot|drawing|painting|sketch|graphic|emblem|flyer|sticker|dp|pfp|cartoon|tasveer|tasvir|chitra)\\b|फोटो|इमेज|लोगो|पोस्टर|तस्वीर|चित्र|ड्राइंग|पेंटिंग|वॉलपेपर|बैनर|थंबनेल)",
        RegexOption.IGNORE_CASE
    )

    private val creationOrEditVerbRegex = Regex(
        "(?:\\b(?:generate|create|draw|design|render|paint|sketch|illustrate|make|edit|remix|redesign|stylize|recolor|transform|enhance|upscale|reimagine|banao|banado|bana\\s*do|bana\\s*de|bana\\s*dena|bana\\s*kar\\s*do|banakar\\s*do|bana\\s*ke\\s*do|banake\\s*do|bana\\s*kar\\s*de|banakar\\s*de|bana\\s*sakte|bana\\s*skte|edit\\s*karo|edit\\s*kar\\s*do|badal\\s*do|hata\\s*do|taiyar\\s*karo|nikal\\s*do|chahiye)\\b|बनाओ|बना\\s*दो|बना\\s*दे|बना\\s*कर\\s*दो|बनाकर\\s*दो|बना\\s*के\\s*दो|एडिट\\s*करो|ड्रॉ\\s*करो)",
        RegexOption.IGNORE_CASE
    )

    private val explicitStandaloneDrawRegex = Regex(
        "^(?:please\\s+)?(?:draw|sketch|paint|illustrate|render|generate\\s+(?:an?\\s+)?(?:image|pic|photo|logo|poster|art)|create\\s+(?:an?\\s+)?(?:image|pic|photo|logo|poster|art)|design\\s+(?:an?\\s+)?(?:logo|poster|banner|thumbnail|icon|avatar|mascot))\\b",
        RegexOption.IGNORE_CASE
    )

    private val shortFollowUpCommandRegex = Regex(
        "(?:\\b(?:tum\\s+bana|aap\\s+bana|ap\\s+bana|khud\\s+bana|bana\\s*do|banado|banao|bana\\s*de|bana\\s*kar\\s*do|banakar\\s*do|bana\\s*ke\\s*do|banake\\s*do|bana\\s*kar\\s*de|banakar\\s*de|haan\\s+bana|ha\\s+bana|yes\\s+bana|ye\\s+bana|yeh\\s+bana|yahi\\s+bana|ek\\s+aur\\s+bana|dobara\\s+bana|phir\\s+se\\s+bana|fir\\s+se\\s+bana|aur\\s+achha\\s+bana|better\\s+bana|isko\\s+bana|ise\\s+bana|kar\\s*do|kardo|draw\\s*it|draw\\s*that|draw\\s*this|create\\s*it|create\\s*that|create\\s*this|generate\\s*it|generate\\s*that|generate\\s*this|make\\s*it|make\\s*that|make\\s*this|design\\s*it|design\\s*this|edit\\s*it|edit\\s*this|edit\\s*that|you\\s+make|you\\s+create|you\\s+draw|you\\s+do\\s+it|make\\s+another|try\\s+again|change\\s+(?:the\\s+)?(?:background|bg|color|colour|style|text|font|theme)|remove\\s+(?:the\\s+)?(?:background|bg|text|object)|add\\s+(?:a|an|some|neon|glow|3d|shadow|text|wings|fire|effect)|3d\\s+(?:banao|bana\\s*do|kar\\s*do|style|effect|look)|background\\s+(?:badal|change|hata)|color\\s+(?:badal|change)|colour\\s+(?:badal|change))\\b|बना\\s*दो|बनाओ|बना\\s*कर\\s*दो|बनाकर\\s*दो|तुम\\s*बना|आप\\s*बना|कर\\s*दो|एडिट\\s*करो)",
        RegexOption.IGNORE_CASE
    )

    private val codingRequestExclusionRegex = Regex(
        "\\b(?:python|kotlin|java|javascript|typescript|html|css|react|flutter|sql|c\\+\\+|swift|script|program\\s+to|write\\s+code|code\\s+to|algorithm|xml|svg\\s+code|jetpack\\s+compose)\\b",
        RegexOption.IGNORE_CASE
    )

    private val attachedImageEditRegex = Regex(
        "(?:\\b(?:turn\\s+this|convert\\s+this|transform\\s+this|reimagine|stylize|redesign|recolor|enhance|upscale|make\\s+(?:this|it)|edit|remix|change\\s+(?:the\\s+)?(?:background|bg|color|colour|style|text|font|theme)|remove\\s+(?:the\\s+)?(?:background|bg|text|object)|add\\s+(?:a|an|some|neon|glow|3d|shadow|text|wings|fire|effect)|3d|cartoon|anime|cyberpunk|neon|logo|poster|banao|banado|bana\\s*do|bana\\s*kar\\s*do|banakar\\s*do|bana\\s*ke\\s*do|kar\\s*do|kardo|badal\\s*do|hata\\s*do|edit\\s*karo|edit\\s*kar\\s*do)\\b|बनाओ|बना\\s*दो|एडिट|बदल\\s*दो|हटा\\s*दो)",
        RegexOption.IGNORE_CASE
    )

    private val refusalPatternRegex = Regex(
        "(?:(?:images?|photos?|pictures?|logos?)\\s+(?:generate|create|draw|edit)\\s+(?:ya\\s+edit\\s+)?(?:nahi|nhi|nahin)\\s+kar\\s+sakt|" +
            "(?:nahi|nhi|nahin)\\s+bana\\s+sakt|" +
            "cannot\\s+(?:directly\\s+)?(?:generate|create|draw|edit)\\s+(?:images?|photos?|pictures?|logos?)|" +
            "can't\\s+(?:directly\\s+)?(?:generate|create|draw|edit)\\s+(?:images?|photos?|pictures?|logos?)|" +
            "unable\\s+to\\s+(?:generate|create|draw|edit)\\s+(?:images?|photos?|pictures?|logos?)|" +
            "as\\s+a\\s+text(?:-based)?\\s+(?:ai|model))",
        RegexOption.IGNORE_CASE
    )

    /**
     * Evaluates the user's current prompt together with recent conversation history to decide
     * whether to invoke `gemini-2.5-flash-image:generateContent` directly and builds an enriched,
     * self-contained prompt combining conversation context (e.g., an earlier Luffy logo discussion).
     */
    fun detectImageIntent(
        prompt: String,
        attachedImagePath: String?,
        attachedImageMimeType: String?,
        recentMessages: List<ChatMessageEntity>
    ): ImageIntentDecision {
        val trimmed = prompt.trim()
        val lower = trimmed.lowercase()
        if (lower.isEmpty()) {
            return ImageIntentDecision(false, trimmed)
        }

        // 1. Explicit slash commands always generate an image
        if (lower.startsWith("/imagine ") || lower.startsWith("/image ") ||
            lower.startsWith("/draw ") || lower.startsWith("/logo ")
        ) {
            val clean = stripImageCommandPrefix(trimmed)
            return ImageIntentDecision(
                shouldGenerateImage = true,
                effectivePrompt = buildContextualPrompt(clean, recentMessages),
                referenceImagePath = attachedImagePath,
                referenceMimeType = attachedImageMimeType
            )
        }

        val hasAttachedImage = !attachedImagePath.isNullOrBlank()
        val isCodingRequest = codingRequestExclusionRegex.containsMatchIn(lower)
        val isPureAnalysisQuestion = hasAttachedImage && Regex(
            "^\\s*(?:what\\s+is\\s+(?:in|this)|describe\\s+this|analyze\\s+this|explain\\s+this|read\\s+this|yeh\\s+kya\\s+hai|is\\s+image\\s+mein\\s+kya)\\b",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(lower) && !creationOrEditVerbRegex.containsMatchIn(lower)

        if (isPureAnalysisQuestion) {
            return ImageIntentDecision(false, trimmed)
        }

        // 2. Attached image + any edit/create/transform cue
        if (hasAttachedImage && attachedImageEditRegex.containsMatchIn(lower)) {
            return ImageIntentDecision(
                shouldGenerateImage = true,
                effectivePrompt = buildContextualPrompt(trimmed, recentMessages),
                referenceImagePath = attachedImagePath,
                referenceMimeType = attachedImageMimeType
            )
        }

        // 3. Direct image/logo generation request in current prompt (English, Hindi, or Hinglish)
        val hasVisualNoun = visualAssetNounRegex.containsMatchIn(trimmed)
        val hasCreateOrEditVerb = creationOrEditVerbRegex.containsMatchIn(trimmed)
        val isDirectRequest = !isCodingRequest && (
            explicitStandaloneDrawRegex.containsMatchIn(trimmed) ||
                (hasVisualNoun && hasCreateOrEditVerb) ||
                lower == "draw" ||
                lower == "create logo" ||
                lower == "make logo" ||
                lower == "logo banao" ||
                lower == "logo bana do" ||
                lower == "image banao" ||
                lower == "image bana do" ||
                lower == "photo banao" ||
                lower == "photo bana do"
            )

        if (isDirectRequest) {
            val inheritedRef = resolveInheritedReferenceImage(
                trimmed = trimmed,
                attachedImagePath = attachedImagePath,
                attachedImageMimeType = attachedImageMimeType,
                recentMessages = recentMessages
            )
            return ImageIntentDecision(
                shouldGenerateImage = true,
                effectivePrompt = buildContextualPrompt(trimmed, recentMessages),
                referenceImagePath = inheritedRef.first,
                referenceMimeType = inheritedRef.second
            )
        }

        // 4. Context-Aware Follow-Up Detection:
        // If recent conversation history (last 6 messages) mentions a logo, picture, poster,
        // image, artwork, or contains a generated/attached image, short follow-up phrases like
        // "tum bana kar do", "bana do", "banao", "draw", "edit this", "make it 3D", or "haan bana do"
        // MUST trigger gemini-2.5-flash-image with the full visual context!
        val recentWindow = recentMessages.filter { !it.isError }.takeLast(6)
        val recentHasVisualContext = recentWindow.any { msg ->
            !msg.imagePath.isNullOrBlank() || visualAssetNounRegex.containsMatchIn(msg.content)
        }

        if (recentHasVisualContext && !isCodingRequest) {
            val isFollowUp = shortFollowUpCommandRegex.containsMatchIn(trimmed) ||
                (trimmed.length <= 42 && hasCreateOrEditVerb) ||
                lower in setOf(
                    "draw", "make it", "create it", "generate it", "edit it", "edit this",
                    "bana do", "banado", "banao", "bana de", "tum bana do", "tum bana kar do",
                    "tum banakar do", "aap bana do", "aap bana kar do", "yes", "haan", "ha", "ok bana do"
                )

            // Guard plain "yes"/"haan"/"ha" so it only fires if the assistant's immediately preceding
            // message was explicitly offering or discussing creating/editing an image/logo.
            val isBareAffirmation = lower in setOf("yes", "haan", "ha")
            val lastModelWasVisual = recentWindow.lastOrNull { it.role != "user" }?.let { lastAi ->
                visualAssetNounRegex.containsMatchIn(lastAi.content)
            } ?: false

            if (isFollowUp && (!isBareAffirmation || lastModelWasVisual)) {
                val inheritedRef = resolveInheritedReferenceImage(
                    trimmed = trimmed,
                    attachedImagePath = attachedImagePath,
                    attachedImageMimeType = attachedImageMimeType,
                    recentMessages = recentWindow
                )
                return ImageIntentDecision(
                    shouldGenerateImage = true,
                    effectivePrompt = buildContextualPrompt(trimmed, recentWindow),
                    referenceImagePath = inheritedRef.first,
                    referenceMimeType = inheritedRef.second
                )
            }
        }

        return ImageIntentDecision(false, trimmed)
    }

    /**
     * Extracts a safety-net `<MAXA_GENERATE_IMAGE>{"prompt":"..."}</MAXA_GENERATE_IMAGE>` tag
     * if Gemini's text model detected a nuanced image request.
     */
    fun extractModelImageTagPrompt(rawReply: String): String? {
        val match = imageTagRegex.find(rawReply) ?: return null
        val jsonStr = match.groupValues.getOrNull(1)?.trim().orEmpty()
        if (jsonStr.isEmpty()) return null
        return try {
            JSONObject(jsonStr).optString("prompt").trim().takeIf { it.length >= 3 }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Strips any `<MAXA_GENERATE_IMAGE>` tag from visible text.
     */
    fun stripImageTag(rawText: String): String {
        return rawText
            .replace(imageTagRegex, " ")
            .replace(Regex("<MAXA_GENERATE_IMAGE[\\s\\S]*$", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    /**
     * Safety net: detects if a text-chat response accidentally refused an image/logo generation
     * request ("main images generate ya edit nahi kar sakta", "I cannot generate images", etc.).
     */
    fun looksLikeImageRefusal(replyText: String): Boolean {
        return refusalPatternRegex.containsMatchIn(replyText)
    }

    fun stripImageCommandPrefix(prompt: String): String {
        return prompt.trim()
            .replace(Regex("^/(imagine|image|draw|logo)\\s+", RegexOption.IGNORE_CASE), "")
            .ifBlank { prompt.trim() }
    }

    /**
     * Builds a rich self-contained prompt for `gemini-2.5-flash-image` by blending the user's
     * current request with relevant recent conversation context (e.g., if they just talked about
     * a Luffy gaming logo and then said "tum bana kar do" or "make it neon red").
     */
    fun buildContextualPrompt(
        currentPrompt: String,
        recentMessages: List<ChatMessageEntity>
    ): String {
        val cleanCurrent = stripImageCommandPrefix(currentPrompt)
        val relevantRecent = recentMessages
            .filter { !it.isError && it.content.isNotBlank() }
            .takeLast(6)
            .filter { msg ->
                visualAssetNounRegex.containsMatchIn(msg.content) || !msg.imagePath.isNullOrBlank()
            }
            .takeLast(3)

        if (relevantRecent.isEmpty()) {
            return cleanCurrent
        }

        // Only attach conversation context when the current message is a follow-up / edit /
        // short phrase (< 85 chars) or references something prior ("it", "this", "that", "tum bana", etc.)
        val needsContext = cleanCurrent.length < 85 ||
            shortFollowUpCommandRegex.containsMatchIn(cleanCurrent) ||
            Regex("\\b(it|this|that|same|isko|ise|yeh|ye|usko|use|upar|previous|above)\\b", RegexOption.IGNORE_CASE)
                .containsMatchIn(cleanCurrent)

        if (!needsContext) {
            return cleanCurrent
        }

        val contextSummary = relevantRecent.joinToString("\n") { msg ->
            val who = if (msg.role == "user") "User" else "Assistant"
            "$who: ${msg.content.replace("\n", " ").trim().take(260)}"
        }

        return buildString {
            appendLine("Conversation context for what the user wants created/edited:")
            appendLine(contextSummary)
            appendLine()
            append("Latest user instruction: ")
            append(cleanCurrent)
        }
    }

    private fun resolveInheritedReferenceImage(
        trimmed: String,
        attachedImagePath: String?,
        attachedImageMimeType: String?,
        recentMessages: List<ChatMessageEntity>
    ): Pair<String?, String?> {
        if (!attachedImagePath.isNullOrBlank()) {
            return attachedImagePath to attachedImageMimeType
        }
        val lower = trimmed.lowercase()
        val impliesEditingPriorImage = Regex(
            "(?:\\b(?:edit|remix|redesign|recolor|enhance|upscale|change|remove|add|make\\s+(?:this|it)|turn\\s+this|convert\\s+this|3d|background|isko|ise|is\\s+photo|is\\s+image|is\\s+logo|badal\\s*do|hata\\s*do|dobara|better|aur\\s+achha)\\b|एडिट|बदल\\s*दो|हटा\\s*दो)",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(lower)

        if (!impliesEditingPriorImage) {
            return null to null
        }

        val latestImageMsg = recentMessages
            .takeLast(5)
            .lastOrNull { !it.imagePath.isNullOrBlank() }
        return latestImageMsg?.imagePath to latestImageMsg?.imageMimeType
    }
}
