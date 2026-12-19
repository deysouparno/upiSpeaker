package com.example.upispeaker

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/**
 * Zero-asset soundbox chime: a crisp two-tone bell synthesized as 16-bit PCM and played
 * through a static [AudioTrack]. No audio file, no licensing, nothing to keep in sync.
 *
 * A5 (880 Hz) for 140 ms, then E6 (1318.5 Hz) fading out over 310 ms. A short attack and a
 * decaying envelope keep the tone bell-like and click-free.
 */
object SoundboxChime {

    private const val SAMPLE_RATE = 44_100
    private const val FIRST_NOTE_HZ = 880.0
    private const val SECOND_NOTE_HZ = 1318.5
    private const val FIRST_NOTE_MS = 140
    private const val SECOND_NOTE_MS = 310
    private const val AMPLITUDE = 0.32
    private const val ATTACK_MS = 6f

    val TOTAL_DURATION_MS = FIRST_NOTE_MS + SECOND_NOTE_MS

    /** Plays the chime and releases the track when it has finished. */
    suspend fun playChime() = withContext(Dispatchers.Default) {
        val samples = synthesize()
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(samples.size * Short.SIZE_BYTES)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        try {
            track.write(samples, 0, samples.size)
            track.play()
            delay(TOTAL_DURATION_MS + 40L)
        } finally {
            runCatching { track.stop() }
            track.release()
        }
    }

    private fun synthesize(): ShortArray {
        val totalSamples = SAMPLE_RATE * TOTAL_DURATION_MS / 1000
        val firstNoteSamples = SAMPLE_RATE * FIRST_NOTE_MS / 1000
        val samples = ShortArray(totalSamples)

        for (index in 0 until totalSamples) {
            val inFirstNote = index < firstNoteSamples
            val frequency = if (inFirstNote) FIRST_NOTE_HZ else SECOND_NOTE_HZ
            val localIndex = if (inFirstNote) index else index - firstNoteSamples
            val noteDurationMs = if (inFirstNote) FIRST_NOTE_MS else SECOND_NOTE_MS
            val elapsedMs = localIndex * 1000f / SAMPLE_RATE
            val progress = (elapsedMs / noteDurationMs).coerceIn(0f, 1f)

            val attack = (elapsedMs / ATTACK_MS).coerceIn(0f, 1f)
            val release = if (inFirstNote) {
                (1f - progress).pow(0.6f)
            } else {
                (1f - progress).pow(1.8f)
            }
            val envelope = attack * release
            val time = index.toDouble() / SAMPLE_RATE
            samples[index] =
                (sin(2 * PI * frequency * time) * envelope * AMPLITUDE * Short.MAX_VALUE)
                    .toInt()
                    .toShort()
        }
        return samples
    }
}
