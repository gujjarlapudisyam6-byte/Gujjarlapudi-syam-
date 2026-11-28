package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AssistantLanguage(
    val code: String,
    val shortLabel: String,
    val displayName: String,
    val sttLocaleTag: String,
) {
    AUTO(code = "AUTO", shortLabel = "AUTO", displayName = "Auto (EN / తెలుగు / हिन्दी)", sttLocaleTag = "en-IN"),
    EN(code = "EN", shortLabel = "EN", displayName = "English", sttLocaleTag = "en-IN"),
    TE(code = "TE", shortLabel = "తెలుగు", displayName = "తెలుగు (Telugu)", sttLocaleTag = "te-IN"),
    HI(code = "HI", shortLabel = "हिन्दी", displayName = "हिन्दी (Hindi)", sttLocaleTag = "hi-IN");

    companion object {
        fun fromCode(raw: String?): AssistantLanguage =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: AUTO
    }
}

enum class VoiceAssistantMode {
    OFF,
    WAKE_WORD_STANDBY,
    CONVERSATION_ACTIVE,
}

enum class ReactorState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
}

enum class HudDestination {
    CORE,
    LOGS,
    SYSTEMS,
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Sir",
    val preferredLanguage: String = AssistantLanguage.AUTO.code,
    val voiceOutputEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "Command Session",
    val language: String = AssistantLanguage.AUTO.code,
    val lastMessagePreview: String = "",
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sessionId: String = "",
    val role: String = ROLE_ASSISTANT,
    val content: String = "",
    val language: String = AssistantLanguage.EN.code,
    val actionType: String? = null,
    val actionLabel: String? = null,
    val actionPayload: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    companion object {
        const val ROLE_USER = "USER"
        const val ROLE_ASSISTANT = "ASSISTANT"
    }
}

data class DeviceAction(
    val type: String,
    val payload: String,
    val label: String,
)
