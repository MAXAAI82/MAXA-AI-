package com.example.ui.components

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.RemoveRedEye
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.agent.AgentStateHub
import com.example.agent.NexusAccessibilityService
import com.example.agent.ScreenCaptureManager
import com.example.agent.VoiceAgentService
import com.example.data.local.ChatMessageEntity
import com.example.model.AssistantMode
import com.example.ui.theme.AiBubbleBg
import com.example.ui.theme.CodeBlockBg
import com.example.ui.theme.CyanBright
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassBorderAccent
import com.example.ui.theme.GlassBorderSubtle
import com.example.ui.theme.SkyHighlight
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusAmberBg
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusRose
import com.example.ui.theme.StatusRoseBg
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.UserBubbleBg
import com.example.ui.theme.UserBubbleBorder
import com.example.voice.VoiceInputLanguage
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun ChatMainArea(
    messages: List<ChatMessageEntity>,
    hasActiveApiKeys: Boolean,
    pendingImageUri: Uri?,
    isGenerating: Boolean,
    isGeneratingImage: Boolean,
    streamingMessageId: String?,
    streamingText: String,
    speakingMessageId: String?,
    isLiveVoiceMode: Boolean,
    liveVoiceState: OrbVoiceState,
    liveUserTranscript: String,
    liveAiSubtitle: String,
    liveListenEpoch: Long,
    onToggleSidebar: () -> Unit,
    onLogoTapped: () -> Boolean,
    onEnterLiveVoiceMode: () -> Unit,
    onExitLiveVoiceMode: () -> Unit,
    onInterruptLiveVoiceSpeaking: () -> Unit,
    onLiveVoicePartialTranscript: (String) -> Unit,
    onLiveVoiceFinalSpeech: (String) -> Unit,
    onScheduleLiveVoiceRelisten: (Long) -> Unit,
    onAttachImage: (Uri?) -> Unit,
    onClearPendingImage: () -> Unit,
    onDownloadImage: (filePath: String, mimeType: String?) -> Unit,
    onToggleSpeak: (messageId: String, content: String) -> Unit,
    onRegenerateResponse: () -> Unit,
    onBuildExportTranscript: () -> Pair<String, String>?,
    onPostNotice: (String) -> Unit,
    onSendMessage: (String) -> Unit,
    onAskAboutScreen: (String) -> Unit,
    onStopGenerating: () -> Unit,
    onClearChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val clipboard = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current

    var inputText by remember { mutableStateOf("") }
    var showClearDialog by remember { mutableStateOf(false) }
    var showJarvisDialog by remember { mutableStateOf(false) }
    var previewImage by remember { mutableStateOf<Pair<String, String?>?>(null) }
    var pendingExportText by remember { mutableStateOf<String?>(null) }
    var pendingScreenVisionQuestion by remember { mutableStateOf<String?>(null) }
    val isJarvisRunning by AgentStateHub.isServiceRunning.collectAsStateWithLifecycle()
    val isScreenVisionReady by AgentStateHub.isScreenVisionReady.collectAsStateWithLifecycle()
    val pendingOverlayScreenVision by AgentStateHub.pendingScreenVisionCapture.collectAsStateWithLifecycle()
    val accessibilityPrompt by AgentStateHub.accessibilityPrompt.collectAsStateWithLifecycle()
    var hasOverlayPermission by remember { mutableStateOf(AgentStateHub.canDrawOverlays(context)) }

    // Voice Speech-to-Text state (Hindi / Hinglish / English)
    var isListening by remember { mutableStateOf(false) }
    var voiceLanguage by remember { mutableStateOf(VoiceInputLanguage.HINGLISH) }
    var partialVoiceText by remember { mutableStateOf("") }
    var liveAudioLevel by remember { mutableFloatStateOf(0f) }
    var pendingLiveVoiceAfterPermission by remember { mutableStateOf(false) }

    // Keep latest Live Voice states readable inside SpeechRecognizer callbacks
    val latestIsLiveVoice by rememberUpdatedState(isLiveVoiceMode)
    val latestLiveVoiceState by rememberUpdatedState(liveVoiceState)
    val latestOnPartialLive by rememberUpdatedState(onLiveVoicePartialTranscript)
    val latestOnFinalLive by rememberUpdatedState(onLiveVoiceFinalSpeech)
    val latestOnScheduleRelisten by rememberUpdatedState(onScheduleLiveVoiceRelisten)
    val latestOnExitLiveVoice by rememberUpdatedState(onExitLiveVoiceMode)

    val voiceUnavailableMsg = stringResource(R.string.voice_unavailable)
    val voiceDeniedMsg = stringResource(R.string.voice_permission_denied)
    val copiedFullChatMsg = stringResource(R.string.notice_full_chat_copied)
    val exportedTxtMsg = stringResource(R.string.notice_chat_exported)
    val exportFailedMsg = stringResource(R.string.notice_chat_export_failed)

    // Zero-permission Android Photo Picker for image/screenshot attachment
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onAttachImage(uri)
        }
    }

    // Android MediaProjection Screen Vision Consent Launcher
    val screenVisionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        val queuedQuestion = pendingScreenVisionQuestion
        pendingScreenVisionQuestion = null
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            VoiceAgentService.enableScreenVision(context, result.resultCode, data)
            onPostNotice("Screen Vision active! Analyzing your screen…")
            if (queuedQuestion != null) {
                onAskAboutScreen(queuedQuestion)
            }
        } else {
            onPostNotice("Screen Share permission was cancelled.")
        }
    }

    fun triggerScreenVisionAsk(questionText: String) {
        val cleanQuestion = questionText.trim()
        if (ScreenCaptureManager.isReady) {
            inputText = ""
            onAskAboutScreen(cleanQuestion)
        } else {
            try {
                val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                pendingScreenVisionQuestion = cleanQuestion
                inputText = ""
                screenVisionLauncher.launch(mgr.createScreenCaptureIntent())
            } catch (_: Exception) {
                onPostNotice("Screen capture is unavailable on this device.")
            }
        }
    }

    // If user tapped "Screen Vision" from the floating mini-orb before granting MediaProjection, prompt now
    LaunchedEffect(pendingOverlayScreenVision) {
        if (pendingOverlayScreenVision) {
            AgentStateHub.consumePendingScreenVisionRequest()
            triggerScreenVisionAsk("What is on my screen right now? Explain clearly and concisely.")
        }
    }

    // Zero-permission SAF Document Creator for "Download as TXT"
    val exportTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val contentToWrite = pendingExportText
        pendingExportText = null
        if (uri != null && contentToWrite != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(contentToWrite.toByteArray(Charsets.UTF_8))
                }
                onPostNotice(exportedTxtMsg)
            } catch (_: Exception) {
                onPostNotice(exportFailedMsg)
            }
        }
    }

    // Fallback Intent-based Speech Recognizer (if inline SpeechRecognizer isn't available)
    val fallbackSpeechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isListening = false
        liveAudioLevel = 0f
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull()?.trim().orEmpty()
            if (spoken.isNotEmpty()) {
                if (latestIsLiveVoice) {
                    latestOnFinalLive(spoken)
                } else {
                    inputText = if (inputText.isBlank()) spoken else "${inputText.trimEnd()} $spoken"
                }
            } else if (latestIsLiveVoice) {
                latestOnScheduleRelisten(450L)
            }
        } else if (latestIsLiveVoice) {
            latestOnExitLiveVoice()
        }
    }

    // Inline SpeechRecognizer managed cleanly across lifecycle
    val speechRecognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else {
            null
        }
    }

    DisposableEffect(speechRecognizer) {
        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                isListening = true
            }

            override fun onBeginningOfSpeech() = Unit

            override fun onRmsChanged(rmsdB: Float) {
                if (latestIsLiveVoice && latestLiveVoiceState == OrbVoiceState.LISTENING) {
                    liveAudioLevel = ((rmsdB + 2f) / 11f).coerceIn(0f, 1f)
                }
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                isListening = false
                liveAudioLevel = 0f
            }

            override fun onError(error: Int) {
                isListening = false
                liveAudioLevel = 0f
                partialVoiceText = ""
                if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                    if (latestIsLiveVoice) latestOnExitLiveVoice()
                    onPostNotice(voiceDeniedMsg)
                    return
                }
                if (latestIsLiveVoice && latestLiveVoiceState == OrbVoiceState.LISTENING) {
                    // Seamlessly keep listening hands-free across natural silence pauses
                    val retryDelay = when (error) {
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 650L
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 420L
                        else -> 750L
                    }
                    latestOnScheduleRelisten(retryDelay)
                }
            }

            override fun onResults(results: Bundle?) {
                isListening = false
                liveAudioLevel = 0f
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val spoken = matches?.firstOrNull()?.trim().orEmpty()
                partialVoiceText = ""
                if (latestIsLiveVoice) {
                    if (spoken.isNotEmpty()) {
                        latestOnFinalLive(spoken)
                    } else {
                        latestOnScheduleRelisten(380L)
                    }
                } else if (spoken.isNotEmpty()) {
                    inputText = if (inputText.isBlank()) spoken else "${inputText.trimEnd()} $spoken"
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (partial.isNotEmpty()) {
                    if (latestIsLiveVoice) {
                        latestOnPartialLive(partial)
                    } else {
                        partialVoiceText = partial
                    }
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        onDispose {
            try {
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
            } catch (_: Exception) {
            }
        }
    }

    fun buildSpeechIntent(lang: VoiceInputLanguage, isLiveCall: Boolean = false): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang.bcp47Tag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang.bcp47Tag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            if (isLiveCall) {
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                putExtra(
                    RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
                    1150L
                )
            }
            putExtra(
                RecognizerIntent.EXTRA_PROMPT,
                "Speak in Hindi, Hinglish, or English…"
            )
        }
    }

    fun startVoiceRecognition(lang: VoiceInputLanguage = voiceLanguage, isLiveCall: Boolean = false) {
        val intent = buildSpeechIntent(lang, isLiveCall = isLiveCall)
        if (speechRecognizer != null) {
            partialVoiceText = ""
            liveAudioLevel = 0f
            isListening = true
            try {
                speechRecognizer.cancel()
                speechRecognizer.startListening(intent)
            } catch (_: Exception) {
                isListening = false
                if (isLiveCall) {
                    onExitLiveVoiceMode()
                }
                onPostNotice(voiceUnavailableMsg)
            }
        } else {
            try {
                fallbackSpeechLauncher.launch(intent)
            } catch (_: ActivityNotFoundException) {
                if (isLiveCall) {
                    onExitLiveVoiceMode()
                }
                onPostNotice(voiceUnavailableMsg)
            }
        }
    }

    fun stopVoiceRecognition(discardPartial: Boolean = false) {
        try {
            if (discardPartial) {
                speechRecognizer?.cancel()
            } else {
                speechRecognizer?.stopListening()
            }
        } catch (_: Exception) {
        }
        isListening = false
        liveAudioLevel = 0f
        if (!discardPartial && !isLiveVoiceMode && partialVoiceText.isNotBlank()) {
            val spoken = partialVoiceText.trim()
            inputText = if (inputText.isBlank()) spoken else "${inputText.trimEnd()} $spoken"
        }
        partialVoiceText = ""
    }

    // Seamless Foreground <-> Background Floating 3D Orb Voice Handoff + Permission Refresh
    val latestVoiceLanguage by rememberUpdatedState(voiceLanguage)
    DisposableEffect(lifecycleOwner, speechRecognizer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (latestIsLiveVoice) {
                        // Release in-app SpeechRecognizer and immediately hand continuous listening
                        // to the persistent VoiceAgentService + floating 3D mini-orb over other apps!
                        try {
                            speechRecognizer?.cancel()
                        } catch (_: Exception) {
                        }
                        isListening = false
                        liveAudioLevel = 0f
                        VoiceAgentService.handoffToBackground(
                            context = context,
                            languageTag = latestVoiceLanguage.bcp47Tag
                        )
                    }
                }

                Lifecycle.Event.ON_RESUME -> {
                    hasOverlayPermission = AgentStateHub.canDrawOverlays(context)
                    val isAccNowEnabled = AgentStateHub.isAccessibilityEnabled(context)
                    val pendingPrompt = AgentStateHub.accessibilityPrompt.value
                    if (isAccNowEnabled && pendingPrompt != null) {
                        AgentStateHub.dismissAccessibilityPrompt()
                        val pendingQuery = pendingPrompt.pendingYouTubeQuery
                        if (!pendingQuery.isNullOrBlank()) {
                            NexusAccessibilityService.launchYouTubeSearchAndAutoPlay(context, pendingQuery)
                            onPostNotice("Accessibility active! Playing \"$pendingQuery\" on YouTube…")
                        } else {
                            onPostNotice("MAXA AI Accessibility is now active!")
                        }
                    }

                    if (latestIsLiveVoice) {
                        // Take mic ownership cleanly back into foreground LiveVoiceStage
                        VoiceAgentService.pauseBackgroundMic(context)
                        if (hasOverlayPermission && AgentStateHub.isServiceRunning.value) {
                            val refreshIntent = Intent(context, VoiceAgentService::class.java).apply {
                                action = VoiceAgentService.ACTION_REFRESH_OVERLAY
                            }
                            try {
                                context.startService(refreshIntent)
                            } catch (_: Exception) {
                            }
                        }
                        if (latestLiveVoiceState == OrbVoiceState.LISTENING) {
                            latestOnScheduleRelisten(320L)
                        }
                    }
                }

                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Automatically manage continuous hands-free microphone cycles in Live Voice Mode
    LaunchedEffect(isLiveVoiceMode, liveVoiceState, liveListenEpoch, voiceLanguage) {
        if (isLiveVoiceMode && liveVoiceState == OrbVoiceState.LISTENING && liveListenEpoch > 0L) {
            startVoiceRecognition(lang = voiceLanguage, isLiveCall = true)
        } else if (!isLiveVoiceMode || liveVoiceState != OrbVoiceState.LISTENING) {
            try {
                speechRecognizer?.cancel()
            } catch (_: Exception) {
            }
            isListening = false
            liveAudioLevel = 0f
        }
    }

    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val launchLiveVoice = pendingLiveVoiceAfterPermission
        pendingLiveVoiceAfterPermission = false
        if (granted) {
            if (launchLiveVoice) {
                onEnterLiveVoiceMode()
            } else {
                startVoiceRecognition(voiceLanguage, isLiveCall = false)
            }
        } else {
            onPostNotice(voiceDeniedMsg)
        }
    }

    fun requestLiveVoiceStart() {
        focusManager.clearFocus()
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            onEnterLiveVoiceMode()
        } else {
            pendingLiveVoiceAfterPermission = true
            recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun onMicButtonTapped() {
        if (isListening) {
            stopVoiceRecognition()
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (granted) {
            startVoiceRecognition(voiceLanguage, isLiveCall = false)
        } else {
            pendingLiveVoiceAfterPermission = false
            recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0E1526),
                        ObsidianBg,
                        ObsidianBg
                    )
                )
            )
            .imePadding()
    ) {
        // Clean Distraction-Free 3D Floating Top Bar with Jarvis System Agent + Live Voice + Export + Clear
        ChatTopBar(
            hasMessages = messages.isNotEmpty(),
            isLiveVoiceMode = isLiveVoiceMode,
            isJarvisActive = isJarvisRunning,
            onToggleSidebar = onToggleSidebar,
            onLogoTapped = { onLogoTapped() },
            onOpenJarvisHub = { showJarvisDialog = true },
            onStartLiveVoice = { requestLiveVoiceStart() },
            onCopyFullChat = {
                val transcript = onBuildExportTranscript()
                if (transcript != null) {
                    clipboard.setText(AnnotatedString(transcript.second))
                    onPostNotice(copiedFullChatMsg)
                }
            },
            onDownloadTxt = {
                val transcript = onBuildExportTranscript()
                if (transcript != null) {
                    pendingExportText = transcript.second
                    exportTxtLauncher.launch(transcript.first)
                }
            },
            onClearClick = { showClearDialog = true }
        )

        // Friendly Admin Configuration Notice if no active API keys exist yet
        AnimatedVisibility(
            visible = !hasActiveApiKeys && !isLiveVoiceMode,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            AdminConfiguringBanner(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        // Main Content: Live Voice Mode, Minimal 3D Orb Welcome Screen, or Chat Messages
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            when {
                isLiveVoiceMode -> {
                    LiveVoiceStage(
                        voiceState = liveVoiceState,
                        audioLevel = liveAudioLevel,
                        userTranscript = liveUserTranscript,
                        aiSubtitle = liveAiSubtitle,
                        selectedLanguage = voiceLanguage,
                        hasOverlayPermission = hasOverlayPermission,
                        isBackgroundServiceActive = isJarvisRunning,
                        onSelectLanguage = { newLang ->
                            voiceLanguage = newLang
                            if (liveVoiceState == OrbVoiceState.LISTENING) {
                                onScheduleLiveVoiceRelisten(100L)
                            }
                        },
                        onRequestOverlayPermission = {
                            try {
                                val intent = Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                )
                                context.startActivity(intent)
                            } catch (_: Exception) {
                                onPostNotice("Open Settings → Display over other apps → MAXA AI.")
                            }
                        },
                        onOrbTapped = {
                            val openedAdmin = onLogoTapped()
                            if (!openedAdmin) {
                                when (liveVoiceState) {
                                    OrbVoiceState.SPEAKING -> onInterruptLiveVoiceSpeaking()
                                    OrbVoiceState.LISTENING -> {
                                        if (!isListening) onScheduleLiveVoiceRelisten(100L)
                                    }
                                    else -> Unit
                                }
                            }
                        },
                        onEndCall = {
                            stopVoiceRecognition(discardPartial = true)
                            onExitLiveVoiceMode()
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 820.dp)
                    )
                }

                messages.isEmpty() -> {
                    WelcomeScreen(
                        onOrbTapped = {
                            val openedAdmin = onLogoTapped()
                            if (!openedAdmin) {
                                requestLiveVoiceStart()
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 820.dp)
                    )
                }

                else -> {
                    ChatMessageList(
                        messages = messages,
                        isGenerating = isGenerating,
                        isGeneratingImage = isGeneratingImage,
                        streamingMessageId = streamingMessageId,
                        streamingText = streamingText,
                        speakingMessageId = speakingMessageId,
                        onImageClick = { path, mime -> previewImage = path to mime },
                        onDownloadImage = onDownloadImage,
                        onToggleSpeak = onToggleSpeak,
                        onRegenerateResponse = onRegenerateResponse,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 860.dp)
                    )
                }
            }
        }

        // Bottom Input Bar with Photo Attachment + Voice Mic + Send/Stop (hidden during Live Voice Mode)
        AnimatedVisibility(
            visible = !isLiveVoiceMode,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            ChatBottomInputBar(
                inputText = inputText,
                onInputChange = { inputText = it },
                pendingImageUri = pendingImageUri,
                isGenerating = isGenerating,
                hasMessages = messages.isNotEmpty(),
                isScreenVisionReady = isScreenVisionReady,
                isListening = isListening,
                partialVoiceText = partialVoiceText,
                voiceLanguage = voiceLanguage,
                onSelectVoiceLanguage = { newLang ->
                    voiceLanguage = newLang
                    if (isListening) {
                        startVoiceRecognition(newLang, isLiveCall = false)
                    }
                },
                onMicClick = { onMicButtonTapped() },
                onStopListening = { stopVoiceRecognition() },
                onScreenVisionClick = {
                    focusManager.clearFocus()
                    triggerScreenVisionAsk(inputText)
                },
                onPickImageClick = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onRemovePendingImage = onClearPendingImage,
                onSend = {
                    if (isListening) stopVoiceRecognition()
                val toSend = inputText.trim()
                if (toSend.isNotEmpty() || pendingImageUri != null) {
                    if (toSend.equals("/admin", ignoreCase = true)) {
                        focusManager.clearFocus()
                    }
                    inputText = ""
                    onSendMessage(toSend)
                }
            },
                onStop = onStopGenerating,
                onClearClick = { showClearDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            )
        }
    }

    // Full-screen Lightbox Preview for generated or attached images
    previewImage?.let { (filePath, mimeType) ->
        ImageLightboxDialog(
            filePath = filePath,
            onDismiss = { previewImage = null },
            onDownload = { onDownloadImage(filePath, mimeType) }
        )
    }

    if (showClearDialog) {
        Glass3DDialog(
            onDismissRequest = { showClearDialog = false },
            accentColor = StatusRose
        ) {
            Text(
                text = stringResource(R.string.dialog_clear_chat_title),
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.dialog_clear_chat_message),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            Spacer(Modifier.height(22.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Tactile3DPillButton(
                    onClick = { showClearDialog = false },
                    style = Glass3DButtonStyle.ObsidianGlass,
                    cornerRadius = 18.dp,
                    minHeight = 46.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary
                    )
                }
                Tactile3DPillButton(
                    onClick = {
                        showClearDialog = false
                        onClearChat()
                    },
                    style = Glass3DButtonStyle.RoseDanger,
                    cornerRadius = 18.dp,
                    minHeight = 46.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("confirm_clear_chat_button")
                ) {
                    Text(
                        text = stringResource(R.string.action_clear_chat),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                }
            }
        }
    }

    if (showJarvisDialog) {
        JarvisAgentDialog(
            onDismiss = { showJarvisDialog = false },
            onPostNotice = onPostNotice
        )
    }

    // One-Tap Accessibility Enable Prompt when a hands-free command (e.g., YouTube Auto-Play) is triggered
    accessibilityPrompt?.let { promptReq ->
        Glass3DDialog(
            onDismissRequest = { AgentStateHub.dismissAccessibilityPrompt() },
            accentColor = CyanBright,
            modifier = Modifier.testTag("accessibility_enable_prompt_dialog")
        ) {
            Text(
                text = "Enable Hands-Free Automation",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = promptReq.reason,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Tap below → Installed Apps → MAXA AI System Agent → Turn ON. Once enabled, MAXA AI will automatically click and play videos hands-free.",
                style = MaterialTheme.typography.bodySmall,
                color = CyanBright.copy(alpha = 0.9f)
            )
            Spacer(Modifier.height(20.dp))
            Tactile3DPillButton(
                onClick = {
                    val opened = NexusAccessibilityService.openAccessibilitySettings(context)
                    if (!opened) {
                        onPostNotice("Could not open Accessibility Settings.")
                    }
                },
                style = Glass3DButtonStyle.PrimaryCyan,
                cornerRadius = 18.dp,
                minHeight = 48.dp,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("prompt_open_accessibility_button")
            ) {
                Text(
                    text = "Enable MAXA AI Accessibility",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!promptReq.pendingYouTubeQuery.isNullOrBlank()) {
                    Tactile3DPillButton(
                        onClick = {
                            val q = promptReq.pendingYouTubeQuery
                            AgentStateHub.dismissAccessibilityPrompt()
                            NexusAccessibilityService.launchYouTubeSearchAndAutoPlay(context, q)
                        },
                        style = Glass3DButtonStyle.ObsidianGlass,
                        cornerRadius = 18.dp,
                        minHeight = 44.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("prompt_open_youtube_manual_button")
                    ) {
                        Text(
                            text = "Open YouTube",
                            style = MaterialTheme.typography.labelMedium,
                            color = CyanBright
                        )
                    }
                }
                Tactile3DPillButton(
                    onClick = { AgentStateHub.dismissAccessibilityPrompt() },
                    style = Glass3DButtonStyle.ObsidianGlass,
                    cornerRadius = 18.dp,
                    minHeight = 44.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("prompt_dismiss_accessibility_button")
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatTopBar(
    hasMessages: Boolean,
    isLiveVoiceMode: Boolean,
    isJarvisActive: Boolean,
    onToggleSidebar: () -> Unit,
    onLogoTapped: () -> Unit,
    onOpenJarvisHub: () -> Unit,
    onStartLiveVoice: () -> Unit,
    onCopyFullChat: () -> Unit,
    onDownloadTxt: () -> Unit,
    onClearClick: () -> Unit
) {
    var exportMenuExpanded by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Glass3DSurface(
            shape = RoundedCornerShape(24.dp),
            cornerRadius = 24.dp,
            backgroundBrush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF1A263D).copy(alpha = 0.92f),
                    ObsidianSurface.copy(alpha = 0.94f),
                    Color(0xFF0C1220).copy(alpha = 0.96f)
                )
            ),
            borderBrush = Brush.verticalGradient(
                colors = listOf(
                    CyanBright.copy(alpha = 0.56f),
                    ElectricBlue.copy(alpha = 0.24f),
                    Color(0xFF070C17)
                )
            ),
            shadowElevation = 14.dp,
            shadowColor = ElectricBlue,
            topSheenAlpha = 0.14f,
            innerShadowAlpha = 0.34f,
            borderWidth = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("floating_top_header_bar")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Tactile3DOrbButton(
                    onClick = onToggleSidebar,
                    size = 40.dp,
                    topColor = Glass3DPresets.actionTop,
                    bottomColor = Glass3DPresets.actionBottom,
                    bevelHighlightColor = CyanBright.copy(alpha = 0.42f),
                    glowColor = ElectricBlue,
                    glowElevation = 6.dp,
                    modifier = Modifier.testTag("toggle_sidebar_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Menu,
                        contentDescription = stringResource(R.string.action_toggle_sidebar),
                        tint = TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // App Logo + Title — 5 rapid clicks opens Secret Admin Login
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onLogoTapped)
                        .padding(horizontal = 6.dp, vertical = 5.dp)
                        .testTag("top_bar_logo_title"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_nexus_orb_icon_1797105460788),
                        contentDescription = stringResource(R.string.app_name),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(30.dp)
                            .shadow(6.dp, CircleShape, ambientColor = CyanBright, spotColor = CyanBright)
                            .clip(CircleShape)
                            .border(
                                1.2.dp,
                                Brush.verticalGradient(listOf(CyanBright.copy(alpha = 0.85f), ElectricBlue)),
                                CircleShape
                            )
                    )
                    Spacer(Modifier.width(9.dp))
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1
                    )
                }

                Spacer(Modifier.weight(1f))

                // 3D Jarvis System Agent Orb Button (Background Mini-Orb, Screen Vision & UI Automation)
                Box {
                    Tactile3DOrbButton(
                        onClick = onOpenJarvisHub,
                        size = 40.dp,
                        topColor = if (isJarvisActive) Color(0xFF123B38) else Glass3DPresets.actionActiveTop,
                        bottomColor = if (isJarvisActive) Color(0xFF0A2422) else Glass3DPresets.actionActiveBottom,
                        bevelHighlightColor = if (isJarvisActive) StatusEmerald.copy(alpha = 0.85f) else CyanBright.copy(alpha = 0.65f),
                        glowColor = if (isJarvisActive) StatusEmerald else CyanBright,
                        glowElevation = if (isJarvisActive) 9.dp else 7.dp,
                        modifier = Modifier.testTag("top_jarvis_agent_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = stringResource(R.string.jarvis_action_open_hub),
                            tint = if (isJarvisActive) StatusEmerald else CyanBright,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    if (isJarvisActive) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 3.dp, end = 3.dp)
                                .size(9.dp)
                                .shadow(4.dp, CircleShape, ambientColor = StatusEmerald, spotColor = StatusEmerald)
                                .clip(CircleShape)
                                .background(StatusEmerald)
                                .border(1.dp, Color.White, CircleShape)
                        )
                    }
                }

                if (hasMessages && !isLiveVoiceMode) {
                    // Quick Live Voice 3D orb button
                    Tactile3DOrbButton(
                        onClick = onStartLiveVoice,
                        size = 40.dp,
                        topColor = Glass3DPresets.actionActiveTop,
                        bottomColor = Glass3DPresets.actionActiveBottom,
                        bevelHighlightColor = CyanBright.copy(alpha = 0.65f),
                        glowColor = CyanBright,
                        glowElevation = 7.dp,
                        modifier = Modifier.testTag("top_live_voice_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = stringResource(R.string.action_start_live_voice),
                            tint = CyanBright,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    // Export Chat Menu (Copy Full Chat / Download as TXT)
                    Box {
                        Tactile3DOrbButton(
                            onClick = { exportMenuExpanded = true },
                            size = 40.dp,
                            topColor = Glass3DPresets.actionTop,
                            bottomColor = Glass3DPresets.actionBottom,
                            bevelHighlightColor = SkyHighlight.copy(alpha = 0.45f),
                            glowColor = ElectricBlue,
                            glowElevation = 6.dp,
                            modifier = Modifier.testTag("top_export_chat_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FileDownload,
                                contentDescription = stringResource(R.string.action_export_chat),
                                tint = CyanBright,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = exportMenuExpanded,
                            onDismissRequest = { exportMenuExpanded = false },
                            containerColor = ObsidianSurfaceElevated
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.action_copy_full_chat),
                                        color = TextPrimary
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = null,
                                        tint = CyanBright,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    exportMenuExpanded = false
                                    onCopyFullChat()
                                },
                                modifier = Modifier.testTag("export_copy_full_chat_item")
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.action_download_txt),
                                        color = TextPrimary
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Description,
                                        contentDescription = null,
                                        tint = ElectricBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    exportMenuExpanded = false
                                    onDownloadTxt()
                                },
                                modifier = Modifier.testTag("export_download_txt_item")
                            )
                        }
                    }

                    Tactile3DOrbButton(
                        onClick = onClearClick,
                        size = 40.dp,
                        topColor = Glass3DPresets.actionTop,
                        bottomColor = Glass3DPresets.actionBottom,
                        bevelHighlightColor = Color.White.copy(alpha = 0.30f),
                        glowColor = ElectricBlue,
                        glowElevation = 5.dp,
                        modifier = Modifier.testTag("top_clear_chat_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CleaningServices,
                            contentDescription = stringResource(R.string.action_clear_chat),
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminConfiguringBanner(modifier: Modifier = Modifier) {
    Glass3DSurface(
        shape = RoundedCornerShape(18.dp),
        cornerRadius = 18.dp,
        backgroundBrush = Brush.linearGradient(
            colors = listOf(
                Color(0xFF2B2112).copy(alpha = 0.94f),
                Color(0xFF1A1610).copy(alpha = 0.95f),
                Color(0xFF12100E)
            )
        ),
        borderBrush = Brush.verticalGradient(
            colors = listOf(
                StatusAmber.copy(alpha = 0.72f),
                StatusAmber.copy(alpha = 0.28f),
                Color(0xFF261A08)
            )
        ),
        shadowElevation = 12.dp,
        shadowColor = StatusAmber,
        topSheenAlpha = 0.14f,
        innerShadowAlpha = 0.36f,
        borderWidth = 1.dp,
        modifier = modifier.testTag("admin_configuring_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .shadow(6.dp, CircleShape, ambientColor = StatusAmber, spotColor = StatusAmber)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                StatusAmber.copy(alpha = 0.32f),
                                StatusAmber.copy(alpha = 0.12f)
                            )
                        )
                    )
                    .border(1.dp, StatusAmber.copy(alpha = 0.65f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = StatusAmber,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.ai_configuring_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = StatusAmber
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.ai_configuring_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary
                )
            }
        }
    }
}

@Composable
private fun WelcomeScreen(
    onOrbTapped: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        HolographicOrbLogo(
            onTap = onOrbTapped,
            orbDiameter = 184.dp,
            voiceState = OrbVoiceState.IDLE,
            modifier = Modifier.testTag("welcome_logo_emblem")
        )
    }
}

@Composable
private fun ChatMessageList(
    messages: List<ChatMessageEntity>,
    isGenerating: Boolean,
    isGeneratingImage: Boolean,
    streamingMessageId: String?,
    streamingText: String,
    speakingMessageId: String?,
    onImageClick: (filePath: String, mimeType: String?) -> Unit,
    onDownloadImage: (filePath: String, mimeType: String?) -> Unit,
    onToggleSpeak: (messageId: String, content: String) -> Unit,
    onRegenerateResponse: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val lastAssistantIndex = remember(messages) {
        messages.indexOfLast { it.role != "user" }
    }

    LaunchedEffect(messages.size, streamingText.length) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.testTag("chat_messages_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        itemsIndexed(messages, key = { _, item -> item.id }) { index, msg ->
            val isThisStreaming = isGenerating && msg.id == streamingMessageId
            val displayContent = if (isThisStreaming) streamingText else msg.content

            if (msg.role == "user") {
                UserMessageBubble(
                    content = displayContent,
                    imagePath = msg.imagePath,
                    onImageClick = {
                        msg.imagePath?.let { onImageClick(it, msg.imageMimeType) }
                    }
                )
            } else {
                AssistantMessageBubble(
                    messageId = msg.id,
                    content = displayContent,
                    imagePath = msg.imagePath,
                    isStreaming = isThisStreaming,
                    isGeneratingImage = isThisStreaming && isGeneratingImage,
                    isError = msg.isError,
                    isSpeaking = speakingMessageId == msg.id,
                    canRegenerate = (index == lastAssistantIndex) && !isGenerating,
                    onImageClick = {
                        msg.imagePath?.let { onImageClick(it, msg.imageMimeType) }
                    },
                    onDownloadImage = {
                        msg.imagePath?.let { onDownloadImage(it, msg.imageMimeType) }
                    },
                    onToggleSpeak = { onToggleSpeak(msg.id, displayContent) },
                    onRegenerate = onRegenerateResponse
                )
            }
        }
    }
}

@Composable
private fun UserMessageBubble(
    content: String,
    imagePath: String?,
    onImageClick: () -> Unit
) {
    val bubbleShape = RoundedCornerShape(
        topStart = 20.dp,
        topEnd = 6.dp,
        bottomStart = 20.dp,
        bottomEnd = 20.dp
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Glass3DSurface(
            shape = bubbleShape,
            cornerRadius = 20.dp,
            backgroundBrush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFF1D4085),
                    UserBubbleBg,
                    Color(0xFF0E1D3F)
                )
            ),
            borderBrush = Brush.verticalGradient(
                colors = listOf(
                    CyanBright.copy(alpha = 0.62f),
                    ElectricBlueBright.copy(alpha = 0.36f),
                    Color(0xFF0F214A)
                )
            ),
            shadowElevation = 10.dp,
            shadowColor = ElectricBlue,
            topSheenAlpha = 0.18f,
            innerShadowAlpha = 0.28f,
            borderWidth = 1.dp,
            modifier = Modifier.widthIn(max = 600.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 15.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!imagePath.isNullOrBlank()) {
                    AsyncImage(
                        model = File(imagePath),
                        contentDescription = "Attached photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, GlassBorderAccent, RoundedCornerShape(12.dp))
                            .clickable(onClick = onImageClick)
                            .testTag("user_attached_image")
                    )
                }
                if (content.isNotBlank()) {
                    Text(
                        text = content,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun AssistantMessageBubble(
    messageId: String,
    content: String,
    imagePath: String?,
    isStreaming: Boolean,
    isGeneratingImage: Boolean,
    isError: Boolean,
    isSpeaking: Boolean,
    canRegenerate: Boolean,
    onImageClick: () -> Unit,
    onDownloadImage: () -> Unit,
    onToggleSpeak: () -> Unit,
    onRegenerate: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    var downloaded by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    LaunchedEffect(downloaded) {
        if (downloaded) {
            delay(2200)
            downloaded = false
        }
    }

    val aiBubbleShape = RoundedCornerShape(
        topStart = 6.dp,
        topEnd = 20.dp,
        bottomStart = 20.dp,
        bottomEnd = 20.dp
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_nexus_orb_icon_1797105460788),
            contentDescription = stringResource(R.string.app_name),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .padding(top = 4.dp)
                .size(32.dp)
                .shadow(
                    elevation = 8.dp,
                    shape = CircleShape,
                    ambientColor = CyanBright.copy(alpha = 0.7f),
                    spotColor = ElectricBlue.copy(alpha = 0.8f)
                )
                .clip(CircleShape)
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(CyanBright.copy(alpha = 0.85f), ElectricBlue.copy(alpha = 0.35f))
                    ),
                    shape = CircleShape
                )
        )

        Spacer(Modifier.width(10.dp))

        Glass3DSurface(
            shape = aiBubbleShape,
            cornerRadius = 20.dp,
            backgroundBrush = if (isError) {
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF2B1420), Color(0xFF1D0E16))
                )
            } else {
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xF2172338),
                        AiBubbleBg.copy(alpha = 0.96f),
                        Color(0xFA0C1220)
                    )
                )
            },
            borderBrush = when {
                isError -> Brush.verticalGradient(
                    listOf(StatusRose.copy(alpha = 0.65f), StatusRose.copy(alpha = 0.22f))
                )
                isSpeaking -> Brush.verticalGradient(
                    listOf(CyanBright.copy(alpha = 0.9f), ElectricBlue.copy(alpha = 0.45f), GlassBorderSubtle)
                )
                else -> Brush.verticalGradient(
                    listOf(
                        SkyHighlight.copy(alpha = 0.34f),
                        GlassBorder.copy(alpha = 0.75f),
                        Color(0xFF101829)
                    )
                )
            },
            shadowElevation = if (isSpeaking) 14.dp else 10.dp,
            shadowColor = when {
                isError -> StatusRose
                isSpeaking -> CyanBright
                else -> ElectricBlue.copy(alpha = 0.5f)
            },
            topSheenAlpha = if (isError) 0.08f else 0.12f,
            innerShadowAlpha = 0.34f,
            borderWidth = 1.dp,
            modifier = Modifier.weight(1f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 15.dp, vertical = 12.dp)
            ) {
                // Header Row: Label + Speak/Listen (TTS) + Copy Response
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = when {
                            isGeneratingImage -> "Generating Image…"
                            isStreaming -> stringResource(R.string.status_generating)
                            isSpeaking -> "Speaking aloud…"
                            !imagePath.isNullOrBlank() -> "MAXA AI • Image Studio"
                            else -> stringResource(R.string.app_name)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isError) StatusRose else CyanBright,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    if (content.isNotBlank() && !isStreaming) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            // Speak / Listen Speaker Button (TTS)
                            IconButton(
                                onClick = onToggleSpeak,
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("speak_ai_response_$messageId")
                            ) {
                                Icon(
                                    imageVector = if (isSpeaking) {
                                        Icons.Rounded.StopCircle
                                    } else {
                                        Icons.AutoMirrored.Rounded.VolumeUp
                                    },
                                    contentDescription = if (isSpeaking) {
                                        stringResource(R.string.action_stop_speaking)
                                    } else {
                                        stringResource(R.string.action_speak_response)
                                    },
                                    tint = if (isSpeaking) CyanBright else TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            // Copy Message Button
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(content))
                                    copied = true
                                },
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("copy_ai_response_button")
                            ) {
                                Icon(
                                    imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                    contentDescription = stringResource(R.string.action_copy_message),
                                    tint = if (copied) StatusEmerald else TextMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Generated Image Display + Download Button inside AI Chat Bubble
                if (!imagePath.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = CodeBlockBg,
                        border = BorderStroke(1.dp, GlassBorderAccent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            AsyncImage(
                                model = File(imagePath),
                                contentDescription = "AI generated artwork",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 180.dp, max = 380.dp)
                                    .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                                    .clickable(onClick = onImageClick)
                                    .testTag("ai_generated_image")
                            )

                            HorizontalDivider(color = GlassBorderSubtle)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Tap image to expand",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted
                                )
                                Tactile3DPillButton(
                                    onClick = {
                                        downloaded = true
                                        onDownloadImage()
                                    },
                                    style = if (downloaded) {
                                        Glass3DButtonStyle.AccentAqua
                                    } else {
                                        Glass3DButtonStyle.PrimaryCyan
                                    },
                                    cornerRadius = 16.dp,
                                    minHeight = 38.dp,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("download_generated_image_button")
                                ) {
                                    Icon(
                                        imageVector = if (downloaded) {
                                            Icons.Rounded.Check
                                        } else {
                                            Icons.Rounded.Download
                                        },
                                        contentDescription = stringResource(R.string.action_download_image),
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (downloaded) {
                                            stringResource(R.string.action_downloaded)
                                        } else {
                                            stringResource(R.string.action_download_image)
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }

                    if (content.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                    }
                }

                when {
                    isGeneratingImage -> ImageGenerationProgressCard()
                    isStreaming && content.isBlank() -> TypingIndicatorRow()
                    content.isNotBlank() -> MarkdownText(
                        markdown = content,
                        isStreaming = isStreaming
                    )
                }

                // Regenerate Response Footer Action on the latest AI response
                if (canRegenerate && !isStreaming) {
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = GlassBorderSubtle)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = onRegenerate,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("regenerate_response_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.action_regenerate_response),
                                tint = CyanBright,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_regenerate_response),
                                style = MaterialTheme.typography.labelMedium,
                                color = CyanBright
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageGenerationProgressCard() {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = CodeBlockBg,
        border = BorderStroke(1.dp, GlassBorderAccent),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CircularProgressIndicator(
                color = CyanBright,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.status_generating_image),
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Rendering your artwork…",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = ElectricBlue,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun TypingIndicatorRow() {
    val transition = rememberInfiniteTransition(label = "typing_dots")
    val dot1 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(550, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot1"
    )
    val dot2 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(550, delayMillis = 180, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot2"
    )
    val dot3 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(550, delayMillis = 360, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot3"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(vertical = 8.dp)
    ) {
        listOf(dot1, dot2, dot3).forEach { alphaVal ->
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .alpha(alphaVal)
                    .clip(CircleShape)
                    .background(CyanBright)
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.status_thinking),
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
    }
}

@Composable
private fun ChatBottomInputBar(
    inputText: String,
    onInputChange: (String) -> Unit,
    pendingImageUri: Uri?,
    isGenerating: Boolean,
    hasMessages: Boolean,
    isScreenVisionReady: Boolean,
    isListening: Boolean,
    partialVoiceText: String,
    voiceLanguage: VoiceInputLanguage,
    onSelectVoiceLanguage: (VoiceInputLanguage) -> Unit,
    onMicClick: () -> Unit,
    onStopListening: () -> Unit,
    onScreenVisionClick: () -> Unit,
    onPickImageClick: () -> Unit,
    onRemovePendingImage: () -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onClearClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isInputFocused by remember { mutableStateOf(false) }
    val hasInput = inputText.isNotBlank() || pendingImageUri != null
    val isDockActive = isInputFocused || hasInput || isListening

    // Active 3D neon cyan rim glow & smooth vertical elevation boost when tapped or typing
    val dockLiftY by animateDpAsState(
        targetValue = if (isDockActive) (-3).dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "dock_3d_lift"
    )
    val dockShadowElevation by animateDpAsState(
        targetValue = if (isDockActive) 22.dp else 13.dp,
        animationSpec = tween(durationMillis = 260),
        label = "dock_3d_elevation"
    )
    val dockGlowStrength by animateFloatAsState(
        targetValue = if (isDockActive) 1f else 0.38f,
        animationSpec = tween(durationMillis = 280),
        label = "dock_3d_glow"
    )

    val capsuleShape = RoundedCornerShape(30.dp)
    val activeHaloColor = when {
        isListening -> StatusRose
        isDockActive -> CyanBright
        else -> ElectricBlue
    }

    Column(
        modifier = modifier
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        ObsidianBg.copy(alpha = 0.85f),
                        ObsidianBg
                    )
                )
            )
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Live Voice Listening Strip with Hindi / Hinglish / English Selector
        AnimatedVisibility(
            visible = isListening,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            VoiceListeningStrip(
                partialText = partialVoiceText,
                selectedLanguage = voiceLanguage,
                onSelectLanguage = onSelectVoiceLanguage,
                onStopListening = onStopListening,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 840.dp)
                    .padding(bottom = 10.dp)
            )
        }

        // Attached Image Preview Strip (Vision AI / Creative Edit Reference)
        AnimatedVisibility(
            visible = pendingImageUri != null,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            pendingImageUri?.let { uri ->
                Glass3DSurface(
                    shape = RoundedCornerShape(18.dp),
                    cornerRadius = 18.dp,
                    backgroundBrush = Brush.verticalGradient(
                        listOf(Color(0xEB1A2842), Color(0xF5111827))
                    ),
                    borderBrush = Brush.verticalGradient(
                        listOf(CyanBright.copy(alpha = 0.55f), GlassBorder)
                    ),
                    shadowElevation = 10.dp,
                    shadowColor = ElectricBlue,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp)
                        .padding(bottom = 10.dp)
                        .testTag("pending_image_preview_strip")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = uri,
                            contentDescription = "Selected image preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, GlassBorderAccent, RoundedCornerShape(10.dp))
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.attachment_vision_ready),
                                style = MaterialTheme.typography.labelLarge,
                                color = CyanBright,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Add a question or tap Send",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        IconButton(
                            onClick = onRemovePendingImage,
                            modifier = Modifier.testTag("remove_pending_image_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.action_remove_image),
                                tint = TextSecondary
                            )
                        }
                    }
                }
            }
        }

        // 3D Floating Glassmorphic Capsule Chat Dock
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 840.dp)
                .offset(y = dockLiftY)
                .drawBehind {
                    // Ambient 3D floating halo + realistic dark drop shadow lifting dock off #0B0F19
                    val glowPadX = 6.dp.toPx()
                    val glowPadY = 4.dp.toPx()
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                activeHaloColor.copy(alpha = 0.24f * dockGlowStrength),
                                ElectricBlue.copy(alpha = 0.12f * dockGlowStrength),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.55f),
                            radius = (size.width * 0.65f).coerceAtLeast(180.dp.toPx())
                        ),
                        topLeft = Offset(-glowPadX, -glowPadY),
                        size = Size(size.width + glowPadX * 2f, size.height + glowPadY * 2.6f),
                        cornerRadius = CornerRadius(34.dp.toPx(), 34.dp.toPx())
                    )
                }
        ) {
            Glass3DSurface(
                shape = capsuleShape,
                cornerRadius = 30.dp,
                backgroundBrush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xEB19263D), // Subtle translucent frosted top layer
                        Color(0xF5111827), // Deep #111827 core glass
                        Color(0xFA0C1220)  // Shaded lower bevel depth
                    )
                ),
                borderBrush = Brush.verticalGradient(
                    colors = when {
                        isListening -> listOf(
                            StatusRose.copy(alpha = 0.92f),
                            StatusRose.copy(alpha = 0.45f),
                            Color(0xFF2A101B)
                        )
                        isDockActive -> listOf(
                            CyanBright.copy(alpha = 0.95f),
                            ElectricBlueBright.copy(alpha = 0.58f),
                            ElectricBlue.copy(alpha = 0.28f)
                        )
                        else -> listOf(
                            SkyHighlight.copy(alpha = 0.52f),
                            ElectricBlue.copy(alpha = 0.28f),
                            Color(0xFF141E33)
                        )
                    }
                ),
                shadowElevation = dockShadowElevation,
                shadowColor = activeHaloColor,
                topSheenAlpha = if (isDockActive) 0.17f else 0.12f,
                innerShadowAlpha = 0.44f,
                borderWidth = if (isDockActive) 1.35.dp else 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("floating_chat_dock")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    // Tactile 3D Glossy Attachment Button
                    Tactile3DOrbButton(
                        onClick = onPickImageClick,
                        enabled = !isGenerating,
                        size = 44.dp,
                        topColor = if (pendingImageUri != null) {
                            Glass3DPresets.actionActiveTop
                        } else {
                            Glass3DPresets.actionTop
                        },
                        bottomColor = if (pendingImageUri != null) {
                            Glass3DPresets.actionActiveBottom
                        } else {
                            Glass3DPresets.actionBottom
                        },
                        bevelHighlightColor = if (pendingImageUri != null) {
                            CyanBright.copy(alpha = 0.72f)
                        } else {
                            SkyHighlight.copy(alpha = 0.36f)
                        },
                        glowColor = if (pendingImageUri != null) {
                            Glass3DPresets.actionCyanGlow
                        } else {
                            Glass3DPresets.actionGlow
                        },
                        glowElevation = if (pendingImageUri != null) 8.dp else 5.dp,
                        modifier = Modifier.testTag("attach_image_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddPhotoAlternate,
                            contentDescription = stringResource(R.string.action_attach_image),
                            tint = if (pendingImageUri != null) CyanBright else TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(Modifier.width(6.dp))

                    // Tactile 3D Glossy Screen Vision ("Ask About Screen") Button
                    Tactile3DOrbButton(
                        onClick = onScreenVisionClick,
                        enabled = !isGenerating,
                        size = 44.dp,
                        topColor = if (isScreenVisionReady) Color(0xFF123B38) else Glass3DPresets.actionTop,
                        bottomColor = if (isScreenVisionReady) Color(0xFF0A2422) else Glass3DPresets.actionBottom,
                        bevelHighlightColor = if (isScreenVisionReady) {
                            StatusEmerald.copy(alpha = 0.80f)
                        } else {
                            CyanBright.copy(alpha = 0.42f)
                        },
                        glowColor = if (isScreenVisionReady) StatusEmerald else CyanBright,
                        glowElevation = if (isScreenVisionReady) 8.dp else 5.dp,
                        modifier = Modifier.testTag("screen_vision_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.RemoveRedEye,
                            contentDescription = stringResource(R.string.action_screen_vision),
                            tint = if (isScreenVisionReady) StatusEmerald else CyanBright,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(Modifier.width(6.dp))

                    // Auto-expanding Input Text Box
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 11.dp, horizontal = 4.dp)
                    ) {
                        if (inputText.isEmpty()) {
                            Text(
                                text = stringResource(R.string.input_placeholder),
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = inputText,
                            onValueChange = { updated ->
                                // If soft keyboard inserts a newline right after typing /admin, trigger immediately
                                if (updated.endsWith("\n") &&
                                    updated.trim().equals("/admin", ignoreCase = true)
                                ) {
                                    onInputChange("/admin")
                                    onSend()
                                } else {
                                    onInputChange(updated)
                                }
                            },
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextPrimary),
                            cursorBrush = SolidColor(CyanBright),
                            maxLines = 6,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    if (hasInput && !isGenerating) {
                                        onSend()
                                    }
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isInputFocused = it.isFocused }
                                .onPreviewKeyEvent { keyEvent ->
                                    // Hardware keyboard: Enter sends, Shift+Enter inserts newline
                                    if (keyEvent.type == KeyEventType.KeyDown &&
                                        (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter) &&
                                        !keyEvent.isShiftPressed
                                    ) {
                                        if (!isGenerating && hasInput) {
                                            onSend()
                                        }
                                        true
                                    } else {
                                        false
                                    }
                                }
                                .testTag("chat_input_field")
                        )
                    }

                    Spacer(Modifier.width(6.dp))

                    // Tactile 3D Glossy Microphone Button (Hindi / Hinglish / English)
                    if (!isGenerating) {
                        Tactile3DOrbButton(
                            onClick = onMicClick,
                            size = 44.dp,
                            topColor = if (isListening) Glass3DPresets.stopTop else Glass3DPresets.actionTop,
                            bottomColor = if (isListening) Glass3DPresets.stopBottom else Glass3DPresets.actionBottom,
                            bevelHighlightColor = if (isListening) {
                                Color.White.copy(alpha = 0.65f)
                            } else {
                                CyanBright.copy(alpha = 0.48f)
                            },
                            glowColor = if (isListening) Glass3DPresets.stopGlow else Glass3DPresets.actionCyanGlow,
                            glowElevation = if (isListening) 10.dp else 6.dp,
                            modifier = Modifier.testTag("voice_mic_button")
                        ) {
                            Icon(
                                imageVector = if (isListening) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                                contentDescription = if (isListening) {
                                    stringResource(R.string.action_stop_listening)
                                } else {
                                    stringResource(R.string.action_voice_input)
                                },
                                tint = if (isListening) Color.White else CyanBright,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                    }

                    // Tactile Clear Chat Button (when idle with existing messages)
                    if (hasMessages && !isGenerating && !hasInput) {
                        Tactile3DOrbButton(
                            onClick = onClearClick,
                            size = 44.dp,
                            topColor = Glass3DPresets.actionTop,
                            bottomColor = Glass3DPresets.actionBottom,
                            bevelHighlightColor = Color.White.copy(alpha = 0.25f),
                            glowColor = Glass3DPresets.actionGlow,
                            glowElevation = 4.dp,
                            modifier = Modifier.testTag("bottom_clear_chat_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CleaningServices,
                                contentDescription = stringResource(R.string.action_clear_chat),
                                tint = TextSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                    }

                    // Hero Tactile 3D Glossy Send / Stop Button
                    if (isGenerating) {
                        Tactile3DOrbButton(
                            onClick = onStop,
                            size = 44.dp,
                            topColor = Glass3DPresets.stopTop,
                            bottomColor = Glass3DPresets.stopBottom,
                            bevelHighlightColor = Color.White.copy(alpha = 0.65f),
                            rimBottomColor = Color(0xFF7F1D1D),
                            glowColor = Glass3DPresets.stopGlow,
                            glowElevation = 11.dp,
                            modifier = Modifier.testTag("stop_generating_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = stringResource(R.string.action_stop_generating),
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    } else {
                        Tactile3DOrbButton(
                            onClick = onSend,
                            enabled = hasInput,
                            size = 44.dp,
                            topColor = if (hasInput) Glass3DPresets.sendTop else Glass3DPresets.sendDisabledTop,
                            bottomColor = if (hasInput) Glass3DPresets.sendBottom else Glass3DPresets.sendDisabledBottom,
                            bevelHighlightColor = if (hasInput) {
                                Color.White.copy(alpha = 0.72f)
                            } else {
                                Color.White.copy(alpha = 0.20f)
                            },
                            rimBottomColor = if (hasInput) Color(0xFF0E3A5E) else Color(0xFF0A101E),
                            glowColor = if (hasInput) Glass3DPresets.sendGlow else ElectricBlue,
                            glowElevation = if (hasInput) 12.dp else 3.dp,
                            modifier = Modifier.testTag("send_message_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = stringResource(R.string.action_send),
                                tint = if (hasInput) Color.White else TextMuted,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceListeningStrip(
    partialText: String,
    selectedLanguage: VoiceInputLanguage,
    onSelectLanguage: (VoiceInputLanguage) -> Unit,
    onStopListening: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pulseTransition = rememberInfiniteTransition(label = "mic_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    Glass3DSurface(
        shape = RoundedCornerShape(18.dp),
        cornerRadius = 18.dp,
        backgroundBrush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFF281523).copy(alpha = 0.94f),
                ObsidianSurface.copy(alpha = 0.96f),
                Color(0xFF0E1320)
            )
        ),
        borderBrush = Brush.verticalGradient(
            colors = listOf(
                StatusRose.copy(alpha = 0.72f),
                StatusRose.copy(alpha = 0.28f),
                Color(0xFF1A0D16)
            )
        ),
        shadowElevation = 12.dp,
        shadowColor = StatusRose,
        topSheenAlpha = 0.14f,
        innerShadowAlpha = 0.34f,
        modifier = modifier.testTag("voice_listening_strip")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .alpha(pulseAlpha)
                        .clip(CircleShape)
                        .background(StatusRose)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = partialText.ifBlank { stringResource(R.string.voice_listening_label) },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (partialText.isBlank()) TextSecondary else TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Tactile3DOrbButton(
                    onClick = onStopListening,
                    size = 38.dp,
                    topColor = Glass3DPresets.actionTop,
                    bottomColor = Glass3DPresets.actionBottom,
                    bevelHighlightColor = StatusRose.copy(alpha = 0.55f),
                    glowColor = StatusRose,
                    glowElevation = 5.dp,
                    modifier = Modifier.testTag("stop_listening_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_stop_listening),
                        tint = TextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Quick Hindi / Hinglish / English 3D glass selector pills
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VoiceInputLanguage.entries.forEach { lang ->
                    val isSelected = lang == selectedLanguage
                    Tactile3DPillButton(
                        onClick = { onSelectLanguage(lang) },
                        style = if (isSelected) Glass3DButtonStyle.PrimaryCyan else Glass3DButtonStyle.ObsidianGlass,
                        cornerRadius = 16.dp,
                        minHeight = 32.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp),
                        modifier = Modifier.testTag("voice_lang_${lang.bcp47Tag}")
                    ) {
                        Text(
                            text = lang.shortLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSelected) Color.White else TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageLightboxDialog(
    filePath: String,
    onDismiss: () -> Unit,
    onDownload: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBg.copy(alpha = 0.96f))
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(16.dp)
        ) {
            AsyncImage(
                model = File(filePath),
                contentDescription = "Full-screen image preview",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 56.dp)
                    .clip(RoundedCornerShape(16.dp))
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Tactile3DPillButton(
                    onClick = onDownload,
                    style = Glass3DButtonStyle.ObsidianGlass,
                    cornerRadius = 22.dp,
                    minHeight = 46.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("lightbox_download_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = stringResource(R.string.action_download_image),
                        tint = CyanBright,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_download_image),
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary
                    )
                }

                Tactile3DOrbButton(
                    onClick = onDismiss,
                    size = 44.dp,
                    topColor = Glass3DPresets.actionTop,
                    bottomColor = Glass3DPresets.actionBottom,
                    bevelHighlightColor = CyanBright.copy(alpha = 0.5f),
                    glowColor = ElectricBlue,
                    glowElevation = 8.dp,
                    modifier = Modifier.testTag("lightbox_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close_preview),
                        tint = TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
