package com.example.data

import android.content.Context
import android.util.Log
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date
import java.util.UUID

private const val TAG = "LocalGuestRepo"
private const val PREFS_NAME = "dhoni_ai_guest_store"
private const val KEY_GUEST_MODE_ACTIVE = "guest_mode_active"
private const val KEY_PROFILE = "guest_profile_json"
private const val KEY_SESSIONS = "guest_sessions_json"
private const val KEY_MESSAGES_PREFIX = "guest_messages_"

object GuestModePreferences {
    fun isGuestMode(context: Context): Boolean {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_GUEST_MODE_ACTIVE, false)
    }

    fun setGuestMode(context: Context, enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_GUEST_MODE_ACTIVE, enabled)
            .apply()
    }
}

class LocalGuestChatRepository(context: Context) : ChatRepository {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val mutex = Mutex()

    private val profileFlow = MutableStateFlow(loadProfile())
    private val sessionsFlow = MutableStateFlow(loadSessions())
    private val messagesBySessionFlow = MutableStateFlow<Map<String, List<ChatMessage>>>(loadAllMessages())

    override fun observeProfile(userId: String): Flow<UserProfile?> = profileFlow

    override suspend fun ensureProfile(userId: String, displayName: String): Result<Unit> =
        mutex.withLock {
            runCatching {
                if (profileFlow.value == null) {
                    val now = Timestamp(Date())
                    val profile = UserProfile(
                        id = userId,
                        userId = userId,
                        displayName = displayName.trim().ifBlank { "Guest" }.take(100),
                        preferredLanguage = AssistantLanguage.AUTO.code,
                        voiceOutputEnabled = true,
                        createdAt = now,
                        updatedAt = now,
                    )
                    saveProfile(profile)
                    profileFlow.value = profile
                }
            }
        }

    override suspend fun updatePreferences(
        userId: String,
        preferredLanguage: AssistantLanguage,
        voiceOutputEnabled: Boolean,
    ): Result<Unit> = mutex.withLock {
        runCatching {
            val now = Timestamp(Date())
            val current = profileFlow.value ?: UserProfile(
                id = userId,
                userId = userId,
                displayName = "Guest",
                createdAt = now,
            )
            val updated = current.copy(
                preferredLanguage = preferredLanguage.code,
                voiceOutputEnabled = voiceOutputEnabled,
                updatedAt = now,
            )
            saveProfile(updated)
            profileFlow.value = updated
        }
    }

    override fun observeSessions(userId: String): Flow<List<ChatSession>> = sessionsFlow

    override fun observeMessages(userId: String, sessionId: String): Flow<List<ChatMessage>> =
        messagesBySessionFlow.map { map -> map[sessionId].orEmpty() }

    override suspend fun createSession(
        userId: String,
        title: String,
        language: AssistantLanguage,
        greetingText: String,
    ): Result<String> = mutex.withLock {
        runCatching {
            val now = Timestamp(Date())
            val sessionId = "guest_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val safeTitle = title.trim().ifBlank { "Command Session" }.take(120)
            val safeGreeting = greetingText.trim().ifBlank {
                "Hello Sir, DHONI is online. How can I help you?"
            }.take(20000)

            val session = ChatSession(
                id = sessionId,
                userId = userId,
                title = safeTitle,
                language = language.code,
                lastMessagePreview = safeGreeting.take(300),
                messageCount = 1L,
                createdAt = now,
                updatedAt = now,
            )

            val greetingMessage = ChatMessage(
                id = "msg_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                userId = userId,
                sessionId = sessionId,
                role = ChatMessage.ROLE_ASSISTANT,
                content = safeGreeting,
                language = AssistantLanguage.EN.code,
                createdAt = now,
            )

            val updatedSessions = (listOf(session) + sessionsFlow.value)
                .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
            saveSessions(updatedSessions)
            sessionsFlow.value = updatedSessions

            val sessionMessages = listOf(greetingMessage)
            saveMessagesForSession(sessionId, sessionMessages)
            messagesBySessionFlow.value = messagesBySessionFlow.value + (sessionId to sessionMessages)

            sessionId
        }
    }

    override suspend fun addMessage(
        userId: String,
        sessionId: String,
        role: String,
        content: String,
        language: AssistantLanguage,
        action: DeviceAction?,
        updatedSessionTitle: String?,
        newMessageCount: Long,
    ): Result<Unit> = mutex.withLock {
        runCatching {
            require(sessionId.isNotBlank()) { "Session ID cannot be blank" }
            val safeContent = content.trim().take(20000)
            require(safeContent.isNotEmpty()) { "Message content cannot be blank" }

            val now = Timestamp(Date())
            val validRole = if (role == ChatMessage.ROLE_USER) {
                ChatMessage.ROLE_USER
            } else {
                ChatMessage.ROLE_ASSISTANT
            }
            val newMsg = ChatMessage(
                id = "msg_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                userId = userId,
                sessionId = sessionId,
                role = validRole,
                content = safeContent,
                language = language.code,
                actionType = action?.type?.take(64)?.takeIf { it.isNotBlank() },
                actionLabel = action?.label?.take(120)?.takeIf { it.isNotBlank() },
                actionPayload = action?.payload?.take(500)?.takeIf { it.isNotBlank() },
                createdAt = now,
            )

            val existingMessages = messagesBySessionFlow.value[sessionId].orEmpty()
            val updatedMessages = existingMessages + newMsg
            saveMessagesForSession(sessionId, updatedMessages)
            messagesBySessionFlow.value = messagesBySessionFlow.value + (sessionId to updatedMessages)

            val preview = safeContent.replace("\n", " ").take(300)
            val clampedCount = newMessageCount.coerceIn(0L, 10000L)
            val updatedSessions = sessionsFlow.value.map { session ->
                if (session.id == sessionId) {
                    session.copy(
                        title = updatedSessionTitle?.trim()?.take(120)?.takeIf { it.isNotEmpty() }
                            ?: session.title,
                        language = if (!updatedSessionTitle.isNullOrBlank()) language.code else session.language,
                        lastMessagePreview = preview,
                        messageCount = clampedCount,
                        updatedAt = now,
                    )
                } else {
                    session
                }
            }.sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
            saveSessions(updatedSessions)
            sessionsFlow.value = updatedSessions
        }
    }

    override suspend fun renameSession(
        userId: String,
        sessionId: String,
        newTitle: String,
        language: AssistantLanguage,
    ): Result<Unit> = mutex.withLock {
        runCatching {
            val safeTitle = newTitle.trim().take(120)
            require(safeTitle.isNotEmpty()) { "Session title cannot be empty" }
            val now = Timestamp(Date())
            val updatedSessions = sessionsFlow.value.map { session ->
                if (session.id == sessionId) {
                    session.copy(
                        title = safeTitle,
                        language = language.code,
                        updatedAt = now,
                    )
                } else {
                    session
                }
            }.sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
            saveSessions(updatedSessions)
            sessionsFlow.value = updatedSessions
        }
    }

    override suspend fun deleteSession(userId: String, sessionId: String): Result<Unit> =
        mutex.withLock {
            runCatching {
                val updatedSessions = sessionsFlow.value.filterNot { it.id == sessionId }
                saveSessions(updatedSessions)
                sessionsFlow.value = updatedSessions

                prefs.edit().remove("$KEY_MESSAGES_PREFIX$sessionId").apply()
                messagesBySessionFlow.value = messagesBySessionFlow.value - sessionId
            }
        }

    private fun loadProfile(): UserProfile? {
        val raw = prefs.getString(KEY_PROFILE, null) ?: return null
        return try {
            val obj = JSONObject(raw)
            UserProfile(
                id = obj.optString("userId", "guest_local"),
                userId = obj.optString("userId", "guest_local"),
                displayName = obj.optString("displayName", "Guest"),
                preferredLanguage = obj.optString("preferredLanguage", AssistantLanguage.AUTO.code),
                voiceOutputEnabled = obj.optBoolean("voiceOutputEnabled", true),
                createdAt = Timestamp(Date(obj.optLong("createdAtMs", System.currentTimeMillis()))),
                updatedAt = Timestamp(Date(obj.optLong("updatedAtMs", System.currentTimeMillis()))),
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse local guest profile: ${e.message}")
            null
        }
    }

    private fun saveProfile(profile: UserProfile) {
        val obj = JSONObject().apply {
            put("userId", profile.userId)
            put("displayName", profile.displayName)
            put("preferredLanguage", profile.preferredLanguage)
            put("voiceOutputEnabled", profile.voiceOutputEnabled)
            put("createdAtMs", profile.createdAt?.toDate()?.time ?: System.currentTimeMillis())
            put("updatedAtMs", profile.updatedAt?.toDate()?.time ?: System.currentTimeMillis())
        }
        prefs.edit().putString(KEY_PROFILE, obj.toString()).apply()
    }

    private fun loadSessions(): List<ChatSession> {
        val raw = prefs.getString(KEY_SESSIONS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        ChatSession(
                            id = obj.getString("id"),
                            userId = obj.optString("userId", "guest_local"),
                            title = obj.optString("title", "Command Session"),
                            language = obj.optString("language", AssistantLanguage.AUTO.code),
                            lastMessagePreview = obj.optString("lastMessagePreview", ""),
                            messageCount = obj.optLong("messageCount", 0L),
                            createdAt = Timestamp(Date(obj.optLong("createdAtMs", System.currentTimeMillis()))),
                            updatedAt = Timestamp(Date(obj.optLong("updatedAtMs", System.currentTimeMillis()))),
                        )
                    )
                }
            }.sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse local guest sessions: ${e.message}")
            emptyList()
        }
    }

    private fun saveSessions(sessions: List<ChatSession>) {
        val arr = JSONArray()
        sessions.forEach { session ->
            arr.put(
                JSONObject().apply {
                    put("id", session.id)
                    put("userId", session.userId)
                    put("title", session.title)
                    put("language", session.language)
                    put("lastMessagePreview", session.lastMessagePreview)
                    put("messageCount", session.messageCount)
                    put("createdAtMs", session.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                    put("updatedAtMs", session.updatedAt?.toDate()?.time ?: System.currentTimeMillis())
                }
            )
        }
        prefs.edit().putString(KEY_SESSIONS, arr.toString()).apply()
    }

    private fun loadAllMessages(): Map<String, List<ChatMessage>> {
        val sessions = loadSessions()
        return sessions.associate { session ->
            session.id to loadMessagesForSession(session.id)
        }
    }

    private fun loadMessagesForSession(sessionId: String): List<ChatMessage> {
        val raw = prefs.getString("$KEY_MESSAGES_PREFIX$sessionId", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        ChatMessage(
                            id = obj.getString("id"),
                            userId = obj.optString("userId", "guest_local"),
                            sessionId = obj.optString("sessionId", sessionId),
                            role = obj.optString("role", ChatMessage.ROLE_ASSISTANT),
                            content = obj.optString("content", ""),
                            language = obj.optString("language", AssistantLanguage.EN.code),
                            actionType = obj.optString("actionType", "").takeIf { it.isNotBlank() },
                            actionLabel = obj.optString("actionLabel", "").takeIf { it.isNotBlank() },
                            actionPayload = obj.optString("actionPayload", "").takeIf { it.isNotBlank() },
                            createdAt = Timestamp(Date(obj.optLong("createdAtMs", System.currentTimeMillis()))),
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse local guest messages for $sessionId: ${e.message}")
            emptyList()
        }
    }

    private fun saveMessagesForSession(sessionId: String, messages: List<ChatMessage>) {
        val arr = JSONArray()
        messages.forEach { msg ->
            arr.put(
                JSONObject().apply {
                    put("id", msg.id)
                    put("userId", msg.userId)
                    put("sessionId", msg.sessionId)
                    put("role", msg.role)
                    put("content", msg.content)
                    put("language", msg.language)
                    if (!msg.actionType.isNullOrBlank()) put("actionType", msg.actionType)
                    if (!msg.actionLabel.isNullOrBlank()) put("actionLabel", msg.actionLabel)
                    if (!msg.actionPayload.isNullOrBlank()) put("actionPayload", msg.actionPayload)
                    put("createdAtMs", msg.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                }
            )
        }
        prefs.edit().putString("$KEY_MESSAGES_PREFIX$sessionId", arr.toString()).apply()
    }
}
