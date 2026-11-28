package com.example.device

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.DeviceContact
import com.example.data.MessagingPlatform
import com.example.data.PendingMessageDraft
import com.example.data.PlatformConnectionStatus
import com.example.data.SafeUrlValidator
import com.example.data.SearchPlatform
import java.util.Locale

private const val TAG = "ContactsSocialCtrl"

data class SocialDispatchResult(
    val launched: Boolean,
    val appInstalled: Boolean,
    val summaryMessage: String,
)

object ContactsAndSocialController {

    fun hasContactsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Queries authorized device contacts using parameterized ContentResolver selection args.
     * Deduplicates by normalized phone digits and ranks exact/prefix matches first.
     */
    fun searchContactsByName(context: Context, rawNameQuery: String): List<DeviceContact> {
        if (!hasContactsPermission(context)) return emptyList()
        val query = rawNameQuery.trim()
        if (query.isEmpty()) return emptyList()

        val matches = LinkedHashMap<String, DeviceContact>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone._ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
        )
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} LIKE ?"
        val selectionArgs = arrayOf("%$query%")

        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone._ID)
                val nameCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val numCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)

                while (cursor.moveToNext() && matches.size < 12) {
                    val id = if (idCol >= 0) cursor.getString(idCol).orEmpty() else ""
                    val name = if (nameCol >= 0) cursor.getString(nameCol)?.trim().orEmpty() else ""
                    val phone = if (numCol >= 0) cursor.getString(numCol)?.trim().orEmpty() else ""
                    val normalized = normalizePhoneForWhatsApp(phone)
                    if (name.isNotBlank() && normalized.length >= 7) {
                        val dedupeKey = "${name.lowercase(Locale.US)}_$normalized"
                        if (!matches.containsKey(dedupeKey)) {
                            matches[dedupeKey] = DeviceContact(
                                id = id.ifBlank { dedupeKey },
                                displayName = name,
                                phoneNumber = phone,
                                normalizedDigits = normalized,
                            )
                        }
                    }
                }
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Contacts permission missing while searching contacts", e)
            return emptyList()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to query contacts", e)
            return emptyList()
        }

        val lowerQuery = query.lowercase(Locale.US)
        return matches.values.sortedWith(
            compareBy<DeviceContact> {
                val lowerName = it.displayName.lowercase(Locale.US)
                when {
                    lowerName == lowerQuery -> 0
                    lowerName.startsWith("$lowerQuery ") || lowerName.startsWith(lowerQuery) -> 1
                    else -> 2
                }
            }.thenBy { it.displayName.lowercase(Locale.US) }
        )
    }

    /**
     * Resolves a single contact returned by Android's zero-permission PickContact chooser.
     */
    fun resolvePickedContact(context: Context, contactUri: Uri): DeviceContact? {
        return try {
            var contactId: String? = null
            var displayName = ""

            context.contentResolver.query(
                contactUri,
                arrayOf(
                    ContactsContract.Contacts._ID,
                    ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
                ),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idIdx = cursor.getColumnIndex(ContactsContract.Contacts._ID)
                    val nameIdx = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
                    if (idIdx >= 0) contactId = cursor.getString(idIdx)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx)?.trim().orEmpty()
                }
            }

            if (contactId.isNullOrBlank()) return null

            // Note: Reading Phone table requires READ_CONTACTS; if available, fetch phone number
            var phone = ""
            if (hasContactsPermission(context)) {
                context.contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                    "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                    arrayOf(contactId),
                    null,
                )?.use { pCursor ->
                    if (pCursor.moveToFirst()) {
                        val numIdx = pCursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                        if (numIdx >= 0) phone = pCursor.getString(numIdx)?.trim().orEmpty()
                    }
                }
            }

            DeviceContact(
                id = contactId.orEmpty(),
                displayName = displayName.ifBlank { "Selected Contact" },
                phoneNumber = phone,
                normalizedDigits = normalizePhoneForWhatsApp(phone),
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to resolve picked contact URI", e)
            null
        }
    }

    fun normalizePhoneForWhatsApp(rawPhone: String): String {
        val cleaned = rawPhone.trim()
        val hasPlus = cleaned.startsWith("+")
        val digitsOnly = cleaned.filter { it.isDigit() }
        if (digitsOnly.isEmpty()) return ""
        return when {
            hasPlus -> digitsOnly
            digitsOnly.startsWith("00") && digitsOnly.length > 10 -> digitsOnly.drop(2)
            digitsOnly.length == 10 -> "91$digitsOnly" // Default India country code when local 10-digit number
            digitsOnly.length == 11 && digitsOnly.startsWith("0") -> "91${digitsOnly.drop(1)}"
            else -> digitsOnly
        }
    }

    fun findInstalledPackage(context: Context, packageNames: List<String>): String? {
        val pm = context.packageManager
        for (pkg in packageNames) {
            try {
                pm.getPackageInfo(pkg, 0)
                return pkg
            } catch (_: PackageManager.NameNotFoundException) {
                // Try next package
            } catch (_: Exception) {
                // Ignore query error
            }
        }
        return null
    }

    fun getPlatformConnectionStatuses(context: Context): List<PlatformConnectionStatus> {
        val waInstalled = findInstalledPackage(context, MessagingPlatform.WHATSAPP.packageNames) != null
        val igInstalled = findInstalledPackage(context, MessagingPlatform.INSTAGRAM.packageNames) != null
        val scInstalled = findInstalledPackage(context, MessagingPlatform.SNAPCHAT.packageNames) != null
        val ytInstalled = findInstalledPackage(context, SearchPlatform.YOUTUBE.packageNames) != null
        val fbInstalled = findInstalledPackage(context, SearchPlatform.FACEBOOK.packageNames) != null
        val xInstalled = findInstalledPackage(context, SearchPlatform.X.packageNames) != null
        val pinInstalled = findInstalledPackage(context, SearchPlatform.PINTEREST.packageNames) != null

        return listOf(
            PlatformConnectionStatus(
                name = "WhatsApp",
                isInstalled = waInstalled,
                capabilitySummary = if (waInstalled) {
                    "App installed • Official Click-to-Chat with confirmation"
                } else {
                    "Not installed • Uses official wa.me web link"
                },
            ),
            PlatformConnectionStatus(
                name = "Instagram",
                isInstalled = igInstalled,
                capabilitySummary = if (igInstalled) {
                    "App installed • Profile lookup + Direct handoff & search"
                } else {
                    "Not installed • Opens instagram.com / ig.me in browser"
                },
            ),
            PlatformConnectionStatus(
                name = "Snapchat",
                isInstalled = scInstalled,
                capabilitySummary = if (scInstalled) {
                    "App installed • Guided handoff (no 3P direct-send API)"
                } else {
                    "Not installed • Opens snapchat.com in browser"
                },
            ),
            PlatformConnectionStatus(
                name = "YouTube",
                isInstalled = ytInstalled,
                capabilitySummary = if (ytInstalled) "App installed • Live video search & direct play" else "Web search & playback",
            ),
            PlatformConnectionStatus(
                name = "Facebook",
                isInstalled = fbInstalled,
                capabilitySummary = if (fbInstalled) "App installed • Live public search & open" else "Web search & open",
            ),
            PlatformConnectionStatus(
                name = "X (Twitter)",
                isInstalled = xInstalled,
                capabilitySummary = if (xInstalled) "App installed • Live search & open" else "Web search & open",
            ),
            PlatformConnectionStatus(
                name = "Pinterest",
                isInstalled = pinInstalled,
                capabilitySummary = if (pinInstalled) "App installed • Live pins search & open" else "Web search & open",
            ),
        )
    }

    /**
     * Dispatches a user-confirmed message through officially supported platform integrations.
     * Reports the exact real platform result honestly — never claims silent delivery when
     * the platform requires the user to tap Send inside their official app.
     */
    fun dispatchConfirmedMessage(context: Context, draft: PendingMessageDraft): SocialDispatchResult {
        val message = draft.messageBody.trim()
        val recipientLabel = draft.resolvedRecipientName.ifBlank { draft.recipientQuery }.ifBlank { "recipient" }

        return when (draft.platform) {
            MessagingPlatform.WHATSAPP -> {
                val digits = normalizePhoneForWhatsApp(draft.resolvedDestination)
                if (digits.length < 7) {
                    return SocialDispatchResult(
                        launched = false,
                        appInstalled = findInstalledPackage(context, draft.platform.packageNames) != null,
                        summaryMessage = "Could not open WhatsApp: missing a valid phone number for $recipientLabel.",
                    )
                }

                val whatsappUri = Uri.parse(
                    "https://api.whatsapp.com/send?phone=$digits&text=${Uri.encode(message)}"
                )
                val installedPkg = findInstalledPackage(context, draft.platform.packageNames)

                if (installedPkg != null) {
                    val directIntent = Intent(Intent.ACTION_VIEW, whatsappUri).apply {
                        setPackage(installedPkg)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    try {
                        context.startActivity(directIntent)
                        return SocialDispatchResult(
                            launched = true,
                            appInstalled = true,
                            summaryMessage = "Opened $recipientLabel's WhatsApp chat with your message pre-filled. Tap Send inside WhatsApp to deliver it, Sir.",
                        )
                    } catch (e: Exception) {
                        Log.w(TAG, "Direct WhatsApp package intent failed, falling back to browser wa.me", e)
                    }
                }

                // Fallback to official WhatsApp Click-to-Chat URL in browser
                val fallbackIntent = Intent(Intent.ACTION_VIEW, whatsappUri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    context.startActivity(fallbackIntent)
                    SocialDispatchResult(
                        launched = true,
                        appInstalled = false,
                        summaryMessage = "WhatsApp isn't installed on this device, so I opened WhatsApp Web (wa.me) for $recipientLabel. Install WhatsApp or sign in to send your message.",
                    )
                } catch (_: ActivityNotFoundException) {
                    SocialDispatchResult(
                        launched = false,
                        appInstalled = false,
                        summaryMessage = "WhatsApp is not installed and no browser could open the WhatsApp link. Please install WhatsApp from Google Play.",
                    )
                }
            }

            MessagingPlatform.INSTAGRAM -> {
                val handle = SafeUrlValidator.sanitizeSocialHandle(
                    draft.resolvedDestination.ifBlank { draft.resolvedRecipientName.ifBlank { draft.recipientQuery } }
                )
                if (handle.isEmpty()) {
                    return SocialDispatchResult(
                        launched = false,
                        appInstalled = findInstalledPackage(context, draft.platform.packageNames) != null,
                        summaryMessage = "Please enter a valid Instagram username before opening Instagram Direct.",
                    )
                }

                if (message.isNotEmpty()) {
                    copyToClipboard(context, "DHONI Instagram Message", message)
                }

                val igDmUri = Uri.parse("https://ig.me/m/$handle")
                val installedPkg = findInstalledPackage(context, draft.platform.packageNames)

                if (installedPkg != null) {
                    val intent = Intent(Intent.ACTION_VIEW, igDmUri).apply {
                        setPackage(installedPkg)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    try {
                        context.startActivity(intent)
                        return SocialDispatchResult(
                            launched = true,
                            appInstalled = true,
                            summaryMessage = "Instagram restricts automated direct messaging for personal accounts. I copied your message to the clipboard and opened @$handle in Instagram Direct so you can paste and send it, Sir.",
                        )
                    } catch (e: Exception) {
                        Log.w(TAG, "Direct Instagram app launch failed, trying web URL", e)
                    }
                }

                val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.instagram.com/$handle/")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    context.startActivity(webIntent)
                    SocialDispatchResult(
                        launched = true,
                        appInstalled = false,
                        summaryMessage = "Instagram isn't installed on this device. I copied your message and opened @$handle's Instagram page in your browser — sign in to send your message.",
                    )
                } catch (_: ActivityNotFoundException) {
                    SocialDispatchResult(
                        launched = false,
                        appInstalled = false,
                        summaryMessage = "Could not open Instagram. Please install the official Instagram app and sign in to message @$handle.",
                    )
                }
            }

            MessagingPlatform.SNAPCHAT -> {
                val handle = SafeUrlValidator.sanitizeSocialHandle(
                    draft.resolvedDestination.ifBlank { draft.resolvedRecipientName.ifBlank { draft.recipientQuery } }
                )
                if (message.isNotEmpty()) {
                    copyToClipboard(context, "DHONI Snapchat Message", message)
                }

                val installedPkg = findInstalledPackage(context, draft.platform.packageNames)
                val snapUri = if (handle.isNotEmpty()) {
                    Uri.parse("https://www.snapchat.com/add/$handle")
                } else {
                    Uri.parse("https://www.snapchat.com")
                }

                if (installedPkg != null) {
                    val intent = Intent(Intent.ACTION_VIEW, snapUri).apply {
                        setPackage(installedPkg)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    try {
                        context.startActivity(intent)
                        return SocialDispatchResult(
                            launched = true,
                            appInstalled = true,
                            summaryMessage = "Snapchat does not provide an official direct-send API for third-party apps. I copied your message to the clipboard and opened Snapchat for ${if (handle.isNotEmpty()) "@$handle" else recipientLabel} so you can paste and send it.",
                        )
                    } catch (_: Exception) {
                        val launchIntent = context.packageManager.getLaunchIntentForPackage(installedPkg)
                        if (launchIntent != null) {
                            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(launchIntent)
                            return SocialDispatchResult(
                                launched = true,
                                appInstalled = true,
                                summaryMessage = "Snapchat does not support automated sending from third-party apps. I copied your message and opened Snapchat so you can send it to $recipientLabel.",
                            )
                        }
                    }
                }

                val webIntent = Intent(Intent.ACTION_VIEW, snapUri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    context.startActivity(webIntent)
                    SocialDispatchResult(
                        launched = true,
                        appInstalled = false,
                        summaryMessage = "Snapchat isn't installed and doesn't support third-party direct sending. I copied your message and opened Snapchat in your browser.",
                    )
                } catch (_: ActivityNotFoundException) {
                    SocialDispatchResult(
                        launched = false,
                        appInstalled = false,
                        summaryMessage = "Snapchat is not installed on this device. Please install Snapchat from Google Play to message $recipientLabel.",
                    )
                }
            }
        }
    }

    fun openPlatformAppOrUrl(
        context: Context,
        url: String,
        preferredPlatform: SearchPlatform? = null,
    ): ActionExecutionResult {
        if (!SafeUrlValidator.isSafeExternalUrl(url)) {
            return ActionExecutionResult(
                success = false,
                message = "Blocked unsafe link. Only verified web links can be opened.",
            )
        }

        val uri = Uri.parse(url)
        val installedPkg = preferredPlatform?.let { findInstalledPackage(context, it.packageNames) }

        // Only force-target a native package if the URL host belongs to that platform
        val host = SafeUrlValidator.extractHost(url)
        val matchesPlatformHost = preferredPlatform?.siteDomain?.let { domain ->
            host.equals(domain, ignoreCase = true) || host.endsWith(".$domain", ignoreCase = true) ||
                (preferredPlatform == SearchPlatform.YOUTUBE && host.equals("youtu.be", ignoreCase = true)) ||
                (preferredPlatform == SearchPlatform.X && (host.equals("twitter.com", ignoreCase = true) || host.endsWith(".twitter.com", ignoreCase = true)))
        } ?: false

        if (installedPkg != null && matchesPlatformHost) {
            try {
                val appIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                    setPackage(installedPkg)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(appIntent)
                return ActionExecutionResult(
                    success = true,
                    message = "Opened in ${preferredPlatform?.displayName ?: "App"}",
                )
            } catch (_: Exception) {
                // Fall back to default browser
            }
        }

        return try {
            val viewIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(viewIntent)
            ActionExecutionResult(
                success = true,
                message = "Opened ${preferredPlatform?.displayName ?: "link"}",
            )
        } catch (_: ActivityNotFoundException) {
            ActionExecutionResult(
                success = false,
                message = "No compatible app or browser found to open this link.",
            )
        } catch (e: Exception) {
            ActionExecutionResult(
                success = false,
                message = "Failed to open link: ${e.localizedMessage ?: "system error"}",
            )
        }
    }

    fun openSocialApp(context: Context, platformName: String, fallbackUrl: String, packages: List<String>): ActionExecutionResult {
        val installedPkg = findInstalledPackage(context, packages)
        if (installedPkg != null) {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(installedPkg)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                return try {
                    context.startActivity(launchIntent)
                    ActionExecutionResult(success = true, message = "Opened $platformName")
                } catch (_: Exception) {
                    openPlatformAppOrUrl(context, fallbackUrl)
                }
            }
        }
        return openPlatformAppOrUrl(context, fallbackUrl)
    }

    private fun copyToClipboard(context: Context, label: String, text: String) {
        try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        } catch (e: Exception) {
            Log.w(TAG, "Clipboard copy skipped: ${e.message}")
        }
    }
}
