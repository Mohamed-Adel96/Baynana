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
                sfxDir.listFiles()?.forEach { oldFile ->
                    if (oldFile.isFile && oldFile.name.endsWith(".wav") && !oldFile.name.endsWith("_v3.wav")) {
                        runCatching { oldFile.delete() }
                    }
                }
                for (effect in AppSoundEffect.entries) {
                    val wavFile = File(sfxDir, "${effect.name.lowercase()}_v3.wav")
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
        AppSoundEffect.TAP -> 0.56f
        AppSoundEffect.TAB_SWITCH -> 0.58f
        AppSoundEffect.SWIPE_REPLY -> 0.60f
        AppSoundEffect.MESSAGE_READ -> 0.62f
        AppSoundEffect.FLOATING_HEARTS -> 0.74f
        AppSoundEffect.HEART_CURTAIN -> 0.78f
        AppSoundEffect.LOVE_LETTER -> 0.80f
        AppSoundEffect.HEART_PULSE -> 0.82f
        else -> 0.76f
    }

    internal fun synthesizeEffect(effect: AppSoundEffect): ShortArray {
        return when (effect) {
            AppSoundEffect.TAP -> renderSequence(
                targetPeak = 0.54,
                echoMix = 0.16,
                steps = listOf(
                    ToneStep(0.0, 0.18, 698.46, 698.46, 0.90, ToneVoice.MUSIC_BOX),
                    ToneStep(0.018, 0.16, 1046.50, 1046.50, 0.36, ToneVoice.MUSIC_BOX)
                )
            )
            AppSoundEffect.TAB_SWITCH -> renderSequence(
                targetPeak = 0.58,
                echoMix = 0.20,
                steps = listOf(
                    ToneStep(0.0, 0.22, 523.25, 523.25, 0.72, ToneVoice.BREATH),
                    ToneStep(0.075, 0.28, 783.99, 783.99, 0.86, ToneVoice.HARP)
                )
            )
            AppSoundEffect.MESSAGE_SENT -> renderSequence(
                targetPeak = 0.70,
                echoMix = 0.26,
                steps = listOf(
                    ToneStep(0.0, 0.28, 349.23, 349.23, 0.70, ToneVoice.HARP),
                    ToneStep(0.065, 0.32, 440.00, 440.00, 0.82, ToneVoice.HARP),
                    ToneStep(0.13, 0.42, 523.25, 523.25, 0.92, ToneVoice.MUSIC_BOX)
                )
            )
            AppSoundEffect.MESSAGE_RECEIVED -> renderSequence(
                targetPeak = 0.74,
                echoMix = 0.28,
                steps = listOf(
                    ToneStep(0.0, 0.32, 440.00, 440.00, 0.76, ToneVoice.HARP),
                    ToneStep(0.085, 0.36, 523.25, 523.25, 0.86, ToneVoice.MUSIC_BOX),
                    ToneStep(0.18, 0.50, 659.25, 659.25, 0.96, ToneVoice.MUSIC_BOX)
                )
            )
            AppSoundEffect.MESSAGE_READ -> renderSequence(
                targetPeak = 0.58,
                echoMix = 0.24,
                steps = listOf(
                    ToneStep(0.0, 0.24, 1046.50, 1046.50, 0.68, ToneVoice.MUSIC_BOX),
                    ToneStep(0.085, 0.34, 1318.51, 1318.51, 0.80, ToneVoice.MUSIC_BOX)
                )
            )
            AppSoundEffect.HEART_PULSE -> renderSequence(
                targetPeak = 0.82,
                echoMix = 0.32,
                steps = listOf(
                    ToneStep(0.0, 0.16, 128.0, 72.0, 0.95, ToneVoice.HEARTBEAT),
                    ToneStep(0.145, 0.18, 152.0, 82.0, 0.86, ToneVoice.HEARTBEAT),
                    ToneStep(0.09, 0.44, 349.23, 349.23, 0.56, ToneVoice.HARP),
                    ToneStep(0.17, 0.46, 440.00, 440.00, 0.62, ToneVoice.HARP),
                    ToneStep(0.25, 0.52, 523.25, 523.25, 0.68, ToneVoice.MUSIC_BOX),
                    ToneStep(0.34, 0.58, 659.25, 659.25, 0.72, ToneVoice.MUSIC_BOX),
                    ToneStep(0.43, 0.64, 783.99, 783.99, 0.64, ToneVoice.MUSIC_BOX)
                )
            )
            AppSoundEffect.HEART_CURTAIN -> renderSequence(
                targetPeak = 0.76,
                echoMix = 0.36,
                steps = listOf(
                    ToneStep(0.0, 0.50, 261.63, 261.63, 0.56, ToneVoice.HARP),
                    ToneStep(0.075, 0.50, 349.23, 349.23, 0.62, ToneVoice.HARP),
                    ToneStep(0.15, 0.52, 440.00, 440.00, 0.68, ToneVoice.HARP),
                    ToneStep(0.23, 0.54, 523.25, 523.25, 0.72, ToneVoice.MUSIC_BOX),
                    ToneStep(0.31, 0.58, 659.25, 659.25, 0.76, ToneVoice.MUSIC_BOX),
                    ToneStep(0.39, 0.62, 783.99, 783.99, 0.70, ToneVoice.MUSIC_BOX),
                    ToneStep(0.47, 0.70, 880.00, 880.00, 0.64, ToneVoice.MUSIC_BOX)
                )
            )
            AppSoundEffect.FLOATING_HEARTS -> renderSequence(
                targetPeak = 0.70,
                echoMix = 0.34,
                steps = listOf(
                    ToneStep(0.0, 0.36, 392.00, 392.00, 0.62, ToneVoice.HARP),
                    ToneStep(0.085, 0.38, 493.88, 493.88, 0.68, ToneVoice.HARP),
                    ToneStep(0.17, 0.42, 587.33, 587.33, 0.74, ToneVoice.MUSIC_BOX),
                    ToneStep(0.255, 0.46, 739.99, 739.99, 0.78, ToneVoice.MUSIC_BOX),
                    ToneStep(0.34, 0.54, 880.00, 880.00, 0.72, ToneVoice.MUSIC_BOX),
                    ToneStep(0.43, 0.62, 987.77, 987.77, 0.62, ToneVoice.MUSIC_BOX)
                )
            )
            AppSoundEffect.LOVE_LETTER -> renderSequence(
                targetPeak = 0.78,
                echoMix = 0.36,
                steps = listOf(
                    ToneStep(0.0, 0.66, 220.00, 220.00, 0.52, ToneVoice.BREATH),
                    ToneStep(0.04, 0.50, 329.63, 329.63, 0.64, ToneVoice.HARP),
                    ToneStep(0.14, 0.52, 440.00, 440.00, 0.72, ToneVoice.HARP),
                    ToneStep(0.24, 0.56, 554.37, 554.37, 0.78, ToneVoice.MUSIC_BOX),
                    ToneStep(0.34, 0.62, 659.25, 659.25, 0.82, ToneVoice.MUSIC_BOX),
                    ToneStep(0.46, 0.76, 830.61, 830.61, 0.70, ToneVoice.MUSIC_BOX)
                )
            )
            AppSoundEffect.NOTIFICATION -> renderSequence(
                targetPeak = 0.74,
                echoMix = 0.30,
                steps = listOf(
                    ToneStep(0.0, 0.34, 392.00, 392.00, 0.72, ToneVoice.HARP),
                    ToneStep(0.09, 0.38, 587.33, 587.33, 0.80, ToneVoice.MUSIC_BOX),
                    ToneStep(0.18, 0.44, 739.99, 739.99, 0.82, ToneVoice.MUSIC_BOX),
                    ToneStep(0.27, 0.58, 880.00, 880.00, 0.74, ToneVoice.MUSIC_BOX)
                )
            )
            AppSoundEffect.PHOTO_SAVED -> renderSequence(
                targetPeak = 0.72,
                echoMix = 0.30,
                steps = listOf(
                    ToneStep(0.0, 0.28, 440.00, 440.00, 0.72, ToneVoice.HARP),
                    ToneStep(0.07, 0.32, 554.37, 554.37, 0.78, ToneVoice.HARP),
                    ToneStep(0.14, 0.38, 659.25, 659.25, 0.84, ToneVoice.MUSIC_BOX),
                    ToneStep(0.22, 0.52, 880.00, 880.00, 0.88, ToneVoice.MUSIC_BOX)
                )
            )
            AppSoundEffect.SWIPE_REPLY -> renderSequence(
                targetPeak = 0.58,
                echoMix = 0.22,
                steps = listOf(
                    ToneStep(0.0, 0.20, 329.63, 493.88, 0.78, ToneVoice.BREATH),
                    ToneStep(0.055, 0.22, 659.25, 659.25, 0.42, ToneVoice.MUSIC_BOX)
                )
            )
            AppSoundEffect.CALL_CHIME -> renderSequence(
                targetPeak = 0.78,
                echoMix = 0.34,
                steps = listOf(
                    ToneStep(0.0, 0.46, 349.23, 349.23, 0.70, ToneVoice.HARP),
                    ToneStep(0.11, 0.48, 440.00, 440.00, 0.76, ToneVoice.HARP),
                    ToneStep(0.22, 0.52, 523.25, 523.25, 0.82, ToneVoice.MUSIC_BOX),
                    ToneStep(0.33, 0.58, 659.25, 659.25, 0.86, ToneVoice.MUSIC_BOX),
                    ToneStep(0.45, 0.74, 1046.50, 1046.50, 0.70, ToneVoice.MUSIC_BOX)
                )
            )
        }
    }

    private enum class ToneVoice {
        HARP,
        MUSIC_BOX,
        HEARTBEAT,
        BREATH
    }

    private data class ToneStep(
        val startSec: Double,
        val durSec: Double,
        val startHz: Double,
        val endHz: Double,
        val gain: Double,
        val voice: ToneVoice = ToneVoice.HARP
    )

    private fun renderSequence(
        targetPeak: Double,
        steps: List<ToneStep>,
        echoMix: Double = 0.26
    ): ShortArray {
        val tailSec = 0.34
        val totalSec = (steps.maxOfOrNull { it.startSec + it.durSec } ?: 0.16) + tailSec
        val totalSamples = (totalSec * SAMPLE_RATE).toInt().coerceAtLeast(1)
        val dry = DoubleArray(totalSamples)

        for (step in steps) {
            val startIdx = (step.startSec * SAMPLE_RATE).toInt().coerceIn(0, totalSamples)
            val durSamples = (step.durSec * SAMPLE_RATE).toInt().coerceAtLeast(1)
            var phase = 0.0
            var shimmerPhase = 0.0
            val detune = when (step.voice) {
                ToneVoice.MUSIC_BOX -> 1.0032
                ToneVoice.HARP -> 1.0024
                else -> 1.0
            }
            for (i in 0 until durSamples) {
                val outIdx = startIdx + i
                if (outIdx >= totalSamples) break
                val frac = i.toDouble() / durSamples
                val t = i.toDouble() / SAMPLE_RATE
                val smoothFrac = 0.5 - 0.5 * kotlin.math.cos(PI * frac)
                val baseFreq = step.startHz + (step.endHz - step.startHz) * smoothFrac
                val vibrato = if (step.voice == ToneVoice.MUSIC_BOX || step.voice == ToneVoice.BREATH) {
                    1.0 + 0.0026 * sin(2.0 * PI * 4.8 * t) * (1.0 - exp(-6.0 * t))
                } else {
                    1.0
                }
                val freq = baseFreq * vibrato
                phase += (2.0 * PI * freq) / SAMPLE_RATE
                shimmerPhase += (2.0 * PI * freq * detune) / SAMPLE_RATE

                val wave = when (step.voice) {
                    ToneVoice.HARP -> {
                        val attack = 1.0 - exp(-46.0 * t)
                        val decay = exp(-3.4 * frac)
                        val body = sin(phase) +
                            0.18 * sin(2.0 * phase) * exp(-6.2 * frac) +
                            0.045 * sin(3.0 * phase) * exp(-10.5 * frac) +
                            0.12 * sin(shimmerPhase)
                        body * attack * decay
                    }
                    ToneVoice.MUSIC_BOX -> {
                        val attack = 1.0 - exp(-38.0 * t)
                        val decay = exp(-2.9 * frac)
                        val bell = sin(phase) +
                            0.13 * sin(2.0 * phase) * exp(-4.8 * frac) +
                            0.045 * sin(3.0 * phase) * exp(-8.5 * frac) +
                            0.14 * sin(shimmerPhase)
                        bell * attack * decay
                    }
                    ToneVoice.HEARTBEAT -> {
                        val attack = 1.0 - exp(-30.0 * t)
                        val decay = exp(-4.6 * frac)
                        (sin(phase) + 0.14 * sin(2.0 * phase) * exp(-7.0 * frac)) * attack * decay
                    }
                    ToneVoice.BREATH -> {
                        val attack = 1.0 - exp(-18.0 * t)
                        val decay = exp(-2.6 * frac)
                        (sin(phase) + 0.12 * sin(2.0 * phase) * exp(-4.0 * frac)) * attack * decay
                    }
                }
                dry[outIdx] += wave * step.gain
            }
        }

        // Dreamy warm room reflections (filtered echo tail) for a romantic music-box atmosphere.
        val wet = DoubleArray(totalSamples)
        val taps = arrayOf(
            Pair((0.088 * SAMPLE_RATE).toInt(), echoMix * 0.62),
            Pair((0.172 * SAMPLE_RATE).toInt(), echoMix * 0.36),
            Pair((0.264 * SAMPLE_RATE).toInt(), echoMix * 0.18)
        )
        for (i in 0 until totalSamples) {
            var acc = dry[i]
            for ((delaySamples, gain) in taps) {
                if (i >= delaySamples) {
                    acc += dry[i - delaySamples] * gain
                }
            }
            wet[i] = acc
        }

        // Gentle 1-pole low-pass filter to velvet-smooth digital edges, plus click-free fade-out.
        val filtered = DoubleArray(totalSamples)
        var lp = 0.0
        var maxAbs = 0.0
        val fadeSamples = (0.045 * SAMPLE_RATE).toInt().coerceAtLeast(1)
        for (i in 0 until totalSamples) {
            lp += 0.58 * (wet[i] - lp)
            val tailFade = if (i >= totalSamples - fadeSamples) {
                val r = (totalSamples - 1 - i).toDouble() / fadeSamples
                r.coerceIn(0.0, 1.0)
            } else {
                1.0
            }
            val sample = lp * tailFade
            filtered[i] = sample
            val mag = abs(sample)
            if (mag > maxAbs) maxAbs = mag
        }

        val scale = if (maxAbs > 1e-6) {
            (targetPeak * 32_000.0) / maxAbs
        } else {
            0.0
        }
        return ShortArray(totalSamples) { i ->
            (filtered[i] * scale).toInt().coerceIn(-32767, 32767).toShort()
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
