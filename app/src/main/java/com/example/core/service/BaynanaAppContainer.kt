package com.example.core.service

import android.app.Application
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.PowerManager
import android.util.Base64
import androidx.core.graphics.scale
import com.example.MainActivity
import com.example.core.audio.AmbientMusicPlayer
import com.example.core.audio.AppMusicPlayer
import com.example.core.audio.AppSoundEffect
import com.example.core.audio.BaynanaSoundEffects
import com.example.core.audio.VoiceNoteRecorder
import com.example.core.chat.ChatMediaAttachment
import com.example.core.chat.ChatMediaBatchUtils
import com.example.core.crypto.CryptoManager
import com.example.core.p2p.AlbumSyncPayload
import com.example.core.p2p.CalendarSyncPayload
import com.example.core.p2p.ChatMediaSyncItem
import com.example.core.p2p.ChatSyncPayload
import com.example.core.p2p.DeleteSyncPayload
import com.example.core.p2p.HomeCoverSyncPayload
import com.example.core.p2p.LoveLetterSyncPayload
import com.example.core.p2p.MemoryMetaSyncPayload
import com.example.core.p2p.MemorySyncPayload
import com.example.core.p2p.NoteSyncPayload
import com.example.core.p2p.P2pSessionManager
import com.example.core.p2p.ProfileSyncPayload
import com.example.core.p2p.VoiceCallStatus
import com.example.core.time.EpochDayUtils
import com.example.core.time.HolidayCatalog
import com.example.core.weather.EgyptWeatherService
import com.example.core.web.LocalWebPortalServer
import com.example.core.web.WebCallSnapshot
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
import com.example.data.prefs.LanguageMode
import com.example.data.prefs.SocialLinkItem
import com.example.ui.i18n.EgyptianArabicStrings
import com.example.ui.i18n.EnglishStrings
import com.example.ui.theme.ThemeMode
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.Locale
import java.util.UUID

class BaynanaAppContainer(application: Application) {

    val appContext: Context = application.applicationContext
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val prefsStore = AppPreferencesStore(appContext)
    val crypto = CryptoManager(appContext)
    val db = BaynanaDatabase.getInstance(appContext, crypto.getOrCreateDatabaseKey())
    val voiceNoteRecorder = VoiceNoteRecorder(appContext)
    val ambientMusicPlayer = AmbientMusicPlayer(appScope)
    val appMusicPlayer = AppMusicPlayer(appContext)
    val soundEffects = BaynanaSoundEffects(appScope, { settingsSnapshot.soundEffectsEnabled }, appContext)
    val notificationHelper = BaynanaNotificationHelper(appContext)
    val p2p = P2pSessionManager(appContext, appScope, db, prefsStore, crypto)
    val backupManager = BackupAndTransferManager(appContext, db, prefsStore, crypto)

    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val chatPayloadAdapter = moshi.adapter(ChatSyncPayload::class.java)
    private val letterPayloadAdapter = moshi.adapter(LoveLetterSyncPayload::class.java)
    private val memoryPayloadAdapter = moshi.adapter(MemorySyncPayload::class.java)
    private val memoryMetaPayloadAdapter = moshi.adapter(MemoryMetaSyncPayload::class.java)
    private val notePayloadAdapter = moshi.adapter(NoteSyncPayload::class.java)
    private val calendarPayloadAdapter = moshi.adapter(CalendarSyncPayload::class.java)
    private val profilePayloadAdapter = moshi.adapter(ProfileSyncPayload::class.java)
    val homeCoverPayloadAdapter = moshi.adapter(HomeCoverSyncPayload::class.java)
    private val deletePayloadAdapter = moshi.adapter(DeleteSyncPayload::class.java)
    private val albumPayloadAdapter = moshi.adapter(AlbumSyncPayload::class.java)

    val isLocked = MutableStateFlow(false)
    val isAppForeground = MutableStateFlow(false)
    val isRecordingAudio = MutableStateFlow(false)
    val statusBanner = MutableStateFlow<String?>(null)
    val myPublicKeyBase64 = MutableStateFlow("")

    @Volatile
    private var settingsSnapshot: AppSettings = AppSettings()

    @Volatile
    private var lockCheckedOnce: Boolean = false

    val recordingLock = Any()
    private val milestoneSyncMutex = Mutex()
    private val firedSessionAlerts = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    val webPortal: LocalWebPortalServer = LocalWebPortalServer(
        context = appContext,
        scope = appScope,
        db = db,
        prefs = prefsStore,
        isAppLockedProvider = { isLocked.value && !settingsSnapshot.webAccessEnabled },
        isPartnerOnlineProvider = { p2p.state.value.isPartnerOnline },
        isArabicProvider = { isArabicNow() },
        verifyAppPinProvider = { pin -> crypto.verifyPin(pin) },
        onSendChatText = { text -> sendChatMessage(msgType = "TEXT", text = text) },
        onSendHeartPulse = { sendHeartPulse() },
        onSaveNote = { title, content, mode ->
            saveSharedNote(
                id = null,
                title = title,
                content = content,
                mode = mode,
                displayEpochDay = EpochDayUtils.localTodayEpochDay(),
                isDraft = false
            )
        },
        onSaveCalendarEvent = { title, notes, epochDay ->
            saveCalendarItem(
                id = null,
                kind = "EVENT",
                title = title,
                notes = notes,
                epochDay = epochDay,
                timeMinutes = 18 * 60,
                alertMinutes = -1,
                countFromDayOne = false,
                repeatAnnually = false,
                showOnHome = false,
                colorTag = "rose"
            )
        },
        onSendChatMessageFull = { msgType, text, stickerId, replyToId ->
            sendChatMessage(
                msgType = msgType,
                text = text,
                stickerId = stickerId,
                replyToId = replyToId
            )
        },
        onSendChatMediaFile = { msgType, filePath, mediaName ->
            val finalPath = if (msgType == "IMAGE") {
                applyPhotoUploadQuality(filePath, settingsSnapshot.photoUploadQuality)
            } else {
                filePath
            }
            sendChatMessage(
                msgType = msgType,
                localFilePath = finalPath,
                mediaName = mediaName
            )
        },
        onRecallChatMessage = { id -> recallMessageForBoth(id) },
        onToggleChatFavorite = { id ->
            appScope.launch(Dispatchers.IO) {
                val msg = db.chatDao().getAllMessages().firstOrNull { it.id == id } ?: return@launch
                toggleMessageFavorite(msg)
            }
        },
        onDeleteChatLocal = { id -> deleteMessageLocally(id) },
        onAddMemoryFromFile = { filePath, isVideo, albumName, caption ->
            val finalPath = if (!isVideo) {
                applyPhotoUploadQuality(filePath, settingsSnapshot.photoUploadQuality)
            } else {
                filePath
            }
            addMemoryMedia(
                uri = null,
                editedPath = finalPath,
                isVideo = isVideo,
                albumName = albumName,
                caption = caption,
                storyEpochDay = EpochDayUtils.localTodayEpochDay()
            )
        },
        onToggleMemoryFavorite = { id ->
            appScope.launch(Dispatchers.IO) {
                val mem = db.memoryPhotoDao().getAllMemories().firstOrNull { it.id == id } ?: return@launch
                toggleMemoryFavorite(mem)
            }
        },
        onDeleteMemory = { id -> deleteMemory(id) },
        onCreateAlbumSimple = { name, coverMemoryId ->
            createCustomAlbum(
                name = name,
                coverUri = null,
                selectedMemoryIds = listOfNotNull(coverMemoryId)
            )
        },
        onDeleteAlbumById = { id ->
            appScope.launch(Dispatchers.IO) {
                val album = db.albumDao().getAllAlbums().firstOrNull { it.id == id } ?: return@launch
                deleteCustomAlbum(album)
            }
        },
        onSaveNoteFull = { id, title, content, mode, isDraft ->
            saveSharedNote(
                id = id,
                title = title,
                content = content,
                mode = mode,
                displayEpochDay = EpochDayUtils.localTodayEpochDay(),
                isDraft = isDraft
            )
        },
        onToggleNoteFavorite = { id ->
            appScope.launch(Dispatchers.IO) {
                val note = db.sharedNoteDao().getAllNotes().firstOrNull { it.id == id } ?: return@launch
                toggleNoteFavorite(note)
            }
        },
        onDeleteNote = { id -> deleteNote(id) },
        onSaveCalendarItemFull = { kind, title, notes, epochDay, timeMinutes, countFromDayOne, repeatAnnually, showOnHome ->
            saveCalendarItem(
                id = null,
                kind = kind,
                title = title,
                notes = notes,
                epochDay = epochDay,
                timeMinutes = timeMinutes,
                alertMinutes = -1,
                countFromDayOne = countFromDayOne,
                repeatAnnually = repeatAnnually,
                showOnHome = showOnHome,
                colorTag = "rose"
            )
        },
        onDeleteCalendarItem = { id -> deleteCalendarItem(id) },
        onSendLoveLetter = { title, body, stationeryId, delayHours ->
            sendLoveLetter(
                title = title,
                body = body,
                stationeryId = stationeryId,
                musicTrackId = "moonlight",
                delayHours = delayHours
            )
        },
        onSendLoveLetterWithMusic = { title, body, stationeryId, musicTrackId, delayHours ->
            sendLoveLetter(
                title = title,
                body = body,
                stationeryId = stationeryId,
                musicTrackId = musicTrackId,
                delayHours = delayHours
            )
        },
        onMarkLetterOpened = { id -> markLetterOpened(id) },
        onUpdateQuickProfile = { displayName, nickname, mood, statusMessage, statusEmoji, weather, governorate, city, themeMode, languageMode ->
            appScope.launch(Dispatchers.IO) {
                themeMode?.let { raw ->
                    runCatching { ThemeMode.valueOf(raw) }.getOrNull()?.let { prefsStore.setThemeMode(it) }
                }
                languageMode?.let { raw ->
                    runCatching { LanguageMode.valueOf(raw) }.getOrNull()?.let { prefsStore.setLanguageMode(it) }
                }
                val cur = prefsStore.settingsFlow.first()
                val nextGov = governorate?.takeIf { it.isNotBlank() } ?: cur.myGovernorate
                val nextCity = city?.takeIf { it.isNotBlank() } ?: cur.myCity
                val nextLocLabel = listOf(nextCity, nextGov).filter { it.isNotBlank() }.joinToString(", ")
                    .ifBlank { cur.myLocationLabel }
                val profileChanged = displayName != null || nickname != null || mood != null ||
                    statusMessage != null || statusEmoji != null || weather != null ||
                    governorate != null || city != null
                if (profileChanged) {
                    prefsStore.updateMyProfile(
                        displayName = displayName?.takeIf { it.isNotBlank() } ?: cur.myDisplayName,
                        myNickname = nickname ?: cur.myNickname,
                        age = cur.myAge,
                        governorate = nextGov,
                        city = nextCity,
                        mood = mood?.takeIf { it.isNotBlank() } ?: cur.myMood,
                        weather = weather?.takeIf { it.isNotBlank() } ?: cur.myWeather,
                        locationLabel = nextLocLabel,
                        statusMessage = statusMessage ?: cur.myStatusMessage,
                        statusEmoji = statusEmoji ?: cur.myStatusEmoji,
                        gender = cur.myGender,
                        birthdayEpochDay = cur.myBirthdayEpochDay,
                        socialLinks = cur.mySocialLinks,
                        avatarPath = null
                    )
                    if (governorate != null || city != null) {
                        val snap = EgyptWeatherService.fetchLiveWeather(nextGov, nextCity)
                        if (snap != null) {
                            val cond = if (isArabicNow()) snap.conditionAr else snap.conditionEn
                            prefsStore.updateLiveWeather(
                                emoji = snap.emoji,
                                tempC = snap.tempCelsius,
                                tempMaxC = snap.tempMaxCelsius,
                                tempMinC = snap.tempMinCelsius,
                                condition = cond
                            )
                        }
                    }
                    val latest = prefsStore.settingsFlow.first()
                    p2p.updateAdvertisedDeviceName(latest.myDisplayName)
                    if (latest.isPaired || p2p.state.value.isVerifiedSession) {
                        pushProfilePacket(latest)
                    }
                }
            }
        },
        onClearNotifications = { clearNotifications() },
        onMarkNotificationsRead = { markNotificationsRead() },
        onBrowserApprovalRequested = { req ->
            if (!isAppForeground.value) {
                notificationHelper.showBrowserApprovalNeededNotification(
                    browserLabel = req.browserLabel,
                    clientIp = req.clientIp,
                    isArabic = isArabicNow()
                )
            }
        },
        onNewBrowserLogin = { dev ->
            if (settingsSnapshot.loginAlertEnabled) {
                val now = System.currentTimeMillis()
                appScope.launch(Dispatchers.IO) {
                    db.notificationDao().insert(
                        ActivityNotificationEntity(
                            id = UUID.randomUUID().toString(),
                            kind = "profile",
                            titleAr = "🔐 دخول جديد من المتصفح",
                            titleEn = "🔐 New Browser Login",
                            bodyAr = "${dev.deviceName} (${dev.browserName}) • ${dev.clientIp}",
                            bodyEn = "${dev.deviceName} (${dev.browserName}) • ${dev.clientIp}",
                            createdAt = now
                        )
                    )
                }
                notificationHelper.showBrowserLoginAlert(
                    deviceName = dev.deviceName,
                    browserName = dev.browserName,
                    clientIp = dev.clientIp,
                    isArabic = isArabicNow()
                )
            }
        },
        onUpdateExtendedProfile = { gender, partnerCustomNickname ->
            appScope.launch(Dispatchers.IO) {
                val cur = prefsStore.settingsFlow.first()
                prefsStore.updateMyProfile(
                    displayName = cur.myDisplayName,
                    myNickname = cur.myNickname,
                    age = cur.myAge,
                    governorate = cur.myGovernorate,
                    city = cur.myCity,
                    mood = cur.myMood,
                    statusMessage = cur.myStatusMessage,
                    statusEmoji = cur.myStatusEmoji,
                    gender = gender ?: cur.myGender,
                    partnerCustomNickname = partnerCustomNickname ?: cur.partnerCustomNickname,
                    weather = cur.myWeather,
                    locationLabel = cur.myLocationLabel,
                    birthdayEpochDay = cur.myBirthdayEpochDay,
                    socialLinks = cur.mySocialLinks,
                    avatarPath = null
                )
                val latest = prefsStore.settingsFlow.first()
                if (latest.isPaired || p2p.state.value.isVerifiedSession) {
                    pushProfilePacket(latest)
                }
            }
        },
        onUpdateFullProfileWeb = { displayName, nickname, statusEmoji, statusMessage, gender, birthdayEpochDay, clearBirthday, governorate, city, socialLinks, avatarBase64 ->
            appScope.launch(Dispatchers.IO) {
                val cur = prefsStore.settingsFlow.first()
                val newAvatarPath = if (!avatarBase64.isNullOrBlank()) {
                    runCatching {
                        val clean = avatarBase64.substringAfter("base64,", avatarBase64)
                        val bytes = android.util.Base64.decode(clean, android.util.Base64.DEFAULT)
                        if (bytes.isNotEmpty() && bytes.size <= 8 * 1024 * 1024) {
                            val dir = File(appContext.filesDir, "avatars").apply { mkdirs() }
                            val f = File(dir, "my_avatar_${System.currentTimeMillis()}.jpg")
                            f.writeBytes(bytes)
                            f.absolutePath
                        } else null
                    }.getOrNull()
                } else null
                val nextBday = when {
                    clearBirthday -> null
                    birthdayEpochDay != null -> birthdayEpochDay
                    else -> cur.myBirthdayEpochDay
                }
                val nextAge = com.example.core.time.EpochDayUtils.calculateAgeFromEpochDay(nextBday) ?: cur.myAge
                val nextGov = governorate?.takeIf { it.isNotBlank() } ?: cur.myGovernorate
                val nextCity = city?.takeIf { it.isNotBlank() } ?: cur.myCity
                val nextLoc = listOf(nextCity, nextGov).filter { it.isNotBlank() }.joinToString(", ")
                prefsStore.updateMyProfile(
                    displayName = displayName ?: cur.myDisplayName,
                    myNickname = nickname ?: cur.myNickname,
                    age = nextAge,
                    governorate = nextGov,
                    city = nextCity,
                    mood = cur.myMood,
                    statusMessage = statusMessage ?: cur.myStatusMessage,
                    statusEmoji = statusEmoji ?: cur.myStatusEmoji,
                    gender = gender ?: cur.myGender,
                    partnerCustomNickname = cur.partnerCustomNickname,
                    weather = cur.myWeather,
                    locationLabel = nextLoc.ifBlank { cur.myLocationLabel },
                    birthdayEpochDay = nextBday,
                    socialLinks = socialLinks ?: cur.mySocialLinks,
                    avatarPath = newAvatarPath
                )
                val latest = prefsStore.settingsFlow.first()
                if (latest.isPaired || p2p.state.value.isVerifiedSession) {
                    pushProfilePacket(latest)
                }
            }
        },
        onToggleHolidayCountry = { code ->
            appScope.launch(Dispatchers.IO) {
                prefsStore.toggleHolidayCountry(code)
            }
        },
        onPinSpecialDay = { itemId ->
            pinSpecialDayToHome(itemId)
        },
        onUpdateAlertSettings = { notifyChat, notifyCalls, notifyCalendar, notifyHeartPulse, loginAlertEnabled, previewDayCountInNotif, tempUnit ->
            appScope.launch(Dispatchers.IO) {
                prefsStore.setAlertSettings(
                    notifyChat = notifyChat,
                    notifyCalls = notifyCalls,
                    notifyCalendar = notifyCalendar,
                    notifyHeartPulse = notifyHeartPulse,
                    loginAlertEnabled = loginAlertEnabled
                )
                val cur = prefsStore.settingsFlow.first()
                prefsStore.setExtraSettings(
                    tempUnit = tempUnit,
                    photoQuality = cur.photoUploadQuality,
                    previewDayCount = previewDayCountInNotif
                )
            }
        },
        onEditChatMessage = { id, newText -> editChatMessage(id, newText) },
        onDeleteCallLogs = { ids -> p2p.deleteCallLogsByIds(ids) },
        isPartnerTypingProvider = { p2p.partnerTyping.value },
        onSendTyping = { typing -> p2p.sendTypingIndicator(typing) },
        onSetFloatingHearts = { enabled ->
            if (enabled) playSound(AppSoundEffect.FLOATING_HEARTS)
            appScope.launch(Dispatchers.IO) {
                prefsStore.setFloatingHomeHearts(enabled)
                p2p.sendEncryptedAction(
                    P2pSessionManager.ACTION_HOME_COVER,
                    "home_floating_hearts",
                    homeCoverPayloadAdapter.toJson(
                        HomeCoverSyncPayload(
                            actionType = "FLOATING_HEARTS",
                            floatingHeartsEnabled = enabled
                        )
                    )
                )
            }
        },
        onSendMediaBatchWeb = { items, caption, replyToId ->
            sendMediaBatchInChat(items, caption, replyToId)
        },
        onDeleteBatchMediaItems = { msgId, itemIds ->
            deleteBatchMediaItems(msgId, itemIds)
        },
        onUpdateSoundEffects = { enabled ->
            setSoundEffectsEnabled(enabled)
        },
        onUpdateAppMusic = { enabled, trackId ->
            appScope.launch(Dispatchers.IO) {
                val cur = prefsStore.settingsFlow.first()
                prefsStore.setAppMusic(
                    enabled = enabled ?: cur.appMusicEnabled,
                    trackId = trackId ?: if (enabled == true && cur.appMusicTrack.isBlank()) "DEFAULT" else cur.appMusicTrack
                )
            }
        },
        onDeleteMemories = { ids -> deleteMemories(ids) },
        onDeleteAlbumsByIds = { ids ->
            appScope.launch(Dispatchers.IO) {
                val albums = db.albumDao().getAllAlbums().filter { it.id in ids }
                if (albums.isNotEmpty()) deleteCustomAlbums(albums)
            }
        },
        onDeleteNotes = { ids -> deleteNotes(ids) },
        onDeleteLoveLetters = { ids -> deleteLoveLetters(ids) },
        onDeleteNotifications = { ids -> deleteNotificationsByIds(ids) },
        onRemoveHomeCover = { coverId ->
            appScope.launch(Dispatchers.IO) {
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
        },
        onUpdateStickerSuggestions = { enabled ->
            appScope.launch(Dispatchers.IO) {
                val cur = prefsStore.settingsFlow.first()
                prefsStore.setChatToggles(cur.walkieTalkieMode, enabled)
            }
        },
        onAddMemoryWithDate = { filePath, isVideo, albumName, caption, storyEpochDay ->
            val finalPath = if (!isVideo) {
                applyPhotoUploadQuality(filePath, settingsSnapshot.photoUploadQuality)
            } else {
                filePath
            }
            addMemoryMedia(
                uri = null,
                editedPath = finalPath,
                isVideo = isVideo,
                albumName = albumName,
                caption = caption,
                storyEpochDay = storyEpochDay.takeIf { it > 0L } ?: EpochDayUtils.localTodayEpochDay()
            )
        },
        onAssignMemoriesToAlbum = { ids, albumName -> assignMemoriesToAlbum(ids, albumName) },
        onRemoveMemoriesFromAlbum = { ids -> removeMemoriesFromAlbum(ids) },
        onSetMemoriesFavorite = { ids, favorite -> setMemoriesFavorite(ids, favorite) },
        onUpdateMemoriesCaption = { ids, caption -> updateMemoriesCaption(ids, caption) },
        onSetChatMessagesFavorite = { ids, favorite -> setMessagesFavorite(ids, favorite) },
        onUpdateMemoryMetaWithImage = { id, caption, albumName, epochDay, editedImagePath ->
            updateMemoryMeta(id, caption, albumName, epochDay, editedImagePath)
        },
        callStateProvider = {
            val st = p2p.state.value
            WebCallSnapshot(
                status = st.callStatus.name,
                isVideoCall = st.isVideoCall,
                isLocalVideoEnabled = st.isLocalVideoEnabled,
                isRemoteVideoEnabled = st.isRemoteVideoEnabled,
                isScreenSharing = st.isScreenSharing,
                isFrontCamera = st.isFrontCamera,
                isMuted = p2p.voiceCallEngine.isMuted.value,
                isSpeakerOn = p2p.voiceCallEngine.isSpeakerOn.value,
                isRingbackActive = st.isCallRingbackActive,
                callStartedAtMs = st.callStartedAtMs,
                lastOfflineAtMs = p2p.lastCallOfflineAtMs.value,
                lastEndedAtMs = p2p.lastCallEndedAtMs.value
            )
        },
        webIncomingMediaProvider = { afterAudioSeq, afterVideoSeq ->
            p2p.getWebIncomingMedia(afterAudioSeq, afterVideoSeq)
        },
        onStartCallFromWeb = { withVideo -> p2p.startVoiceCallOffer(withVideo = withVideo) },
        onAnswerCallFromWeb = { withVideo -> p2p.acceptIncomingCall(enableVideo = withVideo) },
        onEndOrRejectCallFromWeb = {
            notificationHelper.cancelIncomingCallNotification()
            p2p.endOrRejectVoiceCall()
        },
        onToggleCallMuteFromWeb = { p2p.voiceCallEngine.toggleMute() },
        onToggleCallSpeakerFromWeb = { p2p.voiceCallEngine.toggleSpeaker() },
        onToggleCallVideoFromWeb = { p2p.toggleCallVideo() },
        onSwitchCallCameraFromWeb = { p2p.switchCallCamera() },
        onSetCallScreenShareFromWeb = { active -> p2p.setScreenSharingActive(active) },
        onWebOutgoingAudio = { pcmBase64, seq -> p2p.sendExternalAudioFrame(pcmBase64, seq) },
        onWebOutgoingVideo = { jpegBytes, seq -> p2p.sendExternalVideoFrame(jpegBytes, seq) },
        isPartnerDisconnectedProvider = { p2p.partnerDisconnectPrompt.value },
        onPartnerDisconnectKeepFromWeb = { p2p.confirmPartnerDisconnectKeepData() },
        onPartnerDisconnectWipeFromWeb = { disconnectAndWipeAllData {} },
        onExportBackupFromWeb = { password ->
            kotlinx.coroutines.runBlocking(Dispatchers.IO) {
                backupManager.exportEncryptedArchiveBytes(password)
            }
        },
        onImportBackupFromWeb = { bytes, password ->
            kotlinx.coroutines.runBlocking(Dispatchers.IO) {
                val count = backupManager.importEncryptedArchiveBytes(bytes, password)
                if (count >= 0) {
                    val restored = prefsStore.settingsFlow.first()
                    if (restored.myDisplayName.isNotBlank()) {
                        p2p.updateAdvertisedDeviceName(restored.myDisplayName)
                    }
                    if (restored.myGovernorate.isNotBlank() && restored.myCity.isNotBlank()) {
                        refreshWeatherForLocation(restored.myGovernorate, restored.myCity)
                    }
                }
                count
            }
        }
    )

    init {
        p2p.voiceCallEngine.customRingtonePathProvider = { settingsSnapshot.customRingtonePath }
        HolidayCatalog.syncEgyptHolidaysFromGoogleAsync(appContext, appScope)
        appScope.launch(Dispatchers.IO) {
            runCatching {
                com.example.ui.stickers.RomanticStickerCatalog.ensureLoaded(appContext)
            }
        }
        appScope.launch {
            runCatching {
                myPublicKeyBase64.value = crypto.getPublicKeyBase64()
            }
        }
        appScope.launch {
            runCatching {
                prefsStore.settingsFlow.collect { s ->
                    settingsSnapshot = s
                }
            }
        }
        appScope.launch {
            runCatching {
                prefsStore.settingsFlow
                    .map { it.webAccessEnabled && it.onboardingCompleted }
                    .distinctUntilChanged()
                    .collect { shouldRun ->
                        runCatching {
                            if (shouldRun) {
                                webPortal.start()
                            } else {
                                webPortal.stop()
                            }
                        }
                    }
            }
        }
        appScope.launch {
            runCatching {
                combine(
                    prefsStore.settingsFlow
                        .map { it.webAccessEnabled && it.onboardingCompleted }
                        .distinctUntilChanged(),
                    p2p.state.map { it.isScreenSharing }.distinctUntilChanged()
                ) { webRunning, screenSharing ->
                    webRunning || screenSharing
                }.distinctUntilChanged().collect { shouldRunForeground ->
                    runCatching {
                        if (shouldRunForeground) {
                            BaynanaBackgroundService.ensureStarted(appContext)
                        } else {
                            BaynanaBackgroundService.stop(appContext)
                            notificationHelper.cancelBackgroundServiceNotification()
                        }
                    }
                }
            }
        }
        appScope.launch {
            p2p.backgroundAlerts.collect { notif ->
                val cur = settingsSnapshot
                val kindLower = notif.kind.lowercase(Locale.US)
                val allowed = when (kindLower) {
                    "chat", "letter" -> cur.notifyChat
                    "calendar" -> cur.notifyCalendar
                    "home" -> cur.notifyHeartPulse
                    else -> true
                }
                if (allowed) {
                    when (kindLower) {
                        "home" -> playSound(AppSoundEffect.HEART_PULSE)
                        "letter" -> playSound(AppSoundEffect.LOVE_LETTER)
                        "chat" -> playSound(AppSoundEffect.MESSAGE_RECEIVED)
                        else -> playSound(AppSoundEffect.NOTIFICATION)
                    }
                    if (!isAppForeground.value) {
                        notificationHelper.showActivityNotification(notif, isArabicNow())
                    }
                }
            }
        }
        appScope.launch {
            p2p.messageReadEvents.collect {
                playSound(AppSoundEffect.MESSAGE_READ)
            }
        }
        appScope.launch {
            p2p.state
                .map { it.callStatus to it.isVideoCall }
                .distinctUntilChanged()
                .collect { (callStatus, isVideo) ->
                    if (callStatus == VoiceCallStatus.INCOMING_RINGING && settingsSnapshot.notifyCalls) {
                        playSound(AppSoundEffect.CALL_CHIME)
                        val keyguard = appContext.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                        val power = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
                        val deviceLockedOrOff = (keyguard?.isKeyguardLocked == true) || (power?.isInteractive == false)
                        if (deviceLockedOrOff || !isAppForeground.value) {
                            val partnerLabel = settingsSnapshot.partnerCustomNickname
                                .ifBlank { settingsSnapshot.partnerNickname }
                                .ifBlank { settingsSnapshot.partnerName }
                                .ifBlank { if (isArabicNow()) "شريكك" else "Partner" }
                            notificationHelper.showIncomingCallNotification(
                                partnerName = partnerLabel,
                                isVideo = isVideo,
                                isArabic = isArabicNow()
                            )
                            if (deviceLockedOrOff && !com.example.CallActivity.isActivityActive.value) {
                                runCatching {
                                    val intent = Intent(appContext, com.example.CallActivity::class.java).apply {
                                        addFlags(
                                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                                Intent.FLAG_ACTIVITY_CLEAR_TOP
                                        )
                                        putExtra(BaynanaNotificationHelper.EXTRA_INCOMING_CALL, true)
                                    }
                                    appContext.startActivity(intent)
                                }
                            }
                        } else {
                            notificationHelper.cancelIncomingCallNotification()
                        }
                    } else {
                        notificationHelper.cancelIncomingCallNotification()
                    }
                }
        }
        appScope.launch {
            p2p.callEndedEvents.collect {
                notificationHelper.cancelIncomingCallNotification()
                if (!isAppForeground.value && settingsSnapshot.notifyCalls) {
                    notificationHelper.showCallEndedNotice(isArabicNow())
                }
            }
        }
        appScope.launch {
            runCatching {
                prefsStore.ensureDeviceId()
                val s = prefsStore.settingsFlow.first()
                if (!lockCheckedOnce && (s.pinLockEnabled || s.biometricLockEnabled)) {
                    isLocked.value = true
                }
                lockCheckedOnce = true
            }
            var lastWeatherFetchMs = 0L
            var lastWeatherLocKey = ""
            var lastMilestoneDay = Long.MIN_VALUE
            while (isActive) {
                runCatching {
                    val cur = prefsStore.settingsFlow.first()
                    if (cur.onboardingCompleted) {
                        val now = System.currentTimeMillis()
                        val fg = isAppForeground.value
                        val locKey = "${cur.myGovernorate}|${cur.myCity}"
                        val weatherCooldownMs = if (fg) 15 * 60_000L else 45 * 60_000L
                        val shouldFetchWeather = lastWeatherFetchMs == 0L ||
                            locKey != lastWeatherLocKey ||
                            (now - lastWeatherFetchMs) >= weatherCooldownMs
                        if (shouldFetchWeather) {
                            val prevTemp = cur.myWeatherTempC
                            val prevMax = cur.myWeatherMaxC
                            val prevMin = cur.myWeatherMinC
                            val prevCond = cur.myWeatherCondition
                            val prevEmoji = cur.myWeather
                            val snap = EgyptWeatherService.fetchLiveWeather(cur.myGovernorate, cur.myCity)
                            if (snap != null) {
                                lastWeatherFetchMs = now
                                lastWeatherLocKey = locKey
                                val cond = if (isArabicNow()) snap.conditionAr else snap.conditionEn
                                prefsStore.updateLiveWeather(
                                    emoji = snap.emoji,
                                    tempC = snap.tempCelsius,
                                    tempMaxC = snap.tempMaxCelsius,
                                    tempMinC = snap.tempMinCelsius,
                                    condition = cond
                                )
                                val latest = prefsStore.settingsFlow.first()
                                val changed = prevTemp != snap.tempCelsius ||
                                    prevMax != snap.tempMaxCelsius ||
                                    prevMin != snap.tempMinCelsius ||
                                    prevCond != cond ||
                                    prevEmoji != snap.emoji
                                if (changed && (latest.isPaired || p2p.state.value.isVerifiedSession)) {
                                    pushProfilePacket(latest)
                                }
                            }
                        }
                        checkDueRemindersAndScheduledLetters()
                        val todayDay = EpochDayUtils.localTodayEpochDay(nowMillis = now)
                        if (todayDay != lastMilestoneDay) {
                            lastMilestoneDay = todayDay
                            sync100DayMilestones(cur)
                        }
                    }
                }
                delay(if (isAppForeground.value) 60_000L else 120_000L)
            }
        }
        appScope.launch(Dispatchers.IO) {
            prefsStore.settingsFlow
                .map { Triple(it.isPaired, it.lastPairedAt, it.languageMode) }
                .distinctUntilChanged()
                .collect {
                    runCatching {
                        val cur = prefsStore.settingsFlow.first()
                        sync100DayMilestones(cur)
                    }
                }
        }
        p2p.startLocalServices()
    }

    suspend fun sync100DayMilestones(settings: AppSettings) {
        milestoneSyncMutex.withLock {
            val allItems = db.calendarDao().getAllItems()
            val milestoneItems = allItems.filter { it.id.startsWith("milestone_together_") }
            if (!settings.isPaired || settings.lastPairedAt <= 0L) {
                if (milestoneItems.isNotEmpty()) {
                    milestoneItems.forEach { old ->
                        db.calendarDao().deleteById(old.id)
                        p2p.sendEncryptedAction(
                            P2pSessionManager.ACTION_CALENDAR_DELETE,
                            old.id,
                            deletePayloadAdapter.toJson(DeleteSyncPayload(old.id))
                        )
                    }
                }
                return@withLock
            }
            val currentMilestone = EpochDayUtils.computeCurrent100DayMilestone(settings.lastPairedAt)
            if (currentMilestone == null) {
                milestoneItems.forEach { old ->
                    db.calendarDao().deleteById(old.id)
                    p2p.sendEncryptedAction(
                        P2pSessionManager.ACTION_CALENDAR_DELETE,
                        old.id,
                        deletePayloadAdapter.toJson(DeleteSyncPayload(old.id))
                    )
                }
                return@withLock
            }
            val targetId = "milestone_together_$currentMilestone"
            milestoneItems.filter { it.id != targetId }.forEach { old ->
                db.calendarDao().deleteById(old.id)
                p2p.sendEncryptedAction(
                    P2pSessionManager.ACTION_CALENDAR_DELETE,
                    old.id,
                    deletePayloadAdapter.toJson(DeleteSyncPayload(old.id))
                )
            }
            if (allItems.none { it.id == targetId }) {
                val anchorEpoch = EpochDayUtils.millisToLocalEpochDay(settings.lastPairedAt)
                val arabic = isArabicNow()
                val title = if (arabic) {
                    "${EgyptianArabicStrings.togetherForDays} $currentMilestone ${EgyptianArabicStrings.dayLabel}"
                } else {
                    "${EnglishStrings.togetherForDays} $currentMilestone ${EnglishStrings.dayLabel}"
                }
                val notes = if (arabic) {
                    "ذكرى مرور $currentMilestone يوم معاً 💞"
                } else {
                    "Celebrating $currentMilestone days together 💞"
                }
                val now = System.currentTimeMillis()
                db.calendarDao().clearHomePins()
                val entity = CalendarItemEntity(
                    id = targetId,
                    kind = "SPECIAL_DAY",
                    title = title,
                    notes = notes,
                    epochDay = anchorEpoch,
                    timeMinutes = 0,
                    alertMinutes = -1,
                    countFromDayOne = false,
                    repeatAnnually = false,
                    showOnHome = true,
                    colorTag = "rose",
                    createdAt = settings.lastPairedAt,
                    updatedAt = now
                )
                db.calendarDao().upsert(entity)
                val payload = CalendarSyncPayload(
                    id = targetId,
                    kind = "SPECIAL_DAY",
                    title = title,
                    notes = notes,
                    epochDay = anchorEpoch,
                    timeMinutes = 0,
                    alertMinutes = -1,
                    countFromDayOne = false,
                    repeatAnnually = false,
                    showOnHome = true,
                    colorTag = "rose",
                    createdAt = settings.lastPairedAt,
                    updatedAt = now
                )
                p2p.sendEncryptedAction(
                    P2pSessionManager.ACTION_CALENDAR,
                    targetId,
                    calendarPayloadAdapter.toJson(payload)
                )
            }
        }
    }

    fun latestSettingsSnapshot(): AppSettings = settingsSnapshot

    fun isArabicNow(): Boolean {
        return when (settingsSnapshot.languageMode) {
            LanguageMode.AR_EG -> true
            LanguageMode.EN -> false
            LanguageMode.AUTO -> Locale.getDefault().language.equals("ar", ignoreCase = true)
        }
    }

    private suspend fun checkDueRemindersAndScheduledLetters() {
        val now = System.currentTimeMillis()
        val todayEpoch = EpochDayUtils.localTodayEpochDay(nowMillis = now)

        val calItems = db.calendarDao().getAllItems()
        for (item in calItems) {
            if (item.alertMinutes < 0) continue
            val daysUntilTarget = if (item.repeatAnnually) {
                EpochDayUtils.computeDaysUntilAnnual(item.epochDay, todayEpoch)
            } else {
                item.epochDay - todayEpoch
            }
            if (daysUntilTarget !in 0L..1L) continue

            val eventDayEpoch = todayEpoch + daysUntilTarget
            val eventUtcCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
                timeInMillis = EpochDayUtils.epochDayToUtcMillis(eventDayEpoch)
            }
            val eventLocalCal = java.util.Calendar.getInstance().apply {
                clear()
                set(
                    eventUtcCal.get(java.util.Calendar.YEAR),
                    eventUtcCal.get(java.util.Calendar.MONTH),
                    eventUtcCal.get(java.util.Calendar.DAY_OF_MONTH),
                    (item.timeMinutes / 60).coerceIn(0, 23),
                    (item.timeMinutes % 60).coerceIn(0, 59),
                    0
                )
            }
            val triggerMillis = eventLocalCal.timeInMillis - item.alertMinutes * 60_000L
            val alertKey = "cal_${item.id}_${eventDayEpoch}_${item.alertMinutes}"
            if (now in triggerMillis..(triggerMillis + 15 * 60_000L) && firedSessionAlerts.add(alertKey)) {
                val notif = ActivityNotificationEntity(
                    id = UUID.randomUUID().toString(),
                    kind = "calendar",
                    titleAr = "🔔 تذكير: ${item.title}",
                    titleEn = "🔔 Reminder: ${item.title}",
                    bodyAr = "معادكم قرب (${EpochDayUtils.formatTimeMinutes(item.timeMinutes)})",
                    bodyEn = "Upcoming schedule (${EpochDayUtils.formatTimeMinutes(item.timeMinutes)})",
                    createdAt = now
                )
                db.notificationDao().insert(notif)
                if (!isAppForeground.value) {
                    notificationHelper.showActivityNotification(notif, isArabicNow())
                }
            }
        }

        val letters = db.loveLetterDao().getAllLetters()
        for (letter in letters) {
            if (letter.senderId == "PARTNER" && !letter.isOpened &&
                letter.deliverAt > letter.createdAt + 60_000L &&
                letter.deliverAt <= now &&
                now - letter.deliverAt <= 24 * 3_600_000L
            ) {
                val unlockKey = "letter_unlock_${letter.id}"
                if (firedSessionAlerts.add(unlockKey)) {
                    val notif = ActivityNotificationEntity(
                        id = UUID.randomUUID().toString(),
                        kind = "letter",
                        titleAr = "💌 جواب حب اتفتح دلوقتي",
                        titleEn = "💌 Scheduled Love Letter unlocked",
                        bodyAr = letter.title,
                        bodyEn = letter.title,
                        createdAt = now
                    )
                    db.notificationDao().insert(notif)
                    if (!isAppForeground.value) {
                        notificationHelper.showActivityNotification(notif, isArabicNow())
                    }
                }
            }
        }
    }

    suspend fun refreshWeatherForLocation(governorate: String, city: String) {
        val snap = EgyptWeatherService.fetchLiveWeather(governorate, city) ?: return
        prefsStore.updateLiveWeather(
            emoji = snap.emoji,
            tempC = snap.tempCelsius,
            tempMaxC = snap.tempMaxCelsius,
            tempMinC = snap.tempMinCelsius,
            condition = snap.conditionAr
        )
        val latest = prefsStore.settingsFlow.first()
        if (latest.isPaired || p2p.state.value.isVerifiedSession) {
            pushProfilePacket(latest)
        }
    }

    fun setSoundEffectsEnabled(enabled: Boolean) {
        settingsSnapshot = settingsSnapshot.copy(soundEffectsEnabled = enabled)
        appScope.launch(Dispatchers.IO) {
            prefsStore.setSoundEffectsEnabled(enabled)
        }
        if (enabled) {
            soundEffects.play(AppSoundEffect.NOTIFICATION, force = true)
        }
    }

    fun playSound(effect: AppSoundEffect) {
        soundEffects.play(effect, force = false)
    }

    fun playSoundForced(effect: AppSoundEffect) {
        soundEffects.play(effect, force = true)
    }

    fun sendHeartPulse() {
        playSound(AppSoundEffect.HEART_PULSE)
        p2p.sendEncryptedAction(P2pSessionManager.ACTION_HEART_BURST, UUID.randomUUID().toString(), "{}")
    }

    fun sendChatMessage(
        msgType: String,
        text: String = "",
        stickerId: String? = null,
        localFilePath: String? = null,
        mediaName: String? = null,
        replyToId: String? = null
    ) {
        appScope.launch(Dispatchers.IO) {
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
                epochDay = EpochDayUtils.millisToLocalEpochDay(now),
                createdAt = now
            )
            db.chatDao().upsert(entity)
            if (msgType.equals("HEART_BURST", ignoreCase = true)) {
                playSound(AppSoundEffect.HEART_PULSE)
            } else if (!msgType.equals("CALL", ignoreCase = true)) {
                playSound(AppSoundEffect.MESSAGE_SENT)
            }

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

    fun recallMessageForBoth(id: String) {
        appScope.launch(Dispatchers.IO) {
            db.chatDao().markRecalled(id)
            p2p.sendEncryptedAction(P2pSessionManager.ACTION_RECALL, id, "")
        }
    }

    fun editChatMessage(id: String, newText: String) {
        p2p.editChatMessage(id, newText)
    }

    fun deleteMessageLocally(id: String) {
        appScope.launch(Dispatchers.IO) {
            db.chatDao().deleteLocal(id)
        }
    }

    fun toggleMessageFavorite(msg: ChatMessageEntity) {
        appScope.launch(Dispatchers.IO) {
            db.chatDao().setFavorite(msg.id, !msg.isFavorite)
        }
    }

    fun setMessagesFavorite(ids: Collection<String>, favorite: Boolean) {
        val cleanIds = ids.distinct()
        if (cleanIds.isEmpty()) return
        appScope.launch(Dispatchers.IO) {
            db.chatDao().setFavoriteByIds(cleanIds, favorite)
        }
    }

    fun copyMediaDraftSync(uri: Uri, isVideo: Boolean): String? {
        val ext = if (isVideo) "mp4" else "jpg"
        return copyUriToInternalFile(uri, "chat_draft_${UUID.randomUUID()}.$ext")
    }

    fun sendMediaBatchInChat(
        items: List<Pair<String, Boolean>>,
        caption: String,
        replyToId: String? = null
    ) {
        if (items.isEmpty()) return
        appScope.launch(Dispatchers.IO) {
            val cleanCaption = caption.trim()
            val quality = settingsSnapshot.photoUploadQuality
            val attachments = items.mapIndexedNotNull { idx, (rawPath, isVideo) ->
                val file = File(rawPath)
                if (!file.exists() || file.length() <= 0L) return@mapIndexedNotNull null
                val finalPath = if (isVideo) rawPath else applyPhotoUploadQuality(rawPath, quality)
                val finalFile = File(finalPath)
                if (!finalFile.exists() || finalFile.length() <= 0L) return@mapIndexedNotNull null
                ChatMediaAttachment(
                    id = "m_${idx}_${UUID.randomUUID().toString().take(8)}",
                    localPath = finalPath,
                    mediaName = finalFile.name.ifBlank { if (isVideo) "video_$idx.mp4" else "photo_$idx.jpg" },
                    isVideo = isVideo
                )
            }
            if (attachments.isEmpty()) return@launch

            if (attachments.size == 1) {
                val single = attachments.first()
                sendChatMessage(
                    msgType = if (single.isVideo) "VIDEO" else "IMAGE",
                    text = cleanCaption,
                    localFilePath = single.localPath,
                    mediaName = single.mediaName,
                    replyToId = replyToId
                )
                return@launch
            }

            val now = System.currentTimeMillis()
            val msgId = UUID.randomUUID().toString()
            val batchJson = ChatMediaBatchUtils.serializeAttachments(attachments)
            val entity = ChatMessageEntity(
                id = msgId,
                senderId = "ME",
                msgType = "MEDIA_BATCH",
                text = cleanCaption,
                localFilePath = attachments.first().localPath,
                mediaName = attachments.first().mediaName,
                mediaItemsJson = batchJson,
                replyToId = replyToId,
                status = "SENT",
                epochDay = EpochDayUtils.millisToLocalEpochDay(now),
                createdAt = now
            )
            db.chatDao().upsert(entity)
            playSound(AppSoundEffect.MESSAGE_SENT)

            val maxItemBytes = 15L * 1024 * 1024
            var totalSyncBytes = 0L
            val syncItems = attachments.mapNotNull { att ->
                val b64 = if (att.isVideo) {
                    val f = File(att.localPath)
                    if (f.exists() && f.length() in 1L..maxItemBytes && (totalSyncBytes + f.length()) <= 42L * 1024 * 1024) {
                        totalSyncBytes += f.length()
                        Base64.encodeToString(f.readBytes(), Base64.NO_WRAP)
                    } else null
                } else {
                    val maxDim = if (quality.equals("STANDARD", ignoreCase = true)) 1200 else 1600
                    val q = if (quality.equals("STANDARD", ignoreCase = true)) 78 else 85
                    p2p.encodeImageForSync(att.localPath, maxDim = maxDim, quality = q)?.also {
                        totalSyncBytes += (it.length * 3L) / 4L
                    }
                }
                if (b64.isNullOrBlank()) null
                else ChatMediaSyncItem(
                    id = att.id,
                    mediaBase64 = b64,
                    mediaName = att.mediaName,
                    isVideo = att.isVideo
                )
            }

            if (syncItems.isNotEmpty()) {
                val payload = ChatSyncPayload(
                    id = msgId,
                    senderId = "ME",
                    msgType = "MEDIA_BATCH",
                    text = cleanCaption,
                    mediaName = syncItems.first().mediaName,
                    mediaItems = syncItems,
                    replyToId = replyToId,
                    createdAt = now
                )
                p2p.sendEncryptedAction(
                    P2pSessionManager.ACTION_CHAT,
                    msgId,
                    chatPayloadAdapter.toJson(payload)
                )
            }
        }
    }

    fun deleteBatchMediaItems(msgId: String, itemIds: Set<String>) {
        if (itemIds.isEmpty()) return
        appScope.launch(Dispatchers.IO) {
            val existing = db.chatDao().getById(msgId) ?: return@launch
            if (existing.msgType != "MEDIA_BATCH") {
                db.chatDao().deleteLocal(msgId)
                return@launch
            }
            val current = ChatMediaBatchUtils.parseAttachments(existing.mediaItemsJson)
            val remaining = current.filterNot { it.id in itemIds }
            val internalRoot = runCatching { appContext.filesDir.canonicalPath }.getOrNull()
            current.filter { it.id in itemIds }.forEach { removed ->
                runCatching {
                    val f = File(removed.localPath)
                    if (internalRoot != null && f.canonicalPath.startsWith(internalRoot)) {
                        f.delete()
                    }
                }
            }
            when {
                remaining.isEmpty() -> {
                    db.chatDao().deleteLocal(msgId)
                }
                remaining.size == 1 -> {
                    val only = remaining.first()
                    db.chatDao().updateBatchMedia(
                        id = msgId,
                        msgType = if (only.isVideo) "VIDEO" else "IMAGE",
                        localFilePath = only.localPath,
                        mediaName = only.mediaName,
                        mediaItemsJson = null
                    )
                }
                else -> {
                    db.chatDao().updateBatchMedia(
                        id = msgId,
                        msgType = "MEDIA_BATCH",
                        localFilePath = remaining.first().localPath,
                        mediaName = remaining.first().mediaName,
                        mediaItemsJson = ChatMediaBatchUtils.serializeAttachments(remaining)
                    )
                }
            }
        }
    }

    fun sendLoveLetter(
        title: String,
        body: String,
        stationeryId: String,
        musicTrackId: String,
        delayHours: Int
    ) {
        appScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val deliverAt = now + delayHours * 3_600_000L
            val id = UUID.randomUUID().toString()
            val myName = settingsSnapshot.myDisplayName.ifBlank { "Me" }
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
            playSound(AppSoundEffect.LOVE_LETTER)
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
        playSound(AppSoundEffect.LOVE_LETTER)
        appScope.launch(Dispatchers.IO) {
            db.loveLetterDao().markOpened(id)
        }
    }

    fun deleteLoveLetters(ids: Collection<String>) {
        val idList = ids.distinct()
        if (idList.isEmpty()) return
        playSound(AppSoundEffect.TAP)
        appScope.launch(Dispatchers.IO) {
            db.loveLetterDao().deleteByIds(idList)
            idList.forEach { id ->
                p2p.sendEncryptedAction(
                    P2pSessionManager.ACTION_LOVE_LETTER_DELETE,
                    id,
                    deletePayloadAdapter.toJson(DeleteSyncPayload(id))
                )
            }
        }
    }

    fun addMemoryMedia(
        uri: Uri?,
        editedPath: String?,
        isVideo: Boolean,
        albumName: String,
        caption: String,
        storyEpochDay: Long
    ) {
        appScope.launch(Dispatchers.IO) {
            val id = UUID.randomUUID().toString()
            val rawPath = editedPath ?: uri?.let {
                val ext = if (isVideo) "mp4" else "jpg"
                copyUriToInternalFile(it, "memory_${id}.$ext")
            } ?: return@launch
            val path = if (!isVideo && editedPath == null) {
                applyPhotoUploadQuality(rawPath, settingsSnapshot.photoUploadQuality)
            } else {
                rawPath
            }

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
            playSound(AppSoundEffect.PHOTO_SAVED)
            val memFile = File(path)
            if (memFile.exists() && memFile.length() in 1L..(20L * 1024 * 1024)) {
                val bytes = runCatching { memFile.readBytes() }.getOrNull()
                if (bytes != null && bytes.size <= 20 * 1024 * 1024) {
                    val payload = MemorySyncPayload(
                        id = id,
                        storyDateEpochDay = storyEpochDay,
                        albumName = entity.albumName,
                        caption = entity.caption,
                        imageBase64 = Base64.encodeToString(bytes, Base64.NO_WRAP),
                        createdAt = now,
                        updatedAt = now,
                        mediaName = memFile.name
                    )
                    p2p.sendEncryptedAction(
                        P2pSessionManager.ACTION_MEMORY,
                        id,
                        memoryPayloadAdapter.toJson(payload)
                    )
                }
            }
        }
    }

    fun toggleMemoryFavorite(memory: MemoryPhotoEntity) {
        appScope.launch(Dispatchers.IO) {
            val nextFav = !memory.isFavorite
            playSound(if (nextFav) AppSoundEffect.HEART_PULSE else AppSoundEffect.TAP)
            val now = System.currentTimeMillis()
            db.memoryPhotoDao().setFavorite(memory.id, nextFav)
            p2p.sendEncryptedAction(
                P2pSessionManager.ACTION_MEMORY_UPDATE,
                memory.id,
                memoryMetaPayloadAdapter.toJson(
                    MemoryMetaSyncPayload(
                        id = memory.id,
                        caption = memory.caption,
                        albumName = memory.albumName,
                        storyDateEpochDay = memory.storyDateEpochDay,
                        isFavorite = nextFav,
                        updatedAt = now
                    )
                )
            )
        }
    }

    fun updateMemoryMeta(
        id: String,
        caption: String,
        albumName: String,
        epochDay: Long,
        editedImagePath: String? = null
    ) {
        appScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val cleanEdited = editedImagePath?.takeIf { it.isNotBlank() && File(it).exists() }
            if (cleanEdited != null) {
                val finalPath = applyPhotoUploadQuality(cleanEdited, settingsSnapshot.photoUploadQuality)
                val existing = db.memoryPhotoDao().getAllMemories().firstOrNull { it.id == id }
                val effectiveAlbum = albumName.ifBlank { existing?.albumName.orEmpty() }
                db.memoryPhotoDao().updateMetaAndImage(id, caption, effectiveAlbum, epochDay, finalPath, now)
                val memFile = File(finalPath)
                if (memFile.exists() && memFile.length() in 1L..(20L * 1024 * 1024)) {
                    val bytes = runCatching { memFile.readBytes() }.getOrNull()
                    if (bytes != null && bytes.size <= 20 * 1024 * 1024) {
                        p2p.sendEncryptedAction(
                            P2pSessionManager.ACTION_MEMORY,
                            id,
                            memoryPayloadAdapter.toJson(
                                MemorySyncPayload(
                                    id = id,
                                    storyDateEpochDay = epochDay,
                                    albumName = effectiveAlbum,
                                    caption = caption,
                                    imageBase64 = Base64.encodeToString(bytes, Base64.NO_WRAP),
                                    createdAt = existing?.createdAt ?: now,
                                    updatedAt = now,
                                    mediaName = memFile.name
                                )
                            )
                        )
                        return@launch
                    }
                }
            }
            db.memoryPhotoDao().updateMeta(id, caption, albumName, epochDay, now)
            p2p.sendEncryptedAction(
                P2pSessionManager.ACTION_MEMORY_UPDATE,
                id,
                memoryMetaPayloadAdapter.toJson(
                    MemoryMetaSyncPayload(
                        id = id,
                        caption = caption,
                        albumName = albumName,
                        storyDateEpochDay = epochDay,
                        updatedAt = now
                    )
                )
            )
        }
    }

    fun deleteMemory(id: String) {
        deleteMemories(listOf(id))
    }

    fun deleteMemories(ids: Collection<String>) {
        val idList = ids.distinct()
        if (idList.isEmpty()) return
        appScope.launch(Dispatchers.IO) {
            db.memoryPhotoDao().deleteByIds(idList)
            idList.forEach { id ->
                p2p.sendEncryptedAction(
                    P2pSessionManager.ACTION_MEMORY_DELETE,
                    id,
                    deletePayloadAdapter.toJson(DeleteSyncPayload(id))
                )
            }
        }
    }

    fun addMemoriesBatch(
        uris: List<Uri>,
        editedPath: String?,
        albumName: String,
        caption: String,
        storyEpochDay: Long,
        editedPathsByIndex: Map<Int, String> = emptyMap()
    ) {
        appScope.launch(Dispatchers.IO) {
            val cleanCaption = caption.trim()
            if (editedPath != null && uris.size <= 1 && editedPathsByIndex.isEmpty()) {
                val id = UUID.randomUUID().toString()
                val now = System.currentTimeMillis()
                val finalAlbum = albumName.ifBlank { "Photos" }
                val entity = MemoryPhotoEntity(
                    id = id,
                    storyDateEpochDay = storyEpochDay,
                    albumName = finalAlbum,
                    caption = cleanCaption,
                    localImagePath = editedPath,
                    createdAt = now,
                    updatedAt = now
                )
                db.memoryPhotoDao().upsert(entity)
                val memFile = File(editedPath)
                if (memFile.exists() && memFile.length() in 1L..(20L * 1024 * 1024)) {
                    val bytes = runCatching { memFile.readBytes() }.getOrNull()
                    if (bytes != null) {
                        p2p.sendEncryptedAction(
                            P2pSessionManager.ACTION_MEMORY,
                            id,
                            memoryPayloadAdapter.toJson(
                                MemorySyncPayload(
                                    id = id,
                                    storyDateEpochDay = storyEpochDay,
                                    albumName = entity.albumName,
                                    caption = entity.caption,
                                    imageBase64 = Base64.encodeToString(bytes, Base64.NO_WRAP),
                                    createdAt = now,
                                    updatedAt = now,
                                    mediaName = memFile.name
                                )
                            )
                        )
                    }
                }
                return@launch
            }

            uris.forEachIndexed { index, uri ->
                val mime = runCatching { appContext.contentResolver.getType(uri) }.getOrNull().orEmpty()
                val rawStr = uri.toString()
                val isVid = mime.startsWith("video/", ignoreCase = true) ||
                    rawStr.endsWith(".mp4", ignoreCase = true) ||
                    rawStr.endsWith(".mov", ignoreCase = true) ||
                    rawStr.endsWith(".mkv", ignoreCase = true) ||
                    rawStr.endsWith(".webm", ignoreCase = true)
                val id = UUID.randomUUID().toString()
                val ext = if (isVid) "mp4" else "jpg"
                val editedItemPath = editedPathsByIndex[index]?.takeIf { !isVid && File(it).exists() }
                    ?: if (!isVid && uris.size == 1 && editedPath != null && File(editedPath).exists()) editedPath else null
                val rawPath = editedItemPath ?: (copyUriToInternalFile(uri, "memory_${id}.$ext") ?: return@forEachIndexed)
                val path = if (!isVid) {
                    applyPhotoUploadQuality(rawPath, settingsSnapshot.photoUploadQuality)
                } else {
                    rawPath
                }
                val finalAlbum = when {
                    albumName.isNotBlank() -> albumName
                    isVid -> "Videos"
                    else -> "Photos"
                }
                val now = System.currentTimeMillis()
                val entity = MemoryPhotoEntity(
                    id = id,
                    storyDateEpochDay = storyEpochDay,
                    albumName = finalAlbum,
                    caption = cleanCaption,
                    localImagePath = path,
                    createdAt = now,
                    updatedAt = now
                )
                db.memoryPhotoDao().upsert(entity)
                val memFile = File(path)
                if (memFile.exists() && memFile.length() in 1L..(20L * 1024 * 1024)) {
                    val bytes = runCatching { memFile.readBytes() }.getOrNull()
                    if (bytes != null && bytes.size <= 20 * 1024 * 1024) {
                        p2p.sendEncryptedAction(
                            P2pSessionManager.ACTION_MEMORY,
                            id,
                            memoryPayloadAdapter.toJson(
                                MemorySyncPayload(
                                    id = id,
                                    storyDateEpochDay = storyEpochDay,
                                    albumName = entity.albumName,
                                    caption = entity.caption,
                                    imageBase64 = Base64.encodeToString(bytes, Base64.NO_WRAP),
                                    createdAt = now,
                                    updatedAt = now,
                                    mediaName = memFile.name
                                )
                            )
                        )
                    }
                }
            }
        }
    }

    fun assignMemoriesToAlbum(ids: Collection<String>, albumName: String) {
        val idList = ids.distinct()
        val cleanAlbum = albumName.trim()
        if (idList.isEmpty() || cleanAlbum.isBlank()) return
        appScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            db.memoryPhotoDao().assignMemoriesToAlbum(idList, cleanAlbum, now)
            val all = db.memoryPhotoDao().getAllMemories().associateBy { it.id }
            idList.forEach { id ->
                val mem = all[id] ?: return@forEach
                p2p.sendEncryptedAction(
                    P2pSessionManager.ACTION_MEMORY_UPDATE,
                    id,
                    memoryMetaPayloadAdapter.toJson(
                        MemoryMetaSyncPayload(
                            id = id,
                            caption = mem.caption,
                            albumName = cleanAlbum,
                            storyDateEpochDay = mem.storyDateEpochDay,
                            isFavorite = mem.isFavorite,
                            updatedAt = now
                        )
                    )
                )
            }
        }
    }

    fun removeMemoriesFromAlbum(ids: Collection<String>) {
        val idList = ids.distinct()
        if (idList.isEmpty()) return
        appScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val all = db.memoryPhotoDao().getAllMemories().associateBy { it.id }
            idList.forEach { id ->
                val mem = all[id] ?: return@forEach
                val fallback = if (mem.localImagePath.endsWith(".mp4", ignoreCase = true)) "Videos" else "Photos"
                db.memoryPhotoDao().updateMeta(id, mem.caption, fallback, mem.storyDateEpochDay, now)
                p2p.sendEncryptedAction(
                    P2pSessionManager.ACTION_MEMORY_UPDATE,
                    id,
                    memoryMetaPayloadAdapter.toJson(
                        MemoryMetaSyncPayload(
                            id = id,
                            caption = mem.caption,
                            albumName = fallback,
                            storyDateEpochDay = mem.storyDateEpochDay,
                            isFavorite = mem.isFavorite,
                            updatedAt = now
                        )
                    )
                )
            }
        }
    }

    fun setMemoriesFavorite(ids: Collection<String>, favorite: Boolean) {
        val idList = ids.distinct()
        if (idList.isEmpty()) return
        appScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val all = db.memoryPhotoDao().getAllMemories().associateBy { it.id }
            idList.forEach { id ->
                val mem = all[id] ?: return@forEach
                db.memoryPhotoDao().setFavorite(id, favorite)
                p2p.sendEncryptedAction(
                    P2pSessionManager.ACTION_MEMORY_UPDATE,
                    id,
                    memoryMetaPayloadAdapter.toJson(
                        MemoryMetaSyncPayload(
                            id = id,
                            caption = mem.caption,
                            albumName = mem.albumName,
                            storyDateEpochDay = mem.storyDateEpochDay,
                            isFavorite = favorite,
                            updatedAt = now
                        )
                    )
                )
            }
        }
    }

    fun updateMemoriesCaption(ids: Collection<String>, caption: String) {
        val idList = ids.distinct()
        if (idList.isEmpty()) return
        val cleanCaption = caption.trim()
        appScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val all = db.memoryPhotoDao().getAllMemories().associateBy { it.id }
            idList.forEach { id ->
                val mem = all[id] ?: return@forEach
                db.memoryPhotoDao().updateMeta(id, cleanCaption, mem.albumName, mem.storyDateEpochDay, now)
                p2p.sendEncryptedAction(
                    P2pSessionManager.ACTION_MEMORY_UPDATE,
                    id,
                    memoryMetaPayloadAdapter.toJson(
                        MemoryMetaSyncPayload(
                            id = id,
                            caption = cleanCaption,
                            albumName = mem.albumName,
                            storyDateEpochDay = mem.storyDateEpochDay,
                            isFavorite = mem.isFavorite,
                            updatedAt = now
                        )
                    )
                )
            }
        }
    }

    fun createCustomAlbum(name: String, coverUri: Uri?, selectedMemoryIds: List<String>) {
        appScope.launch(Dispatchers.IO) {
            val cleanName = name.trim()
            if (cleanName.isBlank()) return@launch
            val id = UUID.randomUUID().toString()
            val coverPath = coverUri?.let {
                copyUriToInternalFile(it, "album_cover_${id}.jpg")
            } ?: selectedMemoryIds.firstOrNull()?.let { memId ->
                db.memoryPhotoDao().getAllMemories().firstOrNull { it.id == memId }?.localImagePath
            }
            val now = System.currentTimeMillis()
            db.albumDao().upsert(
                AlbumEntity(
                    id = id,
                    name = cleanName,
                    coverPath = coverPath,
                    updatedAt = now
                )
            )
            if (selectedMemoryIds.isNotEmpty()) {
                db.memoryPhotoDao().assignMemoriesToAlbum(selectedMemoryIds, cleanName, now)
                selectedMemoryIds.forEach { memId ->
                    val mem = db.memoryPhotoDao().getAllMemories().firstOrNull { it.id == memId } ?: return@forEach
                    p2p.sendEncryptedAction(
                        P2pSessionManager.ACTION_MEMORY_UPDATE,
                        mem.id,
                        memoryMetaPayloadAdapter.toJson(
                            MemoryMetaSyncPayload(
                                id = mem.id,
                                caption = mem.caption,
                                albumName = cleanName,
                                storyDateEpochDay = mem.storyDateEpochDay,
                                isFavorite = mem.isFavorite,
                                updatedAt = now
                            )
                        )
                    )
                }
            }
            p2p.sendEncryptedAction(
                P2pSessionManager.ACTION_ALBUM,
                id,
                albumPayloadAdapter.toJson(
                    AlbumSyncPayload(
                        id = id,
                        name = cleanName,
                        coverBase64 = p2p.encodeImageForSync(coverPath, maxDim = 720, quality = 78),
                        assignedMemoryIds = selectedMemoryIds,
                        updatedAt = now
                    )
                )
            )
        }
    }

    fun updateCustomAlbum(
        album: AlbumEntity,
        newName: String,
        newCoverUri: Uri?,
        addMemoryIds: List<String>,
        addNewPhotoUris: List<Uri>,
        removeMemoryIds: List<String>
    ) {
        appScope.launch(Dispatchers.IO) {
            val cleanName = newName.trim().ifBlank { album.name }
            val now = System.currentTimeMillis()
            val newCoverPath = newCoverUri?.let {
                copyUriToInternalFile(it, "album_cover_${album.id}_${now}.jpg")
            } ?: album.coverPath

            if (cleanName != album.name) {
                db.memoryPhotoDao().updateAlbumNameForMemories(album.name, cleanName, now)
                val moved = db.memoryPhotoDao().getAllMemories().filter { it.albumName == cleanName }
                moved.forEach { mem ->
                    p2p.sendEncryptedAction(
                        P2pSessionManager.ACTION_MEMORY_UPDATE,
                        mem.id,
                        memoryMetaPayloadAdapter.toJson(
                            MemoryMetaSyncPayload(
                                id = mem.id,
                                caption = mem.caption,
                                albumName = cleanName,
                                storyDateEpochDay = mem.storyDateEpochDay,
                                isFavorite = mem.isFavorite,
                                updatedAt = now
                            )
                        )
                    )
                }
            }
            if (addMemoryIds.isNotEmpty()) {
                db.memoryPhotoDao().assignMemoriesToAlbum(addMemoryIds, cleanName, now)
                addMemoryIds.forEach { memId ->
                    val mem = db.memoryPhotoDao().getAllMemories().firstOrNull { it.id == memId } ?: return@forEach
                    p2p.sendEncryptedAction(
                        P2pSessionManager.ACTION_MEMORY_UPDATE,
                        mem.id,
                        memoryMetaPayloadAdapter.toJson(
                            MemoryMetaSyncPayload(
                                id = mem.id,
                                caption = mem.caption,
                                albumName = cleanName,
                                storyDateEpochDay = mem.storyDateEpochDay,
                                isFavorite = mem.isFavorite,
                                updatedAt = now
                            )
                        )
                    )
                }
            }
            if (removeMemoryIds.isNotEmpty()) {
                db.memoryPhotoDao().assignMemoriesToAlbum(removeMemoryIds, "Photos", now)
                removeMemoryIds.forEach { memId ->
                    val mem = db.memoryPhotoDao().getAllMemories().firstOrNull { it.id == memId } ?: return@forEach
                    p2p.sendEncryptedAction(
                        P2pSessionManager.ACTION_MEMORY_UPDATE,
                        mem.id,
                        memoryMetaPayloadAdapter.toJson(
                            MemoryMetaSyncPayload(
                                id = mem.id,
                                caption = mem.caption,
                                albumName = "Photos",
                                storyDateEpochDay = mem.storyDateEpochDay,
                                isFavorite = mem.isFavorite,
                                updatedAt = now
                            )
                        )
                    )
                }
            }
            val todayEpoch = EpochDayUtils.localTodayEpochDay()
            addNewPhotoUris.forEach { uri ->
                val memId = UUID.randomUUID().toString()
                val mime = runCatching { appContext.contentResolver.getType(uri) }.getOrNull().orEmpty()
                val isVid = mime.startsWith("video/", ignoreCase = true) ||
                    uri.toString().endsWith(".mp4", ignoreCase = true) ||
                    uri.toString().endsWith(".mov", ignoreCase = true) ||
                    uri.toString().endsWith(".mkv", ignoreCase = true) ||
                    uri.toString().endsWith(".webm", ignoreCase = true)
                val ext = if (isVid) "mp4" else "jpg"
                val rawSaved = copyUriToInternalFile(uri, "memory_${memId}.$ext") ?: return@forEach
                val savedPath = if (isVid) rawSaved else applyPhotoUploadQuality(rawSaved, settingsSnapshot.photoUploadQuality)
                val entity = MemoryPhotoEntity(
                    id = memId,
                    storyDateEpochDay = todayEpoch,
                    albumName = cleanName,
                    caption = "",
                    localImagePath = savedPath,
                    createdAt = now,
                    updatedAt = now
                )
                db.memoryPhotoDao().upsert(entity)
                val memFile = File(savedPath)
                if (memFile.exists() && memFile.length() in 1L..(20L * 1024 * 1024)) {
                    val bytes = runCatching { memFile.readBytes() }.getOrNull()
                    if (bytes != null && bytes.size <= 20 * 1024 * 1024) {
                        p2p.sendEncryptedAction(
                            P2pSessionManager.ACTION_MEMORY,
                            memId,
                            memoryPayloadAdapter.toJson(
                                MemorySyncPayload(
                                    id = memId,
                                    storyDateEpochDay = todayEpoch,
                                    albumName = cleanName,
                                    caption = "",
                                    imageBase64 = Base64.encodeToString(bytes, Base64.NO_WRAP),
                                    createdAt = now,
                                    updatedAt = now,
                                    mediaName = memFile.name
                                )
                            )
                        )
                    }
                }
            }

            db.albumDao().upsert(
                album.copy(
                    name = cleanName,
                    coverPath = newCoverPath,
                    updatedAt = now
                )
            )
            p2p.sendEncryptedAction(
                P2pSessionManager.ACTION_ALBUM,
                album.id,
                albumPayloadAdapter.toJson(
                    AlbumSyncPayload(
                        id = album.id,
                        name = cleanName,
                        oldName = album.name.takeIf { it != cleanName },
                        coverBase64 = p2p.encodeImageForSync(newCoverPath, maxDim = 720, quality = 78),
                        assignedMemoryIds = addMemoryIds,
                        removedMemoryIds = removeMemoryIds,
                        updatedAt = now
                    )
                )
            )
        }
    }

    fun deleteCustomAlbum(album: AlbumEntity) {
        deleteCustomAlbums(listOf(album))
    }

    fun deleteCustomAlbums(albums: List<AlbumEntity>) {
        if (albums.isEmpty()) return
        appScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            albums.forEach { album ->
                db.memoryPhotoDao().moveAlbumMemoriesToFallback(album.name, "Photos", now)
            }
            db.albumDao().deleteByIds(albums.map { it.id })
            albums.forEach { album ->
                p2p.sendEncryptedAction(
                    P2pSessionManager.ACTION_ALBUM_DELETE,
                    album.id,
                    deletePayloadAdapter.toJson(DeleteSyncPayload(album.id))
                )
            }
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
        appScope.launch(Dispatchers.IO) {
            val noteId = id ?: UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val existingFav = id?.let { db.sharedNoteDao().getAllNotes().firstOrNull { n -> n.id == it }?.isFavorite } ?: false
            val entity = SharedNoteEntity(
                id = noteId,
                title = title.trim(),
                content = content.trim(),
                mode = mode,
                authorId = "ME",
                displayEpochDay = displayEpochDay,
                isDraft = isDraft,
                isFavorite = existingFav,
                updatedAt = now
            )
            db.sharedNoteDao().upsert(entity)
            playSound(if (isDraft) AppSoundEffect.TAP else AppSoundEffect.NOTIFICATION)
            if (!isDraft) {
                val payload = NoteSyncPayload(
                    id = noteId,
                    title = entity.title,
                    content = entity.content,
                    mode = mode,
                    authorId = "ME",
                    displayEpochDay = displayEpochDay,
                    isFavorite = existingFav,
                    updatedAt = now
                )
                p2p.sendEncryptedAction(P2pSessionManager.ACTION_NOTE, noteId, notePayloadAdapter.toJson(payload))
            }
        }
    }

    fun toggleNoteFavorite(note: SharedNoteEntity) {
        appScope.launch(Dispatchers.IO) {
            val nextFav = !note.isFavorite
            playSound(if (nextFav) AppSoundEffect.HEART_PULSE else AppSoundEffect.TAP)
            val now = System.currentTimeMillis()
            db.sharedNoteDao().setFavorite(note.id, nextFav)
            if (!note.isDraft) {
                val payload = NoteSyncPayload(
                    id = note.id,
                    title = note.title,
                    content = note.content,
                    mode = note.mode,
                    authorId = note.authorId,
                    displayEpochDay = note.displayEpochDay,
                    isFavorite = nextFav,
                    updatedAt = now
                )
                p2p.sendEncryptedAction(P2pSessionManager.ACTION_NOTE, note.id, notePayloadAdapter.toJson(payload))
            }
        }
    }

    fun deleteNote(id: String) {
        deleteNotes(listOf(id))
    }

    fun deleteNotes(ids: Collection<String>) {
        val idList = ids.distinct()
        if (idList.isEmpty()) return
        playSound(AppSoundEffect.TAP)
        appScope.launch(Dispatchers.IO) {
            db.sharedNoteDao().deleteByIds(idList)
            idList.forEach { id ->
                p2p.sendEncryptedAction(
                    P2pSessionManager.ACTION_NOTE_DELETE,
                    id,
                    deletePayloadAdapter.toJson(DeleteSyncPayload(id))
                )
            }
        }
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
        appScope.launch(Dispatchers.IO) {
            val itemId = id ?: UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            if (showOnHome && kind == "SPECIAL_DAY") {
                db.calendarDao().clearHomePins()
            }
            val existingCreatedAt = id?.let { targetId ->
                db.calendarDao().getAllItems().firstOrNull { it.id == targetId }?.createdAt?.takeIf { it > 0L }
            } ?: now
            val entity = CalendarItemEntity(
                id = itemId,
                kind = kind,
                title = title.trim(),
                notes = notes.trim(),
                epochDay = epochDay,
                timeMinutes = timeMinutes,
                alertMinutes = alertMinutes,
                countFromDayOne = countFromDayOne,
                repeatAnnually = repeatAnnually,
                showOnHome = showOnHome,
                colorTag = colorTag,
                createdAt = existingCreatedAt,
                updatedAt = now
            )
            db.calendarDao().upsert(entity)
            playSound(AppSoundEffect.NOTIFICATION)
            val payload = CalendarSyncPayload(
                id = itemId,
                kind = kind,
                title = entity.title,
                notes = entity.notes,
                epochDay = epochDay,
                timeMinutes = timeMinutes,
                alertMinutes = alertMinutes,
                countFromDayOne = countFromDayOne,
                repeatAnnually = repeatAnnually,
                showOnHome = showOnHome,
                colorTag = colorTag,
                createdAt = existingCreatedAt,
                updatedAt = now
            )
            p2p.sendEncryptedAction(
                P2pSessionManager.ACTION_CALENDAR,
                itemId,
                calendarPayloadAdapter.toJson(payload)
            )
        }
    }

    fun deleteCalendarItem(id: String) {
        playSound(AppSoundEffect.TAP)
        appScope.launch(Dispatchers.IO) {
            db.calendarDao().deleteById(id)
            p2p.sendEncryptedAction(
                P2pSessionManager.ACTION_CALENDAR_DELETE,
                id,
                deletePayloadAdapter.toJson(DeleteSyncPayload(id))
            )
        }
    }

    fun pinSpecialDayToHome(itemId: String) {
        appScope.launch(Dispatchers.IO) {
            val all = db.calendarDao().getAllItems()
            val target = all.firstOrNull { it.id == itemId && it.kind == "SPECIAL_DAY" } ?: return@launch
            db.calendarDao().clearHomePins()
            val now = System.currentTimeMillis()
            val updated = target.copy(showOnHome = true, updatedAt = now)
            db.calendarDao().upsert(updated)
            p2p.sendEncryptedAction(
                P2pSessionManager.ACTION_CALENDAR,
                updated.id,
                calendarPayloadAdapter.toJson(
                    CalendarSyncPayload(
                        id = updated.id,
                        kind = updated.kind,
                        title = updated.title,
                        notes = updated.notes,
                        epochDay = updated.epochDay,
                        timeMinutes = updated.timeMinutes,
                        alertMinutes = updated.alertMinutes,
                        countFromDayOne = updated.countFromDayOne,
                        repeatAnnually = updated.repeatAnnually,
                        showOnHome = true,
                        colorTag = updated.colorTag,
                        createdAt = updated.createdAt,
                        updatedAt = now
                    )
                )
            )
        }
    }

    fun updateProfileAndSync(
        displayName: String,
        myNickname: String,
        age: Int? = settingsSnapshot.myAge,
        governorate: String? = settingsSnapshot.myGovernorate,
        city: String? = settingsSnapshot.myCity,
        mood: String,
        weather: String,
        locationLabel: String,
        statusMessage: String = settingsSnapshot.myStatusMessage,
        statusEmoji: String? = null,
        gender: String = settingsSnapshot.myGender,
        partnerCustomNickname: String? = null,
        birthdayEpochDay: Long?,
        socialLinks: List<SocialLinkItem>,
        avatarUri: Uri? = null
    ) {
        appScope.launch(Dispatchers.IO) {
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
                statusMessage = statusMessage,
                statusEmoji = statusEmoji,
                gender = gender,
                partnerCustomNickname = partnerCustomNickname,
                birthdayEpochDay = birthdayEpochDay,
                socialLinks = socialLinks,
                avatarPath = savedAvatar
            )
            if (!governorate.isNullOrBlank() && !city.isNullOrBlank()) {
                val snap = EgyptWeatherService.fetchLiveWeather(governorate, city)
                if (snap != null) {
                    prefsStore.updateLiveWeather(
                        emoji = snap.emoji,
                        tempC = snap.tempCelsius,
                        tempMaxC = snap.tempMaxCelsius,
                        tempMinC = snap.tempMinCelsius,
                        condition = snap.conditionAr
                    )
                }
            }
            val latest = prefsStore.settingsFlow.first()
            p2p.updateAdvertisedDeviceName(latest.myDisplayName)
            pushProfilePacket(latest)
        }
    }

    fun pushProfilePacket(s: AppSettings) {
        val socialJson = prefsStore.serializeSocialLinks(s.mySocialLinks)
        val payload = ProfileSyncPayload(
            displayName = s.myDisplayName,
            partnerNickname = s.myNickname,
            myNickname = s.myNickname,
            deviceModel = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}",
            mood = s.myMood,
            weather = s.myWeather,
            locationLabel = s.myLocationLabel,
            birthdayEpochDay = s.myBirthdayEpochDay,
            age = s.myAge,
            socialLinksJson = socialJson,
            weatherTempC = s.myWeatherTempC,
            weatherTempMaxC = s.myWeatherMaxC,
            weatherTempMinC = s.myWeatherMinC,
            weatherCondition = s.myWeatherCondition,
            statusMessage = s.myStatusMessage,
            statusEmoji = s.myStatusEmoji,
            gender = s.myGender,
            avatarBase64 = p2p.encodeImageForSync(s.myAvatarPath, maxDim = 900, quality = 80)
        )
        p2p.sendEncryptedAction(
            P2pSessionManager.ACTION_PROFILE,
            "profile",
            profilePayloadAdapter.toJson(payload)
        )
    }

    fun markNotificationsRead() {
        appScope.launch(Dispatchers.IO) { db.notificationDao().markAllRead() }
    }

    fun clearNotifications() {
        appScope.launch(Dispatchers.IO) { db.notificationDao().clearAll() }
    }

    fun deleteNotificationsByIds(ids: Collection<String>) {
        val idList = ids.distinct()
        if (idList.isEmpty()) return
        appScope.launch(Dispatchers.IO) { db.notificationDao().deleteByIds(idList) }
    }

    fun copyUriToInternalFile(uri: Uri, targetName: String): String? {
        return runCatching {
            val baseDir = File(appContext.filesDir, "media").apply { mkdirs() }
            val safeName = targetName.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(80)
            val outFile = File(baseDir, safeName)
            if (!outFile.canonicalPath.startsWith(baseDir.canonicalPath + File.separator)) return null
            val ok = appContext.contentResolver.openInputStream(uri)?.use { input ->
                outFile.outputStream().use { output ->
                    val buf = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        total += read
                        if (total > MAX_INTERNAL_COPY_BYTES) {
                            error("Selected file exceeds 64MB limit")
                        }
                        output.write(buf, 0, read)
                    }
                    total > 0L
                }
            } ?: false
            if (!ok) {
                runCatching { outFile.delete() }
                return null
            }
            outFile.absolutePath
        }.getOrNull()
    }

    fun applyPhotoUploadQuality(path: String, qualitySetting: String): String {
        if (!qualitySetting.equals("STANDARD", ignoreCase = true)) return path
        return runCatching {
            val file = File(path)
            if (!file.exists()) return path
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val maxDim = 1440
            var sample = 1
            while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
                sample *= 2
            }
            val bmp = BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply { inSampleSize = sample }
            ) ?: return path
            val longest = maxOf(bmp.width, bmp.height).coerceAtLeast(1)
            val scaled = if (longest > maxDim) {
                val scale = maxDim.toFloat() / longest.toFloat()
                bmp.scale(
                    (bmp.width * scale).toInt().coerceAtLeast(1),
                    (bmp.height * scale).toInt().coerceAtLeast(1)
                )
            } else bmp
            file.outputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
            }
            if (scaled !== bmp) bmp.recycle()
            scaled.recycle()
            path
        }.getOrDefault(path)
    }

    fun disconnectAndWipeAllData(onComplete: () -> Unit = {}) {
        appScope.launch(Dispatchers.IO) {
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
                java.io.File(appContext.filesDir, dirName).deleteRecursively()
            }
            prefsStore.resetSettingsOnDisconnect(wipeAllData = true)
            prefsStore.ensureDeviceId()
            isLocked.value = false
            p2p.startLocalServices()
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                onComplete()
            }
        }
    }

    companion object {
        private const val MAX_INTERNAL_COPY_BYTES = 64L * 1024 * 1024
    }
}
