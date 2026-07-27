package com.example.zoya.ui

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.zoya.data.local.ZoyaConversationEntity
import com.example.zoya.data.local.ZoyaDatabase
import com.example.zoya.data.local.ZoyaLogEntity
import com.example.zoya.data.local.ZoyaPreferenceEntity
import com.example.zoya.model.ZoyaMessage
import com.example.zoya.model.ZoyaState
import com.example.zoya.service.ZoyaForegroundService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ZoyaViewModel(application: Application) : AndroidViewModel(application) {

    private val db = ZoyaDatabase.getDatabase(application)
    private val dao = db.zoyaDao()

    val databaseLogs: StateFlow<List<ZoyaLogEntity>> = dao.getAllLogs()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val dbConversations: StateFlow<List<ZoyaConversationEntity>> = dao.getAllConversations()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val userPreferences: StateFlow<List<ZoyaPreferenceEntity>> = dao.getAllPreferences()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val _serviceInstance = MutableStateFlow<ZoyaForegroundService?>(null)
    val serviceInstance: StateFlow<ZoyaForegroundService?> = _serviceInstance.asStateFlow()

    private val _isServiceBound = MutableStateFlow(false)
    val isServiceBound: StateFlow<Boolean> = _isServiceBound.asStateFlow()

    private val _messages = MutableStateFlow<List<ZoyaMessage>>(
        listOf(
            ZoyaMessage(
                sender = ZoyaMessage.Sender.ZOYA,
                text = "Hey handsome~ I'm Zoya! I can control your phone offline or chat online using AI. Tap my orb or say 'Zoya' anytime!"
            )
        )
    )
    val messages: StateFlow<List<ZoyaMessage>> = _messages.asStateFlow()

    private val _toolLogHistory = MutableStateFlow<List<String>>(emptyList())
    val toolLogHistory: StateFlow<List<String>> = _toolLogHistory.asStateFlow()

    private val _customApiKey = MutableStateFlow("")
    val customApiKey: StateFlow<String> = _customApiKey.asStateFlow()

    private val _forceOfflineMode = MutableStateFlow(false)
    val forceOfflineMode: StateFlow<Boolean> = _forceOfflineMode.asStateFlow()

    private val _userName = MutableStateFlow("Handsome")
    val userName: StateFlow<String> = _userName.asStateFlow()

    private val _showSettings = MutableStateFlow(false)
    val showSettings: StateFlow<Boolean> = _showSettings.asStateFlow()

    private val _showPermissionSheet = MutableStateFlow(false)
    val showPermissionSheet: StateFlow<Boolean> = _showPermissionSheet.asStateFlow()

    private val _showMemorySheet = MutableStateFlow(false)
    val showMemorySheet: StateFlow<Boolean> = _showMemorySheet.asStateFlow()

    // State delegation from ForegroundService or default
    val zoyaState: StateFlow<ZoyaState> = combine(
        _serviceInstance,
        _serviceInstance.value?.liveManager?.state ?: MutableStateFlow(ZoyaState.IDLE)
    ) { service, state ->
        service?.liveManager?.state?.value ?: ZoyaState.IDLE
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ZoyaState.IDLE)

    val zoyaSubtitle: StateFlow<String> = combine(
        _serviceInstance,
        _serviceInstance.value?.liveManager?.lastTextResponse ?: MutableStateFlow("Tap orb or say 'Zoya'")
    ) { service, text ->
        service?.liveManager?.lastTextResponse?.value ?: "Hey handsome~ Tap my orb or say 'Zoya'!"
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "Hey handsome~ Tap my orb or say 'Zoya'!")

    // Dynamic combined amplitude (0.0f..1.0f) for orb visualizer
    val currentAmplitude: StateFlow<Float> = combine(
        _serviceInstance,
        _serviceInstance.value?.audioRecorder?.amplitude ?: MutableStateFlow(0f),
        _serviceInstance.value?.audioPlayer?.outputAmplitude ?: MutableStateFlow(0f)
    ) { service, micAmp, speakerAmp ->
        val state = service?.liveManager?.state?.value ?: ZoyaState.IDLE
        if (state == ZoyaState.LISTENING) {
            service?.audioRecorder?.amplitude?.value ?: 0f
        } else if (state == ZoyaState.SPEAKING) {
            service?.audioPlayer?.outputAmplitude?.value ?: 0f
        } else {
            0.05f
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.05f)

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as ZoyaForegroundService.LocalBinder
            val s = binder.getService()
            _serviceInstance.value = s
            _isServiceBound.value = true

            // Observe tool logs from service
            viewModelScope.launch {
                s.liveManager.toolLogs.collect { log ->
                    _toolLogHistory.value = (_toolLogHistory.value + log).takeLast(50)
                    dao.insertLog(ZoyaLogEntity(sender = "TOOL", text = log))
                }
            }

            // Observe Zoya responses
            viewModelScope.launch {
                s.liveManager.lastTextResponse.collect { response ->
                    if (response.isNotBlank() && response != _messages.value.lastOrNull()?.text) {
                        val msg = ZoyaMessage(sender = ZoyaMessage.Sender.ZOYA, text = response)
                        _messages.value = _messages.value + msg
                        dao.insertLog(ZoyaLogEntity(sender = "ZOYA", text = response))
                    }
                }
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            _serviceInstance.value = null
            _isServiceBound.value = false
        }
    }

    init {
        startAndBindService()
        loadInitialPreferences()
    }

    private fun loadInitialPreferences() {
        viewModelScope.launch {
            val namePref = dao.getPreference("user_name")
            if (namePref != null) {
                _userName.value = namePref.value
            }
        }
    }

    fun startAndBindService() {
        val app = getApplication<Application>()
        val intent = Intent(app, ZoyaForegroundService::class.java)
        try {
            ContextCompat.startForegroundService(app, intent)
            app.bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun onOrbTapped() {
        val service = _serviceInstance.value
        if (service == null) {
            startAndBindService()
            return
        }

        val currentState = service.liveManager.state.value
        if (currentState == ZoyaState.SPEAKING) {
            service.audioPlayer.stopAndFlush()
            service.liveManager.handleInterruption()
        } else if (currentState == ZoyaState.LISTENING) {
            service.liveManager.sendUserMessage("Hey Zoya!", viewModelScope)
        } else {
            service.audioPlayer.stopAndFlush()
            service.liveManager.handleInterruption()
        }
    }

    fun sendTextCommand(prompt: String) {
        if (prompt.isBlank()) return
        val userMsg = ZoyaMessage(sender = ZoyaMessage.Sender.USER, text = prompt)
        _messages.value = _messages.value + userMsg

        viewModelScope.launch {
            dao.insertLog(ZoyaLogEntity(sender = "USER", text = prompt))
        }

        _serviceInstance.value?.liveManager?.sendUserMessage(prompt, viewModelScope)
    }

    fun updateApiKey(newKey: String) {
        _customApiKey.value = newKey
        _serviceInstance.value?.liveManager?.customApiKey = newKey
    }

    fun toggleOfflineMode(offline: Boolean) {
        _forceOfflineMode.value = offline
        _serviceInstance.value?.liveManager?.forceOfflineMode = offline
    }

    fun updateUserName(name: String) {
        _userName.value = name
        viewModelScope.launch {
            dao.setPreference(ZoyaPreferenceEntity(key = "user_name", value = name, category = "USER_PREF"))
        }
    }

    fun saveMemoryFact(fact: String) {
        if (fact.isBlank()) return
        viewModelScope.launch {
            val key = "fact_" + System.currentTimeMillis()
            dao.setPreference(ZoyaPreferenceEntity(key = key, value = fact, category = "MEMORY_FACT"))
        }
    }

    fun deletePreference(key: String) {
        viewModelScope.launch {
            dao.deletePreference(key)
        }
    }

    fun clearAllConversations() {
        viewModelScope.launch {
            dao.clearConversations()
            _messages.value = listOf(
                ZoyaMessage(sender = ZoyaMessage.Sender.ZOYA, text = "Conversation memory cleared! Fresh start, handsome~")
            )
        }
    }

    fun toggleSettings(show: Boolean) {
        _showSettings.value = show
    }

    fun togglePermissionSheet(show: Boolean) {
        _showPermissionSheet.value = show
    }

    fun toggleMemorySheet(show: Boolean) {
        _showMemorySheet.value = show
    }

    override fun onCleared() {
        try {
            getApplication<Application>().unbindService(serviceConnection)
        } catch (e: Exception) {
            // ignore
        }
        super.onCleared()
    }
}
