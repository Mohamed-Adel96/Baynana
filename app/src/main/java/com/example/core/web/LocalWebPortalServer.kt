package com.example.core.web

import android.content.Context
import com.example.core.time.EpochDayUtils
import com.example.data.db.BaynanaDatabase
import com.example.data.prefs.AppPreferencesStore
import com.example.data.prefs.formatNameWithNickname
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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

data class WebApprovalRequest(
    val requestId: String,
    val clientIp: String,
    val browserLabel: String,
    val requestedAt: Long
)

data class WebPinChallenge(
    val requestId: String,
    val code5: String,
    val clientIp: String,
    val browserLabel: String,
    val expiresAt: Long
)

private data class ApprovedChallengeState(
    val requestId: String,
    val code5: String,
    val clientIp: String,
    val browserLabel: String,
    val expiresAt: Long,
    var failedAttempts: Int = 0
)

private data class WebSessionState(
    val tokenBytes: ByteArray,
    val clientIp: String,
    val browserLabel: String,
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
    private val onSendChatText: (String) -> Unit,
    private val onSendHeartPulse: () -> Unit,
    private val onSaveNote: (title: String, content: String, mode: String) -> Unit,
    private val onSaveCalendarEvent: (title: String, notes: String, epochDay: Long) -> Unit
) {
    private val random = SecureRandom()
    private val pendingQueue = ConcurrentHashMap<String, WebApprovalRequest>()
    private val rejectedRequests = ConcurrentHashMap<String, Long>()
    private val challenges = ConcurrentHashMap<String, ApprovedChallengeState>()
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
        stop()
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
        _isRunning.value = false
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        runCatching { workerPool?.shutdownNow() }
        workerPool = null
        revokeAllSessionsAndPending()
    }

    fun revokeAllSessionsAndPending() {
        synchronized(stateLock) {
            pendingQueue.clear()
            rejectedRequests.clear()
            challenges.clear()
            sessions.clear()
            _pendingApproval.value = null
            _activeChallenge.value = null
            _activeSessionCount.value = 0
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
                expiresAt = expiresAt,
                failedAttempts = 0
            )
            challenges[req.requestId] = state
            val uiChallenge = WebPinChallenge(
                requestId = req.requestId,
                code5 = code5,
                clientIp = req.clientIp,
                browserLabel = req.browserLabel,
                expiresAt = expiresAt
            )
            _activeChallenge.value = uiChallenge
            refreshNextPendingLocked()
            return uiChallenge
        }
    }

    fun rejectPendingRequest(requestId: String) {
        synchronized(stateLock) {
            pendingQueue.remove(requestId)
            challenges.remove(requestId)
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
            req.method == "POST" && req.path == "/api/auth/request" -> {
                handleAuthRequest(req, out)
            }
            req.method == "GET" && req.path == "/api/auth/status" -> {
                handleAuthStatus(req, out)
            }
            req.method == "POST" && req.path == "/api/auth/verify" -> {
                handleAuthVerify(req, out)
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
                if (isAppLockedProvider()) {
                    writeJsonResponse(out, 423, JSONObject().put("error", "Phone app locked"))
                    return
                }
                when {
                    req.method == "GET" && req.path == "/api/state" -> handleGetState(out)
                    req.method == "GET" && req.path == "/api/media" -> handleGetMedia(req, out)
                    req.method == "POST" && req.path == "/api/chat/send" -> handlePostChat(req, out)
                    req.method == "POST" && req.path == "/api/heart-pulse" -> {
                        onSendHeartPulse()
                        writeJsonResponse(out, 200, JSONObject().put("ok", true))
                    }
                    req.method == "POST" && req.path == "/api/note/save" -> handlePostNote(req, out)
                    req.method == "POST" && req.path == "/api/calendar/save" -> handlePostCalendar(req, out)
                    else -> writeJsonResponse(out, 404, JSONObject().put("error", "Not found"))
                }
            }
            else -> writeJsonResponse(out, 404, JSONObject().put("error", "Not found"))
        }
    }

    private fun handleAuthRequest(req: ParsedHttpRequest, out: OutputStream) {
        if (isAppLockedProvider()) {
            writeJsonResponse(out, 423, JSONObject().put("error", "Unlock Baynana on your phone first"))
            return
        }
        val ua = sanitizeBrowserLabel(req.headers["user-agent"].orEmpty())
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
                requestedAt = now
            )
            pendingQueue[requestId] = approval
            refreshNextPendingLocked()
            writeJsonResponse(
                out,
                200,
                JSONObject()
                    .put("requestId", requestId)
                    .put("status", "PENDING")
            )
        }
    }

    private fun handleAuthStatus(req: ParsedHttpRequest, out: OutputStream) {
        val requestId = req.query["requestId"].orEmpty()
        if (requestId.isBlank()) {
            writeJsonResponse(out, 400, JSONObject().put("status", "EXPIRED"))
            return
        }
        val now = System.currentTimeMillis()
        val status = synchronized(stateLock) {
            pruneExpiredLocked(now)
            when {
                pendingQueue.containsKey(requestId) -> "PENDING"
                challenges.containsKey(requestId) -> "AWAITING_CODE"
                rejectedRequests.containsKey(requestId) -> "REJECTED"
                else -> "EXPIRED"
            }
        }
        writeJsonResponse(out, 200, JSONObject().put("status", status))
    }

    private fun handleAuthVerify(req: ParsedHttpRequest, out: OutputStream) {
        if (isAppLockedProvider()) {
            writeJsonResponse(out, 423, JSONObject().put("error", "App locked"))
            return
        }
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val requestId = json?.optString("requestId", "").orEmpty()
        val rawCode = json?.optString("code", "").orEmpty()
        val code5 = rawCode.filter { it.isDigit() }
        if (requestId.isBlank() || code5.length != 5) {
            writeJsonResponse(out, 400, JSONObject().put("ok", false).put("error", "Invalid code format"))
            return
        }

        val now = System.currentTimeMillis()
        synchronized(stateLock) {
            pruneExpiredLocked(now)
            val ch = challenges[requestId]
            if (ch == null || now > ch.expiresAt) {
                challenges.remove(requestId)
                if (_activeChallenge.value?.requestId == requestId) _activeChallenge.value = null
                writeJsonResponse(out, 403, JSONObject().put("ok", false).put("error", "EXPIRED"))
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

            // Valid one-time code -> issue 256-bit Bearer token
            challenges.remove(requestId)
            if (_activeChallenge.value?.requestId == requestId) _activeChallenge.value = null
            val rawToken = randomHex(32)
            val tokenKey = sha256Hex(rawToken)
            sessions[tokenKey] = WebSessionState(
                tokenBytes = rawToken.toByteArray(Charsets.US_ASCII),
                clientIp = req.remoteIp,
                browserLabel = ch.browserLabel,
                createdAt = now,
                expiresAt = now + SESSION_TTL_MS
            )
            _activeSessionCount.value = sessions.size
            writeJsonResponse(
                out,
                200,
                JSONObject()
                    .put("ok", true)
                    .put("token", rawToken)
            )
        }
    }

    private fun handleGetState(out: OutputStream) {
        val snapshot = runBlocking(Dispatchers.IO) {
            val s = prefs.settingsFlow.first()
            val now = System.currentTimeMillis()
            val todayEpoch = EpochDayUtils.localTodayEpochDay(nowMillis = now)
            val calList = db.calendarDao().getAllItems()
            val pinnedSpecial = calList.firstOrNull { it.kind == "SPECIAL_DAY" && it.showOnHome }
                ?: calList.firstOrNull { it.kind == "SPECIAL_DAY" }
            val pinnedText = pinnedSpecial?.let { item ->
                val state = EpochDayUtils.computeSpecialDayCounter(
                    epochDay = item.epochDay,
                    countFromDayOne = item.countFromDayOne,
                    repeatAnnually = item.repeatAnnually,
                    todayEpochDay = todayEpoch
                )
                JSONObject()
                    .put("title", item.title)
                    .put("days", state.days)
                    .put("isCountdown", state.isCountdown)
                    .put("isToday", state.isToday)
            }

            val allMessages = db.chatDao().getAllMessages().takeLast(120)
            val msgsJson = JSONArray()
            val sdfTime = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
            for (m in allMessages) {
                val hasMedia = !m.localFilePath.isNullOrBlank() && File(m.localFilePath).exists()
                val obj = JSONObject()
                    .put("id", m.id)
                    .put("senderId", m.senderId)
                    .put("msgType", m.msgType)
                    .put("text", if (m.recalled) "" else m.text)
                    .put("stickerId", m.stickerId ?: "")
                    .put("mediaName", m.mediaName ?: "")
                    .put("mediaUrl", if (hasMedia && !m.recalled) "/api/media?type=chat&id=${m.id}" else "")
                    .put("status", m.status)
                    .put("recalled", m.recalled)
                    .put("timeText", sdfTime.format(Date(m.createdAt)))
                msgsJson.put(obj)
            }

            val memories = db.memoryPhotoDao().getAllMemories().take(80)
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

            val notesJson = JSONArray()
            for (n in db.sharedNoteDao().getAllNotes().take(50)) {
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
            for (c in calList.take(60)) {
                calJson.put(
                    JSONObject()
                        .put("id", c.id)
                        .put("kind", c.kind)
                        .put("title", c.title)
                        .put("notes", c.notes)
                        .put("dateText", EpochDayUtils.formatEpochDayUtc(c.epochDay))
                        .put("timeText", EpochDayUtils.formatTimeMinutes(c.timeMinutes))
                )
            }

            val lettersJson = JSONArray()
            for (l in db.loveLetterDao().getAllLetters().take(40)) {
                val isLockedScheduled = l.senderId == "PARTNER" && l.deliverAt > now
                lettersJson.put(
                    JSONObject()
                        .put("id", l.id)
                        .put("senderId", l.senderId)
                        .put("senderName", l.senderName)
                        .put("title", l.title)
                        .put("body", if (isLockedScheduled) "" else l.body)
                        .put("locked", isLockedScheduled)
                        .put("unlockText", sdfTime.format(Date(l.deliverAt)))
                )
            }

            JSONObject()
                .put("isArabic", isArabicProvider())
                .put("partnerOnline", isPartnerOnlineProvider())
                .put(
                    "me",
                    JSONObject()
                        .put("name", formatNameWithNickname(s.myDisplayName, s.myNickname, "Me"))
                        .put("mood", s.myMood)
                        .put("statusMessage", s.myStatusMessage)
                        .put("weather", s.myWeather)
                        .put("tempC", s.myWeatherTempC)
                        .put("condition", s.myWeatherCondition)
                        .put("location", listOf(s.myCity, s.myGovernorate).filter { it.isNotBlank() }.joinToString("، "))
                        .put("avatarUrl", if (!s.myAvatarPath.isNullOrBlank()) "/api/media?type=my_avatar" else "")
                )
                .put(
                    "partner",
                    JSONObject()
                        .put("name", formatNameWithNickname(s.partnerName, s.partnerNickname, "Partner"))
                        .put("mood", s.partnerMood)
                        .put("statusMessage", s.partnerStatusMessage)
                        .put("weather", s.partnerWeather)
                        .put("tempC", s.partnerWeatherTempC)
                        .put("condition", s.partnerWeatherCondition)
                        .put("location", s.partnerLocationLabel)
                        .put("avatarUrl", if (!s.partnerAvatarPath.isNullOrBlank()) "/api/media?type=partner_avatar" else "")
                )
                .put("specialDay", pinnedText ?: JSONObject.NULL)
                .put("messages", msgsJson)
                .put("memories", memsJson)
                .put("notes", notesJson)
                .put("calendar", calJson)
                .put("letters", lettersJson)
        }
        writeJsonResponse(out, 200, snapshot)
    }

    private fun handleGetMedia(req: ParsedHttpRequest, out: OutputStream) {
        val type = req.query["type"].orEmpty()
        val id = req.query["id"].orEmpty()
        val path = runBlocking(Dispatchers.IO) {
            when (type) {
                "my_avatar" -> prefs.settingsFlow.first().myAvatarPath
                "partner_avatar" -> prefs.settingsFlow.first().partnerAvatarPath
                "chat" -> db.chatDao().getAllMessages()
                    .firstOrNull { it.id == id && !it.recalled }?.localFilePath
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
            file.name.endsWith(".m4a", true) -> "audio/mp4"
            else -> "image/jpeg"
        }
        val bytes = file.readBytes()
        writeBytesResponse(out, 200, mime, bytes)
    }

    private fun handlePostChat(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val text = json?.optString("text", "")?.trim().orEmpty()
        if (text.isBlank() || text.length > 4000) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Invalid message text"))
            return
        }
        onSendChatText(text)
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun handlePostNote(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val title = json?.optString("title", "")?.trim().orEmpty()
        val content = json?.optString("content", "")?.trim().orEmpty()
        val mode = if (json?.optString("mode") == "ALONE") "ALONE" else "TOGETHER"
        if (title.isBlank() && content.isBlank()) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Empty note"))
            return
        }
        onSaveNote(title.take(120), content.take(4000), mode)
        writeJsonResponse(out, 200, JSONObject().put("ok", true))
    }

    private fun handlePostCalendar(req: ParsedHttpRequest, out: OutputStream) {
        val json = runCatching { JSONObject(req.body) }.getOrNull()
        val title = json?.optString("title", "")?.trim().orEmpty()
        val notes = json?.optString("notes", "")?.trim().orEmpty()
        val dateStr = json?.optString("date", "")?.trim().orEmpty()
        if (title.isBlank()) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Missing title"))
            return
        }
        val epochDay = parseYmdOrToday(dateStr)
        onSaveCalendarEvent(title.take(120), notes.take(1000), epochDay)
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

    private fun authenticateRequest(req: ParsedHttpRequest): String? {
        val auth = req.headers["authorization"] ?: return null
        if (!auth.startsWith("Bearer ", ignoreCase = true)) return null
        val rawToken = auth.substring(7).trim()
        if (rawToken.length < 32) return null
        val key = sha256Hex(rawToken)
        val now = System.currentTimeMillis()
        synchronized(stateLock) {
            pruneExpiredLocked(now)
            val s = sessions[key] ?: return null
            if (now > s.expiresAt) {
                sessions.remove(key)
                _activeSessionCount.value = sessions.size
                return null
            }
            if (!MessageDigest.isEqual(s.tokenBytes, rawToken.toByteArray(Charsets.US_ASCII))) {
                return null
            }
            s.expiresAt = now + SESSION_TTL_MS
            return key
        }
    }

    private fun pruneExpiredLocked(now: Long) {
        pendingQueue.entries.removeIf { now - it.value.requestedAt > PENDING_TTL_MS }
        rejectedRequests.entries.removeIf { now > it.value }
        challenges.entries.removeIf { now > it.value.expiresAt }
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
        val label = when {
            clean.contains("Edg/", true) -> "Microsoft Edge"
            clean.contains("Chrome/", true) -> "Google Chrome"
            clean.contains("Firefox/", true) -> "Mozilla Firefox"
            clean.contains("Safari/", true) -> "Safari"
            clean.isNotBlank() -> clean.take(40)
            else -> "Web Browser"
        }
        return label
    }

    private fun generate5DigitCode(): String {
        val num = random.nextInt(100_000)
        return num.toString().padStart(5, '0')
    }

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
        return """<!DOCTYPE html>
<html lang="$langAttr" dir="$dirAttr">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>Baynana — بيننا</title>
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
    --offline: #9CA3AF;
  }
  * { box-sizing: border-box; font-family: system-ui, -apple-system, 'Segoe UI', Roboto, sans-serif; }
  body { margin: 0; background: var(--bg); color: var(--text); min-height: 100vh; }
  .center-wrap { min-height: 100vh; display: flex; align-items: center; justify-content: center; padding: 20px; }
  .card { background: var(--surface); border: 1px solid var(--border); border-radius: 24px; padding: 22px; box-shadow: 0 10px 30px rgba(200,75,110,0.08); }
  .auth-card { max-width: 440px; width: 100%; text-align: center; }
  .badge-circle { width: 78px; height: 78px; border-radius: 50%; background: var(--surface-var); color: var(--primary); display: flex; align-items: center; justify-content: center; margin: 0 auto 14px; font-size: 34px; border: 2px solid var(--primary); }
  h1, h2, h3 { margin: 0 0 8px; color: var(--primary-dark); }
  p { margin: 6px 0 14px; color: var(--muted); line-height: 1.5; }
  .pin-input { width: 100%; max-width: 240px; font-size: 28px; letter-spacing: 8px; text-align: center; padding: 12px; border-radius: 16px; border: 2px solid var(--border); outline: none; margin: 10px auto; display: block; }
  .pin-input:focus { border-color: var(--primary); }
  .btn { background: var(--primary); color: #fff; border: none; border-radius: 16px; padding: 11px 18px; font-size: 14px; font-weight: 700; cursor: pointer; }
  .btn:hover { background: var(--primary-dark); }
  .btn:disabled { opacity: 0.55; cursor: not-allowed; }
  .btn-outline { background: transparent; color: var(--primary); border: 1.5px solid var(--primary); border-radius: 14px; padding: 9px 14px; font-size: 13px; font-weight: 600; cursor: pointer; }
  .btn-outline:hover { background: var(--surface-var); }
  .err { color: #B91C1C; font-size: 14px; margin-top: 8px; font-weight: 600; }
  .hidden { display: none !important; }
  .shell { max-width: 980px; margin: 0 auto; padding: 16px; }
  .topbar { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; margin-bottom: 14px; }
  .couple-pill { display: flex; align-items: center; gap: 10px; }
  .avatar { width: 46px; height: 46px; border-radius: 50%; object-fit: cover; border: 2px solid var(--primary); background: var(--surface-var); }
  .dot { width: 11px; height: 11px; border-radius: 50%; display: inline-block; margin-inline-end: 6px; }
  .workspace { display: block; }
  .sidebar-nav { display: none; }
  .tabs { display: flex; gap: 8px; flex-wrap: wrap; margin-bottom: 16px; }
  .tab-btn { background: var(--surface); border: 1px solid var(--border); color: var(--text); padding: 9px 16px; border-radius: 14px; font-weight: 600; cursor: pointer; }
  .tab-btn.active { background: var(--primary); color: #fff; border-color: var(--primary); }
  .main-pane { min-width: 0; }
  .grid2 { display: grid; grid-template-columns: repeat(auto-fit, minmax(260px, 1fr)); gap: 14px; }
  .grid3 { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 14px; }
  .chat-box { max-height: 440px; min-height: 280px; overflow-y: auto; display: flex; flex-direction: column; gap: 10px; padding: 14px; background: var(--bg); border-radius: 18px; border: 1px solid var(--border); }
  .bubble { max-width: 78%; padding: 10px 14px; border-radius: 18px; word-break: break-word; }
  .bubble.me { align-self: flex-end; background: #FADCE3; }
  .bubble.partner { align-self: flex-start; background: var(--surface); border: 1px solid var(--border); }
  .bubble-time { font-size: 11px; color: var(--muted); margin-top: 4px; }
  .chat-form { display: flex; gap: 8px; margin-top: 12px; }
  .input-field { flex: 1; padding: 11px 14px; border-radius: 14px; border: 1.5px solid var(--border); font-size: 15px; outline: none; background: #fff; }
  .input-field:focus { border-color: var(--primary); }
  .mem-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(175px, 1fr)); gap: 12px; }
  .mem-card img { width: 100%; height: 155px; object-fit: cover; border-radius: 14px; background: var(--surface-var); cursor: zoom-in; }
  .stack { display: flex; flex-direction: column; gap: 10px; }
  .chat-img { max-width: 240px; border-radius: 12px; margin-top: 6px; display: block; cursor: zoom-in; }
  .split-2col { display: block; }
  .split-2col > * + * { margin-top: 14px; }
  .home-desktop-dock { display: none; margin-top: 16px; }
  .lightbox { position: fixed; inset: 0; background: rgba(12, 8, 12, 0.9); display: flex; align-items: center; justify-content: center; padding: 24px; z-index: 999; }
  .lightbox img { max-width: 94vw; max-height: 88vh; border-radius: 18px; object-fit: contain; }
  .lightbox-close { position: fixed; top: 18px; inset-inline-end: 22px; background: var(--primary); color: #fff; border: none; border-radius: 999px; width: 42px; height: 42px; font-size: 20px; font-weight: 700; cursor: pointer; }

  /* Computer / Desktop Mode (وضع الكمبيوتر) */
  body.desktop-mode { overflow-x: auto; }
  body.desktop-mode .shell { max-width: 1440px; min-width: 980px; padding: 20px 26px; }
  body.desktop-mode .topbar { margin-bottom: 18px; }
  body.desktop-mode .tabs { display: none; }
  body.desktop-mode .workspace { display: grid; grid-template-columns: 248px minmax(0, 1fr); gap: 18px; align-items: start; }
  body.desktop-mode .sidebar-nav { display: flex; flex-direction: column; gap: 8px; position: sticky; top: 18px; }
  body.desktop-mode .side-btn { width: 100%; text-align: start; background: var(--surface); border: 1px solid var(--border); color: var(--text); padding: 12px 16px; border-radius: 16px; font-size: 15px; font-weight: 700; cursor: pointer; display: flex; align-items: center; justify-content: space-between; }
  body.desktop-mode .side-btn:hover { background: var(--surface-var); }
  body.desktop-mode .side-btn.active { background: var(--primary); color: #fff; border-color: var(--primary); }
  body.desktop-mode .chat-box { max-height: calc(100vh - 280px); min-height: 440px; }
  body.desktop-mode .mem-grid { grid-template-columns: repeat(auto-fill, minmax(210px, 1fr)); gap: 16px; }
  body.desktop-mode .mem-card img { height: 190px; }
  body.desktop-mode .split-2col { display: grid; grid-template-columns: 340px minmax(0, 1fr); gap: 18px; align-items: start; }
  body.desktop-mode .split-2col > * + * { margin-top: 0; }
  body.desktop-mode .home-desktop-dock { display: grid; grid-template-columns: minmax(0, 1.35fr) minmax(290px, 0.9fr); gap: 16px; }
  body.desktop-mode #tabLetters { display: grid; grid-template-columns: repeat(auto-fill, minmax(310px, 1fr)); gap: 14px; }
</style>
</head>
<body>
<div id="authScreen" class="center-wrap">
  <div class="card auth-card">
    <div class="badge-circle">💖</div>
    <h1 id="authTitle">بيننا — المتصفح</h1>
    <p id="authSubtitle">جاري إرسال طلب تأكيد لموبايلك...</p>
    <div id="codeSection" class="hidden">
      <input id="codeInput" class="pin-input" type="text" inputmode="numeric" maxlength="5" placeholder="•••••" autocomplete="one-time-code">
      <button id="verifyBtn" class="btn">دخول</button>
    </div>
    <button id="retryReqBtn" class="btn-outline hidden" style="margin-top:10px;">إرسال طلب جديد</button>
    <div id="authError" class="err"></div>
  </div>
</div>

<div id="appScreen" class="shell hidden">
  <div class="card topbar">
    <div class="couple-pill">
      <img id="myAvatar" class="avatar hidden" alt="">
      <img id="partnerAvatar" class="avatar hidden" alt="">
      <div>
        <div id="coupleNames" style="font-weight:700;font-size:17px;"></div>
        <div id="onlineStatus" style="font-size:13px;color:var(--muted);"></div>
      </div>
    </div>
    <div style="display:flex;gap:8px;align-items:center;flex-wrap:wrap;">
      <button id="layoutToggleBtn" class="btn-outline" type="button">🖥️ وضع الكمبيوتر</button>
      <button id="pulseBtn" class="btn" type="button">💖 نبضة قلب</button>
      <button id="logoutBtn" class="btn-outline" type="button">قفل الجلسة</button>
    </div>
  </div>

  <div class="tabs">
    <button class="tab-btn active" data-tab="home" id="tabBtnHome">الرئيسية</button>
    <button class="tab-btn" data-tab="chat" id="tabBtnChat">الشات</button>
    <button class="tab-btn" data-tab="memories" id="tabBtnMemories">الذكريات</button>
    <button class="tab-btn" data-tab="notes" id="tabBtnNotes">الملاحظات</button>
    <button class="tab-btn" data-tab="calendar" id="tabBtnCalendar">التقويم</button>
    <button class="tab-btn" data-tab="letters" id="tabBtnLetters">جوابات الحب</button>
  </div>

  <div class="workspace">
    <aside class="card sidebar-nav" id="desktopSidebar">
      <div style="font-weight:700;font-size:14px;color:var(--primary-dark);padding:4px 6px;" id="sideHeading">القائمة</div>
      <button class="side-btn active" data-tab="home" id="sideBtnHome" type="button"><span>🏠 الرئيسية</span></button>
      <button class="side-btn" data-tab="chat" id="sideBtnChat" type="button"><span>💬 الشات</span></button>
      <button class="side-btn" data-tab="memories" id="sideBtnMemories" type="button"><span>📸 الذكريات</span></button>
      <button class="side-btn" data-tab="notes" id="sideBtnNotes" type="button"><span>📝 الملاحظات</span></button>
      <button class="side-btn" data-tab="calendar" id="sideBtnCalendar" type="button"><span>📅 التقويم</span></button>
      <button class="side-btn" data-tab="letters" id="sideBtnLetters" type="button"><span>💌 جوابات الحب</span></button>
    </aside>

    <main class="main-pane">
      <div id="tabHome">
        <div id="homeCardsGrid" class="grid3"></div>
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
        <div id="chatMessages" class="chat-box"></div>
        <form id="chatForm" class="chat-form">
          <input id="chatInput" class="input-field" placeholder="اكتب رسالة للشريك...">
          <button type="submit" class="btn" id="sendChatBtn">إرسال</button>
        </form>
      </div>

      <div id="tabMemories" class="hidden"></div>

      <div id="tabNotes" class="card hidden">
        <div class="split-2col">
          <form id="noteForm" class="stack">
            <input id="noteTitle" class="input-field" placeholder="عنوان الملاحظة">
            <input id="noteContent" class="input-field" placeholder="اكتب ملاحظتك هنا...">
            <button type="submit" class="btn" id="saveNoteBtn">حفظ ومشاركة</button>
          </form>
          <div id="notesList" class="stack"></div>
        </div>
      </div>

      <div id="tabCalendar" class="card hidden">
        <div class="split-2col">
          <form id="calForm" class="stack">
            <input id="calTitle" class="input-field" placeholder="عنوان الموعد">
            <input id="calDate" class="input-field" type="date">
            <input id="calNotes" class="input-field" placeholder="تفاصيل إضافية...">
            <button type="submit" class="btn" id="saveCalBtn">إضافة موعد</button>
          </form>
          <div id="calendarList" class="stack"></div>
        </div>
      </div>

      <div id="tabLetters" class="stack hidden"></div>
    </main>
  </div>
</div>

<div id="lightbox" class="lightbox hidden">
  <button id="lightboxClose" class="lightbox-close" type="button">✕</button>
  <img id="lightboxImg" alt="">
</div>

<script>
(() => {
  let requestId = null;
  let sessionToken = null;
  let pollTimer = null;
  let stateTimer = null;
  let activeTab = 'home';
  const blobCache = new Map();
  let isArabic = ${if (arabicDefault) "true" else "false"};
  let isDesktopMode = window.innerWidth >= 900;

  const authScreen = document.getElementById('authScreen');
  const appScreen = document.getElementById('appScreen');
  const authSubtitle = document.getElementById('authSubtitle');
  const codeSection = document.getElementById('codeSection');
  const codeInput = document.getElementById('codeInput');
  const verifyBtn = document.getElementById('verifyBtn');
  const retryReqBtn = document.getElementById('retryReqBtn');
  const authError = document.getElementById('authError');
  const layoutToggleBtn = document.getElementById('layoutToggleBtn');
  const lightbox = document.getElementById('lightbox');
  const lightboxImg = document.getElementById('lightboxImg');

  function applyLayoutMode() {
    document.body.classList.toggle('desktop-mode', isDesktopMode);
    layoutToggleBtn.textContent = isDesktopMode
      ? (isArabic ? '📱 وضع الموبايل' : '📱 Mobile View')
      : (isArabic ? '🖥️ وضع الكمبيوتر' : '🖥️ Computer Mode');
  }

  function setLabels(ar) {
    isArabic = !!ar;
    document.documentElement.lang = ar ? 'ar' : 'en';
    document.documentElement.dir = ar ? 'rtl' : 'ltr';
    document.getElementById('tabBtnHome').textContent = ar ? 'الرئيسية' : 'Home';
    document.getElementById('tabBtnChat').textContent = ar ? 'الشات' : 'Chat';
    document.getElementById('tabBtnMemories').textContent = ar ? 'الذكريات' : 'Memories';
    document.getElementById('tabBtnNotes').textContent = ar ? 'الملاحظات' : 'Notes';
    document.getElementById('tabBtnCalendar').textContent = ar ? 'التقويم' : 'Calendar';
    document.getElementById('tabBtnLetters').textContent = ar ? 'جوابات الحب' : 'Love Letters';
    document.getElementById('sideBtnHome').firstElementChild.textContent = ar ? '🏠 الرئيسية' : '🏠 Home';
    document.getElementById('sideBtnChat').firstElementChild.textContent = ar ? '💬 الشات' : '💬 Chat';
    document.getElementById('sideBtnMemories').firstElementChild.textContent = ar ? '📸 الذكريات' : '📸 Memories';
    document.getElementById('sideBtnNotes').firstElementChild.textContent = ar ? '📝 الملاحظات' : '📝 Notes';
    document.getElementById('sideBtnCalendar').firstElementChild.textContent = ar ? '📅 التقويم' : '📅 Calendar';
    document.getElementById('sideBtnLetters').firstElementChild.textContent = ar ? '💌 جوابات الحب' : '💌 Love Letters';
    document.getElementById('sideHeading').textContent = ar ? 'وضع الكمبيوتر' : 'Desktop Workspace';
    document.getElementById('dockChatTitle').textContent = ar ? 'الشات السريع' : 'Quick Chat';
    document.getElementById('dockEventsTitle').textContent = ar ? 'آخر المواعيد والملاحظات' : 'Upcoming & Notes';
    document.getElementById('pulseBtn').textContent = ar ? '💖 نبضة قلب' : '💖 Heart Pulse';
    document.getElementById('logoutBtn').textContent = ar ? 'قفل الجلسة' : 'Lock Session';
    document.getElementById('chatInput').placeholder = ar ? 'اكتب رسالة للشريك...' : 'Write a message to your partner...';
    document.getElementById('dockChatInput').placeholder = ar ? 'اكتب رسالة للشريك...' : 'Write a message to your partner...';
    document.getElementById('sendChatBtn').textContent = ar ? 'إرسال' : 'Send';
    document.getElementById('dockSendBtn').textContent = ar ? 'إرسال' : 'Send';
    document.getElementById('noteTitle').placeholder = ar ? 'عنوان الملاحظة' : 'Note title';
    document.getElementById('noteContent').placeholder = ar ? 'اكتب ملاحظتك هنا...' : 'Write your note...';
    document.getElementById('saveNoteBtn').textContent = ar ? 'حفظ ومشاركة' : 'Save & Share';
    document.getElementById('calTitle').placeholder = ar ? 'عنوان الموعد' : 'Event title';
    document.getElementById('calNotes').placeholder = ar ? 'تفاصيل إضافية...' : 'Details...';
    document.getElementById('saveCalBtn').textContent = ar ? 'إضافة موعد' : 'Add Event';
    applyLayoutMode();
  }
  setLabels(isArabic);

  layoutToggleBtn.addEventListener('click', () => {
    isDesktopMode = !isDesktopMode;
    applyLayoutMode();
  });

  document.getElementById('lightboxClose').addEventListener('click', () => {
    lightbox.classList.add('hidden');
  });
  lightbox.addEventListener('click', (e) => {
    if (e.target === lightbox) lightbox.classList.add('hidden');
  });

  async function requestAccess() {
    authError.textContent = '';
    codeSection.classList.add('hidden');
    retryReqBtn.classList.add('hidden');
    authSubtitle.textContent = isArabic
      ? 'افتح تطبيق بيننا على موبايلك ووافق على رسالة التأكيد...'
      : 'Open Baynana on your phone and tap Approve on the confirmation popup...';
    try {
      const res = await fetch('/api/auth/request', { method: 'POST' });
      const data = await res.json();
      if (!res.ok) {
        authError.textContent = data.error || (isArabic ? 'التطبيق مقفول على الموبايل، افتحه وجرب تاني' : 'App locked on phone');
        retryReqBtn.classList.remove('hidden');
        return;
      }
      requestId = data.requestId;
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
        if (data.status === 'AWAITING_CODE') {
          authSubtitle.textContent = isArabic
            ? 'تمام! اكتب الكود المكوّن من 5 أرقام اللي ظهر على شاشة موبايلك:'
            : 'Approved! Enter the 5-digit code shown on your phone screen:';
          codeSection.classList.remove('hidden');
          codeInput.focus();
          clearInterval(pollTimer);
        } else if (data.status === 'REJECTED') {
          authSubtitle.textContent = isArabic ? 'تم رفض الطلب من الموبايل.' : 'Request rejected on phone.';
          retryReqBtn.classList.remove('hidden');
          clearInterval(pollTimer);
        } else if (data.status === 'EXPIRED') {
          authSubtitle.textContent = isArabic ? 'انتهت صلاحية الطلب.' : 'Request expired.';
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
    authError.textContent = '';
    verifyBtn.disabled = true;
    try {
      const res = await fetch('/api/auth/verify', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ requestId, code })
      });
      const data = await res.json();
      if (res.ok && data.token) {
        sessionToken = data.token;
        codeInput.value = '';
        authScreen.classList.add('hidden');
        appScreen.classList.remove('hidden');
        await refreshState();
        clearInterval(stateTimer);
        stateTimer = setInterval(refreshState, 2500);
      } else {
        if (data.error === 'TOO_MANY_ATTEMPTS' || data.error === 'EXPIRED') {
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
    if (res.status === 401 || res.status === 423) {
      logoutLocal();
      throw new Error('Unauthorized');
    }
    return res;
  }

  function loadAuthImg(imgEl, mediaUrl, allowZoom) {
    if (!mediaUrl || !sessionToken) return;
    if (allowZoom) {
      imgEl.onclick = () => {
        if (imgEl.src) {
          lightboxImg.src = imgEl.src;
          lightbox.classList.remove('hidden');
        }
      };
    }
    if (blobCache.has(mediaUrl)) {
      imgEl.src = blobCache.get(mediaUrl);
      imgEl.classList.remove('hidden');
      return;
    }
    apiFetch(mediaUrl).then(r => r.blob()).then(blob => {
      const objUrl = URL.createObjectURL(blob);
      blobCache.set(mediaUrl, objUrl);
      imgEl.src = objUrl;
      imgEl.classList.remove('hidden');
    }).catch(() => {});
  }

  function logoutLocal() {
    clearInterval(stateTimer);
    clearInterval(pollTimer);
    sessionToken = null;
    requestId = null;
    for (const u of blobCache.values()) URL.revokeObjectURL(u);
    blobCache.clear();
    lightbox.classList.add('hidden');
    appScreen.classList.add('hidden');
    authScreen.classList.remove('hidden');
    requestAccess();
  }

  async function refreshState() {
    if (!sessionToken) return;
    try {
      const res = await apiFetch('/api/state');
      const d = await res.json();
      setLabels(d.isArabic);
      renderHeader(d);
      renderHome(d);
      renderChat(d);
      renderMemories(d);
      renderNotes(d);
      renderCalendar(d);
      renderLetters(d);
    } catch (_) {}
  }

  function renderHeader(d) {
    document.getElementById('coupleNames').textContent = d.me.name + ' & ' + d.partner.name;
    const st = document.getElementById('onlineStatus');
    st.textContent = '';
    const dot = document.createElement('span');
    dot.className = 'dot';
    dot.style.background = d.partnerOnline ? 'var(--online)' : 'var(--offline)';
    st.appendChild(dot);
    st.appendChild(document.createTextNode(
      d.partnerOnline
        ? (isArabic ? 'شريكك متصل دلوقتي' : 'Partner online now')
        : (isArabic ? 'شريكك غير متصل حالياً' : 'Partner offline')
    ));
    loadAuthImg(document.getElementById('myAvatar'), d.me.avatarUrl, false);
    loadAuthImg(document.getElementById('partnerAvatar'), d.partner.avatarUrl, false);
  }

  function makeInfoCard(title, lines) {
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
    return c;
  }

  function renderMessagesInto(box, messages) {
    const wasBottom = Math.abs(box.scrollHeight - box.scrollTop - box.clientHeight) < 60;
    box.textContent = '';
    for (const m of messages) {
      const div = document.createElement('div');
      div.className = 'bubble ' + (m.senderId === 'ME' ? 'me' : 'partner');
      if (m.recalled) {
        const em = document.createElement('em');
        em.textContent = isArabic ? 'الرسالة دي اتسحبت' : 'Message recalled';
        div.appendChild(em);
      } else {
        if (m.text) {
          const p = document.createElement('div');
          p.textContent = m.text;
          div.appendChild(p);
        }
        if ((m.msgType === 'IMAGE' || m.msgType === 'GIF_SELFIE') && m.mediaUrl) {
          const img = document.createElement('img');
          img.className = 'chat-img';
          loadAuthImg(img, m.mediaUrl, true);
          div.appendChild(img);
        } else if (m.msgType !== 'TEXT' && !m.text) {
          const tag = document.createElement('div');
          tag.textContent = '[' + (m.mediaName || m.msgType) + ']';
          div.appendChild(tag);
        }
      }
      const tm = document.createElement('div');
      tm.className = 'bubble-time';
      tm.textContent = m.timeText;
      div.appendChild(tm);
      box.appendChild(div);
    }
    if (wasBottom) box.scrollTop = box.scrollHeight;
  }

  function renderHome(d) {
    const box = document.getElementById('homeCardsGrid');
    box.textContent = '';
    if (d.specialDay) {
      const s = d.specialDay;
      const label = s.isToday
        ? (isArabic ? 'النهاردة! 🎉' : 'Today! 🎉')
        : (s.isCountdown
          ? (isArabic ? ('فاضل ' + s.days + ' يوم') : ('In ' + s.days + ' days'))
          : (isArabic ? ('مع بعض بقالنا ' + s.days + ' يوم') : ('Together for ' + s.days + ' days')));
      box.appendChild(makeInfoCard('💞 ' + s.title, [label]));
    }
    const myTemp = d.me.tempC !== null && d.me.tempC !== undefined ? (Math.round(d.me.tempC) + '°C ') : '';
    const pTemp = d.partner.tempC !== null && d.partner.tempC !== undefined ? (Math.round(d.partner.tempC) + '°C ') : '';
    box.appendChild(makeInfoCard(d.me.name, [
      d.me.mood + ' ' + (d.me.statusMessage || ''),
      d.me.weather + ' ' + myTemp + (d.me.condition || ''),
      d.me.location
    ]));
    box.appendChild(makeInfoCard(d.partner.name, [
      d.partner.mood + ' ' + (d.partner.statusMessage || ''),
      d.partner.weather + ' ' + pTemp + (d.partner.condition || ''),
      d.partner.location
    ]));

    renderMessagesInto(document.getElementById('dockChatPreview'), d.messages.slice(-20));
    const dockEv = document.getElementById('dockEventsList');
    dockEv.textContent = '';
    for (const c of d.calendar.slice(0, 3)) {
      dockEv.appendChild(makeInfoCard((c.kind === 'SPECIAL_DAY' ? '💞 ' : '📅 ') + c.title, [c.dateText + ' • ' + c.timeText]));
    }
    for (const n of d.notes.slice(0, 2)) {
      dockEv.appendChild(makeInfoCard('📝 ' + (n.title || '—'), [n.content]));
    }
  }

  function renderChat(d) {
    renderMessagesInto(document.getElementById('chatMessages'), d.messages);
  }

  function renderMemories(d) {
    const box = document.getElementById('tabMemories');
    box.textContent = '';
    const grid = document.createElement('div');
    grid.className = 'mem-grid';
    for (const mem of d.memories) {
      const card = document.createElement('div');
      card.className = 'card mem-card';
      if (!mem.isVideo && mem.mediaUrl) {
        const img = document.createElement('img');
        loadAuthImg(img, mem.mediaUrl, true);
        card.appendChild(img);
      } else {
        const vidLabel = document.createElement('div');
        vidLabel.textContent = '🎬 ' + (isArabic ? 'فيديو' : 'Video');
        vidLabel.style.padding = '36px 8px';
        vidLabel.style.textAlign = 'center';
        card.appendChild(vidLabel);
      }
      const cap = document.createElement('div');
      cap.style.fontWeight = '700';
      cap.style.marginTop = '8px';
      cap.textContent = mem.caption || mem.albumName;
      const dt = document.createElement('div');
      dt.style.fontSize = '12px';
      dt.style.color = 'var(--muted)';
      dt.textContent = mem.dateText;
      card.appendChild(cap);
      card.appendChild(dt);
      grid.appendChild(card);
    }
    box.appendChild(grid);
  }

  function renderNotes(d) {
    const list = document.getElementById('notesList');
    list.textContent = '';
    for (const n of d.notes) {
      list.appendChild(makeInfoCard((n.isFavorite ? '❤️ ' : '') + (n.title || '—'), [n.content, n.dateText]));
    }
  }

  function renderCalendar(d) {
    const list = document.getElementById('calendarList');
    list.textContent = '';
    for (const c of d.calendar) {
      list.appendChild(makeInfoCard((c.kind === 'SPECIAL_DAY' ? '💞 ' : '📅 ') + c.title, [c.dateText + ' • ' + c.timeText, c.notes]));
    }
  }

  function renderLetters(d) {
    const list = document.getElementById('tabLetters');
    list.textContent = '';
    for (const l of d.letters) {
      const bodyLine = l.locked
        ? ((isArabic ? '🔒 جواب متأجل — هيتفتح يوم: ' : '🔒 Scheduled — unlocks: ') + l.unlockText)
        : l.body;
      list.appendChild(makeInfoCard('💌 ' + l.title, [l.senderName, bodyLine]));
    }
  }

  function selectTab(nextTab) {
    activeTab = nextTab;
    document.querySelectorAll('.tab-btn').forEach(b => b.classList.toggle('active', b.dataset.tab === activeTab));
    document.querySelectorAll('.side-btn').forEach(b => b.classList.toggle('active', b.dataset.tab === activeTab));
    ['home','chat','memories','notes','calendar','letters'].forEach(t => {
      const el = document.getElementById('tab' + t.charAt(0).toUpperCase() + t.slice(1));
      el.classList.toggle('hidden', t !== activeTab);
    });
  }

  document.querySelectorAll('.tab-btn, .side-btn').forEach(btn => {
    btn.addEventListener('click', () => selectTab(btn.dataset.tab));
  });

  verifyBtn.addEventListener('click', submitCode);
  codeInput.addEventListener('keydown', e => { if (e.key === 'Enter') submitCode(); });
  retryReqBtn.addEventListener('click', requestAccess);
  document.getElementById('logoutBtn').addEventListener('click', async () => {
    try { await apiFetch('/api/auth/logout', { method: 'POST' }); } catch (_) {}
    logoutLocal();
  });
  document.getElementById('pulseBtn').addEventListener('click', async () => {
    await apiFetch('/api/heart-pulse', { method: 'POST' });
  });
  async function submitChatInput(inputEl) {
    const txt = inputEl.value.trim();
    if (!txt) return;
    inputEl.value = '';
    await apiFetch('/api/chat/send', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ text: txt })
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
  document.getElementById('noteForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    const t = document.getElementById('noteTitle');
    const c = document.getElementById('noteContent');
    if (!t.value.trim() && !c.value.trim()) return;
    await apiFetch('/api/note/save', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ title: t.value.trim(), content: c.value.trim(), mode: 'TOGETHER' })
    });
    t.value = '';
    c.value = '';
    await refreshState();
  });
  document.getElementById('calForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    const t = document.getElementById('calTitle');
    const dt = document.getElementById('calDate');
    const nt = document.getElementById('calNotes');
    if (!t.value.trim()) return;
    await apiFetch('/api/calendar/save', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ title: t.value.trim(), date: dt.value, notes: nt.value.trim() })
    });
    t.value = '';
    nt.value = '';
    await refreshState();
  });

  requestAccess();
})();
</script>
</body>
</html>"""
    }

    companion object {
        const val DEFAULT_WEB_PORT = 8787
        private const val MAX_WORKERS = 10
        private const val SOCKET_TIMEOUT_MS = 10_000
        private const val MAX_HEADER_BYTES = 8 * 1024
        private const val MAX_BODY_BYTES = 512 * 1024
        private const val MAX_MEDIA_SERVE_BYTES = 24 * 1024 * 1024L
        private const val MAX_PENDING_REQUESTS = 8
        private const val MAX_CODE_ATTEMPTS = 5
        private const val PENDING_TTL_MS = 3 * 60_000L
        private const val CHALLENGE_TTL_MS = 3 * 60_000L
        private const val SESSION_TTL_MS = 12 * 3_600_000L
    }
}
