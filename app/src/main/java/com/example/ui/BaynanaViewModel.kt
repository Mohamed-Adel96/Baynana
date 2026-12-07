package com.example.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.audio.AmbientMusicPlayer
import com.example.core.audio.VoiceNoteRecorder
import com.example.core.crypto.CryptoManager
import com.example.core.p2p.AlbumSyncPayload
import com.example.core.p2p.CalendarSyncPayload
import com.example.core.p2p.ChatSyncPayload
import com.example.core.p2p.DeleteSyncPayload
import com.example.core.p2p.DiscoveredWifiPeer
import com.example.core.p2p.HomeCoverSyncPayload
import com.example.core.p2p.LoveLetterSyncPayload
import com.example.core.p2p.MemoryMetaSyncPayload
import com.example.core.p2p.MemorySyncPayload
import com.example.core.p2p.NoteSyncPayload
import com.example.core.p2p.P2pSessionManager
import com.example.core.p2p.P2pUiState
import com.example.core.p2p.ProfileSyncPayload
import com.example.core.time.EpochDayUtils
import com.example.core.weather.EgyptWeatherService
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
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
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
    private val albumPayloadAdapter = moshi.adapter(AlbumSyncPayload::class.java)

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

    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _isRecordingAudio = MutableStateFlow(false)
    val isRecordingAudio: StateFlow<Boolean> = _isRecordingAudio.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _myPublicKeyBase64 = MutableStateFlow("")
    val myPublicKeyBase64: StateFlow<String> = _myPublicKeyBase64.asStateFlow()

    private val recordingLock = Any()
    private val firedSessionAlerts = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private var lockCheckedOnce = false

    val webPortal = LocalWebPortalServer(
        context = appContext,
        scope = viewModelScope,
        db = db,
        prefs = prefsStore,
        isAppLockedProvider = { _isLocked.value },
        isPartnerOnlineProvider = { p2pState.value.isConnected },
        isArabicProvider = {
            when (settings.value.languageMode) {
                LanguageMode.AR_EG -> true
                LanguageMode.EN -> false
                LanguageMode.AUTO -> Locale.getDefault().language.equals("ar", ignoreCase = true)
            }
        },
        onSendChatText = { text ->
            sendChatMessage(msgType = "TEXT", text = text)
        },
        onSendHeartPulse = {
            sendHeartPulse()
        },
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
                applyPhotoUploadQuality(filePath, settings.value.photoUploadQuality)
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
            viewModelScope.launch(Dispatchers.IO) {
                val msg = db.chatDao().getAllMessages().firstOrNull { it.id == id } ?: return@launch
                toggleMessageFavorite(msg)
            }
        },
        onDeleteChatLocal = { id -> deleteMessageLocally(id) },
        onAddMemoryFromFile = { filePath, isVideo, albumName, caption ->
            val finalPath = if (!isVideo) {
                applyPhotoUploadQuality(filePath, settings.value.photoUploadQuality)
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
            viewModelScope.launch(Dispatchers.IO) {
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
            viewModelScope.launch(Dispatchers.IO) {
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
            viewModelScope.launch(Dispatchers.IO) {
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
                musicTrackId = "none",
                delayHours = delayHours
            )
        },
        onMarkLetterOpened = { id -> markLetterOpened(id) },
        onUpdateQuickProfile = { displayName, nickname, mood, statusMessage, weather, governorate, city, themeMode, languageMode ->
            viewModelScope.launch(Dispatchers.IO) {
                themeMode?.let { raw ->
                    runCatching { ThemeMode.valueOf(raw) }.getOrNull()?.let { prefsStore.setThemeMode(it) }
                }
                languageMode?.let { raw ->
                    runCatching { LanguageMode.valueOf(raw) }.getOrNull()?.let { prefsStore.setLanguageMode(it) }
                }
                val cur = prefsStore.settingsFlow.first()
                val nextGov = governorate?.takeIf { it.isNotBlank() } ?: cur.myGovernorate
                val nextCity = city?.takeIf { it.isNotBlank() } ?: cur.myCity
                val nextLocLabel = listOf(nextCity, nextGov).filter { it.isNotBlank() }.joinToString("، ")
                    .ifBlank { cur.myLocationLabel }
                val profileChanged = displayName != null || nickname != null || mood != null ||
                    statusMessage != null || weather != null || governorate != null || city != null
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
                        gender = cur.myGender,
                        birthdayEpochDay = cur.myBirthdayEpochDay,
                        socialLinks = cur.mySocialLinks,
                        avatarPath = null
                    )
                    if (governorate != null || city != null) {
                        val snap = EgyptWeatherService.fetchLiveWeather(nextGov, nextCity)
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
                    if (latest.isPaired || p2pState.value.isVerifiedSession) {
                        pushProfilePacket(latest)
                    }
                }
            }
        },
        onClearNotifications = { clearNotifications() },
        onMarkNotificationsRead = { markNotificationsRead() }
    )

    val webServerRunning: StateFlow<Boolean> = webPortal.isRunning
    val webServerPort: StateFlow<Int> = webPortal.serverPort
    val pendingWebApproval: StateFlow<WebApprovalRequest?> = webPortal.pendingApproval
    val activeWebChallenge: StateFlow<WebPinChallenge?> = webPortal.activeChallenge
    val webSessionCount: StateFlow<Int> = webPortal.activeSessionCount

    init {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                _myPublicKeyBase64.value = crypto.getPublicKeyBase64()
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                combine(
                    prefsStore.settingsFlow.map { it.webAccessEnabled && it.onboardingCompleted }.distinctUntilChanged(),
                    _isLocked
                ) { enabled, locked -> enabled && !locked }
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
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                prefsStore.ensureDeviceId()
                seedInitialSpecialDayIfEmpty()
                val s = prefsStore.settingsFlow.first()
                if (!lockCheckedOnce && (s.pinLockEnabled || s.biometricLockEnabled)) {
                    _isLocked.value = true
                }
                lockCheckedOnce = true
            }
            while (isActive) {
                runCatching {
                    val cur = prefsStore.settingsFlow.first()
                    if (cur.onboardingCompleted) {
                        val prevTemp = cur.myWeatherTempC
                        val prevMax = cur.myWeatherMaxC
                        val prevMin = cur.myWeatherMinC
                        val prevCond = cur.myWeatherCondition
                        val prevEmoji = cur.myWeather
                        val snap = EgyptWeatherService.fetchLiveWeather(cur.myGovernorate, cur.myCity)
                        if (snap != null) {
                            prefsStore.updateLiveWeather(
                                emoji = snap.emoji,
                                tempC = snap.tempCelsius,
                                tempMaxC = snap.tempMaxCelsius,
                                tempMinC = snap.tempMinCelsius,
                                condition = snap.conditionAr
                            )
                            val latest = prefsStore.settingsFlow.first()
                            val changed = prevTemp != snap.tempCelsius ||
                                prevMax != snap.tempMaxCelsius ||
                                prevMin != snap.tempMinCelsius ||
                                prevCond != snap.conditionAr ||
                                prevEmoji != snap.emoji
                            if (changed && (latest.isPaired || p2pState.value.isVerifiedSession)) {
                                pushProfilePacket(latest)
                            }
                        }
                        checkDueRemindersAndScheduledLetters()
                    }
                }
                delay(60_000L)
            }
        }
        p2p.startLocalServices()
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
                db.notificationDao().insert(
                    ActivityNotificationEntity(
                        id = UUID.randomUUID().toString(),
                        kind = "calendar",
                        titleAr = "🔔 تذكير: ${item.title}",
                        titleEn = "🔔 Reminder: ${item.title}",
                        bodyAr = "معادكم قرب (${EpochDayUtils.formatTimeMinutes(item.timeMinutes)})",
                        bodyEn = "Upcoming schedule (${EpochDayUtils.formatTimeMinutes(item.timeMinutes)})",
                        createdAt = now
                    )
                )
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
                    db.notificationDao().insert(
                        ActivityNotificationEntity(
                            id = UUID.randomUUID().toString(),
                            kind = "letter",
                            titleAr = "💌 جواب حب اتفتح دلوقتي",
                            titleEn = "💌 Scheduled Love Letter unlocked",
                            bodyAr = letter.title,
                            bodyEn = letter.title,
                            createdAt = now
                        )
                    )
                }
            }
        }
    }

    private suspend fun seedInitialSpecialDayIfEmpty() {
        val existing = db.calendarDao().getAllItems()
        if (existing.isEmpty()) {
            val todayEpoch = EpochDayUtils.localTodayEpochDay()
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
        prefsStore.updateLiveWeather(
            emoji = snap.emoji,
            tempC = snap.tempCelsius,
            tempMaxC = snap.tempMaxCelsius,
            tempMinC = snap.tempMinCelsius,
            condition = snap.conditionAr
        )
        val latest = prefsStore.settingsFlow.first()
        if (latest.isPaired || p2pState.value.isVerifiedSession) {
            pushProfilePacket(latest)
        }
    }

    fun unlockAppWithBiometric() {
        crypto.resetPinLockout()
        _isLocked.value = false
    }

    fun getPinLockoutRemainingMs(): Long = crypto.getPinLockoutRemainingMs()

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

    fun setWebAccessEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsStore.setWebAccessEnabled(enabled)
            if (!enabled) webPortal.stop()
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

    fun revokeWebSessions() {
        webPortal.revokeAllSessionsAndPending()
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
                epochDay = EpochDayUtils.millisToLocalEpochDay(now),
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
            val rawPath = copyUriToInternalFile(uri, "chat_img_${System.currentTimeMillis()}.jpg") ?: return@launch
            val finalPath = applyPhotoUploadQuality(rawPath, settings.value.photoUploadQuality)
            sendChatMessage(msgType = "IMAGE", localFilePath = finalPath, mediaName = "photo.jpg")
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
        viewModelScope.launch(Dispatchers.IO) {
            val recordedFile = synchronized(recordingLock) {
                if (_isRecordingAudio.value) {
                    val file = voiceNoteRecorder.stopRecording()
                    _isRecordingAudio.value = false
                    file
                } else {
                    val started = voiceNoteRecorder.startRecording()
                    _isRecordingAudio.value = started != null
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
            val rawPath = editedPath ?: uri?.let {
                val ext = if (isVideo) "mp4" else "jpg"
                copyUriToInternalFile(it, "memory_${id}.$ext")
            } ?: return@launch
            val path = if (!isVideo && editedPath == null) {
                applyPhotoUploadQuality(rawPath, settings.value.photoUploadQuality)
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
        viewModelScope.launch(Dispatchers.IO) {
            val nextFav = !memory.isFavorite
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

    fun updateMemoryMeta(id: String, caption: String, albumName: String, epochDay: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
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

    fun createCustomAlbum(name: String, coverUri: Uri?, selectedMemoryIds: List<String>) {
        viewModelScope.launch(Dispatchers.IO) {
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
        viewModelScope.launch(Dispatchers.IO) {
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
                val savedPath = if (isVid) rawSaved else applyPhotoUploadQuality(rawSaved, settings.value.photoUploadQuality)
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
        viewModelScope.launch(Dispatchers.IO) {
            db.memoryPhotoDao().moveAlbumMemoriesToFallback(album.name, "Photos", System.currentTimeMillis())
            db.albumDao().deleteById(album.id)
            p2p.sendEncryptedAction(
                P2pSessionManager.ACTION_ALBUM_DELETE,
                album.id,
                deletePayloadAdapter.toJson(DeleteSyncPayload(album.id))
            )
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
        viewModelScope.launch(Dispatchers.IO) {
            val nextFav = !note.isFavorite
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
        alertMinutes: Int = -1,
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
                alertMinutes = alertMinutes,
                countFromDayOne = countFromDayOne,
                repeatAnnually = repeatAnnually,
                showOnHome = showOnHome,
                colorTag = colorTag,
                updatedAt = now
            )
            db.calendarDao().upsert(entity)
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
        statusMessage: String = settings.value.myStatusMessage,
        gender: String = settings.value.myGender,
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
                statusMessage = statusMessage,
                gender = gender,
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

    private fun pushProfilePacket(s: AppSettings) {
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
            gender = s.myGender,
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
            webPortal.stop()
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

    private fun applyPhotoUploadQuality(path: String, qualitySetting: String): String {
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
                Bitmap.createScaledBitmap(
                    bmp,
                    (bmp.width * scale).toInt().coerceAtLeast(1),
                    (bmp.height * scale).toInt().coerceAtLeast(1),
                    true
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

    override fun onCleared() {
        super.onCleared()
        webPortal.stop()
        ambientMusicPlayer.stop()
        voiceNoteRecorder.stopPlayback()
        voiceNoteRecorder.stopRecording()
        p2p.voiceCallEngine.stopAudioStream()
        p2p.wifiTransport.stopServerAndAdvertise()
    }

    companion object {
        private const val MAX_INTERNAL_COPY_BYTES = 64L * 1024 * 1024
    }
}
