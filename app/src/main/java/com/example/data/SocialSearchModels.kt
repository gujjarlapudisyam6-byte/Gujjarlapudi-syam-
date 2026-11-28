package com.example.data

import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

enum class MessagingPlatform(
    val displayName: String,
    val packageNames: List<String>,
) {
    WHATSAPP(
        displayName = "WhatsApp",
        packageNames = listOf("com.whatsapp", "com.whatsapp.w4b"),
    ),
    INSTAGRAM(
        displayName = "Instagram",
        packageNames = listOf("com.instagram.android"),
    ),
    SNAPCHAT(
        displayName = "Snapchat",
        packageNames = listOf("com.snapchat.android"),
    ),
}

enum class SearchPlatform(
    val displayName: String,
    val siteDomain: String?,
    val packageNames: List<String>,
) {
    YOUTUBE(
        displayName = "YouTube",
        siteDomain = "youtube.com",
        packageNames = listOf("com.google.android.youtube"),
    ),
    INSTAGRAM(
        displayName = "Instagram",
        siteDomain = "instagram.com",
        packageNames = listOf("com.instagram.android"),
    ),
    GOOGLE(
        displayName = "Google",
        siteDomain = null,
        packageNames = emptyList(),
    ),
    FACEBOOK(
        displayName = "Facebook",
        siteDomain = "facebook.com",
        packageNames = listOf("com.facebook.katana", "com.facebook.lite"),
    ),
    SNAPCHAT(
        displayName = "Snapchat",
        siteDomain = "snapchat.com",
        packageNames = listOf("com.snapchat.android"),
    ),
    X(
        displayName = "X",
        siteDomain = "x.com",
        packageNames = listOf("com.twitter.android"),
    ),
    PINTEREST(
        displayName = "Pinterest",
        siteDomain = "pinterest.com",
        packageNames = listOf("com.pinterest"),
    );

    fun buildSearchUrl(query: String): String {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return buildHomeUrl()
        val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
        return when (this) {
            YOUTUBE -> "https://www.youtube.com/results?search_query=$encoded"
            INSTAGRAM -> {
                val tag = trimmed.lowercase().replace(Regex("[^a-z0-9]"), "")
                if (tag.isNotBlank() && trimmed.split(Regex("\\s+")).size <= 2) {
                    "https://www.instagram.com/explore/tags/$tag/"
                } else {
                    "https://www.google.com/search?q=${URLEncoder.encode("site:instagram.com $trimmed", StandardCharsets.UTF_8.name())}"
                }
            }
            GOOGLE -> "https://www.google.com/search?q=$encoded"
            FACEBOOK -> "https://www.facebook.com/search/top/?q=$encoded"
            SNAPCHAT -> "https://www.snapchat.com/explore/$encoded"
            X -> "https://x.com/search?q=$encoded"
            PINTEREST -> "https://www.pinterest.com/search/pins/?q=$encoded"
        }
    }

    fun buildHomeUrl(): String = when (this) {
        YOUTUBE -> "https://www.youtube.com"
        INSTAGRAM -> "https://www.instagram.com"
        GOOGLE -> "https://www.google.com"
        FACEBOOK -> "https://www.facebook.com"
        SNAPCHAT -> "https://www.snapchat.com"
        X -> "https://x.com"
        PINTEREST -> "https://www.pinterest.com"
    }
}

data class DeviceContact(
    val id: String,
    val displayName: String,
    val phoneNumber: String,
    val normalizedDigits: String,
)

enum class MessageDraftStage {
    NEEDS_CONTACTS_PERMISSION,
    DISAMBIGUATE_CONTACT,
    NEEDS_RECIPIENT_DETAILS,
    AWAITING_MESSAGE_BODY,
    AWAITING_CONFIRMATION,
}

data class PendingMessageDraft(
    val platform: MessagingPlatform,
    val recipientQuery: String,
    val resolvedRecipientName: String = "",
    val resolvedDestination: String = "",
    val messageBody: String = "",
    val stage: MessageDraftStage,
    val candidateContacts: List<DeviceContact> = emptyList(),
    val suggestedProfiles: List<SearchResultItem> = emptyList(),
    val lookupInProgress: Boolean = false,
    val infoNote: String? = null,
)

data class SearchResultItem(
    val title: String,
    val url: String,
    val description: String,
    val domain: String,
    val thumbnailUrl: String?,
    val platform: SearchPlatform,
)

data class PlatformSearchSection(
    val platform: SearchPlatform,
    val query: String,
    val summary: String,
    val items: List<SearchResultItem>,
    val searchQueriesUsed: List<String>,
    val directSearchUrl: String,
    val errorMessage: String? = null,
)

data class UniversalSearchState(
    val query: String,
    val platforms: List<SearchPlatform>,
    val isLoading: Boolean,
    val sections: List<PlatformSearchSection> = emptyList(),
    val errorMessage: String? = null,
)

data class PlatformConnectionStatus(
    val name: String,
    val isInstalled: Boolean,
    val capabilitySummary: String,
)

object SafeUrlValidator {
    private val YOUTUBE_ID_REGEX = Regex(
        pattern = "(?:youtube\\.com/(?:watch\\?.*v=|shorts/|embed/|live/)|youtu\\.be/)([A-Za-z0-9_-]{11})",
        option = RegexOption.IGNORE_CASE,
    )

    fun isSafeExternalUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || trimmed.length > 2048) return false
        return try {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase() ?: return false
            if (scheme != "https" && scheme != "http") return false
            val host = uri.host?.lowercase() ?: return false
            if (isBlockedHost(host)) return false
            true
        } catch (_: Exception) {
            false
        }
    }

    fun extractHost(rawUrl: String): String {
        return try {
            URI(rawUrl.trim()).host?.removePrefix("www.").orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    fun extractYouTubeVideoId(rawUrl: String): String? {
        return YOUTUBE_ID_REGEX.find(rawUrl)?.groupValues?.getOrNull(1)
    }

    fun resolveThumbnailUrl(rawUrl: String, fallbackDomain: String? = null): String? {
        val ytId = extractYouTubeVideoId(rawUrl)
        if (!ytId.isNullOrBlank()) {
            return "https://i.ytimg.com/vi/$ytId/hqdefault.jpg"
        }
        val host = extractHost(rawUrl).ifBlank { fallbackDomain.orEmpty().removePrefix("www.") }
        if (host.isNotBlank() && !isBlockedHost(host) && !host.contains("vertexaisearch.cloud.google.com")) {
            return "https://www.google.com/s2/favicons?sz=128&domain=$host"
        }
        if (!fallbackDomain.isNullOrBlank()) {
            val cleanDomain = fallbackDomain.removePrefix("www.")
            if (!isBlockedHost(cleanDomain)) {
                return "https://www.google.com/s2/favicons?sz=128&domain=$cleanDomain"
            }
        }
        return null
    }

    fun sanitizeSocialHandle(raw: String): String {
        return raw.trim()
            .removePrefix("@")
            .replace(Regex("[^A-Za-z0-9._]"), "")
            .take(64)
    }

    private fun isBlockedHost(host: String): Boolean {
        if (host == "localhost" ||
            host.endsWith(".local") ||
            host == "::1" ||
            host == "0.0.0.0" ||
            host.startsWith("127.") ||
            host.startsWith("10.") ||
            host.startsWith("169.254.") ||
            host.startsWith("192.168.")
        ) {
            return true
        }
        if (host.startsWith("172.")) {
            val secondOctet = host.split(".").getOrNull(1)?.toIntOrNull()
            if (secondOctet != null && secondOctet in 16..31) return true
        }
        return false
    }
}
