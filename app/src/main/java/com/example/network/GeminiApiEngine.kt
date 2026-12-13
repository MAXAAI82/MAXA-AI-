package com.example.network

import com.example.agent.VoiceCommandRouter
import com.example.data.local.ApiKeyEntity
import com.example.data.local.ChatImageManager
import com.example.data.local.ChatMessageEntity
import com.example.data.repository.AdminRepository
import com.example.model.ApiKeyStatus
import com.example.model.AssistantMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

sealed class StreamResult {
    data class Success(val fullText: String, val keyIdUsed: String) : StreamResult()
    data object NoActiveKeys : StreamResult()
    data class AllKeysFailed(val summary: String) : StreamResult()
}

sealed class ImageGenResult {
    data class Success(
        val imagePath: String,
        val mimeType: String,
        val caption: String,
        val keyIdUsed: String,
        val modelUsed: String = AssistantMode.IMAGE_GENERATION_PRIMARY_MODEL
    ) : ImageGenResult()

    data object NoActiveKeys : ImageGenResult()
    data class AllKeysFailed(val summary: String) : ImageGenResult()
}

data class KeyTestOutcome(
    val keyId: String,
    val status: ApiKeyStatus,
    val detail: String?
)

class GeminiApiEngine(
    private val adminRepository: AdminRepository,
    private val imageManager: ChatImageManager
) {
    companion object {
        private val AUTO_FALLBACK_MODELS = listOf(
            "gemini-2.5-flash",
            "gemini-2.5-flash-lite",
            "gemini-3-flash-preview"
        )
    }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    @Volatile
    private var activeCall: Call? = null

    @Volatile
    private var userCancelledStream: Boolean = false

    fun cancelActiveStream() {
        userCancelledStream = true
        activeCall?.cancel()
        activeCall = null
    }

    /**
     * Sends multimodal conversation history (text + attached images for Vision AI)
     * to Gemini REST SSE endpoint using Smart Round-Robin rotation across active keys
     * with automatic silent failover across live models and non-streaming fallback so
     * replies never cut off prematurely with false "Generation stopped" errors.
     */
    suspend fun streamChatWithFailover(
        history: List<ChatMessageEntity>,
        mode: AssistantMode,
        isVoiceMode: Boolean = false,
        onChunk: suspend (accumulatedText: String) -> Unit
    ): StreamResult = withContext(Dispatchers.IO) {
        userCancelledStream = false

        val activeKeys = adminRepository.getActiveKeys()
        if (activeKeys.isEmpty()) {
            return@withContext StreamResult.NoActiveKeys
        }

        val settings = adminRepository.getSettings()
        val total = activeKeys.size
        val startIndex = ((settings.roundRobinIndex % total) + total) % total

        val orderedKeys = List(total) { offset ->
            activeKeys[(startIndex + offset) % total]
        }

        val systemInstruction = buildString {
            val custom = settings.customSystemPrompt
                .trim()
                .replace("Nexus AI", "MAXA AI", ignoreCase = true)
            if (custom.isNotEmpty()) {
                append(custom)
                append("\n\n")
            }
            if (isVoiceMode) {
                append(AssistantMode.LIVE_VOICE_DIRECTIVE)
            } else {
                append(mode.systemDirective)
            }
            append("\n\n")
            append(VoiceCommandRouter.JARVIS_ACTION_DIRECTIVE)
        }

        val requestPayload = buildChatRequestJson(
            systemInstruction = systemInstruction,
            history = history
        )

        var lastFailureReason = "All active API keys failed to respond."

        for ((attemptOffset, apiKey) in orderedKeys.withIndex()) {
            currentCoroutineContext().ensureActive()

            val encodedKey = URLEncoder.encode(apiKey.keyValue.trim(), "UTF-8")
            var keyFailureStatus: ApiKeyStatus? = null
            var keyFailureMessage: String? = null
            var sawRateLimit = false

            for ((modelIdx, modelId) in AUTO_FALLBACK_MODELS.withIndex()) {
                currentCoroutineContext().ensureActive()

                val encodedModel = URLEncoder.encode(modelId, "UTF-8")
                val sseUrl =
                    "https://generativelanguage.googleapis.com/v1beta/models/$encodedModel:streamGenerateContent?alt=sse&key=$encodedKey"

                val request = Request.Builder()
                    .url(sseUrl)
                    .post(requestPayload.toRequestBody(jsonMediaType))
                    .header("Accept", "text/event-stream")
                    .build()

                val call = client.newCall(request)
                activeCall = call

                var shouldTryNextModel = false
                val accumulated = StringBuilder()

                try {
                    val response = call.execute()
                    response.use { resp ->
                        if (!resp.isSuccessful) {
                            val errorBody = resp.body?.string().orEmpty()
                            val (status, message) = classifyHttpError(resp.code, errorBody)
                            if (status == ApiKeyStatus.RATE_LIMITED) sawRateLimit = true
                            keyFailureStatus = if (sawRateLimit) ApiKeyStatus.RATE_LIMITED else status
                            keyFailureMessage = message
                            lastFailureReason = message

                            if (isModelFallbackEligible(resp.code, errorBody) &&
                                modelIdx < AUTO_FALLBACK_MODELS.lastIndex
                            ) {
                                shouldTryNextModel = true
                            }
                            return@use
                        }

                        val body = resp.body ?: run {
                            keyFailureStatus = ApiKeyStatus.UNTESTED
                            keyFailureMessage = "Empty response stream"
                            lastFailureReason = "Empty response stream."
                            if (modelIdx < AUTO_FALLBACK_MODELS.lastIndex) {
                                shouldTryNextModel = true
                            }
                            return@use
                        }

                        val source = body.source()
                        val pendingEventData = StringBuilder()

                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val line = try {
                                source.readUtf8Line()
                            } catch (readErr: IOException) {
                                if (userCancelledStream) {
                                    throw CancellationException("Generation stopped by user")
                                }
                                // If we already streamed valid text before the socket closed, keep it!
                                if (accumulated.isNotBlank()) break
                                throw readErr
                            } ?: break

                            if (line.startsWith("data:")) {
                                val dataPart = line.removePrefix("data:").trim()
                                if (dataPart == "[DONE]") continue
                                if (dataPart.isNotEmpty()) {
                                    pendingEventData.append(dataPart)
                                    val candidateJson = pendingEventData.toString()
                                    val delta = extractTextDelta(candidateJson)
                                    if (delta != null) {
                                        pendingEventData.clear()
                                        if (delta.isNotEmpty()) {
                                            accumulated.append(delta)
                                            onChunk(accumulated.toString())
                                        }
                                    } else if (looksLikeCompleteJson(candidateJson)) {
                                        // Complete JSON chunk with no visible text (e.g., thought/metadata chunk)
                                        pendingEventData.clear()
                                    }
                                }
                            } else if (line.isBlank() && pendingEventData.isNotEmpty()) {
                                val delta = extractTextDelta(pendingEventData.toString())
                                pendingEventData.clear()
                                if (!delta.isNullOrEmpty()) {
                                    accumulated.append(delta)
                                    onChunk(accumulated.toString())
                                }
                            }
                        }

                        if (pendingEventData.isNotEmpty()) {
                            val delta = extractTextDelta(pendingEventData.toString())
                            if (!delta.isNullOrEmpty()) {
                                accumulated.append(delta)
                                onChunk(accumulated.toString())
                            }
                        }

                        val finalResult = accumulated.toString()
                        if (finalResult.isNotBlank()) {
                            adminRepository.recordKeySuccess(apiKey.id)
                            val nextIndex = (startIndex + attemptOffset + 1) % total
                            adminRepository.advanceRoundRobinIndex(nextIndex)
                            activeCall = null
                            return@withContext StreamResult.Success(finalResult, apiKey.id)
                        } else {
                            // SSE returned empty body — attempt non-streaming fallback on same model
                            val fallbackText = executeNonStreamingFallback(encodedModel, encodedKey, requestPayload)
                            if (!fallbackText.isNullOrBlank()) {
                                onChunk(fallbackText)
                                adminRepository.recordKeySuccess(apiKey.id)
                                val nextIndex = (startIndex + attemptOffset + 1) % total
                                adminRepository.advanceRoundRobinIndex(nextIndex)
                                activeCall = null
                                return@withContext StreamResult.Success(fallbackText, apiKey.id)
                            }
                            keyFailureStatus = ApiKeyStatus.UNTESTED
                            keyFailureMessage = "Model returned an empty response"
                            lastFailureReason = "Model returned an empty response."
                            if (modelIdx < AUTO_FALLBACK_MODELS.lastIndex) {
                                shouldTryNextModel = true
                            }
                        }
                    }
                } catch (ce: CancellationException) {
                    activeCall = null
                    throw ce
                } catch (ioe: IOException) {
                    if (userCancelledStream) {
                        activeCall = null
                        throw CancellationException("Generation stopped by user")
                    }
                    // If substantial text already streamed before a transient socket reset, deliver it cleanly
                    if (accumulated.isNotBlank()) {
                        adminRepository.recordKeySuccess(apiKey.id)
                        val nextIndex = (startIndex + attemptOffset + 1) % total
                        adminRepository.advanceRoundRobinIndex(nextIndex)
                        activeCall = null
                        return@withContext StreamResult.Success(accumulated.toString(), apiKey.id)
                    }
                    // Retry once via non-streaming :generateContent before giving up on this model
                    val fallbackText = executeNonStreamingFallback(encodedModel, encodedKey, requestPayload)
                    if (!fallbackText.isNullOrBlank()) {
                        onChunk(fallbackText)
                        adminRepository.recordKeySuccess(apiKey.id)
                        val nextIndex = (startIndex + attemptOffset + 1) % total
                        adminRepository.advanceRoundRobinIndex(nextIndex)
                        activeCall = null
                        return@withContext StreamResult.Success(fallbackText, apiKey.id)
                    }
                    val msg = ioe.message ?: "Network error"
                    keyFailureStatus = ApiKeyStatus.UNTESTED
                    keyFailureMessage = msg
                    lastFailureReason = "Network error: $msg"
                    if (modelIdx < AUTO_FALLBACK_MODELS.lastIndex) {
                        shouldTryNextModel = true
                    }
                } finally {
                    if (activeCall === call) {
                        activeCall = null
                    }
                }

                if (!shouldTryNextModel) break
            }

            keyFailureStatus?.let { status ->
                adminRepository.recordKeyFailure(apiKey.id, status, keyFailureMessage)
            }
        }

        StreamResult.AllKeysFailed(lastFailureReason)
    }

    private fun executeNonStreamingFallback(
        encodedModel: String,
        encodedKey: String,
        requestPayload: String
    ): String? {
        if (userCancelledStream) return null
        val url =
            "https://generativelanguage.googleapis.com/v1beta/models/$encodedModel:generateContent?key=$encodedKey"
        val request = Request.Builder()
            .url(url)
            .post(requestPayload.toRequestBody(jsonMediaType))
            .build()
        val call = client.newCall(request)
        activeCall = call
        return try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string().orEmpty()
                extractTextDelta(body)?.takeIf { it.isNotBlank() }
            }
        } catch (_: Exception) {
            null
        } finally {
            if (activeCall === call) activeCall = null
        }
    }

    /**
     * One-shot multimodal Jarvis Voice & Live Screen Vision request with Smart Round-Robin
     * API key rotation and automatic 429 / invalid-key failover.
     */
    suspend fun generateAgentReplyWithVision(
        userPrompt: String,
        recentTurns: List<Pair<String, String>> = emptyList(),
        screenJpegBase64: String? = null,
        screenAccessibilityTree: String? = null
    ): StreamResult = withContext(Dispatchers.IO) {
        val activeKeys = adminRepository.getActiveKeys()
        if (activeKeys.isEmpty()) {
            return@withContext StreamResult.NoActiveKeys
        }

        val settings = adminRepository.getSettings()
        val total = activeKeys.size
        val startIndex = ((settings.roundRobinIndex % total) + total) % total
        val orderedKeys = List(total) { offset ->
            activeKeys[(startIndex + offset) % total]
        }

        val systemInstruction = buildString {
            val custom = settings.customSystemPrompt
                .trim()
                .replace("Nexus AI", "MAXA AI", ignoreCase = true)
            if (custom.isNotEmpty()) {
                append(custom)
                append("\n\n")
            }
            append(AssistantMode.LIVE_VOICE_DIRECTIVE)
            append("\n\n")
            append(VoiceCommandRouter.JARVIS_ACTION_DIRECTIVE)
        }

        val root = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemInstruction))
                )
            )
            val contents = JSONArray()
            for ((role, text) in recentTurns.takeLast(8)) {
                if (text.isNotBlank()) {
                    contents.put(
                        JSONObject().apply {
                            put("role", if (role == "user") "user" else "model")
                            put("parts", JSONArray().put(JSONObject().put("text", text)))
                        }
                    )
                }
            }

            val currentParts = JSONArray()
            if (!screenJpegBase64.isNullOrBlank()) {
                currentParts.put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject().apply {
                            put("mime_type", "image/jpeg")
                            put("data", screenJpegBase64)
                        }
                    )
                )
            }
            val promptWithContext = buildString {
                append(userPrompt.trim())
                if (!screenAccessibilityTree.isNullOrBlank()) {
                    append("\n\n[LIVE ANDROID SCREEN TEXT CONTEXT]\n")
                    append(screenAccessibilityTree)
                }
            }
            currentParts.put(JSONObject().put("text", promptWithContext))

            contents.put(
                JSONObject().apply {
                    put("role", "user")
                    put("parts", currentParts)
                }
            )
            put("contents", contents)
        }

        val payload = root.toString()
        var lastFailureReason = "All active API keys failed to respond."

        for ((attemptOffset, apiKey) in orderedKeys.withIndex()) {
            currentCoroutineContext().ensureActive()

            val encodedKey = URLEncoder.encode(apiKey.keyValue.trim(), "UTF-8")
            var keyFailureStatus: ApiKeyStatus? = null
            var keyFailureMessage: String? = null
            var sawRateLimit = false

            for ((modelIdx, modelId) in AUTO_FALLBACK_MODELS.withIndex()) {
                currentCoroutineContext().ensureActive()

                val encodedModel = URLEncoder.encode(modelId, "UTF-8")
                val url =
                    "https://generativelanguage.googleapis.com/v1beta/models/$encodedModel:generateContent?key=$encodedKey"

                val request = Request.Builder()
                    .url(url)
                    .post(payload.toRequestBody(jsonMediaType))
                    .build()

                var shouldTryNextModel = false
                try {
                    client.newCall(request).execute().use { resp ->
                        val bodyStr = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) {
                            val (status, msg) = classifyHttpError(resp.code, bodyStr)
                            if (status == ApiKeyStatus.RATE_LIMITED) sawRateLimit = true
                            keyFailureStatus = if (sawRateLimit) ApiKeyStatus.RATE_LIMITED else status
                            keyFailureMessage = msg
                            lastFailureReason = msg
                            if (isModelFallbackEligible(resp.code, bodyStr) &&
                                modelIdx < AUTO_FALLBACK_MODELS.lastIndex
                            ) {
                                shouldTryNextModel = true
                            }
                            return@use
                        }
                        val reply = extractTextDelta(bodyStr)?.trim().orEmpty()
                        if (reply.isNotBlank()) {
                            adminRepository.recordKeySuccess(apiKey.id)
                            val nextIndex = (startIndex + attemptOffset + 1) % total
                            adminRepository.advanceRoundRobinIndex(nextIndex)
                            return@withContext StreamResult.Success(reply, apiKey.id)
                        } else {
                            keyFailureStatus = ApiKeyStatus.UNTESTED
                            keyFailureMessage = "Empty agent response"
                            lastFailureReason = "Model returned an empty response."
                            if (modelIdx < AUTO_FALLBACK_MODELS.lastIndex) {
                                shouldTryNextModel = true
                            }
                        }
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (ioe: IOException) {
                    val msg = ioe.message ?: "Network error"
                    keyFailureStatus = ApiKeyStatus.UNTESTED
                    keyFailureMessage = msg
                    lastFailureReason = "Network error: $msg"
                }

                if (!shouldTryNextModel) break
            }

            keyFailureStatus?.let { status ->
                adminRepository.recordKeyFailure(apiKey.id, status, keyFailureMessage)
            }
        }

        StreamResult.AllKeysFailed(lastFailureReason)
    }

    /**
     * Generates an image or logo (or edits a reference image) using live Gemini image models
     * with automatic seamless fallback:
     * 1. `gemini-2.5-flash-image` (`:generateContent` with `responseModalities: ["TEXT", "IMAGE"]`)
     * 2. `imagen-3.0-generate-002` (`:predict` returning base64 PNG/JPEG)
     * plus Smart Round-Robin rotation across all active API keys.
     */
    suspend fun generateImageWithFailover(
        prompt: String,
        referenceImagePath: String? = null,
        referenceMimeType: String? = null
    ): ImageGenResult = withContext(Dispatchers.IO) {
        userCancelledStream = false

        val activeKeys = adminRepository.getActiveKeys()
        if (activeKeys.isEmpty()) {
            return@withContext ImageGenResult.NoActiveKeys
        }

        val settings = adminRepository.getSettings()
        val total = activeKeys.size
        val startIndex = ((settings.roundRobinIndex % total) + total) % total
        val orderedKeys = List(total) { offset ->
            activeKeys[(startIndex + offset) % total]
        }

        val enhancedPrompt = buildCleanImagePrompt(prompt)
        val geminiImagePayload = buildImageGenRequestJson(
            prompt = enhancedPrompt,
            referenceImagePath = referenceImagePath,
            referenceMimeType = referenceMimeType
        )
        val imagenPayload = buildImagenPredictRequestJson(prompt = enhancedPrompt)

        var lastFailureReason = "Image generation failed across all active API keys."

        for ((attemptOffset, apiKey) in orderedKeys.withIndex()) {
            currentCoroutineContext().ensureActive()

            val encodedKey = URLEncoder.encode(apiKey.keyValue.trim(), "UTF-8")
            var sawInvalidKey = false
            var sawRateLimit = false
            var keyErrorDetail: String? = null

            // Attempt 1: gemini-2.5-flash-image (:generateContent with responseModalities TEXT + IMAGE)
            val flashModel = AssistantMode.IMAGE_GENERATION_PRIMARY_MODEL
            val flashUrl =
                "https://generativelanguage.googleapis.com/v1beta/models/${URLEncoder.encode(flashModel, "UTF-8")}:generateContent?key=$encodedKey"

            val flashCall = client.newCall(
                Request.Builder()
                    .url(flashUrl)
                    .post(geminiImagePayload.toRequestBody(jsonMediaType))
                    .build()
            )
            activeCall = flashCall

            try {
                flashCall.execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        val parsed = extractGeneratedImageAndText(bodyStr)
                        if (parsed != null && !parsed.base64Image.isNullOrBlank()) {
                            val saved = imageManager.saveGeneratedBase64Image(
                                base64Data = parsed.base64Image,
                                mimeType = parsed.mimeType ?: "image/png"
                            )
                            if (saved != null) {
                                adminRepository.recordKeySuccess(apiKey.id)
                                val nextIndex = (startIndex + attemptOffset + 1) % total
                                adminRepository.advanceRoundRobinIndex(nextIndex)
                                activeCall = null
                                return@withContext ImageGenResult.Success(
                                    imagePath = saved.filePath,
                                    mimeType = saved.mimeType,
                                    caption = parsed.captionText,
                                    keyIdUsed = apiKey.id,
                                    modelUsed = flashModel
                                )
                            }
                        }
                        lastFailureReason = parsed?.captionText?.takeIf { it.isNotBlank() }
                            ?: "Primary image model did not return image bytes; trying Imagen fallback."
                        keyErrorDetail = lastFailureReason
                    } else {
                        val (status, message) = classifyHttpError(resp.code, bodyStr)
                        if (status == ApiKeyStatus.RATE_LIMITED) sawRateLimit = true
                        if (status == ApiKeyStatus.INVALID && (resp.code == 401 || resp.code == 403)) {
                            sawInvalidKey = true
                        }
                        keyErrorDetail = message
                        lastFailureReason = message
                    }
                }
            } catch (ce: CancellationException) {
                activeCall = null
                throw ce
            } catch (ioe: IOException) {
                if (userCancelledStream) {
                    activeCall = null
                    throw CancellationException("Generation stopped by user")
                }
                val msg = ioe.message ?: "Network error"
                keyErrorDetail = msg
                lastFailureReason = "Network error: $msg"
            } finally {
                if (activeCall === flashCall) activeCall = null
            }

            // If key itself is completely unauthorized (401/403), skip Imagen on this key and rotate key
            if (sawInvalidKey) {
                adminRepository.recordKeyFailure(apiKey.id, ApiKeyStatus.INVALID, keyErrorDetail)
                continue
            }

            currentCoroutineContext().ensureActive()

            // Attempt 2: imagen-3.0-generate-002 (:predict endpoint)
            val imagenModel = AssistantMode.IMAGE_GENERATION_FALLBACK_MODEL
            val imagenUrl =
                "https://generativelanguage.googleapis.com/v1beta/models/${URLEncoder.encode(imagenModel, "UTF-8")}:predict?key=$encodedKey"

            val imagenCall = client.newCall(
                Request.Builder()
                    .url(imagenUrl)
                    .post(imagenPayload.toRequestBody(jsonMediaType))
                    .build()
            )
            activeCall = imagenCall

            try {
                imagenCall.execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        val parsed = extractImagenPrediction(bodyStr)
                        if (parsed != null && !parsed.base64Image.isNullOrBlank()) {
                            val saved = imageManager.saveGeneratedBase64Image(
                                base64Data = parsed.base64Image,
                                mimeType = parsed.mimeType ?: "image/png"
                            )
                            if (saved != null) {
                                adminRepository.recordKeySuccess(apiKey.id)
                                val nextIndex = (startIndex + attemptOffset + 1) % total
                                adminRepository.advanceRoundRobinIndex(nextIndex)
                                activeCall = null
                                return@withContext ImageGenResult.Success(
                                    imagePath = saved.filePath,
                                    mimeType = saved.mimeType,
                                    caption = "",
                                    keyIdUsed = apiKey.id,
                                    modelUsed = imagenModel
                                )
                            }
                        }
                        lastFailureReason = "Imagen returned no image bytes for this prompt."
                        keyErrorDetail = lastFailureReason
                    } else {
                        val (status, message) = classifyHttpError(resp.code, bodyStr)
                        if (status == ApiKeyStatus.RATE_LIMITED) sawRateLimit = true
                        keyErrorDetail = message
                        lastFailureReason = message
                    }
                }
            } catch (ce: CancellationException) {
                activeCall = null
                throw ce
            } catch (ioe: IOException) {
                if (userCancelledStream) {
                    activeCall = null
                    throw CancellationException("Generation stopped by user")
                }
                val msg = ioe.message ?: "Network error"
                keyErrorDetail = msg
                lastFailureReason = "Network error: $msg"
            } finally {
                if (activeCall === imagenCall) activeCall = null
            }

            if (sawRateLimit) {
                adminRepository.recordKeyFailure(apiKey.id, ApiKeyStatus.RATE_LIMITED, keyErrorDetail)
            }
        }

        ImageGenResult.AllKeysFailed(lastFailureReason)
    }

    /**
     * Tests a single Gemini API key live using the automatic model fallback chain
     * (`gemini-2.5-flash` -> `gemini-2.5-flash-lite` -> `gemini-3-flash-preview`) on 429 / 404.
     */
    suspend fun testApiKey(apiKey: ApiKeyEntity): KeyTestOutcome =
        withContext(Dispatchers.IO) {
            val encodedKey = URLEncoder.encode(apiKey.keyValue.trim(), "UTF-8")
            val payload = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().apply {
                            put("role", "user")
                            put(
                                "parts",
                                JSONArray().put(JSONObject().put("text", "Reply with OK"))
                            )
                        }
                    )
                )
                put(
                    "generationConfig",
                    JSONObject().put("maxOutputTokens", 8)
                )
            }.toString()

            var finalStatus = ApiKeyStatus.UNTESTED
            var finalMessage: String? = "Connection failed"
            var sawRateLimit = false

            for ((modelIdx, modelId) in AUTO_FALLBACK_MODELS.withIndex()) {
                currentCoroutineContext().ensureActive()

                val encodedModel = URLEncoder.encode(modelId, "UTF-8")
                val url =
                    "https://generativelanguage.googleapis.com/v1beta/models/$encodedModel:generateContent?key=$encodedKey"

                val request = Request.Builder()
                    .url(url)
                    .post(payload.toRequestBody(jsonMediaType))
                    .build()

                var shouldTryNextModel = false
                try {
                    client.newCall(request).execute().use { resp ->
                        if (resp.isSuccessful) {
                            adminRepository.updateKeyTestStatus(apiKey.id, ApiKeyStatus.WORKING, null)
                            return@withContext KeyTestOutcome(apiKey.id, ApiKeyStatus.WORKING, "Verified live")
                        } else {
                            val body = resp.body?.string().orEmpty()
                            val (status, msg) = classifyHttpError(resp.code, body)
                            if (status == ApiKeyStatus.RATE_LIMITED) sawRateLimit = true
                            finalStatus = if (sawRateLimit) ApiKeyStatus.RATE_LIMITED else status
                            finalMessage = msg
                            if (isModelFallbackEligible(resp.code, body) &&
                                modelIdx < AUTO_FALLBACK_MODELS.lastIndex
                            ) {
                                shouldTryNextModel = true
                            }
                        }
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    finalStatus = ApiKeyStatus.UNTESTED
                    finalMessage = e.message ?: "Connection failed"
                }

                if (!shouldTryNextModel) break
            }

            adminRepository.updateKeyTestStatus(apiKey.id, finalStatus, finalMessage)
            KeyTestOutcome(apiKey.id, finalStatus, finalMessage)
        }

    private fun buildCleanImagePrompt(rawPrompt: String): String {
        val trimmed = rawPrompt.trim()
        val lower = trimmed.lowercase()
        val isLogoRequest = lower.contains("logo") || lower.contains("icon") || lower.contains("emblem")
        return if (isLogoRequest) {
            "High-resolution professional vector-style logo design, crisp clean typography, centered composition, studio lighting, modern aesthetic: $trimmed"
        } else {
            "High quality, crisp, detailed visual artwork: $trimmed"
        }
    }

    private fun buildChatRequestJson(
        systemInstruction: String,
        history: List<ChatMessageEntity>
    ): String {
        val root = JSONObject()

        if (systemInstruction.isNotBlank()) {
            root.put(
                "system_instruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemInstruction))
                )
            )
        }

        val contents = JSONArray()
        val validMessages = history
            .filter { !it.isError && (it.content.isNotBlank() || it.imagePath != null) }
            .takeLast(24)

        val recentImageIds = validMessages
            .filter { it.imagePath != null }
            .takeLast(3)
            .map { it.id }
            .toSet()

        for (msg in validMessages) {
            val apiRole = if (msg.role == "user") "user" else "model"
            val parts = JSONArray()

            if (msg.imagePath != null && msg.id in recentImageIds) {
                val base64 = imageManager.readImageAsBase64(msg.imagePath)
                if (!base64.isNullOrEmpty()) {
                    parts.put(
                        JSONObject().put(
                            "inline_data",
                            JSONObject().apply {
                                put("mime_type", msg.imageMimeType ?: "image/jpeg")
                                put("data", base64)
                            }
                        )
                    )
                }
            }

            if (msg.content.isNotBlank()) {
                parts.put(JSONObject().put("text", msg.content))
            } else if (parts.length() > 0) {
                parts.put(JSONObject().put("text", "Analyze this image in detail."))
            }

            if (parts.length() > 0) {
                contents.put(
                    JSONObject().apply {
                        put("role", apiRole)
                        put("parts", parts)
                    }
                )
            }
        }
        root.put("contents", contents)
        return root.toString()
    }

    private fun buildImageGenRequestJson(
        prompt: String,
        referenceImagePath: String?,
        referenceMimeType: String?
    ): String {
        val parts = JSONArray()
        if (!referenceImagePath.isNullOrBlank()) {
            val base64 = imageManager.readImageAsBase64(referenceImagePath)
            if (!base64.isNullOrEmpty()) {
                parts.put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject().apply {
                            put("mime_type", referenceMimeType ?: "image/jpeg")
                            put("data", base64)
                        }
                    )
                )
            }
        }
        parts.put(JSONObject().put("text", prompt))

        return JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("parts", parts)
                    }
                )
            )
            put(
                "generationConfig",
                JSONObject().put(
                    "responseModalities",
                    JSONArray().put("TEXT").put("IMAGE")
                )
            )
        }.toString()
    }

    private fun buildImagenPredictRequestJson(prompt: String): String {
        return JSONObject().apply {
            put(
                "instances",
                JSONArray().put(
                    JSONObject().put("prompt", prompt)
                )
            )
            put(
                "parameters",
                JSONObject().apply {
                    put("sampleCount", 1)
                    put("aspectRatio", "1:1")
                }
            )
        }.toString()
    }

    private data class ParsedImageGenPayload(
        val base64Image: String?,
        val mimeType: String?,
        val captionText: String
    )

    private fun extractImagenPrediction(jsonStr: String): ParsedImageGenPayload? {
        return try {
            val root = JSONObject(jsonStr)
            val predictions = root.optJSONArray("predictions") ?: return null
            if (predictions.length() == 0) return null
            val first = predictions.getJSONObject(0)
            val data = first.optString("bytesBase64Encoded", "")
            if (data.isBlank()) return null
            val mime = first.optString("mimeType", "image/png").ifBlank { "image/png" }
            ParsedImageGenPayload(
                base64Image = data,
                mimeType = mime,
                captionText = ""
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun extractGeneratedImageAndText(jsonStr: String): ParsedImageGenPayload? {
        return try {
            val root = JSONObject(jsonStr)
            val candidates = root.optJSONArray("candidates") ?: return null
            if (candidates.length() == 0) return null
            val content = candidates.getJSONObject(0).optJSONObject("content") ?: return null
            val parts = content.optJSONArray("parts") ?: return null

            var foundBase64: String? = null
            var foundMime: String? = null
            val textBuilder = StringBuilder()

            for (i in 0 until parts.length()) {
                val part = parts.getJSONObject(i)
                if (part.optBoolean("thought", false)) continue
                val text = part.optString("text", "")
                if (text.isNotEmpty()) {
                    if (textBuilder.isNotEmpty()) textBuilder.append("\n")
                    textBuilder.append(text)
                }

                val inlineObj = part.optJSONObject("inlineData") ?: part.optJSONObject("inline_data")
                if (inlineObj != null && foundBase64 == null) {
                    val data = inlineObj.optString("data", "")
                    if (data.isNotEmpty()) {
                        foundBase64 = data
                        foundMime = inlineObj.optString("mimeType")
                            .ifBlank { inlineObj.optString("mime_type", "image/png") }
                    }
                }
            }

            ParsedImageGenPayload(
                base64Image = foundBase64,
                mimeType = foundMime,
                captionText = textBuilder.toString().trim()
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun looksLikeCompleteJson(raw: String): Boolean {
        return try {
            JSONObject(raw)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun extractTextDelta(jsonStr: String): String? {
        return try {
            val obj = JSONObject(jsonStr)
            val candidates = obj.optJSONArray("candidates") ?: return ""
            if (candidates.length() == 0) return ""
            val content = candidates.getJSONObject(0).optJSONObject("content") ?: return ""
            val parts = content.optJSONArray("parts") ?: return ""
            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                val part = parts.getJSONObject(i)
                if (part.optBoolean("thought", false)) continue
                val text = part.optString("text", "")
                if (text.isNotEmpty()) sb.append(text)
            }
            sb.toString()
        } catch (_: Exception) {
            null
        }
    }

    private fun isModelFallbackEligible(httpCode: Int, errorBody: String): Boolean {
        if (httpCode == 429 || httpCode == 404 || httpCode == 503) return true
        val lower = errorBody.lowercase()
        return lower.contains("resource_exhausted") ||
            lower.contains("quota") ||
            lower.contains("rate limit") ||
            lower.contains("not_found") ||
            lower.contains("is not found") ||
            lower.contains("overloaded")
    }

    private fun classifyHttpError(httpCode: Int, errorBody: String): Pair<ApiKeyStatus, String> {
        val parsedMessage = try {
            JSONObject(errorBody).optJSONObject("error")?.optString("message").orEmpty()
        } catch (_: Exception) {
            ""
        }
        val combined = "$httpCode $parsedMessage $errorBody".lowercase()

        return when {
            httpCode == 429 ||
                combined.contains("resource_exhausted") ||
                combined.contains("quota") ||
                combined.contains("rate limit") -> {
                ApiKeyStatus.RATE_LIMITED to (
                    parsedMessage.ifBlank { "HTTP 429: Quota exceeded / rate limited" }
                    )
            }

            httpCode == 401 ||
                httpCode == 403 ||
                combined.contains("api_key_invalid") ||
                combined.contains("api key not valid") ||
                combined.contains("permission_denied") -> {
                ApiKeyStatus.INVALID to (
                    parsedMessage.ifBlank { "HTTP $httpCode: Invalid or unauthorized API key" }
                    )
            }

            else -> {
                ApiKeyStatus.INVALID to (
                    parsedMessage.ifBlank { "HTTP $httpCode error" }
                    )
            }
        }
    }
}
