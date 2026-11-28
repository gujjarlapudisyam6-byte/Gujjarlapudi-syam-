package com.example.device

import com.example.data.DeviceAction
import com.example.data.MessagingPlatform
import com.example.data.SearchPlatform
import com.example.data.SummaryDepth
import java.util.Locale

const val WAKE_WORD_ACTIVATION_REPLY = "Yes, I'm here! How can I help you?"
const val GOODBYE_REPLY = "Goodbye! Call me anytime by saying Dhoni."

sealed interface VoiceIntentResult {
    data object WakeWordOnly : VoiceIntentResult
    data class StopListening(val isGoodbye: Boolean) : VoiceIntentResult
    data class SummarizeFile(val depth: SummaryDepth) : VoiceIntentResult
    data class ExplainPhoto(val userPrompt: String) : VoiceIntentResult
    data class SendSocialMessage(
        val platform: MessagingPlatform,
        val recipientQuery: String,
        val messageBody: String,
        val originalUtterance: String,
    ) : VoiceIntentResult
    data class UniversalSearch(
        val query: String,
        val platforms: List<SearchPlatform>,
        val originalUtterance: String,
    ) : VoiceIntentResult
    data class OpenSocialPlatform(
        val platform: SearchPlatform,
        val originalUtterance: String,
    ) : VoiceIntentResult
    data class DirectDeviceAction(
        val spokenConfirmation: String,
        val action: DeviceAction,
        val originalUtterance: String,
    ) : VoiceIntentResult
    data class GeneralQuery(val cleanedPrompt: String) : VoiceIntentResult
}

object VoiceCommandParser {

    // Matches "Dhoni" and close multilingual/phonetic STT variants at word boundaries
    private val WAKE_WORD_REGEX = Regex(
        pattern = "(?i)(?:^|[\\s,!.?])(?:hey\\s+|ok\\s+|okay\\s+|hi\\s+|hello\\s+|హే\\s+|हे\\s+)?(dhoni|doni|dhony|dony|ధోనీ|ధోని|धोनी|धोनि)(?:$|[\\s,!.?:])",
    )

    private val LEADING_WAKE_PREFIX_REGEX = Regex(
        pattern = "(?i)^(?:hey\\s+|ok\\s+|okay\\s+|hi\\s+|hello\\s+|హే\\s+|हे\\s+)?(?:dhoni|doni|dhony|dony|ధోనీ|ధోని|धोनी|धोनि)[\\s,!.?:\\-]*",
    )

    fun containsWakeWord(transcript: String): Boolean {
        if (transcript.isBlank()) return false
        return WAKE_WORD_REGEX.containsMatchIn(transcript.trim())
    }

    fun stripWakeWord(transcript: String): String {
        val trimmed = transcript.trim()
        if (trimmed.isEmpty()) return ""
        return LEADING_WAKE_PREFIX_REGEX.replaceFirst(trimmed, "").trim()
    }

    fun isAffirmativeConfirmation(transcript: String): Boolean {
        val norm = normalize(stripWakeWord(transcript).ifBlank { transcript })
        return norm in setOf(
            "yes", "yeah", "yep", "yup", "sure", "ok", "okay", "confirm", "confirmed",
            "send", "send it", "yes send", "yes send it", "ok send", "go ahead", "proceed",
            "do it", "please send", "yes please",
            "అవును", "పంపు", "సరే", "సరే పంపు",
            "हाँ", "हां", "भेज दो", "भेजो", "ठीक है", "जी हाँ",
        )
    }

    fun isNegativeCancellation(transcript: String): Boolean {
        val norm = normalize(stripWakeWord(transcript).ifBlank { transcript })
        return norm in setOf(
            "no", "nope", "nah", "cancel", "dont send", "don t send", "do not send",
            "stop", "abort", "never mind", "nevermind", "discard",
            "వద్దు", "రద్దు", "పంపవద్దు",
            "नहीं", "रद्द करो", "मत भेजो", "कैंसल",
        )
    }

    fun parseSelectionIndex(transcript: String): Int? {
        val norm = normalize(stripWakeWord(transcript).ifBlank { transcript })
        return when {
            norm in setOf("1", "one", "first", "first one", "number one", "number 1", "మొదటిది", "पहला") -> 0
            norm in setOf("2", "two", "second", "second one", "number two", "number 2", "రెండవది", "दूसरा") -> 1
            norm in setOf("3", "three", "third", "third one", "number three", "number 3", "మూడవది", "तीसरा") -> 2
            norm in setOf("4", "four", "fourth", "fourth one", "number four", "number 4") -> 3
            norm in setOf("5", "five", "fifth", "fifth one", "number five", "number 5") -> 4
            else -> null
        }
    }

    fun isStopCommand(transcript: String): Boolean {
        val normalized = normalize(transcript)
        if (normalized.isEmpty()) return false
        val stripped = normalize(stripWakeWord(transcript))
        return isGoodbyePhrase(normalized) ||
            normalized == "stop" ||
            normalized == "stop listening" ||
            normalized == "dhoni stop" ||
            normalized == "dhoni stop listening" ||
            normalized == "stop dhoni" ||
            normalized == "exit" ||
            normalized == "cancel listening" ||
            normalized == "ఆపు" ||
            normalized == "వినడం ఆపు" ||
            normalized == "रुको" ||
            normalized == "सुनना बंद करो" ||
            stripped == "stop" ||
            stripped == "stop listening" ||
            stripped == "mute" ||
            stripped == "sleep" ||
            stripped == "ఆపు" ||
            stripped == "रुको"
    }

    fun isGoodbyePhrase(normalizedText: String): Boolean {
        return normalizedText.contains("goodbye dhoni") ||
            normalizedText.contains("good bye dhoni") ||
            normalizedText.contains("bye dhoni") ||
            normalizedText == "goodbye" ||
            normalizedText == "good bye" ||
            normalizedText.contains("బై ధోనీ") ||
            normalizedText.contains("బై ధోని") ||
            normalizedText.contains("बाय धोनी") ||
            normalizedText.contains("अलविदा धोनी")
    }

    /**
     * Parses a spoken or typed command into a structured [VoiceIntentResult].
     */
    fun parseSpokenUtterance(rawTranscript: String): VoiceIntentResult {
        val trimmed = rawTranscript.trim()
        val normalized = normalize(trimmed)

        if (isStopCommand(trimmed)) {
            return VoiceIntentResult.StopListening(isGoodbye = isGoodbyePhrase(normalized))
        }

        val hadWakeWord = containsWakeWord(trimmed)
        val cleaned = if (hadWakeWord) stripWakeWord(trimmed) else trimmed
        val cleanLower = normalize(cleaned)

        // User only called "Dhoni" / "Hey Dhoni"
        if (hadWakeWord && cleanLower.isEmpty()) {
            return VoiceIntentResult.WakeWordOnly
        }

        // 1. Social media messaging (WhatsApp / Instagram / Snapchat) in English, Telugu, or Hindi
        parseSocialMessageCommand(cleaned, trimmed)?.let { return it }

        // 2. Direct command: "Open settings" / "Open wifi settings" / "Open bluetooth settings"
        if (cleanLower == "open settings" ||
            cleanLower == "settings" ||
            cleanLower.startsWith("open settings") ||
            cleanLower.contains("open device settings") ||
            cleanLower.contains("సెట్టింగ్స్ ఓపెన్") ||
            cleanLower.contains("सेटिंग्स खोलो")
        ) {
            val target = when {
                cleanLower.contains("wifi") || cleanLower.contains("wi-fi") -> "wifi"
                cleanLower.contains("bluetooth") -> "bluetooth"
                cleanLower.contains("sound") || cleanLower.contains("audio") -> "sound"
                else -> "main"
            }
            return VoiceIntentResult.DirectDeviceAction(
                spokenConfirmation = "Opening Android settings now.",
                action = DeviceAction(type = "SETTINGS", payload = target, label = "Open Settings"),
                originalUtterance = trimmed,
            )
        }

        // 3. Direct social/platform open command: "Open Snapchat", "Open Instagram", "Open Facebook", "Open X", "Open Pinterest"
        parseOpenSocialPlatformCommand(cleanLower, trimmed)?.let { return it }

        // 4. Direct command: "Summarize this file / document / pdf"
        if (cleanLower.contains("summarize this file") ||
            cleanLower.contains("summarize the file") ||
            cleanLower.contains("summarize this document") ||
            cleanLower.contains("summarize the document") ||
            cleanLower.contains("summarize this pdf") ||
            cleanLower.contains("file summary") ||
            cleanLower.contains("ఈ ఫైల్ సారాంశం") ||
            cleanLower.contains("इस फाइल का सारांश")
        ) {
            val depth = when {
                cleanLower.contains("detail") || cleanLower.contains("full") -> SummaryDepth.DETAILED
                cleanLower.contains("key point") || cleanLower.contains("bullet") -> SummaryDepth.KEY_POINTS
                else -> SummaryDepth.SHORT
            }
            return VoiceIntentResult.SummarizeFile(depth = depth)
        }

        // 5. Direct command: "Explain this photo / image / picture"
        if (cleanLower.contains("explain this photo") ||
            cleanLower.contains("explain the photo") ||
            cleanLower.contains("explain this image") ||
            cleanLower.contains("explain this picture") ||
            cleanLower.contains("describe this photo") ||
            cleanLower.contains("what is in this photo") ||
            cleanLower.contains("ఈ ఫోటో వివరించు") ||
            cleanLower.contains("इस फोटो को समझाओ")
        ) {
            return VoiceIntentResult.ExplainPhoto(userPrompt = cleaned)
        }

        // 6. Universal Online Search & Multi-Platform Search (YouTube, Instagram, Google, Facebook, Snapchat, X, Pinterest)
        parseUniversalSearchCommand(cleaned, trimmed)?.let { return it }

        return VoiceIntentResult.GeneralQuery(cleanedPrompt = cleaned.ifBlank { trimmed })
    }

    private fun parseSocialMessageCommand(cleaned: String, original: String): VoiceIntentResult.SendSocialMessage? {
        val lower = normalize(cleaned)
        val platform = when {
            lower.contains("whatsapp") || lower.contains("whats app") ||
                cleaned.contains("వాట్సాప్") || cleaned.contains("व्हाट्सएप") || cleaned.contains("व्हाट्सऐप") ->
                MessagingPlatform.WHATSAPP
            (lower.contains("instagram") || lower.contains("insta") ||
                cleaned.contains("ఇన్స్టాగ్రామ్") || cleaned.contains("इंस्टाग्राम")) &&
                isMessagingVerbPresent(lower, cleaned) ->
                MessagingPlatform.INSTAGRAM
            (lower.contains("snapchat") || lower.contains("snap") ||
                cleaned.contains("స్నాప్చాట్") || cleaned.contains("स्नैपचैट")) &&
                isMessagingVerbPresent(lower, cleaned) ->
                MessagingPlatform.SNAPCHAT
            else -> null
        } ?: return null

        // Make sure "open whatsapp" without messaging intent isn't misread as send message
        if (!isMessagingVerbPresent(lower, cleaned)) return null

        // Pattern A (English): "send a WhatsApp message to Rahul saying I will come tomorrow"
        val englishFullRegex = Regex(
            pattern = "(?i)^(?:please\\s+)?(?:send|text|message|dm|write)\\s+(?:a\\s+|an\\s+)?(?:whatsapp|whats\\s+app|instagram|insta|snapchat|snap)?\\s*(?:message|dm|chat|text)?\\s*(?:to\\s+)?(.+?)(?:\\s+(?:saying|that|with\\s+message|message)\\s+(.+))?$",
        )
        val englishAltRegex = Regex(
            pattern = "(?i)^(?:please\\s+)?(?:whatsapp|instagram|snapchat)\\s+(?:message\\s+)?(?:to\\s+)?(.+?)(?:\\s+(?:saying|that)\\s+(.+))?$",
        )

        val enMatch = englishFullRegex.find(cleaned.trimEnd('.', '!', '?'))
            ?: englishAltRegex.find(cleaned.trimEnd('.', '!', '?'))
        if (enMatch != null) {
            var recipient = enMatch.groupValues.getOrNull(1)?.trim().orEmpty()
            var body = enMatch.groupValues.getOrNull(2)?.trim().orEmpty()

            // Strip trailing platform qualifiers if user said "send a message to Rahul on WhatsApp"
            recipient = recipient
                .replace(Regex("(?i)\\s+on\\s+(?:whatsapp|whats\\s+app|instagram|insta|snapchat|snap)\\s*$"), "")
                .replace(Regex("(?i)^(?:a\\s+|an\\s+)?(?:whatsapp|whats\\s+app|instagram|insta|snapchat|snap)\\s+(?:message|dm|chat)\\s*$"), "")
                .replace(Regex("(?i)^(?:to\\s+)"), "")
                .trim()

            // Handle "send a message to Rahul on WhatsApp saying hello" where "on WhatsApp" stayed in recipient
            if (body.isEmpty()) {
                val sayingSplit = Regex("(?i)^(.+?)\\s+(?:saying|that)\\s+(.+)$").find(recipient)
                if (sayingSplit != null) {
                    recipient = sayingSplit.groupValues[1]
                        .replace(Regex("(?i)\\s+on\\s+(?:whatsapp|whats\\s+app|instagram|insta|snapchat|snap)\\s*$"), "")
                        .trim()
                    body = sayingSplit.groupValues[2].trim()
                }
            }

            if (recipient.equals("whatsapp", true) ||
                recipient.equals("instagram", true) ||
                recipient.equals("snapchat", true) ||
                recipient.equals("message", true)
            ) {
                recipient = ""
            }

            return VoiceIntentResult.SendSocialMessage(
                platform = platform,
                recipientQuery = recipient,
                messageBody = body,
                originalUtterance = original,
            )
        }

        // Pattern B (Telugu): "రాహుల్ కి వాట్సాప్ మెసేజ్ పంపు రేపు వస్తాను అని"
        val teluguRegex = Regex(
            pattern = "^(.+?)\\s*(?:కి|కు)\\s*(?:వాట్సాప్|ఇన్స్టాగ్రామ్|స్నాప్చాట్)\\s*(?:మెసేజ్|సందేశం)?\\s*(?:పంపు|పంపించు|పెట్టు)?\\s*(.*)$"
        )
        teluguRegex.find(cleaned)?.let { match ->
            val recipient = match.groupValues[1].trim()
            val body = match.groupValues[2].trim().removeSuffix("అని").trim()
            return VoiceIntentResult.SendSocialMessage(
                platform = platform,
                recipientQuery = recipient,
                messageBody = body,
                originalUtterance = original,
            )
        }

        // Pattern C (Hindi): "राहुल को व्हाट्सएप मैसेज भेजो कि मैं कल आऊंगा"
        val hindiRegex = Regex(
            pattern = "^(.+?)\\s*को\\s*(?:व्हाट्सएप|व्हाट्सऐप|इंस्टाग्राम|स्नैपचैट)\\s*(?:पर\\s+)?(?:मैसेज|संदेश)?\\s*(?:भेजो|भेज दो|करो)?\\s*(?:कि\\s+)?(.*)$"
        )
        hindiRegex.find(cleaned)?.let { match ->
            val recipient = match.groupValues[1].trim()
            val body = match.groupValues[2].trim()
            return VoiceIntentResult.SendSocialMessage(
                platform = platform,
                recipientQuery = recipient,
                messageBody = body,
                originalUtterance = original,
            )
        }

        // Generic fallback when user just says "send a WhatsApp message"
        return VoiceIntentResult.SendSocialMessage(
            platform = platform,
            recipientQuery = "",
            messageBody = "",
            originalUtterance = original,
        )
    }

    private fun isMessagingVerbPresent(lower: String, raw: String): Boolean {
        return lower.contains("send") ||
            lower.contains("message") ||
            lower.contains("dm") ||
            lower.contains("text ") ||
            lower.startsWith("text") ||
            raw.contains("మెసేజ్") ||
            raw.contains("పంపు") ||
            raw.contains("పంపించు") ||
            raw.contains("मैसेज") ||
            raw.contains("भेजो") ||
            raw.contains("भेज दो")
    }

    private fun parseOpenSocialPlatformCommand(
        cleanLower: String,
        original: String,
    ): VoiceIntentResult.OpenSocialPlatform? {
        val openMap = mapOf(
            "open snapchat" to SearchPlatform.SNAPCHAT,
            "launch snapchat" to SearchPlatform.SNAPCHAT,
            "స్నాప్చాట్ ఓపెన్ చేయి" to SearchPlatform.SNAPCHAT,
            "स्नैपचैट खोलो" to SearchPlatform.SNAPCHAT,
            "open instagram" to SearchPlatform.INSTAGRAM,
            "launch instagram" to SearchPlatform.INSTAGRAM,
            "ఇన్స్టాగ్రామ్ ఓపెన్ చేయి" to SearchPlatform.INSTAGRAM,
            "इंस्टाग्राम खोलो" to SearchPlatform.INSTAGRAM,
            "open facebook" to SearchPlatform.FACEBOOK,
            "launch facebook" to SearchPlatform.FACEBOOK,
            "open x" to SearchPlatform.X,
            "open twitter" to SearchPlatform.X,
            "open pinterest" to SearchPlatform.PINTEREST,
            "launch pinterest" to SearchPlatform.PINTEREST,
        )
        openMap[cleanLower]?.let { platform ->
            return VoiceIntentResult.OpenSocialPlatform(platform = platform, originalUtterance = original)
        }
        return null
    }

    private fun parseUniversalSearchCommand(
        cleaned: String,
        original: String,
    ): VoiceIntentResult.UniversalSearch? {
        val trimmed = cleaned.trim().trimEnd('.', '!', '?')
        val lower = normalize(trimmed)

        val isSearchCommand = lower.startsWith("search") ||
            lower.startsWith("please search") ||
            lower.startsWith("find ") ||
            lower.startsWith("look up ") ||
            lower.startsWith("google ") ||
            trimmed.contains("వెతుకు") ||
            trimmed.contains("సెర్చ్") ||
            trimmed.contains("खोजो") ||
            trimmed.contains("सर्च करो")

        if (!isSearchCommand) return null

        // Detect all mentioned platforms in order (supports multi-platform like "on YouTube and Instagram")
        val detectedPlatforms = detectMentionedPlatforms(lower, trimmed)

        // Extract exact search query by removing leading verb and platform clauses
        var query = trimmed
            .replace(Regex("(?i)^(?:please\\s+)?(?:search|find|look\\s+up|google)\\s+"), "")
            .trim()

        // Handle "search YouTube for <query>" / "search Google for <query>" / "search on YouTube for <query>"
        val leadingPlatformForRegex = Regex(
            pattern = "(?i)^(?:on\\s+|in\\s+)?(?:youtube|instagram|insta|google|facebook|fb|snapchat|snap|twitter|x|pinterest)(?:\\s*(?:and|&|,)\\s*(?:youtube|instagram|insta|google|facebook|fb|snapchat|snap|twitter|x|pinterest))*\\s+(?:for\\s+|about\\s+)?(.*)$"
        )
        val leadingMatch = leadingPlatformForRegex.find(query)
        if (leadingMatch != null) {
            query = leadingMatch.groupValues[1].trim()
        } else {
            // Remove leading "for " / "about "
            query = query.replace(Regex("(?i)^(?:for\\s+|about\\s+)"), "").trim()
        }

        // Remove trailing "on YouTube and Instagram" / "in Instagram" / "on X"
        val trailingPlatformsRegex = Regex(
            pattern = "(?i)\\s+(?:on|in|from|via)\\s+(?:youtube|instagram|insta|google|facebook|fb|snapchat|snap|twitter|x|pinterest)(?:\\s*(?:and|&|,)\\s*(?:youtube|instagram|insta|google|facebook|fb|snapchat|snap|twitter|x|pinterest))*\\s*$"
        )
        query = trailingPlatformsRegex.replace(query, "").trim()

        // Handle phrasing like "find Instagram reels about bikes" -> keep "reels about bikes" or "bikes reels"
        query = query
            .replace(Regex("(?i)^(?:youtube|instagram|insta|facebook|snapchat|pinterest|google)\\s+(?=reels|videos|posts|memes|shorts|pins|tweets)"), "")
            .replace(Regex("(?:యూట్యూబ్|ఇన్స్టాగ్రామ్|గూగుల్|ఫేస్బుక్|స్నాప్చాట్)\\s*(?:లో|పై)?\\s*"), "")
            .replace(Regex("(?:यूट्यूब|इंस्टाग्राम|गूगल|फेसबुक|स्नैपचैट)\\s*(?:पर|में)?\\s*"), "")
            .replace(Regex("(?:వెతుకు|సెర్చ్\\s*చేయి|खोजो|सर्च\\s*करो)\\s*$"), "")
            .trim()

        // If user just said "Dhoni, search YouTube" with no query yet, treat as empty query on YouTube
        if (query.equals("youtube", true) ||
            query.equals("instagram", true) ||
            query.equals("google", true) ||
            query.equals("facebook", true) ||
            query.equals("snapchat", true) ||
            query.equals("pinterest", true) ||
            query.equals("x", true) ||
            query.equals("twitter", true)
        ) {
            query = ""
        }

        val finalPlatforms = detectedPlatforms.ifEmpty { listOf(SearchPlatform.GOOGLE) }

        return VoiceIntentResult.UniversalSearch(
            query = query,
            platforms = finalPlatforms,
            originalUtterance = original,
        )
    }

    private fun detectMentionedPlatforms(lower: String, raw: String): List<SearchPlatform> {
        val found = mutableListOf<Pair<Int, SearchPlatform>>()

        fun check(regex: Regex, platform: SearchPlatform) {
            val match = regex.find(lower) ?: regex.find(raw)
            if (match != null) {
                found.add(match.range.first to platform)
            }
        }

        check(Regex("(?i)\\b(?:youtube|yt)\\b|యూట్యూబ్|यूट्यूब"), SearchPlatform.YOUTUBE)
        check(Regex("(?i)\\b(?:instagram|insta)\\b|ఇన్స్టాగ్రామ్|इंस्टाग्राम"), SearchPlatform.INSTAGRAM)
        check(Regex("(?i)\\b(?:google)\\b|గూగుల్|गूगल"), SearchPlatform.GOOGLE)
        check(Regex("(?i)\\b(?:facebook|fb)\\b|ఫేస్బుక్|फेसबुक"), SearchPlatform.FACEBOOK)
        check(Regex("(?i)\\b(?:snapchat)\\b|స్నాప్చాట్|स्नैपचैट"), SearchPlatform.SNAPCHAT)
        check(Regex("(?i)\\b(?:twitter)\\b|(?:\\bon\\s+x\\b|\\band\\s+x\\b|\\bsearch\\s+x\\b)"), SearchPlatform.X)
        check(Regex("(?i)\\b(?:pinterest)\\b|పింటరెస్ట్|पिंटरेस्ट"), SearchPlatform.PINTEREST)

        return found.sortedBy { it.first }.map { it.second }.distinct()
    }

    private fun normalize(text: String): String {
        return text
            .lowercase(Locale.US)
            .replace(Regex("[^\\p{L}\\p{M}\\p{N}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
