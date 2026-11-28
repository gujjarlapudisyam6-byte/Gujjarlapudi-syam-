package com.example

import com.example.ai.AiFailureKind
import com.example.ai.AiStreamTransport
import com.example.ai.DhoniAiEngine
import com.example.ai.DhoniAiException
import com.example.ai.FALLBACK_MODEL_NAME
import com.example.ai.PRIMARY_MODEL_NAME
import com.example.ai.SanitizedTurn
import com.example.data.AssistantLanguage
import com.example.data.ChatMessage
import com.example.data.ChatRepository
import com.example.data.ChatSession
import com.example.data.DeviceAction
import com.example.data.UserProfile
import com.example.viewmodel.DhoniViewModel
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DhoniAiResilienceTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun primary503HighDemand_retriesWithBackoffAndFallsBackToFlashLite() = runTest {
        val calls = mutableListOf<String>()
        val delays = mutableListOf<Long>()
        val statuses = mutableListOf<String>()
        var nowMs = 1_000L

        val transport = object : AiStreamTransport {
            override fun streamChat(
                modelName: String,
                history: List<SanitizedTurn>,
                prompt: String,
            ): Flow<String> = flow {
                calls.add(modelName)
                if (modelName == PRIMARY_MODEL_NAME) {
                    throw RuntimeException(
                        "503 Service Unavailable: This model is currently experiencing high demand. Spikes in demand are usually temporary. Please try again later."
                    )
                }
                emit("Starting your 5-minute timer, Sir. [[ACTION:TIMER|300:Focus Timer|Start 5 Min Timer]]")
            }
        }

        val engine = DhoniAiEngine(
            transport = transport,
            clockMs = { nowMs },
            delayFn = { ms -> delays.add(ms) },
            random = Random(42),
            primaryCooldownMs = 90_000L,
        )

        val result = engine.streamReply(
            history = emptyList(),
            userPrompt = "Set a 5 minute timer",
            languageMode = AssistantLanguage.EN,
            onPartialText = {},
            onStatusUpdate = { statuses.add(it) },
        )

        assertEquals(
            listOf(PRIMARY_MODEL_NAME, PRIMARY_MODEL_NAME, FALLBACK_MODEL_NAME),
            calls,
        )
        assertEquals(1, delays.size)
        assertTrue("Expected backoff+jitter > 900ms, got ${delays.first()}", delays.first() >= 1020L)
        assertEquals(FALLBACK_MODEL_NAME, result.modelUsed)
        assertTrue(result.usedFallback)
        assertEquals("Starting your 5-minute timer, Sir.", result.displayText)
        assertEquals("TIMER", result.action?.type)
        assertTrue(engine.isPrimaryInCooldown())
        assertTrue(statuses.any { it.contains("backup", ignoreCase = true) })
    }

    @Test
    fun primaryCooldown_routesToFallbackDuringWindowAndAutoRecoversAfterCooldown() = runTest {
        val calls = mutableListOf<String>()
        var nowMs = 10_000L
        var failPrimary = true

        val transport = object : AiStreamTransport {
            override fun streamChat(
                modelName: String,
                history: List<SanitizedTurn>,
                prompt: String,
            ): Flow<String> = flow {
                calls.add(modelName)
                if (modelName == PRIMARY_MODEL_NAME && failPrimary) {
                    throw RuntimeException("429 RESOURCE_EXHAUSTED: Rate limit exceeded")
                }
                emit("నమస్కారం సార్, అంతా సిద్ధంగా ఉంది.")
            }
        }

        val engine = DhoniAiEngine(
            transport = transport,
            clockMs = { nowMs },
            delayFn = { },
            random = Random(7),
            primaryCooldownMs = 60_000L,
        )

        // First call triggers 429 on primary and succeeds on fallback
        val first = engine.streamReply(
            history = emptyList(),
            userPrompt = "నమస్కారం",
            languageMode = AssistantLanguage.TE,
            onPartialText = {},
        )
        assertEquals(FALLBACK_MODEL_NAME, first.modelUsed)
        assertEquals(AssistantLanguage.TE, first.detectedLanguage)
        assertTrue(engine.isPrimaryInCooldown())

        // Second call within cooldown goes straight to fallback (zero wasted primary calls)
        calls.clear()
        nowMs += 15_000L
        val second = engine.streamReply(
            history = emptyList(),
            userPrompt = "యూట్యూబ్ ఓపెన్ చేయి",
            languageMode = AssistantLanguage.TE,
            onPartialText = {},
        )
        assertEquals(listOf(FALLBACK_MODEL_NAME), calls)
        assertEquals(FALLBACK_MODEL_NAME, second.modelUsed)

        // After cooldown expires and primary recovers, automatically returns to primary
        calls.clear()
        failPrimary = false
        nowMs += 60_000L
        val third = engine.streamReply(
            history = emptyList(),
            userPrompt = "Hello DHONI",
            languageMode = AssistantLanguage.EN,
            onPartialText = {},
        )
        assertEquals(listOf(PRIMARY_MODEL_NAME), calls)
        assertEquals(PRIMARY_MODEL_NAME, third.modelUsed)
        assertFalse(third.usedFallback)
        assertFalse(engine.isPrimaryInCooldown())
    }

    @Test
    fun appCheck403Error_failsFastWithoutRetryingOrFallback() = runTest {
        val calls = mutableListOf<String>()
        val transport = object : AiStreamTransport {
            override fun streamChat(
                modelName: String,
                history: List<SanitizedTurn>,
                prompt: String,
            ): Flow<String> = flow {
                calls.add(modelName)
                throw RuntimeException("HTTP 403: Firebase App Check attestation failed")
            }
        }

        val engine = DhoniAiEngine(
            transport = transport,
            delayFn = { },
        )

        try {
            engine.streamReply(
                history = emptyList(),
                userPrompt = "Hello",
                languageMode = AssistantLanguage.EN,
                onPartialText = {},
            )
            fail("Expected DhoniAiException for 403 App Check error")
        } catch (e: DhoniAiException) {
            assertEquals(AiFailureKind.AUTH_OR_APP_CHECK, e.kind)
            assertFalse(e.canRetry)
            assertEquals(listOf(PRIMARY_MODEL_NAME), calls)
        }
    }

    @Test
    fun allModelsBusy503_throwsUnderstandableRetryableError() = runTest {
        val delays = mutableListOf<Long>()
        val transport = object : AiStreamTransport {
            override fun streamChat(
                modelName: String,
                history: List<SanitizedTurn>,
                prompt: String,
            ): Flow<String> = flow {
                throw RuntimeException("This model is currently experiencing high demand.")
            }
        }

        val engine = DhoniAiEngine(
            transport = transport,
            delayFn = { ms -> delays.add(ms) },
            random = Random(99),
        )

        try {
            engine.streamReply(
                history = emptyList(),
                userPrompt = "Test",
                languageMode = AssistantLanguage.EN,
                onPartialText = {},
            )
            fail("Expected DhoniAiException when both primary and fallback fail")
        } catch (e: DhoniAiException) {
            assertEquals(AiFailureKind.HIGH_DEMAND_503, e.kind)
            assertTrue(e.canRetry)
            assertTrue(e.userMessage.contains("Retry", ignoreCase = true))
            // 1 retry on primary + 2 retries on fallback = 3 backoff delays
            assertEquals(3, delays.size)
            // Backoff on fallback retry #2 must exceed retry #1 base (exponential growth)
            assertTrue(delays[2] > delays[1])
        }
    }

    @Test
    fun sanitizeConversationHistory_dropsLeadingModelGreetingAndTrailingUserTurn() {
        val rawHistory = listOf(
            ChatMessage(id = "0", role = ChatMessage.ROLE_ASSISTANT, content = "Hello Sir, DHONI is online."),
            ChatMessage(id = "1", role = ChatMessage.ROLE_USER, content = "Hi DHONI"),
            ChatMessage(id = "2", role = ChatMessage.ROLE_ASSISTANT, content = "Hello Sir!"),
            ChatMessage(id = "3", role = ChatMessage.ROLE_USER, content = "First failed prompt"),
            ChatMessage(id = "4", role = ChatMessage.ROLE_USER, content = "Second failed prompt"),
        )

        val sanitized = DhoniAiEngine.sanitizeConversationHistory(rawHistory)

        assertEquals(2, sanitized.size)
        assertEquals("user", sanitized[0].role)
        assertEquals("Hi DHONI", sanitized[0].text)
        assertEquals("model", sanitized[1].role)
        assertEquals("Hello Sir!", sanitized[1].text)
    }

    @Test
    fun viewModel_preventsDuplicateRapidSendsAndRetriesWithoutDuplicateUserMessage() = runTest {
        val repo = InMemoryFakeChatRepository()
        var aiCalls = 0
        var shouldFail = true

        val transport = object : AiStreamTransport {
            override fun streamChat(
                modelName: String,
                history: List<SanitizedTurn>,
                prompt: String,
            ): Flow<String> = flow {
                aiCalls++
                if (shouldFail) {
                    throw RuntimeException("503 This model is currently experiencing high demand.")
                }
                emit("Opening YouTube, Sir. [[ACTION:YOUTUBE|highlights|Play on YouTube]]")
            }
        }

        var nowMs = 5_000L
        val engine = DhoniAiEngine(
            transport = transport,
            clockMs = { nowMs },
            delayFn = { },
        )

        val vm = DhoniViewModel(
            repository = repo,
            aiEngine = engine,
            currentUserId = "guest_local",
            initialDisplayName = "Guest",
            clockMs = { nowMs },
        )
        advanceUntilIdle()

        // Rapid triple-tap on send button before coroutine executes
        vm.sendUserPrompt("Open YouTube", isOnline = true)
        vm.sendUserPrompt("Open YouTube", isOnline = true)
        vm.sendUserPrompt("Open YouTube", isOnline = true)
        advanceUntilIdle()

        // Only ONE user message should have been saved, and retry flag should be enabled
        assertEquals(1, repo.userMessageSaves)
        assertNotNull(vm.errorBanner.value)
        assertTrue(vm.canRetryLastPrompt.value)

        // Now API recovers and user taps Retry
        shouldFail = false
        nowMs += 2_000L
        vm.retryLastPrompt(isOnline = true)
        advanceUntilIdle()

        // User message count must STILL be 1 (no duplicate user bubble!) and reply saved cleanly
        assertEquals(1, repo.userMessageSaves)
        assertEquals(1, repo.assistantMessageSaves)
        assertNull(vm.errorBanner.value)
        assertFalse(vm.canRetryLastPrompt.value)
        assertEquals("YOUTUBE", vm.pendingAction.value?.type)
        assertTrue(aiCalls > 0)
    }
}

private class InMemoryFakeChatRepository : ChatRepository {
    private val messagesFlow = MutableStateFlow<List<ChatMessage>>(emptyList())
    private val sessionsFlow = MutableStateFlow(
        listOf(ChatSession(id = "session_1", userId = "guest_local", title = "Command Session"))
    )

    var userMessageSaves = 0
    var assistantMessageSaves = 0

    override fun observeProfile(userId: String): Flow<UserProfile?> = flowOf(
        UserProfile(userId = userId, displayName = "Guest")
    )

    override suspend fun ensureProfile(userId: String, displayName: String): Result<Unit> =
        Result.success(Unit)

    override suspend fun updatePreferences(
        userId: String,
        preferredLanguage: AssistantLanguage,
        voiceOutputEnabled: Boolean,
    ): Result<Unit> = Result.success(Unit)

    override fun observeSessions(userId: String): Flow<List<ChatSession>> = sessionsFlow

    override fun observeMessages(userId: String, sessionId: String): Flow<List<ChatMessage>> =
        messagesFlow

    override suspend fun createSession(
        userId: String,
        title: String,
        language: AssistantLanguage,
        greetingText: String,
    ): Result<String> = Result.success("session_1")

    override suspend fun addMessage(
        userId: String,
        sessionId: String,
        role: String,
        content: String,
        language: AssistantLanguage,
        action: DeviceAction?,
        updatedSessionTitle: String?,
        newMessageCount: Long,
    ): Result<Unit> {
        if (role == ChatMessage.ROLE_USER) userMessageSaves++ else assistantMessageSaves++
        val next = messagesFlow.value + ChatMessage(
            id = "msg_${messagesFlow.value.size}",
            userId = userId,
            sessionId = sessionId,
            role = role,
            content = content,
            language = language.code,
            actionType = action?.type,
            actionPayload = action?.payload,
            actionLabel = action?.label,
        )
        messagesFlow.value = next
        return Result.success(Unit)
    }

    override suspend fun renameSession(
        userId: String,
        sessionId: String,
        newTitle: String,
        language: AssistantLanguage,
    ): Result<Unit> = Result.success(Unit)

    override suspend fun deleteSession(userId: String, sessionId: String): Result<Unit> =
        Result.success(Unit)
}
