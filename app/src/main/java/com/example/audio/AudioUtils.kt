package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object AudioUtils {

    const val INPUT_SAMPLE_RATE = 16_000
    const val OUTPUT_SAMPLE_RATE = 24_000
    const val INPUT_MIME_TYPE = "audio/pcm;rate=16000"

    /**
     * Computes normalized RMS amplitude in [0f, 1f] from little-endian 16-bit PCM bytes.
     */
    fun calculateNormalizedRms(pcm16: ByteArray, length: Int = pcm16.size): Float {
        if (length < 2) return 0f
        var sumSquares = 0.0
        val sampleCount = length / 2
        for (i in 0 until sampleCount) {
            val low = pcm16[i * 2].toInt() and 0xFF
            val high = pcm16[i * 2 + 1].toInt()
            val sample = (high shl 8) or low
            val normalized = sample / 32768.0
            sumSquares += normalized * normalized
        }
        if (sampleCount == 0) return 0f
        val rms = sqrt(sumSquares / sampleCount).toFloat()
        // Boost conversational speech levels slightly for responsive visual feedback
        return (rms * 3.2f).coerceIn(0f, 1f)
    }

    /**
     * Generates a smooth multi-band waveform envelope from a scalar amplitude + phase.
     */
    fun buildWaveformBands(
        barCount: Int,
        amplitude: Float,
        phase: Float
    ): List<Float> {
        val clamped = amplitude.coerceIn(0f, 1f)
        return List(barCount) { idx ->
            val centerFactor = 1f - (abs(idx - (barCount - 1) / 2f) / (barCount / 2f)) * 0.55f
            val waveA = sin(phase * 2.2f + idx * 0.65f) * 0.5f + 0.5f
            val waveB = sin(phase * 3.7f - idx * 0.42f) * 0.5f + 0.5f
            val baseFloor = 0.08f * centerFactor
            val dynamic = clamped * centerFactor * (0.35f + 0.45f * waveA + 0.2f * waveB)
            (baseFloor + dynamic).coerceIn(0.06f, 1f)
        }
    }

    enum class SoundCue {
        ACTIVATE,
        DEACTIVATE,
        TOOL_TRIGGER,
        ERROR
    }

    /**
     * Plays short synthesized futuristic chimes without external audio files.
     */
    suspend fun playCue(cue: SoundCue) = withContext(Dispatchers.IO) {
        val sampleRate = 24_000
        val freqs = when (cue) {
            SoundCue.ACTIVATE -> listOf(523.25 to 65, 659.25 to 75, 783.99 to 110)
            SoundCue.DEACTIVATE -> listOf(587.33 to 70, 440.0 to 105)
            SoundCue.TOOL_TRIGGER -> listOf(698.46 to 55, 880.0 to 80)
            SoundCue.ERROR -> listOf(311.13 to 90, 261.63 to 120)
        }

        val totalSamples = freqs.sumOf { (_, ms) -> (sampleRate * ms) / 1000 }
        val pcm = ShortArray(totalSamples)
        var cursor = 0
        for ((freq, durationMs) in freqs) {
            val count = (sampleRate * durationMs) / 1000
            for (i in 0 until count) {
                val env = sin(PI * i / count).toFloat()
                val sample = (sin(2.0 * PI * freq * i / sampleRate) * env * 0.22 * Short.MAX_VALUE)
                pcm[cursor++] = sample.toInt().toShort()
            }
        }

        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(pcm.size * 2)

        var track: AudioTrack? = null
        try {
            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.write(pcm, 0, pcm.size)
            track.play()
            val totalMs = freqs.sumOf { it.second }.toLong()
            Thread.sleep(totalMs + 25L)
        } catch (_: Throwable) {
            // Sound cues are non-critical enhancements
        } finally {
            try {
                track?.stop()
                track?.release()
            } catch (_: Throwable) {
            }
        }
    }
}
