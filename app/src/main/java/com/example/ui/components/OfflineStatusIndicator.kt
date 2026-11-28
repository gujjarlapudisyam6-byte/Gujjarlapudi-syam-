package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.HudAmber
import com.example.ui.theme.HudPanelDark
import com.example.ui.theme.HudPanelElevated
import com.example.ui.theme.HudTextPrimary
import com.example.ui.theme.HudTextSecondary

@Composable
fun OfflineStatusIndicator(
    isOnline: Boolean,
    modifier: Modifier = Modifier,
) {
    var showDetails by remember { mutableStateOf(false) }

    AnimatedVisibility(
        visible = !isOnline,
        enter = fadeIn() + scaleIn(initialScale = 0.8f),
        exit = fadeOut() + scaleOut(targetScale = 0.8f),
        modifier = modifier,
    ) {
        Box {
            IconButton(
                onClick = { showDetails = !showDetails },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("offline_status_indicator"),
            ) {
                Surface(
                    color = HudPanelDark.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, HudAmber.copy(alpha = 0.75f)),
                    shape = CircleShape,
                ) {
                    Box(
                        modifier = Modifier.padding(6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudOff,
                            contentDescription = stringResource(R.string.offline_indicator_desc),
                            tint = HudAmber,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            DropdownMenu(
                expanded = showDetails,
                onDismissRequest = { showDetails = false },
                containerColor = HudPanelElevated,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, HudAmber.copy(alpha = 0.65f)),
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 260.dp)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.CloudOff,
                            contentDescription = null,
                            tint = HudAmber,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.status_offline),
                            style = MaterialTheme.typography.labelMedium,
                            color = HudAmber,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.offline_limited_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = HudTextSecondary,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Tap outside to dismiss",
                        style = MaterialTheme.typography.labelSmall,
                        color = HudTextPrimary.copy(alpha = 0.45f),
                    )
                }
            }
        }
    }
}
