package com.example.core.audio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.util.Base64
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
    private var captureJob: Job? = null

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _isSpeakerOn = MutableStateFlow(false)
    val isSpeakerOn: StateFlow<Boolean> = _isSpeakerOn.asStateFlow()

    @SuppressLint("MissingPermission")
    fun startAudioStream() {
        stopAudioStream()
        runCatching { audioManager?.mode = AudioManager.MODE_IN_COMMUNICATION }
        val minRecBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(FRAME_BYTES * 2)

        val minPlayBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(FRAME_BYTES * 2)

        runCatching {
            val builtTrack = AudioTrack.Builder()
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
                .build()
            if (builtTrack.state == AudioTrack.STATE_INITIALIZED) {
                audioTrack = builtTrack
                builtTrack.play()
            } else {
                runCatching { builtTrack.release() }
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
                    builtRec.startRecording()
                } else {
                    runCatching { builtRec.release() }
                }
            }
        }

        captureJob = scope.launch(Dispatchers.IO) {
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
                    delay(20)
                }
            }
        }
    }

    fun playIncomingAudioFrame(base64Pcm: String) {
        val track = audioTrack ?: return
        runCatching {
            val bytes = Base64.decode(base64Pcm, Base64.NO_WRAP)
            track.write(bytes, 0, bytes.size)
        }
    }

    fun toggleMute() {
        _isMuted.value = !_isMuted.value
    }

    fun toggleSpeaker() {
        val next = !_isSpeakerOn.value
        _isSpeakerOn.value = next
        @Suppress("DEPRECATION")
        runCatching { audioManager?.isSpeakerphoneOn = next }
    }

    fun stopAudioStream() {
        captureJob?.cancel()
        captureJob = null
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
        runCatching { audioTrack?.stop() }
        runCatching { audioTrack?.release() }
        audioTrack = null
        runCatching {
            @Suppress("DEPRECATION")
            audioManager?.isSpeakerphoneOn = false
            audioManager?.mode = AudioManager.MODE_NORMAL
        }
        _isMuted.value = false
        _isSpeakerOn.value = false
    }

    companion object {
        private const val SAMPLE_RATE = 16_000
        private const val FRAME_BYTES = 1280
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

    fun playFile(file: File, onComplete: () -> Unit) {
        stopPlayback()
        runCatching {
            player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener { onComplete() }
                start()
            }
        }.onFailure { onComplete() }
    }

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

        val notesHz = when (trackId) {
            "moonlight" -> doubleArrayOf(261.63, 329.63, 392.00, 493.88, 392.00, 329.63)
            "rose_waltz" -> doubleArrayOf(293.66, 369.99, 440.00, 587.33, 440.00, 369.99)
            else -> doubleArrayOf(220.00, 277.18, 329.63, 440.00, 329.63, 277.18)
        }

        playJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val sr = 22_050
                val noteSamples = (sr * 0.65).toInt()
                val pcm = ShortArray(noteSamples)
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
                    .setBufferSizeInBytes(noteSamples * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                if (audioTrack.state != AudioTrack.STATE_INITIALIZED) {
                    runCatching { audioTrack.release() }
                    return@runCatching
                }
                track = audioTrack
                audioTrack.play()

                var idx = 0
                while (isActive) {
                    val freq = notesHz[idx % notesHz.size]
                    for (i in 0 until noteSamples) {
                        val t = i.toDouble() / sr
                        val envelope = exp(-2.6 * t) * (1.0 - exp(-40.0 * t))
                        val wave = sin(2.0 * PI * freq * t) + 0.3 * sin(4.0 * PI * freq * t)
                        pcm[i] = (wave * envelope * 4200.0).toInt().coerceIn(-32767, 32767).toShort()
                    }
                    audioTrack.write(pcm, 0, pcm.size)
                    idx++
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
