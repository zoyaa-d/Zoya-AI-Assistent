package com.example.zoya.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

class AudioTrackPlayer {

    private val sampleRate = 24000 // Standard Gemini 2.5 / Live audio output sample rate
    private val channelConfig = AudioFormat.CHANNEL_OUT_MONO
    private val audioFormat = AudioFormat.ENCODING_PCM_16BIT

    private val minBufferSize = AudioTrack.getMinBufferSize(sampleRate, channelConfig, audioFormat)
    private val bufferSize = maxOf(minBufferSize, 4096)

    private var audioTrack: AudioTrack? = null
    private val audioChannel = Channel<ByteArray>(Channel.UNLIMITED)
    private var playbackJob: Job? = null

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _outputAmplitude = MutableStateFlow(0f)
    val outputAmplitude: StateFlow<Float> = _outputAmplitude.asStateFlow()

    fun start(scope: CoroutineScope) {
        if (playbackJob?.isActive == true) return

        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        val format = AudioFormat.Builder()
            .setSampleRate(sampleRate)
            .setChannelMask(channelConfig)
            .setEncoding(audioFormat)
            .build()

        audioTrack = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(format)
            .setBufferSizeInBytes(bufferSize)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        audioTrack?.play()

        playbackJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                val data = audioChannel.receive()
                if (data.isNotEmpty()) {
                    _isPlaying.value = true
                    calculateAmplitude(data)
                    audioTrack?.write(data, 0, data.size)
                }
                if (audioChannel.isEmpty) {
                    _isPlaying.value = false
                    _outputAmplitude.value = 0f
                }
            }
        }
    }

    fun playChunk(pcmData: ByteArray) {
        audioChannel.trySend(pcmData)
    }

    fun stopAndFlush() {
        // Clear pending audio channel queue immediately for user interruption
        while (audioChannel.tryReceive().isSuccess) {}

        try {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.play()
        } catch (e: Exception) {
            // Ignore track flush error
        }
        _isPlaying.value = false
        _outputAmplitude.value = 0f
    }

    fun release() {
        stopAndFlush()
        playbackJob?.cancel()
        playbackJob = null
        try {
            audioTrack?.stop()
            audioTrack?.release()
        } catch (e: Exception) {
            // ignore release error
        } finally {
            audioTrack = null
        }
    }

    private fun calculateAmplitude(buffer: ByteArray) {
        var sum = 0.0
        val shortCount = buffer.size / 2
        for (i in 0 until shortCount) {
            val sample = (buffer[i * 2].toInt() and 0xFF) or (buffer[i * 2 + 1].toInt() shl 8)
            val shortSample = sample.toShort()
            sum += shortSample * shortSample
        }
        if (shortCount > 0) {
            val rms = sqrt(sum / shortCount)
            val norm = (rms / 3000.0).toFloat().coerceIn(0f, 1f)
            _outputAmplitude.value = norm
        }
    }
}
