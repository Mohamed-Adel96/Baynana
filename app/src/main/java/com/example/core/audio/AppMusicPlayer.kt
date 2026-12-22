package com.example.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.annotation.RawRes
import com.example.R

enum class AppMusicTrack(
    val id: String,
    @RawRes val rawResId: Int,
    val labelAr: String,
    val labelEn: String
) {
    DEFAULT(
        id = "DEFAULT",
        rawResId = R.raw.app_music_default,
        labelAr = "افتراضى",
        labelEn = "Default"
    ),
    DEFAULT_2(
        id = "DEFAULT_2",
        rawResId = R.raw.app_music_default_2,
        labelAr = "افتراضى 2",
        labelEn = "Default 2"
    ),
    EGYPTIAN_1(
        id = "EGYPTIAN_1",
        rawResId = R.raw.app_music_egyptian_1,
        labelAr = "مصرى 1",
        labelEn = "Egyptian 1"
    ),
    EGYPTIAN_2(
        id = "EGYPTIAN_2",
        rawResId = R.raw.app_music_egyptian_2,
        labelAr = "مصرى 2",
        labelEn = "Egyptian 2"
    );

    fun label(isArabic: Boolean): String = if (isArabic) labelAr else labelEn

    companion object {
        fun fromId(rawId: String?): AppMusicTrack {
            val normalized = rawId?.trim()?.uppercase()
            return entries.firstOrNull { it.id == normalized } ?: DEFAULT
        }
    }
}

/**
 * Looping background music player for Baynana.
 * Disabled by default; plays softly when enabled while app is foreground and no call/splash video is active.
 */
class AppMusicPlayer(private val context: Context) {
    private var mediaPlayer: MediaPlayer? = null
    private var currentTrackId: String? = null
    private var isPrepared: Boolean = false
    private var wantsPlayback: Boolean = false

    @Synchronized
    fun update(enabled: Boolean, trackId: String, allowPlayback: Boolean) {
        if (!enabled) {
            wantsPlayback = false
            releaseInternal()
            return
        }

        val targetTrack = AppMusicTrack.fromId(trackId)
        wantsPlayback = allowPlayback

        if (!allowPlayback) {
            pauseInternal()
            return
        }

        if (mediaPlayer != null && currentTrackId == targetTrack.id) {
            if (isPrepared) {
                runCatching {
                    if (mediaPlayer?.isPlaying == false) {
                        mediaPlayer?.start()
                    }
                }
            }
            return
        }

        startTrackInternal(targetTrack)
    }

    @Synchronized
    private fun startTrackInternal(track: AppMusicTrack) {
        releaseInternal()
        currentTrackId = track.id
        isPrepared = false

        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                context.resources.openRawResourceFd(track.rawResId).use { afd ->
                    setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                }
                isLooping = true
                setVolume(BACKGROUND_VOLUME, BACKGROUND_VOLUME)
                setOnPreparedListener { player ->
                    synchronized(this@AppMusicPlayer) {
                        if (mediaPlayer !== player) {
                            runCatching { player.release() }
                            return@setOnPreparedListener
                        }
                        isPrepared = true
                        if (wantsPlayback) {
                            runCatching { player.start() }
                        }
                    }
                }
                setOnErrorListener { player, _, _ ->
                    synchronized(this@AppMusicPlayer) {
                        if (mediaPlayer === player) {
                            releaseInternal()
                        }
                    }
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
        }.onFailure {
            releaseInternal()
        }
    }

    private fun pauseInternal() {
        val mp = mediaPlayer ?: return
        if (isPrepared) {
            runCatching {
                if (mp.isPlaying) mp.pause()
            }
        }
    }

    @Synchronized
    fun release() {
        wantsPlayback = false
        releaseInternal()
    }

    private fun releaseInternal() {
        val mp = mediaPlayer
        mediaPlayer = null
        currentTrackId = null
        isPrepared = false
        if (mp != null) {
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.release() }
        }
    }

    companion object {
        private const val BACKGROUND_VOLUME = 0.36f
    }
}
