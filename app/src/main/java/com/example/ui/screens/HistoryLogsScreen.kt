package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ChatSession
import com.example.ui.components.OfflineStatusIndicator
import com.example.ui.theme.HudAlert
import com.example.ui.theme.HudBorderCyan
import com.example.ui.theme.HudObsidian
import com.example.ui.theme.HudPanelDark
import com.example.ui.theme.HudPanelElevated
import com.example.ui.theme.HudTextMuted
import com.example.ui.theme.HudTextPrimary
import com.example.ui.theme.HudTextSecondary
import com.example.ui.theme.ReactorCyan
import com.example.ui.theme.ReactorDeepBlue
import com.example.ui.theme.TeluguFontFamily
import com.example.ui.theme.containsTeluguScript
import com.example.viewmodel.DataState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryLogsScreen(
    isOnline: Boolean,
    isGuest: Boolean,
    sessionsState: DataState<List<ChatSession>>,
    activeSessionId: String?,
    onSelectSession: (String) -> Unit,
    onCreateNewSession: () -> Unit,
    onRenameSession: (String, String) -> Unit,
    onDeleteSession: (String) -> Unit,
) {
    var searchQuery by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<ChatSession?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<ChatSession?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .padding(top = 10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.logs_header),
                        style = MaterialTheme.typography.headlineSmall,
                        color = HudTextPrimary,
                    )
                    Text(
                        text = stringResource(
                            if (isGuest) R.string.logs_subtitle_guest else R.string.logs_subtitle
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = HudTextSecondary,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    OfflineStatusIndicator(isOnline = isOnline)

                    Button(
                        onClick = onCreateNewSession,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ReactorCyan,
                            contentColor = HudObsidian,
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("logs_new_session_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.logs_new_mission),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        text = stringResource(R.string.logs_search_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = HudTextMuted,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = ReactorCyan,
                    )
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = HudTextPrimary),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ReactorCyan,
                    unfocusedBorderColor = HudBorderCyan,
                    focusedContainerColor = HudPanelDark,
                    unfocusedContainerColor = HudPanelDark.copy(alpha = 0.8f),
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("logs_search_input"),
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Box(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .weight(1f)
                .fillMaxWidth(),
        ) {
            when (sessionsState) {
                is DataState.Loading -> {
                    CircularProgressIndicator(
                        color = ReactorCyan,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                is DataState.Error -> {
                    Surface(
                        color = HudPanelDark,
                        border = BorderStroke(1.dp, HudAlert),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter),
                    ) {
                        Text(
                            text = sessionsState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = HudTextPrimary,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }

                is DataState.Success -> {
                    val filtered = remember(sessionsState.data, searchQuery) {
                        val q = searchQuery.trim().lowercase()
                        if (q.isEmpty()) {
                            sessionsState.data
                        } else {
                            sessionsState.data.filter {
                                it.title.lowercase().contains(q) ||
                                    it.lastMessagePreview.lowercase().contains(q)
                            }
                        }
                    }

                    if (filtered.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ChatBubbleOutline,
                                contentDescription = null,
                                tint = ReactorCyan.copy(alpha = 0.6f),
                                modifier = Modifier.size(48.dp),
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.logs_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = HudTextPrimary,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.logs_empty_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = HudTextSecondary,
                                textAlign = TextAlign.Center,
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(
                                items = filtered,
                                key = { it.id },
                            ) { session ->
                                SessionLogCard(
                                    session = session,
                                    isActive = session.id == activeSessionId,
                                    onClick = { onSelectSession(session.id) },
                                    onRenameClick = {
                                        renameTarget = session
                                        renameText = session.title
                                    },
                                    onDeleteClick = { deleteTarget = session },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = HudPanelElevated,
            title = {
                Text(
                    text = stringResource(R.string.logs_rename_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = HudTextPrimary,
                )
            },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it.take(120) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = HudTextPrimary),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ReactorCyan,
                        unfocusedBorderColor = HudBorderCyan,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRenameSession(target.id, renameText)
                        renameTarget = null
                    },
                ) {
                    Text(stringResource(R.string.action_save), color = ReactorCyan)
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(stringResource(R.string.action_cancel), color = HudTextSecondary)
                }
            },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = HudPanelElevated,
            title = {
                Text(
                    text = stringResource(R.string.logs_delete_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = HudTextPrimary,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.logs_delete_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = HudTextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSession(target.id)
                        deleteTarget = null
                    },
                ) {
                    Text(stringResource(R.string.action_delete), color = HudAlert)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.action_cancel), color = HudTextSecondary)
                }
            },
        )
    }
}

@Composable
private fun SessionLogCard(
    session: ChatSession,
    isActive: Boolean,
    onClick: () -> Unit,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val updatedDate = remember(session.updatedAt, session.createdAt) {
        val ts = session.updatedAt ?: session.createdAt
        if (ts != null) {
            SimpleDateFormat("MMM d • HH:mm", Locale.getDefault()).format(Date(ts.toDate().time))
        } else {
            "Just now"
        }
    }

    Surface(
        color = if (isActive) ReactorDeepBlue.copy(alpha = 0.45f) else HudPanelDark.copy(alpha = 0.9f),
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) ReactorCyan else HudBorderCyan.copy(alpha = 0.6f),
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("session_card_${session.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = session.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = if (containsTeluguScript(session.title)) {
                                TeluguFontFamily
                            } else {
                                MaterialTheme.typography.titleMedium.fontFamily
                            }
                        ),
                        color = HudTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isActive) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "ACTIVE",
                            style = MaterialTheme.typography.labelSmall,
                            color = ReactorCyan,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = session.lastMessagePreview.ifBlank { "Tap to resume conversation" },
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = if (containsTeluguScript(session.lastMessagePreview)) {
                            TeluguFontFamily
                        } else {
                            MaterialTheme.typography.bodySmall.fontFamily
                        }
                    ),
                    color = HudTextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "$updatedDate  •  ${session.messageCount} msgs  •  ${session.language}",
                    style = MaterialTheme.typography.labelSmall,
                    color = HudTextMuted,
                )
            }

            IconButton(onClick = onRenameClick) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = stringResource(R.string.logs_rename_title),
                    tint = HudTextSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }

            IconButton(onClick = onDeleteClick) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = stringResource(R.string.action_delete),
                    tint = HudAlert.copy(alpha = 0.85f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
