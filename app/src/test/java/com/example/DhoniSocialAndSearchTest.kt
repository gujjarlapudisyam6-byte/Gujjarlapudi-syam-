package com.example

import com.example.ai.GroundedSearchResponse
import com.example.ai.GroundedSearchTransport
import com.example.ai.GroundedWebSource
import com.example.ai.UniversalSearchEngine
import com.example.data.AssistantLanguage
import com.example.data.MessagingPlatform
import com.example.data.SafeUrlValidator
import com.example.data.SearchPlatform
import com.example.device.VoiceCommandParser
import com.example.device.VoiceIntentResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DhoniSocialAndSearchTest {

    @Test
    fun parsesWhatsAppInstagramAndSnapchatCommandsInEnglishTeluguAndHindi() {
        val wa = VoiceCommandParser.parseSpokenUtterance(
            "Dhoni, send a WhatsApp message to Rahul saying I will come tomorrow."
        )
        assertTrue(wa is VoiceIntentResult.SendSocialMessage)
        wa as VoiceIntentResult.SendSocialMessage
        assertEquals(MessagingPlatform.WHATSAPP, wa.platform)
        assertEquals("Rahul", wa.recipientQuery)
        assertEquals("I will come tomorrow", wa.messageBody)

        val ig = VoiceCommandParser.parseSpokenUtterance("Dhoni, send an Instagram message to Rahul.")
        assertTrue(ig is VoiceIntentResult.SendSocialMessage)
        ig as VoiceIntentResult.SendSocialMessage
        assertEquals(MessagingPlatform.INSTAGRAM, ig.platform)
        assertEquals("Rahul", ig.recipientQuery)
        assertEquals("", ig.messageBody)

        val snap = VoiceCommandParser.parseSpokenUtterance("Dhoni, send a Snapchat message to Rahul.")
        assertTrue(snap is VoiceIntentResult.SendSocialMessage)
        snap as VoiceIntentResult.SendSocialMessage
        assertEquals(MessagingPlatform.SNAPCHAT, snap.platform)
        assertEquals("Rahul", snap.recipientQuery)

        val teluguWa = VoiceCommandParser.parseSpokenUtterance(
            "ధోనీ, రాహుల్ కి వాట్సాప్ మెసేజ్ పంపు రేపు వస్తాను అని"
        )
        assertTrue(teluguWa is VoiceIntentResult.SendSocialMessage)
        teluguWa as VoiceIntentResult.SendSocialMessage
        assertEquals(MessagingPlatform.WHATSAPP, teluguWa.platform)
        assertEquals("రాహుల్", teluguWa.recipientQuery)
        assertEquals("రేపు వస్తాను", teluguWa.messageBody)

        val hindiWa = VoiceCommandParser.parseSpokenUtterance(
            "धोनी, राहुल को व्हाट्सएप मैसेज भेजो कि मैं कल आऊंगा"
        )
        assertTrue(hindiWa is VoiceIntentResult.SendSocialMessage)
        hindiWa as VoiceIntentResult.SendSocialMessage
        assertEquals(MessagingPlatform.WHATSAPP, hindiWa.platform)
        assertEquals("राहुल", hindiWa.recipientQuery)
        assertEquals("मैं कल आऊंगा", hindiWa.messageBody)
    }

    @Test
    fun parsesUniversalAndMultiPlatformSearchCommands() {
        val ytSearch = VoiceCommandParser.parseSpokenUtterance(
            "Dhoni, search for Royal Enfield GT 650 videos on YouTube."
        )
        assertTrue(ytSearch is VoiceIntentResult.UniversalSearch)
        ytSearch as VoiceIntentResult.UniversalSearch
        assertEquals(listOf(SearchPlatform.YOUTUBE), ytSearch.platforms)
        assertEquals("Royal Enfield GT 650 videos", ytSearch.query)

        val igSearch = VoiceCommandParser.parseSpokenUtterance(
            "Dhoni, search for funny Telugu memes on Instagram."
        )
        assertTrue(igSearch is VoiceIntentResult.UniversalSearch)
        igSearch as VoiceIntentResult.UniversalSearch
        assertEquals(listOf(SearchPlatform.INSTAGRAM), igSearch.platforms)
        assertEquals("funny Telugu memes", igSearch.query)

        val multi = VoiceCommandParser.parseSpokenUtterance(
            "Dhoni, search for MS Dhoni videos on YouTube and Instagram."
        )
        assertTrue(multi is VoiceIntentResult.UniversalSearch)
        multi as VoiceIntentResult.UniversalSearch
        assertEquals(listOf(SearchPlatform.YOUTUBE, SearchPlatform.INSTAGRAM), multi.platforms)
        assertEquals("MS Dhoni videos", multi.query)

        val googleNews = VoiceCommandParser.parseSpokenUtterance(
            "Dhoni, search Google for today's technology news."
        )
        assertTrue(googleNews is VoiceIntentResult.UniversalSearch)
        googleNews as VoiceIntentResult.UniversalSearch
        assertEquals(listOf(SearchPlatform.GOOGLE), googleNews.platforms)
        assertEquals("today's technology news", googleNews.query)

        val openSnap = VoiceCommandParser.parseSpokenUtterance("Dhoni, open Snapchat.")
        assertTrue(openSnap is VoiceIntentResult.OpenSocialPlatform)
        assertEquals(SearchPlatform.SNAPCHAT, (openSnap as VoiceIntentResult.OpenSocialPlatform).platform)
    }

    @Test
    fun confirmationAndCancellationVoiceRepliesWorkAcrossLanguages() {
        assertTrue(VoiceCommandParser.isAffirmativeConfirmation("Yes"))
        assertTrue(VoiceCommandParser.isAffirmativeConfirmation("Dhoni, send it"))
        assertTrue(VoiceCommandParser.isAffirmativeConfirmation("అవును"))
        assertTrue(VoiceCommandParser.isAffirmativeConfirmation("हाँ"))

        assertTrue(VoiceCommandParser.isNegativeCancellation("No"))
        assertTrue(VoiceCommandParser.isNegativeCancellation("Cancel"))
        assertTrue(VoiceCommandParser.isNegativeCancellation("వద్దు"))
        assertTrue(VoiceCommandParser.isNegativeCancellation("नहीं"))

        assertEquals(0, VoiceCommandParser.parseSelectionIndex("first one"))
        assertEquals(1, VoiceCommandParser.parseSelectionIndex("2"))
    }

    @Test
    fun safeUrlValidatorBlocksUnsafeSchemesAndPrivateHosts() {
        assertTrue(SafeUrlValidator.isSafeExternalUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertTrue(SafeUrlValidator.isSafeExternalUrl("https://www.instagram.com/reel/abc123/"))
        assertFalse(SafeUrlValidator.isSafeExternalUrl("javascript:alert(1)"))
        assertFalse(SafeUrlValidator.isSafeExternalUrl("file:///etc/passwd"))
        assertFalse(SafeUrlValidator.isSafeExternalUrl("http://127.0.0.1:8080/admin"))
        assertFalse(SafeUrlValidator.isSafeExternalUrl("http://169.254.169.254/latest/meta-data/"))
        assertFalse(SafeUrlValidator.isSafeExternalUrl("http://192.168.1.1/router"))
        assertFalse(SafeUrlValidator.isSafeExternalUrl("http://localhost/test"))

        val ytThumb = SafeUrlValidator.resolveThumbnailUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        assertEquals("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg", ytThumb)
    }

    @Test
    fun universalSearchEngineSeparatesMultiPlatformResultsAndFiltersUnsafeLinks() = runTest {
        val fakeTransport = object : GroundedSearchTransport {
            override suspend fun executeGroundedSearch(
                modelName: String,
                prompt: String,
            ): GroundedSearchResponse {
                return if (prompt.contains("youtube.com", ignoreCase = true)) {
                    GroundedSearchResponse(
                        summaryText = "Top MS Dhoni cricket highlight videos on YouTube.",
                        sources = listOf(
                            GroundedWebSource(
                                title = "MS Dhoni Best Finishes",
                                uri = "https://www.youtube.com/watch?v=abcdefghijk",
                                snippet = "Classic World Cup and IPL finishing knocks.",
                            ),
                            GroundedWebSource(
                                title = "Unsafe Injection Link",
                                uri = "javascript:alert(1)",
                                snippet = "Should be filtered out",
                            ),
                        ),
                        webSearchQueries = listOf("MS Dhoni videos site:youtube.com"),
                    )
                } else {
                    GroundedSearchResponse(
                        summaryText = "Public Instagram reels featuring MS Dhoni.",
                        sources = listOf(
                            GroundedWebSource(
                                title = "MS Dhoni Official (@mahi7781)",
                                uri = "https://www.instagram.com/mahi7781/",
                                snippet = "Official Instagram profile and highlights.",
                            ),
                        ),
                        webSearchQueries = listOf("MS Dhoni site:instagram.com"),
                    )
                }
            }
        }

        val engine = UniversalSearchEngine(transport = fakeTransport, delayFn = {})
        val sections = engine.searchAcrossPlatforms(
            query = "MS Dhoni videos",
            platforms = listOf(SearchPlatform.YOUTUBE, SearchPlatform.INSTAGRAM),
            language = AssistantLanguage.EN,
        )

        assertEquals(2, sections.size)
        val ytSection = sections[0]
        val igSection = sections[1]

        assertEquals(SearchPlatform.YOUTUBE, ytSection.platform)
        assertEquals(1, ytSection.items.size)
        assertEquals("MS Dhoni Best Finishes", ytSection.items.first().title)
        assertEquals("https://i.ytimg.com/vi/abcdefghijk/hqdefault.jpg", ytSection.items.first().thumbnailUrl)

        assertEquals(SearchPlatform.INSTAGRAM, igSection.platform)
        assertEquals(1, igSection.items.size)
        assertNotNull(igSection.items.first().thumbnailUrl)
        assertTrue(igSection.errorMessage == null)
    }
}
