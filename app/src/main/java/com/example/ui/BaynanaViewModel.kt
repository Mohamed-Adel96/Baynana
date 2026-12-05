package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.audio.AmbientMusicPlayer
import com.example.core.audio.VoiceNoteRecorder
import com.example.core.crypto.CryptoManager
import com.example.core.p2p.CalendarSyncPayload
import com.example.core.p2p.ChatSyncPayload
import com.example.core.p2p.DeleteSyncPayload
import com.example.core.p2p.DiscoveredBluetoothPeer
import com.example.core.p2p.DiscoveredWifiPeer
import com.example.core.p2p.HomeCoverSyncPayload
import com.example.core.p2p.LoveLetterSyncPayload
import com.example.core.p2p.MemoryMetaSyncPayload
import com.example.core.p2p.MemorySyncPayload
import com.example.core.p2p.NoteSyncPayload
import com.example.core.p2p.P2pSessionManager
import com.example.core.p2p.P2pUiState
import com.example.core.p2p.ProfileSyncPayload
import com.example.core.weather.EgyptWeatherService
import com.example.data.backup.BackupAndTransferManager
import com.example.data.db.ActivityNotificationEntity
import com.example.data.db.BaynanaDatabase
import com.example.data.db.CalendarItemEntity
import com.example.data.db.ChatMessageEntity
import com.example.data.db.LoveLetterEntity
import com.example.data.db.MemoryPhotoEntity
import com.example.data.db.SharedNoteEntity
import com.example.data.prefs.AppPreferencesStore
import com.example.data.prefs.AppSettings
import com.example.data.prefs.HomeCoverEntry
import com.example.data.prefs.LanguageMode
import com.example.data.prefs.SocialLinkItem
import com.example.ui.theme.ThemeMode
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class BaynanaViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext: Context = application.applicationContext
    val prefsStore = AppPreferencesStore(appContext)
    val db = BaynanaDatabase.getInstance(appContext)
    val crypto = CryptoManager(appContext)
    val p2p = P2pSessionManager(appContext, viewModelScope, db, prefsStore, crypto)
    val backupManager = BackupAndTransferManager(appContext, db, prefsStore, crypto)
    val voiceNoteRecorder = VoiceNoteRecorder(appContext)
    val ambientMusicPlayer = AmbientMusicPlayer(viewModelScope)

    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val chatPayloadAdapter = moshi.adapter(ChatSyncPayload::class.java)
    private val letterPayloadAdapter = moshi.adapter(LoveLetterSyncPayload::class.java)
    private val memoryPayloadAdapter = moshi.adapter(MemorySyncPayload::class.java)
    private val memoryMetaPayloadAdapter = moshi.adapter(MemoryMetaSyncPayload::class.java)
    private val notePayloadAdapter = moshi.adapter(NoteSyncPayload::class.java)
    private val calendarPayloadAdapter = moshi.adapter(CalendarSyncPayload::class.java)
    private val profilePayloadAdapter = moshi.adapter(ProfileSyncPayload::class.java)
    private val homeCoverPayloadAdapter = moshi.adapter(HomeCoverSyncPayload::class.java)
    private val deletePayloadAdapter = moshi.adapter(DeleteSyncPayload::class.java)

    val settings: StateFlow<AppSettings> = prefsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val messages: StateFlow<List<ChatMessageEntity>> = db.chatDao().observeMessages()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val favoriteMediaMessages: StateFlow<List<ChatMessageEntity>> =
        db.chatDao().observeFavoriteStickersAndSelfies()
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val loveLetters: StateFlow<List<LoveLetterEntity>> = db.loveLetterDao().observeLetters()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val memories: StateFlow<List<MemoryPhotoEntity>> = db.memoryPhotoDao().observeMemories()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val notes: StateFlow<List<SharedNoteEntity>> = db.sharedNoteDao().observeNotes()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val calendarItems: StateFlow<List<CalendarItemEntity>> = db.calendarDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val notifications: StateFlow<List<ActivityNotificationEntity>> =
        db.notificationDao().observeNotifications()
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val unreadChatCount: StateFlow<Int> =
        db.chatDao().observeUnreadPartnerCount()
            .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val p2pState: StateFlow<P2pUiState> = p2p.state
    val remoteVideoFrame: StateFlow<ByteArray?> = p2p.remoteVideoFrame
    val wifiPeers: StateFlow<List<DiscoveredWifiPeer>> = p2p.wifiTransport.discoveredPeers
    val btPeers: StateFlow<List<DiscoveredBluetoothPeer>> = p2p.bluetoothTransport.peers

    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _isRecordingAudio = MutableStateFlow(false)
    val isRecordingAudio: StateFlow<Boolean> = _isRecordingAudio.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private var lockCheckedOnce = false

    init {
        viewModelScope.launch(Dispatchers.IO) {
            prefsStore.ensureDeviceId()
            seedInitialSpecialDayIfEmpty()
            val s = prefsStore.settingsFlow.first()
            if (!lockCheckedOnce && (s.pinLockEnabled || s.biometricLockEnabled)) {
                _isLocked.value = true
            }
            lockCheckedOnce = true
            while (isActive) {
                val cur = prefsStore.settingsFlow.first()
                if (cur.onboardingCompleted) {
                    val prevTemp = cur.myWeatherTempC
                    val prevCond = cur.myWeatherCondition
                    val prevEmoji = cur.myWeather
                    val snap = EgyptWeatherService.fetchLiveWeather(cur.myGovernorate, cur.myCity)
                    if (snap != null) {
                        prefsStore.updateLiveWeather(snap.emoji, snap.tempCelsius, snap.conditionAr)
                        val latest = prefsStore.settingsFlow.first()
                        val changed = prevTemp != snap.tempCelsius || prevCond != snap.conditionAr || prevEmoji != snap.emoji
                        if (changed && (latest.isPaired || p2pState.value.isVerifiedSession)) {
                            pushProfilePacket(latest)
                        }
                    }
                }
                delay(60_000L)
            }
        }
        p2p.startLocalServices()
    }

    private suspend fun seedInitialSpecialDayIfEmpty() {
        val existing = db.calendarDao().getAllItems()
        if (existing.isEmpty()) {
            val todayEpoch = System.currentTimeMillis() / 86_400_000L
            db.calendarDao().upsert(
                CalendarItemEntity(
                    id = "special_first_day",
                    kind = "SPECIAL_DAY",
                    title = "Our First Day",
                    notes = "First chapter in Baynana",
                    epochDay = todayEpoch,
                    countFromDayOne = true,
                    repeatAnnually = false,
                    showOnHome = true,
                    colorTag = "rose",
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun showBanner(message: String) {
        _statusBanner.value = message
    }

    fun completeProfileSetup(
        myName: String,
        age: Int?,
        birthdayEpochDay: Long?,
        governorate: String,
        city: String,
        avatarUri: Uri?
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val avatarPath = avatarUri?.let {
                copyUriToInternalFile(it, "avatar_orig_${System.currentTimeMillis()}.jpg")
            }
            prefsStore.completeOnboardingProfile(
                myName = myName,
                age = age,
                birthdayEpochDay = birthdayEpochDay,
                governorate = governorate,
                city = city,
                avatarPath = avatarPath
            )
            p2p.updateAdvertisedDeviceName(myName)
            refreshWeatherForLocation(governorate, city)
        }
    }

    fun refreshWeather() {
        viewModelScope.launch(Dispatchers.IO) {
            val cur = prefsStore.settingsFlow.first()
            refreshWeatherForLocation(cur.myGovernorate, cur.myCity)
        }
    }

    fun onChatScreenVisibleChanged(active: Boolean) {
        p2p.setChatScreenActive(active)
    }

    private suspend fun refreshWeatherForLocation(governorate: String, city: String) {
        val snap = EgyptWeatherService.fetchLiveWeather(governorate, city) ?: return
        prefsStore.updateLiveWeather(snap.emoji, snap.tempCelsius, snap.conditionAr)
        val latest = prefsStore.settingsFlow.first()
        if (latest.isPaired || p2pState.value.isVerifiedSession) {
            pushProfilePacket(latest)
        }
    }

    fun unlockAppWithBiometric() {
        _isLocked.value = false
    }

    fun unlockWithPin(pin: String): Boolean {
        val ok = crypto.verifyPin(pin)
        if (ok) _isLocked.value = false
        return ok
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsStore.setThemeMode(mode) }
    }

    fun setLanguageMode(mode: LanguageMode) {
        viewModelScope.launch { prefsStore.setLanguageMode(mode) }
    }

    fun updateSecurityLocks(pin: String?, pinEnabled: Boolean, biometricEnabled: Boolean) {
        viewModelScope.launch {
            if (!pin.isNullOrBlank()) {
                crypto.savePinHash(pin)
            } else if (!pinEnabled) {
                crypto.clearPinHash()
            }
            prefsStore.setSecurityLock(pinEnabled, biometricEnabled)
        }
    }

    fun setExtraSettings(tempUnit: String, photoQuality: String, previewDayCount: Boolean) {
        viewModelScope.launch {
            prefsStore.setExtraSettings(tempUnit, photoQuality, previewDayCount)
        }
    }

    fun toggleStickerPack(packId: String) {
        viewModelScope.launch { prefsStore.toggleStickerPack(packId) }
    }

    fun addHomeCoverUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            uris.forEach { uri ->
                val coverId = UUID.randomUUID().toString()
                val savedPath = copyUriToInternalFile(uri, "home_cover_${coverId}.jpg")
                if (savedPath != null) {
                    prefsStore.addHomeCoverEntry(HomeCoverEntry(id = coverId, path = savedPath))
                    val b64 = p2p.encodeImageForSync(savedPath, maxDim = 1280, quality = 82)
                    p2p.sendEncryptedAction(
                        P2pSessionManager.ACTION_HOME_COVER,
                        "cover_$coverId",
                        homeCoverPayloadAdapter.toJson(
                            HomeCoverSyncPayload(
                                actionType = "ADD",
                                coverId = coverId,
                                coverBase64 = b64,
                                preset = 0,
                                isReset = false
                            )
                        )
                    )
                }
            }
        }
    }

    fun saveEditedHomeCover(coverId: String?, editedPath: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val targetId = coverId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
            val action = if (coverId != null) "UPDATE" else "ADD"
            if (coverId != null) {
                prefsStore.updateHomeCoverEntry(targetId, editedPath)
            } else {
                prefsStore.addHomeCoverEntry(HomeCoverEntry(id = targetId, path = editedPath))
            }
            val b64 = p2p.encodeImageForSync(editedPath, maxDim = 1280, quality = 82)
            p2p.sendEncryptedAction(
                P2pSessionManager.ACTION_HOME_COVER,
                "cover_$targetId",
                homeCoverPayloadAdapter.toJson(
                    HomeCoverSyncPayload(
                        actionType = action,
                        coverId = targetId,
                        coverBase64 = b64,
                        preset = 0,
                        isReset = false
                    )
                )
            )
        }
    }

    fun removeHomeCover(coverId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            prefsStore.removeHomeCoverEntry(coverId)
            p2p.sendEncryptedAction(
                P2pSessionManager.ACTION_HOME_COVER,
                "cover_del_$coverId",
                homeCoverPayloadAdapter.toJson(
                    HomeCoverSyncPayload(
                        actionType = "DELETE",
                        coverId = coverId
                    )
                )
            )
        }
    }

    fun setHomeCoverMode(mode: String) {
        viewModelScope.launch(Dispatchers.IO) {
            prefsStore.setHomeCoverMode(mode)
            p2p.sendEncryptedAction(
                P2pSessionManager.ACTION_HOME_COVER,
                "home_cover_mode",
                homeCoverPayloadAdapter.toJson(
                    HomeCoverSyncPayload(
                        actionType = "MODE",
                        displayMode = mode
                    )
                )
            )
        }
    }

    fun setHomePreset(preset: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            prefsStore.setHomeDecoration(null, preset)
            p2p.sendEncryptedAction(
                P2pSessionManager.ACTION_HOME_COVER,
                "home_cover",
                homeCoverPayloadAdapter.toJson(
                    HomeCoverSyncPayload(
                        actionType = "PRESET",
                        coverBase64 = null,
                        preset = preset,
                        isReset = false
                    )
                )
            )
        }
    }

    fun resetHomeCover() {
        viewModelScope.launch(Dispatchers.IO) {
            prefsStore.resetHomeDecoration()
            p2p.sendEncryptedAction(
                P2pSessionManager.ACTION_HOME_COVER,
                "home_cover",
                homeCoverPayloadAdapter.toJson(
                    HomeCoverSyncPayload(
                        actionType = "RESET",
                        coverBase64 = null,
                        preset = 0,
                        isReset = true
                    )
                )
            )
        }
    }

    /**
     * Sends Home-screen sky-rising hearts pulse ONLY (never pollutes Chat unless user taps the Chat button).
     */
    fun sendHeartPulse() {
        p2p.sendEncryptedAction(P2pSessionManager.ACTION_HEART_BURST, UUID.randomUUID().toString(), "{}")
    }

    /**
     * Dedicated Chat button action to explicitly send "بحبك موت / Love you lots!" into the conversation.
     */
    fun sendLoveYouLotsToChat(text: String) {
        sendChatMessage(
            msgType = "HEART_BURST",
            text = text,
            stickerId = "stk_love_you"
        )
    }

    fun sendChatMessage(
        msgType: String,
        text: String = "",
        stickerId: String? = null,
        localFilePath: String? = null,
        mediaName: String? = null,
        replyToId: String? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val id = UUID.randomUUID().toString()
            val entity = ChatMessageEntity(
                id = id,
                senderId = "ME",
                msgType = msgType,
                text = text,
                stickerId = stickerId,
                localFilePath = localFilePath,
                mediaName = mediaName,
                replyToId = replyToId,
                status = "SENT",
                epochDay = now / 86_400_000L,
                createdAt = now
            )
            db.chatDao().upsert(entity)

            val mediaB64 = localFilePath?.let { path ->
                val f = File(path)
                if (f.exists() && f.length() <= 20 * 1024 * 1024) {
                    Base64.encodeToString(f.readBytes(), Base64.NO_WRAP)
                } else null
            }

            val payload = ChatSyncPayload(
                id = id,
                senderId = "ME",
                msgType = msgType,
                text = text,
                stickerId = stickerId,
                mediaBase64 = mediaB64,
                mediaName = mediaName,
                replyToId = replyToId,
                createdAt = now
            )
            p2p.sendEncryptedAction(P2pSessionManager.ACTION_CHAT, id, chatPayloadAdapter.toJson(payload))
        }
    }

    fun sendPhotoInChat(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val path = copyUriToInternalFile(uri, "chat_img_${System.currentTimeMillis()}.jpg") ?: return@launch
            sendChatMessage(msgType = "IMAGE", localFilePath = path, mediaName = "photo.jpg")
        }
    }

    fun sendVideoInChat(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val path = copyUriToInternalFile(uri, "chat_vid_${System.currentTimeMillis()}.mp4") ?: return@launch
            sendChatMessage(msgType = "VIDEO", localFilePath = path, mediaName = "video.mp4")
        }
    }

    fun sendFileInChat(uri: Uri, fileName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val path = copyUriToInternalFile(uri, "file_${System.currentTimeMillis()}_$fileName") ?: return@launch
            sendChatMessage(msgType = "FILE", text = fileName, localFilePath = path, mediaName = fileName)
        }
    }

    fun toggleVoiceRecording() {
        if (_isRecordingAudio.value) {
            val file = voiceNoteRecorder.stopRecording()
            _isRecordingAudio.value = false
            if (file != null) {
                sendChatMessage(
                    msgType = "AUDIO",
                    localFilePath = file.absolutePath,
                    mediaName = file.name
                )
            }
        } else {
            val started = voiceNoteRecorder.startRecording()
            _isRecordingAudio.value = started != null
        }
    }

    fun recallMessageForBoth(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            db.chatDao().markRecalled(id)
            p2p.sendEncryptedAction(P2pSessionManager.ACTION_RECALL, id, "")
        }
    }

    fun deleteMessageLocally(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            db.chatDao().deleteLocal(id)
        }
    }

    fun toggleMessageFavorite(msg: ChatMessageEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            db.chatDao().setFavorite(msg.id, !msg.isFavorite)
        }
    }

    fun setChatToggles(walkieTalkie: Boolean, stickerSuggestions: Boolean) {
        viewModelScope.launch {
            prefsStore.setChatToggles(walkieTalkie, stickerSuggestions)
        }
    }

    fun saveGifSelfieBurst(jpegFrames: List<ByteArray>, filterName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            if (jpegFrames.isEmpty()) return@launch
            val id = UUID.randomUUID().toString()
            val dir = File(appContext.filesDir, "gif_selfies/$id").apply { mkdirs() }
            jpegFrames.forEachIndexed { index, bytes ->
                File(dir, "frame_$index.jpg").writeBytes(bytes)
            }
            val firstFrame = File(dir, "frame_0.jpg")
            sendChatMessage(
                msgType = "GIF_SELFIE",
                text = filterName,
                localFilePath = firstFrame.absolutePath,
                mediaName = "gif_selfie_${jpegFrames.size}.jpg"
            )
            val now = System.currentTimeMillis()
            db.memoryPhotoDao().upsert(
                MemoryPhotoEntity(
                    id = id,
                    storyDateEpochDay = now / 86_400_000L,
                    albumName = "GIF Selfies",
                    caption = filterName,
                    localImagePath = firstFrame.absolutePath,
                    isGifSelfie = true,
                    isFavorite = true,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
    }

    fun sendLoveLetter(
        title: String,
        body: String,
        stationeryId: String,
        musicTrackId: String,
        delayHours: Int
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val deliverAt = now + delayHours * 3_600_000L
            val id = UUID.randomUUID().toString()
            val myName = settings.value.myDisplayName.ifBlank { "Me" }
            val entity = LoveLetterEntity(
                id = id,
                senderId = "ME",
                senderName = myName,
                title = title.trim(),
                body = body.trim(),
                stationeryId = stationeryId,
                musicTrackId = musicTrackId,
                deliverAt = deliverAt,
                isOpened = true,
                createdAt = now
            )
            db.loveLetterDao().upsert(entity)
            val payload = LoveLetterSyncPayload(
                id, myName, entity.title, entity.body, stationeryId, musicTrackId, deliverAt, now
            )
            p2p.sendEncryptedAction(
                P2pSessionManager.ACTION_LOVE_LETTER,
                id,
                letterPayloadAdapter.toJson(payload)
            )
        }
    }

    fun markLetterOpened(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            db.loveLetterDao().markOpened(id)
        }
    }

    fun addMemoryPhoto(uri: Uri, albumName: String, caption: String, storyEpochDay: Long) {
        addMemoryMedia(uri = uri, editedPath = null, isVideo = false, albumName = albumName, caption = caption, storyEpochDay = storyEpochDay)
    }

    fun addMemoryMedia(
        uri: Uri?,
        editedPath: String?,
        isVideo: Boolean,
        albumName: String,
        caption: String,
        storyEpochDay: Long
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val id = UUID.randomUUID().toString()
            val path = editedPath ?: uri?.let {
                val ext = if (isVideo) "mp4" else "jpg"
                copyUriToInternalFile(it, "memory_${id}.$ext")
            } ?: return@launch

            val finalAlbum = when {
                albumName.isNotBlank() -> albumName
                isVideo -> "Videos"
                else -> "Photos"
            }
            val now = System.currentTimeMillis()
            val entity = MemoryPhotoEntity(
                id = id,
                storyDateEpochDay = storyEpochDay,
                albumName = finalAlbum,
                caption = caption.trim(),
                localImagePath = path,
                createdAt = now,
                updatedAt = now
            )
            db.memoryPhotoDao().upsert(entity)
            val bytes = File(path).readBytes()
            if (bytes.size <= 20 * 1024 * 1024) {
                val payload = MemorySyncPayload(
                    id = id,
                    storyDateEpochDay = storyEpochDay,
                    albumName = entity.albumName,
                    caption = entity.caption,
                    imageBase64 = Base64.encodeToString(bytes, Base64.NO_WRAP),
                    createdAt = now,
                    updatedAt = now,
                    mediaName = File(path).name
                )
                p2p.sendEncryptedAction(
                    P2pSessionManager.ACTION_MEMORY,
                    id,
                    memoryPayloadAdapter.toJson(payload)
                )
            }
        }
    }

    fun toggleMemoryFavorite(memory: MemoryPhotoEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            db.memoryPhotoDao().setFavorite(memory.id, !memory.isFavorite)
        }
    }

    fun updateMemoryMeta(id: String, caption: String, albumName: String, epochDay: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            db.memoryPhotoDao().updateMeta(id, caption, albumName, epochDay, now)
            p2p.sendEncryptedAction(
                P2pSessionManager.ACTION_MEMORY_UPDATE,
                id,
                memoryMetaPayloadAdapter.toJson(MemoryMetaSyncPayload(id, caption, albumName, epochDay, now))
            )
        }
    }

    fun deleteMemory(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            db.memoryPhotoDao().deleteById(id)
            p2p.sendEncryptedAction(
                P2pSessionManager.ACTION_MEMORY_DELETE,
                id,
                deletePayloadAdapter.toJson(DeleteSyncPayload(id))
            )
        }
    }

    fun downloadAllMemories(msgDone: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val count = backupManager.downloadAllMemoriesToGallery()
            _statusBanner.value = "$msgDone ($count)"
        }
    }

    fun saveSharedNote(
        id: String?,
        title: String,
        content: String,
        mode: String,
        displayEpochDay: Long,
        isDraft: Boolean
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val noteId = id ?: UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val entity = SharedNoteEntity(
                id = noteId,
                title = title.trim(),
                content = content.trim(),
                mode = mode,
                authorId = "ME",
                displayEpochDay = displayEpochDay,
                isDraft = isDraft,
                updatedAt = now
            )
            db.sharedNoteDao().upsert(entity)
            if (!isDraft) {
                val payload = NoteSyncPayload(noteId, entity.title, entity.content, mode, "ME", displayEpochDay, now)
                p2p.sendEncryptedAction(P2pSessionManager.ACTION_NOTE, noteId, notePayloadAdapter.toJson(payload))
            }
        }
    }

    fun deleteNote(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            db.sharedNoteDao().deleteById(id)
            p2p.sendEncryptedAction(
                P2pSessionManager.ACTION_NOTE_DELETE,
                id,
                deletePayloadAdapter.toJson(DeleteSyncPayload(id))
            )
        }
    }

    fun saveCalendarItem(
        id: String?,
        kind: String,
        title: String,
        notes: String,
        epochDay: Long,
        timeMinutes: Int,
        countFromDayOne: Boolean,
        repeatAnnually: Boolean,
        showOnHome: Boolean,
        colorTag: String
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val itemId = id ?: UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            if (showOnHome && kind == "SPECIAL_DAY") {
                db.calendarDao().clearHomePins()
            }
            val entity = CalendarItemEntity(
                id = itemId,
                kind = kind,
                title = title.trim(),
                notes = notes.trim(),
                epochDay = epochDay,
                timeMinutes = timeMinutes,
                countFromDayOne = countFromDayOne,
                repeatAnnually = repeatAnnually,
                showOnHome = showOnHome,
                colorTag = colorTag,
                updatedAt = now
            )
            db.calendarDao().upsert(entity)
            val payload = CalendarSyncPayload(
                itemId, kind, entity.title, entity.notes, epochDay,
                timeMinutes, countFromDayOne, repeatAnnually, showOnHome, colorTag, now
            )
            p2p.sendEncryptedAction(
                P2pSessionManager.ACTION_CALENDAR,
                itemId,
                calendarPayloadAdapter.toJson(payload)
            )
        }
    }

    fun deleteCalendarItem(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            db.calendarDao().deleteById(id)
            p2p.sendEncryptedAction(
                P2pSessionManager.ACTION_CALENDAR_DELETE,
                id,
                deletePayloadAdapter.toJson(DeleteSyncPayload(id))
            )
        }
    }

    fun updateProfileAndSync(
        displayName: String,
        myNickname: String,
        age: Int? = settings.value.myAge,
        governorate: String? = settings.value.myGovernorate,
        city: String? = settings.value.myCity,
        mood: String,
        weather: String,
        locationLabel: String,
        birthdayEpochDay: Long?,
        socialLinks: List<SocialLinkItem>,
        avatarUri: Uri? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val savedAvatar = avatarUri?.let {
                copyUriToInternalFile(it, "avatar_orig_${System.currentTimeMillis()}.jpg")
            }
            prefsStore.updateMyProfile(
                displayName = displayName,
                myNickname = myNickname,
                age = age,
                governorate = governorate,
                city = city,
                mood = mood,
                weather = weather,
                locationLabel = locationLabel,
                birthdayEpochDay = birthdayEpochDay,
                socialLinks = socialLinks,
                avatarPath = savedAvatar
            )
            if (!governorate.isNullOrBlank() && !city.isNullOrBlank()) {
                val snap = EgyptWeatherService.fetchLiveWeather(governorate, city)
                if (snap != null) {
                    prefsStore.updateLiveWeather(snap.emoji, snap.tempCelsius, snap.conditionAr)
                }
            }
            val latest = prefsStore.settingsFlow.first()
            p2p.updateAdvertisedDeviceName(latest.myDisplayName)
            pushProfilePacket(latest)
        }
    }

    private fun pushProfilePacket(s: AppSettings) {
        val socialJson = prefsStore.serializeSocialLinks(s.mySocialLinks)
        val payload = ProfileSyncPayload(
            displayName = s.myDisplayName,
            partnerNickname = s.myNickname,
            myNickname = s.myNickname,
            mood = s.myMood,
            weather = s.myWeather,
            locationLabel = s.myLocationLabel,
            birthdayEpochDay = s.myBirthdayEpochDay,
            age = s.myAge,
            socialLinksJson = socialJson,
            weatherTempC = s.myWeatherTempC,
            weatherCondition = s.myWeatherCondition,
            avatarBase64 = p2p.encodeImageForSync(s.myAvatarPath, maxDim = 900, quality = 80)
        )
        p2p.sendEncryptedAction(
            P2pSessionManager.ACTION_PROFILE,
            "profile",
            profilePayloadAdapter.toJson(payload)
        )
    }

    fun disconnectAndWipeAllData(onComplete: () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            ambientMusicPlayer.stop()
            voiceNoteRecorder.stopPlayback()
            voiceNoteRecorder.stopRecording()
            p2p.wipeAllSecurityAndTransport()
            db.clearAllTables()
            listOf(
                "media",
                "received_media",
                "restored_media",
                "voice_notes",
                "gif_selfies",
                "edited_media",
                "saved_pictures"
            ).forEach { dirName ->
                File(appContext.filesDir, dirName).deleteRecursively()
            }
            prefsStore.clearAllData()
            prefsStore.ensureDeviceId()
            seedInitialSpecialDayIfEmpty()
            _isLocked.value = false
            p2p.startLocalServices()
            withContext(Dispatchers.Main) {
                onComplete()
            }
        }
    }

    fun markNotificationsRead() {
        viewModelScope.launch(Dispatchers.IO) { db.notificationDao().markAllRead() }
    }

    fun clearNotifications() {
        viewModelScope.launch(Dispatchers.IO) { db.notificationDao().clearAll() }
    }

    fun exportChatTxt(uri: Uri, doneMsg: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = backupManager.exportChatHistoryTxt(
                uri,
                settings.value.myDisplayName,
                settings.value.partnerNickname.ifBlank { settings.value.partnerName }
            )
            if (ok) _statusBanner.value = doneMsg
        }
    }

    fun importExternalChat(uri: Uri, donePrefix: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val count = backupManager.importExternalChatTxt(uri, settings.value.myDisplayName)
            _statusBanner.value = "$donePrefix ($count)"
        }
    }

    fun exportEncryptedBackup(uri: Uri, password: String, doneMsg: String, errMsg: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = backupManager.exportEncryptedArchive(uri, password)
            _statusBanner.value = if (ok) doneMsg else errMsg
        }
    }

    fun restoreEncryptedBackup(
        uri: Uri,
        password: String,
        donePrefix: String,
        errMsg: String,
        markOnboarded: Boolean = false,
        onResult: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val count = backupManager.importEncryptedArchive(uri, password)
            val ok = count >= 0
            if (ok) {
                if (markOnboarded) {
                    prefsStore.setOnboardingCompleted(true)
                }
                val restored = prefsStore.settingsFlow.first()
                if (restored.myDisplayName.isNotBlank()) {
                    p2p.updateAdvertisedDeviceName(restored.myDisplayName)
                }
                if (restored.myGovernorate.isNotBlank() && restored.myCity.isNotBlank()) {
                    refreshWeatherForLocation(restored.myGovernorate, restored.myCity)
                }
                _statusBanner.value = "$donePrefix ($count)"
            } else {
                _statusBanner.value = errMsg
            }
            withContext(Dispatchers.Main) {
                onResult(ok)
            }
        }
    }

    private fun copyUriToInternalFile(uri: Uri, targetName: String): String? {
        return runCatching {
            val baseDir = File(appContext.filesDir, "media").apply { mkdirs() }
            val safeName = targetName.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(80)
            val outFile = File(baseDir, safeName)
            if (!outFile.canonicalPath.startsWith(baseDir.canonicalPath + File.separator)) return null
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                outFile.outputStream().use { output -> input.copyTo(output) }
            }
            outFile.absolutePath
        }.getOrNull()
    }

    override fun onCleared() {
        super.onCleared()
        ambientMusicPlayer.stop()
        voiceNoteRecorder.stopPlayback()
        voiceNoteRecorder.stopRecording()
        p2p.voiceCallEngine.stopAudioStream()
        p2p.wifiTransport.stopServerAndAdvertise()
        p2p.bluetoothTransport.stopServer()
    }
}
