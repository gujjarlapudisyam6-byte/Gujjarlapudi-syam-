package com.example.device

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.example.data.AssistantLanguage
import com.example.data.VoiceAssistantMode
import com.example.ui.theme.containsHindiScript
import com.example.ui.theme.containsTeluguScript
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "VoiceController"
private const val MAX_CONSECUTIVE_HARD_ERRORS = 4

class VoiceController(context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSpeech: Triple<String, AssistantLanguage, (() -> Unit)?>? = null
    private val utteranceCallbacks = ConcurrentHashMap<String, () -> Unit>()

    private var activeLanguage: AssistantLanguage = AssistantLanguage.AUTO
    private var onCommandCallback: ((String) -> Unit)? = null
    private var onErrorCallback: ((String) -> Unit)? = null
    private var isPausedForLifecycle = false
    private var isAiProcessing = false
    private var consecutiveHardErrors = 0
    private var pendingRestartRunnable: Runnable? = null

    private val _voiceMode = MutableStateFlow(VoiceAssistantMode.OFF)
    val voiceMode: StateFlow<VoiceAssistantMode> = _voiceMode.asStateFlow()

    private val _wakeWordEnabled = MutableStateFlow(false)
    val wakeWordEnabled: StateFlow<Boolean> = _wakeWordEnabled.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isWakeWordStandby = MutableStateFlow(false)
    val isWakeWordStandby: StateFlow<Boolean> = _isWakeWordStandby.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    init {
        initTts()
    }

    private fun initTts() {
        try {
            textToSpeech = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true
                    textToSpeech?.setSpeechRate(1.0f)
                    textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _isSpeaking.value = true
                        }

                        override fun onDone(utteranceId: String?) {
                            _isSpeaking.value = false
                            _amplitude.value = 0f
                            val callback = utteranceId?.let { utteranceCallbacks.remove(it) }
                            mainHandler.post {
                                if (callback != null) {
                                    callback()
                                } else {
                                    resumeListeningIfAppropriate(delayMs = 350L)
                                }
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _isSpeaking.value = false
                            _amplitude.value = 0f
                            utteranceId?.let { utteranceCallbacks.remove(it) }
                            mainHandler.post { resumeListeningIfAppropriate(delayMs = 500L) }
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            _isSpeaking.value = false
                            _amplitude.value = 0f
                            utteranceId?.let { utteranceCallbacks.remove(it) }
                            mainHandler.post { resumeListeningIfAppropriate(delayMs = 500L) }
                        }
                    })
                    pendingSpeech?.let { (text, lang, onDone) ->
                        pendingSpeech = null
                        speak(text, lang, onDone)
                    }
                } else {
                    Log.w(TAG, "TextToSpeech initialization failed with status: $status")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize TextToSpeech", e)
        }
    }

    fun isSpeechRecognitionAvailable(): Boolean =
        SpeechRecognizer.isRecognitionAvailable(appContext)

    fun updateLanguage(language: AssistantLanguage) {
        activeLanguage = language
    }

    fun setAiProcessing(processing: Boolean) {
        isAiProcessing = processing
        if (processing) {
            cancelScheduledRestart()
            stopRecognizerInternal(clearPartial = false)
        }
    }

    fun bindCallbacks(
        onCommandCaptured: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        onCommandCallback = onCommandCaptured
        onErrorCallback = onError
    }

    /**
     * Enables or disables hands-free "Dhoni" wake-word listening (foreground / OS-permitted).
     */
    fun setWakeWordEnabled(enabled: Boolean, language: AssistantLanguage) {
        activeLanguage = language
        _wakeWordEnabled.value = enabled
        consecutiveHardErrors = 0
        mainHandler.post {
            if (enabled) {
                if (!isSpeechRecognitionAvailable()) {
                    _wakeWordEnabled.value = false
                    _voiceMode.value = VoiceAssistantMode.OFF
                    onErrorCallback?.invoke("Speech recognition is unavailable on this device.")
                    return@post
                }
                if (_voiceMode.value == VoiceAssistantMode.OFF) {
                    _voiceMode.value = VoiceAssistantMode.WAKE_WORD_STANDBY
                }
                if (!_isSpeaking.value && !isAiProcessing && !isPausedForLifecycle) {
                    startRecognizerLoop()
                }
            } else {
                cancelScheduledRestart()
                if (_voiceMode.value == VoiceAssistantMode.WAKE_WORD_STANDBY) {
                    _voiceMode.value = VoiceAssistantMode.OFF
                    stopRecognizerInternal(clearPartial = true)
                }
            }
        }
    }

    /**
     * Manual tap on Mic / Arc Reactor: interrupts DHONI if speaking and starts active conversation listening.
     */
    fun startActiveListening(
        language: AssistantLanguage,
        onFinalResult: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        activeLanguage = language
        onCommandCallback = onFinalResult
        onErrorCallback = onError
        consecutiveHardErrors = 0

        mainHandler.post {
            // Instant barge-in: interrupt DHONI mid-sentence and listen immediately
            stopSpeakingInternal()
            cancelScheduledRestart()

            if (!isSpeechRecognitionAvailable()) {
                onError("Voice recognition service is unavailable on this device. Please type your command.")
                return@post
            }

            _voiceMode.value = VoiceAssistantMode.CONVERSATION_ACTIVE
            startRecognizerLoop()
        }
    }

    /**
     * Called when wake word "Dhoni" is detected alone — greets aloud and activates continuous listening.
     */
    fun activateAfterWakeWord() {
        mainHandler.post {
            _voiceMode.value = VoiceAssistantMode.CONVERSATION_ACTIVE
            _partialTranscript.value = ""
            stopRecognizerInternal(clearPartial = true)
            speak(
                rawText = WAKE_WORD_ACTIVATION_REPLY,
                preferredLanguage = AssistantLanguage.EN,
                onComplete = {
                    if (_voiceMode.value == VoiceAssistantMode.CONVERSATION_ACTIVE && !isPausedForLifecycle) {
                        startRecognizerLoop()
                    }
                },
            )
        }
    }

    /**
     * Ends active voice conversation when user says "Goodbye Dhoni" / "Stop" or taps stop.
     */
    fun stopConversation(speakGoodbye: Boolean = false) {
        mainHandler.post {
            cancelScheduledRestart()
            stopRecognizerInternal(clearPartial = true)
            val nextMode = if (_wakeWordEnabled.value) {
                VoiceAssistantMode.WAKE_WORD_STANDBY
            } else {
                VoiceAssistantMode.OFF
            }
            _voiceMode.value = nextMode

            if (speakGoodbye) {
                speak(
                    rawText = GOODBYE_REPLY,
                    preferredLanguage = AssistantLanguage.EN,
                    onComplete = {
                        if (_voiceMode.value == VoiceAssistantMode.WAKE_WORD_STANDBY && !isPausedForLifecycle) {
                            scheduleRecognizerRestart(delayMs = 500L)
                        }
                    },
                )
            } else {
                stopSpeakingInternal()
                if (nextMode == VoiceAssistantMode.WAKE_WORD_STANDBY && !isPausedForLifecycle) {
                    scheduleRecognizerRestart(delayMs = 600L)
                }
            }
        }
    }

    fun stopListening() {
        stopConversation(speakGoodbye = false)
    }

    /**
     * Respects Android OS background microphone restrictions: pauses SpeechRecognizer in background,
     * and resumes Wake-Word standby cleanly when returning to foreground.
     */
    fun pauseForBackground() {
        isPausedForLifecycle = true
        mainHandler.post {
            cancelScheduledRestart()
            stopRecognizerInternal(clearPartial = true)
        }
    }

    fun resumeFromBackground() {
        isPausedForLifecycle = false
        mainHandler.post {
            if (_voiceMode.value != VoiceAssistantMode.OFF && !_isSpeaking.value && !isAiProcessing) {
                scheduleRecognizerRestart(delayMs = 450L)
            }
        }
    }

    fun resumeListeningAfterTurn() {
        mainHandler.post {
            resumeListeningIfAppropriate(delayMs = 350L)
        }
    }

    private fun resumeListeningIfAppropriate(delayMs: Long) {
        if (isPausedForLifecycle || isAiProcessing || _isSpeaking.value) return
        if (_voiceMode.value == VoiceAssistantMode.CONVERSATION_ACTIVE ||
            _voiceMode.value == VoiceAssistantMode.WAKE_WORD_STANDBY
        ) {
            scheduleRecognizerRestart(delayMs)
        }
    }

    private fun scheduleRecognizerRestart(delayMs: Long) {
        cancelScheduledRestart()
        val runnable = Runnable {
            if (!isPausedForLifecycle && !isAiProcessing && !_isSpeaking.value &&
                _voiceMode.value != VoiceAssistantMode.OFF
            ) {
                startRecognizerLoop()
            }
        }
        pendingRestartRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    private fun cancelScheduledRestart() {
        pendingRestartRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRestartRunnable = null
    }

    private fun startRecognizerLoop() {
        val currentMode = _voiceMode.value
        if (currentMode == VoiceAssistantMode.OFF || isPausedForLifecycle || _isSpeaking.value) {
            return
        }

        val isStandby = currentMode == VoiceAssistantMode.WAKE_WORD_STANDBY
        try {
            speechRecognizer?.destroy()
            val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
            speechRecognizer = recognizer

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    consecutiveHardErrors = 0
                    _isListening.value = !isStandby
                    _isWakeWordStandby.value = isStandby
                    _partialTranscript.value = ""
                    _amplitude.value = if (isStandby) 0.05f else 0.16f
                }

                override fun onBeginningOfSpeech() {
                    if (!isStandby) {
                        _amplitude.value = 0.36f
                    }
                }

                override fun onRmsChanged(rmsdB: Float) {
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.08f, 1.0f)
                    _amplitude.value = if (isStandby) normalized * 0.45f else normalized
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    _isListening.value = false
                    _amplitude.value = 0f
                }

                override fun onError(error: Int) {
                    _isListening.value = false
                    _amplitude.value = 0f
                    _partialTranscript.value = ""

                    val modeNow = _voiceMode.value
                    if (modeNow == VoiceAssistantMode.OFF || isPausedForLifecycle) {
                        _isWakeWordStandby.value = false
                        return
                    }

                    // Normal silence / timeout / recognizer busy in hands-free mode: silently restart!
                    val isBenignRetry = error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                        error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                        error == SpeechRecognizer.ERROR_CLIENT

                    if (isBenignRetry) {
                        val restartDelay = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 900L else 420L
                        scheduleRecognizerRestart(restartDelay)
                        return
                    }

                    consecutiveHardErrors++
                    val message = when (error) {
                        SpeechRecognizer.ERROR_AUDIO -> "Microphone audio error. Please check your mic."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required for Dhoni voice."
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Voice recognition needs an internet connection."
                        else -> "Voice input paused (code $error)."
                    }

                    if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ||
                        consecutiveHardErrors >= MAX_CONSECUTIVE_HARD_ERRORS
                    ) {
                        _isWakeWordStandby.value = false
                        _wakeWordEnabled.value = false
                        _voiceMode.value = VoiceAssistantMode.OFF
                        onErrorCallback?.invoke(message)
                    } else {
                        onErrorCallback?.invoke(message)
                        scheduleRecognizerRestart(delayMs = 1500L)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val partial = matches?.firstOrNull()?.trim().orEmpty()
                    if (partial.isEmpty()) return

                    if (isStandby) {
                        // Show subtle live transcript if wake word appears
                        if (VoiceCommandParser.containsWakeWord(partial)) {
                            _partialTranscript.value = partial
                        }
                    } else {
                        _partialTranscript.value = partial
                    }
                }

                override fun onResults(results: Bundle?) {
                    _isListening.value = false
                    _amplitude.value = 0f
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val transcript = matches?.firstOrNull()?.trim().orEmpty()
                    _partialTranscript.value = ""

                    if (transcript.isEmpty()) {
                        resumeListeningIfAppropriate(delayMs = 450L)
                        return
                    }

                    if (isStandby) {
                        if (VoiceCommandParser.containsWakeWord(transcript)) {
                            _isWakeWordStandby.value = false
                            _voiceMode.value = VoiceAssistantMode.CONVERSATION_ACTIVE
                            onCommandCallback?.invoke(transcript)
                        } else {
                            // Ignore ambient speech without "Dhoni" and continue standby listening
                            scheduleRecognizerRestart(delayMs = 350L)
                        }
                    } else {
                        // Active two-way conversation: deliver utterance to command handler
                        onCommandCallback?.invoke(transcript)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val recognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, activeLanguage.sttLocaleTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, activeLanguage.sttLocaleTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1500L)
                putExtra(
                    RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,
                    if (isStandby) 1100L else 1800L,
                )
            }

            _isListening.value = !isStandby
            _isWakeWordStandby.value = isStandby
            recognizer.startListening(recognizerIntent)
        } catch (e: Exception) {
            Log.e(TAG, "SpeechRecognizer start failed", e)
            _isListening.value = false
            _isWakeWordStandby.value = false
            _amplitude.value = 0f
            _voiceMode.value = VoiceAssistantMode.OFF
            _wakeWordEnabled.value = false
            onErrorCallback?.invoke("Unable to start voice recognition: ${e.localizedMessage ?: "unknown error"}")
        }
    }

    private fun stopRecognizerInternal(clearPartial: Boolean) {
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.cancel()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping SpeechRecognizer: ${e.message}")
        } finally {
            _isListening.value = false
            _isWakeWordStandby.value = false
            _amplitude.value = 0f
            if (clearPartial) {
                _partialTranscript.value = ""
            }
        }
    }

    fun speak(
        rawText: String,
        preferredLanguage: AssistantLanguage,
        onComplete: (() -> Unit)? = null,
    ) {
        val cleaned = sanitizeForSpeech(rawText)
        if (cleaned.isBlank()) {
            onComplete?.invoke()
            return
        }

        if (!ttsReady) {
            pendingSpeech = Triple(cleaned, preferredLanguage, onComplete)
            return
        }

        mainHandler.post {
            val tts = textToSpeech ?: run {
                onComplete?.invoke()
                return@post
            }

            // Pause recognizer while DHONI speaks to prevent microphone echo loops
            cancelScheduledRestart()
            stopRecognizerInternal(clearPartial = false)

            val targetLocale = when {
                containsTeluguScript(cleaned) || preferredLanguage == AssistantLanguage.TE -> Locale("te", "IN")
                containsHindiScript(cleaned) || preferredLanguage == AssistantLanguage.HI -> Locale("hi", "IN")
                else -> Locale("en", "IN")
            }

            val selectedMaleVoice = selectPreferredMaleVoice(tts, targetLocale)
            if (selectedMaleVoice != null) {
                tts.voice = selectedMaleVoice
                tts.setPitch(0.96f)
            } else {
                val result = tts.setLanguage(targetLocale)
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    val fallbackLocale = when (targetLocale.language) {
                        "te" -> Locale("te")
                        "hi" -> Locale("hi")
                        else -> Locale.US
                    }
                    val fallbackRes = tts.setLanguage(fallbackLocale)
                    if (fallbackRes == TextToSpeech.LANG_MISSING_DATA || fallbackRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                        tts.setLanguage(Locale.US)
                    }
                }
                // Warm, friendly male voice tone fallback when engine doesn't expose explicit male voice
                tts.setPitch(0.89f)
            }
            tts.setSpeechRate(1.01f)

            val utteranceId = "dhoni_${UUID.randomUUID()}"
            if (onComplete != null) {
                utteranceCallbacks[utteranceId] = onComplete
            }
            tts.speak(cleaned, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        }
    }

    fun stopSpeaking() {
        mainHandler.post {
            stopSpeakingInternal()
        }
    }

    private fun stopSpeakingInternal() {
        try {
            utteranceCallbacks.clear()
            textToSpeech?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping TTS: ${e.message}")
        } finally {
            _isSpeaking.value = false
            _amplitude.value = 0f
        }
    }

    fun release() {
        mainHandler.post {
            cancelScheduledRestart()
            utteranceCallbacks.clear()
            try {
                speechRecognizer?.destroy()
                speechRecognizer = null
                textToSpeech?.stop()
                textToSpeech?.shutdown()
                textToSpeech = null
            } catch (e: Exception) {
                Log.w(TAG, "Error releasing VoiceController: ${e.message}")
            }
        }
    }

    private fun selectPreferredMaleVoice(tts: TextToSpeech, targetLocale: Locale): Voice? {
        return try {
            val voices = tts.voices?.filter { voice ->
                !voice.isNetworkConnectionRequired &&
                    voice.locale.language.equals(targetLocale.language, ignoreCase = true)
            }.orEmpty()
            if (voices.isEmpty()) return null

            val exactRegionVoices = voices.filter {
                it.locale.country.equals(targetLocale.country, ignoreCase = true)
            }.ifEmpty { voices }

            val maleMarkers = listOf(
                "male", "-end-", "-ene-", "-ind-", "-inm-", "-iom-", "-iob-",
                "-hid-", "-hie-", "-tem-", "-ted-", "#male",
            )
            val maleVoice = exactRegionVoices.firstOrNull { voice ->
                val name = voice.name.lowercase(Locale.US)
                val featureStr = voice.features?.joinToString(" ")?.lowercase(Locale.US).orEmpty()
                maleMarkers.any { marker -> name.contains(marker) || featureStr.contains(marker) }
            }
            maleVoice ?: exactRegionVoices.maxByOrNull { it.quality }
        } catch (_: Exception) {
            null
        }
    }

    private fun sanitizeForSpeech(text: String): String {
        return text
            .replace(Regex("```[\\s\\S]*?```"), " code block ")
            .replace(Regex("[*_`#~>|]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(1500)
    }
}
