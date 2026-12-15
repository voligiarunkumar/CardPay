package com.example.domain.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

enum class PaymentSoundEffect {
    FULL_PAYMENT,
    PARTIAL_PAYMENT,
    UPDATE_LATER,
    PAYMENT_FAILED
}

object PaymentSoundPlayer {
    private const val SAMPLE_RATE = 44100
    private val soundScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private data class ToneNote(
        val freqHz: Double,
        val durationMs: Int,
        val amplitude: Double,
        val harshAlertTimbre: Boolean = false
    )

    fun play(context: Context, effect: PaymentSoundEffect) {
        val appContext = context.applicationContext
        soundScope.launch {
            try {
                val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                if (audioManager?.ringerMode == AudioManager.RINGER_MODE_SILENT) {
                    return@launch
                }

                val samples = synthesizeWaveform(effect)
                if (samples.isEmpty()) return@launch

                val byteCount = samples.size * 2
                // Route via USAGE_MEDIA so feedback is loud and audible on phone speakers
                val attributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
                val format = AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()

                val track = AudioTrack.Builder()
                    .setAudioAttributes(attributes)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(byteCount)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                try {
                    track.setVolume(AudioTrack.getMaxVolume())
                    track.write(samples, 0, samples.size)
                    track.play()
                    val durationMs = (samples.size * 1000L) / SAMPLE_RATE
                    delay(durationMs + 150L)
                } finally {
                    try {
                        track.stop()
                    } catch (_: Throwable) {
                        // Ignore stop errors if already stopped
                    }
                    track.release()
                }
            } catch (_: Throwable) {
                // Sound feedback is strictly non-fatal on devices/environments without audio hardware
            }
        }
    }

    fun synthesizeWaveform(effect: PaymentSoundEffect): ShortArray {
        val notes = when (effect) {
            // Loud celebratory ascending C-major arpeggio fanfare for full payment success
            PaymentSoundEffect.FULL_PAYMENT -> listOf(
                ToneNote(freqHz = 523.25, durationMs = 120, amplitude = 0.92),
                ToneNote(freqHz = 659.25, durationMs = 120, amplitude = 0.94),
                ToneNote(freqHz = 783.99, durationMs = 130, amplitude = 0.96),
                ToneNote(freqHz = 1046.50, durationMs = 300, amplitude = 0.98)
            )
            // Loud positive rising cue for partial payment success
            PaymentSoundEffect.PARTIAL_PAYMENT -> listOf(
                ToneNote(freqHz = 440.00, durationMs = 140, amplitude = 0.92),
                ToneNote(freqHz = 554.37, durationMs = 140, amplitude = 0.94),
                ToneNote(freqHz = 659.25, durationMs = 240, amplitude = 0.96)
            )
            // Loud distinct two-tone cue for "I'll Update Later"
            PaymentSoundEffect.UPDATE_LATER -> listOf(
                ToneNote(freqHz = 392.00, durationMs = 170, amplitude = 0.88),
                ToneNote(freqHz = 293.66, durationMs = 270, amplitude = 0.88)
            )
            // Loud descending buzzer alert for payment failure
            PaymentSoundEffect.PAYMENT_FAILED -> listOf(
                ToneNote(freqHz = 330.00, durationMs = 170, amplitude = 0.96, harshAlertTimbre = true),
                ToneNote(freqHz = 247.00, durationMs = 170, amplitude = 0.96, harshAlertTimbre = true),
                ToneNote(freqHz = 185.00, durationMs = 300, amplitude = 0.98, harshAlertTimbre = true)
            )
        }

        val totalSamples = notes.sumOf { (SAMPLE_RATE * it.durationMs) / 1000 }
        val pcm = ShortArray(totalSamples)
        var cursor = 0

        notes.forEach { note ->
            val count = (SAMPLE_RATE * note.durationMs) / 1000
            val attackSamples = (SAMPLE_RATE * 6) / 1000 // Crisp 6ms punchy attack
            val releaseSamples = (count * 0.30).toInt().coerceAtLeast(1)

            for (i in 0 until count) {
                val t = i.toDouble() / SAMPLE_RATE
                val attackEnv = if (i < attackSamples) i.toDouble() / attackSamples else 1.0
                val releaseEnv = if (i > count - releaseSamples) {
                    (count - i).toDouble() / releaseSamples
                } else {
                    1.0
                }
                val env = (attackEnv * releaseEnv).coerceIn(0.0, 1.0)
                val rawWave = if (note.harshAlertTimbre) {
                    // Rich odd harmonics give an unmistakable loud failure/alert buzzer timbre
                    0.75 * sin(2.0 * PI * note.freqHz * t) +
                        0.30 * sin(2.0 * PI * (note.freqHz * 2.0) * t) +
                        0.22 * sin(2.0 * PI * (note.freqHz * 3.0) * t)
                } else {
                    // Bright, loud multi-harmonic chime timbre
                    0.82 * sin(2.0 * PI * note.freqHz * t) +
                        0.24 * sin(2.0 * PI * (note.freqHz * 2.0) * t) +
                        0.12 * sin(2.0 * PI * (note.freqHz * 3.0) * t)
                }
                val boostedWave = kotlin.math.tanh(1.85 * rawWave)
                val sample = (boostedWave * note.amplitude * env * Short.MAX_VALUE)
                    .toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                pcm[cursor + i] = sample.toShort()
            }
            cursor += count
        }

        return pcm
    }
}
