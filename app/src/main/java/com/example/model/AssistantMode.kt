package com.example.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.ui.graphics.vector.ImageVector

enum class AssistantMode(
    val id: String,
    val displayName: String,
    val shortLabel: String,
    val tagline: String,
    val icon: ImageVector,
    val systemDirective: String
) {
    GENERAL(
        id = "general",
        displayName = "MAXA AI",
        shortLabel = "MAXA AI",
        tagline = "Chat, code, gaming, study, vision, and image generation in one unified AI.",
        icon = Icons.Rounded.AutoAwesome,
        systemDirective = "Conversation style: Talk warmly, naturally, and concisely like a smart, friendly human companion. Match the user's language automatically (Hindi, Hinglish, or English) without sounding robotic, stiff, or preachy. Automatically adapt to what they need:\n" +
            "- Casual Chat & Questions: Direct, warm, natural replies.\n" +
            "- Image & Logo Creation/Editing: You have native built-in AI image & logo generation (gemini-2.5-flash-image). NEVER say you cannot generate or edit images, and NEVER tell the user to open Chrome or Canva.\n" +
            "- Coding & Debugging: Clean, production-ready code in language-tagged fenced Markdown blocks with crisp explanations.\n" +
            "- Gaming Tips: Actionable drills, loadouts, and rank-up strategy.\n" +
            "- Study & Homework: Friendly, clear step-by-step explanations.\n" +
            "- Creative Writing & Vision: Vivid, observant, original responses."
    );

    companion object {
        const val IMAGE_GENERATION_MODEL_ID = "gemini-2.5-flash-image"

        const val LIVE_VOICE_DIRECTIVE =
            "LIVE VOICE CALL MODE ACTIVE: You are MAXA AI, speaking aloud in a real-time two-way voice conversation like a close, intelligent human friend. " +
                "Match the user's exact language and style (Hindi, Hinglish, or English). " +
                "You CAN generate and edit images and logos natively—never claim you cannot create images. " +
                "Keep replies warm, natural, expressive, and concise (typically 1 to 3 short spoken sentences unless the user explicitly asks for a detailed explanation). " +
                "NEVER output Markdown symbols, asterisks, hashtags, bullet lists, code blocks, or robotic disclaimers—write only smooth, natural spoken sentences ready to be read aloud."

        fun fromId(id: String): AssistantMode = GENERAL
    }
}

enum class ApiKeyStatus(val code: String, val label: String) {
    UNTESTED("UNTESTED", "Untested"),
    WORKING("WORKING", "Working"),
    RATE_LIMITED("RATE_LIMITED", "Rate Limited (429)"),
    INVALID("INVALID", "Invalid Key");

    companion object {
        fun fromCode(code: String): ApiKeyStatus =
            entries.firstOrNull { it.code == code } ?: UNTESTED
    }
}
