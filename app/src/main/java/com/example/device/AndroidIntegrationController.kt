package com.example.device

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import com.example.data.DeviceAction

data class ActionExecutionResult(
    val success: Boolean,
    val message: String,
)

object AndroidIntegrationController {

    fun executeAction(context: Context, action: DeviceAction): ActionExecutionResult {
        return try {
            val intent: Intent = when (action.type.uppercase()) {
                "YOUTUBE" -> {
                    val query = action.payload.trim()
                    val url = if (query.isBlank() || query.equals("home", ignoreCase = true)) {
                        "https://www.youtube.com"
                    } else {
                        "https://www.youtube.com/results?search_query=${Uri.encode(query)}"
                    }
                    Intent(Intent.ACTION_VIEW, Uri.parse(url))
                }

                "SEARCH" -> {
                    val query = action.payload.trim().ifBlank { "latest news" }
                    Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}")
                    )
                }

                "MAPS" -> {
                    val location = action.payload.trim().ifBlank { "nearby" }
                    val geoUri = Uri.parse("geo:0,0?q=${Uri.encode(location)}")
                    Intent(Intent.ACTION_VIEW, geoUri)
                }

                "ALARM" -> {
                    val parts = action.payload.split(":")
                    val hour = parts.getOrNull(0)?.trim()?.toIntOrNull()?.coerceIn(0, 23) ?: 7
                    val minute = parts.getOrNull(1)?.trim()?.toIntOrNull()?.coerceIn(0, 59) ?: 0
                    val label = parts.drop(2).joinToString(":").trim().ifBlank { "DHONI AI Alarm" }
                    Intent(AlarmClock.ACTION_SET_ALARM).apply {
                        putExtra(AlarmClock.EXTRA_HOUR, hour)
                        putExtra(AlarmClock.EXTRA_MINUTES, minute)
                        putExtra(AlarmClock.EXTRA_MESSAGE, label)
                        putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                    }
                }

                "TIMER" -> {
                    val parts = action.payload.split(":")
                    val seconds = parts.getOrNull(0)?.trim()?.toIntOrNull()?.coerceIn(5, 86400) ?: 300
                    val label = parts.drop(1).joinToString(":").trim().ifBlank { "DHONI AI Timer" }
                    Intent(AlarmClock.ACTION_SET_TIMER).apply {
                        putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                        putExtra(AlarmClock.EXTRA_MESSAGE, label)
                        putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                    }
                }

                "DIAL" -> {
                    val digits = action.payload.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
                    Intent(Intent.ACTION_DIAL, Uri.parse("tel:$digits"))
                }

                "EMAIL" -> {
                    val parts = action.payload.split("|")
                    val recipient = parts.getOrNull(0)?.trim().orEmpty()
                    val subject = parts.getOrNull(1)?.trim().orEmpty()
                    Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$recipient")).apply {
                        if (subject.isNotBlank()) {
                            putExtra(Intent.EXTRA_SUBJECT, subject)
                        }
                    }
                }

                "CAMERA" -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)

                "CALENDAR" -> Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build())

                "SETTINGS" -> {
                    val target = when (action.payload.trim().lowercase()) {
                        "wifi", "wi-fi" -> Settings.ACTION_WIFI_SETTINGS
                        "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
                        "sound", "audio" -> Settings.ACTION_SOUND_SETTINGS
                        "display" -> Settings.ACTION_DISPLAY_SETTINGS
                        else -> Settings.ACTION_SETTINGS
                    }
                    Intent(target)
                }

                "URL" -> {
                    val rawUrl = action.payload.trim()
                    val safeUrl = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
                        rawUrl
                    } else {
                        "https://$rawUrl"
                    }
                    if (!com.example.data.SafeUrlValidator.isSafeExternalUrl(safeUrl)) {
                        return ActionExecutionResult(
                            success = false,
                            message = "Blocked unsafe link URL.",
                        )
                    }
                    Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl))
                }

                else -> {
                    return ActionExecutionResult(
                        success = false,
                        message = "Unsupported Android integration: ${action.type}"
                    )
                }
            }

            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            ActionExecutionResult(
                success = true,
                message = "Executed: ${action.label}"
            )
        } catch (_: ActivityNotFoundException) {
            if (action.type.equals("MAPS", ignoreCase = true)) {
                return executeAction(
                    context,
                    DeviceAction(
                        type = "URL",
                        payload = "https://maps.google.com/?q=${Uri.encode(action.payload)}",
                        label = action.label
                    )
                )
            }
            ActionExecutionResult(
                success = false,
                message = "No compatible Android app found for ${action.label}."
            )
        } catch (e: Exception) {
            ActionExecutionResult(
                success = false,
                message = "Could not launch ${action.label}: ${e.localizedMessage ?: "system error"}"
            )
        }
    }
}
