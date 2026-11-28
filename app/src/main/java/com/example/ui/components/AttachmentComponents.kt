package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.ACTION_TYPE_ATTACHED_FILE
import com.example.data.ACTION_TYPE_ATTACHED_PHOTO
import com.example.data.ACTION_TYPE_EDITED_IMAGE
import com.example.data.PendingAttachment
import com.example.data.PhotoAttachmentMode
import com.example.data.SummaryDepth
import com.example.device.AttachmentProcessor
import com.example.ui.theme.HudAmber
import com.example.ui.theme.HudBorderCyan
import com.example.ui.theme.HudDeepSpace
import com.example.ui.theme.HudObsidian
import com.example.ui.theme.HudPanelDark
import com.example.ui.theme.HudPanelElevated
import com.example.ui.theme.HudPanelSurface
import com.example.ui.theme.HudTextMuted
import com.example.ui.theme.HudTextPrimary
import com.example.ui.theme.HudTextSecondary
import com.example.ui.theme.ReactorCyan
import com.example.ui.theme.ReactorDeepBlue
import com.example.ui.theme.ReactorElectricBlue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttachmentOptionsSheet(
    onDismiss: () -> Unit,
    onAddPhotos: () -> Unit,
    onAddFiles: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = HudDeepSpace,
        contentColor = HudTextPrimary,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(HudBorderCyan),
            )
        },
        modifier = Modifier.testTag("attachment_options_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.attach_menu_title),
                style = MaterialTheme.typography.titleSmall,
                color = ReactorCyan,
            )
            Text(
                text = stringResource(R.string.attach_menu_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = HudTextSecondary,
            )

            Spacer(modifier = Modifier.height(4.dp))

            AttachmentMenuOptionCard(
                title = stringResource(R.string.attach_add_photos),
                subtitle = stringResource(R.string.attach_add_photos_desc),
                icon = Icons.Filled.AddPhotoAlternate,
                accentColor = ReactorCyan,
                testTag = "attach_photo_option",
                onClick = {
                    onDismiss()
                    onAddPhotos()
                },
            )

            AttachmentMenuOptionCard(
                title = stringResource(R.string.attach_add_files),
                subtitle = stringResource(R.string.attach_add_files_desc),
                icon = Icons.Filled.UploadFile,
                accentColor = ReactorElectricBlue,
                testTag = "attach_file_option",
                onClick = {
                    onDismiss()
                    onAddFiles()
                },
            )
        }
    }
}

@Composable
private fun AttachmentMenuOptionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        color = HudPanelDark,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = accentColor.copy(alpha = 0.16f),
                shape = CircleShape,
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.6f)),
                modifier = Modifier.size(46.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = HudTextPrimary,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = HudTextSecondary,
                )
            }
        }
    }
}

@Composable
fun PendingAttachmentBar(
    attachment: PendingAttachment?,
    isLoading: Boolean,
    isThinking: Boolean,
    onRemove: () -> Unit,
    onSelectPhotoMode: (PhotoAttachmentMode) -> Unit,
    onSummarizeDocument: (SummaryDepth) -> Unit,
) {
    if (!isLoading && attachment == null) return

    Surface(
        color = HudPanelElevated.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, ReactorCyan.copy(alpha = 0.65f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .testTag("pending_attachment_bar"),
    ) {
        if (isLoading) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator(
                    color = ReactorCyan,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = stringResource(R.string.attach_loading),
                    style = MaterialTheme.typography.bodyMedium,
                    color = HudTextPrimary,
                )
            }
        } else if (attachment is PendingAttachment.Photo) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val imgBitmap = remember(attachment.id) { attachment.bitmap.asImageBitmap() }
                    Image(
                        bitmap = imgBitmap,
                        contentDescription = attachment.fileName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = attachment.fileName,
                            style = MaterialTheme.typography.titleSmall,
                            color = HudTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${attachment.bitmap.width}×${attachment.bitmap.height} • ${AttachmentProcessor.formatFileSize(attachment.sizeBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = HudTextSecondary,
                        )
                    }
                    IconButton(
                        onClick = onRemove,
                        enabled = !isThinking,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("remove_attachment_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.attach_remove_desc),
                            tint = HudTextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                // Photo mode switcher: Edit Photo vs Ask AI
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PhotoAttachmentMode.entries.forEach { mode ->
                        val selected = attachment.mode == mode
                        Surface(
                            color = if (selected) ReactorDeepBlue else HudPanelDark,
                            border = BorderStroke(
                                1.dp,
                                if (selected) ReactorCyan else HudBorderCyan.copy(alpha = 0.5f),
                            ),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .clickable(enabled = !isThinking) { onSelectPhotoMode(mode) }
                                .testTag("photo_mode_${mode.name.lowercase()}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = if (mode == PhotoAttachmentMode.EDIT) {
                                        Icons.Filled.AutoAwesome
                                    } else {
                                        Icons.Filled.Visibility
                                    },
                                    contentDescription = null,
                                    tint = if (selected) ReactorCyan else HudTextSecondary,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) ReactorCyan else HudTextSecondary,
                                )
                            }
                        }
                    }
                }
            }
        } else if (attachment is PendingAttachment.Document) {
            val badgeText = attachment.fileName
                .substringAfterLast('.', "FILE")
                .uppercase()
                .take(4)

            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        color = ReactorDeepBlue,
                        border = BorderStroke(1.dp, ReactorCyan.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(46.dp),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Description,
                                contentDescription = null,
                                tint = ReactorCyan,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = ReactorCyan,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = attachment.fileName,
                            style = MaterialTheme.typography.titleSmall,
                            color = HudTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = AttachmentProcessor.formatFileSize(attachment.sizeBytes) +
                                if (attachment.pageCount != null) " • ${attachment.pageCount} pages" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = ReactorCyan,
                        )
                        if (attachment.previewSnippet.isNotBlank()) {
                            Text(
                                text = attachment.previewSnippet,
                                style = MaterialTheme.typography.bodySmall,
                                color = HudTextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    IconButton(
                        onClick = onRemove,
                        enabled = !isThinking,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("remove_attachment_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.attach_remove_desc),
                            tint = HudTextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                // One-tap Short Summary, Detailed Summary, and Key Points chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SummaryDepth.entries.forEach { depth ->
                        Surface(
                            color = HudPanelDark,
                            border = BorderStroke(1.dp, ReactorCyan.copy(alpha = 0.65f)),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .clickable(enabled = !isThinking) { onSummarizeDocument(depth) }
                                .testTag("summary_chip_${depth.name.lowercase()}"),
                        ) {
                            Text(
                                text = depth.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = ReactorCyan,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ActiveDocumentContextPill(
    document: PendingAttachment.Document?,
    isThinking: Boolean,
    onClear: () -> Unit,
    onQuickSummary: (SummaryDepth) -> Unit,
) {
    if (document == null) return

    Surface(
        color = HudPanelDark.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, ReactorElectricBlue.copy(alpha = 0.6f)),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .testTag("active_document_context_pill"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Description,
                contentDescription = null,
                tint = ReactorCyan,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Loaded: ${document.fileName} — ask questions anytime",
                style = MaterialTheme.typography.labelSmall,
                color = HudTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Surface(
                color = ReactorDeepBlue,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = !isThinking) { onQuickSummary(SummaryDepth.DETAILED) },
            ) {
                Text(
                    text = "Detail",
                    style = MaterialTheme.typography.labelSmall,
                    color = ReactorCyan,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            IconButton(
                onClick = onClear,
                modifier = Modifier.size(28.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.attach_remove_desc),
                    tint = HudTextMuted,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
fun MessageMediaPreview(
    actionType: String,
    actionPayload: String,
    actionLabel: String,
    onSaveImage: (String) -> Unit,
) {
    when (actionType) {
        ACTION_TYPE_ATTACHED_PHOTO, ACTION_TYPE_EDITED_IMAGE -> {
            val isEditedResult = actionType == ACTION_TYPE_EDITED_IMAGE
            var showFullScreen by remember { mutableStateOf(false) }

            val loadedBitmap by produceState(initialValue = null as android.graphics.Bitmap?, key1 = actionPayload) {
                value = withContext(Dispatchers.IO) {
                    AttachmentProcessor.loadLocalBitmap(actionPayload, maxDimension = 1280)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (loadedBitmap != null) {
                    val bmp = loadedBitmap!!
                    val img = remember(actionPayload, bmp) { bmp.asImageBitmap() }
                    val ratio = (bmp.width.toFloat() / bmp.height.toFloat()).coerceIn(0.65f, 1.9f)
                    Image(
                        bitmap = img,
                        contentDescription = if (isEditedResult) "AI Edited Photo" else actionLabel,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = if (isEditedResult) 280.dp else 180.dp)
                            .aspectRatio(ratio, matchHeightConstraintsFirst = false)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showFullScreen = true }
                            .testTag(if (isEditedResult) "edited_image_preview" else "uploaded_photo_preview"),
                    )

                    if (isEditedResult) {
                        Button(
                            onClick = { onSaveImage(actionPayload) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ReactorCyan,
                                contentColor = HudObsidian,
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("save_edited_image_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.attach_save_image),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }

                    if (showFullScreen) {
                        Dialog(
                            onDismissRequest = { showFullScreen = false },
                            properties = DialogProperties(usePlatformDefaultWidth = false),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.94f))
                                    .clickable { showFullScreen = false }
                                    .padding(16.dp),
                            ) {
                                Image(
                                    bitmap = img,
                                    contentDescription = "Full-screen photo preview",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .align(Alignment.Center),
                                )
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (isEditedResult) {
                                        Button(
                                            onClick = { onSaveImage(actionPayload) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = ReactorCyan,
                                                contentColor = HudObsidian,
                                            ),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Download,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(text = stringResource(R.string.attach_save_image))
                                        }
                                    }
                                    IconButton(onClick = { showFullScreen = false }) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = stringResource(R.string.action_dismiss),
                                            tint = Color.White,
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Surface(
                        color = HudPanelSurface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, HudBorderCyan.copy(alpha = 0.5f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AddPhotoAlternate,
                                contentDescription = null,
                                tint = ReactorCyan,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = actionLabel.ifBlank { "Attached Photo" },
                                style = MaterialTheme.typography.labelSmall,
                                color = HudTextSecondary,
                            )
                        }
                    }
                }
            }
        }

        ACTION_TYPE_ATTACHED_FILE -> {
            val sizeLabel = actionPayload.substringAfter('|', "")
            Surface(
                color = HudPanelSurface,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, ReactorCyan.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .testTag("uploaded_file_card"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Description,
                        contentDescription = null,
                        tint = HudAmber,
                        modifier = Modifier.size(18.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = actionLabel.ifBlank { "Uploaded Document" },
                            style = MaterialTheme.typography.labelMedium,
                            color = HudTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (sizeLabel.isNotBlank()) {
                            Text(
                                text = sizeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = HudTextSecondary,
                            )
                        }
                    }
                }
            }
        }
    }
}
