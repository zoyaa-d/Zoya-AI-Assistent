package com.example.zoya.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.zoya.audio.AudioRecordManager
import com.example.zoya.audio.AudioTrackPlayer
import com.example.zoya.audio.WakeWordDetector
import com.example.zoya.model.ZoyaState
import com.example.zoya.remote.ZoyaLiveManager
import com.example.zoya.tools.ToolExecutionEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ZoyaForegroundService : Service() {

    companion object {
        const val CHANNEL_ID = "zoya_assistant_channel"
        const val NOTIFICATION_ID = 2026
        const val ACTION_START_LISTEN = "ACTION_START_LISTEN"
        const val ACTION_STOP_LISTEN = "ACTION_STOP_LISTEN"
    }

    private val binder = LocalBinder()
    private val serviceJob = Job()
    private val serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)

    lateinit var toolEngine: ToolExecutionEngine
    lateinit var liveManager: ZoyaLiveManager
    lateinit var audioRecorder: AudioRecordManager
    lateinit var audioPlayer: AudioTrackPlayer
    val wakeWordDetector = WakeWordDetector()

    private val _isServiceRunning = MutableStateFlow(false)
    val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

    inner class LocalBinder : Binder() {
        fun getService(): ZoyaForegroundService = this@ZoyaForegroundService
    }

    override fun onCreate() {
        super.onCreate()
        toolEngine = ToolExecutionEngine(this)
        liveManager = ZoyaLiveManager(this, toolEngine)
        audioRecorder = AudioRecordManager(this)
        audioPlayer = AudioTrackPlayer()

        setupAudioPipeline()
        createNotificationChannel()
    }

    private fun setupAudioPipeline() {
        // Start AudioTrack Player
        audioPlayer.start(serviceScope)

        // Connect Gemini Live audio output to AudioTrack
        serviceScope.launch {
            liveManager.audioChunks.collect { pcmChunk ->
                audioPlayer.playChunk(pcmChunk)
            }
        }

        // Connect Microphone input to Wake Word Detector & Gemini Live
        audioRecorder.onAudioDataListener = { pcmChunk ->
            wakeWordDetector.processAudioFrame(pcmChunk)

            val currentState = liveManager.state.value
            if (currentState == ZoyaState.LISTENING) {
                liveManager.sendAudioFrame(pcmChunk)
            }

            // Handle interruption: if user speaks loudly while Zoya is speaking
            if (currentState == ZoyaState.SPEAKING && audioRecorder.amplitude.value > 0.45f) {
                audioPlayer.stopAndFlush()
                liveManager.handleInterruption()
            }
        }

        // Handle wake word trigger
        serviceScope.launch {
            wakeWordDetector.wakeWordTriggered.collect {
                onWakeWordTriggered()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = buildNotification("Zoya is active in background • Say 'Zoya' or tap to speak")
        startForeground(NOTIFICATION_ID, notification)
        _isServiceRunning.value = true

        // Start background microphone listening for wake word
        audioRecorder.startRecording(serviceScope)
        liveManager.startSession(serviceScope)

        when (intent?.action) {
            ACTION_START_LISTEN -> {
                audioPlayer.stopAndFlush()
                liveManager.handleInterruption()
            }
            ACTION_STOP_LISTEN -> {
                audioRecorder.stopRecording()
            }
        }

        return START_STICKY
    }

    private fun onWakeWordTriggered() {
        audioPlayer.stopAndFlush()
        liveManager.handleInterruption()
        updateNotification("Wake word detected! Zoya is listening...")
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Zoya AI Assistant Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps Zoya voice assistant active in background"
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(statusText: String): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 0, openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val listenIntent = Intent(this, ZoyaForegroundService::class.java).apply {
            action = ACTION_START_LISTEN
        }
        val listenPendingIntent = PendingIntent.getService(
            this, 1, listenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Zoya Voice Assistant")
            .setContentText(statusText)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(pendingIntent)
            .addAction(android.R.drawable.ic_btn_speak_now, "Talk to Zoya", listenPendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    fun updateNotification(text: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(text))
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {

        _isServiceRunning.value = false
        audioRecorder.stopRecording()
        audioPlayer.release()
        liveManager.closeSession()
        serviceJob.cancel()
        super.onDestroy()
    }
}
