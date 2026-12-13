package com.example

import android.app.Application
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.remote.AuthUserInfo
import com.example.data.remote.FirebaseConfig
import com.example.data.remote.GoogleAuthHelper
import com.example.data.remote.GoogleSignInOutcome
import com.example.data.remote.toAuthUserInfo
import com.example.ui.MainViewModel
import com.example.ui.components.AdminControlCenterScreen
import com.example.ui.components.AdminLoginDialog
import com.example.ui.components.AuthWelcomeScreen
import com.example.ui.components.ChatMainArea
import com.example.ui.components.Glass3DSnackbar
import com.example.ui.components.MemoryManagerDialog
import com.example.ui.components.SidebarContent
import com.example.ui.theme.CyanBright
import com.example.ui.theme.NexusAiTheme
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextPrimary
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            NexusAiTheme {
                NexusAiRoot()
            }
        }
    }
}

private sealed interface AuthGateState {
    data object Checking : AuthGateState
    data object SignedOut : AuthGateState
    data class ActiveSession(val user: AuthUserInfo) : AuthGateState
}

@Composable
fun NexusAiRoot() {
    val context = LocalContext.current
    val application = context.applicationContext as Application
    val scope = rememberCoroutineScope()

    val isFirebaseConfigured = remember(context) { FirebaseConfig.isConfigured(context) }
    val firebaseAuth = remember(context, isFirebaseConfigured) {
        if (isFirebaseConfigured) FirebaseConfig.getAuth(context) else null
    }
    val firestore = remember(context, isFirebaseConfigured) {
        if (isFirebaseConfigured) FirebaseConfig.getFirestore(context) else null
    }

    var authState by remember {
        val existingUser = firebaseAuth?.currentUser?.toAuthUserInfo()
        mutableStateOf<AuthGateState>(
            when {
                existingUser != null -> AuthGateState.ActiveSession(existingUser)
                isFirebaseConfigured -> AuthGateState.Checking
                else -> AuthGateState.SignedOut
            }
        )
    }
    var isSigningIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    // Keep Firebase Auth state synced reactively without overriding Guest Mode
    DisposableEffect(firebaseAuth) {
        if (firebaseAuth == null) {
            onDispose {}
        } else {
            val listener = FirebaseAuth.AuthStateListener { auth ->
                val fbUser = auth.currentUser
                if (fbUser != null) {
                    authState = AuthGateState.ActiveSession(fbUser.toAuthUserInfo())
                    authError = null
                } else {
                    val current = authState
                    val isExplicitGuest = current is AuthGateState.ActiveSession && current.user.isGuest
                    if (!isExplicitGuest && current !is AuthGateState.Checking) {
                        authState = AuthGateState.SignedOut
                    }
                }
            }
            firebaseAuth.addAuthStateListener(listener)
            onDispose { firebaseAuth.removeAuthStateListener(listener) }
        }
    }

    // Attempt silent Google auto sign-in for returning authorized users on launch
    LaunchedEffect(isFirebaseConfigured) {
        if (authState is AuthGateState.Checking && isFirebaseConfigured) {
            val autoUser = GoogleAuthHelper.attemptAutoSignIn(context)
            authState = if (autoUser != null) {
                AuthGateState.ActiveSession(autoUser)
            } else {
                AuthGateState.SignedOut
            }
        }
    }

    when (val state = authState) {
        AuthGateState.Checking -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianBg),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = CyanBright)
            }
        }

        AuthGateState.SignedOut -> {
            // Supports the hidden 5-tap secret Admin Panel trigger directly from the Login Screen 3D orb
            val authAdminVm: MainViewModel = viewModel(
                key = "nexus_auth_screen_admin",
                factory = viewModelFactory {
                    initializer {
                        MainViewModel(
                            application = application,
                            currentUser = AuthUserInfo.GUEST,
                            firestore = null
                        )
                    }
                }
            )
            val showAdminLogin by authAdminVm.showAdminLoginDialog.collectAsStateWithLifecycle()
            val adminLoginError by authAdminVm.adminLoginError.collectAsStateWithLifecycle()
            val isAdminPanelOpen by authAdminVm.isAdminPanelOpen.collectAsStateWithLifecycle()
            val apiKeys by authAdminVm.apiKeys.collectAsStateWithLifecycle()
            val adminSettings by authAdminVm.adminSettings.collectAsStateWithLifecycle()
            val isTestingAllKeys by authAdminVm.isTestingAllKeys.collectAsStateWithLifecycle()
            val testingKeyIds by authAdminVm.testingKeyIds.collectAsStateWithLifecycle()
            val snackbarMessage by authAdminVm.snackbarMessage.collectAsStateWithLifecycle()
            val authSnackbarHostState = remember { SnackbarHostState() }

            LaunchedEffect(snackbarMessage) {
                val msg = snackbarMessage
                if (!msg.isNullOrBlank()) {
                    authSnackbarHostState.showSnackbar(msg)
                    authAdminVm.clearSnackbar()
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                AuthWelcomeScreen(
                    isFirebaseConfigured = isFirebaseConfigured,
                    isSigningIn = isSigningIn,
                    errorMessage = authError,
                    onLogoTapped = { authAdminVm.onLogoOrTitleTapped() },
                    onGoogleSignInClick = {
                        if (isSigningIn) return@AuthWelcomeScreen
                        authError = null
                        isSigningIn = true
                        scope.launch {
                            try {
                                when (val outcome = GoogleAuthHelper.signInWithGoogle(context)) {
                                    is GoogleSignInOutcome.Success -> {
                                        authState = AuthGateState.ActiveSession(outcome.user)
                                    }

                                    GoogleSignInOutcome.Cancelled -> {
                                        // User dismissed picker cleanly; no error banner needed.
                                    }

                                    is GoogleSignInOutcome.FallbackToGuest -> {
                                        Toast.makeText(
                                            context.applicationContext,
                                            outcome.reason,
                                            Toast.LENGTH_LONG
                                        ).show()
                                        authError = outcome.reason
                                    }

                                    is GoogleSignInOutcome.Error -> {
                                        Toast.makeText(
                                            context.applicationContext,
                                            outcome.message,
                                            Toast.LENGTH_LONG
                                        ).show()
                                        authError = outcome.message
                                    }
                                }
                            } finally {
                                isSigningIn = false
                            }
                        }
                    },
                    onContinueAsGuestClick = {
                        authError = null
                        authState = AuthGateState.ActiveSession(AuthUserInfo.GUEST)
                    }
                )

                AnimatedVisibility(
                    visible = isAdminPanelOpen,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    AdminControlCenterScreen(
                        isCloudSyncActive = authAdminVm.isCloudSyncActive,
                        apiKeys = apiKeys,
                        adminSettings = adminSettings,
                        isTestingAll = isTestingAllKeys,
                        testingKeyIds = testingKeyIds,
                        onBack = { authAdminVm.closeAdminPanel() },
                        onLogout = { authAdminVm.logoutAdmin() },
                        onAddSingleKey = { authAdminVm.addSingleApiKey(it) },
                        onAddBulkKeys = { authAdminVm.addBulkApiKeys(it) },
                        onToggleKeyActive = { id, active -> authAdminVm.toggleApiKeyActive(id, active) },
                        onDeleteKey = { authAdminVm.deleteApiKey(it) },
                        onTestSingleKey = { authAdminVm.testSingleApiKey(it) },
                        onTestAllKeys = { authAdminVm.testAllApiKeys() },
                        onSaveSystemPrompt = { prompt ->
                            authAdminVm.updateSystemPrompt(prompt)
                        }
                    )
                }

                if (showAdminLogin) {
                    AdminLoginDialog(
                        errorMessage = adminLoginError,
                        onDismiss = { authAdminVm.dismissAdminLogin() },
                        onSubmitPassword = { authAdminVm.submitAdminPassword(it) }
                    )
                }

                SnackbarHost(
                    hostState = authSnackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 16.dp, start = 16.dp, end = 16.dp)
                ) { data ->
                    Glass3DSnackbar(snackbarData = data)
                }
            }
        }

        is AuthGateState.ActiveSession -> {
            val sessionUser = state.user
            // Key composition and ViewModel by session UID so logout / account switching
            // tears down all Firestore listeners cleanly with zero state bleed.
            key(sessionUser.uid) {
                val vm: MainViewModel = viewModel(
                    key = "nexus_session_${sessionUser.uid}",
                    factory = viewModelFactory {
                        initializer {
                            MainViewModel(
                                application = application,
                                currentUser = sessionUser,
                                firestore = if (sessionUser.isGuest) null else firestore
                            )
                        }
                    }
                )
                NexusAiApp(
                    viewModel = vm,
                    onLogoutOrSignIn = {
                        if (sessionUser.isGuest) {
                            authError = null
                            authState = AuthGateState.SignedOut
                        } else {
                            scope.launch {
                                GoogleAuthHelper.signOut(context)
                                authState = AuthGateState.SignedOut
                            }
                        }
                    }
                )
            }
        }
    }
}

@Composable
fun NexusAiApp(
    viewModel: MainViewModel,
    onLogoutOrSignIn: () -> Unit
) {
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val activeSessionId by viewModel.activeSessionId.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val pendingImageUri by viewModel.pendingImageUri.collectAsStateWithLifecycle()
    val isGenerating by viewModel.isGenerating.collectAsStateWithLifecycle()
    val isGeneratingImage by viewModel.isGeneratingImage.collectAsStateWithLifecycle()
    val streamingMessageId by viewModel.streamingMessageId.collectAsStateWithLifecycle()
    val streamingText by viewModel.streamingText.collectAsStateWithLifecycle()
    val speakingMessageId by viewModel.speakingMessageId.collectAsStateWithLifecycle()
    val hasActiveApiKeys by viewModel.hasActiveApiKeys.collectAsStateWithLifecycle()
    val isLiveVoiceMode by viewModel.isLiveVoiceMode.collectAsStateWithLifecycle()
    val liveVoiceState by viewModel.liveVoiceState.collectAsStateWithLifecycle()
    val liveUserTranscript by viewModel.liveUserTranscript.collectAsStateWithLifecycle()
    val liveAiSubtitle by viewModel.liveAiSubtitle.collectAsStateWithLifecycle()
    val liveListenEpoch by viewModel.liveListenEpoch.collectAsStateWithLifecycle()

    val apiKeys by viewModel.apiKeys.collectAsStateWithLifecycle()
    val adminSettings by viewModel.adminSettings.collectAsStateWithLifecycle()
    val showAdminLogin by viewModel.showAdminLoginDialog.collectAsStateWithLifecycle()
    val adminLoginError by viewModel.adminLoginError.collectAsStateWithLifecycle()
    val isAdminPanelOpen by viewModel.isAdminPanelOpen.collectAsStateWithLifecycle()
    val isTestingAllKeys by viewModel.isTestingAllKeys.collectAsStateWithLifecycle()
    val testingKeyIds by viewModel.testingKeyIds.collectAsStateWithLifecycle()
    val userMemories by viewModel.userMemories.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var desktopSidebarExpanded by remember { mutableStateOf(true) }
    var showMemoryDialog by remember { mutableStateOf(false) }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Adaptive Full-Screen AI Assistant Layout:
        // Side-by-side collapsible sidebar on Expanded screens (>=840dp),
        // ModalNavigationDrawer on Compact/Medium screens.
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWideScreen = maxWidth >= 840.dp

            if (isWideScreen) {
                Row(modifier = Modifier.fillMaxSize()) {
                    AnimatedVisibility(visible = desktopSidebarExpanded) {
                        Row(modifier = Modifier.fillMaxHeight()) {
                            SidebarContent(
                                currentUser = viewModel.currentUser,
                                sessions = sessions,
                                activeSessionId = activeSessionId,
                                memoryCount = userMemories.size,
                                onNewChat = { viewModel.startNewChat() },
                                onSelectSession = { viewModel.selectSession(it) },
                                onRenameSession = { id, title -> viewModel.renameSession(id, title) },
                                onDeleteSession = { viewModel.deleteSession(it) },
                                onLogoTapped = { viewModel.onLogoOrTitleTapped() },
                                onManageMemoryClick = { showMemoryDialog = true },
                                onLogoutOrSignInClick = onLogoutOrSignIn
                            )
                        }
                    }

                    ChatMainArea(
                        messages = messages,
                        hasActiveApiKeys = hasActiveApiKeys,
                        pendingImageUri = pendingImageUri,
                        isGenerating = isGenerating,
                        isGeneratingImage = isGeneratingImage,
                        streamingMessageId = streamingMessageId,
                        streamingText = streamingText,
                        speakingMessageId = speakingMessageId,
                        isLiveVoiceMode = isLiveVoiceMode,
                        liveVoiceState = liveVoiceState,
                        liveUserTranscript = liveUserTranscript,
                        liveAiSubtitle = liveAiSubtitle,
                        liveListenEpoch = liveListenEpoch,
                        onToggleSidebar = { desktopSidebarExpanded = !desktopSidebarExpanded },
                        onLogoTapped = { viewModel.onLogoOrTitleTapped() },
                        onEnterLiveVoiceMode = { viewModel.enterLiveVoiceMode() },
                        onExitLiveVoiceMode = { viewModel.exitLiveVoiceMode() },
                        onInterruptLiveVoiceSpeaking = { viewModel.interruptLiveVoiceSpeaking() },
                        onLiveVoicePartialTranscript = { viewModel.updateLiveVoicePartialTranscript(it) },
                        onLiveVoiceFinalSpeech = { viewModel.sendLiveVoiceUtterance(it) },
                        onScheduleLiveVoiceRelisten = { viewModel.scheduleLiveVoiceRelisten(it) },
                        onAttachImage = { viewModel.setPendingImage(it) },
                        onClearPendingImage = { viewModel.clearPendingImage() },
                        onDownloadImage = { path, mime ->
                            viewModel.downloadImageToGallery(path, mime)
                        },
                        onToggleSpeak = { msgId, text ->
                            viewModel.toggleSpeakMessage(msgId, text)
                        },
                        onRegenerateResponse = { viewModel.regenerateLastResponse() },
                        onBuildExportTranscript = { viewModel.buildExportTranscript() },
                        onPostNotice = { viewModel.postNotice(it) },
                        onSendMessage = { viewModel.sendMessage(it) },
                        onAskAboutScreen = { viewModel.askAboutCurrentScreen(it) },
                        onStopGenerating = { viewModel.stopGenerating() },
                        onClearChat = { viewModel.clearCurrentChat() },
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        ModalDrawerSheet(
                            drawerContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                            drawerContentColor = TextPrimary,
                            drawerTonalElevation = 0.dp
                        ) {
                            SidebarContent(
                                currentUser = viewModel.currentUser,
                                sessions = sessions,
                                activeSessionId = activeSessionId,
                                memoryCount = userMemories.size,
                                onNewChat = {
                                    viewModel.startNewChat()
                                    scope.launch { drawerState.close() }
                                },
                                onSelectSession = { session ->
                                    viewModel.selectSession(session)
                                    scope.launch { drawerState.close() }
                                },
                                onRenameSession = { id, title -> viewModel.renameSession(id, title) },
                                onDeleteSession = { viewModel.deleteSession(it) },
                                onLogoTapped = { viewModel.onLogoOrTitleTapped() },
                                onManageMemoryClick = {
                                    scope.launch { drawerState.close() }
                                    showMemoryDialog = true
                                },
                                onLogoutOrSignInClick = {
                                    scope.launch { drawerState.close() }
                                    onLogoutOrSignIn()
                                }
                            )
                        }
                    }
                ) {
                    ChatMainArea(
                        messages = messages,
                        hasActiveApiKeys = hasActiveApiKeys,
                        pendingImageUri = pendingImageUri,
                        isGenerating = isGenerating,
                        isGeneratingImage = isGeneratingImage,
                        streamingMessageId = streamingMessageId,
                        streamingText = streamingText,
                        speakingMessageId = speakingMessageId,
                        isLiveVoiceMode = isLiveVoiceMode,
                        liveVoiceState = liveVoiceState,
                        liveUserTranscript = liveUserTranscript,
                        liveAiSubtitle = liveAiSubtitle,
                        liveListenEpoch = liveListenEpoch,
                        onToggleSidebar = {
                            scope.launch {
                                if (drawerState.isClosed) drawerState.open() else drawerState.close()
                            }
                        },
                        onLogoTapped = { viewModel.onLogoOrTitleTapped() },
                        onEnterLiveVoiceMode = { viewModel.enterLiveVoiceMode() },
                        onExitLiveVoiceMode = { viewModel.exitLiveVoiceMode() },
                        onInterruptLiveVoiceSpeaking = { viewModel.interruptLiveVoiceSpeaking() },
                        onLiveVoicePartialTranscript = { viewModel.updateLiveVoicePartialTranscript(it) },
                        onLiveVoiceFinalSpeech = { viewModel.sendLiveVoiceUtterance(it) },
                        onScheduleLiveVoiceRelisten = { viewModel.scheduleLiveVoiceRelisten(it) },
                        onAttachImage = { viewModel.setPendingImage(it) },
                        onClearPendingImage = { viewModel.clearPendingImage() },
                        onDownloadImage = { path, mime ->
                            viewModel.downloadImageToGallery(path, mime)
                        },
                        onToggleSpeak = { msgId, text ->
                            viewModel.toggleSpeakMessage(msgId, text)
                        },
                        onRegenerateResponse = { viewModel.regenerateLastResponse() },
                        onBuildExportTranscript = { viewModel.buildExportTranscript() },
                        onPostNotice = { viewModel.postNotice(it) },
                        onSendMessage = { viewModel.sendMessage(it) },
                        onAskAboutScreen = { viewModel.askAboutCurrentScreen(it) },
                        onStopGenerating = { viewModel.stopGenerating() },
                        onClearChat = { viewModel.clearCurrentChat() }
                    )
                }
            }
        }

        // Full-Screen Secret Admin Control Center Overlay (Only when unlocked with PK2009)
        AnimatedVisibility(
            visible = isAdminPanelOpen,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            AdminControlCenterScreen(
                isCloudSyncActive = viewModel.isCloudSyncActive,
                apiKeys = apiKeys,
                adminSettings = adminSettings,
                isTestingAll = isTestingAllKeys,
                testingKeyIds = testingKeyIds,
                onBack = { viewModel.closeAdminPanel() },
                onLogout = { viewModel.logoutAdmin() },
                onAddSingleKey = { viewModel.addSingleApiKey(it) },
                onAddBulkKeys = { viewModel.addBulkApiKeys(it) },
                onToggleKeyActive = { id, active -> viewModel.toggleApiKeyActive(id, active) },
                onDeleteKey = { viewModel.deleteApiKey(it) },
                onTestSingleKey = { viewModel.testSingleApiKey(it) },
                onTestAllKeys = { viewModel.testAllApiKeys() },
                onSaveSystemPrompt = { prompt ->
                    viewModel.updateSystemPrompt(prompt)
                }
            )
        }

        // Secret Admin Login Modal
        if (showAdminLogin) {
            AdminLoginDialog(
                errorMessage = adminLoginError,
                onDismiss = { viewModel.dismissAdminLogin() },
                onSubmitPassword = { viewModel.submitAdminPassword(it) }
            )
        }

        // Persistent Personal Memory Manager Modal
        if (showMemoryDialog) {
            MemoryManagerDialog(
                memories = userMemories,
                isCloudSyncActive = viewModel.isCloudSyncActive,
                onAddMemory = { category, fact -> viewModel.addManualMemory(category, fact) },
                onDeleteMemory = { memoryId -> viewModel.deleteMemory(memoryId) },
                onClearAllMemories = { viewModel.clearAllMemories() },
                onDismiss = { showMemoryDialog = false }
            )
        }

        // Floating 3D Glassmorphic Snackbar Host
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 90.dp)
        ) { data ->
            Glass3DSnackbar(snackbarData = data)
        }
    }
}
