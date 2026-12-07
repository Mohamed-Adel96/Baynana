package com.example.core.web

import android.content.Context
import android.util.Base64
import com.example.core.time.EpochDayUtils
import com.example.core.weather.EgyptLocationsCatalog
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
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.roundToInt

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
        weather: String?,
        governorate: String?,
        city: String?,
        themeMode: String?,
        languageMode: String?
    ) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    private val onClearNotifications: () -> Unit = {},
    private val onMarkNotificationsRead: () -> Unit = {}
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
                    req.method == "POST" && req.path == "/api/letter/send" -> handlePostLetterSend(req, out)
                    req.method == "POST" && req.path == "/api/letter/open" -> handlePostLetterOpen(req, out)
                    req.method == "POST" && req.path == "/api/profile/update" -> handlePostProfileUpdate(req, out)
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

    private fun formatDayOrNightTempLabel(
        tempC: Double?,
        maxC: Double?,
        minC: Double?,
        unit: String,
        isDaytime: Boolean,
        isArabic: Boolean
    ): String {
        val conv: (Double) -> Int = { c ->
            if (unit.equals("F", ignoreCase = true)) ((c * 9.0 / 5.0) + 32.0).roundToInt()
            else c.roundToInt()
        }
        val u = if (unit.equals("F", ignoreCase = true)) "°F" else "°C"
        val cur = tempC?.let { "${conv(it)}$u" }
        val ext = if (isDaytime) maxC else minC
        val extLabel = ext?.let {
            if (isDaytime) {
                if (isArabic) "العظمى ↑${conv(it)}$u" else "High ↑${conv(it)}$u"
            } else {
                if (isArabic) "الصغرى ↓${conv(it)}$u" else "Low ↓${conv(it)}$u"
            }
        }
        return listOfNotNull(cur, extLabel).joinToString(" • ")
    }

    private fun handleGetState(out: OutputStream) {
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

            val coversJson = JSONArray()
            for (cov in s.homeCoverGallery) {
                if (File(cov.path).exists()) {
                    coversJson.put(
                        JSONObject()
                            .put("id", cov.id)
                            .put("url", "/api/media?type=cover&id=${cov.id}")
                    )
                }
            }

            val allMessages = db.chatDao().getAllMessages().takeLast(140)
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
                    .put("replyToId", m.replyToId ?: "")
                    .put("mediaName", m.mediaName ?: "")
                    .put("mediaUrl", if (hasMedia && !m.recalled) "/api/media?type=chat&id=${m.id}" else "")
                    .put("isFavorite", m.isFavorite)
                    .put("status", m.status)
                    .put("recalled", m.recalled)
                    .put("timeText", sdfTime.format(Date(m.createdAt)))
                msgsJson.put(obj)
            }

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
                        .put("timeText", EpochDayUtils.formatTimeMinutes(c.timeMinutes))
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
                        .put("unlockText", sdfTime.format(Date(l.deliverAt)))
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
                        .put("timeText", sdfTime.format(Date(nt.createdAt)))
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

            JSONObject()
                .put("isArabic", isAr)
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
                        .put("mood", s.myMood)
                        .put("statusMessage", s.myStatusMessage)
                        .put("weather", s.myWeather)
                        .put("tempC", s.myWeatherTempC)
                        .put("maxC", s.myWeatherMaxC)
                        .put("minC", s.myWeatherMinC)
                        .put(
                            "weatherDisplay",
                            formatDayOrNightTempLabel(
                                s.myWeatherTempC,
                                s.myWeatherMaxC,
                                s.myWeatherMinC,
                                s.temperatureUnit,
                                isDaytime,
                                isAr
                            )
                        )
                        .put("condition", s.myWeatherCondition)
                        .put("governorate", s.myGovernorate)
                        .put("city", s.myCity)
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
                        .put("maxC", s.partnerWeatherMaxC)
                        .put("minC", s.partnerWeatherMinC)
                        .put(
                            "weatherDisplay",
                            formatDayOrNightTempLabel(
                                s.partnerWeatherTempC,
                                s.partnerWeatherMaxC,
                                s.partnerWeatherMinC,
                                s.temperatureUnit,
                                isDaytime,
                                isAr
                            )
                        )
                        .put("condition", s.partnerWeatherCondition)
                        .put("location", s.partnerLocationLabel)
                        .put("avatarUrl", if (!s.partnerAvatarPath.isNullOrBlank()) "/api/media?type=partner_avatar" else "")
                )
                .put("specialDay", pinnedText ?: JSONObject.NULL)
                .put("messages", msgsJson)
                .put("memories", memsJson)
                .put("albums", albumsJson)
                .put("notes", notesJson)
                .put("calendar", calJson)
                .put("letters", lettersJson)
                .put("notifications", notifsJson)
                .put("governorates", govJson)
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
                "cover" -> prefs.settingsFlow.first().homeCoverGallery.firstOrNull { it.id == id }?.path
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
        val id = json?.optString("id", "").orEmpty()
        if (id.isBlank()) {
            writeJsonResponse(out, 400, JSONObject().put("error", "Missing id"))
            return
        }
        when (action) {
            "recall" -> onRecallChatMessage(id)
            "favorite" -> onToggleChatFavorite(id)
            "delete" -> onDeleteChatLocal(id)
            else -> {
                writeJsonResponse(out, 400, JSONObject().put("error", "Unknown action"))
                return
            }
        }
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
            optNullable("weather")?.take(30),
            optNullable("governorate")?.take(60),
            optNullable("city")?.take(60),
            optNullable("themeMode")?.take(20),
            optNullable("languageMode")?.take(20)
        )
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
        return when {
            clean.contains("Edg/", true) -> "Microsoft Edge"
            clean.contains("Chrome/", true) -> "Google Chrome"
            clean.contains("Firefox/", true) -> "Mozilla Firefox"
            clean.contains("Safari/", true) -> "Safari"
            clean.isNotBlank() -> clean.take(40)
            else -> "Web Browser"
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
  * { box-sizing: border-box; font-family: system-ui, -apple-system, 'Segoe UI', Roboto, sans-serif; }
  body { margin: 0; background: var(--bg); color: var(--text); min-height: 100vh; transition: background .2s, color .2s; }
  .center-wrap { min-height: 100vh; display: flex; align-items: center; justify-content: center; padding: 20px; }
  .card { background: var(--surface); border: 1px solid var(--border); border-radius: 24px; padding: 20px; box-shadow: 0 10px 30px rgba(200,75,110,0.08); }
  .auth-card { max-width: 440px; width: 100%; text-align: center; }
  .badge-circle { width: 78px; height: 78px; border-radius: 50%; background: var(--surface-var); color: var(--primary); display: flex; align-items: center; justify-content: center; margin: 0 auto 14px; font-size: 34px; border: 2px solid var(--primary); }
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
  .shell { max-width: 1020px; margin: 0 auto; padding: 14px; }
  .topbar { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; margin-bottom: 14px; }
  .couple-pill { display: flex; align-items: center; gap: 10px; }
  .avatar { width: 46px; height: 46px; border-radius: 50%; object-fit: cover; border: 2px solid var(--primary); background: var(--surface-var); }
  .dot { width: 11px; height: 11px; border-radius: 50%; display: inline-block; margin-inline-end: 6px; }
  .workspace { display: block; }
  .sidebar-nav { display: none; }
  .tabs { display: flex; gap: 6px; flex-wrap: wrap; margin-bottom: 14px; }
  .tab-btn { background: var(--surface); border: 1px solid var(--border); color: var(--text); padding: 8px 14px; border-radius: 14px; font-weight: 600; cursor: pointer; font-size: 13px; }
  .tab-btn.active { background: var(--primary); color: #fff; border-color: var(--primary); }
  .main-pane { min-width: 0; }
  .grid2 { display: grid; grid-template-columns: repeat(auto-fit, minmax(250px, 1fr)); gap: 12px; }
  .grid3 { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 12px; }
  .hero-strip { display: flex; gap: 10px; overflow-x: auto; padding-bottom: 6px; margin-bottom: 12px; }
  .hero-img { height: 180px; min-width: 240px; border-radius: 18px; object-fit: cover; cursor: zoom-in; border: 1px solid var(--border); }
  .chip-row { display: flex; gap: 6px; flex-wrap: wrap; align-items: center; }
  .pill { background: var(--surface-var); color: var(--primary-dark); padding: 6px 12px; border-radius: 999px; font-size: 13px; font-weight: 700; display: inline-flex; align-items: center; gap: 6px; }
  .chat-box { max-height: 440px; min-height: 290px; overflow-y: auto; display: flex; flex-direction: column; gap: 10px; padding: 14px; background: var(--bg); border-radius: 18px; border: 1px solid var(--border); }
  .bubble { max-width: 82%; padding: 10px 14px; border-radius: 18px; word-break: break-word; position: relative; }
  .bubble.me { align-self: flex-end; background: var(--me-bubble); }
  .bubble.partner { align-self: flex-start; background: var(--surface); border: 1px solid var(--border); }
  .bubble-meta { display: flex; align-items: center; justify-content: space-between; gap: 8px; font-size: 11px; color: var(--muted); margin-top: 5px; }
  .bubble-actions { display: flex; gap: 4px; margin-top: 4px; }
  .chat-form { display: flex; gap: 8px; margin-top: 10px; align-items: center; flex-wrap: wrap; }
  .input-field, select.input-field, textarea.input-field { flex: 1; padding: 10px 13px; border-radius: 14px; border: 1.5px solid var(--border); font-size: 14px; outline: none; background: var(--surface); color: var(--text); min-width: 140px; }
  .input-field:focus { border-color: var(--primary); }
  .mem-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(170px, 1fr)); gap: 12px; }
  .mem-list { display: flex; flex-direction: column; gap: 10px; }
  .mem-card img { width: 100%; height: 155px; object-fit: cover; border-radius: 14px; background: var(--surface-var); cursor: zoom-in; }
  .stack { display: flex; flex-direction: column; gap: 10px; }
  .row-wrap { display: flex; gap: 8px; flex-wrap: wrap; align-items: center; }
  .chat-img { max-width: 240px; border-radius: 12px; margin-top: 6px; display: block; cursor: zoom-in; }
  .chat-video { max-width: 260px; border-radius: 12px; margin-top: 6px; display: block; }
  .split-2col { display: block; }
  .split-2col > * + * { margin-top: 14px; }
  .home-desktop-dock { display: none; margin-top: 16px; }
  .lightbox { position: fixed; inset: 0; background: rgba(12, 8, 12, 0.92); display: flex; align-items: center; justify-content: center; padding: 24px; z-index: 999; }
  .lightbox img { max-width: 94vw; max-height: 88vh; border-radius: 18px; object-fit: contain; }
  .lightbox-close { position: fixed; top: 18px; inset-inline-end: 22px; background: var(--primary); color: #fff; border: none; border-radius: 999px; width: 42px; height: 42px; font-size: 20px; font-weight: 700; cursor: pointer; }
  .heart-toast { position: fixed; bottom: 26px; left: 50%; transform: translateX(-50%); background: var(--primary); color: #fff; padding: 12px 22px; border-radius: 999px; font-weight: 700; z-index: 998; box-shadow: 0 8px 24px rgba(0,0,0,0.22); }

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
  body.desktop-mode .chat-box { max-height: calc(100vh - 320px); min-height: 430px; }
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
    <div class="badge-circle">💖</div>
    <h1 id="authTitle">بيننا — المتصفح</h1>
    <p id="authSubtitle">جاري إرسال طلب تأكيد لموبايلك...</p>
    <div id="codeSection" class="hidden">
      <input id="codeInput" class="pin-input" type="text" inputmode="numeric" maxlength="5" placeholder="•••••" autocomplete="one-time-code">
      <button id="verifyBtn" class="btn" type="button">دخول</button>
    </div>
    <button id="retryReqBtn" class="btn-outline hidden" style="margin-top:10px;" type="button">إرسال طلب جديد</button>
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
    <div class="row-wrap">
      <button id="layoutToggleBtn" class="btn-outline" type="button">🖥️ وضع الكمبيوتر</button>
      <button id="pulseBtn" class="btn" type="button">💖 نبضة قلب</button>
      <button id="loveChatQuickBtn" class="btn-outline" type="button">💞 بحبك موت</button>
      <button id="notifTopBtn" class="btn-outline" type="button">🔔 الإشعارات (<span id="notifBadge">0</span>)</button>
      <button id="logoutBtn" class="btn-outline" type="button">قفل الجلسة</button>
    </div>
  </div>

  <div class="tabs">
    <button class="tab-btn active" data-tab="home" id="tabBtnHome" type="button">الرئيسية</button>
    <button class="tab-btn" data-tab="chat" id="tabBtnChat" type="button">الشات</button>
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
      <button class="side-btn" data-tab="memories" id="sideBtnMemories" type="button"><span>📸 الذكريات والألبومات</span></button>
      <button class="side-btn" data-tab="notes" id="sideBtnNotes" type="button"><span>📝 الملاحظات</span></button>
      <button class="side-btn" data-tab="calendar" id="sideBtnCalendar" type="button"><span>📅 التقويم</span></button>
      <button class="side-btn" data-tab="letters" id="sideBtnLetters" type="button"><span>💌 جوابات الحب</span></button>
      <button class="side-btn" data-tab="profile" id="sideBtnProfile" type="button"><span>👤 حسابي والإعدادات</span></button>
    </aside>

    <main class="main-pane">
      <div id="tabHome" class="stack">
        <div id="homeCoversBox" class="card hidden">
          <div id="homeCoversStrip" class="hero-strip"></div>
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
              <input id="quickStatusInput" class="input-field" placeholder="اكتب حالتك الحالية...">
              <button type="submit" class="btn btn-sm" id="quickStatusSaveBtn">تحديث الحالة</button>
            </form>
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
        </div>
        <div id="chatMessages" class="chat-box"></div>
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
          <input id="chatFileInput" type="file" accept="image/*,video/*,audio/*,*/*" class="hidden">
          <button id="chatAttachBtn" class="btn-outline btn-sm" type="button">📎 إرفاق صورة / فيديو / ملف</button>
        </div>
        <form id="chatForm" class="chat-form">
          <input id="chatInput" class="input-field" placeholder="اكتب رسالة للشريك...">
          <button type="submit" class="btn" id="sendChatBtn">إرسال</button>
        </form>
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
          <div id="calendarList" class="stack"></div>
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
              <select id="profGovSelect" class="input-field"></select>
              <select id="profCitySelect" class="input-field"></select>
            </div>
            <div class="grid2">
              <select id="profThemeSelect" class="input-field">
                <option value="AUTO">الثيم: تلقائي</option>
                <option value="LIGHT">الثيم: نهاري هادئ</option>
                <option value="DARK">الثيم: ليلي مريح</option>
              </select>
              <select id="profLangSelect" class="input-field">
                <option value="AR_EG">اللغة: العامية المصرية</option>
                <option value="EN">Language: English</option>
              </select>
            </div>
            <button type="submit" class="btn" id="saveProfileWebBtn">حفظ ومزامنة</button>
          </form>
        </div>
      </div>
    </main>
  </div>
</div>

<div id="lightbox" class="lightbox hidden">
  <button id="lightboxClose" class="lightbox-close" type="button">✕</button>
  <img id="lightboxImg" alt="">
</div>

<div id="heartToast" class="heart-toast hidden"></div>

<script>
(() => {
  let requestId = null;
  let sessionToken = null;
  let pollTimer = null;
  let stateTimer = null;
  let activeTab = 'home';
  let memSubTab = 'story';
  let memGrid = true;
  let chatFavOnly = false;
  let replyToMsg = null;
  let lastSnapshot = null;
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
  const heartToast = document.getElementById('heartToast');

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
    const useDark = themeMode === 'DARK' || (themeMode === 'AUTO' && prefersDark);
    document.body.classList.toggle('theme-dark', useDark);
  }

  function setLabels(ar) {
    isArabic = !!ar;
    document.documentElement.lang = ar ? 'ar' : 'en';
    document.documentElement.dir = ar ? 'rtl' : 'ltr';
    document.getElementById('tabBtnHome').textContent = ar ? 'الرئيسية' : 'Home';
    document.getElementById('tabBtnChat').textContent = ar ? 'الشات' : 'Chat';
    document.getElementById('tabBtnMemories').textContent = ar ? 'الذكريات والألبومات' : 'Memories';
    document.getElementById('tabBtnNotes').textContent = ar ? 'الملاحظات' : 'Notes';
    document.getElementById('tabBtnCalendar').textContent = ar ? 'التقويم' : 'Calendar';
    document.getElementById('tabBtnLetters').textContent = ar ? 'جوابات الحب' : 'Love Letters';
    document.getElementById('tabBtnProfile').textContent = ar ? 'حسابي' : 'My Account';
    document.getElementById('sideBtnHome').firstElementChild.textContent = ar ? '🏠 الرئيسية' : '🏠 Home';
    document.getElementById('sideBtnChat').firstElementChild.textContent = ar ? '💬 الشات' : '💬 Chat';
    document.getElementById('sideBtnMemories').firstElementChild.textContent = ar ? '📸 الذكريات والألبومات' : '📸 Memories';
    document.getElementById('sideBtnNotes').firstElementChild.textContent = ar ? '📝 الملاحظات' : '📝 Notes';
    document.getElementById('sideBtnCalendar').firstElementChild.textContent = ar ? '📅 التقويم' : '📅 Calendar';
    document.getElementById('sideBtnLetters').firstElementChild.textContent = ar ? '💌 جوابات الحب' : '💌 Love Letters';
    document.getElementById('sideBtnProfile').firstElementChild.textContent = ar ? '👤 حسابي والإعدادات' : '👤 My Account';
    document.getElementById('sideHeading').textContent = ar ? 'وضع الكمبيوتر' : 'Desktop Workspace';
    document.getElementById('dockChatTitle').textContent = ar ? 'الشات السريع' : 'Quick Chat';
    document.getElementById('dockEventsTitle').textContent = ar ? 'آخر المواعيد والملاحظات' : 'Upcoming & Notes';
    document.getElementById('pulseBtn').textContent = ar ? '💖 نبضة قلب' : '💖 Heart Pulse';
    document.getElementById('loveChatQuickBtn').textContent = ar ? '💞 بحبك موت' : '💞 Love You Lots';
    document.getElementById('logoutBtn').textContent = ar ? 'قفل الجلسة' : 'Lock Session';
    document.getElementById('chatInput').placeholder = ar ? 'اكتب رسالة للشريك...' : 'Write a message to your partner...';
    document.getElementById('dockChatInput').placeholder = ar ? 'اكتب رسالة للشريك...' : 'Write a message to your partner...';
    document.getElementById('sendChatBtn').textContent = ar ? 'إرسال' : 'Send';
    document.getElementById('dockSendBtn').textContent = ar ? 'إرسال' : 'Send';
    document.getElementById('memSubStoryBtn').textContent = ar ? 'القصة' : 'Story';
    document.getElementById('memSubAlbumsBtn').textContent = ar ? 'الألبومات' : 'Albums';
    document.getElementById('memViewModeBtn').textContent = memGrid ? (ar ? 'عرض قائمة' : 'List View') : (ar ? 'عرض شبكة' : 'Grid View');
    document.getElementById('memPickFileBtn').textContent = ar ? '📸 إضافة صورة / فيديو' : '📸 Add Photo / Video';
    document.getElementById('noteTitle').placeholder = ar ? 'عنوان الملاحظة' : 'Note title';
    document.getElementById('noteContent').placeholder = ar ? 'اكتب ملاحظتك هنا...' : 'Write your note...';
    document.getElementById('saveNoteBtn').textContent = ar ? 'حفظ ومشاركة' : 'Save & Share';
    document.getElementById('calTitle').placeholder = ar ? 'عنوان الموعد أو اليوم المميز' : 'Title';
    document.getElementById('calNotes').placeholder = ar ? 'تفاصيل إضافية...' : 'Details...';
    document.getElementById('saveCalBtn').textContent = ar ? 'إضافة للتقويم' : 'Add to Calendar';
    document.getElementById('composeLetterHeading').textContent = ar ? 'اكتب جواب حب جديد 💌' : 'Write a Love Letter 💌';
    document.getElementById('sendLetterWebBtn').textContent = ar ? 'إرسال الجواب' : 'Send Love Letter';
    document.getElementById('profileHeading').textContent = ar ? 'حسابي والإعدادات' : 'Profile & Settings';
    document.getElementById('saveProfileWebBtn').textContent = ar ? 'حفظ ومزامنة' : 'Save & Sync';
    applyLayoutMode();
  }
  setLabels(isArabic);

  layoutToggleBtn.addEventListener('click', () => {
    isDesktopMode = !isDesktopMode;
    applyLayoutMode();
  });

  document.getElementById('lightboxClose').addEventListener('click', () => lightbox.classList.add('hidden'));
  lightbox.addEventListener('click', (e) => { if (e.target === lightbox) lightbox.classList.add('hidden'); });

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
        await refreshState(true);
        clearInterval(stateTimer);
        stateTimer = setInterval(() => refreshState(false), 3000);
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
      renderMemories(d);
      renderNotes(d);
      renderCalendar(d);
      renderLetters(d);
      if (initProfileFields) populateProfileForm(d);
    } catch (_) {}
  }

  function populateProfileForm(d) {
    document.getElementById('profNameInput').value = d.me.displayName || '';
    document.getElementById('profNickInput').value = d.me.nickname || '';
    document.getElementById('profThemeSelect').value = d.themeMode || 'AUTO';
    document.getElementById('profLangSelect').value = d.languageMode === 'EN' ? 'EN' : 'AR_EG';
    document.getElementById('quickStatusInput').value = d.me.statusMessage || '';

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
    loadAuthMedia(document.getElementById('myAvatar'), d.me.avatarUrl, true);
    loadAuthMedia(document.getElementById('partnerAvatar'), d.partner.avatarUrl, true);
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

  function renderHome(d) {
    const coversBox = document.getElementById('homeCoversBox');
    const coversStrip = document.getElementById('homeCoversStrip');
    coversStrip.textContent = '';
    if (d.homeCovers && d.homeCovers.length > 0) {
      coversBox.classList.remove('hidden');
      for (const cov of d.homeCovers) {
        const img = document.createElement('img');
        img.className = 'hero-img';
        loadAuthMedia(img, cov.url, true);
        coversStrip.appendChild(img);
      }
    } else {
      coversBox.classList.add('hidden');
    }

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
    box.appendChild(makeInfoCard(d.me.name, [
      d.me.mood + ' ' + (d.me.statusMessage || ''),
      d.me.weather + ' ' + (d.me.weatherDisplay || '') + ' ' + (d.me.condition || ''),
      d.me.location
    ]));
    box.appendChild(makeInfoCard(d.partner.name, [
      d.partner.mood + ' ' + (d.partner.statusMessage || ''),
      d.partner.weather + ' ' + (d.partner.weatherDisplay || '') + ' ' + (d.partner.condition || ''),
      d.partner.location
    ]));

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

  function renderMessagesInto(box, messages, fullControls) {
    const wasBottom = Math.abs(box.scrollHeight - box.scrollTop - box.clientHeight) < 80;
    box.textContent = '';
    for (const m of messages) {
      const div = document.createElement('div');
      div.className = 'bubble ' + (m.senderId === 'ME' ? 'me' : 'partner');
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
        if (m.text) {
          const p = document.createElement('div');
          p.textContent = m.text;
          div.appendChild(p);
        }
        if ((m.msgType === 'IMAGE' || m.msgType === 'GIF_SELFIE') && m.mediaUrl) {
          const img = document.createElement('img');
          img.className = 'chat-img';
          loadAuthMedia(img, m.mediaUrl, true);
          div.appendChild(img);
        } else if (m.msgType === 'VIDEO' && m.mediaUrl) {
          const vid = document.createElement('video');
          vid.className = 'chat-video';
          vid.controls = true;
          loadAuthMedia(vid, m.mediaUrl, false);
          div.appendChild(vid);
        } else if (m.msgType === 'AUDIO' && m.mediaUrl) {
          const aud = document.createElement('audio');
          aud.controls = true;
          aud.style.marginTop = '6px';
          loadAuthMedia(aud, m.mediaUrl, false);
          div.appendChild(aud);
        } else if (m.msgType !== 'TEXT' && !m.text) {
          const tag = document.createElement('div');
          tag.textContent = '[' + (m.mediaName || m.msgType) + ']';
          div.appendChild(tag);
        }
      }
      const meta = document.createElement('div');
      meta.className = 'bubble-meta';
      const tm = document.createElement('span');
      tm.textContent = m.timeText;
      meta.appendChild(tm);
      if (m.isFavorite) {
        const star = document.createElement('span');
        star.textContent = '⭐';
        meta.appendChild(star);
      }
      div.appendChild(meta);

      if (fullControls && !m.recalled) {
        const acts = document.createElement('div');
        acts.className = 'bubble-actions';

        const rBtn = document.createElement('button');
        rBtn.type = 'button';
        rBtn.className = 'btn-outline btn-sm';
        rBtn.textContent = '↩';
        rBtn.onclick = () => {
          replyToMsg = m;
          document.getElementById('chatReplyText').textContent = (isArabic ? 'رد على: ' : 'Replying: ') + (m.text || m.msgType).slice(0, 35);
          document.getElementById('chatReplyBanner').classList.remove('hidden');
        };
        acts.appendChild(rBtn);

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

        if (m.senderId === 'ME') {
          const recBtn = document.createElement('button');
          recBtn.type = 'button';
          recBtn.className = 'btn-outline btn-sm';
          recBtn.textContent = isArabic ? 'سحب' : 'Recall';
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

  function renderChat(d) {
    const q = (document.getElementById('chatSearchInput').value || '').trim().toLowerCase();
    let list = d.messages || [];
    if (chatFavOnly) list = list.filter(m => m.isFavorite);
    if (q) list = list.filter(m => (m.text || '').toLowerCase().includes(q) || (m.mediaName || '').toLowerCase().includes(q));
    renderMessagesInto(document.getElementById('chatMessages'), list, true);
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
      acts.appendChild(fBtn);
      acts.appendChild(dBtn);
      const badge = n.isDraft ? ('[' + (isArabic ? 'مسودة' : 'Draft') + '] ') : '';
      list.appendChild(makeInfoCard(badge + (n.isFavorite ? '❤️ ' : '') + (n.title || '—'), [n.content, n.dateText], [acts]));
    }
  }

  function renderCalendar(d) {
    const list = document.getElementById('calendarList');
    list.textContent = '';
    for (const c of (d.calendar || [])) {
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
      list.appendChild(
        makeInfoCard(
          (c.kind === 'SPECIAL_DAY' ? '💞 ' : '📅 ') + c.title,
          [c.dateText + ' • ' + c.timeText, c.notes],
          [delBtn]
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
    ['home','chat','memories','notes','calendar','letters','profile'].forEach(t => {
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
    showToast(isArabic ? '💖 اتبعتت نبضة حب لشريكك!' : '💖 Heart pulse sent!');
  });
  document.getElementById('loveChatQuickBtn').addEventListener('click', async () => {
    await apiFetch('/api/chat/send', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        msgType: 'HEART_BURST',
        text: isArabic ? 'بحبك موت' : 'Love you lots!',
        stickerId: 'stk_love_you'
      })
    });
    showToast(isArabic ? '💞 اتبعتت بحبك موت!' : '💞 Love you lots sent!');
    await refreshState();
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
      body: JSON.stringify({ statusMessage: val })
    });
    showToast(isArabic ? '✓ اتحدثت حالتك' : '✓ Status updated');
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
  document.getElementById('chatSearchInput').addEventListener('input', () => {
    if (lastSnapshot) renderChat(lastSnapshot);
  });
  document.getElementById('chatFavOnlyBtn').addEventListener('click', () => {
    chatFavOnly = !chatFavOnly;
    document.getElementById('chatFavOnlyBtn').classList.toggle('btn', chatFavOnly);
    if (lastSnapshot) renderChat(lastSnapshot);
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
      body: JSON.stringify({ title: t.value.trim(), content: c.value.trim(), mode: md, isDraft: dr })
    });
    t.value = '';
    c.value = '';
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
        governorate: document.getElementById('profGovSelect').value,
        city: document.getElementById('profCitySelect').value,
        themeMode: document.getElementById('profThemeSelect').value,
        languageMode: document.getElementById('profLangSelect').value
      })
    });
    showToast(isArabic ? '✓ اتحفظت بياناتك واتزامنت' : '✓ Profile saved & synced');
    await refreshState(true);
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
