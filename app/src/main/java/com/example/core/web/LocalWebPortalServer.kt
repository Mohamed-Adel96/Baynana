package com.example.core.web

import android.content.Context
import android.util.Base64
import com.example.core.chat.ChatMediaBatchUtils
import com.example.core.crypto.QrCodeUtils
import com.example.core.time.EpochDayUtils
import com.example.core.time.HolidayCatalog
import com.example.core.weather.EgyptLocationsCatalog
import com.example.data.db.BaynanaDatabase
import com.example.data.prefs.AppPreferencesStore
import com.example.data.prefs.TrustedWebDevice
import com.example.data.prefs.formatNameWithNickname
import com.example.ui.components.SafeEmojiCatalog
import com.example.ui.components.resolveZodiacDrawableRes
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
    val deviceName: String = "Browser"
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
    private val onDeleteCallLogs: (List<String>) -> Unit = {}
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
        _pendingApproval.value = pendingQueue.values.minByOrNull { it.requestedAt }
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
            req.method == "GET" && (req.path == "/" || req.path == "/index.html") -> {
                writeHtmlResponse(out, 200, buildWebPortalHtml())
            }
            req.method == "GET" && (req.path == "/logo.svg" || req.path == "/favicon.ico") -> {
                writeBytesResponse(out, 200, "image/svg+xml; charset=utf-8", BAYNANA_LOGO_SVG.toByteArray(Charsets.UTF_8))
            }
            req.method == "GET" && req.path.startsWith("/zodiac/") -> {
                handleGetZodiacIcon(req, out)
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
            req.path.startsWith("/api/") -> {
                val sessionKey = authenticateRequest(req)
                if (sessionKey == null) {
                    writeJsonResponse(out, 401, JSONObject().put("error", "Unauthorized"))
                    return
                }
                when {
                    req.method == "GET" && req.path == "/api/state" -> handleGetState(out)
                    req.method == "GET" && req.path == "/api/stickers" -> handleGetStickers(out)
                    req.method == "GET" && req.path == "/api/call-logs" -> handleGetCallLogs(out)
                    req.method == "POST" && req.path == "/api/call-logs/delete" -> handlePostCallLogsDelete(req, out)
                    req.method == "GET" && req.path == "/api/media" -> handleGetMedia(req, out)
                    req.method == "POST" && req.path == "/api/chat/send" -> handlePostChat(req, out)
                    req.method == "POST" && req.path == "/api/chat/upload" -> handlePostChatUpload(req, out)
                    req.method == "POST" && req.path == "/api/chat/action" -> handlePostChatAction(req, out)
                    req.method == "POST" && req.path == "/api/heart-pulse" -> {
                        onSendHeartPulse()
                        writeJsonResponse(out, 200, JSONObject().put("ok", true))
                    }
                    req.method == "POST" && req.path == "/api/memory/upload" -> handlePostMemoryUpload(req, out)
                    req.method == "POST" && req.path == "/api/memory/action" -> handlePostMemoryAction(req, out)
                    req.method == "POST" && req.path == "/api/album/save" -> handlePostAlbumSave(req, out)
                    req.method == "POST" && req.path == "/api/album/delete" -> handlePostAlbumDelete(req, out)
                    req.method == "POST" && req.path == "/api/note/save" -> handlePostNote(req, out)
                    req.method == "POST" && req.path == "/api/note/action" -> handlePostNoteAction(req, out)
                    req.method == "POST" && req.path == "/api/calendar/save" -> handlePostCalendar(req, out)
                    req.method == "POST" && req.path == "/api/calendar/delete" -> handlePostCalendarDelete(req, out)
                    req.method == "POST" && req.path == "/api/calendar/pin" -> handlePostCalendarPin(req, out)
                    req.method == "POST" && req.path == "/api/calendar/holidays" -> handlePostHolidayToggle(req, out)
                    req.method == "POST" && req.path == "/api/letter/send" -> handlePostLetterSend(req, out)
                    req.method == "POST" && req.path == "/api/letter/open" -> handlePostLetterOpen(req, out)
                    req.method == "POST" && req.path == "/api/profile/update" -> handlePostProfileUpdate(req, out)
                    req.method == "POST" && req.path == "/api/settings/update" -> handlePostAlertSettingsUpdate(req, out)
                    req.method == "POST" && req.path == "/api/notifications/clear" -> {
                        onClearNotifications()
                        writeJsonResponse(out, 200, JSONObject().put("ok", true))
                    }
                    req.method == "POST" && req.path == "/api/notifications/read" -> {
                        onMarkNotificationsRead()
                        writeJsonResponse(out, 200, JSONObject().put("ok", true))
                    }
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
        synchronized(stateLock) {
            pruneExpiredLocked(now)
            val existingPending = pendingQueue.values.firstOrNull {
                it.clientIp == req.remoteIp && it.browserLabel == ua && (now - it.requestedAt) < 15_000L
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
                deviceName = devName
            )
            pendingQueue[requestId] = approval
            refreshNextPendingLocked()
            onBrowserApprovalRequested(approval)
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

    private fun handleGetStickers(out: OutputStream) {
        RomanticStickerCatalog.ensureLoaded(context)
        val arr = JSONArray()
        for (stk in RomanticStickerCatalog.allStickers) {
            val urlAr = stk.assetPathAr?.takeIf { it.isNotBlank() }?.let { "/sticker/" + it.removePrefix("stickers/") } ?: ""
            val urlEn = stk.assetPathEn?.takeIf { it.isNotBlank() }?.let { "/sticker/" + it.removePrefix("stickers/") } ?: ""
            arr.put(
                JSONObject()
                    .put("id", stk.id)
                    .put("packId", stk.packId)
                    .put("isAsset", urlAr.isNotEmpty() || urlEn.isNotEmpty())
                    .put("isAnimated", stk.isAnimatedWebp)
                    .put("labelAr", stk.labelAr)
                    .put("labelEn", stk.labelEn)
                    .put("emoji", stk.emoji)
                    .put("urlAr", urlAr)
                    .put("urlEn", urlEn)
            )
        }
        writeJsonResponse(out, 200, JSONObject().put("stickers", arr))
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
                    0L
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
                memsJson.put(
                    JSONObject()
                        .put("id", mem.id)
                        .put("albumName", mem.albumName)
                        .put("caption", mem.caption)
                        .put("dateText", EpochDayUtils.formatEpochDayUtc(mem.storyDateEpochDay))
                        .put("isVideo", isVid)
                        .put("isFavorite", mem.isFavorite)
                        .put("mediaUrl", "/api/media?type=memory&id=${mem.id}")
                )
            }

            val albumsJson = JSONArray()
            for (al in db.albumDao().getAllAlbums()) {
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
                        .put("isOpened", l.isOpened)
                        .put("locked", isLockedScheduled)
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

            val holidaysList = (HolidayCatalog.holidaysForYear(curYear, s.holidayCountries) +
                HolidayCatalog.holidaysForYear(curYear + 1, s.holidayCountries))
                .filter { it.epochDay >= todayEpoch }
                .take(24)
            val holidaysJson = JSONArray()
            for (h in holidaysList) {
                holidaysJson.put(
                    JSONObject()
                        .put("countryCode", h.countryCode)
                        .put("title", if (isAr) h.titleAr else h.titleEn)
                        .put("dateText", EpochDayUtils.formatEpochDayUtc(h.epochDay))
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

            JSONObject()
                .put("isArabic", isAr)
                .put("appTitle", if (isAr) "بيننا" else "Baynana")
                .put("isDaytime", isDaytime)
                .put("partnerOnline", isPartnerOnlineProvider())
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
                        .put("name", formatNameWithNickname(s.myDisplayName, s.myNickname, "Me"))
                        .put("gender", s.myGender)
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
                        .put("condition", s.myWeatherCondition)
                        .put("governorate", EgyptLocationsCatalog.localizeGovernorate(s.myGovernorate, isAr))
                        .put("governorateRaw", s.myGovernorate)
                        .put("city", EgyptLocationsCatalog.localizeCity(s.myGovernorate, s.myCity, isAr))
                        .put("cityRaw", s.myCity)
                        .put("location", myLocLocalized)
                        .put("avatarUrl", if (!s.myAvatarPath.isNullOrBlank()) "/api/media?type=my_avatar" else "")
                )
                .put(
                    "partner",
                    JSONObject()
                        .put("name", formatNameWithNickname(partnerBaseName, partnerNicknameArg, "Partner"))
                        .put("customNickname", s.partnerCustomNickname)
                        .put("gender", s.partnerGender)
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
                        .put("condition", s.partnerWeatherCondition)
                        .put("location", partnerLocLocalized)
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
                        .put("temperatureUnit", s.temperatureUnit)
                )
                .put(
                    "deviceInfo",
                    JSONObject()
                        .put("registeredText", if (s.firstRegisteredAt > 0L) EpochDayUtils.formatDateTime12h(s.firstRegisteredAt, isAr) else "—")
                        .put("lastAccessText", if (s.lastAccessAt > 0L) EpochDayUtils.formatDateTime12h(s.lastAccessAt, isAr) else "—")
                )
                .put("governorates", govJson)
                .put("emojiCategories", emojiCatsJson)
        }
        writeJsonResponse(out, 200, snapshot)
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
            "favorite" -> ids.forEach { onToggleChatFavorite(it) }
            "delete" -> ids.forEach { onDeleteChatLocal(it) }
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
        onAddMemoryFromFile(destFile.absolutePath, isVideo, albumName, caption)
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun handlePostMemoryAction(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val action = json?.optString("action", "").orEmpty()
        val id = json?.optString("id", "").orEmpty()
        if (id.isBlank()) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Missing id"))
            return
        }
        when (action) {
            "favorite" -> onToggleMemoryFavorite(id)
            "delete" -> onDeleteMemory(id)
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
        val id = json?.optString("id", "").orEmpty()
        if (id.isBlank()) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Missing id"))
            return
        }
        onDeleteAlbumById(id)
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
        val id = json?.optString("id", "").orEmpty()
        if (id.isBlank()) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Missing id"))
            return
        }
        when (action) {
            "favorite" -> onToggleNoteFavorite(id)
            "delete" -> onDeleteNote(id)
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
        val stationeryId = json?.optString("stationeryId", "rose")?.ifBlank { "rose" } ?: "rose"
        val delayHours = json?.optInt("delayHours", 0)?.coerceAtLeast(0) ?: 0
        if (title.isBlank() || body.isBlank()) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Title and body required"))
            return
        }
        onSendLoveLetter(title.take(120), body.take(6000), stationeryId, delayHours)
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

    private fun handlePostProfileUpdate(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull() ?: run {
            writeJsonResponse(out, 400, JSONObject().put("error", "Bad JSON"))
            return
        }
        fun optNullable(key: String): String? =
            if (json.has(key) && !json.isNull(key)) json.optString(key).trim() else null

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
        _pendingApproval.value = pendingQueue.values.minByOrNull { it.requestedAt }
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

    private fun writeBytesResponse(out: OutputStream, status: Int, contentType: String, body: ByteArray) {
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
  .badge-circle { width: 78px; height: 78px; border-radius: 24px; overflow: hidden; display: flex; align-items: center; justify-content: center; margin: 0 auto 14px; box-shadow: 0 8px 22px rgba(164,74,92,0.28); }
  .badge-circle img { width: 100%; height: 100%; display: block; }
  .brand-logo { width: 42px; height: 42px; border-radius: 14px; flex-shrink: 0; box-shadow: 0 4px 12px rgba(164,74,92,0.22); }
  .intro-pills { display: flex; gap: 6px; flex-wrap: wrap; justify-content: center; margin: 10px 0 14px; }
  .intro-chip { background: var(--surface-var); color: var(--primary-dark); padding: 4px 10px; border-radius: 999px; font-size: 12px; font-weight: 600; }
  .qr-box { margin: 12px auto; padding: 12px; background: #FFFDFC; border: 1.5px solid var(--border); border-radius: 18px; display: inline-flex; flex-direction: column; align-items: center; gap: 8px; }
  .qr-box img { width: 176px; height: 176px; display: block; border-radius: 8px; }
  h1, h2, h3, h4 { margin: 0 0 8px; color: var(--primary-dark); }
  p { margin: 4px 0 10px; color: var(--muted); line-height: 1.45; }
  .pin-input { width: 100%; max-width: 240px; font-size: 28px; letter-spacing: 8px; text-align: center; padding: 12px; border-radius: 16px; border: 2px solid var(--border); outline: none; margin: 10px auto; display: block; background: var(--bg); color: var(--text); }
  .pin-input:focus { border-color: var(--primary); }
  .btn { background: var(--primary); color: #fff; border: none; border-radius: 14px; padding: 10px 16px; font-size: 14px; font-weight: 700; cursor: pointer; }
  .btn:hover { opacity: 0.9; }
  .btn:disabled { opacity: 0.55; cursor: not-allowed; }
  .btn-outline { background: transparent; color: var(--primary); border: 1.5px solid var(--primary); border-radius: 14px; padding: 8px 13px; font-size: 13px; font-weight: 600; cursor: pointer; }
  .btn-outline:hover { background: var(--surface-var); }
  .btn-sm { padding: 6px 10px; font-size: 12px; border-radius: 10px; }
  .err { color: #EF4444; font-size: 14px; margin-top: 8px; font-weight: 600; }
  .hidden { display: none !important; }
  .shell { max-width: 1040px; margin: 0 auto; padding: 14px; }
  .topbar { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; margin-bottom: 14px; }
  .couple-pill { display: flex; align-items: center; gap: 10px; }
  .avatar { width: 48px; height: 48px; border-radius: 50%; object-fit: cover; border: 2.5px solid var(--primary); background: var(--surface-var); }
  .avatar.partner-ring-online { border: 3px solid var(--online); }
  .avatar.partner-ring-offline { border: 3px solid var(--border); }
  .workspace { display: block; }
  .sidebar-nav { display: none; }
  .tabs { display: flex; gap: 6px; flex-wrap: wrap; margin-bottom: 14px; }
  .tab-btn { background: var(--surface); border: 1px solid var(--border); color: var(--text); padding: 8px 14px; border-radius: 14px; font-weight: 600; cursor: pointer; font-size: 13px; }
  .tab-btn.active { background: var(--primary); color: #fff; border-color: var(--primary); }
  .main-pane { min-width: 0; }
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
  .hero-owner-pill { background: rgba(20,11,14,0.78); color: #fff; border: 1.5px solid rgba(255,255,255,0.45); padding: 6px 12px; border-radius: 999px; font-size: 12px; font-weight: 700; }
  .hero-dl-btn { background: rgba(200,75,110,0.92); color: #fff; border: 1.5px solid rgba(255,255,255,0.65); border-radius: 999px; padding: 6px 12px; font-size: 12px; font-weight: 700; cursor: pointer; }
  .hero-strip { display: flex; gap: 10px; overflow-x: auto; padding-bottom: 6px; }
  .hero-thumb { height: 74px; min-width: 96px; border-radius: 12px; object-fit: cover; cursor: pointer; border: 2px solid transparent; opacity: 0.72; }
  .hero-thumb.active { border-color: var(--primary); opacity: 1; }
  .chip-row { display: flex; gap: 6px; flex-wrap: wrap; align-items: center; }
  .pill { background: var(--surface-var); color: var(--primary-dark); padding: 6px 12px; border-radius: 999px; font-size: 13px; font-weight: 700; display: inline-flex; align-items: center; gap: 6px; }
  .chat-box { max-height: 62vh; min-height: 380px; overflow-y: auto; display: flex; flex-direction: column; gap: 10px; padding: 14px; background: var(--bg); border-radius: 18px; border: 1px solid var(--border); }
  .date-pill { align-self: center; background: var(--surface-var); color: var(--primary-dark); padding: 4px 12px; border-radius: 999px; font-size: 11px; font-weight: 700; margin: 4px 0; }
  .bubble { max-width: 82%; padding: 10px 14px; border-radius: 18px; word-break: break-word; position: relative; transition: outline .12s; }
  .bubble.me { align-self: flex-end; background: var(--me-bubble); }
  .bubble.partner { align-self: flex-start; background: var(--surface); border: 1px solid var(--border); }
  .bubble.selected { outline: 2.5px solid var(--primary); }
  .bubble-meta { display: flex; align-items: center; justify-content: space-between; gap: 8px; font-size: 11px; color: var(--muted); margin-top: 5px; }
  .bubble-actions { display: flex; gap: 4px; margin-top: 6px; flex-wrap: wrap; }
  .chat-form { display: flex; gap: 8px; margin-top: 10px; align-items: center; flex-wrap: wrap; }
  .input-field, select.input-field, textarea.input-field { flex: 1; padding: 10px 13px; border-radius: 14px; border: 1.5px solid var(--border); font-size: 14px; outline: none; background: var(--surface); color: var(--text); min-width: 140px; }
  .input-field:focus { border-color: var(--primary); }
  .mem-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(170px, 1fr)); gap: 12px; }
  .mem-list { display: flex; flex-direction: column; gap: 10px; }
  .mem-card img { width: 100%; height: 155px; object-fit: cover; border-radius: 14px; background: var(--surface-var); cursor: zoom-in; }
  .stack { display: flex; flex-direction: column; gap: 10px; }
  .row-wrap { display: flex; gap: 8px; flex-wrap: wrap; align-items: center; }
  .chat-img { max-width: 240px; border-radius: 12px; margin-top: 6px; display: block; cursor: zoom-in; }
  .chat-sticker-img { width: 132px; height: 132px; object-fit: contain; display: block; border-radius: 14px; }
  .chat-video { max-width: 260px; border-radius: 12px; margin-top: 6px; display: block; }
  .web-sticker-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(84px, 1fr)); gap: 8px; max-height: 250px; overflow-y: auto; }
  .web-sticker-tile { background: var(--surface); border: 1px solid var(--border); border-radius: 14px; padding: 6px; cursor: pointer; display: flex; flex-direction: column; align-items: center; gap: 4px; text-align: center; }
  .web-sticker-tile:hover { background: var(--surface-var); border-color: var(--primary); }
  .web-sticker-tile img { width: 64px; height: 64px; object-fit: contain; display: block; }
  .web-sticker-tile span { font-size: 11px; color: var(--text); max-width: 100%; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .split-2col { display: block; }
  .split-2col > * + * { margin-top: 14px; }
  .home-desktop-dock { display: none; margin-top: 16px; }
  .lightbox { position: fixed; inset: 0; background: rgba(12, 8, 12, 0.96); display: flex; align-items: center; justify-content: center; padding: 16px; z-index: 999; overflow: hidden; }
  .lightbox-stage { position: relative; width: 100%; height: 100%; display: flex; align-items: center; justify-content: center; }
  .lightbox img { max-width: 96vw; max-height: 86vh; width: auto; height: auto; border-radius: 14px; object-fit: contain; transition: transform .18s ease; cursor: zoom-in; }
  .lightbox-close { position: fixed; top: 18px; inset-inline-end: 22px; background: var(--primary); color: #fff; border: 1.5px solid rgba(255,255,255,0.6); border-radius: 999px; width: 44px; height: 44px; font-size: 20px; font-weight: 700; cursor: pointer; z-index: 1001; }
  .lightbox-zoom-bar { position: fixed; top: 18px; inset-inline-start: 22px; display: flex; gap: 8px; z-index: 1001; }
  .lightbox-zoom-btn { background: rgba(255,255,255,0.16); color: #fff; border: 1.5px solid rgba(255,255,255,0.45); border-radius: 999px; width: 40px; height: 40px; font-size: 18px; font-weight: 700; cursor: pointer; }
  .lightbox-nav { position: fixed; top: 50%; transform: translateY(-50%); background: rgba(255,255,255,0.16); color: #fff; border: 1.5px solid rgba(255,255,255,0.45); border-radius: 999px; width: 52px; height: 52px; font-size: 28px; font-weight: 700; cursor: pointer; display: flex; align-items: center; justify-content: center; z-index: 1001; }
  .lightbox-nav:hover { background: var(--primary); }
  .lightbox-prev { left: 18px; }
  .lightbox-next { right: 18px; }
  .lightbox-bottom-bar { position: fixed; bottom: 20px; left: 50%; transform: translateX(-50%); display: flex; align-items: center; gap: 12px; z-index: 1001; flex-wrap: wrap; justify-content: center; }
  .lightbox-owner-pill { background: rgba(255,255,255,0.16); color: #fff; border: 1.5px solid rgba(255,255,255,0.45); padding: 8px 16px; border-radius: 999px; font-size: 13px; font-weight: 700; min-height: 40px; display: inline-flex; align-items: center; }
  .lightbox-dl-btn { background: rgba(200,75,110,0.9); color: #fff; border: 1.5px solid rgba(255,255,255,0.55); padding: 8px 16px; border-radius: 999px; font-size: 13px; font-weight: 700; min-height: 40px; cursor: pointer; display: inline-flex; align-items: center; gap: 6px; }
  .lightbox-counter { background: rgba(255,255,255,0.16); color: #fff; padding: 8px 14px; border-radius: 999px; font-size: 13px; font-weight: 700; min-height: 40px; display: inline-flex; align-items: center; }
  .lightbox.hud-hidden .lightbox-hud { opacity: 0; pointer-events: none; transition: opacity .18s ease; }
  .lightbox .lightbox-hud { transition: opacity .18s ease; }
  .heart-toast { position: fixed; bottom: 26px; left: 50%; transform: translateX(-50%); background: var(--primary); color: #fff; padding: 12px 22px; border-radius: 999px; font-weight: 700; z-index: 998; box-shadow: 0 8px 24px rgba(0,0,0,0.22); }
  .emoji-drawer { margin-top: 10px; padding: 12px; background: var(--bg); border: 1.5px solid var(--border); border-radius: 18px; }
  .emoji-cats { display: flex; gap: 6px; flex-wrap: wrap; margin-bottom: 8px; }
  .emoji-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(36px, 1fr)); gap: 4px; max-height: 190px; overflow-y: auto; }
  .emoji-cell { background: var(--surface); border: 1px solid var(--border); border-radius: 10px; font-size: 20px; padding: 4px; cursor: pointer; text-align: center; }
  .emoji-cell:hover { background: var(--surface-var); }
  .toggle-row { display: flex; align-items: center; justify-content: space-between; gap: 10px; padding: 8px 0; border-bottom: 1px solid var(--border); font-size: 14px; }

  /* Computer / Desktop Mode (وضع الكمبيوتر) */
  body.desktop-mode { overflow-x: auto; }
  body.desktop-mode .shell { max-width: 1480px; min-width: 980px; padding: 20px 26px; }
  body.desktop-mode .topbar { margin-bottom: 18px; }
  body.desktop-mode .tabs { display: none; }
  body.desktop-mode .workspace { display: grid; grid-template-columns: 256px minmax(0, 1fr); gap: 18px; align-items: start; }
  body.desktop-mode .sidebar-nav { display: flex; flex-direction: column; gap: 8px; position: sticky; top: 18px; }
  body.desktop-mode .side-btn { width: 100%; text-align: start; background: var(--surface); border: 1px solid var(--border); color: var(--text); padding: 12px 16px; border-radius: 16px; font-size: 15px; font-weight: 700; cursor: pointer; display: flex; align-items: center; justify-content: space-between; }
  body.desktop-mode .side-btn:hover { background: var(--surface-var); }
  body.desktop-mode .side-btn.active { background: var(--primary); color: #fff; border-color: var(--primary); }
  body.desktop-mode .chat-box { max-height: calc(100vh - 280px); min-height: 480px; }
  body.desktop-mode .mem-grid { grid-template-columns: repeat(auto-fill, minmax(210px, 1fr)); gap: 16px; }
  body.desktop-mode .mem-card img { height: 185px; }
  body.desktop-mode .split-2col { display: grid; grid-template-columns: 350px minmax(0, 1fr); gap: 18px; align-items: start; }
  body.desktop-mode .split-2col > * + * { margin-top: 0; }
  body.desktop-mode .home-desktop-dock { display: grid; grid-template-columns: minmax(0, 1.35fr) minmax(290px, 0.9fr); gap: 16px; }
</style>
</head>
<body>
<div id="authScreen" class="center-wrap">
  <div class="card auth-card">
    <div class="badge-circle"><img src="/logo.svg" alt="Baynana Logo"></div>
    <h1 id="authTitle">بيننا — المتصفح</h1>
    <div id="authIntroPills" class="intro-pills">
      <span class="intro-chip" id="introChip1">💬 شات مشفر</span>
      <span class="intro-chip" id="introChip2">📸 ذكريات مشتركة</span>
      <span class="intro-chip" id="introChip3">📅 تقويم وجوابات</span>
    </div>
    <p id="authSubtitle">جاري إرسال طلب تأكيد لموبايلك...</p>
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

<div id="appScreen" class="shell hidden">
  <div class="card topbar">
    <div class="couple-pill">
      <img src="/logo.svg" class="brand-logo" alt="Baynana Logo">
      <img id="myAvatar" class="avatar hidden" alt="">
      <img id="partnerAvatar" class="avatar partner-ring-offline hidden" alt="">
      <div>
        <div id="coupleNames" style="font-weight:700;font-size:17px;"></div>
        <div id="onlineStatus" style="font-size:13px;color:var(--muted);"></div>
      </div>
    </div>
    <div class="row-wrap">
      <button id="homePhotosTopBtn" class="btn-outline" type="button">🖼️ صور الشاشة الرئيسية</button>
      <button id="layoutToggleBtn" class="btn-outline" type="button">🖥️ وضع الكمبيوتر</button>
      <button id="pulseBtn" class="btn" type="button">💖 بحبك موت</button>
      <button id="notifTopBtn" class="btn-outline" type="button">🔔 الإشعارات (<span id="notifBadge">0</span>)</button>
    </div>
  </div>

  <div class="tabs">
    <button class="tab-btn active" data-tab="home" id="tabBtnHome" type="button">الرئيسية</button>
    <button class="tab-btn" data-tab="chat" id="tabBtnChat" type="button">الشات</button>
    <button class="tab-btn" data-tab="calls" id="tabBtnCalls" type="button">سجل المكالمات</button>
    <button class="tab-btn" data-tab="memories" id="tabBtnMemories" type="button">الذكريات والألبومات</button>
    <button class="tab-btn" data-tab="notes" id="tabBtnNotes" type="button">الملاحظات</button>
    <button class="tab-btn" data-tab="calendar" id="tabBtnCalendar" type="button">التقويم</button>
    <button class="tab-btn" data-tab="letters" id="tabBtnLetters" type="button">جوابات الحب</button>
    <button class="tab-btn" data-tab="profile" id="tabBtnProfile" type="button">حسابي</button>
  </div>

  <div class="workspace">
    <aside class="card sidebar-nav" id="desktopSidebar">
      <div style="font-weight:700;font-size:14px;color:var(--primary-dark);padding:4px 6px;" id="sideHeading">القائمة</div>
      <button class="side-btn active" data-tab="home" id="sideBtnHome" type="button"><span>🏠 الرئيسية</span></button>
      <button class="side-btn" data-tab="chat" id="sideBtnChat" type="button"><span>💬 الشات</span></button>
      <button class="side-btn" data-tab="calls" id="sideBtnCalls" type="button"><span>📞 سجل المكالمات</span></button>
      <button class="side-btn" data-tab="memories" id="sideBtnMemories" type="button"><span>📸 الذكريات والألبومات</span></button>
      <button class="side-btn" data-tab="notes" id="sideBtnNotes" type="button"><span>📝 الملاحظات</span></button>
      <button class="side-btn" data-tab="calendar" id="sideBtnCalendar" type="button"><span>📅 التقويم</span></button>
      <button class="side-btn" data-tab="letters" id="sideBtnLetters" type="button"><span>💌 جوابات الحب</span></button>
      <button class="side-btn" data-tab="profile" id="sideBtnProfile" type="button"><span>👤 حسابي والإعدادات</span></button>
    </aside>

    <main class="main-pane">
      <div id="tabHome" class="stack">
        <div id="homeCoversBox" class="card">
          <div class="row-wrap" style="justify-content:space-between;">
            <h3 id="homeCoversHeading">🖼️ صور الشاشة الرئيسية</h3>
            <button id="homePhotosFullBtn" class="btn btn-sm" type="button">⛶ عرض الصور كاملة</button>
          </div>
          <div id="homeCoverStage" class="hero-stage hidden" dir="ltr">
            <button id="homeCoverPrevBtn" class="hero-nav-btn hero-nav-prev" type="button" aria-label="Previous">‹</button>
            <img id="homeCoverMainImg" class="hero-main-img" alt="">
            <button id="homeCoverNextBtn" class="hero-nav-btn hero-nav-next" type="button" aria-label="Next">›</button>
            <div id="homeCoverCounter" class="hero-counter">1 / 1</div>
            <div class="hero-owner-bar">
              <span id="homeCoverOwnerBadge" class="hero-owner-pill hidden"></span>
              <button id="homeCoverDownloadBtn" class="hero-dl-btn hidden" type="button">⬇️ تحميل</button>
            </div>
          </div>
          <div id="homeCoversStrip" class="hero-strip"></div>
          <p id="homeCoversEmptyNote" class="hidden" style="margin:6px 0 0;">الشاشة الرئيسية مشتركة بينكما — ارفع صور الغلاف من التطبيق لتظهر هنا كاملة.</p>
        </div>
        <div id="homeCardsGrid" class="grid3"></div>
        <div class="card">
          <div class="row-wrap" style="justify-content:space-between;">
            <div class="chip-row">
              <button class="btn-outline btn-sm mood-pick" data-mood="happy" type="button">😊 مبسوط</button>
              <button class="btn-outline btn-sm mood-pick" data-mood="loving" type="button">🥰 بحبك</button>
              <button class="btn-outline btn-sm mood-pick" data-mood="sleepy" type="button">😴 نعسان</button>
            </div>
            <form id="quickStatusForm" class="row-wrap" style="flex:1;min-width:220px;">
              <button id="quickStatusEmojiBtn" class="btn-outline btn-sm" type="button" title="إيموجي الحالة" style="font-size:18px;min-width:44px;">✨</button>
              <input id="quickStatusInput" class="input-field" placeholder="اكتب حالتك الحالية...">
              <button type="submit" class="btn btn-sm" id="quickStatusSaveBtn">تحديث الحالة</button>
            </form>
          </div>
          <div id="webEmojiDrawer" class="emoji-drawer hidden">
            <div id="webEmojiCats" class="emoji-cats"></div>
            <div id="webEmojiGrid" class="emoji-grid"></div>
          </div>
        </div>
        <div id="homeNotifCard" class="card hidden">
          <div class="row-wrap" style="justify-content:space-between;">
            <h3 id="homeNotifHeading">الإشعارات</h3>
            <button id="clearNotifBtn" class="btn-outline btn-sm" type="button">مسح الكل</button>
          </div>
          <div id="homeNotifList" class="stack"></div>
        </div>
        <div id="homeDesktopDock" class="home-desktop-dock">
          <div class="card">
            <h3 id="dockChatTitle">الشات السريع</h3>
            <div id="dockChatPreview" class="chat-box" style="min-height:220px;max-height:260px;"></div>
            <form id="dockChatForm" class="chat-form">
              <input id="dockChatInput" class="input-field" placeholder="اكتب رسالة للشريك...">
              <button type="submit" class="btn" id="dockSendBtn">إرسال</button>
            </form>
          </div>
          <div class="card">
            <h3 id="dockEventsTitle">المواعيد والملاحظات</h3>
            <div id="dockEventsList" class="stack"></div>
          </div>
        </div>
      </div>

      <div id="tabChat" class="card hidden">
        <div class="row-wrap" style="margin-bottom:10px;">
          <input id="chatSearchInput" class="input-field" placeholder="ابحث في الرسايل...">
          <button id="chatFavOnlyBtn" class="btn-outline btn-sm" type="button">★ المفضلة فقط</button>
          <button id="chatSelectModeBtn" class="btn-outline btn-sm" type="button">☑️ تحديد الرسائل</button>
        </div>
        <div id="chatSelectionBar" class="row-wrap card hidden" style="padding:10px 12px;margin-bottom:10px;background:var(--surface-var);">
          <span id="chatSelectedCount" style="font-weight:700;font-size:13px;">0 محدد</span>
          <button id="chatSelectAllBtn" class="btn-outline btn-sm" type="button">تحديد الكل</button>
          <button id="chatCopySelectedBtn" class="btn-outline btn-sm" type="button">نسخ</button>
          <button id="chatReplySelectedBtn" class="btn-outline btn-sm" type="button">رد</button>
          <button id="chatDeleteMeSelectedBtn" class="btn-outline btn-sm" type="button">مسح من عندي</button>
          <button id="chatRecallBothSelectedBtn" class="btn-outline btn-sm" type="button">مسح من عند الطرفين</button>
          <button id="chatCancelSelectBtn" class="btn-outline btn-sm" type="button">إلغاء</button>
        </div>
        <div id="chatMessages" class="chat-box"></div>
        <div id="chatEditBar" class="row-wrap card hidden" style="padding:10px 12px;margin-top:8px;background:var(--surface-var);">
          <input id="chatEditInput" class="input-field" placeholder="تعديل الرسالة...">
          <button id="chatEditSaveBtn" class="btn btn-sm" type="button">حفظ</button>
          <button id="chatEditCancelBtn" class="btn-outline btn-sm" type="button">إلغاء</button>
        </div>
        <div id="chatReplyBanner" class="pill hidden" style="margin-top:8px;">
          <span id="chatReplyText"></span>
          <button id="chatCancelReplyBtn" class="btn-outline btn-sm" type="button">✕</button>
        </div>
        <div class="chip-row" style="margin-top:8px;">
          <button class="btn-outline btn-sm sticker-btn" data-sticker="stk_love_you" data-txt="بحبك موت 💖" type="button">💖 بحبك موت</button>
          <button class="btn-outline btn-sm sticker-btn" data-sticker="stk_hug" data-txt="حضن كبير 🫂" type="button">🫂 حضن</button>
          <button class="btn-outline btn-sm sticker-btn" data-sticker="stk_miss_you" data-txt="بتوحشني 🥺" type="button">🥺 بتوحشني</button>
          <button class="btn-outline btn-sm sticker-btn" data-sticker="stk_kiss" data-txt="بوسة 😘" type="button">😘 بوسة</button>
          <button class="btn-outline btn-sm sticker-btn" data-sticker="stk_coffee" data-txt="يلا نشرب قهوة ☕" type="button">☕ قهوة سوا</button>
          <button id="webStickerToggleBtn" class="btn-outline btn-sm" type="button">🎨 الملصقات (120+)</button>
          <input id="chatFileInput" type="file" accept="image/*,video/*,audio/*,*/*" class="hidden">
          <button id="chatAttachBtn" class="btn-outline btn-sm" type="button">📎 إرفاق صورة / فيديو / ملف</button>
        </div>
        <div id="webStickerDrawer" class="emoji-drawer hidden">
          <div id="webStickerFilterRow" class="emoji-cats"></div>
          <div id="webStickerGrid" class="web-sticker-grid"></div>
        </div>
        <form id="chatForm" class="chat-form">
          <input id="chatInput" class="input-field" placeholder="اكتب رسالة للشريك...">
          <button type="submit" class="btn" id="sendChatBtn">إرسال</button>
        </form>
      </div>

      <div id="tabCalls" class="card hidden">
        <div class="row-wrap" style="justify-content:space-between;margin-bottom:10px;">
          <h3 id="callsHeading" style="margin:0;">📞 سجل المكالمات</h3>
          <div class="row-wrap">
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
            <button id="memSubStoryBtn" class="btn btn-sm" type="button">القصة</button>
            <button id="memSubAlbumsBtn" class="btn-outline btn-sm" type="button">الألبومات</button>
            <button id="memViewModeBtn" class="btn-outline btn-sm" type="button">شبكة / قائمة</button>
          </div>
          <form id="memUploadForm" class="row-wrap">
            <input id="memFileInput" type="file" accept="image/*,video/*" class="hidden">
            <input id="memCaptionInput" class="input-field" placeholder="تعليق على الصورة أو الفيديو..." style="max-width:210px;">
            <input id="memAlbumInput" class="input-field" placeholder="اسم الألبوم (اختياري)" style="max-width:160px;">
            <button id="memPickFileBtn" class="btn" type="button">📸 إضافة صورة / فيديو</button>
          </form>
        </div>
        <div id="memAlbumCreateBar" class="card hidden">
          <form id="albumCreateForm" class="row-wrap">
            <input id="newAlbumNameInput" class="input-field" placeholder="اسم الألبوم الجديد...">
            <button type="submit" class="btn" id="createAlbumWebBtn">إنشاء ألبوم</button>
          </form>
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
          <div id="notesList" class="stack"></div>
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
              <input id="calDate" class="input-field" type="date">
              <input id="calTime" class="input-field" type="time" value="18:00">
            </div>
            <input id="calNotes" class="input-field" placeholder="تفاصيل إضافية...">
            <div class="row-wrap" style="font-size:13px;">
              <label><input id="calShowHomeCheck" type="checkbox" checked> تثبيت في الرئيسية</label>
              <label><input id="calRepeatCheck" type="checkbox"> يتكرر سنوياً</label>
            </div>
            <button type="submit" class="btn" id="saveCalBtn">إضافة للتقويم</button>
          </form>
          <div id="calendarRightCol" class="stack">
            <div class="card">
              <h4 id="calHolidayHeading">🎉 الأعياد الرسمية</h4>
              <div id="calHolidayChips" class="chip-row" style="margin-bottom:8px;"></div>
              <div id="calHolidayList" class="stack"></div>
            </div>
            <div id="calendarList" class="stack"></div>
          </div>
        </div>
      </div>

      <div id="tabLetters" class="stack hidden">
        <div class="card">
          <h3 id="composeLetterHeading">اكتب جواب حب جديد 💌</h3>
          <form id="letterForm" class="stack">
            <input id="letterTitleInput" class="input-field" placeholder="عنوان الجواب...">
            <textarea id="letterBodyInput" class="input-field" rows="3" placeholder="اكتب كلامك من قلبك..."></textarea>
            <div class="row-wrap">
              <select id="letterStationerySelect" class="input-field">
                <option value="rose">ورق وردي دافئ</option>
                <option value="cream">ورق كريمي كلاسيك</option>
                <option value="starlight">ليلة نجوم</option>
                <option value="mint">نعناع هادي</option>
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
        <div class="card">
          <h3 id="profileHeading">حسابي والإعدادات</h3>
          <form id="profileForm" class="stack">
            <div class="grid2">
              <input id="profNameInput" class="input-field" placeholder="اسمك">
              <input id="profNickInput" class="input-field" placeholder="اسم الدلع (اختياري)">
            </div>
            <div class="grid2">
              <select id="profGenderSelect" class="input-field">
                <option value="">الجنس: غير محدد</option>
                <option value="MALE">ذكر</option>
                <option value="FEMALE">أنثى</option>
              </select>
              <input id="profPartnerNickInput" class="input-field" placeholder="اسم دلع شريكك (يظهر لك)">
            </div>
            <div class="grid2">
              <select id="profGovSelect" class="input-field"></select>
              <select id="profCitySelect" class="input-field"></select>
            </div>
            <div class="grid2">
              <select id="profThemeSelect" class="input-field">
                <option value="AUTO">الثيم: تلقائي</option>
                <option value="LIGHT">الثيم: نهاري هادئ</option>
                <option value="DARK">الثيم: ليلي مريح</option>
                <option value="BURGUNDY">الثيم: عنابي رومانسي</option>
              </select>
              <select id="profLangSelect" class="input-field">
                <option value="AR_EG">اللغة: العامية المصرية</option>
                <option value="EN">Language: English</option>
              </select>
            </div>
            <button type="submit" class="btn" id="saveProfileWebBtn">حفظ ومزامنة</button>
          </form>
        </div>
        <div class="card">
          <h3 id="alertSettingsHeading">🔔 إعدادات التنبيهات والطقس</h3>
          <div class="stack">
            <div class="row-wrap">
              <label for="setTempUnitSelect" id="setTempUnitLbl" style="font-weight:600;">وحدة الحرارة:</label>
              <select id="setTempUnitSelect" class="input-field" style="max-width:180px;">
                <option value="C">°C مئوية</option>
                <option value="F">°F فهرنهايت</option>
              </select>
            </div>
            <label class="toggle-row"><span id="setNotifyChatLbl">تنبيهات رسائل الشات</span><input id="setNotifyChat" type="checkbox"></label>
            <label class="toggle-row"><span id="setNotifyCallsLbl">تنبيهات المكالمات</span><input id="setNotifyCalls" type="checkbox"></label>
            <label class="toggle-row"><span id="setNotifyCalLbl">تذكيرات التقويم والمناسبات</span><input id="setNotifyCal" type="checkbox"></label>
            <label class="toggle-row"><span id="setNotifyHeartLbl">تنبيهات نبضة القلب (بحبك موت)</span><input id="setNotifyHeart" type="checkbox"></label>
            <label class="toggle-row"><span id="setLoginAlertLbl">تنبيه عند تسجيل دخول متصفح جديد</span><input id="setLoginAlert" type="checkbox"></label>
            <label class="toggle-row"><span id="setPreviewDayNotifLbl">إظهار عداد الأيام في إشعار الخلفية</span><input id="setPreviewDayNotif" type="checkbox"></label>
            <button type="button" class="btn" id="saveAlertSettingsBtn">حفظ إعدادات التنبيهات</button>
          </div>
        </div>
        <div class="card" id="deviceInfoCard">
          <h3 id="deviceInfoHeading">📱 معلومات الجهاز والجلسة</h3>
          <p id="deviceInfoRegistered"></p>
          <p id="deviceInfoLastAccess"></p>
          <p id="deviceInfoSessions"></p>
        </div>
      </div>
    </main>
  </div>
</div>

<div id="lightbox" class="lightbox hidden" dir="ltr">
  <div class="lightbox-zoom-bar lightbox-hud">
    <button id="lightboxZoomOutBtn" class="lightbox-zoom-btn" type="button" aria-label="Zoom out">−</button>
    <button id="lightboxZoomInBtn" class="lightbox-zoom-btn" type="button" aria-label="Zoom in">+</button>
  </div>
  <button id="lightboxClose" class="lightbox-close lightbox-hud" type="button" aria-label="Close">✕</button>
  <button id="lightboxPrevBtn" class="lightbox-nav lightbox-prev lightbox-hud hidden" type="button" aria-label="Previous">‹</button>
  <div class="lightbox-stage">
    <img id="lightboxImg" alt="">
  </div>
  <button id="lightboxNextBtn" class="lightbox-nav lightbox-next lightbox-hud hidden" type="button" aria-label="Next">›</button>
  <div class="lightbox-bottom-bar lightbox-hud">
    <span id="lightboxOwnerBadge" class="lightbox-owner-pill hidden"></span>
    <button id="lightboxDownloadBtn" class="lightbox-dl-btn hidden" type="button">⬇️ تحميل</button>
    <div id="lightboxCounter" class="lightbox-counter hidden">1 / 1</div>
  </div>
</div>

<div id="heartToast" class="heart-toast hidden"></div>

<script>
(() => {
  const STORAGE_TOKEN_KEY = 'baynana_web_token';
  let requestId = null;
  let sessionToken = null;
  let pollTimer = null;
  let stateTimer = null;
  let activeTab = 'home';
  let memSubTab = 'story';
  let memGrid = true;
  let chatFavOnly = false;
  let selectMode = false;
  const selectedMsgIds = new Set();
  const selectedCallIds = new Set();
  let replyToMsg = null;
  let editingChatMsgId = null;
  let lastSnapshot = null;
  let editingNoteId = null;
  let homeCoverIdx = 0;
  let lightboxGallery = [];
  let lightboxIndex = 0;
  let lightboxZoom = 1;
  let lightboxHudHidden = false;
  let selectedStatusEmoji = '';
  let activeEmojiCategoryId = '';
  let requireAppPin = false;
  const blobCache = new Map();
  let isArabic = ${if (arabicDefault) "true" else "false"};
  let isDesktopMode = window.innerWidth >= 900;
  let activeThemeVariant = 'light';
  let webStickersCache = [];
  let activeStickerFilter = 'all';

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
  const layoutToggleBtn = document.getElementById('layoutToggleBtn');
  const lightbox = document.getElementById('lightbox');
  const lightboxImg = document.getElementById('lightboxImg');
  const lightboxPrevBtn = document.getElementById('lightboxPrevBtn');
  const lightboxNextBtn = document.getElementById('lightboxNextBtn');
  const lightboxCounter = document.getElementById('lightboxCounter');
  const lightboxOwnerBadge = document.getElementById('lightboxOwnerBadge');
  const lightboxDownloadBtn = document.getElementById('lightboxDownloadBtn');
  const heartToast = document.getElementById('heartToast');
  const webEmojiDrawer = document.getElementById('webEmojiDrawer');
  const quickStatusEmojiBtn = document.getElementById('quickStatusEmojiBtn');

  function showToast(msg) {
    heartToast.textContent = msg;
    heartToast.classList.remove('hidden');
    setTimeout(() => heartToast.classList.add('hidden'), 2600);
  }

  function applyLayoutMode() {
    document.body.classList.toggle('desktop-mode', isDesktopMode);
    layoutToggleBtn.textContent = isDesktopMode
      ? (isArabic ? '📱 وضع الموبايل' : '📱 Mobile View')
      : (isArabic ? '🖥️ وضع الكمبيوتر' : '🖥️ Computer Mode');
  }

  function applyTheme(themeMode) {
    const prefersDark = window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches;
    const isBurgundy = themeMode === 'BURGUNDY';
    const useDark = themeMode === 'DARK' || (themeMode === 'AUTO' && prefersDark);
    document.body.classList.toggle('theme-burgundy', isBurgundy);
    document.body.classList.toggle('theme-dark', !isBurgundy && useDark);
    activeThemeVariant = isBurgundy ? 'burgundy' : (useDark ? 'dark' : 'light');
  }

  function setLabels(ar) {
    isArabic = !!ar;
    document.title = ar ? 'بيننا' : 'Baynana';
    document.documentElement.lang = ar ? 'ar' : 'en';
    document.documentElement.dir = ar ? 'rtl' : 'ltr';
    document.getElementById('authTitle').textContent = ar ? 'بيننا — المتصفح' : 'Baynana — Web';
    document.getElementById('introChip1').textContent = ar ? '💬 شات مشفر' : '💬 Encrypted Chat';
    document.getElementById('introChip2').textContent = ar ? '📸 ذكريات مشتركة' : '📸 Shared Memories';
    document.getElementById('introChip3').textContent = ar ? '📅 تقويم وجوابات' : '📅 Calendar & Letters';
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
      : 'This Home screen is shared — add cover photos from the app to browse them here in full view.';
    document.getElementById('calHolidayHeading').textContent = ar ? '🎉 الأعياد الرسمية (حتى دولتين)' : '🎉 Official Holidays (up to 2)';
    document.getElementById('tabBtnHome').textContent = ar ? 'الرئيسية' : 'Home';
    document.getElementById('tabBtnChat').textContent = ar ? 'الشات' : 'Chat';
    document.getElementById('tabBtnCalls').textContent = ar ? 'سجل المكالمات' : 'Call Logs';
    document.getElementById('tabBtnMemories').textContent = ar ? 'الذكريات والألبومات' : 'Memories';
    document.getElementById('tabBtnNotes').textContent = ar ? 'الملاحظات' : 'Notes';
    document.getElementById('tabBtnCalendar').textContent = ar ? 'التقويم' : 'Calendar';
    document.getElementById('tabBtnLetters').textContent = ar ? 'جوابات الحب' : 'Love Letters';
    document.getElementById('tabBtnProfile').textContent = ar ? 'حسابي' : 'My Account';
    document.getElementById('sideBtnHome').firstElementChild.textContent = ar ? '🏠 الرئيسية' : '🏠 Home';
    document.getElementById('sideBtnChat').firstElementChild.textContent = ar ? '💬 الشات' : '💬 Chat';
    document.getElementById('sideBtnCalls').firstElementChild.textContent = ar ? '📞 سجل المكالمات' : '📞 Call Logs';
    document.getElementById('sideBtnMemories').firstElementChild.textContent = ar ? '📸 الذكريات والألبومات' : '📸 Memories';
    document.getElementById('sideBtnNotes').firstElementChild.textContent = ar ? '📝 الملاحظات' : '📝 Notes';
    document.getElementById('sideBtnCalendar').firstElementChild.textContent = ar ? '📅 التقويم' : '📅 Calendar';
    document.getElementById('sideBtnLetters').firstElementChild.textContent = ar ? '💌 جوابات الحب' : '💌 Love Letters';
    document.getElementById('sideBtnProfile').firstElementChild.textContent = ar ? '👤 حسابي والإعدادات' : '👤 My Account';
    document.getElementById('callsHeading').textContent = ar ? '📞 سجل المكالمات' : '📞 Call Logs';
    document.getElementById('callsSelectAllBtn').textContent = ar ? 'تحديد الكل' : 'Select All';
    document.getElementById('callsDeleteSelectedBtn').textContent = ar ? '🗑️ حذف المحدد' : '🗑️ Delete Selected';
    document.getElementById('callsEmptyNote').textContent = ar ? 'مفيش مكالمات مسجلة لسه' : 'No call history yet';
    document.getElementById('homeCoverDownloadBtn').textContent = ar ? '⬇️ تحميل' : '⬇️ Save';
    document.getElementById('lightboxDownloadBtn').textContent = ar ? '⬇️ تحميل' : '⬇️ Save';
    document.getElementById('chatEditSaveBtn').textContent = ar ? 'حفظ' : 'Save';
    document.getElementById('chatEditCancelBtn').textContent = ar ? 'إلغاء' : 'Cancel';
    document.getElementById('sideHeading').textContent = ar ? 'وضع الكمبيوتر' : 'Desktop Workspace';
    document.getElementById('dockChatTitle').textContent = ar ? 'الشات السريع' : 'Quick Chat';
    document.getElementById('dockEventsTitle').textContent = ar ? 'آخر المواعيد والملاحظات' : 'Upcoming & Notes';
    document.getElementById('pulseBtn').textContent = ar ? '💖 بحبك موت' : '💖 Love You Lots';
    document.getElementById('chatInput').placeholder = ar ? 'اكتب رسالة للشريك...' : 'Write a message to your partner...';
    document.getElementById('dockChatInput').placeholder = ar ? 'اكتب رسالة للشريك...' : 'Write a message to your partner...';
    document.getElementById('sendChatBtn').textContent = ar ? 'إرسال' : 'Send';
    document.getElementById('dockSendBtn').textContent = ar ? 'إرسال' : 'Send';
    document.getElementById('webStickerToggleBtn').textContent = ar ? '🎨 الملصقات (120+)' : '🎨 Stickers (120+)';
    document.getElementById('chatAttachBtn').textContent = ar ? '📎 إرفاق صورة / فيديو / ملف' : '📎 Attach photo / video / file';
    document.getElementById('chatSelectModeBtn').textContent = ar ? '☑️ تحديد الرسائل' : '☑️ Select';
    document.getElementById('chatSelectAllBtn').textContent = ar ? 'تحديد الكل' : 'Select All';
    document.getElementById('chatCopySelectedBtn').textContent = ar ? 'نسخ' : 'Copy';
    document.getElementById('chatReplySelectedBtn').textContent = ar ? 'رد' : 'Reply';
    document.getElementById('chatDeleteMeSelectedBtn').textContent = ar ? 'مسح من عندي' : 'Delete for me';
    document.getElementById('chatRecallBothSelectedBtn').textContent = ar ? 'مسح من عند الطرفين' : 'Recall for both';
    document.getElementById('chatCancelSelectBtn').textContent = ar ? 'إلغاء' : 'Cancel';
    document.getElementById('memSubStoryBtn').textContent = ar ? 'القصة' : 'Story';
    document.getElementById('memSubAlbumsBtn').textContent = ar ? 'الألبومات' : 'Albums';
    document.getElementById('memViewModeBtn').textContent = memGrid ? (ar ? 'عرض قائمة' : 'List View') : (ar ? 'عرض شبكة' : 'Grid View');
    document.getElementById('memPickFileBtn').textContent = ar ? '📸 إضافة صورة / فيديو' : '📸 Add Photo / Video';
    document.getElementById('noteTitle').placeholder = ar ? 'عنوان الملاحظة' : 'Note title';
    document.getElementById('noteContent').placeholder = ar ? 'اكتب ملاحظتك هنا...' : 'Write your note...';
    document.getElementById('saveNoteBtn').textContent = editingNoteId
      ? (ar ? 'تحديث الملاحظة' : 'Update Note')
      : (ar ? 'حفظ ومشاركة' : 'Save & Share');
    document.getElementById('calTitle').placeholder = ar ? 'عنوان الموعد أو اليوم المميز' : 'Title';
    document.getElementById('calNotes').placeholder = ar ? 'تفاصيل إضافية...' : 'Details...';
    document.getElementById('saveCalBtn').textContent = ar ? 'إضافة للتقويم' : 'Add to Calendar';
    document.getElementById('composeLetterHeading').textContent = ar ? 'اكتب جواب حب جديد 💌' : 'Write a Love Letter 💌';
    document.getElementById('sendLetterWebBtn').textContent = ar ? 'إرسال الجواب' : 'Send Love Letter';
    document.getElementById('profileHeading').textContent = ar ? 'حسابي والإعدادات' : 'Profile & Settings';
    const themeOpts = document.getElementById('profThemeSelect').options;
    if (themeOpts.length >= 4) {
      themeOpts[0].textContent = ar ? 'الثيم: تلقائي' : 'Theme: Auto';
      themeOpts[1].textContent = ar ? 'الثيم: نهاري هادئ' : 'Theme: Light';
      themeOpts[2].textContent = ar ? 'الثيم: ليلي مريح' : 'Theme: Dark';
      themeOpts[3].textContent = ar ? 'الثيم: عنابي رومانسي' : 'Theme: Burgundy';
    }
    document.getElementById('profPartnerNickInput').placeholder = ar ? 'اسم دلع شريكك (يظهر لك)' : 'Partner nickname (optional)';
    document.getElementById('saveProfileWebBtn').textContent = ar ? 'حفظ ومزامنة' : 'Save & Sync';
    document.getElementById('alertSettingsHeading').textContent = ar ? '🔔 إعدادات التنبيهات والطقس' : '🔔 Alert & Weather Settings';
    document.getElementById('setTempUnitLbl').textContent = ar ? 'وحدة الحرارة:' : 'Temperature Unit:';
    document.getElementById('setNotifyChatLbl').textContent = ar ? 'تنبيهات رسائل الشات' : 'Chat message alerts';
    document.getElementById('setNotifyCallsLbl').textContent = ar ? 'تنبيهات المكالمات' : 'Call alerts';
    document.getElementById('setNotifyCalLbl').textContent = ar ? 'تذكيرات التقويم والمناسبات' : 'Calendar reminders';
    document.getElementById('setNotifyHeartLbl').textContent = ar ? 'تنبيهات نبضة القلب (بحبك موت)' : 'Heart pulse alerts';
    document.getElementById('setLoginAlertLbl').textContent = ar ? 'تنبيه عند تسجيل دخول متصفح جديد' : 'New browser login alert';
    document.getElementById('setPreviewDayNotifLbl').textContent = ar ? 'إظهار عداد الأيام في إشعار الخلفية' : 'Show day count in notification';
    document.getElementById('saveAlertSettingsBtn').textContent = ar ? 'حفظ إعدادات التنبيهات' : 'Save Alert Settings';
    document.getElementById('deviceInfoHeading').textContent = ar ? '📱 معلومات الجهاز والجلسة' : '📱 Device & Session Info';
    applyLayoutMode();
  }
  setLabels(isArabic);

  layoutToggleBtn.addEventListener('click', () => {
    isDesktopMode = !isDesktopMode;
    applyLayoutMode();
  });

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
      showToast(isArabic ? '✓ جاري حفظ الصورة' : '✓ Saving photo');
    } catch (_) {
      showToast(isArabic ? 'فشل تحميل الصورة' : 'Failed to save photo');
    }
  }

  function applyLightboxZoomAndHud() {
    lightboxImg.style.transform = 'scale(' + lightboxZoom + ')';
    lightboxImg.style.cursor = lightboxZoom > 1.05 ? 'zoom-out' : 'zoom-in';
    const hideAll = lightboxHudHidden || lightboxZoom > 1.05;
    lightbox.classList.toggle('hud-hidden', hideAll);
  }

  function renderLightboxSlide() {
    if (!lightboxGallery.length) return;
    const total = lightboxGallery.length;
    lightboxIndex = ((lightboxIndex % total) + total) % total;
    lightboxZoom = 1;
    const item = lightboxGallery[lightboxIndex];
    if (item.url) {
      loadAuthMedia(lightboxImg, item.url, false);
    } else if (item.src) {
      lightboxImg.src = item.src;
    }
    const multi = total > 1;
    lightboxPrevBtn.classList.toggle('hidden', !multi);
    lightboxNextBtn.classList.toggle('hidden', !multi);
    lightboxCounter.classList.toggle('hidden', !multi);
    if (multi) {
      lightboxCounter.textContent = (lightboxIndex + 1) + ' / ' + total;
    }
    if (item.ownerLabel) {
      lightboxOwnerBadge.textContent = item.ownerLabel;
      lightboxOwnerBadge.classList.remove('hidden');
    } else {
      lightboxOwnerBadge.classList.add('hidden');
    }
    const dlUrl = item.url || '';
    if (dlUrl) {
      lightboxDownloadBtn.classList.remove('hidden');
      lightboxDownloadBtn.onclick = (e) => {
        e.stopPropagation();
        downloadAuthMedia(dlUrl, 'baynana_home_' + (item.id || lightboxIndex) + '.jpg');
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
    renderLightboxSlide();
    lightbox.classList.remove('hidden');
  }

  function openSingleLightbox(src) {
    if (!src) return;
    openGalleryLightbox([{ src }], 0);
  }

  function stepLightbox(delta) {
    if (lightboxGallery.length <= 1) return;
    lightboxIndex += delta;
    renderLightboxSlide();
  }

  document.getElementById('lightboxClose').addEventListener('click', (e) => { e.stopPropagation(); lightbox.classList.add('hidden'); });
  document.getElementById('lightboxZoomInBtn').addEventListener('click', (e) => {
    e.stopPropagation();
    lightboxZoom = Math.min(5, +(lightboxZoom + 0.65).toFixed(2));
    applyLightboxZoomAndHud();
  });
  document.getElementById('lightboxZoomOutBtn').addEventListener('click', (e) => {
    e.stopPropagation();
    lightboxZoom = Math.max(1, +(lightboxZoom - 0.65).toFixed(2));
    applyLightboxZoomAndHud();
  });
  lightboxImg.addEventListener('click', (e) => {
    e.stopPropagation();
    if (lightboxZoom > 1.05) {
      lightboxZoom = 1;
    } else {
      lightboxHudHidden = !lightboxHudHidden;
    }
    applyLightboxZoomAndHud();
  });
  lightboxImg.addEventListener('dblclick', (e) => {
    e.stopPropagation();
    lightboxZoom = lightboxZoom > 1.05 ? 1 : 2.5;
    applyLightboxZoomAndHud();
  });
  lightbox.addEventListener('wheel', (e) => {
    if (lightbox.classList.contains('hidden')) return;
    e.preventDefault();
    const delta = e.deltaY < 0 ? 0.35 : -0.35;
    lightboxZoom = Math.max(1, Math.min(5, +(lightboxZoom + delta).toFixed(2)));
    applyLightboxZoomAndHud();
  }, { passive: false });
  lightboxPrevBtn.addEventListener('click', (e) => { e.stopPropagation(); stepLightbox(-1); });
  lightboxNextBtn.addEventListener('click', (e) => { e.stopPropagation(); stepLightbox(1); });
  lightbox.addEventListener('click', (e) => { if (e.target === lightbox || e.target.classList.contains('lightbox-stage')) lightbox.classList.add('hidden'); });
  document.addEventListener('keydown', (e) => {
    if (lightbox.classList.contains('hidden')) return;
    if (e.key === 'Escape') lightbox.classList.add('hidden');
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
    clearInterval(stateTimer);
    stateTimer = setInterval(() => refreshState(false), 3000);
  }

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
    requestAccess();
  }

  async function requestAccess() {
    authError.textContent = '';
    codeSection.classList.add('hidden');
    pinInputWrap.classList.add('hidden');
    qrSection.classList.add('hidden');
    retryReqBtn.classList.add('hidden');
    requireAppPin = false;
    authSubtitle.textContent = isArabic
      ? 'افتح تطبيق بيننا على موبايلك ووافق على رسالة التأكيد (أو امسح رمز QR)...'
      : 'Open Baynana on your phone and approve the popup (or scan the QR code)...';
    try {
      const res = await fetch('/api/auth/request', { method: 'POST' });
      const data = await res.json();
      if (!res.ok) {
        authError.textContent = data.error || (isArabic ? 'التطبيق مقفول على الموبايل، افتحه وجرب تاني' : 'App locked on phone');
        retryReqBtn.classList.remove('hidden');
        return;
      }
      requestId = data.requestId;
      authQrImg.src = '/api/auth/qr.svg?requestId=' + encodeURIComponent(requestId) + '&t=' + Date.now();
      qrSection.classList.remove('hidden');
      startStatusPolling();
    } catch (_) {
      authError.textContent = isArabic ? 'فشل الاتصال بالموبايل' : 'Failed to reach phone';
      retryReqBtn.classList.remove('hidden');
    }
  }

  function startStatusPolling() {
    clearInterval(pollTimer);
    pollTimer = setInterval(async () => {
      if (!requestId || sessionToken) return;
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

  function loadAuthMedia(el, mediaUrl, allowZoom) {
    if (!mediaUrl || !sessionToken) return;
    if (allowZoom && el.tagName === 'IMG') {
      el.onclick = () => {
        if (el.src) {
          lightboxImg.src = el.src;
          lightbox.classList.remove('hidden');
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
    clearInterval(stateTimer);
    clearInterval(pollTimer);
    sessionToken = null;
    requestId = null;
    for (const u of blobCache.values()) URL.revokeObjectURL(u);
    blobCache.clear();
    lightbox.classList.add('hidden');
    appScreen.classList.add('hidden');
    authScreen.classList.remove('hidden');
    if (lockedOnPhone) {
      authSubtitle.textContent = isArabic
        ? 'تم قفل التطبيق على الموبايل — افتحه واضغط إعادة المحاولة.'
        : 'Baynana is locked on your phone — unlock it and retry.';
      retryReqBtn.classList.remove('hidden');
    } else {
      requestAccess();
    }
  }

  async function refreshState(initProfileFields = false) {
    if (!sessionToken) return;
    try {
      const res = await apiFetch('/api/state');
      const d = await res.json();
      lastSnapshot = d;
      setLabels(d.isArabic);
      applyTheme(d.themeMode);
      renderHeader(d);
      renderHome(d);
      renderChat(d);
      renderCalls(d);
      renderMemories(d);
      renderNotes(d);
      renderCalendar(d);
      renderLetters(d);
      renderEmojiDrawer(d);
      if (initProfileFields) populateProfileForm(d);
    } catch (_) {}
  }

  function renderEmojiDrawer(d) {
    const cats = d.emojiCategories || [];
    if (!cats.length) return;
    if (!activeEmojiCategoryId || !cats.some(c => c.id === activeEmojiCategoryId)) {
      activeEmojiCategoryId = cats[0].id;
    }
    const catsEl = document.getElementById('webEmojiCats');
    const gridEl = document.getElementById('webEmojiGrid');
    catsEl.textContent = '';
    for (const c of cats) {
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = (c.id === activeEmojiCategoryId ? 'btn btn-sm' : 'btn-outline btn-sm');
      btn.textContent = c.icon + ' ' + (isArabic ? c.nameAr : c.nameEn);
      btn.onclick = () => {
        activeEmojiCategoryId = c.id;
        renderEmojiDrawer(d);
      };
      catsEl.appendChild(btn);
    }
    const clearBtn = document.createElement('button');
    clearBtn.type = 'button';
    clearBtn.className = 'btn-outline btn-sm';
    clearBtn.textContent = isArabic ? 'مسح' : 'Clear';
    clearBtn.onclick = () => {
      selectedStatusEmoji = '';
      quickStatusEmojiBtn.textContent = '✨';
      webEmojiDrawer.classList.add('hidden');
    };
    catsEl.appendChild(clearBtn);

    const activeCat = cats.find(c => c.id === activeEmojiCategoryId) || cats[0];
    gridEl.textContent = '';
    for (const em of (activeCat.emojis || [])) {
      const cell = document.createElement('button');
      cell.type = 'button';
      cell.className = 'emoji-cell';
      cell.textContent = em;
      cell.onclick = () => {
        selectedStatusEmoji = em;
        quickStatusEmojiBtn.textContent = em;
        webEmojiDrawer.classList.add('hidden');
      };
      gridEl.appendChild(cell);
    }
  }

  function populateProfileForm(d) {
    document.getElementById('profNameInput').value = d.me.displayName || '';
    document.getElementById('profNickInput').value = d.me.nickname || '';
    document.getElementById('profGenderSelect').value = d.me.gender || '';
    document.getElementById('profPartnerNickInput').value = (d.partner && d.partner.customNickname) || '';
    document.getElementById('profThemeSelect').value = d.themeMode || 'AUTO';
    document.getElementById('profLangSelect').value = d.languageMode === 'EN' ? 'EN' : 'AR_EG';
    document.getElementById('quickStatusInput').value = d.me.statusMessage || '';
    selectedStatusEmoji = d.me.statusEmoji || '';
    quickStatusEmojiBtn.textContent = selectedStatusEmoji || '✨';

    if (d.alertSettings) {
      document.getElementById('setTempUnitSelect').value = d.alertSettings.temperatureUnit || 'C';
      document.getElementById('setNotifyChat').checked = !!d.alertSettings.notifyChat;
      document.getElementById('setNotifyCalls').checked = !!d.alertSettings.notifyCalls;
      document.getElementById('setNotifyCal').checked = !!d.alertSettings.notifyCalendar;
      document.getElementById('setNotifyHeart').checked = !!d.alertSettings.notifyHeartPulse;
      document.getElementById('setLoginAlert').checked = !!d.alertSettings.loginAlertEnabled;
      document.getElementById('setPreviewDayNotif').checked = !!d.alertSettings.previewDayCountInNotif;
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

  function renderHeader(d) {
    document.getElementById('coupleNames').textContent = d.me.name + ' & ' + d.partner.name;
    const st = document.getElementById('onlineStatus');
    st.textContent = d.partnerOnline
      ? (isArabic ? 'شريكك متصل دلوقتي' : 'Partner online now')
      : (isArabic ? 'شريكك غير متصل حالياً' : 'Partner offline');
    loadAuthMedia(document.getElementById('myAvatar'), d.me.avatarUrl, true);
    const pAv = document.getElementById('partnerAvatar');
    pAv.classList.toggle('partner-ring-online', !!d.partnerOnline);
    pAv.classList.toggle('partner-ring-offline', !d.partnerOnline);
    loadAuthMedia(pAv, d.partner.avatarUrl, true);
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
    openGalleryLightbox(covers.map(c => ({ id: c.id, url: c.url, ownerLabel: c.ownerLabel || '' })), idx);
  }

  function renderHomeCoverCarousel(covers) {
    const stage = document.getElementById('homeCoverStage');
    const mainImg = document.getElementById('homeCoverMainImg');
    const prevBtn = document.getElementById('homeCoverPrevBtn');
    const nextBtn = document.getElementById('homeCoverNextBtn');
    const counterEl = document.getElementById('homeCoverCounter');
    const ownerBadge = document.getElementById('homeCoverOwnerBadge');
    const dlBtn = document.getElementById('homeCoverDownloadBtn');
    const coversStrip = document.getElementById('homeCoversStrip');
    const emptyNote = document.getElementById('homeCoversEmptyNote');
    const fullBtn = document.getElementById('homePhotosFullBtn');
    coversStrip.textContent = '';

    if (!covers || !covers.length) {
      stage.classList.add('hidden');
      fullBtn.classList.add('hidden');
      ownerBadge.classList.add('hidden');
      dlBtn.classList.add('hidden');
      emptyNote.classList.remove('hidden');
      return;
    }
    emptyNote.classList.add('hidden');
    fullBtn.classList.remove('hidden');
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
      ownerBadge.textContent = active.ownerLabel;
      ownerBadge.classList.remove('hidden');
    } else {
      ownerBadge.classList.add('hidden');
    }
    dlBtn.classList.remove('hidden');
    dlBtn.onclick = (e) => {
      e.stopPropagation();
      downloadAuthMedia(active.url, 'baynana_cover_' + active.id + '.jpg');
    };

    covers.forEach((cov, idx) => {
      const thumb = document.createElement('img');
      thumb.className = 'hero-thumb' + (idx === homeCoverIdx ? ' active' : '');
      loadAuthMedia(thumb, cov.url, false);
      thumb.onclick = () => {
        homeCoverIdx = idx;
        renderHomeCoverCarousel(covers);
      };
      coversStrip.appendChild(thumb);
    });
  }

  function renderHome(d) {
    renderHomeCoverCarousel(d.homeCovers || []);

    const box = document.getElementById('homeCardsGrid');
    box.textContent = '';
    if (d.specialDay) {
      const s = d.specialDay;
      const label = s.isToday && s.isCountdown
        ? (isArabic ? 'النهاردة! 🎉' : 'Today! 🎉')
        : (s.isCountdown
          ? (isArabic ? ('فاضل ' + s.days + ' يوم') : ('In ' + s.days + ' days'))
          : (s.lessThanDay
            ? (isArabic ? 'مع بعض بقالنا أقل من يوم' : 'Together for less than a day')
            : (isArabic ? ('مع بعض بقالنا ' + s.days + ' يوم') : ('Together for ' + s.days + ' days'))));
      const changeDayBtn = document.createElement('button');
      changeDayBtn.type = 'button';
      changeDayBtn.className = 'btn-outline btn-sm';
      changeDayBtn.textContent = isArabic ? '📅 اختيار اليوم المثبت' : '📅 Change Pinned Day';
      changeDayBtn.onclick = () => selectTab('calendar');
      box.appendChild(makeInfoCard('💞 ' + s.title, [label], [changeDayBtn]));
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
    const buildPersonCard = (person) => {
      const statusLine = [person.statusEmoji || person.mood, person.statusMessage].filter(Boolean).join(' ');
      const weatherLine = [person.weather, person.weatherDisplay, person.condition].filter(Boolean).join(' ');
      const extras = [];
      const metaNode = makePersonMetaRow(person);
      if (metaNode) extras.push(metaNode);
      for (const ln of [statusLine, weatherLine, person.location]) {
        if (!ln) continue;
        const p = document.createElement('p');
        p.textContent = ln;
        extras.push(p);
      }
      return makeInfoCard(person.name, [], extras);
    };
    box.appendChild(buildPersonCard(d.me));
    box.appendChild(buildPersonCard(d.partner));

    const nBox = document.getElementById('homeNotifList');
    nBox.textContent = '';
    for (const nt of (d.notifications || []).slice(0, 12)) {
      nBox.appendChild(makeInfoCard((nt.isRead ? '' : '🔴 ') + nt.title, [nt.body, nt.timeText]));
    }

    renderMessagesInto(document.getElementById('dockChatPreview'), d.messages.slice(-20), false);
    const dockEv = document.getElementById('dockEventsList');
    dockEv.textContent = '';
    for (const c of d.calendar.slice(0, 4)) {
      dockEv.appendChild(makeInfoCard((c.kind === 'SPECIAL_DAY' ? '💞 ' : '📅 ') + c.title, [c.dateText + ' • ' + c.timeText]));
    }
    for (const n of d.notes.slice(0, 3)) {
      dockEv.appendChild(makeInfoCard('📝 ' + (n.title || '—'), [n.content]));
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

  function renderMessagesInto(box, messages, fullControls) {
    const wasBottom = Math.abs(box.scrollHeight - box.scrollTop - box.clientHeight) < 80;
    box.textContent = '';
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

      const div = document.createElement('div');
      const isSelected = selectMode && selectedMsgIds.has(m.id);
      div.className = 'bubble ' + (m.senderId === 'ME' ? 'me' : 'partner') + (isSelected ? ' selected' : '');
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
          const batchWrap = document.createElement('div');
          batchWrap.style.display = 'flex';
          batchWrap.style.flexDirection = 'column';
          batchWrap.style.gap = '6px';
          const photoUrls = m.mediaItems.filter(it => !it.isVideo).map(it => ({ url: it.mediaUrl }));
          m.mediaItems.forEach((it) => {
            if (it.isVideo) {
              const vid = document.createElement('video');
              vid.className = 'chat-video';
              vid.controls = true;
              loadAuthMedia(vid, it.mediaUrl, false);
              batchWrap.appendChild(vid);
            } else {
              const img = document.createElement('img');
              img.className = 'chat-img';
              const galIdx = photoUrls.findIndex(p => p.url === it.mediaUrl);
              loadAuthMedia(img, it.mediaUrl, !selectMode, photoUrls, Math.max(0, galIdx));
              batchWrap.appendChild(img);
            }
          });
          div.appendChild(batchWrap);
          if (m.text) {
            const cap = document.createElement('div');
            cap.style.marginTop = '6px';
            cap.textContent = m.text;
            div.appendChild(cap);
          }
        } else if ((m.msgType === 'IMAGE' || m.msgType === 'GIF_SELFIE') && m.mediaUrl) {
          const img = document.createElement('img');
          img.className = 'chat-img';
          loadAuthMedia(img, m.mediaUrl, !selectMode);
          div.appendChild(img);
          if (m.text && m.msgType !== 'GIF_SELFIE') {
            const cap = document.createElement('div');
            cap.style.marginTop = '6px';
            cap.textContent = m.text;
            div.appendChild(cap);
          }
        } else if (m.msgType === 'VIDEO' && m.mediaUrl) {
          const vid = document.createElement('video');
          vid.className = 'chat-video';
          vid.controls = true;
          loadAuthMedia(vid, m.mediaUrl, false);
          div.appendChild(vid);
          if (m.text) {
            const cap = document.createElement('div');
            cap.style.marginTop = '6px';
            cap.textContent = m.text;
            div.appendChild(cap);
          }
        } else if (m.msgType === 'AUDIO' && m.mediaUrl) {
          if (m.text) {
            const p = document.createElement('div');
            p.textContent = m.text;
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
          p.textContent = m.text;
          div.appendChild(p);
        } else if (m.msgType !== 'TEXT') {
          const tag = document.createElement('div');
          tag.textContent = '[' + (m.mediaName || m.msgType) + ']';
          div.appendChild(tag);
        }
      }
      const meta = document.createElement('div');
      meta.className = 'bubble-meta';
      const tm = document.createElement('span');
      tm.textContent = m.timeText + (m.isEdited ? (isArabic ? ' • معدلة' : ' • edited') : '');
      meta.appendChild(tm);
      if (m.isFavorite) {
        const star = document.createElement('span');
        star.textContent = '⭐';
        meta.appendChild(star);
      }
      div.appendChild(meta);

      if (fullControls && !m.recalled && !selectMode) {
        const acts = document.createElement('div');
        acts.className = 'bubble-actions';

        const rBtn = document.createElement('button');
        rBtn.type = 'button';
        rBtn.className = 'btn-outline btn-sm';
        rBtn.textContent = isArabic ? '↩ رد' : '↩ Reply';
        rBtn.onclick = () => {
          replyToMsg = m;
          document.getElementById('chatReplyText').textContent = (isArabic ? 'رد على: ' : 'Replying: ') + (m.text || m.msgType).slice(0, 35);
          document.getElementById('chatReplyBanner').classList.remove('hidden');
        };
        acts.appendChild(rBtn);

        if (m.senderId === 'ME' && m.msgType === 'TEXT') {
          const eBtn = document.createElement('button');
          eBtn.type = 'button';
          eBtn.className = 'btn-outline btn-sm';
          eBtn.textContent = isArabic ? '✏️ تعديل' : '✏️ Edit';
          eBtn.onclick = () => {
            editingChatMsgId = m.id;
            const inp = document.getElementById('chatEditInput');
            inp.value = m.text || '';
            document.getElementById('chatEditBar').classList.remove('hidden');
            inp.focus();
          };
          acts.appendChild(eBtn);
        }

        if (m.text) {
          const cBtn = document.createElement('button');
          cBtn.type = 'button';
          cBtn.className = 'btn-outline btn-sm';
          cBtn.textContent = isArabic ? 'نسخ' : 'Copy';
          cBtn.onclick = () => copyTexts([m]);
          acts.appendChild(cBtn);
        }

        const fBtn = document.createElement('button');
        fBtn.type = 'button';
        fBtn.className = 'btn-outline btn-sm';
        fBtn.textContent = m.isFavorite ? '★' : '☆';
        fBtn.onclick = async () => {
          await apiFetch('/api/chat/action', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ action: 'favorite', id: m.id })
          });
          await refreshState();
        };
        acts.appendChild(fBtn);

        const selBtn = document.createElement('button');
        selBtn.type = 'button';
        selBtn.className = 'btn-outline btn-sm';
        selBtn.textContent = isArabic ? 'تحديد' : 'Select';
        selBtn.onclick = () => {
          selectMode = true;
          selectedMsgIds.clear();
          selectedMsgIds.add(m.id);
          updateSelectionBar();
          if (lastSnapshot) renderChat(lastSnapshot);
        };
        acts.appendChild(selBtn);

        const delBtn = document.createElement('button');
        delBtn.type = 'button';
        delBtn.className = 'btn-outline btn-sm';
        delBtn.textContent = isArabic ? 'مسح' : 'Delete';
        delBtn.onclick = async () => {
          await apiFetch('/api/chat/action', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ action: 'delete', id: m.id })
          });
          await refreshState();
        };
        acts.appendChild(delBtn);

        if (m.senderId === 'ME') {
          const recBtn = document.createElement('button');
          recBtn.type = 'button';
          recBtn.className = 'btn-outline btn-sm';
          recBtn.textContent = isArabic ? 'مسح من عند الطرفين' : 'Recall for both';
          recBtn.onclick = async () => {
            await apiFetch('/api/chat/action', {
              method: 'POST',
              headers: { 'Content-Type': 'application/json' },
              body: JSON.stringify({ action: 'recall', id: m.id })
            });
            await refreshState();
          };
          acts.appendChild(recBtn);
        }
        div.appendChild(acts);
      }
      box.appendChild(div);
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
      delBtn.onclick = async () => {
        selectedCallIds.delete(c.id);
        await apiFetch('/api/call-logs/delete', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ id: c.id })
        });
        await refreshState();
      };
      acts.appendChild(chk);
      acts.appendChild(delBtn);
      list.appendChild(makeInfoCard(icon + ' ' + outcomeTxt + ' (' + dir + ')', [c.dateGroupText || c.timeText], [acts]));
    }
  }

  function renderMemories(d) {
    const box = document.getElementById('memContentArea');
    box.textContent = '';
    const createBar = document.getElementById('memAlbumCreateBar');
    createBar.classList.toggle('hidden', memSubTab !== 'albums');

    const container = document.createElement('div');
    container.className = memGrid ? 'mem-grid' : 'mem-list';

    if (memSubTab === 'albums') {
      const smartFolders = [
        { title: isArabic ? '❤️ المفضلة' : '❤️ Favorites', count: (d.memories || []).filter(m => m.isFavorite).length },
        { title: isArabic ? '🎬 الفيديوهات' : '🎬 Videos', count: (d.memories || []).filter(m => m.isVideo).length },
        { title: isArabic ? '📝 الملاحظات' : '📝 Notes', count: (d.notes || []).length }
      ];
      for (const sf of smartFolders) {
        container.appendChild(makeInfoCard(sf.title, [String(sf.count)]));
      }
      for (const al of (d.albums || [])) {
        const delBtn = document.createElement('button');
        delBtn.type = 'button';
        delBtn.className = 'btn-outline btn-sm';
        delBtn.textContent = isArabic ? 'حذف الألبوم' : 'Delete Album';
        delBtn.onclick = async () => {
          await apiFetch('/api/album/delete', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ id: al.id })
          });
          await refreshState();
        };
        const card = document.createElement('div');
        card.className = 'card mem-card';
        if (al.coverUrl) {
          const img = document.createElement('img');
          loadAuthMedia(img, al.coverUrl, true);
          card.appendChild(img);
        }
        const t = document.createElement('h4');
        t.style.marginTop = '8px';
        t.textContent = al.name + ' (' + al.count + ')';
        card.appendChild(t);
        card.appendChild(delBtn);
        container.appendChild(card);
      }
      box.appendChild(container);
      return;
    }

    for (const mem of (d.memories || [])) {
      const card = document.createElement('div');
      card.className = 'card mem-card';
      if (!mem.isVideo && mem.mediaUrl) {
        const img = document.createElement('img');
        loadAuthMedia(img, mem.mediaUrl, true);
        card.appendChild(img);
      } else if (mem.isVideo && mem.mediaUrl) {
        const vid = document.createElement('video');
        vid.controls = true;
        vid.style.width = '100%';
        vid.style.height = '155px';
        vid.style.borderRadius = '14px';
        loadAuthMedia(vid, mem.mediaUrl, false);
        card.appendChild(vid);
      }
      const cap = document.createElement('div');
      cap.style.fontWeight = '700';
      cap.style.marginTop = '8px';
      cap.textContent = (mem.caption || mem.albumName);
      const dt = document.createElement('div');
      dt.style.fontSize = '12px';
      dt.style.color = 'var(--muted)';
      dt.textContent = mem.albumName + ' • ' + mem.dateText;
      const acts = document.createElement('div');
      acts.className = 'row-wrap';
      acts.style.marginTop = '8px';
      const favBtn = document.createElement('button');
      favBtn.type = 'button';
      favBtn.className = 'btn-outline btn-sm';
      favBtn.textContent = mem.isFavorite ? '❤️' : '🤍';
      favBtn.onclick = async () => {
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
      delBtn.onclick = async () => {
        await apiFetch('/api/memory/action', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ action: 'delete', id: mem.id })
        });
        await refreshState();
      };
      acts.appendChild(favBtn);
      acts.appendChild(delBtn);
      card.appendChild(cap);
      card.appendChild(dt);
      card.appendChild(acts);
      container.appendChild(card);
    }
    box.appendChild(container);
  }

  function renderNotes(d) {
    const list = document.getElementById('notesList');
    list.textContent = '';
    for (const n of (d.notes || [])) {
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
      dBtn.onclick = async () => {
        await apiFetch('/api/note/action', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ action: 'delete', id: n.id })
        });
        await refreshState();
      };
      acts.appendChild(eBtn);
      acts.appendChild(fBtn);
      acts.appendChild(dBtn);
      const badge = n.isDraft ? ('[' + (isArabic ? 'مسودة' : 'Draft') + '] ') : '';
      list.appendChild(makeInfoCard(badge + (n.isFavorite ? '❤️ ' : '') + (n.title || '—'), [n.content, n.dateText], [acts]));
    }
  }

  function renderCalendar(d) {
    const chipsBox = document.getElementById('calHolidayChips');
    chipsBox.textContent = '';
    const activeCodes = new Set(d.holidayCountries || []);
    for (const opt of (d.availableHolidayCountries || [])) {
      const active = activeCodes.has(opt.code);
      const cBtn = document.createElement('button');
      cBtn.type = 'button';
      cBtn.className = active ? 'btn btn-sm' : 'btn-outline btn-sm';
      cBtn.textContent = (active ? '✓ ' : '') + (isArabic ? opt.nameAr : opt.nameEn);
      cBtn.onclick = async () => {
        await apiFetch('/api/calendar/holidays', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ countryCode: opt.code })
        });
        await refreshState();
      };
      chipsBox.appendChild(cBtn);
    }

    const holList = document.getElementById('calHolidayList');
    holList.textContent = '';
    for (const h of (d.holidays || []).slice(0, 6)) {
      const row = document.createElement('div');
      row.style.fontSize = '13px';
      row.textContent = '🎉 ' + h.title + ' — ' + h.dateText + ' (' + h.countryCode + ')';
      holList.appendChild(row);
    }

    const list = document.getElementById('calendarList');
    list.textContent = '';
    for (const c of (d.calendar || [])) {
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
      delBtn.onclick = async () => {
        await apiFetch('/api/calendar/delete', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ id: c.id })
        });
        await refreshState();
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
  }

  function renderLetters(d) {
    const list = document.getElementById('lettersList');
    list.textContent = '';
    for (const l of (d.letters || [])) {
      const bodyLine = l.locked
        ? ((isArabic ? '🔒 جواب متأجل — هيتفتح يوم: ' : '🔒 Scheduled — unlocks: ') + l.unlockText)
        : l.body;
      const extras = [];
      if (!l.locked && !l.isOpened && l.senderId === 'PARTNER') {
        const openBtn = document.createElement('button');
        openBtn.type = 'button';
        openBtn.className = 'btn btn-sm';
        openBtn.textContent = isArabic ? 'فتح الجواب 💌' : 'Open Letter 💌';
        openBtn.onclick = async () => {
          await apiFetch('/api/letter/open', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ id: l.id })
          });
          await refreshState();
        };
        extras.push(openBtn);
      }
      list.appendChild(makeInfoCard('💌 ' + l.title, [l.senderName, bodyLine], extras));
    }
  }

  function selectTab(nextTab) {
    activeTab = nextTab;
    document.querySelectorAll('.tab-btn').forEach(b => b.classList.toggle('active', b.dataset.tab === activeTab));
    document.querySelectorAll('.side-btn').forEach(b => b.classList.toggle('active', b.dataset.tab === activeTab));
    ['home','chat','calls','memories','notes','calendar','letters','profile'].forEach(t => {
      const el = document.getElementById('tab' + t.charAt(0).toUpperCase() + t.slice(1));
      if (el) el.classList.toggle('hidden', t !== activeTab);
    });
  }

  document.querySelectorAll('.tab-btn, .side-btn').forEach(btn => {
    btn.addEventListener('click', () => selectTab(btn.dataset.tab));
  });

  verifyBtn.addEventListener('click', submitCode);
  codeInput.addEventListener('keydown', e => { if (e.key === 'Enter') submitCode(); });
  appPinInput.addEventListener('keydown', e => { if (e.key === 'Enter') submitCode(); });
  retryReqBtn.addEventListener('click', requestAccess);

  document.getElementById('pulseBtn').addEventListener('click', async () => {
    await apiFetch('/api/heart-pulse', { method: 'POST' });
    showToast(isArabic ? '💖 اتبعتت بحبك موت لشريكك!' : '💖 Sent Love You Lots to your partner!');
  });

  document.getElementById('notifTopBtn').addEventListener('click', async () => {
    selectTab('home');
    document.getElementById('homeNotifCard').classList.toggle('hidden');
    await apiFetch('/api/notifications/read', { method: 'POST' });
    await refreshState();
  });
  document.getElementById('clearNotifBtn').addEventListener('click', async () => {
    await apiFetch('/api/notifications/clear', { method: 'POST' });
    await refreshState();
  });

  quickStatusEmojiBtn.addEventListener('click', () => {
    webEmojiDrawer.classList.toggle('hidden');
  });

  document.querySelectorAll('.mood-pick').forEach(btn => {
    btn.addEventListener('click', async () => {
      await apiFetch('/api/profile/update', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ mood: btn.dataset.mood })
      });
      await refreshState();
    });
  });

  document.getElementById('quickStatusForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    const val = document.getElementById('quickStatusInput').value.trim();
    await apiFetch('/api/profile/update', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ statusMessage: val, statusEmoji: selectedStatusEmoji })
    });
    showToast(isArabic ? '✓ اتحدثت حالتك' : '✓ Status updated');
    await refreshState();
  });

  document.getElementById('chatSelectModeBtn').addEventListener('click', () => {
    selectMode = !selectMode;
    selectedMsgIds.clear();
    if (lastSnapshot) renderChat(lastSnapshot);
  });
  document.getElementById('chatCancelSelectBtn').addEventListener('click', () => {
    selectMode = false;
    selectedMsgIds.clear();
    if (lastSnapshot) renderChat(lastSnapshot);
  });
  document.getElementById('chatSelectAllBtn').addEventListener('click', () => {
    if (!lastSnapshot) return;
    const filtered = getFilteredChatMessages(lastSnapshot);
    for (const m of filtered) selectedMsgIds.add(m.id);
    if (lastSnapshot) renderChat(lastSnapshot);
  });
  document.getElementById('chatCopySelectedBtn').addEventListener('click', () => {
    if (!lastSnapshot) return;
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
      document.getElementById('chatReplyText').textContent = (isArabic ? 'رد على: ' : 'Replying: ') + (target.text || target.msgType).slice(0, 35);
      document.getElementById('chatReplyBanner').classList.remove('hidden');
    }
    selectMode = false;
    selectedMsgIds.clear();
    renderChat(lastSnapshot);
  });
  document.getElementById('chatDeleteMeSelectedBtn').addEventListener('click', async () => {
    const ids = Array.from(selectedMsgIds);
    if (!ids.length) return;
    await apiFetch('/api/chat/action', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ action: 'delete', ids })
    });
    selectMode = false;
    selectedMsgIds.clear();
    await refreshState();
  });
  document.getElementById('chatRecallBothSelectedBtn').addEventListener('click', async () => {
    if (!lastSnapshot) return;
    const ids = (lastSnapshot.messages || [])
      .filter(m => selectedMsgIds.has(m.id) && m.senderId === 'ME' && !m.recalled)
      .map(m => m.id);
    if (!ids.length) return;
    await apiFetch('/api/chat/action', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ action: 'recall', ids })
    });
    selectMode = false;
    selectedMsgIds.clear();
    await refreshState();
  });

  async function submitChatInput(inputEl) {
    const txt = inputEl.value.trim();
    if (!txt) return;
    inputEl.value = '';
    const rId = replyToMsg ? replyToMsg.id : null;
    replyToMsg = null;
    document.getElementById('chatReplyBanner').classList.add('hidden');
    await apiFetch('/api/chat/send', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ msgType: 'TEXT', text: txt, replyToId: rId })
    });
    await refreshState();
  }
  document.getElementById('chatForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    await submitChatInput(document.getElementById('chatInput'));
  });
  document.getElementById('dockChatForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    await submitChatInput(document.getElementById('dockChatInput'));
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
    for (const c of lastSnapshot.callLogs) selectedCallIds.add(c.id);
    renderCalls(lastSnapshot);
  });
  document.getElementById('callsDeleteSelectedBtn').addEventListener('click', async () => {
    const ids = Array.from(selectedCallIds);
    if (!ids.length) return;
    await apiFetch('/api/call-logs/delete', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ ids })
    });
    selectedCallIds.clear();
    await refreshState();
  });
  document.getElementById('chatSearchInput').addEventListener('input', () => {
    if (lastSnapshot) renderChat(lastSnapshot);
  });
  document.getElementById('chatFavOnlyBtn').addEventListener('click', () => {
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
      renderWebStickerDrawer();
    } catch (_) {}
  }

  function renderWebStickerDrawer() {
    const filterRow = document.getElementById('webStickerFilterRow');
    const grid = document.getElementById('webStickerGrid');
    if (!filterRow || !grid) return;
    const filters = [
      { id: 'all', ar: 'الكل', en: 'All' },
      { id: 'baynana_animated', ar: '✨ متحركة', en: '✨ Animated' },
      { id: 'baynana_static', ar: '🐾 ثابتة', en: '🐾 Static' },
      { id: 'legacy', ar: '💖 كلاسيك', en: '💖 Classic' }
    ];
    filterRow.textContent = '';
    for (const f of filters) {
      const b = document.createElement('button');
      b.type = 'button';
      b.className = (activeStickerFilter === f.id ? 'btn btn-sm' : 'btn-outline btn-sm');
      b.textContent = isArabic ? f.ar : f.en;
      b.onclick = () => {
        activeStickerFilter = f.id;
        renderWebStickerDrawer();
      };
      filterRow.appendChild(b);
    }
    const list = webStickersCache.filter(s => {
      if (activeStickerFilter === 'all') return true;
      if (activeStickerFilter === 'legacy') return !s.isAsset;
      return s.packId === activeStickerFilter;
    });
    grid.textContent = '';
    for (const s of list) {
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
  }

  document.getElementById('webStickerToggleBtn').addEventListener('click', async () => {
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
      const r = new FileReader();
      r.onload = () => resolve(String(r.result || ''));
      r.onerror = () => reject(new Error('read error'));
      r.readAsDataURL(file);
    });
  }

  document.getElementById('chatAttachBtn').addEventListener('click', () => document.getElementById('chatFileInput').click());
  document.getElementById('chatFileInput').addEventListener('change', async (e) => {
    const file = e.target.files && e.target.files[0];
    if (!file) return;
    if (file.size > 9 * 1024 * 1024) {
      showToast(isArabic ? 'الملف كبير جداً (أقصى حجم 9MB)' : 'File too large (max 9MB)');
      return;
    }
    const b64 = await readFileAsBase64(file);
    await apiFetch('/api/chat/upload', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ fileName: file.name, mimeType: file.type, base64: b64 })
    });
    e.target.value = '';
    await refreshState();
  });

  document.getElementById('memSubStoryBtn').addEventListener('click', () => {
    memSubTab = 'story';
    document.getElementById('memSubStoryBtn').className = 'btn btn-sm';
    document.getElementById('memSubAlbumsBtn').className = 'btn-outline btn-sm';
    if (lastSnapshot) renderMemories(lastSnapshot);
  });
  document.getElementById('memSubAlbumsBtn').addEventListener('click', () => {
    memSubTab = 'albums';
    document.getElementById('memSubAlbumsBtn').className = 'btn btn-sm';
    document.getElementById('memSubStoryBtn').className = 'btn-outline btn-sm';
    if (lastSnapshot) renderMemories(lastSnapshot);
  });
  document.getElementById('memViewModeBtn').addEventListener('click', () => {
    memGrid = !memGrid;
    setLabels(isArabic);
    if (lastSnapshot) renderMemories(lastSnapshot);
  });
  document.getElementById('memPickFileBtn').addEventListener('click', () => document.getElementById('memFileInput').click());
  document.getElementById('memFileInput').addEventListener('change', async (e) => {
    const file = e.target.files && e.target.files[0];
    if (!file) return;
    if (file.size > 9 * 1024 * 1024) {
      showToast(isArabic ? 'الحجم كبير جداً (أقصى 9MB)' : 'Too large (max 9MB)');
      return;
    }
    const b64 = await readFileAsBase64(file);
    const caption = document.getElementById('memCaptionInput').value.trim();
    const albumName = document.getElementById('memAlbumInput').value.trim();
    await apiFetch('/api/memory/upload', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ fileName: file.name, mimeType: file.type, albumName, caption, base64: b64 })
    });
    document.getElementById('memCaptionInput').value = '';
    e.target.value = '';
    showToast(isArabic ? '✓ اترفعت الذكرى بنجاح' : '✓ Memory uploaded');
    await refreshState();
  });
  document.getElementById('albumCreateForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    const inp = document.getElementById('newAlbumNameInput');
    if (!inp.value.trim()) return;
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
    homeCoverIdx = (homeCoverIdx - 1 + covers.length) % covers.length;
    renderHomeCoverCarousel(covers);
  });
  document.getElementById('homeCoverNextBtn').addEventListener('click', () => {
    const covers = (lastSnapshot && lastSnapshot.homeCovers) || [];
    if (!covers.length) return;
    homeCoverIdx = (homeCoverIdx + 1) % covers.length;
    renderHomeCoverCarousel(covers);
  });

  document.getElementById('noteForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    const t = document.getElementById('noteTitle');
    const c = document.getElementById('noteContent');
    const md = document.getElementById('noteModeSelect').value;
    const dr = document.getElementById('noteDraftCheck').checked;
    if (!t.value.trim() && !c.value.trim()) return;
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

  document.getElementById('letterForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    const t = document.getElementById('letterTitleInput');
    const b = document.getElementById('letterBodyInput');
    const st = document.getElementById('letterStationerySelect').value;
    const dl = parseInt(document.getElementById('letterDelaySelect').value || '0', 10);
    if (!t.value.trim() || !b.value.trim()) return;
    await apiFetch('/api/letter/send', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ title: t.value.trim(), body: b.value.trim(), stationeryId: st, delayHours: dl })
    });
    t.value = '';
    b.value = '';
    showToast(isArabic ? '💌 اتبعت جواب الحب!' : '💌 Love letter sent!');
    await refreshState();
  });

  document.getElementById('profileForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    await apiFetch('/api/profile/update', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        displayName: document.getElementById('profNameInput').value.trim(),
        nickname: document.getElementById('profNickInput').value.trim(),
        gender: document.getElementById('profGenderSelect').value,
        partnerCustomNickname: document.getElementById('profPartnerNickInput').value.trim(),
        governorate: document.getElementById('profGovSelect').value,
        city: document.getElementById('profCitySelect').value,
        themeMode: document.getElementById('profThemeSelect').value,
        languageMode: document.getElementById('profLangSelect').value
      })
    });
    showToast(isArabic ? '✓ اتحفظت بياناتك واتزامنت' : '✓ Profile saved & synced');
    await refreshState(true);
  });

  document.getElementById('saveAlertSettingsBtn').addEventListener('click', async () => {
    await apiFetch('/api/settings/update', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        temperatureUnit: document.getElementById('setTempUnitSelect').value,
        notifyChat: document.getElementById('setNotifyChat').checked,
        notifyCalls: document.getElementById('setNotifyCalls').checked,
        notifyCalendar: document.getElementById('setNotifyCal').checked,
        notifyHeartPulse: document.getElementById('setNotifyHeart').checked,
        loginAlertEnabled: document.getElementById('setLoginAlert').checked,
        previewDayCountInNotif: document.getElementById('setPreviewDayNotif').checked
      })
    });
    showToast(isArabic ? '✓ اتحفظت إعدادات التنبيهات' : '✓ Alert settings saved');
    await refreshState(true);
  });

  startupResumeOrRequest();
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
        private const val MAX_BODY_BYTES = 14 * 1024 * 1024
        private const val MAX_MEDIA_SERVE_BYTES = 24 * 1024 * 1024L
        private const val MAX_PENDING_REQUESTS = 8
        private const val MAX_CODE_ATTEMPTS = 5
        private const val PENDING_TTL_MS = 3 * 60_000L
        private const val CHALLENGE_TTL_MS = 3 * 60_000L
        private const val SESSION_TTL_MS = 12 * 3_600_000L
    }
}
