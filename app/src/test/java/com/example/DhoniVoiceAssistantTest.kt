package com.example

import com.example.data.SummaryDepth
import com.example.device.VoiceCommandParser
import com.example.device.VoiceIntentResult
import com.example.device.WAKE_WORD_ACTIVATION_REPLY
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DhoniVoiceAssistantTest {

    @Test
    fun wakeWordDetectionMatchesEnglishTeluguAndHindi() {
        assertTrue(VoiceCommandParser.containsWakeWord("Dhoni"))
        assertTrue(VoiceCommandParser.containsWakeWord("Hey Dhoni"))
        assertTrue(VoiceCommandParser.containsWakeWord("Dhoni, open settings"))
        assertTrue(VoiceCommandParser.containsWakeWord("ధోనీ"))
        assertTrue(VoiceCommandParser.containsWakeWord("ధోనీ, సెట్టింగ్స్ ఓపెన్ చేయి"))
        assertTrue(VoiceCommandParser.containsWakeWord("धोनी"))
        assertTrue(VoiceCommandParser.containsWakeWord("धोनी, आज की ताज़ा ख़बरें बताओ"))
        assertFalse(VoiceCommandParser.containsWakeWord("Tell me a joke about cricket"))
    }

    @Test
    fun wakeWordOnlyTriggersGreetingActivationIntent() {
        assertEquals(VoiceIntentResult.WakeWordOnly, VoiceCommandParser.parseSpokenUtterance("Dhoni"))
        assertEquals(VoiceIntentResult.WakeWordOnly, VoiceCommandParser.parseSpokenUtterance("Hey Dhoni!"))
        assertEquals(VoiceIntentResult.WakeWordOnly, VoiceCommandParser.parseSpokenUtterance("ధోనీ"))
        assertEquals(VoiceIntentResult.WakeWordOnly, VoiceCommandParser.parseSpokenUtterance("धोनी"))
        assertEquals("Yes, I'm here! How can I help you?", WAKE_WORD_ACTIVATION_REPLY)
    }

    @Test
    fun stopAndGoodbyeCommandsEndListeningCleanly() {
        val goodbye = VoiceCommandParser.parseSpokenUtterance("Goodbye Dhoni")
        assertEquals(VoiceIntentResult.StopListening(isGoodbye = true), goodbye)

        val stopListening = VoiceCommandParser.parseSpokenUtterance("Dhoni, stop listening.")
        assertEquals(VoiceIntentResult.StopListening(isGoodbye = false), stopListening)

        val stopOnly = VoiceCommandParser.parseSpokenUtterance("Stop")
        assertEquals(VoiceIntentResult.StopListening(isGoodbye = false), stopOnly)

        val teluguStop = VoiceCommandParser.parseSpokenUtterance("ధోనీ ఆపు")
        assertEquals(VoiceIntentResult.StopListening(isGoodbye = false), teluguStop)

        val hindiGoodbye = VoiceCommandParser.parseSpokenUtterance("अलविदा धोनी")
        assertEquals(VoiceIntentResult.StopListening(isGoodbye = true), hindiGoodbye)
    }

    @Test
    fun directVoiceCommandsRouteToSettingsSearchSummarizeAndExplain() {
        val openSettings = VoiceCommandParser.parseSpokenUtterance("Dhoni, open settings.")
        assertTrue(openSettings is VoiceIntentResult.DirectDeviceAction)
        openSettings as VoiceIntentResult.DirectDeviceAction
        assertEquals("SETTINGS", openSettings.action.type)
        assertEquals("main", openSettings.action.payload)

        val searchCmd = VoiceCommandParser.parseSpokenUtterance("Dhoni, search for solar system planets.")
        assertTrue(searchCmd is VoiceIntentResult.UniversalSearch)
        searchCmd as VoiceIntentResult.UniversalSearch
        assertEquals(listOf(com.example.data.SearchPlatform.GOOGLE), searchCmd.platforms)
        assertEquals("solar system planets", searchCmd.query)

        val summarizeCmd = VoiceCommandParser.parseSpokenUtterance("Dhoni, summarize this file.")
        assertEquals(VoiceIntentResult.SummarizeFile(SummaryDepth.SHORT), summarizeCmd)

        val detailedSummary = VoiceCommandParser.parseSpokenUtterance("Dhoni, give me a detailed file summary")
        assertEquals(VoiceIntentResult.SummarizeFile(SummaryDepth.DETAILED), detailedSummary)

        val explainPhoto = VoiceCommandParser.parseSpokenUtterance("Dhoni, explain this photo.")
        assertTrue(explainPhoto is VoiceIntentResult.ExplainPhoto)

        val teluguSettings = VoiceCommandParser.parseSpokenUtterance("ధోనీ, సెట్టింగ్స్ ఓపెన్ చేయి")
        assertTrue(teluguSettings is VoiceIntentResult.DirectDeviceAction)
        assertEquals("SETTINGS", (teluguSettings as VoiceIntentResult.DirectDeviceAction).action.type)

        val hindiSettings = VoiceCommandParser.parseSpokenUtterance("धोनी, सेटिंग्स खोलो")
        assertTrue(hindiSettings is VoiceIntentResult.DirectDeviceAction)
        assertEquals("SETTINGS", (hindiSettings as VoiceIntentResult.DirectDeviceAction).action.type)
    }

    @Test
    fun generalKnowledgeAndNewsQueriesStripWakeWord() {
        val newsQuery = VoiceCommandParser.parseSpokenUtterance("Dhoni, tell me the latest news.")
        assertTrue(newsQuery is VoiceIntentResult.GeneralQuery)
        newsQuery as VoiceIntentResult.GeneralQuery
        assertEquals("tell me the latest news.", newsQuery.cleanedPrompt)

        val homeworkQuery = VoiceCommandParser.parseSpokenUtterance("Hey Dhoni explain Newton's second law")
        assertTrue(homeworkQuery is VoiceIntentResult.GeneralQuery)
        homeworkQuery as VoiceIntentResult.GeneralQuery
        assertEquals("explain Newton's second law", homeworkQuery.cleanedPrompt)
    }
}
