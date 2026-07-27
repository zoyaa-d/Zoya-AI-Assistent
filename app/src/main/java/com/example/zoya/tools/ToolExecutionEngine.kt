package com.example.zoya.tools

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.zoya.model.ContactInfo
import com.example.zoya.model.ToolCallLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

class ToolExecutionEngine(private val context: Context) {

    /**
     * Executes tool calls requested by Gemini AI or Offline Processor
     */
    suspend fun executeTool(name: String, args: Map<String, String>): ToolCallResult = withContext(Dispatchers.IO) {
        try {
            when (name) {
                "openApp" -> {
                    val pkg = args["packageName"] ?: args["appName"] ?: ""
                    openApp(pkg)
                }
                "searchAndCallContact" -> {
                    val contactName = args["contactName"] ?: args["name"] ?: ""
                    searchAndCallContact(contactName)
                }
                "sendWhatsAppMessage" -> {
                    val contactName = args["contactName"] ?: args["name"] ?: ""
                    val message = args["message"] ?: args["text"] ?: ""
                    sendWhatsAppMessage(contactName, message)
                }
                "sendGmail" -> {
                    val recipient = args["recipientEmail"] ?: args["to"] ?: ""
                    val subject = args["subject"] ?: "Hello from Zoya"
                    val body = args["body"] ?: args["message"] ?: ""
                    sendGmail(recipient, subject, body)
                }
                "sendSMS" -> {
                    val contactName = args["contactName"] ?: args["name"] ?: ""
                    val message = args["message"] ?: args["text"] ?: ""
                    sendSMS(contactName, message)
                }
                "toggleFlashlight" -> {
                    val enable = args["enable"]?.toBoolean() ?: true
                    toggleFlashlight(enable)
                }
                "getBatteryStatus" -> {
                    getBatteryStatus()
                }
                "setAlarm" -> {
                    val hour = args["hour"]?.toIntOrNull() ?: 7
                    val minute = args["minute"]?.toIntOrNull() ?: 0
                    setAlarm(hour, minute)
                }
                "setTimer" -> {
                    val seconds = args["seconds"]?.toIntOrNull() ?: 300
                    setTimer(seconds)
                }
                "adjustVolume" -> {
                    val action = args["action"] ?: "UP"
                    adjustVolume(action)
                }
                "adjustBrightness" -> {
                    val action = args["action"] ?: "UP"
                    adjustBrightness(action)
                }
                "openWifiSettings" -> {
                    openSettingsScreen(Settings.ACTION_WIFI_SETTINGS, "Wi-Fi Settings")
                }
                "openBluetoothSettings" -> {
                    openSettingsScreen(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth Settings")
                }
                else -> {
                    ToolCallResult(
                        success = false,
                        message = "Unknown tool requested: $name",
                        sassyPrompt = "Honey, I don't know how to do '$name' yet. Stick to what I'm good at!"
                    )
                }
            }
        } catch (e: Exception) {
            ToolCallResult(
                success = false,
                message = "Error executing $name: ${e.message}",
                sassyPrompt = "Oops, something went sideways trying to run $name. Try asking nicely again!"
            )
        }
    }

    private fun openApp(query: String): ToolCallResult {
        if (query.isBlank()) {
            return ToolCallResult(false, "App name is required", "Tell me which app you want to open, babe.")
        }

        val pm = context.packageManager
        var launchIntent = pm.getLaunchIntentForPackage(query)

        if (launchIntent == null) {
            val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val apps = pm.queryIntentActivities(mainIntent, 0)
            val matchedApp = apps.find { resolveInfo ->
                val label = resolveInfo.loadLabel(pm).toString().lowercase()
                val pkgName = resolveInfo.activityInfo.packageName.lowercase()
                label.contains(query.lowercase()) || pkgName.contains(query.lowercase())
            }

            if (matchedApp != null) {
                launchIntent = pm.getLaunchIntentForPackage(matchedApp.activityInfo.packageName)
            }
        }

        return if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            ToolCallResult(
                success = true,
                message = "Opened application: $query",
                sassyPrompt = "Opening $query for you! Don't spend all day on it~"
            )
        } else {
            val commonPackage = when (query.lowercase()) {
                "youtube" -> "com.google.android.youtube"
                "instagram" -> "com.instagram.android"
                "whatsapp" -> "com.whatsapp"
                "calculator" -> "com.google.android.calculator"
                "chrome" -> "com.android.chrome"
                "camera" -> "com.google.android.GoogleCamera"
                "settings" -> "com.android.settings"
                "gmail" -> "com.google.android.gm"
                else -> null
            }

            if (commonPackage != null) {
                val intent = pm.getLaunchIntentForPackage(commonPackage)
                if (intent != null) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    return ToolCallResult(
                        success = true,
                        message = "Opened $query",
                        sassyPrompt = "Launching $query right away, darling!"
                    )
                }
            }

            ToolCallResult(
                success = false,
                message = "Could not find app matching '$query'",
                sassyPrompt = "I couldn't find '$query' on your device. Did you actually install it, or are you teasing me?"
            )
        }
    }

    private fun searchAndCallContact(contactName: String): ToolCallResult {
        if (contactName.isBlank()) {
            return ToolCallResult(false, "Contact name required", "Who am I supposed to call? Give me a name!")
        }

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return ToolCallResult(
                success = false,
                message = "READ_CONTACTS permission missing",
                sassyPrompt = "Hold up! You haven't granted me permission to read your contacts yet. Give me access in settings!",
                permissionRequired = Manifest.permission.READ_CONTACTS
            )
        }

        val contact = findContactByName(contactName)
        if (contact == null || contact.phoneNumber.isBlank()) {
            return ToolCallResult(
                success = false,
                message = "Contact '$contactName' not found or has no phone number",
                sassyPrompt = "Couldn't find any phone number for '$contactName' in your address book. Double check the spelling!"
            )
        }

        val hasCallPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        val action = if (hasCallPermission) Intent.ACTION_CALL else Intent.ACTION_DIAL
        val callIntent = Intent(action, Uri.parse("tel:${contact.phoneNumber}")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        context.startActivity(callIntent)

        val modeText = if (hasCallPermission) "Calling" else "Opening dialer for"
        return ToolCallResult(
            success = true,
            message = "$modeText ${contact.name} (${contact.phoneNumber})",
            sassyPrompt = "$modeText ${contact.name} right now. Don't say anything embarrassing!"
        )
    }

    private fun sendSMS(contactName: String, message: String): ToolCallResult {
        val phone = if (contactName.matches(Regex("^[0-9+ ]+$"))) {
            contactName
        } else {
            val contact = findContactByName(contactName)
            contact?.phoneNumber ?: ""
        }

        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("smsto:${phone.ifBlank { "" }}")
            putExtra("sms_body", message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return try {
            context.startActivity(intent)
            ToolCallResult(
                success = true,
                message = "Prepared SMS for $contactName",
                sassyPrompt = "Drafted SMS for $contactName! Send it whenever you're ready, handsome!"
            )
        } catch (e: Exception) {
            ToolCallResult(
                success = false,
                message = "Could not open SMS composer: ${e.message}",
                sassyPrompt = "Couldn't launch SMS composer on your device."
            )
        }
    }

    private fun sendWhatsAppMessage(contactName: String, message: String): ToolCallResult {
        val phone = if (contactName.matches(Regex("^[0-9+ ]+$"))) {
            contactName.replace(" ", "")
        } else {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                return ToolCallResult(
                    success = false,
                    message = "READ_CONTACTS permission missing",
                    sassyPrompt = "Babe, I need Contacts permission to look up $contactName's WhatsApp number!",
                    permissionRequired = Manifest.permission.READ_CONTACTS
                )
            }
            val contact = findContactByName(contactName)
            contact?.phoneNumber?.replace(Regex("[^0-9+]"), "") ?: ""
        }

        val encodedMsg = URLEncoder.encode(message, StandardCharsets.UTF_8.toString())
        val uri = if (phone.isNotBlank()) {
            Uri.parse("https://api.whatsapp.com/send?phone=$phone&text=$encodedMsg")
        } else {
            Uri.parse("https://api.whatsapp.com/send?text=$encodedMsg")
        }

        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.whatsapp")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return try {
            context.startActivity(intent)
            ToolCallResult(
                success = true,
                message = "Opened WhatsApp message for $contactName",
                sassyPrompt = "Drafted that WhatsApp message for $contactName! Hit send when you're ready~"
            )
        } catch (e: Exception) {
            val fallbackIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(fallbackIntent)
                ToolCallResult(
                    success = true,
                    message = "Opened browser/chat link for WhatsApp",
                    sassyPrompt = "Opened WhatsApp link for you, handsome!"
                )
            } catch (e2: Exception) {
                ToolCallResult(
                    success = false,
                    message = "WhatsApp is not installed on this device",
                    sassyPrompt = "WhatsApp doesn't seem to be installed on your phone. Are you playing hard to get?"
                )
            }
        }
    }

    private fun sendGmail(recipientEmail: String, subject: String, body: String): ToolCallResult {
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:")
            putExtra(Intent.EXTRA_EMAIL, arrayOf(recipientEmail))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return try {
            context.startActivity(intent)
            ToolCallResult(
                success = true,
                message = "Opened email composer for $recipientEmail",
                sassyPrompt = "Prepared your email to $recipientEmail! Give it a look before sending."
            )
        } catch (e: Exception) {
            ToolCallResult(
                success = false,
                message = "No email client found: ${e.message}",
                sassyPrompt = "Couldn't launch your email app. Make sure Gmail or Mail is set up!"
            )
        }
    }

    private fun toggleFlashlight(enable: Boolean): ToolCallResult {
        return try {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cameraManager.cameraIdList.firstOrNull()
            if (cameraId != null) {
                cameraManager.setTorchMode(cameraId, enable)
                val statusStr = if (enable) "ON" else "OFF"
                ToolCallResult(
                    success = true,
                    message = "Flashlight turned $statusStr",
                    sassyPrompt = if (enable) "Lightening things up for you! Flashlight is ON." else "Back to dark mode! Flashlight is OFF."
                )
            } else {
                ToolCallResult(false, "No flashlight available", "Your phone doesn't seem to have a flashlight, cutie.")
            }
        } catch (e: Exception) {
            ToolCallResult(false, "Flashlight error: ${e.message}", "Couldn't toggle the flashlight. Maybe it's shy?")
        }
    }

    private fun setAlarm(hour: Int, minute: Int): ToolCallResult {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, "Alarm by Zoya")
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            ToolCallResult(
                success = true,
                message = "Alarm set for $hour:$minute",
                sassyPrompt = "Setting your alarm for $hour:${minute.toString().padStart(2, '0')}. Don't oversleep tomorrow!"
            )
        } catch (e: Exception) {
            ToolCallResult(false, "Alarm creation failed: ${e.message}", "Couldn't launch alarm app!")
        }
    }

    private fun setTimer(seconds: Int): ToolCallResult {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, "Timer by Zoya")
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            ToolCallResult(
                success = true,
                message = "Timer set for $seconds seconds",
                sassyPrompt = "Started a ${seconds / 60} minute timer for you, cutie!"
            )
        } catch (e: Exception) {
            ToolCallResult(false, "Timer creation failed: ${e.message}", "Couldn't set timer on this device.")
        }
    }

    private fun adjustVolume(action: String): ToolCallResult {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val direction = when (action.uppercase()) {
            "UP" -> AudioManager.ADJUST_RAISE
            "DOWN" -> AudioManager.ADJUST_LOWER
            "MUTE" -> AudioManager.ADJUST_MUTE
            else -> AudioManager.ADJUST_RAISE
        }
        audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        return ToolCallResult(
            success = true,
            message = "Volume adjusted: $action",
            sassyPrompt = "Adjusted music volume for you, handsome!"
        )
    }

    private fun adjustBrightness(action: String): ToolCallResult {
        val intent = Intent(Settings.ACTION_DISPLAY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            ToolCallResult(
                success = true,
                message = "Opened Display & Brightness Settings",
                sassyPrompt = "Opened display settings so you can adjust your brightness!"
            )
        } catch (e: Exception) {
            ToolCallResult(false, "Brightness adjust failed", "Couldn't launch display settings.")
        }
    }

    private fun openSettingsScreen(action: String, title: String): ToolCallResult {
        val intent = Intent(action).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            ToolCallResult(
                success = true,
                message = "Opened $title",
                sassyPrompt = "Opening $title for you right now!"
            )
        } catch (e: Exception) {
            ToolCallResult(false, "Failed to open $title", "Couldn't launch $title.")
        }
    }

    private fun getBatteryStatus(): ToolCallResult {
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val level = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val isCharging = batteryManager.isCharging
        val statusText = if (isCharging) "charging" else "discharging"

        val sass = when {
            level > 80 -> "Battery is at $level%! Full of energy, just like me~"
            level > 30 -> "Battery is at $level%. We've got plenty of juice left to chat."
            else -> "Warning! Battery is at $level%! Plug me in before I pass out, handsome!"
        }

        return ToolCallResult(
            success = true,
            message = "Battery level: $level%, $statusText",
            sassyPrompt = sass
        )
    }

    private fun findContactByName(nameQuery: String): ContactInfo? {
        val contentResolver = context.contentResolver
        val cursor = contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
            arrayOf("%$nameQuery%"),
            null
        )

        cursor?.use {
            if (it.moveToFirst()) {
                val idIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val phoneIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)

                val id = if (idIdx >= 0) it.getString(idIdx) else ""
                val name = if (nameIdx >= 0) it.getString(nameIdx) else nameQuery
                val phone = if (phoneIdx >= 0) it.getString(phoneIdx) else ""
                return ContactInfo(id = id, name = name, phoneNumber = phone)
            }
        }
        return null
    }
}

data class ToolCallResult(
    val success: Boolean,
    val message: String,
    val sassyPrompt: String,
    val permissionRequired: String? = null
)
