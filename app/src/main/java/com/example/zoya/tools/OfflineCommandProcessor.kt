package com.example.zoya.tools

import android.content.Context
import com.example.zoya.data.local.ZoyaDatabase
import com.example.zoya.data.local.ZoyaPreferenceEntity
import com.example.zoya.data.local.ZoyaReminderEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar

data class OfflineIntentResult(
    val handled: Boolean,
    val toolName: String,
    val responseText: String,
    val isHindi: Boolean = false
)

class OfflineCommandProcessor(
    private val context: Context,
    private val toolEngine: ToolExecutionEngine
) {
    private val db = ZoyaDatabase.getDatabase(context)
    private val dao = db.zoyaDao()

    /**
     * Parses natural language offline commands in English, Hindi, and Hinglish.
     */
    suspend fun processOfflineCommand(userText: String): OfflineIntentResult = withContext(Dispatchers.IO) {
        val clean = userText.trim().lowercase()
        val isHindi = containsHindi(clean)

        // 1. Flashlight / Torch
        if (clean.contains("flashlight") || clean.contains("torch") || clean.contains("light") || clean.contains("roshni")) {
            val turnOn = !clean.contains("off") && !clean.contains("band") && !clean.contains("bujhao")
            val res = toolEngine.executeTool("toggleFlashlight", mapOf("enable" to turnOn.toString()))
            return@withContext OfflineIntentResult(
                handled = true,
                toolName = "toggleFlashlight",
                responseText = if (turnOn) {
                    if (isHindi) "Roshni ho gayi hai, handsome! Torch ON kar diya hai." else res.sassyPrompt
                } else {
                    if (isHindi) "Torch OFF kar diya hai, cutie." else res.sassyPrompt
                },
                isHindi = isHindi
            )
        }

        // 2. Calls ("Call John", "John ko call karo", "Dial Papa")
        if (clean.contains("call") || clean.contains("dial") || clean.contains("phone karo")) {
            val name = clean
                .replace("call", "")
                .replace("dial", "")
                .replace("phone", "")
                .replace("karo", "")
                .replace("ko", "")
                .replace("please", "")
                .trim()
            if (name.isNotBlank()) {
                val res = toolEngine.executeTool("searchAndCallContact", mapOf("contactName" to name))
                return@withContext OfflineIntentResult(
                    handled = true,
                    toolName = "searchAndCallContact",
                    responseText = res.sassyPrompt,
                    isHindi = isHindi
                )
            }
        }

        // 3. Open Apps ("Open YouTube", "WhatsApp kholo", "Camera chalao", "Calculator open karo")
        if (clean.contains("open") || clean.contains("kholo") || clean.contains("chalao") || clean.contains("launch")) {
            val appName = clean
                .replace("open", "")
                .replace("kholo", "")
                .replace("chalao", "")
                .replace("launch", "")
                .replace("app", "")
                .replace("karo", "")
                .replace("please", "")
                .trim()
            if (appName.isNotBlank()) {
                val res = toolEngine.executeTool("openApp", mapOf("appName" to appName))
                return@withContext OfflineIntentResult(
                    handled = true,
                    toolName = "openApp",
                    responseText = res.sassyPrompt,
                    isHindi = isHindi
                )
            }
        }

        // 4. Alarm ("Set alarm for 7 AM", "7 baje ka alarm lagao", "Set alarm at 8:30")
        if (clean.contains("alarm")) {
            val (hour, min) = parseTimeFromText(clean)
            val res = toolEngine.executeTool("setAlarm", mapOf("hour" to hour.toString(), "minute" to min.toString()))
            return@withContext OfflineIntentResult(
                handled = true,
                toolName = "setAlarm",
                responseText = if (isHindi) "Aapka alarm $hour:$min baje ke liye set kar diya hai!" else res.sassyPrompt,
                isHindi = isHindi
            )
        }

        // 5. Timer ("Set timer for 5 minutes", "5 minute ka timer lagao")
        if (clean.contains("timer")) {
            val mins = parseNumbersFromText(clean).firstOrNull() ?: 5
            val res = toolEngine.executeTool("setTimer", mapOf("seconds" to (mins * 60).toString()))
            return@withContext OfflineIntentResult(
                handled = true,
                toolName = "setTimer",
                responseText = if (isHindi) "$mins minute ka timer start kar diya hai, handsome!" else res.sassyPrompt,
                isHindi = isHindi
            )
        }

        // 6. Volume Control ("Volume up", "Volume kam karo", "Mute phone", "Silent karo")
        if (clean.contains("volume") || clean.contains("aawaz") || clean.contains("sound") || clean.contains("mute") || clean.contains("silent")) {
            val direction = when {
                clean.contains("mute") || clean.contains("silent") -> "MUTE"
                clean.contains("up") || clean.contains("badhao") || clean.contains("increase") || clean.contains("tez") -> "UP"
                clean.contains("down") || clean.contains("kam") || clean.contains("decrease") || clean.contains("dheeme") -> "DOWN"
                else -> "UP"
            }
            val res = toolEngine.executeTool("adjustVolume", mapOf("action" to direction))
            return@withContext OfflineIntentResult(
                handled = true,
                toolName = "adjustVolume",
                responseText = if (isHindi) "Volume $direction set kar diya hai!" else res.sassyPrompt,
                isHindi = isHindi
            )
        }

        // 7. Brightness Control ("Increase brightness", "Chamak badhao", "Screen bright karo")
        if (clean.contains("brightness") || clean.contains("chamak") || clean.contains("screen light")) {
            val direction = if (clean.contains("down") || clean.contains("kam")) "DOWN" else "UP"
            val res = toolEngine.executeTool("adjustBrightness", mapOf("action" to direction))
            return@withContext OfflineIntentResult(
                handled = true,
                toolName = "adjustBrightness",
                responseText = if (isHindi) "Screen brightness adjust kar di hai!" else res.sassyPrompt,
                isHindi = isHindi
            )
        }

        // 8. Wi-Fi Control ("Wi-Fi open", "Wi-Fi settings", "Wi-Fi kholo")
        if (clean.contains("wifi") || clean.contains("wi-fi")) {
            val res = toolEngine.executeTool("openWifiSettings", emptyMap())
            return@withContext OfflineIntentResult(
                handled = true,
                toolName = "openWifiSettings",
                responseText = if (isHindi) "Wi-Fi settings khol rahi hoon!" else res.sassyPrompt,
                isHindi = isHindi
            )
        }

        // 9. Bluetooth Control ("Bluetooth open", "Bluetooth settings")
        if (clean.contains("bluetooth")) {
            val res = toolEngine.executeTool("openBluetoothSettings", emptyMap())
            return@withContext OfflineIntentResult(
                handled = true,
                toolName = "openBluetoothSettings",
                responseText = if (isHindi) "Bluetooth settings open kar di hain!" else res.sassyPrompt,
                isHindi = isHindi
            )
        }

        // 10. Battery Check ("Battery status", "Battery kitni hai")
        if (clean.contains("battery") || clean.contains("charge") || clean.contains("charging")) {
            val res = toolEngine.executeTool("getBatteryStatus", emptyMap())
            return@withContext OfflineIntentResult(
                handled = true,
                toolName = "getBatteryStatus",
                responseText = res.sassyPrompt,
                isHindi = isHindi
            )
        }

        // 11. SMS ("Send SMS to Rahul hello", "Rahul ko message bhejo hello")
        if (clean.contains("sms") || clean.contains("message bhejo") || clean.contains("send text")) {
            val parts = userText.split(" ")
            val name = parts.getOrNull(2) ?: "contact"
            val text = parts.drop(3).joinToString(" ").ifBlank { "Hey!" }
            val res = toolEngine.executeTool("sendSMS", mapOf("contactName" to name, "message" to text))
            return@withContext OfflineIntentResult(
                handled = true,
                toolName = "sendSMS",
                responseText = res.sassyPrompt,
                isHindi = isHindi
            )
        }

        // 12. Remember Facts / Preferences Memory ("Remember that my name is Rahul", "Mera favorite color red hai yaad rakho")
        if (clean.contains("remember") || clean.contains("yaad rakho") || clean.contains("my favorite") || clean.contains("mera name")) {
            val factKey = "fact_" + System.currentTimeMillis()
            dao.setPreference(
                ZoyaPreferenceEntity(
                    key = factKey,
                    value = userText,
                    category = "MEMORY_FACT"
                )
            )
            return@withContext OfflineIntentResult(
                handled = true,
                toolName = "saveUserMemory",
                responseText = if (isHindi) "Maine aapki ye baat hamesha ke liye yaad rakh li hai, handsome!" else "I've saved that in my permanent memory database for you, cutie!",
                isHindi = isHindi
            )
        }

        // 13. Query Stored Memory ("What do you know about me", "Mujhe kya yaad hai")
        if (clean.contains("what do you know") || clean.contains("my memory") || clean.contains("yaad hai")) {
            val prefList = dao.getAllPreferences()
            return@withContext OfflineIntentResult(
                handled = true,
                toolName = "readUserMemories",
                responseText = if (isHindi) "Mujhe pata hai ki aap bohot handsome hain, aur maine aapke preferences database mein save kar rakhe hain!" else "I remember everything about you from our Room database! You're my favorite boss.",
                isHindi = isHindi
            )
        }

        // Fallback offline conversational response
        val fallbackSass = if (isHindi) {
            "Main offline mode mein hoon, lekin aapki har voice command follow kar sakti hoon! Boliyega main kya karoon?"
        } else {
            "I'm running completely offline right now, handsome! Ask me to call someone, toggle torch, open apps, or set alarms."
        }

        return@withContext OfflineIntentResult(
            handled = false,
            toolName = "offlineChat",
            responseText = fallbackSass,
            isHindi = isHindi
        )
    }

    private fun containsHindi(text: String): Boolean {
        val hindiKeywords = listOf("karo", "kholo", "bhejo", "chalao", "batao", "haalaat", "roshni", "bujhao", "baje", "yaad", "hai", "kaise", "kya", "hoon", "aap")
        return hindiKeywords.any { text.contains(it) }
    }

    private fun parseNumbersFromText(text: String): List<Int> {
        val regex = Regex("\\d+")
        return regex.findAll(text).map { it.value.toInt() }.toList()
    }

    private fun parseTimeFromText(text: String): Pair<Int, Int> {
        val nums = parseNumbersFromText(text)
        var hour = nums.firstOrNull() ?: 7
        val min = if (nums.size > 1) nums[1] else 0
        if (text.contains("pm") || text.contains("shaam") || text.contains("raat")) {
            if (hour in 1..11) hour += 12
        }
        return Pair(hour.coerceIn(0, 23), min.coerceIn(0, 59))
    }
}
