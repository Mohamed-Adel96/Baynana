package com.example.core.p2p

import android.content.Context
import android.os.Build
import android.util.Base64
import com.example.core.audio.VoiceCallEngine
import com.example.core.crypto.CryptoManager
import com.example.data.db.ActivityNotificationEntity
import com.example.data.db.BaynanaDatabase
import com.example.data.db.CalendarItemEntity
import com.example.data.db.ChatMessageEntity
import com.example.data.db.LoveLetterEntity
import com.example.data.db.MemoryPhotoEntity
import com.example.data.db.PendingSyncEntity
import com.example.data.db.SharedNoteEntity
import com.example.data.prefs.AppPreferencesStore
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

enum class TransportChannel {
    NONE,
    WIFI_LAN,
    BLUETOOTH
}

enum class VoiceCallStatus {
    IDLE,
    OUTGOING_RINGING,
    INCOMING_RINGING,
    ACTIVE
}

data class SasPromptState(
    val partnerName: String,
    val partnerPublicKeyBase64: String,
    val myCode15: String,
    val channel: TransportChannel,
    val handshake: HandshakePayload? = null
)

data class P2pUiState(
    val isConnected: Boolean = false,
    val isVerifiedSession: Boolean = false,
    val activeChannel: TransportChannel = TransportChannel.NONE,
    val connectedPeerLabel: String? = null,
    val localIp: String? = null,
    val localPort: Int = 0,
    val bluetoothEnabled: Boolean = false,
    val sasPrompt: SasPromptState? = null,
    val callStatus: VoiceCallStatus = VoiceCallStatus.IDLE,
    val connectionError: String? = null
)

class P2pSessionManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val db: BaynanaDatabase,
    private val prefs: AppPreferencesStore,
    val crypto: CryptoManager
) {
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val packetAdapter = moshi.adapter(SyncPacket::class.java)
    private val innerAdapter = moshi.adapter(InnerAction::class.java)
    private val qrAdapter = moshi.adapter(PairingQrPayload::class.java)
    private val chatAdapter = moshi.adapter(ChatSyncPayload::class.java)
    private val ackAdapter = moshi.adapter(AckSyncPayload::class.java)
    private val letterAdapter = moshi.adapter(LoveLetterSyncPayload::class.java)
    private val memoryAdapter = moshi.adapter(MemorySyncPayload::class.java)
    private val noteAdapter = moshi.adapter(NoteSyncPayload::class.java)
    private val calendarAdapter = moshi.adapter(CalendarSyncPayload::class.java)
    private val profileAdapter = moshi.adapter(ProfileSyncPayload::class.java)
    private val voiceAdapter = moshi.adapter(VoiceSignalPayload::class.java)

    private val _state = MutableStateFlow(P2pUiState())
    val state: StateFlow<P2pUiState> = _state.asStateFlow()

    private val _heartBurstEvents = MutableSharedFlow<Long>(extraBufferCapacity = 8)
    val heartBurstEvents: SharedFlow<Long> = _heartBurstEvents.asSharedFlow()

    @Volatile private var sessionKey: ByteArray? = null
    @Volatile private var pendingSessionKey: ByteArray? = null
    @Volatile private var activeChannel: TransportChannel = TransportChannel.NONE

    val wifiTransport: WifiP2pTransport = WifiP2pTransport(
        context = context,
        scope = scope,
        onPacketReceived = { json -> handleIncomingRawPacket(json, TransportChannel.WIFI_LAN) },
        onConnectionStateChanged = { connected, label ->
            handleTransportState(TransportChannel.WIFI_LAN, connected, label)
        },
        onConnectionError = { err ->
            _state.value = _state.value.copy(connectionError = err)
        },
        onServerListening = { ip, port ->
            _state.value = _state.value.copy(localIp = ip, localPort = port)
        }
    )

    val bluetoothTransport: BluetoothTransport = BluetoothTransport(
        context = context,
        scope = scope,
        onPacketReceived = { json -> handleIncomingRawPacket(json, TransportChannel.BLUETOOTH) },
        onConnectionStateChanged = { connected, label ->
            handleTransportState(TransportChannel.BLUETOOTH, connected, label)
        },
        onConnectionError = { err ->
            _state.value = _state.value.copy(connectionError = err)
        }
    )

    val voiceCallEngine = VoiceCallEngine(
        context = context,
        scope = scope,
        onOutgoingAudioFrame = { pcmBase64, seq ->
            sendVoiceAudioFrame(pcmBase64, seq)
        }
    )

    fun startLocalServices() {
        scope.launch(Dispatchers.IO) {
            val settings = prefs.settingsFlow.first()
            val label = settings.myDisplayName.ifBlank { settings.myDeviceId }
            wifiTransport.startServerAndAdvertise(label)
            wifiTransport.startDiscovery()
            if (bluetoothTransport.isBluetoothEnabled()) {
                bluetoothTransport.startServer()
                bluetoothTransport.refreshBondedDevices()
            }
            _state.value = _state.value.copy(
                localIp = wifiTransport.getLocalIpv4Address(),
                localPort = wifiTransport.getListeningPort(),
                bluetoothEnabled = bluetoothTransport.isBluetoothEnabled()
            )
        }
    }

    fun refreshDiscovery() {
        scope.launch(Dispatchers.IO) {
            if (!wifiTransport.isServerRunning()) {
                val settings = prefs.settingsFlow.first()
                val label = settings.myDisplayName.ifBlank { settings.myDeviceId }
                wifiTransport.startServerAndAdvertise(label)
            }
            wifiTransport.startDiscovery()
            if (bluetoothTransport.isBluetoothEnabled()) {
                bluetoothTransport.startDiscovery()
            }
            _state.value = _state.value.copy(
                localIp = wifiTransport.getLocalIpv4Address(),
                localPort = wifiTransport.getListeningPort(),
                bluetoothEnabled = bluetoothTransport.isBluetoothEnabled(),
                connectionError = null
            )
        }
    }

    fun clearConnectionError() {
        _state.value = _state.value.copy(connectionError = null)
    }

    suspend fun buildMyQrPayloadJson(): String {
        val settings = prefs.settingsFlow.first()
        val devId = prefs.ensureDeviceId()
        if (!wifiTransport.isServerRunning()) {
            val label = settings.myDisplayName.ifBlank { devId }
            wifiTransport.startServerAndAdvertise(label)
            repeat(12) {
                if (wifiTransport.getListeningPort() > 0) return@repeat
                delay(100)
            }
        }
        val payload = PairingQrPayload(
            deviceId = devId,
            displayName = settings.myDisplayName.ifBlank { Build.MODEL },
            publicKeyBase64 = crypto.getPublicKeyBase64(),
            host = wifiTransport.getLocalIpv4Address(),
            port = wifiTransport.getListeningPort(),
            bluetoothAddress = bluetoothTransport.getLocalAdapterAddress()
        )
        return qrAdapter.toJson(payload)
    }

    suspend fun buildShareablePairingCode(): String {
        val json = buildMyQrPayloadJson()
        val encoded = Base64.encodeToString(
            json.toByteArray(Charsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        return "$PAIRING_CODE_PREFIX$encoded"
    }

    fun connectUsingQrJson(qrJson: String): Boolean {
        val parsed = runCatching { qrAdapter.fromJson(qrJson.trim()) }.getOrNull() ?: run {
            _state.value = _state.value.copy(connectionError = "Invalid pairing QR / code")
            return false
        }
        _state.value = _state.value.copy(connectionError = null)
        // Do NOT save partner public key before 15-digit SAS verification completes on both devices.
        pendingSessionKey = null
        val host = parsed.host
        if (!host.isNullOrBlank() && parsed.port in 1..65535) {
            wifiTransport.connectToPeer(host.trim(), parsed.port)
            return true
        }
        val btAddr = parsed.bluetoothAddress?.takeIf { it.isNotBlank() }
            ?: bluetoothTransport.findPeerAddressByName(parsed.displayName)
        if (!btAddr.isNullOrBlank()) {
            bluetoothTransport.connectToAddress(btAddr)
            return true
        }
        _state.value = _state.value.copy(
            connectionError = "No reachable Wi-Fi IP or Bluetooth address found in pairing code"
        )
        return false
    }

    fun connectUsingPairingCode(rawInput: String): Boolean {
        val cleaned = rawInput
            .replace(Regex("[\\s\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069]"), "")
        if (cleaned.isBlank()) return false
        if (cleaned.startsWith(PAIRING_CODE_PREFIX, ignoreCase = true)) {
            val b64 = cleaned.substring(PAIRING_CODE_PREFIX.length)
            val json = runCatching {
                String(
                    Base64.decode(b64, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING),
                    Charsets.UTF_8
                )
            }.getOrElse {
                runCatching {
                    String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8)
                }.getOrNull()
            }
            if (!json.isNullOrBlank()) {
                return connectUsingQrJson(json)
            }
            _state.value = _state.value.copy(connectionError = "Invalid Baynana pairing code")
            return false
        }
        if (cleaned.startsWith("{")) {
            return connectUsingQrJson(cleaned)
        }
        val normalizedHostPort = normalizeHostString(cleaned)
        if (normalizedHostPort.contains(":")) {
            val parts = normalizedHostPort.split(":")
            val host = parts.getOrNull(0).orEmpty()
            val port = parts.getOrNull(1)?.toIntOrNull() ?: 0
            if (host.isNotBlank() && port in 1..65535) {
                connectWifiManual(host, port)
                return true
            }
        }
        _state.value = _state.value.copy(connectionError = "Unrecognized pairing code format")
        return false
    }

    fun connectWifiPeer(peer: DiscoveredWifiPeer) {
        _state.value = _state.value.copy(connectionError = null)
        wifiTransport.connectToPeer(peer.host, peer.port)
    }

    fun connectWifiManual(host: String, port: Int) {
        val normalizedInput = normalizeHostString(host.trim())
        val finalHost: String
        val finalPort: Int
        if (normalizedInput.contains(":") && port <= 0) {
            val parts = normalizedInput.split(":")
            finalHost = parts.getOrNull(0).orEmpty().trim()
            finalPort = parts.getOrNull(1)?.toIntOrNull() ?: 0
        } else {
            finalHost = normalizedInput.substringBefore(":").trim()
            finalPort = port
        }
        if (finalHost.isBlank() || finalPort !in 1..65535) {
            _state.value = _state.value.copy(connectionError = "Invalid IP address or port")
            return
        }
        _state.value = _state.value.copy(connectionError = null)
        wifiTransport.connectToPeer(finalHost, finalPort)
    }

    fun connectBluetoothPeer(peer: DiscoveredBluetoothPeer) {
        _state.value = _state.value.copy(connectionError = null)
        bluetoothTransport.connectToAddress(peer.address)
    }

    fun verifyAndConfirmPartnerCode(enteredCode15: String): Boolean {
        val prompt = _state.value.sasPrompt ?: return false
        if (!crypto.verifyPartner15DigitCode(prompt.partnerPublicKeyBase64, enteredCode15)) {
            return false
        }
        confirmVerifiedSession(prompt)
        return true
    }

    private fun normalizeHostString(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val d = Character.digit(ch, 10)
            if (d in 0..9) {
                sb.append(('0'.code + d).toChar())
            } else if (ch != '\u200E' && ch != '\u200F') {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun rejectSasVerification() {
        pendingSessionKey = null
        sessionKey = null
        _state.value = _state.value.copy(sasPrompt = null, isVerifiedSession = false)
        disconnectTransportOnly()
    }

    private fun confirmVerifiedSession(prompt: SasPromptState) {
        crypto.savePartnerPublicKey(prompt.partnerPublicKeyBase64)
        sessionKey = pendingSessionKey ?: crypto.deriveSharedSessionKey(prompt.partnerPublicKeyBase64)
        pendingSessionKey = null
        _state.value = _state.value.copy(
            sasPrompt = null,
            isVerifiedSession = true,
            connectedPeerLabel = prompt.partnerName
        )
        scope.launch(Dispatchers.IO) {
            prompt.handshake?.let { h ->
                prefs.updatePartnerFromSync(
                    name = h.displayName,
                    deviceModel = h.deviceModel,
                    mood = h.mood,
                    weather = h.weather,
                    locationLabel = h.locationLabel,
                    socialLinksJson = h.socialLinksJson
                )
            }
            flushPendingOutbox()
        }
    }

    fun disconnectTransportOnly() {
        voiceCallEngine.stopAudioStream()
        sessionKey = null
        pendingSessionKey = null
        wifiTransport.closeActiveSocket()
        bluetoothTransport.closeActiveSocket()
        _state.value = _state.value.copy(
            isConnected = false,
            isVerifiedSession = false,
            activeChannel = TransportChannel.NONE,
            connectedPeerLabel = null,
            sasPrompt = null,
            callStatus = VoiceCallStatus.IDLE
        )
    }

    fun unpairKeepLocalData() {
        scope.launch(Dispatchers.IO) {
            sendEncryptedAction(ACTION_DISCONNECT, UUID.randomUUID().toString(), "")
            crypto.savePartnerPublicKey(null)
            prefs.setDisconnected()
            sessionKey = null
            pendingSessionKey = null
            disconnectTransportOnly()
        }
    }

    private fun handleTransportState(channel: TransportChannel, connected: Boolean, label: String?) {
        if (connected) {
            activeChannel = channel
            _state.value = _state.value.copy(
                isConnected = true,
                activeChannel = channel,
                connectedPeerLabel = label,
                localIp = wifiTransport.getLocalIpv4Address(),
                localPort = wifiTransport.getListeningPort(),
                connectionError = null
            )
            sendHelloHandshake()
        } else if (activeChannel == channel) {
            activeChannel = TransportChannel.NONE
            voiceCallEngine.stopAudioStream()
            _state.value = _state.value.copy(
                isConnected = false,
                isVerifiedSession = false,
                activeChannel = TransportChannel.NONE,
                connectedPeerLabel = null,
                sasPrompt = null,
                callStatus = VoiceCallStatus.IDLE
            )
        }
    }

    private fun sendHelloHandshake() {
        scope.launch(Dispatchers.IO) {
            val s = prefs.settingsFlow.first()
            val devId = prefs.ensureDeviceId()
            val hello = HandshakePayload(
                deviceId = devId,
                displayName = s.myDisplayName.ifBlank { Build.MODEL },
                partnerNickname = s.partnerNickname,
                publicKeyBase64 = crypto.getPublicKeyBase64(),
                deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
                mood = s.myMood,
                weather = s.myWeather,
                locationLabel = s.myLocationLabel,
                socialLinksJson = prefs.serializeSocialLinks(s.mySocialLinks)
            )
            val pkt = SyncPacket(
                packetId = UUID.randomUUID().toString(),
                type = TYPE_HELLO,
                senderDeviceId = devId,
                handshake = hello
            )
            sendRawJson(packetAdapter.toJson(pkt))
        }
    }

    fun sendEncryptedAction(action: String, itemId: String, jsonBody: String, enqueueIfOffline: Boolean = true) {
        scope.launch(Dispatchers.IO) {
            val inner = InnerAction(action = action, itemId = itemId, jsonBody = jsonBody)
            val key = sessionKey
            val verified = _state.value.isConnected && _state.value.isVerifiedSession && key != null
            if (verified && key != null) {
                val sent = transmitEncryptedInner(inner, key)
                if (sent) {
                    if (action == ACTION_CHAT) {
                        db.chatDao().updateStatus(itemId, "DELIVERED")
                    }
                    return@launch
                }
            }
            if (enqueueIfOffline) {
                db.pendingSyncDao().enqueue(
                    PendingSyncEntity(
                        id = UUID.randomUUID().toString(),
                        action = action,
                        itemId = itemId,
                        jsonBody = jsonBody,
                        createdAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    private suspend fun transmitEncryptedInner(inner: InnerAction, key: ByteArray): Boolean {
        val devId = prefs.ensureDeviceId()
        val encrypted = crypto.encryptString(innerAdapter.toJson(inner), key)
        val pkt = SyncPacket(
            packetId = UUID.randomUUID().toString(),
            type = TYPE_E2EE,
            senderDeviceId = devId,
            encryptedPayload = encrypted
        )
        return sendRawJson(packetAdapter.toJson(pkt))
    }

    private suspend fun flushPendingOutbox() {
        val key = sessionKey ?: return
        val items = db.pendingSyncDao().getPending()
        for (item in items) {
            val inner = InnerAction(item.action, item.itemId, item.jsonBody)
            if (transmitEncryptedInner(inner, key)) {
                db.pendingSyncDao().remove(item.id)
                if (item.action == ACTION_CHAT) {
                    db.chatDao().updateStatus(item.itemId, "DELIVERED")
                }
            } else {
                break
            }
        }
    }

    private fun handleIncomingRawPacket(rawJson: String, channel: TransportChannel) {
        val pkt = runCatching { packetAdapter.fromJson(rawJson) }.getOrNull() ?: return
        when (pkt.type) {
            TYPE_HELLO -> {
                val h = pkt.handshake ?: return
                scope.launch(Dispatchers.IO) {
                    val savedKey = crypto.getSavedPartnerPublicKey()
                    val derivedKey = runCatching { crypto.deriveSharedSessionKey(h.publicKeyBase64) }.getOrNull()
                        ?: return@launch
                    val myCode15 = runCatching { crypto.computeMy15DigitCode(h.publicKeyBase64) }.getOrNull()
                        ?: return@launch

                    if (crypto.isSamePublicKeyConstantTime(savedKey, h.publicKeyBase64)) {
                        sessionKey = derivedKey
                        pendingSessionKey = null
                        prefs.updatePartnerFromSync(
                            name = h.displayName,
                            deviceModel = h.deviceModel,
                            mood = h.mood,
                            weather = h.weather,
                            locationLabel = h.locationLabel,
                            socialLinksJson = h.socialLinksJson
                        )
                        _state.value = _state.value.copy(
                            isVerifiedSession = true,
                            sasPrompt = null,
                            connectedPeerLabel = h.displayName
                        )
                        flushPendingOutbox()
                    } else {
                        // Strict gate: do NOT assign sessionKey or trust profile data until 15-digit code is verified
                        sessionKey = null
                        pendingSessionKey = derivedKey
                        _state.value = _state.value.copy(
                            isVerifiedSession = false,
                            connectedPeerLabel = h.displayName,
                            sasPrompt = SasPromptState(
                                partnerName = h.displayName,
                                partnerPublicKeyBase64 = h.publicKeyBase64,
                                myCode15 = myCode15,
                                channel = channel,
                                handshake = h
                            )
                        )
                    }
                }
            }
            TYPE_E2EE -> {
                // Reject encrypted packets until pairing verification has succeeded
                if (!_state.value.isVerifiedSession) return
                val enc = pkt.encryptedPayload ?: return
                val key = sessionKey ?: return
                val plain = runCatching { crypto.decryptString(enc, key) }.getOrNull() ?: return
                val inner = runCatching { innerAdapter.fromJson(plain) }.getOrNull() ?: return
                dispatchInnerAction(inner)
            }
        }
    }

    private fun dispatchInnerAction(inner: InnerAction) {
        scope.launch(Dispatchers.IO) {
            when (inner.action) {
                ACTION_CHAT -> {
                    val payload = chatAdapter.fromJson(inner.jsonBody) ?: return@launch
                    val savedPath = decodeMediaIfPresent(payload.id, payload.mediaBase64, payload.mediaName)
                    val entity = ChatMessageEntity(
                        id = payload.id,
                        senderId = "PARTNER",
                        msgType = payload.msgType,
                        text = payload.text,
                        stickerId = payload.stickerId,
                        localFilePath = savedPath,
                        mediaName = payload.mediaName,
                        replyToId = payload.replyToId,
                        status = "DELIVERED",
                        recalled = payload.recalled,
                        epochDay = payload.createdAt / 86_400_000L,
                        createdAt = payload.createdAt
                    )
                    db.chatDao().upsert(entity)
                    db.notificationDao().insert(
                        ActivityNotificationEntity(
                            id = UUID.randomUUID().toString(),
                            kind = "chat",
                            titleAr = "رسالة جديدة من شريكك",
                            titleEn = "New message from partner",
                            bodyAr = payload.text.ifBlank { "بعتلك وسائط أو ملصق جديد" },
                            bodyEn = payload.text.ifBlank { "Sent you a sticker or media" },
                            createdAt = System.currentTimeMillis()
                        )
                    )
                    sendEncryptedAction(
                        ACTION_ACK,
                        payload.id,
                        ackAdapter.toJson(AckSyncPayload(payload.id, "READ")),
                        enqueueIfOffline = false
                    )
                }
                ACTION_ACK -> {
                    val ack = ackAdapter.fromJson(inner.jsonBody) ?: return@launch
                    db.chatDao().updateStatus(ack.messageId, ack.status)
                }
                ACTION_RECALL -> {
                    db.chatDao().markRecalled(inner.itemId)
                }
                ACTION_LOVE_LETTER -> {
                    val l = letterAdapter.fromJson(inner.jsonBody) ?: return@launch
                    db.loveLetterDao().upsert(
                        LoveLetterEntity(
                            id = l.id,
                            senderId = "PARTNER",
                            senderName = l.senderName,
                            title = l.title,
                            body = l.body,
                            stationeryId = l.stationeryId,
                            musicTrackId = l.musicTrackId,
                            deliverAt = l.deliverAt,
                            isOpened = false,
                            createdAt = l.createdAt
                        )
                    )
                    db.notificationDao().insert(
                        ActivityNotificationEntity(
                            id = UUID.randomUUID().toString(),
                            kind = "letter",
                            titleAr = "جواب حب جديد وصل",
                            titleEn = "New Love Letter received",
                            bodyAr = l.title,
                            bodyEn = l.title,
                            createdAt = System.currentTimeMillis()
                        )
                    )
                }
                ACTION_MEMORY -> {
                    val m = memoryAdapter.fromJson(inner.jsonBody) ?: return@launch
                    val path = decodeMediaIfPresent(m.id, m.imageBase64, "${m.id}.jpg") ?: return@launch
                    db.memoryPhotoDao().upsert(
                        MemoryPhotoEntity(
                            id = m.id,
                            storyDateEpochDay = m.storyDateEpochDay,
                            albumName = m.albumName,
                            caption = m.caption,
                            localImagePath = path,
                            createdAt = m.createdAt,
                            updatedAt = m.updatedAt
                        )
                    )
                    db.notificationDao().insert(
                        ActivityNotificationEntity(
                            id = UUID.randomUUID().toString(),
                            kind = "memory",
                            titleAr = "صورة جديدة في ذكرياتكم",
                            titleEn = "New photo in Stories",
                            bodyAr = m.caption.ifBlank { m.albumName },
                            bodyEn = m.caption.ifBlank { m.albumName },
                            createdAt = System.currentTimeMillis()
                        )
                    )
                }
                ACTION_NOTE -> {
                    val n = noteAdapter.fromJson(inner.jsonBody) ?: return@launch
                    db.sharedNoteDao().upsert(
                        SharedNoteEntity(
                            id = n.id,
                            title = n.title,
                            content = n.content,
                            mode = n.mode,
                            authorId = "PARTNER",
                            displayEpochDay = n.displayEpochDay,
                            isDraft = false,
                            updatedAt = n.updatedAt
                        )
                    )
                }
                ACTION_CALENDAR -> {
                    val c = calendarAdapter.fromJson(inner.jsonBody) ?: return@launch
                    if (c.showOnHome && c.kind == "SPECIAL_DAY") {
                        db.calendarDao().clearHomePins()
                    }
                    db.calendarDao().upsert(
                        CalendarItemEntity(
                            id = c.id,
                            kind = c.kind,
                            title = c.title,
                            notes = c.notes,
                            epochDay = c.epochDay,
                            timeMinutes = c.timeMinutes,
                            countFromDayOne = c.countFromDayOne,
                            repeatAnnually = c.repeatAnnually,
                            showOnHome = c.showOnHome,
                            colorTag = c.colorTag,
                            updatedAt = c.updatedAt
                        )
                    )
                }
                ACTION_PROFILE -> {
                    val p = profileAdapter.fromJson(inner.jsonBody) ?: return@launch
                    prefs.updatePartnerFromSync(
                        name = p.displayName,
                        deviceModel = "",
                        mood = p.mood,
                        weather = p.weather,
                        locationLabel = p.locationLabel,
                        socialLinksJson = p.socialLinksJson
                    )
                }
                ACTION_HEART_BURST -> {
                    _heartBurstEvents.tryEmit(System.currentTimeMillis())
                }
                ACTION_VOICE_SIGNAL -> {
                    val v = voiceAdapter.fromJson(inner.jsonBody) ?: return@launch
                    when (v.command) {
                        "OFFER" -> _state.value = _state.value.copy(callStatus = VoiceCallStatus.INCOMING_RINGING)
                        "ACCEPT" -> {
                            _state.value = _state.value.copy(callStatus = VoiceCallStatus.ACTIVE)
                            voiceCallEngine.startAudioStream()
                        }
                        "REJECT", "END" -> {
                            voiceCallEngine.stopAudioStream()
                            _state.value = _state.value.copy(callStatus = VoiceCallStatus.IDLE)
                        }
                        "AUDIO" -> {
                            v.audioBase64?.let { voiceCallEngine.playIncomingAudioFrame(it) }
                        }
                    }
                }
                ACTION_DISCONNECT -> {
                    prefs.setDisconnected()
                    db.notificationDao().insert(
                        ActivityNotificationEntity(
                            id = UUID.randomUUID().toString(),
                            kind = "system",
                            titleAr = "تم فك الارتباط من طرف الشريك",
                            titleEn = "Partner disconnected",
                            bodyAr = "بياناتك محفوظة محلياً بأمان وتقدر تصدّر نسخة احتياطية",
                            bodyEn = "Your local archive remains safely preserved on this device",
                            createdAt = System.currentTimeMillis()
                        )
                    )
                }
            }
        }
    }

    fun startVoiceCallOffer() {
        _state.value = _state.value.copy(callStatus = VoiceCallStatus.OUTGOING_RINGING)
        sendEncryptedAction(
            ACTION_VOICE_SIGNAL,
            "call",
            voiceAdapter.toJson(VoiceSignalPayload("OFFER")),
            enqueueIfOffline = false
        )
    }

    fun acceptIncomingCall() {
        _state.value = _state.value.copy(callStatus = VoiceCallStatus.ACTIVE)
        sendEncryptedAction(
            ACTION_VOICE_SIGNAL,
            "call",
            voiceAdapter.toJson(VoiceSignalPayload("ACCEPT")),
            enqueueIfOffline = false
        )
        voiceCallEngine.startAudioStream()
    }

    fun endOrRejectVoiceCall() {
        voiceCallEngine.stopAudioStream()
        _state.value = _state.value.copy(callStatus = VoiceCallStatus.IDLE)
        sendEncryptedAction(
            ACTION_VOICE_SIGNAL,
            "call",
            voiceAdapter.toJson(VoiceSignalPayload("END")),
            enqueueIfOffline = false
        )
    }

    private fun sendVoiceAudioFrame(pcmBase64: String, seq: Long) {
        if (_state.value.callStatus != VoiceCallStatus.ACTIVE) return
        val key = sessionKey ?: return
        val inner = InnerAction(
            action = ACTION_VOICE_SIGNAL,
            itemId = "audio",
            jsonBody = voiceAdapter.toJson(VoiceSignalPayload("AUDIO", pcmBase64, seq))
        )
        scope.launch(Dispatchers.IO) {
            transmitEncryptedInner(inner, key)
        }
    }

    private fun decodeMediaIfPresent(id: String, base64: String?, name: String?): String? {
        if (base64.isNullOrBlank()) return null
        return runCatching {
            val bytes = Base64.decode(base64, Base64.NO_WRAP)
            if (bytes.size > 25 * 1024 * 1024) return null
            val baseDir = File(context.filesDir, "received_media").apply { mkdirs() }
            val safeId = id.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(40)
            val safeName = (name ?: "media.bin").replace(Regex("[^a-zA-Z0-9._-]"), "_").take(64)
            val target = File(baseDir, "${safeId}_$safeName")
            val baseCanonical = baseDir.canonicalPath + File.separator
            if (!target.canonicalPath.startsWith(baseCanonical)) return null
            target.writeBytes(bytes)
            target.absolutePath
        }.getOrNull()
    }

    private fun sendRawJson(json: String): Boolean {
        return when (activeChannel) {
            TransportChannel.WIFI_LAN -> wifiTransport.sendPacketJson(json)
            TransportChannel.BLUETOOTH -> bluetoothTransport.sendPacketJson(json)
            TransportChannel.NONE -> false
        }
    }

    companion object {
        const val PAIRING_CODE_PREFIX = "BAYNANA1:"

        const val TYPE_HELLO = "HELLO"
        const val TYPE_E2EE = "E2EE"

        const val ACTION_CHAT = "CHAT"
        const val ACTION_ACK = "ACK"
        const val ACTION_RECALL = "RECALL"
        const val ACTION_LOVE_LETTER = "LOVE_LETTER"
        const val ACTION_MEMORY = "MEMORY"
        const val ACTION_NOTE = "NOTE"
        const val ACTION_CALENDAR = "CALENDAR"
        const val ACTION_PROFILE = "PROFILE"
        const val ACTION_HEART_BURST = "HEART_BURST"
        const val ACTION_VOICE_SIGNAL = "VOICE"
        const val ACTION_DISCONNECT = "DISCONNECT"
    }
}
