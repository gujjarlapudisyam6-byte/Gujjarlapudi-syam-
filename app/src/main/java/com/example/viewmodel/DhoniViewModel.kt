package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.DhoniAiEngine
import com.example.ai.DhoniAiException
import com.example.ai.UniversalSearchEngine
import com.example.data.ACTION_TYPE_ATTACHED_FILE
import com.example.data.ACTION_TYPE_ATTACHED_PHOTO
import com.example.data.ACTION_TYPE_EDITED_IMAGE
import com.example.data.AssistantLanguage
import com.example.data.ChatMessage
import com.example.data.ChatRepository
import com.example.data.ChatSession
import com.example.data.DeviceAction
import com.example.data.DeviceContact
import com.example.data.MessageDraftStage
import com.example.data.MessagingPlatform
import com.example.data.PendingAttachment
import com.example.data.PendingMessageDraft
import com.example.data.PhotoAttachmentMode
import com.example.data.SafeUrlValidator
import com.example.data.SearchPlatform
import com.example.data.SummaryDepth
import com.example.data.UniversalSearchState
import com.example.data.UserProfile
import com.example.device.AttachmentProcessor
import com.example.device.ContactsAndSocialController
import com.example.device.VoiceCommandParser
import com.example.device.VoiceIntentResult
import com.example.ui.theme.containsHindiScript
import com.example.ui.theme.containsTeluguScript
import com.google.firebase.firestore.FirebaseFirestoreException
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "DhoniViewModel"
private const val STOP_TIMEOUT_MS = 5000L
private const val DUPLICATE_SUBMIT_WINDOW_MS = 1200L
const val DHONI_GREETING = "Hello Sir, DHONI is online. How can I help you?"

sealed interface DataState<out T> {
    data object Loading : DataState<Nothing>
    data class Success<T>(val data: T) : DataState<T>
    data class Error(val message: String) : DataState<Nothing>
}

@OptIn(ExperimentalCoroutinesApi::class)
class DhoniViewModel(
    private val repository: ChatRepository,
    private val aiEngine: DhoniAiEngine,
    private val currentUserId: String,
    private val initialDisplayName: String,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val searchEngine: UniversalSearchEngine = UniversalSearchEngine(),
) : ViewModel() {

    private val _selectedLanguage = MutableStateFlow(AssistantLanguage.AUTO)
    val selectedLanguage: StateFlow<AssistantLanguage> = _selectedLanguage.asStateFlow()

    private val _voiceOutputEnabled = MutableStateFlow(true)
    val voiceOutputEnabled: StateFlow<Boolean> = _voiceOutputEnabled.asStateFlow()

    private val _activeSessionId = MutableStateFlow<String?>(null)
    val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

    private val _isThinking = MutableStateFlow(false)
    val isThinking: StateFlow<Boolean> = _isThinking.asStateFlow()

    private val _processingStatus = MutableStateFlow("Thinking, Sir…")
    val processingStatus: StateFlow<String> = _processingStatus.asStateFlow()

    private val _streamingResponse = MutableStateFlow("")
    val streamingResponse: StateFlow<String> = _streamingResponse.asStateFlow()

    private val _errorBanner = MutableStateFlow<String?>(null)
    val errorBanner: StateFlow<String?> = _errorBanner.asStateFlow()

    private val _canRetryLastPrompt = MutableStateFlow(false)
    val canRetryLastPrompt: StateFlow<Boolean> = _canRetryLastPrompt.asStateFlow()

    private val _pendingAttachment = MutableStateFlow<PendingAttachment?>(null)
    val pendingAttachment: StateFlow<PendingAttachment?> = _pendingAttachment.asStateFlow()

    private val _isLoadingAttachment = MutableStateFlow(false)
    val isLoadingAttachment: StateFlow<Boolean> = _isLoadingAttachment.asStateFlow()

    private val _activeDocumentContext = MutableStateFlow<PendingAttachment.Document?>(null)
    val activeDocumentContext: StateFlow<PendingAttachment.Document?> = _activeDocumentContext.asStateFlow()

    private val _pendingAction = MutableStateFlow<DeviceAction?>(null)
    val pendingAction: StateFlow<DeviceAction?> = _pendingAction.asStateFlow()

    private val _pendingSpeechEvent = MutableStateFlow<Pair<Long, Pair<String, AssistantLanguage>>?>(null)
    val pendingSpeechEvent: StateFlow<Pair<Long, Pair<String, AssistantLanguage>>?> = _pendingSpeechEvent.asStateFlow()

    private val _pendingMessageDraft = MutableStateFlow<PendingMessageDraft?>(null)
    val pendingMessageDraft: StateFlow<PendingMessageDraft?> = _pendingMessageDraft.asStateFlow()

    private val _universalSearchState = MutableStateFlow<UniversalSearchState?>(null)
    val universalSearchState: StateFlow<UniversalSearchState?> = _universalSearchState.asStateFlow()

    private val _socialStatusToast = MutableStateFlow<String?>(null)
    val socialStatusToast: StateFlow<String?> = _socialStatusToast.asStateFlow()

    private val requestInFlight = AtomicBoolean(false)
    private var lastSubmittedPrompt: String? = null
    private var lastSubmittedAtMs: Long = 0L
    private var failedPromptPendingRetry: String? = null
    private var failedAttachmentPendingRetry: PendingAttachment? = null
    private var failedSessionIdPendingRetry: String? = null

    private var hasInitializedSession = false
    private var hasSpokenBootGreeting = false

    val profileState: StateFlow<DataState<UserProfile?>> = repository.observeProfile(currentUserId)
        .map<UserProfile?, DataState<UserProfile?>> { profile ->
            if (profile != null) {
                _selectedLanguage.value = AssistantLanguage.fromCode(profile.preferredLanguage)
                _voiceOutputEnabled.value = profile.voiceOutputEnabled
            }
            DataState.Success(profile)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            safeLogW("Error observing profile", rootError)
            emit(DataState.Error(rootError.message ?: "Failed to load profile"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = DataState.Loading
        )

    val sessionsState: StateFlow<DataState<List<ChatSession>>> = repository.observeSessions(currentUserId)
        .map<List<ChatSession>, DataState<List<ChatSession>>> { sessions ->
            if (!hasInitializedSession) {
                hasInitializedSession = true
                if (sessions.isNotEmpty()) {
                    _activeSessionId.value = sessions.first().id
                } else {
                    startNewSession(speakGreeting = true)
                }
            } else if (_activeSessionId.value != null && sessions.none { it.id == _activeSessionId.value }) {
                _activeSessionId.value = sessions.firstOrNull()?.id
            }
            DataState.Success(sessions)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            safeLogW("Error observing sessions", rootError)
            emit(DataState.Error(rootError.message ?: "Failed to sync conversation history"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = DataState.Loading
        )

    val messagesState: StateFlow<DataState<List<ChatMessage>>> = _activeSessionId
        .flatMapLatest { sessionId ->
            if (sessionId.isNullOrBlank()) {
                flowOf<DataState<List<ChatMessage>>>(DataState.Success(emptyList()))
            } else {
                repository.observeMessages(currentUserId, sessionId)
                    .map<List<ChatMessage>, DataState<List<ChatMessage>>> { DataState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        safeLogW("Error observing messages", rootError)
                        emit(DataState.Error(rootError.message ?: "Failed to load session messages"))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = DataState.Loading
        )

    init {
        viewModelScope.launch {
            repository.ensureProfile(currentUserId, initialDisplayName)
        }
        triggerBootGreetingIfNeeded()
    }

    private fun triggerBootGreetingIfNeeded() {
        if (!hasSpokenBootGreeting) {
            hasSpokenBootGreeting = true
            emitSpeech(DHONI_GREETING, AssistantLanguage.EN)
        }
    }

    private fun emitSpeech(text: String, language: AssistantLanguage) {
        if (_voiceOutputEnabled.value) {
            _pendingSpeechEvent.value = System.nanoTime() to (text to language)
        }
    }

    fun clearPendingSpeech() {
        _pendingSpeechEvent.value = null
    }

    fun dismissError() {
        _errorBanner.value = null
        _canRetryLastPrompt.value = false
    }

    fun clearPendingAction() {
        _pendingAction.value = null
    }

    fun clearSocialStatusToast() {
        _socialStatusToast.value = null
    }

    fun dismissUniversalSearch() {
        _universalSearchState.value = null
    }

    fun onNetworkRestored() {
        aiEngine.resetCooldown()
        val currentError = _errorBanner.value.orEmpty().lowercase()
        if (currentError.contains("offline") ||
            currentError.contains("internet") ||
            currentError.contains("connection") ||
            currentError.contains("busy")
        ) {
            _errorBanner.value = null
        }
    }

    fun attachPhoto(context: Context, uri: Uri) {
        viewModelScope.launch {
            _errorBanner.value = null
            _isLoadingAttachment.value = true
            try {
                val result = AttachmentProcessor.loadPhotoFromUri(context, uri)
                result.onSuccess { photo ->
                    _pendingAttachment.value = photo
                }.onFailure { err ->
                    _errorBanner.value = err.message
                        ?: "Could not upload that photo. Please try a JPG, PNG, or WEBP image under 15 MB."
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isLoadingAttachment.value = false
            }
        }
    }

    fun attachDocument(context: Context, uri: Uri) {
        viewModelScope.launch {
            _errorBanner.value = null
            _isLoadingAttachment.value = true
            try {
                val result = AttachmentProcessor.loadDocumentFromUri(context, uri)
                result.onSuccess { doc ->
                    _pendingAttachment.value = doc
                }.onFailure { err ->
                    _errorBanner.value = err.message
                        ?: "Could not read that document. Please upload a PDF, DOCX, TXT, MD, or CSV file."
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isLoadingAttachment.value = false
            }
        }
    }

    fun setPhotoAttachmentMode(mode: PhotoAttachmentMode) {
        val current = _pendingAttachment.value as? PendingAttachment.Photo ?: return
        _pendingAttachment.value = current.copy(mode = mode)
    }

    fun removePendingAttachment() {
        _pendingAttachment.value = null
    }

    fun clearActiveDocumentContext() {
        _activeDocumentContext.value = null
    }

    fun setLanguage(language: AssistantLanguage) {
        _selectedLanguage.value = language
        viewModelScope.launch {
            repository.updatePreferences(currentUserId, language, _voiceOutputEnabled.value)
        }
    }

    fun toggleVoiceOutput() {
        val next = !_voiceOutputEnabled.value
        _voiceOutputEnabled.value = next
        viewModelScope.launch {
            repository.updatePreferences(currentUserId, _selectedLanguage.value, next)
        }
    }

    fun selectSession(sessionId: String) {
        _activeSessionId.value = sessionId
        _errorBanner.value = null
        _canRetryLastPrompt.value = false
        failedPromptPendingRetry = null
        failedAttachmentPendingRetry = null
        failedSessionIdPendingRetry = null
        _pendingAttachment.value = null
        _activeDocumentContext.value = null
        _pendingAction.value = null
    }

    fun startNewSession(speakGreeting: Boolean = true) {
        viewModelScope.launch {
            _errorBanner.value = null
            _canRetryLastPrompt.value = false
            failedPromptPendingRetry = null
            failedAttachmentPendingRetry = null
            failedSessionIdPendingRetry = null
            _pendingAttachment.value = null
            _activeDocumentContext.value = null
            _pendingAction.value = null
            val result = repository.createSession(
                userId = currentUserId,
                title = "Command Session",
                language = _selectedLanguage.value,
                greetingText = DHONI_GREETING,
            )
            result.onSuccess { newId ->
                _activeSessionId.value = newId
                if (speakGreeting) {
                    emitSpeech(DHONI_GREETING, AssistantLanguage.EN)
                }
            }.onFailure { err ->
                _errorBanner.value = err.localizedMessage ?: "Failed to create new session."
            }
        }
    }

    fun renameSession(sessionId: String, newTitle: String) {
        val cleaned = newTitle.trim()
        if (cleaned.isEmpty()) return
        viewModelScope.launch {
            repository.renameSession(
                userId = currentUserId,
                sessionId = sessionId,
                newTitle = cleaned,
                language = _selectedLanguage.value,
            ).onFailure { err ->
                _errorBanner.value = err.localizedMessage ?: "Failed to rename session."
            }
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            repository.deleteSession(currentUserId, sessionId).onFailure { err ->
                _errorBanner.value = err.localizedMessage ?: "Failed to delete session."
            }
        }
    }

    fun summarizeDocument(
        depth: SummaryDepth,
        isOnline: Boolean = true,
        context: Context? = null,
    ) {
        if (_pendingAttachment.value !is PendingAttachment.Document && _activeDocumentContext.value == null) {
            return
        }
        sendUserPrompt(
            rawPrompt = depth.promptInstruction,
            isOnline = isOnline,
            context = context,
        )
    }

    fun handleVoiceIntent(
        intent: VoiceIntentResult,
        isOnline: Boolean,
        context: Context?,
    ) {
        // Intercept voice replies when a social message confirmation / disambiguation / body is awaiting user response
        if (_pendingMessageDraft.value != null) {
            val rawSpoken = when (intent) {
                is VoiceIntentResult.GeneralQuery -> intent.cleanedPrompt
                is VoiceIntentResult.StopListening -> "cancel"
                else -> null
            }
            if (rawSpoken != null && tryHandlePendingDraftReply(rawSpoken, context)) {
                return
            }
        }

        when (intent) {
            is VoiceIntentResult.SummarizeFile -> {
                if (_pendingAttachment.value is PendingAttachment.Document || _activeDocumentContext.value != null) {
                    summarizeDocument(intent.depth, isOnline = isOnline, context = context)
                } else {
                    emitSpeech(
                        "Please attach a document using the plus button first, and I will summarize it right away.",
                        AssistantLanguage.EN,
                    )
                }
            }

            is VoiceIntentResult.ExplainPhoto -> {
                val photo = _pendingAttachment.value as? PendingAttachment.Photo
                if (photo != null) {
                    _pendingAttachment.value = photo.copy(mode = PhotoAttachmentMode.ANALYZE)
                    sendUserPrompt(
                        rawPrompt = intent.userPrompt.ifBlank { "Explain this photo clearly in detail." },
                        isOnline = isOnline,
                        context = context,
                    )
                } else {
                    emitSpeech(
                        "Please add a photo using the plus button first, and I will explain or edit it for you.",
                        AssistantLanguage.EN,
                    )
                }
            }

            is VoiceIntentResult.SendSocialMessage -> {
                startSocialMessageWorkflow(
                    platform = intent.platform,
                    recipientQuery = intent.recipientQuery,
                    messageBody = intent.messageBody,
                    originalUtterance = intent.originalUtterance,
                    isOnline = isOnline,
                    context = context,
                )
            }

            is VoiceIntentResult.UniversalSearch -> {
                runUniversalSearch(
                    query = intent.query,
                    platforms = intent.platforms,
                    originalUtterance = intent.originalUtterance,
                    isOnline = isOnline,
                    context = context,
                )
            }

            is VoiceIntentResult.OpenSocialPlatform -> {
                viewModelScope.launch {
                    val result = if (context != null) {
                        ContactsAndSocialController.openSocialApp(
                            context = context,
                            platformName = intent.platform.displayName,
                            fallbackUrl = intent.platform.buildHomeUrl(),
                            packages = intent.platform.packageNames,
                        )
                    } else {
                        null
                    }
                    val confirmation = result?.message ?: "Opening ${intent.platform.displayName}, Sir."
                    appendInstantExchange(
                        userText = intent.originalUtterance,
                        assistantText = confirmation,
                        action = DeviceAction(
                            type = "URL",
                            payload = intent.platform.buildHomeUrl(),
                            label = "Open ${intent.platform.displayName}",
                        ),
                    )
                    _socialStatusToast.value = confirmation
                    emitSpeech(confirmation, AssistantLanguage.EN)
                }
            }

            is VoiceIntentResult.DirectDeviceAction -> {
                viewModelScope.launch {
                    appendInstantExchange(
                        userText = intent.originalUtterance,
                        assistantText = intent.spokenConfirmation,
                        action = intent.action,
                    )
                    _pendingAction.value = intent.action
                    emitSpeech(intent.spokenConfirmation, AssistantLanguage.EN)
                }
            }

            is VoiceIntentResult.GeneralQuery -> {
                sendUserPrompt(
                    rawPrompt = intent.cleanedPrompt,
                    isOnline = isOnline,
                    context = context,
                )
            }

            VoiceIntentResult.WakeWordOnly,
            is VoiceIntentResult.StopListening -> Unit
        }
    }

    private fun tryHandlePendingDraftReply(input: String, context: Context?): Boolean {
        val draft = _pendingMessageDraft.value ?: return false
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return false

        if (VoiceCommandParser.isNegativeCancellation(trimmed)) {
            cancelPendingMessage()
            return true
        }

        when (draft.stage) {
            MessageDraftStage.AWAITING_CONFIRMATION -> {
                if (VoiceCommandParser.isAffirmativeConfirmation(trimmed)) {
                    if (context != null) {
                        confirmAndSendPendingMessage(context)
                    }
                    return true
                }
                return false
            }

            MessageDraftStage.DISAMBIGUATE_CONTACT -> {
                val index = VoiceCommandParser.parseSelectionIndex(trimmed)
                if (index != null && index in draft.candidateContacts.indices) {
                    selectCandidateContact(draft.candidateContacts[index])
                    return true
                }
                val byName = draft.candidateContacts.firstOrNull {
                    it.displayName.equals(trimmed, ignoreCase = true) ||
                        it.displayName.contains(trimmed, ignoreCase = true)
                }
                if (byName != null) {
                    selectCandidateContact(byName)
                    return true
                }
                return false
            }

            MessageDraftStage.AWAITING_MESSAGE_BODY -> {
                val updated = draft.copy(
                    messageBody = trimmed,
                    stage = MessageDraftStage.AWAITING_CONFIRMATION,
                )
                _pendingMessageDraft.value = updated
                speakMessageConfirmation(updated)
                return true
            }

            else -> return false
        }
    }

    fun startSocialMessageWorkflow(
        platform: MessagingPlatform,
        recipientQuery: String,
        messageBody: String,
        originalUtterance: String,
        isOnline: Boolean,
        context: Context?,
    ) {
        val cleanedRecipient = recipientQuery.trim()
        val cleanedBody = messageBody.trim()

        viewModelScope.launch {
            appendUserMessageOnly(originalUtterance)
        }

        when (platform) {
            MessagingPlatform.WHATSAPP -> {
                if (context == null || !ContactsAndSocialController.hasContactsPermission(context)) {
                    val draft = PendingMessageDraft(
                        platform = MessagingPlatform.WHATSAPP,
                        recipientQuery = cleanedRecipient,
                        messageBody = cleanedBody,
                        stage = MessageDraftStage.NEEDS_CONTACTS_PERMISSION,
                        infoNote = "Grant Contacts access or pick a contact manually so DHONI messages the exact right person.",
                    )
                    _pendingMessageDraft.value = draft
                    emitSpeech(
                        "Please allow Contacts permission or pick the contact manually so I can find ${cleanedRecipient.ifBlank { "your recipient" }} on WhatsApp.",
                        AssistantLanguage.EN,
                    )
                    return
                }

                resolveWhatsAppContactAndAdvance(
                    context = context,
                    recipientQuery = cleanedRecipient,
                    messageBody = cleanedBody,
                )
            }

            MessagingPlatform.INSTAGRAM -> {
                val sanitizedHandle = SafeUrlValidator.sanitizeSocialHandle(cleanedRecipient)
                val infoNote = "Instagram restricts automated direct messaging for personal accounts. After your confirmation, DHONI will copy your message and open Instagram Direct so you can send it safely."
                val initialStage = if (cleanedRecipient.isBlank()) {
                    MessageDraftStage.NEEDS_RECIPIENT_DETAILS
                } else {
                    MessageDraftStage.NEEDS_RECIPIENT_DETAILS
                }
                val draft = PendingMessageDraft(
                    platform = MessagingPlatform.INSTAGRAM,
                    recipientQuery = cleanedRecipient,
                    resolvedRecipientName = cleanedRecipient,
                    resolvedDestination = sanitizedHandle,
                    messageBody = cleanedBody,
                    stage = initialStage,
                    lookupInProgress = isOnline && cleanedRecipient.isNotBlank(),
                    infoNote = infoNote,
                )
                _pendingMessageDraft.value = draft

                if (cleanedRecipient.isNotBlank()) {
                    emitSpeech(
                        if (cleanedBody.isNotBlank()) {
                            "Looking up $cleanedRecipient on Instagram. Please confirm the exact username and message before I open Instagram Direct."
                        } else {
                            "Looking up $cleanedRecipient on Instagram. Please confirm their username and enter or speak your message."
                        },
                        AssistantLanguage.EN,
                    )
                    if (isOnline) {
                        viewModelScope.launch {
                            val profiles = searchEngine.searchInstagramProfiles(cleanedRecipient)
                            val current = _pendingMessageDraft.value
                            if (current != null && current.platform == MessagingPlatform.INSTAGRAM) {
                                _pendingMessageDraft.value = current.copy(
                                    suggestedProfiles = profiles,
                                    lookupInProgress = false,
                                )
                            }
                        }
                    }
                } else {
                    emitSpeech("Who would you like to message on Instagram? Enter their username and message.", AssistantLanguage.EN)
                }
            }

            MessagingPlatform.SNAPCHAT -> {
                val sanitizedHandle = SafeUrlValidator.sanitizeSocialHandle(cleanedRecipient)
                val infoNote = "Snapchat does not provide an official direct-send messaging API for third-party apps. After your confirmation, DHONI will copy your message and open Snapchat so you can send it."
                val draft = PendingMessageDraft(
                    platform = MessagingPlatform.SNAPCHAT,
                    recipientQuery = cleanedRecipient,
                    resolvedRecipientName = cleanedRecipient,
                    resolvedDestination = sanitizedHandle,
                    messageBody = cleanedBody,
                    stage = MessageDraftStage.NEEDS_RECIPIENT_DETAILS,
                    infoNote = infoNote,
                )
                _pendingMessageDraft.value = draft
                emitSpeech(
                    "Snapchat does not allow third-party apps to send messages directly. Confirm the username and message for ${cleanedRecipient.ifBlank { "your friend" }}, and I will open Snapchat with your message ready.",
                    AssistantLanguage.EN,
                )
            }
        }
    }

    fun onContactsPermissionGranted(context: Context) {
        val draft = _pendingMessageDraft.value ?: return
        if (draft.platform != MessagingPlatform.WHATSAPP) return
        resolveWhatsAppContactAndAdvance(
            context = context,
            recipientQuery = draft.recipientQuery,
            messageBody = draft.messageBody,
        )
    }

    fun onContactPickedFromChooser(context: Context, contactUri: Uri) {
        val draft = _pendingMessageDraft.value ?: return
        val contact = ContactsAndSocialController.resolvePickedContact(context, contactUri)
        if (contact == null) {
            _socialStatusToast.value = "Could not read that contact. Please enter the phone number directly."
            _pendingMessageDraft.value = draft.copy(stage = MessageDraftStage.NEEDS_RECIPIENT_DETAILS)
            return
        }
        if (contact.normalizedDigits.length < 7) {
            _pendingMessageDraft.value = draft.copy(
                resolvedRecipientName = contact.displayName,
                resolvedDestination = contact.phoneNumber,
                stage = MessageDraftStage.NEEDS_RECIPIENT_DETAILS,
                infoNote = "Selected ${contact.displayName}. Please confirm or enter their WhatsApp phone number.",
            )
            return
        }
        selectCandidateContact(contact)
    }

    fun selectCandidateContact(contact: DeviceContact) {
        val draft = _pendingMessageDraft.value ?: return
        val nextStage = if (draft.messageBody.isNotBlank()) {
            MessageDraftStage.AWAITING_CONFIRMATION
        } else {
            MessageDraftStage.AWAITING_MESSAGE_BODY
        }
        val updated = draft.copy(
            resolvedRecipientName = contact.displayName,
            resolvedDestination = contact.phoneNumber,
            stage = nextStage,
            candidateContacts = emptyList(),
            infoNote = if (draft.platform == MessagingPlatform.WHATSAPP) {
                "Verified contact: ${contact.displayName} (${contact.phoneNumber}). DHONI will open WhatsApp with this message ready to send."
            } else {
                draft.infoNote
            },
        )
        _pendingMessageDraft.value = updated
        if (nextStage == MessageDraftStage.AWAITING_CONFIRMATION) {
            speakMessageConfirmation(updated)
        } else {
            emitSpeech(
                "Selected ${contact.displayName}. What message would you like to send on ${draft.platform.displayName}?",
                AssistantLanguage.EN,
            )
        }
    }

    fun updatePendingRecipient(destination: String) {
        val draft = _pendingMessageDraft.value ?: return
        _pendingMessageDraft.value = draft.copy(
            resolvedDestination = destination,
            resolvedRecipientName = draft.resolvedRecipientName.ifBlank { destination },
        )
    }

    fun updatePendingMessageBody(body: String) {
        val draft = _pendingMessageDraft.value ?: return
        _pendingMessageDraft.value = draft.copy(messageBody = body)
    }

    fun proceedPendingDraftToConfirmation() {
        val draft = _pendingMessageDraft.value ?: return
        if (draft.resolvedDestination.isBlank() || draft.messageBody.isBlank()) return
        val updated = draft.copy(stage = MessageDraftStage.AWAITING_CONFIRMATION)
        _pendingMessageDraft.value = updated
        speakMessageConfirmation(updated)
    }

    fun confirmAndSendPendingMessage(context: Context) {
        val draft = _pendingMessageDraft.value ?: return
        _pendingMessageDraft.value = null

        val result = ContactsAndSocialController.dispatchConfirmedMessage(context, draft)
        _socialStatusToast.value = result.summaryMessage

        viewModelScope.launch {
            appendAssistantMessageOnly(result.summaryMessage, action = null)
        }
        emitSpeech(result.summaryMessage, AssistantLanguage.EN)
    }

    fun cancelPendingMessage() {
        if (_pendingMessageDraft.value == null) return
        _pendingMessageDraft.value = null
        val msg = "Okay Sir, I cancelled that message."
        _socialStatusToast.value = msg
        emitSpeech(msg, AssistantLanguage.EN)
    }

    private fun resolveWhatsAppContactAndAdvance(
        context: Context,
        recipientQuery: String,
        messageBody: String,
    ) {
        if (recipientQuery.isBlank()) {
            _pendingMessageDraft.value = PendingMessageDraft(
                platform = MessagingPlatform.WHATSAPP,
                recipientQuery = "",
                messageBody = messageBody,
                stage = MessageDraftStage.NEEDS_RECIPIENT_DETAILS,
                infoNote = "Pick a contact or enter the recipient's phone number to prepare your WhatsApp message.",
            )
            emitSpeech("Who would you like to message on WhatsApp? Please pick a contact or enter their number.", AssistantLanguage.EN)
            return
        }

        val matches = ContactsAndSocialController.searchContactsByName(context, recipientQuery)
        when {
            matches.isEmpty() -> {
                _pendingMessageDraft.value = PendingMessageDraft(
                    platform = MessagingPlatform.WHATSAPP,
                    recipientQuery = recipientQuery,
                    resolvedRecipientName = recipientQuery,
                    messageBody = messageBody,
                    stage = MessageDraftStage.NEEDS_RECIPIENT_DETAILS,
                    infoNote = "No contact named \"$recipientQuery\" was found in your phone contacts. Pick a contact or enter their number.",
                )
                emitSpeech(
                    "I couldn't find $recipientQuery in your contacts. Please pick a contact or enter their phone number.",
                    AssistantLanguage.EN,
                )
            }

            matches.size == 1 -> {
                val match = matches.first()
                val nextStage = if (messageBody.isNotBlank()) {
                    MessageDraftStage.AWAITING_CONFIRMATION
                } else {
                    MessageDraftStage.AWAITING_MESSAGE_BODY
                }
                val draft = PendingMessageDraft(
                    platform = MessagingPlatform.WHATSAPP,
                    recipientQuery = recipientQuery,
                    resolvedRecipientName = match.displayName,
                    resolvedDestination = match.phoneNumber,
                    messageBody = messageBody,
                    stage = nextStage,
                    infoNote = "Verified contact from your address book. DHONI will open WhatsApp with this message pre-filled after your confirmation.",
                )
                _pendingMessageDraft.value = draft
                if (nextStage == MessageDraftStage.AWAITING_CONFIRMATION) {
                    speakMessageConfirmation(draft)
                } else {
                    emitSpeech(
                        "Found ${match.displayName}. What message would you like to send on WhatsApp?",
                        AssistantLanguage.EN,
                    )
                }
            }

            else -> {
                _pendingMessageDraft.value = PendingMessageDraft(
                    platform = MessagingPlatform.WHATSAPP,
                    recipientQuery = recipientQuery,
                    messageBody = messageBody,
                    stage = MessageDraftStage.DISAMBIGUATE_CONTACT,
                    candidateContacts = matches,
                    infoNote = "Multiple contacts match \"$recipientQuery\". Choose the exact recipient so we never message the wrong person.",
                )
                emitSpeech(
                    "I found ${matches.size} contacts matching $recipientQuery. Please select the right contact before I prepare the message.",
                    AssistantLanguage.EN,
                )
            }
        }
    }

    private fun speakMessageConfirmation(draft: PendingMessageDraft) {
        val recipient = draft.resolvedRecipientName.ifBlank { draft.resolvedDestination }
        val prompt = when (draft.platform) {
            MessagingPlatform.WHATSAPP ->
                "You want to send $recipient this WhatsApp message: ${draft.messageBody}. Should I send it?"
            MessagingPlatform.INSTAGRAM ->
                "You want to send $recipient this Instagram message: ${draft.messageBody}. Should I open Instagram Direct with your message?"
            MessagingPlatform.SNAPCHAT ->
                "You want to send $recipient this Snapchat message: ${draft.messageBody}. Should I open Snapchat with your message copied?"
        }
        emitSpeech(prompt, AssistantLanguage.EN)
    }

    fun runUniversalSearch(
        query: String,
        platforms: List<SearchPlatform>,
        originalUtterance: String,
        isOnline: Boolean,
        context: Context?,
    ) {
        val targetPlatforms = platforms.distinct().ifEmpty { listOf(SearchPlatform.GOOGLE) }
        val cleanedQuery = query.trim()

        if (cleanedQuery.isEmpty()) {
            val firstPlatform = targetPlatforms.first()
            if (context != null) {
                val res = ContactsAndSocialController.openSocialApp(
                    context = context,
                    platformName = firstPlatform.displayName,
                    fallbackUrl = firstPlatform.buildHomeUrl(),
                    packages = firstPlatform.packageNames,
                )
                _socialStatusToast.value = res.message
            }
            emitSpeech("What would you like me to search on ${firstPlatform.displayName}, Sir?", AssistantLanguage.EN)
            return
        }

        if (!isOnline) {
            _universalSearchState.value = UniversalSearchState(
                query = cleanedQuery,
                platforms = targetPlatforms,
                isLoading = false,
                sections = emptyList(),
                errorMessage = "You are offline. Reconnect to the internet and tap Retry to search ${targetPlatforms.joinToString(" & ") { it.displayName }}.",
            )
            emitSpeech("You are currently offline. Please connect to the internet to run live search.", AssistantLanguage.EN)
            return
        }

        _universalSearchState.value = UniversalSearchState(
            query = cleanedQuery,
            platforms = targetPlatforms,
            isLoading = true,
            sections = emptyList(),
            errorMessage = null,
        )

        viewModelScope.launch {
            val platformNames = targetPlatforms.joinToString(" and ") { it.displayName }
            val sections = searchEngine.searchAcrossPlatforms(
                query = cleanedQuery,
                platforms = targetPlatforms,
                language = _selectedLanguage.value,
            )

            val allFailed = sections.all { !it.errorMessage.isNullOrBlank() }
            _universalSearchState.value = UniversalSearchState(
                query = cleanedQuery,
                platforms = targetPlatforms,
                isLoading = false,
                sections = sections,
                errorMessage = if (allFailed) sections.firstOrNull()?.errorMessage else null,
            )

            val totalResults = sections.sumOf { it.items.size }
            val replyText = when {
                allFailed ->
                    "Search on $platformNames couldn't complete right now: ${sections.firstOrNull()?.errorMessage ?: "service error"}. You can tap Retry or open $platformNames directly."
                totalResults > 0 -> {
                    val primarySummary = sections.firstOrNull { it.summary.isNotBlank() }?.summary.orEmpty()
                    if (primarySummary.isNotBlank()) {
                        "Found $totalResults live results for \"$cleanedQuery\" on $platformNames. $primarySummary"
                    } else {
                        "Found $totalResults live results for \"$cleanedQuery\" on $platformNames. Tap any result card to open it directly."
                    }
                }
                else ->
                    "Live search completed for \"$cleanedQuery\" on $platformNames. Tap Open in ${targetPlatforms.first().displayName} to view live platform results directly."
            }

            val primaryAction = DeviceAction(
                type = "URL",
                payload = targetPlatforms.first().buildSearchUrl(cleanedQuery).take(490),
                label = "Open in ${targetPlatforms.first().displayName}",
            )
            appendInstantExchange(
                userText = originalUtterance,
                assistantText = replyText,
                action = primaryAction,
            )
            emitSpeech(replyText, detectMessageLanguage(replyText))
        }
    }

    fun retryUniversalSearch(isOnline: Boolean, context: Context?) {
        val current = _universalSearchState.value ?: return
        runUniversalSearch(
            query = current.query,
            platforms = current.platforms,
            originalUtterance = "Search for ${current.query} on ${current.platforms.joinToString(" and ") { it.displayName }}",
            isOnline = isOnline,
            context = context,
        )
    }

    private suspend fun ensureActiveSession(titleHint: String): String? {
        var sessionId = _activeSessionId.value
        if (sessionId.isNullOrBlank()) {
            val created = repository.createSession(
                userId = currentUserId,
                title = titleHint.take(48).ifBlank { "Command Session" },
                language = _selectedLanguage.value,
                greetingText = DHONI_GREETING,
            )
            sessionId = created.getOrNull()
            if (sessionId != null) _activeSessionId.value = sessionId
        }
        return sessionId
    }

    private suspend fun appendUserMessageOnly(userText: String) {
        val sessionId = ensureActiveSession(userText) ?: return
        val existing = (messagesState.value as? DataState.Success)?.data.orEmpty()
        repository.addMessage(
            userId = currentUserId,
            sessionId = sessionId,
            role = ChatMessage.ROLE_USER,
            content = userText,
            language = detectMessageLanguage(userText),
            action = null,
            updatedSessionTitle = null,
            newMessageCount = (existing.size + 1).toLong(),
        )
    }

    private suspend fun appendAssistantMessageOnly(assistantText: String, action: DeviceAction?) {
        val sessionId = ensureActiveSession("Social Message") ?: return
        val existing = (messagesState.value as? DataState.Success)?.data.orEmpty()
        repository.addMessage(
            userId = currentUserId,
            sessionId = sessionId,
            role = ChatMessage.ROLE_ASSISTANT,
            content = assistantText,
            language = detectMessageLanguage(assistantText),
            action = action,
            updatedSessionTitle = null,
            newMessageCount = (existing.size + 1).toLong(),
        )
    }

    private suspend fun appendInstantExchange(
        userText: String,
        assistantText: String,
        action: DeviceAction?,
    ) {
        val sessionId = ensureActiveSession(userText) ?: return
        val existing = (messagesState.value as? DataState.Success)?.data.orEmpty()
        repository.addMessage(
            userId = currentUserId,
            sessionId = sessionId,
            role = ChatMessage.ROLE_USER,
            content = userText,
            language = detectMessageLanguage(userText),
            action = null,
            updatedSessionTitle = null,
            newMessageCount = (existing.size + 1).toLong(),
        )
        repository.addMessage(
            userId = currentUserId,
            sessionId = sessionId,
            role = ChatMessage.ROLE_ASSISTANT,
            content = assistantText,
            language = detectMessageLanguage(assistantText),
            action = action,
            updatedSessionTitle = null,
            newMessageCount = (existing.size + 2).toLong(),
        )
    }

    private fun detectMessageLanguage(text: String): AssistantLanguage = when {
        containsTeluguScript(text) -> AssistantLanguage.TE
        containsHindiScript(text) -> AssistantLanguage.HI
        _selectedLanguage.value == AssistantLanguage.TE -> AssistantLanguage.TE
        _selectedLanguage.value == AssistantLanguage.HI -> AssistantLanguage.HI
        else -> AssistantLanguage.EN
    }

    fun sendUserPrompt(
        rawPrompt: String,
        isOnline: Boolean = true,
        context: Context? = null,
    ) {
        val attachment = _pendingAttachment.value
        val trimmed = rawPrompt.trim()

        // Text parity: if user is replying to an active message confirmation/disambiguation, handle it first
        if (attachment == null && trimmed.isNotEmpty() && _pendingMessageDraft.value != null) {
            if (tryHandlePendingDraftReply(trimmed, context)) {
                return
            }
        }

        // Text parity: route social messaging, universal/multi-platform search, and open social commands identically to voice
        if (attachment == null && trimmed.isNotEmpty()) {
            when (val parsed = VoiceCommandParser.parseSpokenUtterance(trimmed)) {
                is VoiceIntentResult.SendSocialMessage,
                is VoiceIntentResult.UniversalSearch,
                is VoiceIntentResult.OpenSocialPlatform -> {
                    handleVoiceIntent(parsed, isOnline = isOnline, context = context)
                    return
                }
                else -> Unit
            }
        }

        val effectivePrompt = when {
            trimmed.isNotEmpty() -> trimmed
            attachment is PendingAttachment.Photo && attachment.mode == PhotoAttachmentMode.EDIT ->
                "Enhance this photo naturally with balanced lighting, crisp clarity, and rich color."
            attachment is PendingAttachment.Photo ->
                "Describe and analyze this photo in detail."
            attachment is PendingAttachment.Document ->
                SummaryDepth.SHORT.promptInstruction
            else -> return
        }

        val now = clockMs()
        val dedupKey = "${effectivePrompt}|${attachment?.id.orEmpty()}"
        val isRapidDuplicate = dedupKey == lastSubmittedPrompt &&
            (now - lastSubmittedAtMs) < DUPLICATE_SUBMIT_WINDOW_MS
        if (isRapidDuplicate) return

        // Synchronous compare-and-set blocks rapid multi-tap race conditions immediately
        if (!requestInFlight.compareAndSet(false, true)) return

        lastSubmittedPrompt = dedupKey
        lastSubmittedAtMs = now
        if (attachment != null) {
            _pendingAttachment.value = null
        }

        dispatchPromptInternal(
            prompt = effectivePrompt,
            attachment = attachment,
            isRetryWithoutSavingUser = false,
            isOnline = isOnline,
            context = context,
        )
    }

    fun retryLastPrompt(isOnline: Boolean = true, context: Context? = null) {
        val prompt = failedPromptPendingRetry ?: return
        if (!requestInFlight.compareAndSet(false, true)) return
        val sameSession = failedSessionIdPendingRetry != null &&
            failedSessionIdPendingRetry == _activeSessionId.value
        dispatchPromptInternal(
            prompt = prompt,
            attachment = failedAttachmentPendingRetry,
            isRetryWithoutSavingUser = sameSession,
            isOnline = isOnline,
            context = context,
        )
    }

    private fun dispatchPromptInternal(
        prompt: String,
        attachment: PendingAttachment?,
        isRetryWithoutSavingUser: Boolean,
        isOnline: Boolean,
        context: Context?,
    ) {
        _errorBanner.value = null
        _canRetryLastPrompt.value = false
        _pendingAction.value = null
        _isThinking.value = true
        _processingStatus.value = when (attachment) {
            is PendingAttachment.Photo -> if (attachment.mode == PhotoAttachmentMode.EDIT) {
                "Editing your photo with DHONI Vision…"
            } else {
                "Analyzing uploaded photo…"
            }
            is PendingAttachment.Document -> "Reading ${attachment.fileName}…"
            null -> "Connecting to DHONI neural core…"
        }
        _streamingResponse.value = ""

        viewModelScope.launch {
            try {
                if (!isOnline) {
                    failedPromptPendingRetry = prompt
                    failedAttachmentPendingRetry = attachment
                    failedSessionIdPendingRetry = if (isRetryWithoutSavingUser) _activeSessionId.value else null
                    _canRetryLastPrompt.value = true
                    _errorBanner.value = "You're currently offline. Reconnect to the internet and tap Retry."
                    return@launch
                }

                // Ensure an active session exists
                var sessionId = _activeSessionId.value
                if (sessionId.isNullOrBlank()) {
                    val sessionTitle = when (attachment) {
                        is PendingAttachment.Photo -> "Photo: ${attachment.fileName}".take(48)
                        is PendingAttachment.Document -> "File: ${attachment.fileName}".take(48)
                        null -> prompt.take(48)
                    }
                    val created = repository.createSession(
                        userId = currentUserId,
                        title = sessionTitle,
                        language = _selectedLanguage.value,
                        greetingText = DHONI_GREETING,
                    )
                    sessionId = created.getOrElse { err ->
                        failedPromptPendingRetry = prompt
                        failedAttachmentPendingRetry = attachment
                        failedSessionIdPendingRetry = null
                        _canRetryLastPrompt.value = true
                        _errorBanner.value = err.localizedMessage ?: "Could not initialize session."
                        return@launch
                    }
                    _activeSessionId.value = sessionId
                }

                val currentMessages = (messagesState.value as? DataState.Success)?.data.orEmpty()

                val userAttachmentAction: DeviceAction? = when (attachment) {
                    is PendingAttachment.Photo -> DeviceAction(
                        type = ACTION_TYPE_ATTACHED_PHOTO,
                        payload = attachment.localPath.take(500),
                        label = attachment.fileName.take(120),
                    )
                    is PendingAttachment.Document -> DeviceAction(
                        type = ACTION_TYPE_ATTACHED_FILE,
                        payload = "${attachment.mimeType}|${AttachmentProcessor.formatFileSize(attachment.sizeBytes)}".take(500),
                        label = attachment.fileName.take(120),
                    )
                    null -> null
                }

                if (!isRetryWithoutSavingUser) {
                    val existingUserMessages = currentMessages.count { it.role == ChatMessage.ROLE_USER }
                    val autoTitle = if (existingUserMessages == 0) {
                        when (attachment) {
                            is PendingAttachment.Photo -> "Photo: ${attachment.fileName}".take(46)
                            is PendingAttachment.Document -> "File: ${attachment.fileName}".take(46)
                            null -> prompt.replace("\n", " ").take(46)
                        }
                    } else {
                        null
                    }
                    val detectedUserLang = detectMessageLanguage(prompt)

                    val userSaveResult = repository.addMessage(
                        userId = currentUserId,
                        sessionId = sessionId,
                        role = ChatMessage.ROLE_USER,
                        content = prompt,
                        language = detectedUserLang,
                        action = userAttachmentAction,
                        updatedSessionTitle = autoTitle,
                        newMessageCount = (currentMessages.size + 1).toLong(),
                    )
                    if (userSaveResult.isFailure) {
                        _errorBanner.value = userSaveResult.exceptionOrNull()?.localizedMessage
                            ?: "Failed to save message to history."
                    }
                }

                val updatedCount = if (isRetryWithoutSavingUser) {
                    (currentMessages.size + 1).toLong()
                } else {
                    (currentMessages.size + 2).toLong()
                }

                // Route 1: AI Photo Editing
                if (attachment is PendingAttachment.Photo && attachment.mode == PhotoAttachmentMode.EDIT) {
                    val editResult = aiEngine.editPhoto(
                        inputBitmap = attachment.bitmap,
                        editInstruction = prompt,
                        languageMode = _selectedLanguage.value,
                        onStatusUpdate = { status -> _processingStatus.value = status },
                    )

                    val savedPath = if (context != null) {
                        AttachmentProcessor.saveEditedBitmapLocally(context, editResult.editedBitmap)
                            .getOrElse { throw it }
                    } else {
                        ""
                    }

                    val imageAction = if (savedPath.isNotBlank()) {
                        DeviceAction(
                            type = ACTION_TYPE_EDITED_IMAGE,
                            payload = savedPath.take(500),
                            label = "Save Photo",
                        )
                    } else {
                        null
                    }

                    clearFailedRetryState()
                    val aiSaveResult = repository.addMessage(
                        userId = currentUserId,
                        sessionId = sessionId,
                        role = ChatMessage.ROLE_ASSISTANT,
                        content = editResult.summaryText,
                        language = editResult.detectedLanguage,
                        action = imageAction,
                        updatedSessionTitle = null,
                        newMessageCount = updatedCount,
                    )
                    if (aiSaveResult.isFailure) {
                        _errorBanner.value = aiSaveResult.exceptionOrNull()?.localizedMessage
                            ?: "Edited photo ready, but failed to save to history."
                    }
                    emitSpeech(editResult.summaryText, editResult.detectedLanguage)
                    return@launch
                }

                // Route 2: Document Summarization / Q&A, Photo Analysis, or Standard Text/Voice Command
                val effectiveDocument = when (attachment) {
                    is PendingAttachment.Document -> {
                        _activeDocumentContext.value = attachment
                        attachment
                    }
                    else -> _activeDocumentContext.value
                }
                val photoBitmapForAnalysis = (attachment as? PendingAttachment.Photo)?.bitmap

                val reply = aiEngine.streamReplyWithAttachment(
                    history = currentMessages,
                    userPrompt = prompt,
                    languageMode = _selectedLanguage.value,
                    photoBitmap = photoBitmapForAnalysis,
                    document = effectiveDocument,
                    onPartialText = { partial ->
                        _streamingResponse.value = partial
                    },
                    onStatusUpdate = { status ->
                        _processingStatus.value = status
                    },
                )

                clearFailedRetryState()

                val aiSaveResult = repository.addMessage(
                    userId = currentUserId,
                    sessionId = sessionId,
                    role = ChatMessage.ROLE_ASSISTANT,
                    content = reply.displayText,
                    language = reply.detectedLanguage,
                    action = reply.action,
                    updatedSessionTitle = null,
                    newMessageCount = updatedCount,
                )
                if (aiSaveResult.isFailure) {
                    _errorBanner.value = aiSaveResult.exceptionOrNull()?.localizedMessage
                        ?: "Reply generated, but failed to save to history."
                }

                if (reply.action != null) {
                    _pendingAction.value = reply.action
                }
                emitSpeech(reply.displayText, reply.detectedLanguage)
            } catch (e: CancellationException) {
                throw e
            } catch (e: DhoniAiException) {
                safeLogE("DHONI AI request failed (${e.kind.name})", e)
                failedPromptPendingRetry = prompt
                failedAttachmentPendingRetry = attachment
                failedSessionIdPendingRetry = _activeSessionId.value
                _canRetryLastPrompt.value = e.canRetry
                _errorBanner.value = e.userMessage
            } catch (e: Exception) {
                safeLogE("Failed to process DHONI AI prompt", e)
                failedPromptPendingRetry = prompt
                failedAttachmentPendingRetry = attachment
                failedSessionIdPendingRetry = _activeSessionId.value
                _canRetryLastPrompt.value = true
                _errorBanner.value = "DHONI couldn't complete that request right now. Please tap Retry."
            } finally {
                _isThinking.value = false
                _streamingResponse.value = ""
                _processingStatus.value = "Thinking, Sir…"
                requestInFlight.set(false)
            }
        }
    }

    private fun clearFailedRetryState() {
        failedPromptPendingRetry = null
        failedAttachmentPendingRetry = null
        failedSessionIdPendingRetry = null
        _canRetryLastPrompt.value = false
        _errorBanner.value = null
    }

    private fun safeLogW(message: String, error: Throwable? = null) {
        try {
            if (error != null) Log.w(TAG, message, error) else Log.w(TAG, message)
        } catch (_: RuntimeException) {
            // Unit test JVM environment
        }
    }

    private fun safeLogE(message: String, error: Throwable? = null) {
        try {
            if (error != null) Log.e(TAG, message, error) else Log.e(TAG, message)
        } catch (_: RuntimeException) {
            // Unit test JVM environment
        }
    }
}
