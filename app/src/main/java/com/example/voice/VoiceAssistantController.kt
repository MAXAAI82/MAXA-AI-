package com.example.voice

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.example.data.local.ChatMessageEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class VoiceInputLanguage(
    val bcp47Tag: String,
    val shortLabel: String
) {
    HINGLISH("en-IN", "Auto / Hinglish"),
    HINDI("hi-IN", "हिन्दी"),
    ENGLISH("en-US", "English")
}

/**
 * Manages on-device Android TextToSpeech with natural Indian Hindi / Hinglish / Indian English
 * neural voice selection, expressive conversational pacing, thorough Markdown/URL/emoji cleanup,
 * and reliable completion callbacks for continuous Live Voice Mode.
 */
class TtsManager(context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())

    private val _speakingMessageId = MutableStateFlow<String?>(null)
    val speakingMessageId: StateFlow<String?> = _speakingMessageId.asStateFlow()

    @Volatile
    private var isReady = false

    private var tts: TextToSpeech? = null
    private var pendingSpeech: Triple<String, String, (() -> Unit)?>? = null
    private var bestHindiVoice: Voice? = null
    private var bestIndianEnglishVoice: Voice? = null

    @Volatile
    private var activeCompletionCallback: (() -> Unit)? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isReady = true
                tts?.let { engine ->
                    cachePreferredIndianVoices(engine)
                    engine.setSpeechRate(0.99f)
                    engine.setPitch(1.03f)
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit

                        override fun onDone(utteranceId: String?) {
                            if (utteranceId != null && utteranceId.endsWith("_last")) {
                                val msgId = utteranceId.removeSuffix("_last")
                                if (_speakingMessageId.value == msgId) {
                                    _speakingMessageId.value = null
                                    fireAndClearCompletion()
                                }
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _speakingMessageId.value = null
                            fireAndClearCompletion()
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            _speakingMessageId.value = null
                            fireAndClearCompletion()
                        }
                    })
                }

                pendingSpeech?.let { (id, text, onDone) ->
                    pendingSpeech = null
                    speakInternal(id, text, onDone)
                }
            }
        }
    }

    /**
     * Scans installed TTS voices and picks the most natural high-quality Indian Hindi (`hi-IN`)
     * and Indian English (`en-IN`) neural/local voices (preferring offline-capable high-quality
     * Google TTS voices over legacy low-quality voices).
     */
    private fun cachePreferredIndianVoices(engine: TextToSpeech) {
        val allVoices = try {
            engine.voices?.filterNotNull().orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
        if (allVoices.isEmpty()) return

        fun scoreVoice(v: Voice, targetLang: String, targetCountry: String): Int {
            val loc = v.locale ?: return -1
            if (!loc.language.equals(targetLang, ignoreCase = true)) return -1
            var score = 0
            if (loc.country.equals(targetCountry, ignoreCase = true)) score += 60
            // Prefer high/very-high quality voices
            score += when {
                v.quality >= Voice.QUALITY_VERY_HIGH -> 45
                v.quality >= Voice.QUALITY_HIGH -> 35
                v.quality >= Voice.QUALITY_NORMAL -> 15
                else -> 0
            }
            // Prefer local neural voices that never stall on flaky cellular connections
            if (!v.isNetworkConnectionRequired) score += 30
            // Prefer low latency
            if (v.latency <= Voice.LATENCY_NORMAL) score += 10
            // Bonus for known natural Google Indian neural voice identifiers
            val nameLower = v.name.lowercase()
            if (nameLower.contains("local")) score += 12
            if (nameLower.contains("in-x-") || nameLower.contains("neural") || nameLower.contains("wavenet")) {
                score += 18
            }
            if (v.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) == true) {
                score -= 100
            }
            return score
        }

        bestHindiVoice = allVoices
            .map { it to scoreVoice(it, "hi", "IN") }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }
            ?.first

        bestIndianEnglishVoice = allVoices
            .map { it to scoreVoice(it, "en", "IN") }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }
            ?.first
    }

    private fun fireAndClearCompletion() {
        val callback = activeCompletionCallback
        activeCompletionCallback = null
        if (callback != null) {
            mainHandler.post { callback() }
        }
    }

    fun toggleSpeak(messageId: String, rawMarkdown: String): Boolean {
        if (_speakingMessageId.value == messageId) {
            stop()
            return true
        }
        val cleanText = stripMarkdownForSpeech(rawMarkdown)
        if (cleanText.isBlank()) return false

        if (!isReady) {
            pendingSpeech = Triple(messageId, cleanText, null)
            _speakingMessageId.value = messageId
            return true
        }
        return speakInternal(messageId, cleanText, onFinished = null)
    }

    /**
     * Speaks a Live Voice Mode reply aloud cleanly (with all Markdown stripped)
     * and invokes [onFinished] reliably on the main thread once playback completes
     * so continuous hands-free listening can resume automatically.
     */
    fun speakForLiveVoice(
        messageId: String,
        rawMarkdown: String,
        onFinished: () -> Unit
    ): Boolean {
        val cleanText = stripMarkdownForSpeech(rawMarkdown)
        if (cleanText.isBlank()) {
            mainHandler.post { onFinished() }
            return false
        }

        if (!isReady) {
            pendingSpeech = Triple(messageId, cleanText, onFinished)
            _speakingMessageId.value = messageId
            return true
        }
        return speakInternal(messageId, cleanText, onFinished = onFinished)
    }

    fun stop() {
        pendingSpeech = null
        activeCompletionCallback = null
        tts?.stop()
        _speakingMessageId.value = null
    }

    fun shutdown() {
        stop()
        tts?.shutdown()
        tts = null
    }

    private fun speakInternal(
        messageId: String,
        cleanText: String,
        onFinished: (() -> Unit)?
    ): Boolean {
        val engine = tts ?: run {
            if (onFinished != null) mainHandler.post { onFinished() }
            return false
        }
        // Clear previous callback before stopping so an interrupted utterance doesn't trigger reopen
        activeCompletionCallback = null
        engine.stop()

        // Re-scan voices lazily if cache was empty during cold start
        if (bestHindiVoice == null && bestIndianEnglishVoice == null) {
            cachePreferredIndianVoices(engine)
        }

        val hasDevanagari = cleanText.any { ch -> ch in '\u0900'..'\u097F' }
        val isHinglish = !hasDevanagari && looksLikeRomanizedHinglish(cleanText)

        var voiceApplied = false
        if (hasDevanagari && bestHindiVoice != null) {
            voiceApplied = engine.setVoice(bestHindiVoice) == TextToSpeech.SUCCESS
        } else if (bestIndianEnglishVoice != null) {
            voiceApplied = engine.setVoice(bestIndianEnglishVoice) == TextToSpeech.SUCCESS
        }

        if (!voiceApplied) {
            val preferredLocales = if (hasDevanagari) {
                listOf(Locale("hi", "IN"), Locale("en", "IN"), Locale.US)
            } else {
                listOf(Locale("en", "IN"), Locale.US, Locale.getDefault())
            }
            for (locale in preferredLocales) {
                val res = engine.isLanguageAvailable(locale)
                if (res >= TextToSpeech.LANG_AVAILABLE) {
                    engine.language = locale
                    break
                }
            }
        }

        // Expressive, warm Indian conversational pacing
        when {
            hasDevanagari -> {
                engine.setSpeechRate(0.97f)
                engine.setPitch(1.02f)
            }
            isHinglish -> {
                engine.setSpeechRate(0.98f)
                engine.setPitch(1.03f)
            }
            else -> {
                engine.setSpeechRate(1.01f)
                engine.setPitch(1.02f)
            }
        }

        val chunks = splitIntoTtsChunks(cleanText, maxChars = 3200)
        if (chunks.isEmpty()) {
            if (onFinished != null) mainHandler.post { onFinished() }
            return false
        }

        activeCompletionCallback = onFinished
        _speakingMessageId.value = messageId
        val params = Bundle()
        chunks.forEachIndexed { index, chunk ->
            val queueMode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val utteranceId = if (index == chunks.lastIndex) {
                "${messageId}_last"
            } else {
                "${messageId}_$index"
            }
            engine.speak(chunk, queueMode, params, utteranceId)
        }
        return true
    }

    private fun looksLikeRomanizedHinglish(text: String): Boolean {
        val lower = text.lowercase()
        val markers = listOf(
            " hai ", " hain ", " kya ", " kaise ", " karo ", " kar ", " batao ",
            " aap ", " tum ", " mera ", " meri ", " nahi ", " haan ", " bilkul ",
            " chala ", " kholo ", " bhej ", " raha ", " rahi ", " samjha ", " theek "
        )
        val padded = " $lower "
        return markers.count { padded.contains(it) } >= 2
    }

    private fun splitIntoTtsChunks(text: String, maxChars: Int): List<String> {
        if (text.length <= maxChars) return listOf(text)
        val result = mutableListOf<String>()
        var remaining = text
        while (remaining.length > maxChars) {
            val splitAt = remaining.lastIndexOf('.', maxChars)
                .takeIf { it > maxChars / 2 }
                ?: remaining.lastIndexOf(' ', maxChars).takeIf { it > 0 }
                ?: maxChars
            result.add(remaining.substring(0, splitAt + 1).trim())
            remaining = remaining.substring(splitAt + 1).trim()
        }
        if (remaining.isNotEmpty()) {
            result.add(remaining)
        }
        return result
    }

    companion object {
        fun stripMarkdownForSpeech(markdown: String): String {
            return markdown
                // Strip any residual agent or memory XML tags
                .replace(Regex("<(?:NEXUS_ACTION|MAXA_MEMORY)>[\\s\\S]*?</(?:NEXUS_ACTION|MAXA_MEMORY)>", RegexOption.IGNORE_CASE), " ")
                // Replace fenced code blocks with a natural spoken cue
                .replace(Regex("```[a-zA-Z0-9_-]*\\n?[\\s\\S]*?```"), " I have shared the code on screen. ")
                // Replace markdown links [label](url) with just the spoken label
                .replace(Regex("\\[([^\\]]+)]\\([^)]+\\)"), "$1")
                // Remove bare URLs so TTS never reads out "https colon slash slash..."
                .replace(Regex("https?://\\S+"), " ")
                // Remove leading bullet dashes/numbered list symbols gently
                .replace(Regex("(?m)^\\s*[-•+]\\s+"), "")
                // Strip markdown formatting symbols (*, #, _, ~, `, >, |)
                .replace(Regex("[#*_~`>|]+"), " ")
                // Strip emoji / pictographs for smooth natural speech
                .replace(Regex("[\\uD83C-\\uDBFF\\uDC00-\\uDFFF]+"), " ")
                // Collapse table separator dashes or dividers
                .replace(Regex("-{3,}"), " ")
                // Normalize whitespace and newlines into natural spoken pauses
                .replace(Regex("\\n+"), ". ")
                .replace(Regex("\\.\\s*\\."), ".")
                .replace(Regex("\\s+"), " ")
                .trim()
        }
    }
}

object ChatExportFormatter {

    fun buildTranscript(
        sessionTitle: String,
        messages: List<ChatMessageEntity>
    ): Pair<String, String> {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val fileDate = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val safeTitle = sessionTitle
            .replace(Regex("[^a-zA-Z0-9_-]+"), "_")
            .trim('_')
            .take(28)
            .ifBlank { "Chat" }
        val filename = "MAXA_AI_${safeTitle}_$fileDate.txt"

        val body = buildString {
            appendLine("==================================================")
            appendLine("MAXA AI — CHAT EXPORT")
            appendLine("Title: $sessionTitle")
            appendLine("Date:  ${dateFormat.format(Date())}")
            appendLine("==================================================")
            appendLine()

            messages.forEach { msg ->
                val speaker = if (msg.role == "user") "USER" else "MAXA AI"
                val time = dateFormat.format(Date(msg.timestamp))
                appendLine("[$time] $speaker:")
                if (!msg.imagePath.isNullOrBlank()) {
                    appendLine(
                        if (msg.role == "user") "[Attached Image]" else "[Generated Image]"
                    )
                }
                if (msg.content.isNotBlank()) {
                    appendLine(msg.content.trim())
                }
                appendLine()
                appendLine("--------------------------------------------------")
                appendLine()
            }
        }
        return filename to body
    }
}
