package com.example.core.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

enum class AppSoundEffect {
    TAP,
    TAB_SWITCH,
    MESSAGE_SENT,
    MESSAGE_RECEIVED,
    MESSAGE_READ,
    HEART_PULSE,
    HEART_CURTAIN,
    FLOATING_HEARTS,
    LOVE_LETTER,
    NOTIFICATION,
    PHOTO_SAVED,
    SWIPE_REPLY,
    CALL_CHIME
}

val LocalSoundEffects = staticCompositionLocalOf<(AppSoundEffect) -> Unit> { {} }

/**
 * Pure PCM synthesized soft UI sound effects engine so Baynana never depends on external audio assets.
 * Plays gracefully via AudioTrack MODE_STATIC on Dispatchers.IO and safely no-ops in tests/headless devices.
 */
class BaynanaSoundEffects(
    private val scope: CoroutineScope,
    private val isEnabled: () -> Boolean
) {
    private val cache = ConcurrentHashMap<AppSoundEffect, ShortArray>()
    private val lastPlayedAt = ConcurrentHashMap<AppSoundEffect, Long>()

    @Volatile
    private var lastAnyPlayedAt = 0L

    fun play(effect: AppSoundEffect) {
        if (!isEnabled()) return
        val now = System.currentTimeMillis()
        val prevSame = lastPlayedAt[effect] ?: 0L
        val minSameGap = when (effect) {
            AppSoundEffect.MESSAGE_READ -> 280L
            AppSoundEffect.HEART_CURTAIN -> 350L
            AppSoundEffect.FLOATING_HEARTS -> 300L
            else -> 70L
        }
        if (now - prevSame < minSameGap || now - lastAnyPlayedAt < 28L) return
        lastPlayedAt[effect] = now
        lastAnyPlayedAt = now

        scope.launch(Dispatchers.IO) {
            runCatching {
                val pcm = cache.getOrPut(effect) { synthesizeEffect(effect) }
                val durationMs = ((pcm.size.toDouble() / SAMPLE_RATE) * 1000.0).toLong().coerceAtLeast(40L)
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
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
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                if (track.state != AudioTrack.STATE_INITIALIZED) {
                    runCatching { track.release() }
                    return@runCatching
                }
                track.write(pcm, 0, pcm.size)
                track.play()
                delay(durationMs + 45L)
                runCatching { track.stop() }
                runCatching { track.release() }
            }
        }
    }

    internal fun synthesizeEffect(effect: AppSoundEffect): ShortArray {
        return when (effect) {
            AppSoundEffect.TAP -> renderSequence(
                listOf(ToneStep(0.0, 0.055, 620.0, 740.0, 0.14))
            )
            AppSoundEffect.TAB_SWITCH -> renderSequence(
                listOf(
                    ToneStep(0.0, 0.05, 480.0, 560.0, 0.13),
                    ToneStep(0.035, 0.07, 640.0, 720.0, 0.14)
                )
            )
            AppSoundEffect.MESSAGE_SENT -> renderSequence(
                listOf(
                    ToneStep(0.0, 0.06, 523.25, 659.25, 0.18),
                    ToneStep(0.045, 0.09, 659.25, 880.0, 0.16)
                )
            )
            AppSoundEffect.MESSAGE_RECEIVED -> renderSequence(
                listOf(
                    ToneStep(0.0, 0.07, 587.33, 587.33, 0.18),
                    ToneStep(0.06, 0.11, 783.99, 783.99, 0.20)
                )
            )
            AppSoundEffect.MESSAGE_READ -> renderSequence(
                listOf(
                    ToneStep(0.0, 0.055, 880.0, 987.77, 0.13),
                    ToneStep(0.055, 0.12, 1174.66, 1318.51, 0.15)
                )
            )
            AppSoundEffect.HEART_PULSE -> renderSequence(
                listOf(
                    ToneStep(0.0, 0.11, 145.0, 88.0, 0.28),
                    ToneStep(0.11, 0.13, 185.0, 105.0, 0.25),
                    ToneStep(0.15, 0.26, 523.25, 659.25, 0.18),
                    ToneStep(0.22, 0.30, 783.99, 1046.5, 0.15)
                )
            )
            AppSoundEffect.HEART_CURTAIN -> renderSequence(
                listOf(
                    ToneStep(0.0, 0.18, 392.0, 440.0, 0.15),
                    ToneStep(0.09, 0.20, 523.25, 587.33, 0.16),
                    ToneStep(0.19, 0.24, 659.25, 783.99, 0.17),
                    ToneStep(0.30, 0.32, 783.99, 1046.5, 0.15)
                )
            )
            AppSoundEffect.FLOATING_HEARTS -> renderSequence(
                listOf(
                    ToneStep(0.0, 0.11, 587.33, 659.25, 0.12),
                    ToneStep(0.075, 0.12, 739.99, 783.99, 0.13),
                    ToneStep(0.15, 0.14, 880.0, 987.77, 0.13),
                    ToneStep(0.23, 0.20, 1174.66, 1318.51, 0.12)
                )
            )
            AppSoundEffect.LOVE_LETTER -> renderSequence(
                listOf(
                    ToneStep(0.0, 0.16, 440.0, 440.0, 0.17),
                    ToneStep(0.09, 0.18, 554.37, 554.37, 0.17),
                    ToneStep(0.18, 0.24, 659.25, 659.25, 0.19),
                    ToneStep(0.27, 0.28, 880.0, 880.0, 0.16)
                )
            )
            AppSoundEffect.NOTIFICATION -> renderSequence(
                listOf(
                    ToneStep(0.0, 0.10, 659.25, 659.25, 0.19),
                    ToneStep(0.085, 0.18, 987.77, 987.77, 0.17)
                )
            )
            AppSoundEffect.PHOTO_SAVED -> renderSequence(
                listOf(
                    ToneStep(0.0, 0.045, 920.0, 640.0, 0.16),
                    ToneStep(0.05, 0.14, 783.99, 1046.5, 0.18)
                )
            )
            AppSoundEffect.SWIPE_REPLY -> renderSequence(
                listOf(ToneStep(0.0, 0.075, 420.0, 760.0, 0.15))
            )
            AppSoundEffect.CALL_CHIME -> renderSequence(
                listOf(
                    ToneStep(0.0, 0.18, 523.25, 523.25, 0.20),
                    ToneStep(0.12, 0.20, 659.25, 659.25, 0.20),
                    ToneStep(0.24, 0.30, 783.99, 783.99, 0.22)
                )
            )
        }
    }

    private data class ToneStep(
        val startSec: Double,
        val durSec: Double,
        val startHz: Double,
        val endHz: Double,
        val gain: Double
    )

    private fun renderSequence(steps: List<ToneStep>): ShortArray {
        val totalSec = (steps.maxOfOrNull { it.startSec + it.durSec } ?: 0.06) + 0.02
        val totalSamples = (totalSec * SAMPLE_RATE).toInt().coerceAtLeast(1)
        val mix = DoubleArray(totalSamples)
        for (step in steps) {
            val startIdx = (step.startSec * SAMPLE_RATE).toInt().coerceIn(0, totalSamples)
            val durSamples = (step.durSec * SAMPLE_RATE).toInt().coerceAtLeast(1)
            var phase = 0.0
            for (i in 0 until durSamples) {
                val outIdx = startIdx + i
                if (outIdx >= totalSamples) break
                val frac = i.toDouble() / durSamples
                val t = i.toDouble() / SAMPLE_RATE
                val freq = step.startHz + (step.endHz - step.startHz) * frac
                phase += (2.0 * PI * freq) / SAMPLE_RATE
                val attack = (1.0 - exp(-95.0 * t))
                val decay = exp(-5.2 * frac)
                val harmonic = sin(phase) + 0.24 * sin(2.0 * phase)
                mix[outIdx] += harmonic * attack * decay * step.gain
            }
        }
        return ShortArray(totalSamples) { i ->
            (mix[i] * 24_000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    companion object {
        private const val SAMPLE_RATE = 22_050
    }
}
