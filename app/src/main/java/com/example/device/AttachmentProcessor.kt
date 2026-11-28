package com.example.device

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Xml
import com.example.data.PendingAttachment
import com.example.data.PhotoAttachmentMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.StringReader
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser

object AttachmentProcessor {

    const val MAX_IMAGE_BYTES = 15L * 1024L * 1024L // 15 MB (under Gemini 20 MB limit)
    const val MAX_PDF_BYTES = 12L * 1024L * 1024L // 12 MB raw inline PDF
    const val MAX_DOC_BYTES = 15L * 1024L * 1024L // 15 MB for DOCX / text files
    private const val MAX_IMAGE_DIMENSION = 1536
    private const val MAX_EXTRACTED_TEXT_CHARS = 80_000
    private const val MAX_DOCX_XML_BYTES = 2 * 1024 * 1024 // Zip-bomb safety cap

    private val ALLOWED_IMAGE_MIMES = setOf(
        "image/jpeg",
        "image/jpg",
        "image/png",
        "image/webp",
    )

    private val ALLOWED_IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")

    private val ALLOWED_DOC_EXTENSIONS = setOf("pdf", "docx", "txt", "md", "csv", "json", "xml", "log")

    private val ALLOWED_DOC_MIMES = setOf(
        "application/pdf",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "text/plain",
        "text/markdown",
        "text/csv",
        "text/comma-separated-values",
        "application/csv",
        "application/json",
        "application/xml",
        "text/xml",
    )

    suspend fun loadPhotoFromUri(context: Context, uri: Uri): Result<PendingAttachment.Photo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val appContext = context.applicationContext
                val resolver = appContext.contentResolver
                val (displayName, queriedSize) = queryDisplayNameAndSize(appContext, uri)
                val safeName = sanitizeFileName(displayName.ifBlank { "photo_${System.currentTimeMillis()}.jpg" })
                val ext = safeName.substringAfterLast('.', "").lowercase(Locale.US)
                val detectedMime = resolver.getType(uri)?.lowercase(Locale.US).orEmpty()

                val isAllowedMime = detectedMime in ALLOWED_IMAGE_MIMES || ext in ALLOWED_IMAGE_EXTENSIONS
                require(isAllowedMime) {
                    "Unsupported image format. Please choose a JPG, JPEG, PNG, or WEBP photo."
                }

                if (queriedSize > MAX_IMAGE_BYTES) {
                    throw IllegalArgumentException(
                        "Photo is too large (${formatFileSize(queriedSize)}). Maximum supported size is 15 MB."
                    )
                }

                val rawBytes = resolver.openInputStream(uri)?.use { stream ->
                    readBytesWithLimit(stream, MAX_IMAGE_BYTES)
                } ?: throw IllegalArgumentException("Could not open the selected photo.")

                val bitmap = decodeScaledBitmap(rawBytes, MAX_IMAGE_DIMENSION)
                    ?: throw IllegalArgumentException("Unable to decode the selected image. Please try another photo.")

                val mediaDir = File(appContext.filesDir, "dhoni_media").apply { mkdirs() }
                val localFile = File(mediaDir, "upload_${UUID.randomUUID().toString().take(12)}.jpg")
                FileOutputStream(localFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
                }

                val resolvedMime = when {
                    detectedMime in ALLOWED_IMAGE_MIMES -> detectedMime
                    ext == "png" -> "image/png"
                    ext == "webp" -> "image/webp"
                    else -> "image/jpeg"
                }

                PendingAttachment.Photo(
                    id = UUID.randomUUID().toString(),
                    fileName = safeName,
                    mimeType = resolvedMime,
                    sizeBytes = rawBytes.size.toLong(),
                    bitmap = bitmap,
                    localPath = localFile.absolutePath,
                    mode = PhotoAttachmentMode.EDIT,
                )
            }
        }

    suspend fun loadDocumentFromUri(context: Context, uri: Uri): Result<PendingAttachment.Document> =
        withContext(Dispatchers.IO) {
            runCatching {
                val appContext = context.applicationContext
                val resolver = appContext.contentResolver
                val (displayName, queriedSize) = queryDisplayNameAndSize(appContext, uri)
                val safeName = sanitizeFileName(displayName.ifBlank { "document_${System.currentTimeMillis()}.txt" })
                val ext = safeName.substringAfterLast('.', "").lowercase(Locale.US)
                val detectedMime = resolver.getType(uri)?.lowercase(Locale.US).orEmpty()

                val isPdf = detectedMime == "application/pdf" || ext == "pdf"
                val isDocx = detectedMime == "application/vnd.openxmlformats-officedocument.wordprocessingml.document" ||
                    ext == "docx"
                val isTextBased = detectedMime.startsWith("text/") ||
                    detectedMime in ALLOWED_DOC_MIMES ||
                    ext in ALLOWED_DOC_EXTENSIONS

                require(isPdf || isDocx || isTextBased) {
                    "Unsupported file type. Please upload PDF, DOCX, TXT, MD, CSV, or JSON documents."
                }

                val maxBytes = if (isPdf) MAX_PDF_BYTES else MAX_DOC_BYTES
                if (queriedSize > maxBytes) {
                    throw IllegalArgumentException(
                        "File is too large (${formatFileSize(queriedSize)}). Maximum size is ${formatFileSize(maxBytes)}."
                    )
                }

                val rawBytes = resolver.openInputStream(uri)?.use { stream ->
                    readBytesWithLimit(stream, maxBytes)
                } ?: throw IllegalArgumentException("Could not read the selected file.")

                require(rawBytes.isNotEmpty()) { "The selected file is empty." }

                when {
                    isPdf -> {
                        val header = String(rawBytes.copyOfRange(0, minOf(rawBytes.size, 8)), StandardCharsets.US_ASCII)
                        require(header.contains("%PDF")) {
                            "This file does not appear to be a valid PDF document."
                        }
                        val pageCount = countPdfPagesSafely(appContext, uri)
                        val snippet = buildString {
                            append("PDF document")
                            if (pageCount != null && pageCount > 0) {
                                append(" • $pageCount ${if (pageCount == 1) "page" else "pages"}")
                            }
                            append(" • Ready for AI summary & Q&A")
                        }
                        PendingAttachment.Document(
                            id = UUID.randomUUID().toString(),
                            fileName = safeName,
                            mimeType = "application/pdf",
                            sizeBytes = rawBytes.size.toLong(),
                            previewSnippet = snippet,
                            extractedText = null,
                            inlinePdfBytes = rawBytes,
                            pageCount = pageCount,
                        )
                    }

                    isDocx -> {
                        val extracted = extractTextFromDocx(rawBytes)
                        require(extracted.isNotBlank()) {
                            "Could not find readable text inside this DOCX file."
                        }
                        val trimmed = extracted.take(MAX_EXTRACTED_TEXT_CHARS)
                        val preview = trimmed.replace(Regex("\\s+"), " ").trim().take(140)
                        PendingAttachment.Document(
                            id = UUID.randomUUID().toString(),
                            fileName = safeName,
                            mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                            sizeBytes = rawBytes.size.toLong(),
                            previewSnippet = preview,
                            extractedText = trimmed,
                            inlinePdfBytes = null,
                            pageCount = null,
                        )
                    }

                    else -> {
                        val text = String(rawBytes, StandardCharsets.UTF_8)
                            .replace("\u0000", "")
                            .trim()
                        require(text.isNotBlank()) { "The selected text document appears to be empty." }
                        val trimmed = text.take(MAX_EXTRACTED_TEXT_CHARS)
                        val preview = trimmed.replace(Regex("\\s+"), " ").trim().take(140)
                        PendingAttachment.Document(
                            id = UUID.randomUUID().toString(),
                            fileName = safeName,
                            mimeType = detectedMime.ifBlank { "text/plain" },
                            sizeBytes = rawBytes.size.toLong(),
                            previewSnippet = preview,
                            extractedText = trimmed,
                            inlinePdfBytes = null,
                            pageCount = null,
                        )
                    }
                }
            }
        }

    suspend fun saveEditedBitmapLocally(context: Context, bitmap: Bitmap): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val mediaDir = File(context.applicationContext.filesDir, "dhoni_media").apply { mkdirs() }
                val file = File(mediaDir, "edited_${UUID.randomUUID().toString().take(12)}.png")
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                file.absolutePath
            }
        }

    suspend fun saveImageFileToGallery(
        context: Context,
        localFilePath: String,
        displayName: String = "DHONI_AI_${System.currentTimeMillis()}.png",
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val sourceFile = File(localFilePath)
            require(sourceFile.exists() && sourceFile.length() > 0L) {
                "Edited image file is no longer available on this device."
            }

            val appContext = context.applicationContext
            val safeName = sanitizeFileName(displayName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = appContext.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, safeName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/DhoniAI")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Could not create MediaStore entry for image.")
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        sourceFile.inputStream().use { input -> input.copyTo(out) }
                    } ?: throw IllegalStateException("Could not write image to gallery.")
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } catch (e: Exception) {
                    resolver.delete(uri, null, null)
                    throw e
                }
                "Saved to Pictures/DhoniAI"
            } else {
                val targetDir = File(
                    appContext.getExternalFilesDir(Environment.DIRECTORY_PICTURES),
                    "DhoniAI",
                ).apply { mkdirs() }
                val dest = File(targetDir, safeName)
                sourceFile.copyTo(dest, overwrite = true)
                "Saved to ${dest.name}"
            }
        }
    }

    fun loadLocalBitmap(path: String, maxDimension: Int = 1024): Bitmap? {
        return try {
            val file = File(path)
            if (!file.exists() || !file.isFile) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxDimension || bounds.outHeight / sampleSize > maxDimension) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(path, decodeOpts)
        } catch (_: Exception) {
            null
        }
    }

    internal fun extractTextFromDocx(docxBytes: ByteArray): String {
        var documentXml: String? = null
        ZipInputStream(docxBytes.inputStream()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && entry.name.equals("word/document.xml", ignoreCase = true)) {
                    val xmlBytes = readBytesWithLimit(zis, MAX_DOCX_XML_BYTES.toLong())
                    documentXml = String(xmlBytes, StandardCharsets.UTF_8)
                    break
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        val xml = documentXml ?: return ""
        return parseWordDocumentXml(xml)
    }

    internal fun parseWordDocumentXml(xml: String): String {
        val sb = StringBuilder()
        try {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(StringReader(xml))
            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT && sb.length < MAX_EXTRACTED_TEXT_CHARS) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name.orEmpty().substringAfter(':')
                        when (tag) {
                            "t" -> sb.append(parser.nextText())
                            "tab" -> sb.append('\t')
                            "br", "cr" -> sb.append('\n')
                        }
                    }

                    XmlPullParser.END_TAG -> {
                        val tag = parser.name.orEmpty().substringAfter(':')
                        if (tag == "p" && sb.isNotEmpty() && sb.last() != '\n') {
                            sb.append('\n')
                        }
                    }
                }
                eventType = parser.next()
            }
        } catch (_: Exception) {
            // Fallback lightweight XML text extraction for pure JVM environments without Android XmlPullParser
            val regex = Regex("<(?:w:)?t(?:\\s+[^>]*)?>(.*?)</(?:w:)?t>", RegexOption.DOT_MATCHES_ALL)
            regex.findAll(xml).forEach { match ->
                if (sb.length < MAX_EXTRACTED_TEXT_CHARS) {
                    sb.append(
                        match.groupValues[1]
                            .replace("&amp;", "&")
                            .replace("&lt;", "<")
                            .replace("&gt;", ">")
                            .replace("&quot;", "\"")
                            .replace("&apos;", "'")
                    ).append(' ')
                }
            }
        }
        return sb.toString().replace(Regex("\n{3,}"), "\n\n").trim()
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        return String.format(Locale.US, "%.1f MB", mb)
    }

    internal fun sanitizeFileName(raw: String): String {
        return raw.replace(Regex("[\\\\/:*?\"<>|\\r\\n]"), "_")
            .trim()
            .ifBlank { "attachment" }
            .take(100)
    }

    private fun queryDisplayNameAndSize(context: Context, uri: Uri): Pair<String, Long> {
        var name = ""
        var size = -1L
        try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) name = cursor.getString(nameIdx).orEmpty()
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                }
            }
        } catch (_: Exception) {
            // Fall back to URI last path segment
        }
        if (name.isBlank()) {
            name = uri.lastPathSegment?.substringAfterLast('/').orEmpty()
        }
        return name to size
    }

    private fun readBytesWithLimit(input: InputStream, maxBytes: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException(
                    "File exceeds the ${formatFileSize(maxBytes)} upload limit."
                )
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun decodeScaledBitmap(rawBytes: ByteArray, maxDimension: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (bounds.outWidth / sampleSize > maxDimension || bounds.outHeight / sampleSize > maxDimension) {
            sampleSize *= 2
        }
        val decoded = BitmapFactory.decodeByteArray(
            rawBytes,
            0,
            rawBytes.size,
            BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            },
        ) ?: return null

        val maxSide = maxOf(decoded.width, decoded.height)
        if (maxSide <= maxDimension) return decoded

        val scale = maxDimension.toFloat() / maxSide.toFloat()
        val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
        val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    private fun countPdfPagesSafely(context: Context, uri: Uri): Int? {
        return try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { renderer -> renderer.pageCount }
            }
        } catch (_: Exception) {
            null
        }
    }
}
