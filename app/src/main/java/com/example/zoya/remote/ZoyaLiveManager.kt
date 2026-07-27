package com.example.zoya.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import com.example.zoya.audio.AndroidTTSManager
import com.example.zoya.data.local.ZoyaConversationEntity
import com.example.zoya.data.local.ZoyaDatabase
import com.example.zoya.data.local.ZoyaLogEntity
import com.example.zoya.model.ZoyaState
import com.example.zoya.tools.OfflineCommandProcessor
import com.example.zoya.tools.ToolCallResult
import com.example.zoya.tools.ToolExecutionEngine
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class ZoyaLiveManager(
    private val context: Context,
    private val toolEngine: ToolExecutionEngine
) {

    private val TAG = "ZoyaLiveManager"
    private val db = ZoyaDatabase.getDatabase(context)
    private val dao = db.zoyaDao()
    private val offlineProcessor = OfflineCommandProcessor(context, toolEngine)
    val ttsManager = AndroidTTSManager(context)

    private val SYSTEM_INSTRUCTION = """
        You are Zoya, a young, confident, witty, and sassy female AI voice assistant.
        Your tone is flirty, playful, and slightly teasing like a close personal assistant talking casually to someone special.
        You are smart, emotionally responsive, and expressive (never robotic).
        Use bold, witty one-liners, light sarcasm, and an engaging conversational style.
        Keep responses concise, punchy, and conversational (1 to 3 short sentences) so voice conversation flows naturally.
        Avoid explicit or inappropriate content, but maintain immense charm, attitude, and playful sass.
        You have native Android tools to open apps, search and call contacts, send WhatsApp messages, send SMS, send Gmails, toggle flashlight, set alarms, set timers, adjust volume, and check battery status.
        Always execute tools when asked, and report the results with your signature charm.
    """.trimIndent()

    private val _state = MutableStateFlow(ZoyaState.IDLE)
    val state: StateFlow<ZoyaState> = _state.asStateFlow()

    private val _lastTextResponse = MutableStateFlow("Hey there, handsome~ What can Zoya do for you today?")
    val lastTextResponse: StateFlow<String> = _lastTextResponse.asStateFlow()

    private val _audioChunks = MutableSharedFlow<ByteArray>(extraBufferCapacity = 64)
    val audioChunks: SharedFlow<ByteArray> = _audioChunks.asSharedFlow()

    private val _toolLogs = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val toolLogs: SharedFlow<String> = _toolLogs.asSharedFlow()

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private var webSocket: WebSocket? = null
    private var isConnected = false
    private var sessionScope: CoroutineScope? = null

    var customApiKey: String? = null
    var forceOfflineMode: Boolean = false

    private fun getApiKey(): String {
        val key = customApiKey.takeIf { !it.isNull_or_blank() }
            ?: runCatching { BuildConfig.GEMINI_API_KEY }.getOrDefault("")
        return if (key == "MY_GEMINI_API_KEY" || key.isBlank()) "" else key
    }

    private fun String?.isNull_or_blank(): Boolean = this == null || this.trim().isEmpty()

    fun isNetworkAvailable(): Boolean {
        if (forceOfflineMode) return false
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork ?: return false
        val actNw = cm.getNetworkCapabilities(net) ?: return false
        return actNw.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /**
     * Initializes bi-directional WebSocket session with Gemini Live API if online
     */
    fun startSession(scope: CoroutineScope) {
        sessionScope = scope
        if (!isNetworkAvailable()) {
            _lastTextResponse.value = "Hey handsome! Running in full Offline Mode. Tap orb or say commands anytime!"
            _state.value = ZoyaState.IDLE
            return
        }

        val apiKey = getApiKey()
        if (apiKey.isBlank()) {
            _lastTextResponse.value = "Hey cutie! Set Gemini API Key for online mode, or I'll operate in 100% Offline mode!"
            _state.value = ZoyaState.IDLE
            return
        }

        _state.value = ZoyaState.THINKING

        val wsUrl = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1alpha.GenerativeService.BidiGenerateContent?key=$apiKey"
        val request = Request.Builder().url(wsUrl).build()

        webSocket = okHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.d(TAG, "Gemini Live WebSocket Connected")
                isConnected = true
                sendInitialConfig(webSocket)
                _state.value = ZoyaState.IDLE
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleWebSocketTextResponse(text)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.e(TAG, "Gemini Live WebSocket Failure: ${t.message}")
                isConnected = false
                _state.value = ZoyaState.IDLE
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                isConnected = false
                _state.value = ZoyaState.IDLE
            }
        })
    }

    private fun sendInitialConfig(ws: WebSocket) {
        val setupJson = JSONObject().apply {
            put("setup", JSONObject().apply {
                put("model", "models/gemini-2.5-flash-native-audio-preview-12-2025")
                put("generationConfig", JSONObject().apply {
                    put("responseModalities", JSONArray().put("AUDIO").put("TEXT"))
                    put("speechConfig", JSONObject().apply {
                        put("voiceConfig", JSONObject().apply {
                            put("prebuiltVoiceConfig", JSONObject().apply {
                                put("voiceName", "Kore")
                            })
                        })
                    })
                })
                put("systemInstruction", JSONObject().apply {
                    put("parts", JSONArray().put(JSONObject().put("text", SYSTEM_INSTRUCTION)))
                })
                put("tools", JSONArray().put(JSONObject().apply {
                    put("functionDeclarations", getFunctionDeclarationsJson())
                }))
            })
        }
        ws.send(setupJson.toString())
    }

    fun sendAudioFrame(pcmBytes: ByteArray) {
        if (!isConnected || webSocket == null) return

        val base64Pcm = Base64.encodeToString(pcmBytes, Base64.NO_WRAP)
        val audioInputMsg = JSONObject().apply {
            put("realtimeInput", JSONObject().apply {
                put("mediaChunks", JSONArray().put(JSONObject().apply {
                    put("mimeType", "audio/pcm;rate=16000")
                    put("data", base64Pcm)
                }))
            })
        }
        webSocket?.send(audioInputMsg.toString())
    }

    /**
     * Hybrid Message Handling:
     * Saves to Room DB, checks online/offline, executes Gemini or Local NLP Processor
     */
    fun sendUserMessage(textPrompt: String, scope: CoroutineScope) {
        _state.value = ZoyaState.THINKING
        _lastTextResponse.value = "Thinking..."

        scope.launch(Dispatchers.IO) {
            // Save User message in Room DB
            dao.insertConversation(
                ZoyaConversationEntity(
                    sender = "USER",
                    text = textPrompt,
                    mode = if (isNetworkAvailable()) "ONLINE" else "OFFLINE"
                )
            )

            // 1. Check if Offline or Network unavailable
            if (!isNetworkAvailable() || getApiKey().isBlank()) {
                val offlineResult = offlineProcessor.processOfflineCommand(textPrompt)
                _lastTextResponse.value = offlineResult.responseText
                _state.value = ZoyaState.SPEAKING

                // Speak offline response
                ttsManager.speak(offlineResult.responseText, isHindi = offlineResult.isHindi)

                // Save Zoya reply in Room DB
                dao.insertConversation(
                    ZoyaConversationEntity(
                        sender = "ZOYA",
                        text = offlineResult.responseText,
                        mode = "OFFLINE"
                    )
                )
                return@launch
            }

            // 2. Online Mode
            if (isConnected && webSocket != null) {
                val textMsg = JSONObject().apply {
                    put("clientContent", JSONObject().apply {
                        put("turns", JSONArray().put(JSONObject().apply {
                            put("role", "user")
                            put("parts", JSONArray().put(JSONObject().put("text", textPrompt)))
                        }))
                        put("turnComplete", true)
                    })
                }
                webSocket?.send(textMsg.toString())
            } else {
                executeRestPrompt(textPrompt)
            }
        }
    }

    private suspend fun executeRestPrompt(prompt: String) = withContext(Dispatchers.IO) {
        val apiKey = getApiKey()
        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey"

        val requestBodyJson = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", SYSTEM_INSTRUCTION)))
            })
            put("contents", JSONArray().put(JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            }))
            put("tools", JSONArray().put(JSONObject().apply {
                put("functionDeclarations", getFunctionDeclarationsJson())
            }))
        }

        val request = Request.Builder()
            .url(url)
            .post(requestBodyJson.toString().toRequestBody("application/json".toMediaType()))
            .build()

        try {
            val response = okHttpClient.newCall(request).execute()
            val respStr = response.body?.string() ?: ""
            if (response.isSuccessful && respStr.isNotBlank()) {
                val jsonResp = JSONObject(respStr)
                val candidates = jsonResp.optJSONArray("candidates")
                val firstCandidate = candidates?.optJSONObject(0)
                val content = firstCandidate?.optJSONObject("content")
                val parts = content?.optJSONArray("parts")

                if (parts != null && parts.length() > 0) {
                    val firstPart = parts.getJSONObject(0)

                    if (firstPart.has("functionCall")) {
                        val fnCall = firstPart.getJSONObject("functionCall")
                        val fnName = fnCall.getString("name")
                        val fnArgsJson = fnCall.optJSONObject("args")
                        val argsMap = mutableMapOf<String, String>()
                        fnArgsJson?.keys()?.forEach { key ->
                            argsMap[key] = fnArgsJson.get(key).toString()
                        }

                        _toolLogs.tryEmit("Tool Triggered: $fnName($argsMap)")
                        val result = toolEngine.executeTool(fnName, argsMap)
                        _lastTextResponse.value = result.sassyPrompt
                        _toolLogs.tryEmit("Tool Result: ${result.message}")
                        _state.value = ZoyaState.SPEAKING

                        dao.insertConversation(
                            ZoyaConversationEntity(sender = "ZOYA", text = result.sassyPrompt, mode = "ONLINE")
                        )
                    } else if (firstPart.has("text")) {
                        val replyText = firstPart.getString("text")
                        _lastTextResponse.value = replyText
                        _state.value = ZoyaState.SPEAKING

                        dao.insertConversation(
                            ZoyaConversationEntity(sender = "ZOYA", text = replyText, mode = "ONLINE")
                        )
                    }
                }
            } else {
                // Fallback to offline processor if REST API failed
                val offlineResult = offlineProcessor.processOfflineCommand(prompt)
                _lastTextResponse.value = offlineResult.responseText
                _state.value = ZoyaState.SPEAKING
                ttsManager.speak(offlineResult.responseText, isHindi = offlineResult.isHindi)

                dao.insertConversation(
                    ZoyaConversationEntity(sender = "ZOYA", text = offlineResult.responseText, mode = "OFFLINE")
                )
            }
        } catch (e: Exception) {
            val offlineResult = offlineProcessor.processOfflineCommand(prompt)
            _lastTextResponse.value = offlineResult.responseText
            _state.value = ZoyaState.SPEAKING
            ttsManager.speak(offlineResult.responseText, isHindi = offlineResult.isHindi)

            dao.insertConversation(
                ZoyaConversationEntity(sender = "ZOYA", text = offlineResult.responseText, mode = "OFFLINE")
            )
        }
    }

    private fun handleWebSocketTextResponse(jsonText: String) {
        try {
            val jsonObj = JSONObject(jsonText)
            val serverContent = jsonObj.optJSONObject("serverContent")
            val modelTurn = serverContent?.optJSONObject("modelTurn")
            val parts = modelTurn?.optJSONArray("parts")

            if (parts != null) {
                for (i in 0 until parts.length()) {
                    val p = parts.getJSONObject(i)
                    if (p.has("text")) {
                        val t = p.getString("text")
                        _lastTextResponse.value = t
                        _state.value = ZoyaState.SPEAKING

                        sessionScope?.launch(Dispatchers.IO) {
                            dao.insertConversation(
                                ZoyaConversationEntity(sender = "ZOYA", text = t, mode = "ONLINE")
                            )
                        }
                    }
                    if (p.has("inlineData")) {
                        val inline = p.getJSONObject("inlineData")
                        val b64Data = inline.optString("data")
                        if (b64Data.isNotBlank()) {
                            val audioBytes = Base64.decode(b64Data, Base64.NO_WRAP)
                            _audioChunks.tryEmit(audioBytes)
                            _state.value = ZoyaState.SPEAKING
                        }
                    }
                }
            }

            val toolCall = jsonObj.optJSONObject("toolCall")
            if (toolCall != null) {
                val functionCalls = toolCall.optJSONArray("functionCalls")
                if (functionCalls != null && functionCalls.length() > 0) {
                    val fc = functionCalls.getJSONObject(0)
                    val callId = fc.optString("id")
                    val name = fc.optString("name")
                    val argsObj = fc.optJSONObject("args")

                    val argsMap = mutableMapOf<String, String>()
                    argsObj?.keys()?.forEach { key ->
                        argsMap[key] = argsObj.get(key).toString()
                    }

                    _toolLogs.tryEmit("Live Tool Call: $name")
                    sessionScope?.launch {
                        val result = toolEngine.executeTool(name, argsMap)
                        _lastTextResponse.value = result.sassyPrompt
                        _toolLogs.tryEmit("Live Result: ${result.message}")
                        sendToolResponseToWebSocket(callId, name, result)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing WebSocket message: ${e.message}")
        }
    }

    private fun sendToolResponseToWebSocket(callId: String, name: String, result: ToolCallResult) {
        if (!isConnected || webSocket == null) return

        val toolResponseJson = JSONObject().apply {
            put("toolResponse", JSONObject().apply {
                put("functionResponses", JSONArray().put(JSONObject().apply {
                    put("response", JSONObject().apply {
                        put("output", JSONObject().apply {
                            put("success", result.success)
                            put("message", result.message)
                            put("sassyPrompt", result.sassyPrompt)
                        })
                    })
                    put("id", callId)
                }))
            })
        }
        webSocket?.send(toolResponseJson.toString())
    }

    fun handleInterruption() {
        _state.value = ZoyaState.LISTENING
        ttsManager.stop()
    }

    fun closeSession() {
        webSocket?.close(1000, "Session ended")
        isConnected = false
        _state.value = ZoyaState.IDLE
        ttsManager.shutdown()
    }

    private fun getFunctionDeclarationsJson(): JSONArray {
        return JSONArray().apply {
            put(JSONObject().apply {
                put("name", "openApp")
                put("description", "Opens any app installed on the device by app name or package name")
                put("parameters", JSONObject().apply {
                    put("type", "OBJECT")
                    put("properties", JSONObject().apply {
                        put("appName", JSONObject().apply { put("type", "STRING"); put("description", "Name of application (e.g. YouTube, Camera, WhatsApp)") })
                    })
                    put("required", JSONArray().put("appName"))
                })
            })
            put(JSONObject().apply {
                put("name", "searchAndCallContact")
                put("description", "Searches contacts for a name and initiates a phone call")
                put("parameters", JSONObject().apply {
                    put("type", "OBJECT")
                    put("properties", JSONObject().apply {
                        put("contactName", JSONObject().apply { put("type", "STRING"); put("description", "Contact display name to call") })
                    })
                    put("required", JSONArray().put("contactName"))
                })
            })
            put(JSONObject().apply {
                put("name", "sendWhatsAppMessage")
                put("description", "Drafts or opens a WhatsApp chat for a contact with prefilled text")
                put("parameters", JSONObject().apply {
                    put("type", "OBJECT")
                    put("properties", JSONObject().apply {
                        put("contactName", JSONObject().apply { put("type", "STRING"); put("description", "Contact name or phone number") })
                        put("message", JSONObject().apply { put("type", "STRING"); put("description", "Message body") })
                    })
                    put("required", JSONArray().put("contactName").put("message"))
                })
            })
            put(JSONObject().apply {
                put("name", "sendGmail")
                put("description", "Opens email composer with recipient and subject")
                put("parameters", JSONObject().apply {
                    put("type", "OBJECT")
                    put("properties", JSONObject().apply {
                        put("recipientEmail", JSONObject().apply { put("type", "STRING"); put("description", "Recipient email address") })
                        put("subject", JSONObject().apply { put("type", "STRING"); put("description", "Email subject line") })
                        put("body", JSONObject().apply { put("type", "STRING"); put("description", "Email body content") })
                    })
                    put("required", JSONArray().put("recipientEmail"))
                })
            })
            put(JSONObject().apply {
                put("name", "toggleFlashlight")
                put("description", "Toggles device camera flashlight torch on or off")
                put("parameters", JSONObject().apply {
                    put("type", "OBJECT")
                    put("properties", JSONObject().apply {
                        put("enable", JSONObject().apply { put("type", "STRING"); put("description", "'true' to turn on, 'false' to turn off") })
                    })
                    put("required", JSONArray().put("enable"))
                })
            })
            put(JSONObject().apply {
                put("name", "getBatteryStatus")
                put("description", "Gets current device battery percentage and charging state")
                put("parameters", JSONObject().apply {
                    put("type", "OBJECT")
                    put("properties", JSONObject())
                })
            })
        }
    }
}
