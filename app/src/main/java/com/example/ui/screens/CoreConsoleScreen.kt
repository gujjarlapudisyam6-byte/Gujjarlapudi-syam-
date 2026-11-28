package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.ACTION_TYPE_ATTACHED_FILE
import com.example.data.ACTION_TYPE_ATTACHED_PHOTO
import com.example.data.ACTION_TYPE_EDITED_IMAGE
import com.example.data.AssistantLanguage
import com.example.data.ChatMessage
import com.example.data.DeviceAction
import com.example.data.DeviceContact
import com.example.data.PendingAttachment
import com.example.data.PendingMessageDraft
import com.example.data.PhotoAttachmentMode
import com.example.data.ReactorState
import com.example.data.SearchPlatform
import com.example.data.SearchResultItem
import com.example.data.SummaryDepth
import com.example.data.UniversalSearchState
import com.example.data.VoiceAssistantMode
import com.example.ui.components.ActiveDocumentContextPill
import com.example.ui.components.ArcReactorCore
import com.example.ui.components.AttachmentOptionsSheet
import com.example.ui.components.DhoniLogoEmblem
import com.example.ui.components.MessageConfirmationCard
import com.example.ui.components.MessageMediaPreview
import com.example.ui.components.OfflineStatusIndicator
import com.example.ui.components.PendingAttachmentBar
import com.example.ui.components.UniversalSearchResultsPanel
import com.example.ui.components.VoiceWaveformHud
import com.example.ui.components.hudBracketBorder
import com.example.ui.theme.HudAlert
import com.example.ui.theme.HudAlertContainer
import com.example.ui.theme.HudAmber
import com.example.ui.theme.HudBorderCyan
import com.example.ui.theme.HudObsidian
import com.example.ui.theme.HudPanelDark
import com.example.ui.theme.HudPanelElevated
import com.example.ui.theme.HudPanelSurface
import com.example.ui.theme.HudSuccess
import com.example.ui.theme.HudTextMuted
import com.example.ui.theme.HudTextPrimary
import com.example.ui.theme.HudTextSecondary
import com.example.ui.theme.ReactorCyan
import com.example.ui.theme.ReactorDeepBlue
import com.example.ui.theme.ReactorElectricBlue
import com.example.ui.theme.TeluguFontFamily
import com.example.ui.theme.containsTeluguScript
import com.example.viewmodel.DHONI_GREETING
import com.example.viewmodel.DataState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CoreConsoleScreen(
    isOnline: Boolean,
    messagesState: DataState<List<ChatMessage>>,
    selectedLanguage: AssistantLanguage,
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
    onSelectLanguage: (AssistantLanguage) -> Unit,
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
    onExecuteAction: (DeviceAction) -> Unit,
    onDismissError: () -> Unit,
    onVoicePermissionDenied: (String) -> Unit,
) {
    val context = LocalContext.current
    var inputText by remember { mutableStateOf("") }
    var showAttachmentSheet by remember { mutableStateOf(false) }
    var pendingMicAction by remember { mutableStateOf("listen") }
    val listState = rememberLazyListState()

    val permissionDeniedMsg = stringResource(R.string.mic_permission_denied)
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            if (pendingMicAction == "wake_word") {
                onToggleWakeWord(true)
            } else {
                onStartListening()
            }
        } else {
            onVoicePermissionDenied(permissionDeniedMsg)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            onAttachPhoto(uri)
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            onAttachDocument(uri)
        }
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            onContactsPermissionGranted()
        } else {
            onVoicePermissionDenied(
                "Contacts permission denied. You can still pick a contact manually or enter the phone number."
            )
        }
    }

    val pickContactLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickContact(),
    ) { uri ->
        if (uri != null) {
            onContactPicked(uri)
        }
    }

    val ensureMicPermission: (String, () -> Unit) -> Unit = { actionKey, onGranted ->
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPermission) {
            onGranted()
        } else {
            pendingMicAction = actionKey
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val handleMicToggle = {
        when {
            isSpeaking -> ensureMicPermission("listen") { onInterruptAndListen() }
            isListening -> onStopListening()
            else -> ensureMicPermission("listen") { onStartListening() }
        }
    }

    val handleWakeWordToggle = {
        if (wakeWordEnabled) {
            onToggleWakeWord(false)
        } else {
            ensureMicPermission("wake_word") { onToggleWakeWord(true) }
        }
    }

    val reactorState = when {
        isListening -> ReactorState.LISTENING
        isThinking -> ReactorState.THINKING
        isSpeaking -> ReactorState.SPEAKING
        else -> ReactorState.IDLE
    }

    val messages = (messagesState as? DataState.Success)?.data.orEmpty()
    val hasConversation = messages.size > 1 || streamingResponse.isNotBlank()
    val reactorSize by animateDpAsState(
        targetValue = if (hasConversation) 118.dp else 174.dp,
        animationSpec = tween(durationMillis = 280),
        label = "reactor_size",
    )

    LaunchedEffect(messages.size, streamingResponse.length) {
        val totalItems = messages.size + if (streamingResponse.isNotBlank() || isThinking) 1 else 0
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Top Tactical Telemetry Strip
        HudTelemetryHeader(
            isOnline = isOnline,
            reactorState = reactorState,
            isWakeWordStandby = isWakeWordStandby,
            selectedLanguage = selectedLanguage,
            voiceOutputEnabled = voiceOutputEnabled,
            isSpeaking = isSpeaking,
            onSelectLanguage = onSelectLanguage,
            onToggleVoiceOutput = onToggleVoiceOutput,
            onStopSpeaking = onStopSpeaking,
            onNewSession = onNewSession,
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Glowing Arc Reactor + Hands-Free Wake Word + Live Voice Waveform Module
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .background(HudPanelDark.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                .hudBracketBorder(
                    accentColor = when {
                        reactorState == ReactorState.THINKING -> HudAmber
                        isWakeWordStandby -> HudSuccess
                        else -> ReactorCyan
                    }
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = if (wakeWordEnabled) HudSuccess.copy(alpha = 0.16f) else HudPanelElevated.copy(alpha = 0.85f),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (wakeWordEnabled) HudSuccess else HudBorderCyan.copy(alpha = 0.65f),
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { handleWakeWordToggle() }
                        .testTag("wake_word_toggle_chip"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Icon(
                            imageVector = if (wakeWordEnabled) Icons.Filled.Hearing else Icons.Filled.MicOff,
                            contentDescription = stringResource(
                                if (wakeWordEnabled) R.string.wake_word_on else R.string.wake_word_off
                            ),
                            tint = if (wakeWordEnabled) HudSuccess else HudTextMuted,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(
                                if (wakeWordEnabled) R.string.wake_word_on else R.string.wake_word_off
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (wakeWordEnabled) HudSuccess else HudTextSecondary,
                        )
                    }
                }

                Text(
                    text = when {
                        reactorState == ReactorState.LISTENING -> "LISTENING • TWO-WAY LIVE"
                        reactorState == ReactorState.THINKING -> "DHONI NEURAL PROCESSING"
                        reactorState == ReactorState.SPEAKING -> "SPEAKING • TAP TO INTERRUPT"
                        isWakeWordStandby -> stringResource(R.string.wake_word_standby_status)
                        else -> "STANDBY • TAP CORE"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        reactorState == ReactorState.THINKING -> HudAmber
                        isWakeWordStandby -> HudSuccess
                        else -> ReactorCyan
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            ArcReactorCore(
                state = reactorState,
                amplitude = amplitude,
                size = reactorSize,
                onClick = handleMicToggle,
            )

            Spacer(modifier = Modifier.height(4.dp))

            VoiceWaveformHud(
                state = reactorState,
                amplitude = amplitude,
            )

            val showLiveSttStrip = partialTranscript.isNotBlank() ||
                isListening ||
                isWakeWordStandby ||
                voiceMode == VoiceAssistantMode.CONVERSATION_ACTIVE
            AnimatedVisibility(visible = showLiveSttStrip && !isSpeaking) {
                Surface(
                    color = HudPanelElevated.copy(alpha = 0.78f),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isListening) ReactorCyan.copy(alpha = 0.7f) else HudBorderCyan.copy(alpha = 0.45f),
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .testTag("live_stt_transcript_box"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.GraphicEq,
                            contentDescription = null,
                            tint = if (isListening) ReactorCyan else HudSuccess,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = when {
                                partialTranscript.isNotBlank() -> "“$partialTranscript”"
                                isListening -> stringResource(R.string.voice_live_listening)
                                isWakeWordStandby -> "Hands-free active — say “Dhoni” to start talking."
                                else -> "Two-way conversation active…"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = if (containsTeluguScript(partialTranscript)) {
                                    TeluguFontFamily
                                } else {
                                    MaterialTheme.typography.bodySmall.fontFamily
                                }
                            ),
                            color = if (partialTranscript.isNotBlank()) ReactorCyan else HudTextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            AnimatedVisibility(visible = isSpeaking) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    OutlinedButton(
                        onClick = handleMicToggle,
                        border = BorderStroke(1.dp, HudAmber),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = HudAmber.copy(alpha = 0.14f),
                            contentColor = HudAmber,
                        ),
                        shape = RoundedCornerShape(20.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("interrupt_speaking_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Mic,
                            contentDescription = stringResource(R.string.voice_interrupt_label),
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.voice_interrupt_label),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        }

        // Error or Action Feedback Banner
        AnimatedVisibility(visible = !errorBanner.isNullOrBlank() || !statusToast.isNullOrBlank()) {
            val isError = !errorBanner.isNullOrBlank()
            val bannerText = errorBanner ?: statusToast.orEmpty()
            Surface(
                color = if (isError) HudAlertContainer else HudPanelElevated,
                border = BorderStroke(1.dp, if (isError) HudAlert else ReactorCyan.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = bannerText,
                        style = MaterialTheme.typography.bodySmall,
                        color = HudTextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    if (isError && canRetryLastPrompt && !isThinking) {
                        TextButton(
                            onClick = onRetryLastPrompt,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("retry_ai_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.action_retry),
                                tint = ReactorCyan,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.action_retry),
                                style = MaterialTheme.typography.labelMedium,
                                color = ReactorCyan,
                            )
                        }
                    }
                    if (isError) {
                        IconButton(
                            onClick = onDismissError,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.action_dismiss),
                                tint = HudTextPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Live Conversation Feed
        LazyColumn(
            state = listState,
            modifier = Modifier
                .widthIn(max = 600.dp)
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (messages.isEmpty() && messagesState is DataState.Success) {
                item(key = "greeting_fallback") {
                    MessageBubbleCard(
                        role = ChatMessage.ROLE_ASSISTANT,
                        content = DHONI_GREETING,
                        timestampMs = null,
                        action = null,
                        onExecuteAction = onExecuteAction,
                        onSaveEditedImage = onSaveEditedImage,
                    )
                }
            } else {
                items(
                    items = messages,
                    key = { msg -> msg.id.ifBlank { "${msg.role}_${msg.content.hashCode()}" } },
                ) { msg ->
                    val action = if (!msg.actionType.isNullOrBlank()) {
                        DeviceAction(
                            type = msg.actionType,
                            payload = msg.actionPayload.orEmpty(),
                            label = msg.actionLabel?.ifBlank { msg.actionType } ?: msg.actionType,
                        )
                    } else {
                        null
                    }
                    MessageBubbleCard(
                        role = msg.role,
                        content = msg.content,
                        timestampMs = msg.createdAt?.toDate()?.time,
                        action = action,
                        onExecuteAction = onExecuteAction,
                        onSaveEditedImage = onSaveEditedImage,
                    )
                }
            }

            if (isThinking) {
                item(key = "streaming_reply") {
                    if (streamingResponse.isBlank()) {
                        DhoniProcessingBubble(statusText = processingStatus)
                    } else {
                        MessageBubbleCard(
                            role = ChatMessage.ROLE_ASSISTANT,
                            content = streamingResponse,
                            timestampMs = null,
                            action = null,
                            isStreaming = true,
                            onExecuteAction = onExecuteAction,
                            onSaveEditedImage = onSaveEditedImage,
                        )
                    }
                }
            }
        }

        // Active Social Message Preview / Confirmation / Contact Disambiguation Card
        if (pendingMessageDraft != null) {
            MessageConfirmationCard(
                draft = pendingMessageDraft,
                onRequestContactsPermission = {
                    contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                },
                onPickContact = {
                    pickContactLauncher.launch(null)
                },
                onSelectContact = onSelectContact,
                onUpdateRecipient = onUpdatePendingRecipient,
                onUpdateMessageBody = onUpdatePendingMessageBody,
                onProceedToConfirm = onProceedPendingDraft,
                onConfirmSend = onConfirmSendPendingMessage,
                onCancel = onCancelPendingMessage,
            )
        }

        // Live Universal & Multi-Platform Search Results Panel
        if (universalSearchState != null && pendingMessageDraft == null) {
            UniversalSearchResultsPanel(
                state = universalSearchState,
                onOpenResult = onOpenSearchResult,
                onOpenPlatformDirect = onOpenPlatformSearchDirect,
                onRetrySearch = onRetryUniversalSearch,
                onDismiss = onDismissUniversalSearch,
            )
        }

        // Quick Command Chips (hidden while an attachment, message preview, or search panel is open)
        if (pendingAttachment == null && !isLoadingAttachment && pendingMessageDraft == null && universalSearchState == null) {
            QuickPromptStrip(
                selectedLanguage = selectedLanguage,
                enabled = !isThinking,
                onPromptSelected = onSendPrompt,
            )
            Spacer(modifier = Modifier.height(6.dp))
        } else {
            Spacer(modifier = Modifier.height(4.dp))
        }

        // Uploaded attachment preview above input bar (with remove & quick edit/summary controls)
        PendingAttachmentBar(
            attachment = pendingAttachment,
            isLoading = isLoadingAttachment,
            isThinking = isThinking,
            onRemove = onRemoveAttachment,
            onSelectPhotoMode = onSelectPhotoMode,
            onSummarizeDocument = onSummarizeDocument,
        )

        // Subtle pill when a previously uploaded document remains loaded for follow-up Q&A
        if (pendingAttachment == null && !isLoadingAttachment) {
            ActiveDocumentContextPill(
                document = activeDocumentContext,
                isThinking = isThinking,
                onClear = onClearActiveDocument,
                onQuickSummary = onSummarizeDocument,
            )
        }

        val canSubmitInput = (inputText.isNotBlank() || pendingAttachment != null) && !isThinking && !isLoadingAttachment
        val placeholderRes = when (pendingAttachment) {
            is PendingAttachment.Photo -> R.string.attach_photo_placeholder
            is PendingAttachment.Document -> R.string.attach_file_placeholder
            null -> R.string.input_placeholder
        }

        // Bottom Tactical Command Input (Circular '+' on left, text input center, Send on right) + Mic Orb
        Row(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = {
                    Text(
                        text = stringResource(placeholderRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = HudTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = HudTextPrimary,
                    fontFamily = if (containsTeluguScript(inputText)) {
                        TeluguFontFamily
                    } else {
                        MaterialTheme.typography.bodyMedium.fontFamily
                    }
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ReactorCyan,
                    unfocusedBorderColor = HudBorderCyan,
                    focusedContainerColor = HudPanelDark.copy(alpha = 0.9f),
                    unfocusedContainerColor = HudPanelDark.copy(alpha = 0.8f),
                    cursorColor = ReactorCyan,
                ),
                shape = RoundedCornerShape(24.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (canSubmitInput) {
                            val toSend = inputText
                            inputText = ""
                            onSendPrompt(toSend)
                        }
                    }
                ),
                leadingIcon = {
                    IconButton(
                        onClick = { showAttachmentSheet = true },
                        enabled = !isThinking && !isLoadingAttachment,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("attachment_plus_button"),
                    ) {
                        Surface(
                            color = if (pendingAttachment != null) ReactorCyan.copy(alpha = 0.22f) else ReactorDeepBlue,
                            shape = CircleShape,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isThinking || isLoadingAttachment) {
                                    HudBorderCyan.copy(alpha = 0.4f)
                                } else {
                                    ReactorCyan.copy(alpha = 0.85f)
                                },
                            ),
                            modifier = Modifier.size(34.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = stringResource(R.string.attach_button_desc),
                                    tint = if (isThinking || isLoadingAttachment) HudTextMuted else ReactorCyan,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                },
                trailingIcon = {
                    when {
                        isThinking -> {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("sending_progress_indicator"),
                            ) {
                                CircularProgressIndicator(
                                    color = ReactorCyan,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }

                        canSubmitInput -> {
                            IconButton(
                                onClick = {
                                    if (canSubmitInput) {
                                        val toSend = inputText
                                        inputText = ""
                                        onSendPrompt(toSend)
                                    }
                                },
                                enabled = canSubmitInput,
                                modifier = Modifier.testTag("send_command_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = stringResource(R.string.send_content_desc),
                                    tint = ReactorCyan,
                                )
                            }
                        }
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("command_input_field"),
            )

            val micGlowAmplitude by animateFloatAsState(
                targetValue = when {
                    isListening -> amplitude.coerceIn(0.18f, 1.0f)
                    isWakeWordStandby -> amplitude.coerceIn(0.08f, 0.45f)
                    isSpeaking -> 0.42f
                    else -> 0f
                },
                animationSpec = tween(durationMillis = 90),
                label = "mic_halo_amp",
            )
            val micHaloColor = when {
                isListening -> HudAlert
                isSpeaking -> HudAmber
                isWakeWordStandby -> HudSuccess
                else -> ReactorCyan
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(58.dp)
                    .drawBehind {
                        if (micGlowAmplitude > 0.02f) {
                            val baseRadius = size.minDimension / 2f
                            drawCircle(
                                color = micHaloColor.copy(alpha = (0.28f + 0.35f * micGlowAmplitude).coerceAtMost(0.65f)),
                                radius = baseRadius * (1.0f + micGlowAmplitude * 0.28f),
                                style = Stroke(width = (2.dp + 2.dp * micGlowAmplitude).toPx()),
                            )
                            drawCircle(
                                color = micHaloColor.copy(alpha = 0.16f * micGlowAmplitude),
                                radius = baseRadius * (1.08f + micGlowAmplitude * 0.42f),
                            )
                        }
                    },
            ) {
                FilledIconButton(
                    onClick = handleMicToggle,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = when {
                            isListening -> HudAlert
                            isSpeaking -> HudAmber
                            isWakeWordStandby -> HudSuccess
                            else -> ReactorCyan
                        },
                        contentColor = HudObsidian,
                    ),
                    shape = CircleShape,
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("microphone_button"),
                ) {
                    Icon(
                        imageVector = when {
                            isListening -> Icons.Filled.Stop
                            isSpeaking -> Icons.Filled.Mic
                            else -> Icons.Filled.Mic
                        },
                        contentDescription = if (isSpeaking) {
                            stringResource(R.string.voice_interrupt_label)
                        } else {
                            stringResource(R.string.mic_content_desc)
                        },
                        modifier = Modifier.size(25.dp),
                    )
                }
            }
        }
    }

    if (showAttachmentSheet) {
        AttachmentOptionsSheet(
            onDismiss = { showAttachmentSheet = false },
            onAddPhotos = {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onAddFiles = {
                documentPickerLauncher.launch(
                    arrayOf(
                        "application/pdf",
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                        "text/plain",
                        "text/markdown",
                        "text/csv",
                        "application/json",
                        "text/*",
                    )
                )
            },
        )
    }
}

@Composable
private fun HudTelemetryHeader(
    isOnline: Boolean,
    reactorState: ReactorState,
    isWakeWordStandby: Boolean,
    selectedLanguage: AssistantLanguage,
    voiceOutputEnabled: Boolean,
    isSpeaking: Boolean,
    onSelectLanguage: (AssistantLanguage) -> Unit,
    onToggleVoiceOutput: () -> Unit,
    onStopSpeaking: () -> Unit,
    onNewSession: () -> Unit,
) {
    val statusText = when {
        !isOnline && reactorState == ReactorState.IDLE -> stringResource(R.string.status_offline)
        reactorState == ReactorState.LISTENING -> stringResource(R.string.status_listening)
        reactorState == ReactorState.THINKING -> stringResource(R.string.status_thinking)
        reactorState == ReactorState.SPEAKING -> stringResource(R.string.status_speaking)
        isWakeWordStandby -> stringResource(R.string.wake_word_standby_status)
        else -> stringResource(R.string.status_online)
    }
    val statusColor = when {
        !isOnline && reactorState == ReactorState.IDLE -> HudAmber
        reactorState == ReactorState.LISTENING -> ReactorCyan
        reactorState == ReactorState.THINKING -> HudAmber
        reactorState == ReactorState.SPEAKING -> ReactorElectricBlue
        isWakeWordStandby -> HudSuccess
        else -> HudSuccess
    }

    Column(
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .padding(top = 6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DhoniLogoEmblem(
                    size = 38.dp,
                    modifier = Modifier.testTag("home_brand_logo"),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = stringResource(R.string.dhoni_brand_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = HudTextPrimary,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                OfflineStatusIndicator(isOnline = isOnline)

                IconButton(
                    onClick = {
                        if (isSpeaking) onStopSpeaking() else onToggleVoiceOutput()
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("voice_toggle_button"),
                ) {
                    Icon(
                        imageVector = if (voiceOutputEnabled) {
                            Icons.AutoMirrored.Filled.VolumeUp
                        } else {
                            Icons.AutoMirrored.Filled.VolumeOff
                        },
                        contentDescription = stringResource(R.string.voice_toggle_desc),
                        tint = if (voiceOutputEnabled) ReactorCyan else HudTextMuted,
                    )
                }

                IconButton(
                    onClick = onNewSession,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("new_session_header_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.AddComment,
                        contentDescription = stringResource(R.string.new_session_desc),
                        tint = ReactorCyan,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Compact Multilingual Mode Selector (Auto / English / Telugu / Hindi)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AssistantLanguage.entries.forEach { lang ->
                val selected = lang == selectedLanguage
                Surface(
                    color = if (selected) ReactorDeepBlue else HudPanelDark.copy(alpha = 0.75f),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (selected) ReactorCyan else HudBorderCyan.copy(alpha = 0.5f),
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelectLanguage(lang) }
                        .testTag("lang_chip_${lang.code.lowercase()}"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = lang.shortLabel,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = if (lang == AssistantLanguage.TE) {
                                    TeluguFontFamily
                                } else {
                                    MaterialTheme.typography.labelMedium.fontFamily
                                }
                            ),
                            color = if (selected) ReactorCyan else HudTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageBubbleCard(
    role: String,
    content: String,
    timestampMs: Long?,
    action: DeviceAction?,
    isStreaming: Boolean = false,
    onExecuteAction: (DeviceAction) -> Unit,
    onSaveEditedImage: (String) -> Unit,
) {
    val isUser = role == ChatMessage.ROLE_USER
    val isTelugu = containsTeluguScript(content)
    val timeLabel = remember(timestampMs) {
        if (timestampMs != null) {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestampMs))
        } else {
            ""
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            color = if (isUser) HudPanelSurface else HudPanelDark.copy(alpha = 0.92f),
            border = BorderStroke(
                width = 1.dp,
                color = if (isUser) ReactorElectricBlue.copy(alpha = 0.7f) else ReactorCyan.copy(alpha = 0.55f),
            ),
            shape = RoundedCornerShape(
                topStart = 14.dp,
                topEnd = 14.dp,
                bottomStart = if (isUser) 14.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 14.dp,
            ),
            modifier = Modifier.widthIn(max = 420.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (isUser) "SIR // CMD" else if (isStreaming) "DHONI // STREAMING" else "DHONI AI",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isUser) ReactorElectricBlue else ReactorCyan,
                    )
                    if (timeLabel.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = timeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = HudTextMuted,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(5.dp))

                Text(
                    text = content,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = if (isTelugu) {
                            TeluguFontFamily
                        } else {
                            MaterialTheme.typography.bodyLarge.fontFamily
                        }
                    ),
                    color = HudTextPrimary,
                )

                if (action != null) {
                    val isMediaAction = action.type == ACTION_TYPE_ATTACHED_PHOTO ||
                        action.type == ACTION_TYPE_ATTACHED_FILE ||
                        action.type == ACTION_TYPE_EDITED_IMAGE
                    if (isMediaAction) {
                        MessageMediaPreview(
                            actionType = action.type,
                            actionPayload = action.payload,
                            actionLabel = action.label,
                            onSaveImage = onSaveEditedImage,
                        )
                    } else {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { onExecuteAction(action) },
                            border = BorderStroke(1.dp, ReactorCyan),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = ReactorCyan,
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("message_action_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bolt,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = action.label,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickPromptStrip(
    selectedLanguage: AssistantLanguage,
    enabled: Boolean,
    onPromptSelected: (String) -> Unit,
) {
    val suggestions = remember(selectedLanguage) {
        when (selectedLanguage) {
            AssistantLanguage.TE -> listOf(
                "యూట్యూబ్ లో క్రికెట్ హైలైట్స్ వెతుకు",
                "రాహుల్ కి వాట్సాప్ మెసేజ్ పంపు రేపు వస్తాను అని",
                "నమస్కారం ధోనీ, ఈరోజు తాజా వార్తలు చెప్పు",
                "ఉదయం 6:30 కి అలారం పెట్టు",
            )
            AssistantLanguage.HI -> listOf(
                "यूट्यूब पर क्रिकेट हाइलाइट्स खोजो",
                "राहुल को व्हाट्सएप मैसेज भेजो मैं कल आऊंगा",
                "धोनी, आज की ताज़ा ख़बरें बताओ",
                "धोनी, सेटिंग्स खोलो",
            )
            AssistantLanguage.EN -> listOf(
                "Search for MS Dhoni videos on YouTube and Instagram",
                "Search for Royal Enfield GT 650 videos on YouTube",
                "Send a WhatsApp message to Rahul saying I will come tomorrow",
                "Dhoni, tell me the latest news",
            )
            AssistantLanguage.AUTO -> listOf(
                "Search for MS Dhoni videos on YouTube and Instagram",
                "Send a WhatsApp message to Rahul saying I will come tomorrow",
                "తెలుగులో నాతో మాట్లాడు",
                "धोनी, आज की ताज़ा ख़बरें बताओ",
            )
        }
    }

    Row(
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        suggestions.forEachIndexed { idx, prompt ->
            val isTelugu = containsTeluguScript(prompt)
            Surface(
                color = HudPanelDark.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, HudBorderCyan.copy(alpha = 0.7f)),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(enabled = enabled) { onPromptSelected(prompt) }
                    .testTag("quick_prompt_$idx"),
            ) {
                Text(
                    text = prompt,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = if (isTelugu) {
                            TeluguFontFamily
                        } else {
                            MaterialTheme.typography.labelMedium.fontFamily
                        }
                    ),
                    color = ReactorCyan,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun DhoniProcessingBubble(statusText: String) {
    val transition = rememberInfiniteTransition(label = "dhoni_processing_dots")
    val dotScales = List(3) { index ->
        transition.animateFloat(
            initialValue = 0.55f,
            targetValue = 1.15f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = 520,
                    delayMillis = index * 150,
                    easing = LinearEasing,
                ),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "processing_dot_$index",
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dhoni_processing_bubble"),
        horizontalArrangement = Arrangement.Start,
    ) {
        Surface(
            color = HudPanelDark.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, ReactorCyan.copy(alpha = 0.65f)),
            shape = RoundedCornerShape(
                topStart = 14.dp,
                topEnd = 14.dp,
                bottomStart = 4.dp,
                bottomEnd = 14.dp,
            ),
            modifier = Modifier.widthIn(max = 420.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                Text(
                    text = "DHONI // PROCESSING",
                    style = MaterialTheme.typography.labelSmall,
                    color = HudAmber,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        dotScales.forEach { animScale ->
                            val scaleVal = animScale.value
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .scale(scaleVal)
                                    .alpha((scaleVal / 1.15f).coerceIn(0.4f, 1f))
                                    .clip(CircleShape)
                                    .background(ReactorCyan)
                            )
                        }
                    }
                    Text(
                        text = statusText.ifBlank { "Thinking, Sir…" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = HudTextPrimary,
                    )
                }
            }
        }
    }
}

