package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BaynanaApplication
import com.example.core.audio.AmbientMusicPlayer
import com.example.core.audio.AppSoundEffect
import com.example.core.audio.VoiceNoteRecorder
import com.example.core.crypto.CryptoManager
import com.example.core.p2p.DiscoveredWifiPeer
import com.example.core.p2p.HomeCoverSyncPayload
import com.example.core.p2p.P2pSessionManager
import com.example.core.p2p.P2pUiState
import com.example.core.service.BaynanaAppContainer
import com.example.core.service.BaynanaBackgroundService
import com.example.core.time.EpochDayUtils
import com.example.core.web.LocalWebPortalServer
import com.example.core.web.WebApprovalRequest
import com.example.core.web.WebPinChallenge
import com.example.data.backup.BackupAndTransferManager
import com.example.data.db.ActivityNotificationEntity
import com.example.data.db.AlbumEntity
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class BaynanaViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext: Context = application.applicationContext
    private val container: BaynanaAppContainer = (application as BaynanaApplication).container

    val prefsStore: AppPreferencesStore = container.prefsStore
    val db: BaynanaDatabase = container.db
    val crypto: CryptoManager = container.crypto
    val p2p: P2pSessionManager = container.p2p
    val backupManager: BackupAndTransferManager = container.backupManager
    val voiceNoteRecorder: VoiceNoteRecorder = container.voiceNoteRecorder
    val ambientMusicPlayer: AmbientMusicPlayer = container.ambientMusicPlayer
    val webPortal: LocalWebPortalServer = container.webPortal

    val settings: StateFlow<AppSettings> = prefsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val messages: StateFlow<List<ChatMessageEntity>> = db.chatDao().observeMessages()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val callLogs: StateFlow<List<ChatMessageEntity>> = db.chatDao().observeCallLogs()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val partnerTyping: StateFlow<Boolean> = p2p.partnerTyping

    val favoriteMediaMessages: StateFlow<List<ChatMessageEntity>> =
        db.chatDao().observeFavoriteStickersAndSelfies()
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val loveLetters: StateFlow<List<LoveLetterEntity>> = db.loveLetterDao().observeLetters()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val memories: StateFlow<List<MemoryPhotoEntity>> = db.memoryPhotoDao().observeMemories()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val albums: StateFlow<List<AlbumEntity>> = db.albumDao().observeAlbums()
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

    val isLocked: StateFlow<Boolean> = container.isLocked.asStateFlow()
    val isRecordingAudio: StateFlow<Boolean> = container.isRecordingAudio.asStateFlow()
    val statusBanner: StateFlow<String?> = container.statusBanner.asStateFlow()
    val myPublicKeyBase64: StateFlow<String> = container.myPublicKeyBase64.asStateFlow()

    val webServerRunning: StateFlow<Boolean> = webPortal.isRunning
    val webServerPort: StateFlow<Int> = webPortal.serverPort
    val pendingWebApproval: StateFlow<WebApprovalRequest?> = webPortal.pendingApproval
    val activeWebChallenge: StateFlow<WebPinChallenge?> = webPortal.activeChallenge
    val webSessionCount: StateFlow<Int> = webPortal.activeSessionCount

    fun clearBanner() {
        container.statusBanner.value = null
    }

    fun showBanner(message: String) {
        container.statusBanner.value = message
    }

    fun setAppForeground(foreground: Boolean) {
        container.isAppForeground.value = foreground
        if (foreground) {
            p2p.onAppForegrounded()
        } else {
            p2p.onAppBackgrounded()
        }
        val shouldForeground = (settings.value.webAccessEnabled && settings.value.onboardingCompleted) ||
            p2p.state.value.isScreenSharing
        if (shouldForeground) {
            BaynanaBackgroundService.ensureStarted(appContext)
        }
    }

    fun completeProfileSetup(
        myName: String,
        gender: String = "",
        age: Int?,
        birthdayEpochDay: Long?,
        governorate: String,
        city: String,
        avatarUri: Uri?
    ) {
        container.appScope.launch(Dispatchers.IO) {
            val avatarPath = avatarUri?.let {
                container.copyUriToInternalFile(it, "avatar_orig_${System.currentTimeMillis()}.jpg")
            }
            prefsStore.completeOnboardingProfile(
                myName = myName,
                gender = gender,
                age = age,
                birthdayEpochDay = birthdayEpochDay,
                governorate = governorate,
                city = city,
                avatarPath = avatarPath
            )
            runCatching { p2p.updateAdvertisedDeviceName(myName) }
            runCatching { container.refreshWeatherForLocation(governorate, city) }
        }
    }

    fun refreshWeather() {
        container.appScope.launch(Dispatchers.IO) {
            val cur = prefsStore.settingsFlow.first()
            container.refreshWeatherForLocation(cur.myGovernorate, cur.myCity)
        }
    }

    fun onChatScreenVisibleChanged(active: Boolean) {
        p2p.setChatScreenActive(active)
    }

    fun unlockAppWithBiometric() {
        crypto.resetPinLockout()
        container.isLocked.value = false
    }

    fun getPinLockoutRemainingMs(): Long = crypto.getPinLockoutRemainingMs()

    fun unlockWithPin(pin: String): Boolean {
        val ok = crypto.verifyPin(pin)
        if (ok) container.isLocked.value = false
        return ok
    }

    fun verifyAppPinRaw(pin: String): Boolean = crypto.verifyPin(pin)

    fun setThemeMode(mode: ThemeMode) {
        container.appScope.launch { prefsStore.setThemeMode(mode) }
    }

    fun setLanguageMode(mode: LanguageMode) {
        container.appScope.launch { prefsStore.setLanguageMode(mode) }
    }

    fun updateSecurityLocks(pin: String?, pinEnabled: Boolean, biometricEnabled: Boolean) {
        container.appScope.launch {
            if (!pin.isNullOrBlank()) {
                crypto.savePinHash(pin)
            } else if (!pinEnabled) {
                crypto.clearPinHash()
            }
            prefsStore.setSecurityLock(pinEnabled, biometricEnabled)
        }
    }

    fun setExtraSettings(tempUnit: String, photoQuality: String, previewDayCount: Boolean) {
        container.appScope.launch {
            prefsStore.setExtraSettings(tempUnit, photoQuality, previewDayCount)
        }
    }

    fun playSound(effect: AppSoundEffect) {
        container.playSound(effect)
    }

    fun setSoundEffectsEnabled(enabled: Boolean) {
        container.setSoundEffectsEnabled(enabled)
    }

    fun setAppMusicEnabled(enabled: Boolean) {
        container.appScope.launch {
            if (enabled) {
                prefsStore.setAppMusic(enabled = true, trackId = "DEFAULT")
            } else {
                prefsStore.setAppMusic(enabled = false, trackId = null)
            }
        }
    }

    fun setAppMusicTrack(trackId: String) {
        container.appScope.launch {
            prefsStore.setAppMusic(enabled = true, trackId = trackId)
        }
    }

    fun updateAppMusicPlayback(enabled: Boolean, trackId: String, allowPlayback: Boolean) {
        container.appMusicPlayer.update(enabled, trackId, allowPlayback)
    }

    fun setAlertSettings(
        notifyChat: Boolean,
        notifyCalls: Boolean,
        notifyCalendar: Boolean,
        notifyHeartPulse: Boolean,
        loginAlertEnabled: Boolean
    ) {
        container.appScope.launch {
            prefsStore.setAlertSettings(
                notifyChat = notifyChat,
                notifyCalls = notifyCalls,
                notifyCalendar = notifyCalendar,
                notifyHeartPulse = notifyHeartPulse,
                loginAlertEnabled = loginAlertEnabled
            )
        }
    }

    fun toggleHolidayCountry(countryCode: String) {
        container.appScope.launch {
            prefsStore.toggleHolidayCountry(countryCode)
        }
    }

    fun pinSpecialDayToHome(itemId: String) {
        container.pinSpecialDayToHome(itemId)
    }

    fun setWebAccessEnabled(enabled: Boolean) {
        container.appScope.launch {
            prefsStore.setWebAccessEnabled(enabled)
            if (enabled && settings.value.onboardingCompleted) {
                BaynanaBackgroundService.ensureStarted(appContext)
            } else {
                webPortal.stop()
                if (!p2p.state.value.isScreenSharing) {
                    BaynanaBackgroundService.stop(appContext)
                }
            }
        }
    }

    fun setFloatingHomeHearts(enabled: Boolean) {
        if (enabled) playSound(AppSoundEffect.FLOATING_HEARTS) else playSound(AppSoundEffect.TAP)
        container.appScope.launch(Dispatchers.IO) {
            prefsStore.setFloatingHomeHearts(enabled)
            p2p.sendEncryptedAction(
                P2pSessionManager.ACTION_HOME_COVER,
                "home_floating_hearts",
                container.homeCoverPayloadAdapter.toJson(
                    HomeCoverSyncPayload(
                        actionType = "FLOATING_HEARTS",
                        floatingHeartsEnabled = enabled
                    )
                )
            )
        }
    }

    fun clearPendingHeartPulseForHome() {
        container.appScope.launch {
            prefsStore.setPendingHeartPulseForHome(false)
        }
    }

    fun setCustomRingtoneFromUri(uri: Uri?) {
        container.appScope.launch(Dispatchers.IO) {
            val ringtonesDir = File(appContext.filesDir, "ringtones").apply { mkdirs() }
            if (uri == null) {
                ringtonesDir.listFiles()?.forEach { it.delete() }
                prefsStore.setCustomRingtonePath("")
                return@launch
            }
            val dest = File(ringtonesDir, "custom_ringtone_${System.currentTimeMillis()}.audio")
            val copied = runCatching {
                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { out ->
                        input.copyTo(out)
                    }
                    dest.length() > 0L
                } ?: false
            }.getOrDefault(false)
            if (copied) {
                ringtonesDir.listFiles { f -> f.name != dest.name }?.forEach { it.delete() }
                prefsStore.setCustomRingtonePath(dest.absolutePath)
            } else {
                runCatching { dest.delete() }
            }
        }
    }

    fun approveWebRequest(requestId: String) {
        webPortal.approvePendingRequest(requestId)
    }

    fun rejectWebRequest(requestId: String) {
        webPortal.rejectPendingRequest(requestId)
    }

    fun dismissWebCodeDialog(requestId: String) {
        webPortal.dismissActiveChallenge(requestId)
    }

    fun authorizeWebViaQr(rawQr: String): Boolean {
        val trimmed = rawQr.trim()
        val requestId = when {
            trimmed.startsWith("BAYNANA_WEB:", ignoreCase = true) ->
                trimmed.substringAfter(':').trim()
            else -> ""
        }
        if (requestId.isBlank()) return false
        return webPortal.authorizeRequestDirectly(requestId)
    }

    fun removeTrustedWebDevice(deviceId: String) {
        container.appScope.launch(Dispatchers.IO) {
            val target = settings.value.trustedWebDevices.firstOrNull { it.id == deviceId }
            if (target != null) {
                webPortal.revokeTokenHash(target.tokenHash)
            }
            prefsStore.removeTrustedWebDevice(deviceId)
        }
    }

    fun revokeWebSessions() {
        webPortal.revokeAllSessionsAndPending()
        container.appScope.launch(Dispatchers.IO) {
            prefsStore.clearTrustedWebDevices()
        }
    }

    fun getWebAccessUrls(): Pair<String?, String?> {
        val port = webPortal.serverPort.value
        val wifiIp = p2pState.value.localIp
        val ztIp = p2pState.value.zeroTierIp
        return Pair(
            wifiIp?.let { "http://$it:$port" },
            ztIp?.let { "http://$it:$port" }
        )
    }

    fun getPrivateRelayToken(): String = crypto.getPrivateRelayToken()

    fun savePrivateRelaySettings(
        enabled: Boolean,
        url: String,
        token: String
    ) {
        container.appScope.launch(Dispatchers.IO) {
            val trimmedUrl = url.trim().trimEnd('/')
            val validUrl = com.example.core.p2p.PrivateRelayClient.normalizeAndValidateBaseUrl(trimmedUrl)
            val finalEnabled = enabled && validUrl != null
            prefsStore.setPrivateRelayConfig(
                enabled = finalEnabled,
                url = validUrl ?: trimmedUrl
            )
            crypto.savePrivateRelayToken(token)
            if (finalEnabled) {
                p2p.triggerPrivateRelaySync()
            }
        }
    }

    fun testPrivateRelayConnection(
        url: String,
        token: String,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            val res = p2p.testPrivateRelay(url, token)
            withContext(Dispatchers.Main) {
                if (res.isSuccess) {
                    onResult(true, res.getOrNull() ?: "OK")
                } else {
                    onResult(false, res.exceptionOrNull()?.localizedMessage ?: "Connection failed")
                }
            }
        }
    }

    fun toggleStickerPack(packId: String) {
        container.appScope.launch { prefsStore.toggleStickerPack(packId) }
    }

    fun addHomeCoverUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        container.appScope.launch(Dispatchers.IO) {
            uris.forEach { uri ->
                val coverId = UUID.randomUUID().toString()
                val savedPath = container.copyUriToInternalFile(uri, "home_cover_${coverId}.jpg")
                if (savedPath != null) {
                    prefsStore.addHomeCoverEntry(HomeCoverEntry(id = coverId, path = savedPath, addedBy = "ME"))
                    val b64 = p2p.encodeImageForSync(savedPath, maxDim = 1280, quality = 82)
                    p2p.sendEncryptedAction(
                        P2pSessionManager.ACTION_HOME_COVER,
                        "cover_$coverId",
                        container.homeCoverPayloadAdapter.toJson(
                            HomeCoverSyncPayload(
                                actionType = "ADD",
                                coverId = coverId,
                                coverBase64 = b64,
                                preset = 0,
                                addedBy = "ME",
                                isReset = false
                            )
                        )
                    )
                }
            }
        }
    }

    fun saveEditedHomeCover(coverId: String?, editedPath: String) {
        container.appScope.launch(Dispatchers.IO) {
            val targetId = coverId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
            val action = if (coverId != null) "UPDATE" else "ADD"
            if (coverId != null) {
                prefsStore.updateHomeCoverEntry(targetId, editedPath)
            } else {
                prefsStore.addHomeCoverEntry(HomeCoverEntry(id = targetId, path = editedPath, addedBy = "ME"))
            }
            val b64 = p2p.encodeImageForSync(editedPath, maxDim = 1280, quality = 82)
            p2p.sendEncryptedAction(
                P2pSessionManager.ACTION_HOME_COVER,
                "cover_$targetId",
                container.homeCoverPayloadAdapter.toJson(
                    HomeCoverSyncPayload(
                        actionType = action,
                        coverId = targetId,
                        coverBase64 = b64,
                        preset = 0,
                        addedBy = "ME",
                        isReset = false
                    )
                )
            )
        }
    }

    fun removeHomeCover(coverId: String) {
        removeHomeCovers(listOf(coverId))
    }

    fun removeHomeCovers(coverIds: Collection<String>) {
        val idList = coverIds.distinct()
        if (idList.isEmpty()) return
        container.appScope.launch(Dispatchers.IO) {
            prefsStore.removeHomeCoverEntries(idList)
            idList.forEach { coverId ->
                p2p.sendEncryptedAction(
                    P2pSessionManager.ACTION_HOME_COVER,
                    "cover_del_$coverId",
                    container.homeCoverPayloadAdapter.toJson(
                        HomeCoverSyncPayload(
                            actionType = "DELETE",
                            coverId = coverId
                        )
                    )
                )
            }
        }
    }

    fun setHomeCoverMode(mode: String) {
        container.appScope.launch(Dispatchers.IO) {
            prefsStore.setHomeCoverMode(mode)
            p2p.sendEncryptedAction(
                P2pSessionManager.ACTION_HOME_COVER,
                "home_cover_mode",
                container.homeCoverPayloadAdapter.toJson(
                    HomeCoverSyncPayload(
                        actionType = "MODE",
                        displayMode = mode
                    )
                )
            )
        }
    }

    fun setHomePreset(preset: Int) {
        container.appScope.launch(Dispatchers.IO) {
            prefsStore.setHomeDecoration(null, preset)
            p2p.sendEncryptedAction(
                P2pSessionManager.ACTION_HOME_COVER,
                "home_cover",
                container.homeCoverPayloadAdapter.toJson(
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
        container.appScope.launch(Dispatchers.IO) {
            prefsStore.resetHomeDecoration()
            p2p.sendEncryptedAction(
                P2pSessionManager.ACTION_HOME_COVER,
                "home_cover",
                container.homeCoverPayloadAdapter.toJson(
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

    fun sendHeartPulse() {
        container.sendHeartPulse()
    }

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
        container.sendChatMessage(
            msgType = msgType,
            text = text,
            stickerId = stickerId,
            localFilePath = localFilePath,
            mediaName = mediaName,
            replyToId = replyToId
        )
    }

    fun sendPhotoInChat(uri: Uri) {
        container.appScope.launch(Dispatchers.IO) {
            val rawPath = container.copyUriToInternalFile(uri, "chat_img_${System.currentTimeMillis()}.jpg")
                ?: return@launch
            val finalPath = container.applyPhotoUploadQuality(rawPath, settings.value.photoUploadQuality)
            sendChatMessage(msgType = "IMAGE", localFilePath = finalPath, mediaName = "photo.jpg")
        }
    }

    fun sendVideoInChat(uri: Uri) {
        container.appScope.launch(Dispatchers.IO) {
            val path = container.copyUriToInternalFile(uri, "chat_vid_${System.currentTimeMillis()}.mp4")
                ?: return@launch
            sendChatMessage(msgType = "VIDEO", localFilePath = path, mediaName = "video.mp4")
        }
    }

    fun sendFileInChat(uri: Uri, fileName: String) {
        container.appScope.launch(Dispatchers.IO) {
            val path = container.copyUriToInternalFile(uri, "file_${System.currentTimeMillis()}_$fileName")
                ?: return@launch
            sendChatMessage(msgType = "FILE", text = fileName, localFilePath = path, mediaName = fileName)
        }
    }

    suspend fun copyChatDraftMedia(uri: Uri, isVideo: Boolean): String? =
        withContext(Dispatchers.IO) {
            container.copyMediaDraftSync(uri, isVideo)
        }

    fun sendMediaBatchInChat(
        items: List<Pair<String, Boolean>>,
        caption: String,
        replyToId: String? = null
    ) {
        container.sendMediaBatchInChat(items, caption, replyToId)
    }

    fun deleteBatchMediaItems(msgId: String, itemIds: Set<String>) {
        container.deleteBatchMediaItems(msgId, itemIds)
    }

    fun toggleVoiceRecording() {
        container.appScope.launch(Dispatchers.IO) {
            val recordedFile = synchronized(container.recordingLock) {
                if (container.isRecordingAudio.value) {
                    val file = voiceNoteRecorder.stopRecording()
                    container.isRecordingAudio.value = false
                    file
                } else {
                    val started = voiceNoteRecorder.startRecording()
                    container.isRecordingAudio.value = started != null
                    null
                }
            }
            if (recordedFile != null) {
                sendChatMessage(
                    msgType = "AUDIO",
                    localFilePath = recordedFile.absolutePath,
                    mediaName = recordedFile.name
                )
            }
        }
    }

    fun cancelVoiceRecording() {
        container.appScope.launch(Dispatchers.IO) {
            synchronized(container.recordingLock) {
                voiceNoteRecorder.cancelRecording()
                container.isRecordingAudio.value = false
            }
        }
    }

    fun recallMessageForBoth(id: String) {
        container.recallMessageForBoth(id)
    }

    fun editChatMessage(id: String, newText: String) {
        container.editChatMessage(id, newText)
    }

    fun sendTyping(typing: Boolean) {
        p2p.sendTypingIndicator(typing)
    }

    fun deleteCallLogs(ids: List<String>) {
        p2p.deleteCallLogsByIds(ids)
    }

    fun deleteMessageLocally(id: String) {
        container.deleteMessageLocally(id)
    }

    fun toggleMessageFavorite(msg: ChatMessageEntity) {
        container.toggleMessageFavorite(msg)
    }

    fun setMessagesFavorite(ids: Collection<String>, favorite: Boolean) {
        container.setMessagesFavorite(ids, favorite)
    }

    fun setChatToggles(walkieTalkie: Boolean, stickerSuggestions: Boolean) {
        container.appScope.launch {
            prefsStore.setChatToggles(walkieTalkie, stickerSuggestions)
        }
    }

    fun saveGifSelfieBurst(jpegFrames: List<ByteArray>, filterName: String) {
        container.appScope.launch(Dispatchers.IO) {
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
                    storyDateEpochDay = EpochDayUtils.millisToLocalEpochDay(now),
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
        container.sendLoveLetter(title, body, stationeryId, musicTrackId, delayHours)
    }

    fun markLetterOpened(id: String) {
        container.markLetterOpened(id)
    }

    fun deleteLoveLetters(ids: Collection<String>) {
        container.deleteLoveLetters(ids)
    }

    fun addMemoryPhoto(uri: Uri, albumName: String, caption: String, storyEpochDay: Long) {
        addMemoryMedia(
            uri = uri,
            editedPath = null,
            isVideo = false,
            albumName = albumName,
            caption = caption,
            storyEpochDay = storyEpochDay
        )
    }

    fun addMemoryMedia(
        uri: Uri?,
        editedPath: String?,
        isVideo: Boolean,
        albumName: String,
        caption: String,
        storyEpochDay: Long
    ) {
        container.addMemoryMedia(uri, editedPath, isVideo, albumName, caption, storyEpochDay)
    }

    fun toggleMemoryFavorite(memory: MemoryPhotoEntity) {
        container.toggleMemoryFavorite(memory)
    }

    fun updateMemoryMeta(
        id: String,
        caption: String,
        albumName: String,
        epochDay: Long,
        editedImagePath: String? = null
    ) {
        container.updateMemoryMeta(id, caption, albumName, epochDay, editedImagePath)
    }

    fun deleteMemory(id: String) {
        container.deleteMemory(id)
    }

    fun deleteMemories(ids: Collection<String>) {
        container.deleteMemories(ids)
    }

    fun addMemoriesBatch(
        uris: List<Uri>,
        editedPath: String?,
        albumName: String,
        caption: String,
        storyEpochDay: Long,
        editedPathsByIndex: Map<Int, String> = emptyMap()
    ) {
        container.addMemoriesBatch(uris, editedPath, albumName, caption, storyEpochDay, editedPathsByIndex)
    }

    fun assignMemoriesToAlbum(ids: Collection<String>, albumName: String) {
        container.assignMemoriesToAlbum(ids, albumName)
    }

    fun removeMemoriesFromAlbum(ids: Collection<String>) {
        container.removeMemoriesFromAlbum(ids)
    }

    fun setMemoriesFavorite(ids: Collection<String>, favorite: Boolean) {
        container.setMemoriesFavorite(ids, favorite)
    }

    fun updateMemoriesCaption(ids: Collection<String>, caption: String) {
        container.updateMemoriesCaption(ids, caption)
    }

    fun downloadAllMemories(msgDone: String) {
        container.appScope.launch(Dispatchers.IO) {
            val count = backupManager.downloadAllMemoriesToGallery()
            container.statusBanner.value = "$msgDone ($count)"
        }
    }

    fun createCustomAlbum(name: String, coverUri: Uri?, selectedMemoryIds: List<String>) {
        container.createCustomAlbum(name, coverUri, selectedMemoryIds)
    }

    fun updateCustomAlbum(
        album: AlbumEntity,
        newName: String,
        newCoverUri: Uri?,
        addMemoryIds: List<String>,
        addNewPhotoUris: List<Uri>,
        removeMemoryIds: List<String>
    ) {
        container.updateCustomAlbum(
            album,
            newName,
            newCoverUri,
            addMemoryIds,
            addNewPhotoUris,
            removeMemoryIds
        )
    }

    fun deleteCustomAlbum(album: AlbumEntity) {
        container.deleteCustomAlbum(album)
    }

    fun deleteCustomAlbums(albums: List<AlbumEntity>) {
        container.deleteCustomAlbums(albums)
    }

    fun saveSharedNote(
        id: String?,
        title: String,
        content: String,
        mode: String,
        displayEpochDay: Long,
        isDraft: Boolean
    ) {
        container.saveSharedNote(id, title, content, mode, displayEpochDay, isDraft)
    }

    fun toggleNoteFavorite(note: SharedNoteEntity) {
        container.toggleNoteFavorite(note)
    }

    fun deleteNote(id: String) {
        container.deleteNote(id)
    }

    fun deleteNotes(ids: Collection<String>) {
        container.deleteNotes(ids)
    }

    fun saveCalendarItem(
        id: String?,
        kind: String,
        title: String,
        notes: String,
        epochDay: Long,
        timeMinutes: Int,
        alertMinutes: Int = -1,
        countFromDayOne: Boolean,
        repeatAnnually: Boolean,
        showOnHome: Boolean,
        colorTag: String
    ) {
        container.saveCalendarItem(
            id = id,
            kind = kind,
            title = title,
            notes = notes,
            epochDay = epochDay,
            timeMinutes = timeMinutes,
            alertMinutes = alertMinutes,
            countFromDayOne = countFromDayOne,
            repeatAnnually = repeatAnnually,
            showOnHome = showOnHome,
            colorTag = colorTag
        )
    }

    fun deleteCalendarItem(id: String) {
        container.deleteCalendarItem(id)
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
        statusMessage: String = settings.value.myStatusMessage,
        statusEmoji: String = settings.value.myStatusEmoji,
        gender: String = settings.value.myGender,
        partnerCustomNickname: String = settings.value.partnerCustomNickname,
        birthdayEpochDay: Long?,
        socialLinks: List<SocialLinkItem>,
        avatarUri: Uri? = null
    ) {
        container.updateProfileAndSync(
            displayName = displayName,
            myNickname = myNickname,
            age = age,
            governorate = governorate,
            city = city,
            mood = mood,
            weather = weather,
            locationLabel = locationLabel,
            statusMessage = statusMessage,
            statusEmoji = statusEmoji,
            gender = gender,
            partnerCustomNickname = partnerCustomNickname,
            birthdayEpochDay = birthdayEpochDay,
            socialLinks = socialLinks,
            avatarUri = avatarUri
        )
    }

    fun unpairKeepDataAndResetToPairing(onComplete: () -> Unit) {
        container.appScope.launch(Dispatchers.IO) {
            BaynanaBackgroundService.stop(appContext)
            webPortal.revokeAllSessionsAndPending()
            webPortal.stop()
            prefsStore.clearTrustedWebDevices()
            p2p.unpairKeepLocalData()
            prefsStore.resetSettingsOnDisconnect(wipeAllData = false)
            withContext(Dispatchers.Main) {
                onComplete()
            }
        }
    }

    fun disconnectAndWipeAllData(onComplete: () -> Unit) {
        container.appScope.launch(Dispatchers.IO) {
            BaynanaBackgroundService.stop(appContext)
            webPortal.revokeAllSessionsAndPending()
            webPortal.stop()
            prefsStore.clearTrustedWebDevices()
            p2p.clearPartnerDisconnectPrompt()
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
                "saved_pictures",
                "ringtones"
            ).forEach { dirName ->
                File(appContext.filesDir, dirName).deleteRecursively()
            }
            prefsStore.resetSettingsOnDisconnect(wipeAllData = true)
            prefsStore.ensureDeviceId()
            container.isLocked.value = false
            p2p.startLocalServices()
            withContext(Dispatchers.Main) {
                onComplete()
            }
        }
    }

    fun markNotificationsRead() {
        container.markNotificationsRead()
    }

    fun clearNotifications() {
        container.clearNotifications()
    }

    fun deleteNotifications(ids: Collection<String>) {
        container.deleteNotificationsByIds(ids)
    }

    fun exportEncryptedBackup(uri: Uri, password: String, doneMsg: String, errMsg: String) {
        container.appScope.launch(Dispatchers.IO) {
            val ok = backupManager.exportEncryptedArchive(uri, password)
            container.statusBanner.value = if (ok) doneMsg else errMsg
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
        container.appScope.launch(Dispatchers.IO) {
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
                    container.refreshWeatherForLocation(restored.myGovernorate, restored.myCity)
                }
                container.statusBanner.value = "$donePrefix ($count)"
            } else {
                container.statusBanner.value = errMsg
            }
            withContext(Dispatchers.Main) {
                onResult(ok)
            }
        }
    }
}
