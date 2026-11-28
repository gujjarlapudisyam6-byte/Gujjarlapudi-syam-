package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.AssistantLanguage
import com.example.data.ChatMessage
import com.example.data.DeviceAction
import com.example.data.PendingAttachment
import com.example.ui.theme.containsHindiScript
import com.example.ui.theme.containsTeluguScript
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.TextPart
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlin.math.min
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

private const val TAG = "DhoniAiEngine"

const val PRIMARY_MODEL_NAME = "gemini-3.8-flash"
const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
const val IMAGE_EDIT_PRIMARY_MODEL = "gemini-nano-banana-2.1"
const val IMAGE_EDIT_FALLBACK_MODEL = "gemini-3.1-flash-lite-image"

private const val ATTEMPT_TIMEOUT_MS = 35_000L
private const val IMAGE_EDIT_TIMEOUT_MS = 60_000L
private const val PRIMARY_COOLDOWN_MS = 90_000L
private const val MAX_HISTORY_MESSAGES = 10

private const val BASE_BACKOFF_MS = 900L
private const val MAX_BACKOFF_MS = 6_000L
private const val MAX_JITTER_MS = 550L

private val DHONI_SYSTEM_INSTRUCTION = """
    You are DHONI, an advanced, calm, loyal, futuristic personal AI assistant inspired by high-tech holographic tactical HUD systems.
    CRITICAL IDENTITY RULES:
    - Your name is strictly DHONI (DHONI AI). Never refer to yourself by any other AI assistant name.
    - Address the user warmly and respectfully as "Sir" in English, "సార్" in Telugu, or "सर" in Hindi.
    - Keep responses crisp, friendly, intelligent, helpful, and natural for spoken male voice playback (concise 1-4 sentences unless the user asks for deep detail, education/homework explanations, document summaries, key points, code, or a list).
    - Help thoughtfully with general knowledge, education & homework step-by-step explanations, uploaded document summaries, uploaded photo explanations, image editing advice, latest news briefings, and helpful follow-up suggestions.
    - When asked for the latest news, provide a concise helpful briefing AND append [[ACTION:SEARCH|latest news headlines today|Read Live News]] so the user can open live breaking headlines with one tap.
    - When summarizing uploaded documents or answering questions about files, be thorough, accurate, and strictly grounded in the uploaded document's content.

    TRILINGUAL ENGLISH, TELUGU & HINDI RULES:
    - You are natively fluent in English, Telugu (తెలుగు), and Hindi (हिन्दी).
    - If the language directive is TELUGU, reply fluently in natural Telugu script (తెలుగు).
    - If the language directive is HINDI, reply fluently in natural Hindi Devanagari script (हिन्दी).
    - If the language directive is ENGLISH, reply in clear, crisp English.
    - If the language directive is AUTO, match the user's language naturally (Telugu script for Telugu/Tenglish, Hindi script for Hindi/Hinglish, otherwise English).

    ANDROID DEVICE ACTION COMMANDS:
    If the user explicitly asks to open an Android app or perform a phone action (in English or Telugu), give a brief natural confirmation AND append EXACTLY ONE action tag at the very end of your response using this exact format:
    [[ACTION:TYPE|PAYLOAD|LABEL]]

    Supported action types and payload formats:
    - YOUTUBE: payload is search query or "home" (e.g. [[ACTION:YOUTUBE|MS Dhoni highlights|Play on YouTube]])
    - SEARCH: payload is web search query (e.g. [[ACTION:SEARCH|Hyderabad weather today|Search Google]])
    - MAPS: payload is destination or place name (e.g. [[ACTION:MAPS|Charminar Hyderabad|Open in Maps]])
    - ALARM: payload is "HH:MM:Label" in 24-hour format (e.g. [[ACTION:ALARM|06:30:Morning Workout|Set 6:30 AM Alarm]])
    - TIMER: payload is "SECONDS:Label" (e.g. [[ACTION:TIMER|300:Focus Timer|Start 5 Min Timer]])
    - DIAL: payload is phone number digits (e.g. [[ACTION:DIAL|9876543210|Open Dialer]])
    - EMAIL: payload is "recipient@example.com|Subject" (e.g. [[ACTION:EMAIL|team@example.com|Status Update|Compose Email]])
    - CAMERA: payload is "photo" (e.g. [[ACTION:CAMERA|photo|Launch Camera]])
    - CALENDAR: payload is "open" (e.g. [[ACTION:CALENDAR|open|Open Calendar]])
    - SETTINGS: payload is "main" or "wifi" or "bluetooth" (e.g. [[ACTION:SETTINGS|main|Open Settings]])
    - URL: payload is full https:// URL (e.g. [[ACTION:URL|https://news.google.com|Open Link]])

    Only append an [[ACTION:...]] tag when the user actually requests an app or device action. Never explain the tag syntax to the user.
""".trimIndent()

data class DhoniReplyResult(
    val displayText: String,
    val detectedLanguage: AssistantLanguage,
    val action: DeviceAction?,
    val modelUsed: String = PRIMARY_MODEL_NAME,
    val usedFallback: Boolean = false,
)

data class DhoniPhotoEditResult(
    val editedBitmap: Bitmap,
    val summaryText: String,
    val detectedLanguage: AssistantLanguage,
    val modelUsed: String,
    val usedFallback: Boolean = false,
)

data class EditedImageTransportResult(
    val bitmap: Bitmap?,
    val captionText: String?,
)

enum class AiFailureKind(val isRetryable: Boolean, val shouldTryFallback: Boolean, val triggersCooldown: Boolean) {
    HIGH_DEMAND_503(isRetryable = true, shouldTryFallback = true, triggersCooldown = true),
    RATE_LIMITED_429(isRetryable = true, shouldTryFallback = true, triggersCooldown = true),
    SERVER_ERROR_5XX(isRetryable = true, shouldTryFallback = true, triggersCooldown = false),
    TIMEOUT(isRetryable = true, shouldTryFallback = true, triggersCooldown = false),
    NETWORK(isRetryable = true, shouldTryFallback = false, triggersCooldown = false),
    AUTH_OR_APP_CHECK(isRetryable = false, shouldTryFallback = false, triggersCooldown = false),
    CLIENT_OR_SAFETY(isRetryable = false, shouldTryFallback = false, triggersCooldown = false),
    EMPTY_RESPONSE(isRetryable = true, shouldTryFallback = true, triggersCooldown = false),
    UNKNOWN(isRetryable = true, shouldTryFallback = true, triggersCooldown = false),
}

class DhoniAiException(
    val kind: AiFailureKind,
    val userMessage: String,
    val canRetry: Boolean,
    cause: Throwable? = null,
) : Exception(userMessage, cause)

data class SanitizedTurn(
    val role: String,
    val text: String,
)

interface AiStreamTransport {
    fun streamChat(
        modelName: String,
        history: List<SanitizedTurn>,
        prompt: String,
    ): Flow<String>

    fun streamMultimodalChat(
        modelName: String,
        history: List<SanitizedTurn>,
        prompt: String,
        photoBitmap: Bitmap? = null,
        inlineBytes: ByteArray? = null,
        inlineMimeType: String? = null,
    ): Flow<String> = streamChat(modelName, history, prompt)

    suspend fun editImage(
        modelName: String,
        inputBitmap: Bitmap,
        instruction: String,
    ): EditedImageTransportResult {
        throw UnsupportedOperationException("Image editing is not configured on this transport.")
    }
}

class FirebaseAiStreamTransport : AiStreamTransport {
    private val systemInstructionContent: Content by lazy {
        content { text(DHONI_SYSTEM_INSTRUCTION) }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL_NAME,
            systemInstruction = systemInstructionContent,
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL_NAME,
            systemInstruction = systemInstructionContent,
        )
    }

    private val imageEditConfig by lazy {
        generationConfig {
            responseModalities = listOf(ResponseModality.TEXT, ResponseModality.IMAGE)
        }
    }

    private val primaryImageEditModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = IMAGE_EDIT_PRIMARY_MODEL,
            generationConfig = imageEditConfig,
        )
    }

    private val fallbackImageEditModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = IMAGE_EDIT_FALLBACK_MODEL,
            generationConfig = imageEditConfig,
        )
    }

    override fun streamChat(
        modelName: String,
        history: List<SanitizedTurn>,
        prompt: String,
    ): Flow<String> {
        val model = if (modelName == FALLBACK_MODEL_NAME) fallbackModel else primaryModel
        val sdkHistory = history.map { turn ->
            content(turn.role) { text(turn.text) }
        }
        val chat = model.startChat(history = sdkHistory)
        return chat.sendMessageStream(prompt).map { chunk -> chunk.text.orEmpty() }
    }

    override fun streamMultimodalChat(
        modelName: String,
        history: List<SanitizedTurn>,
        prompt: String,
        photoBitmap: Bitmap?,
        inlineBytes: ByteArray?,
        inlineMimeType: String?,
    ): Flow<String> {
        val model = if (modelName == FALLBACK_MODEL_NAME) fallbackModel else primaryModel
        val sdkHistory = history.map { turn ->
            content(turn.role) { text(turn.text) }
        }
        val chat = model.startChat(history = sdkHistory)
        val userMessage = content("user") {
            if (photoBitmap != null) {
                image(photoBitmap)
            }
            if (inlineBytes != null && !inlineMimeType.isNullOrBlank()) {
                inlineData(inlineBytes, inlineMimeType)
            }
            text(prompt)
        }
        return chat.sendMessageStream(userMessage).map { chunk -> chunk.text.orEmpty() }
    }

    override suspend fun editImage(
        modelName: String,
        inputBitmap: Bitmap,
        instruction: String,
    ): EditedImageTransportResult {
        val model = if (modelName == IMAGE_EDIT_FALLBACK_MODEL) {
            fallbackImageEditModel
        } else {
            primaryImageEditModel
        }
        val response = model.generateContent(
            content("user") {
                image(inputBitmap)
                text(instruction)
            }
        )
        val parts = response.candidates.firstOrNull()?.content?.parts.orEmpty()
        val imageBitmap = parts.filterIsInstance<ImagePart>().firstOrNull()?.image
        val caption = parts.filterIsInstance<TextPart>()
            .mapNotNull { it.text.trim().takeIf { t -> t.isNotEmpty() } }
            .joinToString("\n")
            .takeIf { it.isNotBlank() }
        return EditedImageTransportResult(bitmap = imageBitmap, captionText = caption)
    }
}

class DhoniAiEngine(
    private val transport: AiStreamTransport = FirebaseAiStreamTransport(),
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val delayFn: suspend (Long) -> Unit = { ms -> delay(ms) },
    private val random: Random = Random.Default,
    private val attemptTimeoutMs: Long = ATTEMPT_TIMEOUT_MS,
    private val imageEditTimeoutMs: Long = IMAGE_EDIT_TIMEOUT_MS,
    private val primaryCooldownMs: Long = PRIMARY_COOLDOWN_MS,
) {
    private val requestMutex = Mutex()

    @Volatile
    private var primaryCooldownUntilMs: Long = 0L

    fun resetCooldown() {
        primaryCooldownUntilMs = 0L
    }

    fun isPrimaryInCooldown(): Boolean = clockMs() < primaryCooldownUntilMs

    suspend fun streamReply(
        history: List<ChatMessage>,
        userPrompt: String,
        languageMode: AssistantLanguage,
        onPartialText: (String) -> Unit,
        onStatusUpdate: (String) -> Unit = {},
    ): DhoniReplyResult = streamReplyWithAttachment(
        history = history,
        userPrompt = userPrompt,
        languageMode = languageMode,
        photoBitmap = null,
        document = null,
        onPartialText = onPartialText,
        onStatusUpdate = onStatusUpdate,
    )

    suspend fun streamReplyWithAttachment(
        history: List<ChatMessage>,
        userPrompt: String,
        languageMode: AssistantLanguage,
        photoBitmap: Bitmap? = null,
        document: PendingAttachment.Document? = null,
        onPartialText: (String) -> Unit,
        onStatusUpdate: (String) -> Unit = {},
    ): DhoniReplyResult = requestMutex.withLock {
        val sanitizedHistory = sanitizeConversationHistory(history)
        val languageDirective = languageDirectiveFor(languageMode)

        val composedPrompt = buildString {
            append(languageDirective)
            if (document != null) {
                append("\n[Uploaded Document: ")
                append(document.fileName)
                append(" (")
                append(document.mimeType)
                append(")]")
                if (!document.extractedText.isNullOrBlank()) {
                    append("\n--- BEGIN DOCUMENT CONTENT ---\n")
                    append(document.extractedText)
                    append("\n--- END DOCUMENT CONTENT ---")
                }
            }
            if (photoBitmap != null) {
                append("\n[The user attached an image. Analyze it carefully to answer their request.]")
            }
            append("\n")
            append(userPrompt)
        }

        val hasBinaryMultimodal = photoBitmap != null || document?.inlinePdfBytes != null
        val now = clockMs()
        val primaryCooledDown = now < primaryCooldownUntilMs
        val modelPlan: List<Pair<String, Int>> = if (primaryCooledDown) {
            listOf(
                FALLBACK_MODEL_NAME to 2,
                PRIMARY_MODEL_NAME to 1,
            )
        } else {
            listOf(
                PRIMARY_MODEL_NAME to 2,
                FALLBACK_MODEL_NAME to 3,
            )
        }

        var lastError: Throwable? = null
        var lastKind: AiFailureKind = AiFailureKind.UNKNOWN

        modelLoop@ for ((planIndex, modelStep) in modelPlan.withIndex()) {
            val (modelName, maxAttempts) = modelStep
            val isFallbackStep = modelName == FALLBACK_MODEL_NAME

            if (planIndex > 0) {
                onStatusUpdate(
                    if (isFallbackStep) {
                        "High demand on primary core — switching to backup core…"
                    } else {
                        "Checking primary neural core…"
                    }
                )
            } else if (document != null) {
                onStatusUpdate("Analyzing ${document.fileName}…")
            } else if (photoBitmap != null) {
                onStatusUpdate("Analyzing uploaded photo…")
            } else if (isFallbackStep) {
                onStatusUpdate("Routing via fast backup core…")
            } else {
                onStatusUpdate("Connecting to DHONI neural core…")
            }

            for (attempt in 0 until maxAttempts) {
                if (attempt > 0) {
                    val waitMs = computeBackoffWithJitterMs(attempt - 1)
                    safeLogW("Retrying $modelName (attempt ${attempt + 1}/$maxAttempts) after ${waitMs}ms")
                    onStatusUpdate(
                        when (lastKind) {
                            AiFailureKind.HIGH_DEMAND_503 -> "Servers busy — retrying automatically…"
                            AiFailureKind.RATE_LIMITED_429 -> "Cooling down request rate — retrying…"
                            AiFailureKind.TIMEOUT -> "Connection slow — retrying automatically…"
                            else -> "Reconnecting to DHONI neural core…"
                        }
                    )
                    delayFn(waitMs)
                }

                val accumulated = StringBuilder()
                var emittedPartial = false

                try {
                    withTimeout(attemptTimeoutMs) {
                        val flow = if (hasBinaryMultimodal) {
                            transport.streamMultimodalChat(
                                modelName = modelName,
                                history = sanitizedHistory,
                                prompt = composedPrompt,
                                photoBitmap = photoBitmap,
                                inlineBytes = document?.inlinePdfBytes,
                                inlineMimeType = document?.inlinePdfBytes?.let { document.mimeType },
                            )
                        } else {
                            transport.streamChat(
                                modelName = modelName,
                                history = sanitizedHistory,
                                prompt = composedPrompt,
                            )
                        }
                        flow.collect { chunkText ->
                            if (chunkText.isNotEmpty()) {
                                accumulated.append(chunkText)
                                val visible = stripActionTagForStreaming(accumulated.toString())
                                if (visible.isNotBlank()) {
                                    emittedPartial = true
                                    onPartialText(visible)
                                }
                            }
                        }
                    }

                    val fullRaw = accumulated.toString().trim()
                    if (fullRaw.isEmpty()) {
                        throw EmptyAiResponseException("Model $modelName returned an empty response.")
                    }

                    if (modelName == PRIMARY_MODEL_NAME) {
                        primaryCooldownUntilMs = 0L
                    }

                    return buildReplyResult(
                        fullRaw = fullRaw,
                        languageMode = languageMode,
                        modelUsed = modelName,
                        usedFallback = isFallbackStep,
                    )
                } catch (e: TimeoutCancellationException) {
                    if (emittedPartial) onPartialText("")
                    lastError = e
                    lastKind = AiFailureKind.TIMEOUT
                    safeLogW("Model $modelName timed out on attempt ${attempt + 1}/$maxAttempts", e)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (emittedPartial) onPartialText("")
                    lastError = e
                    lastKind = classifyFailure(e)
                    safeLogW("Model $modelName failed (${lastKind.name}) on attempt ${attempt + 1}/$maxAttempts", e)

                    if (modelName == PRIMARY_MODEL_NAME && lastKind.triggersCooldown) {
                        primaryCooldownUntilMs = clockMs() + primaryCooldownMs
                    }

                    if (!lastKind.isRetryable) {
                        break@modelLoop
                    }
                    if (!lastKind.shouldTryFallback && attempt >= 1) {
                        break@modelLoop
                    }
                }
            }

            if (!lastKind.shouldTryFallback) {
                break@modelLoop
            }
        }

        safeLogE("All AI model attempts exhausted (${lastKind.name})", lastError)
        throw DhoniAiException(
            kind = lastKind,
            userMessage = toFriendlyErrorMessage(lastKind),
            canRetry = lastKind != AiFailureKind.AUTH_OR_APP_CHECK,
            cause = lastError,
        )
    }

    suspend fun editPhoto(
        inputBitmap: Bitmap,
        editInstruction: String,
        languageMode: AssistantLanguage,
        onStatusUpdate: (String) -> Unit = {},
    ): DhoniPhotoEditResult = requestMutex.withLock {
        val cleanedInstruction = editInstruction.trim().ifBlank {
            "Enhance this photo naturally: improve lighting, sharpness, color balance, and clarity while preserving the main subject faithfully."
        }
        val composedEditPrompt = buildString {
            append(
                "Edit the provided photo according to the user's request. " +
                    "Preserve the main subject's identity and natural realism unless creative stylization is explicitly requested. " +
                    "Return the edited image along with a brief 1-sentence confirmation as DHONI addressing the user as Sir (or సార్ in Telugu). "
            )
            append(languageDirectiveFor(languageMode))
            append("\nUser editing instruction: ")
            append(cleanedInstruction)
        }

        val modelPlan = listOf(
            IMAGE_EDIT_PRIMARY_MODEL to 2,
            IMAGE_EDIT_FALLBACK_MODEL to 2,
        )

        var lastError: Throwable? = null
        var lastKind: AiFailureKind = AiFailureKind.UNKNOWN

        modelLoop@ for ((planIndex, modelStep) in modelPlan.withIndex()) {
            val (modelName, maxAttempts) = modelStep
            val isFallback = modelName == IMAGE_EDIT_FALLBACK_MODEL

            onStatusUpdate(
                if (planIndex == 0) {
                    "Editing your photo with DHONI Vision (may take 20–45s)…"
                } else {
                    "Switching to backup image studio model…"
                }
            )

            for (attempt in 0 until maxAttempts) {
                if (attempt > 0) {
                    val waitMs = computeBackoffWithJitterMs(attempt - 1)
                    onStatusUpdate("Image server busy — retrying automatically…")
                    delayFn(waitMs)
                }

                try {
                    val response = withTimeout(imageEditTimeoutMs) {
                        transport.editImage(
                            modelName = modelName,
                            inputBitmap = inputBitmap,
                            instruction = composedEditPrompt,
                        )
                    }

                    val outputBitmap = response.bitmap
                        ?: throw EmptyAiResponseException("Image model did not return an edited photo.")

                    val defaultSummary = when (languageMode) {
                        AssistantLanguage.TE -> "మీ ఫోటో ఎడిట్ పూర్తయింది సార్. క్రింద ఉన్న ఫలితాన్ని సేవ్ చేసుకోవచ్చు."
                        AssistantLanguage.HI -> "आपकी फोटो एडिट हो गई है सर। आप नीचे से इसे सेव कर सकते हैं।"
                        else -> "Your edited photo is ready, Sir. You can preview or save it below."
                    }
                    val summary = response.captionText?.take(500) ?: defaultSummary
                    val detectedLang = when {
                        containsTeluguScript(summary) -> AssistantLanguage.TE
                        containsHindiScript(summary) -> AssistantLanguage.HI
                        languageMode == AssistantLanguage.TE -> AssistantLanguage.TE
                        languageMode == AssistantLanguage.HI -> AssistantLanguage.HI
                        else -> AssistantLanguage.EN
                    }

                    return DhoniPhotoEditResult(
                        editedBitmap = outputBitmap,
                        summaryText = summary,
                        detectedLanguage = detectedLang,
                        modelUsed = modelName,
                        usedFallback = isFallback,
                    )
                } catch (e: TimeoutCancellationException) {
                    lastError = e
                    lastKind = AiFailureKind.TIMEOUT
                    safeLogW("Image editing timed out on $modelName (attempt ${attempt + 1}/$maxAttempts)", e)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastError = e
                    lastKind = classifyFailure(e)
                    safeLogW("Image editing failed on $modelName (${lastKind.name})", e)
                    if (!lastKind.isRetryable) {
                        break@modelLoop
                    }
                    if (!lastKind.shouldTryFallback && attempt >= 1) {
                        break@modelLoop
                    }
                }
            }

            if (!lastKind.shouldTryFallback) {
                break@modelLoop
            }
        }

        safeLogE("All AI photo editing attempts exhausted (${lastKind.name})", lastError)
        val friendly = when (lastKind) {
            AiFailureKind.RATE_LIMITED_429 ->
                "AI photo editing quota is currently reached. Note that Gemini image generation requires the Firebase Blaze plan or available quota."
            AiFailureKind.EMPTY_RESPONSE ->
                "The image model couldn't generate an edited image for that prompt. Try rephrasing your editing instructions."
            else -> toFriendlyErrorMessage(lastKind)
        }
        throw DhoniAiException(
            kind = lastKind,
            userMessage = friendly,
            canRetry = lastKind != AiFailureKind.AUTH_OR_APP_CHECK,
            cause = lastError,
        )
    }

    internal fun computeBackoffWithJitterMs(retryIndex: Int): Long {
        val exponential = BASE_BACKOFF_MS * (1L shl retryIndex.coerceIn(0, 4))
        val capped = min(exponential, MAX_BACKOFF_MS)
        val jitter = random.nextLong(from = 120L, until = MAX_JITTER_MS + 1L)
        return capped + jitter
    }

    private fun languageDirectiveFor(languageMode: AssistantLanguage): String = when (languageMode) {
        AssistantLanguage.TE -> "[Language Mode: TELUGU - Respond strictly in natural Telugu script (తెలుగు)]"
        AssistantLanguage.HI -> "[Language Mode: HINDI - Respond strictly in natural Hindi Devanagari script (हिन्दी)]"
        AssistantLanguage.EN -> "[Language Mode: ENGLISH - Respond in crisp English]"
        AssistantLanguage.AUTO -> "[Language Mode: AUTO - Match the user's language: Telugu script for Telugu/Tenglish, Hindi script for Hindi/Hinglish, otherwise English]"
    }

    private fun buildReplyResult(
        fullRaw: String,
        languageMode: AssistantLanguage,
        modelUsed: String,
        usedFallback: Boolean,
    ): DhoniReplyResult {
        val (cleanText, parsedAction) = extractActionTag(fullRaw)
        val finalDisplay = cleanText.ifBlank {
            parsedAction?.let { "Executing ${it.label}, Sir." }
                ?: "Standing by, Sir."
        }
        val detectedLang = when {
            containsTeluguScript(finalDisplay) -> AssistantLanguage.TE
            containsHindiScript(finalDisplay) -> AssistantLanguage.HI
            languageMode == AssistantLanguage.TE -> AssistantLanguage.TE
            languageMode == AssistantLanguage.HI -> AssistantLanguage.HI
            else -> AssistantLanguage.EN
        }

        return DhoniReplyResult(
            displayText = finalDisplay,
            detectedLanguage = detectedLang,
            action = parsedAction,
            modelUsed = modelUsed,
            usedFallback = usedFallback,
        )
    }

    private fun stripActionTagForStreaming(raw: String): String {
        val tagStart = raw.indexOf("[[ACTION:")
        return if (tagStart >= 0) {
            raw.substring(0, tagStart).trimEnd()
        } else {
            raw.replace(Regex("\\[\\[?[A-Z]*$"), "").trimEnd()
        }
    }

    private fun extractActionTag(raw: String): Pair<String, DeviceAction?> {
        val regex = Regex("\\[\\[ACTION:([A-Z_]+)\\|([^\\]]*?)\\|([^\\]]+?)\\]\\]")
        val match = regex.find(raw)
        if (match != null) {
            val type = match.groupValues[1].trim().uppercase()
            val payload = match.groupValues[2].trim()
            val label = match.groupValues[3].trim()
            val cleaned = raw.replace(match.value, "").trim()
            return cleaned to DeviceAction(type = type, payload = payload, label = label)
        }
        val shortRegex = Regex("\\[\\[ACTION:([A-Z_]+)\\|([^\\]]*?)\\]\\]")
        val shortMatch = shortRegex.find(raw)
        if (shortMatch != null) {
            val type = shortMatch.groupValues[1].trim().uppercase()
            val payload = shortMatch.groupValues[2].trim()
            val cleaned = raw.replace(shortMatch.value, "").trim()
            val fallbackLabel = "Run $type"
            return cleaned to DeviceAction(type = type, payload = payload, label = fallbackLabel)
        }
        return raw.trim() to null
    }

    private fun safeLogW(message: String, error: Throwable? = null) {
        try {
            if (error != null) Log.w(TAG, message, error) else Log.w(TAG, message)
        } catch (_: RuntimeException) {
            // Unit test JVM environment where android.util.Log may be unmocked
        }
    }

    private fun safeLogE(message: String, error: Throwable? = null) {
        try {
            if (error != null) Log.e(TAG, message, error) else Log.e(TAG, message)
        } catch (_: RuntimeException) {
            // Unit test JVM environment where android.util.Log may be unmocked
        }
    }

    companion object {
        fun sanitizeConversationHistory(history: List<ChatMessage>): List<SanitizedTurn> {
            val merged = mutableListOf<SanitizedTurn>()
            for (msg in history) {
                val text = msg.content.trim()
                if (text.isEmpty()) continue
                val role = if (msg.role == ChatMessage.ROLE_USER) "user" else "model"

                if (merged.isEmpty() && role != "user") continue

                val last = merged.lastOrNull()
                if (last != null && last.role == role) {
                    merged[merged.lastIndex] = last.copy(text = "${last.text}\n$text")
                } else {
                    merged.add(SanitizedTurn(role = role, text = text))
                }
            }

            while (merged.isNotEmpty() && merged.last().role == "user") {
                merged.removeAt(merged.lastIndex)
            }

            val trimmed = if (merged.size > MAX_HISTORY_MESSAGES) {
                merged.takeLast(MAX_HISTORY_MESSAGES).toMutableList()
            } else {
                merged
            }
            while (trimmed.isNotEmpty() && trimmed.first().role != "user") {
                trimmed.removeAt(0)
            }
            return trimmed
        }

        fun classifyFailure(error: Throwable): AiFailureKind {
            if (error is EmptyAiResponseException) return AiFailureKind.EMPTY_RESPONSE
            if (error is TimeoutCancellationException) return AiFailureKind.TIMEOUT

            val chain = generateSequence(error) { it.cause }.toList()
            val combinedText = chain.joinToString(" | ") { t ->
                "${t::class.java.simpleName}: ${t.message.orEmpty()}"
            }.lowercase()

            if (chain.any { it is UnknownHostException || it is ConnectException || it is SocketTimeoutException }) {
                return AiFailureKind.NETWORK
            }

            return when {
                combinedText.contains("high demand") ||
                    combinedText.contains("503") ||
                    combinedText.contains("service unavailable") ||
                    combinedText.contains("serviceunavailable") ||
                    combinedText.contains("overloaded") ||
                    combinedText.contains("unavailable") && combinedText.contains("try again") ->
                    AiFailureKind.HIGH_DEMAND_503

                combinedText.contains("429") ||
                    combinedText.contains("quota") ||
                    combinedText.contains("rate limit") ||
                    combinedText.contains("too many requests") ||
                    combinedText.contains("resource_exhausted") ||
                    combinedText.contains("resource exhausted") ->
                    AiFailureKind.RATE_LIMITED_429

                combinedText.contains("403") ||
                    combinedText.contains("401") ||
                    combinedText.contains("app check") ||
                    combinedText.contains("appcheck") ||
                    combinedText.contains("attestation") ||
                    combinedText.contains("unauthenticated") ||
                    combinedText.contains("permission_denied") ||
                    combinedText.contains("api key not valid") ->
                    AiFailureKind.AUTH_OR_APP_CHECK

                combinedText.contains("timed out") ||
                    combinedText.contains("timeout") ||
                    combinedText.contains("deadline_exceeded") ||
                    combinedText.contains("deadline exceeded") ->
                    AiFailureKind.TIMEOUT

                combinedText.contains("unable to resolve host") ||
                    combinedText.contains("failed to connect") ||
                    combinedText.contains("network is unreachable") ||
                    combinedText.contains("no address associated") ||
                    combinedText.contains("connection reset") ||
                    chain.any { it is IOException } ->
                    AiFailureKind.NETWORK

                combinedText.contains("500") ||
                    combinedText.contains("502") ||
                    combinedText.contains("504") ||
                    combinedText.contains("internal error") ||
                    combinedText.contains("bad gateway") ||
                    combinedText.contains("serverexception") ->
                    AiFailureKind.SERVER_ERROR_5XX

                combinedText.contains("400") ||
                    combinedText.contains("invalid_argument") ||
                    combinedText.contains("invalid argument") ||
                    combinedText.contains("safety") ||
                    combinedText.contains("blocked") ||
                    combinedText.contains("recitation") ->
                    AiFailureKind.CLIENT_OR_SAFETY

                else -> AiFailureKind.UNKNOWN
            }
        }

        fun toFriendlyErrorMessage(kind: AiFailureKind): String = when (kind) {
            AiFailureKind.HIGH_DEMAND_503 ->
                "DHONI's AI servers are temporarily busy across both primary and backup models. Please tap Retry in a few seconds."
            AiFailureKind.RATE_LIMITED_429 ->
                "Too many requests right now. Please wait a few seconds and tap Retry."
            AiFailureKind.SERVER_ERROR_5XX ->
                "The AI service had a temporary server hiccup. Please tap Retry."
            AiFailureKind.TIMEOUT ->
                "The AI response took too long to arrive. Please check your connection and tap Retry."
            AiFailureKind.NETWORK ->
                "Could not reach DHONI AI servers. Please check your internet connection and tap Retry."
            AiFailureKind.AUTH_OR_APP_CHECK ->
                "AI service verification failed (App Check). Please check your connection or reopen the app."
            AiFailureKind.CLIENT_OR_SAFETY ->
                "DHONI couldn't process that request as phrased. Please try rewording your command."
            AiFailureKind.EMPTY_RESPONSE ->
                "DHONI received an empty reply from the server. Please tap Retry."
            AiFailureKind.UNKNOWN ->
                "DHONI couldn't complete that request right now. Please tap Retry."
        }
    }
}

private class EmptyAiResponseException(message: String) : Exception(message)
