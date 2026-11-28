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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.DeviceAction
import com.example.data.onGoogleSignInClicked
import com.example.device.ContactsAndSocialController
import com.example.ui.components.OfflineStatusIndicator
import com.example.ui.components.hudBracketBorder
import com.example.ui.theme.HudAlert
import com.example.ui.theme.HudAlertContainer
import com.example.ui.theme.HudBorderCyan
import com.example.ui.theme.HudObsidian
import com.example.ui.theme.HudPanelDark
import com.example.ui.theme.HudSuccess
import com.example.ui.theme.HudTextMuted
import com.example.ui.theme.HudTextPrimary
import com.example.ui.theme.HudTextSecondary
import com.example.ui.theme.ReactorCyan
import com.example.ui.theme.TeluguFontFamily
import com.example.ui.theme.containsTeluguScript

private data class TacticalAppItem(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val action: DeviceAction,
)

@Composable
fun SystemsHubScreen(
    isOnline: Boolean,
    isGuest: Boolean,
    operatorName: String,
    operatorEmail: String,
    onExecuteAction: (DeviceAction) -> Unit,
    onRunVoiceCommand: (String) -> Unit,
    onSignInSuccess: () -> Unit,
    onSignOut: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isSigningIn by remember { mutableStateOf(false) }
    var signInError by remember { mutableStateOf<String?>(null) }
    val integrations = remember {
        listOf(
            TacticalAppItem(
                title = "YouTube",
                subtitle = "Media Hub",
                icon = Icons.Filled.PlayCircleOutline,
                action = DeviceAction("YOUTUBE", "home", "Open YouTube"),
            ),
            TacticalAppItem(
                title = "Maps",
                subtitle = "GPS Nav",
                icon = Icons.Filled.Explore,
                action = DeviceAction("MAPS", "Hyderabad", "Open Google Maps"),
            ),
            TacticalAppItem(
                title = "Alarm",
                subtitle = "06:30 AM",
                icon = Icons.Filled.Alarm,
                action = DeviceAction("ALARM", "06:30:DHONI Wakeup", "Set 6:30 AM Alarm"),
            ),
            TacticalAppItem(
                title = "Timer",
                subtitle = "5 Min Focus",
                icon = Icons.Filled.Timer,
                action = DeviceAction("TIMER", "300:Focus Session", "Start 5 Min Timer"),
            ),
            TacticalAppItem(
                title = "Web Search",
                subtitle = "Google Intel",
                icon = Icons.Filled.Search,
                action = DeviceAction("SEARCH", "latest technology news", "Open Google Search"),
            ),
            TacticalAppItem(
                title = "Dialer",
                subtitle = "Voice Comms",
                icon = Icons.Filled.Phone,
                action = DeviceAction("DIAL", "", "Open Phone Dialer"),
            ),
            TacticalAppItem(
                title = "Camera",
                subtitle = "Optical Feed",
                icon = Icons.Filled.CameraAlt,
                action = DeviceAction("CAMERA", "photo", "Launch Camera"),
            ),
            TacticalAppItem(
                title = "Calendar",
                subtitle = "Schedule",
                icon = Icons.Filled.CalendarMonth,
                action = DeviceAction("CALENDAR", "open", "Open Calendar"),
            ),
            TacticalAppItem(
                title = "Email",
                subtitle = "Dispatch",
                icon = Icons.Filled.Email,
                action = DeviceAction("EMAIL", "|Briefing from DHONI AI", "Compose Email"),
            ),
            TacticalAppItem(
                title = "Settings",
                subtitle = "Android OS",
                icon = Icons.Filled.Settings,
                action = DeviceAction("SETTINGS", "main", "Open Device Settings"),
            ),
        )
    }

    val platformStatuses = remember(context) {
        ContactsAndSocialController.getPlatformConnectionStatuses(context)
    }
    val hasContactsPermission = remember(context) {
        ContactsAndSocialController.hasContactsPermission(context)
    }

    val bilingualCommands = remember {
        listOf(
            "Dhoni, send a WhatsApp message to Rahul saying I will come tomorrow." to "WhatsApp • Confirm",
            "Dhoni, send an Instagram message to Rahul." to "Instagram • DM",
            "Dhoni, send a Snapchat message to Rahul." to "Snapchat • Guided",
            "Dhoni, search for MS Dhoni videos on YouTube and Instagram." to "Multi-Search",
            "Dhoni, search for Royal Enfield GT 650 videos on YouTube." to "YouTube • Live",
            "Dhoni, search for funny Telugu memes on Instagram." to "Instagram • Live",
            "ధోనీ, రాహుల్ కి వాట్సాప్ మెసేజ్ పంపు రేపు వస్తాను అని" to "తెలుగు • WhatsApp",
            "धोनी, राहुल को व्हाट्सएप मैसेज भेजो मैं कल आऊंगा" to "हिन्दी • WhatsApp",
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(top = 10.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.systems_header),
                        style = MaterialTheme.typography.headlineSmall,
                        color = HudTextPrimary,
                    )
                    Text(
                        text = stringResource(R.string.systems_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = HudTextSecondary,
                    )
                }
                OfflineStatusIndicator(isOnline = isOnline)
            }

            // Tactical Android App Integrations Grid (2 columns)
            Text(
                text = stringResource(R.string.systems_quick_launch),
                style = MaterialTheme.typography.titleSmall,
                color = ReactorCyan,
            )

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                integrations.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        rowItems.forEach { item ->
                            Surface(
                                color = HudPanelDark.copy(alpha = 0.9f),
                                border = BorderStroke(1.dp, HudBorderCyan.copy(alpha = 0.65f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onExecuteAction(item.action) }
                                    .testTag("system_tile_${item.action.type.lowercase()}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = item.title,
                                        tint = ReactorCyan,
                                        modifier = Modifier.size(24.dp),
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = HudTextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = item.subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = HudTextSecondary,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // Bilingual Voice Commands Interactive Triggers
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Translate,
                    contentDescription = null,
                    tint = ReactorCyan,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.systems_bilingual_commands),
                    style = MaterialTheme.typography.titleSmall,
                    color = ReactorCyan,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                bilingualCommands.forEachIndexed { idx, (command, tag) ->
                    val isTelugu = containsTeluguScript(command)
                    Surface(
                        color = HudPanelDark.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, HudBorderCyan.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onRunVoiceCommand(command) }
                            .testTag("bilingual_cmd_$idx"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = command,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = if (isTelugu) {
                                        TeluguFontFamily
                                    } else {
                                        MaterialTheme.typography.bodyMedium.fontFamily
                                    }
                                ),
                                color = HudTextPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = ReactorCyan,
                            )
                        }
                    }
                }
            }

            // Connected Social & Search Platforms Telemetry Panel
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .hudBracketBorder()
                    .padding(14.dp)
                    .testTag("social_platforms_status_card"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = ReactorCyan,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "SOCIAL & UNIVERSAL SEARCH INTEGRATIONS",
                        style = MaterialTheme.typography.titleSmall,
                        color = ReactorCyan,
                    )
                }
                TelemetryRow(
                    "Contacts Access",
                    if (hasContactsPermission) "Authorized (Device Contacts)" else "Prompt on demand / Manual Picker",
                )
                platformStatuses.forEach { status ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = status.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = HudTextPrimary,
                            )
                            Text(
                                text = if (status.isInstalled) "APP READY" else "WEB FALLBACK",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (status.isInstalled) HudSuccess else ReactorCyan,
                            )
                        }
                        Text(
                            text = status.capabilitySummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = HudTextMuted,
                        )
                    }
                }
            }

            // Security & API Handling Telemetry Panel
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .hudBracketBorder()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = HudSuccess,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.systems_security_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = HudSuccess,
                    )
                }
                TelemetryRow("AI Engine", "Gemini 3.8 Flash + Google Search Grounding")
                TelemetryRow("Messaging Guard", "Contact Verify + Mandatory Confirmation")
                TelemetryRow("Account Safety", "Never requests passwords or OTPs")
                TelemetryRow(
                    "Memory Storage",
                    if (isGuest) "Local On-Device Storage (Guest Mode)" else "Firestore Per-User Zero-Trust Rules",
                )
                TelemetryRow("Voice Engine", "EN/TE/HI STT • Male TTS • \"Dhoni\" Wake Word")
            }

            // Operator Profile / Optional Guest Sign-In
            Surface(
                color = HudPanelDark.copy(alpha = 0.9f),
                border = BorderStroke(1.dp, HudBorderCyan.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = ReactorCyan,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.systems_account_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = ReactorCyan,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    if (isGuest) {
                        Text(
                            text = stringResource(R.string.systems_guest_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = HudTextPrimary,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.systems_guest_copy),
                            style = MaterialTheme.typography.bodySmall,
                            color = HudTextSecondary,
                        )
                        if (signInError != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                color = HudAlertContainer,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, HudAlert.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = signInError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = HudTextPrimary,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = {
                                signInError = null
                                isSigningIn = true
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = {
                                        isSigningIn = false
                                        onSignInSuccess()
                                    },
                                    onAuthError = { msg ->
                                        isSigningIn = false
                                        signInError = msg
                                    },
                                    scope = scope,
                                    onAuthCancelled = {
                                        isSigningIn = false
                                    },
                                )
                            },
                            enabled = !isSigningIn,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ReactorCyan,
                                contentColor = HudObsidian,
                                disabledContainerColor = HudBorderCyan.copy(alpha = 0.45f),
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_google_sign_in_button"),
                        ) {
                            if (isSigningIn) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = HudObsidian,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.auth_authenticating),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.VerifiedUser,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.auth_sign_in_google),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    } else {
                        Text(
                            text = operatorName.ifBlank { "Sir" },
                            style = MaterialTheme.typography.titleMedium,
                            color = HudTextPrimary,
                        )
                        if (operatorEmail.isNotBlank()) {
                            Text(
                                text = operatorEmail,
                                style = MaterialTheme.typography.bodySmall,
                                color = HudTextSecondary,
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = onSignOut,
                            border = BorderStroke(1.dp, HudAlert.copy(alpha = 0.8f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = HudAlert),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sign_out_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.systems_sign_out),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = HudTextMuted,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = HudTextPrimary,
        )
    }
}
