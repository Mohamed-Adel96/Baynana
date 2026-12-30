package com.example.core.web

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Base64
import com.example.core.audio.AppMusicTrack
import com.example.core.chat.ChatMediaBatchUtils
import com.example.core.crypto.QrCodeUtils
import com.example.core.p2p.WebIncomingMediaSnapshot
import com.example.core.time.EpochDayUtils
import com.example.core.time.HolidayCatalog
import com.example.core.weather.EgyptLocationsCatalog
import com.example.data.db.BaynanaDatabase
import com.example.data.prefs.AppPreferencesStore
import com.example.data.prefs.SocialLinkItem
import com.example.data.prefs.TrustedWebDevice
import com.example.data.prefs.formatNameWithNickname
import com.example.ui.components.SafeEmojiCatalog
import com.example.ui.components.resolveZodiacDrawableRes
import com.example.ui.i18n.EgyptianArabicStrings
import com.example.ui.i18n.EnglishStrings
import com.example.ui.stickers.CustomStickerPackStore
import com.example.ui.stickers.RomanticStickerCatalog
import com.example.ui.theme.AppThemeVariant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.roundToInt

data class WebApprovalRequest(
    val requestId: String,
    val clientIp: String,
    val browserLabel: String,
    val requestedAt: Long,
    val deviceName: String = "Browser",
    // true = QR login: no popup/notification on the phone, the request is completed by scanning the QR.
    val silent: Boolean = false
)

data class WebPinChallenge(
    val requestId: String,
    val code5: String,
    val clientIp: String,
    val browserLabel: String,
    val expiresAt: Long,
    val deviceName: String = "Browser"
)

private data class ApprovedChallengeState(
    val requestId: String,
    val code5: String,
    val clientIp: String,
    val browserLabel: String,
    val deviceName: String,
    val expiresAt: Long,
    var failedAttempts: Int = 0
)

private data class AuthorizedTokenState(
    val rawToken: String,
    val expiresAt: Long
)

private data class WebSessionState(
    val tokenBytes: ByteArray,
    val clientIp: String,
    val browserLabel: String,
    val deviceName: String,
    val createdAt: Long,
    @Volatile var expiresAt: Long
)

data class WebCallSnapshot(
    val status: String = "IDLE",
    val isVideoCall: Boolean = false,
    val isLocalVideoEnabled: Boolean = false,
    val isRemoteVideoEnabled: Boolean = false,
    val isScreenSharing: Boolean = false,
    val isFrontCamera: Boolean = true,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val isRingbackActive: Boolean = false,
    val callStartedAtMs: Long = 0L,
    val lastOfflineAtMs: Long = 0L,
    val lastEndedAtMs: Long = 0L
)

class LocalWebPortalServer(
    private val context: Context,
    private val scope: CoroutineScope,
    private val db: BaynanaDatabase,
    private val prefs: AppPreferencesStore,
    private val isAppLockedProvider: () -> Boolean,
    private val isPartnerOnlineProvider: () -> Boolean,
    private val isArabicProvider: () -> Boolean,
    private val verifyAppPinProvider: (String) -> Boolean = { false },
    private val onSendChatText: (String) -> Unit,
    private val onSendHeartPulse: () -> Unit,
    private val onSaveNote: (title: String, content: String, mode: String) -> Unit,
    private val onSaveCalendarEvent: (title: String, notes: String, epochDay: Long) -> Unit,
    private val onSendChatMessageFull: (msgType: String, text: String, stickerId: String?, replyToId: String?) -> Unit = { _, text, _, _ ->
        onSendChatText(text)
    },
    private val onSendChatMediaFile: (msgType: String, filePath: String, mediaName: String) -> Unit = { _, _, _ -> },
    private val onRecallChatMessage: (id: String) -> Unit = {},
    private val onToggleChatFavorite: (id: String) -> Unit = {},
    private val onDeleteChatLocal: (id: String) -> Unit = {},
    private val onAddMemoryFromFile: (filePath: String, isVideo: Boolean, albumName: String, caption: String) -> Unit = { _, _, _, _ -> },
    private val onToggleMemoryFavorite: (id: String) -> Unit = {},
    private val onDeleteMemory: (id: String) -> Unit = {},
    private val onCreateAlbumSimple: (name: String, coverMemoryId: String?) -> Unit = { _, _ -> },
    private val onDeleteAlbumById: (id: String) -> Unit = {},
    private val onSaveNoteFull: (id: String?, title: String, content: String, mode: String, isDraft: Boolean) -> Unit = { _, title, content, mode, _ ->
        onSaveNote(title, content, mode)
    },
    private val onToggleNoteFavorite: (id: String) -> Unit = {},
    private val onDeleteNote: (id: String) -> Unit = {},
    private val onSaveCalendarItemFull: (
        kind: String,
        title: String,
        notes: String,
        epochDay: Long,
        timeMinutes: Int,
        countFromDayOne: Boolean,
        repeatAnnually: Boolean,
        showOnHome: Boolean
    ) -> Unit = { _, title, notes, epochDay, _, _, _, _ ->
        onSaveCalendarEvent(title, notes, epochDay)
    },
    private val onDeleteCalendarItem: (id: String) -> Unit = {},
    private val onSendLoveLetter: (title: String, body: String, stationeryId: String, delayHours: Int) -> Unit = { _, _, _, _ -> },
    private val onSendLoveLetterWithMusic: ((title: String, body: String, stationeryId: String, musicTrackId: String, delayHours: Int) -> Unit)? = null,
    private val onMarkLetterOpened: (id: String) -> Unit = {},
    private val onUpdateQuickProfile: (
        displayName: String?,
        nickname: String?,
        mood: String?,
        statusMessage: String?,
        statusEmoji: String?,
        weather: String?,
        governorate: String?,
        city: String?,
        themeMode: String?,
        languageMode: String?
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
    private val onClearNotifications: () -> Unit = {},
    private val onMarkNotificationsRead: () -> Unit = {},
    private val onBrowserApprovalRequested: (WebApprovalRequest) -> Unit = {},
    private val onNewBrowserLogin: (TrustedWebDevice) -> Unit = {},
    private val onUpdateExtendedProfile: (gender: String?, partnerCustomNickname: String?) -> Unit = { _, _ -> },
    private val onUpdateFullProfileWeb: (
        displayName: String?,
        nickname: String?,
        statusEmoji: String?,
        statusMessage: String?,
        gender: String?,
        birthdayEpochDay: Long?,
        clearBirthday: Boolean,
        governorate: String?,
        city: String?,
        socialLinks: List<SocialLinkItem>?,
        avatarBase64: String?
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _ -> },
    private val onToggleHolidayCountry: (countryCode: String) -> Unit = {},
    private val onPinSpecialDay: (itemId: String) -> Unit = {},
    private val onUpdateAlertSettings: (
        notifyChat: Boolean,
        notifyCalls: Boolean,
        notifyCalendar: Boolean,
        notifyHeartPulse: Boolean,
        loginAlertEnabled: Boolean,
        previewDayCountInNotif: Boolean,
        tempUnit: String
    ) -> Unit = { _, _, _, _, _, _, _ -> },
    private val onEditChatMessage: (id: String, newText: String) -> Unit = { _, _ -> },
    private val onDeleteCallLogs: (List<String>) -> Unit = {},
    private val isPartnerTypingProvider: () -> Boolean = { false },
    private val onSendTyping: (Boolean) -> Unit = {},
    private val onSetFloatingHearts: (Boolean) -> Unit = {},
    private val onSendMediaBatchWeb: (items: List<Pair<String, Boolean>>, caption: String, replyToId: String?) -> Unit = { _, _, _ -> },
    private val onDeleteBatchMediaItems: (msgId: String, itemIds: Set<String>) -> Unit = { _, _ -> },
    private val onUpdateSoundEffects: (Boolean) -> Unit = {},
    private val onUpdateAppMusic: (enabled: Boolean?, trackId: String?) -> Unit = { _, _ -> },
    private val onDeleteMemories: (List<String>) -> Unit = { ids -> ids.forEach(onDeleteMemory) },
    private val onDeleteAlbumsByIds: (List<String>) -> Unit = { ids -> ids.forEach(onDeleteAlbumById) },
    private val onDeleteNotes: (List<String>) -> Unit = { ids -> ids.forEach(onDeleteNote) },
    private val onDeleteLoveLetters: (List<String>) -> Unit = {},
    private val onDeleteNotifications: (List<String>) -> Unit = {},
    private val onRemoveHomeCover: (String) -> Unit = {},
    private val onUpdateStickerSuggestions: (Boolean) -> Unit = {},
    private val onAddMemoryWithDate: (
        filePath: String,
        isVideo: Boolean,
        albumName: String,
        caption: String,
        storyEpochDay: Long
    ) -> Unit = { filePath, isVideo, albumName, caption, _ ->
        onAddMemoryFromFile(filePath, isVideo, albumName, caption)
    },
    private val onAssignMemoriesToAlbum: (List<String>, String) -> Unit = { _, _ -> },
    private val onRemoveMemoriesFromAlbum: (List<String>) -> Unit = {},
    private val onSetMemoriesFavorite: (List<String>, Boolean) -> Unit = { _, _ -> },
    private val onUpdateMemoriesCaption: (List<String>, String) -> Unit = { _, _ -> },
    private val onSetChatMessagesFavorite: (List<String>, Boolean) -> Unit = { _, _ -> },
    private val onUpdateMemoryMetaWithImage: (
        id: String,
        caption: String,
        albumName: String,
        epochDay: Long,
        editedImagePath: String?
    ) -> Unit = { _, _, _, _, _ -> },
    private val callStateProvider: () -> WebCallSnapshot = { WebCallSnapshot() },
    private val webIncomingMediaProvider: (afterAudioSeq: Long, afterVideoSeq: Long) -> WebIncomingMediaSnapshot = { _, _ ->
        WebIncomingMediaSnapshot(0L, emptyList(), 0L, "")
    },
    private val onStartCallFromWeb: (withVideo: Boolean) -> Unit = {},
    private val onAnswerCallFromWeb: (withVideo: Boolean) -> Unit = {},
    private val onEndOrRejectCallFromWeb: () -> Unit = {},
    private val onToggleCallMuteFromWeb: () -> Unit = {},
    private val onToggleCallSpeakerFromWeb: () -> Unit = {},
    private val onToggleCallVideoFromWeb: () -> Unit = {},
    private val onSwitchCallCameraFromWeb: () -> Unit = {},
    private val onSetCallScreenShareFromWeb: (active: Boolean) -> Unit = {},
    private val onWebOutgoingAudio: (pcmBase64: String, seq: Long) -> Unit = { _, _ -> },
    private val onWebOutgoingVideo: (jpegBytes: ByteArray, seq: Long) -> Unit = { _, _ -> },
    private val isPartnerDisconnectedProvider: () -> Boolean = { false },
    private val onPartnerDisconnectKeepFromWeb: () -> Unit = {},
    private val onPartnerDisconnectWipeFromWeb: () -> Unit = {},
    private val onExportBackupFromWeb: (password: String) -> ByteArray? = { null },
    private val onImportBackupFromWeb: (bytes: ByteArray, password: String) -> Int = { _, _ -> -1 }
) {
    private val random = SecureRandom()
    private val pendingQueue = ConcurrentHashMap<String, WebApprovalRequest>()
    private val rejectedRequests = ConcurrentHashMap<String, Long>()
    private val challenges = ConcurrentHashMap<String, ApprovedChallengeState>()
    private val authorizedTokens = ConcurrentHashMap<String, AuthorizedTokenState>()
    private val sessions = ConcurrentHashMap<String, WebSessionState>()
    private val stateLock = Any()

    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    private var workerPool: ExecutorService? = null

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _serverPort = MutableStateFlow(DEFAULT_WEB_PORT)
    val serverPort: StateFlow<Int> = _serverPort.asStateFlow()

    private val _pendingApproval = MutableStateFlow<WebApprovalRequest?>(null)
    val pendingApproval: StateFlow<WebApprovalRequest?> = _pendingApproval.asStateFlow()

    private val _activeChallenge = MutableStateFlow<WebPinChallenge?>(null)
    val activeChallenge: StateFlow<WebPinChallenge?> = _activeChallenge.asStateFlow()

    private val _activeSessionCount = MutableStateFlow(0)
    val activeSessionCount: StateFlow<Int> = _activeSessionCount.asStateFlow()

    fun start(preferredPort: Int = DEFAULT_WEB_PORT) {
        if (_isRunning.value && serverSocket?.isClosed == false) return
        stopTransientOnly()
        val pool = Executors.newFixedThreadPool(MAX_WORKERS)
        workerPool = pool

        acceptJob = scope.launch(Dispatchers.IO) {
            val boundSocket = runCatching {
                ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(preferredPort))
                }
            }.getOrElse {
                runCatching {
                    ServerSocket().apply {
                        reuseAddress = true
                        bind(InetSocketAddress(0))
                    }
                }.getOrNull()
            } ?: run {
                _isRunning.value = false
                return@launch
            }

            serverSocket = boundSocket
            _serverPort.value = boundSocket.localPort
            _isRunning.value = true

            while (isActive && !boundSocket.isClosed) {
                val client = runCatching { boundSocket.accept() }.getOrNull() ?: break
                runCatching {
                    pool.execute { handleClientSocket(client) }
                }.onFailure {
                    runCatching { client.close() }
                }
            }
            _isRunning.value = false
        }
    }

    fun stop() {
        stopTransientOnly()
    }

    private fun stopTransientOnly() {
        _isRunning.value = false
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        runCatching { workerPool?.shutdownNow() }
        workerPool = null
        synchronized(stateLock) {
            pendingQueue.clear()
            rejectedRequests.clear()
            challenges.clear()
            authorizedTokens.clear()
            _pendingApproval.value = null
            _activeChallenge.value = null
        }
    }

    fun revokeAllSessionsAndPending() {
        synchronized(stateLock) {
            pendingQueue.clear()
            rejectedRequests.clear()
            challenges.clear()
            authorizedTokens.clear()
            sessions.clear()
            _pendingApproval.value = null
            _activeChallenge.value = null
            _activeSessionCount.value = 0
        }
        runCatching {
            runBlocking(Dispatchers.IO) {
                prefs.clearTrustedWebDevices()
            }
        }
    }

    fun revokeTokenHash(tokenHash: String) {
        if (tokenHash.isBlank()) return
        synchronized(stateLock) {
            sessions.remove(tokenHash)
            _activeSessionCount.value = sessions.size
        }
        runCatching {
            runBlocking(Dispatchers.IO) {
                val devices = prefs.settingsFlow.first().trustedWebDevices
                devices.filter { it.tokenHash == tokenHash }.forEach { dev ->
                    prefs.removeTrustedWebDevice(dev.id)
                }
            }
        }
    }

    fun approvePendingRequest(requestId: String): WebPinChallenge? {
        synchronized(stateLock) {
            val req = pendingQueue.remove(requestId) ?: return null
            val code5 = generate5DigitCode()
            val expiresAt = System.currentTimeMillis() + CHALLENGE_TTL_MS
            val state = ApprovedChallengeState(
                requestId = req.requestId,
                code5 = code5,
                clientIp = req.clientIp,
                browserLabel = req.browserLabel,
                deviceName = req.deviceName,
                expiresAt = expiresAt,
                failedAttempts = 0
            )
            challenges[req.requestId] = state
            val uiChallenge = WebPinChallenge(
                requestId = req.requestId,
                code5 = code5,
                clientIp = req.clientIp,
                browserLabel = req.browserLabel,
                expiresAt = expiresAt,
                deviceName = req.deviceName
            )
            _activeChallenge.value = uiChallenge
            refreshNextPendingLocked()
            return uiChallenge
        }
    }

    fun authorizeRequestDirectly(requestId: String): Boolean {
        val cleanId = requestId.trim()
        if (cleanId.isBlank()) return false
        val now = System.currentTimeMillis()
        var registeredDevice: TrustedWebDevice? = null
        synchronized(stateLock) {
            pruneExpiredLocked(now)
            val fromPending = pendingQueue.remove(cleanId)
            val fromChallenge = challenges.remove(cleanId)
            val clientIp = fromPending?.clientIp ?: fromChallenge?.clientIp ?: return false
            val browserLabel = fromPending?.browserLabel ?: fromChallenge?.browserLabel ?: return false
            val deviceName = fromPending?.deviceName ?: fromChallenge?.deviceName ?: return false
            val rawToken = randomHex(32)
            val tokenKey = sha256Hex(rawToken)
            sessions[tokenKey] = WebSessionState(
                tokenBytes = rawToken.toByteArray(Charsets.US_ASCII),
                clientIp = clientIp,
                browserLabel = browserLabel,
                deviceName = deviceName,
                createdAt = now,
                expiresAt = now + SESSION_TTL_MS
            )
            authorizedTokens[cleanId] = AuthorizedTokenState(
                rawToken = rawToken,
                expiresAt = now + CHALLENGE_TTL_MS
            )
            if (_activeChallenge.value?.requestId == cleanId) {
                _activeChallenge.value = null
            }
            refreshNextPendingLocked()
            _activeSessionCount.value = sessions.size
            registeredDevice = TrustedWebDevice(
                deviceName = deviceName,
                browserName = browserLabel,
                clientIp = clientIp,
                tokenHash = tokenKey,
                pairedAt = now,
                lastSeenAt = now
            )
        }
        registeredDevice?.let { dev ->
            scope.launch(Dispatchers.IO) {
                prefs.addOrUpdateTrustedWebDevice(dev)
                onNewBrowserLogin(dev)
            }
        }
        return true
    }

    fun rejectPendingRequest(requestId: String) {
        synchronized(stateLock) {
            pendingQueue.remove(requestId)
            challenges.remove(requestId)
            authorizedTokens.remove(requestId)
            rejectedRequests[requestId] = System.currentTimeMillis() + 5 * 60_000L
            if (_activeChallenge.value?.requestId == requestId) {
                _activeChallenge.value = null
            }
            refreshNextPendingLocked()
        }
    }

    fun dismissActiveChallenge(requestId: String) {
        synchronized(stateLock) {
            challenges.remove(requestId)
            if (_activeChallenge.value?.requestId == requestId) {
                _activeChallenge.value = null
            }
        }
    }

    private fun refreshNextPendingLocked() {
        val now = System.currentTimeMillis()
        pendingQueue.entries.removeIf { now - it.value.requestedAt > PENDING_TTL_MS }
        _pendingApproval.value = pendingQueue.values.filter { !it.silent }.minByOrNull { it.requestedAt }
    }

    private fun handleClientSocket(socket: Socket) {
        socket.use { sock ->
            runCatching {
                sock.soTimeout = SOCKET_TIMEOUT_MS
                val input = BufferedInputStream(sock.getInputStream())
                val out = sock.getOutputStream()
                val req = readHttpRequest(input, sock.inetAddress?.hostAddress ?: "unknown")
                if (req == null) {
                    writeJsonResponse(out, 400, JSONObject().put("error", "Bad request"))
                    return
                }
                routeRequest(req, out)
            }
        }
    }

    private data class ParsedHttpRequest(
        val method: String,
        val path: String,
        val query: Map<String, String>,
        val headers: Map<String, String>,
        val body: String,
        val remoteIp: String
    )

    private fun readHttpRequest(input: InputStream, remoteIp: String): ParsedHttpRequest? {
        val headerBytes = ByteArrayOutputStream()
        var prev = -1
        var cur: Int
        var lineEndMarker = 0
        while (headerBytes.size() < MAX_HEADER_BYTES) {
            cur = input.read()
            if (cur == -1) return null
            headerBytes.write(cur)
            if (prev == '\r'.code && cur == '\n'.code) {
                lineEndMarker++
                if (lineEndMarker == 2) break
            } else if (cur != '\r'.code) {
                lineEndMarker = 0
            }
            prev = cur
        }
        if (headerBytes.size() >= MAX_HEADER_BYTES) return null

        val headerText = headerBytes.toString(Charsets.UTF_8.name())
        val lines = headerText.split("\r\n").filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null

        val requestLine = lines.first().split(" ")
        if (requestLine.size < 2) return null
        val method = requestLine[0].uppercase(Locale.US)
        val rawTarget = requestLine[1]
        val qIdx = rawTarget.indexOf('?')
        val path = if (qIdx >= 0) rawTarget.substring(0, qIdx) else rawTarget
        val queryStr = if (qIdx >= 0) rawTarget.substring(qIdx + 1) else ""
        val query = parseQueryString(queryStr)

        val headers = HashMap<String, String>()
        for (i in 1 until lines.size) {
            val colon = lines[i].indexOf(':')
            if (colon > 0) {
                val k = lines[i].substring(0, colon).trim().lowercase(Locale.US)
                val v = lines[i].substring(colon + 1).trim()
                headers[k] = v
            }
        }

        val contentLength = headers["content-length"]?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        if (contentLength > MAX_BODY_BYTES) return null

        val body = if (contentLength > 0) {
            val buf = ByteArray(contentLength)
            var readTotal = 0
            while (readTotal < contentLength) {
                val n = input.read(buf, readTotal, contentLength - readTotal)
                if (n <= 0) break
                readTotal += n
            }
            String(buf, 0, readTotal, Charsets.UTF_8)
        } else {
            ""
        }
        return ParsedHttpRequest(method, path, query, headers, body, remoteIp)
    }

    private fun routeRequest(req: ParsedHttpRequest, out: OutputStream) {
        when {
            req.method == "GET" && (req.path == "/app" || req.path == "/app/") -> {
                writeHtmlResponse(out, 200, buildWebPortalHtml())
            }
            req.method == "GET" && WebSitePages.isSitePath(req.path) -> {
                val sitePage = loadSitePageAsset(req.path)
                if (sitePage != null) {
                    writeHtmlResponse(out, 200, sitePage)
                } else {
                    writeHtmlResponse(out, 200, WebSitePages.render(req.path, isArabicProvider(), buildSiteStickersJson()))
                }
            }
            req.method == "GET" && (req.path == "/logo.svg" || req.path == "/favicon.ico") -> {
                writeBytesResponse(out, 200, "image/svg+xml; charset=utf-8", BAYNANA_LOGO_SVG.toByteArray(Charsets.UTF_8))
            }
            req.method == "GET" && req.path.startsWith("/zodiac/") -> {
                handleGetZodiacIcon(req, out)
            }
            req.method == "GET" && req.path.startsWith("/site/") -> {
                handleGetSiteAsset(req, out)
            }
            req.method == "GET" && req.path.startsWith("/sticker/") -> {
                handleGetStickerAsset(req, out)
            }
            req.method == "POST" && req.path == "/api/auth/request" -> {
                handleAuthRequest(req, out)
            }
            req.method == "GET" && req.path == "/api/auth/status" -> {
                handleAuthStatus(req, out)
            }
            req.method == "GET" && req.path == "/api/auth/qr.svg" -> {
                handleAuthQrSvg(req, out)
            }
            req.method == "POST" && req.path == "/api/auth/verify" -> {
                handleAuthVerify(req, out)
            }
            req.method == "POST" && req.path == "/api/auth/resume" -> {
                handleAuthResume(req, out)
            }
            req.method == "POST" && req.path == "/api/auth/logout" -> {
                val sessionKey = authenticateRequest(req)
                if (sessionKey != null) {
                    synchronized(stateLock) {
                        sessions.remove(sessionKey)
                        _activeSessionCount.value = sessions.size
                    }
                }
                writeJsonResponse(out, 200, JSONObject().put("ok", true))
            }
            req.method == "GET" && req.path == "/api/music/track" -> {
                val sessionKey = authenticateRequest(req) ?: req.query["t"]?.let {
                    authenticateToken(it, req.remoteIp, req.headers["user-agent"].orEmpty())
                }
                if (sessionKey == null) {
                    writeJsonResponse(out, 401, JSONObject().put("error", "Unauthorized"))
                    return
                }
                handleGetMusicTrack(req, out)
            }
            req.method == "GET" && req.path == "/api/stickers/custom-file" -> {
                val sessionKey = authenticateRequest(req) ?: req.query["t"]?.let {
                    authenticateToken(it, req.remoteIp, req.headers["user-agent"].orEmpty())
                }
                if (sessionKey == null) {
                    writeJsonResponse(out, 401, JSONObject().put("error", "Unauthorized"))
                    return
                }
                handleGetCustomStickerFile(req, out)
            }
            req.path.startsWith("/api/") -> {
                val sessionKey = authenticateRequest(req)
                if (sessionKey == null) {
                    writeJsonResponse(out, 401, JSONObject().put("error", "Unauthorized"))
                    return
                }
                when {
                    req.method == "GET" && req.path == "/api/state" -> handleGetState(out)
                    req.method == "GET" && req.path == "/api/stickers" -> handleGetStickers(out)
                    req.method == "POST" && req.path == "/api/stickers/custom-pack/create" -> handlePostCreateCustomStickerPack(req, out)
                    req.method == "POST" && req.path == "/api/stickers/custom-pack/delete" -> handlePostDeleteCustomStickerPack(req, out)
                    req.method == "POST" && req.path == "/api/stickers/custom-pack/send" -> handlePostSendCustomSticker(req, out)
                    req.method == "GET" && req.path == "/api/call-logs" -> handleGetCallLogs(out)
                    req.method == "POST" && req.path == "/api/call-logs/delete" -> handlePostCallLogsDelete(req, out)
                    req.method == "GET" && req.path == "/api/call/state" -> handleGetCallState(out)
                    req.method == "GET" && req.path == "/api/call/media-in" -> handleGetCallMediaIn(req, out)
                    req.method == "POST" && req.path == "/api/call/start" -> handlePostCallStart(req, out)
                    req.method == "POST" && req.path == "/api/call/answer" -> handlePostCallAnswer(req, out)
                    req.method == "POST" && req.path == "/api/call/end" -> {
                        onEndOrRejectCallFromWeb()
                        writeJsonResponse(out, 200, buildCallStateJson())
                    }
                    req.method == "POST" && req.path == "/api/call/toggle-mute" -> {
                        onToggleCallMuteFromWeb()
                        writeJsonResponse(out, 200, buildCallStateJson())
                    }
                    req.method == "POST" && req.path == "/api/call/toggle-speaker" -> {
                        onToggleCallSpeakerFromWeb()
                        writeJsonResponse(out, 200, buildCallStateJson())
                    }
                    req.method == "POST" && req.path == "/api/call/toggle-video" -> {
                        onToggleCallVideoFromWeb()
                        writeJsonResponse(out, 200, buildCallStateJson())
                    }
                    req.method == "POST" && req.path == "/api/call/switch-camera" -> {
                        onSwitchCallCameraFromWeb()
                        writeJsonResponse(out, 200, buildCallStateJson())
                    }
                    req.method == "POST" && req.path == "/api/call/screen-share" -> handlePostCallScreenShare(req, out)
                    req.method == "POST" && req.path == "/api/call/audio-out" -> handlePostCallAudioOut(req, out)
                    req.method == "POST" && req.path == "/api/call/video-out" -> handlePostCallVideoOut(req, out)
                    req.method == "GET" && req.path == "/api/media" -> handleGetMedia(req, out)
                    req.method == "POST" && req.path == "/api/chat/send" -> handlePostChat(req, out)
                    req.method == "POST" && req.path == "/api/chat/typing" -> handlePostChatTyping(req, out)
                    req.method == "POST" && req.path == "/api/chat/upload" -> handlePostChatUpload(req, out)
                    req.method == "POST" && req.path == "/api/chat/upload-batch" -> handlePostChatUploadBatch(req, out)
                    req.method == "POST" && req.path == "/api/chat/action" -> handlePostChatAction(req, out)
                    req.method == "POST" && req.path == "/api/home/floating-hearts" -> handlePostHomeFloatingHearts(req, out)
                    req.method == "POST" && req.path == "/api/home/cover/delete" -> handlePostHomeCoverDelete(req, out)
                    req.method == "POST" && req.path == "/api/heart-pulse" -> {
                        onSendHeartPulse()
                        writeJsonResponse(out, 200, JSONObject().put("ok", true))
                    }
                    req.method == "POST" && req.path == "/api/memory/upload" -> handlePostMemoryUpload(req, out)
                    req.method == "POST" && req.path == "/api/memory/edit" -> handlePostMemoryEdit(req, out)
                    req.method == "POST" && req.path == "/api/memory/action" -> handlePostMemoryAction(req, out)
                    req.method == "POST" && req.path == "/api/album/save" -> handlePostAlbumSave(req, out)
                    req.method == "POST" && req.path == "/api/album/delete" -> handlePostAlbumDelete(req, out)
                    req.method == "POST" && req.path == "/api/note/save" -> handlePostNote(req, out)
                    req.method == "POST" && req.path == "/api/note/action" -> handlePostNoteAction(req, out)
                    req.method == "POST" && req.path == "/api/calendar/save" -> handlePostCalendar(req, out)
                    req.method == "POST" && req.path == "/api/calendar/delete" -> handlePostCalendarDelete(req, out)
                    req.method == "POST" && req.path == "/api/calendar/pin" -> handlePostCalendarPin(req, out)
                    req.method == "POST" && req.path == "/api/calendar/holidays" -> handlePostHolidayToggle(req, out)
                    req.method == "GET" && req.path == "/api/calendar/holidays-year" -> handleGetHolidaysForYear(req, out)
                    req.method == "POST" && req.path == "/api/letter/send" -> handlePostLetterSend(req, out)
                    req.method == "POST" && req.path == "/api/letter/open" -> handlePostLetterOpen(req, out)
                    req.method == "POST" && req.path == "/api/letter/delete" -> handlePostLetterDelete(req, out)
                    req.method == "POST" && req.path == "/api/profile/update" -> handlePostProfileUpdate(req, out)
                    req.method == "POST" && req.path == "/api/settings/update" -> handlePostAlertSettingsUpdate(req, out)
                    req.method == "POST" && req.path == "/api/web-sessions/revoke" -> handlePostWebSessionRevoke(req, out)
                    req.method == "POST" && req.path == "/api/notifications/clear" -> {
                        onClearNotifications()
                        writeJsonResponse(out, 200, JSONObject().put("ok", true))
                    }
                    req.method == "POST" && req.path == "/api/notifications/delete" -> handlePostNotificationsDelete(req, out)
                    req.method == "POST" && req.path == "/api/notifications/read" -> {
                        onMarkNotificationsRead()
                        writeJsonResponse(out, 200, JSONObject().put("ok", true))
                    }
                    req.method == "POST" && req.path == "/api/partner-disconnect/keep" -> {
                        onPartnerDisconnectKeepFromWeb()
                        writeJsonResponse(out, 200, JSONObject().put("ok", true))
                    }
                    req.method == "POST" && req.path == "/api/partner-disconnect/wipe" -> {
                        onPartnerDisconnectWipeFromWeb()
                        writeJsonResponse(out, 200, JSONObject().put("ok", true))
                    }
                    req.method == "POST" && req.path == "/api/backup/export" -> handlePostBackupExport(req, out)
                    req.method == "POST" && req.path == "/api/backup/import" -> handlePostBackupImport(req, out)
                    else -> writeJsonResponse(out, 404, JSONObject().put("error", "Not found"))
                }
            }
            else -> writeJsonResponse(out, 404, JSONObject().put("error", "Not found"))
        }
    }

    private fun handleAuthRequest(req: ParsedHttpRequest, out: OutputStream) {
        val rawUa = req.headers["user-agent"].orEmpty()
        val ua = sanitizeBrowserLabel(rawUa)
        val devName = parseDeviceName(rawUa)
        val now = System.currentTimeMillis()
        val silentQr = runCatching { JSONObject(req.body).optString("mode", "") }.getOrDefault("") == "qr"
        synchronized(stateLock) {
            pruneExpiredLocked(now)
            val existingPending = pendingQueue.values.firstOrNull {
                it.clientIp == req.remoteIp && it.browserLabel == ua && it.silent == silentQr && (now - it.requestedAt) < 15_000L
            }
            if (existingPending != null) {
                writeJsonResponse(
                    out,
                    200,
                    JSONObject()
                        .put("requestId", existingPending.requestId)
                        .put("status", "PENDING")
                )
                return
            }
            if (pendingQueue.size >= MAX_PENDING_REQUESTS) {
                val oldestKey = pendingQueue.values.minByOrNull { it.requestedAt }?.requestId
                if (oldestKey != null) pendingQueue.remove(oldestKey)
            }
            val requestId = randomHex(16)
            val approval = WebApprovalRequest(
                requestId = requestId,
                clientIp = req.remoteIp,
                browserLabel = ua,
                requestedAt = now,
                deviceName = devName,
                silent = silentQr
            )
            pendingQueue[requestId] = approval
            refreshNextPendingLocked()
            if (!silentQr) onBrowserApprovalRequested(approval)
            writeJsonResponse(
                out,
                200,
                JSONObject()
                    .put("requestId", requestId)
                    .put("status", "PENDING")
            )
        }
    }

    private fun handleAuthQrSvg(req: ParsedHttpRequest, out: OutputStream) {
        val requestId = req.query["requestId"].orEmpty().trim()
        val safeId = requestId.filter { it.isLetterOrDigit() || it == '-' || it == '_' }
        if (safeId.isBlank()) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Missing requestId"))
            return
        }
        val svg = QrCodeUtils.generateQrSvg("BAYNANA_WEB:$safeId", sizePx = 240)
        writeBytesResponse(out, 200, "image/svg+xml; charset=utf-8", svg.toByteArray(Charsets.UTF_8))
    }

    private fun handleAuthStatus(req: ParsedHttpRequest, out: OutputStream) {
        val requestId = req.query["requestId"].orEmpty()
        if (requestId.isBlank()) {
            writeJsonResponse(out, 400, JSONObject().put("status", "EXPIRED"))
            return
        }
        val now = System.currentTimeMillis()
        val pinRequired = runCatching {
            runBlocking(Dispatchers.IO) { prefs.settingsFlow.first().pinLockEnabled }
        }.getOrDefault(false)

        val payload = synchronized(stateLock) {
            pruneExpiredLocked(now)
            val authEntry = authorizedTokens[requestId]
            when {
                authEntry != null && now <= authEntry.expiresAt -> {
                    authorizedTokens[requestId] = authEntry.copy(
                        expiresAt = minOf(authEntry.expiresAt, now + 15_000L)
                    )
                    JSONObject()
                        .put("status", "AUTHORIZED")
                        .put("token", authEntry.rawToken)
                }
                pendingQueue.containsKey(requestId) -> JSONObject().put("status", "PENDING")
                challenges.containsKey(requestId) -> JSONObject()
                    .put("status", "AWAITING_CODE")
                    .put("requirePin", pinRequired)
                rejectedRequests.containsKey(requestId) -> JSONObject().put("status", "REJECTED")
                else -> JSONObject().put("status", "EXPIRED")
            }
        }
        writeJsonResponse(out, 200, payload)
    }

    private fun handleAuthResume(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val bodyToken = json?.optString("token", "")?.trim().orEmpty()
        val headerAuth = req.headers["authorization"].orEmpty()
        val rawToken = when {
            bodyToken.length >= 32 -> bodyToken
            headerAuth.startsWith("Bearer ", ignoreCase = true) -> headerAuth.substring(7).trim()
            else -> ""
        }
        val sessionKey = authenticateToken(rawToken, req.remoteIp, req.headers["user-agent"].orEmpty())
        if (sessionKey != null) {
            writeJsonResponse(out, 200, JSONObject().put("ok", true))
        } else {
            writeJsonResponse(out, 401, JSONObject().put("ok", false))
        }
    }

    private fun handleAuthVerify(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val requestId = json?.optString("requestId", "").orEmpty()
        val rawCode = json?.optString("code", "").orEmpty()
        val appPin = json?.optString("appPin", "")?.trim().orEmpty()
        val code5 = rawCode.filter { it.isDigit() }
        if (requestId.isBlank() || code5.length != 5) {
            writeJsonResponse(out, 400, JSONObject().put("ok", false).put("error", "Invalid code format"))
            return
        }

        val pinRequired = runCatching {
            runBlocking(Dispatchers.IO) { prefs.settingsFlow.first().pinLockEnabled }
        }.getOrDefault(false)

        val now = System.currentTimeMillis()
        var registeredDevice: TrustedWebDevice? = null
        var rawTokenIssued = ""

        synchronized(stateLock) {
            pruneExpiredLocked(now)
            val ch = challenges[requestId]
            if (ch == null || now > ch.expiresAt) {
                challenges.remove(requestId)
                if (_activeChallenge.value?.requestId == requestId) _activeChallenge.value = null
                writeJsonResponse(out, 403, JSONObject().put("ok", false).put("error", "EXPIRED"))
                return
            }

            if (pinRequired && !verifyAppPinProvider(appPin)) {
                writeJsonResponse(
                    out,
                    401,
                    JSONObject().put("ok", false).put("error", "WRONG_APP_PIN")
                )
                return
            }

            val match = MessageDigest.isEqual(
                ch.code5.toByteArray(Charsets.US_ASCII),
                code5.toByteArray(Charsets.US_ASCII)
            )
            if (!match) {
                ch.failedAttempts++
                if (ch.failedAttempts >= MAX_CODE_ATTEMPTS) {
                    challenges.remove(requestId)
                    rejectedRequests[requestId] = now + 5 * 60_000L
                    if (_activeChallenge.value?.requestId == requestId) _activeChallenge.value = null
                    writeJsonResponse(
                        out,
                        403,
                        JSONObject().put("ok", false).put("error", "TOO_MANY_ATTEMPTS")
                    )
                } else {
                    writeJsonResponse(
                        out,
                        401,
                        JSONObject()
                            .put("ok", false)
                            .put("error", "WRONG_CODE")
                            .put("remainingAttempts", MAX_CODE_ATTEMPTS - ch.failedAttempts)
                    )
                }
                return
            }

            challenges.remove(requestId)
            if (_activeChallenge.value?.requestId == requestId) _activeChallenge.value = null
            rawTokenIssued = randomHex(32)
            val tokenKey = sha256Hex(rawTokenIssued)
            sessions[tokenKey] = WebSessionState(
                tokenBytes = rawTokenIssued.toByteArray(Charsets.US_ASCII),
                clientIp = req.remoteIp,
                browserLabel = ch.browserLabel,
                deviceName = ch.deviceName,
                createdAt = now,
                expiresAt = now + SESSION_TTL_MS
            )
            _activeSessionCount.value = sessions.size
            registeredDevice = TrustedWebDevice(
                deviceName = ch.deviceName,
                browserName = ch.browserLabel,
                clientIp = req.remoteIp,
                tokenHash = tokenKey,
                pairedAt = now,
                lastSeenAt = now
            )
        }

        registeredDevice?.let { dev ->
            scope.launch(Dispatchers.IO) {
                prefs.addOrUpdateTrustedWebDevice(dev)
                onNewBrowserLogin(dev)
            }
        }
        writeJsonResponse(
            out,
            200,
            JSONObject()
                .put("ok", true)
                .put("token", rawTokenIssued)
        )
    }

    private fun formatDayOrNightTempLabel(
        tempC: Double?,
        unit: String
    ): String {
        val conv: (Double) -> Int = { c ->
            if (unit.equals("F", ignoreCase = true)) ((c * 9.0 / 5.0) + 32.0).roundToInt()
            else c.roundToInt()
        }
        val u = if (unit.equals("F", ignoreCase = true)) "°F" else "°C"
        return tempC?.let { "${conv(it)}$u" }.orEmpty()
    }

    private fun handleGetZodiacIcon(req: ParsedHttpRequest, out: OutputStream) {
        val parts = req.path.removePrefix("/zodiac/").split('/')
        if (parts.size != 2) {
            writeJsonResponse(out, 404, JSONObject().put("error", "Not found"))
            return
        }
        val variant = when (parts[0].lowercase(Locale.US)) {
            "dark" -> AppThemeVariant.DARK
            "burgundy" -> AppThemeVariant.BURGUNDY
            "romantic_day" -> AppThemeVariant.ROMANTIC_DAY
            else -> AppThemeVariant.LIGHT
        }
        val signId = parts[1].removeSuffix(".png").lowercase(Locale.US)
        val resId = resolveZodiacDrawableRes(signId, variant)
        val bytes = runCatching {
            context.resources.openRawResource(resId).use { it.readBytes() }
        }.getOrNull()
        if (bytes == null || bytes.isEmpty()) {
            writeJsonResponse(out, 404, JSONObject().put("error", "Not found"))
            return
        }
        writeBytesResponse(out, 200, "image/png", bytes)
    }

    /**
     * The public site pages (same design as the standalone website) are pre-built self-contained HTML files in
     * assets/site/pages/. If one is missing, the built-in Kotlin version (WebSitePages) is used instead.
     */
    private fun loadSitePageAsset(path: String): String? {
        var p = path.substringBefore('?')
        if (p == "/index.html") p = "/"
        if (p.length > 1) p = p.trimEnd('/')
        val name = if (p == "/") "index" else p.removePrefix("/").removeSuffix(".html")
        if (!name.matches(Regex("^[a-z-]{3,20}$"))) return null
        return runCatching {
            context.assets.open("site/pages/" + name + ".html").use { String(it.readBytes(), Charsets.UTF_8) }
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    /** Real app screenshots for the public site pages (assets/site/NAME.webp). Strict file-name whitelist. */
    private fun handleGetSiteAsset(req: ParsedHttpRequest, out: OutputStream) {
        val file = req.path.removePrefix("/site/").lowercase(Locale.US)
        if (!file.matches(Regex("^[a-z]{3,12}\\.webp$"))) {
            writeJsonResponse(out, 404, JSONObject().put("error", "Not found"))
            return
        }
        val bytes = runCatching {
            context.assets.open("site/" + file).use { it.readBytes() }
        }.getOrNull()
        if (bytes == null || bytes.isEmpty()) {
            writeJsonResponse(out, 404, JSONObject().put("error", "Not found"))
            return
        }
        writeBytesResponse(out, 200, "image/webp", bytes)
    }

    private fun handleGetStickerAsset(req: ParsedHttpRequest, out: OutputStream) {
        val parts = req.path.removePrefix("/sticker/").split('/')
        if (parts.size != 3) {
            writeJsonResponse(out, 404, JSONObject().put("error", "Not found"))
            return
        }
        val lang = parts[0].lowercase(Locale.US)
        val kind = parts[1].lowercase(Locale.US)
        val file = parts[2].lowercase(Locale.US)
        if ((lang != "ar" && lang != "en") ||
            (kind != "static" && kind != "animated") ||
            !file.matches(Regex("^\\d{3}\\.webp$"))
        ) {
            writeJsonResponse(out, 404, JSONObject().put("error", "Not found"))
            return
        }
        val bytes = runCatching {
            context.assets.open("stickers/$lang/$kind/$file").use { it.readBytes() }
        }.getOrNull()
        if (bytes == null || bytes.isEmpty()) {
            writeJsonResponse(out, 404, JSONObject().put("error", "Not found"))
            return
        }
        writeBytesResponse(out, 200, "image/webp", bytes)
    }

    /** Compact public sticker list for the marketing site gallery (no auth needed, same data as /sticker/ files). */
    private fun buildSiteStickersJson(): String {
        return try {
            RomanticStickerCatalog.ensureLoaded(context)
            val arr = JSONArray()
            for (stk in RomanticStickerCatalog.allStickers) {
                val urlAr = stk.assetPathAr?.takeIf { it.isNotBlank() }?.let { "/sticker/" + it.removePrefix("stickers/") } ?: ""
                val urlEn = stk.assetPathEn?.takeIf { it.isNotBlank() }?.let { "/sticker/" + it.removePrefix("stickers/") } ?: ""
                if (urlAr.isEmpty() && urlEn.isEmpty()) continue
                arr.put(
                    JSONObject()
                        .put("u", urlAr)
                        .put("ue", urlEn)
                        .put("a", if (stk.isAnimatedWebp) 1 else 0)
                        .put("l", stk.labelAr)
                        .put("le", stk.labelEn)
                )
            }
            arr.toString()
        } catch (e: Exception) {
            "[]"
        }
    }

    private fun handleGetStickers(out: OutputStream) {
        RomanticStickerCatalog.ensureLoaded(context)
        val customPacks = CustomStickerPackStore.ensureLoaded(context)
        val arr = JSONArray()
        for (stk in RomanticStickerCatalog.allStickers) {
            val urlAr = stk.assetPathAr?.takeIf { it.isNotBlank() }?.let { "/sticker/" + it.removePrefix("stickers/") } ?: ""
            val urlEn = stk.assetPathEn?.takeIf { it.isNotBlank() }?.let { "/sticker/" + it.removePrefix("stickers/") } ?: ""
            arr.put(
                JSONObject()
                    .put("id", stk.id)
                    .put("packId", stk.packId)
                    .put("isAsset", urlAr.isNotEmpty() || urlEn.isNotEmpty())
                    .put("isAnimated", stk.isAnimatedCategory)
                    .put("labelAr", stk.labelAr)
                    .put("labelEn", stk.labelEn)
                    .put("emoji", stk.emoji)
                    .put("urlAr", urlAr)
                    .put("urlEn", urlEn)
            )
        }
        val packsArr = JSONArray()
        for (p in RomanticStickerCatalog.stickerPacks) {
            packsArr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("titleAr", p.titleAr)
                    .put("titleEn", p.titleEn)
                    .put("badgeEmoji", p.badgeEmoji)
                    .put("isCustom", false)
            )
        }
        val customPacksArr = JSONArray()
        for (cp in customPacks) {
            val itemsArr = JSONArray()
            for (item in cp.stickers) {
                itemsArr.put(
                    JSONObject()
                        .put("id", item.id)
                        .put("packId", cp.id)
                        .put("label", item.label)
                        .put("isAnimated", item.isAnimated)
                        .put("url", "/api/stickers/custom-file?packId=${cp.id}&id=${item.id}")
                )
            }
            customPacksArr.put(
                JSONObject()
                    .put("id", cp.id)
                    .put("name", cp.name)
                    .put("badgeEmoji", cp.badgeEmoji)
                    .put("count", cp.stickers.size)
                    .put("isCustom", true)
                    .put("stickers", itemsArr)
            )
        }
        writeJsonResponse(
            out,
            200,
            JSONObject()
                .put("stickers", arr)
                .put("packs", packsArr)
                .put("customPacks", customPacksArr)
        )
    }

    private fun handleGetCustomStickerFile(req: ParsedHttpRequest, out: OutputStream) {
        val packId = req.query["packId"].orEmpty()
        val stickerId = req.query["id"].orEmpty()
        val file = CustomStickerPackStore.resolveStickerFile(context, packId, stickerId)
        if (file == null) {
            writeJsonResponse(out, 404, JSONObject().put("error", "Not found"))
            return
        }
        val ext = file.extension.lowercase(Locale.ROOT)
        val mime = when (ext) {
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            else -> "application/octet-stream"
        }
        val bytes = runCatching { file.readBytes() }.getOrNull()
        if (bytes == null) {
            writeJsonResponse(out, 500, JSONObject().put("error", "Read failed"))
            return
        }
        writeBytesResponse(out, 200, mime, bytes)
    }

    private fun handlePostCreateCustomStickerPack(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull() ?: run {
            writeJsonResponse(out, 400, JSONObject().put("error", "Invalid JSON"))
            return
        }
        val name = json.optString("name", "").trim()
        val emoji = json.optString("badgeEmoji", "💖").trim().ifBlank { "💖" }
        val zipDataUrl = json.optString("zipDataUrl", "")
        val created = if (zipDataUrl.isNotBlank()) {
            val b64 = zipDataUrl.substringAfter("base64,", zipDataUrl)
            val bytes = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
            if (bytes == null || bytes.isEmpty() || bytes.size > 20 * 1024 * 1024) {
                writeJsonResponse(out, 400, JSONObject().put("error", "Invalid archive"))
                return
            }
            CustomStickerPackStore.importPackFromZipStream(
                context,
                ByteArrayInputStream(bytes),
                name.takeIf { it.isNotBlank() },
                emoji
            )
        } else {
            val arr = json.optJSONArray("files") ?: JSONArray()
            val files = mutableListOf<Pair<String, ByteArray>>()
            for (i in 0 until minOf(arr.length(), 30)) {
                val obj = arr.optJSONObject(i) ?: continue
                val fileName = obj.optString("name", "sticker_$i.png")
                val dataUrl = obj.optString("dataUrl", "")
                val b64 = dataUrl.substringAfter("base64,", dataUrl)
                val bytes = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull() ?: continue
                if (bytes.isNotEmpty() && bytes.size <= 5 * 1024 * 1024) {
                    files.add(fileName to bytes)
                }
            }
            CustomStickerPackStore.createPackFromBytes(
                context,
                name.ifBlank { "حزمتي" },
                emoji,
                files
            )
        }
        if (created == null) {
            writeJsonResponse(out, 400, JSONObject().put("error", "No valid stickers found"))
            return
        }
        writeJsonResponse(
            out,
            200,
            JSONObject().put("ok", true).put("packId", created.id).put("count", created.stickers.size)
        )
    }

    private fun handlePostDeleteCustomStickerPack(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val packId = json?.optString("packId", "").orEmpty()
        val ok = CustomStickerPackStore.deletePack(context, packId)
        writeJsonResponse(out, if (ok) 200 else 404, JSONObject().put("ok", ok))
    }

    private fun handlePostSendCustomSticker(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val packId = json?.optString("packId", "").orEmpty()
        val stickerId = json?.optString("id", "").orEmpty()
        val file = CustomStickerPackStore.resolveStickerFile(context, packId, stickerId)
        if (file == null) {
            writeJsonResponse(out, 404, JSONObject().put("error", "Sticker not found"))
            return
        }
        val mediaDir = File(context.filesDir, "media").apply { mkdirs() }
        val safeExt = file.extension.lowercase(Locale.ROOT).ifBlank { "png" }
        val destFile = File(mediaDir, "web_stk_${System.currentTimeMillis()}_${stickerId}.$safeExt")
        if (!destFile.canonicalPath.startsWith(mediaDir.canonicalPath + File.separator)) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Invalid path"))
            return
        }
        runCatching { file.copyTo(destFile, overwrite = true) }.onFailure {
            writeJsonResponse(out, 500, JSONObject().put("error", "Copy failed"))
            return
        }
        onSendChatMediaFile("IMAGE", destFile.absolutePath, destFile.name)
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun buildZodiacJson(birthdayEpochDay: Long?): Any {
        val z = EpochDayUtils.getZodiacSign(birthdayEpochDay) ?: return JSONObject.NULL
        return JSONObject()
            .put("id", z.id)
            .put("symbol", z.symbol)
            .put("nameAr", z.nameAr)
            .put("nameEn", z.nameEn)
    }

    private fun buildCallLogsJson(
        callRows: List<com.example.data.db.ChatMessageEntity>,
        isAr: Boolean
    ): JSONArray {
        val arr = JSONArray()
        for (m in callRows) {
            val parts = m.text.split("|")
            val outcome = parts.getOrNull(0)?.ifBlank { "ANSWERED" } ?: "ANSWERED"
            val durationText = parts.getOrNull(1)?.ifBlank { "00:00" } ?: "00:00"
            val callKind = parts.getOrNull(2)?.ifBlank { "VOICE" } ?: "VOICE"
            arr.put(
                JSONObject()
                    .put("id", m.id)
                    .put("senderId", m.senderId)
                    .put("msgType", m.msgType)
                    .put("text", m.text)
                    .put("outcome", outcome)
                    .put("durationText", durationText)
                    .put("callKind", callKind)
                    .put("createdAt", m.createdAt)
                    .put("timeText", EpochDayUtils.formatTime12h(m.createdAt, isAr))
                    .put("dateGroupText", EpochDayUtils.formatDateTime12h(m.createdAt, isAr))
            )
        }
        return arr
    }

    private fun handleGetState(out: OutputStream) {
        RomanticStickerCatalog.ensureLoaded(context)
        val snapshot = runBlocking(Dispatchers.IO) {
            val s = prefs.settingsFlow.first()
            val isAr = isArabicProvider()
            val now = System.currentTimeMillis()
            val todayEpoch = EpochDayUtils.localTodayEpochDay(nowMillis = now)
            val isDaytime = EpochDayUtils.isDaytimeLocalHour(nowMillis = now)
            val calList = db.calendarDao().getAllItems()
            val pinnedSpecial = calList.firstOrNull { it.kind == "SPECIAL_DAY" && it.showOnHome }
                ?: calList.firstOrNull { it.kind == "SPECIAL_DAY" }
            val pinnedText = pinnedSpecial?.let { item ->
                val rawAnchor = if (item.id == "special_first_day") {
                    s.lastPairedAt.takeIf { it > 0L } ?: item.updatedAt
                } else {
                    item.createdAt.takeIf { it > 0L }
                        ?: s.lastPairedAt.takeIf { it > 0L }
                        ?: item.updatedAt
                }
                val anchorMs = if (rawAnchor > 0L && EpochDayUtils.millisToLocalEpochDay(rawAnchor) == item.epochDay) {
                    rawAnchor
                } else {
                    0L
                }
                val state = EpochDayUtils.computeSpecialDayCounter(
                    epochDay = item.epochDay,
                    countFromDayOne = item.countFromDayOne,
                    repeatAnnually = item.repeatAnnually,
                    todayEpochDay = todayEpoch,
                    anchorTimestampMs = anchorMs,
                    nowMillis = now
                )
                JSONObject()
                    .put("title", item.title)
                    .put("days", state.days)
                    .put("isCountdown", state.isCountdown)
                    .put("isToday", state.isToday)
                    .put("lessThanDay", !state.isCountdown && state.days == 0L)
            }

            val partnerBaseName = s.partnerCustomNickname.trim().ifBlank { s.partnerName }
            val partnerNicknameArg = if (s.partnerCustomNickname.isNotBlank()) "" else s.partnerNickname
            val meDisplay = formatNameWithNickname(s.myDisplayName, s.myNickname, if (isAr) "أنا" else "Me")
            val partnerDisplay = formatNameWithNickname(partnerBaseName, partnerNicknameArg, if (isAr) "شريكي" else "Partner")

            val coversJson = JSONArray()
            for (cov in s.homeCoverGallery) {
                if (File(cov.path).exists()) {
                    coversJson.put(
                        JSONObject()
                            .put("id", cov.id)
                            .put("addedBy", cov.addedBy)
                            .put("ownerLabel", if (cov.addedBy == "ME") meDisplay else partnerDisplay)
                            .put("ownerIsPartner", cov.addedBy != "ME")
                            .put("url", "/api/media?type=cover&id=${cov.id}")
                    )
                }
            }

            val allRows = db.chatDao().getAllMessages()
            val chatRows = allRows.filter { !it.msgType.equals("CALL", ignoreCase = true) }.takeLast(140)
            val callRows = allRows.filter { it.msgType.equals("CALL", ignoreCase = true) }
                .sortedByDescending { it.createdAt }
                .take(120)
            val msgsJson = JSONArray()
            for (m in chatRows) {
                val hasMedia = !m.localFilePath.isNullOrBlank() && File(m.localFilePath).exists()
                val batchArr = JSONArray()
                if (m.msgType == "MEDIA_BATCH" && !m.recalled) {
                    ChatMediaBatchUtils.parseAttachments(m.mediaItemsJson).forEach { att ->
                        if (File(att.localPath).exists()) {
                            batchArr.put(
                                JSONObject()
                                    .put("id", att.id)
                                    .put("mediaName", att.mediaName)
                                    .put("isVideo", att.isVideo)
                                    .put("mediaUrl", "/api/media?type=chat&id=${m.id}&itemId=${att.id}")
                            )
                        }
                    }
                }
                val matchedSticker = RomanticStickerCatalog.findById(m.stickerId)
                val stickerUrlAr = matchedSticker?.assetPathAr?.takeIf { it.isNotBlank() }
                    ?.let { "/sticker/" + it.removePrefix("stickers/") } ?: ""
                val stickerUrlEn = matchedSticker?.assetPathEn?.takeIf { it.isNotBlank() }
                    ?.let { "/sticker/" + it.removePrefix("stickers/") } ?: ""
                val obj = JSONObject()
                    .put("id", m.id)
                    .put("senderId", m.senderId)
                    .put("msgType", m.msgType)
                    .put("text", if (m.recalled) "" else m.text)
                    .put("stickerId", m.stickerId ?: "")
                    .put("stickerUrlAr", stickerUrlAr)
                    .put("stickerUrlEn", stickerUrlEn)
                    .put("replyToId", m.replyToId ?: "")
                    .put("mediaName", m.mediaName ?: "")
                    .put("mediaUrl", if (hasMedia && !m.recalled) "/api/media?type=chat&id=${m.id}" else "")
                    .put("mediaItems", batchArr)
                    .put("isFavorite", m.isFavorite)
                    .put("isEdited", m.isEdited)
                    .put("status", m.status)
                    .put("recalled", m.recalled)
                    .put("createdAt", m.createdAt)
                    .put("timeText", EpochDayUtils.formatTime12h(m.createdAt, isAr))
                    .put("dateGroupText", EpochDayUtils.formatDateTime12h(m.createdAt, isAr))
                msgsJson.put(obj)
            }
            val callLogsJson = buildCallLogsJson(callRows, isAr)

            val memories = db.memoryPhotoDao().getAllMemories().take(120)
            val memsJson = JSONArray()
            for (mem in memories) {
                val isVid = mem.localImagePath.endsWith(".mp4", ignoreCase = true)
                val normAlbum = mem.albumName.trim().ifBlank { if (isVid) "Videos" else "Photos" }
                val hasAlbumAssignTime = mem.updatedAt > mem.createdAt + 2_000L &&
                    !normAlbum.equals("Photos", ignoreCase = true) &&
                    !normAlbum.equals("Videos", ignoreCase = true)
                memsJson.put(
                    JSONObject()
                        .put("id", mem.id)
                        .put("albumName", mem.albumName)
                        .put("caption", mem.caption)
                        .put("dateText", EpochDayUtils.formatEpochDayUtc(mem.storyDateEpochDay))
                        .put("storyDateEpochDay", mem.storyDateEpochDay)
                        .put("createdAt", mem.createdAt)
                        .put("updatedAt", mem.updatedAt)
                        .put(
                            "addedToAlbumText",
                            if (hasAlbumAssignTime) EpochDayUtils.formatDateTime12h(mem.updatedAt, isAr) else ""
                        )
                        .put("isVideo", isVid)
                        .put("isFavorite", mem.isFavorite)
                        .put("mediaUrl", "/api/media?type=memory&id=${mem.id}")
                )
            }

            val smartFolderNames = setOf(
                "favorites", "المفضلة", "videos", "الفيديوهات",
                "notes", "الملاحظات", "photos", "الصور", "story", "القصة"
            )
            val albumsJson = JSONArray()
            for (al in db.albumDao().getAllAlbums()) {
                if (al.name.trim().lowercase(Locale.US) in smartFolderNames) continue
                val matching = memories.filter {
                    it.albumName.ifBlank { "Photos" }.equals(al.name, ignoreCase = true)
                }
                val coverMem = matching.firstOrNull { !it.localImagePath.endsWith(".mp4", true) }
                albumsJson.put(
                    JSONObject()
                        .put("id", al.id)
                        .put("name", al.name)
                        .put("count", matching.size)
                        .put("coverUrl", coverMem?.let { "/api/media?type=memory&id=${it.id}" } ?: "")
                )
            }

            val notesJson = JSONArray()
            for (n in db.sharedNoteDao().getAllNotes().take(80)) {
                notesJson.put(
                    JSONObject()
                        .put("id", n.id)
                        .put("title", n.title)
                        .put("content", n.content)
                        .put("mode", n.mode)
                        .put("isDraft", n.isDraft)
                        .put("isFavorite", n.isFavorite)
                        .put("dateText", EpochDayUtils.formatEpochDayUtc(n.displayEpochDay))
                )
            }

            val calJson = JSONArray()
            for (c in calList.take(80)) {
                calJson.put(
                    JSONObject()
                        .put("id", c.id)
                        .put("kind", c.kind)
                        .put("title", c.title)
                        .put("notes", c.notes)
                        .put("showOnHome", c.showOnHome)
                        .put("countFromDayOne", c.countFromDayOne)
                        .put("repeatAnnually", c.repeatAnnually)
                        .put("dateText", EpochDayUtils.formatEpochDayUtc(c.epochDay))
                        .put("isoDate", EpochDayUtils.formatEpochDayUtc(c.epochDay, "yyyy-MM-dd", Locale.US))
                        .put("timeText", EpochDayUtils.formatTimeMinutes(c.timeMinutes, isAr))
                )
            }

            val lettersJson = JSONArray()
            for (l in db.loveLetterDao().getAllLetters().take(60)) {
                val isLockedScheduled = l.senderId == "PARTNER" && l.deliverAt > now
                lettersJson.put(
                    JSONObject()
                        .put("id", l.id)
                        .put("senderId", l.senderId)
                        .put("senderName", l.senderName)
                        .put("title", l.title)
                        .put("body", if (isLockedScheduled) "" else l.body)
                        .put("stationeryId", l.stationeryId)
                        .put("musicTrackId", l.musicTrackId)
                        .put("isOpened", l.isOpened)
                        .put("locked", isLockedScheduled)
                        .put("timeText", EpochDayUtils.formatDateTime12h(l.createdAt, isAr))
                        .put("unlockText", EpochDayUtils.formatDateTime12h(l.deliverAt, isAr))
                )
            }

            val notifsJson = JSONArray()
            for (nt in db.notificationDao().observeNotifications().first().take(30)) {
                notifsJson.put(
                    JSONObject()
                        .put("id", nt.id)
                        .put("kind", nt.kind)
                        .put("title", if (isAr) nt.titleAr else nt.titleEn)
                        .put("body", if (isAr) nt.bodyAr else nt.bodyEn)
                        .put("isRead", nt.isRead)
                        .put("timeText", EpochDayUtils.formatDateTime12h(nt.createdAt, isAr))
                )
            }

            val govJson = JSONArray()
            for (g in EgyptLocationsCatalog.governorates) {
                val citiesArr = JSONArray()
                for (ct in g.cities) {
                    citiesArr.put(
                        JSONObject()
                            .put("nameAr", ct.nameAr)
                            .put("nameEn", ct.nameEn)
                    )
                }
                govJson.put(
                    JSONObject()
                        .put("nameAr", g.nameAr)
                        .put("nameEn", g.nameEn)
                        .put("cities", citiesArr)
                )
            }

            val emojiCatsJson = JSONArray()
            for (cat in SafeEmojiCatalog.categories) {
                val arr = JSONArray()
                for (em in cat.emojis) arr.put(em)
                emojiCatsJson.put(
                    JSONObject()
                        .put("id", cat.id)
                        .put("icon", cat.icon)
                        .put("nameAr", cat.nameAr)
                        .put("nameEn", cat.nameEn)
                        .put("emojis", arr)
                )
            }

            val curYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
            val holCountriesJson = JSONArray()
            for (c in s.holidayCountries) holCountriesJson.put(c)

            val availCountriesJson = JSONArray()
            for (opt in HolidayCatalog.availableCountries) {
                availCountriesJson.put(
                    JSONObject()
                        .put("code", opt.code)
                        .put("nameAr", opt.nameAr)
                        .put("nameEn", opt.nameEn)
                )
            }

            val alwaysHolidayCountries = setOf("EG")
            val holidaysList = HolidayCatalog.holidaysForYear(curYear - 1, alwaysHolidayCountries) +
                HolidayCatalog.holidaysForYear(curYear, alwaysHolidayCountries) +
                HolidayCatalog.holidaysForYear(curYear + 1, alwaysHolidayCountries)
            val holidaysJson = JSONArray()
            for (h in holidaysList) {
                val iso = EpochDayUtils.formatEpochDayUtc(h.epochDay, "yyyy-MM-dd", Locale.US)
                holidaysJson.put(
                    JSONObject()
                        .put("countryCode", h.countryCode)
                        .put("title", if (isAr) h.titleAr else h.titleEn)
                        .put("dateText", EpochDayUtils.formatEpochDayUtc(h.epochDay))
                        .put("isoDate", iso)
                        .put("year", iso.take(4).toIntOrNull() ?: curYear)
                        .put("isToday", h.epochDay == todayEpoch)
                )
            }

            val myLocLocalized = EgyptLocationsCatalog.localizeLocationLabel(
                rawLabel = s.myLocationLabel,
                governorateName = s.myGovernorate,
                cityName = s.myCity,
                isArabic = isAr
            )
            val partnerLocLocalized = EgyptLocationsCatalog.localizeLocationLabel(
                rawLabel = s.partnerLocationLabel,
                governorateName = "",
                cityName = "",
                isArabic = isAr
            )

            val appVersion = runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0)?.versionName
            }.getOrNull().orEmpty().ifBlank { "1.0" }

            JSONObject()
                .put("isArabic", isAr)
                .put("appTitle", if (isAr) "بيننا" else "Baynana")
                .put("appVersion", appVersion)
                .put(
                    "aboutAppDescription",
                    if (isAr) EgyptianArabicStrings.aboutAppDescription else EnglishStrings.aboutAppDescription
                )
                .put("isDaytime", isDaytime)
                .put("weatherOnline", isNetworkOnlineForWeather())
                .put("partnerOnline", isPartnerOnlineProvider())
                .put("partnerDisconnected", isPartnerDisconnectedProvider())
                .put("partnerTyping", isPartnerTypingProvider())
                .put("call", buildCallStateJson())
                .put("floatingHomeHeartsEnabled", s.floatingHomeHeartsEnabled)
                .put("soundEffectsEnabled", s.soundEffectsEnabled)
                .put("appMusicEnabled", s.appMusicEnabled)
                .put("appMusicTrack", AppMusicTrack.fromId(s.appMusicTrack).id)
                .put("themeMode", s.themeMode.name)
                .put("languageMode", s.languageMode.name)
                .put("temperatureUnit", s.temperatureUnit)
                .put("activeSessions", sessions.size)
                .put("homeCovers", coversJson)
                .put(
                    "me",
                    JSONObject()
                        .put("displayName", s.myDisplayName)
                        .put("nickname", s.myNickname)
                        .put("name", formatNameWithNickname(s.myDisplayName, s.myNickname, if (isAr) "أنا" else "Me"))
                        .put("gender", s.myGender)
                        .put("age", s.myAge ?: JSONObject.NULL)
                        .put("birthdayText", s.myBirthdayEpochDay?.let { EpochDayUtils.formatEpochDayUtc(it) } ?: "")
                        .put("birthdayEpochDay", s.myBirthdayEpochDay ?: JSONObject.NULL)
                        .put("zodiac", buildZodiacJson(s.myBirthdayEpochDay))
                        .put("mood", s.myMood)
                        .put("statusMessage", s.myStatusMessage)
                        .put("statusEmoji", s.myStatusEmoji)
                        .put("weather", s.myWeather)
                        .put("tempC", s.myWeatherTempC)
                        .put("maxC", s.myWeatherMaxC)
                        .put("minC", s.myWeatherMinC)
                        .put(
                            "weatherDisplay",
                            formatDayOrNightTempLabel(s.myWeatherTempC, s.temperatureUnit)
                        )
                        .put("condition", EgyptLocationsCatalog.localizeWeatherCondition(s.myWeatherCondition, isAr))
                        .put("governorate", EgyptLocationsCatalog.localizeGovernorate(s.myGovernorate, isAr))
                        .put("governorateRaw", s.myGovernorate)
                        .put("city", EgyptLocationsCatalog.localizeCity(s.myGovernorate, s.myCity, isAr))
                        .put("cityRaw", s.myCity)
                        .put("location", myLocLocalized)
                        .put("socialLinks", JSONArray().apply {
                            s.mySocialLinks.forEach { ln ->
                                put(JSONObject().put("id", ln.id).put("platform", ln.platform).put("handleOrUrl", ln.handleOrUrl))
                            }
                        })
                        .put("avatarUrl", if (!s.myAvatarPath.isNullOrBlank()) "/api/media?type=my_avatar" else "")
                )
                .put(
                    "partner",
                    JSONObject()
                        .put("name", formatNameWithNickname(partnerBaseName, partnerNicknameArg, if (isAr) "شريكي" else "Partner"))
                        .put("customNickname", s.partnerCustomNickname)
                        .put("gender", s.partnerGender)
                        .put("age", s.partnerAge ?: JSONObject.NULL)
                        .put("birthdayText", s.partnerBirthdayEpochDay?.let { EpochDayUtils.formatEpochDayUtc(it) } ?: "")
                        .put("birthdayEpochDay", s.partnerBirthdayEpochDay ?: JSONObject.NULL)
                        .put("zodiac", buildZodiacJson(s.partnerBirthdayEpochDay))
                        .put("mood", s.partnerMood)
                        .put("statusMessage", s.partnerStatusMessage)
                        .put("statusEmoji", s.partnerStatusEmoji)
                        .put("weather", s.partnerWeather)
                        .put("tempC", s.partnerWeatherTempC)
                        .put("maxC", s.partnerWeatherMaxC)
                        .put("minC", s.partnerWeatherMinC)
                        .put(
                            "weatherDisplay",
                            formatDayOrNightTempLabel(s.partnerWeatherTempC, s.temperatureUnit)
                        )
                        .put("condition", EgyptLocationsCatalog.localizeWeatherCondition(s.partnerWeatherCondition, isAr))
                        .put("location", partnerLocLocalized)
                        .put("socialLinks", JSONArray().apply {
                            s.partnerSocialLinks.forEach { ln ->
                                put(JSONObject().put("id", ln.id).put("platform", ln.platform).put("handleOrUrl", ln.handleOrUrl))
                            }
                        })
                        .put("avatarUrl", if (!s.partnerAvatarPath.isNullOrBlank()) "/api/media?type=partner_avatar" else "")
                )
                .put("specialDay", pinnedText ?: JSONObject.NULL)
                .put("messages", msgsJson)
                .put("callLogs", callLogsJson)
                .put("memories", memsJson)
                .put("albums", albumsJson)
                .put("notes", notesJson)
                .put("calendar", calJson)
                .put("holidayCountries", holCountriesJson)
                .put("availableHolidayCountries", availCountriesJson)
                .put("holidays", holidaysJson)
                .put("letters", lettersJson)
                .put("notifications", notifsJson)
                .put(
                    "alertSettings",
                    JSONObject()
                        .put("notifyChat", s.notifyChat)
                        .put("notifyCalls", s.notifyCalls)
                        .put("notifyCalendar", s.notifyCalendar)
                        .put("notifyHeartPulse", s.notifyHeartPulse)
                        .put("loginAlertEnabled", s.loginAlertEnabled)
                        .put("previewDayCountInNotif", s.previewDayCountInNotif)
                        .put("soundEffectsEnabled", s.soundEffectsEnabled)
                        .put("appMusicEnabled", s.appMusicEnabled)
                        .put("appMusicTrack", AppMusicTrack.fromId(s.appMusicTrack).id)
                        .put("stickerSuggestionsEnabled", s.stickerSuggestionsEnabled)
                        .put("pinLockEnabled", s.pinLockEnabled)
                        .put("biometricLockEnabled", s.biometricLockEnabled)
                        .put("temperatureUnit", s.temperatureUnit)
                        .put(
                            "customRingtoneName",
                            s.customRingtonePath?.takeIf { it.isNotBlank() }?.let { File(it).name } ?: ""
                        )
                )
                .put(
                    "deviceInfo",
                    JSONObject()
                        .put("registeredText", if (s.firstRegisteredAt > 0L) EpochDayUtils.formatDateTime12h(s.firstRegisteredAt, isAr) else "—")
                        .put("lastAccessText", if (s.lastAccessAt > 0L) EpochDayUtils.formatDateTime12h(s.lastAccessAt, isAr) else "—")
                )
                .put(
                    "trustedWebDevices",
                    JSONArray().apply {
                        for (dev in s.trustedWebDevices) {
                            put(
                                JSONObject()
                                    .put("id", dev.id)
                                    .put("deviceName", dev.deviceName)
                                    .put("browserName", dev.browserName)
                                    .put("clientIp", dev.clientIp)
                                    .put("tokenHash", dev.tokenHash)
                                    .put("lastSeenText", EpochDayUtils.formatDateTime12h(dev.lastSeenAt, isAr))
                            )
                        }
                    }
                )
                .put("governorates", govJson)
                .put("emojiCategories", emojiCatsJson)
        }
        writeJsonResponse(out, 200, snapshot)
    }

    private fun isNetworkOnlineForWeather(): Boolean {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        val hasTransport = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        return hasTransport &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private fun handleGetMedia(req: ParsedHttpRequest, out: OutputStream) {
        val type = req.query["type"].orEmpty()
        val id = req.query["id"].orEmpty()
        val itemId = req.query["itemId"].orEmpty()
        val path = runBlocking(Dispatchers.IO) {
            when (type) {
                "my_avatar" -> prefs.settingsFlow.first().myAvatarPath
                "partner_avatar" -> prefs.settingsFlow.first().partnerAvatarPath
                "cover" -> prefs.settingsFlow.first().homeCoverGallery.firstOrNull { it.id == id }?.path
                "chat" -> {
                    val chatMsg = db.chatDao().getById(id)?.takeIf { !it.recalled }
                    if (chatMsg == null) null
                    else if (itemId.isNotBlank()) {
                        ChatMediaBatchUtils.parseAttachments(chatMsg.mediaItemsJson)
                            .firstOrNull { it.id == itemId }?.localPath
                    } else {
                        chatMsg.localFilePath
                    }
                }
                "memory" -> db.memoryPhotoDao().getAllMemories()
                    .firstOrNull { it.id == id }?.localImagePath
                else -> null
            }
        }
        if (path.isNullOrBlank()) {
            writeJsonResponse(out, 404, JSONObject().put("error", "Media not found"))
            return
        }
        val file = File(path)
        val allowedRoot = context.filesDir.canonicalPath + File.separator
        if (!file.exists() || !file.isFile || !file.canonicalPath.startsWith(allowedRoot)) {
            writeJsonResponse(out, 404, JSONObject().put("error", "Media not accessible"))
            return
        }
        if (file.length() > MAX_MEDIA_SERVE_BYTES) {
            writeJsonResponse(out, 413, JSONObject().put("error", "Media too large"))
            return
        }
        val mime = when {
            file.name.endsWith(".png", true) -> "image/png"
            file.name.endsWith(".webp", true) -> "image/webp"
            file.name.endsWith(".mp4", true) -> "video/mp4"
            file.name.endsWith(".webm", true) -> "video/webm"
            file.name.endsWith(".m4a", true) -> "audio/mp4"
            file.name.endsWith(".mp3", true) -> "audio/mpeg"
            file.name.endsWith(".ogg", true) -> "audio/ogg"
            else -> "image/jpeg"
        }
        val bytes = file.readBytes()
        writeBytesResponse(out, 200, mime, bytes)
    }

    private fun handleGetMusicTrack(req: ParsedHttpRequest, out: OutputStream) {
        val track = AppMusicTrack.fromId(req.query["id"])
        runCatching {
            context.resources.openRawResourceFd(track.rawResId).use { afd ->
                val totalLen = afd.length
                if (totalLen <= 0L) {
                    writeJsonResponse(out, 404, JSONObject().put("error", "Track empty"))
                    return
                }
                val rangeHeader = req.headers["range"]
                var start = 0L
                var end = totalLen - 1L
                var isPartial = false
                if (!rangeHeader.isNullOrBlank() && rangeHeader.startsWith("bytes=", ignoreCase = true)) {
                    val spec = rangeHeader.substring(6).substringBefore(',').trim()
                    val dash = spec.indexOf('-')
                    if (dash >= 0) {
                        val sPart = spec.substring(0, dash).trim()
                        val ePart = spec.substring(dash + 1).trim()
                        val parsedStart = sPart.toLongOrNull()
                        val parsedEnd = ePart.toLongOrNull()
                        if (parsedStart != null) {
                            start = parsedStart.coerceIn(0L, totalLen - 1L)
                            end = (parsedEnd ?: (totalLen - 1L)).coerceIn(start, totalLen - 1L)
                            isPartial = true
                        } else if (parsedEnd != null && parsedEnd > 0L) {
                            start = (totalLen - parsedEnd).coerceAtLeast(0L)
                            end = totalLen - 1L
                            isPartial = true
                        }
                    }
                }
                val contentLen = (end - start + 1L).coerceAtLeast(0L)
                val statusLine = if (isPartial) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n"
                val headers = buildString {
                    append(statusLine)
                    append("Content-Type: audio/mp4\r\n")
                    append("Accept-Ranges: bytes\r\n")
                    if (isPartial) {
                        append("Content-Range: bytes $start-$end/$totalLen\r\n")
                    }
                    append("Content-Length: $contentLen\r\n")
                    append("Cache-Control: private, max-age=3600\r\n")
                    append("Connection: close\r\n")
                    append("X-Content-Type-Options: nosniff\r\n")
                    append("\r\n")
                }
                out.write(headers.toByteArray(Charsets.ISO_8859_1))
                afd.createInputStream().use { ins ->
                    var toSkip = start
                    while (toSkip > 0L) {
                        val skipped = ins.skip(toSkip)
                        if (skipped <= 0L) {
                            if (ins.read() == -1) break
                            toSkip--
                        } else {
                            toSkip -= skipped
                        }
                    }
                    val buf = ByteArray(16 * 1024)
                    var remaining = contentLen
                    while (remaining > 0L) {
                        val read = ins.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        remaining -= read
                    }
                }
                out.flush()
            }
        }.onFailure {
            runCatching { writeJsonResponse(out, 500, JSONObject().put("error", "Audio stream failed")) }
        }
    }

    private fun handlePostChat(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val msgType = json?.optString("msgType", "TEXT")?.ifBlank { "TEXT" } ?: "TEXT"
        val text = json?.optString("text", "")?.trim().orEmpty()
        val stickerId = json?.optString("stickerId", "")?.takeIf { it.isNotBlank() }
        val replyToId = json?.optString("replyToId", "")?.takeIf { it.isNotBlank() }
        if ((text.isBlank() && stickerId == null) || text.length > 4000) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Invalid message"))
            return
        }
        onSendChatMessageFull(msgType, text, stickerId, replyToId)
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun handlePostChatTyping(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val typing = json?.optBoolean("typing", false) ?: false
        onSendTyping(typing)
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun handlePostHomeFloatingHearts(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val enabled = json?.optBoolean("enabled", false) ?: false
        onSetFloatingHearts(enabled)
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun handlePostChatUpload(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val rawName = json?.optString("fileName", "upload.bin").orEmpty()
        val mime = json?.optString("mimeType", "").orEmpty().lowercase(Locale.US)
        val b64Raw = json?.optString("base64", "").orEmpty().substringAfter("base64,", json?.optString("base64", "").orEmpty())
        val bytes = runCatching { Base64.decode(b64Raw, Base64.DEFAULT) }.getOrNull()
        if (bytes == null || bytes.isEmpty() || bytes.size > 10 * 1024 * 1024) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Invalid upload payload"))
            return
        }
        val safeName = rawName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "file.bin" }.take(64)
        val mediaDir = File(context.filesDir, "media").apply { mkdirs() }
        val destFile = File(mediaDir, "web_${System.currentTimeMillis()}_$safeName")
        if (!destFile.canonicalPath.startsWith(mediaDir.canonicalPath + File.separator)) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Invalid filename"))
            return
        }
        destFile.writeBytes(bytes)
        val msgType = when {
            mime.startsWith("image/") || safeName.endsWith(".jpg", true) || safeName.endsWith(".png", true) -> "IMAGE"
            mime.startsWith("video/") || safeName.endsWith(".mp4", true) -> "VIDEO"
            mime.startsWith("audio/") || safeName.endsWith(".m4a", true) -> "AUDIO"
            else -> "FILE"
        }
        onSendChatMediaFile(msgType, destFile.absolutePath, safeName)
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun handlePostChatUploadBatch(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull() ?: run {
            writeJsonResponse(out, 400, JSONObject().put("error", "Invalid batch payload"))
            return
        }
        val arr = json.optJSONArray("items")
        if (arr == null || arr.length() == 0 || arr.length() > 24) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Invalid batch items"))
            return
        }
        val caption = json.optString("caption", "").trim().take(2000)
        val replyToId = json.optString("replyToId", "").trim().takeIf { it.isNotBlank() }
        val mediaDir = File(context.filesDir, "media").apply { mkdirs() }
        val allowedRoot = mediaDir.canonicalPath + File.separator
        val savedItems = ArrayList<Pair<String, Boolean>>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val rawName = obj.optString("fileName", "media_$i.jpg")
            val mime = obj.optString("mimeType", "").lowercase(Locale.US)
            val rawB64 = obj.optString("base64", "")
            val b64 = rawB64.substringAfter("base64,", rawB64)
            val bytes = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
            if (bytes == null || bytes.isEmpty() || bytes.size > 10 * 1024 * 1024) continue
            val safeName = rawName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "media_$i.jpg" }.take(64)
            val isVideo = mime.startsWith("video/") || safeName.endsWith(".mp4", true) || safeName.endsWith(".webm", true)
            val destFile = File(mediaDir, "web_batch_${System.currentTimeMillis()}_${i}_$safeName")
            if (!destFile.canonicalPath.startsWith(allowedRoot)) continue
            destFile.writeBytes(bytes)
            savedItems.add(destFile.absolutePath to isVideo)
        }
        if (savedItems.isEmpty()) {
            writeJsonResponse(out, 400, JSONObject().put("error", "No valid media files"))
            return
        }
        onSendMediaBatchWeb(savedItems, caption, replyToId)
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun handlePostChatAction(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val action = json?.optString("action", "").orEmpty()
        val ids = ArrayList<String>()
        val singleId = json?.optString("id", "")?.trim().orEmpty()
        if (singleId.isNotBlank()) ids.add(singleId)
        val arr = json?.optJSONArray("ids")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotBlank() && !ids.contains(item)) ids.add(item)
            }
        }
        if (ids.isEmpty()) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Missing id"))
            return
        }
        when (action) {
            "recall" -> ids.forEach { onRecallChatMessage(it) }
            "favorite" -> {
                if (json?.has("favorite") == true) {
                    onSetChatMessagesFavorite(ids, json.optBoolean("favorite", true))
                } else {
                    ids.forEach { onToggleChatFavorite(it) }
                }
            }
            "delete" -> ids.forEach { onDeleteChatLocal(it) }
            "delete_batch_items" -> {
                val itemArr = json?.optJSONArray("itemIds")
                val itemSet = LinkedHashSet<String>()
                if (itemArr != null) {
                    for (i in 0 until itemArr.length()) {
                        val itId = itemArr.optString(i).trim()
                        if (itId.isNotBlank()) itemSet.add(itId)
                    }
                }
                if (itemSet.isEmpty()) {
                    writeJsonResponse(out, 400, JSONObject().put("error", "Missing itemIds"))
                    return
                }
                onDeleteBatchMediaItems(ids.first(), itemSet)
            }
            "edit" -> {
                val newText = json?.optString("text", "")?.trim().orEmpty()
                if (newText.isBlank() || newText.length > 4000) {
                    writeJsonResponse(out, 400, JSONObject().put("error", "Invalid edited text"))
                    return
                }
                onEditChatMessage(ids.first(), newText)
            }
            else -> {
                writeJsonResponse(out, 400, JSONObject().put("error", "Unknown action"))
                return
            }
        }
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun handleGetCallLogs(out: OutputStream) {
        val isAr = isArabicProvider()
        val callRows = runBlocking(Dispatchers.IO) {
            db.chatDao().getAllMessages()
                .filter { it.msgType.equals("CALL", ignoreCase = true) }
                .sortedByDescending { it.createdAt }
                .take(120)
        }
        writeJsonResponse(out, 200, JSONObject().put("callLogs", buildCallLogsJson(callRows, isAr)))
    }

    private fun buildCallStateJson(): JSONObject {
        val c = callStateProvider()
        return JSONObject()
            .put("partnerOnline", isPartnerOnlineProvider())
            .put("status", c.status)
            .put("isVideoCall", c.isVideoCall)
            .put("isLocalVideoEnabled", c.isLocalVideoEnabled)
            .put("isRemoteVideoEnabled", c.isRemoteVideoEnabled)
            .put("isScreenSharing", c.isScreenSharing)
            .put("isFrontCamera", c.isFrontCamera)
            .put("isMuted", c.isMuted)
            .put("isSpeakerOn", c.isSpeakerOn)
            .put("isRingbackActive", c.isRingbackActive)
            .put("callStartedAtMs", c.callStartedAtMs)
            .put("serverNowMs", System.currentTimeMillis())
            .put("lastOfflineAtMs", c.lastOfflineAtMs)
            .put("lastEndedAtMs", c.lastEndedAtMs)
    }

    private fun handleGetCallState(out: OutputStream) {
        writeJsonResponse(out, 200, buildCallStateJson())
    }

    private fun handleGetCallMediaIn(req: ParsedHttpRequest, out: OutputStream) {
        val afterAudioSeq = req.query["afterAudioSeq"]?.toLongOrNull() ?: 0L
        val afterVideoSeq = req.query["afterVideoSeq"]?.toLongOrNull() ?: 0L
        val snap = webIncomingMediaProvider(afterAudioSeq, afterVideoSeq)
        val audioArr = JSONArray()
        for (frame in snap.audioFramesBase64) {
            audioArr.put(frame)
        }
        val stateJson = buildCallStateJson()
        stateJson.put("audioSeq", snap.audioSeq)
            .put("audioFrames", audioArr)
            .put("videoSeq", snap.videoSeq)
            .put("videoFrame", snap.videoFrameBase64)
        writeJsonResponse(out, 200, stateJson)
    }

    private fun handlePostCallStart(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull() ?: JSONObject()
        val withVideo = json.optBoolean("withVideo", false)
        onStartCallFromWeb(withVideo)
        writeJsonResponse(out, 200, buildCallStateJson())
    }

    private fun handlePostCallAnswer(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull() ?: JSONObject()
        val withVideo = json.optBoolean("withVideo", callStateProvider().isVideoCall)
        onAnswerCallFromWeb(withVideo)
        writeJsonResponse(out, 200, buildCallStateJson())
    }

    private fun handlePostCallScreenShare(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull() ?: JSONObject()
        val active = json.optBoolean("active", false)
        onSetCallScreenShareFromWeb(active)
        writeJsonResponse(out, 200, buildCallStateJson())
    }

    private fun handlePostCallAudioOut(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        if (json == null) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Invalid JSON"))
            return
        }
        val pcmBase64 = json.optString("pcmBase64", "")
        val seq = json.optLong("seq", 0L)
        if (pcmBase64.isNotBlank() && pcmBase64.length <= 24_000) {
            onWebOutgoingAudio(pcmBase64, seq)
        }
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun handlePostCallVideoOut(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        if (json == null) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Invalid JSON"))
            return
        }
        val b64 = json.optString("jpegBase64", "")
        val seq = json.optLong("seq", 0L)
        if (b64.isNotBlank() && b64.length <= 600_000) {
            val bytes = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
            if (bytes != null && bytes.isNotEmpty() && bytes.size <= 450_000) {
                onWebOutgoingVideo(bytes, seq)
            }
        }
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun handlePostCallLogsDelete(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val ids = ArrayList<String>()
        val singleId = json?.optString("id", "")?.trim().orEmpty()
        if (singleId.isNotBlank()) ids.add(singleId)
        val arr = json?.optJSONArray("ids")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotBlank() && !ids.contains(item)) ids.add(item)
            }
        }
        if (ids.isEmpty()) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Missing id"))
            return
        }
        onDeleteCallLogs(ids)
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun handlePostMemoryUpload(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val rawName = json?.optString("fileName", "memory.jpg").orEmpty()
        val mime = json?.optString("mimeType", "").orEmpty().lowercase(Locale.US)
        val albumName = json?.optString("albumName", "")?.trim().orEmpty()
        val caption = json?.optString("caption", "")?.trim().orEmpty().take(300)
        val storyDateStr = json?.optString("storyDate", "")?.trim().orEmpty()
        val rawEpoch = json?.optLong("storyEpochDay", 0L) ?: 0L
        val storyEpochDay = when {
            rawEpoch > 0L -> rawEpoch
            storyDateStr.isNotBlank() -> parseYmdOrToday(storyDateStr)
            else -> EpochDayUtils.localTodayEpochDay()
        }
        val b64Raw = json?.optString("base64", "").orEmpty().substringAfter("base64,", json?.optString("base64", "").orEmpty())
        val bytes = runCatching { Base64.decode(b64Raw, Base64.DEFAULT) }.getOrNull()
        if (bytes == null || bytes.isEmpty() || bytes.size > 10 * 1024 * 1024) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Invalid media payload"))
            return
        }
        val isVideo = mime.startsWith("video/") || rawName.endsWith(".mp4", true) || rawName.endsWith(".webm", true)
        val ext = if (isVideo) "mp4" else "jpg"
        val mediaDir = File(context.filesDir, "media").apply { mkdirs() }
        val destFile = File(mediaDir, "web_mem_${UUID.randomUUID()}.$ext")
        if (!destFile.canonicalPath.startsWith(mediaDir.canonicalPath + File.separator)) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Invalid destination"))
            return
        }
        destFile.writeBytes(bytes)
        onAddMemoryWithDate(destFile.absolutePath, isVideo, albumName, caption, storyEpochDay)
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun handlePostMemoryEdit(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull() ?: run {
            writeJsonResponse(out, 400, JSONObject().put("error", "Invalid payload"))
            return
        }
        val id = json.optString("id", "").trim()
        if (id.isBlank()) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Missing id"))
            return
        }
        val existing = runBlocking(Dispatchers.IO) {
            db.memoryPhotoDao().getAllMemories().firstOrNull { it.id == id }
        }
        if (existing == null) {
            writeJsonResponse(out, 404, JSONObject().put("error", "Memory not found"))
            return
        }
        val caption = if (json.has("caption")) json.optString("caption", "").trim().take(300) else existing.caption
        val requestedAlbum = json.optString("albumName", "").trim()
        val preservedAlbum = requestedAlbum.ifBlank { existing.albumName }
        val storyDateStr = json.optString("storyDate", "").trim()
        val rawEpoch = json.optLong("storyEpochDay", 0L)
        val epochDay = when {
            rawEpoch > 0L -> rawEpoch
            storyDateStr.isNotBlank() -> parseYmdOrToday(storyDateStr)
            else -> existing.storyDateEpochDay
        }
        val rawB64 = json.optString("base64", "")
        var editedPath: String? = null
        if (rawB64.isNotBlank()) {
            val b64 = rawB64.substringAfter("base64,", rawB64)
            val bytes = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
            if (bytes == null || bytes.isEmpty() || bytes.size > 10 * 1024 * 1024) {
                writeJsonResponse(out, 400, JSONObject().put("error", "Invalid edited image"))
                return
            }
            val mediaDir = File(context.filesDir, "media").apply { mkdirs() }
            val destFile = File(mediaDir, "web_mem_edit_${UUID.randomUUID()}.jpg")
            if (!destFile.canonicalPath.startsWith(mediaDir.canonicalPath + File.separator)) {
                writeJsonResponse(out, 400, JSONObject().put("error", "Invalid destination"))
                return
            }
            destFile.writeBytes(bytes)
            editedPath = destFile.absolutePath
        }
        onUpdateMemoryMetaWithImage(id, caption, preservedAlbum, epochDay, editedPath)
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun extractIdsFromJson(json: JSONObject?): List<String> {
        val ids = ArrayList<String>()
        val singleId = json?.optString("id", "")?.trim().orEmpty()
        if (singleId.isNotBlank()) ids.add(singleId)
        val arr = json?.optJSONArray("ids")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotBlank() && !ids.contains(item)) ids.add(item)
            }
        }
        return ids
    }

    private fun handlePostMemoryAction(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val action = json?.optString("action", "").orEmpty()
        val ids = extractIdsFromJson(json)
        if (ids.isEmpty()) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Missing id"))
            return
        }
        when (action) {
            "favorite" -> ids.forEach { onToggleMemoryFavorite(it) }
            "set_favorite" -> {
                val fav = json?.optBoolean("favorite", true) ?: true
                onSetMemoriesFavorite(ids, fav)
            }
            "assign_album" -> {
                val albumName = json?.optString("albumName", "")?.trim().orEmpty().take(80)
                if (albumName.isBlank()) {
                    writeJsonResponse(out, 400, JSONObject().put("error", "Album name required"))
                    return
                }
                onAssignMemoriesToAlbum(ids, albumName)
            }
            "remove_from_album" -> onRemoveMemoriesFromAlbum(ids)
            "comment" -> {
                val caption = json?.optString("caption", "")?.trim().orEmpty().take(300)
                onUpdateMemoriesCaption(ids, caption)
            }
            "delete" -> onDeleteMemories(ids)
            else -> {
                writeJsonResponse(out, 400, JSONObject().put("error", "Unknown action"))
                return
            }
        }
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun handlePostAlbumSave(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val name = json?.optString("name", "")?.trim().orEmpty()
        val coverMemoryId = json?.optString("coverMemoryId", "")?.takeIf { it.isNotBlank() }
        if (name.isBlank()) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Album name required"))
            return
        }
        onCreateAlbumSimple(name.take(80), coverMemoryId)
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun handlePostAlbumDelete(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val ids = extractIdsFromJson(json)
        if (ids.isEmpty()) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Missing id"))
            return
        }
        onDeleteAlbumsByIds(ids)
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun handlePostNote(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val id = json?.optString("id", "")?.takeIf { it.isNotBlank() }
        val title = json?.optString("title", "")?.trim().orEmpty()
        val content = json?.optString("content", "")?.trim().orEmpty()
        val mode = if (json?.optString("mode") == "ALONE") "ALONE" else "TOGETHER"
        val isDraft = json?.optBoolean("isDraft", false) ?: false
        if (title.isBlank() && content.isBlank()) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Empty note"))
            return
        }
        onSaveNoteFull(id, title.take(120), content.take(4000), mode, isDraft)
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun handlePostNoteAction(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val action = json?.optString("action", "").orEmpty()
        val ids = extractIdsFromJson(json)
        if (ids.isEmpty()) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Missing id"))
            return
        }
        when (action) {
            "favorite" -> ids.forEach { onToggleNoteFavorite(it) }
            "delete" -> onDeleteNotes(ids)
            else -> {
                writeJsonResponse(out, 400, JSONObject().put("error", "Unknown action"))
                return
            }
        }
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun handlePostCalendar(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val kind = if (json?.optString("kind") == "SPECIAL_DAY") "SPECIAL_DAY" else "EVENT"
        val title = json?.optString("title", "")?.trim().orEmpty()
        val notes = json?.optString("notes", "")?.trim().orEmpty()
        val dateStr = json?.optString("date", "")?.trim().orEmpty()
        val timeStr = json?.optString("time", "18:00")?.trim().orEmpty()
        val countFromDayOne = json?.optBoolean("countFromDayOne", true) ?: true
        val repeatAnnually = json?.optBoolean("repeatAnnually", false) ?: false
        val showOnHome = json?.optBoolean("showOnHome", false) ?: false
        if (title.isBlank()) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Missing title"))
            return
        }
        val epochDay = parseYmdOrToday(dateStr)
        val timeMinutes = parseHmOrDefault(timeStr)
        onSaveCalendarItemFull(
            kind,
            title.take(120),
            notes.take(1000),
            epochDay,
            timeMinutes,
            countFromDayOne,
            repeatAnnually,
            showOnHome
        )
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun handlePostCalendarDelete(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val id = json?.optString("id", "").orEmpty()
        if (id.isBlank()) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Missing id"))
            return
        }
        onDeleteCalendarItem(id)
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun handlePostLetterSend(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val title = json?.optString("title", "")?.trim().orEmpty()
        val body = json?.optString("body", "")?.trim().orEmpty()
        val stationeryId = json?.optString("stationeryId", "rose_parchment")?.ifBlank { "rose_parchment" } ?: "rose_parchment"
        val musicTrackId = json?.optString("musicTrackId", "moonlight")?.ifBlank { "moonlight" } ?: "moonlight"
        val delayHours = json?.optInt("delayHours", 0)?.coerceAtLeast(0) ?: 0
        if (title.isBlank() || body.isBlank()) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Title and body required"))
            return
        }
        val withMusic = onSendLoveLetterWithMusic
        if (withMusic != null) {
            withMusic(title.take(120), body.take(6000), stationeryId, musicTrackId, delayHours)
        } else {
            onSendLoveLetter(title.take(120), body.take(6000), stationeryId, delayHours)
        }
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun handlePostLetterOpen(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val id = json?.optString("id", "").orEmpty()
        if (id.isBlank()) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Missing id"))
            return
        }
        onMarkLetterOpened(id)
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun handlePostLetterDelete(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val ids = extractIdsFromJson(json)
        if (ids.isEmpty()) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Missing id"))
            return
        }
        onDeleteLoveLetters(ids)
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun handlePostNotificationsDelete(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val ids = extractIdsFromJson(json)
        if (ids.isEmpty()) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Missing id"))
            return
        }
        onDeleteNotifications(ids)
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun handlePostHomeCoverDelete(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val ids = extractIdsFromJson(json)
        if (ids.isEmpty()) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Missing id"))
            return
        }
        ids.forEach { onRemoveHomeCover(it) }
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun handlePostWebSessionRevoke(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val revokeAll = json?.optBoolean("all", false) ?: false
        if (revokeAll) {
            revokeAllSessionsAndPending()
            writeJsonResponse(out, 200, JSONObject().put("ok", true))
            return
        }
        val tokenHash = json?.optString("tokenHash", "")?.trim().orEmpty()
        val devId = json?.optString("id", "")?.trim().orEmpty()
        if (tokenHash.isNotBlank()) {
            revokeTokenHash(tokenHash)
        } else if (devId.isNotBlank()) {
            runBlocking(Dispatchers.IO) { prefs.removeTrustedWebDevice(devId) }
        } else {
            writeJsonResponse(out, 400, JSONObject().put("error", "Missing target"))
            return
        }
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun handlePostCalendarPin(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val id = json?.optString("id", "")?.trim().orEmpty()
        if (id.isBlank()) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Missing id"))
            return
        }
        onPinSpecialDay(id)
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun handlePostHolidayToggle(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val code = json?.optString("countryCode", "")?.trim()?.uppercase(Locale.US).orEmpty()
        if (HolidayCatalog.availableCountries.none { it.code == code }) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Unknown countryCode"))
            return
        }
        onToggleHolidayCountry(code)
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun handleGetHolidaysForYear(req: ParsedHttpRequest, out: OutputStream) {
        val curYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
        val year = req.query["year"]?.toIntOrNull()?.coerceIn(1950, 2100) ?: curYear
        val isAr = isArabicProvider()
        val todayEpoch = EpochDayUtils.localTodayEpochDay()
        val arr = JSONArray()
        for (h in HolidayCatalog.holidaysForYear(year, setOf("EG"))) {
            val iso = EpochDayUtils.formatEpochDayUtc(h.epochDay, "yyyy-MM-dd", Locale.US)
            arr.put(
                JSONObject()
                    .put("countryCode", h.countryCode)
                    .put("title", if (isAr) h.titleAr else h.titleEn)
                    .put("dateText", EpochDayUtils.formatEpochDayUtc(h.epochDay))
                    .put("isoDate", iso)
                    .put("year", year)
                    .put("isToday", h.epochDay == todayEpoch)
            )
        }
        writeJsonResponse(out, 200, JSONObject().put("year", year).put("holidays", arr))
    }

    private fun handlePostProfileUpdate(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull() ?: run {
            writeJsonResponse(out, 400, JSONObject().put("error", "Bad JSON"))
            return
        }
        fun optNullable(key: String): String? =
            if (json.has(key) && !json.isNull(key)) json.optString(key).trim() else null

        val isFullModalEdit = json.optBoolean("fullProfileEdit", false)
        if (isFullModalEdit) {
            val clearBirthday = json.optBoolean("clearBirthday", false)
            val bdayEpoch = if (json.has("birthdayEpochDay") && !json.isNull("birthdayEpochDay")) {
                json.optLong("birthdayEpochDay")
            } else null
            val parsedLinks: List<SocialLinkItem>? = if (json.has("socialLinks") && !json.isNull("socialLinks")) {
                val arr = json.optJSONArray("socialLinks")
                if (arr != null) {
                    buildList {
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            val platform = o.optString("platform").trim().take(40)
                            val handle = o.optString("handleOrUrl").trim().take(200)
                            if (handle.isNotBlank()) {
                                add(
                                    SocialLinkItem(
                                        id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                                        platform = platform.ifBlank { "Link" },
                                        handleOrUrl = handle
                                    )
                                )
                            }
                        }
                    }
                } else null
            } else null
            val avatarB64 = optNullable("avatarBase64")
            onUpdateFullProfileWeb(
                optNullable("displayName")?.take(60),
                optNullable("nickname")?.take(40),
                optNullable("statusEmoji")?.take(24),
                optNullable("statusMessage")?.take(140),
                optNullable("gender")?.take(20),
                bdayEpoch,
                clearBirthday,
                optNullable("governorate")?.take(60),
                optNullable("city")?.take(60),
                parsedLinks,
                avatarB64
            )
        } else {
            onUpdateQuickProfile(
                optNullable("displayName")?.take(60),
                optNullable("nickname")?.take(40),
                optNullable("mood")?.take(30),
                optNullable("statusMessage")?.take(140),
                optNullable("statusEmoji")?.take(24),
                optNullable("weather")?.take(30),
                optNullable("governorate")?.take(60),
                optNullable("city")?.take(60),
                optNullable("themeMode")?.take(20),
                optNullable("languageMode")?.take(20)
            )
            val gender = optNullable("gender")?.take(20)
            val partnerNick = optNullable("partnerCustomNickname")?.take(40)
            if (gender != null || partnerNick != null) {
                onUpdateExtendedProfile(gender, partnerNick)
            }
        }
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun handlePostAlertSettingsUpdate(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull() ?: run {
            writeJsonResponse(out, 400, JSONObject().put("error", "Bad JSON"))
            return
        }
        val current = runBlocking(Dispatchers.IO) { prefs.settingsFlow.first() }
        val notifyChat = if (json.has("notifyChat")) json.optBoolean("notifyChat", current.notifyChat) else current.notifyChat
        val notifyCalls = if (json.has("notifyCalls")) json.optBoolean("notifyCalls", current.notifyCalls) else current.notifyCalls
        val notifyCal = if (json.has("notifyCalendar")) json.optBoolean("notifyCalendar", current.notifyCalendar) else current.notifyCalendar
        val notifyHeart = if (json.has("notifyHeartPulse")) json.optBoolean("notifyHeartPulse", current.notifyHeartPulse) else current.notifyHeartPulse
        val loginAlert = if (json.has("loginAlertEnabled")) json.optBoolean("loginAlertEnabled", current.loginAlertEnabled) else current.loginAlertEnabled
        val previewDay = if (json.has("previewDayCountInNotif")) json.optBoolean("previewDayCountInNotif", current.previewDayCountInNotif) else current.previewDayCountInNotif
        val tempUnitRaw = json.optString("temperatureUnit", current.temperatureUnit).uppercase(Locale.US)
        val tempUnit = if (tempUnitRaw == "F") "F" else "C"
        onUpdateAlertSettings(notifyChat, notifyCalls, notifyCal, notifyHeart, loginAlert, previewDay, tempUnit)
        if (json.has("soundEffectsEnabled")) {
            onUpdateSoundEffects(json.optBoolean("soundEffectsEnabled", current.soundEffectsEnabled))
        }
        if (json.has("appMusicEnabled") || json.has("appMusicTrack")) {
            val nextEnabled = if (json.has("appMusicEnabled")) json.optBoolean("appMusicEnabled", current.appMusicEnabled) else null
            val nextTrack = if (json.has("appMusicTrack")) json.optString("appMusicTrack", current.appMusicTrack).takeIf { it.isNotBlank() } else null
            onUpdateAppMusic(nextEnabled, nextTrack)
        }
        if (json.has("stickerSuggestionsEnabled")) {
            onUpdateStickerSuggestions(json.optBoolean("stickerSuggestionsEnabled", current.stickerSuggestionsEnabled))
        }
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun parseYmdOrToday(ymd: String): Long {
        val parts = ymd.split("-")
        if (parts.size == 3) {
            val y = parts[0].toIntOrNull()
            val m = parts[1].toIntOrNull()
            val d = parts[2].toIntOrNull()
            if (y != null && m != null && d != null && m in 1..12 && d in 1..31) {
                return EpochDayUtils.ymdToEpochDay(y, m - 1, d)
            }
        }
        return EpochDayUtils.localTodayEpochDay()
    }

    private fun parseHmOrDefault(hm: String): Int {
        val parts = hm.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 18
        val m = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
        return h * 60 + m
    }

    private fun authenticateRequest(req: ParsedHttpRequest): String? {
        val auth = req.headers["authorization"] ?: return null
        if (!auth.startsWith("Bearer ", ignoreCase = true)) return null
        val rawToken = auth.substring(7).trim()
        return authenticateToken(rawToken, req.remoteIp, req.headers["user-agent"].orEmpty())
    }

    private fun authenticateToken(rawToken: String, remoteIp: String, rawUa: String): String? {
        if (rawToken.length < 32) return null
        val key = sha256Hex(rawToken)
        val now = System.currentTimeMillis()
        synchronized(stateLock) {
            pruneExpiredLocked(now)
            val s = sessions[key]
            if (s != null) {
                if (now > s.expiresAt) {
                    sessions.remove(key)
                    _activeSessionCount.value = sessions.size
                    return null
                }
                if (!MessageDigest.isEqual(s.tokenBytes, rawToken.toByteArray(Charsets.US_ASCII))) {
                    return null
                }
                s.expiresAt = now + SESSION_TTL_MS
                scope.launch(Dispatchers.IO) { prefs.touchTrustedWebDevice(key, now) }
                return key
            }
        }
        val persisted = runCatching {
            runBlocking(Dispatchers.IO) {
                prefs.settingsFlow.first().trustedWebDevices.firstOrNull { it.tokenHash == key }
            }
        }.getOrNull() ?: return null

        synchronized(stateLock) {
            sessions[key] = WebSessionState(
                tokenBytes = rawToken.toByteArray(Charsets.US_ASCII),
                clientIp = remoteIp.ifBlank { persisted.clientIp },
                browserLabel = sanitizeBrowserLabel(rawUa).ifBlank { persisted.browserName },
                deviceName = parseDeviceName(rawUa).ifBlank { persisted.deviceName },
                createdAt = persisted.pairedAt,
                expiresAt = now + SESSION_TTL_MS
            )
            _activeSessionCount.value = sessions.size
        }
        scope.launch(Dispatchers.IO) { prefs.touchTrustedWebDevice(key, now) }
        return key
    }

    private fun pruneExpiredLocked(now: Long) {
        pendingQueue.entries.removeIf { now - it.value.requestedAt > PENDING_TTL_MS }
        rejectedRequests.entries.removeIf { now > it.value }
        challenges.entries.removeIf { now > it.value.expiresAt }
        authorizedTokens.entries.removeIf { now > it.value.expiresAt }
        sessions.entries.removeIf { now > it.value.expiresAt }
        _activeChallenge.value?.let { ch ->
            if (!challenges.containsKey(ch.requestId)) {
                _activeChallenge.value = null
            }
        }
        _activeSessionCount.value = sessions.size
        _pendingApproval.value = pendingQueue.values.filter { !it.silent }.minByOrNull { it.requestedAt }
    }

    private fun sanitizeBrowserLabel(rawUa: String): String {
        val clean = rawUa.replace(Regex("[\\r\\n\\t<>]"), " ").trim()
        return when {
            clean.contains("Edg/", true) -> "Microsoft Edge"
            clean.contains("OPR/", true) || clean.contains("Opera", true) -> "Opera"
            clean.contains("Chrome/", true) -> "Google Chrome"
            clean.contains("Firefox/", true) -> "Mozilla Firefox"
            clean.contains("Safari/", true) -> "Safari"
            clean.isNotBlank() -> clean.take(40)
            else -> "Web Browser"
        }
    }

    private fun parseDeviceName(rawUa: String): String {
        val clean = rawUa.replace(Regex("[\\r\\n\\t<>]"), " ").trim()
        return when {
            clean.contains("Windows", true) -> "Windows PC"
            clean.contains("iPad", true) -> "iPad"
            clean.contains("iPhone", true) -> "iPhone"
            clean.contains("Macintosh", true) || clean.contains("Mac OS", true) -> "Mac"
            clean.contains("Android", true) -> "Android Device"
            clean.contains("CrOS", true) -> "Chromebook"
            clean.contains("Linux", true) -> "Linux PC"
            else -> "Desktop / Browser"
        }
    }

    private fun generate5DigitCode(): String = random.nextInt(100_000).toString().padStart(5, '0')

    private fun randomHex(numBytes: Int): String {
        val bytes = ByteArray(numBytes)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun sha256Hex(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun parseQueryString(q: String): Map<String, String> {
        if (q.isBlank()) return emptyMap()
        val map = LinkedHashMap<String, String>()
        for (pair in q.split("&")) {
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val k = runCatching { URLDecoder.decode(pair.substring(0, eq), "UTF-8") }.getOrDefault("")
                val v = runCatching { URLDecoder.decode(pair.substring(eq + 1), "UTF-8") }.getOrDefault("")
                if (k.isNotBlank()) map[k] = v
            }
        }
        return map
    }

    private fun writeHtmlResponse(out: OutputStream, status: Int, html: String) {
        writeBytesResponse(out, status, "text/html; charset=utf-8", html.toByteArray(Charsets.UTF_8))
    }

    private fun writeJsonResponse(out: OutputStream, status: Int, json: JSONObject) {
        writeBytesResponse(out, status, "application/json; charset=utf-8", json.toString().toByteArray(Charsets.UTF_8))
    }

    private fun handlePostBackupExport(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val password = json?.optString("password", "").orEmpty()
        if (password.length < 4) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Password must be at least 4 characters"))
            return
        }
        val bytes = onExportBackupFromWeb(password)
        if (bytes == null || bytes.isEmpty()) {
            writeJsonResponse(out, 500, JSONObject().put("error", "Failed to create encrypted backup"))
            return
        }
        writeBytesResponse(
            out = out,
            status = 200,
            contentType = "application/octet-stream",
            body = bytes,
            extraHeaders = mapOf("Content-Disposition" to "attachment; filename=\"Baynana.baynana\"")
        )
    }

    private fun handlePostBackupImport(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val password = json?.optString("password", "").orEmpty()
        val dataBase64 = json?.optString("dataBase64", "").orEmpty()
        if (password.length < 4 || dataBase64.isBlank()) {
            writeJsonResponse(out, 400, JSONObject().put("ok", false).put("error", "Missing backup file or password"))
            return
        }
        val bytes = runCatching { Base64.decode(dataBase64, Base64.DEFAULT) }.getOrNull()
        if (bytes == null || bytes.isEmpty()) {
            writeJsonResponse(out, 400, JSONObject().put("ok", false).put("error", "Invalid backup encoding"))
            return
        }
        val count = onImportBackupFromWeb(bytes, password)
        if (count < 0) {
            writeJsonResponse(out, 400, JSONObject().put("ok", false).put("error", "Invalid password or .baynana backup file"))
            return
        }
        writeJsonResponse(out, 200, JSONObject().put("ok", true).put("count", count))
    }

    private fun writeBytesResponse(
        out: OutputStream,
        status: Int,
        contentType: String,
        body: ByteArray,
        extraHeaders: Map<String, String> = emptyMap()
    ) {
        val statusText = when (status) {
            200 -> "OK"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            403 -> "Forbidden"
            404 -> "Not Found"
            413 -> "Payload Too Large"
            423 -> "Locked"
            else -> "Error"
        }
        val headers = buildString {
            append("HTTP/1.1 $status $statusText\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Connection: close\r\n")
            append("Cache-Control: no-store, no-cache, must-revalidate\r\n")
            append("Pragma: no-cache\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("X-Frame-Options: DENY\r\n")
            append("Referrer-Policy: no-referrer\r\n")
            extraHeaders.forEach { (k, v) ->
                append("$k: $v\r\n")
            }
            append(
                "Content-Security-Policy: default-src 'self'; script-src 'unsafe-inline'; " +
                    "style-src 'unsafe-inline'; img-src 'self' blob: data:; connect-src 'self'; " +
                    "media-src 'self' blob:; object-src 'none'; frame-ancestors 'none';\r\n"
            )
            append("\r\n")
        }
        out.write(headers.toByteArray(Charsets.US_ASCII))
        out.write(body)
        out.flush()
    }

    private fun buildWebPortalHtml(): String {
        val arabicDefault = isArabicProvider()
        val langAttr = if (arabicDefault) "ar" else "en"
        val dirAttr = if (arabicDefault) "rtl" else "ltr"
        val initialTitle = if (arabicDefault) "بيننا" else "Baynana"
        val backLabel = if (arabicDefault) "← موقع بيننا" else "← Baynana site"
        return """<!DOCTYPE html>
<html lang="$langAttr" dir="$dirAttr">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>$initialTitle</title>
<link rel="icon" type="image/svg+xml" href="/logo.svg">
<link rel="alternate icon" href="/favicon.ico">
<style>
  :root {
    --bg: #FFF9F5;
    --surface: #FFFFFF;
    --surface-var: #FCECEF;
    --primary: #C84B6E;
    --primary-dark: #9B2E4E;
    --text: #2D1F24;
    --muted: #6E5860;
    --border: #EED5DC;
    --online: #22C55E;
    --offline: #FFFFFF;
    --me-bubble: #FADCE3;
  }
  body.theme-dark {
    --bg: #181114;
    --surface: #24191D;
    --surface-var: #38242C;
    --primary: #F28BA8;
    --primary-dark: #FFC2D1;
    --text: #FAF1F3;
    --muted: #CBB3BA;
    --border: #4A303A;
    --me-bubble: #5B2B3C;
  }
  body.theme-burgundy {
    --bg: #1E0D14;
    --surface: #2B131C;
    --surface-var: #451F2D;
    --primary: #F2A0B2;
    --primary-dark: #FAD7DF;
    --text: #FCEEF2;
    --muted: #DFBDC6;
    --border: #6E2D3E;
    --me-bubble: #6E2D3E;
  }
  .zodiac-inline { display: inline-flex; align-items: center; gap: 6px; vertical-align: middle; }
  .zodiac-inline img { width: 22px; height: 22px; border-radius: 6px; object-fit: contain; flex-shrink: 0; }
  * { box-sizing: border-box; font-family: system-ui, -apple-system, 'Segoe UI', Roboto, sans-serif; }
  body { margin: 0; background: var(--bg); color: var(--text); min-height: 100vh; transition: background .2s, color .2s; }
  .center-wrap { min-height: 100vh; display: flex; align-items: center; justify-content: center; padding: 20px; }
  .card { background: var(--surface); border: 1px solid var(--border); border-radius: 24px; padding: 20px; box-shadow: 0 10px 30px rgba(200,75,110,0.08); }
  .auth-card { max-width: 480px; width: 100%; text-align: center; }
  .badge-circle { width: 84px; height: 84px; border-radius: 50%; overflow: visible; display: flex; align-items: center; justify-content: center; margin: 0 auto 14px; background: radial-gradient(circle, rgba(244,114,182,0.22) 0%, transparent 72%); }
  .auth-hearts-svg { width: 82px; height: 82px; display: block; filter: drop-shadow(0 8px 18px rgba(200,75,110,0.28)); }
  .brand-logo { width: 42px; height: 42px; flex-shrink: 0; display: inline-flex; align-items: center; justify-content: center; }
  .intro-pills { display: flex; gap: 6px; flex-wrap: wrap; justify-content: center; margin: 10px 0 14px; }
  .intro-chip { background: var(--surface-var); color: var(--primary-dark); padding: 4px 10px; border-radius: 999px; font-size: 12px; font-weight: 600; }
  .qr-box { margin: 12px auto; padding: 12px; background: #FFFDFC; border: 1.5px solid var(--border); border-radius: 18px; display: inline-flex; flex-direction: column; align-items: center; gap: 8px; }
  .qr-box img { width: 176px; height: 176px; display: block; border-radius: 8px; }
  h1, h2, h3, h4 { margin: 0 0 8px; color: var(--primary-dark); }
  p { margin: 4px 0 10px; color: var(--muted); line-height: 1.45; }
  .pin-input { width: 100%; max-width: 240px; font-size: 28px; letter-spacing: 8px; text-align: center; padding: 12px; border-radius: 16px; border: 2px solid var(--border); outline: none; margin: 10px auto; display: block; background: var(--bg); color: var(--text); }
  .pin-input:focus { border-color: var(--primary); }
  .btn { background: var(--primary); color: #fff; border: none; border-radius: 999px; padding: 10px 18px; font-size: 14px; font-weight: 700; cursor: pointer; display: inline-flex; align-items: center; justify-content: center; gap: 6px; line-height: 1.25; transition: transform .12s, opacity .15s; }
  .btn:hover { opacity: 0.92; }
  .btn:disabled { opacity: 0.55; cursor: not-allowed; }
  .btn-outline { background: transparent; color: var(--primary); border: 1.5px solid var(--primary); border-radius: 999px; padding: 8px 14px; font-size: 13px; font-weight: 600; cursor: pointer; display: inline-flex; align-items: center; justify-content: center; gap: 6px; line-height: 1.25; transition: background .15s; }
  .btn-outline:hover { background: var(--surface-var); }
  .btn-cancel-pill { background: transparent; color: var(--text); border: 1.5px solid var(--border); border-radius: 999px; padding: 10px 20px; min-height: 44px; font-size: 13px; font-weight: 700; cursor: pointer; display: inline-flex; align-items: center; justify-content: center; gap: 6px; line-height: 1.25; transition: background .15s, border-color .15s; }
  .btn-cancel-pill:hover { background: var(--surface-var); border-color: var(--primary); }
  .btn-danger-pill { background: #DC2626; color: #fff; border: none; border-radius: 999px; padding: 10px 20px; min-height: 44px; font-size: 13px; font-weight: 700; cursor: pointer; display: inline-flex; align-items: center; justify-content: center; gap: 6px; }
  .btn-danger-pill:hover { opacity: 0.92; }
  .btn-sm { padding: 6px 12px; font-size: 12px; min-height: 36px; border-radius: 999px; }
  .modal-footer-spaced { display: flex; align-items: center; justify-content: flex-end; gap: 12px; flex-wrap: wrap; margin-top: 14px; }
  .err { color: #EF4444; font-size: 14px; margin-top: 8px; font-weight: 600; }
  .hidden { display: none !important; }
  .shell { max-width: 1040px; margin: 0 auto; padding: 14px; }
  .topbar { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; margin-bottom: 14px; }
  .couple-pill { display: flex; align-items: center; gap: 10px; }
  .avatar { width: 48px; height: 48px; border-radius: 50%; object-fit: cover; border: 3px solid #F472B6; background: var(--surface-var); cursor: pointer; transition: transform .15s; }
  .avatar:hover { transform: scale(1.06); }
  .avatar.partner-ring-online { border: 3px solid var(--online); }
  .avatar.partner-ring-offline { border: 3px solid #F472B6; }
  .workspace { display: block; }
  .tabs { display: flex; gap: 7px; flex-wrap: wrap; margin-bottom: 14px; align-items: center; }
  .tab-btn { background: var(--surface); border: 1.5px solid var(--border); color: var(--text); padding: 9px 14px; border-radius: 999px; font-weight: 700; cursor: pointer; font-size: 13px; display: inline-flex; align-items: center; justify-content: center; gap: 6px; line-height: 1.25; vertical-align: middle; min-height: 40px; transition: all .15s; }
  .tab-btn::before { content: '♥'; font-size: 11px; color: var(--muted); opacity: 0.55; }
  .tab-btn.active { background: var(--primary); color: #fff; border-color: var(--primary); box-shadow: 0 4px 14px rgba(200,75,110,0.28); }
  .tab-btn.active::before { color: #fff; opacity: 1; }
  .main-pane { min-width: 0; position: relative; overflow-x: hidden; }
  @keyframes slideInLtoR { from { opacity: 0; transform: translateX(-28px); } to { opacity: 1; transform: translateX(0); } }
  @keyframes slideInRtoL { from { opacity: 0; transform: translateX(28px); } to { opacity: 1; transform: translateX(0); } }
  .anim-slide-forward { animation: slideInLtoR 0.22s cubic-bezier(0.22, 1, 0.36, 1); }
  .anim-slide-back { animation: slideInRtoL 0.22s cubic-bezier(0.22, 1, 0.36, 1); }
  .home-empty-wrap { display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 12px; padding: 18px 10px 8px; text-align: center; }
  .home-empty-hearts { width: 92px; height: 74px; display: block; animation: pulseBeat 3.2s infinite ease-in-out; }
  .floating-hearts-layer { position: absolute; inset: 0; pointer-events: none; overflow: hidden; z-index: 4; }
  .fheart { position: absolute; bottom: -40px; color: #F472B6; opacity: 0; animation: slowHeartFloat 8.5s linear infinite; user-select: none; }
  @keyframes slowHeartFloat {
    0% { transform: translateY(0) scale(0.75) rotate(-8deg); opacity: 0; }
    15% { opacity: 0.72; }
    80% { opacity: 0.58; }
    100% { transform: translateY(-640px) scale(1.18) rotate(10deg); opacity: 0; }
  }
  @keyframes pulseBeat {
    0%, 100% { transform: scale(0.92); opacity: 0.85; }
    50% { transform: scale(1.06); opacity: 1; }
  }
  .seen-hearts { display: inline-flex; align-items: center; margin-inline-start: 5px; user-select: none; line-height: 1; vertical-align: middle; }
  .seen-hearts svg { display: block; }
  .seen-hearts.read { color: #EC4899; }
  .seen-hearts.sent { color: #9CA3AF; }
  .typing-bubble { align-self: flex-start; background: var(--surface); border: 1.5px solid #F472B6; border-radius: 18px; padding: 8px 14px; display: inline-flex; align-items: center; gap: 6px; font-size: 13px; font-weight: 700; color: var(--primary-dark); }
  .typing-heart { display: inline-block; animation: pulseBeat 1.1s infinite ease-in-out; }
  .msg-revealed-dt { font-size: 11px; font-weight: 700; color: var(--primary-dark); background: var(--surface-var); border-radius: 999px; padding: 3px 10px; margin-top: 6px; display: inline-block; }
  .batch-preview-grid { display: grid; grid-template-columns: repeat(2, minmax(96px, 130px)); gap: 6px; margin-top: 4px; cursor: pointer; }
  .batch-preview-tile { position: relative; border-radius: 12px; overflow: hidden; height: 108px; background: #140B0E; border: 1px solid var(--border); }
  .batch-preview-tile img, .batch-preview-tile video { width: 100%; height: 100%; object-fit: cover; display: block; }
  .batch-more-overlay { position: absolute; inset: 0; background: rgba(15,8,12,0.62); color: #fff; font-weight: 800; font-size: 18px; display: flex; align-items: center; justify-content: center; }
  .batch-vid-tag { position: absolute; top: 6px; left: 6px; background: rgba(15,8,12,0.75); color: #fff; border-radius: 999px; padding: 2px 7px; font-size: 11px; }
  .video-thumb-wrap { position: relative; border-radius: 14px; overflow: hidden; background: #140B0E; cursor: pointer; border: 1px solid var(--border); }
  .video-thumb-wrap video { width: 100%; height: 100%; object-fit: cover; display: block; pointer-events: none; }
  .video-play-badge { position: absolute; top: 50%; left: 50%; transform: translate(-50%, -50%); width: 48px; height: 48px; border-radius: 50%; background: rgba(200,75,110,0.88); color: #fff; border: 2px solid rgba(255,255,255,0.8); font-size: 19px; display: flex; align-items: center; justify-content: center; pointer-events: none; box-shadow: 0 4px 14px rgba(0,0,0,0.4); }
  .sel-bar { padding: 10px 14px; margin-bottom: 10px; background: var(--surface-var); border-radius: 18px; border: 1px solid var(--border); display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
  .sel-card { position: relative; transition: outline .12s, transform .12s; }
  .sel-card.selected { outline: 2.5px solid var(--primary); }
  .sel-badge { position: absolute; top: 10px; inset-inline-end: 10px; width: 26px; height: 26px; border-radius: 50%; background: rgba(20,11,14,0.55); color: #fff; font-size: 14px; font-weight: 800; display: flex; align-items: center; justify-content: center; border: 2px solid #fff; z-index: 3; }
  .sel-card.selected .sel-badge { background: var(--primary); }
  .web-modal-backdrop { position: fixed; inset: 0; background: rgba(15, 8, 12, 0.78); display: flex; align-items: center; justify-content: center; padding: 16px; z-index: 1050; }
  .web-modal-backdrop.top-modal { z-index: 1180; }
  .web-modal-backdrop.confirm-modal { z-index: 1300; }
  .web-modal-card { background: var(--surface); border: 1.5px solid var(--border); border-radius: 26px; padding: 20px; width: 100%; max-width: 640px; max-height: 90vh; overflow-y: auto; box-shadow: 0 20px 50px rgba(0,0,0,0.38); }
  .profile-popup-avatar { width: 96px; height: 96px; border-radius: 50%; object-fit: cover; border: 3.5px solid #F472B6; margin: 0 auto 10px; display: block; cursor: zoom-in; background: var(--surface-var); }
  .profile-popup-avatar.online { border-color: var(--online); }
  .editor-canvas-wrap { position: relative; background: #140B0E; border-radius: 18px; overflow: hidden; display: flex; align-items: center; justify-content: center; touch-action: none; min-height: 260px; max-height: 54vh; margin: 10px 0; border: 1px solid var(--border); }
  .editor-canvas-wrap canvas { max-width: 100%; max-height: 54vh; touch-action: none; display: block; }
  .editor-toolbar-slot { min-height: 52px; display: flex; align-items: center; justify-content: center; margin-bottom: 8px; }
  .btn-editor-pill { background: var(--surface); color: var(--primary-dark); border: 1.5px solid var(--primary); border-radius: 999px; padding: 8px 14px; min-height: 40px; font-size: 12px; font-weight: 700; cursor: pointer; display: inline-flex; align-items: center; gap: 5px; transition: background .15s; }
  .btn-editor-pill.active { background: var(--primary); color: #fff; }
  .editor-trash-zone { width: 100%; max-width: 340px; padding: 12px 20px; border-radius: 999px; border: 2px dashed #EF4444; background: rgba(239,68,68,0.12); color: #EF4444; font-weight: 800; font-size: 14px; text-align: center; transition: transform .15s, background .15s, color .15s; }
  .editor-trash-zone.active { background: #DC2626; color: #fff; border-color: #DC2626; transform: scale(1.06); }
  .settings-pill-btn { width: 100%; min-height: 52px; border-radius: 999px; padding: 12px 18px; background: var(--surface); border: 1.5px solid var(--border); color: var(--text); font-size: 14px; font-weight: 700; cursor: pointer; display: flex; align-items: center; justify-content: space-between; gap: 10px; transition: background .15s, border-color .15s; }
  .settings-pill-btn:hover { background: var(--surface-var); border-color: var(--primary); }
  .settings-pill-btn.primary { background: var(--primary); color: #fff; border-color: var(--primary); justify-content: center; }
  .settings-radio-pill { width: 100%; min-height: 48px; border-radius: 999px; padding: 10px 18px; background: var(--surface); border: 1.5px solid var(--border); color: var(--text); font-size: 14px; font-weight: 700; cursor: pointer; display: flex; align-items: center; justify-content: space-between; }
  .settings-radio-pill.selected { background: var(--surface-var); border-color: var(--primary); color: var(--primary-dark); }
  .settings-switch-pill { width: 100%; min-height: 48px; border-radius: 999px; padding: 10px 18px; background: var(--surface); border: 1.5px solid var(--border); display: flex; align-items: center; justify-content: space-between; gap: 10px; font-size: 14px; font-weight: 600; cursor: pointer; }
  .settings-topbar { display: flex; align-items: center; gap: 12px; margin-bottom: 12px; }
  .composer-thumb-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(126px, 1fr)); gap: 10px; margin: 10px 0; }
  .composer-thumb-card { position: relative; border: 1.5px solid var(--border); border-radius: 14px; overflow: hidden; background: var(--bg); padding: 6px; display: flex; flex-direction: column; gap: 6px; }
  .composer-thumb-card img, .composer-thumb-card video { width: 100%; height: 104px; object-fit: cover; border-radius: 10px; }
  .batch-modal-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(180px, 1fr)); gap: 10px; margin-top: 10px; }
  .batch-modal-item { position: relative; border: 2px solid var(--border); border-radius: 16px; overflow: hidden; background: #140B0E; cursor: pointer; }
  .batch-modal-item.selected { border-color: var(--primary); box-shadow: 0 0 0 2px var(--primary); }
  .batch-modal-item img, .batch-modal-item video { width: 100%; height: 210px; object-fit: cover; display: block; }
  .batch-select-badge { position: absolute; top: 8px; right: 8px; width: 26px; height: 26px; border-radius: 50%; background: var(--primary); color: #fff; font-weight: 800; font-size: 14px; display: flex; align-items: center; justify-content: center; border: 2px solid #fff; z-index: 2; }
  #profileForm .input-field, #profileForm select, #saveProfileWebBtn { border-radius: 999px; min-height: 48px; padding: 11px 18px; }
  .grid2 { display: grid; grid-template-columns: repeat(auto-fit, minmax(250px, 1fr)); gap: 12px; }
  .grid3 { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 12px; }
  .hero-stage { position: relative; background: #140B0E; border-radius: 20px; overflow: hidden; display: flex; align-items: center; justify-content: center; min-height: 260px; max-height: 480px; margin: 8px 0 10px; border: 1px solid var(--border); }
  .hero-main-img { width: 100%; max-height: 480px; object-fit: contain; display: block; cursor: zoom-in; }
  .hero-nav-btn { position: absolute; top: 50%; transform: translateY(-50%); background: rgba(20, 11, 14, 0.72); color: #fff; border: 1.5px solid rgba(255,255,255,0.45); border-radius: 999px; width: 44px; height: 44px; font-size: 24px; font-weight: 700; cursor: pointer; display: flex; align-items: center; justify-content: center; z-index: 3; }
  .hero-nav-btn:hover { background: var(--primary); }
  .hero-nav-prev { left: 12px; }
  .hero-nav-next { right: 12px; }
  .hero-counter { position: absolute; bottom: 10px; left: 50%; transform: translateX(-50%); background: rgba(20,11,14,0.75); color: #fff; padding: 4px 12px; border-radius: 999px; font-size: 12px; font-weight: 700; }
  .hero-owner-bar { position: absolute; bottom: 10px; inset-inline-end: 12px; display: flex; align-items: center; gap: 10px; z-index: 3; }
  .hero-owner-pill { background: rgba(20,11,14,0.78); color: #fff; border: 1.5px solid rgba(255,255,255,0.45); padding: 6px 12px; border-radius: 999px; font-size: 12px; font-weight: 700; cursor: pointer; }
  .hero-dl-btn { background: rgba(200,75,110,0.92); color: #fff; border: 1.5px solid rgba(255,255,255,0.65); border-radius: 999px; padding: 6px 12px; font-size: 12px; font-weight: 700; cursor: pointer; }
  .hero-del-btn { background: rgba(185,28,28,0.9); color: #fff; border: 1.5px solid rgba(255,255,255,0.55); border-radius: 999px; padding: 6px 11px; font-size: 12px; font-weight: 700; cursor: pointer; }
  .hero-strip { display: flex; gap: 10px; overflow-x: auto; padding-bottom: 6px; }
  .hero-thumb { height: 74px; min-width: 96px; border-radius: 12px; object-fit: cover; cursor: pointer; border: 2px solid transparent; opacity: 0.72; }
  .hero-thumb.active { border-color: var(--primary); opacity: 1; }
  .chip-row { display: flex; gap: 6px; flex-wrap: wrap; align-items: center; }
  .pill { background: var(--surface-var); color: var(--primary-dark); padding: 6px 12px; border-radius: 999px; font-size: 13px; font-weight: 700; display: inline-flex; align-items: center; gap: 6px; }
  .chat-box { max-height: 62vh; min-height: 380px; overflow-y: auto; display: flex; flex-direction: column; gap: 10px; padding: 14px; background: var(--bg); border-radius: 18px; border: 1px solid var(--border); }
  .date-pill { align-self: center; background: var(--surface-var); color: var(--primary-dark); padding: 4px 12px; border-radius: 999px; font-size: 11px; font-weight: 700; margin: 4px 0; }
  .bubble { max-width: 82%; padding: 10px 14px; border-radius: 18px; word-break: break-word; position: relative; transition: outline .12s, transform .14s ease; }
  .bubble.me { align-self: flex-end; background: var(--me-bubble); }
  .bubble.partner { align-self: flex-start; background: var(--surface); border: 1px solid var(--border); }
  .bubble.selected { outline: 2.5px solid var(--primary); }
  .bubble-meta { display: flex; align-items: center; justify-content: space-between; gap: 8px; font-size: 11px; color: var(--muted); margin-top: 5px; }
  .bubble-actions { display: flex; gap: 4px; margin-top: 6px; flex-wrap: wrap; }
  .chat-form { display: flex; gap: 8px; margin-top: 10px; align-items: center; flex-wrap: wrap; }
  .input-field, select.input-field, textarea.input-field { flex: 1; padding: 10px 13px; border-radius: 14px; border: 1.5px solid var(--border); font-size: 14px; outline: none; background: var(--surface); color: var(--text); min-width: 140px; }
  .input-field:focus { border-color: var(--primary); }
  .mem-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(170px, 1fr)); gap: 12px; }
  .mem-list { display: flex; flex-direction: column; gap: 8px; }
  .mem-card img { width: 100%; height: 155px; object-fit: cover; border-radius: 14px; background: var(--surface-var); cursor: zoom-in; }
  .mem-card .video-thumb-wrap { width: 100%; height: 155px; }
  .mem-meta { min-width: 0; }
  .mem-acts { margin-top: 8px; }
  .mem-list .mem-card.mem-media-row { display: flex; flex-direction: row; align-items: center; gap: 12px; padding: 10px 12px; border-radius: 16px; }
  .mem-list .mem-card.mem-media-row > img,
  .mem-list .mem-card.mem-media-row > .video-thumb-wrap { width: 64px; height: 64px; min-width: 64px; flex-shrink: 0; border-radius: 12px; }
  .mem-list .mem-card.mem-media-row > .video-thumb-wrap .video-play-badge { width: 28px; height: 28px; font-size: 13px; }
  .mem-list .mem-card.mem-media-row .mem-meta { flex: 1; min-width: 0; }
  .mem-list .mem-card.mem-media-row .mem-meta > div { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; margin-top: 0 !important; }
  .mem-list .mem-card.mem-media-row .mem-acts { margin-top: 0; flex-wrap: nowrap; flex-shrink: 0; gap: 4px; }
  .mem-list .mem-card.mem-media-row .sel-badge { position: static; flex-shrink: 0; }
  .stack { display: flex; flex-direction: column; gap: 10px; }
  .row-wrap { display: flex; gap: 8px; flex-wrap: wrap; align-items: center; }
  .chat-img { max-width: 240px; border-radius: 12px; margin-top: 6px; display: block; cursor: zoom-in; }
  .chat-sticker-img { width: 132px; height: 132px; object-fit: contain; display: block; border-radius: 14px; }
  .chat-video-thumb { width: 240px; height: 160px; margin-top: 6px; }
  .web-sticker-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(84px, 1fr)); gap: 8px; max-height: 250px; overflow-y: auto; }
  .web-sticker-tile { background: var(--surface); border: 1px solid var(--border); border-radius: 14px; padding: 6px; cursor: pointer; display: flex; flex-direction: column; align-items: center; gap: 4px; text-align: center; }
  .web-sticker-tile:hover { background: var(--surface-var); border-color: var(--primary); }
  .web-sticker-tile img { width: 64px; height: 64px; object-fit: contain; display: block; }
  .web-sticker-tile span { font-size: 11px; color: var(--text); max-width: 100%; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .split-2col { display: block; }
  .split-2col > * + * { margin-top: 14px; }
  .web-cal-card { background: var(--surface-var); border: 1px solid var(--border); border-radius: 22px; padding: 14px; max-width: 420px; width: 100%; margin-inline: auto; box-sizing: border-box; }
  .web-cal-top { display: flex; justify-content: flex-start; margin-bottom: 8px; }
  .web-cal-holidays-btn { border-radius: 999px !important; border: 1.5px solid var(--primary) !important; background: transparent; color: var(--primary); padding: 7px 16px; font-weight: 700; font-size: 13px; cursor: pointer; min-height: 44px; display: inline-flex; align-items: center; gap: 6px; }
  .web-cal-holidays-btn:hover { background: rgba(232,160,172,0.14); }
  .web-cal-nav { display: flex; align-items: center; justify-content: space-between; margin-bottom: 8px; }
  .web-cal-month-title { font-size: 15.5px; font-weight: 800; color: var(--primary); background: transparent; border: none; border-radius: 999px; padding: 8px 14px; min-height: 44px; cursor: pointer; display: inline-flex; align-items: center; gap: 5px; transition: background .12s; }
  .web-cal-month-title:hover { background: rgba(232,160,172,0.14); }
  .web-cal-weekdays, .web-cal-grid { display: grid; grid-template-columns: repeat(7, 1fr); gap: 2px; text-align: center; align-items: center; justify-items: center; }
  .web-cal-weekdays span { font-size: 11.5px; color: var(--muted); font-weight: 700; padding-bottom: 4px; width: 100%; }
  .web-cal-cell { width: 40px; height: 40px; max-width: 100%; border-radius: 999px; border: none; background: transparent; color: var(--text); font-size: 13px; font-weight: 500; cursor: pointer; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 1px; padding: 0; margin: 1px auto; transition: background .12s, border-color .12s; }
  .web-cal-cell:hover { background: rgba(255,255,255,0.08); }
  .web-cal-cell.empty { cursor: default; pointer-events: none; }
  .web-cal-cell.today:not(.selected) { border: 1.5px solid var(--primary); font-weight: 800; background: rgba(232,160,172,0.16); }
  .web-cal-cell.has-holiday:not(.selected) { color: #E56B82; font-weight: 800; }
  .letter-paper-rose { background: linear-gradient(135deg, rgba(224,140,157,0.22), rgba(255,229,234,0.20)) !important; border: 1px solid rgba(224,140,157,0.45) !important; }
  .letter-paper-cream { background: linear-gradient(135deg, rgba(231,200,166,0.25), rgba(247,239,231,0.22)) !important; border: 1px solid rgba(231,200,166,0.50) !important; }
  .letter-paper-starry { background: linear-gradient(135deg, rgba(132,103,140,0.26), rgba(214,194,222,0.20)) !important; border: 1px solid rgba(132,103,140,0.48) !important; }
  .web-dmy-hint { font-size: 11.5px; color: var(--primary); font-weight: 700; padding: 2px 8px; border-radius: 999px; background: var(--surface-var); display: inline-flex; align-items: center; gap: 4px; width: fit-content; }
  .web-dmy-hint.hidden { display: none !important; }
  .web-cal-cell.has-event:not(.selected) { font-weight: 700; }
  .web-cal-cell.selected { background: var(--primary) !important; color: #fff !important; font-weight: 800; border: 1.5px solid var(--primary) !important; }
  .web-cal-dots { display: flex; gap: 2px; height: 4px; align-items: center; justify-content: center; }
  .web-cal-dot { width: 4px; height: 4px; border-radius: 999px; display: inline-block; }
  .web-cal-dot.holiday { background: #E56B82; }
  .web-cal-dot.event { background: var(--primary); }
  .web-cal-cell.selected .web-cal-dot { background: #fff; }
  .web-cal-picker-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 8px; max-height: 52vh; overflow-y: auto; padding: 2px; }
  .web-cal-picker-btn { border: none; border-radius: 14px; background: var(--bg); color: var(--text); font-size: 13.5px; font-weight: 600; min-height: 46px; padding: 8px 6px; cursor: pointer; transition: background .12s; }
  .web-cal-picker-btn:hover { background: rgba(232,160,172,0.18); }
  .web-cal-picker-btn.active { background: var(--primary); color: #fff; font-weight: 800; }
  .web-cal-day-box { background: var(--surface-var); border: 1px solid var(--border); border-radius: 16px; padding: 12px 14px; display: flex; flex-direction: column; gap: 6px; max-width: 420px; width: 100%; margin-inline: auto; box-sizing: border-box; }
  .web-hol-item { background: var(--bg); border: 1px solid var(--border); border-radius: 14px; padding: 10px 12px; display: flex; align-items: center; justify-content: space-between; gap: 10px; }
  .web-hol-item.is-today { border-color: var(--primary); background: rgba(232,160,172,0.16); }
  .lightbox { position: fixed; inset: 0; width: 100vw; height: 100dvh; background: #000; display: flex; align-items: center; justify-content: center; padding: 0; margin: 0; z-index: 1000; overflow: hidden; }
  .lightbox-stage { position: relative; width: 100vw; height: 100dvh; display: flex; align-items: center; justify-content: center; touch-action: none; overflow: hidden; }
  .lightbox img, .lightbox video { width: 100vw; height: 100dvh; max-width: 100vw; max-height: 100dvh; border-radius: 0; object-fit: contain; transform-origin: center center; transition: transform .22s cubic-bezier(0.2, 0.0, 0.0, 1.0); cursor: zoom-in; touch-action: none; user-select: none; will-change: transform; }
  .lightbox.is-interacting img, .lightbox.is-interacting video { transition: none; }
  .lightbox-video-wrap { display: flex; align-items: center; justify-content: center; width: 100vw; height: 100dvh; overflow: hidden; }
  .lightbox-video-hud { position: fixed; bottom: 76px; left: 50%; transform: translateX(-50%); width: min(92vw, 560px); background: rgba(20,11,14,0.82); border: 1px solid rgba(255,255,255,0.28); border-radius: 22px; padding: 10px 14px; display: flex; flex-direction: column; gap: 8px; z-index: 1001; color: #fff; }
  .lightbox-video-controls { display: flex; align-items: center; justify-content: center; gap: 10px; }
  .lightbox-hud-btn { background: rgba(255,255,255,0.16); color: #fff; border: 1.5px solid rgba(255,255,255,0.65); border-radius: 999px; min-width: 46px; height: 42px; min-height: 42px; padding: 0 12px; font-size: 13px; font-weight: 700; cursor: pointer; display: inline-flex; align-items: center; justify-content: center; box-sizing: border-box; }
  .lightbox-hud-btn.primary { background: var(--primary); border-color: rgba(255,255,255,0.8); }
  .lightbox-seek { width: 100%; accent-color: var(--primary); cursor: pointer; }
  .lightbox-close { position: fixed; top: 18px; right: 22px; background: var(--primary); color: #fff; border: 1.5px solid rgba(255,255,255,0.65); border-radius: 999px; width: 48px; height: 48px; font-size: 20px; font-weight: 700; cursor: pointer; z-index: 1001; display: inline-flex; align-items: center; justify-content: center; }
  .lightbox-fs-btn { position: fixed; top: 18px; right: 78px; background: rgba(255,255,255,0.18); color: #fff; border: 1.5px solid rgba(255,255,255,0.65); border-radius: 999px; width: 48px; height: 48px; font-size: 20px; font-weight: 700; cursor: pointer; z-index: 1001; display: inline-flex; align-items: center; justify-content: center; }
  .lightbox-fs-btn:hover { background: var(--primary); }
  .lightbox-nav { position: fixed; top: 50%; transform: translateY(-50%); background: rgba(255,255,255,0.16); color: #fff; border: 1.5px solid rgba(255,255,255,0.45); border-radius: 999px; width: 52px; height: 52px; font-size: 28px; font-weight: 700; cursor: pointer; display: flex; align-items: center; justify-content: center; z-index: 1001; }
  .lightbox-nav:hover { background: var(--primary); }
  .lightbox-prev { left: 18px; }
  .lightbox-next { right: 18px; }
  .lightbox-bottom-bar { position: fixed; bottom: 18px; left: 50%; transform: translateX(-50%); display: flex; align-items: center; gap: 12px; z-index: 1001; flex-wrap: wrap; justify-content: center; }
  .lightbox-owner-pill { background: rgba(255,255,255,0.18); color: #fff; border: 1.5px solid rgba(255,255,255,0.5); padding: 8px 16px; border-radius: 999px; font-size: 13px; font-weight: 700; min-height: 44px; display: inline-flex; align-items: center; gap: 6px; cursor: pointer; }
  .lightbox-owner-pill:hover { background: rgba(244,114,182,0.45); }
  .lightbox-dl-btn { background: rgba(200,75,110,0.92); color: #fff; border: 1.5px solid rgba(255,255,255,0.55); padding: 8px 16px; border-radius: 999px; font-size: 13px; font-weight: 700; min-height: 44px; cursor: pointer; display: inline-flex; align-items: center; gap: 6px; }
  .lightbox-counter { background: rgba(255,255,255,0.16); color: #fff; padding: 8px 14px; border-radius: 999px; font-size: 13px; font-weight: 700; min-height: 44px; display: inline-flex; align-items: center; }
  .lightbox.hud-hidden .lightbox-hud { opacity: 0; pointer-events: none; transition: opacity .18s ease; }
  .lightbox .lightbox-hud { transition: opacity .18s ease; }
  .heart-toast { position: fixed; bottom: 26px; left: 50%; transform: translateX(-50%); background: var(--primary); color: #fff; padding: 12px 22px; border-radius: 999px; font-weight: 700; z-index: 1400; box-shadow: 0 8px 24px rgba(0,0,0,0.22); }
  .emoji-drawer { margin-top: 10px; padding: 12px; background: var(--bg); border: 1.5px solid var(--border); border-radius: 18px; }
  .emoji-cats { display: flex; gap: 6px; flex-wrap: wrap; margin-bottom: 8px; }
  .emoji-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(36px, 1fr)); gap: 4px; max-height: 190px; overflow-y: auto; }
  .emoji-cell { background: var(--surface); border: 1px solid var(--border); border-radius: 10px; font-size: 20px; padding: 4px; cursor: pointer; text-align: center; }
  .emoji-cell:hover { background: var(--surface-var); }
  .toggle-row { display: flex; align-items: center; justify-content: space-between; gap: 10px; padding: 8px 0; border-bottom: 1px solid var(--border); font-size: 14px; }

  /* ===== Baynana site look (matches the website served at "/") ===== */
  :root { --bg: #FFF6F7; --surface: #FFFFFF; --surface-var: #FBEAEE; --primary: #B8485F; --primary-dark: #3A1520; --text: #3A1520; --muted: #85626D; --border: #EBCFD6; --me-bubble: #F8DDE3; --btn-ink: #FFF6F7; --shadow-soft: 0 10px 30px rgba(114,47,61,0.08); }
  body.theme-dark { --bg: #150F14; --surface: #251A23; --surface-var: #1D141B; --primary: #E8A0AC; --primary-dark: #F7E9ED; --text: #F7E9ED; --muted: #BFA2AC; --border: #3B2A38; --me-bubble: #5A2A38; --btn-ink: #3A1520; --shadow-soft: 0 10px 30px rgba(0,0,0,0.3); }
  body.theme-romantic-day { --bg: #FFF5F7; --surface: #FFFFFF; --surface-var: #FDE4EA; --primary: #D1476B; --primary-dark: #4A1525; --text: #2F151D; --muted: #7B505C; --border: #F2C8D3; --me-bubble: #FAD4DF; --btn-ink: #FFFFFF; --shadow-soft: 0 10px 30px rgba(209,71,107,0.10); }
  body.theme-burgundy { --bg: #1E0D14; --surface: #2B131C; --surface-var: #451F2D; --primary: #E8A0AC; --primary-dark: #FBE3E8; --text: #FCEEF2; --muted: #DFBDC6; --border: #6E2D3E; --me-bubble: #6E2D3E; --btn-ink: #3A1520; --shadow-soft: 0 10px 30px rgba(0,0,0,0.35); }
  * { font-family: "Segoe UI", Tahoma, system-ui, -apple-system, Roboto, sans-serif; }
  body { line-height: 1.6; }
  .card { border-radius: 22px; box-shadow: var(--shadow-soft); }
  .btn { background: var(--primary); color: var(--btn-ink); border: 1.5px solid var(--primary); padding: 11px 22px; font-weight: 700; }
  .btn:hover { opacity: 0.93; transform: translateY(-1px); }
  .btn-outline { background: transparent; color: var(--primary); border: 1.5px solid var(--primary); padding: 9px 16px; font-weight: 700; }
  .btn-outline:hover { background: var(--surface-var); }
  .btn-sm { padding: 7px 14px; }
  .tab-btn { background: transparent; color: var(--muted); border: 1px solid transparent; font-weight: 600; }
  .tab-btn::before { content: none; }
  .tab-btn:hover { color: var(--text); background: var(--surface); border-color: var(--border); }
  .tab-btn.active { background: var(--primary); color: var(--btn-ink); border-color: var(--primary); box-shadow: none; }
  .topbar { position: sticky; top: 8px; z-index: 30; backdrop-filter: blur(10px); }
  .btn-editor-pill.active, .settings-pill-btn.primary, .batch-select-badge, .lightbox-close, .heart-toast { color: var(--btn-ink); }
  .site-logo { width: 44px; height: 44px; border-radius: 50%; display: block; flex-shrink: 0; }
  .site-logo-lg { width: 84px; height: 84px; border-radius: 50%; display: block; margin: 0 auto 6px; box-shadow: 0 8px 22px rgba(114,47,61,0.35); }
  .badge-circle { background: none; }
  .brand-logo { width: 44px; height: 44px; }
  .intro-chip { background: var(--surface-var); color: var(--primary); border: 1px solid var(--border); font-weight: 700; }
  .pin-input { border-radius: 18px; }
  .site-back { display: inline-flex; margin-top: 12px; text-decoration: none; }
  .pill { background: var(--surface-var); color: var(--primary); border-radius: 999px; }
  .qr-box { background: #FFFFFF; }
  .web-modal-card { border-radius: 22px; }

  /* ===== WhatsApp Web / Messenger Web style chat ===== */
  .wa-chat { padding: 0; overflow: hidden; display: flex; flex-direction: column; border-radius: 20px; }
  .wa-head { display: flex; align-items: center; gap: 12px; padding: 10px 16px; background: var(--surface-var); border-bottom: 1px solid var(--border); }
  .wa-avatar { width: 44px; height: 44px; border-radius: 50%; object-fit: cover; background: var(--surface); border: 2px solid var(--primary); flex-shrink: 0; }
  .wa-head-info { flex: 1; min-width: 0; }
  .wa-name { font-weight: 700; font-size: 16px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
  .wa-status { font-size: 12px; color: var(--muted); min-height: 16px; }
  .wa-head-actions { display: flex; gap: 4px; }
  .wa-icon { width: 40px; height: 40px; min-width: 40px; border-radius: 50%; border: none; background: transparent; color: var(--muted); font-size: 0; cursor: pointer; display: inline-flex; align-items: center; justify-content: center; padding: 0; flex-shrink: 0; transition: background .15s; }
  .wa-icon::before { content: attr(data-ico); font-size: 20px; line-height: 1; }
  .wa-icon:hover { background: var(--surface); }
  .wa-icon.btn { background: var(--primary); color: var(--btn-ink); }
  .wa-searchbar { padding: 8px 12px; background: var(--surface); border-bottom: 1px solid var(--border); }
  #chatSearchInput { border-radius: 999px; background: var(--surface-var); border: 1px solid transparent; padding: 9px 16px; min-width: 0; width: 100%; }
  #chatSearchInput:focus { border-color: var(--primary); }
  #tabChat .sel-bar { margin: 0; border-radius: 0; }
  #tabChat .chat-box { border: none; border-radius: 0; max-height: none; height: 58vh; min-height: 340px; padding: 16px 14px; gap: 6px; background-color: var(--bg); background-image: radial-gradient(var(--border) 1px, transparent 1.6px); background-size: 24px 24px; }
  #tabChat .bubble { max-width: 74%; padding: 8px 12px 6px; border-radius: 18px; box-shadow: 0 1px 2px rgba(0,0,0,0.12); }
  #tabChat .bubble.me { align-self: flex-end; background: var(--me-bubble); color: var(--text); border-bottom-right-radius: 5px; }
  #tabChat .bubble.partner { align-self: flex-start; background: var(--surface); border: none; border-bottom-left-radius: 5px; }
  html[dir="rtl"] #tabChat .bubble.me { align-self: flex-start; border-bottom-right-radius: 5px; }
  html[dir="rtl"] #tabChat .bubble.partner { align-self: flex-end; border-bottom-left-radius: 5px; }
  #tabChat .bubble-meta { justify-content: flex-end; font-size: 10.5px; margin-top: 3px; opacity: 0.8; }
  #tabChat .date-pill { background: var(--surface); border: 1px solid var(--border); box-shadow: 0 1px 2px rgba(0,0,0,0.08); margin: 8px 0; }
  .wa-quick { display: flex; gap: 6px; overflow-x: auto; padding: 8px 12px; margin: 0 !important; background: var(--surface); border-top: 1px solid var(--border); flex-wrap: nowrap; scrollbar-width: none; }
  .wa-quick::-webkit-scrollbar { display: none; }
  .wa-quick .btn-outline { flex-shrink: 0; white-space: nowrap; }
  #tabChat .emoji-drawer { margin: 0; border-radius: 0; border-left: none; border-right: none; }
  #tabChat #chatReplyBanner { margin: 0; border-radius: 0; justify-content: space-between; display: flex; align-items: center; padding: 8px 14px; border-inline-start: 4px solid var(--primary); }
  #tabChat #chatEditBar { margin: 0; border-radius: 0; box-shadow: none; }
  .wa-composer { display: flex; align-items: center; gap: 6px; padding: 10px 12px; margin: 0; background: var(--surface-var); border-top: 1px solid var(--border); flex-wrap: nowrap; }
  .wa-composer .input-field { border-radius: 999px; padding: 11px 18px; min-width: 0; background: var(--surface); }
  #sendChatBtn { width: 44px; height: 44px; min-width: 44px; padding: 0; border-radius: 50%; font-size: 0; flex-shrink: 0; }
  #sendChatBtn::before { content: "\27A4"; font-size: 18px; display: inline-block; }
  html[dir="rtl"] #sendChatBtn::before { transform: scaleX(-1); }

  /* ===== Site-style navigation: one tidy scrollable row of pills ===== */
  .tabs { flex-wrap: nowrap; overflow-x: auto; scrollbar-width: none; gap: 6px; padding: 6px 2px; margin-bottom: 12px; position: sticky; top: 0; z-index: 25; background: color-mix(in srgb, var(--bg) 86%, transparent); backdrop-filter: blur(10px); border-bottom: 1px solid var(--border); -webkit-overflow-scrolling: touch; }
  .tabs::-webkit-scrollbar { display: none; }
  .tab-btn { flex-shrink: 0; white-space: nowrap; min-height: 38px; padding: 8px 16px; }
  .topbar .row-wrap { flex-wrap: nowrap; overflow-x: auto; scrollbar-width: none; max-width: 100%; padding-bottom: 2px; }
  .topbar .row-wrap::-webkit-scrollbar { display: none; }
  .topbar .row-wrap > * { flex-shrink: 0; white-space: nowrap; }
  @media (max-width: 760px) {
    .shell { padding: 8px 10px; }
    .topbar { position: static; padding: 10px 12px; gap: 8px; border-radius: 18px; }
    .topbar .row-wrap { width: 100%; }
    .topbar .btn, .topbar .btn-outline { padding: 7px 14px; font-size: 12.5px; }
    .couple-pill { width: 100%; }
  }

  /* ===== Sign-in page styled like the website ===== */
  #authScreen { position: relative; flex-direction: column; padding-top: 84px; background: radial-gradient(60% 50% at 80% 0%, color-mix(in srgb, var(--primary) 18%, transparent), transparent), radial-gradient(50% 40% at 10% 100%, color-mix(in srgb, var(--primary) 10%, transparent), transparent); }
  .auth-head { position: absolute; top: 0; left: 0; right: 0; display: flex; align-items: center; justify-content: space-between; gap: 10px; padding: 12px 16px; background: color-mix(in srgb, var(--bg) 82%, transparent); backdrop-filter: blur(10px); border-bottom: 1px solid var(--border); }
  .auth-brand { display: flex; align-items: center; gap: 10px; color: var(--text); text-decoration: none; font-size: 18px; }
  .auth-brand img { border-radius: 50%; }
  .auth-site-link { text-decoration: none; }
  .auth-card { max-width: 460px; padding: 30px 26px; border-radius: 28px; }
  .auth-card h1 { font-size: 26px; line-height: 1.25; color: var(--text); margin: 6px 0 10px; }
  .auth-card .site-logo-lg { width: 76px; height: 76px; }
  .auth-card .btn { width: 100%; max-width: 280px; padding: 13px 24px; font-size: 15px; }
  .auth-card .btn-outline { padding: 10px 22px; }
  .auth-card .pin-input { background: var(--surface-var); border: 1.5px solid var(--border); }
  .auth-card .pin-input:focus { border-color: var(--primary); box-shadow: 0 0 0 4px color-mix(in srgb, var(--primary) 20%, transparent); }
  .auth-card .qr-box { border-radius: 22px; }
  .auth-card .err:empty { display: none; }
  @media (max-width: 480px) { .auth-card { padding: 24px 18px; } .auth-card h1 { font-size: 23px; } }

  /* ===== One sticky site-style header: brand + actions, tabs underneath ===== */
  .site-bar { position: sticky; top: 0; z-index: 40; display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 6px 12px; margin: 0 calc(50% - 50vw) 14px; padding: 10px calc(50vw - 50% + 16px) 0; border: none; border-bottom: 1px solid var(--border); border-radius: 0; box-shadow: none; background: color-mix(in srgb, var(--bg) 86%, transparent); backdrop-filter: blur(12px); }
  .site-bar .couple-pill { flex: 1 1 auto; min-width: 0; }
  .site-bar .row-wrap { flex: 0 1 auto; }
  .site-bar .tabs { order: 3; flex: 0 0 100%; position: static; margin: 0; padding: 8px 0; background: none; backdrop-filter: none; border: none; border-top: 1px solid var(--border); }
  @media (max-width: 760px) {
    .site-bar { position: sticky; top: 0; padding-top: 8px; border-radius: 0; }
    .site-bar .couple-pill, .site-bar .row-wrap { width: 100%; flex: 0 0 100%; }
    .shell { padding-top: 0; }
  }

  /* ===== Status feature (same idea as the app: emoji + short message pill) ===== */
  .status-pill { display: inline-flex; align-items: center; gap: 6px; max-width: 100%; padding: 6px 14px; border-radius: 14px; background: color-mix(in srgb, var(--primary) 16%, transparent); color: var(--text); font-size: 14px; word-break: break-word; margin: 4px 0; }
  .status-count { font-size: 11px; color: var(--muted); min-width: 44px; text-align: center; }
  .wa-status-msg { color: var(--primary); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
  #onlineStatus { white-space: nowrap; overflow: hidden; text-overflow: ellipsis; max-width: 46vw; }
  /* ---- v12: SVG hearts, slower motion, equal-size buttons ---- */
  #homeFloatingHearts { z-index: 1; }
  #tabHome > .card, #tabHome > #homeCardsGrid { position: relative; z-index: 3; }
  .fheart { width: 11px; height: 11px; color: var(--primary); }
  .fheart svg, .typing-heart svg, .heart-puff-item svg { width: 100%; height: 100%; display: block; fill: currentColor; }
  @keyframes slowHeartFloat {
    0% { transform: translateY(0) scale(0.8); opacity: 0; }
    20% { opacity: var(--fh-op, 0.55); }
    80% { opacity: calc(var(--fh-op, 0.55) * 0.8); }
    100% { transform: translateY(-560px) scale(1.05); opacity: 0; }
  }
  .typing-heart { width: 13px; height: 13px; color: var(--primary); vertical-align: middle; margin-inline-end: 2px; animation-duration: 2.2s; }
  .ico-heart { width: 16px; height: 16px; flex: 0 0 auto; fill: currentColor; animation: pulseBeat 3.6s infinite ease-in-out; }
  .home-empty-hearts { animation-duration: 4.2s; }
  .heart-puff { position: fixed; left: 50%; top: 50%; width: 0; height: 0; z-index: 9999; pointer-events: none; }
  .heart-puff-item { position: absolute; width: 34px; height: 34px; margin: -17px 0 0 -17px; color: var(--primary); opacity: 0; animation: heartPuffRise 1.3s ease-out forwards; }
  @keyframes heartPuffRise {
    0% { transform: translate(0, 0) scale(0.5); opacity: 0; }
    25% { opacity: 0.85; }
    100% { transform: translate(var(--dx, 0), var(--dy, -80px)) scale(1.0); opacity: 0; }
  }
  @media (prefers-reduced-motion: reduce) { .fheart, .ico-heart, .typing-heart, .home-empty-hearts { animation: none; } .fheart { opacity: 0.25; } }

  /* Cancel / confirm / danger buttons share the exact same box as their neighbours */
  .btn, .btn-outline, .btn-cancel-pill, .btn-danger-pill { box-sizing: border-box; min-height: 44px; border-width: 1.5px; border-style: solid; font-size: 14px; padding: 10px 18px; line-height: 1.25; white-space: normal; text-align: center; }
  .btn-danger-pill { border-color: #DC2626; }
  .btn-sm, .btn-outline.btn-sm, .btn-cancel-pill.btn-sm, .btn-danger-pill.btn-sm, .btn.btn-sm { min-height: 36px; font-size: 12px; padding: 6px 14px; }
  .wa-icon, .wa-icon.btn { font-size: 0; padding: 0; min-height: 40px; min-width: 40px; width: 40px; height: 40px; line-height: 1; border: none; }
  .modal-footer-spaced > .btn, .modal-footer-spaced > .btn-outline, .modal-footer-spaced > .btn-cancel-pill, .modal-footer-spaced > .btn-danger-pill { flex: 1 1 0; min-width: 110px; text-align: center; }
  .btn-outline-danger { border-color: #DC2626; color: #DC2626; }
  .btn-outline-danger:hover { background: rgba(220,38,38,0.10); }
  .auth-mode-row { display: flex; gap: 10px; justify-content: center; flex-wrap: wrap; margin: 14px 0 4px; }
  .auth-mode-row > button { flex: 1 1 150px; }
  .about-center-card { min-height: 300px; display: flex; flex-direction: column; align-items: center; justify-content: center; text-align: center; gap: 10px; padding: 28px 18px; }
  .about-dual-hearts { width: 104px; height: 92px; display: block; background: transparent; }
  .chat-ext-link { color: var(--primary-dark); text-decoration: underline; font-weight: 700; cursor: pointer; word-break: break-all; }
  .bubble-menu-btn { background: transparent; border: none; color: var(--muted); font-size: 16px; font-weight: 800; line-height: 1; cursor: pointer; width: 28px; height: 28px; border-radius: 50%; display: inline-flex; align-items: center; justify-content: center; padding: 0; }
  .bubble-menu-btn:hover { background: rgba(0,0,0,0.08); color: var(--text); }
  .pick-story-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(118px, 1fr)); gap: 10px; max-height: 52vh; overflow-y: auto; margin: 10px 0; }
  .pick-story-tile { position: relative; border-radius: 14px; overflow: hidden; height: 124px; border: 2px solid var(--border); background: #140B0E; cursor: pointer; }
  .pick-story-tile.selected { border-color: var(--primary); box-shadow: 0 0 0 2px var(--primary); }
  .pick-story-tile img, .pick-story-tile video { width: 100%; height: 100%; object-fit: cover; display: block; }
  .pending-mem-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 8px; max-height: 38vh; overflow-y: auto; padding: 4px 0; }
  .pending-mem-tile { position: relative; border-radius: 14px; overflow: hidden; height: 98px; border: 2px solid var(--border); background: #140B0E; cursor: pointer; }
  .pending-mem-tile.selected { border-color: var(--primary); box-shadow: 0 0 0 2px var(--primary); }
  .pending-mem-tile img, .pending-mem-tile video { width: 100%; height: 100%; object-fit: cover; display: block; }
  .pending-mem-edit-tag { position: absolute; bottom: 5px; inset-inline-end: 5px; background: rgba(15,8,12,0.75); color: #fff; border-radius: 999px; font-size: 11px; padding: 2px 7px; font-weight: 700; }
  .mem-edit-preview { width: 100%; max-height: 220px; object-fit: contain; border-radius: 14px; background: #140B0E; display: block; margin: 8px 0; border: 1px solid var(--border); }
  .resource-card { display: flex; flex-direction: column; gap: 6px; padding: 16px; border-radius: 20px; border: 1.5px solid var(--border); background: var(--surface); }
  .mem-meta-preview { display: flex; gap: 8px; overflow-x: auto; padding: 6px 0; }
  .mem-meta-thumb { width: 72px; height: 72px; border-radius: 12px; object-fit: cover; border: 1px solid var(--border); flex-shrink: 0; background: #140B0E; }

  /* ===== Clean Frameless Shell ===== */
  body { padding: 10px; position: relative; }
  .shell { border: 1.5px solid color-mix(in srgb, var(--primary) 38%, var(--border)); border-radius: 24px; background: color-mix(in srgb, var(--bg) 98%, var(--surface)); }

  /* ===== Enforce visible borders on EVERY button across the browser portal ===== */
  button, .btn, .btn-outline, .btn-cancel-pill, .btn-danger-pill, .tab-btn, .wa-icon, .wa-icon.btn,
  .emoji-cell, .settings-pill-btn, .settings-radio-pill, .web-sticker-tile, .bubble-menu-btn,
  .hero-nav-btn, .hero-owner-pill, .hero-dl-btn, .hero-del-btn, .lightbox-hud-btn, .lightbox-close,
  .lightbox-nav, .lightbox-owner-pill, .lightbox-dl-btn, a.btn-outline {
    border-width: 1.5px !important;
    border-style: solid !important;
  }
  button:not(.btn):not(.btn-danger-pill):not(.tab-btn.active):not(.hero-del-btn):not(.lightbox-close),
  .tab-btn:not(.active), .wa-icon:not(.btn), .bubble-menu-btn, .emoji-cell, .settings-pill-btn,
  .settings-radio-pill, .web-sticker-tile, .btn-outline, .btn-cancel-pill, a.btn-outline {
    border-color: color-mix(in srgb, var(--primary) 48%, var(--border)) !important;
  }
  .btn, .tab-btn.active, .wa-icon.btn, .lightbox-close {
    border-color: var(--primary-dark) !important;
  }
  .btn-danger-pill, .btn-outline-danger {
    border-color: #DC2626 !important;
  }

  /* ===== Account Stacked Data Cards & Edit Profile Modal (matches app Screenshots 3 & 4) ===== */
  .account-person-card { display: flex; flex-direction: column; gap: 12px; border: 1.5px solid color-mix(in srgb, var(--primary) 35%, var(--border)); }
  .account-person-head { display: flex; align-items: center; gap: 14px; flex-wrap: wrap; }
  .account-person-avatar { width: 72px; height: 72px; border-radius: 50%; object-fit: cover; border: 3px solid var(--primary); background: var(--surface-var); cursor: zoom-in; flex-shrink: 0; }
  .account-person-avatar.online { border-color: var(--online); }
  .account-person-avatar-ph { width: 72px; height: 72px; border-radius: 50%; display: inline-flex; align-items: center; justify-content: center; font-size: 28px; border: 3px solid var(--primary); background: var(--surface-var); color: var(--primary); flex-shrink: 0; }
  .account-data-grid { display: flex; flex-wrap: wrap; gap: 8px; }
  .ep-modal-card { max-width: 470px; width: 100%; max-height: 92vh; display: flex; flex-direction: column; padding: 0; overflow: hidden; border-radius: 28px; border: 1.5px solid color-mix(in srgb, var(--primary) 35%, var(--border)); }
  .ep-modal-head { padding: 18px 22px 10px; display: flex; align-items: center; justify-content: space-between; }
  .ep-modal-head h2 { margin: 0; font-size: 22px; font-weight: 800; color: var(--text); }
  .ep-modal-body { padding: 6px 22px 18px; overflow-y: auto; display: flex; flex-direction: column; gap: 14px; flex: 1; }
  .ep-avatar-wrap { position: relative; width: 104px; height: 104px; margin: 2px auto 6px; }
  .ep-avatar-img, .ep-avatar-ph { width: 104px; height: 104px; border-radius: 50%; object-fit: cover; border: 3px solid var(--primary); background: var(--surface-var); display: flex; align-items: center; justify-content: center; font-size: 38px; color: var(--primary); }
  .ep-avatar-edit-btn { position: absolute; bottom: 2px; inset-inline-end: 0; width: 38px; height: 38px; min-width: 38px; min-height: 38px; border-radius: 50%; background: var(--primary); color: var(--btn-ink); font-size: 16px; display: inline-flex; align-items: center; justify-content: center; cursor: pointer; padding: 0; box-shadow: 0 3px 10px rgba(0,0,0,0.3); }
  .ep-field { position: relative; display: flex; flex-direction: column; gap: 4px; }
  .ep-field label { font-size: 12px; font-weight: 700; color: var(--muted); padding-inline-start: 14px; }
  .ep-input { width: 100%; border-radius: 999px; border: 1.5px solid var(--border); background: transparent; color: var(--text); padding: 13px 18px; font-size: 15px; outline: none; min-height: 50px; }
  .ep-input:focus { border-color: var(--primary); }
  .ep-input[readonly] { color: var(--text); opacity: 0.92; cursor: default; }
  .ep-status-row { display: flex; align-items: center; gap: 10px; }
  .ep-emoji-btn { width: 52px; height: 52px; min-width: 52px; min-height: 52px; border-radius: 50%; background: var(--surface-var); font-size: 24px; cursor: pointer; display: inline-flex; align-items: center; justify-content: center; flex-shrink: 0; }
  .ep-gender-row { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
  .ep-gender-pill { min-height: 48px; border-radius: 999px; background: transparent; color: var(--text); font-weight: 700; font-size: 15px; cursor: pointer; display: inline-flex; align-items: center; justify-content: center; }
  .ep-gender-pill.active { background: color-mix(in srgb, var(--primary) 26%, var(--surface)); color: var(--text); border-color: var(--primary) !important; border-width: 2px !important; }
  .ep-zodiac-card { display: flex; align-items: center; gap: 12px; padding: 12px 18px; border-radius: 999px; border: 1.5px solid var(--border); background: color-mix(in srgb, var(--surface-var) 45%, transparent); font-weight: 700; font-size: 15px; }
  .ep-zodiac-icon { width: 34px; height: 34px; border-radius: 10px; background: var(--surface-var); padding: 4px; object-fit: contain; flex-shrink: 0; }
  .ep-social-card { border: 1.5px solid var(--border); border-radius: 20px; padding: 14px 16px; display: flex; flex-direction: column; gap: 10px; }
  .ep-social-head { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; }
  .ep-social-item { display: flex; align-items: center; justify-content: space-between; gap: 8px; padding: 8px 12px; border-radius: 14px; background: var(--surface-var); font-size: 13px; }
  .ep-modal-footer { padding: 12px 22px 18px; border-top: 1px solid var(--border); display: grid; grid-template-columns: 1fr 1fr; gap: 12px; background: var(--surface); }
  .ep-modal-footer button { min-height: 48px; border-radius: 999px; font-size: 15px; font-weight: 800; }
  @media (max-width: 520px) {
    body { padding: 6px; }
  }
  /* Full-screen Voice & Video Call Overlay (matches Android VoiceCallOverlay) */
  .web-call-overlay {
    position: fixed;
    inset: 0;
    z-index: 2600;
    background: color-mix(in srgb, var(--bg) 98%, #000);
    display: flex;
    align-items: center;
    justify-content: center;
    overflow: hidden;
    user-select: none;
  }
  .web-call-overlay.hidden { display: none !important; }
  .web-call-remote-img {
    position: absolute;
    inset: 0;
    width: 100%;
    height: 100%;
    object-fit: cover;
    z-index: 1;
  }
  .web-call-scrim {
    position: absolute;
    inset: 0;
    background: rgba(0,0,0,0.22);
    z-index: 2;
    pointer-events: none;
  }
  .web-call-pip {
    position: absolute;
    top: max(18px, env(safe-area-inset-top));
    inset-inline-end: max(18px, env(safe-area-inset-right));
    width: 112px;
    height: 152px;
    border-radius: 18px;
    border: 2px solid var(--primary);
    background: #000;
    overflow: hidden;
    z-index: 5;
    box-shadow: 0 10px 26px rgba(0,0,0,0.45);
  }
  .web-call-pip video {
    width: 100%;
    height: 100%;
    object-fit: cover;
    display: block;
  }
  .web-call-pip video.mirrored { transform: scaleX(-1); }
  .web-call-hud {
    position: relative;
    z-index: 4;
    width: 100%;
    height: 100%;
    max-width: 680px;
    padding: 32px 24px max(28px, env(safe-area-inset-bottom));
    display: flex;
    flex-direction: column;
    justify-content: space-between;
    align-items: center;
    box-sizing: border-box;
  }
  .web-call-center {
    display: flex;
    flex-direction: column;
    align-items: center;
    text-align: center;
    gap: 10px;
  }
  .web-call-avatar {
    width: 128px;
    height: 128px;
    border-radius: 50%;
    background: var(--primary-container);
    border: 4px solid #f472b6;
    display: flex;
    align-items: center;
    justify-content: center;
    overflow: hidden;
    font-size: 46px;
    font-weight: 800;
    color: var(--primary);
    box-shadow: 0 14px 34px rgba(0,0,0,0.28);
  }
  .web-call-avatar.online { border-color: #22c55e; }
  .web-call-avatar img { width: 100%; height: 100%; object-fit: cover; }
  .web-call-name {
    font-size: 28px;
    font-weight: 800;
    color: var(--primary);
    margin: 6px 0 0;
  }
  .web-call-status {
    font-size: 16px;
    color: var(--primary);
    font-weight: 600;
  }
  .web-call-timer {
    font-size: 24px;
    font-weight: 700;
    color: var(--text);
    font-variant-numeric: tabular-nums;
    letter-spacing: 0.5px;
  }
  .web-call-top-badge {
    align-self: flex-start;
    display: flex;
    flex-direction: column;
    gap: 8px;
    z-index: 6;
  }
  .web-call-name-chip {
    background: rgba(0,0,0,0.52);
    color: #fff;
    border-radius: 16px;
    padding: 8px 14px;
    font-weight: 700;
    font-size: 15px;
  }
  .web-call-share-pill {
    display: inline-flex;
    align-items: center;
    gap: 8px;
    padding: 7px 14px;
    border-radius: 20px;
    background: var(--primary-container);
    color: var(--primary);
    font-size: 13px;
    font-weight: 700;
  }
  .web-call-controls {
    display: flex;
    flex-direction: column;
    align-items: center;
    gap: 16px;
    width: 100%;
    transition: opacity 0.2s ease;
  }
  .web-call-controls.hud-hidden { opacity: 0; pointer-events: none; }
  .web-call-sec-row {
    display: flex;
    align-items: center;
    justify-content: center;
    flex-wrap: wrap;
    gap: 14px;
  }
  .web-call-sec-btn {
    width: 54px;
    height: 54px;
    min-width: 54px;
    min-height: 54px;
    border-radius: 50%;
    border: none;
    background: color-mix(in srgb, var(--surface-var) 92%, transparent);
    color: var(--text);
    font-size: 22px;
    cursor: pointer;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    box-shadow: 0 4px 14px rgba(0,0,0,0.20);
  }
  .web-call-sec-btn.active {
    background: var(--primary-container);
    color: var(--primary);
    outline: 2px solid var(--primary);
  }
  .web-call-main-row {
    display: flex;
    align-items: center;
    justify-content: center;
    gap: 28px;
  }
  .web-call-round-btn {
    width: 72px;
    height: 72px;
    min-width: 72px;
    min-height: 72px;
    border-radius: 50%;
    border: none;
    color: #fff;
    font-size: 28px;
    cursor: pointer;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    box-shadow: 0 10px 26px rgba(0,0,0,0.34);
  }
  .web-call-answer { background: #22c55e; }
  .web-call-end { background: #e11d48; }
  .call-action-row { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 8px; }
  /* Discord-style non-blocking voice call floating dock (user can browse app freely during voice call) */
  .discord-call-dock {
    position: fixed;
    bottom: max(14px, env(safe-area-inset-bottom));
    left: 50%;
    transform: translateX(-50%);
    z-index: 2450;
    width: min(95vw, 560px);
    background: rgba(28, 29, 34, 0.94);
    backdrop-filter: blur(18px);
    -webkit-backdrop-filter: blur(18px);
    border: 1px solid rgba(255,255,255,0.12);
    border-radius: 22px;
    padding: 10px 14px;
    box-shadow: 0 18px 42px rgba(0,0,0,0.48);
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
    color: #f2f3f5;
    box-sizing: border-box;
  }
  .discord-call-dock.hidden { display: none !important; }
  .discord-call-left {
    display: flex;
    align-items: center;
    gap: 10px;
    min-width: 0;
    flex: 1;
  }
  .discord-call-avatars {
    position: relative;
    display: flex;
    align-items: center;
    flex-shrink: 0;
  }
  .discord-call-av {
    width: 44px;
    height: 44px;
    border-radius: 50%;
    background: #313338;
    border: 2.5px solid #23a55a;
    overflow: hidden;
    display: flex;
    align-items: center;
    justify-content: center;
    font-weight: 800;
    color: #f2f3f5;
    font-size: 16px;
  }
  .discord-call-av.offline { border-color: #f472b6; }
  .discord-call-av img { width: 100%; height: 100%; object-fit: cover; }
  .discord-call-meta {
    display: flex;
    flex-direction: column;
    min-width: 0;
    gap: 1px;
  }
  .discord-call-title-row {
    display: flex;
    align-items: center;
    gap: 6px;
    font-size: 13.5px;
    font-weight: 800;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }
  .discord-call-dot {
    width: 8px;
    height: 8px;
    border-radius: 50%;
    background: #23a55a;
    flex-shrink: 0;
  }
  .discord-call-dot.ringing { background: #f0b232; animation: discordPulse 1.1s infinite ease-in-out; }
  @keyframes discordPulse { 0%, 100% { opacity: 1; transform: scale(1); } 50% { opacity: 0.45; transform: scale(0.85); } }
  .discord-call-sub {
    display: flex;
    align-items: center;
    gap: 6px;
    font-size: 12px;
    color: #b5bac1;
    white-space: nowrap;
  }
  .discord-call-timer {
    font-variant-numeric: tabular-nums;
    font-weight: 700;
    color: #23a55a;
  }
  .discord-call-actions {
    display: flex;
    align-items: center;
    gap: 6px;
    flex-shrink: 0;
  }
  .discord-btn {
    width: 40px;
    height: 40px;
    min-width: 40px;
    min-height: 40px;
    border-radius: 50%;
    border: none;
    background: #2b2d31;
    color: #f2f3f5;
    font-size: 17px;
    cursor: pointer;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    transition: background .12s, transform .1s;
  }
  .discord-btn:hover { background: #3f4147; }
  .discord-btn.active { background: #f2f3f5; color: #1e1f22; }
  .discord-btn.danger { background: #da373c; color: #fff; }
  .discord-btn.danger:hover { background: #c02d32; }
  .discord-btn.hidden { display: none !important; }
  body.discord-dock-active .shell { padding-bottom: 108px; }
  @media (max-width: 480px) {
    .discord-call-dock { padding: 8px 10px; gap: 8px; flex-wrap: wrap; }
    .discord-call-actions { width: 100%; justify-content: space-between; }
    .discord-btn { width: 42px; height: 42px; min-width: 42px; min-height: 42px; }
    body.discord-dock-active .shell { padding-bottom: 140px; }
  }
</style>
</head>
<body>
<div id="authScreen" class="center-wrap">
  <header class="auth-head">
    <a class="auth-brand" href="/"><img src="/logo.svg" alt="" width="36" height="36"><b>$initialTitle</b></a>
    <a class="btn-outline btn-sm auth-site-link" href="/">$backLabel</a>
  </header>
  <div class="card auth-card">
    <img class="site-logo-lg" src="/logo.svg" alt="">
    <h1 id="authTitle">بيننا ويب</h1>
    <div id="authIntroPills" class="intro-pills">
      <span class="intro-chip" id="introChip1">💬 شات مشفر</span>
      <span class="intro-chip" id="introChip2">📸 ذكريات مشتركة</span>
      <span class="intro-chip" id="introChip3">📅 تقويم وجوابات</span>
    </div>
    <p id="authSubtitle">اختار طريقة الدخول:</p>
    <div id="authModeRow" class="auth-mode-row hidden">
      <button id="authModeQrBtn" class="btn" type="button">📷 إظهار QR</button>
      <button id="authModeReqBtn" class="btn-outline" type="button">📲 إرسال طلب للتطبيق</button>
    </div>
    <div id="qrSection" class="qr-box hidden">
      <img id="authQrImg" alt="QR Code">
      <div id="qrHintText" style="font-size:12px;color:var(--muted);">أو افتح التطبيق > حسابي > ربط المتصفح بـ QR وامسح الكود</div>
    </div>
    <div id="codeSection" class="hidden">
      <input id="codeInput" class="pin-input" type="text" inputmode="numeric" maxlength="5" placeholder="•••••" autocomplete="one-time-code">
      <div id="pinInputWrap" class="hidden">
        <p id="appPinPrompt" style="font-size:13px;margin:6px 0 2px;">أدخل رمز قفل التطبيق كمان:</p>
        <input id="appPinInput" class="pin-input" type="password" inputmode="numeric" maxlength="8" placeholder="PIN">
      </div>
      <button id="verifyBtn" class="btn" type="button">دخول</button>
    </div>
    <button id="retryReqBtn" class="btn-outline hidden" style="margin-top:10px;" type="button">إرسال طلب جديد</button>
    <div id="authError" class="err"></div>
  </div>
</div>

<div id="partnerDisconnectedScreen" class="center-wrap hidden">
  <div class="card auth-card stack" style="text-align:center;width:100%;">
    <div style="font-size:48px;line-height:1;">🔗</div>
    <h2 id="partnerDisconnectedTitleTxt" style="margin:0;">شريكك قطع الاتصال</h2>
    <p id="partnerDisconnectedBodyTxt" style="margin:0;color:var(--muted);">شريكك فصل الربط من جهازه. تحب تسيب بياناتك بنفس الصيغة ولا تمسح كل البيانات؟</p>
    <button id="webDisconnectKeepBtn" class="btn-outline" style="width:100%;max-width:none;" type="button">الاحتفاظ بالبيانات بنفس الصيغة والعودة للربط</button>
    <button id="webDisconnectWipeBtn" class="btn-danger-pill" style="width:100%;max-width:none;" type="button">مسح بيانات التطبيق بالكامل</button>
  </div>
</div>

<div id="appScreen" class="shell hidden">
  <header class="topbar site-bar">
    <div class="couple-pill">
      <a class="brand-logo" href="/" aria-label="$backLabel"><img class="site-logo" src="/logo.svg" alt=""></a>
      <img id="myAvatar" class="avatar hidden" alt="Me" title="بياناتي">
      <img id="partnerAvatar" class="avatar partner-ring-offline hidden" alt="Partner" title="بيانات الشريك">
      <div>
        <div id="coupleNames" style="font-weight:700;font-size:17px;"></div>
        <div id="onlineStatus" style="font-size:13px;color:var(--muted);"></div>
      </div>
    </div>
    <div class="row-wrap">
      <button id="homePhotosTopBtn" class="btn-outline" type="button">🖼️ صور الشاشة الرئيسية</button>
      <button id="pulseBtn" class="btn" type="button"><svg class="ico-heart" viewBox="0 0 24 24" aria-hidden="true"><path d="M12 21.35l-1.45-1.32C5.4 15.36 2 12.28 2 8.5 2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 4.5 2.09C13.09 3.81 14.76 3 16.5 3 19.58 3 22 5.42 22 8.5c0 3.78-3.4 6.86-8.55 11.54L12 21.35z"/></svg><span id="pulseBtnTxt">بحبك موت</span></button>
      <button id="notifTopBtn" class="btn-outline" type="button">🔔 الإشعارات (<span id="notifBadge">0</span>)</button>
    </div>
    <nav class="tabs" aria-label="tabs">
      <button class="tab-btn active" data-tab="home" id="tabBtnHome" type="button">الرئيسية</button>
      <button class="tab-btn" data-tab="chat" id="tabBtnChat" type="button">الشات</button>
      <button class="tab-btn" data-tab="calls" id="tabBtnCalls" type="button">سجل المكالمات</button>
      <button class="tab-btn" data-tab="memories" id="tabBtnMemories" type="button">الذكريات والألبومات</button>
      <button class="tab-btn" data-tab="notes" id="tabBtnNotes" type="button">الملاحظات</button>
      <button class="tab-btn" data-tab="calendar" id="tabBtnCalendar" type="button">التقويم</button>
      <button class="tab-btn" data-tab="letters" id="tabBtnLetters" type="button">جوابات الحب</button>
      <button class="tab-btn" data-tab="notifications" id="tabBtnNotifications" type="button">الإشعارات</button>
      <button class="tab-btn" data-tab="profile" id="tabBtnProfile" type="button">حسابي</button>
      <button class="tab-btn" data-tab="settings" id="tabBtnSettings" type="button">⚙️ الإعدادات</button>
    </nav>
  </header>


  <div class="workspace">
    <main class="main-pane">
      <div id="tabHome" class="stack" style="position:relative;">
        <div id="homeFloatingHearts" class="floating-hearts-layer hidden" aria-hidden="true"></div>
        <div id="homeCoversBox" class="card">
          <div class="row-wrap" style="justify-content:space-between;">
            <h3 id="homeCoversHeading">🖼️ صور الشاشة الرئيسية</h3>
            <div class="row-wrap">
              <button id="homeFloatingHeartsBtn" class="btn-outline btn-sm hidden" type="button">💕 قلوب الشاشة</button>
              <button id="homePhotosFullBtn" class="btn btn-sm" type="button">⛶ عرض الصور كاملة</button>
            </div>
          </div>
          <div id="homeCoverStage" class="hero-stage hidden" dir="ltr">
            <button id="homeCoverPrevBtn" class="hero-nav-btn hero-nav-prev" type="button" aria-label="Previous">‹</button>
            <img id="homeCoverMainImg" class="hero-main-img" alt="">
            <button id="homeCoverNextBtn" class="hero-nav-btn hero-nav-next" type="button" aria-label="Next">›</button>
            <div id="homeCoverCounter" class="hero-counter">1 / 1</div>
            <div class="hero-owner-bar">
              <button id="homeCoverOwnerBadge" class="hero-owner-pill hidden" type="button"></button>
              <button id="homeCoverDownloadBtn" class="hero-dl-btn hidden" type="button">⬇️ حفظ الصورة</button>
              <button id="homeCoverDeleteBtn" class="hero-del-btn hidden" type="button">🗑️</button>
            </div>
          </div>
          <div id="homeCoversStrip" class="hero-strip"></div>
          <div id="homeEmptyHero" class="home-empty-wrap hidden">
            <svg class="home-empty-hearts" viewBox="0 0 110 86" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">
              <path fill="#C84B6E" d="M44,74 C44,74 14,55 14,34 C14,22 23,14 33,14 C39,14 43.2,17.2 45,21.5 C46.8,17.2 51,14 57,14 C67,14 76,22 76,34 C76,55 44,74 44,74 Z"/>
              <path fill="#F472B6" fill-opacity="0.88" d="M66,76 C66,76 42,61 42,44 C42,34.5 49,28 57.2,28 C61.9,28 65.2,30.5 66.5,33.8 C67.8,30.5 71.1,28 75.8,28 C84,28 91,34.5 91,44 C91,61 66,76 66,76 Z"/>
            </svg>
            <span id="homeCoversEmptyNote" class="pill">الشاشة الرئيسية مشتركة بينكما — ارفع صور الغلاف من التطبيق لتظهر هنا كاملة.</span>
          </div>
        </div>
        <div id="homeCardsGrid" class="grid3"></div>
      </div>

      <div id="tabNotifications" class="stack hidden">
        <div class="card">
          <div class="row-wrap" style="justify-content:space-between;margin-bottom:10px;">
            <h3 id="notifScreenHeading" style="margin:0;">🔔 الإشعارات</h3>
            <div class="row-wrap">
              <button id="notifSelectModeBtn" class="btn-outline btn-sm" type="button">☑️ تحديد</button>
              <button id="clearNotifBtn" class="btn-outline btn-sm" type="button">مسح الكل</button>
            </div>
          </div>
          <div id="notifSelectionBar" class="sel-bar hidden">
            <span id="notifSelectedCount" style="font-weight:700;font-size:13px;">0 محدد</span>
            <button id="notifSelectAllBtn" class="btn-outline btn-sm" type="button">تحديد الكل</button>
            <button id="notifDeleteSelectedBtn" class="btn-danger-pill btn-sm" type="button">🗑️ حذف المحدد</button>
            <button id="notifCancelSelectBtn" class="btn-cancel-pill btn-sm" type="button">إلغاء</button>
          </div>
          <div id="notifSpecialDayCard" class="card hidden" style="background:var(--surface-var);margin-bottom:12px;"></div>
          <div id="homeNotifList" class="stack"></div>
        </div>
      </div>

      <div id="tabChat" class="card hidden wa-chat">
        <div class="wa-head">
          <img id="waHeadAvatar" class="wa-avatar" src="/logo.svg" alt="">
          <div class="wa-head-info">
            <div id="waHeadName" class="wa-name"></div>
            <div id="waHeadStatus" class="wa-status"></div>
            <div id="waHeadMsg" class="wa-status wa-status-msg"></div>
          </div>
          <div class="wa-head-actions">
            <button id="chatVideoCallBtn" class="wa-icon" data-ico="📹" title="📹" type="button"></button>
            <button id="chatVoiceCallBtn" class="wa-icon" data-ico="📞" title="📞" type="button"></button>
            <button id="chatFavOnlyBtn" class="wa-icon" data-ico="★" title="★" type="button"></button>
            <button id="chatSelectModeBtn" class="wa-icon" data-ico="☑" title="☑" type="button"></button>
          </div>
        </div>
        <div class="wa-searchbar">
          <input id="chatSearchInput" class="input-field" placeholder="ابحث في الرسايل...">
        </div>
        <div id="chatSelectionBar" class="sel-bar hidden">
          <span id="chatSelectedCount" style="font-weight:700;font-size:13px;">0 محدد</span>
          <button id="chatSelectAllBtn" class="btn-outline btn-sm" type="button">تحديد الكل</button>
          <button id="chatFavSelectedBtn" class="btn-outline btn-sm" type="button">⭐ المفضلة</button>
          <button id="chatCopySelectedBtn" class="btn-outline btn-sm" type="button">نسخ</button>
          <button id="chatReplySelectedBtn" class="btn-outline btn-sm" type="button">رد</button>
          <button id="chatDeleteMeSelectedBtn" class="btn-outline btn-sm" type="button">مسح من عندي</button>
          <button id="chatRecallBothSelectedBtn" class="btn-danger-pill btn-sm" type="button">مسح من عند الطرفين</button>
          <button id="chatCancelSelectBtn" class="btn-cancel-pill btn-sm" type="button">إلغاء</button>
        </div>
        <div id="chatMessages" class="chat-box"></div>
        <div id="chatEditBar" class="row-wrap card hidden" style="padding:10px 12px;margin-top:0;background:var(--surface-var);gap:10px;">
          <input id="chatEditInput" class="input-field" placeholder="تعديل الرسالة...">
          <button id="chatEditCancelBtn" class="btn-cancel-pill btn-sm" type="button">إلغاء</button>
          <button id="chatEditSaveBtn" class="btn btn-sm" type="button">حفظ</button>
        </div>
        <div id="chatReplyBanner" class="pill hidden" style="margin-top:0;">
          <span id="chatReplyText"></span>
          <button id="chatCancelReplyBtn" class="btn-outline btn-sm" type="button">✕</button>
        </div>
        <div class="chip-row wa-quick">
          <button class="btn-outline btn-sm sticker-btn" data-sticker="stk_love_you" data-txt="بحبك موت 💖" type="button">💖 بحبك موت</button>
          <button class="btn-outline btn-sm sticker-btn" data-sticker="stk_hug" data-txt="حضن كبير 🫂" type="button">🫂 حضن</button>
          <button class="btn-outline btn-sm sticker-btn" data-sticker="stk_miss_you" data-txt="بتوحشني 🥺" type="button">🥺 بتوحشني</button>
          <button class="btn-outline btn-sm sticker-btn" data-sticker="stk_kiss" data-txt="بوسة 😘" type="button">😘 بوسة</button>
          <button class="btn-outline btn-sm sticker-btn" data-sticker="stk_coffee" data-txt="يلا نشرب قهوة ☕" type="button">☕ قهوة سوا</button>
        </div>
        <div id="webStickerDrawer" class="emoji-drawer hidden">
          <div id="webStickerTabsRow" class="row-wrap" style="margin-bottom:8px;">
            <button id="webStickerTabStickers" class="btn btn-sm" type="button" style="flex:1;">الملصقات والايموجى</button>
            <button id="webStickerTabPacks" class="btn-outline btn-sm" type="button" style="flex:1;">الحزم</button>
          </div>
          <div id="webStickerSubFilters" class="emoji-cats" style="margin-bottom:6px;"></div>
          <div id="webStickerFilterRow" class="emoji-cats"></div>
          <div id="webStickerGrid" class="web-sticker-grid"></div>
          <div id="webStickerPacksView" class="stack hidden" style="max-height:240px;overflow-y:auto;"></div>
        </div>
        <form id="chatForm" class="chat-form wa-composer">
          <button id="webStickerToggleBtn" class="wa-icon" data-ico="😊" title="😊" type="button"></button>
          <input id="chatFileInput" type="file" multiple accept="image/*,video/*,audio/*,*/*" class="hidden">
          <button id="chatAttachBtn" class="wa-icon" data-ico="📎" title="📎" type="button"></button>
          <input id="chatInput" class="input-field" placeholder="اكتب رسالة للشريك...">
          <button type="submit" class="btn" id="sendChatBtn">إرسال</button>
        </form>
      </div>

      <div id="tabCalls" class="card hidden">
        <div class="row-wrap" style="justify-content:space-between;margin-bottom:10px;">
          <h3 id="callsHeading" style="margin:0;">📞 سجل المكالمات</h3>
          <div class="row-wrap">
            <button id="callsVoiceCallBtn" class="btn btn-sm" type="button">📞 مكالمة صوتية</button>
            <button id="callsVideoCallBtn" class="btn btn-sm" type="button">📹 مكالمة فيديو</button>
            <button id="callsSelectAllBtn" class="btn-outline btn-sm" type="button">تحديد الكل</button>
            <button id="callsDeleteSelectedBtn" class="btn-outline btn-sm" type="button">🗑️ حذف المحدد</button>
          </div>
        </div>
        <div id="callLogsList" class="stack"></div>
        <p id="callsEmptyNote" class="hidden">مفيش مكالمات مسجلة لسه</p>
      </div>

      <div id="tabMemories" class="stack hidden">
        <div class="card row-wrap" style="justify-content:space-between;">
          <div class="chip-row">
            <button id="memSubStoryBtn" class="btn btn-sm" type="button">الصور والفيديوهات</button>
            <button id="memSubAlbumsBtn" class="btn-outline btn-sm" type="button">الألبومات</button>
            <button id="memViewModeBtn" class="btn-outline btn-sm" type="button">شبكة / قائمة</button>
            <button id="memSelectModeBtn" class="btn-outline btn-sm" type="button">☑️ تحديد</button>
          </div>
          <form id="memUploadForm" class="row-wrap">
            <input id="memFileInput" type="file" multiple accept="image/*,video/*" class="hidden">
            <input id="memCaptionInput" class="input-field" placeholder="تعليق على الصورة أو الفيديو..." style="max-width:210px;">
            <button id="memPickFileBtn" class="btn" type="button">📸 إضافة صورة / فيديو</button>
          </form>
        </div>
        <div id="memAlbumHeaderBar" class="card row-wrap hidden" style="justify-content:space-between;">
          <div class="row-wrap">
            <button id="memAlbumBackBtn" class="btn-cancel-pill btn-sm" type="button">← الألبومات</button>
            <h3 id="memAlbumOpenedTitle" style="margin:0;"></h3>
          </div>
          <button id="memAlbumOpenedAddBtn" class="btn btn-sm hidden" type="button">➕ إضافة من الصور والفيديوهات</button>
        </div>
        <div id="memSelectionBar" class="sel-bar hidden">
          <span id="memSelectedCount" style="font-weight:700;font-size:13px;">0 محدد</span>
          <button id="memSelectAllBtn" class="btn-outline btn-sm" type="button">تحديد الكل</button>
          <button id="memAssignAlbumBtn" class="btn-outline btn-sm" type="button">📁 إضافة لألبوم</button>
          <button id="memFavSelectedBtn" class="btn-outline btn-sm" type="button">❤️ مفضلة</button>
          <button id="memCommentSelectedBtn" class="btn-outline btn-sm" type="button">💬 تعليق</button>
          <button id="memRemoveFromAlbumBtn" class="btn-outline btn-sm hidden" type="button">📤 إزالة من الألبوم</button>
          <button id="memDeleteSelectedBtn" class="btn-danger-pill btn-sm" type="button">🗑️ حذف المحدد</button>
          <button id="memCancelSelectBtn" class="btn-cancel-pill btn-sm" type="button">إلغاء</button>
        </div>
        <div id="memAlbumCreateBar" class="card row-wrap hidden" style="justify-content:space-between;">
          <form id="albumCreateForm" class="row-wrap" style="flex:1;min-width:220px;">
            <input id="newAlbumNameInput" class="input-field" placeholder="اسم الألبوم الجديد...">
            <button type="submit" class="btn" id="createAlbumWebBtn">إنشاء ألبوم</button>
          </form>
          <button id="memAlbumsAddBtn" class="btn" type="button">➕ إضافة ذكرى لألبوم</button>
        </div>
        <div id="memContentArea"></div>
      </div>

      <div id="tabNotes" class="card hidden">
        <div class="split-2col">
          <form id="noteForm" class="stack">
            <input id="noteTitle" class="input-field" placeholder="عنوان الملاحظة">
            <textarea id="noteContent" class="input-field" rows="4" placeholder="اكتب ملاحظتك هنا..."></textarea>
            <div class="row-wrap">
              <select id="noteModeSelect" class="input-field">
                <option value="TOGETHER">نكتب سوا (تعديل مشترك)</option>
                <option value="ALONE">أكتب لوحدي (للقراءة فقط)</option>
              </select>
              <label style="font-size:13px;display:flex;align-items:center;gap:5px;">
                <input id="noteDraftCheck" type="checkbox"> <span id="noteDraftLbl">مسودة</span>
              </label>
            </div>
            <button type="submit" class="btn" id="saveNoteBtn">حفظ ومشاركة</button>
          </form>
          <div class="stack">
            <div class="row-wrap" style="justify-content:space-between;">
              <h3 id="notesListHeading" style="margin:0;">📝 الملاحظات</h3>
              <button id="notesSelectModeBtn" class="btn-outline btn-sm" type="button">☑️ تحديد</button>
            </div>
            <div id="notesSelectionBar" class="sel-bar hidden">
              <span id="notesSelectedCount" style="font-weight:700;font-size:13px;">0 محدد</span>
              <button id="notesSelectAllBtn" class="btn-outline btn-sm" type="button">تحديد الكل</button>
              <button id="notesDeleteSelectedBtn" class="btn-danger-pill btn-sm" type="button">🗑️ حذف المحدد</button>
              <button id="notesCancelSelectBtn" class="btn-cancel-pill btn-sm" type="button">إلغاء</button>
            </div>
            <div id="notesList" class="stack"></div>
          </div>
        </div>
      </div>

      <div id="tabCalendar" class="card hidden">
        <div class="split-2col">
          <form id="calForm" class="stack">
            <select id="calKindSelect" class="input-field">
              <option value="EVENT">موعد</option>
              <option value="SPECIAL_DAY">يوم مميز</option>
            </select>
            <input id="calTitle" class="input-field" placeholder="عنوان الموعد أو اليوم المميز">
            <div class="row-wrap">
              <input id="calDate" class="input-field" type="date" lang="en-GB">
              <input id="calTime" class="input-field" type="time" value="18:00">
            </div>
            <input id="calNotes" class="input-field" placeholder="تفاصيل إضافية...">
            <div class="row-wrap" style="font-size:13px;">
              <label><input id="calShowHomeCheck" type="checkbox" checked> <span id="calShowHomeLbl">تثبيت في الرئيسية</span></label>
              <label><input id="calRepeatCheck" type="checkbox"> <span id="calRepeatLbl">يتكرر سنوياً</span></label>
            </div>
            <button type="submit" class="btn" id="saveCalBtn">إضافة للتقويم</button>
          </form>
          <div id="calendarRightCol" class="stack">
            <div id="webCalCard" class="web-cal-card">
              <div class="web-cal-top">
                <button id="webCalHolidaysBtn" type="button" class="web-cal-holidays-btn">🎉 الأعياد الرسمية</button>
              </div>
              <div class="web-cal-nav">
                <button id="webCalPrevBtn" type="button" class="btn-outline btn-sm" style="border-radius:999px;min-width:40px;min-height:40px;padding:0;">‹</button>
                <button id="webCalMonthTitle" type="button" class="web-cal-month-title"></button>
                <button id="webCalNextBtn" type="button" class="btn-outline btn-sm" style="border-radius:999px;min-width:40px;min-height:40px;padding:0;">›</button>
              </div>
              <div id="webCalWeekdays" class="web-cal-weekdays"></div>
              <div id="webCalGrid" class="web-cal-grid"></div>
            </div>
            <div id="webCalSelectedDayBox" class="web-cal-day-box hidden"></div>
            <div id="calendarList" class="stack"></div>
          </div>
        </div>
      </div>

      <div id="tabLetters" class="stack hidden">
        <div class="card">
          <div class="row-wrap" style="justify-content:space-between;margin-bottom:8px;">
            <h3 id="composeLetterHeading" style="margin:0;">اكتب جواب حب جديد 💌</h3>
            <button id="lettersSelectModeBtn" class="btn-outline btn-sm" type="button">☑️ تحديد</button>
          </div>
          <div id="lettersSelectionBar" class="sel-bar hidden">
            <span id="lettersSelectedCount" style="font-weight:700;font-size:13px;">0 محدد</span>
            <button id="lettersSelectAllBtn" class="btn-outline btn-sm" type="button">تحديد الكل</button>
            <button id="lettersDeleteSelectedBtn" class="btn-danger-pill btn-sm" type="button">🗑️ حذف المحدد</button>
            <button id="lettersCancelSelectBtn" class="btn-cancel-pill btn-sm" type="button">إلغاء</button>
          </div>
          <form id="letterForm" class="stack">
            <input id="letterTitleInput" class="input-field" placeholder="عنوان الجواب...">
            <textarea id="letterBodyInput" class="input-field" rows="3" placeholder="اكتب كلامك من قلبك..."></textarea>
            <div class="row-wrap">
              <select id="letterStationerySelect" class="input-field">
                <option value="rose_parchment">ورق وردي دافئ</option>
                <option value="cream_linen">ورق كريمي كلاسيك</option>
                <option value="starry_plum">ليلة نجوم</option>
              </select>
              <select id="letterMusicSelect" class="input-field">
                <option value="moonlight">ضوء القمر</option>
                <option value="rose_waltz">فالس الورد</option>
                <option value="none">بدون موسيقى</option>
              </select>
              <select id="letterDelaySelect" class="input-field">
                <option value="0">يتفتح دلوقتي</option>
                <option value="1">بعد ساعة</option>
                <option value="24">بعد يوم</option>
                <option value="72">بعد 3 أيام</option>
                <option value="168">بعد أسبوع</option>
              </select>
              <button type="submit" class="btn" id="sendLetterWebBtn">إرسال الجواب</button>
            </div>
          </form>
        </div>
        <div id="lettersList" class="grid2"></div>
      </div>

      <div id="tabProfile" class="stack hidden">
        <div id="profileViewAccount" class="stack">
          <div id="myAccountDataCard" class="card account-person-card">
            <div class="row-wrap" style="justify-content:space-between;align-items:center;">
              <h3 id="myAccountHeading" style="margin:0;">بياناتي</h3>
              <button id="openEditProfileModalBtn" class="btn btn-sm" type="button">✏️ تعديل بياناتي</button>
            </div>
            <div class="account-person-head">
              <img id="myAccountAvatarImg" class="account-person-avatar hidden" alt="">
              <div id="myAccountAvatarPh" class="account-person-avatar-ph">👤</div>
              <div style="flex:1;min-width:160px;">
                <div id="myAccountNameTxt" style="font-size:18px;font-weight:800;"></div>
                <div id="myAccountStatusTxt" style="font-size:13px;color:var(--muted);"></div>
              </div>
            </div>
            <div id="myAccountPills" class="account-data-grid"></div>
            <div id="myAccountSocialList" class="stack hidden"></div>
          </div>

          <div id="partnerAccountDataCard" class="card account-person-card">
            <h3 id="partnerAccountHeading" style="margin:0;">بيانات شريكي</h3>
            <div class="account-person-head">
              <img id="partnerAccountAvatarImg" class="account-person-avatar hidden" alt="">
              <div id="partnerAccountAvatarPh" class="account-person-avatar-ph">💞</div>
              <div style="flex:1;min-width:160px;">
                <div id="partnerAccountNameTxt" style="font-size:18px;font-weight:800;"></div>
                <div id="partnerAccountStatusTxt" style="font-size:13px;color:var(--muted);"></div>
              </div>
            </div>
            <div id="partnerAccountPills" class="account-data-grid"></div>
            <div id="partnerAccountSocialList" class="stack hidden"></div>
          </div>
          <!-- Hidden legacy hooks preserved for quick access compatibility -->
          <div id="profileDetailsSummaryCard" class="hidden"><div id="profileZodiacPreview" class="zodiac-inline"></div><button id="viewMyProfileBtn" type="button"></button><button id="viewPartnerProfileBtn" type="button"></button><button id="openSettingsHubBtn" type="button"></button><form id="profileForm"><input id="profNameInput"><input id="profNickInput"><select id="profGenderSelect"></select><select id="profGovSelect"></select><select id="profCitySelect"></select><button id="saveProfileWebBtn" type="submit"></button></form><h3 id="profileHeading"></h3></div>
        </div>

        <div id="profileViewHub" class="card stack hidden">
          <div class="settings-topbar">
            <button id="settingsBackToAccountBtn" class="btn-cancel-pill btn-sm" type="button">← حسابي</button>
            <h3 id="settingsHubHeading" style="margin:0;">⚙️ الإعدادات</h3>
          </div>
          <button class="settings-pill-btn" data-sub="appearance" id="hubBtnAppearance" type="button"><span>🎨 المظهر والثيم</span><span>‹</span></button>
          <button class="settings-pill-btn" data-sub="language" id="hubBtnLanguage" type="button"><span>🌐 اللغة والمنطقة</span><span>‹</span></button>
          <button class="settings-pill-btn" data-sub="display" id="hubBtnDisplay" type="button"><span>⚙️ تفضيلات العرض</span><span>‹</span></button>
          <button class="settings-pill-btn" data-sub="sounds" id="hubBtnSounds" type="button"><span>🎵 أصوات التطبيق والموسيقى</span><span>‹</span></button>
          <button class="settings-pill-btn" data-sub="alerts" id="hubBtnAlerts" type="button"><span>🔔 التنبيهات والطقس</span><span>‹</span></button>
          <button class="settings-pill-btn" data-sub="security" id="hubBtnSecurity" type="button"><span>🔒 الأمان والخصوصية</span><span>‹</span></button>
          <button class="settings-pill-btn" data-sub="web" id="hubBtnWeb" type="button"><span>🌐 إدارة جلسات المتصفح</span><span>‹</span></button>
          <button class="settings-pill-btn" data-sub="resources" id="hubBtnResources" type="button"><span>🏡 موارد لبناء الأسرة المصرية</span><span>‹</span></button>
          <button class="settings-pill-btn" data-sub="about" id="hubBtnAbout" type="button"><span>ℹ️ عن التطبيق</span><span>‹</span></button>
        </div>

        <div id="profileSubAppearance" class="card stack hidden">
          <div class="settings-topbar">
            <button class="btn-cancel-pill btn-sm settings-back-hub" type="button">← الإعدادات</button>
            <h3 id="subAppearanceHeading" style="margin:0;">🎨 المظهر والثيم</h3>
          </div>
          <button class="settings-pill-btn web-theme-group" data-group="calm" id="themeGroupCalmBtn" type="button"><span id="themeGroupCalmLbl">🌿 هادئ ومريح</span><span id="themeGroupCalmVal" class="pill">—</span></button>
          <button class="settings-pill-btn web-theme-group" data-group="romantic" id="themeGroupRomanticBtn" type="button"><span id="themeGroupRomanticLbl">🌹 رومانسي</span><span id="themeGroupRomanticVal" class="pill">—</span></button>
        </div>

        <div id="profileSubLanguage" class="card stack hidden">
          <div class="settings-topbar">
            <button class="btn-cancel-pill btn-sm settings-back-hub" type="button">← الإعدادات</button>
            <h3 id="subLanguageHeading" style="margin:0;">🌐 اللغة والمنطقة</h3>
          </div>
          <button class="settings-radio-pill web-lang-opt" data-lang="AR_EG" type="button"><span>العامية المصرية</span><span></span></button>
          <button class="settings-radio-pill web-lang-opt" data-lang="EN" type="button"><span>English</span><span></span></button>
        </div>

        <div id="profileSubDisplay" class="card stack hidden">
          <div class="settings-topbar">
            <button class="btn-cancel-pill btn-sm settings-back-hub" type="button">← الإعدادات</button>
            <h3 id="subDisplayHeading" style="margin:0;">⚙️ تفضيلات العرض</h3>
          </div>
          <label class="settings-switch-pill"><span id="setFloatingHeartsSubLbl">قلوب الشاشة الرئيسية المتحركة</span><input id="setFloatingHeartsSub" type="checkbox"></label>
          <div class="settings-switch-pill" style="cursor:default;">
            <label for="setTempUnitSelect" id="setTempUnitLbl" style="font-weight:700;">وحدة الحرارة:</label>
            <select id="setTempUnitSelect" class="input-field" style="max-width:170px;border-radius:999px;">
              <option value="C">°C مئوية</option>
              <option value="F">°F فهرنهايت</option>
            </select>
          </div>
          <label class="settings-switch-pill"><span id="setPreviewDayNotifLbl">إظهار عداد الأيام في إشعار الخلفية</span><input id="setPreviewDayNotif" type="checkbox"></label>
          <label class="settings-switch-pill"><span id="setStickerSuggLbl">اقتراح الملصقات الذكي</span><input id="setStickerSuggestions" type="checkbox" checked></label>
          <button type="button" class="settings-pill-btn primary" id="saveDisplaySettingsBtn">حفظ تفضيلات العرض</button>
        </div>

        <div id="profileSubSounds" class="card stack hidden">
          <div class="settings-topbar">
            <button class="btn-cancel-pill btn-sm settings-back-hub" type="button">← الإعدادات</button>
            <h3 id="subSoundsHeading" style="margin:0;">🎵 أصوات التطبيق والموسيقى</h3>
          </div>
          <label class="settings-switch-pill"><span id="setSoundEffectsLbl">المؤثرات الصوتية</span><input id="setSoundEffects" type="checkbox"></label>
          <label class="settings-switch-pill"><span id="setAppMusicLbl">موسيقى التطبيق</span><input id="setAppMusic" type="checkbox"></label>
          <button type="button" class="settings-pill-btn" id="openAppMusicTrackBtn">
            <span id="openAppMusicTrackLbl">اختار موسيقى التطبيق</span>
            <span id="openAppMusicTrackName" class="pill">افتراضى</span>
          </button>
          <div class="settings-pill-btn" id="customRingtoneRow" style="cursor:default;">
            <span id="customRingtoneLbl">نغمة الرنين المخصصة</span>
            <span id="customRingtoneVal" class="pill">النغمة الافتراضية</span>
          </div>
          <button type="button" class="settings-pill-btn primary" id="saveSoundsSettingsBtn">حفظ الأصوات والموسيقى</button>
        </div>

        <div id="profileSubSecurity" class="card stack hidden">
          <div class="settings-topbar">
            <button class="btn-cancel-pill btn-sm settings-back-hub" type="button">← الإعدادات</button>
            <h3 id="subSecurityHeading" style="margin:0;">🔒 الأمان والخصوصية</h3>
          </div>
          <div class="settings-pill-btn" style="cursor:default;"><span id="secPinStatusLbl">قفل التطبيق برمز سري</span><span id="secPinStatusVal" class="pill">—</span></div>
          <div class="settings-pill-btn" style="cursor:default;"><span id="secBioStatusLbl">البصمة</span><span id="secBioStatusVal" class="pill">—</span></div>
          <label class="settings-switch-pill"><span id="setLoginAlertLbl">تنبيه عند تسجيل دخول متصفح جديد</span><input id="setLoginAlert" type="checkbox"></label>
          <button type="button" class="settings-pill-btn primary" id="saveSecuritySettingsBtn">حفظ الأمان</button>
        </div>

        <div id="profileSubAlerts" class="card stack hidden">
          <div class="settings-topbar">
            <button class="btn-cancel-pill btn-sm settings-back-hub" type="button">← الإعدادات</button>
            <h3 id="alertSettingsHeading" style="margin:0;">🔔 إعدادات التنبيهات والطقس</h3>
          </div>
          <label class="settings-switch-pill"><span id="setNotifyChatLbl">تنبيهات رسائل الشات</span><input id="setNotifyChat" type="checkbox"></label>
          <label class="settings-switch-pill"><span id="setNotifyCallsLbl">تنبيهات المكالمات</span><input id="setNotifyCalls" type="checkbox"></label>
          <label class="settings-switch-pill"><span id="setNotifyCalLbl">تذكيرات التقويم والمناسبات</span><input id="setNotifyCal" type="checkbox"></label>
          <label class="settings-switch-pill"><span id="setNotifyHeartLbl">تنبيهات نبضة القلب (بحبك موت)</span><input id="setNotifyHeart" type="checkbox"></label>
          <button type="button" class="settings-pill-btn primary" id="saveAlertSettingsBtn">حفظ إعدادات التنبيهات</button>
        </div>

        <div id="profileSubWeb" class="card stack hidden">
          <div class="settings-topbar">
            <button class="btn-cancel-pill btn-sm settings-back-hub" type="button">← الإعدادات</button>
            <h3 id="subWebHeading" style="margin:0;">🌐 إدارة جلسات المتصفح</h3>
          </div>
          <div class="settings-pill-btn" style="cursor:default;"><span id="deviceInfoRegistered"></span></div>
          <div class="settings-pill-btn" style="cursor:default;"><span id="deviceInfoLastAccess"></span></div>
          <div class="settings-pill-btn" style="cursor:default;"><span id="deviceInfoSessions"></span></div>
          <div class="card stack" style="padding:14px;background:var(--surface-var);border-radius:18px;">
            <h4 id="webBackupHeading" style="margin:0;">🔐 تصدير واستيراد البيانات (.baynana)</h4>
            <p id="backupPhoneNote" style="font-size:12.5px;margin:0;color:var(--muted);">أنشئ كلمة مرور لتشفير ملف التصدير (.baynana) واكتبها عند الاستيراد.</p>
            <div class="stack" style="gap:6px;">
              <input id="webBackupExportPass" class="input-field" type="password" autocomplete="new-password" placeholder="كلمة مرور ملف التصدير (4 أحرف على الأقل)">
              <input id="webBackupExportConfirm" class="input-field" type="password" autocomplete="new-password" placeholder="تأكيد كلمة المرور">
              <button id="webBackupExportBtn" class="btn" type="button">🔐 تشفير وتحميل (.baynana)</button>
            </div>
            <hr style="border:none;border-top:1px solid var(--border);margin:4px 0;">
            <div class="stack" style="gap:6px;">
              <input id="webBackupImportFile" class="input-field" type="file" accept=".baynana,application/octet-stream">
              <input id="webBackupImportPass" class="input-field" type="password" autocomplete="current-password" placeholder="كلمة مرور ملف (.baynana) للاستيراد">
              <button id="webBackupImportBtn" class="btn-outline" type="button">📥 فك التشفير والاستيراد</button>
            </div>
            <div id="webBackupStatus" style="font-size:12.5px;color:var(--muted);"></div>
          </div>
          <div id="webDevicesList" class="stack"></div>
          <button id="revokeAllWebBtn" class="btn-danger-pill" type="button">إنهاء جميع جلسات المتصفح</button>
        </div>

        <div id="profileSubResources" class="card stack hidden">
          <div class="settings-topbar">
            <button class="btn-cancel-pill btn-sm settings-back-hub" type="button">← الإعدادات</button>
            <h3 id="subResourcesHeading" style="margin:0;">🏡 موارد لبناء الأسرة المصرية</h3>
          </div>
          <div class="resource-card">
            <h4 id="resMawaddaTitle" style="margin:0;">💛 مبادرة مودة</h4>
            <p id="resMawaddaSub" style="margin:0;font-size:13px;">توعية وتأهيل الشباب والمقبلين على الزواج للحفاظ على كيان الأسرة المصرية</p>
            <div><a id="resMawaddaLink" class="btn-outline btn-sm" href="https://mawadda-eg.com" target="_blank" rel="noopener noreferrer" style="text-decoration:none;">🔗 mawadda-eg.com</a></div>
          </div>
          <div class="resource-card">
            <h4 id="resSakanTitle" style="margin:0;">🕊️ سكن للإرشاد الأسري</h4>
            <p id="resSakanSub" style="margin:0;font-size:13px;">منصة دار الإفتاء المصرية للإرشاد الأسري وبناء بيت مستقر</p>
            <div><a id="resSakanLink" class="btn-outline btn-sm" href="https://sakan.dar-alifta.org/" target="_blank" rel="noopener noreferrer" style="text-decoration:none;">🔗 sakan.dar-alifta.org</a></div>
          </div>
          <div class="resource-card">
            <h4 id="resAlmentorTitle" style="margin:0;">🎓 منصة المنتور</h4>
            <p id="resAlmentorSub" style="margin:0;font-size:13px;">دورات العلاقات الأسرية والتربية والتفاهم بين الزوجين بالعربية</p>
            <div><a id="resAlmentorLink" class="btn-outline btn-sm" href="https://app.almentor.net/categories/family-relationships" target="_blank" rel="noopener noreferrer" style="text-decoration:none;">🔗 app.almentor.net</a></div>
          </div>
        </div>

        <div id="profileSubAbout" class="card stack hidden">
          <div class="settings-topbar">
            <button class="btn-cancel-pill btn-sm settings-back-hub" type="button">← الإعدادات</button>
            <h3 id="subAboutHeading" style="margin:0;">ℹ️ عن التطبيق</h3>
          </div>
          <div class="about-center-card">
            <svg class="about-dual-hearts" viewBox="0 0 110 90" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">
              <path fill="#C84B6E" d="M44,76 C44,76 14,57 14,36 C14,24 23,16 33,16 C39,16 43.2,19.2 45,23.5 C46.8,19.2 51,16 57,16 C67,16 76,24 76,36 C76,57 44,76 44,76 Z"/>
              <path fill="#F472B6" fill-opacity="0.90" d="M67,78 C67,78 43,63 43,46 C43,36.5 50,30 58.2,30 C62.9,30 66.2,32.5 67.5,35.8 C68.8,32.5 72.1,30 76.8,30 C85,30 92,36.5 92,46 C92,63 67,78 67,78 Z"/>
            </svg>
            <h2 id="aboutAppNameTxt" style="margin:2px 0 0;">بيننا</h2>
            <p id="aboutAppSubTxt" style="margin:0;">مساحة خاصة تجمعكما معاً</p>
            <span id="aboutAppVersionTxt" class="pill">الإصدار 1.0</span>
            <p id="aboutAppDescTxt" style="margin:8px 0 0;max-width:460px;line-height:1.65;color:var(--muted);font-size:14px;"></p>
          </div>
        </div>
      </div>
    </main>
  </div>
</div>

<div id="lightbox" class="lightbox hidden" dir="ltr">
  <button id="lightboxFullscreenBtn" class="lightbox-fs-btn lightbox-hud" type="button" aria-label="Fullscreen" title="Fullscreen">⛶</button>
  <button id="lightboxClose" class="lightbox-close lightbox-hud" type="button" aria-label="Close">✕</button>
  <button id="lightboxPrevBtn" class="lightbox-nav lightbox-prev lightbox-hud hidden" type="button" aria-label="Previous">‹</button>
  <div class="lightbox-stage">
    <img id="lightboxImg" alt="">
    <div id="lightboxVideoWrap" class="lightbox-video-wrap hidden">
      <video id="lightboxVid" playsinline></video>
    </div>
  </div>
  <button id="lightboxNextBtn" class="lightbox-nav lightbox-next lightbox-hud hidden" type="button" aria-label="Next">›</button>
  <div id="lightboxVideoHud" class="lightbox-video-hud lightbox-hud hidden" dir="ltr">
    <div dir="ltr" style="width:100%;">
      <input id="lightboxVidSeek" class="lightbox-seek" dir="ltr" type="range" min="0" max="1000" value="0">
    </div>
    <div class="lightbox-video-controls" style="flex-wrap:wrap;justify-content:center;gap:8px;">
      <button id="lightboxVidRewindBtn" class="lightbox-hud-btn" type="button">-10s</button>
      <button id="lightboxVidPlayBtn" class="lightbox-hud-btn primary" type="button">▶</button>
      <button id="lightboxVidForwardBtn" class="lightbox-hud-btn" type="button">+10s</button>
      <button id="lightboxVidMuteBtn" class="lightbox-hud-btn" type="button">🔊</button>
      <select id="lightboxVidSpeedSelect" class="lightbox-hud-btn" style="min-width:74px;">
        <option value="0.25">0.25x</option>
        <option value="0.5">0.50x</option>
        <option value="0.75">0.75x</option>
        <option value="1" selected>1x</option>
        <option value="1.25">1.25x</option>
        <option value="1.5">1.50x</option>
        <option value="1.75">1.75x</option>
        <option value="2">2x</option>
        <option value="2.25">2.25x</option>
        <option value="2.5">2.50x</option>
        <option value="2.75">2.75x</option>
        <option value="3">3x</option>
      </select>
      <button id="lightboxVidLoopBtn" class="lightbox-hud-btn" type="button">🔁</button>
      <span id="lightboxVidTime" style="font-size:12px;font-weight:700;min-width:86px;text-align:center;">0:00 / 0:00</span>
    </div>
  </div>
  <div class="lightbox-bottom-bar lightbox-hud">
    <button id="lightboxOwnerBadge" class="lightbox-owner-pill hidden" type="button"></button>
    <button id="lightboxDownloadBtn" class="lightbox-dl-btn hidden" type="button">⬇️ حفظ الصورة</button>
    <div id="lightboxCounter" class="lightbox-counter hidden">1 / 1</div>
  </div>
</div>

<div id="personProfileModal" class="web-modal-backdrop top-modal hidden">
  <div class="web-modal-card" style="max-width:440px;text-align:center;">
    <img id="personPopupAvatar" class="profile-popup-avatar hidden" alt="">
    <h2 id="personPopupName" style="margin-bottom:4px;"></h2>
    <div id="personPopupMeta" class="row-wrap" style="justify-content:center;margin:8px 0;"></div>
    <div id="personPopupDetails" class="stack" style="text-align:start;margin:10px 0;"></div>
    <div class="modal-footer-spaced" style="justify-content:center;flex-direction:column;gap:8px;">
      <div id="personPopupCallRow" class="row-wrap hidden" style="width:100%;justify-content:center;">
        <button id="personPopupVoiceCallBtn" class="btn btn-sm" type="button" style="flex:1;">📞 مكالمة صوتية</button>
        <button id="personPopupVideoCallBtn" class="btn btn-sm" type="button" style="flex:1;">📹 مكالمة فيديو</button>
      </div>
      <button id="personProfileCloseBtn" class="btn-cancel-pill" type="button" style="width:100%;">إغلاق</button>
    </div>
  </div>
</div>

<div id="webCallOverlay" class="web-call-overlay hidden" role="dialog" aria-modal="true">
  <img id="webCallRemoteVideo" class="web-call-remote-img hidden" alt="">
  <div id="webCallRemoteScrim" class="web-call-scrim hidden"></div>
  <div id="webCallLocalPip" class="web-call-pip hidden">
    <video id="webCallLocalVideo" autoplay playsinline muted class="mirrored"></video>
  </div>
  <div class="web-call-hud">
    <div id="webCallTopBadge" class="web-call-top-badge hidden">
      <div id="webCallTopNameChip" class="web-call-name-chip hidden"></div>
      <div id="webCallTopSharePill" class="web-call-share-pill hidden">
        <span id="webCallTopShareTxt">مشاركة الشاشة نشطة</span>
        <button id="webCallTopStopShareBtn" class="btn-outline btn-sm" type="button">إيقاف</button>
      </div>
    </div>
    <div id="webCallCenter" class="web-call-center">
      <div id="webCallAvatar" class="web-call-avatar">♡</div>
      <div id="webCallName" class="web-call-name"></div>
      <div id="webCallStatus" class="web-call-status"></div>
      <div id="webCallTimer" class="web-call-timer hidden">00:00</div>
      <div id="webCallSharePill" class="web-call-share-pill hidden">
        <span id="webCallShareTxt">مشاركة الشاشة نشطة</span>
        <button id="webCallStopShareBtn" class="btn-outline btn-sm" type="button">إيقاف</button>
      </div>
    </div>
    <div id="webCallControls" class="web-call-controls">
      <div id="webCallSecRow" class="web-call-sec-row hidden">
        <button id="webCallMuteBtn" class="web-call-sec-btn" type="button" aria-label="Mute">🎤</button>
        <button id="webCallSpeakerBtn" class="web-call-sec-btn" type="button" aria-label="Speaker">🔊</button>
        <button id="webCallVideoBtn" class="web-call-sec-btn" type="button" aria-label="Video">📹</button>
        <button id="webCallScreenBtn" class="web-call-sec-btn" type="button" aria-label="Screen Share">🖥️</button>
        <button id="webCallSwitchCamBtn" class="web-call-sec-btn hidden" type="button" aria-label="Switch Camera">🔄</button>
      </div>
      <div class="web-call-main-row">
        <button id="webCallAnswerBtn" class="web-call-round-btn web-call-answer hidden" type="button" aria-label="Answer">📞</button>
        <button id="webCallEndBtn" class="web-call-round-btn web-call-end" type="button" aria-label="End">✕</button>
      </div>
    </div>
  </div>
</div>

<div id="webDiscordCallDock" class="discord-call-dock hidden" role="region" aria-label="Voice Call">
  <div class="discord-call-left">
    <div class="discord-call-avatars">
      <div id="discordCallAvatar" class="discord-call-av">♡</div>
    </div>
    <div class="discord-call-meta">
      <div class="discord-call-title-row">
        <span id="discordCallDot" class="discord-call-dot"></span>
        <span id="discordCallName"></span>
      </div>
      <div class="discord-call-sub">
        <span id="discordCallStatus"></span>
        <span id="discordCallTimer" class="discord-call-timer hidden">00:00</span>
      </div>
    </div>
  </div>
  <div class="discord-call-actions">
    <button id="discordMuteBtn" class="discord-btn" type="button" aria-label="Mute">🎤</button>
    <button id="discordSpeakerBtn" class="discord-btn" type="button" aria-label="Speaker">🔊</button>
    <button id="discordVideoBtn" class="discord-btn hidden" type="button" aria-label="Video">📹</button>
    <button id="discordScreenBtn" class="discord-btn hidden" type="button" aria-label="Screen Share">🖥️</button>
    <button id="discordEndBtn" class="discord-btn danger" type="button" aria-label="End">✕</button>
  </div>
</div>

<div id="webScreenShareConfirmModal" class="web-modal-backdrop top-modal hidden">
  <div class="web-modal-card" style="max-width:400px;">
    <h3 id="webScreenConfirmTitle" style="margin-top:0;">مشاركة الشاشة</h3>
    <p id="webScreenConfirmBody"></p>
    <div class="modal-footer-spaced">
      <button id="webScreenConfirmCancelBtn" class="btn-cancel-pill" type="button">إلغاء</button>
      <button id="webScreenConfirmOkBtn" class="btn btn-pill" type="button">مشاركة الشاشة</button>
    </div>
  </div>
</div>

<div id="chatComposerModal" class="web-modal-backdrop hidden">
  <div class="web-modal-card">
    <div class="row-wrap" style="justify-content:space-between;">
      <h3 id="composerModalTitle" style="margin:0;">🖼️ معاينة الصور والفيديوهات قبل الإرسال</h3>
      <button id="composerCloseBtn" class="btn-cancel-pill btn-sm" type="button">✕</button>
    </div>
    <div id="composerThumbGrid" class="composer-thumb-grid"></div>
    <input id="batchCaptionInput" class="input-field" style="width:100%;margin:8px 0;" placeholder="اكتب رسالة أو تعليقاً تحت الصور...">
    <div class="modal-footer-spaced">
      <button id="composerAddMoreBtn" class="btn-cancel-pill btn-sm" type="button">➕ إضافة المزيد</button>
      <button id="batchSendBtn" class="btn btn-pill" type="button">إرسال الكل</button>
    </div>
  </div>
</div>

<div id="webPhotoEditorModal" class="web-modal-backdrop top-modal hidden">
  <div class="web-modal-card" style="max-width:740px;">
    <div class="row-wrap" style="justify-content:space-between;">
      <h3 id="photoEditorTitle" style="margin:0;">🎨 تعديل الصورة</h3>
      <button id="editorCloseTopBtn" class="btn-cancel-pill btn-sm" type="button">✕</button>
    </div>
    <div class="editor-canvas-wrap">
      <canvas id="editorCanvas"></canvas>
    </div>
    <input id="editorOverlayFileInput" type="file" accept="image/*" class="hidden">
    <div class="editor-toolbar-slot">
      <div id="editorToolbarRow" class="chip-row" style="justify-content:center;gap:8px;">
        <button id="editorRotateBtn" class="btn-editor-pill" type="button">🔄 تدوير 90°</button>
        <button id="editorDrawBtn" class="btn-editor-pill" type="button">✏️ رسم</button>
        <button id="editorTextBtn" class="btn-editor-pill" type="button">🔤 نص</button>
        <button id="editorStickerBtn" class="btn-editor-pill" type="button">💖 ملصق</button>
        <button id="editorAddPhotoBtn" class="btn-editor-pill" type="button">🖼️ إضافة صورة</button>
        <button id="editorUndoBtn" class="btn-editor-pill" type="button">↩️ تراجع</button>
        <button id="editorRedoBtn" class="btn-editor-pill" type="button">↪️ إعادة</button>
        <button id="editorResetBtn" class="btn-editor-pill" type="button">🧹 مسح</button>
      </div>
      <div id="editorTrashZone" class="editor-trash-zone hidden">🗑️ اسحب هنا للحذف</div>
    </div>
    <div class="modal-footer-spaced">
      <button id="editorCancelBtn" class="btn-cancel-pill" type="button">إلغاء</button>
      <button id="editorSaveBtn" class="btn btn-pill" type="button">✓ حفظ التعديل</button>
    </div>
  </div>
</div>

<div id="webEditorTextModal" class="web-modal-backdrop top-modal hidden">
  <div class="web-modal-card" style="max-width:460px;">
    <h3 id="editorTextModalTitle">🔤 إضافة نص على الصورة</h3>
    <input id="editorTextInput" class="input-field" style="width:100%;margin-top:8px;" placeholder="اكتب النص هنا...">
    <div id="editorTextColorsRow" class="chip-row" style="margin-top:10px;">
      <button type="button" class="btn-editor-pill editor-color-pick active" data-color="#FFFFFF">⬜ أبيض</button>
      <button type="button" class="btn-editor-pill editor-color-pick" data-color="#FF5A8A">💖 وردي</button>
      <button type="button" class="btn-editor-pill editor-color-pick" data-color="#FACC15">💛 ذهبي</button>
      <button type="button" class="btn-editor-pill editor-color-pick" data-color="#111827">⬛ أسود</button>
    </div>
    <label class="settings-switch-pill" style="margin-top:10px;">
      <span id="editorTextFrameToggleLbl">إطار دائري ملون حول النص</span>
      <input id="editorTextFrameToggle" type="checkbox">
    </label>
    <div id="editorTextFrameColorsRow" class="chip-row hidden" style="margin-top:8px;">
      <button type="button" class="btn-editor-pill editor-frame-color-pick active" data-color="#FF5A8A">💖</button>
      <button type="button" class="btn-editor-pill editor-frame-color-pick" data-color="#FFFFFF">⬜</button>
      <button type="button" class="btn-editor-pill editor-frame-color-pick" data-color="#FACC15">💛</button>
      <button type="button" class="btn-editor-pill editor-frame-color-pick" data-color="#38BDF8">💙</button>
      <button type="button" class="btn-editor-pill editor-frame-color-pick" data-color="#111827">⬛</button>
    </div>
    <div class="modal-footer-spaced">
      <button id="editorTextCancelBtn" class="btn-cancel-pill" type="button">إلغاء</button>
      <button id="editorTextConfirmBtn" class="btn btn-pill" type="button">إضافة</button>
    </div>
  </div>
</div>

<div id="webEditorStickerModal" class="web-modal-backdrop top-modal hidden">
  <div class="web-modal-card" style="max-width:560px;">
    <div class="row-wrap" style="justify-content:space-between;margin-bottom:8px;">
      <h3 id="editorStickerModalTitle" style="margin:0;">💖 اختر ملصقاً للصورة</h3>
      <button id="editorStickerCloseBtn" class="btn-cancel-pill btn-sm" type="button">✕</button>
    </div>
    <div id="editorStickerFilterRow" class="emoji-cats"></div>
    <div id="editorStickerGrid" class="web-sticker-grid" style="max-height:320px;"></div>
    <div class="modal-footer-spaced">
      <button id="editorStickerCancelBtn" class="btn-cancel-pill" type="button">إلغاء</button>
    </div>
  </div>
</div>

<div id="batchMediaModal" class="web-modal-backdrop hidden">
  <div class="web-modal-card" style="max-width:780px;">
    <div class="row-wrap" style="justify-content:space-between;">
      <h3 id="batchModalTitle" style="margin:0;">🖼️ الصور والفيديوهات</h3>
      <div class="row-wrap">
        <button id="batchToggleSelectBtn" class="btn-outline btn-sm" type="button">☑️ تحديد</button>
        <button id="batchSelectAllBtn" class="btn-outline btn-sm hidden" type="button">تحديد الكل</button>
        <button id="batchDeleteSelectedBtn" class="btn-danger-pill btn-sm hidden" type="button">🗑️ حذف المحدد</button>
        <button id="batchCloseBtn" class="btn-cancel-pill btn-sm" type="button">✕</button>
      </div>
    </div>
    <div id="batchModalCaption" style="margin-top:6px;font-weight:600;color:var(--primary-dark);"></div>
    <div id="batchModalGrid" class="batch-modal-grid"></div>
  </div>
</div>

<div id="memUploadMetaModal" class="web-modal-backdrop hidden">
  <div class="web-modal-card" style="max-width:540px;">
    <h3 id="memMetaTitle">صور</h3>
    <p id="memMetaCount" style="font-weight:700;color:var(--primary);margin-bottom:4px;"></p>
    <p id="memMetaHint" style="font-size:12px;margin:0 0 8px;"></p>
    <div id="memMetaSelBar" class="sel-bar hidden">
      <span id="memMetaSelCount" style="font-weight:700;font-size:13px;">0</span>
      <button id="memMetaSelectAllBtn" class="btn-outline btn-sm" type="button">تحديد الكل</button>
      <button id="memMetaDeleteSelBtn" class="btn-danger-pill btn-sm" type="button">🗑️ حذف المحدد</button>
      <button id="memMetaCancelSelBtn" class="btn-cancel-pill btn-sm" type="button">إلغاء</button>
    </div>
    <div id="memMetaPreview" class="pending-mem-grid"></div>
    <div class="stack" style="margin-top:10px;">
      <label id="memMetaDateLbl" for="memMetaDateInput" style="font-size:13px;font-weight:700;">تاريخ الإضافة:</label>
      <input id="memMetaDateInput" class="input-field" type="date" lang="en-GB">
      <input id="memMetaCaptionInput" class="input-field" placeholder="تعليق على الصورة أو الصور/الفيديوهات...">
    </div>
    <div class="modal-footer-spaced">
      <button id="memMetaCancelBtn" class="btn-cancel-pill" type="button">إلغاء</button>
      <button id="memMetaConfirmBtn" class="btn" type="button">✓ حفظ</button>
    </div>
  </div>
</div>

<div id="memEditModal" class="web-modal-backdrop hidden">
  <div class="web-modal-card" style="max-width:480px;">
    <h3 id="memEditTitle">✏️ تعديل الذكرى</h3>
    <img id="memEditPreviewImg" class="mem-edit-preview hidden" alt="">
    <div class="stack" style="margin-top:8px;">
      <label id="memEditDateLbl" for="memEditDateInput" style="font-size:13px;font-weight:700;">تاريخ الذكرى:</label>
      <input id="memEditDateInput" class="input-field" type="date" lang="en-GB">
      <input id="memEditCaptionInput" class="input-field" placeholder="تعليق على الذكرى...">
    </div>
    <div class="modal-footer-spaced">
      <button id="memEditPhotoBtn" class="btn-outline" type="button">🎨 تعديل الصورة</button>
      <button id="memEditDeleteBtn" class="btn-outline btn-outline-danger" type="button">🗑️ حذف</button>
    </div>
    <div class="modal-footer-spaced">
      <button id="memEditCancelBtn" class="btn-cancel-pill" type="button">إلغاء</button>
      <button id="memEditSaveBtn" class="btn" type="button">✓ حفظ</button>
    </div>
  </div>
</div>

<div id="memChooseAlbumModal" class="web-modal-backdrop hidden">
  <div class="web-modal-card" style="max-width:460px;">
    <h3 id="memChooseAlbumTitle">📁 اختر ألبوماً</h3>
    <div id="memChooseAlbumList" class="stack" style="margin-top:10px;max-height:50vh;overflow-y:auto;"></div>
    <div class="modal-footer-spaced">
      <button id="memChooseAlbumCancelBtn" class="btn-cancel-pill" type="button">إلغاء</button>
    </div>
  </div>
</div>

<div id="memPickFromStoryModal" class="web-modal-backdrop hidden">
  <div class="web-modal-card" style="max-width:700px;">
    <div class="row-wrap" style="justify-content:space-between;">
      <h3 id="memPickStoryTitle" style="margin:0;">🖼️ اختر من الصور والفيديوهات</h3>
      <button id="memPickStorySelectAllBtn" class="btn-outline btn-sm" type="button">تحديد الكل</button>
    </div>
    <p id="memPickStoryCount" style="margin-top:6px;font-size:13px;font-weight:700;"></p>
    <div id="memPickStoryGrid" class="pick-story-grid"></div>
    <div class="modal-footer-spaced">
      <button id="memPickStoryCancelBtn" class="btn-cancel-pill" type="button">إلغاء</button>
      <button id="memPickStoryConfirmBtn" class="btn" type="button">✓ إضافة للألبوم</button>
    </div>
  </div>
</div>

<div id="memBatchCommentModal" class="web-modal-backdrop hidden">
  <div class="web-modal-card" style="max-width:440px;">
    <h3 id="memBatchCommentTitle">💬 تعليق على الذكرى</h3>
    <input id="memBatchCommentInput" class="input-field" style="width:100%;margin-top:10px;" placeholder="اكتب التعليق هنا...">
    <div class="modal-footer-spaced">
      <button id="memBatchCommentCancelBtn" class="btn-cancel-pill" type="button">إلغاء</button>
      <button id="memBatchCommentConfirmBtn" class="btn" type="button">حفظ</button>
    </div>
  </div>
</div>

<div id="themeSubOptionsModal" class="web-modal-backdrop top-modal hidden">
  <div class="web-modal-card" style="max-width:420px;">
    <h3 id="themeSubOptionsTitle">🎨 اختر الوضع</h3>
    <div class="stack" style="margin-top:10px;">
      <button class="settings-radio-pill theme-sub-opt" data-sub="auto" id="themeSubOptAuto" type="button"><span id="themeSubOptAutoLbl">تلقائي</span><span></span></button>
      <button class="settings-radio-pill theme-sub-opt" data-sub="light" id="themeSubOptLight" type="button"><span id="themeSubOptLightLbl">فاتح</span><span></span></button>
      <button class="settings-radio-pill theme-sub-opt" data-sub="dark" id="themeSubOptDark" type="button"><span id="themeSubOptDarkLbl">غامق</span><span></span></button>
    </div>
    <div class="modal-footer-spaced">
      <button id="themeSubOptionsCancelBtn" class="btn-cancel-pill" type="button">إلغاء</button>
    </div>
  </div>
</div>

<div id="chatMsgMenuModal" class="web-modal-backdrop top-modal hidden">
  <div class="web-modal-card" style="max-width:380px;">
    <h3 id="chatMsgMenuTitle">خيارات الرسالة</h3>
    <div id="chatMsgMenuList" class="stack" style="margin-top:10px;"></div>
    <div class="modal-footer-spaced">
      <button id="chatMsgMenuCancelBtn" class="btn-cancel-pill" type="button">إلغاء</button>
    </div>
  </div>
</div>

<div id="webConfirmModal" class="web-modal-backdrop confirm-modal hidden">
  <div class="web-modal-card" style="max-width:420px;">
    <h3 id="confirmModalTitle">تأكيد الحذف</h3>
    <p id="confirmModalBody" style="margin:8px 0 0;"></p>
    <div class="modal-footer-spaced">
      <button id="confirmModalCancelBtn" class="btn-cancel-pill" type="button">إلغاء</button>
      <button id="confirmModalConfirmBtn" class="btn-danger-pill" type="button">حذف</button>
    </div>
  </div>
</div>

<div id="editProfileModal" class="web-modal-backdrop top-modal hidden">
  <div class="web-modal-card ep-modal-card">
    <div class="ep-modal-head">
      <h2 id="epModalTitle">تعديل بياناتي</h2>
    </div>
    <div class="ep-modal-body">
      <div class="ep-avatar-wrap">
        <img id="epAvatarPreviewImg" class="ep-avatar-img hidden" alt="">
        <div id="epAvatarPreviewPh" class="ep-avatar-ph">👤</div>
        <button id="epAvatarEditBtn" class="ep-avatar-edit-btn" type="button" title="تغيير الصورة">✏️</button>
        <input id="epAvatarFileInput" type="file" accept="image/*" class="hidden">
      </div>
      <div class="ep-field">
        <label id="epNameLabel" for="epNameInput">اسمك إيه؟</label>
        <input id="epNameInput" class="ep-input" maxlength="60" placeholder="اسمك">
      </div>
      <div class="ep-field">
        <label id="epNickLabel" for="epNickInput">اسم الدلع (اختياري)</label>
        <input id="epNickInput" class="ep-input" maxlength="40" placeholder="اسم الدلع (اختياري)">
      </div>
      <div class="ep-field">
        <label id="epStatusLabel" for="epStatusMsgInput">رسالة الحالة</label>
        <div class="ep-status-row">
          <button id="epEmojiBtn" class="ep-emoji-btn" type="button" title="إيموجي الحالة">😊</button>
          <input id="epStatusMsgInput" class="ep-input" maxlength="140" placeholder="رسالة الحالة" style="flex:1;">
        </div>
        <div id="epEmojiDrawer" class="emoji-drawer hidden" style="margin-top:6px;">
          <div id="epEmojiGrid" class="emoji-grid"></div>
        </div>
      </div>
      <div class="ep-field">
        <label id="epGenderLabel">النوع</label>
        <div class="ep-gender-row">
          <button id="epGenderMaleBtn" class="ep-gender-pill" type="button">ذكر</button>
          <button id="epGenderFemaleBtn" class="ep-gender-pill" type="button">أنثى</button>
        </div>
      </div>
      <div class="ep-field">
        <label id="epBirthdayLabel" for="epBirthdayInput">🎂 تاريخ ميلادك</label>
        <input id="epBirthdayInput" class="ep-input" type="date" lang="en-GB">
      </div>
      <div class="ep-field">
        <label id="epAgeLabel" for="epAgeOutput">عمرك</label>
        <input id="epAgeOutput" class="ep-input" type="text" readonly placeholder="—">
      </div>
      <div id="epZodiacCard" class="ep-zodiac-card hidden">
        <img id="epZodiacIconImg" class="ep-zodiac-icon hidden" alt="">
        <span id="epZodiacText"></span>
      </div>
      <div class="ep-field">
        <label id="epGovLabel" for="epGovSelect">المحافظة</label>
        <select id="epGovSelect" class="ep-input"></select>
      </div>
      <div class="ep-field">
        <label id="epCityLabel" for="epCitySelect">المدينة</label>
        <select id="epCitySelect" class="ep-input"></select>
      </div>
      <div class="ep-social-card">
        <div class="ep-social-head">
          <span id="epSocialTitle" style="font-weight:700;font-size:14px;">🔗 روابط السوشيال ميديا</span>
          <button id="epAddSocialBtn" class="btn-outline btn-sm" type="button">+ إضافة رابط سوشيال</button>
        </div>
        <div id="epSocialFormRow" class="hidden stack" style="gap:8px;">
          <input id="epSocialPlatformInput" class="input-field" placeholder="المنصة (Instagram, TikTok...)" maxlength="30">
          <input id="epSocialHandleInput" class="input-field" placeholder="@username أو الرابط" maxlength="200">
          <div class="row-wrap">
            <button id="epSocialConfirmAddBtn" class="btn btn-sm" type="button">إضافة</button>
            <button id="epSocialCancelAddBtn" class="btn-outline btn-sm" type="button">إلغاء</button>
          </div>
        </div>
        <div id="epSocialList" class="stack" style="gap:6px;"></div>
      </div>
    </div>
    <div class="ep-modal-footer">
      <button id="epSaveBtn" class="btn" type="button">حفظ</button>
      <button id="epCancelBtn" class="btn-cancel-pill" type="button">إلغاء</button>
    </div>
  </div>
</div>

<div id="appMusicModal" class="web-modal-backdrop top-modal hidden">
  <div class="web-modal-card stack" style="max-width:420px; width:92%; text-align:center;">
    <h3 id="appMusicModalTitle" style="margin:0;">اختار موسيقى التطبيق</h3>
    <div id="appMusicOptionsList" class="stack" style="gap:10px;">
      <button type="button" class="settings-radio-pill web-music-opt" data-track="DEFAULT"><span>افتراضى</span><span></span></button>
      <button type="button" class="settings-radio-pill web-music-opt" data-track="DEFAULT_2"><span>افتراضى 2</span><span></span></button>
      <button type="button" class="settings-radio-pill web-music-opt" data-track="EGYPTIAN_1"><span>مصرى 1</span><span></span></button>
      <button type="button" class="settings-radio-pill web-music-opt" data-track="EGYPTIAN_2"><span>مصرى 2</span><span></span></button>
    </div>
    <div class="row-wrap" style="justify-content:center; gap:8px; margin-top:4px;">
      <button type="button" id="appMusicModalCloseBtn" class="btn btn-sm" style="min-width:120px;">تم</button>
    </div>
  </div>
</div>

<div id="webAddPackModal" class="web-modal-backdrop top-modal hidden">
  <div class="web-modal-card stack" style="max-width:440px; width:92%;">
    <h3 id="webAddPackTitle" style="margin:0; text-align:center;">إضافة حزمة ملصقات</h3>
    <input id="webNewPackName" class="input-field" maxlength="40" placeholder="اسم الحزمة">
    <div id="webNewPackEmojiRow" class="row-wrap" style="justify-content:center;">
      <button type="button" class="btn-outline btn-sm web-pack-emoji-opt active" data-em="💖">💖</button>
      <button type="button" class="btn-outline btn-sm web-pack-emoji-opt" data-em="🧸">🧸</button>
      <button type="button" class="btn-outline btn-sm web-pack-emoji-opt" data-em="🐰">🐰</button>
      <button type="button" class="btn-outline btn-sm web-pack-emoji-opt" data-em="🐱">🐱</button>
      <button type="button" class="btn-outline btn-sm web-pack-emoji-opt" data-em="😂">😂</button>
      <button type="button" class="btn-outline btn-sm web-pack-emoji-opt" data-em="✨">✨</button>
      <button type="button" class="btn-outline btn-sm web-pack-emoji-opt" data-em="📦">📦</button>
    </div>
    <input id="webPackImagesInput" type="file" accept="image/webp,image/png,image/jpeg,image/gif" multiple class="hidden">
    <input id="webPackZipInput" type="file" accept=".zip,.wastickers,application/zip" class="hidden">
    <button id="webPackPickImagesBtn" type="button" class="btn">اختيار صور / GIF / WebP</button>
    <button id="webPackPickZipBtn" type="button" class="btn-outline">استيراد حزمة ملصقات</button>
    <div class="row-wrap" style="justify-content:center; margin-top:4px;">
      <button id="webAddPackCancelBtn" type="button" class="btn-cancel-pill btn-sm">إلغاء</button>
    </div>
  </div>
</div>

<div id="webHolidaysModal" class="web-modal-backdrop top-modal hidden">
  <div class="web-modal-card stack" style="max-width:440px; width:92%; max-height:82vh;">
    <h3 id="webHolidaysModalTitle" style="margin:0; text-align:center;">🎉 الأعياد الرسمية</h3>
    <div id="webHolidaysModalList" class="stack" style="overflow-y:auto; max-height:58vh; padding-inline-end:2px;"></div>
    <div class="row-wrap" style="justify-content:center; margin-top:4px;">
      <button id="webHolidaysModalCloseBtn" type="button" class="btn-cancel-pill btn-sm">إغلاق</button>
    </div>
  </div>
</div>

<div id="webCalPickerModal" class="web-modal-backdrop top-modal hidden">
  <div class="web-modal-card stack" style="max-width:380px; width:92%;">
    <div class="row-wrap" style="justify-content:space-between;align-items:center;">
      <h3 id="webCalPickerTitle" style="margin:0;">اختر الشهر</h3>
      <button id="webCalPickerYearBtn" type="button" class="web-cal-holidays-btn" style="min-height:40px;padding:4px 14px;"></button>
    </div>
    <div id="webCalPickerGrid" class="web-cal-picker-grid"></div>
    <div class="row-wrap" style="justify-content:center; margin-top:4px;">
      <button id="webCalPickerCloseBtn" type="button" class="btn-cancel-pill btn-sm">إلغاء</button>
    </div>
  </div>
</div>

<div id="webLetterReaderModal" class="web-modal-backdrop top-modal hidden">
  <div id="webLetterReaderCard" class="web-modal-card stack" style="max-width:480px; width:92%;">
    <h3 id="webLetterReaderTitle" style="margin:0;"></h3>
    <div id="webLetterReaderBody" style="white-space:pre-wrap;line-height:1.8;font-size:15px;"></div>
    <div id="webLetterReaderMeta" style="font-size:12.5px;color:var(--muted);"></div>
    <div class="row-wrap" style="justify-content:center; margin-top:8px;">
      <button id="webLetterReaderCloseBtn" type="button" class="btn btn-sm" style="border-radius:999px;min-width:120px;">إغلاق</button>
    </div>
  </div>
</div>

<audio id="webAppMusicAudio" loop preload="none" style="display:none;"></audio>

<div id="heartToast" class="heart-toast hidden"></div>

<script>
(() => {
  const STORAGE_TOKEN_KEY = 'baynana_web_token';
  let requestId = null;
  let sessionToken = null;
  let pollTimer = null;
  let stateTimer = null;
  let activeTab = 'home';
  const navTabOrder = ['home', 'chat', 'calls', 'memories', 'notes', 'calendar', 'letters', 'notifications', 'profile'];
  let settingsSubView = 'account';
  const settingsOrder = ['account', 'hub', 'appearance', 'language', 'display', 'sounds', 'alerts', 'security', 'web', 'resources', 'about'];
  let memSubTab = 'story';
  let openedAlbum = null;
  let memGrid = true;
  let chatFavOnly = false;
  let selectMode = false;
  const selectedMsgIds = new Set();
  const selectedCallIds = new Set();
  let notifSelectMode = false;
  const selectedNotifIds = new Set();
  let memSelectMode = false;
  const selectedMemoryIds = new Set();
  const selectedAlbumIds = new Set();
  let pendingMemUploads = [];
  let editingMemUploadIndex = -1;
  let memUploadSelectMode = false;
  const selectedMemUploadIndices = new Set();
  let editingMemoryItem = null;
  let editingMemoryPhotoDataUrl = null;
  let pendingThemeGroup = 'calm';
  let editorContext = 'chat';
  let pickStoryTargetAlbum = '';
  const selectedPickStoryIds = new Set();
  let chooseAlbumCallback = null;
  let notesSelectMode = false;
  const _webNow = new Date();
  let webCalYear = _webNow.getFullYear();
  let webCalMonth = _webNow.getMonth();
  let webCalSelectedIso = null;
  let webCalPickerShowingYears = false;
  let webCalPickerTempYear = _webNow.getFullYear();
  const webCalYearHolidaysCache = {};
  let lastCalState = null;
  let webLetterMusicTimer = null;
  let webLetterMusicCtx = null;
  const selectedNoteIds = new Set();
  let lettersSelectMode = false;
  const selectedLetterIds = new Set();
  let replyToMsg = null;
  let editingChatMsgId = null;
  let lastSnapshot = null;
  let editingNoteId = null;
  let homeCoverIdx = 0;
  let lightboxGallery = [];
  let lightboxIndex = 0;
  let lightboxZoom = 1;
  let lightboxPanX = 0;
  let lightboxPanY = 0;
  let lightboxHudHidden = false;
  let selectedStatusEmoji = '';
  let lastServerStatus = null;
  let activeEmojiCategoryId = '';
  let requireAppPin = false;
  const blobCache = new Map();
  let isArabic = ${if (arabicDefault) "true" else "false"};
  let activeThemeVariant = 'light';
  let webStickersCache = [];
  let webStickerPacksCache = [];
  let webCustomPacksCache = [];
  let activeStickerDrawerTab = 'stickers';
  let activeStickerMotion = 'static';
  let activeStickerPackFilter = 'all';
  let selectedNewPackEmoji = '💖';
  let activeStickerFilter = 'static';
  let activeEditorStickerFilter = 'static';
  let editorSelectedTextColor = '#FFFFFF';
  let editorSelectedFrameColor = '#FF5A8A';
  let editorSelectedLayerIdx = -1;
  let activeConfirmHandler = null;

  let activeOverlayInfo = null;
  let webAudioCtx = null;
  let prevMsgCount = -1;
  let lastIncomingMsgId = null;
  let prevMsgStatuses = null;
  let lastSentTyping = false;
  let typingKeepaliveTimer = null;
  let floatingHeartsRenderedKey = '';
  const revealedDateMsgIds = new Set();
  let pendingBatchItems = [];
  let editingBatchIndex = -1;
  let batchModalMsgId = null;
  let batchSelectMode = false;
  const selectedBatchItemIds = new Set();
  let editorBaseImg = null;
  let editorRotation = 0;
  let editorZoom = 1;
  let editorPanX = 0;
  let editorPanY = 0;
  let editorDrawMode = false;
  let editorStrokes = [];
  let editorLayers = [];
  let editorUndoStack = [];
  let editorRedoStack = [];
  let lightboxPinchStartDist = 0;
  let lightboxPinchStartZoom = 1;

  const authScreen = document.getElementById('authScreen');
  const appScreen = document.getElementById('appScreen');
  const authSubtitle = document.getElementById('authSubtitle');
  const qrSection = document.getElementById('qrSection');
  const authQrImg = document.getElementById('authQrImg');
  const codeSection = document.getElementById('codeSection');
  const pinInputWrap = document.getElementById('pinInputWrap');
  const codeInput = document.getElementById('codeInput');
  const appPinInput = document.getElementById('appPinInput');
  const verifyBtn = document.getElementById('verifyBtn');
  const retryReqBtn = document.getElementById('retryReqBtn');
  const authError = document.getElementById('authError');
  const lightbox = document.getElementById('lightbox');
  const lightboxImg = document.getElementById('lightboxImg');
  const lightboxVideoWrap = document.getElementById('lightboxVideoWrap');
  const lightboxVid = document.getElementById('lightboxVid');
  const lightboxVideoHud = document.getElementById('lightboxVideoHud');
  const lightboxVidSeek = document.getElementById('lightboxVidSeek');
  const lightboxVidPlayBtn = document.getElementById('lightboxVidPlayBtn');
  const lightboxVidRewindBtn = document.getElementById('lightboxVidRewindBtn');
  const lightboxVidForwardBtn = document.getElementById('lightboxVidForwardBtn');
  const lightboxVidMuteBtn = document.getElementById('lightboxVidMuteBtn');
  const lightboxVidSpeedSelect = document.getElementById('lightboxVidSpeedSelect');
  const lightboxVidLoopBtn = document.getElementById('lightboxVidLoopBtn');
  const lightboxVidTime = document.getElementById('lightboxVidTime');
  const lightboxPrevBtn = document.getElementById('lightboxPrevBtn');
  const lightboxNextBtn = document.getElementById('lightboxNextBtn');
  const lightboxCounter = document.getElementById('lightboxCounter');
  const lightboxOwnerBadge = document.getElementById('lightboxOwnerBadge');
  const lightboxDownloadBtn = document.getElementById('lightboxDownloadBtn');
  const personProfileModal = document.getElementById('personProfileModal');
  const chatComposerModal = document.getElementById('chatComposerModal');
  const webPhotoEditorModal = document.getElementById('webPhotoEditorModal');
  const webEditorTextModal = document.getElementById('webEditorTextModal');
  const webEditorStickerModal = document.getElementById('webEditorStickerModal');
  const batchMediaModal = document.getElementById('batchMediaModal');
  const memUploadMetaModal = document.getElementById('memUploadMetaModal');
  const memEditModal = document.getElementById('memEditModal');
  const memChooseAlbumModal = document.getElementById('memChooseAlbumModal');
  const memPickFromStoryModal = document.getElementById('memPickFromStoryModal');
  const memBatchCommentModal = document.getElementById('memBatchCommentModal');
  const themeSubOptionsModal = document.getElementById('themeSubOptionsModal');
  const chatMsgMenuModal = document.getElementById('chatMsgMenuModal');
  const webConfirmModal = document.getElementById('webConfirmModal');
  const heartToast = document.getElementById('heartToast');

  function openConfirmModal(opts) {
    document.getElementById('confirmModalTitle').textContent = (opts && opts.title) || (isArabic ? 'تأكيد الحذف' : 'Confirm Delete');
    document.getElementById('confirmModalBody').textContent = (opts && opts.body) || (isArabic ? 'هل أنت متأكد أنك تريد الحذف؟' : 'Are you sure you want to delete this?');
    document.getElementById('confirmModalCancelBtn').textContent = (opts && opts.cancelLabel) || (isArabic ? 'إلغاء' : 'Cancel');
    const cBtn = document.getElementById('confirmModalConfirmBtn');
    cBtn.textContent = (opts && opts.confirmLabel) || (isArabic ? 'حذف' : 'Delete');
    cBtn.className = (opts && opts.safeConfirm) ? 'btn' : 'btn-danger-pill';
    activeConfirmHandler = (opts && opts.onConfirm) || null;
    playWebSound('tap');
    webConfirmModal.classList.remove('hidden');
  }
  document.getElementById('confirmModalCancelBtn').addEventListener('click', () => {
    playWebSound('tap');
    activeConfirmHandler = null;
    webConfirmModal.classList.add('hidden');
  });
  document.getElementById('confirmModalConfirmBtn').addEventListener('click', async () => {
    const fn = activeConfirmHandler;
    activeConfirmHandler = null;
    webConfirmModal.classList.add('hidden');
    if (fn) {
      try { await fn(); } catch (_) {}
    }
  });
  webConfirmModal.addEventListener('click', (e) => {
    if (e.target === webConfirmModal) {
      activeConfirmHandler = null;
      webConfirmModal.classList.add('hidden');
    }
  });

  let webSfxBus = null;
  function getWebSfxBus() {
    const AC = window.AudioContext || window.webkitAudioContext;
    if (!AC) return null;
    if (!webAudioCtx) webAudioCtx = new AC();
    if (webAudioCtx.state === 'suspended') webAudioCtx.resume().catch(() => {});
    if (!webSfxBus || webSfxBus.ctx !== webAudioCtx) {
      const input = webAudioCtx.createGain();
      input.gain.value = 0.88;
      const lp = webAudioCtx.createBiquadFilter();
      lp.type = 'lowpass';
      lp.frequency.value = 3400;
      lp.Q.value = 0.7;

      const delay = webAudioCtx.createDelay(1.0);
      delay.delayTime.value = 0.135;
      const fb = webAudioCtx.createGain();
      fb.gain.value = 0.24;
      const echoLp = webAudioCtx.createBiquadFilter();
      echoLp.type = 'lowpass';
      echoLp.frequency.value = 2100;
      const wet = webAudioCtx.createGain();
      wet.gain.value = 0.22;

      input.connect(lp);
      lp.connect(webAudioCtx.destination);
      lp.connect(delay);
      delay.connect(echoLp);
      echoLp.connect(fb);
      fb.connect(delay);
      echoLp.connect(wet);
      wet.connect(webAudioCtx.destination);
      webSfxBus = { ctx: webAudioCtx, input };
    }
    return webSfxBus;
  }

  function playWebSound(kind) {
    if (!lastSnapshot || !lastSnapshot.soundEffectsEnabled) return;
    try {
      const bus = getWebSfxBus();
      if (!bus) return;
      const ctx = bus.ctx;
      const now = ctx.currentTime;
      const note = (freq, start, dur, vol, voice = 'harp', endFreq = null) => {
        const t0 = now + start;
        const t1 = t0 + dur;
        const env = ctx.createGain();
        const atk = voice === 'breath' ? 0.048 : (voice === 'heartbeat' ? 0.024 : 0.018);
        env.gain.setValueAtTime(0.0001, t0);
        env.gain.linearRampToValueAtTime(vol, t0 + atk);
        env.gain.exponentialRampToValueAtTime(0.0001, t1);
        env.connect(bus.input);

        const osc = ctx.createOscillator();
        osc.type = 'sine';
        osc.frequency.setValueAtTime(freq, t0);
        if (endFreq !== null && endFreq !== freq) {
          osc.frequency.exponentialRampToValueAtTime(Math.max(30, endFreq), t1);
        }
        osc.connect(env);
        osc.start(t0);
        osc.stop(t1 + 0.03);

        if (voice === 'harp' || voice === 'musicbox') {
          const ov = ctx.createOscillator();
          const ovG = ctx.createGain();
          ov.type = 'sine';
          ov.frequency.setValueAtTime(freq * 2, t0);
          ovG.gain.setValueAtTime(0.0001, t0);
          ovG.gain.linearRampToValueAtTime(vol * (voice === 'musicbox' ? 0.16 : 0.18), t0 + 0.014);
          ovG.gain.exponentialRampToValueAtTime(0.0001, t0 + dur * (voice === 'musicbox' ? 0.78 : 0.58));
          ov.connect(ovG);
          ovG.connect(bus.input);
          ov.start(t0);
          ov.stop(t1 + 0.02);

          const sh = ctx.createOscillator();
          const shG = ctx.createGain();
          sh.type = 'sine';
          sh.frequency.setValueAtTime(freq * (voice === 'musicbox' ? 1.0032 : 1.0024), t0);
          shG.gain.setValueAtTime(0.0001, t0);
          shG.gain.linearRampToValueAtTime(vol * 0.12, t0 + atk + 0.008);
          shG.gain.exponentialRampToValueAtTime(0.0001, t1);
          sh.connect(shG);
          shG.connect(bus.input);
          sh.start(t0);
          sh.stop(t1 + 0.03);
        }
      };

      if (kind === 'tap') {
        note(698.46, 0, 0.20, 0.14, 'musicbox');
        note(1046.50, 0.018, 0.17, 0.06, 'musicbox');
      } else if (kind === 'tab') {
        note(523.25, 0, 0.24, 0.11, 'breath');
        note(783.99, 0.075, 0.29, 0.13, 'harp');
      } else if (kind === 'send') {
        note(349.23, 0, 0.28, 0.13, 'harp');
        note(440.00, 0.065, 0.32, 0.15, 'harp');
        note(523.25, 0.13, 0.42, 0.16, 'musicbox');
      } else if (kind === 'receive') {
        note(440.00, 0, 0.32, 0.14, 'harp');
        note(523.25, 0.085, 0.36, 0.16, 'musicbox');
        note(659.25, 0.18, 0.50, 0.17, 'musicbox');
      } else if (kind === 'read') {
        note(1046.50, 0, 0.24, 0.10, 'musicbox');
        note(1318.51, 0.085, 0.34, 0.11, 'musicbox');
      } else if (kind === 'heart') {
        note(128.0, 0, 0.16, 0.24, 'heartbeat', 72.0);
        note(152.0, 0.145, 0.18, 0.21, 'heartbeat', 82.0);
        note(349.23, 0.09, 0.44, 0.12, 'harp');
        note(440.00, 0.17, 0.46, 0.13, 'harp');
        note(523.25, 0.25, 0.52, 0.14, 'musicbox');
        note(659.25, 0.34, 0.58, 0.15, 'musicbox');
        note(783.99, 0.43, 0.64, 0.13, 'musicbox');
      } else if (kind === 'heart_curtain') {
        note(261.63, 0, 0.50, 0.11, 'harp');
        note(349.23, 0.075, 0.50, 0.12, 'harp');
        note(440.00, 0.15, 0.52, 0.13, 'harp');
        note(523.25, 0.23, 0.54, 0.14, 'musicbox');
        note(659.25, 0.31, 0.58, 0.15, 'musicbox');
        note(783.99, 0.39, 0.62, 0.13, 'musicbox');
        note(880.00, 0.47, 0.70, 0.12, 'musicbox');
      } else if (kind === 'floating_hearts') {
        note(392.00, 0, 0.36, 0.12, 'harp');
        note(493.88, 0.085, 0.38, 0.13, 'harp');
        note(587.33, 0.17, 0.42, 0.14, 'musicbox');
        note(739.99, 0.255, 0.46, 0.15, 'musicbox');
        note(880.00, 0.34, 0.54, 0.13, 'musicbox');
        note(987.77, 0.43, 0.62, 0.11, 'musicbox');
      } else if (kind === 'letter') {
        note(220.00, 0, 0.66, 0.11, 'breath');
        note(329.63, 0.04, 0.50, 0.13, 'harp');
        note(440.00, 0.14, 0.52, 0.14, 'harp');
        note(554.37, 0.24, 0.56, 0.15, 'musicbox');
        note(659.25, 0.34, 0.62, 0.16, 'musicbox');
        note(830.61, 0.46, 0.76, 0.13, 'musicbox');
      } else if (kind === 'save') {
        note(440.00, 0, 0.28, 0.13, 'harp');
        note(554.37, 0.07, 0.32, 0.14, 'harp');
        note(659.25, 0.14, 0.38, 0.15, 'musicbox');
        note(880.00, 0.22, 0.52, 0.15, 'musicbox');
      } else if (kind === 'swipe') {
        note(329.63, 0, 0.22, 0.12, 'breath', 493.88);
        note(659.25, 0.055, 0.24, 0.07, 'musicbox');
      } else if (kind === 'notification') {
        note(392.00, 0, 0.34, 0.13, 'harp');
        note(587.33, 0.09, 0.38, 0.15, 'musicbox');
        note(739.99, 0.18, 0.44, 0.15, 'musicbox');
        note(880.00, 0.27, 0.58, 0.13, 'musicbox');
      } else if (kind === 'call') {
        note(349.23, 0, 0.46, 0.13, 'harp');
        note(440.00, 0.11, 0.48, 0.14, 'harp');
        note(523.25, 0.22, 0.52, 0.15, 'musicbox');
        note(659.25, 0.33, 0.58, 0.15, 'musicbox');
        note(1046.50, 0.45, 0.74, 0.12, 'musicbox');
      }
    } catch (_) {}
  }

  function showToast(msg) {
    heartToast.textContent = msg;
    heartToast.classList.remove('hidden');
    setTimeout(() => heartToast.classList.add('hidden'), 2600);
  }

  function applyTheme(themeMode) {
    const prefersDark = window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches;
    const isRomanticDay = themeMode === 'ROMANTIC_DAY' || (themeMode === 'ROMANTIC_AUTO' && !prefersDark);
    const isBurgundy = themeMode === 'BURGUNDY' || (themeMode === 'ROMANTIC_AUTO' && prefersDark);
    const useDark = themeMode === 'DARK' || (themeMode === 'AUTO' && prefersDark);
    document.body.classList.toggle('theme-romantic-day', isRomanticDay);
    document.body.classList.toggle('theme-burgundy', isBurgundy);
    document.body.classList.toggle('theme-dark', !isBurgundy && !isRomanticDay && useDark);
    activeThemeVariant = isBurgundy ? 'burgundy' : (isRomanticDay ? 'romantic_day' : (useDark ? 'dark' : 'light'));
  }

  function setLabels(ar) {
    isArabic = !!ar;
    document.title = ar ? 'بيننا' : 'Baynana';
    document.documentElement.lang = ar ? 'ar' : 'en';
    document.documentElement.dir = ar ? 'rtl' : 'ltr';
    document.getElementById('authTitle').textContent = ar ? 'بيننا ويب' : 'Baynana Web';
    document.getElementById('introChip1').textContent = ar ? '💬 شات مشفر' : '💬 Encrypted Chat';
    document.getElementById('introChip2').textContent = ar ? '📸 ذكريات مشتركة' : '📸 Shared Memories';
    document.getElementById('introChip3').textContent = ar ? '📅 تقويم وجوابات' : '📅 Calendar & Letters';
    document.getElementById('authModeQrBtn').textContent = ar ? '📷 إظهار QR' : '📷 Show QR';
    document.getElementById('authModeReqBtn').textContent = ar ? '📲 إرسال طلب للتطبيق' : '📲 Send request to app';
    document.getElementById('qrHintText').textContent = ar
      ? 'أو افتح التطبيق > حسابي > ربط المتصفح بـ QR وامسح الكود'
      : 'Or open Baynana > My Account > Scan Browser QR';
    document.getElementById('appPinPrompt').textContent = ar
      ? 'أدخل رمز قفل التطبيق كمان:'
      : 'Also enter your app lock PIN:';
    document.getElementById('homePhotosTopBtn').textContent = ar ? '🖼️ صور الشاشة الرئيسية' : '🖼️ Home Photos';
    document.getElementById('homeCoversHeading').textContent = ar ? '🖼️ صور الشاشة الرئيسية' : '🖼️ Home Photos';
    document.getElementById('homePhotosFullBtn').textContent = ar ? '⛶ عرض الصور كاملة' : '⛶ View Full Photos';
    document.getElementById('homeCoversEmptyNote').textContent = ar
      ? 'الشاشة الرئيسية مشتركة بينكما — ارفع صور الغلاف من التطبيق لتظهر هنا كاملة.'
      : 'This Home screen is shared — add cover photos from the app to browse them here.';
    const calHolBtn = document.getElementById('webCalHolidaysBtn');
    if (calHolBtn) calHolBtn.textContent = ar ? '🎉 الأعياد الرسمية' : '🎉 Official Holidays';
    const calPrevEl = document.getElementById('webCalPrevBtn');
    if (calPrevEl) calPrevEl.textContent = ar ? '›' : '‹';
    const calNextEl = document.getElementById('webCalNextBtn');
    if (calNextEl) calNextEl.textContent = ar ? '‹' : '›';
    const calHolClose = document.getElementById('webHolidaysModalCloseBtn');
    if (calHolClose) calHolClose.textContent = ar ? 'إغلاق' : 'Close';
    document.getElementById('myAvatar').setAttribute('title', ar ? 'بياناتي' : 'My Info');
    document.getElementById('partnerAvatar').setAttribute('title', ar ? 'بيانات الشريك' : 'Partner Info');
    document.getElementById('tabBtnHome').textContent = ar ? 'الرئيسية' : 'Home';
    document.getElementById('tabBtnChat').textContent = ar ? 'الشات' : 'Chat';
    document.getElementById('tabBtnCalls').textContent = ar ? 'سجل المكالمات' : 'Call Logs';
    document.getElementById('tabBtnMemories').textContent = ar ? 'الذكريات والألبومات' : 'Memories';
    document.getElementById('tabBtnNotes').textContent = ar ? 'الملاحظات' : 'Notes';
    document.getElementById('tabBtnCalendar').textContent = ar ? 'التقويم' : 'Calendar';
    document.getElementById('tabBtnLetters').textContent = ar ? 'جوابات الحب' : 'Love Letters';
    document.getElementById('tabBtnNotifications').textContent = ar ? 'الإشعارات' : 'Notifications';
    document.getElementById('tabBtnProfile').textContent = ar ? 'حسابي' : 'My Account';
    const tbSet = document.getElementById('tabBtnSettings');
    if (tbSet) tbSet.textContent = ar ? '⚙️ الإعدادات' : '⚙️ Settings';
    const myAccH = document.getElementById('myAccountHeading');
    if (myAccH) myAccH.textContent = ar ? '🪪 بياناتي' : '🪪 My Profile';
    const pAccH = document.getElementById('partnerAccountHeading');
    if (pAccH) pAccH.textContent = ar ? '💞 بيانات شريكي' : '💞 Partner Profile';
    const epOpenBtn = document.getElementById('openEditProfileModalBtn');
    if (epOpenBtn) epOpenBtn.textContent = ar ? '✏️ تعديل بياناتي' : '✏️ Edit My Profile';
    document.getElementById('notifScreenHeading').textContent = ar ? '🔔 الإشعارات' : '🔔 Notifications';
    document.getElementById('notifSelectModeBtn').textContent = notifSelectMode ? (ar ? 'إلغاء' : 'Cancel') : (ar ? '☑️ تحديد' : '☑️ Select');
    document.getElementById('notifSelectAllBtn').textContent = ar ? 'تحديد الكل' : 'Select All';
    document.getElementById('notifDeleteSelectedBtn').textContent = ar ? '🗑️ حذف المحدد' : '🗑️ Delete Selected';
    document.getElementById('notifCancelSelectBtn').textContent = ar ? 'إلغاء' : 'Cancel';
    document.getElementById('clearNotifBtn').textContent = ar ? 'مسح الكل' : 'Clear All';
    document.getElementById('homeFloatingHeartsBtn').textContent = ar ? '💕 قلوب الشاشة' : '💕 Screen Hearts';
    document.getElementById('viewMyProfileBtn').textContent = ar ? '🪪 عرض بياناتي' : '🪪 My Details';
    document.getElementById('viewPartnerProfileBtn').textContent = ar ? '💞 بيانات شريكي' : '💞 Partner Details';
    document.getElementById('openSettingsHubBtn').textContent = ar ? '⚙️ الإعدادات' : '⚙️ Settings';
    document.getElementById('callsHeading').textContent = ar ? '📞 سجل المكالمات' : '📞 Call Logs';
    document.getElementById('callsVoiceCallBtn').textContent = ar ? '📞 مكالمة صوتية' : '📞 Voice Call';
    document.getElementById('callsVideoCallBtn').textContent = ar ? '📹 مكالمة فيديو' : '📹 Video Call';
    document.getElementById('callsSelectAllBtn').textContent = ar ? 'تحديد الكل' : 'Select All';
    document.getElementById('callsDeleteSelectedBtn').textContent = ar ? '🗑️ حذف المحدد' : '🗑️ Delete Selected';
    document.getElementById('callsEmptyNote').textContent = ar ? 'مفيش مكالمات مسجلة لسه' : 'No call history yet';
    document.getElementById('personPopupVoiceCallBtn').textContent = ar ? '📞 مكالمة صوتية' : '📞 Voice Call';
    document.getElementById('personPopupVideoCallBtn').textContent = ar ? '📹 مكالمة فيديو' : '📹 Video Call';
    document.getElementById('webCallStopShareBtn').textContent = ar ? 'إيقاف' : 'Stop';
    document.getElementById('webCallTopStopShareBtn').textContent = ar ? 'إيقاف' : 'Stop';
    document.getElementById('chatVoiceCallBtn').title = ar ? 'مكالمة صوتية' : 'Voice Call';
    document.getElementById('chatVideoCallBtn').title = ar ? 'مكالمة فيديو' : 'Video Call';
    document.getElementById('homeCoverDownloadBtn').textContent = ar ? '⬇️ حفظ الصورة' : '⬇️ Save Photo';
    document.getElementById('chatSearchInput').placeholder = ar ? 'ابحث في الرسايل...' : 'Search messages...';
    document.getElementById('chatEditInput').placeholder = ar ? 'تعديل الرسالة...' : 'Edit message...';
    document.getElementById('chatEditSaveBtn').textContent = ar ? 'حفظ' : 'Save';
    document.getElementById('chatEditCancelBtn').textContent = ar ? 'إلغاء' : 'Cancel';
    document.getElementById('pulseBtnTxt').textContent = ar ? 'بحبك موت' : 'Love You Lots';
    document.getElementById('chatInput').placeholder = ar ? 'اكتب رسالة للشريك...' : 'Write a message to your partner...';
    document.getElementById('sendChatBtn').textContent = ar ? 'إرسال' : 'Send';
    const stickerTglBtn = document.getElementById('webStickerToggleBtn');
    stickerTglBtn.setAttribute('title', ar ? 'الملصقات والايموجى' : 'Stickers & Emojis');
    stickerTglBtn.setAttribute('aria-label', ar ? 'الملصقات والايموجى' : 'Stickers & Emojis');
    const stTabBtn = document.getElementById('webStickerTabStickers');
    if (stTabBtn) stTabBtn.textContent = ar ? 'الملصقات والايموجى' : 'Stickers & Emojis';
    const pkTabBtn = document.getElementById('webStickerTabPacks');
    if (pkTabBtn) pkTabBtn.textContent = ar ? 'الحزم' : 'Packs';
    const addPkTitle = document.getElementById('webAddPackTitle');
    if (addPkTitle) addPkTitle.textContent = ar ? 'إضافة حزمة ملصقات' : 'Add Sticker Pack';
    const pkNameIn = document.getElementById('webNewPackName');
    if (pkNameIn) pkNameIn.placeholder = ar ? 'اسم الحزمة' : 'Pack Name';
    const pkImgBtn = document.getElementById('webPackPickImagesBtn');
    if (pkImgBtn) pkImgBtn.textContent = ar ? 'اختيار صور / GIF / WebP' : 'Pick Images / GIF / WebP';
    const pkZipBtn = document.getElementById('webPackPickZipBtn');
    if (pkZipBtn) pkZipBtn.textContent = ar ? 'استيراد حزمة ملصقات' : 'Import Sticker Pack';
    const pkCancelBtn = document.getElementById('webAddPackCancelBtn');
    if (pkCancelBtn) pkCancelBtn.textContent = ar ? 'إلغاء' : 'Cancel';
    const attachBtn = document.getElementById('chatAttachBtn');
    attachBtn.setAttribute('title', ar ? 'إرسال صور / فيديو / ملفات' : 'Send Photos / Videos / Files');
    attachBtn.setAttribute('aria-label', ar ? 'إرسال مرفقات' : 'Attach Media');
    const favOnlyBtn = document.getElementById('chatFavOnlyBtn');
    favOnlyBtn.setAttribute('title', ar ? 'الرسائل المفضلة' : 'Favorite Messages');
    favOnlyBtn.setAttribute('aria-label', ar ? 'الرسائل المفضلة' : 'Favorite Messages');
    const selModeBtn = document.getElementById('chatSelectModeBtn');
    selModeBtn.setAttribute('title', ar ? 'تحديد الرسائل' : 'Select Messages');
    selModeBtn.setAttribute('aria-label', ar ? 'تحديد الرسائل' : 'Select Messages');
    document.getElementById('chatSelectAllBtn').textContent = ar ? 'تحديد الكل' : 'Select All';
    document.getElementById('chatFavSelectedBtn').textContent = ar ? '⭐ المفضلة' : '⭐ Favorite';
    document.getElementById('chatCopySelectedBtn').textContent = ar ? 'نسخ' : 'Copy';
    document.getElementById('chatReplySelectedBtn').textContent = ar ? 'رد' : 'Reply';
    document.getElementById('chatDeleteMeSelectedBtn').textContent = ar ? 'مسح من عندي' : 'Delete for me';
    document.getElementById('chatRecallBothSelectedBtn').textContent = ar ? 'مسح من عند الطرفين' : 'Recall for both';
    document.getElementById('chatCancelSelectBtn').textContent = ar ? 'إلغاء' : 'Cancel';
    document.getElementById('memSubStoryBtn').textContent = ar ? 'الصور والفيديوهات' : 'Photos & Videos';
    document.getElementById('memSubAlbumsBtn').textContent = ar ? 'الألبومات' : 'Albums';
    document.getElementById('memViewModeBtn').textContent = memGrid ? (ar ? 'عرض قائمة' : 'List View') : (ar ? 'عرض شبكة' : 'Grid View');
    document.getElementById('memSelectModeBtn').textContent = memSelectMode ? (ar ? 'إلغاء' : 'Cancel') : (ar ? '☑️ تحديد' : '☑️ Select');
    document.getElementById('memSelectAllBtn').textContent = ar ? 'تحديد الكل' : 'Select All';
    document.getElementById('memAssignAlbumBtn').textContent = ar ? '📁 إضافة لألبوم' : '📁 Add to Album';
    document.getElementById('memFavSelectedBtn').textContent = ar ? '❤️ مفضلة' : '❤️ Favorite';
    document.getElementById('memCommentSelectedBtn').textContent = ar ? '💬 تعليق' : '💬 Comment';
    document.getElementById('memRemoveFromAlbumBtn').textContent = ar ? '📤 إزالة من الألبوم' : '📤 Remove from Album';
    document.getElementById('memDeleteSelectedBtn').textContent = ar ? '🗑️ حذف المحدد' : '🗑️ Delete Selected';
    document.getElementById('memCancelSelectBtn').textContent = ar ? 'إلغاء' : 'Cancel';
    document.getElementById('memCaptionInput').placeholder = ar ? 'تعليق على الصورة أو الفيديو...' : 'Memory caption...';
    document.getElementById('newAlbumNameInput').placeholder = ar ? 'اسم الألبوم الجديد...' : 'New album name...';
    document.getElementById('createAlbumWebBtn').textContent = ar ? 'إنشاء ألبوم' : 'Create Album';
    document.getElementById('memAlbumsAddBtn').textContent = ar ? '➕ إضافة ذكرى لألبوم' : '➕ Add to Album';
    document.getElementById('memAlbumBackBtn').textContent = ar ? '← الألبومات' : '← Albums';
    document.getElementById('memAlbumOpenedAddBtn').textContent = ar ? '➕ إضافة من الصور والفيديوهات' : '➕ Add from Photos & Videos';
    document.getElementById('memPickFileBtn').textContent = ar ? '📸 إضافة صورة / فيديو' : '📸 Add Photo / Video';
    document.getElementById('notesListHeading').textContent = ar ? '📝 الملاحظات' : '📝 Notes';
    document.getElementById('notesSelectModeBtn').textContent = notesSelectMode ? (ar ? 'إلغاء' : 'Cancel') : (ar ? '☑️ تحديد' : '☑️ Select');
    document.getElementById('notesSelectAllBtn').textContent = ar ? 'تحديد الكل' : 'Select All';
    document.getElementById('notesDeleteSelectedBtn').textContent = ar ? '🗑️ حذف المحدد' : '🗑️ Delete Selected';
    document.getElementById('notesCancelSelectBtn').textContent = ar ? 'إلغاء' : 'Cancel';
    document.getElementById('noteTitle').placeholder = ar ? 'عنوان الملاحظة' : 'Note title';
    document.getElementById('noteContent').placeholder = ar ? 'اكتب ملاحظتك هنا...' : 'Write your note...';
    const noteSel = document.getElementById('noteModeSelect');
    if (noteSel && noteSel.options.length >= 2) {
      noteSel.options[0].textContent = ar ? 'نكتب سوا (تعديل مشترك)' : 'Together (Shared edit)';
      noteSel.options[1].textContent = ar ? 'أكتب لوحدي (للقراءة فقط)' : 'Solo (Read only for partner)';
    }
    document.getElementById('noteDraftLbl').textContent = ar ? 'مسودة' : 'Draft';
    document.getElementById('saveNoteBtn').textContent = editingNoteId
      ? (ar ? 'تحديث الملاحظة' : 'Update Note')
      : (ar ? 'حفظ ومشاركة' : 'Save & Share');
    const calKindSel = document.getElementById('calKindSelect');
    if (calKindSel && calKindSel.options.length >= 2) {
      calKindSel.options[0].textContent = ar ? 'موعد' : 'Event';
      calKindSel.options[1].textContent = ar ? 'يوم مميز' : 'Special Day';
    }
    document.getElementById('calShowHomeLbl').textContent = ar ? 'تثبيت في الرئيسية' : 'Show on Home';
    document.getElementById('calRepeatLbl').textContent = ar ? 'يتكرر سنوياً' : 'Repeat Yearly';
    document.getElementById('calTitle').placeholder = ar ? 'عنوان الموعد أو اليوم المميز' : 'Title';
    document.getElementById('calNotes').placeholder = ar ? 'تفاصيل إضافية...' : 'Details...';
    document.getElementById('saveCalBtn').textContent = ar ? 'إضافة للتقويم' : 'Add to Calendar';
    document.getElementById('composeLetterHeading').textContent = ar ? 'اكتب جواب حب جديد 💌' : 'Write a Love Letter 💌';
    document.getElementById('lettersSelectModeBtn').textContent = lettersSelectMode ? (ar ? 'إلغاء' : 'Cancel') : (ar ? '☑️ تحديد' : '☑️ Select');
    document.getElementById('lettersSelectAllBtn').textContent = ar ? 'تحديد الكل' : 'Select All';
    document.getElementById('lettersDeleteSelectedBtn').textContent = ar ? '🗑️ حذف المحدد' : '🗑️ Delete Selected';
    document.getElementById('lettersCancelSelectBtn').textContent = ar ? 'إلغاء' : 'Cancel';
    document.getElementById('letterTitleInput').placeholder = ar ? 'عنوان الجواب...' : 'Letter title...';
    document.getElementById('letterBodyInput').placeholder = ar ? 'اكتب كلامك من قلبك...' : 'Write from the heart...';
    const letStatSel = document.getElementById('letterStationerySelect');
    if (letStatSel && letStatSel.options.length >= 3) {
      letStatSel.options[0].textContent = ar ? 'ورق وردي دافئ' : 'Warm Rose Paper';
      letStatSel.options[1].textContent = ar ? 'ورق كريمي كلاسيك' : 'Classic Cream Paper';
      letStatSel.options[2].textContent = ar ? 'ليلة نجوم' : 'Starlight Night';
    }
    const letMusSel = document.getElementById('letterMusicSelect');
    if (letMusSel && letMusSel.options.length >= 3) {
      letMusSel.options[0].textContent = ar ? 'ضوء القمر' : 'Moonlight';
      letMusSel.options[1].textContent = ar ? 'فالس الورد' : 'Rose Waltz';
      letMusSel.options[2].textContent = ar ? 'بدون موسيقى' : 'No Music';
    }
    const letDelSel = document.getElementById('letterDelaySelect');
    if (letDelSel && letDelSel.options.length >= 5) {
      letDelSel.options[0].textContent = ar ? 'يتفتح دلوقتي' : 'Open right now';
      letDelSel.options[1].textContent = ar ? 'بعد ساعة' : 'After 1 hour';
      letDelSel.options[2].textContent = ar ? 'بعد يوم' : 'After 1 day';
      letDelSel.options[3].textContent = ar ? 'بعد 3 أيام' : 'After 3 days';
      letDelSel.options[4].textContent = ar ? 'بعد أسبوع' : 'After 1 week';
    }
    document.getElementById('sendLetterWebBtn').textContent = ar ? 'إرسال الجواب' : 'Send Love Letter';
    document.getElementById('profileHeading').textContent = ar ? 'حسابي' : 'My Account';
    document.getElementById('profNameInput').placeholder = ar ? 'اسمك' : 'Your name';
    document.getElementById('profNickInput').placeholder = ar ? 'اسم الدلع (اختياري)' : 'Nickname (optional)';
    const profGenSel = document.getElementById('profGenderSelect');
    if (profGenSel && profGenSel.options.length >= 3) {
      profGenSel.options[0].textContent = ar ? 'الجنس: غير محدد' : 'Gender: Not set';
      profGenSel.options[1].textContent = ar ? 'ذكر' : 'Male';
      profGenSel.options[2].textContent = ar ? 'أنثى' : 'Female';
    }
    document.getElementById('saveProfileWebBtn').textContent = ar ? 'حفظ ومزامنة' : 'Save & Sync';
    document.getElementById('settingsBackToAccountBtn').textContent = ar ? '← حسابي' : '← My Account';
    document.getElementById('settingsHubHeading').textContent = ar ? '⚙️ الإعدادات' : '⚙️ Settings';
    document.querySelectorAll('.settings-back-hub').forEach(b => { b.textContent = ar ? '← الإعدادات' : '← Settings'; });
    document.getElementById('hubBtnAppearance').firstElementChild.textContent = ar ? '🎨 المظهر والثيم' : '🎨 Theme & Appearance';
    document.getElementById('hubBtnLanguage').firstElementChild.textContent = ar ? '🌐 اللغة والمنطقة' : '🌐 Language';
    document.getElementById('hubBtnDisplay').firstElementChild.textContent = ar ? '⚙️ تفضيلات العرض' : '⚙️ Display Preferences';
    document.getElementById('hubBtnSounds').firstElementChild.textContent = ar ? '🎵 أصوات التطبيق والموسيقى' : '🎵 App Sounds & Music';
    document.getElementById('hubBtnAlerts').firstElementChild.textContent = ar ? '🔔 التنبيهات والطقس' : '🔔 Alerts & Weather';
    document.getElementById('hubBtnSecurity').firstElementChild.textContent = ar ? '🔒 الأمان والخصوصية' : '🔒 Security & Privacy';
    document.getElementById('hubBtnWeb').firstElementChild.textContent = ar ? '🌐 إدارة جلسات المتصفح' : '🌐 Browser Sessions';
    document.getElementById('hubBtnResources').firstElementChild.textContent = ar ? '🏡 موارد لبناء الأسرة المصرية' : '🏡 Egyptian Family Resources';
    document.getElementById('hubBtnAbout').firstElementChild.textContent = ar ? 'ℹ️ عن التطبيق' : 'ℹ️ About App';
    document.getElementById('subAppearanceHeading').textContent = ar ? '🎨 المظهر والثيم' : '🎨 Theme & Appearance';
    document.getElementById('themeGroupCalmLbl').textContent = ar ? '🌿 هادئ ومريح' : '🌿 Calm & Relaxing';
    document.getElementById('themeGroupRomanticLbl').textContent = ar ? '🌹 رومانسي' : '🌹 Romantic';
    document.getElementById('themeSubOptAutoLbl').textContent = ar ? 'تلقائي' : 'Auto';
    document.getElementById('themeSubOptLightLbl').textContent = ar ? 'فاتح' : 'Light';
    document.getElementById('themeSubOptDarkLbl').textContent = ar ? 'غامق' : 'Dark';
    document.getElementById('themeSubOptionsCancelBtn').textContent = ar ? 'إلغاء' : 'Cancel';
    document.getElementById('subLanguageHeading').textContent = ar ? '🌐 اللغة والمنطقة' : '🌐 Language';
    document.getElementById('subDisplayHeading').textContent = ar ? '⚙️ تفضيلات العرض' : '⚙️ Display Preferences';
    document.getElementById('subSoundsHeading').textContent = ar ? '🎵 أصوات التطبيق والموسيقى' : '🎵 App Sounds & Music';
    document.getElementById('setSoundEffectsLbl').textContent = ar ? 'المؤثرات الصوتية' : 'Sound Effects';
    document.getElementById('setAppMusicLbl').textContent = ar ? 'موسيقى التطبيق' : 'App background music';
    document.getElementById('openAppMusicTrackLbl').textContent = ar ? 'نغمة موسيقى التطبيق' : 'App Music Track';
    document.getElementById('openAppMusicTrackName').textContent = getWebMusicTrackLabel((lastSnapshot && lastSnapshot.appMusicTrack) || 'DEFAULT', ar);
    const rtLbl = document.getElementById('customRingtoneLbl');
    if (rtLbl) rtLbl.textContent = ar ? 'نغمة الرنين المخصصة' : 'Custom Ringtone';
    const rtVal = document.getElementById('customRingtoneVal');
    if (rtVal) {
      const rtName = (lastSnapshot && lastSnapshot.alertSettings && lastSnapshot.alertSettings.customRingtoneName) || '';
      rtVal.textContent = rtName || (ar ? 'النغمة الافتراضية' : 'Default Ringtone');
    }
    const pdTitle = document.getElementById('partnerDisconnectedTitleTxt');
    if (pdTitle) pdTitle.textContent = ar ? 'شريكك قطع الاتصال' : 'Partner Disconnected';
    const pdBody = document.getElementById('partnerDisconnectedBodyTxt');
    if (pdBody) pdBody.textContent = ar
      ? 'شريكك فصل الربط من جهازه. تحب تسيب بياناتك بنفس الصيغة ولا تمسح كل البيانات؟'
      : 'Your partner ended the link. Keep your local data in the same format or wipe everything?';
    const pdKeep = document.getElementById('webDisconnectKeepBtn');
    if (pdKeep) pdKeep.textContent = ar ? 'الاحتفاظ بالبيانات بنفس الصيغة والعودة للربط' : 'Keep Data & Return to Pairing';
    const pdWipe = document.getElementById('webDisconnectWipeBtn');
    if (pdWipe) pdWipe.textContent = ar ? 'مسح بيانات التطبيق بالكامل' : 'Delete All App Data';
    document.getElementById('appMusicModalTitle').textContent = ar ? 'اختار موسيقى التطبيق' : 'Choose App Music';
    document.getElementById('appMusicModalCloseBtn').textContent = ar ? 'تم' : 'Done';
    document.querySelectorAll('.web-music-opt').forEach(btn => {
      const id = btn.dataset.track;
      const lbl = getWebMusicTrackLabel(id, ar);
      if (btn.firstElementChild) btn.firstElementChild.textContent = lbl;
    });
    document.getElementById('setFloatingHeartsSubLbl').textContent = ar ? 'قلوب الشاشة الرئيسية المتحركة' : 'Floating Home Screen hearts';
    document.getElementById('setStickerSuggLbl').textContent = ar ? 'اقتراح الملصقات الذكي' : 'Smart sticker suggestions';
    document.getElementById('saveDisplaySettingsBtn').textContent = ar ? 'حفظ تفضيلات العرض' : 'Save Display Preferences';
    document.getElementById('saveSoundsSettingsBtn').textContent = ar ? 'حفظ الأصوات والموسيقى' : 'Save Sounds & Music';
    document.getElementById('subSecurityHeading').textContent = ar ? '🔒 الأمان والخصوصية' : '🔒 Security & Privacy';
    document.getElementById('secPinStatusLbl').textContent = ar ? 'قفل التطبيق برمز سري' : 'App PIN Lock';
    document.getElementById('secBioStatusLbl').textContent = ar ? 'البصمة' : 'Biometric Lock';
    document.getElementById('setLoginAlertLbl').textContent = ar ? 'تنبيه عند تسجيل دخول متصفح جديد' : 'New browser login alert';
    document.getElementById('saveSecuritySettingsBtn').textContent = ar ? 'حفظ الأمان' : 'Save Security';
    document.getElementById('alertSettingsHeading').textContent = ar ? '🔔 إعدادات التنبيهات والطقس' : '🔔 Alert & Weather Settings';
    document.getElementById('setTempUnitLbl').textContent = ar ? 'وحدة الحرارة:' : 'Temperature Unit:';
    const tempUnitSel = document.getElementById('setTempUnitSelect');
    if (tempUnitSel && tempUnitSel.options.length >= 2) {
      tempUnitSel.options[0].textContent = ar ? '°C مئوية' : '°C Celsius';
      tempUnitSel.options[1].textContent = ar ? '°F فهرنهايت' : '°F Fahrenheit';
    }
    document.getElementById('setNotifyChatLbl').textContent = ar ? 'تنبيهات رسائل الشات' : 'Chat message alerts';
    document.getElementById('setNotifyCallsLbl').textContent = ar ? 'تنبيهات المكالمات' : 'Call alerts';
    document.getElementById('setNotifyCalLbl').textContent = ar ? 'تذكيرات التقويم والمناسبات' : 'Calendar reminders';
    document.getElementById('setNotifyHeartLbl').textContent = ar ? 'تنبيهات نبضة القلب (بحبك موت)' : 'Heart pulse alerts';
    document.getElementById('setPreviewDayNotifLbl').textContent = ar ? 'إظهار عداد الأيام في إشعار الخلفية' : 'Show day count in notification';
    document.getElementById('saveAlertSettingsBtn').textContent = ar ? 'حفظ إعدادات التنبيهات' : 'Save Alert Settings';
    const wbHead = document.getElementById('webBackupHeading');
    if (wbHead) wbHead.textContent = ar ? '🔐 تصدير واستيراد البيانات (.baynana)' : '🔐 Export & Import Data (.baynana)';
    document.getElementById('backupPhoneNote').textContent = ar
      ? 'أنشئ كلمة مرور لتشفير ملف التصدير (.baynana) واكتبها لما تستورد بياناتك.'
      : 'Create a password to encrypt your .baynana export file and enter it when importing.';
    const wbExpP = document.getElementById('webBackupExportPass');
    if (wbExpP) wbExpP.placeholder = ar ? 'كلمة مرور التصدير (4 أحرف على الأقل)' : 'Export password (min 4 chars)';
    const wbExpC = document.getElementById('webBackupExportConfirm');
    if (wbExpC) wbExpC.placeholder = ar ? 'تأكيد كلمة المرور' : 'Confirm password';
    const wbExpB = document.getElementById('webBackupExportBtn');
    if (wbExpB) wbExpB.textContent = ar ? '🔐 تشفير وتحميل (.baynana)' : '🔐 Encrypt & Download (.baynana)';
    const wbImpP = document.getElementById('webBackupImportPass');
    if (wbImpP) wbImpP.placeholder = ar ? 'كلمة مرور ملف (.baynana)' : 'Backup file password';
    const wbImpB = document.getElementById('webBackupImportBtn');
    if (wbImpB) wbImpB.textContent = ar ? '📥 فك التشفير والاستيراد' : '📥 Decrypt & Import';
    document.getElementById('subWebHeading').textContent = ar ? '🌐 إدارة جلسات المتصفح' : '🌐 Browser Sessions';
    document.getElementById('revokeAllWebBtn').textContent = ar ? 'إنهاء جميع جلسات المتصفح' : 'Revoke All Browser Sessions';
    document.getElementById('subResourcesHeading').textContent = ar ? '🏡 موارد لبناء الأسرة المصرية' : '🏡 Egyptian Family Resources';
    document.getElementById('resMawaddaTitle').textContent = ar ? '💛 مبادرة مودة' : '💛 Mawadda Initiative';
    document.getElementById('resMawaddaSub').textContent = ar
      ? 'توعية وتأهيل الشباب والمقبلين على الزواج للحفاظ على كيان الأسرة المصرية'
      : 'Egyptian Ministry program supporting youth and couples in building healthy families';
    document.getElementById('resMawaddaLink').textContent = ar ? '🔗 فتح mawadda-eg.com' : '🔗 Open mawadda-eg.com';
    document.getElementById('resAlmentorTitle').textContent = ar ? '🎓 منصة المنتور' : '🎓 almentor Family & Relationships';
    document.getElementById('resAlmentorSub').textContent = ar
      ? 'دورات العلاقات الأسرية والتربية والتفاهم بين الزوجين بالعربية'
      : 'Arabic courses on family relationships, communication, and parenting';
    document.getElementById('resAlmentorLink').textContent = ar ? '🔗 فتح app.almentor.net' : '🔗 Open app.almentor.net';
    document.getElementById('resSakanTitle').textContent = ar ? '🕊️ سكن للإرشاد الأسري' : '🕊️ Sakan Family Guidance';
    document.getElementById('resSakanSub').textContent = ar
      ? 'منصة دار الإفتاء المصرية للإرشاد الأسري وبناء بيت مستقر'
      : "Egypt's Dar Al-Ifta family counseling & guidance platform";
    document.getElementById('resSakanLink').textContent = ar ? '🔗 فتح sakan.dar-alifta.org' : '🔗 Open sakan.dar-alifta.org';
    document.getElementById('personProfileCloseBtn').textContent = ar ? 'إغلاق' : 'Close';
    document.getElementById('composerModalTitle').textContent = ar ? '🖼️ معاينة الصور والفيديوهات قبل الإرسال' : '🖼️ Preview Photos & Videos';
    document.getElementById('batchCaptionInput').placeholder = ar ? 'اكتب رسالة أو تعليقاً تحت الصور...' : 'Write a caption below media...';
    document.getElementById('composerAddMoreBtn').textContent = ar ? '➕ إضافة المزيد' : '➕ Add More';
    document.getElementById('batchSendBtn').textContent = ar ? 'إرسال الكل' : 'Send All';
    document.getElementById('photoEditorTitle').textContent = ar ? '🎨 تعديل الصورة' : '🎨 Photo Editor';
    document.getElementById('editorRotateBtn').textContent = ar ? '🔄 تدوير 90°' : '🔄 Rotate 90°';
    document.getElementById('editorDrawBtn').textContent = ar ? '✏️ رسم' : '✏️ Draw';
    document.getElementById('editorTextBtn').textContent = ar ? '🔤 نص' : '🔤 Text';
    document.getElementById('editorStickerBtn').textContent = ar ? '💖 ملصق' : '💖 Sticker';
    document.getElementById('editorAddPhotoBtn').textContent = ar ? '🖼️ إضافة صورة' : '🖼️ Add Photo';
    document.getElementById('editorUndoBtn').textContent = ar ? '↩️ تراجع' : '↩️ Undo';
    document.getElementById('editorRedoBtn').textContent = ar ? '↪️ إعادة' : '↪️ Redo';
    document.getElementById('editorResetBtn').textContent = ar ? '🧹 مسح' : '🧹 Reset';
    document.getElementById('editorTrashZone').textContent = ar ? '🗑️ اسحب هنا للحذف' : '🗑️ Drop here to remove';
    document.getElementById('editorCancelBtn').textContent = ar ? 'إلغاء' : 'Cancel';
    document.getElementById('editorSaveBtn').textContent = ar ? '✓ حفظ التعديل' : '✓ Save Edit';
    document.getElementById('editorTextModalTitle').textContent = ar ? '🔤 إضافة نص على الصورة' : '🔤 Add Text Overlay';
    document.getElementById('editorTextInput').placeholder = ar ? 'اكتب النص هنا...' : 'Type your text...';
    document.getElementById('editorTextFrameToggleLbl').textContent = ar ? 'إطار دائري ملون حول النص' : 'Colored rounded frame around text';
    document.getElementById('editorTextCancelBtn').textContent = ar ? 'إلغاء' : 'Cancel';
    document.getElementById('editorTextConfirmBtn').textContent = ar ? 'إضافة' : 'Add';
    document.getElementById('editorStickerModalTitle').textContent = ar ? '💖 اختر ملصقاً للصورة' : '💖 Pick a Sticker';
    document.getElementById('editorStickerCancelBtn').textContent = ar ? 'إلغاء' : 'Cancel';
    document.getElementById('batchModalTitle').textContent = ar ? '🖼️ الصور والفيديوهات' : '🖼️ Photos & Videos';
    document.getElementById('batchToggleSelectBtn').textContent = batchSelectMode ? (ar ? 'إلغاء التحديد' : 'Cancel Select') : (ar ? '☑️ تحديد' : '☑️ Select');
    document.getElementById('batchSelectAllBtn').textContent = ar ? 'تحديد الكل' : 'Select All';
    document.getElementById('batchDeleteSelectedBtn').textContent = ar ? '🗑️ حذف المحدد' : '🗑️ Delete Selected';
    document.getElementById('subAboutHeading').textContent = ar ? 'ℹ️ عن التطبيق' : 'ℹ️ About App';
    document.getElementById('aboutAppNameTxt').textContent = ar ? 'بيننا' : 'Baynana';
    document.getElementById('aboutAppSubTxt').textContent = ar ? 'مساحة خاصة تجمعكما معاً' : 'Your private shared space';
    document.getElementById('aboutAppVersionTxt').textContent = (ar ? 'الإصدار ' : 'Version ') + ((lastSnapshot && lastSnapshot.appVersion) || '1.0');
    document.getElementById('aboutAppDescTxt').textContent = (lastSnapshot && lastSnapshot.aboutAppDescription) || '';
    document.getElementById('memMetaSelectAllBtn').textContent = ar ? 'تحديد الكل' : 'Select All';
    document.getElementById('memMetaDeleteSelBtn').textContent = ar ? '🗑️ حذف المحدد' : '🗑️ Delete Selected';
    document.getElementById('memMetaCancelSelBtn').textContent = ar ? 'إلغاء' : 'Cancel';
    document.getElementById('memMetaDateLbl').textContent = ar ? 'تاريخ الإضافة:' : 'Date Added:';
    document.getElementById('memMetaCaptionInput').placeholder = ar ? 'تعليق على الصورة أو الصور/الفيديوهات...' : 'Caption for selected items...';
    document.getElementById('memMetaCancelBtn').textContent = ar ? 'إلغاء' : 'Cancel';
    document.getElementById('memMetaConfirmBtn').textContent = ar ? '✓ حفظ' : '✓ Save';
    document.getElementById('memEditTitle').textContent = ar ? '✏️ تعديل الذكرى' : '✏️ Edit Memory';
    document.getElementById('memEditDateLbl').textContent = ar ? 'تاريخ الذكرى:' : 'Memory Date:';
    document.getElementById('memEditCaptionInput').placeholder = ar ? 'تعليق على الذكرى...' : 'Caption...';
    document.getElementById('memEditPhotoBtn').textContent = ar ? '🎨 تعديل الصورة' : '🎨 Edit Photo';
    document.getElementById('memEditDeleteBtn').textContent = ar ? '🗑️ حذف' : '🗑️ Delete';
    document.getElementById('memEditCancelBtn').textContent = ar ? 'إلغاء' : 'Cancel';
    document.getElementById('memEditSaveBtn').textContent = ar ? '✓ حفظ' : '✓ Save';
    document.getElementById('memChooseAlbumTitle').textContent = ar ? '📁 اختر ألبوماً' : '📁 Choose Album';
    document.getElementById('memChooseAlbumCancelBtn').textContent = ar ? 'إلغاء' : 'Cancel';
    document.getElementById('memPickStoryTitle').textContent = ar ? '🖼️ اختر من الصور والفيديوهات' : '🖼️ Pick from Photos & Videos';
    document.getElementById('memPickStoryCancelBtn').textContent = ar ? 'إلغاء' : 'Cancel';
    document.getElementById('memPickStoryConfirmBtn').textContent = ar ? '✓ إضافة للألبوم' : '✓ Add to Album';
    document.getElementById('memBatchCommentTitle').textContent = ar ? '💬 تعليق على الذكرى' : '💬 Memory Caption';
    document.getElementById('memBatchCommentInput').placeholder = ar ? 'اكتب التعليق هنا...' : 'Write caption here...';
    document.getElementById('memBatchCommentCancelBtn').textContent = ar ? 'إلغاء' : 'Cancel';
    document.getElementById('memBatchCommentConfirmBtn').textContent = ar ? 'حفظ' : 'Save';
    document.getElementById('chatMsgMenuTitle').textContent = ar ? 'خيارات الرسالة' : 'Message Options';
    document.getElementById('chatMsgMenuCancelBtn').textContent = ar ? 'إلغاء' : 'Cancel';
  }
  setLabels(isArabic);

  async function downloadAuthMedia(mediaUrl, fileName) {
    if (!mediaUrl || !sessionToken) return;
    try {
      let objUrl = blobCache.get(mediaUrl);
      if (!objUrl) {
        const res = await apiFetch(mediaUrl);
        const blob = await res.blob();
        objUrl = URL.createObjectURL(blob);
        blobCache.set(mediaUrl, objUrl);
      }
      const a = document.createElement('a');
      a.href = objUrl;
      a.download = fileName || ('baynana_photo_' + Date.now() + '.jpg');
      document.body.appendChild(a);
      a.click();
      a.remove();
      playWebSound('save');
      showToast(isArabic ? '✓ جاري حفظ الصورة' : '✓ Saving photo');
    } catch (_) {
      showToast(isArabic ? 'فشل تحميل الصورة' : 'Failed to save photo');
    }
  }

  function openPersonProfile(isPartner) {
    if (!lastSnapshot) return;
    const p = isPartner ? lastSnapshot.partner : lastSnapshot.me;
    if (!p) return;
    playWebSound('tap');
    const avEl = document.getElementById('personPopupAvatar');
    if (p.avatarUrl) {
      loadAuthMedia(avEl, p.avatarUrl, false);
      avEl.classList.remove('hidden');
      avEl.classList.toggle('online', isPartner && !!lastSnapshot.partnerOnline);
      avEl.onclick = () => {
        personProfileModal.classList.add('hidden');
        openGalleryLightbox([{ url: p.avatarUrl, ownerLabel: p.name, ownerIsPartner: !!isPartner }], 0);
      };
    } else {
      avEl.classList.add('hidden');
    }
    document.getElementById('personPopupName').textContent = p.name || '';
    const metaBox = document.getElementById('personPopupMeta');
    metaBox.textContent = '';
    const addPill = (txt, imgUrl = '') => {
      const sp = document.createElement('span');
      sp.className = 'pill';
      if (imgUrl) {
        const im = document.createElement('img');
        im.src = imgUrl;
        im.style.width = '18px';
        im.style.height = '18px';
        im.style.objectFit = 'contain';
        sp.appendChild(im);
      }
      const t = document.createElement('span');
      t.textContent = txt;
      sp.appendChild(t);
      metaBox.appendChild(sp);
    };
    if (p.gender === 'MALE' || p.gender === 'FEMALE') {
      addPill(p.gender === 'MALE' ? (isArabic ? '👨 ذكر' : '👨 Male') : (isArabic ? '👩 أنثى' : '👩 Female'));
    }
    if (p.age !== null && p.age !== undefined) {
      addPill(isArabic ? (p.age + ' سنة') : ('Age ' + p.age));
    }
    if (p.birthdayText) {
      addPill('🎂 ' + p.birthdayText);
    }
    if (p.zodiac) {
      const zImg = '/zodiac/' + encodeURIComponent(activeThemeVariant) + '/' + encodeURIComponent(p.zodiac.id) + '.png';
      addPill(isArabic ? p.zodiac.nameAr : p.zodiac.nameEn, zImg);
    }
    const detBox = document.getElementById('personPopupDetails');
    detBox.textContent = '';
    const st = [p.statusEmoji, p.statusMessage].filter(Boolean).join(' ');
    const weatherConnected = !!(lastSnapshot && lastSnapshot.weatherOnline !== false) && navigator.onLine !== false;
    const wth = weatherConnected
      ? [p.weather, p.weatherDisplay, p.condition].filter(Boolean).join(' ')
      : (isArabic ? 'غير متصل بالإنترنت' : 'Offline');
    for (const rowTxt of [
      st ? ('✨ ' + st) : '',
      p.location ? ('📍 ' + p.location) : '',
      wth ? ((weatherConnected ? '☁️ ' : '📵 ') + wth) : ''
    ]) {
      if (!rowTxt) continue;
      const dRow = document.createElement('div');
      dRow.className = 'pill';
      dRow.style.width = '100%';
      dRow.textContent = rowTxt;
      detBox.appendChild(dRow);
    }
    const callRow = document.getElementById('personPopupCallRow');
    if (callRow) {
      callRow.classList.toggle('hidden', !isPartner);
    }
    personProfileModal.classList.remove('hidden');
  }
  document.getElementById('personProfileCloseBtn').addEventListener('click', () => {
    playWebSound('tap');
    personProfileModal.classList.add('hidden');
  });
  personProfileModal.addEventListener('click', (e) => {
    if (e.target === personProfileModal) personProfileModal.classList.add('hidden');
  });

  function formatVidTime(sec) {
    const s = Math.max(0, Math.floor(sec || 0));
    const m = Math.floor(s / 60);
    const r = s % 60;
    return m + ':' + (r < 10 ? '0' : '') + r;
  }

  function closeLightbox() {
    try { lightboxVid.pause(); } catch (_) {}
    lightboxVid.removeAttribute('src');
    lightbox.classList.remove('is-interacting');
    if (document.fullscreenElement === lightbox && document.exitFullscreen) {
      document.exitFullscreen().catch(() => {});
    }
    lightbox.classList.add('hidden');
    document.body.style.overflow = '';
    heartPuff();
  }

  function clampLightboxPan() {
    if (lightboxZoom <= 1.02) {
      lightboxPanX = 0;
      lightboxPanY = 0;
      return;
    }
    const maxX = Math.max(0, (window.innerWidth * (lightboxZoom - 1)) / 2);
    const maxY = Math.max(0, (window.innerHeight * (lightboxZoom - 1)) / 2);
    lightboxPanX = Math.max(-maxX, Math.min(maxX, lightboxPanX));
    lightboxPanY = Math.max(-maxY, Math.min(maxY, lightboxPanY));
  }

  function applyLightboxZoomAndHud() {
    if (lightboxZoom <= 1.02) {
      lightboxZoom = 1;
      lightboxPanX = 0;
      lightboxPanY = 0;
    } else {
      clampLightboxPan();
    }
    const tf = 'translate(' + lightboxPanX + 'px, ' + lightboxPanY + 'px) scale(' + lightboxZoom + ')';
    lightboxImg.style.transform = tf;
    lightboxImg.style.cursor = lightboxZoom > 1.05 ? 'grab' : 'zoom-in';
    lightboxVid.style.transform = tf;
    lightboxVid.style.cursor = lightboxZoom > 1.05 ? 'grab' : 'zoom-in';
    const hideAll = lightboxHudHidden || lightboxZoom > 1.05;
    lightbox.classList.toggle('hud-hidden', hideAll);
  }

  function updateVideoHudState() {
    const cur = lightboxVid.currentTime || 0;
    const dur = isFinite(lightboxVid.duration) ? lightboxVid.duration : 0;
    lightboxVidPlayBtn.textContent = lightboxVid.paused ? '▶' : '⏸';
    lightboxVidMuteBtn.textContent = lightboxVid.muted ? '🔇' : '🔊';
    lightboxVidLoopBtn.classList.toggle('primary', !!lightboxVid.loop);
    if (dur > 0) {
      lightboxVidSeek.value = String(Math.round((cur / dur) * 1000));
    } else {
      lightboxVidSeek.value = '0';
    }
    lightboxVidTime.textContent = formatVidTime(cur) + ' / ' + formatVidTime(dur);
  }

  function renderLightboxSlide() {
    if (!lightboxGallery.length) return;
    try { lightboxVid.pause(); } catch (_) {}
    const total = lightboxGallery.length;
    lightboxIndex = ((lightboxIndex % total) + total) % total;
    lightboxZoom = 1;
    lightboxPanX = 0;
    lightboxPanY = 0;
    const item = lightboxGallery[lightboxIndex];
    const isVid = !!item.isVideo;
    lightboxImg.classList.toggle('hidden', isVid);
    lightboxVideoWrap.classList.toggle('hidden', !isVid);
    lightboxVideoHud.classList.toggle('hidden', !isVid);

    if (isVid) {
      lightboxVid.muted = false;
      lightboxVid.playbackRate = parseFloat(lightboxVidSpeedSelect.value) || 1;
      lightboxVidLoopBtn.classList.toggle('primary', !!lightboxVid.loop);
      if (item.url) {
        loadAuthMedia(lightboxVid, item.url, false);
      } else if (item.src) {
        lightboxVid.src = item.src;
      }
      lightboxVid.play().catch(() => {});
      updateVideoHudState();
    } else {
      lightboxVid.removeAttribute('src');
      if (item.url) {
        loadAuthMedia(lightboxImg, item.url, false);
      } else if (item.src) {
        lightboxImg.src = item.src;
      }
    }
    const multi = total > 1;
    lightboxPrevBtn.classList.toggle('hidden', !multi);
    lightboxNextBtn.classList.toggle('hidden', !multi);
    lightboxCounter.classList.toggle('hidden', !multi);
    if (multi) {
      lightboxCounter.textContent = (lightboxIndex + 1) + ' / ' + total;
    }
    if (item.ownerLabel) {
      lightboxOwnerBadge.textContent = '👤 ' + item.ownerLabel;
      lightboxOwnerBadge.classList.remove('hidden');
      lightboxOwnerBadge.onclick = (e) => {
        e.stopPropagation();
        openPersonProfile(!!item.ownerIsPartner);
      };
    } else {
      lightboxOwnerBadge.classList.add('hidden');
      lightboxOwnerBadge.onclick = null;
    }
    const dlUrl = item.url || item.src || '';
    if (dlUrl) {
      lightboxDownloadBtn.classList.remove('hidden');
      lightboxDownloadBtn.textContent = isVid
        ? (isArabic ? '⬇️ حفظ الفيديو' : '⬇️ Save Video')
        : (isArabic ? '⬇️ حفظ الصورة' : '⬇️ Save Photo');
      lightboxDownloadBtn.onclick = (e) => {
        e.stopPropagation();
        downloadAuthMedia(dlUrl, (isVid ? 'baynana_video_' : 'baynana_photo_') + (item.id || lightboxIndex) + (isVid ? '.mp4' : '.jpg'));
      };
    } else {
      lightboxDownloadBtn.classList.add('hidden');
    }
    applyLightboxZoomAndHud();
  }

  function openGalleryLightbox(items, startIndex = 0) {
    if (!items || !items.length) return;
    lightboxGallery = items;
    lightboxIndex = startIndex;
    lightboxHudHidden = false;
    lightboxZoom = 1;
    lightboxPanX = 0;
    lightboxPanY = 0;
    renderLightboxSlide();
    lightbox.classList.remove('hidden');
    document.body.style.overflow = 'hidden';
    heartPuff();
  }

  function openSingleLightbox(src, ownerLabel = '', ownerIsPartner = false, isVideo = false) {
    if (!src) return;
    openGalleryLightbox([{ src, ownerLabel, ownerIsPartner, isVideo: !!isVideo }], 0);
  }

  function stepLightbox(delta) {
    if (lightboxGallery.length <= 1) return;
    lightboxIndex += delta;
    renderLightboxSlide();
  }

  const lightboxFullscreenBtn = document.getElementById('lightboxFullscreenBtn');
  if (lightboxFullscreenBtn) {
    lightboxFullscreenBtn.addEventListener('click', (e) => {
      e.stopPropagation();
      playWebSound('tap');
      if (document.fullscreenElement === lightbox) {
        if (document.exitFullscreen) document.exitFullscreen().catch(() => {});
      } else if (lightbox.requestFullscreen) {
        lightbox.requestFullscreen().catch(() => {});
      }
    });
  }

  document.getElementById('lightboxClose').addEventListener('click', (e) => {
    e.stopPropagation();
    playWebSound('tap');
    closeLightbox();
  });

  function bindLightboxZoomTarget(targetEl) {
    let panDragging = false;
    let moved = false;
    let startX = 0;
    let startY = 0;
    let lastTapTime = 0;
    let lastTapX = 0;
    let lastTapY = 0;

    function toggleFocalZoom(clientX, clientY) {
      lightbox.classList.remove('is-interacting');
      if (lightboxZoom > 1.25) {
        lightboxZoom = 1;
        lightboxPanX = 0;
        lightboxPanY = 0;
      } else {
        const targetZoom = 3.2;
        const dx = clientX - window.innerWidth / 2;
        const dy = clientY - window.innerHeight / 2;
        lightboxZoom = targetZoom;
        lightboxPanX = -dx * (targetZoom - 1);
        lightboxPanY = -dy * (targetZoom - 1);
      }
      applyLightboxZoomAndHud();
    }

    targetEl.addEventListener('pointerdown', (e) => {
      if (e.pointerType === 'touch' && lightboxPinchStartDist > 0) return;
      startX = e.clientX;
      startY = e.clientY;
      moved = false;
      if (lightboxZoom > 1.05) {
        panDragging = true;
        lightbox.classList.add('is-interacting');
      }
    });
    targetEl.addEventListener('pointermove', (e) => {
      if (!panDragging) return;
      const dx = e.clientX - startX;
      const dy = e.clientY - startY;
      if (Math.hypot(dx, dy) > 4) moved = true;
      lightboxPanX += dx;
      lightboxPanY += dy;
      startX = e.clientX;
      startY = e.clientY;
      applyLightboxZoomAndHud();
    });
    targetEl.addEventListener('pointerup', () => {
      panDragging = false;
      lightbox.classList.remove('is-interacting');
    });
    targetEl.addEventListener('pointercancel', () => {
      panDragging = false;
      lightbox.classList.remove('is-interacting');
    });
    targetEl.addEventListener('click', (e) => {
      e.stopPropagation();
      if (moved) { moved = false; return; }
      lightboxHudHidden = !lightboxHudHidden;
      applyLightboxZoomAndHud();
    });
    targetEl.addEventListener('dblclick', (e) => {
      e.stopPropagation();
      toggleFocalZoom(e.clientX, e.clientY);
    });
    targetEl.addEventListener('touchstart', (e) => {
      if (e.touches && e.touches.length === 2) {
        panDragging = false;
        lightbox.classList.add('is-interacting');
        const dx = e.touches[0].clientX - e.touches[1].clientX;
        const dy = e.touches[0].clientY - e.touches[1].clientY;
        lightboxPinchStartDist = Math.hypot(dx, dy);
        lightboxPinchStartZoom = lightboxZoom;
      }
    }, { passive: true });
    targetEl.addEventListener('touchmove', (e) => {
      if (e.touches && e.touches.length === 2 && lightboxPinchStartDist > 0) {
        e.preventDefault();
        const dx = e.touches[0].clientX - e.touches[1].clientX;
        const dy = e.touches[0].clientY - e.touches[1].clientY;
        const dist = Math.hypot(dx, dy);
        lightboxZoom = Math.max(1, Math.min(8, +(lightboxPinchStartZoom * (dist / lightboxPinchStartDist)).toFixed(2)));
        applyLightboxZoomAndHud();
      }
    }, { passive: false });
    targetEl.addEventListener('touchend', (e) => {
      if (!e.touches || e.touches.length < 2) {
        lightboxPinchStartDist = 0;
        lightbox.classList.remove('is-interacting');
      }
      if (e.changedTouches && e.changedTouches.length === 1 && (!e.touches || e.touches.length === 0)) {
        const now = Date.now();
        const t = e.changedTouches[0];
        if (now - lastTapTime < 280 && Math.hypot(t.clientX - lastTapX, t.clientY - lastTapY) < 36) {
          lastTapTime = 0;
          e.preventDefault();
          toggleFocalZoom(t.clientX, t.clientY);
        } else {
          lastTapTime = now;
          lastTapX = t.clientX;
          lastTapY = t.clientY;
        }
      }
    }, { passive: false });
  }
  bindLightboxZoomTarget(lightboxImg);
  bindLightboxZoomTarget(lightboxVid);

  lightboxVid.addEventListener('loadedmetadata', updateVideoHudState);
  lightboxVid.addEventListener('timeupdate', updateVideoHudState);
  lightboxVid.addEventListener('play', updateVideoHudState);
  lightboxVid.addEventListener('pause', updateVideoHudState);
  lightboxVid.addEventListener('ended', updateVideoHudState);

  lightboxVidPlayBtn.addEventListener('click', (e) => {
    e.stopPropagation();
    playWebSound('tap');
    if (lightboxVid.paused) lightboxVid.play().catch(() => {});
    else lightboxVid.pause();
    updateVideoHudState();
  });
  lightboxVidRewindBtn.addEventListener('click', (e) => {
    e.stopPropagation();
    playWebSound('tap');
    lightboxVid.currentTime = Math.max(0, (lightboxVid.currentTime || 0) - 10);
    updateVideoHudState();
  });
  lightboxVidForwardBtn.addEventListener('click', (e) => {
    e.stopPropagation();
    playWebSound('tap');
    const dur = isFinite(lightboxVid.duration) ? lightboxVid.duration : 0;
    lightboxVid.currentTime = dur > 0 ? Math.min(dur, (lightboxVid.currentTime || 0) + 10) : (lightboxVid.currentTime || 0) + 10;
    updateVideoHudState();
  });
  lightboxVidMuteBtn.addEventListener('click', (e) => {
    e.stopPropagation();
    playWebSound('tap');
    lightboxVid.muted = !lightboxVid.muted;
    updateVideoHudState();
  });
  lightboxVidSpeedSelect.addEventListener('change', (e) => {
    e.stopPropagation();
    lightboxVid.playbackRate = parseFloat(lightboxVidSpeedSelect.value) || 1;
    playWebSound('tap');
  });
  lightboxVidSpeedSelect.addEventListener('click', (e) => e.stopPropagation());
  lightboxVidLoopBtn.addEventListener('click', (e) => {
    e.stopPropagation();
    playWebSound('tap');
    lightboxVid.loop = !lightboxVid.loop;
    lightboxVidLoopBtn.classList.toggle('primary', !!lightboxVid.loop);
  });
  lightboxVidSeek.addEventListener('input', (e) => {
    e.stopPropagation();
    const dur = isFinite(lightboxVid.duration) ? lightboxVid.duration : 0;
    if (dur > 0) {
      lightboxVid.currentTime = (Number(lightboxVidSeek.value) / 1000) * dur;
      updateVideoHudState();
    }
  });
  lightboxVideoHud.addEventListener('click', (e) => e.stopPropagation());

  lightbox.addEventListener('wheel', (e) => {
    if (lightbox.classList.contains('hidden')) return;
    e.preventDefault();
    const prevZoom = lightboxZoom;
    const delta = e.deltaY < 0 ? 0.35 : -0.35;
    const nextZoom = Math.max(1, Math.min(8, +(prevZoom + delta).toFixed(2)));
    if (nextZoom !== prevZoom) {
      const dx = e.clientX - window.innerWidth / 2;
      const dy = e.clientY - window.innerHeight / 2;
      const ratio = nextZoom / prevZoom;
      lightboxPanX = (lightboxPanX - dx) * ratio + dx;
      lightboxPanY = (lightboxPanY - dy) * ratio + dy;
      lightboxZoom = nextZoom;
      lightbox.classList.remove('is-interacting');
      applyLightboxZoomAndHud();
    }
  }, { passive: false });
  lightboxPrevBtn.addEventListener('click', (e) => { e.stopPropagation(); stepLightbox(-1); });
  lightboxNextBtn.addEventListener('click', (e) => { e.stopPropagation(); stepLightbox(1); });
  lightbox.addEventListener('click', (e) => { if (e.target === lightbox || e.target.classList.contains('lightbox-stage')) closeLightbox(); });
  document.addEventListener('keydown', (e) => {
    if (!webConfirmModal.classList.contains('hidden')) {
      if (e.key === 'Escape') { activeConfirmHandler = null; webConfirmModal.classList.add('hidden'); }
      return;
    }
    if (e.key === 'Escape') {
      if (!chatMsgMenuModal.classList.contains('hidden')) { chatMsgMenuModal.classList.add('hidden'); return; }
      if (!themeSubOptionsModal.classList.contains('hidden')) { themeSubOptionsModal.classList.add('hidden'); return; }
      if (!memEditModal.classList.contains('hidden')) { memEditModal.classList.add('hidden'); return; }
      if (!memUploadMetaModal.classList.contains('hidden')) { memUploadMetaModal.classList.add('hidden'); return; }
      if (!memChooseAlbumModal.classList.contains('hidden')) { memChooseAlbumModal.classList.add('hidden'); return; }
      if (!memPickFromStoryModal.classList.contains('hidden')) { memPickFromStoryModal.classList.add('hidden'); return; }
      if (!memBatchCommentModal.classList.contains('hidden')) { memBatchCommentModal.classList.add('hidden'); return; }
    }
    if (!personProfileModal.classList.contains('hidden')) {
      if (e.key === 'Escape') personProfileModal.classList.add('hidden');
      return;
    }
    if (lightbox.classList.contains('hidden')) return;
    if (e.key === 'Escape') closeLightbox();
    else if (e.key === 'ArrowLeft') stepLightbox(-1);
    else if (e.key === 'ArrowRight') stepLightbox(1);
  });

  async function enterSession(token) {
    sessionToken = token;
    try { localStorage.setItem(STORAGE_TOKEN_KEY, token); } catch (_) {}
    codeInput.value = '';
    appPinInput.value = '';
    clearInterval(pollTimer);
    authScreen.classList.add('hidden');
    appScreen.classList.remove('hidden');
    await refreshState(true);
    loadWebStickers();
    scheduleStateRefresh();
  }

  // Battery-friendly polling: 3s while the tab is visible, 20s while it is hidden (the phone is the server).
  function scheduleStateRefresh() {
    clearTimeout(stateTimer);
    if (!sessionToken) return;
    stateTimer = setTimeout(async () => {
      try { await refreshState(false); } catch (_) {}
      scheduleStateRefresh();
    }, document.hidden ? 20000 : 3000);
  }

  document.addEventListener('visibilitychange', () => {
    if (!sessionToken) return;
    if (document.hidden) {
      scheduleStateRefresh();
    } else {
      clearTimeout(stateTimer);
      refreshState(false).catch(() => {}).then(scheduleStateRefresh);
    }
  });

  async function startupResumeOrRequest() {
    let saved = null;
    try { saved = localStorage.getItem(STORAGE_TOKEN_KEY); } catch (_) {}
    if (saved && saved.length >= 32) {
      try {
        const res = await fetch('/api/auth/resume', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ token: saved })
        });
        if (res.ok) {
          await enterSession(saved);
          return;
        }
        if (res.status === 401) {
          try { localStorage.removeItem(STORAGE_TOKEN_KEY); } catch (_) {}
        } else if (res.status === 423) {
          authSubtitle.textContent = isArabic
            ? 'افتح قفل تطبيق بيننا على الموبايل ثم اضغط إعادة المحاولة.'
            : 'Unlock Baynana on your phone then retry.';
          retryReqBtn.classList.remove('hidden');
          return;
        }
      } catch (_) {}
    }
    showAuthChoice();
  }

  let lastAuthMode = 'req';
  const authModeRow = document.getElementById('authModeRow');

  function showAuthChoice() {
    clearInterval(pollTimer);
    requestId = null;
    authError.textContent = '';
    codeSection.classList.add('hidden');
    pinInputWrap.classList.add('hidden');
    qrSection.classList.add('hidden');
    retryReqBtn.classList.add('hidden');
    authModeRow.classList.remove('hidden');
    authSubtitle.textContent = isArabic ? 'اختار طريقة الدخول:' : 'Choose how to sign in:';
  }

  async function requestAccess(mode) {
    lastAuthMode = (mode === 'qr') ? 'qr' : (mode === 'req' ? 'req' : lastAuthMode);
    authModeRow.classList.add('hidden');
    authError.textContent = '';
    codeSection.classList.add('hidden');
    pinInputWrap.classList.add('hidden');
    qrSection.classList.add('hidden');
    retryReqBtn.classList.add('hidden');
    requireAppPin = false;
    authSubtitle.textContent = lastAuthMode === 'qr'
      ? (isArabic ? 'افتح تطبيق بيننا على موبايلك > حسابي > ربط المتصفح بـ QR وامسح الكود...' : 'Open Baynana on your phone > My Account > Scan Browser QR and scan the code...')
      : (isArabic ? 'افتح تطبيق بيننا على موبايلك ووافق على الطلب، وبعدها هيظهر لك كود تكتبه هنا...' : 'Open Baynana on your phone and approve the request, then a code will appear for you to type here...');
    try {
      const res = await fetch('/api/auth/request', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ mode: lastAuthMode === 'qr' ? 'qr' : 'req' })
      });
      const data = await res.json();
      if (!res.ok) {
        authError.textContent = data.error || (isArabic ? 'التطبيق مقفول على الموبايل، افتحه وجرب تاني' : 'App locked on phone');
        retryReqBtn.classList.remove('hidden');
        return;
      }
      requestId = data.requestId;
      if (lastAuthMode === 'qr') {
        authQrImg.src = '/api/auth/qr.svg?requestId=' + encodeURIComponent(requestId) + '&t=' + Date.now();
        qrSection.classList.remove('hidden');
      }
      startStatusPolling();
    } catch (_) {
      authError.textContent = isArabic ? 'فشل الاتصال بالموبايل' : 'Failed to reach phone';
      retryReqBtn.classList.remove('hidden');
    }
  }

  function startStatusPolling() {
    clearInterval(pollTimer);
    let pollTick = 0;
    pollTimer = setInterval(async () => {
      if (!requestId || sessionToken) return;
      pollTick++;
      if (document.hidden && pollTick % 4 !== 0) return;
      try {
        const res = await fetch('/api/auth/status?requestId=' + encodeURIComponent(requestId));
        const data = await res.json();
        if (data.status === 'AUTHORIZED' && data.token) {
          await enterSession(data.token);
        } else if (data.status === 'AWAITING_CODE') {
          requireAppPin = !!data.requirePin;
          pinInputWrap.classList.toggle('hidden', !requireAppPin);
          authSubtitle.textContent = isArabic
            ? 'تمام! اكتب الكود المكوّن من 5 أرقام اللي ظهر على شاشة موبايلك:'
            : 'Approved! Enter the 5-digit code shown on your phone screen:';
          codeSection.classList.remove('hidden');
          codeInput.focus();
        } else if (data.status === 'REJECTED') {
          authSubtitle.textContent = isArabic ? 'تم رفض الطلب من الموبايل.' : 'Request rejected on phone.';
          qrSection.classList.add('hidden');
          retryReqBtn.classList.remove('hidden');
          clearInterval(pollTimer);
        } else if (data.status === 'EXPIRED') {
          authSubtitle.textContent = isArabic ? 'انتهت صلاحية الطلب.' : 'Request expired.';
          qrSection.classList.add('hidden');
          retryReqBtn.classList.remove('hidden');
          clearInterval(pollTimer);
        }
      } catch (_) {}
    }, 1500);
  }

  async function submitCode() {
    const code = (codeInput.value || '').replace(/\D/g, '');
    if (code.length !== 5) {
      authError.textContent = isArabic ? 'من فضلك اكتب الـ 5 أرقام كاملة' : 'Please enter all 5 digits';
      return;
    }
    const appPin = (appPinInput.value || '').trim();
    if (requireAppPin && !appPin) {
      authError.textContent = isArabic ? 'من فضلك اكتب رمز قفل التطبيق' : 'Please enter your app lock PIN';
      return;
    }
    authError.textContent = '';
    verifyBtn.disabled = true;
    try {
      const res = await fetch('/api/auth/verify', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ requestId, code, appPin })
      });
      const data = await res.json();
      if (res.ok && data.token) {
        await enterSession(data.token);
      } else {
        if (data.error === 'WRONG_APP_PIN') {
          authError.textContent = isArabic ? 'رمز قفل التطبيق غير صحيح' : 'Incorrect app lock PIN';
        } else if (data.error === 'TOO_MANY_ATTEMPTS' || data.error === 'EXPIRED') {
          codeSection.classList.add('hidden');
          retryReqBtn.classList.remove('hidden');
          authError.textContent = isArabic ? 'انتهى الكود — ابعت طلب تأكيد جديد من الموبايل' : 'Code expired — request a new approval';
        } else {
          authError.textContent = isArabic ? 'الكود غلط، جرب تاني' : 'Incorrect code, try again';
        }
      }
    } catch (_) {
      authError.textContent = isArabic ? 'حصل خطأ في التحقق' : 'Verification error';
    } finally {
      verifyBtn.disabled = false;
    }
  }

  async function apiFetch(url, options = {}) {
    const headers = Object.assign({}, options.headers || {}, {
      'Authorization': 'Bearer ' + sessionToken
    });
    const res = await fetch(url, Object.assign({}, options, { headers }));
    if (res.status === 401) {
      try { localStorage.removeItem(STORAGE_TOKEN_KEY); } catch (_) {}
      logoutLocal();
      throw new Error('Unauthorized');
    }
    if (res.status === 423) {
      logoutLocal(true);
      throw new Error('Locked');
    }
    return res;
  }

  function loadAuthMedia(el, mediaUrl, allowZoom, ownerInfo = null, galleryList = null, galleryIdx = 0) {
    if (!mediaUrl || !sessionToken) return;
    if (allowZoom && el.tagName === 'IMG') {
      el.onclick = (e) => {
        e.stopPropagation();
        if (ownerInfo && ownerInfo.onRevealDate) ownerInfo.onRevealDate();
        if (galleryList && galleryList.length) {
          openGalleryLightbox(galleryList, galleryIdx);
        } else {
          openGalleryLightbox([{
            url: mediaUrl,
            id: (ownerInfo && ownerInfo.id) || '',
            ownerLabel: (ownerInfo && ownerInfo.ownerLabel) || '',
            ownerIsPartner: !!(ownerInfo && ownerInfo.ownerIsPartner)
          }], 0);
        }
      };
    }
    if (blobCache.has(mediaUrl)) {
      el.src = blobCache.get(mediaUrl);
      el.classList.remove('hidden');
      return;
    }
    apiFetch(mediaUrl).then(r => r.blob()).then(blob => {
      const objUrl = URL.createObjectURL(blob);
      blobCache.set(mediaUrl, objUrl);
      el.src = objUrl;
      el.classList.remove('hidden');
    }).catch(() => {});
  }

  function logoutLocal(lockedOnPhone = false) {
    clearTimeout(stateTimer);
    clearInterval(pollTimer);
    sessionToken = null;
    requestId = null;
    for (const u of blobCache.values()) URL.revokeObjectURL(u);
    blobCache.clear();
    closeLightbox();
    personProfileModal.classList.add('hidden');
    chatComposerModal.classList.add('hidden');
    webPhotoEditorModal.classList.add('hidden');
    webEditorTextModal.classList.add('hidden');
    webEditorStickerModal.classList.add('hidden');
    batchMediaModal.classList.add('hidden');
    memEditModal.classList.add('hidden');
    memUploadMetaModal.classList.add('hidden');
    memChooseAlbumModal.classList.add('hidden');
    memPickFromStoryModal.classList.add('hidden');
    memBatchCommentModal.classList.add('hidden');
    themeSubOptionsModal.classList.add('hidden');
    chatMsgMenuModal.classList.add('hidden');
    webConfirmModal.classList.add('hidden');
    const pdEl = document.getElementById('partnerDisconnectedScreen');
    if (pdEl) pdEl.classList.add('hidden');
    appScreen.classList.add('hidden');
    authScreen.classList.remove('hidden');
    if (lockedOnPhone) {
      authSubtitle.textContent = isArabic
        ? 'تم قفل التطبيق على الموبايل — افتحه واضغط إعادة المحاولة.'
        : 'Baynana is locked on your phone — unlock it and retry.';
      retryReqBtn.classList.remove('hidden');
    } else {
      showAuthChoice();
    }
  }

  async function refreshState(initProfileFields = false) {
    if (!sessionToken) return;
    try {
      const res = await apiFetch('/api/state');
      const d = await res.json();
      const msgs = d.messages || [];
      if (prevMsgCount >= 0 && msgs.length > prevMsgCount) {
        const newest = msgs[msgs.length - 1];
        if (newest && newest.senderId === 'PARTNER' && newest.id !== lastIncomingMsgId) {
          lastIncomingMsgId = newest.id;
          playWebSound(newest.msgType === 'HEART_BURST' ? 'heart' : 'receive');
        }
      }
      const nextStatuses = new Map();
      let newlyRead = false;
      for (const m of msgs) {
        if (!m || !m.id) continue;
        const st = (m.status || 'SENT').toUpperCase();
        nextStatuses.set(m.id, st);
        if (prevMsgStatuses && m.senderId === 'ME' && st === 'READ') {
          const prevSt = prevMsgStatuses.get(m.id);
          if (prevSt && prevSt !== 'READ') newlyRead = true;
        }
      }
      prevMsgStatuses = nextStatuses;
      prevMsgCount = msgs.length;
      lastSnapshot = d;
      if (newlyRead) playWebSound('read');
      const pdScreen = document.getElementById('partnerDisconnectedScreen');
      const appWrap = document.getElementById('appScreen');
      if (pdScreen && appWrap) {
        const disconnectedNow = !!d.partnerDisconnected;
        pdScreen.classList.toggle('hidden', !disconnectedNow);
        if (disconnectedNow) {
          appWrap.classList.add('hidden');
          authScreen.classList.add('hidden');
        } else if (sessionToken) {
          appWrap.classList.remove('hidden');
        }
      }
      setLabels(d.isArabic);
      applyTheme(d.themeMode);
      syncWebAppMusic(d);
      renderHeader(d);
      renderHome(d);
      renderNotifications(d);
      renderProfileSummary(d);
      renderChat(d);
      if (d.call) syncWebCallState(d.call);
      renderCalls(d);
      renderMemories(d);
      renderNotes(d);
      renderCalendar(d);
      renderLetters(d);
      if (initProfileFields) populateProfileForm(d);
      if (!batchMediaModal.classList.contains('hidden') && batchModalMsgId) {
        const liveMsg = msgs.find(x => x.id === batchModalMsgId);
        if (!liveMsg || liveMsg.recalled) batchMediaModal.classList.add('hidden');
      }
    } catch (_) {}
  }

  function navigateSettings(nextView) {
    const viewMap = {
      account: 'profileViewAccount',
      hub: 'profileViewHub',
      appearance: 'profileSubAppearance',
      language: 'profileSubLanguage',
      display: 'profileSubDisplay',
      sounds: 'profileSubSounds',
      alerts: 'profileSubAlerts',
      security: 'profileSubSecurity',
      web: 'profileSubWeb',
      resources: 'profileSubResources',
      about: 'profileSubAbout'
    };
    const prevIdx = settingsOrder.indexOf(settingsSubView);
    const nextIdx = settingsOrder.indexOf(nextView);
    settingsSubView = nextView;
    playWebSound('tab');
    Object.keys(viewMap).forEach(k => {
      const el = document.getElementById(viewMap[k]);
      if (!el) return;
      el.classList.toggle('hidden', k !== nextView);
      if (k === nextView) {
        el.classList.remove('anim-slide-forward', 'anim-slide-back');
        void el.offsetWidth;
        el.classList.add(nextIdx >= prevIdx ? 'anim-slide-forward' : 'anim-slide-back');
      }
    });
  }

  function updateSettingsRadioPills(d) {
    const curTheme = (d && d.themeMode) || 'AUTO';
    const isRomantic = curTheme === 'ROMANTIC_AUTO' || curTheme === 'ROMANTIC_DAY' || curTheme === 'BURGUNDY';
    const subKey = (curTheme === 'LIGHT' || curTheme === 'ROMANTIC_DAY') ? 'light'
      : ((curTheme === 'DARK' || curTheme === 'BURGUNDY') ? 'dark' : 'auto');
    const modeLabel = subKey === 'light'
      ? (isArabic ? 'فاتح' : 'Light')
      : (subKey === 'dark' ? (isArabic ? 'غامق' : 'Dark') : (isArabic ? 'تلقائي' : 'Auto'));
    const calmBtn = document.getElementById('themeGroupCalmBtn');
    const romBtn = document.getElementById('themeGroupRomanticBtn');
    const calmVal = document.getElementById('themeGroupCalmVal');
    const romVal = document.getElementById('themeGroupRomanticVal');
    if (calmBtn && calmVal) {
      calmBtn.classList.toggle('selected', !isRomantic);
      calmVal.textContent = !isRomantic ? ('✓ ' + modeLabel) : '—';
    }
    if (romBtn && romVal) {
      romBtn.classList.toggle('selected', isRomantic);
      romVal.textContent = isRomantic ? ('✓ ' + modeLabel) : '—';
    }
    document.querySelectorAll('.theme-sub-opt').forEach(btn => {
      const groupMatches = (pendingThemeGroup === 'romantic') === isRomantic;
      const match = groupMatches && btn.dataset.sub === subKey;
      btn.classList.toggle('selected', match);
      if (btn.lastElementChild) btn.lastElementChild.textContent = match ? '✓' : '';
    });
    const curLang = (d && d.languageMode === 'EN') ? 'EN' : 'AR_EG';
    document.querySelectorAll('.web-lang-opt').forEach(btn => {
      const match = btn.dataset.lang === curLang;
      btn.classList.toggle('selected', match);
      if (btn.lastElementChild) btn.lastElementChild.textContent = match ? '✓' : '';
    });
  }

  function renderTrustedWebDevices(d) {
    const box = document.getElementById('webDevicesList');
    if (!box) return;
    box.textContent = '';
    const list = (d && d.trustedWebDevices) || [];
    if (!list.length) {
      const empty = document.createElement('p');
      empty.textContent = isArabic ? 'مفيش أجهزة متصلة محفوظة حالياً.' : 'No trusted browser sessions yet.';
      box.appendChild(empty);
      return;
    }
    for (const dev of list) {
      const row = document.createElement('div');
      row.className = 'card';
      const title = document.createElement('h4');
      title.textContent = (dev.browserName || 'Browser') + ' • ' + (dev.deviceName || 'Web');
      const sub = document.createElement('p');
      sub.textContent = (dev.clientIp || '') + ' • ' + (dev.lastSeenText || '');
      const rmBtn = document.createElement('button');
      rmBtn.type = 'button';
      rmBtn.className = 'btn-danger-pill btn-sm';
      rmBtn.textContent = isArabic ? '🗑️ إزالة الجلسة' : '🗑️ Remove Session';
      rmBtn.onclick = () => {
        openConfirmModal({
          title: isArabic ? 'إنهاء جلسة المتصفح' : 'Revoke Browser Session',
          body: isArabic ? ('هل تريد إنهاء جلسة ' + (dev.browserName || 'المتصفح') + '؟') : ('Revoke session for ' + (dev.browserName || 'browser') + '?'),
          confirmLabel: isArabic ? 'إنهاء' : 'Revoke',
          onConfirm: async () => {
            playWebSound('tap');
            await apiFetch('/api/web-sessions/revoke', {
              method: 'POST',
              headers: { 'Content-Type': 'application/json' },
              body: JSON.stringify({ id: dev.id, tokenHash: dev.tokenHash || '' })
            });
            await refreshState();
          }
        });
      };
      row.appendChild(title);
      row.appendChild(sub);
      row.appendChild(rmBtn);
      box.appendChild(row);
    }
  }

  function populateProfileForm(d) {
    document.getElementById('profNameInput').value = d.me.displayName || '';
    document.getElementById('profNickInput').value = d.me.nickname || '';
    document.getElementById('profGenderSelect').value = d.me.gender || '';
    selectedStatusEmoji = d.me.statusEmoji || '';
    updateSettingsRadioPills(d);

    if (d.alertSettings) {
      document.getElementById('setTempUnitSelect').value = d.alertSettings.temperatureUnit || 'C';
      document.getElementById('setNotifyChat').checked = !!d.alertSettings.notifyChat;
      document.getElementById('setNotifyCalls').checked = !!d.alertSettings.notifyCalls;
      document.getElementById('setNotifyCal').checked = !!d.alertSettings.notifyCalendar;
      document.getElementById('setNotifyHeart').checked = !!d.alertSettings.notifyHeartPulse;
      document.getElementById('setLoginAlert').checked = !!d.alertSettings.loginAlertEnabled;
      document.getElementById('setPreviewDayNotif').checked = !!d.alertSettings.previewDayCountInNotif;
      const soundEffectsOn = d.alertSettings.soundEffectsEnabled === true;
      document.getElementById('setSoundEffects').checked = soundEffectsOn;
      const musicEnabled = !!(d.alertSettings.appMusicEnabled);
      const musicTrack = d.alertSettings.appMusicTrack || 'DEFAULT';
      document.getElementById('setAppMusic').checked = musicEnabled;
      const trkNameEl = document.getElementById('openAppMusicTrackName');
      if (trkNameEl) trkNameEl.textContent = getWebMusicTrackLabel(musicTrack, isArabic);
      const rtValEl = document.getElementById('customRingtoneVal');
      if (rtValEl) {
        rtValEl.textContent = d.alertSettings.customRingtoneName || (isArabic ? 'النغمة الافتراضية' : 'Default Ringtone');
      }
      updateWebMusicModalSelection(musicTrack, musicEnabled);
      document.getElementById('setFloatingHeartsSub').checked = !!d.floatingHomeHeartsEnabled;
      document.getElementById('setStickerSuggestions').checked = d.alertSettings.stickerSuggestionsEnabled !== false;
      document.getElementById('secPinStatusVal').textContent = d.alertSettings.pinLockEnabled ? (isArabic ? 'مفعل ✓' : 'On ✓') : (isArabic ? 'معطل' : 'Off');
      document.getElementById('secBioStatusVal').textContent = d.alertSettings.biometricLockEnabled ? (isArabic ? 'مفعل ✓' : 'On ✓') : (isArabic ? 'معطل' : 'Off');
    }
    if (d.deviceInfo) {
      document.getElementById('deviceInfoRegistered').textContent = (isArabic ? 'تاريخ التسجيل: ' : 'Registered: ') + (d.deviceInfo.registeredText || '—');
      document.getElementById('deviceInfoLastAccess').textContent = (isArabic ? 'آخر دخول: ' : 'Last Access: ') + (d.deviceInfo.lastAccessText || '—');
      document.getElementById('deviceInfoSessions').textContent = (isArabic ? 'جلسات المتصفح النشطة: ' : 'Active Browser Sessions: ') + (d.activeSessions || 0);
    }

    const govSel = document.getElementById('profGovSelect');
    const citySel = document.getElementById('profCitySelect');
    govSel.textContent = '';
    for (const g of d.governorates || []) {
      const opt = document.createElement('option');
      opt.value = g.nameAr;
      opt.textContent = isArabic ? g.nameAr : g.nameEn;
      if (g.nameAr === d.me.governorate || g.nameEn === d.me.governorate) opt.selected = true;
      govSel.appendChild(opt);
    }
    function refreshCityOpts() {
      const selectedGov = (d.governorates || []).find(g => g.nameAr === govSel.value) || (d.governorates || [])[0];
      citySel.textContent = '';
      if (!selectedGov) return;
      for (const c of selectedGov.cities) {
        const opt = document.createElement('option');
        opt.value = c.nameAr;
        opt.textContent = isArabic ? c.nameAr : c.nameEn;
        if (c.nameAr === d.me.city || c.nameEn === d.me.city) opt.selected = true;
        citySel.appendChild(opt);
      }
    }
    govSel.onchange = refreshCityOpts;
    refreshCityOpts();
  }

  function renderProfileSummary(d) {
    updateSettingsRadioPills(d);
    renderTrustedWebDevices(d);
    if (d && d.alertSettings) {
      document.getElementById('secPinStatusVal').textContent = d.alertSettings.pinLockEnabled ? (isArabic ? 'مفعل ✓' : 'On ✓') : (isArabic ? 'معطل' : 'Off');
      document.getElementById('secBioStatusVal').textContent = d.alertSettings.biometricLockEnabled ? (isArabic ? 'مفعل ✓' : 'On ✓') : (isArabic ? 'معطل' : 'Off');
    }
    if (d && d.deviceInfo) {
      document.getElementById('deviceInfoRegistered').textContent = (isArabic ? 'تاريخ التسجيل: ' : 'Registered: ') + (d.deviceInfo.registeredText || '—');
      document.getElementById('deviceInfoLastAccess').textContent = (isArabic ? 'آخر دخول: ' : 'Last Access: ') + (d.deviceInfo.lastAccessText || '—');
      document.getElementById('deviceInfoSessions').textContent = (isArabic ? 'جلسات المتصفح النشطة: ' : 'Active Browser Sessions: ') + (d.activeSessions || 0);
    }
    const verEl = document.getElementById('aboutAppVersionTxt');
    if (verEl && d) {
      verEl.textContent = (isArabic ? 'الإصدار ' : 'Version ') + (d.appVersion || '1.0');
    }
    const descEl = document.getElementById('aboutAppDescTxt');
    if (descEl && d) {
      descEl.textContent = d.aboutAppDescription || '';
    }
    const zPrev = document.getElementById('profileZodiacPreview');
    if (zPrev && d && d.me) {
      zPrev.textContent = '';
      if (d.me.zodiac) {
        const im = document.createElement('img');
        im.src = '/zodiac/' + encodeURIComponent(activeThemeVariant) + '/' + encodeURIComponent(d.me.zodiac.id) + '.png';
        im.alt = isArabic ? d.me.zodiac.nameAr : d.me.zodiac.nameEn;
        zPrev.appendChild(im);
      }
      const nm = document.createElement('strong');
      nm.textContent = d.me.name + (d.me.zodiac ? (' • ' + (isArabic ? d.me.zodiac.nameAr : d.me.zodiac.nameEn)) : '');
      zPrev.appendChild(nm);
    }

    function fillAccountPersonCard(person, isPartner) {
      if (!person) return;
      const prefix = isPartner ? 'partnerAccount' : 'myAccount';
      const avImg = document.getElementById(prefix + 'AvatarImg');
      const avPh = document.getElementById(prefix + 'AvatarPh');
      const nmEl = document.getElementById(prefix + 'NameTxt');
      const stEl = document.getElementById(prefix + 'StatusTxt');
      const pillsEl = document.getElementById(prefix + 'Pills');
      const socEl = document.getElementById(prefix + 'SocialList');
      if (!avImg || !nmEl || !pillsEl) return;
      if (person.avatarUrl) {
        loadAuthMedia(avImg, person.avatarUrl, false);
        avImg.classList.remove('hidden');
        avImg.classList.toggle('online', isPartner && !!(d && d.partnerOnline));
        if (avPh) avPh.classList.add('hidden');
        avImg.onclick = () => openGalleryLightbox([{ url: person.avatarUrl, ownerLabel: person.name, ownerIsPartner: !!isPartner }], 0);
      } else {
        avImg.classList.add('hidden');
        if (avPh) avPh.classList.remove('hidden');
      }
      nmEl.textContent = person.name || '';
      const stLine = [person.statusEmoji || '', person.statusMessage || ''].filter(Boolean).join(' ').trim();
      stEl.textContent = stLine || (isPartner
        ? (d && d.partnerOnline ? (isArabic ? 'متصل الآن' : 'Online now') : (isArabic ? 'غير متصل حالياً' : 'Offline'))
        : (isArabic ? 'مفيش رسالة حالة لسه' : 'No status message yet'));
      pillsEl.textContent = '';
      const addDataPill = (txt, imgUrl) => {
        if (!txt) return;
        const sp = document.createElement('span');
        sp.className = 'pill';
        if (imgUrl) {
          const im = document.createElement('img');
          im.src = imgUrl;
          im.style.width = '18px';
          im.style.height = '18px';
          im.style.objectFit = 'contain';
          sp.appendChild(im);
        }
        const tx = document.createElement('span');
        tx.textContent = txt;
        sp.appendChild(tx);
        pillsEl.appendChild(sp);
      };
      if (person.gender === 'MALE' || person.gender === 'FEMALE') {
        addDataPill(person.gender === 'MALE' ? (isArabic ? '👨 ذكر' : '👨 Male') : (isArabic ? '👩 أنثى' : '👩 Female'));
      }
      if (person.age !== null && person.age !== undefined) {
        addDataPill(isArabic ? (person.age + ' سنة') : ('Age ' + person.age));
      }
      if (person.birthdayText) addDataPill('🎂 ' + person.birthdayText);
      if (person.zodiac) {
        const zImg = '/zodiac/' + encodeURIComponent(activeThemeVariant) + '/' + encodeURIComponent(person.zodiac.id) + '.png';
        addDataPill(isArabic ? person.zodiac.nameAr : person.zodiac.nameEn, zImg);
      }
      if (person.location) addDataPill('📍 ' + person.location);
      const wthTxt = [person.weather || '', person.weatherDisplay || '', person.condition || ''].filter(Boolean).join(' ').trim();
      if (wthTxt) addDataPill('☁️ ' + wthTxt);
      if (socEl) {
        socEl.textContent = '';
        const links = person.socialLinks || [];
        if (links.length > 0) {
          socEl.classList.remove('hidden');
          for (const ln of links) {
            const row = document.createElement('div');
            row.className = 'ep-social-item';
            const left = document.createElement('span');
            left.textContent = (ln.platform || 'Link') + ': ' + (ln.handleOrUrl || '');
            row.appendChild(left);
            socEl.appendChild(row);
          }
        } else {
          socEl.classList.add('hidden');
        }
      }
    }
    if (d && d.me) fillAccountPersonCard(d.me, false);
    if (d && d.partner) fillAccountPersonCard(d.partner, true);
  }

  function renderHeader(d) {
    document.getElementById('coupleNames').textContent = d.me.name + ' & ' + d.partner.name;
    const st = document.getElementById('onlineStatus');
    const pStatusTxt = ((d.partner.statusEmoji || '') + ' ' + (d.partner.statusMessage || '')).trim();
    st.textContent = (d.partnerOnline
      ? (isArabic ? 'شريكك متصل دلوقتي' : 'Partner online now')
      : (isArabic ? 'شريكك غير متصل حالياً' : 'Partner offline')) + (pStatusTxt ? ' • ' + pStatusTxt : '');
    const waName = document.getElementById('waHeadName');
    if (waName) waName.textContent = d.partner.name;
    const waStatus = document.getElementById('waHeadStatus');
    if (waStatus) waStatus.textContent = d.partnerOnline
      ? (isArabic ? 'متصل الآن' : 'Online')
      : (isArabic ? 'غير متصل' : 'Offline');
    const waMsg = document.getElementById('waHeadMsg');
    if (waMsg) waMsg.textContent = pStatusTxt;
    const myAv = document.getElementById('myAvatar');
    loadAuthMedia(myAv, d.me.avatarUrl, false);
    myAv.onclick = () => openPersonProfile(false);
    const pAv = document.getElementById('partnerAvatar');
    pAv.classList.toggle('partner-ring-online', !!d.partnerOnline);
    pAv.classList.toggle('partner-ring-offline', !d.partnerOnline);
    loadAuthMedia(pAv, d.partner.avatarUrl, false);
    pAv.onclick = () => openPersonProfile(true);
    const unreadNotifs = (d.notifications || []).filter(n => !n.isRead).length;
    document.getElementById('notifBadge').textContent = unreadNotifs;
  }

  function makeInfoCard(title, lines, extraNodes = []) {
    const c = document.createElement('div');
    c.className = 'card';
    const h = document.createElement('h3');
    h.textContent = title;
    c.appendChild(h);
    for (const ln of lines) {
      if (!ln) continue;
      const p = document.createElement('p');
      p.textContent = ln;
      c.appendChild(p);
    }
    for (const n of extraNodes) c.appendChild(n);
    return c;
  }

  function openHomeCoversSlideshow(startIdx = null) {
    const covers = (lastSnapshot && lastSnapshot.homeCovers) || [];
    if (!covers.length) {
      showToast(isArabic ? 'مفيش صور للشاشة الرئيسية لسه' : 'No Home photos yet');
      return;
    }
    const idx = startIdx === null ? homeCoverIdx : startIdx;
    openGalleryLightbox(covers.map(c => ({
      id: c.id,
      url: c.url,
      ownerLabel: c.ownerLabel || '',
      ownerIsPartner: !!c.ownerIsPartner
    })), idx);
  }

  const HEART_PATH = 'M12 21.35l-1.45-1.32C5.4 15.36 2 12.28 2 8.5 2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 4.5 2.09C13.09 3.81 14.76 3 16.5 3 19.58 3 22 5.42 22 8.5c0 3.78-3.4 6.86-8.55 11.54L12 21.35z';
  function makeHeartSvg() {
    const NS = 'http://www.w3.org/2000/svg';
    const svg = document.createElementNS(NS, 'svg');
    svg.setAttribute('viewBox', '0 0 24 24');
    svg.setAttribute('aria-hidden', 'true');
    const path = document.createElementNS(NS, 'path');
    path.setAttribute('d', HEART_PATH);
    svg.appendChild(path);
    return svg;
  }

  // Soft hearts rising from the middle of the screen when a photo/video opens or closes.
  function heartPuff(withSound = true) {
    try {
      if (withSound) playWebSound('heart_curtain');
      if (window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches) return;
      const wrap = document.createElement('div');
      wrap.className = 'heart-puff';
      const tones = ['#FF6B95', '#FF93B2', '#FFCAD9', '#E11D48', '#F43F5E', '#FFE4EC'];
      const cols = 6;
      const rows = 6;
      for (let i = 0; i < cols * rows; i++) {
        const c = i % cols;
        const r = Math.floor(i / cols);
        const h = document.createElement('span');
        h.className = 'heart-puff-item';
        const sz = 46 + (i % 4) * 14;
        h.style.width = sz + 'px';
        h.style.height = sz + 'px';
        h.style.margin = (-sz / 2) + 'px 0 0 ' + (-sz / 2) + 'px';
        h.style.color = tones[i % tones.length];
        h.appendChild(makeHeartSvg());
        h.style.setProperty('--dx', Math.round((c - (cols - 1) / 2) * (window.innerWidth / cols)) + 'px');
        h.style.setProperty('--dy', Math.round((r - (rows - 1) / 2) * (window.innerHeight / rows)) + 'px');
        h.style.animationDelay = ((i % 6) * 0.03) + 's';
        wrap.appendChild(h);
      }
      document.body.appendChild(wrap);
      setTimeout(() => { if (wrap.parentNode) wrap.parentNode.removeChild(wrap); }, 1800);
    } catch (_) {}
  }

  function renderFloatingHearts(active) {
    const layer = document.getElementById('homeFloatingHearts');
    if (!layer) return;
    if (!active) {
      layer.classList.add('hidden');
      if (floatingHeartsRenderedKey !== 'off') {
        layer.textContent = '';
        floatingHeartsRenderedKey = 'off';
      }
      return;
    }
    layer.classList.remove('hidden');
    if (floatingHeartsRenderedKey === 'on') return;
    floatingHeartsRenderedKey = 'on';
    layer.textContent = '';
    const tones = [1, 0.85, 0.92, 0.78];
    for (let i = 0; i < 18; i++) {
      const span = document.createElement('span');
      span.className = 'fheart';
      span.appendChild(makeHeartSvg());
      const size = 10 + (i % 4) * 3;
      span.style.width = size + 'px';
      span.style.height = size + 'px';
      span.style.left = ((i * 13 + 3) % 94) + '%';
      span.style.animationDuration = (14 + (i % 5) * 2.4) + 's';
      span.style.animationDelay = ((i * 1.1) % 10) + 's';
      span.style.setProperty('--fh-op', String(tones[i % tones.length] * 0.72));
      layer.appendChild(span);
    }
  }

  function renderHomeCoverCarousel(covers, floatingEnabled) {
    const stage = document.getElementById('homeCoverStage');
    const mainImg = document.getElementById('homeCoverMainImg');
    const prevBtn = document.getElementById('homeCoverPrevBtn');
    const nextBtn = document.getElementById('homeCoverNextBtn');
    const counterEl = document.getElementById('homeCoverCounter');
    const ownerBadge = document.getElementById('homeCoverOwnerBadge');
    const dlBtn = document.getElementById('homeCoverDownloadBtn');
    const delBtn = document.getElementById('homeCoverDeleteBtn');
    const coversStrip = document.getElementById('homeCoversStrip');
    const emptyHero = document.getElementById('homeEmptyHero');
    const fullBtn = document.getElementById('homePhotosFullBtn');
    const heartsBtn = document.getElementById('homeFloatingHeartsBtn');
    coversStrip.textContent = '';

    if (!covers || !covers.length) {
      stage.classList.add('hidden');
      fullBtn.classList.add('hidden');
      heartsBtn.classList.add('hidden');
      ownerBadge.classList.add('hidden');
      dlBtn.classList.add('hidden');
      delBtn.classList.add('hidden');
      emptyHero.classList.remove('hidden');
      renderFloatingHearts(false);
      return;
    }
    emptyHero.classList.add('hidden');
    fullBtn.classList.remove('hidden');
    heartsBtn.classList.remove('hidden');
    heartsBtn.className = floatingEnabled ? 'btn btn-sm' : 'btn-outline btn-sm';
    renderFloatingHearts(!!floatingEnabled);
    stage.classList.remove('hidden');
    if (homeCoverIdx >= covers.length) homeCoverIdx = 0;
    if (homeCoverIdx < 0) homeCoverIdx = covers.length - 1;

    const active = covers[homeCoverIdx];
    loadAuthMedia(mainImg, active.url, false);
    mainImg.onclick = () => openHomeCoversSlideshow(homeCoverIdx);
    const hasMulti = covers.length > 1;
    prevBtn.classList.toggle('hidden', !hasMulti);
    nextBtn.classList.toggle('hidden', !hasMulti);
    counterEl.textContent = (homeCoverIdx + 1) + ' / ' + covers.length;
    if (active.ownerLabel) {
      ownerBadge.textContent = '👤 ' + active.ownerLabel;
      ownerBadge.classList.remove('hidden');
      ownerBadge.onclick = (e) => {
        e.stopPropagation();
        openPersonProfile(!!active.ownerIsPartner);
      };
    } else {
      ownerBadge.classList.add('hidden');
      ownerBadge.onclick = null;
    }
    dlBtn.classList.remove('hidden');
    dlBtn.onclick = (e) => {
      e.stopPropagation();
      downloadAuthMedia(active.url, 'baynana_cover_' + active.id + '.jpg');
    };
    delBtn.classList.remove('hidden');
    delBtn.onclick = (e) => {
      e.stopPropagation();
      openConfirmModal({
        title: isArabic ? 'حذف صورة الشاشة الرئيسية' : 'Delete Home Photo',
        body: isArabic ? 'هل تريد حذف هذه الصورة من الشاشة الرئيسية؟' : 'Remove this photo from the shared Home screen?',
        onConfirm: async () => {
          playWebSound('tap');
          await apiFetch('/api/home/cover/delete', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ id: active.id })
          });
          await refreshState();
        }
      });
    };

    covers.forEach((cov, idx) => {
      const thumb = document.createElement('img');
      thumb.className = 'hero-thumb' + (idx === homeCoverIdx ? ' active' : '');
      loadAuthMedia(thumb, cov.url, false);
      thumb.onclick = () => {
        homeCoverIdx = idx;
        renderHomeCoverCarousel(covers, floatingEnabled);
      };
      coversStrip.appendChild(thumb);
    });
  }

  // Same rules as the phone app: nothing under 24h, "مع بعض بقالنا يوم" at exactly 1, then "مع بعض بقالنا N يوم".
  function specialDayLabel(s) {
    if (s.isToday && s.isCountdown) return isArabic ? 'النهاردة! 🎉' : 'Today! 🎉';
    if (s.isCountdown) return isArabic ? ('فاضل ' + s.days + ' يوم') : ('In ' + s.days + ' days');
    if (s.lessThanDay || !(s.days >= 1)) return '';
    if (s.days === 1) return isArabic ? 'مع بعض بقالنا يوم' : 'Together for 1 day';
    return isArabic ? ('مع بعض بقالنا ' + s.days + ' يوم') : ('Together for ' + s.days + ' days');
  }

  function renderHome(d) {
    renderHomeCoverCarousel(d.homeCovers || [], !!d.floatingHomeHeartsEnabled);

    const box = document.getElementById('homeCardsGrid');
    box.textContent = '';
    if (d.specialDay) {
      const s = d.specialDay;
      const label = specialDayLabel(s);
      const changeDayBtn = document.createElement('button');
      changeDayBtn.type = 'button';
      changeDayBtn.className = 'btn-outline btn-sm';
      changeDayBtn.textContent = isArabic ? '📅 اختيار اليوم المثبت' : '📅 Change Pinned Day';
      changeDayBtn.onclick = () => selectTab('calendar');
      box.appendChild(makeInfoCard('💞 ' + s.title, label ? [label] : [], [changeDayBtn]));
    }
    const genderTxt = (g) => g === 'MALE' ? (isArabic ? '👨 ذكر' : '👨 Male') : (g === 'FEMALE' ? (isArabic ? '👩 أنثى' : '👩 Female') : '');
    const makePersonMetaRow = (person) => {
      const g = genderTxt(person.gender);
      const z = person.zodiac;
      if (!g && !z) return null;
      const p = document.createElement('p');
      p.style.display = 'flex';
      p.style.alignItems = 'center';
      p.style.flexWrap = 'wrap';
      p.style.gap = '6px';
      if (g) {
        const gs = document.createElement('span');
        gs.textContent = g;
        p.appendChild(gs);
      }
      if (g && z) {
        const sep = document.createElement('span');
        sep.textContent = '•';
        p.appendChild(sep);
      }
      if (z) {
        const zWrap = document.createElement('span');
        zWrap.className = 'zodiac-inline';
        const zImg = document.createElement('img');
        zImg.src = '/zodiac/' + encodeURIComponent(activeThemeVariant) + '/' + encodeURIComponent(z.id) + '.png';
        zImg.alt = isArabic ? z.nameAr : z.nameEn;
        zWrap.appendChild(zImg);
        const zTxt = document.createElement('span');
        zTxt.textContent = isArabic ? z.nameAr : z.nameEn;
        zWrap.appendChild(zTxt);
        p.appendChild(zWrap);
      }
      return p;
    };
    const buildPersonCard = (person, isPartner) => {
      const hasStatus = !!(person.statusMessage || person.statusEmoji);
      const statusLine = '';
      const weatherConnected = !!(d && d.weatherOnline !== false) && navigator.onLine !== false;
      const weatherLine = weatherConnected
        ? [person.weather, person.weatherDisplay, person.condition].filter(Boolean).join(' ')
        : (isArabic ? '📵 غير متصل بالإنترنت' : '📵 Offline');
      const extras = [];
      const metaNode = makePersonMetaRow(person);
      if (metaNode) extras.push(metaNode);
      if (hasStatus) {
        const sp = document.createElement('div');
        sp.className = 'status-pill';
        sp.textContent = ((person.statusEmoji || '💬') + ' ' + (person.statusMessage || '')).trim();
        extras.push(sp);
      }
      for (const ln of [statusLine, weatherLine, person.location]) {
        if (!ln) continue;
        const p = document.createElement('p');
        p.textContent = ln;
        extras.push(p);
      }
      if (isPartner) {
        const callRow = document.createElement('div');
        callRow.className = 'call-action-row';
        const vcBtn = document.createElement('button');
        vcBtn.type = 'button';
        vcBtn.className = 'btn btn-sm';
        vcBtn.textContent = isArabic ? '📞 مكالمة صوتية' : '📞 Voice Call';
        vcBtn.onclick = (ev) => { ev.stopPropagation(); startWebCall(false); };
        const vidBtn = document.createElement('button');
        vidBtn.type = 'button';
        vidBtn.className = 'btn btn-sm';
        vidBtn.textContent = isArabic ? '📹 مكالمة فيديو' : '📹 Video Call';
        vidBtn.onclick = (ev) => { ev.stopPropagation(); startWebCall(true); };
        callRow.appendChild(vcBtn);
        callRow.appendChild(vidBtn);
        extras.push(callRow);
      }
      const card = makeInfoCard(person.name, [], extras);
      card.style.cursor = 'pointer';
      card.onclick = () => openPersonProfile(isPartner);
      return card;
    };
    box.appendChild(buildPersonCard(d.me, false));
    box.appendChild(buildPersonCard(d.partner, true));
  }

  function renderNotifications(d) {
    const bar = document.getElementById('notifSelectionBar');
    bar.classList.toggle('hidden', !notifSelectMode);
    document.getElementById('notifSelectedCount').textContent = isArabic
      ? (selectedNotifIds.size + ' محدد')
      : (selectedNotifIds.size + ' selected');
    const spCard = document.getElementById('notifSpecialDayCard');
    if (d.specialDay && d.alertSettings && d.alertSettings.previewDayCountInNotif) {
      const s = d.specialDay;
      const label = specialDayLabel(s);
      spCard.textContent = '💞 ' + s.title + (label ? (' — ' + label) : '');
      spCard.style.fontWeight = '700';
      spCard.classList.remove('hidden');
    } else {
      spCard.classList.add('hidden');
    }
    const nBox = document.getElementById('homeNotifList');
    nBox.textContent = '';
    const notifs = d.notifications || [];
    if (!notifs.length) {
      const p = document.createElement('p');
      p.textContent = isArabic ? 'مفيش إشعارات جديدة حالياً' : 'No notifications yet';
      nBox.appendChild(p);
      return;
    }
    for (const nt of notifs) {
      const extras = [];
      if (!notifSelectMode) {
        const delBtn = document.createElement('button');
        delBtn.type = 'button';
        delBtn.className = 'btn-outline btn-sm';
        delBtn.textContent = '🗑️';
        delBtn.onclick = (e) => {
          e.stopPropagation();
          openConfirmModal({
            title: isArabic ? 'حذف الإشعار' : 'Delete Notification',
            body: isArabic ? 'هل تريد حذف هذا الإشعار؟' : 'Delete this notification?',
            onConfirm: async () => {
              await apiFetch('/api/notifications/delete', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ id: nt.id })
              });
              await refreshState();
            }
          });
        };
        extras.push(delBtn);
      }
      const card = makeInfoCard((nt.isRead ? '' : '🔴 ') + nt.title, [nt.body, nt.timeText], extras);
      card.classList.add('sel-card');
      const isSel = notifSelectMode && selectedNotifIds.has(nt.id);
      if (isSel) card.classList.add('selected');
      if (notifSelectMode) {
        const b = document.createElement('div');
        b.className = 'sel-badge';
        b.textContent = isSel ? '✓' : '';
        card.appendChild(b);
        card.style.cursor = 'pointer';
        card.onclick = () => {
          if (selectedNotifIds.has(nt.id)) selectedNotifIds.delete(nt.id);
          else selectedNotifIds.add(nt.id);
          renderNotifications(d);
        };
      }
      nBox.appendChild(card);
    }
  }

  function localDayKey(ms) {
    const dt = new Date(ms || 0);
    return dt.getFullYear() + '-' + dt.getMonth() + '-' + dt.getDate();
  }

  function updateSelectionBar() {
    const bar = document.getElementById('chatSelectionBar');
    bar.classList.toggle('hidden', !selectMode);
    if (!selectMode) return;
    const count = selectedMsgIds.size;
    document.getElementById('chatSelectedCount').textContent = isArabic
      ? (count + ' محدد')
      : (count + ' selected');
    document.getElementById('chatReplySelectedBtn').classList.toggle('hidden', count !== 1);
  }

  function copyTexts(list) {
    const joined = list.map(m => m.text).filter(Boolean).join('\n');
    if (!joined) return;
    if (navigator.clipboard && navigator.clipboard.writeText) {
      navigator.clipboard.writeText(joined).catch(() => {});
    }
    showToast(isArabic ? '✓ تم النسخ' : '✓ Copied');
  }

  function openBatchMediaModal(m) {
    if (!m || !m.mediaItems || !m.mediaItems.length) return;
    batchModalMsgId = m.id;
    batchSelectMode = false;
    selectedBatchItemIds.clear();
    renderBatchMediaModalContent(m);
    batchMediaModal.classList.remove('hidden');
  }

  function renderBatchMediaModalContent(m) {
    const grid = document.getElementById('batchModalGrid');
    const capEl = document.getElementById('batchModalCaption');
    const selAllBtn = document.getElementById('batchSelectAllBtn');
    const delBtn = document.getElementById('batchDeleteSelectedBtn');
    const togBtn = document.getElementById('batchToggleSelectBtn');
    capEl.textContent = m.text || '';
    selAllBtn.classList.toggle('hidden', !batchSelectMode);
    delBtn.classList.toggle('hidden', !batchSelectMode || selectedBatchItemIds.size === 0);
    togBtn.textContent = batchSelectMode ? (isArabic ? 'إلغاء التحديد' : 'Cancel Select') : (isArabic ? '☑️ تحديد' : '☑️ Select');

    const ownerName = m.senderId === 'ME' ? (lastSnapshot && lastSnapshot.me ? lastSnapshot.me.name : 'Me') : (lastSnapshot && lastSnapshot.partner ? lastSnapshot.partner.name : 'Partner');
    const ownerIsPartner = m.senderId !== 'ME';
    const fullGallery = m.mediaItems.map(it => ({
      id: it.id,
      url: it.mediaUrl,
      isVideo: !!it.isVideo,
      ownerLabel: ownerName,
      ownerIsPartner: ownerIsPartner
    }));

    grid.textContent = '';
    m.mediaItems.forEach((it, idx) => {
      const tile = document.createElement('div');
      const isSel = selectedBatchItemIds.has(it.id);
      tile.className = 'batch-modal-item' + (isSel ? ' selected' : '');

      let holdTimer = null;
      let triggeredHold = false;
      tile.addEventListener('pointerdown', () => {
        triggeredHold = false;
        holdTimer = setTimeout(() => {
          triggeredHold = true;
          batchSelectMode = true;
          selectedBatchItemIds.add(it.id);
          playWebSound('tap');
          renderBatchMediaModalContent(m);
        }, 520);
      });
      tile.addEventListener('pointerup', () => clearTimeout(holdTimer));
      tile.addEventListener('pointerleave', () => clearTimeout(holdTimer));
      tile.addEventListener('pointercancel', () => clearTimeout(holdTimer));

      if (it.isVideo) {
        const vid = document.createElement('video');
        vid.muted = true;
        vid.playsInline = true;
        loadAuthMedia(vid, it.mediaUrl, false);
        tile.appendChild(vid);
        const playBadge = document.createElement('div');
        playBadge.className = 'video-play-badge';
        playBadge.textContent = '▶';
        tile.appendChild(playBadge);
      } else {
        const img = document.createElement('img');
        loadAuthMedia(img, it.mediaUrl, false);
        tile.appendChild(img);
      }

      if (batchSelectMode) {
        const badge = document.createElement('div');
        badge.className = 'batch-select-badge';
        badge.textContent = isSel ? '✓' : '';
        badge.style.background = isSel ? 'var(--primary)' : 'rgba(0,0,0,0.45)';
        tile.appendChild(badge);
      }

      tile.onclick = () => {
        if (triggeredHold) return;
        if (batchSelectMode) {
          if (selectedBatchItemIds.has(it.id)) selectedBatchItemIds.delete(it.id);
          else selectedBatchItemIds.add(it.id);
          renderBatchMediaModalContent(m);
        } else {
          openGalleryLightbox(fullGallery, idx);
        }
      };
      grid.appendChild(tile);
    });
  }

  function appendTextWithLinks(parent, rawText) {
    const str = String(rawText || '');
    const urlRe = /(?:https?:\/\/|www\.)[^\s<>"'`]+/gi;
    let lastIdx = 0;
    let match;
    while ((match = urlRe.exec(str)) !== null) {
      if (match.index > lastIdx) {
        parent.appendChild(document.createTextNode(str.slice(lastIdx, match.index)));
      }
      let rawUrl = match[0];
      let trailing = '';
      while (rawUrl.length && /[.,;:!?)\]}'"]/.test(rawUrl.slice(-1))) {
        trailing = rawUrl.slice(-1) + trailing;
        rawUrl = rawUrl.slice(0, -1);
      }
      if (rawUrl) {
        const href = /^https?:\/\//i.test(rawUrl) ? rawUrl : ('https://' + rawUrl);
        const a = document.createElement('a');
        a.href = '#';
        a.className = 'chat-ext-link';
        a.textContent = rawUrl;
        a.addEventListener('click', (e) => {
          e.preventDefault();
          e.stopPropagation();
          if (selectMode) return;
          openConfirmModal({
            safeConfirm: true,
            title: isArabic ? '⚠️ تحذير قبل فتح الرابط' : '⚠️ External Link Warning',
            body: (isArabic
              ? 'انتبه: الرابط ده خارجي وممكن يكون موقع احتيال أو سرقة بيانات. تأكد من مصدره قبل المتابعة:\n'
              : 'Caution: This external link could be a phishing or untrusted site. Verify before continuing:\n') + href,
            cancelLabel: isArabic ? 'إلغاء' : 'Cancel',
            confirmLabel: isArabic ? 'فتح الرابط' : 'Open Link',
            onConfirm: () => {
              window.open(href, '_blank', 'noopener,noreferrer');
            }
          });
        });
        parent.appendChild(a);
      }
      if (trailing) parent.appendChild(document.createTextNode(trailing));
      lastIdx = urlRe.lastIndex;
    }
    if (lastIdx < str.length) {
      parent.appendChild(document.createTextNode(str.slice(lastIdx)));
    }
  }

  function renderMessagesInto(box, messages, fullControls) {
    const wasBottom = Math.abs(box.scrollHeight - box.scrollTop - box.clientHeight) < 80;
    box.textContent = '';
    const meName = (lastSnapshot && lastSnapshot.me && lastSnapshot.me.name) || 'Me';
    const partnerName = (lastSnapshot && lastSnapshot.partner && lastSnapshot.partner.name) || 'Partner';
    let prevMsg = null;
    for (const m of messages) {
      const showPill = !prevMsg ||
        localDayKey(m.createdAt) !== localDayKey(prevMsg.createdAt) ||
        ((m.createdAt || 0) - (prevMsg.createdAt || 0)) >= 300000;
      if (showPill && m.dateGroupText) {
        const pill = document.createElement('div');
        pill.className = 'date-pill';
        pill.textContent = m.dateGroupText;
        box.appendChild(pill);
      }
      prevMsg = m;

      const ownerName = m.senderId === 'ME' ? meName : partnerName;
      const ownerIsPartner = m.senderId !== 'ME';
      const div = document.createElement('div');
      const isSelected = selectMode && selectedMsgIds.has(m.id);
      div.className = 'bubble ' + (m.senderId === 'ME' ? 'me' : 'partner') + (isSelected ? ' selected' : '');

      const revealDate = () => {
        if (revealedDateMsgIds.has(m.id)) revealedDateMsgIds.delete(m.id);
        else revealedDateMsgIds.add(m.id);
        if (lastSnapshot) renderChat(lastSnapshot);
      };

      if (fullControls && !selectMode && !m.recalled) {
        let sx = 0;
        let swiping = false;
        div.addEventListener('pointerdown', (e) => {
          sx = e.clientX;
          swiping = true;
        });
        div.addEventListener('pointermove', (e) => {
          if (!swiping) return;
          const dx = Math.max(-56, Math.min(56, e.clientX - sx));
          if (Math.abs(dx) > 10) div.style.transform = 'translateX(' + dx + 'px)';
        });
        const endSwipe = (e) => {
          if (!swiping) return;
          swiping = false;
          const dx = e.clientX - sx;
          div.style.transform = '';
          if (Math.abs(dx) > 46) {
            replyToMsg = m;
            playWebSound('swipe');
            document.getElementById('chatReplyText').textContent = (isArabic ? 'رد على: ' : 'Replying: ') + (m.text || m.msgType).slice(0, 35);
            document.getElementById('chatReplyBanner').classList.remove('hidden');
            document.getElementById('chatInput').focus();
          }
        };
        div.addEventListener('pointerup', endSwipe);
        div.addEventListener('pointercancel', () => { swiping = false; div.style.transform = ''; });
      }

      if (fullControls && selectMode) {
        div.style.cursor = 'pointer';
        div.onclick = () => {
          if (selectedMsgIds.has(m.id)) selectedMsgIds.delete(m.id);
          else selectedMsgIds.add(m.id);
          updateSelectionBar();
          if (lastSnapshot) renderChat(lastSnapshot);
        };
      }
      if (m.recalled) {
        const em = document.createElement('em');
        em.textContent = isArabic ? 'الرسالة دي اتسحبت' : 'Message recalled';
        div.appendChild(em);
      } else {
        if (m.replyToId) {
          const quoted = (lastSnapshot && lastSnapshot.messages || []).find(x => x.id === m.replyToId);
          if (quoted) {
            const qBox = document.createElement('div');
            qBox.style.fontSize = '11px';
            qBox.style.opacity = '0.75';
            qBox.style.borderInlineStart = '2px solid var(--primary)';
            qBox.style.paddingInlineStart = '6px';
            qBox.style.marginBottom = '4px';
            qBox.textContent = quoted.text || ('[' + quoted.msgType + ']');
            div.appendChild(qBox);
          }
        }
        if (m.msgType === 'CALL') {
          const parts = (m.text || '').split('|');
          const outcome = parts[0] || 'ANSWERED';
          const dur = parts[1] || '00:00';
          const kind = parts[2] || 'VOICE';
          const icon = kind === 'VIDEO' ? '📹 ' : '📞 ';
          let label = '';
          if (outcome === 'ANSWERED') {
            label = (kind === 'VIDEO' ? (isArabic ? 'مكالمة فيديو' : 'Video Call') : (isArabic ? 'مكالمة صوتية' : 'Voice Call')) + ' • ' + dur;
          } else if (outcome === 'CANCELED') {
            label = isArabic ? 'تم إلغاء المكالمة' : 'Canceled';
          } else if (outcome === 'MISSED') {
            label = isArabic ? 'مكالمة فائتة' : 'Missed call';
          } else {
            label = isArabic ? 'مفيش رد' : 'No answer';
          }
          const cp = document.createElement('div');
          cp.style.fontWeight = '700';
          cp.textContent = icon + label;
          div.appendChild(cp);
        } else if (m.msgType === 'MEDIA_BATCH' && m.mediaItems && m.mediaItems.length) {
          const grid = document.createElement('div');
          grid.className = 'batch-preview-grid';
          if (m.mediaItems.length === 1) grid.style.gridTemplateColumns = 'minmax(160px, 240px)';
          const maxShow = Math.min(4, m.mediaItems.length);
          for (let i = 0; i < maxShow; i++) {
            const it = m.mediaItems[i];
            const tile = document.createElement('div');
            tile.className = 'batch-preview-tile';
            if (it.isVideo) {
              const vid = document.createElement('video');
              loadAuthMedia(vid, it.mediaUrl, false);
              tile.appendChild(vid);
              const vtag = document.createElement('span');
              vtag.className = 'batch-vid-tag';
              vtag.textContent = '▶';
              tile.appendChild(vtag);
            } else {
              const img = document.createElement('img');
              loadAuthMedia(img, it.mediaUrl, false);
              tile.appendChild(img);
            }
            if (i === 3 && m.mediaItems.length > 4) {
              const ov = document.createElement('div');
              ov.className = 'batch-more-overlay';
              ov.textContent = '+' + (m.mediaItems.length - 4);
              tile.appendChild(ov);
            }
            grid.appendChild(tile);
          }
          grid.onclick = (e) => {
            if (selectMode) return;
            e.stopPropagation();
            revealedDateMsgIds.add(m.id);
            openBatchMediaModal(m);
            if (lastSnapshot) renderChat(lastSnapshot);
          };
          div.appendChild(grid);
          if (m.text) {
            const cap = document.createElement('div');
            cap.style.marginTop = '6px';
            appendTextWithLinks(cap, m.text);
            div.appendChild(cap);
          }
        } else if ((m.msgType === 'IMAGE' || m.msgType === 'GIF_SELFIE') && m.mediaUrl) {
          const img = document.createElement('img');
          img.className = 'chat-img';
          loadAuthMedia(img, m.mediaUrl, !selectMode, {
            id: m.id,
            ownerLabel: ownerName,
            ownerIsPartner: ownerIsPartner,
            onRevealDate: () => {
              revealedDateMsgIds.add(m.id);
              if (lastSnapshot) renderChat(lastSnapshot);
            }
          });
          div.appendChild(img);
          if (m.text && m.msgType !== 'GIF_SELFIE') {
            const cap = document.createElement('div');
            cap.style.marginTop = '6px';
            appendTextWithLinks(cap, m.text);
            div.appendChild(cap);
          }
        } else if (m.msgType === 'VIDEO' && m.mediaUrl) {
          const vWrap = document.createElement('div');
          vWrap.className = 'video-thumb-wrap chat-video-thumb';
          const vid = document.createElement('video');
          vid.muted = true;
          vid.playsInline = true;
          loadAuthMedia(vid, m.mediaUrl, false);
          vWrap.appendChild(vid);
          const pBadge = document.createElement('div');
          pBadge.className = 'video-play-badge';
          pBadge.textContent = '▶';
          vWrap.appendChild(pBadge);
          vWrap.onclick = (e) => {
            if (selectMode) return;
            e.stopPropagation();
            revealedDateMsgIds.add(m.id);
            openGalleryLightbox([{
              id: m.id,
              url: m.mediaUrl,
              isVideo: true,
              ownerLabel: ownerName,
              ownerIsPartner: ownerIsPartner
            }], 0);
          };
          div.appendChild(vWrap);
          if (m.text) {
            const cap = document.createElement('div');
            cap.style.marginTop = '6px';
            appendTextWithLinks(cap, m.text);
            div.appendChild(cap);
          }
        } else if (m.msgType === 'AUDIO' && m.mediaUrl) {
          if (m.text) {
            const p = document.createElement('div');
            appendTextWithLinks(p, m.text);
            div.appendChild(p);
          }
          const aud = document.createElement('audio');
          aud.controls = true;
          aud.style.marginTop = '6px';
          loadAuthMedia(aud, m.mediaUrl, false);
          div.appendChild(aud);
        } else if ((m.msgType === 'STICKER' || m.msgType === 'ANIMATED_EMOJI' || m.msgType === 'HEART_BURST') && (m.stickerUrlAr || m.stickerUrlEn)) {
          const stkImg = document.createElement('img');
          stkImg.className = 'chat-sticker-img';
          stkImg.src = isArabic ? (m.stickerUrlAr || m.stickerUrlEn) : (m.stickerUrlEn || m.stickerUrlAr);
          stkImg.alt = m.text || m.stickerId || 'sticker';
          div.appendChild(stkImg);
        } else if (m.text) {
          const p = document.createElement('div');
          appendTextWithLinks(p, m.text);
          p.style.cursor = 'pointer';
          p.onclick = () => { if (!selectMode) revealDate(); };
          div.appendChild(p);
        } else if (m.msgType !== 'TEXT') {
          const tag = document.createElement('div');
          tag.textContent = '[' + (m.mediaName || m.msgType) + ']';
          div.appendChild(tag);
        }
      }
      if (revealedDateMsgIds.has(m.id) && m.dateGroupText) {
        const dtPill = document.createElement('div');
        dtPill.className = 'msg-revealed-dt';
        dtPill.textContent = m.dateGroupText;
        div.appendChild(dtPill);
      }
      const meta = document.createElement('div');
      meta.className = 'bubble-meta';
      const tmWrap = document.createElement('span');
      tmWrap.style.display = 'inline-flex';
      tmWrap.style.alignItems = 'center';
      const tm = document.createElement('span');
      tm.textContent = m.timeText + (m.isEdited ? (isArabic ? ' • معدلة' : ' • edited') : '');
      tmWrap.appendChild(tm);
      if (m.senderId === 'ME' && !m.recalled) {
        const heartsSpan = document.createElement('span');
        const st = (m.status || 'SENT').toUpperCase();
        heartsSpan.className = 'seen-hearts ' + (st === 'READ' ? 'read' : 'sent');
        heartsSpan.setAttribute('aria-label', st);
        if (st === 'SENT') {
          heartsSpan.innerHTML = '<svg width="13" height="12" viewBox="0 0 24 22" fill="currentColor" aria-hidden="true"><path d="M12 21.5C11.1 21.5 0 14.2 0 6.7 0 2.8 3.2 0 6.9 0 9.1 0 10.9 1.1 12 2.6 13.1 1.1 14.9 0 17.1 0 20.8 0 24 2.8 24 6.7 24 14.2 12.9 21.5 12 21.5Z"/></svg>';
        } else {
          heartsSpan.innerHTML = '<svg width="21" height="12" viewBox="0 0 38 22" fill="currentColor" aria-hidden="true"><path d="M12 21.5C11.1 21.5 0 14.2 0 6.7 0 2.8 3.2 0 6.9 0 9.1 0 10.9 1.1 12 2.6 13.1 1.1 14.9 0 17.1 0 20.8 0 24 2.8 24 6.7 24 14.2 12.9 21.5 12 21.5Z"/><path transform="translate(14,0)" d="M12 21.5C11.1 21.5 0 14.2 0 6.7 0 2.8 3.2 0 6.9 0 9.1 0 10.9 1.1 12 2.6 13.1 1.1 14.9 0 17.1 0 20.8 0 24 2.8 24 6.7 24 14.2 12.9 21.5 12 21.5Z"/></svg>';
        }
        tmWrap.appendChild(heartsSpan);
      }
      meta.appendChild(tmWrap);
      const metaRight = document.createElement('span');
      metaRight.style.display = 'inline-flex';
      metaRight.style.alignItems = 'center';
      metaRight.style.gap = '4px';
      if (m.isFavorite) {
        const star = document.createElement('span');
        star.textContent = '⭐';
        metaRight.appendChild(star);
      }
      if (fullControls && !m.recalled && !selectMode) {
        const menuBtn = document.createElement('button');
        menuBtn.type = 'button';
        menuBtn.className = 'bubble-menu-btn';
        menuBtn.setAttribute('aria-label', isArabic ? 'خيارات الرسالة' : 'Message options');
        menuBtn.textContent = '⋮';
        menuBtn.addEventListener('pointerdown', (e) => e.stopPropagation());
        menuBtn.addEventListener('click', (e) => {
          e.stopPropagation();
          openChatMsgMenu(m);
        });
        metaRight.appendChild(menuBtn);
      }
      meta.appendChild(metaRight);
      div.appendChild(meta);
      box.appendChild(div);
    }
    if (fullControls && lastSnapshot && lastSnapshot.partnerTyping) {
      const tp = document.createElement('div');
      tp.className = 'typing-bubble';
      const h1 = document.createElement('span'); h1.className = 'typing-heart'; h1.appendChild(makeHeartSvg());
      const h2 = document.createElement('span'); h2.className = 'typing-heart'; h2.style.animationDelay = '0.2s'; h2.appendChild(makeHeartSvg());
      const h3 = document.createElement('span'); h3.className = 'typing-heart'; h3.style.animationDelay = '0.4s'; h3.appendChild(makeHeartSvg());
      const lb = document.createElement('span'); lb.textContent = isArabic ? 'جاري الكتابة...' : 'Typing...';
      tp.appendChild(h1); tp.appendChild(h2); tp.appendChild(h3); tp.appendChild(lb);
      box.appendChild(tp);
    }
    if (wasBottom) box.scrollTop = box.scrollHeight;
  }

  function getFilteredChatMessages(d) {
    const q = (document.getElementById('chatSearchInput').value || '').trim().toLowerCase();
    let list = d.messages || [];
    if (chatFavOnly) list = list.filter(m => m.isFavorite);
    if (q) list = list.filter(m => (m.text || '').toLowerCase().includes(q) || (m.mediaName || '').toLowerCase().includes(q));
    return list;
  }

  function renderChat(d) {
    updateSelectionBar();
    renderMessagesInto(document.getElementById('chatMessages'), getFilteredChatMessages(d), true);
  }

  function renderCalls(d) {
    const list = document.getElementById('callLogsList');
    const emptyNote = document.getElementById('callsEmptyNote');
    list.textContent = '';
    const logs = d.callLogs || [];
    emptyNote.classList.toggle('hidden', logs.length > 0);
    for (const c of logs) {
      const icon = c.callKind === 'VIDEO' ? '📹' : '📞';
      const dir = c.senderId === 'ME' ? (isArabic ? 'صادرة' : 'Outgoing') : (isArabic ? 'واردة' : 'Incoming');
      let outcomeTxt = '';
      if (c.outcome === 'ANSWERED') {
        outcomeTxt = (c.callKind === 'VIDEO' ? (isArabic ? 'مكالمة فيديو' : 'Video Call') : (isArabic ? 'مكالمة صوتية' : 'Voice Call')) + ' • ' + (c.durationText || '00:00');
      } else if (c.outcome === 'CANCELED') {
        outcomeTxt = isArabic ? 'تم إلغاء المكالمة' : 'Canceled';
      } else if (c.outcome === 'MISSED') {
        outcomeTxt = isArabic ? 'مكالمة فائتة' : 'Missed call';
      } else {
        outcomeTxt = isArabic ? 'مفيش رد' : 'No answer';
      }
      const acts = document.createElement('div');
      acts.className = 'row-wrap';
      const chk = document.createElement('input');
      chk.type = 'checkbox';
      chk.checked = selectedCallIds.has(c.id);
      chk.onchange = () => {
        if (chk.checked) selectedCallIds.add(c.id);
        else selectedCallIds.delete(c.id);
      };
      const delBtn = document.createElement('button');
      delBtn.type = 'button';
      delBtn.className = 'btn-outline btn-sm';
      delBtn.textContent = isArabic ? 'حذف' : 'Delete';
      delBtn.onclick = () => {
        openConfirmModal({
          title: isArabic ? 'حذف من سجل المكالمات' : 'Delete Call Log',
          body: isArabic ? 'هل تريد حذف هذا السجل؟' : 'Delete this call entry?',
          onConfirm: async () => {
            selectedCallIds.delete(c.id);
            await apiFetch('/api/call-logs/delete', {
              method: 'POST',
              headers: { 'Content-Type': 'application/json' },
              body: JSON.stringify({ id: c.id })
            });
            await refreshState();
          }
        });
      };
      const cbBtn = document.createElement('button');
      cbBtn.type = 'button';
      cbBtn.className = 'btn-outline btn-sm';
      cbBtn.textContent = c.callKind === 'VIDEO' ? '📹' : '📞';
      cbBtn.title = c.callKind === 'VIDEO' ? (isArabic ? 'مكالمة فيديو' : 'Video Call') : (isArabic ? 'مكالمة صوتية' : 'Voice Call');
      cbBtn.onclick = () => startWebCall(c.callKind === 'VIDEO');
      acts.appendChild(chk);
      acts.appendChild(cbBtn);
      acts.appendChild(delBtn);
      list.appendChild(makeInfoCard(icon + ' ' + outcomeTxt + ' (' + dir + ')', [c.dateGroupText || c.timeText], [acts]));
    }
  }

  function isAlbumGridOverview() {
    return memSubTab === 'albums' && !openedAlbum;
  }

  function getVisibleMemories(d) {
    const allMems = (d && d.memories) || [];
    if (memSubTab !== 'albums' || !openedAlbum) return allMems;
    if (openedAlbum.kind === 'smart') {
      if (openedAlbum.key === 'photos') return allMems.filter(m => !m.isVideo);
      if (openedAlbum.key === 'favorites') return allMems.filter(m => !!m.isFavorite);
      if (openedAlbum.key === 'videos') return allMems.filter(m => !!m.isVideo);
      return allMems;
    }
    if (openedAlbum.kind === 'custom') {
      const target = (openedAlbum.name || '').trim().toLowerCase();
      return allMems.filter(m => (m.albumName || '').trim().toLowerCase() === target);
    }
    return allMems;
  }

  function renderMemories(d) {
    const overview = isAlbumGridOverview();
    const headerBar = document.getElementById('memAlbumHeaderBar');
    const headerAddBtn = document.getElementById('memAlbumOpenedAddBtn');
    const showOpenedHeader = memSubTab === 'albums' && !!openedAlbum;
    headerBar.classList.toggle('hidden', !showOpenedHeader);
    if (showOpenedHeader && openedAlbum) {
      document.getElementById('memAlbumOpenedTitle').textContent = openedAlbum.title || '';
      headerAddBtn.classList.toggle('hidden', openedAlbum.kind !== 'custom');
    }

    const bar = document.getElementById('memSelectionBar');
    bar.classList.toggle('hidden', !memSelectMode);
    const activeSelCount = overview ? selectedAlbumIds.size : selectedMemoryIds.size;
    document.getElementById('memSelectedCount').textContent = isArabic
      ? (activeSelCount + ' محدد')
      : (activeSelCount + ' selected');
    document.getElementById('memAssignAlbumBtn').classList.toggle('hidden', overview);
    document.getElementById('memFavSelectedBtn').classList.toggle('hidden', overview);
    document.getElementById('memCommentSelectedBtn').classList.toggle('hidden', overview);
    document.getElementById('memRemoveFromAlbumBtn').classList.toggle(
      'hidden',
      !(memSelectMode && memSubTab === 'albums' && openedAlbum && openedAlbum.kind === 'custom')
    );

    const box = document.getElementById('memContentArea');
    box.textContent = '';
    const createBar = document.getElementById('memAlbumCreateBar');
    createBar.classList.toggle('hidden', !overview);

    const container = document.createElement('div');
    container.className = memGrid ? 'mem-grid' : 'mem-list';

    if (overview) {
      const memsAll = d.memories || [];
      const smartFolders = [
        { key: 'photos', title: isArabic ? '🖼️ الصور' : '🖼️ Photos', count: memsAll.filter(m => !m.isVideo).length },
        { key: 'favorites', title: isArabic ? '❤️ المفضلة' : '❤️ Favorites', count: memsAll.filter(m => m.isFavorite).length },
        { key: 'videos', title: isArabic ? '🎬 الفيديوهات' : '🎬 Videos', count: memsAll.filter(m => m.isVideo).length },
        { key: 'notes', title: isArabic ? '📝 الملاحظات' : '📝 Notes', count: (d.notes || []).length }
      ];
      for (const sf of smartFolders) {
        const sfCard = makeInfoCard(sf.title, [String(sf.count)]);
        sfCard.style.cursor = 'pointer';
        sfCard.onclick = () => {
          playWebSound('tap');
          if (sf.key === 'notes') {
            selectTab('notes');
            return;
          }
          openedAlbum = { kind: 'smart', key: sf.key, title: sf.title };
          memSelectMode = false;
          selectedMemoryIds.clear();
          renderMemories(d);
        };
        container.appendChild(sfCard);
      }
      for (const al of (d.albums || [])) {
        const card = document.createElement('div');
        const isSel = memSelectMode && selectedAlbumIds.has(al.id);
        card.className = 'card mem-card sel-card' + (isSel ? ' selected' : '');
        let holdTimer = null;
        let triggeredHold = false;
        let startX = 0;
        let startY = 0;
        card.addEventListener('pointerdown', (e) => {
          if (memSelectMode) return;
          startX = e.clientX;
          startY = e.clientY;
          triggeredHold = false;
          holdTimer = setTimeout(() => {
            triggeredHold = true;
            memSelectMode = true;
            selectedAlbumIds.clear();
            selectedAlbumIds.add(al.id);
            playWebSound('tap');
            renderMemories(d);
          }, 500);
        });
        card.addEventListener('pointermove', (e) => {
          if (holdTimer && Math.hypot(e.clientX - startX, e.clientY - startY) > 10) {
            clearTimeout(holdTimer);
            holdTimer = null;
          }
        });
        const clearHold = () => { if (holdTimer) { clearTimeout(holdTimer); holdTimer = null; } };
        card.addEventListener('pointerup', clearHold);
        card.addEventListener('pointerleave', clearHold);
        card.addEventListener('pointercancel', clearHold);

        if (al.coverUrl) {
          const img = document.createElement('img');
          loadAuthMedia(img, al.coverUrl, false);
          card.appendChild(img);
        }
        const t = document.createElement('h4');
        t.style.marginTop = '8px';
        t.textContent = al.name + ' (' + al.count + ')';
        card.appendChild(t);
        if (memSelectMode) {
          const b = document.createElement('div');
          b.className = 'sel-badge';
          b.textContent = isSel ? '✓' : '';
          card.appendChild(b);
          card.style.cursor = 'pointer';
          card.onclick = () => {
            if (triggeredHold) { triggeredHold = false; return; }
            if (selectedAlbumIds.has(al.id)) selectedAlbumIds.delete(al.id);
            else selectedAlbumIds.add(al.id);
            renderMemories(d);
          };
        } else {
          card.style.cursor = 'pointer';
          card.onclick = () => {
            if (triggeredHold) { triggeredHold = false; return; }
            playWebSound('tap');
            openedAlbum = { kind: 'custom', id: al.id, name: al.name, title: '📁 ' + al.name };
            memSelectMode = false;
            selectedMemoryIds.clear();
            renderMemories(d);
          };
          const delBtn = document.createElement('button');
          delBtn.type = 'button';
          delBtn.className = 'btn-outline btn-sm';
          delBtn.textContent = isArabic ? 'حذف الألبوم' : 'Delete Album';
          delBtn.onclick = (e) => {
            e.stopPropagation();
            openConfirmModal({
              title: isArabic ? 'حذف الألبوم' : 'Delete Album',
              body: isArabic ? ('هل تريد حذف ألبوم "' + al.name + '"؟') : ('Delete album "' + al.name + '"?'),
              onConfirm: async () => {
                await apiFetch('/api/album/delete', {
                  method: 'POST',
                  headers: { 'Content-Type': 'application/json' },
                  body: JSON.stringify({ id: al.id })
                });
                await refreshState();
              }
            });
          };
          card.appendChild(delBtn);
        }
        container.appendChild(card);
      }
      box.appendChild(container);
      return;
    }

    const mems = getVisibleMemories(d);
    if (!mems.length) {
      const emptyCard = document.createElement('div');
      emptyCard.className = 'card';
      const p = document.createElement('p');
      p.textContent = isArabic ? 'لا توجد صور أو فيديوهات هنا بعد.' : 'No photos or videos here yet.';
      emptyCard.appendChild(p);
      box.appendChild(emptyCard);
      return;
    }

    const mediaGallery = mems.filter(m => m.mediaUrl).map(m => ({
      id: m.id,
      url: m.mediaUrl,
      isVideo: !!m.isVideo
    }));
    const inCustomAlbum = !!(memSubTab === 'albums' && openedAlbum && openedAlbum.kind === 'custom');

    for (const mem of mems) {
      const card = document.createElement('div');
      const isSel = memSelectMode && selectedMemoryIds.has(mem.id);
      card.className = 'card mem-card mem-media-row sel-card' + (isSel ? ' selected' : '');

      let holdTimer = null;
      let triggeredHold = false;
      let startX = 0;
      let startY = 0;
      card.addEventListener('pointerdown', (e) => {
        if (memSelectMode) return;
        startX = e.clientX;
        startY = e.clientY;
        triggeredHold = false;
        holdTimer = setTimeout(() => {
          triggeredHold = true;
          memSelectMode = true;
          selectedMemoryIds.clear();
          selectedMemoryIds.add(mem.id);
          playWebSound('tap');
          setLabels(isArabic);
          renderMemories(d);
        }, 500);
      });
      card.addEventListener('pointermove', (e) => {
        if (holdTimer && Math.hypot(e.clientX - startX, e.clientY - startY) > 10) {
          clearTimeout(holdTimer);
          holdTimer = null;
        }
      });
      const clearHold = () => { if (holdTimer) { clearTimeout(holdTimer); holdTimer = null; } };
      card.addEventListener('pointerup', clearHold);
      card.addEventListener('pointerleave', clearHold);
      card.addEventListener('pointercancel', clearHold);

      if (!mem.isVideo && mem.mediaUrl) {
        const img = document.createElement('img');
        const gIdx = mediaGallery.findIndex(g => g.id === mem.id);
        loadAuthMedia(img, mem.mediaUrl, false);
        img.style.cursor = 'pointer';
        img.onclick = (e) => {
          if (triggeredHold) { e.stopPropagation(); triggeredHold = false; return; }
          if (memSelectMode) return;
          e.stopPropagation();
          openGalleryLightbox(mediaGallery, Math.max(0, gIdx));
        };
        card.appendChild(img);
      } else if (mem.isVideo && mem.mediaUrl) {
        const vWrap = document.createElement('div');
        vWrap.className = 'video-thumb-wrap';
        const vid = document.createElement('video');
        vid.muted = true;
        vid.playsInline = true;
        loadAuthMedia(vid, mem.mediaUrl, false);
        vWrap.appendChild(vid);
        const pBadge = document.createElement('div');
        pBadge.className = 'video-play-badge';
        pBadge.textContent = '▶';
        vWrap.appendChild(pBadge);
        vWrap.onclick = (e) => {
          if (triggeredHold) { e.stopPropagation(); triggeredHold = false; return; }
          if (memSelectMode) return;
          e.stopPropagation();
          const gIdx = mediaGallery.findIndex(g => g.id === mem.id);
          openGalleryLightbox(mediaGallery, Math.max(0, gIdx));
        };
        card.appendChild(vWrap);
      }
      const fallbackAlbum = (mem.albumName && mem.albumName.trim()) ? mem.albumName : (isArabic ? 'الصور والفيديوهات' : 'Photos & Videos');
      const cap = document.createElement('div');
      cap.style.fontWeight = '700';
      cap.style.marginTop = '8px';
      cap.textContent = (mem.caption || fallbackAlbum);
      const dt = document.createElement('div');
      dt.style.fontSize = '12px';
      dt.style.color = 'var(--muted)';
      if (inCustomAlbum && mem.addedToAlbumText) {
        dt.textContent = mem.dateText + ' • ' + (isArabic ? 'أُضيف للألبوم: ' : 'Added: ') + mem.addedToAlbumText;
      } else {
        dt.textContent = fallbackAlbum + ' • ' + mem.dateText;
      }
      const metaWrap = document.createElement('div');
      metaWrap.className = 'mem-meta';
      metaWrap.appendChild(cap);
      metaWrap.appendChild(dt);
      card.appendChild(metaWrap);

      if (memSelectMode) {
        const b = document.createElement('div');
        b.className = 'sel-badge';
        b.textContent = isSel ? '✓' : '';
        card.appendChild(b);
        card.style.cursor = 'pointer';
        card.onclick = () => {
          if (triggeredHold) { triggeredHold = false; return; }
          if (selectedMemoryIds.has(mem.id)) selectedMemoryIds.delete(mem.id);
          else selectedMemoryIds.add(mem.id);
          renderMemories(d);
        };
      } else {
        const acts = document.createElement('div');
        acts.className = 'row-wrap mem-acts';
        const editBtn = document.createElement('button');
        editBtn.type = 'button';
        editBtn.className = 'btn-outline btn-sm';
        editBtn.textContent = '✏️';
        editBtn.setAttribute('aria-label', isArabic ? 'تعديل الذكرى' : 'Edit Memory');
        editBtn.onclick = (e) => {
          e.stopPropagation();
          openMemEditModal(mem);
        };
        const favBtn = document.createElement('button');
        favBtn.type = 'button';
        favBtn.className = 'btn-outline btn-sm';
        favBtn.textContent = mem.isFavorite ? '❤️' : '🤍';
        favBtn.onclick = async (e) => {
          e.stopPropagation();
          await apiFetch('/api/memory/action', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ action: 'favorite', id: mem.id })
          });
          await refreshState();
        };
        const delBtn = document.createElement('button');
        delBtn.type = 'button';
        delBtn.className = 'btn-outline btn-sm';
        delBtn.textContent = '🗑️';
        delBtn.onclick = (e) => {
          e.stopPropagation();
          openConfirmModal({
            title: isArabic ? 'حذف الذكرى' : 'Delete Memory',
            body: isArabic ? 'هل تريد حذف هذه الذكرى نهائياً؟' : 'Delete this memory?',
            onConfirm: async () => {
              await apiFetch('/api/memory/action', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ action: 'delete', id: mem.id })
              });
              await refreshState();
            }
          });
        };
        acts.appendChild(editBtn);
        acts.appendChild(favBtn);
        acts.appendChild(delBtn);
        card.appendChild(acts);
      }
      container.appendChild(card);
    }
    box.appendChild(container);
  }

  function renderNotes(d) {
    const bar = document.getElementById('notesSelectionBar');
    bar.classList.toggle('hidden', !notesSelectMode);
    document.getElementById('notesSelectedCount').textContent = isArabic
      ? (selectedNoteIds.size + ' محدد')
      : (selectedNoteIds.size + ' selected');
    const list = document.getElementById('notesList');
    list.textContent = '';
    for (const n of (d.notes || [])) {
      const extras = [];
      if (!notesSelectMode) {
        const acts = document.createElement('div');
        acts.className = 'row-wrap';
        const eBtn = document.createElement('button');
        eBtn.type = 'button';
        eBtn.className = 'btn-outline btn-sm';
        eBtn.textContent = isArabic ? '✏️ تعديل' : '✏️ Edit';
        eBtn.onclick = () => {
          editingNoteId = n.id;
          document.getElementById('noteTitle').value = n.title || '';
          document.getElementById('noteContent').value = n.content || '';
          document.getElementById('noteModeSelect').value = n.mode === 'ALONE' ? 'ALONE' : 'TOGETHER';
          document.getElementById('noteDraftCheck').checked = !!n.isDraft;
          setLabels(isArabic);
        };
        const fBtn = document.createElement('button');
        fBtn.type = 'button';
        fBtn.className = 'btn-outline btn-sm';
        fBtn.textContent = n.isFavorite ? '❤️' : '🤍';
        fBtn.onclick = async () => {
          await apiFetch('/api/note/action', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ action: 'favorite', id: n.id })
          });
          await refreshState();
        };
        const dBtn = document.createElement('button');
        dBtn.type = 'button';
        dBtn.className = 'btn-outline btn-sm';
        dBtn.textContent = isArabic ? 'حذف' : 'Delete';
        dBtn.onclick = () => {
          openConfirmModal({
            title: isArabic ? 'حذف الملاحظة' : 'Delete Note',
            body: isArabic ? 'هل تريد حذف هذه الملاحظة؟' : 'Delete this note?',
            onConfirm: async () => {
              await apiFetch('/api/note/action', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ action: 'delete', id: n.id })
              });
              await refreshState();
            }
          });
        };
        acts.appendChild(eBtn);
        acts.appendChild(fBtn);
        acts.appendChild(dBtn);
        extras.push(acts);
      }
      const badge = n.isDraft ? ('[' + (isArabic ? 'مسودة' : 'Draft') + '] ') : '';
      const card = makeInfoCard(badge + (n.isFavorite ? '❤️ ' : '') + (n.title || '—'), [n.content, n.dateText], extras);
      card.classList.add('sel-card');
      const isSel = notesSelectMode && selectedNoteIds.has(n.id);
      if (isSel) card.classList.add('selected');
      if (notesSelectMode) {
        const b = document.createElement('div');
        b.className = 'sel-badge';
        b.textContent = isSel ? '✓' : '';
        card.appendChild(b);
        card.style.cursor = 'pointer';
        card.onclick = () => {
          if (selectedNoteIds.has(n.id)) selectedNoteIds.delete(n.id);
          else selectedNoteIds.add(n.id);
          renderNotes(d);
        };
      }
      list.appendChild(card);
    }
  }

  function pad2(n) { return (n < 10 ? '0' : '') + n; }

  function toLatinDigits(str) {
    return String(str == null ? '' : str)
      .replace(/[\u0660-\u0669]/g, ch => String(ch.charCodeAt(0) - 0x0660))
      .replace(/[\u06F0-\u06F9]/g, ch => String(ch.charCodeAt(0) - 0x06F0));
  }

  function formatIsoToDmy(iso) {
    const s = String(iso || '');
    const parts = s.split('-');
    if (parts.length === 3 && parts[0].length === 4 && parts[1].length === 2 && parts[2].length === 2) {
      return toLatinDigits(parts[2] + '/' + parts[1] + '/' + parts[0]);
    }
    return toLatinDigits(s);
  }

  function toIsoDate(y, mZero, d) {
    return y + '-' + pad2(mZero + 1) + '-' + pad2(d);
  }

  function getTodayIso() {
    const t = new Date();
    return toIsoDate(t.getFullYear(), t.getMonth(), t.getDate());
  }

  function getHolidaysForYearWeb(d, year) {
    if (webCalYearHolidaysCache[year]) return webCalYearHolidaysCache[year];
    const fromState = (d && d.holidays ? d.holidays : []).filter(h => {
      if (typeof h.year === 'number') return h.year === year;
      return h.isoDate && h.isoDate.indexOf(String(year) + '-') === 0;
    });
    return fromState;
  }

  async function ensureWebYearHolidays(year) {
    if (webCalYearHolidaysCache[year]) return webCalYearHolidaysCache[year];
    try {
      const res = await apiFetch('/api/calendar/holidays-year?year=' + encodeURIComponent(String(year)));
      const data = await res.json();
      if (Array.isArray(data.holidays)) {
        webCalYearHolidaysCache[year] = data.holidays;
      }
    } catch (_) {}
    return getHolidaysForYearWeb(lastCalState, year);
  }

  function getBirthdaysForYearWeb(d, year) {
    if (!d) return [];
    const today = new Date();
    const todayUtcMs = Date.UTC(today.getFullYear(), today.getMonth(), today.getDate());
    const todayYear = today.getFullYear();
    const out = [];
    const addEntry = (key, person, isMe) => {
      if (!person || person.birthdayEpochDay == null || isNaN(Number(person.birthdayEpochDay))) return;
      const bdayUtc = new Date(Number(person.birthdayEpochDay) * 86400000);
      const bYear = bdayUtc.getUTCFullYear();
      const bMonth = bdayUtc.getUTCMonth();
      const bDay = bdayUtc.getUTCDate();
      const maxDayInYear = new Date(Date.UTC(year, bMonth + 1, 0)).getUTCDate();
      const yrDay = Math.min(bDay, maxDayInYear);
      const isoDate = toIsoDate(year, bMonth, yrDay);
      const dateText = pad2(yrDay) + '/' + pad2(bMonth + 1) + '/' + year;
      const maxDayThis = new Date(Date.UTC(todayYear, bMonth + 1, 0)).getUTCDate();
      let nextYear = todayYear;
      let nextMs = Date.UTC(nextYear, bMonth, Math.min(bDay, maxDayThis));
      if (nextMs < todayUtcMs) {
        nextYear = todayYear + 1;
        const maxDayNext = new Date(Date.UTC(nextYear, bMonth + 1, 0)).getUTCDate();
        nextMs = Date.UTC(nextYear, bMonth, Math.min(bDay, maxDayNext));
      }
      const daysUntil = Math.max(0, Math.round((nextMs - todayUtcMs) / 86400000));
      const nextDateObj = new Date(nextMs);
      const nextDateText = pad2(nextDateObj.getUTCDate()) + '/' + pad2(nextDateObj.getUTCMonth() + 1) + '/' + nextYear;
      const turningAge = year > bYear ? (year - bYear) : null;
      const nextTurningAge = nextYear > bYear ? (nextYear - bYear) : null;
      const cleanName = (person.name || '').trim();
      const title = isMe
        ? (isArabic ? (cleanName ? 'عيد ميلادك (' + cleanName + ')' : 'عيد ميلادك') : (cleanName ? 'Your Birthday (' + cleanName + ')' : 'Your Birthday'))
        : (isArabic ? (cleanName ? 'عيد ميلاد ' + cleanName : 'عيد ميلاد الشريك') : (cleanName ? cleanName + "'s Birthday" : "Partner's Birthday"));
      out.push({
        key,
        title,
        isoDate,
        dateText,
        nextDateText,
        daysUntil,
        isToday: daysUntil === 0,
        turningAge,
        nextTurningAge
      });
    };
    addEntry('bday_me', d.me, true);
    addEntry('bday_partner', d.partner, false);
    return out;
  }

  function renderWebHolidaysModal(d) {
    const titleEl = document.getElementById('webHolidaysModalTitle');
    if (titleEl) {
      titleEl.textContent = (isArabic ? '🎉 الأعياد الرسمية — ' : '🎉 Official Holidays — ') + webCalYear;
    }
    const listBox = document.getElementById('webHolidaysModalList');
    if (!listBox) return;
    listBox.textContent = '';
    const bdays = getBirthdaysForYearWeb(d, webCalYear).sort((a, b) => a.isoDate.localeCompare(b.isoDate));
    const list = getHolidaysForYearWeb(d, webCalYear);
    if (!list.length && !bdays.length) return;
    const todayIso = getTodayIso();
    for (const b of bdays) {
      const row = document.createElement('div');
      row.className = 'web-hol-item' + (b.isoDate === todayIso ? ' is-today' : '');
      const info = document.createElement('div');
      info.className = 'stack';
      info.style.gap = '2px';
      const ttl = document.createElement('strong');
      ttl.style.fontSize = '13.5px';
      ttl.style.color = '#E56B82';
      const ageTxt = b.turningAge != null ? (isArabic ? (' • ' + b.turningAge + ' سنة') : (' • turns ' + b.turningAge)) : '';
      ttl.textContent = '🎂 ' + b.title + ageTxt;
      const dt = document.createElement('span');
      dt.style.fontSize = '12px';
      dt.style.color = 'var(--muted)';
      dt.textContent = toLatinDigits(b.dateText);
      info.appendChild(ttl);
      info.appendChild(dt);
      row.appendChild(info);
      if (b.isoDate === todayIso) {
        const badge = document.createElement('span');
        badge.style.fontSize = '11px';
        badge.style.fontWeight = '800';
        badge.style.color = 'var(--primary)';
        badge.textContent = isArabic ? 'اليوم' : 'Today';
        row.appendChild(badge);
      }
      listBox.appendChild(row);
    }
    for (const h of list) {
      const row = document.createElement('div');
      row.className = 'web-hol-item' + (h.isoDate === todayIso ? ' is-today' : '');
      const info = document.createElement('div');
      info.className = 'stack';
      info.style.gap = '2px';
      const ttl = document.createElement('strong');
      ttl.style.fontSize = '13.5px';
      ttl.textContent = h.title;
      const dt = document.createElement('span');
      dt.style.fontSize = '12px';
      dt.style.color = 'var(--muted)';
      dt.textContent = toLatinDigits(h.dateText || formatIsoToDmy(h.isoDate) || '');
      info.appendChild(ttl);
      info.appendChild(dt);
      row.appendChild(info);
      if (h.isoDate === todayIso) {
        const badge = document.createElement('span');
        badge.style.fontSize = '11px';
        badge.style.fontWeight = '800';
        badge.style.color = 'var(--primary)';
        badge.textContent = isArabic ? 'اليوم' : 'Today';
        row.appendChild(badge);
      }
      listBox.appendChild(row);
    }
  }

  function syncAllWebDateDmyHints() {
    document.querySelectorAll('input[type="date"]').forEach(inp => {
      if (!inp.id) return;
      let hint = inp.parentElement ? inp.parentElement.querySelector('[data-dmy-for="' + inp.id + '"]') : null;
      if (!hint && inp.parentElement) {
        hint = document.createElement('span');
        hint.className = 'web-dmy-hint';
        hint.dataset.dmyFor = inp.id;
        inp.insertAdjacentElement('afterend', hint);
      }
      if (!inp.dataset.dmyBound) {
        inp.dataset.dmyBound = '1';
        const upd = () => syncAllWebDateDmyHints();
        inp.addEventListener('change', upd);
        inp.addEventListener('input', upd);
      }
      if (hint) {
        const val = (inp.value || '').trim();
        hint.textContent = val ? ('📅 ' + formatIsoToDmy(val)) : '';
        hint.classList.toggle('hidden', !val);
      }
    });
  }

  function renderCalendar(d) {
    lastCalState = d;
    syncAllWebDateDmyHints();
    if (d && Array.isArray(d.holidays)) {
      const grouped = {};
      for (const h of d.holidays) {
        const yr = typeof h.year === 'number' ? h.year : (h.isoDate ? parseInt(h.isoDate.slice(0, 4), 10) : 0);
        if (yr) {
          if (!grouped[yr]) grouped[yr] = [];
          grouped[yr].push(h);
        }
      }
      Object.keys(grouped).forEach(yr => { webCalYearHolidaysCache[yr] = grouped[yr]; });
    }

    const monthTitleEl = document.getElementById('webCalMonthTitle');
    if (monthTitleEl) {
      let label = pad2(webCalMonth + 1) + '/' + webCalYear;
      try {
        label = toLatinDigits(new Date(Date.UTC(webCalYear, webCalMonth, 1)).toLocaleDateString(
          isArabic ? 'ar-EG-u-nu-latn' : 'en-US',
          { month: 'long', year: 'numeric', timeZone: 'UTC' }
        ));
      } catch (_) {}
      monthTitleEl.textContent = label + ' ▾';
    }

    const weekEl = document.getElementById('webCalWeekdays');
    if (weekEl) {
      weekEl.textContent = '';
      const days = isArabic ? ['ح', 'ن', 'ث', 'ر', 'خ', 'ج', 'س'] : ['S', 'M', 'T', 'W', 'T', 'F', 'S'];
      for (const w of days) {
        const sp = document.createElement('span');
        sp.textContent = w;
        weekEl.appendChild(sp);
      }
    }

    const yearHolidays = getHolidaysForYearWeb(d, webCalYear);
    const holidaysByIso = {};
    for (const h of yearHolidays) {
      if (!h.isoDate) continue;
      if (!holidaysByIso[h.isoDate]) holidaysByIso[h.isoDate] = [];
      holidaysByIso[h.isoDate].push(h);
    }
    const yearBirthdays = getBirthdaysForYearWeb(d, webCalYear);
    const birthdaysByIso = {};
    for (const b of yearBirthdays) {
      if (!birthdaysByIso[b.isoDate]) birthdaysByIso[b.isoDate] = [];
      birthdaysByIso[b.isoDate].push(b);
    }

    const calItems = (d && d.calendar) || [];
    const eventsByIso = {};
    for (const c of calItems) {
      const iso = c.isoDate || '';
      if (!iso) continue;
      if (!eventsByIso[iso]) eventsByIso[iso] = [];
      eventsByIso[iso].push(c);
    }

    const gridEl = document.getElementById('webCalGrid');
    if (gridEl) {
      gridEl.textContent = '';
      const firstUtc = new Date(Date.UTC(webCalYear, webCalMonth, 1));
      const offset = firstUtc.getUTCDay();
      const daysInMonth = new Date(Date.UTC(webCalYear, webCalMonth + 1, 0)).getUTCDate();
      const todayIso = getTodayIso();

      for (let i = 0; i < offset; i++) {
        const blank = document.createElement('div');
        blank.className = 'web-cal-cell empty';
        gridEl.appendChild(blank);
      }
      for (let dayNum = 1; dayNum <= daysInMonth; dayNum++) {
        const iso = toIsoDate(webCalYear, webCalMonth, dayNum);
        const hasHol = !!((holidaysByIso[iso] && holidaysByIso[iso].length) || (birthdaysByIso[iso] && birthdaysByIso[iso].length));
        const hasEvt = !!(eventsByIso[iso] && eventsByIso[iso].length);
        const isToday = iso === todayIso;
        const isSel = webCalSelectedIso === iso;
        const cell = document.createElement('button');
        cell.type = 'button';
        cell.className = 'web-cal-cell' +
          (isToday ? ' today' : '') +
          (hasHol ? ' has-holiday' : '') +
          (hasEvt ? ' has-event' : '') +
          (isSel ? ' selected' : '');
        const numSpan = document.createElement('span');
        numSpan.textContent = String(dayNum);
        cell.appendChild(numSpan);
        const dots = document.createElement('div');
        dots.className = 'web-cal-dots';
        if (hasEvt) {
          const de = document.createElement('span');
          de.className = 'web-cal-dot event';
          dots.appendChild(de);
        }
        if (hasHol) {
          const dh = document.createElement('span');
          dh.className = 'web-cal-dot holiday';
          dots.appendChild(dh);
        }
        cell.appendChild(dots);
        cell.onclick = () => {
          playWebSound('tap');
          webCalSelectedIso = (webCalSelectedIso === iso) ? null : iso;
          const calDateInput = document.getElementById('calDate');
          if (calDateInput && webCalSelectedIso) calDateInput.value = webCalSelectedIso;
          renderCalendar(lastCalState);
        };
        gridEl.appendChild(cell);
      }
    }

    const selBox = document.getElementById('webCalSelectedDayBox');
    if (selBox) {
      const selBdays = webCalSelectedIso ? (birthdaysByIso[webCalSelectedIso] || []) : [];
      const selHols = webCalSelectedIso ? (holidaysByIso[webCalSelectedIso] || []) : [];
      const selEvtsAll = webCalSelectedIso ? (eventsByIso[webCalSelectedIso] || []) : [];
      if (webCalSelectedIso && (selBdays.length || selHols.length || selEvtsAll.length)) {
        selBox.classList.remove('hidden');
        selBox.textContent = '';
        const head = document.createElement('strong');
        head.style.color = 'var(--primary)';
        head.style.fontSize = '13.5px';
        head.textContent = '📅 ' + formatIsoToDmy(webCalSelectedIso);
        selBox.appendChild(head);
        for (const b of selBdays) {
          const line = document.createElement('div');
          line.style.color = '#E56B82';
          line.style.fontSize = '13.5px';
          line.style.fontWeight = '700';
          const ageTxt = b.turningAge != null ? (isArabic ? (' • ' + b.turningAge + ' سنة') : (' • turns ' + b.turningAge)) : '';
          line.textContent = '🎂 ' + b.title + ageTxt;
          selBox.appendChild(line);
        }
        for (const h of selHols) {
          const line = document.createElement('div');
          line.style.color = '#E56B82';
          line.style.fontSize = '13.5px';
          line.style.fontWeight = '600';
          line.textContent = '🎉 ' + h.title;
          selBox.appendChild(line);
        }
        for (const ev of selEvtsAll) {
          const line = document.createElement('div');
          line.style.color = 'var(--primary)';
          line.style.fontSize = '13.5px';
          line.style.fontWeight = '600';
          line.textContent = (ev.kind === 'SPECIAL_DAY' ? '💞 ' : '📅 ') + ev.title;
          selBox.appendChild(line);
        }
      } else {
        selBox.classList.add('hidden');
      }
    }

    const list = document.getElementById('calendarList');
    if (!list) return;
    list.textContent = '';
    const visibleBdays = webCalSelectedIso
      ? (birthdaysByIso[webCalSelectedIso] || [])
      : yearBirthdays.slice().sort((a, b) => a.daysUntil - b.daysUntil);
    for (const b of visibleBdays) {
      const countdown = b.daysUntil === 0
        ? (isArabic ? 'النهاردة! 🎉🎂' : 'Today! 🎉🎂')
        : (b.daysUntil === 1
          ? (isArabic ? 'فاضل يوم واحد' : '1 day left')
          : (isArabic ? ('فاضل ' + b.daysUntil + ' يوم') : (b.daysUntil + ' days left')));
      const ageTxt = b.nextTurningAge != null ? (isArabic ? (' • ' + b.nextTurningAge + ' سنة') : (' • turns ' + b.nextTurningAge)) : '';
      const bCard = makeInfoCard('🎂 ' + b.title, [toLatinDigits(b.nextDateText) + ageTxt, countdown]);
      bCard.style.borderColor = 'var(--primary)';
      list.appendChild(bCard);
    }
    const filteredCal = webCalSelectedIso
      ? calItems.filter(c => (c.isoDate || '') === webCalSelectedIso)
      : calItems;
    if (!filteredCal.length && !visibleBdays.length) {
      const emptyCard = document.createElement('div');
      emptyCard.className = 'card';
      emptyCard.style.textAlign = 'center';
      emptyCard.style.color = 'var(--muted)';
      emptyCard.style.padding = '16px';
      emptyCard.textContent = webCalSelectedIso
        ? (isArabic ? '📅 مفيش مواعيد مسجلة في اليوم ده' : '📅 No events on this day')
        : (isArabic ? '📅 لا توجد مواعيد مسجلة بعد — أضف موعداً أو يوماً مميزاً' : '📅 No events yet — add an event or special day');
      list.appendChild(emptyCard);
    }
    for (const c of filteredCal) {
      const acts = document.createElement('div');
      acts.className = 'row-wrap';
      if (c.kind === 'SPECIAL_DAY') {
        const pinBtn = document.createElement('button');
        pinBtn.type = 'button';
        pinBtn.className = c.showOnHome ? 'btn btn-sm' : 'btn-outline btn-sm';
        pinBtn.textContent = c.showOnHome
          ? (isArabic ? '📌 مثبت بالرئيسية' : '📌 Shown on Home')
          : (isArabic ? 'تثبيت بالرئيسية' : 'Show on Home');
        pinBtn.onclick = async () => {
          await apiFetch('/api/calendar/pin', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ id: c.id })
          });
          await refreshState();
        };
        acts.appendChild(pinBtn);
      }
      const delBtn = document.createElement('button');
      delBtn.type = 'button';
      delBtn.className = 'btn-outline btn-sm';
      delBtn.textContent = isArabic ? 'حذف' : 'Delete';
      delBtn.onclick = () => {
        openConfirmModal({
          title: isArabic ? 'حذف من التقويم' : 'Delete Calendar Item',
          body: isArabic ? ('هل تريد حذف "' + c.title + '"؟') : ('Delete "' + c.title + '"?'),
          onConfirm: async () => {
            await apiFetch('/api/calendar/delete', {
              method: 'POST',
              headers: { 'Content-Type': 'application/json' },
              body: JSON.stringify({ id: c.id })
            });
            await refreshState();
          }
        });
      };
      acts.appendChild(delBtn);
      list.appendChild(
        makeInfoCard(
          (c.kind === 'SPECIAL_DAY' ? '💞 ' : '📅 ') + c.title,
          [c.dateText + ' • ' + c.timeText, c.notes],
          [acts]
        )
      );
    }

    const holModal = document.getElementById('webHolidaysModal');
    if (holModal && !holModal.classList.contains('hidden')) {
      renderWebHolidaysModal(d);
    }
  }

  function getStationeryCssClass(id) {
    if (id === 'cream_linen') return 'letter-paper-cream';
    if (id === 'starry_plum') return 'letter-paper-starry';
    return 'letter-paper-rose';
  }

  function renderLetters(d) {
    const bar = document.getElementById('lettersSelectionBar');
    bar.classList.toggle('hidden', !lettersSelectMode);
    document.getElementById('lettersSelectedCount').textContent = isArabic
      ? (selectedLetterIds.size + ' محدد')
      : (selectedLetterIds.size + ' selected');
    const list = document.getElementById('lettersList');
    list.textContent = '';
    const letters = d.letters || [];
    if (!letters.length) {
      const emptyCard = document.createElement('div');
      emptyCard.className = 'card';
      emptyCard.style.textAlign = 'center';
      emptyCard.style.color = 'var(--muted)';
      emptyCard.style.padding = '16px';
      emptyCard.textContent = isArabic ? '💌 لا توجد جوابات حب بعد' : '💌 No love letters yet';
      list.appendChild(emptyCard);
      return;
    }
    for (const l of letters) {
      const bodyLine = l.locked
        ? ((isArabic ? '🔒 جواب متأجل — هيتفتح يوم: ' : '🔒 Scheduled — unlocks: ') + l.unlockText)
        : l.body;
      const metaLine = l.locked ? l.senderName : (l.senderName + (l.timeText ? (' • ' + l.timeText) : ''));
      const extras = [];
      if (!lettersSelectMode) {
        const acts = document.createElement('div');
        acts.className = 'row-wrap';
        if (!l.locked) {
          const openBtn = document.createElement('button');
          openBtn.type = 'button';
          openBtn.className = 'btn btn-sm';
          openBtn.textContent = isArabic ? 'قراءة الجواب 💌' : 'Read Letter 💌';
          openBtn.onclick = async () => {
            openWebLetterReader(l);
            if (!l.isOpened && l.senderId === 'PARTNER') {
              await apiFetch('/api/letter/open', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ id: l.id })
              });
              await refreshState();
            }
          };
          acts.appendChild(openBtn);
        }
        const delBtn = document.createElement('button');
        delBtn.type = 'button';
        delBtn.className = 'btn-outline btn-sm';
        delBtn.textContent = isArabic ? 'حذف' : 'Delete';
        delBtn.onclick = () => {
          openConfirmModal({
            title: isArabic ? 'حذف جواب الحب' : 'Delete Love Letter',
            body: isArabic ? 'هل تريد حذف هذا الجواب؟' : 'Delete this love letter?',
            onConfirm: async () => {
              await apiFetch('/api/letter/delete', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ id: l.id })
              });
              await refreshState();
            }
          });
        };
        acts.appendChild(delBtn);
        extras.push(acts);
      }
      const card = makeInfoCard('💌 ' + l.title, [metaLine, bodyLine], extras);
      card.classList.add('sel-card', getStationeryCssClass(l.stationeryId));
      const isSel = lettersSelectMode && selectedLetterIds.has(l.id);
      if (isSel) card.classList.add('selected');
      if (lettersSelectMode) {
        const b = document.createElement('div');
        b.className = 'sel-badge';
        b.textContent = isSel ? '✓' : '';
        card.appendChild(b);
        card.style.cursor = 'pointer';
        card.onclick = () => {
          if (selectedLetterIds.has(l.id)) selectedLetterIds.delete(l.id);
          else selectedLetterIds.add(l.id);
          renderLetters(d);
        };
      }
      list.appendChild(card);
    }
  }

  function selectTab(nextTab) {
    const isSettingsShortcut = nextTab === 'settings';
    const targetDomTab = isSettingsShortcut ? 'profile' : nextTab;
    const prevTab = activeTab;
    const prevIdx = navTabOrder.indexOf(prevTab);
    const nextIdx = navTabOrder.indexOf(targetDomTab);
    activeTab = targetDomTab;
    playWebSound('tab');
    document.querySelectorAll('.tab-btn').forEach(b => {
      b.classList.toggle('active', b.dataset.tab === (isSettingsShortcut ? 'settings' : targetDomTab));
    });
    const isBack = (targetDomTab === 'home') || (nextIdx < prevIdx && prevTab !== 'home');
    navTabOrder.forEach(t => {
      const el = document.getElementById('tab' + t.charAt(0).toUpperCase() + t.slice(1));
      if (!el) return;
      el.classList.toggle('hidden', t !== activeTab);
      if (t === activeTab) {
        el.classList.remove('anim-slide-forward', 'anim-slide-back');
        void el.offsetWidth;
        el.classList.add(isBack ? 'anim-slide-back' : 'anim-slide-forward');
      }
    });
    if (isSettingsShortcut) {
      navigateSettings('hub');
    } else if (targetDomTab === 'profile') {
      navigateSettings('account');
    }
    if (targetDomTab === 'notifications' && sessionToken) {
      apiFetch('/api/notifications/read', { method: 'POST' }).catch(() => {});
    }
  }

  document.querySelectorAll('.tab-btn').forEach(btn => {
    btn.addEventListener('click', () => selectTab(btn.dataset.tab));
  });

  verifyBtn.addEventListener('click', submitCode);
  codeInput.addEventListener('keydown', e => { if (e.key === 'Enter') submitCode(); });
  appPinInput.addEventListener('keydown', e => { if (e.key === 'Enter') submitCode(); });
  retryReqBtn.addEventListener('click', () => requestAccess());
  document.getElementById('authModeQrBtn').addEventListener('click', () => requestAccess('qr'));
  document.getElementById('authModeReqBtn').addEventListener('click', () => requestAccess('req'));

  document.getElementById('pulseBtn').addEventListener('click', async () => {
    playWebSound('heart');
    heartPuff(false);
    await apiFetch('/api/heart-pulse', { method: 'POST' });
    showToast(isArabic ? '💖 اتبعتت بحبك موت لشريكك!' : '💖 Sent Love You Lots to your partner!');
  });

  document.getElementById('homeFloatingHeartsBtn').addEventListener('click', async () => {
    const next = !(lastSnapshot && lastSnapshot.floatingHomeHeartsEnabled);
    playWebSound(next ? 'floating_hearts' : 'tap');
    if (next) heartPuff(false);
    await apiFetch('/api/home/floating-hearts', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ enabled: next })
    });
    await refreshState();
  });

  document.getElementById('viewMyProfileBtn').addEventListener('click', () => openPersonProfile(false));
  document.getElementById('viewPartnerProfileBtn').addEventListener('click', () => openPersonProfile(true));

  document.getElementById('notifTopBtn').addEventListener('click', async () => {
    selectTab('notifications');
    await apiFetch('/api/notifications/read', { method: 'POST' });
    await refreshState();
  });
  document.getElementById('clearNotifBtn').addEventListener('click', () => {
    openConfirmModal({
      title: isArabic ? 'مسح جميع الإشعارات' : 'Clear All Notifications',
      body: isArabic ? 'هل تريد مسح جميع الإشعارات؟' : 'Clear all notifications?',
      confirmLabel: isArabic ? 'مسح الكل' : 'Clear All',
      onConfirm: async () => {
        playWebSound('tap');
        selectedNotifIds.clear();
        notifSelectMode = false;
        await apiFetch('/api/notifications/clear', { method: 'POST' });
        await refreshState();
      }
    });
  });
  document.getElementById('notifSelectModeBtn').addEventListener('click', () => {
    playWebSound('tap');
    notifSelectMode = !notifSelectMode;
    selectedNotifIds.clear();
    setLabels(isArabic);
    if (lastSnapshot) renderNotifications(lastSnapshot);
  });
  document.getElementById('notifCancelSelectBtn').addEventListener('click', () => {
    playWebSound('tap');
    notifSelectMode = false;
    selectedNotifIds.clear();
    setLabels(isArabic);
    if (lastSnapshot) renderNotifications(lastSnapshot);
  });
  document.getElementById('notifSelectAllBtn').addEventListener('click', () => {
    if (!lastSnapshot || !lastSnapshot.notifications) return;
    playWebSound('tap');
    for (const nt of lastSnapshot.notifications) selectedNotifIds.add(nt.id);
    renderNotifications(lastSnapshot);
  });
  document.getElementById('notifDeleteSelectedBtn').addEventListener('click', () => {
    const ids = Array.from(selectedNotifIds);
    if (!ids.length) return;
    openConfirmModal({
      title: isArabic ? 'حذف الإشعارات المحددة' : 'Delete Selected Notifications',
      body: isArabic ? ('هل تريد حذف ' + ids.length + ' إشعارات؟') : ('Delete ' + ids.length + ' selected notifications?'),
      onConfirm: async () => {
        await apiFetch('/api/notifications/delete', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ ids })
        });
        selectedNotifIds.clear();
        notifSelectMode = false;
        setLabels(isArabic);
        await refreshState();
      }
    });
  });

  document.getElementById('chatSelectModeBtn').addEventListener('click', () => {
    playWebSound('tap');
    selectMode = !selectMode;
    selectedMsgIds.clear();
    if (lastSnapshot) renderChat(lastSnapshot);
  });
  document.getElementById('chatCancelSelectBtn').addEventListener('click', () => {
    playWebSound('tap');
    selectMode = false;
    selectedMsgIds.clear();
    if (lastSnapshot) renderChat(lastSnapshot);
  });
  document.getElementById('chatSelectAllBtn').addEventListener('click', () => {
    if (!lastSnapshot) return;
    playWebSound('tap');
    const filtered = getFilteredChatMessages(lastSnapshot);
    for (const m of filtered) selectedMsgIds.add(m.id);
    if (lastSnapshot) renderChat(lastSnapshot);
  });
  document.getElementById('chatCopySelectedBtn').addEventListener('click', () => {
    if (!lastSnapshot) return;
    playWebSound('tap');
    const list = (lastSnapshot.messages || []).filter(m => selectedMsgIds.has(m.id));
    copyTexts(list);
    selectMode = false;
    selectedMsgIds.clear();
    renderChat(lastSnapshot);
  });
  document.getElementById('chatReplySelectedBtn').addEventListener('click', () => {
    if (!lastSnapshot || selectedMsgIds.size !== 1) return;
    const id = Array.from(selectedMsgIds)[0];
    const target = (lastSnapshot.messages || []).find(m => m.id === id);
    if (target) {
      replyToMsg = target;
      playWebSound('swipe');
      document.getElementById('chatReplyText').textContent = (isArabic ? 'رد على: ' : 'Replying: ') + (target.text || target.msgType).slice(0, 35);
      document.getElementById('chatReplyBanner').classList.remove('hidden');
    }
    selectMode = false;
    selectedMsgIds.clear();
    renderChat(lastSnapshot);
  });
  document.getElementById('chatDeleteMeSelectedBtn').addEventListener('click', () => {
    const ids = Array.from(selectedMsgIds);
    if (!ids.length) return;
    openConfirmModal({
      title: isArabic ? 'مسح الرسائل المحددة' : 'Delete Selected Messages',
      body: isArabic ? ('هل تريد مسح ' + ids.length + ' رسائل من جهازك؟') : ('Delete ' + ids.length + ' messages for you?'),
      onConfirm: async () => {
        playWebSound('tap');
        await apiFetch('/api/chat/action', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ action: 'delete', ids })
        });
        selectMode = false;
        selectedMsgIds.clear();
        await refreshState();
      }
    });
  });
  document.getElementById('chatFavSelectedBtn').addEventListener('click', async () => {
    if (!lastSnapshot) return;
    const selectedMsgs = (lastSnapshot.messages || []).filter(m => selectedMsgIds.has(m.id) && !m.recalled);
    if (!selectedMsgs.length) return;
    const allFav = selectedMsgs.every(m => !!m.isFavorite);
    playWebSound('save');
    await apiFetch('/api/chat/action', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        action: 'favorite',
        ids: selectedMsgs.map(m => m.id),
        favorite: !allFav
      })
    });
    selectMode = false;
    selectedMsgIds.clear();
    await refreshState();
  });
  document.getElementById('chatRecallBothSelectedBtn').addEventListener('click', () => {
    if (!lastSnapshot) return;
    const ids = (lastSnapshot.messages || [])
      .filter(m => selectedMsgIds.has(m.id) && m.senderId === 'ME' && !m.recalled)
      .map(m => m.id);
    if (!ids.length) return;
    openConfirmModal({
      title: isArabic ? 'مسح من عند الطرفين' : 'Recall Selected',
      body: isArabic ? ('هل تريد مسح ' + ids.length + ' رسائل من عندك ومن عند شريكك؟') : ('Recall ' + ids.length + ' messages for both?'),
      onConfirm: async () => {
        playWebSound('tap');
        await apiFetch('/api/chat/action', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ action: 'recall', ids })
        });
        selectMode = false;
        selectedMsgIds.clear();
        await refreshState();
      }
    });
  });

  function openChatMsgMenu(m) {
    if (!m || m.recalled) return;
    playWebSound('tap');
    const listBox = document.getElementById('chatMsgMenuList');
    listBox.textContent = '';
    const addOpt = (label, danger, handler) => {
      const b = document.createElement('button');
      b.type = 'button';
      b.className = danger ? 'settings-pill-btn btn-outline-danger' : 'settings-pill-btn';
      b.textContent = label;
      b.onclick = () => {
        chatMsgMenuModal.classList.add('hidden');
        handler();
      };
      listBox.appendChild(b);
    };
    addOpt(isArabic ? '↩ رد' : '↩ Reply', false, () => {
      replyToMsg = m;
      playWebSound('swipe');
      document.getElementById('chatReplyText').textContent = (isArabic ? 'رد على: ' : 'Replying: ') + (m.text || m.msgType).slice(0, 35);
      document.getElementById('chatReplyBanner').classList.remove('hidden');
      document.getElementById('chatInput').focus();
    });
    if (m.senderId === 'ME' && m.msgType === 'TEXT') {
      addOpt(isArabic ? '✏️ تعديل' : '✏️ Edit', false, () => {
        editingChatMsgId = m.id;
        const inp = document.getElementById('chatEditInput');
        inp.value = m.text || '';
        document.getElementById('chatEditBar').classList.remove('hidden');
        inp.focus();
      });
    }
    if (m.text) {
      addOpt(isArabic ? '📋 نسخ' : '📋 Copy', false, () => copyTexts([m]));
    }
    addOpt(
      m.isFavorite
        ? (isArabic ? '⭐ إزالة من المفضلة' : '⭐ Remove from Favorites')
        : (isArabic ? '☆ إضافة للمفضلة' : '☆ Add to Favorites'),
      false,
      async () => {
        await apiFetch('/api/chat/action', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ action: 'favorite', id: m.id, favorite: !m.isFavorite })
        });
        await refreshState();
      }
    );
    addOpt(isArabic ? '☑️ تحديد' : '☑️ Select', false, () => {
      selectMode = true;
      selectedMsgIds.clear();
      selectedMsgIds.add(m.id);
      updateSelectionBar();
      if (lastSnapshot) renderChat(lastSnapshot);
    });
    addOpt(isArabic ? '🗑️ مسح من عندي' : '🗑️ Delete for me', true, () => {
      openConfirmModal({
        title: isArabic ? 'مسح الرسالة' : 'Delete Message',
        body: isArabic ? 'هل تريد مسح هذه الرسالة من جهازك؟' : 'Delete this message from your view?',
        onConfirm: async () => {
          await apiFetch('/api/chat/action', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ action: 'delete', id: m.id })
          });
          await refreshState();
        }
      });
    });
    if (m.senderId === 'ME') {
      addOpt(isArabic ? '🧹 مسح من عند الطرفين' : '🧹 Recall for both', true, () => {
        openConfirmModal({
          title: isArabic ? 'مسح من عند الطرفين' : 'Recall Message',
          body: isArabic ? 'هل تريد مسح هذه الرسالة من عندك ومن عند شريكك؟' : 'Recall this message for both you and your partner?',
          onConfirm: async () => {
            await apiFetch('/api/chat/action', {
              method: 'POST',
              headers: { 'Content-Type': 'application/json' },
              body: JSON.stringify({ action: 'recall', id: m.id })
            });
            await refreshState();
          }
        });
      });
    }
    chatMsgMenuModal.classList.remove('hidden');
  }
  document.getElementById('chatMsgMenuCancelBtn').addEventListener('click', () => {
    playWebSound('tap');
    chatMsgMenuModal.classList.add('hidden');
  });
  chatMsgMenuModal.addEventListener('click', (e) => {
    if (e.target === chatMsgMenuModal) chatMsgMenuModal.classList.add('hidden');
  });

  function emitTypingState(isNonEmpty) {
    if (!sessionToken) return;
    if (isNonEmpty !== lastSentTyping) {
      lastSentTyping = isNonEmpty;
      apiFetch('/api/chat/typing', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ typing: isNonEmpty })
      }).catch(() => {});
    }
    clearInterval(typingKeepaliveTimer);
    if (isNonEmpty) {
      typingKeepaliveTimer = setInterval(() => {
        if (!sessionToken || !lastSentTyping || document.hidden) return;
        apiFetch('/api/chat/typing', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ typing: true })
        }).catch(() => {});
      }, 3800);
    }
  }

  const chatInputEl = document.getElementById('chatInput');
  chatInputEl.addEventListener('input', () => emitTypingState(chatInputEl.value.trim().length > 0));
  chatInputEl.addEventListener('blur', () => {
    if (chatInputEl.value.trim().length === 0) emitTypingState(false);
  });

  async function submitChatInput(inputEl) {
    const txt = inputEl.value.trim();
    if (!txt) return;
    inputEl.value = '';
    emitTypingState(false);
    const rId = replyToMsg ? replyToMsg.id : null;
    replyToMsg = null;
    document.getElementById('chatReplyBanner').classList.add('hidden');
    playWebSound('send');
    await apiFetch('/api/chat/send', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ msgType: 'TEXT', text: txt, replyToId: rId })
    });
    await refreshState();
  }
  document.getElementById('chatForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    await submitChatInput(chatInputEl);
  });
  document.getElementById('chatCancelReplyBtn').addEventListener('click', () => {
    replyToMsg = null;
    document.getElementById('chatReplyBanner').classList.add('hidden');
  });
  document.getElementById('chatEditCancelBtn').addEventListener('click', () => {
    editingChatMsgId = null;
    document.getElementById('chatEditBar').classList.add('hidden');
  });
  document.getElementById('chatEditSaveBtn').addEventListener('click', async () => {
    const newText = document.getElementById('chatEditInput').value.trim();
    if (!editingChatMsgId || !newText) return;
    playWebSound('tap');
    await apiFetch('/api/chat/action', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ action: 'edit', id: editingChatMsgId, text: newText })
    });
    editingChatMsgId = null;
    document.getElementById('chatEditBar').classList.add('hidden');
    await refreshState();
  });
  document.getElementById('callsSelectAllBtn').addEventListener('click', () => {
    if (!lastSnapshot || !lastSnapshot.callLogs) return;
    playWebSound('tap');
    for (const c of lastSnapshot.callLogs) selectedCallIds.add(c.id);
    renderCalls(lastSnapshot);
  });
  document.getElementById('callsDeleteSelectedBtn').addEventListener('click', () => {
    const ids = Array.from(selectedCallIds);
    if (!ids.length) return;
    openConfirmModal({
      title: isArabic ? 'حذف سجل المكالمات' : 'Delete Call Logs',
      body: isArabic ? ('هل تريد حذف ' + ids.length + ' سجلات؟') : ('Delete ' + ids.length + ' selected call entries?'),
      onConfirm: async () => {
        playWebSound('tap');
        await apiFetch('/api/call-logs/delete', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ ids })
        });
        selectedCallIds.clear();
        await refreshState();
      }
    });
  });
  document.getElementById('chatSearchInput').addEventListener('input', () => {
    if (lastSnapshot) renderChat(lastSnapshot);
  });
  document.getElementById('chatFavOnlyBtn').addEventListener('click', () => {
    playWebSound('tap');
    chatFavOnly = !chatFavOnly;
    document.getElementById('chatFavOnlyBtn').classList.toggle('btn', chatFavOnly);
    if (lastSnapshot) renderChat(lastSnapshot);
  });
  async function loadWebStickers() {
    if (!sessionToken) return;
    try {
      const res = await apiFetch('/api/stickers');
      const data = await res.json();
      webStickersCache = data.stickers || [];
      webStickerPacksCache = data.packs || [];
      webCustomPacksCache = data.customPacks || [];
      renderWebStickerDrawer();
    } catch (_) {}
  }

  function filterStickersByTab(list, tab) {
    return (list || []).filter(s => {
      if (tab === 'static') return !s.isAnimated;
      if (tab === 'animated') return !!s.isAnimated;
      if (tab === 'legacy') return !s.isAsset;
      return true;
    });
  }

  function renderWebStickerDrawer() {
    const tabStickers = document.getElementById('webStickerTabStickers');
    const tabPacks = document.getElementById('webStickerTabPacks');
    const subFilters = document.getElementById('webStickerSubFilters');
    const filterRow = document.getElementById('webStickerFilterRow');
    const grid = document.getElementById('webStickerGrid');
    const packsView = document.getElementById('webStickerPacksView');
    if (!filterRow || !grid || !packsView) return;

    if (tabStickers) tabStickers.className = (activeStickerDrawerTab === 'stickers' ? 'btn btn-sm' : 'btn-outline btn-sm');
    if (tabPacks) tabPacks.className = (activeStickerDrawerTab === 'packs' ? 'btn btn-sm' : 'btn-outline btn-sm');

    const showPacks = activeStickerDrawerTab === 'packs';
    if (subFilters) subFilters.classList.toggle('hidden', showPacks);
    filterRow.classList.toggle('hidden', showPacks);
    grid.classList.toggle('hidden', showPacks);
    packsView.classList.toggle('hidden', !showPacks);

    if (showPacks) {
      packsView.textContent = '';
      const addBtn = document.createElement('button');
      addBtn.type = 'button';
      addBtn.className = 'btn btn-sm';
      addBtn.textContent = isArabic ? '+ إضافة حزمة ملصقات' : '+ Add Sticker Pack';
      addBtn.onclick = () => {
        playWebSound('tap');
        document.getElementById('webAddPackModal').classList.remove('hidden');
      };
      packsView.appendChild(addBtn);

      for (const cp of webCustomPacksCache) {
        const row = document.createElement('div');
        row.className = 'settings-pill-btn';
        row.style.cursor = 'default';
        const info = document.createElement('span');
        info.textContent = (cp.badgeEmoji || '📦') + ' ' + cp.name + ' (' + (cp.count || 0) + ')';
        const del = document.createElement('button');
        del.type = 'button';
        del.className = 'btn-danger-pill btn-sm';
        del.textContent = isArabic ? 'حذف' : 'Delete';
        del.onclick = async () => {
          playWebSound('tap');
          await apiFetch('/api/stickers/custom-pack/delete', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ packId: cp.id })
          });
          if (activeStickerPackFilter === cp.id) activeStickerPackFilter = 'all';
          await loadWebStickers();
        };
        row.appendChild(info);
        row.appendChild(del);
        packsView.appendChild(row);
      }

      for (const p of webStickerPacksCache) {
        const row = document.createElement('div');
        row.className = 'settings-pill-btn';
        row.style.cursor = 'default';
        const info = document.createElement('span');
        info.textContent = (p.badgeEmoji || '💖') + ' ' + (isArabic ? p.titleAr : p.titleEn);
        row.appendChild(info);
        packsView.appendChild(row);
      }
      return;
    }

    const customFlat = [];
    for (const cp of webCustomPacksCache) {
      for (const cs of (cp.stickers || [])) {
        customFlat.push({
          id: cs.id,
          packId: cp.id,
          label: cs.label || cp.name,
          isAnimated: !!cs.isAnimated,
          url: cs.url + '&t=' + encodeURIComponent(sessionToken || ''),
          isCustom: true
        });
      }
    }

    if (subFilters) {
      const staticCnt = webStickersCache.filter(s => !s.isAnimated).length + customFlat.filter(s => !s.isAnimated).length;
      const animCnt = webStickersCache.filter(s => !!s.isAnimated).length + customFlat.filter(s => !!s.isAnimated).length;
      const motions = [
        { id: 'static', lbl: (isArabic ? 'ثابتة' : 'Static') + ' (' + staticCnt + ')' },
        { id: 'animated', lbl: (isArabic ? 'متحركة' : 'Animated') + ' (' + animCnt + ')' }
      ];
      subFilters.textContent = '';
      for (const m of motions) {
        const b = document.createElement('button');
        b.type = 'button';
        b.className = (activeStickerMotion === m.id ? 'btn btn-sm' : 'btn-outline btn-sm');
        b.style.flex = '1';
        b.textContent = m.lbl;
        b.onclick = () => {
          playWebSound('tap');
          activeStickerMotion = m.id;
          activeStickerPackFilter = 'all';
          renderWebStickerDrawer();
        };
        subFilters.appendChild(b);
      }
    }

    const isAnimTab = activeStickerMotion === 'animated';
    const builtInFiltered = webStickersCache.filter(s => !!s.isAnimated === isAnimTab);
    const customFiltered = customFlat.filter(s => !!s.isAnimated === isAnimTab);

    filterRow.textContent = '';
    const allChip = document.createElement('button');
    allChip.type = 'button';
    allChip.className = (activeStickerPackFilter === 'all' ? 'btn btn-sm' : 'btn-outline btn-sm');
    allChip.textContent = (isArabic ? 'الكل' : 'All') + ' (' + (builtInFiltered.length + customFiltered.length) + ')';
    allChip.onclick = () => {
      playWebSound('tap');
      activeStickerPackFilter = 'all';
      renderWebStickerDrawer();
    };
    filterRow.appendChild(allChip);

    for (const p of webStickerPacksCache) {
      if (!builtInFiltered.some(s => s.packId === p.id)) continue;
      const b = document.createElement('button');
      b.type = 'button';
      b.className = (activeStickerPackFilter === p.id ? 'btn btn-sm' : 'btn-outline btn-sm');
      b.textContent = (p.badgeEmoji || '') + ' ' + (isArabic ? p.titleAr : p.titleEn);
      b.onclick = () => {
        playWebSound('tap');
        activeStickerPackFilter = p.id;
        renderWebStickerDrawer();
      };
      filterRow.appendChild(b);
    }

    for (const cp of webCustomPacksCache) {
      if (!customFiltered.some(s => s.packId === cp.id)) continue;
      const b = document.createElement('button');
      b.type = 'button';
      b.className = (activeStickerPackFilter === cp.id ? 'btn btn-sm' : 'btn-outline btn-sm');
      b.textContent = (cp.badgeEmoji || '📦') + ' ' + cp.name;
      b.onclick = () => {
        playWebSound('tap');
        activeStickerPackFilter = cp.id;
        renderWebStickerDrawer();
      };
      filterRow.appendChild(b);
    }

    grid.textContent = '';
    const showBuiltIn = builtInFiltered.filter(s => activeStickerPackFilter === 'all' || s.packId === activeStickerPackFilter);
    for (const s of showBuiltIn) {
      const tile = document.createElement('button');
      tile.type = 'button';
      tile.className = 'web-sticker-tile';
      if (s.isAsset && (s.urlAr || s.urlEn)) {
        const img = document.createElement('img');
        img.src = isArabic ? (s.urlAr || s.urlEn) : (s.urlEn || s.urlAr);
        img.alt = isArabic ? s.labelAr : s.labelEn;
        img.loading = 'lazy';
        tile.appendChild(img);
      } else {
        const em = document.createElement('div');
        em.style.fontSize = '30px';
        em.textContent = s.emoji || '💖';
        tile.appendChild(em);
      }
      const lbl = document.createElement('span');
      lbl.textContent = isArabic ? s.labelAr : s.labelEn;
      tile.appendChild(lbl);
      tile.onclick = async () => {
        playWebSound('send');
        await apiFetch('/api/chat/send', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            msgType: 'STICKER',
            text: isArabic ? s.labelAr : s.labelEn,
            stickerId: s.id
          })
        });
        document.getElementById('webStickerDrawer').classList.add('hidden');
        await refreshState();
      };
      grid.appendChild(tile);
    }

    const showCustom = customFiltered.filter(s => activeStickerPackFilter === 'all' || s.packId === activeStickerPackFilter);
    for (const cs of showCustom) {
      const tile = document.createElement('button');
      tile.type = 'button';
      tile.className = 'web-sticker-tile';
      const img = document.createElement('img');
      img.src = cs.url;
      img.alt = cs.label;
      img.loading = 'lazy';
      tile.appendChild(img);
      const lbl = document.createElement('span');
      lbl.textContent = cs.label;
      tile.appendChild(lbl);
      tile.onclick = async () => {
        playWebSound('send');
        await apiFetch('/api/stickers/custom-pack/send', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ packId: cs.packId, id: cs.id })
        });
        document.getElementById('webStickerDrawer').classList.add('hidden');
        await refreshState();
      };
      grid.appendChild(tile);
    }
  }

  document.getElementById('webStickerTabStickers').addEventListener('click', () => {
    playWebSound('tap');
    activeStickerDrawerTab = 'stickers';
    renderWebStickerDrawer();
  });
  document.getElementById('webStickerTabPacks').addEventListener('click', () => {
    playWebSound('tap');
    activeStickerDrawerTab = 'packs';
    renderWebStickerDrawer();
  });
  document.querySelectorAll('.web-pack-emoji-opt').forEach(btn => {
    btn.addEventListener('click', () => {
      selectedNewPackEmoji = btn.dataset.em || '💖';
      document.querySelectorAll('.web-pack-emoji-opt').forEach(x => x.classList.toggle('btn', x === btn));
    });
  });
  document.getElementById('webPackPickImagesBtn').addEventListener('click', () => {
    document.getElementById('webPackImagesInput').click();
  });
  document.getElementById('webPackPickZipBtn').addEventListener('click', () => {
    document.getElementById('webPackZipInput').click();
  });
  document.getElementById('webAddPackCancelBtn').addEventListener('click', () => {
    document.getElementById('webAddPackModal').classList.add('hidden');
  });
  document.getElementById('webAddPackModal').addEventListener('click', (e) => {
    if (e.target.id === 'webAddPackModal') document.getElementById('webAddPackModal').classList.add('hidden');
  });
  document.getElementById('webPackImagesInput').addEventListener('change', async (e) => {
    const fileList = Array.from(e.target.files || []).slice(0, 30);
    if (!fileList.length) return;
    const name = (document.getElementById('webNewPackName').value || '').trim() || (isArabic ? 'حزمتي' : 'My Pack');
    const files = [];
    for (const f of fileList) {
      try {
        const dataUrl = await readFileAsBase64(f);
        files.push({ name: f.name, dataUrl });
      } catch (_) {}
    }
    if (files.length) {
      const res = await apiFetch('/api/stickers/custom-pack/create', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ name, badgeEmoji: selectedNewPackEmoji, files })
      });
      if (res.ok) {
        document.getElementById('webNewPackName').value = '';
        document.getElementById('webAddPackModal').classList.add('hidden');
        showToast(isArabic ? '✓ اتضافت الحزمة بنجاح' : '✓ Pack added');
        await loadWebStickers();
      } else {
        showToast(isArabic ? 'تعذر إضافة الحزمة' : 'Failed to add pack');
      }
    }
    e.target.value = '';
  });
  document.getElementById('webPackZipInput').addEventListener('change', async (e) => {
    const f = (e.target.files || [])[0];
    if (!f) return;
    const name = (document.getElementById('webNewPackName').value || '').trim();
    try {
      const zipDataUrl = await readFileAsBase64(f);
      const res = await apiFetch('/api/stickers/custom-pack/create', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ name, badgeEmoji: selectedNewPackEmoji, zipDataUrl })
      });
      if (res.ok) {
        document.getElementById('webNewPackName').value = '';
        document.getElementById('webAddPackModal').classList.add('hidden');
        showToast(isArabic ? '✓ تم استيراد الحزمة بنجاح' : '✓ Pack imported');
        await loadWebStickers();
      } else {
        showToast(isArabic ? 'الملف مش حزمة صالحة' : 'Invalid sticker archive');
      }
    } catch (_) {}
    e.target.value = '';
  });

  // Auto-hide sticker drawer when focusing/clicking message input or empty chat area
  const _chatInForSticker = document.getElementById('chatInput');
  const _chatBoxForSticker = document.getElementById('chatMessages');
  if (_chatInForSticker) {
    _chatInForSticker.addEventListener('focus', () => document.getElementById('webStickerDrawer').classList.add('hidden'));
    _chatInForSticker.addEventListener('click', () => document.getElementById('webStickerDrawer').classList.add('hidden'));
  }
  if (_chatBoxForSticker) {
    _chatBoxForSticker.addEventListener('click', (e) => {
      if (e.target === _chatBoxForSticker) {
        document.getElementById('webStickerDrawer').classList.add('hidden');
      }
    });
  }

  document.getElementById('webStickerToggleBtn').addEventListener('click', async () => {
    playWebSound('tap');
    const drawer = document.getElementById('webStickerDrawer');
    drawer.classList.toggle('hidden');
    if (!drawer.classList.contains('hidden')) {
      if (!webStickersCache.length) {
        await loadWebStickers();
      } else {
        renderWebStickerDrawer();
      }
    }
  });

  document.querySelectorAll('.sticker-btn').forEach(btn => {
    btn.addEventListener('click', async () => {
      playWebSound('send');
      await apiFetch('/api/chat/send', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ msgType: 'STICKER', text: btn.dataset.txt, stickerId: btn.dataset.sticker })
      });
      await refreshState();
    });
  });

  function readFileAsBase64(file) {
    return new Promise((resolve, reject) => {
      try {
        const r = new FileReader();
        r.onload = () => resolve(String(r.result || ''));
        r.onerror = () => reject(new Error('Failed to read file'));
        r.readAsDataURL(file);
      } catch (err) {
        reject(err);
      }
    });
  }

  function renderComposerThumbs() {
    const grid = document.getElementById('composerThumbGrid');
    grid.textContent = '';
    pendingBatchItems.forEach((item, idx) => {
      const card = document.createElement('div');
      card.className = 'composer-thumb-card';
      if (item.isVideo) {
        const vid = document.createElement('video');
        vid.src = item.dataUrl;
        vid.muted = true;
        card.appendChild(vid);
      } else {
        const img = document.createElement('img');
        img.src = item.dataUrl;
        card.appendChild(img);
      }
      const row = document.createElement('div');
      row.className = 'row-wrap';
      row.style.justifyContent = 'space-between';
      if (!item.isVideo) {
        const ed = document.createElement('button');
        ed.type = 'button';
        ed.className = 'btn-outline btn-sm';
        ed.textContent = isArabic ? '✏️ تعديل' : '✏️ Edit';
        ed.onclick = () => openPhotoEditorForIndex(idx);
        row.appendChild(ed);
      }
      const rm = document.createElement('button');
      rm.type = 'button';
      rm.className = 'btn-outline btn-sm';
      rm.textContent = '🗑️';
      rm.onclick = () => {
        pendingBatchItems.splice(idx, 1);
        if (!pendingBatchItems.length) {
          chatComposerModal.classList.add('hidden');
        } else {
          renderComposerThumbs();
        }
      };
      row.appendChild(rm);
      card.appendChild(row);
      grid.appendChild(card);
    });
  }

  function setEditorTrashState(showTrash, hoverTrash) {
    const toolbarRow = document.getElementById('editorToolbarRow');
    const trashZone = document.getElementById('editorTrashZone');
    if (toolbarRow) toolbarRow.classList.toggle('hidden', !!showTrash);
    if (trashZone) {
      trashZone.classList.toggle('hidden', !showTrash);
      trashZone.classList.toggle('active', !!hoverTrash);
    }
  }

  function updateEditorUndoRedoBtns() {
    const u = document.getElementById('editorUndoBtn');
    const r = document.getElementById('editorRedoBtn');
    if (u) u.style.opacity = editorUndoStack.length ? '1' : '0.5';
    if (r) r.style.opacity = editorRedoStack.length ? '1' : '0.5';
  }

  function loadImageIntoPhotoEditor(dataUrl) {
    const im = new Image();
    im.onload = () => {
      editorBaseImg = im;
      editorRotation = 0;
      editorZoom = 1;
      editorPanX = 0;
      editorPanY = 0;
      editorDrawMode = false;
      editorStrokes = [];
      editorLayers = [];
      editorUndoStack = [];
      editorRedoStack = [];
      editorSelectedLayerIdx = -1;
      document.getElementById('editorDrawBtn').className = 'btn-editor-pill';
      setEditorTrashState(false, false);
      updateEditorUndoRedoBtns();
      drawEditorCanvas();
      webPhotoEditorModal.classList.remove('hidden');
    };
    im.onerror = () => showToast(isArabic ? 'فشل فتح الصورة للتعديل' : 'Failed to load photo for editing');
    im.src = dataUrl;
  }

  function openPhotoEditorForIndex(idx) {
    const item = pendingBatchItems[idx];
    if (!item || item.isVideo) return;
    editorContext = 'chat';
    editingBatchIndex = idx;
    loadImageIntoPhotoEditor(item.dataUrl);
  }

  function openPhotoEditorForPendingMemory(idx) {
    const item = pendingMemUploads[idx];
    if (!item || item.isVideo) return;
    editorContext = 'memory_pending';
    editingMemUploadIndex = idx;
    editingBatchIndex = -1;
    loadImageIntoPhotoEditor(item.dataUrl);
  }

  function drawRoundedRectPath(ctx, x, y, w, h, r) {
    const rad = Math.max(0, Math.min(r, w / 2, h / 2));
    ctx.beginPath();
    ctx.moveTo(x + rad, y);
    ctx.arcTo(x + w, y, x + w, y + h, rad);
    ctx.arcTo(x + w, y + h, x, y + h, rad);
    ctx.arcTo(x, y + h, x, y, rad);
    ctx.arcTo(x, y, x + w, y, rad);
    ctx.closePath();
  }

  function wrapCanvasText(ctx, text, maxWidth) {
    const paras = String(text || '').split('\n');
    const lines = [];
    for (const para of paras) {
      const words = para.split(/\s+/).filter(Boolean);
      if (!words.length) { lines.push(''); continue; }
      let line = '';
      for (const word of words) {
        const candidate = line ? (line + ' ' + word) : word;
        if (ctx.measureText(candidate).width <= maxWidth) {
          line = candidate;
        } else {
          if (line) { lines.push(line); line = ''; }
          if (ctx.measureText(word).width <= maxWidth) {
            line = word;
          } else {
            let sub = '';
            for (const ch of Array.from(word)) {
              if (ctx.measureText(sub + ch).width <= maxWidth || !sub) sub += ch;
              else { lines.push(sub); sub = ch; }
            }
            line = sub;
          }
        }
      }
      if (line) lines.push(line);
    }
    return lines.length ? lines : [''];
  }

  function computeLayerLocalBox(ctx, lay, canvasW) {
    if (lay.kind === 'photo' && lay.img) {
      const lw = Math.min(canvasW * 0.42, lay.img.width || canvasW * 0.35);
      const lh = lw * ((lay.img.height || lw) / (lay.img.width || lw));
      return { w: lw, h: lh, lines: [], lineH: 0 };
    }
    ctx.font = 'bold 32px system-ui, sans-serif';
    const maxTextW = Math.max(90, 220 * (lay.boxWidthScale || 1));
    const lines = wrapCanvasText(ctx, lay.text, maxTextW);
    const lineH = 38;
    let measuredW = 0;
    for (const ln of lines) {
      measuredW = Math.max(measuredW, ctx.measureText(ln).width);
    }
    const padX = 24;
    const padY = 14;
    const boxW = Math.max(measuredW + padX * 2, 110 * (lay.boxWidthScale || 1));
    const boxH = Math.max(lines.length * lineH + padY * 2, 54 * (lay.boxHeightScale || 1));
    return { w: boxW, h: boxH, lines, lineH };
  }

  function drawEditorCanvas(forExport = false) {
    const canvas = document.getElementById('editorCanvas');
    if (!canvas || !editorBaseImg) return;
    const maxSide = 920;
    const ratio = Math.min(maxSide / editorBaseImg.width, maxSide / editorBaseImg.height, 1);
    const w = Math.round(editorBaseImg.width * ratio);
    const h = Math.round(editorBaseImg.height * ratio);
    canvas.width = w;
    canvas.height = h;
    const ctx = canvas.getContext('2d');
    ctx.clearRect(0, 0, w, h);
    ctx.save();
    ctx.translate(w / 2 + editorPanX, h / 2 + editorPanY);
    ctx.rotate((editorRotation * Math.PI) / 180);
    ctx.scale(editorZoom, editorZoom);
    ctx.drawImage(editorBaseImg, -w / 2, -h / 2, w, h);
    ctx.restore();

    for (const s of editorStrokes) {
      if (!s.pts || s.pts.length < 2) continue;
      ctx.save();
      ctx.strokeStyle = s.color || '#FF5A8A';
      ctx.lineWidth = s.width || 6;
      ctx.lineCap = 'round';
      ctx.lineJoin = 'round';
      ctx.beginPath();
      ctx.moveTo(s.pts[0].x * w, s.pts[0].y * h);
      for (let i = 1; i < s.pts.length; i++) {
        ctx.lineTo(s.pts[i].x * w, s.pts[i].y * h);
      }
      ctx.stroke();
      ctx.restore();
    }

    editorLayers.forEach((lay, idx) => {
      ctx.save();
      ctx.translate(lay.x * w, lay.y * h);
      ctx.rotate(((lay.rot || 0) * Math.PI) / 180);
      ctx.scale(lay.scale || 1, lay.scale || 1);
      const metrics = computeLayerLocalBox(ctx, lay, w);
      lay._halfW = metrics.w / 2;
      lay._halfH = metrics.h / 2;

      if (lay.kind === 'photo' && lay.img) {
        ctx.drawImage(lay.img, -metrics.w / 2, -metrics.h / 2, metrics.w, metrics.h);
      } else if (lay.kind === 'text') {
        if (lay.hasBorderFrame) {
          drawRoundedRectPath(ctx, -metrics.w / 2, -metrics.h / 2, metrics.w, metrics.h, Math.min(metrics.w, metrics.h) / 2);
          ctx.fillStyle = 'rgba(0,0,0,0.32)';
          ctx.fill();
          ctx.lineWidth = 4;
          ctx.strokeStyle = lay.borderFrameColor || '#FF5A8A';
          ctx.stroke();
        }
        ctx.font = 'bold 32px system-ui, sans-serif';
        ctx.textAlign = 'center';
        ctx.textBaseline = 'middle';
        ctx.lineWidth = 5;
        ctx.strokeStyle = 'rgba(0,0,0,0.65)';
        ctx.fillStyle = lay.color || '#FFFFFF';
        const lines = metrics.lines;
        const startY = -((lines.length - 1) * metrics.lineH) / 2;
        lines.forEach((ln, li) => {
          const ly = startY + li * metrics.lineH;
          ctx.strokeText(ln, 0, ly);
          ctx.fillText(ln, 0, ly);
        });
      }

      if (!forExport && idx === editorSelectedLayerIdx) {
        const hw = metrics.w / 2;
        const hh = metrics.h / 2;
        ctx.save();
        ctx.setLineDash([6, 4]);
        ctx.lineWidth = 2;
        ctx.strokeStyle = '#FF5A8A';
        ctx.strokeRect(-hw - 4, -hh - 4, metrics.w + 8, metrics.h + 8);
        ctx.setLineDash([]);
        ctx.beginPath();
        ctx.moveTo(0, -hh - 4);
        ctx.lineTo(0, -hh - 26);
        ctx.strokeStyle = '#38BDF8';
        ctx.lineWidth = 2.5;
        ctx.stroke();
        const drawKnob = (kx, ky, fill) => {
          ctx.beginPath();
          ctx.arc(kx, ky, 9, 0, Math.PI * 2);
          ctx.fillStyle = fill;
          ctx.fill();
          ctx.lineWidth = 2.5;
          ctx.strokeStyle = '#FFFFFF';
          ctx.stroke();
        };
        drawKnob(0, -hh - 26, '#38BDF8');
        if (lay.kind === 'text') {
          drawKnob(hw + 4, 0, '#FF5A8A');
          drawKnob(0, hh + 4, '#FF5A8A');
        }
        drawKnob(hw + 4, hh + 4, '#FACC15');
        ctx.restore();
      }
      ctx.restore();
    });
  }

  (() => {
    const canvas = document.getElementById('editorCanvas');
    canvas.style.touchAction = 'none';
    let dragMode = null;
    let draggingLayerIdx = -1;
    let hoveringTrash = false;
    let activeStroke = null;
    let lastX = 0;
    let lastY = 0;
    let pinchDist = 0;
    let pinchAngle = 0;
    let pinchStartZoom = 1;
    let pinchStartRot = 0;
    let pinchLayerIdx = -1;
    let handleStartDist = 1;
    let handleStartScale = 1;
    let handleStartBoxW = 1;
    let handleStartBoxH = 1;

    function isOverTrashZone(clientX, clientY) {
      const tz = document.getElementById('editorTrashZone');
      if (!tz || tz.classList.contains('hidden')) return false;
      const r = tz.getBoundingClientRect();
      return clientX >= r.left - 18 && clientX <= r.right + 18 && clientY >= r.top - 18 && clientY <= r.bottom + 18;
    }

    function toCanvasLocal(lay, clientX, clientY) {
      const rect = canvas.getBoundingClientRect();
      const cx = ((clientX - rect.left) / Math.max(1, rect.width)) * canvas.width;
      const cy = ((clientY - rect.top) / Math.max(1, rect.height)) * canvas.height;
      const dx = cx - lay.x * canvas.width;
      const dy = cy - lay.y * canvas.height;
      const rad = -((lay.rot || 0) * Math.PI) / 180;
      const rx = dx * Math.cos(rad) - dy * Math.sin(rad);
      const ry = dx * Math.sin(rad) + dy * Math.cos(rad);
      const sc = lay.scale || 1;
      return { lx: rx / sc, ly: ry / sc, cx, cy, dx, dy };
    }

    canvas.addEventListener('wheel', (e) => {
      e.preventDefault();
      const targetIdx = editorSelectedLayerIdx >= 0 ? editorSelectedLayerIdx : (editorLayers.length - 1);
      const topLay = targetIdx >= 0 ? editorLayers[targetIdx] : null;
      if (topLay && e.shiftKey) {
        topLay.scale = Math.max(0.25, Math.min(4.5, (topLay.scale || 1) + (e.deltaY < 0 ? 0.12 : -0.12)));
      } else {
        editorZoom = Math.max(0.45, Math.min(5.5, editorZoom + (e.deltaY < 0 ? 0.15 : -0.15)));
      }
      drawEditorCanvas();
    }, { passive: false });

    canvas.addEventListener('touchstart', (e) => {
      if (e.touches.length === 2) {
        const rect = canvas.getBoundingClientRect();
        const dx = e.touches[0].clientX - e.touches[1].clientX;
        const dy = e.touches[0].clientY - e.touches[1].clientY;
        const mx = ((e.touches[0].clientX + e.touches[1].clientX) / 2 - rect.left) / rect.width;
        const my = ((e.touches[0].clientY + e.touches[1].clientY) / 2 - rect.top) / rect.height;
        pinchDist = Math.hypot(dx, dy);
        pinchAngle = Math.atan2(dy, dx) * 180 / Math.PI;
        if (draggingLayerIdx >= 0 && editorLayers[draggingLayerIdx]) {
          pinchLayerIdx = draggingLayerIdx;
        } else if (editorSelectedLayerIdx >= 0 && editorLayers[editorSelectedLayerIdx]) {
          pinchLayerIdx = editorSelectedLayerIdx;
        } else {
          const revIdx = [...editorLayers].reverse().findIndex(l => Math.hypot(l.x - mx, l.y - my) < 0.24);
          pinchLayerIdx = revIdx >= 0 ? (editorLayers.length - 1 - revIdx) : -1;
        }
        if (pinchLayerIdx >= 0 && editorLayers[pinchLayerIdx]) {
          pinchStartZoom = editorLayers[pinchLayerIdx].scale || 1;
          pinchStartRot = editorLayers[pinchLayerIdx].rot || 0;
        } else {
          pinchStartZoom = editorZoom;
          pinchStartRot = editorRotation;
        }
      }
    }, { passive: true });

    canvas.addEventListener('touchmove', (e) => {
      if (e.touches.length === 2 && pinchDist > 0) {
        e.preventDefault();
        const dx = e.touches[0].clientX - e.touches[1].clientX;
        const dy = e.touches[0].clientY - e.touches[1].clientY;
        const dist = Math.hypot(dx, dy);
        const ang = Math.atan2(dy, dx) * 180 / Math.PI;
        if (pinchLayerIdx >= 0 && editorLayers[pinchLayerIdx]) {
          editorLayers[pinchLayerIdx].scale = Math.max(0.25, Math.min(4.5, pinchStartZoom * (dist / pinchDist)));
          editorLayers[pinchLayerIdx].rot = pinchStartRot + (ang - pinchAngle);
        } else {
          editorZoom = Math.max(0.4, Math.min(6, pinchStartZoom * (dist / pinchDist)));
          editorRotation = pinchStartRot + (ang - pinchAngle);
        }
        drawEditorCanvas();
      }
    }, { passive: false });

    canvas.addEventListener('pointerdown', (e) => {
      const rect = canvas.getBoundingClientRect();
      const nx = (e.clientX - rect.left) / rect.width;
      const ny = (e.clientY - rect.top) / rect.height;
      lastX = e.clientX;
      lastY = e.clientY;
      if (editorDrawMode) {
        dragMode = 'draw';
        draggingLayerIdx = -1;
        editorSelectedLayerIdx = -1;
        activeStroke = { color: '#FF5A8A', width: 6, pts: [{ x: nx, y: ny }] };
        editorStrokes.push(activeStroke);
        editorUndoStack.push({ kind: 'stroke', item: activeStroke });
        editorRedoStack = [];
        updateEditorUndoRedoBtns();
        drawEditorCanvas();
        return;
      }

      if (editorSelectedLayerIdx >= 0 && editorLayers[editorSelectedLayerIdx]) {
        const selLay = editorLayers[editorSelectedLayerIdx];
        const hw = selLay._halfW || 60;
        const hh = selLay._halfH || 30;
        const pt = toCanvasLocal(selLay, e.clientX, e.clientY);
        const tol = 26;
        if (Math.hypot(pt.lx, pt.ly - (-hh - 26)) <= tol) {
          draggingLayerIdx = editorSelectedLayerIdx;
          dragMode = 'handle_rot';
          return;
        }
        if (Math.hypot(pt.lx - (hw + 4), pt.ly - (hh + 4)) <= tol) {
          draggingLayerIdx = editorSelectedLayerIdx;
          dragMode = 'handle_scale';
          handleStartDist = Math.max(12, Math.hypot(pt.dx, pt.dy));
          handleStartScale = selLay.scale || 1;
          return;
        }
        if (selLay.kind === 'text' && Math.hypot(pt.lx - (hw + 4), pt.ly) <= tol) {
          draggingLayerIdx = editorSelectedLayerIdx;
          dragMode = 'handle_width';
          handleStartBoxW = selLay.boxWidthScale || 1;
          return;
        }
        if (selLay.kind === 'text' && Math.hypot(pt.lx, pt.ly - (hh + 4)) <= tol) {
          draggingLayerIdx = editorSelectedLayerIdx;
          dragMode = 'handle_height';
          handleStartBoxH = selLay.boxHeightScale || 1;
          return;
        }
      }

      let foundIdx = -1;
      for (let i = editorLayers.length - 1; i >= 0; i--) {
        const lay = editorLayers[i];
        const pt = toCanvasLocal(lay, e.clientX, e.clientY);
        const hw = Math.max(48, lay._halfW || 56);
        const hh = Math.max(36, lay._halfH || 40);
        if (Math.abs(pt.lx) <= hw + 14 && Math.abs(pt.ly) <= hh + 14) {
          foundIdx = i;
          break;
        }
      }
      if (foundIdx >= 0) {
        draggingLayerIdx = foundIdx;
        editorSelectedLayerIdx = foundIdx;
        dragMode = 'layer';
        hoveringTrash = false;
        setEditorTrashState(true, false);
        drawEditorCanvas();
      } else {
        draggingLayerIdx = -1;
        editorSelectedLayerIdx = -1;
        dragMode = 'pan';
        drawEditorCanvas();
      }
    });

    window.addEventListener('pointermove', (e) => {
      if (!dragMode) return;
      const rect = canvas.getBoundingClientRect();
      if (dragMode === 'draw' && activeStroke) {
        activeStroke.pts.push({
          x: (e.clientX - rect.left) / rect.width,
          y: (e.clientY - rect.top) / rect.height
        });
        drawEditorCanvas();
      } else if (dragMode === 'handle_rot' && draggingLayerIdx >= 0 && editorLayers[draggingLayerIdx]) {
        const lay = editorLayers[draggingLayerIdx];
        const pt = toCanvasLocal(lay, e.clientX, e.clientY);
        lay.rot = (Math.atan2(pt.dy, pt.dx) * 180 / Math.PI) + 90;
        drawEditorCanvas();
      } else if (dragMode === 'handle_scale' && draggingLayerIdx >= 0 && editorLayers[draggingLayerIdx]) {
        const lay = editorLayers[draggingLayerIdx];
        const pt = toCanvasLocal(lay, e.clientX, e.clientY);
        const curDist = Math.max(12, Math.hypot(pt.dx, pt.dy));
        lay.scale = Math.max(0.3, Math.min(4.5, handleStartScale * (curDist / handleStartDist)));
        drawEditorCanvas();
      } else if (dragMode === 'handle_width' && draggingLayerIdx >= 0 && editorLayers[draggingLayerIdx]) {
        const lay = editorLayers[draggingLayerIdx];
        const pt = toCanvasLocal(lay, e.clientX, e.clientY);
        lay.boxWidthScale = Math.max(0.55, Math.min(3.2, Math.abs(pt.lx) / 110));
        drawEditorCanvas();
      } else if (dragMode === 'handle_height' && draggingLayerIdx >= 0 && editorLayers[draggingLayerIdx]) {
        const lay = editorLayers[draggingLayerIdx];
        const pt = toCanvasLocal(lay, e.clientX, e.clientY);
        lay.boxHeightScale = Math.max(0.75, Math.min(3.8, Math.abs(pt.ly) / 28));
        drawEditorCanvas();
      } else if (dragMode === 'layer' && draggingLayerIdx >= 0) {
        const lay = editorLayers[draggingLayerIdx];
        if (lay) {
          lay.x += (e.clientX - lastX) / Math.max(1, rect.width);
          lay.y += (e.clientY - lastY) / Math.max(1, rect.height);
          lastX = e.clientX;
          lastY = e.clientY;
          hoveringTrash = isOverTrashZone(e.clientX, e.clientY);
          setEditorTrashState(true, hoveringTrash);
          drawEditorCanvas();
        }
      } else if (dragMode === 'pan') {
        editorPanX += (e.clientX - lastX);
        editorPanY += (e.clientY - lastY);
        lastX = e.clientX;
        lastY = e.clientY;
        drawEditorCanvas();
      }
    });

    const endDrag = () => {
      if (dragMode === 'layer' && draggingLayerIdx >= 0) {
        if (hoveringTrash && editorLayers[draggingLayerIdx]) {
          const removed = editorLayers.splice(draggingLayerIdx, 1)[0];
          editorUndoStack.push({ kind: 'deleteLayer', item: removed, index: draggingLayerIdx });
          editorRedoStack = [];
          editorSelectedLayerIdx = -1;
          updateEditorUndoRedoBtns();
          playWebSound('tap');
          drawEditorCanvas();
        }
        setEditorTrashState(false, false);
      }
      dragMode = null;
      draggingLayerIdx = -1;
      hoveringTrash = false;
      activeStroke = null;
    };
    window.addEventListener('pointerup', endDrag);
    window.addEventListener('pointercancel', endDrag);
  })();

  function renderEditorStickerModal() {
    const filterRow = document.getElementById('editorStickerFilterRow');
    const grid = document.getElementById('editorStickerGrid');
    if (!filterRow || !grid) return;
    const filters = [
      { id: 'static', ar: '🐾 ثابتة', en: '🐾 Static' },
      { id: 'animated', ar: '✨ متحركة', en: '✨ Animated' },
      { id: 'legacy', ar: '💖 كلاسيك', en: '💖 Classic' },
      { id: 'all', ar: 'الكل', en: 'All' }
    ];
    filterRow.textContent = '';
    for (const f of filters) {
      const b = document.createElement('button');
      b.type = 'button';
      b.className = (activeEditorStickerFilter === f.id ? 'btn btn-sm' : 'btn-outline btn-sm');
      b.textContent = isArabic ? f.ar : f.en;
      b.onclick = () => {
        playWebSound('tap');
        activeEditorStickerFilter = f.id;
        renderEditorStickerModal();
      };
      filterRow.appendChild(b);
    }
    const list = filterStickersByTab(webStickersCache, activeEditorStickerFilter);
    grid.textContent = '';
    for (const s of list) {
      const tile = document.createElement('button');
      tile.type = 'button';
      tile.className = 'web-sticker-tile';
      const url = s.isAsset ? (isArabic ? (s.urlAr || s.urlEn) : (s.urlEn || s.urlAr)) : '';
      if (url) {
        const img = document.createElement('img');
        img.src = url;
        img.alt = isArabic ? s.labelAr : s.labelEn;
        img.loading = 'lazy';
        tile.appendChild(img);
      } else {
        const em = document.createElement('div');
        em.style.fontSize = '30px';
        em.textContent = s.emoji || '💖';
        tile.appendChild(em);
      }
      const lbl = document.createElement('span');
      lbl.textContent = isArabic ? s.labelAr : s.labelEn;
      tile.appendChild(lbl);
      tile.onclick = () => {
        playWebSound('tap');
        webEditorStickerModal.classList.add('hidden');
        if (url) {
          const im = new Image();
          im.onload = () => {
            const lay = { kind: 'photo', img: im, x: 0.5, y: 0.5, scale: 0.85, rot: 0 };
            editorLayers.push(lay);
            editorSelectedLayerIdx = editorLayers.length - 1;
            editorUndoStack.push({ kind: 'layer', item: lay });
            editorRedoStack = [];
            updateEditorUndoRedoBtns();
            drawEditorCanvas();
          };
          im.onerror = () => {
            const lay = { kind: 'text', text: s.emoji || '💖', x: 0.5, y: 0.5, scale: 1.5, boxWidthScale: 1, boxHeightScale: 1, rot: 0, color: '#FFFFFF', hasBorderFrame: false, borderFrameColor: editorSelectedFrameColor };
            editorLayers.push(lay);
            editorSelectedLayerIdx = editorLayers.length - 1;
            editorUndoStack.push({ kind: 'layer', item: lay });
            editorRedoStack = [];
            updateEditorUndoRedoBtns();
            drawEditorCanvas();
          };
          im.src = url;
        } else {
          const lay = { kind: 'text', text: s.emoji || '💖', x: 0.5, y: 0.5, scale: 1.5, boxWidthScale: 1, boxHeightScale: 1, rot: 0, color: '#FFFFFF', hasBorderFrame: false, borderFrameColor: editorSelectedFrameColor };
          editorLayers.push(lay);
          editorSelectedLayerIdx = editorLayers.length - 1;
          editorUndoStack.push({ kind: 'layer', item: lay });
          editorRedoStack = [];
          updateEditorUndoRedoBtns();
          drawEditorCanvas();
        }
      };
      grid.appendChild(tile);
    }
  }

  document.getElementById('editorRotateBtn').addEventListener('click', () => {
    playWebSound('tap');
    editorRotation = (editorRotation + 90) % 360;
    drawEditorCanvas();
  });
  document.getElementById('editorDrawBtn').addEventListener('click', () => {
    playWebSound('tap');
    editorDrawMode = !editorDrawMode;
    document.getElementById('editorDrawBtn').className = editorDrawMode ? 'btn-editor-pill active' : 'btn-editor-pill';
  });
  document.getElementById('editorTextBtn').addEventListener('click', () => {
    playWebSound('tap');
    document.getElementById('editorTextInput').value = '';
    const frameToggle = document.getElementById('editorTextFrameToggle');
    const frameRow = document.getElementById('editorTextFrameColorsRow');
    if (frameToggle && frameRow) {
      frameToggle.checked = false;
      frameRow.classList.add('hidden');
    }
    webEditorTextModal.classList.remove('hidden');
    document.getElementById('editorTextInput').focus();
  });
  document.getElementById('editorTextFrameToggle').addEventListener('change', (e) => {
    const frameRow = document.getElementById('editorTextFrameColorsRow');
    if (frameRow) frameRow.classList.toggle('hidden', !e.target.checked);
  });
  document.querySelectorAll('.editor-color-pick').forEach(btn => {
    btn.addEventListener('click', () => {
      playWebSound('tap');
      editorSelectedTextColor = btn.dataset.color || '#FFFFFF';
      document.querySelectorAll('.editor-color-pick').forEach(x => x.classList.toggle('active', x === btn));
    });
  });
  document.querySelectorAll('.editor-frame-color-pick').forEach(btn => {
    btn.addEventListener('click', () => {
      playWebSound('tap');
      editorSelectedFrameColor = btn.dataset.color || '#FF5A8A';
      document.querySelectorAll('.editor-frame-color-pick').forEach(x => x.classList.toggle('active', x === btn));
    });
  });
  document.getElementById('editorTextCancelBtn').addEventListener('click', () => {
    playWebSound('tap');
    webEditorTextModal.classList.add('hidden');
  });
  document.getElementById('editorTextConfirmBtn').addEventListener('click', () => {
    const txt = document.getElementById('editorTextInput').value.trim();
    if (!txt) return;
    playWebSound('save');
    const hasFrame = !!document.getElementById('editorTextFrameToggle').checked;
    const lay = {
      kind: 'text',
      text: txt,
      x: 0.5,
      y: 0.5,
      scale: 1,
      boxWidthScale: 1,
      boxHeightScale: 1,
      rot: 0,
      color: editorSelectedTextColor,
      hasBorderFrame: hasFrame,
      borderFrameColor: editorSelectedFrameColor
    };
    editorLayers.push(lay);
    editorSelectedLayerIdx = editorLayers.length - 1;
    editorUndoStack.push({ kind: 'layer', item: lay });
    editorRedoStack = [];
    updateEditorUndoRedoBtns();
    drawEditorCanvas();
    webEditorTextModal.classList.add('hidden');
  });
  document.getElementById('editorStickerBtn').addEventListener('click', async () => {
    playWebSound('tap');
    if (!webStickersCache.length) await loadWebStickers();
    renderEditorStickerModal();
    webEditorStickerModal.classList.remove('hidden');
  });
  document.getElementById('editorStickerCloseBtn').addEventListener('click', () => {
    playWebSound('tap');
    webEditorStickerModal.classList.add('hidden');
  });
  document.getElementById('editorStickerCancelBtn').addEventListener('click', () => {
    playWebSound('tap');
    webEditorStickerModal.classList.add('hidden');
  });
  document.getElementById('editorAddPhotoBtn').addEventListener('click', () => {
    playWebSound('tap');
    document.getElementById('editorOverlayFileInput').click();
  });
  document.getElementById('editorOverlayFileInput').addEventListener('change', async (e) => {
    const f = e.target.files && e.target.files[0];
    if (!f) return;
    try {
      const b64 = await readFileAsBase64(f);
      const im = new Image();
      im.onload = () => {
        const lay = { kind: 'photo', img: im, x: 0.5, y: 0.5, scale: 1, rot: 0 };
        editorLayers.push(lay);
        editorSelectedLayerIdx = editorLayers.length - 1;
        editorUndoStack.push({ kind: 'layer', item: lay });
        editorRedoStack = [];
        updateEditorUndoRedoBtns();
        drawEditorCanvas();
      };
      im.src = b64;
    } catch (_) {
      showToast(isArabic ? 'فشل قراءة الصورة الإضافية' : 'Failed to read overlay image');
    }
    e.target.value = '';
  });
  document.getElementById('editorUndoBtn').addEventListener('click', () => {
    playWebSound('tap');
    const act = editorUndoStack.pop();
    if (!act) return;
    if (act.kind === 'stroke') {
      const idx = editorStrokes.lastIndexOf(act.item);
      if (idx >= 0) editorStrokes.splice(idx, 1);
      else editorStrokes.pop();
      editorRedoStack.push(act);
    } else if (act.kind === 'layer') {
      const idx = editorLayers.lastIndexOf(act.item);
      if (idx >= 0) editorLayers.splice(idx, 1);
      else editorLayers.pop();
      editorSelectedLayerIdx = -1;
      editorRedoStack.push(act);
    } else if (act.kind === 'deleteLayer') {
      const pos = Math.min(act.index || editorLayers.length, editorLayers.length);
      editorLayers.splice(pos, 0, act.item);
      editorSelectedLayerIdx = pos;
      editorRedoStack.push(act);
    }
    updateEditorUndoRedoBtns();
    drawEditorCanvas();
  });
  document.getElementById('editorRedoBtn').addEventListener('click', () => {
    playWebSound('tap');
    const act = editorRedoStack.pop();
    if (!act) return;
    if (act.kind === 'stroke') {
      editorStrokes.push(act.item);
      editorUndoStack.push(act);
    } else if (act.kind === 'layer') {
      editorLayers.push(act.item);
      editorSelectedLayerIdx = editorLayers.length - 1;
      editorUndoStack.push(act);
    } else if (act.kind === 'deleteLayer') {
      const idx = editorLayers.indexOf(act.item);
      if (idx >= 0) editorLayers.splice(idx, 1);
      editorSelectedLayerIdx = -1;
      editorUndoStack.push(act);
    }
    updateEditorUndoRedoBtns();
    drawEditorCanvas();
  });
  document.getElementById('editorResetBtn').addEventListener('click', () => {
    playWebSound('tap');
    editorRotation = 0; editorZoom = 1; editorPanX = 0; editorPanY = 0;
    editorStrokes = []; editorLayers = []; editorUndoStack = []; editorRedoStack = [];
    editorSelectedLayerIdx = -1;
    setEditorTrashState(false, false);
    updateEditorUndoRedoBtns();
    drawEditorCanvas();
  });
  document.getElementById('editorCloseTopBtn').addEventListener('click', () => {
    playWebSound('tap');
    webPhotoEditorModal.classList.add('hidden');
    editingMemUploadIndex = -1;
    editorContext = 'chat';
  });
  document.getElementById('editorCancelBtn').addEventListener('click', () => {
    playWebSound('tap');
    webPhotoEditorModal.classList.add('hidden');
    editingMemUploadIndex = -1;
    editorContext = 'chat';
  });
  document.getElementById('editorSaveBtn').addEventListener('click', () => {
    const canvas = document.getElementById('editorCanvas');
    drawEditorCanvas(true);
    const outUrl = canvas.toDataURL('image/jpeg', 0.9);
    if (editorContext === 'memory_pending' && editingMemUploadIndex >= 0 && pendingMemUploads[editingMemUploadIndex]) {
      pendingMemUploads[editingMemUploadIndex].dataUrl = outUrl;
      playWebSound('save');
      webPhotoEditorModal.classList.add('hidden');
      editingMemUploadIndex = -1;
      editorContext = 'chat';
      renderMemMetaPreview();
      return;
    }
    if (editorContext === 'memory_edit' && editingMemoryItem) {
      editingMemoryPhotoDataUrl = outUrl;
      const prevImg = document.getElementById('memEditPreviewImg');
      if (prevImg) {
        prevImg.src = outUrl;
        prevImg.classList.remove('hidden');
      }
      playWebSound('save');
      webPhotoEditorModal.classList.add('hidden');
      editorContext = 'chat';
      return;
    }
    if (editingBatchIndex >= 0 && pendingBatchItems[editingBatchIndex]) {
      pendingBatchItems[editingBatchIndex].dataUrl = outUrl;
      playWebSound('save');
      renderComposerThumbs();
    }
    editorContext = 'chat';
    webPhotoEditorModal.classList.add('hidden');
  });

  document.getElementById('composerCloseBtn').addEventListener('click', () => {
    playWebSound('tap');
    pendingBatchItems = [];
    chatComposerModal.classList.add('hidden');
  });
  document.getElementById('composerAddMoreBtn').addEventListener('click', () => document.getElementById('chatFileInput').click());
  document.getElementById('batchSendBtn').addEventListener('click', async () => {
    if (!pendingBatchItems.length) return;
    const sendBtn = document.getElementById('batchSendBtn');
    sendBtn.disabled = true;
    try {
      const cap = document.getElementById('batchCaptionInput').value.trim();
      const rId = replyToMsg ? replyToMsg.id : null;
      replyToMsg = null;
      document.getElementById('chatReplyBanner').classList.add('hidden');
      playWebSound('send');
      await apiFetch('/api/chat/upload-batch', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          items: pendingBatchItems.map(it => ({
            fileName: it.fileName,
            mimeType: it.mimeType,
            base64: it.dataUrl
          })),
          caption: cap,
          replyToId: rId
        })
      });
      pendingBatchItems = [];
      document.getElementById('batchCaptionInput').value = '';
      chatComposerModal.classList.add('hidden');
      await refreshState();
    } catch (_) {
      showToast(isArabic ? 'فشل إرسال الملفات، حاول بحجم أصغر' : 'Failed to upload batch');
    } finally {
      sendBtn.disabled = false;
    }
  });

  document.getElementById('batchCloseBtn').addEventListener('click', () => {
    playWebSound('tap');
    batchMediaModal.classList.add('hidden');
    batchModalMsgId = null;
  });
  document.getElementById('batchToggleSelectBtn').addEventListener('click', () => {
    playWebSound('tap');
    batchSelectMode = !batchSelectMode;
    selectedBatchItemIds.clear();
    const m = (lastSnapshot && lastSnapshot.messages || []).find(x => x.id === batchModalMsgId);
    if (m) renderBatchMediaModalContent(m);
  });
  document.getElementById('batchSelectAllBtn').addEventListener('click', () => {
    playWebSound('tap');
    const m = (lastSnapshot && lastSnapshot.messages || []).find(x => x.id === batchModalMsgId);
    if (!m || !m.mediaItems) return;
    for (const it of m.mediaItems) selectedBatchItemIds.add(it.id);
    renderBatchMediaModalContent(m);
  });
  document.getElementById('batchDeleteSelectedBtn').addEventListener('click', () => {
    if (!batchModalMsgId || !selectedBatchItemIds.size) return;
    openConfirmModal({
      title: isArabic ? 'حذف الصور المحددة' : 'Delete Selected Media',
      body: isArabic
        ? ('هل تريد حذف ' + selectedBatchItemIds.size + ' عنصر محدد؟')
        : ('Delete ' + selectedBatchItemIds.size + ' selected item(s)?'),
      onConfirm: async () => {
        playWebSound('tap');
        await apiFetch('/api/chat/action', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            action: 'delete_batch_items',
            id: batchModalMsgId,
            itemIds: Array.from(selectedBatchItemIds)
          })
        });
        selectedBatchItemIds.clear();
        batchSelectMode = false;
        await refreshState();
        const updated = (lastSnapshot && lastSnapshot.messages || []).find(x => x.id === batchModalMsgId);
        if (!updated || !updated.mediaItems || !updated.mediaItems.length) {
          batchMediaModal.classList.add('hidden');
          batchModalMsgId = null;
        } else {
          renderBatchMediaModalContent(updated);
        }
      }
    });
  });

  document.getElementById('chatAttachBtn').addEventListener('click', () => {
    playWebSound('tap');
    document.getElementById('chatFileInput').click();
  });
  document.getElementById('chatFileInput').addEventListener('change', async (e) => {
    const files = Array.from((e.target && e.target.files) || []);
    if (!files.length) return;
    try {
      const first = files[0];
      const isSingleDoc = files.length === 1 && !(first.type || '').startsWith('image/') && !(first.type || '').startsWith('video/');
      if (isSingleDoc) {
        if (first.size > 9 * 1024 * 1024) {
          showToast(isArabic ? 'الملف كبير جداً (أقصى حجم 9MB)' : 'File too large (max 9MB)');
          e.target.value = '';
          return;
        }
        const b64 = await readFileAsBase64(first);
        playWebSound('send');
        await apiFetch('/api/chat/upload', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ fileName: first.name, mimeType: first.type, base64: b64 })
        });
        e.target.value = '';
        await refreshState();
        return;
      }

      for (const f of files) {
        if (f.size > 9 * 1024 * 1024) {
          showToast(isArabic ? ('تخطي ملف كبير: ' + f.name) : ('Skipped >9MB: ' + f.name));
          continue;
        }
        const dataUrl = await readFileAsBase64(f);
        const lowerName = (f.name || '').toLowerCase();
        const isVid = (f.type || '').startsWith('video/') || lowerName.endsWith('.mp4') || lowerName.endsWith('.webm') || lowerName.endsWith('.mov');
        pendingBatchItems.push({ fileName: f.name, mimeType: f.type, dataUrl, isVideo: isVid });
      }
      e.target.value = '';
      if (pendingBatchItems.length) {
        renderComposerThumbs();
        chatComposerModal.classList.remove('hidden');
      }
    } catch (_) {
      showToast(isArabic ? 'فشل قراءة الملف، جرب تاني' : 'Failed to read file');
      e.target.value = '';
    }
  });

  function todayYmdString() {
    const now = new Date();
    const m = now.getMonth() + 1;
    const d = now.getDate();
    return now.getFullYear() + '-' + (m < 10 ? '0' : '') + m + '-' + (d < 10 ? '0' : '') + d;
  }

  function memUploadTitleAndHint() {
    const hasPhoto = pendingMemUploads.some(x => !x.isVideo);
    const hasVideo = pendingMemUploads.some(x => !!x.isVideo);
    let title = isArabic ? 'صور' : 'Photos';
    if (hasVideo && !hasPhoto) title = isArabic ? 'فيديوهات' : 'Videos';
    else if (hasVideo && hasPhoto) title = isArabic ? 'صور وفيديوهات' : 'Photos & Videos';
    const hint = hasPhoto
      ? (isArabic ? 'اضغط على أي صورة لتعديلها، أو اضغط مطولاً للتحديد والحذف' : 'Tap a photo to edit it, or long-press to select & delete')
      : (isArabic ? 'اضغط مطولاً على أي فيديو للتحديد والحذف' : 'Long-press any video to select & delete');
    return { title, hint };
  }

  function renderMemMetaPreview() {
    const { title, hint } = memUploadTitleAndHint();
    document.getElementById('memMetaTitle').textContent = title;
    document.getElementById('memMetaHint').textContent = hint;
    document.getElementById('memMetaCount').textContent = isArabic
      ? ('عدد العناصر: ' + pendingMemUploads.length)
      : ('Items: ' + pendingMemUploads.length);

    const selBar = document.getElementById('memMetaSelBar');
    selBar.classList.toggle('hidden', !memUploadSelectMode);
    document.getElementById('memMetaSelCount').textContent = isArabic
      ? (selectedMemUploadIndices.size + ' محدد')
      : (selectedMemUploadIndices.size + ' selected');
    document.getElementById('memMetaSelectAllBtn').textContent =
      (pendingMemUploads.length > 0 && selectedMemUploadIndices.size === pendingMemUploads.length)
        ? (isArabic ? 'إلغاء تحديد الكل' : 'Unselect All')
        : (isArabic ? 'تحديد الكل' : 'Select All');

    const prevBox = document.getElementById('memMetaPreview');
    prevBox.textContent = '';
    pendingMemUploads.forEach((item, idx) => {
      const tile = document.createElement('div');
      const isSel = memUploadSelectMode && selectedMemUploadIndices.has(idx);
      tile.className = 'pending-mem-tile' + (isSel ? ' selected' : '');

      let holdTimer = null;
      let triggeredHold = false;
      let startX = 0;
      let startY = 0;
      tile.addEventListener('pointerdown', (e) => {
        if (memUploadSelectMode) return;
        startX = e.clientX;
        startY = e.clientY;
        triggeredHold = false;
        holdTimer = setTimeout(() => {
          triggeredHold = true;
          memUploadSelectMode = true;
          selectedMemUploadIndices.clear();
          selectedMemUploadIndices.add(idx);
          playWebSound('tap');
          renderMemMetaPreview();
        }, 480);
      });
      tile.addEventListener('pointermove', (e) => {
        if (holdTimer && Math.hypot(e.clientX - startX, e.clientY - startY) > 10) {
          clearTimeout(holdTimer);
          holdTimer = null;
        }
      });
      const clearHold = () => { if (holdTimer) { clearTimeout(holdTimer); holdTimer = null; } };
      tile.addEventListener('pointerup', clearHold);
      tile.addEventListener('pointerleave', clearHold);
      tile.addEventListener('pointercancel', clearHold);

      if (item.isVideo) {
        const v = document.createElement('video');
        v.src = item.dataUrl;
        v.muted = true;
        v.playsInline = true;
        tile.appendChild(v);
        const vTag = document.createElement('span');
        vTag.className = 'pending-mem-edit-tag';
        vTag.textContent = '▶';
        tile.appendChild(vTag);
      } else {
        const im = document.createElement('img');
        im.src = item.dataUrl;
        tile.appendChild(im);
        if (!memUploadSelectMode) {
          const eTag = document.createElement('span');
          eTag.className = 'pending-mem-edit-tag';
          eTag.textContent = '✏️';
          tile.appendChild(eTag);
        }
      }

      if (memUploadSelectMode) {
        const chk = document.createElement('div');
        chk.className = 'sel-badge';
        chk.textContent = isSel ? '✓' : '';
        tile.appendChild(chk);
      }

      tile.onclick = () => {
        if (triggeredHold) { triggeredHold = false; return; }
        if (memUploadSelectMode) {
          if (selectedMemUploadIndices.has(idx)) selectedMemUploadIndices.delete(idx);
          else selectedMemUploadIndices.add(idx);
          renderMemMetaPreview();
        } else if (!item.isVideo) {
          playWebSound('tap');
          openPhotoEditorForPendingMemory(idx);
        }
      };
      prevBox.appendChild(tile);
    });
  }

  function openMemUploadMetaModal(resetInputs = true) {
    if (!pendingMemUploads.length) return;
    memUploadSelectMode = false;
    selectedMemUploadIndices.clear();
    if (resetInputs) {
      document.getElementById('memMetaDateInput').value = todayYmdString();
      document.getElementById('memMetaCaptionInput').value = document.getElementById('memCaptionInput').value.trim();
    }
    renderMemMetaPreview();
    syncAllWebDateDmyHints();
    memUploadMetaModal.classList.remove('hidden');
  }

  function epochDayOrTextToYmd(epochDay, dateText) {
    const n = Number(epochDay);
    if (n && !isNaN(n) && n > 1000) {
      const dt = new Date(n * 86400000);
      const y = dt.getUTCFullYear();
      const m = dt.getUTCMonth() + 1;
      const d = dt.getUTCDate();
      return y + '-' + (m < 10 ? '0' : '') + m + '-' + (d < 10 ? '0' : '') + d;
    }
    const match = String(dateText || '').match(/(\d{1,2})[\/\-](\d{1,2})[\/\-](\d{4})/);
    if (match) {
      const dd = match[1].padStart(2, '0');
      const mm = match[2].padStart(2, '0');
      return match[3] + '-' + mm + '-' + dd;
    }
    return todayYmdString();
  }

  function openMemEditModal(mem) {
    if (!mem) return;
    playWebSound('tap');
    editingMemoryItem = mem;
    editingMemoryPhotoDataUrl = null;
    const prevImg = document.getElementById('memEditPreviewImg');
    const photoBtn = document.getElementById('memEditPhotoBtn');
    if (!mem.isVideo && mem.mediaUrl) {
      loadAuthMedia(prevImg, mem.mediaUrl, false);
      prevImg.classList.remove('hidden');
      photoBtn.classList.remove('hidden');
    } else {
      prevImg.removeAttribute('src');
      prevImg.classList.add('hidden');
      photoBtn.classList.add('hidden');
    }
    document.getElementById('memEditDateInput').value = epochDayOrTextToYmd(mem.storyDateEpochDay, mem.dateText);
    document.getElementById('memEditCaptionInput').value = mem.caption || '';
    syncAllWebDateDmyHints();
    memEditModal.classList.remove('hidden');
  }

  function openChooseAlbumModal(onPicked) {
    chooseAlbumCallback = onPicked;
    const listBox = document.getElementById('memChooseAlbumList');
    listBox.textContent = '';
    const albums = (lastSnapshot && lastSnapshot.albums) || [];
    if (!albums.length) {
      const empty = document.createElement('p');
      empty.textContent = isArabic
        ? 'مفيش ألبومات مخصصة لسه — أنشئ ألبوم الأول من الأعلى.'
        : 'No custom albums yet — create one first.';
      listBox.appendChild(empty);
    } else {
      for (const al of albums) {
        const b = document.createElement('button');
        b.type = 'button';
        b.className = 'settings-pill-btn';
        const left = document.createElement('span');
        left.textContent = '📁 ' + al.name;
        const right = document.createElement('span');
        right.className = 'pill';
        right.textContent = String(al.count);
        b.appendChild(left);
        b.appendChild(right);
        b.onclick = () => {
          memChooseAlbumModal.classList.add('hidden');
          const fn = chooseAlbumCallback;
          chooseAlbumCallback = null;
          if (fn) fn(al.name);
        };
        listBox.appendChild(b);
      }
    }
    memChooseAlbumModal.classList.remove('hidden');
  }

  function renderPickFromStoryGrid() {
    const allMems = (lastSnapshot && lastSnapshot.memories) || [];
    const grid = document.getElementById('memPickStoryGrid');
    grid.textContent = '';
    document.getElementById('memPickStoryCount').textContent = isArabic
      ? ('الألبوم: ' + pickStoryTargetAlbum + ' • ' + selectedPickStoryIds.size + ' محدد')
      : ('Album: ' + pickStoryTargetAlbum + ' • ' + selectedPickStoryIds.size + ' selected');
    document.getElementById('memPickStorySelectAllBtn').textContent =
      (allMems.length > 0 && selectedPickStoryIds.size === allMems.length)
        ? (isArabic ? 'إلغاء تحديد الكل' : 'Unselect All')
        : (isArabic ? 'تحديد الكل' : 'Select All');

    if (!allMems.length) {
      const p = document.createElement('p');
      p.textContent = isArabic ? 'قسم الصور والفيديوهات فاضي حالياً.' : 'Photos & Videos is empty.';
      grid.appendChild(p);
      return;
    }

    for (const mem of allMems) {
      const tile = document.createElement('div');
      const isSel = selectedPickStoryIds.has(mem.id);
      tile.className = 'pick-story-tile' + (isSel ? ' selected' : '');
      if (mem.isVideo) {
        const v = document.createElement('video');
        v.muted = true;
        v.playsInline = true;
        loadAuthMedia(v, mem.mediaUrl, false);
        tile.appendChild(v);
        const badge = document.createElement('span');
        badge.className = 'batch-vid-tag';
        badge.textContent = '▶';
        tile.appendChild(badge);
      } else {
        const im = document.createElement('img');
        loadAuthMedia(im, mem.mediaUrl, false);
        tile.appendChild(im);
      }
      const chk = document.createElement('div');
      chk.className = 'sel-badge';
      chk.textContent = isSel ? '✓' : '';
      tile.appendChild(chk);
      tile.onclick = () => {
        if (selectedPickStoryIds.has(mem.id)) selectedPickStoryIds.delete(mem.id);
        else selectedPickStoryIds.add(mem.id);
        renderPickFromStoryGrid();
      };
      grid.appendChild(tile);
    }
  }

  function openPickFromStoryModal(albumName) {
    if (!albumName) return;
    pickStoryTargetAlbum = albumName;
    selectedPickStoryIds.clear();
    renderPickFromStoryGrid();
    memPickFromStoryModal.classList.remove('hidden');
  }

  document.getElementById('memSubStoryBtn').addEventListener('click', () => {
    playWebSound('tap');
    memSubTab = 'story';
    openedAlbum = null;
    memSelectMode = false;
    selectedMemoryIds.clear();
    selectedAlbumIds.clear();
    document.getElementById('memSubStoryBtn').className = 'btn btn-sm';
    document.getElementById('memSubAlbumsBtn').className = 'btn-outline btn-sm';
    setLabels(isArabic);
    if (lastSnapshot) renderMemories(lastSnapshot);
  });
  document.getElementById('memSubAlbumsBtn').addEventListener('click', () => {
    playWebSound('tap');
    memSubTab = 'albums';
    openedAlbum = null;
    memSelectMode = false;
    selectedMemoryIds.clear();
    selectedAlbumIds.clear();
    document.getElementById('memSubAlbumsBtn').className = 'btn btn-sm';
    document.getElementById('memSubStoryBtn').className = 'btn-outline btn-sm';
    setLabels(isArabic);
    if (lastSnapshot) renderMemories(lastSnapshot);
  });
  document.getElementById('memAlbumBackBtn').addEventListener('click', () => {
    playWebSound('tap');
    openedAlbum = null;
    memSelectMode = false;
    selectedMemoryIds.clear();
    selectedAlbumIds.clear();
    setLabels(isArabic);
    if (lastSnapshot) renderMemories(lastSnapshot);
  });
  document.getElementById('memAlbumOpenedAddBtn').addEventListener('click', () => {
    if (!openedAlbum || openedAlbum.kind !== 'custom') return;
    playWebSound('tap');
    openPickFromStoryModal(openedAlbum.name);
  });
  document.getElementById('memAlbumsAddBtn').addEventListener('click', () => {
    playWebSound('tap');
    openChooseAlbumModal((albName) => {
      openPickFromStoryModal(albName);
    });
  });
  document.getElementById('memViewModeBtn').addEventListener('click', () => {
    playWebSound('tap');
    memGrid = !memGrid;
    setLabels(isArabic);
    if (lastSnapshot) renderMemories(lastSnapshot);
  });
  document.getElementById('memPickFileBtn').addEventListener('click', () => {
    playWebSound('tap');
    document.getElementById('memFileInput').click();
  });
  document.getElementById('memFileInput').addEventListener('change', async (e) => {
    const files = Array.from((e.target && e.target.files) || []);
    if (!files.length) return;
    pendingMemUploads = [];
    try {
      for (const f of files) {
        if (f.size > 9 * 1024 * 1024) {
          showToast(isArabic ? ('تخطي ملف كبير (>9MB): ' + f.name) : ('Skipped >9MB: ' + f.name));
          continue;
        }
        const dataUrl = await readFileAsBase64(f);
        const lowerName = (f.name || '').toLowerCase();
        const isVid = (f.type || '').startsWith('video/') || lowerName.endsWith('.mp4') || lowerName.endsWith('.webm') || lowerName.endsWith('.mov');
        pendingMemUploads.push({ fileName: f.name, mimeType: f.type, dataUrl, isVideo: isVid });
      }
      e.target.value = '';
      if (!pendingMemUploads.length) return;
      openMemUploadMetaModal(true);
    } catch (_) {
      showToast(isArabic ? 'فشل قراءة الملف' : 'Failed to read file');
      e.target.value = '';
    }
  });
  document.getElementById('memMetaSelectAllBtn').addEventListener('click', () => {
    playWebSound('tap');
    if (selectedMemUploadIndices.size === pendingMemUploads.length) {
      selectedMemUploadIndices.clear();
    } else {
      selectedMemUploadIndices.clear();
      pendingMemUploads.forEach((_, i) => selectedMemUploadIndices.add(i));
    }
    renderMemMetaPreview();
  });
  document.getElementById('memMetaCancelSelBtn').addEventListener('click', () => {
    playWebSound('tap');
    memUploadSelectMode = false;
    selectedMemUploadIndices.clear();
    renderMemMetaPreview();
  });
  document.getElementById('memMetaDeleteSelBtn').addEventListener('click', () => {
    if (!selectedMemUploadIndices.size) return;
    openConfirmModal({
      title: isArabic ? 'إزالة العناصر المحددة' : 'Remove Selected Items',
      body: isArabic
        ? ('هل تريد إزالة ' + selectedMemUploadIndices.size + ' عنصر قبل الحفظ؟')
        : ('Remove ' + selectedMemUploadIndices.size + ' selected item(s) before saving?'),
      onConfirm: () => {
        playWebSound('tap');
        pendingMemUploads = pendingMemUploads.filter((_, idx) => !selectedMemUploadIndices.has(idx));
        memUploadSelectMode = false;
        selectedMemUploadIndices.clear();
        if (!pendingMemUploads.length) {
          memUploadMetaModal.classList.add('hidden');
        } else {
          renderMemMetaPreview();
        }
      }
    });
  });
  document.getElementById('memMetaCancelBtn').addEventListener('click', () => {
    playWebSound('tap');
    pendingMemUploads = [];
    memUploadSelectMode = false;
    selectedMemUploadIndices.clear();
    memUploadMetaModal.classList.add('hidden');
  });
  document.getElementById('memMetaConfirmBtn').addEventListener('click', async () => {
    if (!pendingMemUploads.length) return;
    const btn = document.getElementById('memMetaConfirmBtn');
    btn.disabled = true;
    try {
      const storyDate = document.getElementById('memMetaDateInput').value || todayYmdString();
      const caption = document.getElementById('memMetaCaptionInput').value.trim();
      const albumName = (memSubTab === 'albums' && openedAlbum && openedAlbum.kind === 'custom') ? (openedAlbum.name || '') : '';
      for (const item of pendingMemUploads) {
        await apiFetch('/api/memory/upload', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            fileName: item.fileName,
            mimeType: item.mimeType,
            albumName,
            caption,
            storyDate,
            base64: item.dataUrl
          })
        });
      }
      pendingMemUploads = [];
      memUploadSelectMode = false;
      selectedMemUploadIndices.clear();
      document.getElementById('memCaptionInput').value = '';
      memUploadMetaModal.classList.add('hidden');
      playWebSound('save');
      showToast(isArabic ? '✓ اترفعت الذكرى بنجاح' : '✓ Memory uploaded');
      await refreshState();
    } catch (_) {
      showToast(isArabic ? 'فشل رفع الملفات' : 'Failed to upload memories');
    } finally {
      btn.disabled = false;
    }
  });
  document.getElementById('memEditCancelBtn').addEventListener('click', () => {
    playWebSound('tap');
    editingMemoryItem = null;
    editingMemoryPhotoDataUrl = null;
    memEditModal.classList.add('hidden');
  });
  memEditModal.addEventListener('click', (e) => {
    if (e.target === memEditModal) {
      editingMemoryItem = null;
      editingMemoryPhotoDataUrl = null;
      memEditModal.classList.add('hidden');
    }
  });
  document.getElementById('memEditPhotoBtn').addEventListener('click', async () => {
    if (!editingMemoryItem || editingMemoryItem.isVideo) return;
    playWebSound('tap');
    try {
      let srcDataUrl = editingMemoryPhotoDataUrl;
      if (!srcDataUrl) {
        const res = await apiFetch(editingMemoryItem.mediaUrl);
        const blob = await res.blob();
        srcDataUrl = await readFileAsBase64(blob);
      }
      editorContext = 'memory_edit';
      loadImageIntoPhotoEditor(srcDataUrl);
    } catch (_) {
      showToast(isArabic ? 'تعذر تحميل الصورة للتعديل' : 'Failed to load photo');
    }
  });
  document.getElementById('memEditDeleteBtn').addEventListener('click', () => {
    if (!editingMemoryItem) return;
    const targetId = editingMemoryItem.id;
    openConfirmModal({
      title: isArabic ? 'حذف الذكرى' : 'Delete Memory',
      body: isArabic ? 'هل تريد حذف هذه الذكرى نهائياً؟' : 'Delete this memory?',
      onConfirm: async () => {
        playWebSound('tap');
        await apiFetch('/api/memory/action', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ action: 'delete', id: targetId })
        });
        editingMemoryItem = null;
        editingMemoryPhotoDataUrl = null;
        memEditModal.classList.add('hidden');
        await refreshState();
      }
    });
  });
  document.getElementById('memEditSaveBtn').addEventListener('click', async () => {
    if (!editingMemoryItem) return;
    const saveBtn = document.getElementById('memEditSaveBtn');
    saveBtn.disabled = true;
    try {
      const storyDate = document.getElementById('memEditDateInput').value || todayYmdString();
      const caption = document.getElementById('memEditCaptionInput').value.trim();
      await apiFetch('/api/memory/edit', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          id: editingMemoryItem.id,
          caption,
          storyDate,
          base64: editingMemoryPhotoDataUrl || ''
        })
      });
      editingMemoryItem = null;
      editingMemoryPhotoDataUrl = null;
      memEditModal.classList.add('hidden');
      playWebSound('save');
      showToast(isArabic ? '✓ تم حفظ التعديل' : '✓ Memory updated');
      await refreshState();
    } catch (_) {
      showToast(isArabic ? 'فشل حفظ التعديل' : 'Failed to update memory');
    } finally {
      saveBtn.disabled = false;
    }
  });
  document.getElementById('memChooseAlbumCancelBtn').addEventListener('click', () => {
    playWebSound('tap');
    chooseAlbumCallback = null;
    memChooseAlbumModal.classList.add('hidden');
  });
  document.getElementById('memPickStorySelectAllBtn').addEventListener('click', () => {
    playWebSound('tap');
    const allMems = (lastSnapshot && lastSnapshot.memories) || [];
    if (selectedPickStoryIds.size === allMems.length) selectedPickStoryIds.clear();
    else { selectedPickStoryIds.clear(); for (const m of allMems) selectedPickStoryIds.add(m.id); }
    renderPickFromStoryGrid();
  });
  document.getElementById('memPickStoryCancelBtn').addEventListener('click', () => {
    playWebSound('tap');
    selectedPickStoryIds.clear();
    memPickFromStoryModal.classList.add('hidden');
  });
  document.getElementById('memPickStoryConfirmBtn').addEventListener('click', async () => {
    const ids = Array.from(selectedPickStoryIds);
    if (!ids.length || !pickStoryTargetAlbum) return;
    playWebSound('save');
    await apiFetch('/api/memory/action', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ action: 'assign_album', ids, albumName: pickStoryTargetAlbum })
    });
    selectedPickStoryIds.clear();
    memPickFromStoryModal.classList.add('hidden');
    showToast(isArabic ? '✓ تم التحديث في الألبوم' : '✓ Added to album');
    await refreshState();
  });
  document.getElementById('memBatchCommentCancelBtn').addEventListener('click', () => {
    playWebSound('tap');
    memBatchCommentModal.classList.add('hidden');
  });
  document.getElementById('memBatchCommentConfirmBtn').addEventListener('click', async () => {
    const ids = Array.from(selectedMemoryIds);
    if (!ids.length) return;
    const caption = document.getElementById('memBatchCommentInput').value.trim();
    playWebSound('save');
    await apiFetch('/api/memory/action', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ action: 'comment', ids, caption })
    });
    memBatchCommentModal.classList.add('hidden');
    memSelectMode = false;
    selectedMemoryIds.clear();
    setLabels(isArabic);
    await refreshState();
  });

  document.getElementById('albumCreateForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    const inp = document.getElementById('newAlbumNameInput');
    if (!inp.value.trim()) return;
    playWebSound('tap');
    await apiFetch('/api/album/save', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ name: inp.value.trim() })
    });
    inp.value = '';
    await refreshState();
  });

  document.getElementById('homePhotosTopBtn').addEventListener('click', () => {
    selectTab('home');
    openHomeCoversSlideshow(0);
  });
  document.getElementById('homePhotosFullBtn').addEventListener('click', () => openHomeCoversSlideshow(homeCoverIdx));
  document.getElementById('homeCoverPrevBtn').addEventListener('click', () => {
    const covers = (lastSnapshot && lastSnapshot.homeCovers) || [];
    if (!covers.length) return;
    playWebSound('tap');
    homeCoverIdx = (homeCoverIdx - 1 + covers.length) % covers.length;
    renderHomeCoverCarousel(covers, !!(lastSnapshot && lastSnapshot.floatingHomeHeartsEnabled));
  });
  document.getElementById('homeCoverNextBtn').addEventListener('click', () => {
    const covers = (lastSnapshot && lastSnapshot.homeCovers) || [];
    if (!covers.length) return;
    playWebSound('tap');
    homeCoverIdx = (homeCoverIdx + 1) % covers.length;
    renderHomeCoverCarousel(covers, !!(lastSnapshot && lastSnapshot.floatingHomeHeartsEnabled));
  });

  document.getElementById('noteForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    const t = document.getElementById('noteTitle');
    const c = document.getElementById('noteContent');
    const md = document.getElementById('noteModeSelect').value;
    const dr = document.getElementById('noteDraftCheck').checked;
    if (!t.value.trim() && !c.value.trim()) return;
    playWebSound('save');
    await apiFetch('/api/note/save', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ id: editingNoteId || '', title: t.value.trim(), content: c.value.trim(), mode: md, isDraft: dr })
    });
    editingNoteId = null;
    t.value = '';
    c.value = '';
    setLabels(isArabic);
    await refreshState();
  });

  document.getElementById('calForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    const kind = document.getElementById('calKindSelect').value;
    const t = document.getElementById('calTitle');
    const dt = document.getElementById('calDate');
    const tm = document.getElementById('calTime');
    const nt = document.getElementById('calNotes');
    const homePin = document.getElementById('calShowHomeCheck').checked;
    const rep = document.getElementById('calRepeatCheck').checked;
    if (!t.value.trim()) return;
    playWebSound('save');
    await apiFetch('/api/calendar/save', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        kind,
        title: t.value.trim(),
        date: dt.value,
        time: tm.value,
        notes: nt.value.trim(),
        showOnHome: homePin,
        repeatAnnually: rep,
        countFromDayOne: true
      })
    });
    t.value = '';
    nt.value = '';
    await refreshState();
  });

  function stopWebLetterMusic() {
    if (webLetterMusicTimer) {
      clearInterval(webLetterMusicTimer);
      webLetterMusicTimer = null;
    }
    if (webLetterMusicCtx) {
      try { webLetterMusicCtx.close(); } catch (_) {}
      webLetterMusicCtx = null;
    }
  }

  function startWebLetterMusic(trackId) {
    stopWebLetterMusic();
    if (!trackId || trackId === 'none') return;
    try {
      const AC = window.AudioContext || window.webkitAudioContext;
      if (!AC) return;
      const ctx = new AC();
      webLetterMusicCtx = ctx;
      if (ctx.state === 'suspended') ctx.resume().catch(() => {});

      const lp = ctx.createBiquadFilter();
      lp.type = 'lowpass';
      lp.frequency.value = 1850;
      const delay = ctx.createDelay(0.6);
      delay.delayTime.value = 0.27;
      const fb = ctx.createGain();
      fb.gain.value = 0.38;
      const wet = ctx.createGain();
      wet.gain.value = 0.34;
      const master = ctx.createGain();
      master.gain.value = 0.24;

      lp.connect(master);
      lp.connect(delay);
      delay.connect(fb);
      fb.connect(delay);
      delay.connect(wet);
      wet.connect(master);
      master.connect(ctx.destination);

      const chords = trackId === 'rose_waltz'
        ? [
            [220.00, 277.18, 329.63, 415.30, 554.37, 659.25],
            [185.00, 220.00, 277.18, 329.63, 415.30, 493.88],
            [146.83, 220.00, 277.18, 369.99, 440.00, 554.37],
            [164.81, 246.94, 329.63, 415.30, 493.88, 659.25]
          ]
        : [
            [174.61, 220.00, 261.63, 329.63, 392.00, 523.25],
            [146.83, 220.00, 261.63, 329.63, 349.23, 440.00],
            [116.54, 174.61, 220.00, 293.66, 349.23, 523.25],
            [130.81, 196.00, 261.63, 293.66, 349.23, 440.00]
          ];
      const pattern = trackId === 'rose_waltz' ? [0, 2, 4, 3, 5, 4] : [0, 1, 2, 4, 5, 3, 4, 2];
      const stepMs = trackId === 'rose_waltz' ? 560 : 640;
      let step = 0;

      const playStep = () => {
        if (!webLetterMusicCtx || webLetterMusicCtx !== ctx) return;
        const now = ctx.currentTime;
        const chordIdx = Math.floor(step / pattern.length) % chords.length;
        const arpPos = step % pattern.length;
        const chord = chords[chordIdx];
        const freq = chord[pattern[arpPos]];

        const g = ctx.createGain();
        g.gain.setValueAtTime(0.0001, now);
        g.gain.linearRampToValueAtTime(arpPos === 0 ? 0.34 : 0.25, now + 0.045);
        g.gain.exponentialRampToValueAtTime(0.0001, now + (stepMs / 1000) * 2.2);
        g.connect(lp);
        const o1 = ctx.createOscillator();
        o1.type = 'sine';
        o1.frequency.setValueAtTime(freq, now);
        o1.connect(g);
        o1.start(now);
        o1.stop(now + (stepMs / 1000) * 2.3);

        if (arpPos === 0) {
          for (let k = 0; k < 3; k++) {
            const pg = ctx.createGain();
            const dur = (stepMs / 1000) * pattern.length * 1.05;
            pg.gain.setValueAtTime(0.0001, now);
            pg.gain.linearRampToValueAtTime(0.065, now + 0.7);
            pg.gain.exponentialRampToValueAtTime(0.0001, now + dur);
            pg.connect(lp);
            const po = ctx.createOscillator();
            po.type = 'sine';
            po.frequency.setValueAtTime(chord[k], now);
            po.connect(pg);
            po.start(now);
            po.stop(now + dur + 0.05);
          }
        }
        step++;
      };
      playStep();
      webLetterMusicTimer = setInterval(playStep, stepMs);
    } catch (_) {}
  }

  function openWebLetterReader(letter) {
    const modal = document.getElementById('webLetterReaderModal');
    const cardEl = document.getElementById('webLetterReaderCard');
    const titleEl = document.getElementById('webLetterReaderTitle');
    const bodyEl = document.getElementById('webLetterReaderBody');
    const metaEl = document.getElementById('webLetterReaderMeta');
    const closeBtn = document.getElementById('webLetterReaderCloseBtn');
    if (!modal || !titleEl || !bodyEl || !metaEl) return;
    if (cardEl) {
      cardEl.classList.remove('letter-paper-rose', 'letter-paper-cream', 'letter-paper-starry');
      cardEl.classList.add(getStationeryCssClass(letter.stationeryId));
    }
    titleEl.textContent = '💌 ' + (letter.title || '');
    bodyEl.textContent = letter.body || '';
    const displayTime = letter.timeText || letter.unlockText || '';
    metaEl.textContent = (letter.senderName || '') + (displayTime ? (' • ' + displayTime) : '');
    if (closeBtn) closeBtn.textContent = isArabic ? 'إغلاق' : 'Close';
    modal.classList.remove('hidden');
    startWebLetterMusic(letter.musicTrackId || 'moonlight');
  }

  const webLetterReaderModal = document.getElementById('webLetterReaderModal');
  const webLetterReaderCloseBtn = document.getElementById('webLetterReaderCloseBtn');
  if (webLetterReaderCloseBtn) webLetterReaderCloseBtn.addEventListener('click', () => {
    stopWebLetterMusic();
    webLetterReaderModal.classList.add('hidden');
  });
  if (webLetterReaderModal) webLetterReaderModal.addEventListener('click', (e) => {
    if (e.target === webLetterReaderModal) {
      stopWebLetterMusic();
      webLetterReaderModal.classList.add('hidden');
    }
  });

  function renderWebCalPicker() {
    const modal = document.getElementById('webCalPickerModal');
    const titleEl = document.getElementById('webCalPickerTitle');
    const yearBtn = document.getElementById('webCalPickerYearBtn');
    const gridEl = document.getElementById('webCalPickerGrid');
    const closeBtn = document.getElementById('webCalPickerCloseBtn');
    if (!modal || !titleEl || !yearBtn || !gridEl) return;
    titleEl.textContent = webCalPickerShowingYears
      ? (isArabic ? 'اختر السنة' : 'Select Year')
      : (isArabic ? 'اختر الشهر' : 'Select Month');
    yearBtn.textContent = webCalPickerTempYear + ' ▾';
    if (closeBtn) closeBtn.textContent = isArabic ? 'إلغاء' : 'Cancel';
    gridEl.textContent = '';

    if (webCalPickerShowingYears) {
      let activeBtn = null;
      for (let yr = 1950; yr <= 2100; yr++) {
        const b = document.createElement('button');
        b.type = 'button';
        b.className = 'web-cal-picker-btn' + (yr === webCalPickerTempYear ? ' active' : '');
        b.textContent = String(yr);
        b.onclick = () => {
          webCalPickerTempYear = yr;
          webCalPickerShowingYears = false;
          renderWebCalPicker();
        };
        if (yr === webCalPickerTempYear) activeBtn = b;
        gridEl.appendChild(b);
      }
      if (activeBtn) {
        setTimeout(() => { try { activeBtn.scrollIntoView({ block: 'center' }); } catch (_) {} }, 20);
      }
    } else {
      for (let mo = 0; mo < 12; mo++) {
        const b = document.createElement('button');
        b.type = 'button';
        b.className = 'web-cal-picker-btn' + (webCalPickerTempYear === webCalYear && mo === webCalMonth ? ' active' : '');
        try {
          b.textContent = toLatinDigits(new Date(Date.UTC(2026, mo, 1)).toLocaleDateString(
            isArabic ? 'ar-EG-u-nu-latn' : 'en-US',
            { month: 'long', timeZone: 'UTC' }
          ));
        } catch (_) {
          b.textContent = String(mo + 1);
        }
        b.onclick = async () => {
          playWebSound('tap');
          webCalYear = webCalPickerTempYear;
          webCalMonth = mo;
          webCalSelectedIso = null;
          modal.classList.add('hidden');
          await ensureWebYearHolidays(webCalYear);
          if (lastCalState) renderCalendar(lastCalState);
        };
        gridEl.appendChild(b);
      }
    }
  }

  const webCalPrevEl = document.getElementById('webCalPrevBtn');
  if (webCalPrevEl) webCalPrevEl.addEventListener('click', async () => {
    playWebSound('tap');
    if (webCalMonth === 0) {
      if (webCalYear > 1950) { webCalMonth = 11; webCalYear -= 1; }
    } else { webCalMonth -= 1; }
    webCalSelectedIso = null;
    await ensureWebYearHolidays(webCalYear);
    if (lastCalState) renderCalendar(lastCalState);
  });
  const webCalNextEl = document.getElementById('webCalNextBtn');
  if (webCalNextEl) webCalNextEl.addEventListener('click', async () => {
    playWebSound('tap');
    if (webCalMonth === 11) {
      if (webCalYear < 2100) { webCalMonth = 0; webCalYear += 1; }
    } else { webCalMonth += 1; }
    webCalSelectedIso = null;
    await ensureWebYearHolidays(webCalYear);
    if (lastCalState) renderCalendar(lastCalState);
  });
  const webCalMonthTitleBtn = document.getElementById('webCalMonthTitle');
  if (webCalMonthTitleBtn) webCalMonthTitleBtn.addEventListener('click', () => {
    playWebSound('tap');
    webCalPickerTempYear = webCalYear;
    webCalPickerShowingYears = false;
    renderWebCalPicker();
    document.getElementById('webCalPickerModal').classList.remove('hidden');
  });
  const webCalPickerYearBtn = document.getElementById('webCalPickerYearBtn');
  if (webCalPickerYearBtn) webCalPickerYearBtn.addEventListener('click', () => {
    playWebSound('tap');
    webCalPickerShowingYears = !webCalPickerShowingYears;
    renderWebCalPicker();
  });
  const webCalPickerCloseBtn = document.getElementById('webCalPickerCloseBtn');
  if (webCalPickerCloseBtn) webCalPickerCloseBtn.addEventListener('click', () => {
    document.getElementById('webCalPickerModal').classList.add('hidden');
  });
  const webCalPickerModalEl = document.getElementById('webCalPickerModal');
  if (webCalPickerModalEl) webCalPickerModalEl.addEventListener('click', (e) => {
    if (e.target === webCalPickerModalEl) webCalPickerModalEl.classList.add('hidden');
  });
  const webCalHolBtnEl = document.getElementById('webCalHolidaysBtn');
  if (webCalHolBtnEl) webCalHolBtnEl.addEventListener('click', async () => {
    playWebSound('tap');
    await ensureWebYearHolidays(webCalYear);
    renderWebHolidaysModal(lastCalState);
    document.getElementById('webHolidaysModal').classList.remove('hidden');
  });
  const webHolCloseEl = document.getElementById('webHolidaysModalCloseBtn');
  if (webHolCloseEl) webHolCloseEl.addEventListener('click', () => {
    document.getElementById('webHolidaysModal').classList.add('hidden');
  });
  const webHolModalEl = document.getElementById('webHolidaysModal');
  if (webHolModalEl) webHolModalEl.addEventListener('click', (e) => {
    if (e.target === webHolModalEl) webHolModalEl.classList.add('hidden');
  });

  document.getElementById('letterForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    const t = document.getElementById('letterTitleInput');
    const b = document.getElementById('letterBodyInput');
    const st = document.getElementById('letterStationerySelect').value;
    const msEl = document.getElementById('letterMusicSelect');
    const ms = msEl ? msEl.value : 'moonlight';
    const dl = parseInt(document.getElementById('letterDelaySelect').value || '0', 10);
    if (!t.value.trim() || !b.value.trim()) return;
    playWebSound('letter');
    await apiFetch('/api/letter/send', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ title: t.value.trim(), body: b.value.trim(), stationeryId: st, musicTrackId: ms, delayHours: dl })
    });
    t.value = '';
    b.value = '';
    showToast(isArabic ? '💌 اتبعت جواب الحب!' : '💌 Love letter sent!');
    await refreshState();
  });

  document.getElementById('memSelectModeBtn').addEventListener('click', () => {
    playWebSound('tap');
    memSelectMode = !memSelectMode;
    selectedMemoryIds.clear();
    selectedAlbumIds.clear();
    setLabels(isArabic);
    if (lastSnapshot) renderMemories(lastSnapshot);
  });
  document.getElementById('memCancelSelectBtn').addEventListener('click', () => {
    playWebSound('tap');
    memSelectMode = false;
    selectedMemoryIds.clear();
    selectedAlbumIds.clear();
    setLabels(isArabic);
    if (lastSnapshot) renderMemories(lastSnapshot);
  });
  document.getElementById('memSelectAllBtn').addEventListener('click', () => {
    playWebSound('tap');
    if (isAlbumGridOverview()) {
      const list = (lastSnapshot && lastSnapshot.albums) || [];
      if (selectedAlbumIds.size === list.length) selectedAlbumIds.clear();
      else { selectedAlbumIds.clear(); for (const a of list) selectedAlbumIds.add(a.id); }
    } else {
      const list = getVisibleMemories(lastSnapshot);
      if (selectedMemoryIds.size === list.length) selectedMemoryIds.clear();
      else { selectedMemoryIds.clear(); for (const m of list) selectedMemoryIds.add(m.id); }
    }
    if (lastSnapshot) renderMemories(lastSnapshot);
  });
  document.getElementById('memAssignAlbumBtn').addEventListener('click', () => {
    const ids = Array.from(selectedMemoryIds);
    if (!ids.length) return;
    playWebSound('tap');
    openChooseAlbumModal(async (albName) => {
      await apiFetch('/api/memory/action', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ action: 'assign_album', ids, albumName: albName })
      });
      memSelectMode = false;
      selectedMemoryIds.clear();
      setLabels(isArabic);
      showToast(isArabic ? '✓ تمت الإضافة للألبوم' : '✓ Added to album');
      await refreshState();
    });
  });
  document.getElementById('memFavSelectedBtn').addEventListener('click', async () => {
    const ids = Array.from(selectedMemoryIds);
    if (!ids.length) return;
    playWebSound('save');
    await apiFetch('/api/memory/action', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ action: 'set_favorite', ids, favorite: true })
    });
    memSelectMode = false;
    selectedMemoryIds.clear();
    setLabels(isArabic);
    await refreshState();
  });
  document.getElementById('memCommentSelectedBtn').addEventListener('click', () => {
    if (!selectedMemoryIds.size) return;
    playWebSound('tap');
    document.getElementById('memBatchCommentInput').value = '';
    memBatchCommentModal.classList.remove('hidden');
    document.getElementById('memBatchCommentInput').focus();
  });
  document.getElementById('memRemoveFromAlbumBtn').addEventListener('click', () => {
    const ids = Array.from(selectedMemoryIds);
    if (!ids.length) return;
    openConfirmModal({
      title: isArabic ? 'إزالة من الألبوم' : 'Remove from Album',
      body: isArabic
        ? ('هل تريد إزالة ' + ids.length + ' عنصر من هذا الألبوم مع بقائهم في الصور والفيديوهات؟')
        : ('Remove ' + ids.length + ' item(s) from this album? They remain in Photos & Videos.'),
      confirmLabel: isArabic ? 'إزالة' : 'Remove',
      onConfirm: async () => {
        playWebSound('tap');
        await apiFetch('/api/memory/action', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ action: 'remove_from_album', ids })
        });
        selectedMemoryIds.clear();
        memSelectMode = false;
        setLabels(isArabic);
        await refreshState();
      }
    });
  });
  document.getElementById('memDeleteSelectedBtn').addEventListener('click', () => {
    const overview = isAlbumGridOverview();
    const ids = overview ? Array.from(selectedAlbumIds) : Array.from(selectedMemoryIds);
    if (!ids.length) return;
    openConfirmModal({
      title: overview
        ? (isArabic ? 'حذف الألبومات المحددة' : 'Delete Selected Albums')
        : (isArabic ? 'حذف الذكريات المحددة' : 'Delete Selected Memories'),
      body: isArabic
        ? ('هل تريد حذف ' + ids.length + ' عنصر محدد؟')
        : ('Delete ' + ids.length + ' selected item(s)?'),
      onConfirm: async () => {
        playWebSound('tap');
        if (overview) {
          await apiFetch('/api/album/delete', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ ids })
          });
          selectedAlbumIds.clear();
        } else {
          await apiFetch('/api/memory/action', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ action: 'delete', ids })
          });
          selectedMemoryIds.clear();
        }
        memSelectMode = false;
        setLabels(isArabic);
        await refreshState();
      }
    });
  });

  document.getElementById('notesSelectModeBtn').addEventListener('click', () => {
    playWebSound('tap');
    notesSelectMode = !notesSelectMode;
    selectedNoteIds.clear();
    if (lastSnapshot) renderNotes(lastSnapshot);
  });
  document.getElementById('notesCancelSelectBtn').addEventListener('click', () => {
    playWebSound('tap');
    notesSelectMode = false;
    selectedNoteIds.clear();
    if (lastSnapshot) renderNotes(lastSnapshot);
  });
  document.getElementById('notesSelectAllBtn').addEventListener('click', () => {
    playWebSound('tap');
    const list = (lastSnapshot && lastSnapshot.notes) || [];
    if (selectedNoteIds.size === list.length) selectedNoteIds.clear();
    else { selectedNoteIds.clear(); for (const n of list) selectedNoteIds.add(n.id); }
    if (lastSnapshot) renderNotes(lastSnapshot);
  });
  document.getElementById('notesDeleteSelectedBtn').addEventListener('click', () => {
    if (!selectedNoteIds.size) return;
    openConfirmModal({
      title: isArabic ? 'حذف الملاحظات المحددة' : 'Delete Selected Notes',
      body: isArabic
        ? ('هل تريد حذف ' + selectedNoteIds.size + ' ملاحظة محددة؟')
        : ('Delete ' + selectedNoteIds.size + ' selected note(s)?'),
      onConfirm: async () => {
        playWebSound('tap');
        await apiFetch('/api/note/action', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ action: 'delete', ids: Array.from(selectedNoteIds) })
        });
        selectedNoteIds.clear();
        notesSelectMode = false;
        await refreshState();
      }
    });
  });

  document.getElementById('lettersSelectModeBtn').addEventListener('click', () => {
    playWebSound('tap');
    lettersSelectMode = !lettersSelectMode;
    selectedLetterIds.clear();
    if (lastSnapshot) renderLetters(lastSnapshot);
  });
  document.getElementById('lettersCancelSelectBtn').addEventListener('click', () => {
    playWebSound('tap');
    lettersSelectMode = false;
    selectedLetterIds.clear();
    if (lastSnapshot) renderLetters(lastSnapshot);
  });
  document.getElementById('lettersSelectAllBtn').addEventListener('click', () => {
    playWebSound('tap');
    const list = (lastSnapshot && lastSnapshot.letters) || [];
    if (selectedLetterIds.size === list.length) selectedLetterIds.clear();
    else { selectedLetterIds.clear(); for (const l of list) selectedLetterIds.add(l.id); }
    if (lastSnapshot) renderLetters(lastSnapshot);
  });
  document.getElementById('lettersDeleteSelectedBtn').addEventListener('click', () => {
    if (!selectedLetterIds.size) return;
    openConfirmModal({
      title: isArabic ? 'حذف جوابات الحب' : 'Delete Love Letters',
      body: isArabic
        ? ('هل تريد حذف ' + selectedLetterIds.size + ' جواب محدد؟')
        : ('Delete ' + selectedLetterIds.size + ' selected letter(s)?'),
      onConfirm: async () => {
        playWebSound('tap');
        await apiFetch('/api/letter/delete', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ ids: Array.from(selectedLetterIds) })
        });
        selectedLetterIds.clear();
        lettersSelectMode = false;
        await refreshState();
      }
    });
  });

  document.getElementById('profileForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    playWebSound('save');
    await apiFetch('/api/profile/update', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        displayName: document.getElementById('profNameInput').value.trim(),
        nickname: document.getElementById('profNickInput').value.trim(),
        gender: document.getElementById('profGenderSelect').value,
        governorate: document.getElementById('profGovSelect').value,
        city: document.getElementById('profCitySelect').value
      })
    });
    showToast(isArabic ? '✓ اتحفظت بياناتك واتزامنت' : '✓ Profile saved & synced');
    await refreshState(true);
  });

  document.getElementById('openSettingsHubBtn').addEventListener('click', () => selectTab('settings'));
  document.getElementById('settingsBackToAccountBtn').addEventListener('click', () => selectTab('profile'));
  document.querySelectorAll('.settings-pill-btn[data-sub]').forEach(btn => {
    btn.addEventListener('click', () => navigateSettings(btn.dataset.sub));
  });

  // ===== Edit My Profile Modal (matching app Screenshots 3 & 4) =====
  const epModal = document.getElementById('editProfileModal');
  let epSelectedGender = '';
  let epSelectedEmoji = '😊';
  let epSocialLinksDraft = [];
  let epPendingAvatarBase64 = null;

  function epComputeAgeAndZodiac(ymd) {
    if (!ymd) return { age: '', zodiac: null };
    const parts = ymd.split('-').map(Number);
    if (parts.length !== 3 || parts.some(isNaN)) return { age: '', zodiac: null };
    const [y, m, d] = parts;
    const now = new Date();
    let age = now.getFullYear() - y;
    const mm = now.getMonth() + 1;
    const dd = now.getDate();
    if (mm < m || (mm === m && dd < d)) age--;
    const md = m * 100 + d;
    let z = { id: 'capricorn', nameAr: 'الجدي', nameEn: 'Capricorn' };
    if (md >= 120 && md <= 218) z = { id: 'aquarius', nameAr: 'الدلو', nameEn: 'Aquarius' };
    else if (md >= 219 && md <= 320) z = { id: 'pisces', nameAr: 'الحوت', nameEn: 'Pisces' };
    else if (md >= 321 && md <= 419) z = { id: 'aries', nameAr: 'الحمل', nameEn: 'Aries' };
    else if (md >= 420 && md <= 520) z = { id: 'taurus', nameAr: 'الثور', nameEn: 'Taurus' };
    else if (md >= 521 && md <= 620) z = { id: 'gemini', nameAr: 'الجوزاء', nameEn: 'Gemini' };
    else if (md >= 621 && md <= 722) z = { id: 'cancer', nameAr: 'السرطان', nameEn: 'Cancer' };
    else if (md >= 723 && md <= 822) z = { id: 'leo', nameAr: 'الأسد', nameEn: 'Leo' };
    else if (md >= 823 && md <= 922) z = { id: 'virgo', nameAr: 'العذراء', nameEn: 'Virgo' };
    else if (md >= 923 && md <= 1022) z = { id: 'libra', nameAr: 'الميزان', nameEn: 'Libra' };
    else if (md >= 1023 && md <= 1121) z = { id: 'scorpio', nameAr: 'العقرب', nameEn: 'Scorpio' };
    else if (md >= 1122 && md <= 1221) z = { id: 'sagittarius', nameAr: 'القوس', nameEn: 'Sagittarius' };
    return { age: (age >= 0 && age <= 130) ? String(age) : '', zodiac: z };
  }

  function epRefreshComputed() {
    const ymd = document.getElementById('epBirthdayInput').value;
    const { age, zodiac } = epComputeAgeAndZodiac(ymd);
    document.getElementById('epAgeOutput').value = age;
    const zCard = document.getElementById('epZodiacCard');
    const zImg = document.getElementById('epZodiacIconImg');
    const zTxt = document.getElementById('epZodiacText');
    if (zodiac) {
      zCard.classList.remove('hidden');
      zImg.src = '/zodiac/' + encodeURIComponent(activeThemeVariant) + '/' + encodeURIComponent(zodiac.id) + '.png';
      zImg.classList.remove('hidden');
      zTxt.textContent = (isArabic ? 'البرج: ' : 'Zodiac: ') + (isArabic ? zodiac.nameAr : zodiac.nameEn);
    } else {
      zCard.classList.add('hidden');
    }
  }

  function epRefreshGenderButtons() {
    document.getElementById('epGenderMaleBtn').classList.toggle('active', epSelectedGender === 'MALE');
    document.getElementById('epGenderFemaleBtn').classList.toggle('active', epSelectedGender === 'FEMALE');
  }

  function epRenderSocialDraft() {
    const list = document.getElementById('epSocialList');
    list.textContent = '';
    if (!epSocialLinksDraft.length) {
      const empty = document.createElement('div');
      empty.style.fontSize = '13px';
      empty.style.color = 'var(--muted)';
      empty.textContent = isArabic ? 'مفيش روابط متضافة لسه' : 'No social links added yet';
      list.appendChild(empty);
      return;
    }
    epSocialLinksDraft.forEach((ln, idx) => {
      const row = document.createElement('div');
      row.className = 'ep-social-item';
      const lbl = document.createElement('span');
      lbl.textContent = (ln.platform || 'Link') + ': ' + (ln.handleOrUrl || '');
      const del = document.createElement('button');
      del.type = 'button';
      del.className = 'btn-outline btn-sm';
      del.textContent = '🗑️';
      del.onclick = () => {
        epSocialLinksDraft.splice(idx, 1);
        epRenderSocialDraft();
      };
      row.appendChild(lbl);
      row.appendChild(del);
      list.appendChild(row);
    });
  }

  function epEpochDayToYmd(ed) {
    if (ed === null || ed === undefined || ed === '') return '';
    const dt = new Date(Number(ed) * 86400000);
    if (isNaN(dt.getTime())) return '';
    const y = dt.getUTCFullYear();
    const m = String(dt.getUTCMonth() + 1).padStart(2, '0');
    const day = String(dt.getUTCDate()).padStart(2, '0');
    return y + '-' + m + '-' + day;
  }

  function epPopulateCities(selectedGovNameAr, selectedCityNameAr) {
    const govs = (lastSnapshot && lastSnapshot.governorates) || [];
    const g = govs.find(x => x.nameAr === selectedGovNameAr || x.nameEn === selectedGovNameAr) || govs[0];
    const citySel = document.getElementById('epCitySelect');
    citySel.textContent = '';
    if (!g) return;
    for (const c of g.cities || []) {
      const opt = document.createElement('option');
      opt.value = c.nameAr;
      opt.textContent = isArabic ? c.nameAr : c.nameEn;
      if (c.nameAr === selectedCityNameAr || c.nameEn === selectedCityNameAr) opt.selected = true;
      citySel.appendChild(opt);
    }
  }

  function openEditProfileModal() {
    if (!lastSnapshot || !lastSnapshot.me) return;
    const me = lastSnapshot.me;
    epPendingAvatarBase64 = null;
    document.getElementById('epModalTitle').textContent = isArabic ? 'تعديل بياناتي' : 'Edit My Profile';
    document.getElementById('epNameLabel').textContent = isArabic ? 'اسمك إيه؟' : 'Your name';
    document.getElementById('epNickLabel').textContent = isArabic ? 'اسم الدلع (اختياري)' : 'Nickname (optional)';
    document.getElementById('epStatusLabel').textContent = isArabic ? 'رسالة الحالة' : 'Status message';
    document.getElementById('epGenderLabel').textContent = isArabic ? 'النوع' : 'Gender';
    document.getElementById('epGenderMaleBtn').textContent = isArabic ? 'ذكر' : 'Male';
    document.getElementById('epGenderFemaleBtn').textContent = isArabic ? 'أنثى' : 'Female';
    document.getElementById('epBirthdayLabel').textContent = isArabic ? '🎂 تاريخ ميلادك' : '🎂 Birthday';
    document.getElementById('epAgeLabel').textContent = isArabic ? 'عمرك' : 'Your age';
    document.getElementById('epGovLabel').textContent = isArabic ? 'المحافظة' : 'Governorate';
    document.getElementById('epCityLabel').textContent = isArabic ? 'المدينة' : 'City';
    document.getElementById('epSocialTitle').textContent = isArabic ? '🔗 روابط السوشيال ميديا' : '🔗 Social Links';
    document.getElementById('epAddSocialBtn').textContent = isArabic ? '+ إضافة رابط سوشيال' : '+ Add social link';
    document.getElementById('epSaveBtn').textContent = isArabic ? 'حفظ' : 'Save';
    document.getElementById('epCancelBtn').textContent = isArabic ? 'إلغاء' : 'Cancel';

    document.getElementById('epNameInput').value = me.displayName || '';
    document.getElementById('epNickInput').value = me.nickname || '';
    document.getElementById('epStatusMsgInput').value = me.statusMessage || '';
    epSelectedEmoji = me.statusEmoji || '😊';
    document.getElementById('epEmojiBtn').textContent = epSelectedEmoji;
    epSelectedGender = (me.gender || '').toUpperCase();
    epRefreshGenderButtons();
    document.getElementById('epBirthdayInput').value = epEpochDayToYmd(me.birthdayEpochDay);
    epRefreshComputed();
    syncAllWebDateDmyHints();

    const avImg = document.getElementById('epAvatarPreviewImg');
    const avPh = document.getElementById('epAvatarPreviewPh');
    if (me.avatarUrl) {
      loadAuthMedia(avImg, me.avatarUrl, false);
      avImg.classList.remove('hidden');
      avPh.classList.add('hidden');
    } else {
      avImg.classList.add('hidden');
      avPh.classList.remove('hidden');
    }

    const govSel = document.getElementById('epGovSelect');
    govSel.textContent = '';
    for (const g of lastSnapshot.governorates || []) {
      const opt = document.createElement('option');
      opt.value = g.nameAr;
      opt.textContent = isArabic ? g.nameAr : g.nameEn;
      if (g.nameAr === me.governorateRaw || g.nameAr === me.governorate || g.nameEn === me.governorate) opt.selected = true;
      govSel.appendChild(opt);
    }
    epPopulateCities(govSel.value, me.cityRaw || me.city || '');
    epSocialLinksDraft = (me.socialLinks || []).map(x => ({ id: x.id, platform: x.platform, handleOrUrl: x.handleOrUrl }));
    epRenderSocialDraft();
    document.getElementById('epEmojiDrawer').classList.add('hidden');
    document.getElementById('epSocialFormRow').classList.add('hidden');
    epModal.classList.remove('hidden');
  }

  document.getElementById('openEditProfileModalBtn').addEventListener('click', openEditProfileModal);
  document.getElementById('epCancelBtn').addEventListener('click', () => epModal.classList.add('hidden'));
  document.getElementById('epGenderMaleBtn').addEventListener('click', () => { epSelectedGender = 'MALE'; epRefreshGenderButtons(); });
  document.getElementById('epGenderFemaleBtn').addEventListener('click', () => { epSelectedGender = 'FEMALE'; epRefreshGenderButtons(); });
  document.getElementById('epBirthdayInput').addEventListener('change', epRefreshComputed);
  document.getElementById('epGovSelect').addEventListener('change', (e) => epPopulateCities(e.target.value, ''));
  document.getElementById('epAvatarEditBtn').addEventListener('click', () => document.getElementById('epAvatarFileInput').click());
  document.getElementById('epAvatarFileInput').addEventListener('change', (e) => {
    const file = e.target.files && e.target.files[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      const dataUrl = String(reader.result || '');
      epPendingAvatarBase64 = dataUrl;
      const avImg = document.getElementById('epAvatarPreviewImg');
      avImg.src = dataUrl;
      avImg.classList.remove('hidden');
      document.getElementById('epAvatarPreviewPh').classList.add('hidden');
    };
    reader.readAsDataURL(file);
  });
  document.getElementById('epEmojiBtn').addEventListener('click', () => {
    const drawer = document.getElementById('epEmojiDrawer');
    drawer.classList.toggle('hidden');
    if (!drawer.classList.contains('hidden')) {
      const grid = document.getElementById('epEmojiGrid');
      grid.textContent = '';
      ['😊','🥰','😍','😘','💖','💕','✨','🎉','😴','🤗','😌','😢','🤔','🔥','🌹','☕','🌙','☀️','🎵','🏡','💪','😎','🥳','❤️'].forEach(em => {
        const b = document.createElement('button');
        b.type = 'button';
        b.className = 'emoji-cell';
        b.textContent = em;
        b.onclick = () => {
          epSelectedEmoji = em;
          document.getElementById('epEmojiBtn').textContent = em;
          drawer.classList.add('hidden');
        };
        grid.appendChild(b);
      });
    }
  });
  document.getElementById('epAddSocialBtn').addEventListener('click', () => {
    document.getElementById('epSocialFormRow').classList.toggle('hidden');
  });
  document.getElementById('epSocialCancelAddBtn').addEventListener('click', () => {
    document.getElementById('epSocialFormRow').classList.add('hidden');
  });
  document.getElementById('epSocialConfirmAddBtn').addEventListener('click', () => {
    const plat = document.getElementById('epSocialPlatformInput').value.trim();
    const handle = document.getElementById('epSocialHandleInput').value.trim();
    if (!handle) return;
    epSocialLinksDraft.push({ id: String(Date.now()), platform: plat || 'Link', handleOrUrl: handle });
    document.getElementById('epSocialPlatformInput').value = '';
    document.getElementById('epSocialHandleInput').value = '';
    document.getElementById('epSocialFormRow').classList.add('hidden');
    epRenderSocialDraft();
  });
  document.getElementById('epSaveBtn').addEventListener('click', async () => {
    const ymd = document.getElementById('epBirthdayInput').value;
    let bdayEpoch = null;
    if (ymd) {
      const parts = ymd.split('-').map(Number);
      if (parts.length === 3 && !parts.some(isNaN)) {
        bdayEpoch = Math.floor(Date.UTC(parts[0], parts[1] - 1, parts[2]) / 86400000);
      }
    }
    playWebSound('save');
    await apiFetch('/api/profile/update', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        fullProfileEdit: true,
        displayName: document.getElementById('epNameInput').value.trim(),
        nickname: document.getElementById('epNickInput').value.trim(),
        statusEmoji: epSelectedEmoji,
        statusMessage: document.getElementById('epStatusMsgInput').value.trim(),
        gender: epSelectedGender,
        birthdayEpochDay: bdayEpoch,
        clearBirthday: !ymd,
        governorate: document.getElementById('epGovSelect').value,
        city: document.getElementById('epCitySelect').value,
        socialLinks: epSocialLinksDraft,
        avatarBase64: epPendingAvatarBase64
      })
    });
    epModal.classList.add('hidden');
    showToast(isArabic ? '✓ اتحفظت بياناتك واتزامنت' : '✓ Profile saved & synced');
    await refreshState(true);
  });
  document.querySelectorAll('.settings-back-hub').forEach(btn => {
    btn.addEventListener('click', () => navigateSettings('hub'));
  });
  document.querySelectorAll('.web-theme-group').forEach(btn => {
    btn.addEventListener('click', () => {
      playWebSound('tap');
      pendingThemeGroup = btn.dataset.group === 'romantic' ? 'romantic' : 'calm';
      document.getElementById('themeSubOptionsTitle').textContent = pendingThemeGroup === 'romantic'
        ? (isArabic ? '🌹 اختر وضع الثيم الرومانسي' : '🌹 Romantic Theme Mode')
        : (isArabic ? '🌿 اختر وضع الثيم الهادئ' : '🌿 Calm Theme Mode');
      if (lastSnapshot) updateSettingsRadioPills(lastSnapshot);
      themeSubOptionsModal.classList.remove('hidden');
    });
  });
  document.querySelectorAll('.theme-sub-opt').forEach(btn => {
    btn.addEventListener('click', async () => {
      playWebSound('tap');
      const sub = btn.dataset.sub || 'auto';
      const themeMode = pendingThemeGroup === 'romantic'
        ? (sub === 'light' ? 'ROMANTIC_DAY' : (sub === 'dark' ? 'BURGUNDY' : 'ROMANTIC_AUTO'))
        : (sub === 'light' ? 'LIGHT' : (sub === 'dark' ? 'DARK' : 'AUTO'));
      themeSubOptionsModal.classList.add('hidden');
      await apiFetch('/api/profile/update', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ themeMode })
      });
      await refreshState(true);
    });
  });
  document.getElementById('themeSubOptionsCancelBtn').addEventListener('click', () => {
    playWebSound('tap');
    themeSubOptionsModal.classList.add('hidden');
  });
  themeSubOptionsModal.addEventListener('click', (e) => {
    if (e.target === themeSubOptionsModal) themeSubOptionsModal.classList.add('hidden');
  });
  document.querySelectorAll('.web-lang-opt').forEach(btn => {
    btn.addEventListener('click', async () => {
      playWebSound('tap');
      await apiFetch('/api/profile/update', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ languageMode: btn.dataset.lang })
      });
      await refreshState(true);
    });
  });
  const webMusicAudio = document.getElementById('webAppMusicAudio');
  const appMusicModal = document.getElementById('appMusicModal');
  let activeWebMusicSrc = '';
  let activeWebMusicEnabled = false;
  let webMusicUnlockArmed = false;

  function getWebMusicTrackLabel(id, ar) {
    const k = (id || 'DEFAULT').toUpperCase();
    if (k === 'DEFAULT_2') return ar ? 'افتراضى 2' : 'Default 2';
    if (k === 'EGYPTIAN_1') return ar ? 'مصرى 1' : 'Egyptian 1';
    if (k === 'EGYPTIAN_2') return ar ? 'مصرى 2' : 'Egyptian 2';
    return ar ? 'افتراضى' : 'Default';
  }

  function updateWebMusicModalSelection(trackId, enabled) {
    const norm = (trackId || 'DEFAULT').toUpperCase();
    const pill = document.getElementById('openAppMusicTrackName');
    if (pill) pill.textContent = getWebMusicTrackLabel(norm, isArabic);
    document.querySelectorAll('.web-music-opt').forEach(btn => {
      const sel = !!enabled && (btn.dataset.track || '').toUpperCase() === norm;
      btn.classList.toggle('active', sel);
      btn.style.borderColor = sel ? 'var(--primary)' : '';
      btn.style.background = sel ? 'var(--primary-soft, rgba(236,72,153,0.16))' : '';
      if (btn.lastElementChild) btn.lastElementChild.textContent = sel ? '✓' : '';
    });
  }

  function syncWebAppMusic(d) {
    if (!webMusicAudio || !sessionToken) return;
    const enabled = !!(d && d.appMusicEnabled);
    const trackId = (d && d.appMusicTrack ? d.appMusicTrack : 'DEFAULT').toUpperCase();
    activeWebMusicEnabled = enabled;
    webMusicAudio.volume = 0.36;
    if (!enabled) {
      webMusicAudio.pause();
      return;
    }
    const desiredSrc = '/api/music/track?id=' + encodeURIComponent(trackId) + '&t=' + encodeURIComponent(sessionToken);
    if (activeWebMusicSrc !== desiredSrc) {
      activeWebMusicSrc = desiredSrc;
      webMusicAudio.src = desiredSrc;
    }
    if (webMusicAudio.paused) {
      webMusicAudio.play().catch(() => {
        if (!webMusicUnlockArmed) {
          webMusicUnlockArmed = true;
          const unlock = () => {
            if (activeWebMusicEnabled && webMusicAudio.paused) {
              webMusicAudio.play().catch(() => {});
            }
            webMusicUnlockArmed = false;
          };
          document.addEventListener('pointerdown', unlock, { once: true });
        }
      });
    }
  }

  document.getElementById('setAppMusic').addEventListener('change', async (e) => {
    const enabled = !!e.target.checked;
    playWebSound('tap');
    const payload = enabled
      ? { appMusicEnabled: true, appMusicTrack: 'DEFAULT' }
      : { appMusicEnabled: false };
    await apiFetch('/api/settings/update', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload)
    });
    if (lastSnapshot) {
      lastSnapshot.appMusicEnabled = enabled;
      if (enabled) lastSnapshot.appMusicTrack = 'DEFAULT';
      if (lastSnapshot.alertSettings) {
        lastSnapshot.alertSettings.appMusicEnabled = enabled;
        if (enabled) lastSnapshot.alertSettings.appMusicTrack = 'DEFAULT';
      }
      syncWebAppMusic(lastSnapshot);
    }
    updateWebMusicModalSelection('DEFAULT', enabled);
    if (enabled && appMusicModal) appMusicModal.classList.remove('hidden');
  });

  document.querySelectorAll('.web-music-opt').forEach(btn => {
    btn.addEventListener('click', async () => {
      const trackId = (btn.dataset.track || 'DEFAULT').toUpperCase();
      playWebSound('tap');
      await apiFetch('/api/settings/update', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ appMusicEnabled: true, appMusicTrack: trackId })
      });
      if (lastSnapshot) {
        lastSnapshot.appMusicEnabled = true;
        lastSnapshot.appMusicTrack = trackId;
        if (lastSnapshot.alertSettings) {
          lastSnapshot.alertSettings.appMusicEnabled = true;
          lastSnapshot.alertSettings.appMusicTrack = trackId;
        }
        syncWebAppMusic(lastSnapshot);
      }
      const setCb = document.getElementById('setAppMusic');
      if (setCb) setCb.checked = true;
      updateWebMusicModalSelection(trackId, true);
    });
  });

  const openAppMusicTrackBtn = document.getElementById('openAppMusicTrackBtn');
  if (openAppMusicTrackBtn) {
    openAppMusicTrackBtn.addEventListener('click', () => {
      playWebSound('tap');
      const curTrack = (lastSnapshot && lastSnapshot.appMusicTrack) || 'DEFAULT';
      const curOn = !!(lastSnapshot && lastSnapshot.appMusicEnabled);
      updateWebMusicModalSelection(curTrack, curOn || document.getElementById('setAppMusic').checked);
      if (appMusicModal) appMusicModal.classList.remove('hidden');
    });
  }

  document.getElementById('appMusicModalCloseBtn').addEventListener('click', () => {
    playWebSound('tap');
    if (appMusicModal) appMusicModal.classList.add('hidden');
  });
  if (appMusicModal) {
    appMusicModal.addEventListener('click', (e) => {
      if (e.target === appMusicModal) appMusicModal.classList.add('hidden');
    });
  }

  document.getElementById('setSoundEffects').addEventListener('change', async (e) => {
    const soundOn = !!e.target.checked;
    if (lastSnapshot) {
      lastSnapshot.soundEffectsEnabled = soundOn;
      if (lastSnapshot.alertSettings) lastSnapshot.alertSettings.soundEffectsEnabled = soundOn;
    }
    if (soundOn) playWebSound('save');
    await apiFetch('/api/settings/update', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ soundEffectsEnabled: soundOn })
    });
  });

  document.getElementById('saveDisplaySettingsBtn').addEventListener('click', async () => {
    const heartsOn = document.getElementById('setFloatingHeartsSub').checked;
    const stickOn = document.getElementById('setStickerSuggestions').checked;
    await apiFetch('/api/settings/update', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        temperatureUnit: document.getElementById('setTempUnitSelect').value,
        previewDayCountInNotif: document.getElementById('setPreviewDayNotif').checked,
        stickerSuggestionsEnabled: stickOn
      })
    });
    await apiFetch('/api/home/floating-hearts', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ enabled: heartsOn })
    });
    const prevHearts = !!(lastSnapshot && lastSnapshot.floatingHomeHeartsEnabled);
    playWebSound(heartsOn && !prevHearts ? 'floating_hearts' : 'save');
    showToast(isArabic ? '✓ اتحفظت تفضيلات العرض' : '✓ Display Preferences saved');
    await refreshState(true);
  });

  document.getElementById('saveSoundsSettingsBtn').addEventListener('click', async () => {
    const soundOn = document.getElementById('setSoundEffects').checked;
    const musicOn = document.getElementById('setAppMusic').checked;
    const musicTrack = (lastSnapshot && lastSnapshot.appMusicTrack) || 'DEFAULT';
    await apiFetch('/api/settings/update', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        soundEffectsEnabled: soundOn,
        appMusicEnabled: musicOn,
        appMusicTrack: musicTrack
      })
    });
    if (lastSnapshot) {
      lastSnapshot.soundEffectsEnabled = soundOn;
      lastSnapshot.appMusicEnabled = musicOn;
      lastSnapshot.appMusicTrack = musicTrack;
      if (lastSnapshot.alertSettings) {
        lastSnapshot.alertSettings.soundEffectsEnabled = soundOn;
        lastSnapshot.alertSettings.appMusicEnabled = musicOn;
        lastSnapshot.alertSettings.appMusicTrack = musicTrack;
      }
      syncWebAppMusic(lastSnapshot);
    }
    if (soundOn) playWebSound('save');
    showToast(isArabic ? '✓ اتحفظت أصوات التطبيق والموسيقى' : '✓ App Sounds & Music saved');
    await refreshState(true);
  });
  const webDisconnectKeepBtn = document.getElementById('webDisconnectKeepBtn');
  if (webDisconnectKeepBtn) {
    webDisconnectKeepBtn.addEventListener('click', async () => {
      await apiFetch('/api/partner-disconnect/keep', { method: 'POST' });
      await refreshState(true);
    });
  }
  const webDisconnectWipeBtn = document.getElementById('webDisconnectWipeBtn');
  if (webDisconnectWipeBtn) {
    webDisconnectWipeBtn.addEventListener('click', async () => {
      await apiFetch('/api/partner-disconnect/wipe', { method: 'POST' });
      logoutLocal(false);
    });
  }
  window.addEventListener('online', () => { if (lastSnapshot) renderHome(lastSnapshot); });
  window.addEventListener('offline', () => { if (lastSnapshot) renderHome(lastSnapshot); });
  const webBackupExportBtn = document.getElementById('webBackupExportBtn');
  if (webBackupExportBtn) {
    webBackupExportBtn.addEventListener('click', async () => {
      const pEl = document.getElementById('webBackupExportPass');
      const cEl = document.getElementById('webBackupExportConfirm');
      const stEl = document.getElementById('webBackupStatus');
      const pass = (pEl && pEl.value) || '';
      const conf = (cEl && cEl.value) || '';
      if (pass.length < 4) {
        if (stEl) stEl.textContent = isArabic ? '⚠️ كلمة المرور لازم تكون 4 أحرف على الأقل' : '⚠️ Password must be at least 4 characters';
        return;
      }
      if (pass !== conf) {
        if (stEl) stEl.textContent = isArabic ? '⚠️ كلمتا المرور مش متطابقتين' : '⚠️ Passwords do not match';
        return;
      }
      webBackupExportBtn.disabled = true;
      if (stEl) stEl.textContent = isArabic ? '⏳ جاري التشفير وتجهيز الملف...' : '⏳ Encrypting backup file...';
      try {
        const res = await apiFetch('/api/backup/export', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ password: pass })
        });
        if (!res.ok) {
          if (stEl) stEl.textContent = isArabic ? '❌ تعذر إنشاء ملف النسخة الاحتياطية' : '❌ Failed to create backup file';
          return;
        }
        const blob = await res.blob();
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = 'Baynana.baynana';
        document.body.appendChild(a);
        a.click();
        a.remove();
        setTimeout(() => URL.revokeObjectURL(url), 4000);
        if (pEl) pEl.value = '';
        if (cEl) cEl.value = '';
        if (stEl) stEl.textContent = isArabic ? '✓ تم تشفير وتحميل ملف Baynana.baynana بنجاح' : '✓ Encrypted Baynana.baynana downloaded';
      } catch (e) {
        if (stEl) stEl.textContent = isArabic ? '❌ حدث خطأ أثناء التصدير' : '❌ Error while exporting';
      } finally {
        webBackupExportBtn.disabled = false;
      }
    });
  }
  const webBackupImportBtn = document.getElementById('webBackupImportBtn');
  if (webBackupImportBtn) {
    webBackupImportBtn.addEventListener('click', async () => {
      const fEl = document.getElementById('webBackupImportFile');
      const pEl = document.getElementById('webBackupImportPass');
      const stEl = document.getElementById('webBackupStatus');
      const file = fEl && fEl.files && fEl.files[0];
      const pass = (pEl && pEl.value) || '';
      if (!file) {
        if (stEl) stEl.textContent = isArabic ? '⚠️ اختار ملف .baynana الأول' : '⚠️ Choose a .baynana file first';
        return;
      }
      if (pass.length < 4) {
        if (stEl) stEl.textContent = isArabic ? '⚠️ اكتب كلمة مرور الملف (4 أحرف على الأقل)' : '⚠️ Enter file password (min 4 chars)';
        return;
      }
      webBackupImportBtn.disabled = true;
      if (stEl) stEl.textContent = isArabic ? '⏳ جاري فك التشفير والاستيراد...' : '⏳ Decrypting and importing...';
      try {
        const buf = await file.arrayBuffer();
        const bytes = new Uint8Array(buf);
        let bin = '';
        const chunk = 0x8000;
        for (let i = 0; i < bytes.length; i += chunk) {
          bin += String.fromCharCode.apply(null, bytes.subarray(i, i + chunk));
        }
        const dataBase64 = btoa(bin);
        const res = await apiFetch('/api/backup/import', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ password: pass, dataBase64 })
        });
        const data = await res.json();
        if (!res.ok || !data.ok) {
          if (stEl) stEl.textContent = isArabic ? '❌ كلمة المرور غير صحيحة أو الملف تالف' : '❌ Wrong password or corrupt .baynana file';
          return;
        }
        if (pEl) pEl.value = '';
        if (fEl) fEl.value = '';
        if (stEl) stEl.textContent = isArabic
          ? ('✓ تم الاستيراد بنجاح (' + data.count + ')')
          : ('✓ Imported successfully (' + data.count + ')');
        await refreshState(true);
      } catch (e) {
        if (stEl) stEl.textContent = isArabic ? '❌ حدث خطأ أثناء الاستيراد' : '❌ Error while importing';
      } finally {
        webBackupImportBtn.disabled = false;
      }
    });
  }
  document.getElementById('saveSecuritySettingsBtn').addEventListener('click', async () => {
    await apiFetch('/api/settings/update', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ loginAlertEnabled: document.getElementById('setLoginAlert').checked })
    });
    playWebSound('save');
    showToast(isArabic ? '✓ اتحفظت إعدادات الأمان' : '✓ Security saved');
    await refreshState(true);
  });
  document.getElementById('revokeAllWebBtn').addEventListener('click', () => {
    openConfirmModal({
      title: isArabic ? 'إنهاء جميع جلسات المتصفح' : 'Revoke All Sessions',
      body: isArabic ? 'سيتم تسجيل خروج جميع المتصفحات المتصلة الآن، متابعة؟' : 'All connected browser sessions will be signed out. Continue?',
      confirmLabel: isArabic ? 'إنهاء الكل' : 'Revoke All',
      onConfirm: async () => {
        playWebSound('tap');
        await apiFetch('/api/web-sessions/revoke', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ all: true })
        });
        logoutLocal();
      }
    });
  });

  document.getElementById('saveAlertSettingsBtn').addEventListener('click', async () => {
    await apiFetch('/api/settings/update', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        notifyChat: document.getElementById('setNotifyChat').checked,
        notifyCalls: document.getElementById('setNotifyCalls').checked,
        notifyCalendar: document.getElementById('setNotifyCal').checked,
        notifyHeartPulse: document.getElementById('setNotifyHeart').checked
      })
    });
    playWebSound('save');
    showToast(isArabic ? '✓ اتحفظت إعدادات التنبيهات' : '✓ Alert settings saved');
    await refreshState(true);
  });

  // =========================================================
  // Browser Voice & Video Calls (full parity with Android app)
  // =========================================================
  const webCallOverlay = document.getElementById('webCallOverlay');
  const webCallRemoteVideo = document.getElementById('webCallRemoteVideo');
  const webCallRemoteScrim = document.getElementById('webCallRemoteScrim');
  const webCallLocalPip = document.getElementById('webCallLocalPip');
  const webCallLocalVideo = document.getElementById('webCallLocalVideo');
  const webCallTopBadge = document.getElementById('webCallTopBadge');
  const webCallTopNameChip = document.getElementById('webCallTopNameChip');
  const webCallTopSharePill = document.getElementById('webCallTopSharePill');
  const webCallTopShareTxt = document.getElementById('webCallTopShareTxt');
  const webCallCenter = document.getElementById('webCallCenter');
  const webCallAvatar = document.getElementById('webCallAvatar');
  const webCallName = document.getElementById('webCallName');
  const webCallStatus = document.getElementById('webCallStatus');
  const webCallTimer = document.getElementById('webCallTimer');
  const webCallSharePill = document.getElementById('webCallSharePill');
  const webCallShareTxt = document.getElementById('webCallShareTxt');
  const webCallControls = document.getElementById('webCallControls');
  const webCallSecRow = document.getElementById('webCallSecRow');
  const webCallMuteBtn = document.getElementById('webCallMuteBtn');
  const webCallSpeakerBtn = document.getElementById('webCallSpeakerBtn');
  const webCallVideoBtn = document.getElementById('webCallVideoBtn');
  const webCallScreenBtn = document.getElementById('webCallScreenBtn');
  const webCallSwitchCamBtn = document.getElementById('webCallSwitchCamBtn');
  const webCallAnswerBtn = document.getElementById('webCallAnswerBtn');
  const webCallEndBtn = document.getElementById('webCallEndBtn');
  const webScreenConfirmModal = document.getElementById('webScreenShareConfirmModal');
  const webDiscordCallDock = document.getElementById('webDiscordCallDock');
  const discordCallAvatar = document.getElementById('discordCallAvatar');
  const discordCallDot = document.getElementById('discordCallDot');
  const discordCallName = document.getElementById('discordCallName');
  const discordCallStatus = document.getElementById('discordCallStatus');
  const discordCallTimer = document.getElementById('discordCallTimer');
  const discordMuteBtn = document.getElementById('discordMuteBtn');
  const discordSpeakerBtn = document.getElementById('discordSpeakerBtn');
  const discordVideoBtn = document.getElementById('discordVideoBtn');
  const discordScreenBtn = document.getElementById('discordScreenBtn');
  const discordEndBtn = document.getElementById('discordEndBtn');

  let webCallState = { status: 'IDLE' };
  let webCallPollTimer = null;
  let webCallTimerInterval = null;
  let webCallHudVisible = true;
  let webCallHudHideTimer = null;
  let webCallAutoHidForVideo = false;
  let webCallWasRemoteShowing = false;
  let webCallLastOfflineAt = 0;
  let webCallLastEndedAt = 0;
  let webCallAudioSeq = 0;
  let webCallVideoSeq = 0;
  let webCallOutAudioSeq = 0;
  let webCallOutVideoSeq = 0;
  let webCallRingTimer = null;
  let webCallRingMode = 'NONE'; // NONE | RINGBACK | INCOMING
  let webCallAudioCtx = null;
  let webCallMicStream = null;
  let webCallMicNode = null;
  let webCallMicSource = null;
  let webCallCamStream = null;
  let webCallScreenStream = null;
  let webCallVideoFrameTimer = null;
  let webCallFacingFront = true;
  let webCallNextPlayTime = 0;
  let webCallPermWarned = false;
  let webCallCamStarting = false;
  let webCallMicStarting = false;
  let webCallActiveLocalCam = false;
  const webCallCanvas = document.createElement('canvas');

  function formatCallDuration(sec) {
    const s = Math.max(0, Math.floor(sec || 0));
    const m = Math.floor(s / 60);
    const r = s % 60;
    return (m < 10 ? '0' : '') + m + ':' + (r < 10 ? '0' : '') + r;
  }

  function ensureWebCallAudioCtx() {
    const AC = window.AudioContext || window.webkitAudioContext;
    if (!AC) return null;
    if (!webCallAudioCtx) webCallAudioCtx = new AC();
    if (webCallAudioCtx.state === 'suspended') webCallAudioCtx.resume().catch(() => {});
    return webCallAudioCtx;
  }

  function stopWebCallTones() {
    if (webCallRingTimer) {
      clearInterval(webCallRingTimer);
      webCallRingTimer = null;
    }
    webCallRingMode = 'NONE';
  }

  function playWebRingbackBurst() {
    try {
      const ctx = ensureWebCallAudioCtx();
      if (!ctx) return;
      const now = ctx.currentTime;
      const g = ctx.createGain();
      g.gain.setValueAtTime(0.0001, now);
      g.gain.linearRampToValueAtTime(0.14, now + 0.04);
      g.gain.setValueAtTime(0.14, now + 0.82);
      g.gain.linearRampToValueAtTime(0.0001, now + 0.90);
      g.connect(ctx.destination);
      const o1 = ctx.createOscillator();
      const o2 = ctx.createOscillator();
      o1.type = 'sine'; o1.frequency.setValueAtTime(440, now);
      o2.type = 'sine'; o2.frequency.setValueAtTime(480, now);
      o1.connect(g); o2.connect(g);
      o1.start(now); o2.start(now);
      o1.stop(now + 0.94); o2.stop(now + 0.94);
    } catch (_) {}
  }

  function playWebIncomingRingMelody() {
    try {
      const ctx = ensureWebCallAudioCtx();
      if (!ctx) return;
      const now = ctx.currentTime;
      const notes = [523.25, 659.25, 783.99, 1046.50, 783.99];
      notes.forEach((freq, idx) => {
        const t0 = now + idx * 0.24;
        const g = ctx.createGain();
        g.gain.setValueAtTime(0.0001, t0);
        g.gain.linearRampToValueAtTime(0.18, t0 + 0.025);
        g.gain.exponentialRampToValueAtTime(0.0001, t0 + 0.23);
        g.connect(ctx.destination);
        const o = ctx.createOscillator();
        o.type = 'sine';
        o.frequency.setValueAtTime(freq, t0);
        o.connect(g);
        o.start(t0);
        o.stop(t0 + 0.25);
      });
    } catch (_) {}
  }

  function syncWebCallTones(c) {
    let desired = 'NONE';
    if (c.status === 'OUTGOING_RINGING' && c.isRingbackActive === true) desired = 'RINGBACK';
    else if (c.status === 'INCOMING_RINGING') desired = 'INCOMING';
    if (desired === webCallRingMode) return;
    stopWebCallTones();
    webCallRingMode = desired;
    if (desired === 'RINGBACK') {
      playWebRingbackBurst();
      webCallRingTimer = setInterval(playWebRingbackBurst, 2200);
    } else if (desired === 'INCOMING') {
      playWebIncomingRingMelody();
      webCallRingTimer = setInterval(playWebIncomingRingMelody, 2650);
    }
  }

  function base64ToBytes(b64) {
    const bin = atob(b64);
    const arr = new Uint8Array(bin.length);
    for (let i = 0; i < bin.length; i++) arr[i] = bin.charCodeAt(i);
    return arr;
  }

  function bytesToBase64(u8) {
    let bin = '';
    const chunk = 0x8000;
    for (let i = 0; i < u8.length; i += chunk) {
      bin += String.fromCharCode.apply(null, u8.subarray(i, i + chunk));
    }
    return btoa(bin);
  }

  function playIncomingPcmFrames(frames) {
    if (!frames || !frames.length) return;
    try {
      const ctx = ensureWebCallAudioCtx();
      if (!ctx) return;
      const gainMul = webCallState.isSpeakerOn ? 1.0 : 0.72;
      for (const b64 of frames) {
        const raw = base64ToBytes(b64);
        const samples = Math.floor(raw.length / 2);
        if (samples <= 0) continue;
        const buf = ctx.createBuffer(1, samples, 24000);
        const ch = buf.getChannelData(0);
        const view = new DataView(raw.buffer, raw.byteOffset, raw.byteLength);
        for (let i = 0; i < samples; i++) {
          ch[i] = (view.getInt16(i * 2, true) / 32768.0) * gainMul;
        }
        const src = ctx.createBufferSource();
        src.buffer = buf;
        src.connect(ctx.destination);
        const startAt = Math.max(ctx.currentTime + 0.02, webCallNextPlayTime);
        src.start(startAt);
        webCallNextPlayTime = startAt + buf.duration;
      }
    } catch (_) {}
  }

  function stopWebMicCapture() {
    if (webCallMicNode) { try { webCallMicNode.disconnect(); } catch (_) {} webCallMicNode = null; }
    if (webCallMicSource) { try { webCallMicSource.disconnect(); } catch (_) {} webCallMicSource = null; }
    if (webCallMicStream) {
      webCallMicStream.getTracks().forEach(t => { try { t.stop(); } catch (_) {} });
      webCallMicStream = null;
    }
    webCallMicStarting = false;
  }

  async function startWebMicCapture() {
    if (webCallMicStream || webCallMicStarting) return;
    if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
      if (!webCallPermWarned) {
        webCallPermWarned = true;
        showToast(isArabic ? 'المتصفح يحتاج إذن/HTTPS للميكروفون — الصوت يعمل عبر الهاتف' : 'Browser blocked mic (requires HTTPS/localhost) — phone audio active');
      }
      return;
    }
    webCallMicStarting = true;
    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        audio: { echoCancellation: true, noiseSuppression: true, autoGainControl: true },
        video: false
      });
      if (webCallState.status !== 'ACTIVE') {
        stream.getTracks().forEach(t => t.stop());
        webCallMicStarting = false;
        return;
      }
      webCallMicStream = stream;
      const ctx = ensureWebCallAudioCtx();
      if (!ctx) { webCallMicStarting = false; return; }
      const src = ctx.createMediaStreamSource(stream);
      const proc = ctx.createScriptProcessor(2048, 1, 1);
      const ratio = ctx.sampleRate / 24000;
      proc.onaudioprocess = (ev) => {
        if (webCallState.status !== 'ACTIVE' || webCallState.isMuted) return;
        const input = ev.inputBuffer.getChannelData(0);
        const outLen = Math.max(1, Math.floor(input.length / ratio));
        const pcm = new Uint8Array(outLen * 2);
        const view = new DataView(pcm.buffer);
        for (let i = 0; i < outLen; i++) {
          const s = input[Math.min(input.length - 1, Math.floor(i * ratio))];
          const clamped = Math.max(-1, Math.min(1, s));
          view.setInt16(i * 2, clamped * 32767, true);
        }
        const b64 = bytesToBase64(pcm);
        const seq = webCallOutAudioSeq++;
        apiFetch('/api/call/audio-out', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ pcmBase64: b64, seq })
        }).catch(() => {});
      };
      src.connect(proc);
      proc.connect(ctx.destination);
      webCallMicSource = src;
      webCallMicNode = proc;
    } catch (_) {
      if (!webCallPermWarned) {
        webCallPermWarned = true;
        showToast(isArabic ? 'تعذر تشغيل ميكروفون المتصفح — تحقق من الأذونات' : 'Could not access browser microphone');
      }
    } finally {
      webCallMicStarting = false;
    }
  }

  function stopWebVideoSenderLoop() {
    if (webCallVideoFrameTimer) {
      clearInterval(webCallVideoFrameTimer);
      webCallVideoFrameTimer = null;
    }
  }

  function startWebVideoSenderLoop() {
    stopWebVideoSenderLoop();
    webCallVideoFrameTimer = setInterval(() => {
      if (webCallState.status !== 'ACTIVE') return;
      if (!webCallState.isLocalVideoEnabled && !webCallState.isScreenSharing) return;
      const vidEl = webCallLocalVideo;
      if (!vidEl || vidEl.readyState < 2 || !vidEl.videoWidth || !vidEl.videoHeight) return;
      const maxDim = 480;
      const scale = Math.min(maxDim / vidEl.videoWidth, maxDim / vidEl.videoHeight, 1);
      const w = Math.max(1, Math.round(vidEl.videoWidth * scale));
      const h = Math.max(1, Math.round(vidEl.videoHeight * scale));
      webCallCanvas.width = w;
      webCallCanvas.height = h;
      const c2d = webCallCanvas.getContext('2d');
      if (!c2d) return;
      c2d.drawImage(vidEl, 0, 0, w, h);
      const dataUrl = webCallCanvas.toDataURL('image/jpeg', 0.72);
      const comma = dataUrl.indexOf(',');
      if (comma < 0) return;
      const jpegBase64 = dataUrl.slice(comma + 1);
      const seq = webCallOutVideoSeq++;
      apiFetch('/api/call/video-out', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ jpegBase64, seq })
      }).catch(() => {});
    }, 110);
  }

  function stopWebCamCapture() {
    if (webCallCamStream) {
      webCallCamStream.getTracks().forEach(t => { try { t.stop(); } catch (_) {} });
      webCallCamStream = null;
    }
    webCallActiveLocalCam = false;
    webCallCamStarting = false;
    if (!webCallScreenStream && webCallLocalVideo) {
      webCallLocalVideo.srcObject = null;
    }
  }

  async function startWebCamCapture() {
    if (webCallCamStream || webCallCamStarting || webCallScreenStream) return;
    if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
      showToast(isArabic ? 'المتصفح يحتاج إذن/HTTPS للكاميرا' : 'Browser blocked camera (requires HTTPS/localhost)');
      return;
    }
    webCallCamStarting = true;
    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: webCallFacingFront ? 'user' : 'environment', width: { ideal: 640 }, height: { ideal: 480 } },
        audio: false
      });
      if (webCallState.status !== 'ACTIVE' || !webCallState.isLocalVideoEnabled || webCallState.isScreenSharing) {
        stream.getTracks().forEach(t => t.stop());
        webCallCamStarting = false;
        return;
      }
      webCallCamStream = stream;
      webCallActiveLocalCam = true;
      webCallLocalVideo.srcObject = stream;
      webCallLocalVideo.classList.toggle('mirrored', webCallFacingFront);
      webCallLocalVideo.play().catch(() => {});
      startWebVideoSenderLoop();
    } catch (_) {
      showToast(isArabic ? 'تعذر فتح الكاميرا من المتصفح' : 'Could not open browser camera');
    } finally {
      webCallCamStarting = false;
    }
  }

  function stopWebScreenShareCapture() {
    if (webCallScreenStream) {
      webCallScreenStream.getTracks().forEach(t => { try { t.stop(); } catch (_) {} });
      webCallScreenStream = null;
    }
    if (!webCallCamStream && webCallLocalVideo) {
      webCallLocalVideo.srcObject = null;
    }
  }

  async function startWebScreenShareCapture() {
    if (!navigator.mediaDevices || !navigator.mediaDevices.getDisplayMedia) {
      showToast(isArabic ? 'مشاركة الشاشة غير مدعومة في هذا المتصفح' : 'Screen sharing is not supported in this browser');
      return;
    }
    try {
      const stream = await navigator.mediaDevices.getDisplayMedia({ video: true, audio: false });
      webCallScreenStream = stream;
      stopWebCamCapture();
      webCallLocalVideo.srcObject = stream;
      webCallLocalVideo.classList.remove('mirrored');
      webCallLocalVideo.play().catch(() => {});
      await apiFetch('/api/call/screen-share', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ active: true })
      });
      startWebVideoSenderLoop();
      const vTrack = stream.getVideoTracks()[0];
      if (vTrack) {
        vTrack.onended = () => { stopWebScreenShare(true); };
      }
    } catch (_) {
      showToast(isArabic ? 'تم إلغاء مشاركة الشاشة' : 'Screen share canceled');
    }
  }

  async function stopWebScreenShare(notifyServer = true) {
    stopWebScreenShareCapture();
    if (notifyServer) {
      try {
        await apiFetch('/api/call/screen-share', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ active: false })
        });
      } catch (_) {}
    }
    if (webCallState.status === 'ACTIVE' && webCallState.isLocalVideoEnabled) {
      startWebCamCapture();
    } else {
      stopWebVideoSenderLoop();
    }
  }

  function cleanupWebCallMedia() {
    stopWebCallTones();
    stopWebMicCapture();
    stopWebCamCapture();
    stopWebScreenShareCapture();
    stopWebVideoSenderLoop();
    if (webCallTimerInterval) {
      clearInterval(webCallTimerInterval);
      webCallTimerInterval = null;
    }
    if (webCallPollTimer) {
      clearTimeout(webCallPollTimer);
      webCallPollTimer = null;
    }
    if (webCallHudHideTimer) {
      clearTimeout(webCallHudHideTimer);
      webCallHudHideTimer = null;
    }
    webCallRemoteVideo.classList.add('hidden');
    webCallRemoteVideo.removeAttribute('src');
    webCallRemoteScrim.classList.add('hidden');
    webCallLocalPip.classList.add('hidden');
    if (webDiscordCallDock) webDiscordCallDock.classList.add('hidden');
    webCallNextPlayTime = 0;
    webCallPermWarned = false;
    webCallHudVisible = true;
    webCallAutoHidForVideo = false;
    webCallWasRemoteShowing = false;
    webCallAudioSeq = 0;
    webCallVideoSeq = 0;
  }

  function scheduleWebCallHudAutoHide(delayMs) {
    if (webCallHudHideTimer) {
      clearTimeout(webCallHudHideTimer);
      webCallHudHideTimer = null;
    }
    if (!webCallState || webCallState.status !== 'ACTIVE') return;
    const isVideoActive = !!(webCallState.isLocalVideoEnabled || webCallState.isRemoteVideoEnabled || webCallState.isScreenSharing);
    const isRemoteShowing = isVideoActive && !!webCallState.isRemoteVideoEnabled && !webCallRemoteVideo.classList.contains('hidden') && !!webCallRemoteVideo.getAttribute('src');
    if (!isVideoActive || !isRemoteShowing || !webCallHudVisible) return;
    webCallHudHideTimer = setTimeout(() => {
      webCallHudHideTimer = null;
      webCallAutoHidForVideo = true;
      webCallHudVisible = false;
      renderWebCallUi(webCallState);
    }, delayMs);
  }

  function updateWebCallTimerDisplay() {
    if (webCallState.status !== 'ACTIVE') {
      webCallTimer.textContent = '00:00';
      if (discordCallTimer) discordCallTimer.textContent = '00:00';
      return;
    }
    const base = webCallState.callStartedAtMs > 0 ? webCallState.callStartedAtMs : Date.now();
    const diffSec = Math.max(0, Math.floor((Date.now() - base) / 1000));
    const txt = formatCallDuration(diffSec);
    webCallTimer.textContent = txt;
    if (discordCallTimer) discordCallTimer.textContent = txt;
  }

  function renderWebCallUi(c) {
    const isIdle = !c || c.status === 'IDLE';
    if (isIdle) {
      webCallOverlay.classList.add('hidden');
      if (webDiscordCallDock) webDiscordCallDock.classList.add('hidden');
      document.body.classList.remove('discord-dock-active');
      document.body.style.overflow = '';
      if (webCallHudHideTimer) { clearTimeout(webCallHudHideTimer); webCallHudHideTimer = null; }
      webCallWasRemoteShowing = false;
      webCallAutoHidForVideo = false;
      return;
    }

    const p = (lastSnapshot && lastSnapshot.partner) || {};
    const pName = p.name || (isArabic ? 'شريكي' : 'Partner');
    webCallName.textContent = pName;
    webCallTopNameChip.textContent = pName;
    webCallAvatar.classList.toggle('online', !!c.partnerOnline);
    if (p.avatarUrl) {
      let im = webCallAvatar.querySelector('img');
      if (!im) {
        webCallAvatar.textContent = '';
        im = document.createElement('img');
        webCallAvatar.appendChild(im);
      }
      if (im.dataset.srcUrl !== p.avatarUrl) {
        im.dataset.srcUrl = p.avatarUrl;
        loadAuthMedia(im, p.avatarUrl, false);
      }
    } else {
      webCallAvatar.textContent = (c.isVideoCall ? '♡' : (pName.trim().charAt(0).toUpperCase() || '♡'));
    }

    const isVideoActive = !!(c.isLocalVideoEnabled || c.isRemoteVideoEnabled || c.isScreenSharing);
    const isRemoteShowing = c.status === 'ACTIVE' && !!c.isRemoteVideoEnabled && !webCallRemoteVideo.classList.contains('hidden') && !!webCallRemoteVideo.getAttribute('src');
    const isVideoMode = c.status === 'ACTIVE' ? isVideoActive : !!c.isVideoCall;

    // Auto-hide controls 1 second after partner's remote video starts showing; keep visible when video is off
    if (!isVideoActive || !isRemoteShowing || c.status !== 'ACTIVE') {
      webCallHudVisible = true;
      webCallWasRemoteShowing = false;
      webCallAutoHidForVideo = false;
      if (webCallHudHideTimer) { clearTimeout(webCallHudHideTimer); webCallHudHideTimer = null; }
    } else if (!webCallWasRemoteShowing) {
      webCallWasRemoteShowing = true;
      webCallAutoHidForVideo = false;
      scheduleWebCallHudAutoHide(1000);
    }

    // Discord-style non-blocking voice call dock: when user is in a voice call (not video & not incoming ring),
    // hide the full-screen overlay so they can use the entire browser app seamlessly while talking!
    const useDiscordDock = !isVideoActive && c.status !== 'INCOMING_RINGING' && !(c.status === 'OUTGOING_RINGING' && c.isVideoCall);

    webCallOverlay.classList.toggle('hidden', useDiscordDock);
    if (webDiscordCallDock) webDiscordCallDock.classList.toggle('hidden', !useDiscordDock);
    document.body.classList.toggle('discord-dock-active', useDiscordDock);
    document.body.style.overflow = useDiscordDock ? '' : 'hidden';

    let statusTxt = '';
    if (c.status === 'OUTGOING_RINGING') {
      statusTxt = c.isRingbackActive
        ? (isArabic ? 'بيرن...' : 'Ringing...')
        : (isArabic ? 'جاري الاتصال بالشريك...' : 'Connecting...');
    } else if (c.status === 'INCOMING_RINGING') {
      statusTxt = c.isVideoCall
        ? (isArabic ? 'مكالمة فيديو واردة' : 'Incoming encrypted video call')
        : (isArabic ? 'مكالمة صوتية واردة' : 'Incoming encrypted voice call');
    } else if (c.status === 'ACTIVE' && !isVideoMode) {
      statusTxt = isArabic ? 'مكالمة صوتية مشفرة شغالة' : 'Encrypted voice call active';
    }
    webCallStatus.textContent = statusTxt;
    webCallStatus.classList.toggle('hidden', !statusTxt);

    // Timer rule: ALWAYS visible in voice mode when active, hidden while video is active, immediately returns when video stops.
    const showTimer = c.status === 'ACTIVE' && !isVideoActive;
    webCallTimer.classList.toggle('hidden', !showTimer);
    if (showTimer) {
      updateWebCallTimerDisplay();
      if (!webCallTimerInterval) webCallTimerInterval = setInterval(updateWebCallTimerDisplay, 1000);
    }

    // Sync Discord-style dock UI
    if (webDiscordCallDock && useDiscordDock) {
      discordCallName.textContent = pName;
      discordCallAvatar.classList.toggle('offline', !c.partnerOnline);
      if (p.avatarUrl) {
        let dm = discordCallAvatar.querySelector('img');
        if (!dm) {
          discordCallAvatar.textContent = '';
          dm = document.createElement('img');
          discordCallAvatar.appendChild(dm);
        }
        if (dm.dataset.srcUrl !== p.avatarUrl) {
          dm.dataset.srcUrl = p.avatarUrl;
          loadAuthMedia(dm, p.avatarUrl, false);
        }
      } else {
        discordCallAvatar.textContent = pName.trim().charAt(0).toUpperCase() || '♡';
      }
      discordCallDot.classList.toggle('ringing', c.status !== 'ACTIVE');
      const hasWebMedia = !!(navigator.mediaDevices && navigator.mediaDevices.getUserMedia);
      discordCallStatus.textContent = c.status === 'ACTIVE'
        ? (hasWebMedia
            ? (isArabic ? 'صوت مشفر •' : 'Voice •')
            : (isArabic ? 'مايك الهاتف نشط •' : 'Phone mic active •'))
        : statusTxt;
      discordCallTimer.classList.toggle('hidden', c.status !== 'ACTIVE');
      discordMuteBtn.classList.toggle('active', !!c.isMuted);
      discordMuteBtn.textContent = c.isMuted ? '🔇' : '🎤';
      discordSpeakerBtn.classList.toggle('active', !!c.isSpeakerOn);
      discordVideoBtn.classList.toggle('hidden', c.status !== 'ACTIVE');
      discordVideoBtn.classList.toggle('active', !!c.isLocalVideoEnabled);
      discordScreenBtn.classList.toggle('hidden', c.status !== 'ACTIVE');
      discordScreenBtn.classList.toggle('active', !!c.isScreenSharing);
    }

    webCallCenter.classList.toggle('hidden', isRemoteShowing);
    webCallTopBadge.classList.toggle('hidden', !isRemoteShowing || !webCallHudVisible);
    webCallTopNameChip.classList.toggle('hidden', isVideoMode);
    webCallTopSharePill.classList.toggle('hidden', !c.isScreenSharing);
    webCallTopShareTxt.textContent = isArabic ? 'مشاركة الشاشة نشطة' : 'Screen sharing active';
    webCallSharePill.classList.toggle('hidden', !c.isScreenSharing || c.status !== 'ACTIVE' || isRemoteShowing);
    webCallShareTxt.textContent = isArabic ? 'مشاركة الشاشة نشطة' : 'Screen sharing active';

    const showLocalPip = c.status === 'ACTIVE' && !!c.isLocalVideoEnabled && !c.isScreenSharing && webCallHudVisible;
    webCallLocalPip.classList.toggle('hidden', !showLocalPip);
    webCallRemoteScrim.classList.toggle('hidden', !isRemoteShowing);

    webCallControls.classList.toggle('hud-hidden', isVideoActive && c.status === 'ACTIVE' && !webCallHudVisible);
    webCallSecRow.classList.toggle('hidden', c.status !== 'ACTIVE' && c.status !== 'OUTGOING_RINGING');
    webCallAnswerBtn.classList.toggle('hidden', c.status !== 'INCOMING_RINGING');
    webCallAnswerBtn.textContent = c.isVideoCall ? '📹' : '📞';
    webCallMuteBtn.classList.toggle('active', !!c.isMuted);
    webCallMuteBtn.textContent = c.isMuted ? '🔇' : '🎤';
    webCallSpeakerBtn.classList.toggle('active', !!c.isSpeakerOn);
    webCallVideoBtn.classList.toggle('hidden', c.status !== 'ACTIVE');
    webCallVideoBtn.classList.toggle('active', !!c.isLocalVideoEnabled);
    webCallVideoBtn.textContent = c.isLocalVideoEnabled ? '📹' : '🚫';
    webCallScreenBtn.classList.toggle('hidden', c.status !== 'ACTIVE');
    webCallScreenBtn.classList.toggle('active', !!c.isScreenSharing);
    webCallSwitchCamBtn.classList.toggle('hidden', c.status !== 'ACTIVE' || !c.isLocalVideoEnabled || !!c.isScreenSharing);
  }

  function scheduleWebCallPoll() {
    clearTimeout(webCallPollTimer);
    if (!sessionToken || !webCallState || webCallState.status === 'IDLE') return;
    const intervalMs = webCallState.status === 'ACTIVE' ? 140 : 320;
    webCallPollTimer = setTimeout(async () => {
      try {
        const res = await apiFetch('/api/call/media-in?afterAudioSeq=' + webCallAudioSeq + '&afterVideoSeq=' + webCallVideoSeq);
        const data = await res.json();
        if (typeof data.audioSeq === 'number') webCallAudioSeq = data.audioSeq;
        if (data.audioFrames && data.audioFrames.length) playIncomingPcmFrames(data.audioFrames);
        if (typeof data.videoSeq === 'number' && data.videoSeq > webCallVideoSeq) {
          webCallVideoSeq = data.videoSeq;
          if (data.isRemoteVideoEnabled && data.videoFrame) {
            webCallRemoteVideo.src = 'data:image/jpeg;base64,' + data.videoFrame;
            webCallRemoteVideo.classList.remove('hidden');
          } else {
            webCallRemoteVideo.classList.add('hidden');
            webCallRemoteVideo.removeAttribute('src');
          }
        }
        if (!data.isRemoteVideoEnabled) {
          webCallRemoteVideo.classList.add('hidden');
          webCallRemoteVideo.removeAttribute('src');
        }
        syncWebCallState(data);
      } catch (_) {}
      scheduleWebCallPoll();
    }, intervalMs);
  }

  function syncWebCallState(c) {
    if (!c) return;
    const prevStatus = webCallState ? webCallState.status : 'IDLE';
    const prevFront = webCallState ? !!webCallState.isFrontCamera : true;
    webCallState = c;
    webCallFacingFront = c.isFrontCamera !== false;

    if (c.lastOfflineAtMs && c.lastOfflineAtMs > webCallLastOfflineAt) {
      const hadPrev = webCallLastOfflineAt > 0 || prevStatus !== 'IDLE';
      webCallLastOfflineAt = c.lastOfflineAtMs;
      if (hadPrev) {
        showToast(isArabic ? 'الشريك غير متصل حالياً لإجراء مكالمة' : 'Partner is currently offline for calls');
      }
    }
    if (c.lastEndedAtMs && c.lastEndedAtMs > webCallLastEndedAt) {
      const hadPrev = webCallLastEndedAt > 0 || prevStatus !== 'IDLE';
      webCallLastEndedAt = c.lastEndedAtMs;
      if (hadPrev) {
        showToast(isArabic ? 'تم إنهاء المكالمة' : 'Call ended');
        refreshState(false).catch(() => {});
      }
    }

    syncWebCallTones(c);
    renderWebCallUi(c);

    if (c.status === 'IDLE') {
      if (prevStatus !== 'IDLE') cleanupWebCallMedia();
      return;
    }

    if (c.status === 'ACTIVE') {
      startWebMicCapture();
      if (c.isLocalVideoEnabled && !c.isScreenSharing) {
        if (prevFront !== webCallFacingFront && webCallActiveLocalCam) {
          stopWebCamCapture();
        }
        startWebCamCapture();
      } else if (!c.isScreenSharing) {
        stopWebCamCapture();
        stopWebVideoSenderLoop();
      }
    } else {
      stopWebMicCapture();
      stopWebCamCapture();
      stopWebScreenShareCapture();
      stopWebVideoSenderLoop();
    }

    if (prevStatus === 'IDLE') {
      webCallAudioSeq = 0;
      webCallVideoSeq = 0;
      scheduleWebCallPoll();
    }
  }

  async function startWebCall(withVideo) {
    playWebSound('tap');
    ensureWebCallAudioCtx();
    if (personProfileModal) personProfileModal.classList.add('hidden');
    try {
      const res = await apiFetch('/api/call/start', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ withVideo: !!withVideo })
      });
      const data = await res.json();
      syncWebCallState(data);
    } catch (_) {
      showToast(isArabic ? 'تعذر بدء المكالمة' : 'Could not start call');
    }
  }

  // Click empty space: ONLY toggles HUD during active VIDEO calls; voice call buttons NEVER hide!
  webCallOverlay.addEventListener('click', (e) => {
    if (e.target.closest('button')) return;
    const isVideoActive = !!(webCallState.isLocalVideoEnabled || webCallState.isRemoteVideoEnabled || webCallState.isScreenSharing);
    if (webCallState.status === 'ACTIVE' && isVideoActive) {
      webCallHudVisible = !webCallHudVisible;
      renderWebCallUi(webCallState);
      if (webCallHudVisible) {
        webCallAutoHidForVideo = true;
        scheduleWebCallHudAutoHide(5000);
      } else if (webCallHudHideTimer) {
        clearTimeout(webCallHudHideTimer);
        webCallHudHideTimer = null;
      }
    }
  });

  document.getElementById('chatVoiceCallBtn').addEventListener('click', () => startWebCall(false));
  document.getElementById('chatVideoCallBtn').addEventListener('click', () => startWebCall(true));
  document.getElementById('callsVoiceCallBtn').addEventListener('click', () => startWebCall(false));
  document.getElementById('callsVideoCallBtn').addEventListener('click', () => startWebCall(true));
  document.getElementById('personPopupVoiceCallBtn').addEventListener('click', () => startWebCall(false));
  document.getElementById('personPopupVideoCallBtn').addEventListener('click', () => startWebCall(true));

  const triggerCallEnd = async () => {
    stopWebCallTones();
    await stopWebScreenShare(false);
    const res = await apiFetch('/api/call/end', { method: 'POST' });
    syncWebCallState(await res.json());
  };
  const triggerCallMute = async () => {
    const res = await apiFetch('/api/call/toggle-mute', { method: 'POST' });
    syncWebCallState(await res.json());
    scheduleWebCallHudAutoHide(5000);
  };
  const triggerCallSpeaker = async () => {
    const res = await apiFetch('/api/call/toggle-speaker', { method: 'POST' });
    syncWebCallState(await res.json());
    scheduleWebCallHudAutoHide(5000);
  };
  const triggerCallVideo = async () => {
    const res = await apiFetch('/api/call/toggle-video', { method: 'POST' });
    syncWebCallState(await res.json());
    scheduleWebCallHudAutoHide(5000);
  };
  const triggerCallScreen = () => {
    scheduleWebCallHudAutoHide(5000);
    if (webCallState.isScreenSharing) {
      stopWebScreenShare(true);
    } else {
      document.getElementById('webScreenConfirmTitle').textContent = isArabic ? 'مشاركة الشاشة' : 'Screen Share';
      document.getElementById('webScreenConfirmBody').textContent = isArabic
        ? 'سيبدأ مشاركة شاشتك مع شريكك الآن أثناء المكالمة.'
        : 'Your screen will be shared with your partner during this call.';
      document.getElementById('webScreenConfirmCancelBtn').textContent = isArabic ? 'إلغاء' : 'Cancel';
      document.getElementById('webScreenConfirmOkBtn').textContent = isArabic ? 'مشاركة الشاشة' : 'Screen Share';
      webScreenConfirmModal.classList.remove('hidden');
    }
  };

  webCallAnswerBtn.addEventListener('click', async () => {
    ensureWebCallAudioCtx();
    const res = await apiFetch('/api/call/answer', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ withVideo: !!webCallState.isVideoCall })
    });
    syncWebCallState(await res.json());
  });
  webCallEndBtn.addEventListener('click', triggerCallEnd);
  webCallMuteBtn.addEventListener('click', triggerCallMute);
  webCallSpeakerBtn.addEventListener('click', triggerCallSpeaker);
  webCallVideoBtn.addEventListener('click', triggerCallVideo);
  webCallSwitchCamBtn.addEventListener('click', async () => {
    const res = await apiFetch('/api/call/switch-camera', { method: 'POST' });
    syncWebCallState(await res.json());
    scheduleWebCallHudAutoHide(5000);
  });
  webCallScreenBtn.addEventListener('click', triggerCallScreen);

  if (discordEndBtn) discordEndBtn.addEventListener('click', triggerCallEnd);
  if (discordMuteBtn) discordMuteBtn.addEventListener('click', triggerCallMute);
  if (discordSpeakerBtn) discordSpeakerBtn.addEventListener('click', triggerCallSpeaker);
  if (discordVideoBtn) discordVideoBtn.addEventListener('click', triggerCallVideo);
  if (discordScreenBtn) discordScreenBtn.addEventListener('click', triggerCallScreen);

  document.getElementById('webScreenConfirmCancelBtn').addEventListener('click', () => {
    webScreenConfirmModal.classList.add('hidden');
  });
  document.getElementById('webScreenConfirmOkBtn').addEventListener('click', () => {
    webScreenConfirmModal.classList.add('hidden');
    startWebScreenShareCapture();
  });
  document.getElementById('webCallStopShareBtn').addEventListener('click', () => stopWebScreenShare(true));
  document.getElementById('webCallTopStopShareBtn').addEventListener('click', () => stopWebScreenShare(true));

  startupResumeOrRequest();
})();

  // WhatsApp-style chat header: the name/status are filled in renderHeader(); here we only mirror the partner avatar.
  (function () {
    function syncChatHeaderAvatar() {
      if (document.hidden) return;
      var av = document.getElementById('partnerAvatar');
      var ha = document.getElementById('waHeadAvatar');
      if (!ha || !av) return;
      if (av.getAttribute('src') && !av.classList.contains('hidden')) {
        if (ha.getAttribute('src') !== av.getAttribute('src')) ha.setAttribute('src', av.getAttribute('src'));
      }
    }
    setInterval(syncChatHeaderAvatar, 2500);
    syncChatHeaderAvatar();
  })();
</script>
</body>
</html>"""
    }

    companion object {
        const val DEFAULT_WEB_PORT = 7272
        private const val BAYNANA_LOGO_SVG = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108"><defs><linearGradient id="bg" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="#D27B8B"/><stop offset="100%" stop-color="#A44A5C"/></linearGradient></defs><rect width="108" height="108" rx="24" fill="url(#bg)"/><path fill="#FFF7F4" d="M48,74 C48,74 30,61.5 30,48.5 C30,41.8 35.2,37 41.2,37 C44.8,37 47.7,38.9 49.4,41.5 C51.1,38.9 54,37 57.6,37 C63.6,37 68.8,41.8 68.8,48.5 C68.8,61.5 50.8,74 48,74 Z"/><path fill="#F4C7BD" fill-opacity="0.92" d="M61,76 C61,76 47,66.2 47,56 C47,50.8 51.1,47 55.8,47 C58.6,47 60.9,48.5 62.2,50.5 C63.5,48.5 65.8,47 68.6,47 C73.3,47 77.4,50.8 77.4,56 C77.4,66.2 63.4,76 61,76 Z"/></svg>"""
        private const val MAX_WORKERS = 10
        private const val SOCKET_TIMEOUT_MS = 12_000
        private const val MAX_HEADER_BYTES = 16 * 1024
        private const val MAX_BODY_BYTES = 36 * 1024 * 1024
        private const val MAX_MEDIA_SERVE_BYTES = 32 * 1024 * 1024L
        private const val MAX_PENDING_REQUESTS = 8
        private const val MAX_CODE_ATTEMPTS = 5
        private const val PENDING_TTL_MS = 3 * 60_000L
        private const val CHALLENGE_TTL_MS = 3 * 60_000L
        private const val SESSION_TTL_MS = 12 * 3_600_000L
    }
}
