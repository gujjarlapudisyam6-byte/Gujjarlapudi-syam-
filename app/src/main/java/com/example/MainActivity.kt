package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import android.net.Uri
import com.example.ai.DhoniAiEngine
import com.example.data.DeviceAction
import com.example.data.DeviceContact
import com.example.data.FirestoreChatRepository
import com.example.data.GuestModePreferences
import com.example.data.HudDestination
import com.example.data.LocalGuestChatRepository
import com.example.data.PendingAttachment
import com.example.data.PendingMessageDraft
import com.example.data.PhotoAttachmentMode
import com.example.data.SearchPlatform
import com.example.data.SearchResultItem
import com.example.data.SummaryDepth
import com.example.data.UniversalSearchState
import com.example.data.VoiceAssistantMode
import com.example.data.authStateFlow
import com.example.data.configureAppCheck
import com.example.data.signOutUser
import com.example.device.AndroidIntegrationController
import com.example.device.AttachmentProcessor
import com.example.device.ContactsAndSocialController
import com.example.device.NetworkMonitor
import com.example.device.VoiceCommandParser
import com.example.device.VoiceController
import com.example.device.VoiceIntentResult
import com.example.ui.components.DhoniLogoEmblem
import com.example.ui.components.hudBackdrop
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CoreConsoleScreen
import com.example.ui.screens.HistoryLogsScreen
import com.example.ui.screens.SystemsHubScreen
import com.example.ui.theme.DhoniAiTheme
import com.example.ui.theme.HudDeepSpace
import com.example.ui.theme.HudObsidian
import com.example.ui.theme.HudTextMuted
import com.example.ui.theme.ReactorCyan
import com.example.ui.theme.ReactorDeepBlue
import com.example.viewmodel.DhoniViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI, ViewModels, or Firebase ops
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )

        setContent {
            DhoniAiTheme {
                DhoniAppRoot()
            }
        }
    }
}

@Composable
private fun DhoniAppRoot() {
    val context = LocalContext.current
    val networkMonitor = remember(context) { NetworkMonitor(context) }
    val isOnline by networkMonitor.isOnline.collectAsStateWithLifecycle(
        initialValue = networkMonitor.isCurrentlyOnline()
    )
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    var isGuestMode by remember(context) {
        mutableStateOf(GuestModePreferences.isGuestMode(context))
    }
    var hasAttemptedAutoSignIn by remember { mutableStateOf(false) }
    var showSplash by remember { mutableStateOf(true) }

    LaunchedEffect(user) {
        if (user != null && isGuestMode) {
            GuestModePreferences.setGuestMode(context, false)
            isGuestMode = false
        }
    }

    LaunchedEffect(Unit) {
        delay(1200L)
        showSplash = false
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when {
            user != null -> {
                key(user.uid) {
                    DhoniMainShell(
                        currentUserId = user.uid,
                        operatorName = user.displayName ?: "Sir",
                        operatorEmail = user.email.orEmpty(),
                        isOnline = isOnline,
                        isGuest = false,
                        onSignInSuccess = {
                            GuestModePreferences.setGuestMode(context, false)
                            isGuestMode = false
                        },
                        onSignedOut = {
                            GuestModePreferences.setGuestMode(context, false)
                            isGuestMode = false
                            hasAttemptedAutoSignIn = true
                        },
                    )
                }
            }

            isGuestMode -> {
                key("guest_local") {
                    DhoniMainShell(
                        currentUserId = "guest_local",
                        operatorName = "Guest",
                        operatorEmail = "",
                        isOnline = isOnline,
                        isGuest = true,
                        onSignInSuccess = {
                            GuestModePreferences.setGuestMode(context, false)
                            isGuestMode = false
                        },
                        onSignedOut = {},
                    )
                }
            }

            else -> {
                AuthScreen(
                    isOnline = isOnline,
                    allowAutoSignIn = !hasAttemptedAutoSignIn,
                    onAutoSignInAttempted = { hasAttemptedAutoSignIn = true },
                    onAuthSuccess = {
                        GuestModePreferences.setGuestMode(context, false)
                        isGuestMode = false
                    },
                    onContinueAsGuest = {
                        GuestModePreferences.setGuestMode(context, true)
                        isGuestMode = true
                    },
                )
            }
        }

        AnimatedVisibility(
            visible = showSplash,
            exit = fadeOut(animationSpec = tween(durationMillis = 360)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .testTag("dhoni_splash_overlay"),
                contentAlignment = Alignment.Center,
            ) {
                DhoniLogoEmblem(
                    size = 196.dp,
                    contentDescription = "DHONI AI Splash Logo",
                )
            }
        }
    }
}

@Composable
private fun DhoniMainShell(
    currentUserId: String,
    operatorName: String,
    operatorEmail: String,
    isOnline: Boolean,
    isGuest: Boolean,
    onSignInSuccess: () -> Unit,
    onSignedOut: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val voiceController = remember(context) { VoiceController(context) }

    DisposableEffect(lifecycleOwner, voiceController) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> voiceController.pauseForBackground()
                Lifecycle.Event.ON_START -> voiceController.resumeFromBackground()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            voiceController.release()
        }
    }

    val viewModel: DhoniViewModel = viewModel(
        key = if (isGuest) "guest_local" else currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val repository = if (isGuest) {
                    LocalGuestChatRepository(app)
                } else {
                    val databaseId = app.getString(R.string.firestore_database_id)
                    val db = FirebaseFirestore.getInstance(databaseId)
                    FirestoreChatRepository(db)
                }
                DhoniViewModel(
                    repository = repository,
                    aiEngine = DhoniAiEngine(),
                    currentUserId = currentUserId,
                    initialDisplayName = operatorName,
                )
            }
        }
    )

    // Keep profile observation alive for synced preferences
    viewModel.profileState.collectAsStateWithLifecycle()

    val sessionsState by viewModel.sessionsState.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val activeSessionId by viewModel.activeSessionId.collectAsStateWithLifecycle()
    val selectedLanguage by viewModel.selectedLanguage.collectAsStateWithLifecycle()
    val voiceOutputEnabled by viewModel.voiceOutputEnabled.collectAsStateWithLifecycle()
    val isThinking by viewModel.isThinking.collectAsStateWithLifecycle()
    val processingStatus by viewModel.processingStatus.collectAsStateWithLifecycle()
    val streamingResponse by viewModel.streamingResponse.collectAsStateWithLifecycle()
    val errorBanner by viewModel.errorBanner.collectAsStateWithLifecycle()
    val canRetryLastPrompt by viewModel.canRetryLastPrompt.collectAsStateWithLifecycle()
    val pendingAttachment by viewModel.pendingAttachment.collectAsStateWithLifecycle()
    val isLoadingAttachment by viewModel.isLoadingAttachment.collectAsStateWithLifecycle()
    val activeDocumentContext by viewModel.activeDocumentContext.collectAsStateWithLifecycle()
    val pendingAction by viewModel.pendingAction.collectAsStateWithLifecycle()
    val pendingSpeech by viewModel.pendingSpeechEvent.collectAsStateWithLifecycle()
    val pendingMessageDraft by viewModel.pendingMessageDraft.collectAsStateWithLifecycle()
    val universalSearchState by viewModel.universalSearchState.collectAsStateWithLifecycle()
    val socialStatusToast by viewModel.socialStatusToast.collectAsStateWithLifecycle()

    val voiceMode by voiceController.voiceMode.collectAsStateWithLifecycle()
    val wakeWordEnabled by voiceController.wakeWordEnabled.collectAsStateWithLifecycle()
    val isWakeWordStandby by voiceController.isWakeWordStandby.collectAsStateWithLifecycle()
    val isListening by voiceController.isListening.collectAsStateWithLifecycle()
    val isSpeaking by voiceController.isSpeaking.collectAsStateWithLifecycle()
    val amplitude by voiceController.amplitude.collectAsStateWithLifecycle()
    val partialTranscript by voiceController.partialTranscript.collectAsStateWithLifecycle()

    var currentDestination by remember { mutableStateOf(HudDestination.CORE) }
    var transientStatus by remember { mutableStateOf<String?>(null) }
    var wasOnline by remember { mutableStateOf(isOnline) }

    LaunchedEffect(isOnline) {
        if (!wasOnline && isOnline) {
            viewModel.onNetworkRestored()
        }
        wasOnline = isOnline
    }

    LaunchedEffect(selectedLanguage) {
        voiceController.updateLanguage(selectedLanguage)
    }

    LaunchedEffect(isThinking, voiceOutputEnabled) {
        voiceController.setAiProcessing(isThinking)
        if (!isThinking && !voiceOutputEnabled) {
            voiceController.resumeListeningAfterTurn()
        }
    }

    val handleVoiceTranscript: (String) -> Unit = { spokenTranscript ->
        when (val parsed = VoiceCommandParser.parseSpokenUtterance(spokenTranscript)) {
            VoiceIntentResult.WakeWordOnly -> {
                currentDestination = HudDestination.CORE
                transientStatus = "Dhoni is listening…"
                voiceController.activateAfterWakeWord()
            }

            is VoiceIntentResult.StopListening -> {
                voiceController.stopConversation(speakGoodbye = parsed.isGoodbye)
                transientStatus = if (parsed.isGoodbye) {
                    "Goodbye! Say “Dhoni” whenever you need me."
                } else {
                    "Dhoni stopped listening."
                }
            }

            else -> {
                currentDestination = HudDestination.CORE
                viewModel.handleVoiceIntent(parsed, isOnline = isOnline, context = context)
            }
        }
    }

    LaunchedEffect(voiceController, isOnline, selectedLanguage) {
        voiceController.bindCallbacks(
            onCommandCaptured = handleVoiceTranscript,
            onError = { err -> transientStatus = err },
        )
    }

    val executeDeviceAction: (DeviceAction) -> Unit = { action ->
        val result = AndroidIntegrationController.executeAction(context, action)
        transientStatus = result.message
    }

    val saveEditedImage: (String) -> Unit = { localPath ->
        scope.launch {
            AttachmentProcessor.saveImageFileToGallery(context, localPath)
                .onSuccess { msg -> transientStatus = msg }
                .onFailure { err -> transientStatus = err.message ?: "Failed to save photo." }
        }
    }

    LaunchedEffect(socialStatusToast) {
        val msg = socialStatusToast ?: return@LaunchedEffect
        transientStatus = msg
        viewModel.clearSocialStatusToast()
    }

    LaunchedEffect(transientStatus) {
        if (transientStatus != null) {
            delay(3600L)
            transientStatus = null
        }
    }

    LaunchedEffect(pendingSpeech) {
        val event = pendingSpeech ?: return@LaunchedEffect
        val (text, lang) = event.second
        voiceController.speak(text, lang)
        viewModel.clearPendingSpeech()
    }

    LaunchedEffect(pendingAction) {
        val action = pendingAction ?: return@LaunchedEffect
        executeDeviceAction(action)
        viewModel.clearPendingAction()
    }

    if (currentDestination != HudDestination.CORE) {
        BackHandler {
            currentDestination = HudDestination.CORE
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .hudBackdrop(),
    ) {
        val useRail = maxWidth >= 600.dp

        val navItems = listOf(
            Triple(HudDestination.CORE, R.string.nav_core, Icons.Filled.GraphicEq to Icons.Outlined.GraphicEq),
            Triple(HudDestination.LOGS, R.string.nav_logs, Icons.Filled.History to Icons.Outlined.History),
            Triple(HudDestination.SYSTEMS, R.string.nav_systems, Icons.Filled.Hub to Icons.Outlined.Hub),
        )

        if (useRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    containerColor = HudDeepSpace.copy(alpha = 0.96f),
                    contentColor = ReactorCyan,
                    modifier = Modifier.fillMaxHeight(),
                ) {
                    navItems.forEach { (dest, labelRes, icons) ->
                        val selected = currentDestination == dest
                        NavigationRailItem(
                            selected = selected,
                            onClick = { currentDestination = dest },
                            icon = {
                                Icon(
                                    imageVector = if (selected) icons.first else icons.second,
                                    contentDescription = stringResource(labelRes),
                                )
                            },
                            label = {
                                Text(
                                    text = stringResource(labelRes),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = ReactorCyan,
                                selectedTextColor = ReactorCyan,
                                indicatorColor = ReactorDeepBlue,
                                unselectedIconColor = HudTextMuted,
                                unselectedTextColor = HudTextMuted,
                            ),
                            modifier = Modifier.testTag("nav_rail_${dest.name.lowercase()}"),
                        )
                    }
                }
                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    modifier = Modifier.weight(1f),
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) {
                        HudDestinationContent(
                            destination = currentDestination,
                            isOnline = isOnline,
                            isGuest = isGuest,
                            messagesState = messagesState,
                            sessionsState = sessionsState,
                            activeSessionId = activeSessionId,
                            selectedLanguage = selectedLanguage,
                            voiceOutputEnabled = voiceOutputEnabled,
                            wakeWordEnabled = wakeWordEnabled,
                            isWakeWordStandby = isWakeWordStandby,
                            voiceMode = voiceMode,
                            isListening = isListening,
                            isSpeaking = isSpeaking,
                            isThinking = isThinking,
                            processingStatus = processingStatus,
                            amplitude = amplitude,
                            partialTranscript = partialTranscript,
                            streamingResponse = streamingResponse,
                            errorBanner = errorBanner,
                            canRetryLastPrompt = canRetryLastPrompt,
                            pendingAttachment = pendingAttachment,
                            isLoadingAttachment = isLoadingAttachment,
                            activeDocumentContext = activeDocumentContext,
                            pendingMessageDraft = pendingMessageDraft,
                            universalSearchState = universalSearchState,
                            statusToast = transientStatus,
                            operatorName = operatorName,
                            operatorEmail = operatorEmail,
                            onSelectLanguage = viewModel::setLanguage,
                            onToggleVoiceOutput = {
                                if (voiceOutputEnabled) voiceController.stopSpeaking()
                                viewModel.toggleVoiceOutput()
                            },
                            onToggleWakeWord = { enabled ->
                                voiceController.setWakeWordEnabled(enabled, selectedLanguage)
                                transientStatus = if (enabled) {
                                    "Hands-free “Dhoni” wake word enabled."
                                } else {
                                    "Hands-free wake word turned off."
                                }
                            },
                            onStartListening = {
                                voiceController.startActiveListening(
                                    language = selectedLanguage,
                                    onFinalResult = handleVoiceTranscript,
                                    onError = { err -> transientStatus = err },
                                )
                            },
                            onInterruptAndListen = {
                                voiceController.startActiveListening(
                                    language = selectedLanguage,
                                    onFinalResult = handleVoiceTranscript,
                                    onError = { err -> transientStatus = err },
                                )
                            },
                            onStopListening = voiceController::stopListening,
                            onStopSpeaking = voiceController::stopSpeaking,
                            onSendPrompt = { prompt ->
                                viewModel.sendUserPrompt(prompt, isOnline = isOnline, context = context)
                            },
                            onRetryLastPrompt = {
                                viewModel.retryLastPrompt(isOnline = isOnline, context = context)
                            },
                            onAttachPhoto = { uri -> viewModel.attachPhoto(context, uri) },
                            onAttachDocument = { uri -> viewModel.attachDocument(context, uri) },
                            onRemoveAttachment = viewModel::removePendingAttachment,
                            onSelectPhotoMode = viewModel::setPhotoAttachmentMode,
                            onSummarizeDocument = { depth ->
                                viewModel.summarizeDocument(depth, isOnline = isOnline, context = context)
                            },
                            onClearActiveDocument = viewModel::clearActiveDocumentContext,
                            onSaveEditedImage = saveEditedImage,
                            onContactsPermissionGranted = {
                                viewModel.onContactsPermissionGranted(context)
                            },
                            onContactPicked = { uri ->
                                viewModel.onContactPickedFromChooser(context, uri)
                            },
                            onSelectContact = viewModel::selectCandidateContact,
                            onUpdatePendingRecipient = viewModel::updatePendingRecipient,
                            onUpdatePendingMessageBody = viewModel::updatePendingMessageBody,
                            onProceedPendingDraft = viewModel::proceedPendingDraftToConfirmation,
                            onConfirmSendPendingMessage = {
                                viewModel.confirmAndSendPendingMessage(context)
                            },
                            onCancelPendingMessage = viewModel::cancelPendingMessage,
                            onOpenSearchResult = { item ->
                                val res = ContactsAndSocialController.openPlatformAppOrUrl(
                                    context = context,
                                    url = item.url,
                                    preferredPlatform = item.platform,
                                )
                                transientStatus = res.message
                            },
                            onOpenPlatformSearchDirect = { platform, url ->
                                val res = ContactsAndSocialController.openPlatformAppOrUrl(
                                    context = context,
                                    url = url,
                                    preferredPlatform = platform,
                                )
                                transientStatus = res.message
                            },
                            onRetryUniversalSearch = {
                                viewModel.retryUniversalSearch(isOnline = isOnline, context = context)
                            },
                            onDismissUniversalSearch = viewModel::dismissUniversalSearch,
                            onNewSession = {
                                voiceController.stopSpeaking()
                                viewModel.startNewSession(speakGreeting = true)
                                currentDestination = HudDestination.CORE
                            },
                            onSelectSession = { id ->
                                voiceController.stopSpeaking()
                                viewModel.selectSession(id)
                                currentDestination = HudDestination.CORE
                            },
                            onRenameSession = viewModel::renameSession,
                            onDeleteSession = viewModel::deleteSession,
                            onExecuteAction = executeDeviceAction,
                            onRunVoiceCommand = { cmd ->
                                handleVoiceTranscript(cmd)
                            },
                            onDismissError = viewModel::dismissError,
                            onVoicePermissionDenied = { msg -> transientStatus = msg },
                            onSignInSuccess = onSignInSuccess,
                            onSignOut = {
                                voiceController.stopListening()
                                voiceController.stopSpeaking()
                                signOutUser(credentialManager, scope, onSignOutComplete = onSignedOut)
                            },
                        )
                    }
                }
            }
        } else {
            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    NavigationBar(
                        containerColor = HudObsidian.copy(alpha = 0.96f),
                        contentColor = ReactorCyan,
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        navItems.forEach { (dest, labelRes, icons) ->
                            val selected = currentDestination == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentDestination = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) icons.first else icons.second,
                                        contentDescription = stringResource(labelRes),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(labelRes),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ReactorCyan,
                                    selectedTextColor = ReactorCyan,
                                    indicatorColor = ReactorDeepBlue,
                                    unselectedIconColor = HudTextMuted,
                                    unselectedTextColor = HudTextMuted,
                                ),
                                modifier = Modifier.testTag("nav_bar_${dest.name.lowercase()}"),
                            )
                        }
                    }
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    HudDestinationContent(
                        destination = currentDestination,
                        isOnline = isOnline,
                        isGuest = isGuest,
                        messagesState = messagesState,
                        sessionsState = sessionsState,
                        activeSessionId = activeSessionId,
                        selectedLanguage = selectedLanguage,
                        voiceOutputEnabled = voiceOutputEnabled,
                        wakeWordEnabled = wakeWordEnabled,
                        isWakeWordStandby = isWakeWordStandby,
                        voiceMode = voiceMode,
                        isListening = isListening,
                        isSpeaking = isSpeaking,
                        isThinking = isThinking,
                        processingStatus = processingStatus,
                        amplitude = amplitude,
                        partialTranscript = partialTranscript,
                        streamingResponse = streamingResponse,
                        errorBanner = errorBanner,
                        canRetryLastPrompt = canRetryLastPrompt,
                        pendingAttachment = pendingAttachment,
                        isLoadingAttachment = isLoadingAttachment,
                        activeDocumentContext = activeDocumentContext,
                        pendingMessageDraft = pendingMessageDraft,
                        universalSearchState = universalSearchState,
                        statusToast = transientStatus,
                        operatorName = operatorName,
                        operatorEmail = operatorEmail,
                        onSelectLanguage = viewModel::setLanguage,
                        onToggleVoiceOutput = {
                            if (voiceOutputEnabled) voiceController.stopSpeaking()
                            viewModel.toggleVoiceOutput()
                        },
                        onToggleWakeWord = { enabled ->
                            voiceController.setWakeWordEnabled(enabled, selectedLanguage)
                            transientStatus = if (enabled) {
                                "Hands-free “Dhoni” wake word enabled."
                            } else {
                                "Hands-free wake word turned off."
                            }
                        },
                        onStartListening = {
                            voiceController.startActiveListening(
                                language = selectedLanguage,
                                onFinalResult = handleVoiceTranscript,
                                onError = { err -> transientStatus = err },
                            )
                        },
                        onInterruptAndListen = {
                            voiceController.startActiveListening(
                                language = selectedLanguage,
                                onFinalResult = handleVoiceTranscript,
                                onError = { err -> transientStatus = err },
                            )
                        },
                        onStopListening = voiceController::stopListening,
                        onStopSpeaking = voiceController::stopSpeaking,
                        onSendPrompt = { prompt ->
                            viewModel.sendUserPrompt(prompt, isOnline = isOnline, context = context)
                        },
                        onRetryLastPrompt = {
                            viewModel.retryLastPrompt(isOnline = isOnline, context = context)
                        },
                        onAttachPhoto = { uri -> viewModel.attachPhoto(context, uri) },
                        onAttachDocument = { uri -> viewModel.attachDocument(context, uri) },
                        onRemoveAttachment = viewModel::removePendingAttachment,
                        onSelectPhotoMode = viewModel::setPhotoAttachmentMode,
                        onSummarizeDocument = { depth ->
                            viewModel.summarizeDocument(depth, isOnline = isOnline, context = context)
                        },
                        onClearActiveDocument = viewModel::clearActiveDocumentContext,
                        onSaveEditedImage = saveEditedImage,
                        onContactsPermissionGranted = {
                            viewModel.onContactsPermissionGranted(context)
                        },
                        onContactPicked = { uri ->
                            viewModel.onContactPickedFromChooser(context, uri)
                        },
                        onSelectContact = viewModel::selectCandidateContact,
                        onUpdatePendingRecipient = viewModel::updatePendingRecipient,
                        onUpdatePendingMessageBody = viewModel::updatePendingMessageBody,
                        onProceedPendingDraft = viewModel::proceedPendingDraftToConfirmation,
                        onConfirmSendPendingMessage = {
                            viewModel.confirmAndSendPendingMessage(context)
                        },
                        onCancelPendingMessage = viewModel::cancelPendingMessage,
                        onOpenSearchResult = { item ->
                            val res = ContactsAndSocialController.openPlatformAppOrUrl(
                                context = context,
                                url = item.url,
                                preferredPlatform = item.platform,
                            )
                            transientStatus = res.message
                        },
                        onOpenPlatformSearchDirect = { platform, url ->
                            val res = ContactsAndSocialController.openPlatformAppOrUrl(
                                context = context,
                                url = url,
                                preferredPlatform = platform,
                            )
                            transientStatus = res.message
                        },
                        onRetryUniversalSearch = {
                            viewModel.retryUniversalSearch(isOnline = isOnline, context = context)
                        },
                        onDismissUniversalSearch = viewModel::dismissUniversalSearch,
                        onNewSession = {
                            voiceController.stopSpeaking()
                            viewModel.startNewSession(speakGreeting = true)
                            currentDestination = HudDestination.CORE
                        },
                        onSelectSession = { id ->
                            voiceController.stopSpeaking()
                            viewModel.selectSession(id)
                            currentDestination = HudDestination.CORE
                        },
                        onRenameSession = viewModel::renameSession,
                        onDeleteSession = viewModel::deleteSession,
                        onExecuteAction = executeDeviceAction,
                        onRunVoiceCommand = { cmd ->
                            handleVoiceTranscript(cmd)
                        },
                        onDismissError = viewModel::dismissError,
                        onVoicePermissionDenied = { msg -> transientStatus = msg },
                        onSignInSuccess = onSignInSuccess,
                        onSignOut = {
                            voiceController.stopListening()
                            voiceController.stopSpeaking()
                            signOutUser(credentialManager, scope, onSignOutComplete = onSignedOut)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun HudDestinationContent(
    destination: HudDestination,
    isOnline: Boolean,
    isGuest: Boolean,
    messagesState: com.example.viewmodel.DataState<List<com.example.data.ChatMessage>>,
    sessionsState: com.example.viewmodel.DataState<List<com.example.data.ChatSession>>,
    activeSessionId: String?,
    selectedLanguage: com.example.data.AssistantLanguage,
    voiceOutputEnabled: Boolean,
    wakeWordEnabled: Boolean,
    isWakeWordStandby: Boolean,
    voiceMode: VoiceAssistantMode,
    isListening: Boolean,
    isSpeaking: Boolean,
    isThinking: Boolean,
    processingStatus: String,
    amplitude: Float,
    partialTranscript: String,
    streamingResponse: String,
    errorBanner: String?,
    canRetryLastPrompt: Boolean,
    pendingAttachment: PendingAttachment?,
    isLoadingAttachment: Boolean,
    activeDocumentContext: PendingAttachment.Document?,
    pendingMessageDraft: PendingMessageDraft?,
    universalSearchState: UniversalSearchState?,
    statusToast: String?,
    operatorName: String,
    operatorEmail: String,
    onSelectLanguage: (com.example.data.AssistantLanguage) -> Unit,
    onToggleVoiceOutput: () -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onStartListening: () -> Unit,
    onInterruptAndListen: () -> Unit,
    onStopListening: () -> Unit,
    onStopSpeaking: () -> Unit,
    onSendPrompt: (String) -> Unit,
    onRetryLastPrompt: () -> Unit,
    onAttachPhoto: (Uri) -> Unit,
    onAttachDocument: (Uri) -> Unit,
    onRemoveAttachment: () -> Unit,
    onSelectPhotoMode: (PhotoAttachmentMode) -> Unit,
    onSummarizeDocument: (SummaryDepth) -> Unit,
    onClearActiveDocument: () -> Unit,
    onSaveEditedImage: (String) -> Unit,
    onContactsPermissionGranted: () -> Unit,
    onContactPicked: (Uri) -> Unit,
    onSelectContact: (DeviceContact) -> Unit,
    onUpdatePendingRecipient: (String) -> Unit,
    onUpdatePendingMessageBody: (String) -> Unit,
    onProceedPendingDraft: () -> Unit,
    onConfirmSendPendingMessage: () -> Unit,
    onCancelPendingMessage: () -> Unit,
    onOpenSearchResult: (SearchResultItem) -> Unit,
    onOpenPlatformSearchDirect: (SearchPlatform, String) -> Unit,
    onRetryUniversalSearch: () -> Unit,
    onDismissUniversalSearch: () -> Unit,
    onNewSession: () -> Unit,
    onSelectSession: (String) -> Unit,
    onRenameSession: (String, String) -> Unit,
    onDeleteSession: (String) -> Unit,
    onExecuteAction: (DeviceAction) -> Unit,
    onRunVoiceCommand: (String) -> Unit,
    onDismissError: () -> Unit,
    onVoicePermissionDenied: (String) -> Unit,
    onSignInSuccess: () -> Unit,
    onSignOut: () -> Unit,
) {
    when (destination) {
        HudDestination.CORE -> CoreConsoleScreen(
            isOnline = isOnline,
            messagesState = messagesState,
            selectedLanguage = selectedLanguage,
            voiceOutputEnabled = voiceOutputEnabled,
            wakeWordEnabled = wakeWordEnabled,
            isWakeWordStandby = isWakeWordStandby,
            voiceMode = voiceMode,
            isListening = isListening,
            isSpeaking = isSpeaking,
            isThinking = isThinking,
            processingStatus = processingStatus,
            amplitude = amplitude,
            partialTranscript = partialTranscript,
            streamingResponse = streamingResponse,
            errorBanner = errorBanner,
            canRetryLastPrompt = canRetryLastPrompt,
            pendingAttachment = pendingAttachment,
            isLoadingAttachment = isLoadingAttachment,
            activeDocumentContext = activeDocumentContext,
            pendingMessageDraft = pendingMessageDraft,
            universalSearchState = universalSearchState,
            statusToast = statusToast,
            onSelectLanguage = onSelectLanguage,
            onToggleVoiceOutput = onToggleVoiceOutput,
            onToggleWakeWord = onToggleWakeWord,
            onStartListening = onStartListening,
            onInterruptAndListen = onInterruptAndListen,
            onStopListening = onStopListening,
            onStopSpeaking = onStopSpeaking,
            onSendPrompt = onSendPrompt,
            onRetryLastPrompt = onRetryLastPrompt,
            onAttachPhoto = onAttachPhoto,
            onAttachDocument = onAttachDocument,
            onRemoveAttachment = onRemoveAttachment,
            onSelectPhotoMode = onSelectPhotoMode,
            onSummarizeDocument = onSummarizeDocument,
            onClearActiveDocument = onClearActiveDocument,
            onSaveEditedImage = onSaveEditedImage,
            onContactsPermissionGranted = onContactsPermissionGranted,
            onContactPicked = onContactPicked,
            onSelectContact = onSelectContact,
            onUpdatePendingRecipient = onUpdatePendingRecipient,
            onUpdatePendingMessageBody = onUpdatePendingMessageBody,
            onProceedPendingDraft = onProceedPendingDraft,
            onConfirmSendPendingMessage = onConfirmSendPendingMessage,
            onCancelPendingMessage = onCancelPendingMessage,
            onOpenSearchResult = onOpenSearchResult,
            onOpenPlatformSearchDirect = onOpenPlatformSearchDirect,
            onRetryUniversalSearch = onRetryUniversalSearch,
            onDismissUniversalSearch = onDismissUniversalSearch,
            onNewSession = onNewSession,
            onExecuteAction = onExecuteAction,
            onDismissError = onDismissError,
            onVoicePermissionDenied = onVoicePermissionDenied,
        )

        HudDestination.LOGS -> HistoryLogsScreen(
            isOnline = isOnline,
            isGuest = isGuest,
            sessionsState = sessionsState,
            activeSessionId = activeSessionId,
            onSelectSession = onSelectSession,
            onCreateNewSession = onNewSession,
            onRenameSession = onRenameSession,
            onDeleteSession = onDeleteSession,
        )

        HudDestination.SYSTEMS -> SystemsHubScreen(
            isOnline = isOnline,
            isGuest = isGuest,
            operatorName = operatorName,
            operatorEmail = operatorEmail,
            onExecuteAction = onExecuteAction,
            onRunVoiceCommand = onRunVoiceCommand,
            onSignInSuccess = onSignInSuccess,
            onSignOut = onSignOut,
        )
    }
}
