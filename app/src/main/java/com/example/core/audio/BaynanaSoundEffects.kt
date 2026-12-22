package com.example.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.SoundPool
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.abs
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
 * Synthesized soft UI sound effects engine backed by SoundPool (USAGE_MEDIA) so effects
 * stay crisp, zero-latency, and audible even when system/notification streams are lowered
 * or muted on OEM skins (MIUI/HyperOS, One UI, etc.). Falls back to AudioTrack USAGE_MEDIA
 * while samples finish warming up, and safely no-ops in headless/JVM test environments.
 */
class BaynanaSoundEffects(
    private val scope: CoroutineScope,
    private val isEnabled: () -> Boolean,
    private val context: Context? = null
) {
    private val pcmCache = ConcurrentHashMap<AppSoundEffect, ShortArray>()
    private val lastPlayedAt = ConcurrentHashMap<AppSoundEffect, Long>()
    private val soundIds = ConcurrentHashMap<AppSoundEffect, Int>()
    private val idToEffect = ConcurrentHashMap<Int, AppSoundEffect>()
    private val loadedEffects = ConcurrentHashMap.newKeySet<AppSoundEffect>()
    private val warmupStarted = AtomicBoolean(false)

    @Volatile
    private var soundPool: SoundPool? = null

    @Volatile
    private var lastAnyPlayedAt = 0L

    init {
        if (context != null) {
            warmupAsync()
        }
    }

    private fun warmupAsync() {
        val ctx = context ?: return
        if (!warmupStarted.compareAndSet(false, true)) return
        scope.launch(Dispatchers.IO) {
            runCatching {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val pool = SoundPool.Builder()
                    .setMaxStreams(6)
                    .setAudioAttributes(attrs)
                    .build()
                pool.setOnLoadCompleteListener { _, sampleId, status ->
                    if (status == 0) {
                        idToEffect[sampleId]?.let { loadedEffects.add(it) }
                    }
                }
                soundPool = pool

                val sfxDir = File(ctx.cacheDir, SFX_CACHE_DIR).apply { mkdirs() }
                for (effect in AppSoundEffect.entries) {
                    val wavFile = File(sfxDir, "${effect.name.lowercase()}_v2.wav")
                    if (!wavFile.exists() || wavFile.length() < 128L) {
                        val pcm = pcmCache.getOrPut(effect) { synthesizeEffect(effect) }
                        wavFile.writeBytes(encodeWav(pcm))
                    }
                    val sampleId = pool.load(wavFile.absolutePath, 1)
                    if (sampleId != 0) {
                        soundIds[effect] = sampleId
                        idToEffect[sampleId] = effect
                    }
                }
            }
        }
    }

    fun play(effect: AppSoundEffect, force: Boolean = false) {
        if (!force && !isEnabled()) return
        val now = System.currentTimeMillis()
        if (!force) {
            val prevSame = lastPlayedAt[effect] ?: 0L
            val minSameGap = when (effect) {
                AppSoundEffect.MESSAGE_READ -> 280L
                AppSoundEffect.HEART_CURTAIN -> 350L
                AppSoundEffect.FLOATING_HEARTS -> 300L
                AppSoundEffect.HEART_PULSE -> 140L
                else -> 65L
            }
            val isLowPriorityUi = effect == AppSoundEffect.TAP ||
                effect == AppSoundEffect.TAB_SWITCH ||
                effect == AppSoundEffect.SWIPE_REPLY
            if (now - prevSame < minSameGap || (isLowPriorityUi && now - lastAnyPlayedAt < 24L)) return
        }
        lastPlayedAt[effect] = now
        lastAnyPlayedAt = now

        if (context != null && soundPool == null) {
            warmupAsync()
        }

        val pool = soundPool
        val sampleId = soundIds[effect]
        if (pool != null && sampleId != null && effect in loadedEffects) {
            val volume = effectVolume(effect)
            val streamId = runCatching { pool.play(sampleId, volume, volume, 1, 0, 1f) }.getOrDefault(0)
            if (streamId != 0) return
        }

        // Fallback while SoundPool is still warming up or on edge devices.
        scope.launch(Dispatchers.IO) {
            playViaAudioTrack(effect)
        }
    }

    private suspend fun playViaAudioTrack(effect: AppSoundEffect) {
        runCatching {
            val pcm = pcmCache.getOrPut(effect) { synthesizeEffect(effect) }
            val durationMs = ((pcm.size.toDouble() / SAMPLE_RATE) * 1000.0).toLong().coerceAtLeast(80L)
            val minBytes = runCatching {
                AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
            }.getOrDefault(0).coerceAtLeast(0)
            val pcmBytes = pcm.size * 2
            val bufferSize = maxOf(pcmBytes, minBytes)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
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
                .setBufferSizeInBytes(bufferSize)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            if (track.state != AudioTrack.STATE_INITIALIZED) {
                runCatching { track.release() }
                return@runCatching
            }
            val written = track.write(pcm, 0, pcm.size)
            if (written > 0) {
                val vol = effectVolume(effect)
                runCatching { track.setVolume(vol) }
                track.play()
                delay(durationMs + 70L)
                runCatching { track.stop() }
            }
            runCatching { track.release() }
        }
    }

    private fun effectVolume(effect: AppSoundEffect): Float = when (effect) {
        AppSoundEffect.TAP -> 0.72f
        AppSoundEffect.TAB_SWITCH -> 0.70f
        AppSoundEffect.SWIPE_REPLY -> 0.74f
        AppSoundEffect.MESSAGE_READ -> 0.75f
        AppSoundEffect.FLOATING_HEARTS -> 0.80f
        AppSoundEffect.HEART_CURTAIN -> 0.85f
        else -> 0.92f
    }

    internal fun synthesizeEffect(effect: AppSoundEffect): ShortArray {
        return when (effect) {
            AppSoundEffect.TAP -> renderSequence(
                targetPeak = 0.68,
                steps = listOf(
                    ToneStep(0.0, 0.095, 560.0, 680.0, 1.0),
                    ToneStep(0.0, 0.050, 1120.0, 1260.0, 0.28)
                )
            )
            AppSoundEffect.TAB_SWITCH -> renderSequence(
                targetPeak = 0.66,
                steps = listOf(
                    ToneStep(0.0, 0.085, 480.0, 560.0, 0.85),
                    ToneStep(0.045, 0.105, 659.25, 739.99, 1.0)
                )
            )
            AppSoundEffect.MESSAGE_SENT -> renderSequence(
                targetPeak = 0.82,
                steps = listOf(
                    ToneStep(0.0, 0.09, 523.25, 659.25, 0.90),
                    ToneStep(0.055, 0.14, 783.99, 987.77, 1.0)
                )
            )
            AppSoundEffect.MESSAGE_RECEIVED -> renderSequence(
                targetPeak = 0.86,
                steps = listOf(
                    ToneStep(0.0, 0.11, 587.33, 587.33, 0.92),
                    ToneStep(0.085, 0.18, 880.0, 880.0, 1.0)
                )
            )
            AppSoundEffect.MESSAGE_READ -> renderSequence(
                targetPeak = 0.72,
                steps = listOf(
                    ToneStep(0.0, 0.085, 880.0, 987.77, 0.85),
                    ToneStep(0.070, 0.16, 1174.66, 1318.51, 1.0)
                )
            )
            AppSoundEffect.HEART_PULSE -> renderSequence(
                targetPeak = 0.90,
                steps = listOf(
                    ToneStep(0.0, 0.13, 155.0, 86.0, 1.15),
                    ToneStep(0.13, 0.14, 195.0, 104.0, 1.0),
                    ToneStep(0.16, 0.28, 523.25, 659.25, 0.78),
                    ToneStep(0.24, 0.34, 783.99, 1046.5, 0.72)
                )
            )
            AppSoundEffect.HEART_CURTAIN -> renderSequence(
                targetPeak = 0.80,
                steps = listOf(
                    ToneStep(0.0, 0.22, 392.0, 440.0, 0.75),
                    ToneStep(0.095, 0.24, 523.25, 587.33, 0.82),
                    ToneStep(0.195, 0.26, 659.25, 783.99, 0.88),
                    ToneStep(0.305, 0.36, 783.99, 1046.5, 0.84)
                )
            )
            AppSoundEffect.FLOATING_HEARTS -> renderSequence(
                targetPeak = 0.76,
                steps = listOf(
                    ToneStep(0.0, 0.13, 587.33, 659.25, 0.80),
                    ToneStep(0.08, 0.15, 739.99, 783.99, 0.86),
                    ToneStep(0.165, 0.17, 880.0, 987.77, 0.88),
                    ToneStep(0.25, 0.24, 1174.66, 1318.51, 0.82)
                )
            )
            AppSoundEffect.LOVE_LETTER -> renderSequence(
                targetPeak = 0.84,
                steps = listOf(
                    ToneStep(0.0, 0.19, 440.0, 440.0, 0.85),
                    ToneStep(0.095, 0.22, 554.37, 554.37, 0.88),
                    ToneStep(0.19, 0.26, 659.25, 659.25, 0.96),
                    ToneStep(0.29, 0.34, 880.0, 880.0, 0.90)
                )
            )
            AppSoundEffect.NOTIFICATION -> renderSequence(
                targetPeak = 0.86,
                steps = listOf(
                    ToneStep(0.0, 0.13, 659.25, 659.25, 0.95),
                    ToneStep(0.095, 0.24, 987.77, 987.77, 0.90)
                )
            )
            AppSoundEffect.PHOTO_SAVED -> renderSequence(
                targetPeak = 0.82,
                steps = listOf(
                    ToneStep(0.0, 0.06, 940.0, 620.0, 0.85),
                    ToneStep(0.06, 0.18, 783.99, 1046.5, 1.0)
                )
            )
            AppSoundEffect.SWIPE_REPLY -> renderSequence(
                targetPeak = 0.72,
                steps = listOf(ToneStep(0.0, 0.10, 420.0, 780.0, 1.0))
            )
            AppSoundEffect.CALL_CHIME -> renderSequence(
                targetPeak = 0.88,
                steps = listOf(
                    ToneStep(0.0, 0.20, 523.25, 523.25, 0.90),
                    ToneStep(0.13, 0.22, 659.25, 659.25, 0.92),
                    ToneStep(0.26, 0.34, 783.99, 783.99, 1.0)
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

    private fun renderSequence(targetPeak: Double, steps: List<ToneStep>): ShortArray {
        val totalSec = (steps.maxOfOrNull { it.startSec + it.durSec } ?: 0.09) + 0.035
        val totalSamples = (totalSec * SAMPLE_RATE).toInt().coerceAtLeast(1)
        val mix = DoubleArray(totalSamples)
        var maxAbs = 0.0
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
                val attack = 1.0 - exp(-110.0 * t)
                val decay = exp(-4.2 * frac)
                val harmonic = sin(phase) + 0.28 * sin(2.0 * phase) + 0.08 * sin(3.0 * phase)
                val sample = mix[outIdx] + harmonic * attack * decay * step.gain
                mix[outIdx] = sample
                val mag = abs(sample)
                if (mag > maxAbs) maxAbs = mag
            }
        }
        val scale = if (maxAbs > 1e-6) {
            (targetPeak * 32_000.0) / maxAbs
        } else {
            0.0
        }
        return ShortArray(totalSamples) { i ->
            (mix[i] * scale).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun encodeWav(pcm: ShortArray): ByteArray {
        val dataSize = pcm.size * 2
        val byteRate = SAMPLE_RATE * 2
        val out = ByteArrayOutputStream(44 + dataSize)
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(36 + dataSize)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16) // PCM chunk size
        header.putShort(1) // AudioFormat PCM
        header.putShort(1) // Mono
        header.putInt(SAMPLE_RATE)
        header.putInt(byteRate)
        header.putShort(2) // BlockAlign
        header.putShort(16) // BitsPerSample
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(dataSize)
        out.write(header.array())

        val dataBuf = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        for (sample in pcm) {
            dataBuf.putShort(sample)
        }
        out.write(dataBuf.array())
        return out.toByteArray()
    }

    companion object {
        private const val SAMPLE_RATE = 22_050
        private const val SFX_CACHE_DIR = "sfx"
    }
}
