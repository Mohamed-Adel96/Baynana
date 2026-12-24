package com.example.core.audio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.util.Base64
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class VoiceCallEngine(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onOutgoingAudioFrame: (String, Long) -> Unit
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var autoGainControl: AutomaticGainControl? = null
    private var captureJob: Job? = null
    private var playbackJob: Job? = null
    private var playbackChannel: Channel<Pair<Long, ByteArray>>? = null
    @Volatile private var lastPlayedSeq: Long = -1L
    private var toneJob: Job? = null
    private var toneTrack: AudioTrack? = null
    private var ringtonePlayer: MediaPlayer? = null
    @Volatile private var ringtoneMutedForCall: Boolean = false
    var customRingtonePathProvider: () -> String? = { null }

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _isSpeakerOn = MutableStateFlow(false)
    val isSpeakerOn: StateFlow<Boolean> = _isSpeakerOn.asStateFlow()

    fun startOutgoingRingback() {
        stopCallTones()
        toneJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val sr = 22_050
                val burstSamples = (sr * 0.90).toInt()
                val pcm = ShortArray(burstSamples)
                for (i in 0 until burstSamples) {
                    val t = i.toDouble() / sr
                    val fadeIn = (t / 0.04).coerceIn(0.0, 1.0)
                    val fadeOut = ((0.90 - t) / 0.08).coerceIn(0.0, 1.0)
                    val env = fadeIn * fadeOut
                    val wave = 0.55 * sin(2.0 * PI * 440.0 * t) + 0.45 * sin(2.0 * PI * 480.0 * t)
                    pcm[i] = (wave * env * 6500.0).toInt().coerceIn(-32767, 32767).toShort()
                }
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sr)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(burstSamples * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                if (track.state != AudioTrack.STATE_INITIALIZED) {
                    runCatching { track.release() }
                    return@runCatching
                }
                toneTrack = track
                track.play()
                while (isActive) {
                    track.write(pcm, 0, pcm.size)
                    delay(2200)
                }
            }
        }
    }

    fun muteIncomingRingtone() {
        ringtoneMutedForCall = true
        stopCallTones()
    }

    fun startIncomingRingtone() {
        stopCallTones()
        ringtoneMutedForCall = false
        toneJob = scope.launch(Dispatchers.IO) {
            val vibrator = obtainVibrator()
            val customPath = customRingtonePathProvider()?.takeIf { it.isNotBlank() }
            val customFile = customPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
            if (customFile != null) {
                val startedCustom = runCatching {
                    val mp = MediaPlayer().apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                        )
                        setDataSource(customFile.absolutePath)
                        isLooping = true
                        prepare()
                    }
                    if (ringtoneMutedForCall || !isActive) {
                        runCatching { mp.release() }
                        return@launch
                    }
                    mp.start()
                    ringtonePlayer = mp
                    true
                }.getOrDefault(false)
                if (startedCustom) {
                    while (isActive && !ringtoneMutedForCall) {
                        triggerRingVibration(vibrator)
                        delay(1500)
                    }
                    return@launch
                }
            }

            val sr = 22_050
            val notesHz = doubleArrayOf(523.25, 659.25, 783.99, 1046.50, 783.99)
            val noteSamples = (sr * 0.24).toInt()
            val totalSamples = noteSamples * notesHz.size
            val melody = ShortArray(totalSamples)
            notesHz.forEachIndexed { idx, freq ->
                val base = idx * noteSamples
                for (i in 0 until noteSamples) {
                    val t = i.toDouble() / sr
                    val env = exp(-4.8 * t) * (1.0 - exp(-65.0 * t))
                    val wave = sin(2.0 * PI * freq * t) + 0.35 * sin(4.0 * PI * freq * t)
                    melody[base + i] = (wave * env * 12500.0).toInt().coerceIn(-32767, 32767).toShort()
                }
            }
            runCatching {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sr)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(totalSamples * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                if (track.state != AudioTrack.STATE_INITIALIZED) {
                    runCatching { track.release() }
                    return@runCatching
                }
                toneTrack = track
                track.play()
                while (isActive && !ringtoneMutedForCall) {
                    triggerRingVibration(vibrator)
                    track.write(melody, 0, melody.size)
                    delay(1450)
                }
            }
        }
    }

    fun stopCallTones() {
        toneJob?.cancel()
        toneJob = null
        runCatching { ringtonePlayer?.stop() }
        runCatching { ringtonePlayer?.release() }
        ringtonePlayer = null
        runCatching { toneTrack?.stop() }
        runCatching { toneTrack?.release() }
        toneTrack = null
        runCatching { obtainVibrator()?.cancel() }
    }

    @Suppress("DEPRECATION")
    private fun obtainVibrator(): android.os.Vibrator? {
        return runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? android.os.VibratorManager)?.defaultVibrator
            } else {
                context.getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator
            }
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun triggerRingVibration(vibrator: android.os.Vibrator?) {
        if (vibrator == null || !vibrator.hasVibrator()) return
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                vibrator.vibrate(
                    android.os.VibrationEffect.createWaveform(longArrayOf(0, 320, 180, 320), -1)
                )
            } else {
                vibrator.vibrate(longArrayOf(0, 320, 180, 320), -1)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startAudioStream() {
        stopCallTones()
        stopAudioStream()
        lastPlayedSeq = -1L
        runCatching { audioManager?.mode = AudioManager.MODE_IN_COMMUNICATION }
        val minRecBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(FRAME_BYTES * 3)

        val minPlayBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(FRAME_BYTES * 3)

        runCatching {
            val builder = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minPlayBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            }
            val builtTrack = builder.build()
            if (builtTrack.state == AudioTrack.STATE_INITIALIZED) {
                audioTrack = builtTrack
                builtTrack.play()
            } else {
                runCatching { builtTrack.release() }
            }
        }

        val ch = Channel<Pair<Long, ByteArray>>(
            capacity = 8,
            onBufferOverflow = BufferOverflow.DROP_OLDEST
        )
        playbackChannel = ch
        playbackJob = scope.launch(Dispatchers.IO) {
            runCatching { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO) }
            for ((seq, bytes) in ch) {
                if (seq >= 0L && lastPlayedSeq >= 0L && seq <= lastPlayedSeq && (lastPlayedSeq - seq) < 120L) {
                    continue
                }
                if (seq >= 0L) lastPlayedSeq = seq
                val track = audioTrack ?: continue
                runCatching {
                    track.write(bytes, 0, bytes.size, AudioTrack.WRITE_BLOCKING)
                }
            }
        }

        val hasMicPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (hasMicPerm) {
            runCatching {
                val builtRec = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minRecBuf
                )
                if (builtRec.state == AudioRecord.STATE_INITIALIZED) {
                    audioRecord = builtRec
                    attachHardwareDspEffects(builtRec.audioSessionId)
                    builtRec.startRecording()
                } else {
                    runCatching { builtRec.release() }
                }
            }
        }

        captureJob = scope.launch(Dispatchers.IO) {
            runCatching { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO) }
            val buffer = ByteArray(FRAME_BYTES)
            var seq = 0L
            while (isActive) {
                val rec = audioRecord
                val read = if (rec != null && rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    runCatching { rec.read(buffer, 0, buffer.size) }.getOrDefault(-1)
                } else {
                    -1
                }
                if (read > 0 && !_isMuted.value) {
                    val encoded = Base64.encodeToString(buffer.copyOf(read), Base64.NO_WRAP)
                    onOutgoingAudioFrame(encoded, seq++)
                } else {
                    delay(10)
                }
            }
        }
    }

    private fun attachHardwareDspEffects(audioSessionId: Int) {
        if (audioSessionId == AudioManager.ERROR || audioSessionId <= 0) return
        runCatching {
            if (AcousticEchoCanceler.isAvailable()) {
                echoCanceler = AcousticEchoCanceler.create(audioSessionId)?.apply { enabled = true }
            }
        }
        runCatching {
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = NoiseSuppressor.create(audioSessionId)?.apply { enabled = true }
            }
        }
        runCatching {
            if (AutomaticGainControl.isAvailable()) {
                autoGainControl = AutomaticGainControl.create(audioSessionId)?.apply { enabled = true }
            }
        }
    }

    fun playIncomingAudioFrame(base64Pcm: String, sequence: Long = -1L) {
        val ch = playbackChannel ?: return
        runCatching {
            val bytes = Base64.decode(base64Pcm, Base64.NO_WRAP)
            if (bytes.isNotEmpty()) {
                ch.trySend(sequence to bytes)
            }
        }
    }

    fun toggleMute() {
        _isMuted.value = !_isMuted.value
    }

    fun toggleSpeaker() {
        val next = !_isSpeakerOn.value
        _isSpeakerOn.value = next
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                val am = audioManager ?: return@runCatching
                if (next) {
                    val speaker = am.availableCommunicationDevices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                    }
                    if (speaker != null) am.setCommunicationDevice(speaker)
                } else {
                    am.clearCommunicationDevice()
                }
            } else {
                @Suppress("DEPRECATION")
                audioManager?.isSpeakerphoneOn = next
            }
        }
    }

    fun stopAudioStream() {
        stopCallTones()
        captureJob?.cancel()
        captureJob = null
        playbackJob?.cancel()
        playbackJob = null
        runCatching { playbackChannel?.close() }
        playbackChannel = null
        lastPlayedSeq = -1L
        runCatching { echoCanceler?.release() }
        echoCanceler = null
        runCatching { noiseSuppressor?.release() }
        noiseSuppressor = null
        runCatching { autoGainControl?.release() }
        autoGainControl = null
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
        runCatching { audioTrack?.stop() }
        runCatching { audioTrack?.release() }
        audioTrack = null
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                audioManager?.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                audioManager?.isSpeakerphoneOn = false
            }
            audioManager?.mode = AudioManager.MODE_NORMAL
        }
        _isMuted.value = false
        _isSpeakerOn.value = false
    }

    companion object {
        const val SAMPLE_RATE = 24_000
        const val FRAME_BYTES = 960
    }
}

class VoiceNoteRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null
    private var player: MediaPlayer? = null

    fun startRecording(): File? {
        stopRecording()
        val outFile = File(context.filesDir, "voice_notes/note_${System.currentTimeMillis()}.m4a")
        outFile.parentFile?.mkdirs()
        return runCatching {
            val mr = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(64_000)
                setAudioSamplingRate(22_050)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }
            recorder = mr
            currentFile = outFile
            outFile
        }.getOrNull()
    }

    fun stopRecording(): File? {
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        val file = currentFile
        currentFile = null
        return file?.takeIf { it.exists() && it.length() > 0 }
    }

    fun cancelRecording() {
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        val file = currentFile
        currentFile = null
        runCatching { file?.delete() }
    }

    fun playFile(file: File, speed: Float = 1f, startMs: Int = 0, onComplete: () -> Unit) {
        stopPlayback()
        runCatching {
            player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                if (startMs > 0) seekTo(startMs.coerceIn(0, duration.coerceAtLeast(0)))
                if (speed != 1f) {
                    runCatching {
                        playbackParams = playbackParams.setSpeed(speed.coerceIn(0.5f, 2.5f))
                    }
                }
                setOnCompletionListener { onComplete() }
                start()
            }
        }.onFailure { onComplete() }
    }

    fun setPlaybackSpeed(speed: Float) {
        runCatching {
            player?.let { mp ->
                val wasPlaying = mp.isPlaying
                mp.playbackParams = mp.playbackParams.setSpeed(speed.coerceIn(0.5f, 2.5f))
                if (!wasPlaying) mp.pause()
            }
        }
    }

    fun seekTo(positionMs: Int) {
        runCatching {
            player?.let { mp ->
                val dur = mp.duration.coerceAtLeast(0)
                mp.seekTo(positionMs.coerceIn(0, dur))
            }
        }
    }

    fun getCurrentPositionMs(): Int = runCatching { player?.currentPosition ?: 0 }.getOrDefault(0)

    fun getDurationMs(): Int = runCatching { player?.duration ?: 0 }.getOrDefault(0)

    fun isPlaying(): Boolean = runCatching { player?.isPlaying == true }.getOrDefault(false)

    fun stopPlayback() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
    }
}

class AmbientMusicPlayer(private val scope: CoroutineScope) {
    private var playJob: Job? = null
    private var track: AudioTrack? = null

    fun playMelody(trackId: String) {
        stop()
        if (trackId == "none") return

        // Romantic lush chord progressions (bass, harmony1, harmony2, harmony3, melody arpeggio)
        val chords: Array<DoubleArray> = when (trackId) {
            "rose_waltz" -> arrayOf(
                // Amaj7 -> F#m9 -> Dmaj7 -> E9
                doubleArrayOf(220.00, 277.18, 329.63, 415.30, 554.37, 659.25),
                doubleArrayOf(185.00, 220.00, 277.18, 329.63, 415.30, 493.88),
                doubleArrayOf(146.83, 220.00, 277.18, 369.99, 440.00, 554.37),
                doubleArrayOf(164.81, 246.94, 329.63, 415.30, 493.88, 659.25)
            )
            else -> arrayOf(
                // Moonlight: Fmaj9 -> Dm9 -> Bbmaj7 -> C9sus4
                doubleArrayOf(174.61, 220.00, 261.63, 329.63, 392.00, 523.25),
                doubleArrayOf(146.83, 220.00, 261.63, 329.63, 349.23, 440.00),
                doubleArrayOf(116.54, 174.61, 220.00, 293.66, 349.23, 523.25),
                doubleArrayOf(130.81, 196.00, 261.63, 293.66, 349.23, 440.00)
            )
        }
        val stepSeconds = if (trackId == "rose_waltz") 0.56 else 0.64
        val arpPattern = if (trackId == "rose_waltz") intArrayOf(0, 2, 4, 3, 5, 4) else intArrayOf(0, 1, 2, 4, 5, 3, 4, 2)

        playJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val sr = 22_050
                val chunkSamples = (sr * stepSeconds).toInt()
                val pcm = ShortArray(chunkSamples)
                val delayLen = (sr * 0.28).toInt()
                val delayBuf = DoubleArray(delayLen)
                var delayIdx = 0
                var lpState = 0.0
                val lpAlpha = 0.28

                val minBuf = AudioTrack.getMinBufferSize(
                    sr,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(chunkSamples * 2)
                val audioTrack = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sr)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(maxOf(minBuf, chunkSamples * 2))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                if (audioTrack.state != AudioTrack.STATE_INITIALIZED) {
                    runCatching { audioTrack.release() }
                    return@runCatching
                }
                track = audioTrack
                audioTrack.play()

                var globalStep = 0
                while (isActive) {
                    val stepsPerChord = arpPattern.size
                    val chordIdx = (globalStep / stepsPerChord) % chords.size
                    val arpPos = globalStep % stepsPerChord
                    val chord = chords[chordIdx]
                    val melFreq = chord[arpPattern[arpPos]]
                    val isAccent = arpPos == 0
                    val chordTimeBase = arpPos * stepSeconds

                    for (i in 0 until chunkSamples) {
                        val tLocal = i.toDouble() / sr
                        val tChord = chordTimeBase + tLocal
                        val totalChordDur = stepsPerChord * stepSeconds

                        // Gentle harp / music-box plucked note with soft vibrato & warm octave harmonic
                        val vib = 1.0 + 0.0022 * sin(2.0 * PI * 4.8 * tLocal)
                        val noteEnv = (1.0 - exp(-26.0 * tLocal)) * exp(-2.05 * tLocal)
                        val shimmer = sin(2.0 * PI * (melFreq * 1.0025) * tLocal) * 0.14
                        val harp = (sin(2.0 * PI * melFreq * vib * tLocal) +
                            0.18 * sin(4.0 * PI * melFreq * tLocal) * exp(-3.5 * tLocal) +
                            shimmer) * noteEnv * (if (isAccent) 0.56 else 0.44)

                        // Warm sustained romantic pad bed underneath
                        val padFadeIn = (1.0 - exp(-1.8 * tChord))
                        val padFadeOut = ((totalChordDur - tChord) / 0.9).coerceIn(0.0, 1.0)
                        val padEnv = padFadeIn * padFadeOut * 0.13
                        val pad = (
                            sin(2.0 * PI * chord[0] * tChord) * 0.50 +
                                sin(2.0 * PI * chord[1] * tChord) * 0.28 +
                                sin(2.0 * PI * chord[2] * tChord) * 0.22
                            ) * padEnv

                        val dry = harp + pad
                        // Soft room echo / delay tail
                        val delayed = delayBuf[delayIdx]
                        val wet = dry + delayed * 0.36
                        delayBuf[delayIdx] = dry + delayed * 0.42
                        delayIdx = (delayIdx + 1) % delayLen

                        // Single-pole low-pass warmth smoothing
                        lpState += lpAlpha * (wet - lpState)
                        val sample = (lpState * 8200.0).toInt().coerceIn(-32767, 32767)
                        pcm[i] = sample.toShort()
                    }
                    audioTrack.write(pcm, 0, pcm.size)
                    globalStep++
                }
            }
        }
    }

    fun stop() {
        playJob?.cancel()
        playJob = null
        runCatching { track?.stop() }
        runCatching { track?.release() }
        track = null
    }
}
