package com.example.data.backup

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.CalendarContract
import android.provider.MediaStore
import android.util.Base64
import com.example.core.chat.ChatMediaAttachment
import com.example.core.chat.ChatMediaBatchUtils
import com.example.core.crypto.CryptoManager
import com.example.core.time.EpochDayUtils
import com.example.data.db.ActivityNotificationEntity
import com.example.data.db.AlbumEntity
import com.example.data.db.BaynanaDatabase
import com.example.data.db.CalendarItemEntity
import com.example.data.db.ChatMessageEntity
import com.example.data.db.LoveLetterEntity
import com.example.data.db.MemoryPhotoEntity
import com.example.data.db.SharedNoteEntity
import com.example.data.prefs.AppPreferencesStore
import com.example.data.prefs.HomeCoverEntry
import com.example.data.prefs.LanguageMode
import com.example.data.prefs.SocialLinkItem
import com.example.ui.theme.ThemeMode
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.first
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream

@JsonClass(generateAdapter = true)
data class ProfileBackup(
    val myDisplayName: String = "",
    val myNickname: String = "",
    val myAge: Int? = null,
    val myGovernorate: String = "",
    val myCity: String = "",
    val myBirthdayEpochDay: Long? = null,
    val myMood: String = "🥰",
    val myWeather: String = "☀️",
    val myLocationLabel: String = "",
    val myStatusMessage: String = "",
    val myStatusEmoji: String = "",
    val myGender: String = "",
    val mySocialLinks: List<SocialLinkItem> = emptyList(),
    val myAvatarBase64: String? = null,
    val homeCoverBase64: String? = null,
    val homeCoverPreset: Int = 0,
    val homeCoverGallery: List<HomeCoverBackup> = emptyList(),
    val floatingHomeHeartsEnabled: Boolean = false,
    val soundEffectsEnabled: Boolean = false,
    val appMusicEnabled: Boolean = false,
    val appMusicTrack: String = "DEFAULT",
    val partnerName: String = "",
    val partnerNickname: String = "",
    val partnerCustomNickname: String = "",
    val themeMode: String = ThemeMode.AUTO.name,
    val languageMode: String = LanguageMode.AUTO.name
)

@JsonClass(generateAdapter = true)
data class HomeCoverBackup(
    val id: String,
    val addedBy: String = "ME",
    val imageBase64: String? = null
)

@JsonClass(generateAdapter = true)
data class ChatMediaItemBackup(
    val id: String,
    val mediaName: String = "",
    val isVideo: Boolean = false,
    val mediaBase64: String? = null
)

@JsonClass(generateAdapter = true)
data class EncryptedArchiveBundle(
    val version: Int = 4,
    val exportedAt: Long = System.currentTimeMillis(),
    val profile: ProfileBackup? = null,
    val messages: List<ChatMessageBackup> = emptyList(),
    val memories: List<MemoryPhotoBackup> = emptyList(),
    val albums: List<AlbumBackup> = emptyList(),
    val letters: List<LoveLetterBackup> = emptyList(),
    val notes: List<SharedNoteBackup> = emptyList(),
    val calendarItems: List<CalendarBackup> = emptyList(),
    val notifications: List<NotificationBackup> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ChatMessageBackup(
    val id: String,
    val senderId: String,
    val msgType: String,
    val text: String,
    val stickerId: String? = null,
    val mediaName: String? = null,
    val mediaBase64: String? = null,
    val mediaItems: List<ChatMediaItemBackup> = emptyList(),
    val replyToId: String? = null,
    val recalled: Boolean = false,
    val isFavorite: Boolean = false,
    val isEdited: Boolean = false,
    val editedAt: Long = 0L,
    val epochDay: Long,
    val createdAt: Long
)

@JsonClass(generateAdapter = true)
data class MemoryPhotoBackup(
    val id: String,
    val storyDateEpochDay: Long,
    val albumName: String,
    val caption: String,
    val mediaBase64: String? = null,
    val isGifSelfie: Boolean = false,
    val isFavorite: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long
)

@JsonClass(generateAdapter = true)
data class LoveLetterBackup(
    val id: String,
    val senderId: String,
    val senderName: String,
    val title: String,
    val body: String,
    val stationeryId: String,
    val musicTrackId: String,
    val deliverAt: Long,
    val isOpened: Boolean = true,
    val createdAt: Long
)

@JsonClass(generateAdapter = true)
data class AlbumBackup(
    val id: String,
    val name: String,
    val coverBase64: String? = null,
    val createdAt: Long,
    val updatedAt: Long
)

@JsonClass(generateAdapter = true)
data class SharedNoteBackup(
    val id: String,
    val title: String,
    val content: String,
    val mode: String,
    val authorId: String,
    val displayEpochDay: Long,
    val isDraft: Boolean = false,
    val isFavorite: Boolean = false,
    val updatedAt: Long
)

@JsonClass(generateAdapter = true)
data class CalendarBackup(
    val id: String,
    val kind: String,
    val title: String,
    val notes: String,
    val epochDay: Long,
    val timeMinutes: Int,
    val alertMinutes: Int = -1,
    val countFromDayOne: Boolean,
    val repeatAnnually: Boolean,
    val showOnHome: Boolean,
    val colorTag: String,
    val updatedAt: Long
)

@JsonClass(generateAdapter = true)
data class NotificationBackup(
    val id: String,
    val kind: String,
    val titleAr: String,
    val titleEn: String,
    val bodyAr: String,
    val bodyEn: String,
    val isRead: Boolean,
    val createdAt: Long
)

class BackupAndTransferManager(
    private val context: Context,
    private val db: BaynanaDatabase,
    private val prefsStore: AppPreferencesStore,
    private val crypto: CryptoManager
) {
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val bundleAdapter = moshi.adapter(EncryptedArchiveBundle::class.java)

    suspend fun exportEncryptedArchive(uri: Uri, password: String): Boolean {
        return runCatching {
            val encrypted = exportEncryptedArchiveBytes(password) ?: return false
            context.contentResolver.openOutputStream(uri)?.use { it.write(encrypted) } ?: error("No stream")
            true
        }.getOrDefault(false)
    }

    suspend fun exportEncryptedArchiveBytes(password: String): ByteArray? {
        return runCatching {
            val s = prefsStore.settingsFlow.first()
            val profile = ProfileBackup(
                myDisplayName = s.myDisplayName,
                myNickname = s.myNickname,
                myAge = s.myAge,
                myGovernorate = s.myGovernorate,
                myCity = s.myCity,
                myBirthdayEpochDay = s.myBirthdayEpochDay,
                myMood = s.myMood,
                myWeather = s.myWeather,
                myLocationLabel = s.myLocationLabel,
                myStatusMessage = s.myStatusMessage,
                myStatusEmoji = s.myStatusEmoji,
                myGender = s.myGender,
                mySocialLinks = s.mySocialLinks,
                myAvatarBase64 = encodeFileSafe(s.myAvatarPath, maxBytes = 12 * 1024 * 1024),
                homeCoverBase64 = encodeFileSafe(s.homeCoverUri, maxBytes = 12 * 1024 * 1024),
                homeCoverPreset = s.homeCoverPreset,
                homeCoverGallery = s.homeCoverGallery.mapNotNull { entry ->
                    encodeFileSafe(entry.path, maxBytes = 12 * 1024 * 1024)?.let { b64 ->
                        HomeCoverBackup(id = entry.id, addedBy = entry.addedBy, imageBase64 = b64)
                    }
                },
                floatingHomeHeartsEnabled = s.floatingHomeHeartsEnabled,
                soundEffectsEnabled = s.soundEffectsEnabled,
                appMusicEnabled = s.appMusicEnabled,
                appMusicTrack = s.appMusicTrack,
                partnerName = s.partnerName,
                partnerNickname = s.partnerNickname,
                partnerCustomNickname = s.partnerCustomNickname,
                themeMode = s.themeMode.name,
                languageMode = s.languageMode.name
            )

            val bundle = EncryptedArchiveBundle(
                version = 4,
                profile = profile,
                messages = db.chatDao().getAllMessages().map {
                    val batchBackups = ChatMediaBatchUtils.parseAttachments(it.mediaItemsJson).mapNotNull { att ->
                        encodeFileSafe(att.localPath, maxBytes = 20 * 1024 * 1024)?.let { b64 ->
                            ChatMediaItemBackup(
                                id = att.id,
                                mediaName = att.mediaName,
                                isVideo = att.isVideo,
                                mediaBase64 = b64
                            )
                        }
                    }
                    ChatMessageBackup(
                        id = it.id,
                        senderId = it.senderId,
                        msgType = it.msgType,
                        text = it.text,
                        stickerId = it.stickerId,
                        mediaName = it.mediaName,
                        mediaBase64 = encodeFileSafe(it.localFilePath, maxBytes = 25 * 1024 * 1024),
                        mediaItems = batchBackups,
                        replyToId = it.replyToId,
                        recalled = it.recalled,
                        isFavorite = it.isFavorite,
                        isEdited = it.isEdited,
                        editedAt = it.editedAt,
                        epochDay = it.epochDay,
                        createdAt = it.createdAt
                    )
                },
                memories = db.memoryPhotoDao().getAllMemories().map {
                    MemoryPhotoBackup(
                        id = it.id,
                        storyDateEpochDay = it.storyDateEpochDay,
                        albumName = it.albumName,
                        caption = it.caption,
                        mediaBase64 = encodeFileSafe(it.localImagePath, maxBytes = 25 * 1024 * 1024),
                        isGifSelfie = it.isGifSelfie,
                        isFavorite = it.isFavorite,
                        createdAt = it.createdAt,
                        updatedAt = it.updatedAt
                    )
                },
                albums = db.albumDao().getAllAlbums().map {
                    AlbumBackup(
                        id = it.id,
                        name = it.name,
                        coverBase64 = encodeFileSafe(it.coverPath, maxBytes = 10 * 1024 * 1024),
                        createdAt = it.updatedAt,
                        updatedAt = it.updatedAt
                    )
                },
                letters = db.loveLetterDao().getAllLetters().map {
                    LoveLetterBackup(
                        it.id, it.senderId, it.senderName, it.title, it.body,
                        it.stationeryId, it.musicTrackId, it.deliverAt, it.isOpened, it.createdAt
                    )
                },
                notes = db.sharedNoteDao().getAllNotes().map {
                    SharedNoteBackup(
                        it.id, it.title, it.content, it.mode, it.authorId,
                        it.displayEpochDay, it.isDraft, it.isFavorite, it.updatedAt
                    )
                },
                calendarItems = db.calendarDao().getAllItems().map {
                    CalendarBackup(
                        it.id, it.kind, it.title, it.notes, it.epochDay, it.timeMinutes,
                        it.alertMinutes, it.countFromDayOne, it.repeatAnnually,
                        it.showOnHome, it.colorTag, it.updatedAt
                    )
                },
                notifications = db.notificationDao().getAllNotifications().map {
                    NotificationBackup(
                        id = it.id,
                        kind = it.kind,
                        titleAr = it.titleAr,
                        titleEn = it.titleEn,
                        bodyAr = it.bodyAr,
                        bodyEn = it.bodyEn,
                        isRead = it.isRead,
                        createdAt = it.createdAt
                    )
                }
            )
            crypto.encryptBackupWithPassword(
                bundleAdapter.toJson(bundle).toByteArray(Charsets.UTF_8),
                password
            )
        }.getOrNull()
    }

    suspend fun importEncryptedArchive(uri: Uri, password: String): Int {
        return runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use {
                readBoundedBytes(it, MAX_ARCHIVE_IMPORT_BYTES)
            } ?: return -1
            importEncryptedArchiveBytes(bytes, password)
        }.getOrDefault(-1)
    }

    suspend fun importEncryptedArchiveBytes(bytes: ByteArray, password: String): Int {
        return runCatching {
            if (bytes.size > MAX_ARCHIVE_IMPORT_BYTES) return -1
            val json = String(crypto.decryptBackupWithPassword(bytes, password), Charsets.UTF_8)
            val bundle = bundleAdapter.fromJson(json) ?: return -1

            bundle.profile?.let { p ->
                val avatarPath = writeRestoredFile("avatar_${System.currentTimeMillis()}.jpg", p.myAvatarBase64)
                val coverPath = writeRestoredFile("cover_${System.currentTimeMillis()}.jpg", p.homeCoverBase64)
                prefsStore.updateMyProfile(
                    displayName = p.myDisplayName,
                    myNickname = p.myNickname,
                    age = p.myAge,
                    governorate = p.myGovernorate,
                    city = p.myCity,
                    mood = p.myMood,
                    weather = p.myWeather,
                    locationLabel = p.myLocationLabel,
                    statusMessage = p.myStatusMessage,
                    statusEmoji = p.myStatusEmoji,
                    gender = p.myGender,
                    partnerCustomNickname = p.partnerCustomNickname,
                    birthdayEpochDay = p.myBirthdayEpochDay,
                    socialLinks = p.mySocialLinks,
                    avatarPath = avatarPath
                )
                if (p.homeCoverGallery.isNotEmpty()) {
                    prefsStore.resetHomeDecoration()
                    var restoredCovers = 0
                    p.homeCoverGallery.forEach { cover ->
                        val restoredCoverPath = writeRestoredFile("cover_${cover.id}.jpg", cover.imageBase64)
                        if (restoredCoverPath != null) {
                            prefsStore.addHomeCoverEntry(
                                HomeCoverEntry(
                                    id = cover.id,
                                    path = restoredCoverPath,
                                    addedBy = cover.addedBy
                                )
                            )
                            restoredCovers++
                        }
                    }
                    if (restoredCovers == 0) {
                        prefsStore.setHomeDecoration(coverPath, p.homeCoverPreset)
                    }
                } else {
                    prefsStore.setHomeDecoration(coverPath, p.homeCoverPreset)
                }
                prefsStore.setFloatingHomeHearts(p.floatingHomeHeartsEnabled)
                prefsStore.setSoundEffectsEnabled(p.soundEffectsEnabled)
                prefsStore.setAppMusic(p.appMusicEnabled, p.appMusicTrack)
                runCatching { prefsStore.setThemeMode(ThemeMode.valueOf(p.themeMode)) }
                runCatching { prefsStore.setLanguageMode(LanguageMode.valueOf(p.languageMode)) }
            }

            val msgs = bundle.messages.map {
                val restoredPath = writeRestoredFile("chat_${it.id}_${it.mediaName ?: "media.bin"}", it.mediaBase64)
                val restoredAtts = it.mediaItems.mapNotNull { item ->
                    val fallbackName = if (item.isVideo) "vid.mp4" else "img.jpg"
                    val itemPath = writeRestoredFile(
                        "batch_${it.id}_${item.id}_${item.mediaName.ifBlank { fallbackName }}",
                        item.mediaBase64
                    )
                    itemPath?.let { path ->
                        ChatMediaAttachment(
                            id = item.id,
                            localPath = path,
                            mediaName = item.mediaName,
                            isVideo = item.isVideo
                        )
                    }
                }
                val restoredMediaItemsJson = if (restoredAtts.isNotEmpty()) {
                    ChatMediaBatchUtils.serializeAttachments(restoredAtts)
                } else {
                    null
                }
                ChatMessageEntity(
                    id = it.id,
                    senderId = it.senderId,
                    msgType = it.msgType,
                    text = it.text,
                    stickerId = it.stickerId,
                    localFilePath = restoredPath ?: restoredAtts.firstOrNull()?.localPath,
                    mediaName = it.mediaName,
                    mediaItemsJson = restoredMediaItemsJson,
                    replyToId = it.replyToId,
                    status = "READ",
                    recalled = it.recalled,
                    isFavorite = it.isFavorite,
                    isEdited = it.isEdited,
                    editedAt = it.editedAt,
                    epochDay = it.epochDay,
                    createdAt = it.createdAt
                )
            }
            db.chatDao().insertAllIgnore(msgs)

            bundle.memories.forEach { m ->
                val ext = if (m.albumName.equals("Videos", ignoreCase = true)) "mp4" else "jpg"
                val restoredPath = writeRestoredFile("mem_${m.id}.$ext", m.mediaBase64)
                if (restoredPath != null) {
                    db.memoryPhotoDao().upsert(
                        MemoryPhotoEntity(
                            id = m.id,
                            storyDateEpochDay = m.storyDateEpochDay,
                            albumName = m.albumName,
                            caption = m.caption,
                            localImagePath = restoredPath,
                            isGifSelfie = m.isGifSelfie,
                            isFavorite = m.isFavorite,
                            createdAt = m.createdAt,
                            updatedAt = m.updatedAt
                        )
                    )
                }
            }

            bundle.albums.forEach { a ->
                val albumCoverPath = writeRestoredFile("album_${a.id}.jpg", a.coverBase64)
                db.albumDao().upsert(
                    AlbumEntity(
                        id = a.id,
                        name = a.name,
                        coverPath = albumCoverPath,
                        updatedAt = a.updatedAt
                    )
                )
            }
            bundle.letters.forEach {
                db.loveLetterDao().upsert(
                    LoveLetterEntity(
                        it.id, it.senderId, it.senderName, it.title, it.body,
                        it.stationeryId, it.musicTrackId, it.deliverAt, it.isOpened, it.createdAt
                    )
                )
            }
            bundle.notes.forEach {
                db.sharedNoteDao().upsert(
                    SharedNoteEntity(
                        it.id, it.title, it.content, it.mode, it.authorId,
                        it.displayEpochDay, it.isDraft, it.isFavorite, it.updatedAt
                    )
                )
            }
            bundle.calendarItems.forEach {
                db.calendarDao().upsert(
                    CalendarItemEntity(
                        id = it.id,
                        kind = it.kind,
                        title = it.title,
                        notes = it.notes,
                        epochDay = it.epochDay,
                        timeMinutes = it.timeMinutes,
                        countFromDayOne = it.countFromDayOne,
                        repeatAnnually = it.repeatAnnually,
                        showOnHome = it.showOnHome,
                        colorTag = it.colorTag,
                        alertMinutes = it.alertMinutes,
                        updatedAt = it.updatedAt
                    )
                )
            }
            bundle.notifications.forEach { n ->
                db.notificationDao().insert(
                    ActivityNotificationEntity(
                        id = n.id,
                        kind = n.kind,
                        titleAr = n.titleAr,
                        titleEn = n.titleEn,
                        bodyAr = n.bodyAr,
                        bodyEn = n.bodyEn,
                        isRead = n.isRead,
                        createdAt = n.createdAt
                    )
                )
            }
            msgs.size +
                bundle.memories.size +
                bundle.albums.size +
                bundle.letters.size +
                bundle.notes.size +
                bundle.calendarItems.size +
                bundle.notifications.size
        }.getOrDefault(-1)
    }

    private fun encodeFileSafe(path: String?, maxBytes: Int): String? {
        if (path.isNullOrBlank()) return null
        return runCatching {
            val f = File(path)
            if (f.exists() && f.length() in 1..maxBytes.toLong()) {
                Base64.encodeToString(f.readBytes(), Base64.NO_WRAP)
            } else null
        }.getOrNull()
    }

    private fun writeRestoredFile(fileName: String, base64: String?): String? {
        if (base64.isNullOrBlank() || base64.length > MAX_RESTORE_BASE64_LEN) return null
        return runCatching {
            val raw = Base64.decode(base64, Base64.NO_WRAP)
            val baseDir = File(context.filesDir, "restored_media").apply { mkdirs() }
            val safe = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(80)
            val out = File(baseDir, safe)
            if (!out.canonicalPath.startsWith(baseDir.canonicalPath + File.separator)) return null
            out.writeBytes(raw)
            out.absolutePath
        }.getOrNull()
    }

    private fun readBoundedBytes(input: InputStream, maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val read = input.read(buf)
            if (read == -1) break
            total += read
            if (total > maxBytes) return null
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    suspend fun downloadAllMemoriesToGallery(): Int {
        val photos = db.memoryPhotoDao().getAllMemories()
        var savedCount = 0
        for (photo in photos) {
            val src = File(photo.localImagePath)
            if (!src.exists()) continue
            val isVideo = photo.localImagePath.endsWith(".mp4", ignoreCase = true) ||
                photo.albumName.equals("Videos", ignoreCase = true)
            val ok = runCatching {
                if (isVideo) {
                    val values = ContentValues().apply {
                        put(MediaStore.Video.Media.DISPLAY_NAME, "Baynana_${photo.id}.mp4")
                        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Baynana")
                        }
                    }
                    val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    uri?.let { outUri ->
                        context.contentResolver.openOutputStream(outUri)?.use { out ->
                            src.inputStream().use { inp -> inp.copyTo(out) }
                        }
                        true
                    } ?: false
                } else {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, "Baynana_${photo.id}.jpg")
                        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Baynana")
                        }
                    }
                    val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    uri?.let { outUri ->
                        context.contentResolver.openOutputStream(outUri)?.use { out ->
                            src.inputStream().use { inp -> inp.copyTo(out) }
                        }
                        true
                    } ?: false
                }
            }.getOrDefault(false)
            if (ok) savedCount++
        }
        return savedCount
    }

    fun exportEventToSystemCalendar(item: CalendarItemEntity) {
        val startMillis = EpochDayUtils.epochDayToUtcMillis(item.epochDay) + item.timeMinutes * 60_000L
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, item.title)
            putExtra(CalendarContract.Events.DESCRIPTION, item.notes)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, startMillis + 3_600_000L)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    companion object {
        private const val MAX_ARCHIVE_IMPORT_BYTES = 128 * 1024 * 1024
        private const val MAX_RESTORE_BASE64_LEN = 35_000_000
    }
}
