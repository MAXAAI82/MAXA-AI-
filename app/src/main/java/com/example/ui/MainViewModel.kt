package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.agent.AgentAction
import com.example.agent.AgentStateHub
import com.example.agent.ImageIntentRouter
import com.example.agent.NexusAccessibilityService
import com.example.agent.ScreenCaptureManager
import com.example.agent.VoiceAgentService
import com.example.agent.VoiceCommandRouter
import com.example.data.local.AdminSettings
import com.example.data.local.AdminSettingsStore
import com.example.data.local.ApiKeyEntity
import com.example.data.local.AppDatabase
import com.example.data.local.ChatImageManager
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatSessionEntity
import com.example.data.remote.AuthUserInfo
import com.example.data.remote.FirestoreAdminRepository
import com.example.data.remote.FirestoreChatRepository
import com.example.data.remote.FirestoreUserProfileRepository
import com.example.data.remote.UserMemoryItem
import com.example.data.repository.AdminRepository
import com.example.data.repository.ChatRepository
import com.example.data.repository.FirestoreMemoryRepository
import com.example.data.repository.LocalAdminRepository
import com.example.data.repository.LocalChatRepository
import com.example.data.repository.LocalMemoryRepository
import com.example.data.repository.MemoryRepository
import com.example.model.ApiKeyStatus
import com.example.model.AssistantMode
import com.example.network.GeminiApiEngine
import com.example.network.ImageGenResult
import com.example.network.StreamResult
import com.example.ui.components.OrbVoiceState
import com.example.voice.ChatExportFormatter
import com.example.voice.TtsManager
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    application: Application,
    val currentUser: AuthUserInfo = AuthUserInfo.GUEST,
    firestore: FirebaseFirestore? = null
) : AndroidViewModel(application) {

    val isCloudSyncActive: Boolean = !currentUser.isGuest && firestore != null

    private val database = AppDatabase.getInstance(application)
    private val settingsStore = AdminSettingsStore(application)
    private val imageManager = ChatImageManager(application)
    private val ttsManager = TtsManager(application)

    private val firestoreAdminRepo: FirestoreAdminRepository? = if (isCloudSyncActive) {
        FirestoreAdminRepository(firestore!!, currentUser.uid, settingsStore)
    } else {
        null
    }

    private val chatRepository: ChatRepository = if (isCloudSyncActive) {
        FirestoreChatRepository(firestore!!, currentUser.uid)
    } else {
        LocalChatRepository(database.chatDao())
    }

    private val adminRepository: AdminRepository = firestoreAdminRepo ?: LocalAdminRepository(
        apiKeyDao = database.apiKeyDao(),
        settingsStore = settingsStore
    )

    private val userProfileRepository: FirestoreUserProfileRepository? = if (isCloudSyncActive) {
        FirestoreUserProfileRepository(firestore!!)
    } else {
        null
    }

    private val memoryRepository: MemoryRepository = if (isCloudSyncActive) {
        FirestoreMemoryRepository(firestore!!, currentUser.uid)
    } else {
        LocalMemoryRepository(application)
    }

    private val geminiEngine = GeminiApiEngine(
        adminRepository = adminRepository,
        imageManager = imageManager,
        memoryPromptProvider = { memoryRepository.buildPromptMemoryBlock() }
    )

    val userMemories: StateFlow<List<UserMemoryItem>> = memoryRepository.observeMemories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val speakingMessageId: StateFlow<String?> = ttsManager.speakingMessageId

    // Chat Sessions & Active Session
    val sessions: StateFlow<List<ChatSessionEntity>> = chatRepository.observeSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeSessionId = MutableStateFlow<String?>(null)
    val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

    val messages: StateFlow<List<ChatMessageEntity>> = _activeSessionId
        .flatMapLatest { sessionId ->
            if (sessionId == null) flowOf(emptyList())
            else chatRepository.observeMessages(sessionId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Pending Attached Image for Vision Analysis / Creative Editing
    private val _pendingImageUri = MutableStateFlow<Uri?>(null)
    val pendingImageUri: StateFlow<Uri?> = _pendingImageUri.asStateFlow()

    // Streaming / Generation State
    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _isGeneratingImage = MutableStateFlow(false)
    val isGeneratingImage: StateFlow<Boolean> = _isGeneratingImage.asStateFlow()

    private val _streamingMessageId = MutableStateFlow<String?>(null)
    val streamingMessageId: StateFlow<String?> = _streamingMessageId.asStateFlow()

    private val _streamingText = MutableStateFlow("")
    val streamingText: StateFlow<String> = _streamingText.asStateFlow()

    private var generationJob: Job? = null
    private var generationStartedAtMs: Long = 0L

    // Live Voice Mode (Two-Way Hands-Free Human-Like Conversation)
    private val _isLiveVoiceMode = MutableStateFlow(false)
    val isLiveVoiceMode: StateFlow<Boolean> = _isLiveVoiceMode.asStateFlow()

    private val _liveVoiceState = MutableStateFlow(OrbVoiceState.IDLE)
    val liveVoiceState: StateFlow<OrbVoiceState> = _liveVoiceState.asStateFlow()

    private val _liveUserTranscript = MutableStateFlow("")
    val liveUserTranscript: StateFlow<String> = _liveUserTranscript.asStateFlow()

    private val _liveAiSubtitle = MutableStateFlow("")
    val liveAiSubtitle: StateFlow<String> = _liveAiSubtitle.asStateFlow()

    private val _liveListenEpoch = MutableStateFlow(0L)
    val liveListenEpoch: StateFlow<Long> = _liveListenEpoch.asStateFlow()

    private var liveRelistenJob: Job? = null

    // Admin State
    val apiKeys: StateFlow<List<ApiKeyEntity>> = adminRepository.observeApiKeys()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val hasActiveApiKeys: StateFlow<Boolean> = apiKeys
        .map { keys -> keys.any { it.isActive } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val adminSettings: StateFlow<AdminSettings> = adminRepository.observeSettings()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AdminSettings())

    private val _showAdminLoginDialog = MutableStateFlow(false)
    val showAdminLoginDialog: StateFlow<Boolean> = _showAdminLoginDialog.asStateFlow()

    private val _adminLoginError = MutableStateFlow<String?>(null)
    val adminLoginError: StateFlow<String?> = _adminLoginError.asStateFlow()

    private val _isAdminPanelOpen = MutableStateFlow(false)
    val isAdminPanelOpen: StateFlow<Boolean> = _isAdminPanelOpen.asStateFlow()

    private val _isAdminAuthenticated = MutableStateFlow(false)
    val isAdminAuthenticated: StateFlow<Boolean> = _isAdminAuthenticated.asStateFlow()

    private val _isTestingAllKeys = MutableStateFlow(false)
    val isTestingAllKeys: StateFlow<Boolean> = _isTestingAllKeys.asStateFlow()

    private val _testingKeyIds = MutableStateFlow<Set<String>>(emptySet())
    val testingKeyIds: StateFlow<Set<String>> = _testingKeyIds.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    // Hidden 5-rapid-taps detector on App Logo / Title
    private val logoTapTimestamps = ArrayDeque<Long>()

    init {
        AgentStateHub.attachAdminRepository(adminRepository)
        AgentStateHub.attachMemoryRepository(memoryRepository)
        if (isCloudSyncActive) {
            viewModelScope.launch {
                userProfileRepository?.syncUserProfile(currentUser)
            }
            firestoreAdminRepo?.let { repo ->
                viewModelScope.launch {
                    repo.lastCloudSyncError.filterNotNull().collect { err ->
                        _snackbarMessage.value = err
                        repo.clearSyncError()
                    }
                }
            }
        }
    }

    companion object {
        private const val ADMIN_SECRET_PASSCODE = "PK2009"
        private const val ADMIN_SLASH_COMMAND = "/admin"
        private const val LOGO_TAP_THRESHOLD = 5
        private const val LOGO_TAP_WINDOW_MS = 4500L
        const val CONFIGURING_NOTICE =
            "AI service is currently being configured by the Admin. Please check back shortly."
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun postNotice(message: String) {
        _snackbarMessage.value = message
    }

    fun toggleSpeakMessage(messageId: String, content: String) {
        val started = ttsManager.toggleSpeak(messageId, content)
        if (!started) {
            _snackbarMessage.value = "Nothing to read aloud in this message."
        }
    }

    fun stopSpeaking() {
        ttsManager.stop()
    }

    fun buildExportTranscript(): Pair<String, String>? {
        val currentMessages = messages.value
        if (currentMessages.isEmpty()) return null
        val sessionId = _activeSessionId.value
        val title = sessions.value.firstOrNull { it.id == sessionId }?.title ?: "MAXA AI Chat"
        return ChatExportFormatter.buildTranscript(
            sessionTitle = title,
            messages = currentMessages
        )
    }

    fun setPendingImage(uri: Uri?) {
        _pendingImageUri.value = uri
    }

    fun clearPendingImage() {
        _pendingImageUri.value = null
    }

    fun downloadImageToGallery(filePath: String, mimeType: String?) {
        viewModelScope.launch {
            val result = imageManager.downloadToGallery(filePath, mimeType)
            result.fold(
                onSuccess = { msg -> _snackbarMessage.value = msg },
                onFailure = { err ->
                    _snackbarMessage.value = err.message ?: "Failed to save image to gallery."
                }
            )
        }
    }

    // --- Persistent Personal Memory CRUD ---

    fun addManualMemory(category: String, fact: String) {
        val clean = fact.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val saved = memoryRepository.saveFact(category, clean)
            _snackbarMessage.value = if (saved) {
                "Memory saved."
            } else {
                "That memory is already saved."
            }
        }
    }

    fun deleteMemory(memoryId: String) {
        viewModelScope.launch {
            memoryRepository.deleteMemory(memoryId)
            _snackbarMessage.value = "Memory removed."
        }
    }

    fun clearAllMemories() {
        viewModelScope.launch {
            memoryRepository.clearAllMemories()
            _snackbarMessage.value = "All personal memories cleared."
        }
    }

    /**
     * One-tap Screen Vision ("Ask About Screen"): captures a single MediaProjection screenshot
     * frame (plus Accessibility UI tree if connected), sends it with [rawQuestion] to
     * `gemini-2.5-flash`, displays the response in chat, AND speaks the answer aloud immediately.
     */
    fun askAboutCurrentScreen(rawQuestion: String) {
        if (_isGenerating.value) return
        if (!hasActiveApiKeys.value) {
            _snackbarMessage.value = CONFIGURING_NOTICE
            return
        }
        val appCtx = getApplication<Application>()
        val question = rawQuestion.trim().ifBlank {
            "What is on my screen right now? Explain clearly and concisely."
        }

        generationJob = viewModelScope.launch {
            val sessionId = ensureActiveSession(AssistantMode.GENERAL, "Screen Vision: $question")
            val userMsg = ChatMessageEntity(
                sessionId = sessionId,
                role = "user",
                content = question,
                timestamp = System.currentTimeMillis()
            )
            chatRepository.addMessage(userMsg)

            val aiMsg = ChatMessageEntity(
                sessionId = sessionId,
                role = "model",
                content = "",
                timestamp = System.currentTimeMillis() + 1
            )
            chatRepository.addMessage(aiMsg)

            generationStartedAtMs = System.currentTimeMillis()
            _isGenerating.value = true
            _isGeneratingImage.value = false
            _streamingMessageId.value = aiMsg.id
            _streamingText.value = ""

            try {
                // Brief settle window so any permission dialog closes cleanly before capture
                delay(220L)
                val frameB64 = if (ScreenCaptureManager.isReady) {
                    ScreenCaptureManager.captureScreenJpegBase64(appCtx)
                } else {
                    null
                }
                val screenTree = NexusAccessibilityService.instance?.extractScreenContextText()

                if (frameB64 == null && screenTree.isNullOrBlank()) {
                    val notice = "Screen Vision is not active yet. Tap the Screen Vision button to allow screen capture."
                    chatRepository.updateMessage(aiMsg.id, notice, isError = true)
                    return@launch
                }

                when (
                    val result = geminiEngine.generateAgentReplyWithVision(
                        userPrompt = question,
                        screenJpegBase64 = frameB64,
                        screenAccessibilityTree = screenTree
                    )
                ) {
                    is StreamResult.Success -> {
                        val parsed = VoiceCommandRouter.parseReply(result.fullText)
                        for (mem in parsed.memories) {
                            memoryRepository.saveFact(mem.category, mem.fact)
                        }
                        val cleanFinal = parsed.spokenText.ifBlank { "I analyzed your screen." }
                        chatRepository.updateMessage(aiMsg.id, cleanFinal, isError = false)
                        AgentStateHub.updateLastSpokenReply(cleanFinal)
                        // Speak the Screen Vision answer aloud immediately!
                        ttsManager.toggleSpeak(aiMsg.id, cleanFinal)
                    }

                    StreamResult.NoActiveKeys -> {
                        chatRepository.updateMessage(aiMsg.id, CONFIGURING_NOTICE, isError = true)
                    }

                    is StreamResult.AllKeysFailed -> {
                        chatRepository.updateMessage(
                            aiMsg.id,
                            "Could not analyze the screen right now. Please try again shortly.",
                            isError = true
                        )
                    }
                }
            } catch (_: CancellationException) {
                chatRepository.updateMessage(aiMsg.id, "*Screen Vision cancelled.*", isError = false)
            } finally {
                _isGenerating.value = false
                _isGeneratingImage.value = false
                _streamingMessageId.value = null
                _streamingText.value = ""
            }
        }
    }

    // --- Hidden Admin Triggers ---

    fun onLogoOrTitleTapped(): Boolean {
        val now = System.currentTimeMillis()
        while (logoTapTimestamps.isNotEmpty() && now - logoTapTimestamps.first() > LOGO_TAP_WINDOW_MS) {
            logoTapTimestamps.removeFirst()
        }
        logoTapTimestamps.addLast(now)
        if (logoTapTimestamps.size >= LOGO_TAP_THRESHOLD) {
            logoTapTimestamps.clear()
            triggerAdminAccess()
            return true
        }
        return false
    }

    private fun triggerAdminAccess() {
        if (_isLiveVoiceMode.value) {
            exitLiveVoiceMode()
        }
        if (_isAdminAuthenticated.value) {
            _isAdminPanelOpen.value = true
        } else {
            _adminLoginError.value = null
            _showAdminLoginDialog.value = true
        }
    }

    // --- Live Voice Mode (Continuous Two-Way Hands-Free Voice AI) ---

    fun enterLiveVoiceMode(languageTag: String = com.example.voice.VoiceInputLanguage.HINGLISH.bcp47Tag) {
        if (_isLiveVoiceMode.value) return
        stopGenerating(userInitiated = false)
        ttsManager.stop()
        liveRelistenJob?.cancel()
        _isLiveVoiceMode.value = true
        _liveUserTranscript.value = ""
        _liveAiSubtitle.value = ""
        _liveVoiceState.value = OrbVoiceState.LISTENING
        _liveListenEpoch.value = _liveListenEpoch.value + 1L
        // Keep persistent Foreground Service + floating 3D orb armed for seamless app switching
        VoiceAgentService.prepareLiveCall(getApplication(), languageTag)
    }

    fun exitLiveVoiceMode() {
        if (!_isLiveVoiceMode.value) return
        liveRelistenJob?.cancel()
        liveRelistenJob = null
        stopGenerating(userInitiated = false)
        ttsManager.stop()
        _isLiveVoiceMode.value = false
        _liveVoiceState.value = OrbVoiceState.IDLE
        _liveUserTranscript.value = ""
        _liveAiSubtitle.value = ""
        VoiceAgentService.endLiveCall(getApplication())
    }

    fun interruptLiveVoiceSpeaking() {
        if (!_isLiveVoiceMode.value) return
        if (_liveVoiceState.value == OrbVoiceState.SPEAKING) {
            liveRelistenJob?.cancel()
            ttsManager.stop()
            _liveVoiceState.value = OrbVoiceState.LISTENING
            _liveUserTranscript.value = ""
            _liveListenEpoch.value = _liveListenEpoch.value + 1L
        }
    }

    fun updateLiveVoicePartialTranscript(partial: String) {
        if (_isLiveVoiceMode.value) {
            _liveUserTranscript.value = partial
        }
    }

    fun scheduleLiveVoiceRelisten(delayMs: Long = 450L) {
        if (!_isLiveVoiceMode.value) return
        if (_liveVoiceState.value != OrbVoiceState.LISTENING) return
        liveRelistenJob?.cancel()
        liveRelistenJob = viewModelScope.launch {
            delay(delayMs)
            if (_isLiveVoiceMode.value && _liveVoiceState.value == OrbVoiceState.LISTENING) {
                _liveListenEpoch.value = _liveListenEpoch.value + 1L
            }
        }
    }

    /**
     * Automatically sends a completed spoken sentence in Live Voice Mode to Gemini,
     * speaks the clean natural reply aloud via TTS, and seamlessly reopens the mic
     * once Nexus AI finishes talking.
     */
    fun sendLiveVoiceUtterance(rawSpoken: String) {
        val spoken = rawSpoken.trim()
        if (!_isLiveVoiceMode.value || spoken.isEmpty()) {
            scheduleLiveVoiceRelisten(350L)
            return
        }

        if (spoken.equals(ADMIN_SLASH_COMMAND, ignoreCase = true)) {
            triggerAdminAccess()
            return
        }

        if (_isGenerating.value) return

        liveRelistenJob?.cancel()
        _liveUserTranscript.value = spoken

        if (!hasActiveApiKeys.value) {
            _liveAiSubtitle.value = CONFIGURING_NOTICE
            _liveVoiceState.value = OrbVoiceState.SPEAKING
            ttsManager.speakForLiveVoice("live_configuring", CONFIGURING_NOTICE) {
                if (_isLiveVoiceMode.value) {
                    _liveVoiceState.value = OrbVoiceState.LISTENING
                    scheduleLiveVoiceRelisten(400L)
                }
            }
            return
        }

        _liveVoiceState.value = OrbVoiceState.THINKING
        _liveAiSubtitle.value = ""

        generationJob = viewModelScope.launch {
            val recentHistory = _activeSessionId.value
                ?.let { chatRepository.getMessages(it) }
                .orEmpty()
            val imageDecision = ImageIntentRouter.detectImageIntent(
                prompt = spoken,
                attachedImagePath = null,
                attachedImageMimeType = null,
                recentMessages = recentHistory
            )

            val sessionId = ensureActiveSession(AssistantMode.GENERAL, spoken)

            val userMsg = ChatMessageEntity(
                sessionId = sessionId,
                role = "user",
                content = spoken,
                timestamp = System.currentTimeMillis()
            )
            chatRepository.addMessage(userMsg)

            val aiMsg = ChatMessageEntity(
                sessionId = sessionId,
                role = "model",
                content = "",
                timestamp = System.currentTimeMillis() + 1
            )
            chatRepository.addMessage(aiMsg)

            _isGenerating.value = true
            _isGeneratingImage.value = imageDecision.shouldGenerateImage
            _streamingMessageId.value = aiMsg.id
            _streamingText.value = ""

            var finalReplyText = ""
            var isErrorReply = false
            var executedMediaLaunch = false

            try {
                if (imageDecision.shouldGenerateImage) {
                    val (reply, isErr) = runImageGenerationForMessage(
                        aiMsgId = aiMsg.id,
                        prompt = imageDecision.effectivePrompt,
                        referenceImagePath = imageDecision.referenceImagePath,
                        referenceMimeType = imageDecision.referenceMimeType,
                        voiceFriendlyCaption = true
                    )
                    finalReplyText = reply
                    isErrorReply = isErr
                } else {
                    val appCtx = getApplication<Application>()
                    val isScreenQuery = VoiceCommandRouter.isScreenVisionQuery(spoken)

                    val result = if (isScreenQuery && (ScreenCaptureManager.isReady || NexusAccessibilityService.instance != null)) {
                        val frameB64 = if (ScreenCaptureManager.isReady) {
                            ScreenCaptureManager.captureScreenJpegBase64(appCtx)
                        } else null
                        val screenTree = NexusAccessibilityService.instance?.extractScreenContextText()
                        geminiEngine.generateAgentReplyWithVision(
                            userPrompt = spoken,
                            screenJpegBase64 = frameB64,
                            screenAccessibilityTree = screenTree
                        )
                    } else {
                        val history = chatRepository.getMessages(sessionId)
                        geminiEngine.streamChatWithFailover(
                            history = history,
                            mode = AssistantMode.GENERAL,
                            isVoiceMode = true,
                            onChunk = { accumulated ->
                                val cleanLive = VoiceCommandRouter.parseReply(accumulated).spokenText
                                _streamingText.value = cleanLive
                                if (_isLiveVoiceMode.value) {
                                    _liveAiSubtitle.value = TtsManager.stripMarkdownForSpeech(cleanLive)
                                }
                            }
                        )
                    }

                    when (result) {
                        is StreamResult.Success -> {
                            val taggedImagePrompt = ImageIntentRouter.extractModelImageTagPrompt(result.fullText)
                            val modelRefusedImage = ImageIntentRouter.looksLikeImageRefusal(result.fullText)
                            if (taggedImagePrompt != null || modelRefusedImage) {
                                _isGeneratingImage.value = true
                                _streamingText.value = ""
                                val fallbackPrompt = taggedImagePrompt
                                    ?: ImageIntentRouter.buildContextualPrompt(spoken, recentHistory)
                                val inheritedRef = resolveFallbackReferenceImage(spoken, null, null, recentHistory)
                                val (reply, isErr) = runImageGenerationForMessage(
                                    aiMsgId = aiMsg.id,
                                    prompt = fallbackPrompt,
                                    referenceImagePath = inheritedRef.first,
                                    referenceMimeType = inheritedRef.second,
                                    voiceFriendlyCaption = true
                                )
                                finalReplyText = reply
                                isErrorReply = isErr
                            } else {
                                val parsed = VoiceCommandRouter.parseReply(result.fullText)
                                VoiceCommandRouter.detectExplicitUserMemory(spoken)?.let { mem ->
                                    memoryRepository.saveFact(mem.category, mem.fact)
                                }
                                for (mem in parsed.memories) {
                                    memoryRepository.saveFact(mem.category, mem.fact)
                                }
                                val actionsToRun = if (parsed.actions.isEmpty()) {
                                    listOfNotNull(VoiceCommandRouter.detectDirectDeviceAction(spoken))
                                } else {
                                    parsed.actions
                                }
                                val actionFeedback = executeParsedJarvisActions(actionsToRun)
                                executedMediaLaunch = actionsToRun.any { it is AgentAction.PlayYouTube } &&
                                    NexusAccessibilityService.instance != null
                                finalReplyText = parsed.spokenText.ifBlank { actionFeedback.ifBlank { "Done." } }
                                chatRepository.updateMessage(
                                    messageId = aiMsg.id,
                                    content = finalReplyText,
                                    isError = false
                                )
                            }
                        }

                        StreamResult.NoActiveKeys -> {
                            finalReplyText = CONFIGURING_NOTICE
                            isErrorReply = true
                            chatRepository.updateMessage(
                                messageId = aiMsg.id,
                                content = CONFIGURING_NOTICE,
                                isError = true
                            )
                        }

                        is StreamResult.AllKeysFailed -> {
                            finalReplyText = "Sorry, I couldn't connect right now. Please try again in a moment."
                            isErrorReply = true
                            chatRepository.updateMessage(
                                messageId = aiMsg.id,
                                content = finalReplyText,
                                isError = true
                            )
                        }
                    }
                }
            } catch (_: CancellationException) {
                if (finalReplyText.isBlank()) {
                    chatRepository.deleteMessage(aiMsg.id)
                }
                return@launch
            } finally {
                _isGenerating.value = false
                _isGeneratingImage.value = false
                _streamingMessageId.value = null
                _streamingText.value = ""
            }

            if (!_isLiveVoiceMode.value) return@launch

            val cleanSpokenReply = TtsManager.stripMarkdownForSpeech(finalReplyText)
            _liveAiSubtitle.value = cleanSpokenReply
            _liveVoiceState.value = OrbVoiceState.SPEAKING

            ttsManager.speakForLiveVoice(
                messageId = aiMsg.id,
                rawMarkdown = if (isErrorReply) finalReplyText else cleanSpokenReply
            ) {
                if (_isLiveVoiceMode.value) {
                    if (executedMediaLaunch) {
                        // Pause hands-free mic when YouTube video starts playing
                        exitLiveVoiceMode()
                    } else {
                        _liveVoiceState.value = OrbVoiceState.LISTENING
                        _liveUserTranscript.value = ""
                        scheduleLiveVoiceRelisten(320L)
                    }
                }
            }
        }
    }

    private fun executeParsedJarvisActions(actions: List<AgentAction>): String {
        if (actions.isEmpty()) return ""
        val appCtx = getApplication<Application>()
        var lastSummary = ""
        for (action in actions) {
            if (action is AgentAction.ReadScreen) continue
            val outcome = VoiceCommandRouter.executeAction(
                context = appCtx,
                action = action,
                requireAccessibilityForYouTubeAutoPlay = true
            )
            lastSummary = outcome.summary
            if (outcome.needsAccessibility) {
                AgentStateHub.requestAccessibilityPrompt(
                    reason = outcome.summary,
                    pendingYouTubeQuery = outcome.pendingYouTubeQuery
                )
            } else if (outcome.summary.isNotBlank()) {
                _snackbarMessage.value = outcome.summary
            }
        }
        return lastSummary
    }

    fun dismissAdminLogin() {
        _showAdminLoginDialog.value = false
        _adminLoginError.value = null
    }

    fun submitAdminPassword(enteredPassword: String) {
        if (enteredPassword.trim() == ADMIN_SECRET_PASSCODE) {
            _isAdminAuthenticated.value = true
            _showAdminLoginDialog.value = false
            _adminLoginError.value = null
            _isAdminPanelOpen.value = true
            firestoreAdminRepo?.let { repo ->
                viewModelScope.launch {
                    repo.authorizeAdminWithPasscode(ADMIN_SECRET_PASSCODE)
                }
            }
        } else {
            _adminLoginError.value = "Incorrect password. Access denied."
        }
    }

    fun closeAdminPanel() {
        _isAdminPanelOpen.value = false
    }

    fun logoutAdmin() {
        _isAdminAuthenticated.value = false
        _isAdminPanelOpen.value = false
        _snackbarMessage.value = "Admin session logged out."
    }

    // --- Chat & Sidebar Actions ---

    fun startNewChat() {
        if (_isLiveVoiceMode.value) exitLiveVoiceMode()
        stopGenerating(userInitiated = false)
        _activeSessionId.value = null
        _pendingImageUri.value = null
    }

    fun selectSession(session: ChatSessionEntity) {
        if (_isLiveVoiceMode.value) exitLiveVoiceMode()
        stopGenerating(userInitiated = false)
        _activeSessionId.value = session.id
        _pendingImageUri.value = null
    }

    fun renameSession(sessionId: String, newTitle: String) {
        viewModelScope.launch {
            chatRepository.renameSession(sessionId, newTitle)
        }
    }

    fun deleteSession(sessionId: String) {
        if (_activeSessionId.value == sessionId) {
            stopGenerating(userInitiated = false)
            _activeSessionId.value = null
        }
        viewModelScope.launch {
            chatRepository.deleteSession(sessionId)
        }
    }

    fun clearCurrentChat() {
        stopGenerating(userInitiated = false)
        ttsManager.stop()
        val sessionId = _activeSessionId.value ?: return
        viewModelScope.launch {
            chatRepository.clearSessionMessages(sessionId)
            chatRepository.renameSession(sessionId, "New Chat")
        }
    }

    /**
     * Regenerates the latest AI response using the last user prompt in the active chat.
     */
    fun regenerateLastResponse() {
        if (_isGenerating.value) return
        val sessionId = _activeSessionId.value ?: return
        if (!hasActiveApiKeys.value) {
            _snackbarMessage.value = CONFIGURING_NOTICE
            return
        }

        ttsManager.stop()

        generationJob = viewModelScope.launch {
            val allMessages = chatRepository.getMessages(sessionId)
            val lastUserIndex = allMessages.indexOfLast { it.role == "user" }
            if (lastUserIndex == -1) return@launch

            val lastUserMsg = allMessages[lastUserIndex]
            val priorHistory = allMessages.subList(0, lastUserIndex)
            val imageDecision = ImageIntentRouter.detectImageIntent(
                prompt = lastUserMsg.content,
                attachedImagePath = lastUserMsg.imagePath,
                attachedImageMimeType = lastUserMsg.imageMimeType,
                recentMessages = priorHistory
            )
            // Remove trailing AI responses after the last user message
            for (idx in (lastUserIndex + 1) until allMessages.size) {
                chatRepository.deleteMessage(allMessages[idx].id)
            }

            // Insert fresh placeholder AI message
            val aiMsg = ChatMessageEntity(
                sessionId = sessionId,
                role = "model",
                content = "",
                timestamp = System.currentTimeMillis() + 1
            )
            chatRepository.addMessage(aiMsg)

            generationStartedAtMs = System.currentTimeMillis()
            _isGenerating.value = true
            _isGeneratingImage.value = imageDecision.shouldGenerateImage
            _streamingMessageId.value = aiMsg.id
            _streamingText.value = ""

            var lastAccumulated = ""
            try {
                if (imageDecision.shouldGenerateImage) {
                    runImageGenerationForMessage(
                        aiMsgId = aiMsg.id,
                        prompt = imageDecision.effectivePrompt,
                        referenceImagePath = imageDecision.referenceImagePath,
                        referenceMimeType = imageDecision.referenceMimeType
                    )
                } else {
                    val history = chatRepository.getMessages(sessionId)
                        .filter { it.id != aiMsg.id }
                    when (
                        val result = geminiEngine.streamChatWithFailover(
                            history = history,
                            mode = AssistantMode.GENERAL,
                            onChunk = { accumulated ->
                                val cleanChunk = VoiceCommandRouter.parseReply(accumulated).spokenText
                                lastAccumulated = cleanChunk
                                _streamingText.value = cleanChunk
                            }
                        )
                    ) {
                        is StreamResult.Success -> {
                            val taggedImagePrompt = ImageIntentRouter.extractModelImageTagPrompt(result.fullText)
                            val modelRefusedImage = ImageIntentRouter.looksLikeImageRefusal(result.fullText)
                            if (taggedImagePrompt != null || modelRefusedImage) {
                                _isGeneratingImage.value = true
                                _streamingText.value = ""
                                val fallbackPrompt = taggedImagePrompt
                                    ?: ImageIntentRouter.buildContextualPrompt(lastUserMsg.content, priorHistory)
                                val inheritedRef = resolveFallbackReferenceImage(
                                    lastUserMsg.content,
                                    lastUserMsg.imagePath,
                                    lastUserMsg.imageMimeType,
                                    priorHistory
                                )
                                runImageGenerationForMessage(
                                    aiMsgId = aiMsg.id,
                                    prompt = fallbackPrompt,
                                    referenceImagePath = inheritedRef.first,
                                    referenceMimeType = inheritedRef.second
                                )
                            } else {
                                val parsed = VoiceCommandRouter.parseReply(result.fullText)
                                chatRepository.updateMessage(
                                    messageId = aiMsg.id,
                                    content = parsed.spokenText.ifBlank { result.fullText },
                                    isError = false
                                )
                            }
                        }

                        StreamResult.NoActiveKeys -> {
                            chatRepository.updateMessage(
                                messageId = aiMsg.id,
                                content = CONFIGURING_NOTICE,
                                isError = true
                            )
                        }

                        is StreamResult.AllKeysFailed -> {
                            chatRepository.updateMessage(
                                messageId = aiMsg.id,
                                content = "Unable to reach the AI service right now. All configured API keys are currently unavailable or rate-limited. Please try again shortly.",
                                isError = true
                            )
                        }
                    }
                }
            } catch (_: CancellationException) {
                val partial = lastAccumulated.trim()
                if (partial.isNotEmpty()) {
                    chatRepository.updateMessage(
                        messageId = aiMsg.id,
                        content = "$partial\n\n*— Generation stopped*",
                        isError = false
                    )
                } else {
                    chatRepository.updateMessage(
                        messageId = aiMsg.id,
                        content = "*Generation stopped.*",
                        isError = false
                    )
                }
            } finally {
                _isGenerating.value = false
                _isGeneratingImage.value = false
                _streamingMessageId.value = null
                _streamingText.value = ""
            }
        }
    }

    /**
     * Handles user message submission (text, vision image attachment, or Image Studio generation).
     * Intercepts `/admin` cleanly to trigger the Secret Admin Panel.
     */
    fun sendMessage(rawText: String) {
        val text = rawText.trim()
        val attachedUri = _pendingImageUri.value

        if (text.isEmpty() && attachedUri == null) return

        // Hidden trigger #2: Typing /admin in chat box and pressing Send
        if (text.equals(ADMIN_SLASH_COMMAND, ignoreCase = true)) {
            _pendingImageUri.value = null
            triggerAdminAccess()
            return
        }

        if (_isGenerating.value) return

        // Friendly notice if Admin has not added any active Gemini API keys yet
        if (!hasActiveApiKeys.value) {
            _snackbarMessage.value = CONFIGURING_NOTICE
            return
        }

        val promptText = text.ifEmpty { "Analyze this image in detail." }

        // Clear attachment preview immediately on send
        _pendingImageUri.value = null

        generationJob = viewModelScope.launch {
            val savedAttachment = if (attachedUri != null) {
                imageManager.persistPickedImage(attachedUri)
            } else {
                null
            }

            // Read recent conversation history BEFORE inserting the new turn so context-aware
            // follow-ups like "tum bana kar do", "bana do", or "edit this" see prior logo/image discussion
            val recentHistory = _activeSessionId.value
                ?.let { chatRepository.getMessages(it) }
                .orEmpty()

            val imageDecision = ImageIntentRouter.detectImageIntent(
                prompt = promptText,
                attachedImagePath = savedAttachment?.filePath,
                attachedImageMimeType = savedAttachment?.mimeType,
                recentMessages = recentHistory
            )

            val sessionId = ensureActiveSession(AssistantMode.GENERAL, promptText)

            // Save user message (with optional attached image path)
            val userMsg = ChatMessageEntity(
                sessionId = sessionId,
                role = "user",
                content = promptText,
                timestamp = System.currentTimeMillis(),
                imagePath = savedAttachment?.filePath,
                imageMimeType = savedAttachment?.mimeType
            )
            chatRepository.addMessage(userMsg)

            // Create placeholder assistant message
            val aiMsg = ChatMessageEntity(
                sessionId = sessionId,
                role = "model",
                content = "",
                timestamp = System.currentTimeMillis() + 1
            )
            chatRepository.addMessage(aiMsg)

            generationStartedAtMs = System.currentTimeMillis()
            _isGenerating.value = true
            _isGeneratingImage.value = imageDecision.shouldGenerateImage
            _streamingMessageId.value = aiMsg.id
            _streamingText.value = ""

            var lastAccumulated = ""
            try {
                if (imageDecision.shouldGenerateImage) {
                    runImageGenerationForMessage(
                        aiMsgId = aiMsg.id,
                        prompt = imageDecision.effectivePrompt,
                        referenceImagePath = imageDecision.referenceImagePath,
                        referenceMimeType = imageDecision.referenceMimeType
                    )
                } else {
                    val appCtx = getApplication<Application>()
                    val isScreenQuery = VoiceCommandRouter.isScreenVisionQuery(promptText)
                    val result = if (isScreenQuery &&
                        savedAttachment == null &&
                        (ScreenCaptureManager.isReady || NexusAccessibilityService.instance != null)
                    ) {
                        val frameB64 = if (ScreenCaptureManager.isReady) {
                            ScreenCaptureManager.captureScreenJpegBase64(appCtx)
                        } else null
                        val screenTree = NexusAccessibilityService.instance?.extractScreenContextText()
                        geminiEngine.generateAgentReplyWithVision(
                            userPrompt = promptText,
                            screenJpegBase64 = frameB64,
                            screenAccessibilityTree = screenTree
                        )
                    } else {
                        val history = chatRepository.getMessages(sessionId)
                        geminiEngine.streamChatWithFailover(
                            history = history,
                            mode = AssistantMode.GENERAL,
                            onChunk = { accumulated ->
                                val cleanChunk = VoiceCommandRouter.parseReply(accumulated).spokenText
                                lastAccumulated = cleanChunk
                                _streamingText.value = cleanChunk
                            }
                        )
                    }

                    when (result) {
                        is StreamResult.Success -> {
                            // Second-layer anti-refusal safety net:
                            // If Gemini emitted <MAXA_GENERATE_IMAGE> OR mistakenly claimed it cannot
                            // generate/edit images, immediately invoke gemini-2.5-flash-image instead!
                            val taggedImagePrompt = ImageIntentRouter.extractModelImageTagPrompt(result.fullText)
                            val modelRefusedImage = ImageIntentRouter.looksLikeImageRefusal(result.fullText)
                            if (taggedImagePrompt != null || modelRefusedImage) {
                                _isGeneratingImage.value = true
                                _streamingText.value = ""
                                val fallbackPrompt = taggedImagePrompt
                                    ?: ImageIntentRouter.buildContextualPrompt(promptText, recentHistory)
                                val inheritedRef = resolveFallbackReferenceImage(
                                    promptText,
                                    savedAttachment?.filePath,
                                    savedAttachment?.mimeType,
                                    recentHistory
                                )
                                runImageGenerationForMessage(
                                    aiMsgId = aiMsg.id,
                                    prompt = fallbackPrompt,
                                    referenceImagePath = inheritedRef.first,
                                    referenceMimeType = inheritedRef.second
                                )
                            } else {
                                val parsed = VoiceCommandRouter.parseReply(result.fullText)
                                VoiceCommandRouter.detectExplicitUserMemory(promptText)?.let { mem ->
                                    memoryRepository.saveFact(mem.category, mem.fact)
                                }
                                for (mem in parsed.memories) {
                                    memoryRepository.saveFact(mem.category, mem.fact)
                                }
                                val actionsToRun = if (parsed.actions.isEmpty()) {
                                    listOfNotNull(VoiceCommandRouter.detectDirectDeviceAction(promptText))
                                } else {
                                    parsed.actions
                                }
                                val actionNote = executeParsedJarvisActions(actionsToRun)
                                val cleanFinal = parsed.spokenText.ifBlank { actionNote.ifBlank { "Done." } }
                                chatRepository.updateMessage(
                                    messageId = aiMsg.id,
                                    content = cleanFinal,
                                    isError = false
                                )
                                if (isScreenQuery && savedAttachment == null) {
                                    ttsManager.toggleSpeak(aiMsg.id, cleanFinal)
                                }
                            }
                        }

                        StreamResult.NoActiveKeys -> {
                            chatRepository.updateMessage(
                                messageId = aiMsg.id,
                                content = CONFIGURING_NOTICE,
                                isError = true
                            )
                        }

                        is StreamResult.AllKeysFailed -> {
                            chatRepository.updateMessage(
                                messageId = aiMsg.id,
                                content = "Unable to reach the AI service right now. All configured API keys are currently unavailable or rate-limited. Please try again shortly.",
                                isError = true
                            )
                        }
                    }
                }
            } catch (_: CancellationException) {
                val partial = lastAccumulated.trim()
                if (partial.isNotEmpty()) {
                    chatRepository.updateMessage(
                        messageId = aiMsg.id,
                        content = "$partial\n\n*— Generation stopped*",
                        isError = false
                    )
                } else {
                    chatRepository.updateMessage(
                        messageId = aiMsg.id,
                        content = "*Generation stopped.*",
                        isError = false
                    )
                }
            } finally {
                _isGenerating.value = false
                _isGeneratingImage.value = false
                _streamingMessageId.value = null
                _streamingText.value = ""
            }
        }
    }

    fun stopGenerating(userInitiated: Boolean = true) {
        if (!_isGenerating.value) return
        // Prevent accidental double-tap on Send from immediately cancelling generation
        if (userInitiated && System.currentTimeMillis() - generationStartedAtMs < 650L) {
            return
        }
        geminiEngine.cancelActiveStream()
        generationJob?.cancel()
        generationJob = null
    }

    /**
     * Executes direct `gemini-2.5-flash-image:generateContent` image/logo generation or editing
     * and persists the returned image into [aiMsgId] so it renders inside the chat bubble with
     * the Save to Gallery button.
     */
    private suspend fun runImageGenerationForMessage(
        aiMsgId: String,
        prompt: String,
        referenceImagePath: String?,
        referenceMimeType: String?,
        voiceFriendlyCaption: Boolean = false
    ): Pair<String, Boolean> {
        return when (
            val imgResult = geminiEngine.generateImageWithFailover(
                prompt = prompt,
                referenceImagePath = referenceImagePath,
                referenceMimeType = referenceMimeType
            )
        ) {
            is ImageGenResult.Success -> {
                val caption = imgResult.caption.ifBlank {
                    if (voiceFriendlyCaption) {
                        "Your image is ready! I've added it to the chat."
                    } else {
                        "Here is your image, created with **MAXA AI Image Studio**."
                    }
                }
                chatRepository.updateMessageWithImage(
                    messageId = aiMsgId,
                    content = caption,
                    imagePath = imgResult.imagePath,
                    imageMimeType = imgResult.mimeType,
                    isError = false
                )
                caption to false
            }

            ImageGenResult.NoActiveKeys -> {
                chatRepository.updateMessage(
                    messageId = aiMsgId,
                    content = CONFIGURING_NOTICE,
                    isError = true
                )
                CONFIGURING_NOTICE to true
            }

            is ImageGenResult.AllKeysFailed -> {
                val errText = "Could not generate image right now: ${imgResult.summary}"
                chatRepository.updateMessage(
                    messageId = aiMsgId,
                    content = errText,
                    isError = true
                )
                errText to true
            }
        }
    }

    private fun resolveFallbackReferenceImage(
        prompt: String,
        attachedImagePath: String?,
        attachedImageMimeType: String?,
        recentMessages: List<ChatMessageEntity>
    ): Pair<String?, String?> {
        if (!attachedImagePath.isNullOrBlank()) {
            return attachedImagePath to attachedImageMimeType
        }
        val mentionsEdit = Regex(
            "(?:\\b(?:edit|remix|redesign|recolor|change|remove|add|this|it|isko|ise|background|color|colour|3d|badal|hata)\\b|एडिट|बदल)",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(prompt)
        if (!mentionsEdit) return null to null
        val latestImage = recentMessages.takeLast(5).lastOrNull { !it.imagePath.isNullOrBlank() }
        return latestImage?.imagePath to latestImage?.imageMimeType
    }

    private suspend fun ensureActiveSession(mode: AssistantMode, firstPrompt: String): String {
        val existingId = _activeSessionId.value
        val generatedTitle = firstPrompt
            .replace("\n", " ")
            .trim()
            .let { if (it.length > 44) "${it.take(44)}…" else it }
            .ifBlank { "New Chat" }

        if (existingId == null) {
            val session = chatRepository.createSession(mode, generatedTitle)
            _activeSessionId.value = session.id
            return session.id
        }

        val currentMessages = chatRepository.getMessages(existingId)
        if (currentMessages.isEmpty()) {
            chatRepository.renameSession(existingId, generatedTitle)
        }
        return existingId
    }

    // --- Admin Panel API Key & Controls Management ---

    fun addSingleApiKey(rawKey: String) {
        val cleaned = rawKey.trim()
        if (cleaned.isEmpty()) {
            _snackbarMessage.value = "Please enter a valid Gemini API key."
            return
        }
        viewModelScope.launch {
            val added = adminRepository.addApiKey(cleaned)
            if (firestoreAdminRepo?.lastCloudSyncError?.value != null) return@launch
            _snackbarMessage.value = if (added) {
                if (isCloudSyncActive) "API key synced to Cloud Firestore." else "API key added to rotation pool."
            } else {
                "That API key already exists in the pool."
            }
        }
    }

    fun addBulkApiKeys(multilineKeys: String) {
        if (multilineKeys.isBlank()) {
            _snackbarMessage.value = "Paste one or more API keys separated by new lines."
            return
        }
        viewModelScope.launch {
            val count = adminRepository.addApiKeysBulk(multilineKeys)
            if (firestoreAdminRepo?.lastCloudSyncError?.value != null) return@launch
            _snackbarMessage.value = when (count) {
                0 -> "No new keys added (duplicates or empty lines skipped)."
                1 -> if (isCloudSyncActive) "Synced 1 new API key to cloud." else "Imported 1 new API key."
                else -> if (isCloudSyncActive) "Synced $count new API keys to cloud." else "Imported $count new API keys."
            }
        }
    }

    fun toggleApiKeyActive(keyId: String, isActive: Boolean) {
        viewModelScope.launch {
            adminRepository.setKeyActive(keyId, isActive)
        }
    }

    fun deleteApiKey(keyId: String) {
        viewModelScope.launch {
            adminRepository.deleteApiKey(keyId)
            if (firestoreAdminRepo?.lastCloudSyncError?.value != null) return@launch
            _snackbarMessage.value = if (isCloudSyncActive) "API key removed from cloud." else "API key removed."
        }
    }

    fun testSingleApiKey(apiKey: ApiKeyEntity) {
        if (apiKey.id in _testingKeyIds.value) return
        viewModelScope.launch {
            _testingKeyIds.value = _testingKeyIds.value + apiKey.id
            try {
                val outcome = geminiEngine.testApiKey(apiKey)
                _snackbarMessage.value = "${apiKey.maskedKey()}: ${outcome.status.label}"
            } finally {
                _testingKeyIds.value = _testingKeyIds.value - apiKey.id
            }
        }
    }

    fun testAllApiKeys() {
        if (_isTestingAllKeys.value) return
        viewModelScope.launch {
            val allKeys = adminRepository.getAllKeys()
            if (allKeys.isEmpty()) {
                _snackbarMessage.value = "No API keys to test."
                return@launch
            }
            _isTestingAllKeys.value = true
            _testingKeyIds.value = allKeys.map { it.id }.toSet()
            try {
                val outcomes = allKeys.map { key ->
                    async {
                        val res = geminiEngine.testApiKey(key)
                        _testingKeyIds.value = _testingKeyIds.value - key.id
                        res
                    }
                }.awaitAll()

                val working = outcomes.count { it.status == ApiKeyStatus.WORKING }
                val rateLimited = outcomes.count { it.status == ApiKeyStatus.RATE_LIMITED }
                val invalid = outcomes.count { it.status == ApiKeyStatus.INVALID }
                _snackbarMessage.value =
                    "Tested ${outcomes.size} keys: $working working, $rateLimited rate-limited, $invalid invalid."
            } finally {
                _isTestingAllKeys.value = false
                _testingKeyIds.value = emptySet()
            }
        }
    }

    fun updateSystemPrompt(systemPrompt: String) {
        viewModelScope.launch {
            adminRepository.updateCustomSystemPrompt(systemPrompt.trim())
            if (firestoreAdminRepo?.lastCloudSyncError?.value != null) return@launch
            _snackbarMessage.value = if (isCloudSyncActive) {
                "System prompt synced to Cloud Firestore."
            } else {
                "System prompt saved."
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        ttsManager.shutdown()
    }
}
