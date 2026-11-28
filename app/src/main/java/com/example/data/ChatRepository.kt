package com.example.data

import kotlinx.coroutines.flow.Flow

interface ChatRepository {
    fun observeProfile(userId: String): Flow<UserProfile?>

    suspend fun ensureProfile(userId: String, displayName: String): Result<Unit>

    suspend fun updatePreferences(
        userId: String,
        preferredLanguage: AssistantLanguage,
        voiceOutputEnabled: Boolean,
    ): Result<Unit>

    fun observeSessions(userId: String): Flow<List<ChatSession>>

    fun observeMessages(userId: String, sessionId: String): Flow<List<ChatMessage>>

    suspend fun createSession(
        userId: String,
        title: String,
        language: AssistantLanguage,
        greetingText: String,
    ): Result<String>

    suspend fun addMessage(
        userId: String,
        sessionId: String,
        role: String,
        content: String,
        language: AssistantLanguage,
        action: DeviceAction? = null,
        updatedSessionTitle: String? = null,
        newMessageCount: Long,
    ): Result<Unit>

    suspend fun renameSession(
        userId: String,
        sessionId: String,
        newTitle: String,
        language: AssistantLanguage,
    ): Result<Unit>

    suspend fun deleteSession(userId: String, sessionId: String): Result<Unit>
}
