package com.example.zoya.audio

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlin.math.abs

class WakeWordDetector {

    private val _wakeWordTriggered = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val wakeWordTriggered: SharedFlow<Unit> = _wakeWordTriggered.asSharedFlow()

    private var lastTriggerTime = 0L
    private val debounceMs = 2500L

    // Frame energy tracker for double-syllable "Zo-ya" energy peak pattern detection
    private val frameEnergies = ArrayDeque<Float>(10)

    fun processAudioFrame(buffer: ByteArray) {
        val now = System.currentTimeMillis()
        if (now - lastTriggerTime < debounceMs) return

        var maxSample = 0
        var sum = 0L
        val count = buffer.size / 2

        for (i in 0 until count) {
            val sample = abs((buffer[i * 2].toInt() and 0xFF) or (buffer[i * 2 + 1].toInt() shl 8)).toShort().toInt()
            if (sample > maxSample) maxSample = sample
            sum += sample
        }

        val avgEnergy = if (count > 0) sum.toFloat() / count else 0f

        if (frameEnergies.size >= 8) {
            frameEnergies.removeFirst()
        }
        frameEnergies.addLast(avgEnergy)

        // Wake word trigger heuristic:
        // A sudden spike above energy threshold followed by a rhythmic second peak within 300-600ms (phonetic "Zo-ya")
        if (maxSample > 12000 && avgEnergy > 2500f) {
            if (frameEnergies.size >= 5) {
                val peak1 = frameEnergies.dropLast(2).maxOrNull() ?: 0f
                val dip = frameEnergies[frameEnergies.size - 2]
                val peak2 = frameEnergies.last()

                if (peak1 > 2000f && dip < peak1 * 0.7f && peak2 > 2000f) {
                    lastTriggerTime = now
                    _wakeWordTriggered.tryEmit(Unit)
                } else if (maxSample > 22000) {
                    // Loud direct wake trigger
                    lastTriggerTime = now
                    _wakeWordTriggered.tryEmit(Unit)
                }
            }
        }
    }
}
