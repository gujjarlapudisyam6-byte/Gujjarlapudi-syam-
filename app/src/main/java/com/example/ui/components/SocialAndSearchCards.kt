package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.DeviceContact
import com.example.data.MessageDraftStage
import com.example.data.MessagingPlatform
import com.example.data.PendingMessageDraft
import com.example.data.PlatformSearchSection
import com.example.data.SearchPlatform
import com.example.data.SearchResultItem
import com.example.data.UniversalSearchState
import com.example.ui.theme.HudAlert
import com.example.ui.theme.HudAlertContainer
import com.example.ui.theme.HudAmber
import com.example.ui.theme.HudBorderCyan
import com.example.ui.theme.HudObsidian
import com.example.ui.theme.HudPanelDark
import com.example.ui.theme.HudPanelElevated
import com.example.ui.theme.HudPanelSurface
import com.example.ui.theme.HudSuccess
import com.example.ui.theme.HudTextMuted
import com.example.ui.theme.HudTextPrimary
import com.example.ui.theme.HudTextSecondary
import com.example.ui.theme.ReactorCyan
import com.example.ui.theme.ReactorDeepBlue
import com.example.ui.theme.ReactorElectricBlue

@Composable
fun MessageConfirmationCard(
    draft: PendingMessageDraft,
    onRequestContactsPermission: () -> Unit,
    onPickContact: () -> Unit,
    onSelectContact: (DeviceContact) -> Unit,
    onUpdateRecipient: (String) -> Unit,
    onUpdateMessageBody: (String) -> Unit,
    onProceedToConfirm: () -> Unit,
    onConfirmSend: () -> Unit,
    onCancel: () -> Unit,
) {
    val accentColor = when (draft.platform) {
        MessagingPlatform.WHATSAPP -> HudSuccess
        MessagingPlatform.INSTAGRAM -> ReactorElectricBlue
        MessagingPlatform.SNAPCHAT -> HudAmber
    }

    Surface(
        color = HudPanelDark.copy(alpha = 0.96f),
        border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.85f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .testTag("social_message_confirmation_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        color = accentColor.copy(alpha = 0.16f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.75f)),
                        modifier = Modifier.size(34.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = when (draft.platform) {
                                    MessagingPlatform.WHATSAPP -> Icons.Filled.Forum
                                    MessagingPlatform.INSTAGRAM -> Icons.Filled.CameraAlt
                                    MessagingPlatform.SNAPCHAT -> Icons.Filled.PersonSearch
                                },
                                contentDescription = draft.platform.displayName,
                                tint = accentColor,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "${draft.platform.displayName.uppercase()} // MESSAGE PREVIEW",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = accentColor,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VerifiedUser,
                                contentDescription = null,
                                tint = HudTextMuted,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = "Approval required before sending",
                                style = MaterialTheme.typography.labelSmall,
                                color = HudTextMuted,
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("cancel_social_send_icon"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Cancel message",
                        tint = HudTextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            if (!draft.infoNote.isNullOrBlank()) {
                Surface(
                    color = HudPanelElevated.copy(alpha = 0.8f),
                    border = BorderStroke(1.dp, HudBorderCyan.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = draft.infoNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = HudTextSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }

            when (draft.stage) {
                MessageDraftStage.NEEDS_CONTACTS_PERMISSION -> {
                    Text(
                        text = "DHONI needs your permission to look up \"${draft.recipientQuery.ifBlank { "your contact" }}\" in your phone contacts so we message the exact right person.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = HudTextPrimary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onRequestContactsPermission,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentColor,
                                contentColor = HudObsidian,
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("request_contacts_permission_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Contacts,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Allow Contacts", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onPickContact,
                            border = BorderStroke(1.dp, ReactorCyan),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ReactorCyan),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("pick_contact_button"),
                        ) {
                            Text("Pick Manually")
                        }
                    }
                }

                MessageDraftStage.DISAMBIGUATE_CONTACT -> {
                    Text(
                        text = "Multiple contacts match \"${draft.recipientQuery}\". Select the exact recipient:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = HudTextPrimary,
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        draft.candidateContacts.forEachIndexed { idx, contact ->
                            Surface(
                                color = HudPanelSurface,
                                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectContact(contact) }
                                    .testTag("contact_option_$idx"),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${idx + 1}. ${contact.displayName}",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = HudTextPrimary,
                                        )
                                        Text(
                                            text = contact.phoneNumber,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = HudTextSecondary,
                                        )
                                    }
                                    Text(
                                        text = "Select",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = accentColor,
                                    )
                                }
                            }
                        }
                    }
                    TextButton(
                        onClick = onPickContact,
                        modifier = Modifier.testTag("pick_contact_button"),
                    ) {
                        Icon(Icons.Filled.Contacts, contentDescription = null, tint = ReactorCyan, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Choose another contact from phone", color = ReactorCyan)
                    }
                }

                MessageDraftStage.NEEDS_RECIPIENT_DETAILS -> {
                    val isWhatsApp = draft.platform == MessagingPlatform.WHATSAPP
                    Text(
                        text = if (isWhatsApp) {
                            "Enter phone number (with country code) or pick a contact for ${draft.recipientQuery.ifBlank { "WhatsApp" }}:"
                        } else {
                            "Confirm the exact ${draft.platform.displayName} @username for ${draft.recipientQuery.ifBlank { "recipient" }}:"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = HudTextPrimary,
                    )

                    if (draft.lookupInProgress) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CircularProgressIndicator(
                                color = accentColor,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Searching public ${draft.platform.displayName} profiles…",
                                style = MaterialTheme.typography.labelSmall,
                                color = HudTextSecondary,
                            )
                        }
                    } else if (draft.suggestedProfiles.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Matching public profiles found:",
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor,
                            )
                            draft.suggestedProfiles.take(3).forEachIndexed { idx, profile ->
                                val extractedHandle = extractHandleFromProfile(profile)
                                Surface(
                                    color = HudPanelSurface,
                                    border = BorderStroke(1.dp, HudBorderCyan.copy(alpha = 0.5f)),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            if (extractedHandle.isNotBlank()) {
                                                onUpdateRecipient(extractedHandle)
                                            }
                                        }
                                        .testTag("suggested_profile_$idx"),
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                        Text(
                                            text = profile.title,
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                            color = HudTextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (extractedHandle.isNotBlank()) {
                                            Text(
                                                text = "@$extractedHandle",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = accentColor,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = draft.resolvedDestination,
                        onValueChange = onUpdateRecipient,
                        label = {
                            Text(if (isWhatsApp) "Phone number (e.g. +91 9876543210)" else "${draft.platform.displayName} @username")
                        },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accentColor,
                            unfocusedBorderColor = HudBorderCyan,
                            focusedTextColor = HudTextPrimary,
                            unfocusedTextColor = HudTextPrimary,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("social_recipient_input"),
                    )

                    OutlinedTextField(
                        value = draft.messageBody,
                        onValueChange = onUpdateMessageBody,
                        label = { Text("Message") },
                        maxLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accentColor,
                            unfocusedBorderColor = HudBorderCyan,
                            focusedTextColor = HudTextPrimary,
                            unfocusedTextColor = HudTextPrimary,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("social_message_body_input"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (isWhatsApp) {
                            OutlinedButton(
                                onClick = onPickContact,
                                border = BorderStroke(1.dp, ReactorCyan),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ReactorCyan),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("pick_contact_button"),
                            ) {
                                Icon(Icons.Filled.Contacts, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Contacts")
                            }
                        }
                        Button(
                            onClick = onProceedToConfirm,
                            enabled = draft.resolvedDestination.isNotBlank() && draft.messageBody.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentColor,
                                contentColor = HudObsidian,
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("review_social_message_button"),
                        ) {
                            Text("Preview & Confirm")
                        }
                    }
                }

                MessageDraftStage.AWAITING_MESSAGE_BODY -> {
                    RecipientSummaryBadge(
                        recipientName = draft.resolvedRecipientName.ifBlank { draft.recipientQuery },
                        destination = draft.resolvedDestination,
                        platform = draft.platform,
                        accentColor = accentColor,
                    )
                    OutlinedTextField(
                        value = draft.messageBody,
                        onValueChange = onUpdateMessageBody,
                        label = { Text("Type or speak your message…") },
                        maxLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accentColor,
                            unfocusedBorderColor = HudBorderCyan,
                            focusedTextColor = HudTextPrimary,
                            unfocusedTextColor = HudTextPrimary,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("social_message_body_input"),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onCancel,
                            border = BorderStroke(1.dp, HudBorderCyan),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = HudTextSecondary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("cancel_social_send_button"),
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = onProceedToConfirm,
                            enabled = draft.messageBody.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentColor,
                                contentColor = HudObsidian,
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("review_social_message_button"),
                        ) {
                            Text("Preview & Confirm")
                        }
                    }
                }

                MessageDraftStage.AWAITING_CONFIRMATION -> {
                    RecipientSummaryBadge(
                        recipientName = draft.resolvedRecipientName.ifBlank { draft.recipientQuery },
                        destination = draft.resolvedDestination,
                        platform = draft.platform,
                        accentColor = accentColor,
                    )

                    Surface(
                        color = HudPanelSurface,
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "MESSAGE TO SEND",
                                style = MaterialTheme.typography.labelSmall,
                                color = HudTextMuted,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = draft.messageBody,
                                style = MaterialTheme.typography.bodyLarge,
                                color = HudTextPrimary,
                            )
                        }
                    }

                    Text(
                        text = "Say “Yes” to proceed or “Cancel” to abort.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ReactorCyan,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onCancel,
                            border = BorderStroke(1.dp, HudAlert.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = HudAlert),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("cancel_social_send_button"),
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = onConfirmSend,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentColor,
                                contentColor = HudObsidian,
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("confirm_social_send_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = when (draft.platform) {
                                    MessagingPlatform.WHATSAPP -> "Confirm & Open WhatsApp"
                                    MessagingPlatform.INSTAGRAM -> "Confirm & Open Instagram"
                                    MessagingPlatform.SNAPCHAT -> "Confirm & Open Snapchat"
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecipientSummaryBadge(
    recipientName: String,
    destination: String,
    platform: MessagingPlatform,
    accentColor: Color,
) {
    Surface(
        color = HudPanelElevated.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(18.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = recipientName.ifBlank { destination },
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = HudTextPrimary,
                )
                if (destination.isNotBlank()) {
                    val formattedDest = if (platform == MessagingPlatform.WHATSAPP) {
                        destination
                    } else {
                        "@${destination.removePrefix("@")}"
                    }
                    Text(
                        text = "${platform.displayName} • $formattedDest",
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor,
                    )
                }
            }
        }
    }
}

@Composable
fun UniversalSearchResultsPanel(
    state: UniversalSearchState,
    onOpenResult: (SearchResultItem) -> Unit,
    onOpenPlatformDirect: (SearchPlatform, String) -> Unit,
    onRetrySearch: () -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedFilter by remember(state.query, state.platforms) { mutableStateOf<SearchPlatform?>(null) }

    Surface(
        color = HudPanelDark.copy(alpha = 0.95f),
        border = BorderStroke(1.dp, ReactorCyan.copy(alpha = 0.75f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .testTag("universal_search_panel"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = ReactorCyan,
                        modifier = Modifier.size(18.dp),
                    )
                    Column {
                        Text(
                            text = if (state.platforms.size > 1) {
                                "MULTI-PLATFORM SEARCH (${state.platforms.size})"
                            } else {
                                "${state.platforms.firstOrNull()?.displayName?.uppercase() ?: "WEB"} // LIVE SEARCH"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = ReactorCyan,
                        )
                        Text(
                            text = "“${state.query}”",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = HudTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("dismiss_search_panel_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close search results",
                        tint = HudTextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // Platform filter chips when searching across multiple platforms
            if (state.platforms.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PlatformFilterChip(
                        label = "All (${state.platforms.size})",
                        selected = selectedFilter == null,
                        onClick = { selectedFilter = null },
                        tag = "search_filter_all",
                    )
                    state.platforms.forEach { platform ->
                        PlatformFilterChip(
                            label = platform.displayName,
                            selected = selectedFilter == platform,
                            onClick = { selectedFilter = platform },
                            tag = "search_filter_${platform.name.lowercase()}",
                        )
                    }
                }
            }

            if (state.isLoading) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(
                        color = ReactorCyan,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "Searching ${state.platforms.joinToString(" & ") { it.displayName }} live…",
                        style = MaterialTheme.typography.bodySmall,
                        color = HudTextSecondary,
                    )
                }
            } else if (!state.errorMessage.isNullOrBlank() && state.sections.isEmpty()) {
                Surface(
                    color = HudAlertContainer,
                    border = BorderStroke(1.dp, HudAlert),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = state.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = HudTextPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = onRetrySearch,
                            modifier = Modifier.testTag("retry_universal_search_button"),
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, tint = ReactorCyan, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Retry", color = ReactorCyan)
                        }
                    }
                }
            } else {
                val visibleSections = if (selectedFilter != null) {
                    state.sections.filter { it.platform == selectedFilter }
                } else {
                    state.sections
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    visibleSections.forEachIndexed { secIdx, section ->
                        if (secIdx > 0) {
                            HorizontalDivider(color = HudBorderCyan.copy(alpha = 0.35f))
                        }
                        PlatformSearchSectionView(
                            section = section,
                            onOpenResult = onOpenResult,
                            onOpenPlatformDirect = { onOpenPlatformDirect(section.platform, section.directSearchUrl) },
                            onRetrySearch = onRetrySearch,
                        )
                    }
                }

                // Grounded Google Search Attribution
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Grounded live via Google Search",
                        style = MaterialTheme.typography.labelSmall,
                        color = HudTextMuted,
                    )
                    TextButton(
                        onClick = onRetrySearch,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.testTag("refresh_universal_search_button"),
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, tint = ReactorCyan, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Refresh", style = MaterialTheme.typography.labelSmall, color = ReactorCyan)
                    }
                }
            }
        }
    }
}

@Composable
private fun PlatformSearchSectionView(
    section: PlatformSearchSection,
    onOpenResult: (SearchResultItem) -> Unit,
    onOpenPlatformDirect: () -> Unit,
    onRetrySearch: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = section.platform.displayName.uppercase(),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = when (section.platform) {
                    SearchPlatform.YOUTUBE -> HudAlert
                    SearchPlatform.INSTAGRAM -> ReactorElectricBlue
                    SearchPlatform.SNAPCHAT -> HudAmber
                    else -> ReactorCyan
                },
            )
            OutlinedButton(
                onClick = onOpenPlatformDirect,
                border = BorderStroke(1.dp, ReactorCyan.copy(alpha = 0.7f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = ReactorCyan),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.testTag("open_platform_search_${section.platform.name.lowercase()}"),
            ) {
                Text(
                    text = "Open in ${section.platform.displayName}",
                    style = MaterialTheme.typography.labelSmall,
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                )
            }
        }

        if (!section.errorMessage.isNullOrBlank()) {
            Surface(
                color = HudAlertContainer,
                border = BorderStroke(1.dp, HudAlert.copy(alpha = 0.7f)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = section.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = HudTextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onRetrySearch) {
                        Text("Retry", color = ReactorCyan)
                    }
                }
            }
            return
        }

        if (section.summary.isNotBlank()) {
            Text(
                text = section.summary,
                style = MaterialTheme.typography.bodySmall,
                color = HudTextSecondary,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (section.items.isEmpty()) {
            Surface(
                color = HudPanelElevated.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, HudBorderCyan.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "No publicly indexed links were returned for ${section.platform.displayName}. Tap “Open in ${section.platform.displayName}” above to browse live results directly.",
                    style = MaterialTheme.typography.bodySmall,
                    color = HudTextMuted,
                    modifier = Modifier.padding(10.dp),
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                section.items.forEachIndexed { idx, item ->
                    SearchResultCard(
                        item = item,
                        index = idx,
                        onClick = { onOpenResult(item) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchResultCard(
    item: SearchResultItem,
    index: Int,
    onClick: () -> Unit,
) {
    Surface(
        color = HudPanelSurface,
        border = BorderStroke(1.dp, HudBorderCyan.copy(alpha = 0.55f)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("search_result_card_${item.platform.name.lowercase()}_$index"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Real Thumbnail (YouTube hqdefault or site favicon) with crisp platform icon backdrop
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = 64.dp, height = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ReactorDeepBlue),
            ) {
                Icon(
                    imageVector = if (item.platform == SearchPlatform.YOUTUBE) {
                        Icons.Filled.PlayCircle
                    } else {
                        Icons.Filled.Public
                    },
                    contentDescription = null,
                    tint = ReactorCyan.copy(alpha = 0.7f),
                    modifier = Modifier.size(22.dp),
                )
                if (!item.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = item.thumbnailUrl,
                        contentDescription = item.title,
                        contentScale = if (item.platform == SearchPlatform.YOUTUBE && item.thumbnailUrl.contains("ytimg")) {
                            ContentScale.Crop
                        } else {
                            ContentScale.Inside
                        },
                        modifier = Modifier.matchParentSize(),
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = HudTextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.description.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = item.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = HudTextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = item.domain,
                    style = MaterialTheme.typography.labelSmall,
                    color = ReactorCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = "Open in ${item.platform.displayName}",
                tint = ReactorCyan,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun PlatformFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
) {
    Surface(
        color = if (selected) ReactorDeepBlue else HudPanelElevated.copy(alpha = 0.8f),
        border = BorderStroke(1.dp, if (selected) ReactorCyan else HudBorderCyan.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) ReactorCyan else HudTextSecondary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

private fun extractHandleFromProfile(item: SearchResultItem): String {
    val parenHandle = Regex("\\(@([A-Za-z0-9._]{2,30})\\)").find(item.title)?.groupValues?.getOrNull(1)
    if (!parenHandle.isNullOrBlank()) return parenHandle
    val pathHandle = Regex("instagram\\.com/([A-Za-z0-9._]{2,30})", RegexOption.IGNORE_CASE)
        .find(item.url)?.groupValues?.getOrNull(1)
    if (!pathHandle.isNullOrBlank() && pathHandle.lowercase() !in setOf("p", "reel", "reels", "explore", "stories")) {
        return pathHandle
    }
    return ""
}
