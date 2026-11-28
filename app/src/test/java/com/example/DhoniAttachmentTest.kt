package com.example

import android.graphics.Bitmap
import com.example.ai.AiStreamTransport
import com.example.ai.DhoniAiEngine
import com.example.ai.FALLBACK_MODEL_NAME
import com.example.ai.PRIMARY_MODEL_NAME
import com.example.ai.SanitizedTurn
import com.example.data.AssistantLanguage
import com.example.data.PendingAttachment
import com.example.data.SummaryDepth
import com.example.device.AttachmentProcessor
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DhoniAttachmentTest {

    @Test
    fun extractTextFromDocx_readsParagraphsFromWordDocumentXml() {
        val sampleXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p><w:r><w:t>DHONI AI Q3 Roadmap</w:t></w:r></w:p>
                <w:p><w:r><w:t>Key milestone: Multimodal launch &amp; Telugu voice.</w:t></w:r></w:p>
              </w:body>
            </w:document>
        """.trimIndent()

        val zipBytes = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry("word/document.xml"))
                zos.write(sampleXml.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }
            baos.toByteArray()
        }

        val extracted = AttachmentProcessor.extractTextFromDocx(zipBytes)
        assertTrue(extracted.contains("DHONI AI Q3 Roadmap"))
        assertTrue(extracted.contains("Key milestone: Multimodal launch & Telugu voice."))
    }

    @Test
    fun sanitizeFileName_andFormatFileSize_behaveSafely() {
        assertEquals("report_2026_.pdf", AttachmentProcessor.sanitizeFileName("report/2026?.pdf"))
        assertEquals("512 B", AttachmentProcessor.formatFileSize(512))
        assertEquals("2.0 KB", AttachmentProcessor.formatFileSize(2048))
        assertEquals("1.5 MB", AttachmentProcessor.formatFileSize(1572864))
    }

    @Test
    fun pdfDocumentSummarization_usesMultimodalInlineBytesAndSupportsFallback() = runTest {
        var capturedMime: String? = null
        var capturedByteSize = 0
        var capturedModel: String? = null

        val transport = object : AiStreamTransport {
            override fun streamChat(
                modelName: String,
                history: List<SanitizedTurn>,
                prompt: String,
            ): Flow<String> = flow { error("Should use streamMultimodalChat for PDF bytes") }

            override fun streamMultimodalChat(
                modelName: String,
                history: List<SanitizedTurn>,
                prompt: String,
                photoBitmap: Bitmap?,
                inlineBytes: ByteArray?,
                inlineMimeType: String?,
            ): Flow<String> = flow {
                if (modelName == PRIMARY_MODEL_NAME) {
                    throw RuntimeException("503 This model is currently experiencing high demand.")
                }
                capturedModel = modelName
                capturedMime = inlineMimeType
                capturedByteSize = inlineBytes?.size ?: 0
                emit("Summary: The PDF outlines three quarterly goals, Sir.")
            }
        }

        val engine = DhoniAiEngine(transport = transport, delayFn = {})
        val pdfDoc = PendingAttachment.Document(
            id = "doc_1",
            fileName = "quarterly_plan.pdf",
            mimeType = "application/pdf",
            sizeBytes = 24,
            previewSnippet = "PDF document • 2 pages",
            extractedText = null,
            inlinePdfBytes = "%PDF-1.7 sample content".toByteArray(StandardCharsets.UTF_8),
            pageCount = 2,
        )

        val reply = engine.streamReplyWithAttachment(
            history = emptyList(),
            userPrompt = SummaryDepth.SHORT.promptInstruction,
            languageMode = AssistantLanguage.EN,
            document = pdfDoc,
            onPartialText = {},
        )

        assertEquals(FALLBACK_MODEL_NAME, capturedModel)
        assertEquals("application/pdf", capturedMime)
        assertTrue(capturedByteSize > 0)
        assertNotNull(reply.displayText)
        assertTrue(reply.displayText.contains("quarterly goals"))
    }

    @Test
    fun textDocumentFollowUpQuestion_includesExtractedDocumentContent() = runTest {
        var receivedPrompt = ""
        val transport = object : AiStreamTransport {
            override fun streamChat(
                modelName: String,
                history: List<SanitizedTurn>,
                prompt: String,
            ): Flow<String> = flow {
                receivedPrompt = prompt
                emit("The budget is 45 lakh INR, Sir.")
            }
        }

        val engine = DhoniAiEngine(transport = transport, delayFn = {})
        val txtDoc = PendingAttachment.Document(
            id = "doc_2",
            fileName = "budget_notes.txt",
            mimeType = "text/plain",
            sizeBytes = 64,
            previewSnippet = "Total approved budget: 45 lakh INR.",
            extractedText = "Total approved budget: 45 lakh INR for Phase 1.",
            inlinePdfBytes = null,
        )

        val reply = engine.streamReplyWithAttachment(
            history = emptyList(),
            userPrompt = "What is the approved budget?",
            languageMode = AssistantLanguage.EN,
            document = txtDoc,
            onPartialText = {},
        )

        assertTrue(receivedPrompt.contains("budget_notes.txt"))
        assertTrue(receivedPrompt.contains("45 lakh INR"))
        assertTrue(receivedPrompt.contains("What is the approved budget?"))
        assertEquals("The budget is 45 lakh INR, Sir.", reply.displayText)
    }
}
