package com.example.data

import android.graphics.Bitmap

const val ACTION_TYPE_ATTACHED_PHOTO = "ATTACHED_PHOTO"
const val ACTION_TYPE_ATTACHED_FILE = "ATTACHED_FILE"
const val ACTION_TYPE_EDITED_IMAGE = "EDITED_IMAGE"

enum class PhotoAttachmentMode(val label: String) {
    EDIT("Edit Photo"),
    ANALYZE("Ask AI"),
}

enum class SummaryDepth(val label: String, val promptInstruction: String) {
    SHORT(
        label = "Short Summary",
        promptInstruction = "Provide a concise short summary of this document in 3 to 5 clear sentences highlighting the main purpose and outcome.",
    ),
    DETAILED(
        label = "Detailed Summary",
        promptInstruction = "Provide a comprehensive, well-structured detailed summary of this document covering its main sections, key findings, important facts, and conclusions.",
    ),
    KEY_POINTS(
        label = "Key Points",
        promptInstruction = "Extract the most important points, key figures, dates, and actionable takeaways from this document as a clean, clear list.",
    ),
}

sealed interface PendingAttachment {
    val id: String
    val fileName: String
    val mimeType: String
    val sizeBytes: Long

    data class Photo(
        override val id: String,
        override val fileName: String,
        override val mimeType: String,
        override val sizeBytes: Long,
        val bitmap: Bitmap,
        val localPath: String,
        val mode: PhotoAttachmentMode = PhotoAttachmentMode.EDIT,
    ) : PendingAttachment

    data class Document(
        override val id: String,
        override val fileName: String,
        override val mimeType: String,
        override val sizeBytes: Long,
        val previewSnippet: String,
        val extractedText: String? = null,
        val inlinePdfBytes: ByteArray? = null,
        val pageCount: Int? = null,
    ) : PendingAttachment
}
