package com.example.core.p2p

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.util.Base64
import androidx.core.graphics.scale
import com.example.core.audio.VoiceCallEngine
import com.example.core.chat.ChatMediaAttachment
import com.example.core.chat.ChatMediaBatchUtils
import com.example.core.crypto.CryptoManager
import com.example.core.crypto.DoubleRatchetEngine
import com.example.core.crypto.HybridPostQuantumCrypto
import com.example.core.crypto.ParanoiaC4Cipher
import com.example.core.time.EpochDayUtils
import com.example.data.db.ActivityNotificationEntity
import com.example.data.db.AlbumEntity
import com.example.data.db.BaynanaDatabase
import com.example.data.db.CalendarItemEntity
import com.example.data.db.ChatMessageEntity
import com.example.data.db.LoveLetterEntity
import com.example.data.db.MemoryPhotoEntity
import com.example.data.db.PendingSyncEntity
import com.example.data.db.SharedNoteEntity
import com.example.data.prefs.AppPreferencesStore
import com.example.data.prefs.HomeCoverEntry
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

enum class TransportChannel {
    NONE,
    WIFI_LAN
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
    val isPartnerForeground: Boolean = true,
    val activeChannel: TransportChannel = TransportChannel.NONE,
    val connectedPeerLabel: String? = null,
    val localIp: String? = null,
    val zeroTierIp: String? = null,
    val localPort: Int = 0,
    val sasPrompt: SasPromptState? = null,
    val callStatus: VoiceCallStatus = VoiceCallStatus.IDLE,
    val isVideoCall: Boolean = false,
    val isLocalVideoEnabled: Boolean = false,
    val isRemoteVideoEnabled: Boolean = false,
    val isScreenSharing: Boolean = false,
    val isFrontCamera: Boolean = true,
    val callStartedAtMs: Long = 0L,
    val isCallRingbackActive: Boolean = false,
    val connectionError: String? = null,
    val isPostQuantumActive: Boolean = false,
    val isDoubleRatchetActive: Boolean = false
) {
    val isPartnerOnline: Boolean
        get() = isConnected && isVerifiedSession
}

data class WebIncomingMediaSnapshot(
    val audioSeq: Long,
    val audioFramesBase64: List<String>,
    val videoSeq: Long,
    val videoFrameBase64: String
)

internal fun computeReconnectSleepMs(
    isConnected: Boolean,
    isVerifiedSession: Boolean,
    hasSasPrompt: Boolean,
    hasSavedPartner: Boolean,
    isAppForeground: Boolean,
    isPairingUiActive: Boolean,
    inCall: Boolean,
    offlineLoopCount: Int
): Long {
    return when {
        isConnected && !isVerifiedSession && !hasSasPrompt && hasSavedPartner -> 3_000L
        isConnected && (isAppForeground || inCall) -> 15_000L
        isConnected -> 75_000L
        !isConnected && !hasSasPrompt && hasSavedPartner -> when {
            isPairingUiActive -> 4_000L
            isAppForeground -> when (offlineLoopCount) {
                0, 1 -> 5_000L
                2 -> 8_000L
                3 -> 12_000L
                else -> 15_000L
            }
            else -> when (offlineLoopCount) {
                0 -> 20_000L
                1 -> 45_000L
                2 -> 90_000L
                3 -> 180_000L
                else -> 300_000L
            }
        }
        else -> 30_000L
    }
}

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
    private val chatEditAdapter = moshi.adapter(ChatEditSyncPayload::class.java)
    private val presenceAdapter = moshi.adapter(PresenceSyncPayload::class.java)
    private val typingAdapter = moshi.adapter(TypingSyncPayload::class.java)
    private val ackAdapter = moshi.adapter(AckSyncPayload::class.java)
    private val letterAdapter = moshi.adapter(LoveLetterSyncPayload::class.java)
    private val memoryAdapter = moshi.adapter(MemorySyncPayload::class.java)
    private val memoryMetaAdapter = moshi.adapter(MemoryMetaSyncPayload::class.java)
    private val noteAdapter = moshi.adapter(NoteSyncPayload::class.java)
    private val calendarAdapter = moshi.adapter(CalendarSyncPayload::class.java)
    private val profileAdapter = moshi.adapter(ProfileSyncPayload::class.java)
    private val homeCoverAdapter = moshi.adapter(HomeCoverSyncPayload::class.java)
    private val deleteAdapter = moshi.adapter(DeleteSyncPayload::class.java)
    private val voiceAdapter = moshi.adapter(VoiceSignalPayload::class.java)
    private val pairConfirmedAdapter = moshi.adapter(PairConfirmedPayload::class.java)
    private val endpointAdapter = moshi.adapter(EndpointSyncPayload::class.java)
    private val albumAdapter = moshi.adapter(AlbumSyncPayload::class.java)

    private val _state = MutableStateFlow(P2pUiState())
    val state: StateFlow<P2pUiState> = _state.asStateFlow()

    private val burstSeq = AtomicLong(1L)
    private val _heartBurstEvents = MutableSharedFlow<Long>(extraBufferCapacity = 16)
    val heartBurstEvents: SharedFlow<Long> = _heartBurstEvents.asSharedFlow()

    private val _messageReadEvents = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val messageReadEvents: SharedFlow<String> = _messageReadEvents.asSharedFlow()

    private val _partnerTyping = MutableStateFlow(false)
    val partnerTyping: StateFlow<Boolean> = _partnerTyping.asStateFlow()
    private var typingTimeoutJob: Job? = null

    private val _callOfflineEvents = MutableSharedFlow<Long>(extraBufferCapacity = 8)
    val callOfflineEvents: SharedFlow<Long> = _callOfflineEvents.asSharedFlow()

    private val _lastCallOfflineAtMs = MutableStateFlow(0L)
    val lastCallOfflineAtMs: StateFlow<Long> = _lastCallOfflineAtMs.asStateFlow()

    private val _callEndedEvents = MutableSharedFlow<Long>(extraBufferCapacity = 8)
    val callEndedEvents: SharedFlow<Long> = _callEndedEvents.asSharedFlow()

    private val _lastCallEndedAtMs = MutableStateFlow(0L)
    val lastCallEndedAtMs: StateFlow<Long> = _lastCallEndedAtMs.asStateFlow()

    private val _backgroundAlerts = MutableSharedFlow<ActivityNotificationEntity>(extraBufferCapacity = 32)
    val backgroundAlerts: SharedFlow<ActivityNotificationEntity> = _backgroundAlerts.asSharedFlow()

    private val _pairingSuccessEvents = MutableSharedFlow<Long>(extraBufferCapacity = 8)
    val pairingSuccessEvents: SharedFlow<Long> = _pairingSuccessEvents.asSharedFlow()

    private val _partnerDisconnectPrompt = MutableStateFlow(false)
    val partnerDisconnectPrompt: StateFlow<Boolean> = _partnerDisconnectPrompt.asStateFlow()

    private val _remoteVideoFrame = MutableStateFlow<ByteArray?>(null)
    val remoteVideoFrame: StateFlow<ByteArray?> = _remoteVideoFrame.asStateFlow()

    private val webMediaLock = Any()
    private val webIncomingAudioBuffer = ArrayDeque<Pair<Long, String>>()
    @Volatile private var webIncomingAudioSeq: Long = 0L
    @Volatile private var webIncomingVideoSeq: Long = 0L
    @Volatile private var webIncomingVideoBase64: String = ""

    private val serviceMutex = Mutex()
    private val outboxMutex = Mutex()
    private val relayPullMutex = Mutex()
    private val processedRelayEnvelopeIds = LinkedHashSet<String>()
    @Volatile private var networkCallbackRegistered: Boolean = false
    @Volatile private var networkTopologyJob: Job? = null

    @Volatile private var sessionKey: ByteArray? = null
    @Volatile private var pendingSessionKey: ByteArray? = null
    @Volatile private var activeDoubleRatchet: DoubleRatchetEngine? = null
    @Volatile private var pendingRatchet: DoubleRatchetEngine? = null
    @Volatile private var myHandshakeEphemX25519: HybridPostQuantumCrypto.RawKeyPair? = null
    @Volatile private var peerHandshakeSnapshot: HandshakePayload? = null
    @Volatile private var kemInitiatedForSession: Boolean = false
    @Volatile private var activeSessionEpoch: Long = 1L
    private val ratchetInitLock = Any()
    @Volatile private var activeChannel: TransportChannel = TransportChannel.NONE
    @Volatile private var lastRemoteIp: String? = null
    private val earlyE2eeBuffer = ArrayDeque<Triple<String, RatchetHeaderPayload?, String>>()
    private var autoReconnectJob: Job? = null
    private var peerObserverJob: Job? = null
    private val reconnectWakeSignal = Channel<Unit>(capacity = Channel.CONFLATED)
    @Volatile private var outboxMightHaveItems: Boolean = true
    @Volatile private var lastAutoAttemptMs: Long = 0L
    @Volatile private var lastVideoSentMs: Long = 0L
    @Volatile private var lastRemoteVideoSeq: Long = -1L
    @Volatile private var localVideoSessionEpoch: Long = 0L
    @Volatile private var lastVideoOffAtMs: Long = 0L
    @Volatile private var lastRemoteVideoFrameAtMs: Long = 0L
    private var videoStaleWatchdogJob: Job? = null
    @Volatile private var lastRemotePacketAtMs: Long = 0L
    @Volatile private var isChatScreenActive: Boolean = false
    @Volatile private var isPairingUiActive: Boolean = false
    @Volatile private var isAppForegroundLocal: Boolean = true
    @Volatile private var callInitiatedByMe: Boolean = false

    private val audioSendChannel = Channel<Pair<String, Long>>(
        capacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    private val videoSendChannel = Channel<Triple<ByteArray, Long, Long>>(
        capacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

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
            _state.value = _state.value.copy(
                localIp = ip,
                zeroTierIp = wifiTransport.getZeroTierIpv4Address(),
                localPort = port
            )
        }
    )

    val voiceCallEngine = VoiceCallEngine(
        context = context,
        scope = scope,
        onOutgoingAudioFrame = { pcmBase64, seq ->
            sendVoiceAudioFrame(pcmBase64, seq)
        }
    )

    init {
        scope.launch(Dispatchers.IO) {
            for ((pcmBase64, seq) in audioSendChannel) {
                if (_state.value.callStatus != VoiceCallStatus.ACTIVE) continue
                val key = sessionKey ?: continue
                val inner = InnerAction(
                    action = ACTION_VOICE_SIGNAL,
                    itemId = "audio",
                    jsonBody = voiceAdapter.toJson(VoiceSignalPayload("AUDIO", pcmBase64, seq))
                )
                transmitEncryptedInner(inner, key)
            }
        }
        scope.launch(Dispatchers.IO) {
            for ((jpegBytes, seq, epoch) in videoSendChannel) {
                val st = _state.value
                if (st.callStatus != VoiceCallStatus.ACTIVE || (!st.isLocalVideoEnabled && !st.isScreenSharing)) continue
                if (epoch != localVideoSessionEpoch) continue
                val key = sessionKey ?: continue
                val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
                val stCheck = _state.value
                if (stCheck.callStatus != VoiceCallStatus.ACTIVE || (!stCheck.isLocalVideoEnabled && !stCheck.isScreenSharing) || epoch != localVideoSessionEpoch) continue
                val inner = InnerAction(
                    action = ACTION_VOICE_SIGNAL,
                    itemId = "video",
                    jsonBody = voiceAdapter.toJson(VoiceSignalPayload(command = "VIDEO_FRAME", sequence = seq, videoBase64 = b64))
                )
                transmitEncryptedInner(inner, key)
            }
        }
        scope.launch {
            _state
                .map { it.callStatus != VoiceCallStatus.IDLE || it.isScreenSharing }
                .distinctUntilChanged()
                .collect { activeCallOrShare ->
                    wifiTransport.setCallLowLatencyLock(activeCallOrShare)
                }
        }
        scope.launch {
            _state
                .map { it.isConnected && it.isVerifiedSession }
                .distinctUntilChanged()
                .collect { verifiedConnected ->
                    if (verifiedConnected) {
                        wifiTransport.pauseDiscoveryForConnectedSession()
                    } else if (isAppForegroundLocal || isPairingUiActive) {
                        reconnectWakeSignal.trySend(Unit)
                    }
                }
        }
    }

    fun setPairingUiActive(active: Boolean) {
        isPairingUiActive = active
    }

    fun clearPartnerDisconnectPrompt() {
        _partnerDisconnectPrompt.value = false
    }

    fun confirmPartnerDisconnectKeepData() {
        _partnerDisconnectPrompt.value = false
        scope.launch(Dispatchers.IO) {
            crypto.savePartnerPublicKey(null)
            crypto.savePendingUnpairPartnerKey(null)
            prefs.saveLastPartnerEndpoint("", 0, "")
            prefs.setDisconnected()
            disconnectTransportOnly()
        }
    }

    fun startLocalServices() {
        registerNetworkMonitor()
        scope.launch(Dispatchers.IO) {
            runCatching {
                serviceMutex.withLock {
                    val settings = prefs.settingsFlow.first()
                    val label = settings.myDisplayName.ifBlank { Build.MODEL }
                    if (!wifiTransport.isServerRunning()) {
                        wifiTransport.startServerAndAdvertise(label)
                    } else {
                        wifiTransport.updateAdvertisedName(label)
                    }
                    wifiTransport.startDiscovery()
                    _state.value = _state.value.copy(
                        localIp = wifiTransport.getLocalIpv4Address(),
                        zeroTierIp = wifiTransport.getZeroTierIpv4Address(),
                        localPort = wifiTransport.getListeningPort()
                    )
                    startAutoReconnectMonitor()
                }
            }
        }
    }

    private fun registerNetworkMonitor() {
        if (networkCallbackRegistered) return
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        runCatching {
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    onNetworkTopologyChanged()
                }

                override fun onLost(network: Network) {
                    onNetworkTopologyChanged()
                }

                override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                    onNetworkTopologyChanged()
                }
            }
            val request = NetworkRequest.Builder()
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .build()
            cm.registerNetworkCallback(request, callback)
            networkCallbackRegistered = true
        }
    }

    private fun onNetworkTopologyChanged() {
        wifiTransport.invalidateIpCache()
        networkTopologyJob?.cancel()
        networkTopologyJob = scope.launch(Dispatchers.IO) {
            delay(450)
            val newLocal = wifiTransport.getLocalIpv4Address()
            val newZt = wifiTransport.getZeroTierIpv4Address()
            val newPort = wifiTransport.getListeningPort()
            val latest = _state.value
            val endpointChanged = latest.localIp != newLocal || latest.zeroTierIp != newZt || latest.localPort != newPort
            if (endpointChanged) {
                _state.value = latest.copy(
                    localIp = newLocal,
                    zeroTierIp = newZt,
                    localPort = newPort
                )
            }
            if (crypto.getSavedPartnerPublicKey() != null) {
                if (endpointChanged && latest.isConnected && latest.isVerifiedSession) {
                    sendEncryptedAction(
                        ACTION_ENDPOINT_UPDATE,
                        "endpoint",
                        endpointAdapter.toJson(
                            EndpointSyncPayload(
                                localIp = newLocal,
                                zeroTierIp = newZt,
                                listeningPort = newPort
                            )
                        ),
                        enqueueIfOffline = false
                    )
                }
                pullFromPrivateRelayIfEnabled()
                flushOutboxToPrivateRelayIfEnabled()
                if (!_state.value.isConnected) {
                    reconnectWakeSignal.trySend(Unit)
                    attemptAutoReconnectToPairedPartner(forceImmediate = true)
                }
            }
        }
    }

    private fun isActivelyViewingChat(): Boolean = isAppForegroundLocal && isChatScreenActive

    private fun flushReadReceiptsIfViewingChat() {
        if (!isActivelyViewingChat()) return
        scope.launch(Dispatchers.IO) {
            if (!isActivelyViewingChat()) return@launch
            val unreadIds = db.chatDao().getUnreadPartnerMessageIds()
            if (unreadIds.isNotEmpty()) {
                db.chatDao().markAllIncomingAsRead()
                unreadIds.forEach { msgId ->
                    sendEncryptedAction(
                        ACTION_ACK,
                        msgId,
                        ackAdapter.toJson(AckSyncPayload(msgId, "READ")),
                        enqueueIfOffline = true
                    )
                }
            }
        }
    }

    fun setChatScreenActive(active: Boolean) {
        isChatScreenActive = active
        if (active) {
            flushReadReceiptsIfViewingChat()
        }
    }

    fun updateAdvertisedDeviceName(name: String) {
        scope.launch(Dispatchers.IO) {
            val label = name.trim().ifBlank { Build.MODEL }
            if (!wifiTransport.isServerRunning()) {
                wifiTransport.startServerAndAdvertise(label)
            } else {
                wifiTransport.updateAdvertisedName(label)
            }
        }
    }

    fun onAppForegrounded() {
        isAppForegroundLocal = true
        flushReadReceiptsIfViewingChat()
        scope.launch(Dispatchers.IO) {
            runCatching {
                serviceMutex.withLock {
                    val settings = prefs.settingsFlow.first()
                    val label = settings.myDisplayName.ifBlank { Build.MODEL }
                    if (!wifiTransport.isServerRunning()) {
                        wifiTransport.startServerAndAdvertise(label)
                        wifiTransport.startDiscovery()
                    } else {
                        wifiTransport.updateAdvertisedName(label)
                        if (!_state.value.isConnected) {
                            wifiTransport.startDiscovery()
                        }
                    }
                    if (!_state.value.isConnected) {
                        wifiTransport.sendDiscoveryBeaconBurst()
                    }
                    _state.value = _state.value.copy(
                        localIp = wifiTransport.getLocalIpv4Address(),
                        zeroTierIp = wifiTransport.getZeroTierIpv4Address(),
                        localPort = wifiTransport.getListeningPort()
                    )
                }
                if (crypto.getSavedPartnerPublicKey() != null) {
                    pullFromPrivateRelayIfEnabled()
                    flushOutboxToPrivateRelayIfEnabled()
                }
                if (_state.value.isConnected && _state.value.isVerifiedSession) {
                    val key = sessionKey
                    if (key != null) {
                        transmitEncryptedInner(
                            InnerAction(
                                action = ACTION_PRESENCE,
                                itemId = "presence",
                                jsonBody = presenceAdapter.toJson(PresenceSyncPayload(online = true))
                            ),
                            key
                        )
                    }
                } else if (!_state.value.isConnected && crypto.getSavedPartnerPublicKey() != null) {
                    reconnectWakeSignal.trySend(Unit)
                    attemptAutoReconnectToPairedPartner(forceImmediate = true)
                }
            }
        }
    }

    fun onAppBackgrounded() {
        isAppForegroundLocal = false
        scope.launch(Dispatchers.IO) {
            val key = sessionKey
            if (_state.value.isConnected && _state.value.isVerifiedSession && key != null && !_state.value.isScreenSharing) {
                transmitEncryptedInner(
                    InnerAction(
                        action = ACTION_PRESENCE,
                        itemId = "presence",
                        jsonBody = presenceAdapter.toJson(PresenceSyncPayload(online = false))
                    ),
                    key
                )
            }
            if (!isPairingUiActive && _state.value.callStatus == VoiceCallStatus.IDLE) {
                wifiTransport.pauseDiscoveryForConnectedSession()
            } else if (_state.value.isVerifiedSession || crypto.getSavedPartnerPublicKey() == null) {
                wifiTransport.pauseDiscoveryForConnectedSession()
            } else {
                wifiTransport.releaseMulticastLock()
            }
        }
    }

    private fun startAutoReconnectMonitor() {
        if (peerObserverJob == null || peerObserverJob?.isActive != true) {
            peerObserverJob = scope.launch(Dispatchers.IO) {
                wifiTransport.discoveredPeers.collect { peers ->
                    if (peers.isNotEmpty() &&
                        !_state.value.isConnected &&
                        _state.value.sasPrompt == null &&
                        crypto.getSavedPartnerPublicKey() != null
                    ) {
                        reconnectWakeSignal.trySend(Unit)
                        attemptAutoReconnectToPairedPartner(forceImmediate = true)
                    }
                }
            }
        }
        if (autoReconnectJob == null || autoReconnectJob?.isActive != true) {
            autoReconnectJob = scope.launch(Dispatchers.IO) {
                var offlineLoopCount = 0
                var unverifiedTicks = 0
                while (isActive) {
                    val cur = _state.value
                    val hasSavedPartner = crypto.getSavedPartnerPublicKey() != null
                    val inCall = cur.callStatus != VoiceCallStatus.IDLE
                    val sleepMs = computeReconnectSleepMs(
                        isConnected = cur.isConnected,
                        isVerifiedSession = cur.isVerifiedSession,
                        hasSasPrompt = cur.sasPrompt != null,
                        hasSavedPartner = hasSavedPartner,
                        isAppForeground = isAppForegroundLocal,
                        isPairingUiActive = isPairingUiActive,
                        inCall = inCall,
                        offlineLoopCount = offlineLoopCount
                    )
                    val wokenBySignal = withTimeoutOrNull(sleepMs) { reconnectWakeSignal.receive() } != null
                    if (wokenBySignal && !_state.value.isConnected) {
                        offlineLoopCount = 0
                    }

                    if (_state.value.isConnected) {
                        offlineLoopCount = 0
                        if (!_state.value.isVerifiedSession &&
                            _state.value.sasPrompt == null &&
                            crypto.getSavedPartnerPublicKey() != null
                        ) {
                            unverifiedTicks++
                            if (unverifiedTicks == 1) {
                                sendHelloHandshake()
                            } else if (unverifiedTicks >= 3) {
                                unverifiedTicks = 0
                                wifiTransport.closeActiveSocket()
                                attemptAutoReconnectToPairedPartner(forceImmediate = true)
                                continue
                            }
                        } else {
                            unverifiedTicks = 0
                        }
                        val lastSeen = lastRemotePacketAtMs
                        val staleTimeoutMs = if (isAppForegroundLocal || _state.value.callStatus != VoiceCallStatus.IDLE) {
                            35_000L
                        } else {
                            150_000L
                        }
                        if (lastSeen > 0L && System.currentTimeMillis() - lastSeen > staleTimeoutMs) {
                            wifiTransport.closeActiveSocket()
                            if (crypto.getSavedPartnerPublicKey() != null) {
                                attemptAutoReconnectToPairedPartner(forceImmediate = true)
                            }
                        } else {
                            val devId = prefs.ensureDeviceId()
                            val pingPkt = SyncPacket(
                                packetId = UUID.randomUUID().toString(),
                                type = TYPE_PING,
                                senderDeviceId = devId
                            )
                            val pingOk = sendRawJson(packetAdapter.toJson(pingPkt))
                            if (!pingOk && crypto.getSavedPartnerPublicKey() != null) {
                                attemptAutoReconnectToPairedPartner(forceImmediate = true)
                            } else if (_state.value.isVerifiedSession) {
                                if (outboxMightHaveItems) {
                                    flushPendingOutbox()
                                }
                                pullFromPrivateRelayIfEnabled()
                            }
                        }
                    } else if (_state.value.sasPrompt == null &&
                        crypto.getSavedPartnerPublicKey() != null
                    ) {
                        unverifiedTicks = 0
                        offlineLoopCount++
                        val allowActiveDiscovery = isAppForegroundLocal || isPairingUiActive
                        val sOffline = prefs.settingsFlow.first()
                        if (!wifiTransport.isServerRunning()) {
                            wifiTransport.startServerAndAdvertise(sOffline.myDisplayName.ifBlank { Build.MODEL })
                            if (allowActiveDiscovery) {
                                wifiTransport.startDiscovery(acquireMulticast = true, forceRestart = true)
                            }
                        } else if (allowActiveDiscovery && (!wifiTransport.isDiscovering() || offlineLoopCount % 4 == 0)) {
                            wifiTransport.startDiscovery(acquireMulticast = true, forceRestart = false)
                        }
                        val newIp = wifiTransport.getLocalIpv4Address()
                        val newZt = wifiTransport.getZeroTierIpv4Address()
                        val newPort = wifiTransport.getListeningPort()
                        if (allowActiveDiscovery) {
                            wifiTransport.sendDiscoveryBeaconBurst()
                            if (!newZt.isNullOrBlank() && sOffline.lastPartnerZeroTierHost.isNotBlank()) {
                                wifiTransport.sendBeaconToDirectHost(sOffline.lastPartnerZeroTierHost)
                            }
                        } else {
                            wifiTransport.pauseDiscoveryForConnectedSession()
                        }
                        val latest = _state.value
                        if (latest.localIp != newIp || latest.zeroTierIp != newZt || latest.localPort != newPort) {
                            _state.value = latest.copy(
                                localIp = newIp,
                                zeroTierIp = newZt,
                                localPort = newPort
                            )
                        }
                        attemptAutoReconnectToPairedPartner(forceImmediate = wokenBySignal)
                        flushOutboxToPrivateRelayIfEnabled()
                        pullFromPrivateRelayIfEnabled()
                    } else {
                        unverifiedTicks = 0
                    }
                }
            }
        }
    }

    private suspend fun attemptAutoReconnectToPairedPartner(forceImmediate: Boolean) {
        if (_state.value.isConnected || _state.value.sasPrompt != null) return
        val savedPartnerKey = crypto.getSavedPartnerPublicKey() ?: return
        if (!forceImmediate && wifiTransport.isConnectingOutboundNow()) return
        val now = System.currentTimeMillis()
        val cooldown = if (forceImmediate) 1_200L else 4_500L
        if (now - lastAutoAttemptMs < cooldown) return
        lastAutoAttemptMs = now

        val s = prefs.settingsFlow.first()
        val myPub = crypto.getPublicKeyBase64()
        val myWifiIpInitial = wifiTransport.getLocalIpv4Address()
        val myZtIpInitial = wifiTransport.getZeroTierIpv4Address()
        val myPortInitial = wifiTransport.getListeningPort()
        val initialPeer = wifiTransport.discoveredPeers.value.firstOrNull { peer ->
            !(peer.host == myWifiIpInitial && peer.port == myPortInitial)
        }
        if (forceImmediate && !myZtIpInitial.isNullOrBlank() && s.lastPartnerZeroTierHost.isNotBlank()) {
            wifiTransport.sendBeaconToDirectHost(s.lastPartnerZeroTierHost)
        }

        // Deterministic stagger when already paired so initiator connects while responder accepts cleanly.
        if (myPub > savedPartnerKey) {
            delay(if (initialPeer != null) 2_000L else 7_500L)
            if (_state.value.isConnected || wifiTransport.hasActiveSocket()) return
        }

        val myWifiIp = wifiTransport.getLocalIpv4Address()
        val myZtIp = wifiTransport.getZeroTierIpv4Address()
        val myPort = wifiTransport.getListeningPort()
        val wifiPeer = wifiTransport.discoveredPeers.value.firstOrNull { peer ->
            !(peer.host == myWifiIp && peer.port == myPort)
        }
        val candidateHosts = WifiP2pTransport.orderCandidateHosts(
            discoveredPeerHost = wifiPeer?.host,
            lastPartnerHost = s.lastPartnerHost,
            lastPartnerZtHost = s.lastPartnerZeroTierHost,
            myLocalIp = myWifiIp,
            myZtIp = myZtIp
        )

        val primaryPort = when {
            wifiPeer != null && wifiPeer.port in 1..65535 -> wifiPeer.port
            s.lastPartnerPort in 1..65535 -> s.lastPartnerPort
            else -> WifiP2pTransport.PREFERRED_P2P_PORT
        }
        if (candidateHosts.isNotEmpty()) {
            wifiTransport.connectToPeerWithFallback(
                hosts = candidateHosts,
                port = primaryPort,
                silent = true,
                fallbackPort = WifiP2pTransport.PREFERRED_P2P_PORT
            )
        }
    }

    fun refreshDiscovery() {
        scope.launch(Dispatchers.IO) {
            serviceMutex.withLock {
                val settings = prefs.settingsFlow.first()
                val label = settings.myDisplayName.ifBlank { Build.MODEL }
                if (!wifiTransport.isServerRunning()) {
                    wifiTransport.startServerAndAdvertise(label)
                } else {
                    wifiTransport.updateAdvertisedName(label)
                }
                wifiTransport.startDiscovery()
                wifiTransport.sendDiscoveryBeaconBurst()
                _state.value = _state.value.copy(
                    localIp = wifiTransport.getLocalIpv4Address(),
                    zeroTierIp = wifiTransport.getZeroTierIpv4Address(),
                    localPort = wifiTransport.getListeningPort(),
                    connectionError = null
                )
            }
            if (!_state.value.isConnected && crypto.getSavedPartnerPublicKey() != null) {
                attemptAutoReconnectToPairedPartner(forceImmediate = true)
            }
        }
    }

    fun clearConnectionError() {
        _state.value = _state.value.copy(connectionError = null)
    }

    suspend fun buildMyQrPayloadJson(): String = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val settings = prefs.settingsFlow.first()
        val devId = prefs.ensureDeviceId()
        if (!wifiTransport.isServerRunning()) {
            val label = settings.myDisplayName.ifBlank { Build.MODEL }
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
            zeroTierHost = wifiTransport.getZeroTierIpv4Address(),
            port = wifiTransport.getListeningPort()
        )
        qrAdapter.toJson(payload)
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
        crypto.savePendingUnpairPartnerKey(null)
        _state.value = _state.value.copy(connectionError = null)
        // Do NOT save partner public key before 15-digit SAS verification completes on both devices.
        pendingSessionKey = null
        val hosts = listOfNotNull(parsed.host, parsed.zeroTierHost)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        if (hosts.isNotEmpty() && parsed.port in 1..65535) {
            scope.launch(Dispatchers.IO) {
                prefs.saveLastPartnerEndpoint(parsed.host ?: hosts.first(), parsed.port, parsed.zeroTierHost)
            }
            wifiTransport.connectToPeerWithFallback(
                hosts = hosts,
                port = parsed.port,
                fallbackPort = WifiP2pTransport.PREFERRED_P2P_PORT
            )
            return true
        }
        _state.value = _state.value.copy(
            connectionError = "No reachable Wi-Fi or ZeroTier IP address found in pairing code"
        )
        return false
    }

    fun connectUsingPairingCode(rawInput: String): Boolean {
        val cleaned = rawInput
            .replace(Regex("[\\s\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069]"), "")
        if (cleaned.isBlank()) return false
        crypto.savePendingUnpairPartnerKey(null)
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
        crypto.savePendingUnpairPartnerKey(null)
        _state.value = _state.value.copy(connectionError = null)
        scope.launch(Dispatchers.IO) {
            prefs.saveLastPartnerEndpoint(peer.host, peer.port)
        }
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
        crypto.savePendingUnpairPartnerKey(null)
        _state.value = _state.value.copy(connectionError = null)
        scope.launch(Dispatchers.IO) {
            if (wifiTransport.isLikelyZeroTierOrTunnelIp(finalHost)) {
                prefs.saveLastPartnerEndpoint(host = null, port = finalPort, zeroTierHost = finalHost)
            } else {
                prefs.saveLastPartnerEndpoint(host = finalHost, port = finalPort)
            }
        }
        wifiTransport.connectToPeer(finalHost, finalPort)
    }

    @Volatile
    private var sasFailedAttempts: Int = 0

    fun verifyAndConfirmPartnerCode(enteredCode15: String): Boolean {
        val prompt = _state.value.sasPrompt ?: return false
        if (!crypto.verifyPartner15DigitCode(prompt.partnerPublicKeyBase64, enteredCode15)) {
            sasFailedAttempts++
            if (sasFailedAttempts >= 5) {
                rejectSasVerification()
            }
            return false
        }
        confirmVerifiedSession(prompt, sendAckToPartner = true)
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
        sasFailedAttempts = 0
        clearRatchetAndHandshakeState()
        pendingSessionKey = null
        sessionKey = null
        synchronized(earlyE2eeBuffer) { earlyE2eeBuffer.clear() }
        _state.value = _state.value.copy(
            sasPrompt = null,
            isVerifiedSession = false,
            isPostQuantumActive = false,
            isDoubleRatchetActive = false
        )
        disconnectTransportOnly()
    }

    private fun clearRatchetAndHandshakeState() {
        synchronized(ratchetInitLock) {
            activeDoubleRatchet?.destroy()
            activeDoubleRatchet = null
            pendingRatchet?.destroy()
            pendingRatchet = null
            myHandshakeEphemX25519?.let { ParanoiaC4Cipher.zeroize(it.privateKey) }
            myHandshakeEphemX25519 = null
            peerHandshakeSnapshot = null
            kemInitiatedForSession = false
        }
    }

    private fun confirmVerifiedSession(prompt: SasPromptState, sendAckToPartner: Boolean) {
        sasFailedAttempts = 0
        crypto.savePendingUnpairPartnerKey(null)
        crypto.savePartnerPublicKey(prompt.partnerPublicKeyBase64)
        prompt.handshake?.let { h ->
            crypto.savePartnerHybridKeys(
                x25519PubBase64 = h.x25519PublicKeyBase64,
                mlKemPubBase64 = h.mlKemPublicKeyBase64,
                ed25519PubBase64 = h.ed25519PublicKeyBase64
            )
        }
        val key = pendingSessionKey ?: crypto.deriveSharedSessionKey(prompt.partnerPublicKeyBase64)
        sessionKey = key
        pendingSessionKey = null
        val promotedRatchet = synchronized(ratchetInitLock) {
            val r = pendingRatchet
            pendingRatchet = null
            if (r != null) {
                activeDoubleRatchet?.destroy()
                activeDoubleRatchet = r
            }
            r
        }
        _state.value = _state.value.copy(
            sasPrompt = null,
            isVerifiedSession = true,
            isPostQuantumActive = promotedRatchet != null,
            isDoubleRatchetActive = promotedRatchet != null,
            connectedPeerLabel = prompt.partnerName
        )
        _pairingSuccessEvents.tryEmit(System.currentTimeMillis())
        scope.launch(Dispatchers.IO) {
            if (sendAckToPartner) {
                // Send pairing ack with the verified hybrid root key so both peers' ratchet counters start at n=0
                transmitEncryptedInner(
                    InnerAction(
                        action = ACTION_PAIR_CONFIRMED,
                        itemId = "pair_ok",
                        jsonBody = pairConfirmedAdapter.toJson(PairConfirmedPayload(prompt.myCode15))
                    ),
                    key,
                    bypassRatchet = true
                )
            }
            prompt.handshake?.let { h ->
                val avatarFile = savePartnerAvatarFromBase64(h.avatarBase64)
                prefs.updatePartnerFromSync(
                    name = h.displayName,
                    partnerNickname = h.myNickname.ifBlank { h.partnerNickname },
                    deviceModel = h.deviceModel,
                    mood = h.mood,
                    weather = h.weather,
                    locationLabel = h.locationLabel,
                    socialLinksJson = h.socialLinksJson,
                    age = h.age,
                    birthdayEpochDay = h.birthdayEpochDay,
                    weatherTempC = h.weatherTempC,
                    weatherTempMaxC = h.weatherTempMaxC,
                    weatherTempMinC = h.weatherTempMinC,
                    weatherCondition = h.weatherCondition,
                    statusMessage = h.statusMessage,
                    statusEmoji = h.statusEmoji,
                    gender = h.gender,
                    avatarPath = avatarFile
                )
                persistPartnerEndpointsFromSync(
                    remoteIp = lastRemoteIp,
                    reportedLocalIp = h.localIp,
                    reportedZtIp = h.zeroTierIp,
                    reportedPort = h.listeningPort
                )
            }
            replayEarlyE2eeBuffer(key)
            pushFullStateSnapshotToPartner(key)
            flushPendingOutbox()
        }
    }

    private suspend fun persistPartnerEndpointsFromSync(
        remoteIp: String?,
        reportedLocalIp: String?,
        reportedZtIp: String?,
        reportedPort: Int
    ) {
        val isRemoteZt = !remoteIp.isNullOrBlank() &&
            (remoteIp.trim() == reportedZtIp?.trim() || wifiTransport.isLikelyZeroTierOrTunnelIp(remoteIp))
        val (lanHost, ztHost) = classifyPartnerEndpointUpdate(
            remoteIp = remoteIp,
            reportedLocalIp = reportedLocalIp,
            reportedZtIp = reportedZtIp,
            isRemoteZeroTier = isRemoteZt
        )
        prefs.saveLastPartnerEndpoint(host = lanHost, port = reportedPort, zeroTierHost = ztHost)
    }

    private fun replayEarlyE2eeBuffer(key: ByteArray) {
        val buffered: List<Triple<String, RatchetHeaderPayload?, String>>
        synchronized(earlyE2eeBuffer) {
            buffered = earlyE2eeBuffer.toList()
            earlyE2eeBuffer.clear()
        }
        val ratchet = activeDoubleRatchet
        for ((enc, rHeader, senderDevId) in buffered) {
            val plain = runCatching {
                if (rHeader != null && ratchet != null) {
                    String(
                        ratchet.decrypt(
                            DoubleRatchetEngine.RatchetHeader(
                                dhPublicKeyBase64 = rHeader.dhPublicKeyBase64,
                                msgNumber = rHeader.msgNumber,
                                prevChainLen = rHeader.prevChainLen,
                                epoch = rHeader.epoch
                            ),
                            enc,
                            senderDevId
                        ),
                        Charsets.UTF_8
                    )
                } else {
                    crypto.decryptString(enc, key)
                }
            }.getOrNull() ?: continue
            val inner = runCatching { innerAdapter.fromJson(plain) }.getOrNull() ?: continue
            dispatchInnerAction(inner)
        }
    }

    fun disconnectTransportOnly() {
        val wasInCall = _state.value.callStatus != VoiceCallStatus.IDLE
        voiceCallEngine.stopAudioStream()
        clearRemoteVideoState(markOffCooldown = false)
        localVideoSessionEpoch++
        drainVideoSendChannel()
        clearWebCallMediaBuffers()
        clearRatchetAndHandshakeState()
        sessionKey = null
        pendingSessionKey = null
        synchronized(earlyE2eeBuffer) { earlyE2eeBuffer.clear() }
        wifiTransport.closeActiveSocket()
        _partnerTyping.value = false
        typingTimeoutJob?.cancel()
        _state.value = _state.value.copy(
            isConnected = false,
            isVerifiedSession = false,
            isPostQuantumActive = false,
            isDoubleRatchetActive = false,
            isPartnerForeground = true,
            activeChannel = TransportChannel.NONE,
            connectedPeerLabel = null,
            sasPrompt = null,
            callStatus = VoiceCallStatus.IDLE,
            isVideoCall = false,
            isLocalVideoEnabled = false,
            isRemoteVideoEnabled = false,
            isScreenSharing = false,
            callStartedAtMs = 0L,
            isCallRingbackActive = false
        )
        if (wasInCall) {
            val now = System.currentTimeMillis()
            _lastCallEndedAtMs.value = now
            _callEndedEvents.tryEmit(now)
        }
    }

    fun unpairKeepLocalData() {
        scope.launch(Dispatchers.IO) {
            val oldPartnerKey = crypto.getSavedPartnerPublicKey()
            val key = sessionKey
            var deliveredNow = false
            if (_state.value.isConnected && _state.value.isVerifiedSession && key != null) {
                deliveredNow = runCatching {
                    transmitEncryptedInner(
                        InnerAction(action = ACTION_DISCONNECT, itemId = UUID.randomUUID().toString(), jsonBody = ""),
                        key
                    )
                }.getOrDefault(false)
                if (deliveredNow) delay(250)
            }
            // If partner was offline during unpair, remember their public key so any stale auto-reconnect
            // from them receives TYPE_UNPAIR_NOTICE cleanly instead of a spurious 15-digit SAS dialog.
            crypto.savePendingUnpairPartnerKey(if (deliveredNow) null else oldPartnerKey)
            crypto.savePartnerPublicKey(null)
            prefs.saveLastPartnerEndpoint("", 0, "")
            prefs.setDisconnected()
            _partnerDisconnectPrompt.value = false
            sessionKey = null
            pendingSessionKey = null
            disconnectTransportOnly()
        }
    }

    suspend fun wipeAllSecurityAndTransport() {
        val oldPartnerKey = crypto.getSavedPartnerPublicKey()
        val key = sessionKey
        var deliveredNow = false
        if (_state.value.isConnected && _state.value.isVerifiedSession && key != null) {
            deliveredNow = runCatching {
                transmitEncryptedInner(
                    InnerAction(action = ACTION_DISCONNECT, itemId = UUID.randomUUID().toString(), jsonBody = ""),
                    key
                )
            }.getOrDefault(false)
            if (deliveredNow) delay(250)
        }
        _partnerDisconnectPrompt.value = false
        disconnectTransportOnly()
        wifiTransport.stopServerAndAdvertise()
        crypto.clearAllCryptoData(
            preservePendingUnpairPartnerKey = if (deliveredNow) null else oldPartnerKey
        )
    }

    private fun handleTransportState(channel: TransportChannel, connected: Boolean, label: String?) {
        if (connected) {
            clearRatchetAndHandshakeState()
            activeChannel = channel
            lastRemotePacketAtMs = System.currentTimeMillis()
            if (channel == TransportChannel.WIFI_LAN && !label.isNullOrBlank()) {
                lastRemoteIp = label
            }
            _state.value = _state.value.copy(
                isConnected = true,
                activeChannel = channel,
                connectedPeerLabel = label,
                localIp = wifiTransport.getLocalIpv4Address(),
                zeroTierIp = wifiTransport.getZeroTierIpv4Address(),
                localPort = wifiTransport.getListeningPort(),
                connectionError = null
            )
            sendHelloHandshake()
        } else if (activeChannel == channel) {
            val prevState = _state.value
            val wasInCall = prevState.callStatus != VoiceCallStatus.IDLE
            voiceCallEngine.stopAudioStream()
            _remoteVideoFrame.value = null
            lastRemotePacketAtMs = 0L
            clearRatchetAndHandshakeState()
            sessionKey = null
            pendingSessionKey = null
            synchronized(earlyE2eeBuffer) { earlyE2eeBuffer.clear() }
            _partnerTyping.value = false
            typingTimeoutJob?.cancel()
            _state.value = prevState.copy(
                isConnected = false,
                isVerifiedSession = false,
                isPostQuantumActive = false,
                isDoubleRatchetActive = false,
                isPartnerForeground = true,
                activeChannel = TransportChannel.NONE,
                connectedPeerLabel = null,
                sasPrompt = null,
                callStatus = VoiceCallStatus.IDLE,
                isVideoCall = false,
                isLocalVideoEnabled = false,
                isRemoteVideoEnabled = false,
                isScreenSharing = false,
                callStartedAtMs = 0L,
                isCallRingbackActive = false
            )
            clearWebCallMediaBuffers()
            if (wasInCall) {
                logCallHistoryRecord(prevState, endedByPartner = true)
                val now = System.currentTimeMillis()
                _lastCallEndedAtMs.value = now
                _callEndedEvents.tryEmit(now)
            }
            if (crypto.getSavedPartnerPublicKey() != null) {
                reconnectWakeSignal.trySend(Unit)
            }
        }
    }

    private fun ensureMyHandshakeEphemX25519(): HybridPostQuantumCrypto.RawKeyPair {
        return synchronized(ratchetInitLock) {
            myHandshakeEphemX25519 ?: HybridPostQuantumCrypto.generateX25519KeyPair().also {
                myHandshakeEphemX25519 = it
            }
        }
    }

    private fun sendHelloHandshake() {
        scope.launch(Dispatchers.IO) {
            val s = prefs.settingsFlow.first()
            val devId = prefs.ensureDeviceId()
            val ephem = ensureMyHandshakeEphemX25519()
            val ephemB64 = Base64.encodeToString(ephem.publicKey, Base64.NO_WRAP)
            val hybridPubs = crypto.getMyHybridPublicKeys()
            val hsSignature = crypto.signHandshakeBundle(
                deviceId = devId,
                ecdhPubBase64 = hybridPubs.ecdhPublicKeyBase64,
                x25519PubBase64 = hybridPubs.x25519PublicKeyBase64,
                mlKemPubBase64 = hybridPubs.mlKemPublicKeyBase64,
                ephemeralX25519PubBase64 = ephemB64
            )
            val hello = HandshakePayload(
                deviceId = devId,
                displayName = s.myDisplayName.ifBlank { Build.MODEL },
                partnerNickname = s.myNickname,
                myNickname = s.myNickname,
                publicKeyBase64 = hybridPubs.ecdhPublicKeyBase64,
                deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
                mood = s.myMood,
                weather = s.myWeather,
                locationLabel = s.myLocationLabel,
                socialLinksJson = prefs.serializeSocialLinks(s.mySocialLinks),
                age = s.myAge,
                birthdayEpochDay = s.myBirthdayEpochDay,
                weatherTempC = s.myWeatherTempC,
                weatherTempMaxC = s.myWeatherMaxC,
                weatherTempMinC = s.myWeatherMinC,
                weatherCondition = s.myWeatherCondition,
                statusMessage = s.myStatusMessage,
                statusEmoji = s.myStatusEmoji,
                gender = s.myGender,
                avatarBase64 = encodeImageForSync(s.myAvatarPath, maxDim = 900, quality = 80),
                listeningPort = wifiTransport.getListeningPort(),
                localIp = wifiTransport.getLocalIpv4Address(),
                zeroTierIp = wifiTransport.getZeroTierIpv4Address(),
                isPairedReconnect = (crypto.getSavedPartnerPublicKey() != null || s.isPaired),
                isForeground = isAppForegroundLocal,
                cryptoProtocolVersion = 3,
                x25519PublicKeyBase64 = hybridPubs.x25519PublicKeyBase64,
                mlKemPublicKeyBase64 = hybridPubs.mlKemPublicKeyBase64,
                ed25519PublicKeyBase64 = hybridPubs.ed25519PublicKeyBase64,
                ephemeralX25519PubBase64 = ephemB64,
                handshakeSignatureBase64 = hsSignature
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

    suspend fun pushFullStateSnapshotToPartner(overrideKey: ByteArray? = null) {
        val key = overrideKey ?: sessionKey ?: return
        val s = prefs.settingsFlow.first()
        val profilePayload = ProfileSyncPayload(
            displayName = s.myDisplayName,
            partnerNickname = s.myNickname,
            myNickname = s.myNickname,
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            mood = s.myMood,
            weather = s.myWeather,
            locationLabel = s.myLocationLabel.ifBlank {
                listOf(s.myCity, s.myGovernorate).filter { it.isNotBlank() }.joinToString(", ")
            },
            birthdayEpochDay = s.myBirthdayEpochDay,
            age = s.myAge,
            socialLinksJson = prefs.serializeSocialLinks(s.mySocialLinks),
            weatherTempC = s.myWeatherTempC,
            weatherTempMaxC = s.myWeatherMaxC,
            weatherTempMinC = s.myWeatherMinC,
            weatherCondition = s.myWeatherCondition,
            statusMessage = s.myStatusMessage,
            statusEmoji = s.myStatusEmoji,
            gender = s.myGender,
            avatarBase64 = encodeImageForSync(s.myAvatarPath, maxDim = 900, quality = 80)
        )
        transmitEncryptedInner(
            InnerAction(ACTION_PROFILE, "profile", profileAdapter.toJson(profilePayload)),
            key
        )

        transmitEncryptedInner(
            InnerAction(
                ACTION_HOME_COVER,
                "home_cover_mode",
                homeCoverAdapter.toJson(
                    HomeCoverSyncPayload(
                        actionType = "MODE",
                        displayMode = s.homeCoverMode
                    )
                )
            ),
            key
        )
        transmitEncryptedInner(
            InnerAction(
                ACTION_HOME_COVER,
                "home_floating_hearts",
                homeCoverAdapter.toJson(
                    HomeCoverSyncPayload(
                        actionType = "FLOATING_HEARTS",
                        floatingHeartsEnabled = s.floatingHomeHeartsEnabled
                    )
                )
            ),
            key
        )
        if (s.homeCoverGallery.isNotEmpty()) {
            s.homeCoverGallery.forEach { entry ->
                val coverB64 = encodeImageForSync(entry.path, maxDim = 1280, quality = 82)
                if (!coverB64.isNullOrBlank()) {
                    transmitEncryptedInner(
                        InnerAction(
                            ACTION_HOME_COVER,
                            "cover_${entry.id}",
                            homeCoverAdapter.toJson(
                                HomeCoverSyncPayload(
                                    actionType = "ADD",
                                    coverId = entry.id,
                                    coverBase64 = coverB64,
                                    preset = 0,
                                    addedBy = entry.addedBy
                                )
                            )
                        ),
                        key
                    )
                }
            }
        }
        db.albumDao().getAllAlbums().forEach { album ->
            transmitEncryptedInner(
                InnerAction(
                    ACTION_ALBUM,
                    album.id,
                    albumAdapter.toJson(
                        AlbumSyncPayload(
                            id = album.id,
                            name = album.name,
                            coverBase64 = encodeImageForSync(album.coverPath, maxDim = 720, quality = 78),
                            updatedAt = album.updatedAt
                        )
                    )
                ),
                key
            )
        }
        db.sharedNoteDao().getAllNotes().filter { !it.isDraft }.forEach { note ->
            transmitEncryptedInner(
                InnerAction(
                    ACTION_NOTE,
                    note.id,
                    noteAdapter.toJson(
                        NoteSyncPayload(
                            id = note.id,
                            title = note.title,
                            content = note.content,
                            mode = note.mode,
                            authorId = note.authorId,
                            displayEpochDay = note.displayEpochDay,
                            isFavorite = note.isFavorite,
                            updatedAt = note.updatedAt
                        )
                    )
                ),
                key
            )
        }
        db.calendarDao().getAllItems().forEach { item ->
            transmitEncryptedInner(
                InnerAction(
                    ACTION_CALENDAR,
                    item.id,
                    calendarAdapter.toJson(
                        CalendarSyncPayload(
                            id = item.id,
                            kind = item.kind,
                            title = item.title,
                            notes = item.notes,
                            epochDay = item.epochDay,
                            timeMinutes = item.timeMinutes,
                            alertMinutes = item.alertMinutes,
                            countFromDayOne = item.countFromDayOne,
                            repeatAnnually = item.repeatAnnually,
                            showOnHome = item.showOnHome,
                            colorTag = item.colorTag,
                            createdAt = item.createdAt,
                            updatedAt = item.updatedAt
                        )
                    )
                ),
                key
            )
        }
    }

    fun sendEncryptedAction(action: String, itemId: String, jsonBody: String, enqueueIfOffline: Boolean = true) {
        scope.launch(Dispatchers.IO) {
            val inner = InnerAction(action = action, itemId = itemId, jsonBody = jsonBody)
            val key = sessionKey
            val verified = _state.value.isConnected && _state.value.isVerifiedSession
            if (verified && key != null) {
                val sent = transmitEncryptedInner(inner, key)
                if (sent) {
                    return@launch
                }
            }
            if (enqueueIfOffline) {
                val pendingId = UUID.randomUUID().toString()
                val storedBody = if (jsonBody.length > 500_000) {
                    runCatching {
                        val dir = File(context.filesDir, "pending_sync").apply { mkdirs() }
                        val outFile = File(dir, "$pendingId.json")
                        outFile.writeText(jsonBody, Charsets.UTF_8)
                        "$PENDING_FILE_PREFIX${outFile.absolutePath}"
                    }.getOrNull() ?: jsonBody
                } else {
                    jsonBody
                }
                outboxMightHaveItems = true
                db.pendingSyncDao().enqueue(
                    PendingSyncEntity(
                        id = pendingId,
                        action = action,
                        itemId = itemId,
                        jsonBody = storedBody,
                        createdAt = System.currentTimeMillis()
                    )
                )
                flushOutboxToPrivateRelayIfEnabled()
            }
            if (!_state.value.isConnected && crypto.getSavedPartnerPublicKey() != null) {
                reconnectWakeSignal.trySend(Unit)
                attemptAutoReconnectToPairedPartner(forceImmediate = true)
            }
        }
    }

    private suspend fun transmitEncryptedInner(
        inner: InnerAction,
        key: ByteArray,
        bypassRatchet: Boolean = false
    ): Boolean {
        val devId = prefs.ensureDeviceId()
        val plaintext = innerAdapter.toJson(inner)
        val ratchet = if (!bypassRatchet) activeDoubleRatchet else null
        val pkt = if (ratchet != null) {
            val drMsg = ratchet.encrypt(plaintext.toByteArray(Charsets.UTF_8), devId)
            SyncPacket(
                packetId = UUID.randomUUID().toString(),
                type = TYPE_E2EE,
                senderDeviceId = devId,
                encryptedPayload = drMsg.ciphertextBase64,
                ratchetHeader = RatchetHeaderPayload(
                    dhPublicKeyBase64 = drMsg.header.dhPublicKeyBase64,
                    msgNumber = drMsg.header.msgNumber,
                    prevChainLen = drMsg.header.prevChainLen,
                    epoch = drMsg.header.epoch
                )
            )
        } else {
            val encrypted = crypto.encryptString(plaintext, key)
            SyncPacket(
                packetId = UUID.randomUUID().toString(),
                type = TYPE_E2EE,
                senderDeviceId = devId,
                encryptedPayload = encrypted
            )
        }
        return sendRawJson(packetAdapter.toJson(pkt))
    }

    private suspend fun flushPendingOutbox() {
        outboxMutex.withLock {
            val key = sessionKey ?: return
            val items = db.pendingSyncDao().getPending()
            if (items.isEmpty()) {
                outboxMightHaveItems = false
                return
            }
            var allSent = true
            for (item in items) {
                val isOffloaded = item.jsonBody.startsWith(PENDING_FILE_PREFIX)
                val resolvedBody = if (isOffloaded) {
                    val file = File(item.jsonBody.removePrefix(PENDING_FILE_PREFIX))
                    if (!file.exists()) {
                        db.pendingSyncDao().remove(item.id)
                        continue
                    }
                    runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: continue
                } else {
                    item.jsonBody
                }
                val inner = InnerAction(item.action, item.itemId, resolvedBody)
                if (transmitEncryptedInner(inner, key)) {
                    db.pendingSyncDao().remove(item.id)
                    if (isOffloaded) {
                        runCatching { File(item.jsonBody.removePrefix(PENDING_FILE_PREFIX)).delete() }
                    }
                } else {
                    allSent = false
                    break
                }
            }
            if (allSent) {
                outboxMightHaveItems = false
            }
        }
    }

    fun triggerPrivateRelaySync() {
        scope.launch(Dispatchers.IO) {
            pullFromPrivateRelayIfEnabled()
            flushOutboxToPrivateRelayIfEnabled()
        }
    }

    suspend fun testPrivateRelay(url: String, token: String): Result<String> =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            PrivateRelayClient.checkHealth(url, token)
        }

    suspend fun flushOutboxToPrivateRelayIfEnabled() {
        val settings = prefs.settingsFlow.first()
        if (!settings.privateRelayEnabled) return
        val relayUrl = PrivateRelayClient.normalizeAndValidateBaseUrl(settings.privateRelayUrl) ?: return
        val partnerPub = crypto.getSavedPartnerPublicKey() ?: return
        val relayKey = sessionKey ?: runCatching { crypto.deriveSharedSessionKey(partnerPub) }.getOrNull() ?: return

        outboxMutex.withLock {
            val items = db.pendingSyncDao().getPending()
            if (items.isEmpty()) {
                outboxMightHaveItems = false
                return
            }
            val mailboxId = crypto.computeRelayMailboxId(partnerPub)
            val myTag = crypto.computeRelayTag(crypto.getPublicKeyBase64())
            val partnerTag = crypto.computeRelayTag(partnerPub)
            val token = crypto.getPrivateRelayToken()

            for (item in items) {
                if (item.action == ACTION_VOICE_SIGNAL || item.action == ACTION_TYPING || item.action == ACTION_PRESENCE) {
                    continue
                }
                val isOffloaded = item.jsonBody.startsWith(PENDING_FILE_PREFIX)
                val resolvedBody = if (isOffloaded) {
                    val file = File(item.jsonBody.removePrefix(PENDING_FILE_PREFIX))
                    if (!file.exists()) {
                        db.pendingSyncDao().remove(item.id)
                        continue
                    }
                    runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: continue
                } else {
                    item.jsonBody
                }
                val inner = InnerAction(item.action, item.itemId, resolvedBody)
                val enc = crypto.sealPrivateRelayEnvelope(
                    plaintext = innerAdapter.toJson(inner),
                    partnerEcdhPubBase64 = partnerPub,
                    envelopeId = item.id,
                    mailboxId = mailboxId,
                    senderTag = myTag,
                    recipientTag = partnerTag,
                    createdAt = item.createdAt,
                    fallbackSessionKey = relayKey
                )
                val env = RelayPushEnvelope(
                    id = item.id,
                    mailboxId = mailboxId,
                    senderTag = myTag,
                    recipientTag = partnerTag,
                    encryptedPayload = enc,
                    createdAt = item.createdAt
                )
                val pushed = PrivateRelayClient.pushEnvelope(relayUrl, token, env)
                if (pushed) {
                    db.pendingSyncDao().remove(item.id)
                    if (isOffloaded) {
                        runCatching { File(item.jsonBody.removePrefix(PENDING_FILE_PREFIX)).delete() }
                    }
                } else {
                    break
                }
            }
            outboxMightHaveItems = db.pendingSyncDao().getPending().isNotEmpty()
        }
    }

    suspend fun pullFromPrivateRelayIfEnabled() {
        val settings = prefs.settingsFlow.first()
        if (!settings.privateRelayEnabled) return
        val relayUrl = PrivateRelayClient.normalizeAndValidateBaseUrl(settings.privateRelayUrl) ?: return
        val partnerPub = crypto.getSavedPartnerPublicKey() ?: return
        val relayKey = sessionKey ?: runCatching { crypto.deriveSharedSessionKey(partnerPub) }.getOrNull() ?: return

        relayPullMutex.withLock {
            val mailboxId = crypto.computeRelayMailboxId(partnerPub)
            val myTag = crypto.computeRelayTag(crypto.getPublicKeyBase64())
            val partnerTag = crypto.computeRelayTag(partnerPub)
            val token = crypto.getPrivateRelayToken()
            val items = PrivateRelayClient.pullEnvelopes(relayUrl, token, mailboxId, myTag)
            if (items.isEmpty()) return

            val ackIds = mutableListOf<String>()
            for (item in items) {
                ackIds += item.id
                if (!processedRelayEnvelopeIds.add(item.id)) {
                    continue
                }
                while (processedRelayEnvelopeIds.size > 500) {
                    val it = processedRelayEnvelopeIds.iterator()
                    if (it.hasNext()) {
                        it.next()
                        it.remove()
                    }
                }
                val plain = runCatching {
                    crypto.openPrivateRelayEnvelope(
                        encryptedPayload = item.encryptedPayload,
                        partnerEcdhPubBase64 = partnerPub,
                        envelopeId = item.id,
                        mailboxId = mailboxId,
                        senderTag = partnerTag,
                        recipientTag = myTag,
                        createdAt = item.createdAt,
                        fallbackSessionKey = relayKey
                    )
                }.getOrNull() ?: continue
                val inner = runCatching { innerAdapter.fromJson(plain) }.getOrNull() ?: continue
                dispatchInnerAction(inner)
            }
            if (ackIds.isNotEmpty()) {
                PrivateRelayClient.ackEnvelopes(relayUrl, token, mailboxId, myTag, ackIds)
            }
        }
    }

    private fun handleIncomingRawPacket(rawJson: String, channel: TransportChannel) {
        lastRemotePacketAtMs = System.currentTimeMillis()
        val pkt = runCatching { packetAdapter.fromJson(rawJson) }.getOrNull() ?: return
        if (pkt.type == TYPE_UNPAIR_NOTICE || pkt.unpairNotice) {
            scope.launch(Dispatchers.IO) {
                val hasPartner = crypto.getSavedPartnerPublicKey() != null || prefs.settingsFlow.first().isPaired
                if (hasPartner) {
                    crypto.savePartnerPublicKey(null)
                    crypto.savePendingUnpairPartnerKey(null)
                    prefs.saveLastPartnerEndpoint("", 0, "")
                    prefs.setDisconnected()
                    db.notificationDao().insert(
                        ActivityNotificationEntity(
                            id = UUID.randomUUID().toString(),
                            kind = "system",
                            titleAr = "شريكك قطع الاتصال",
                            titleEn = "Partner disconnected",
                            bodyAr = "شريكك فك الارتباط من جهازه. اختار الاحتفاظ ببياناتك أو مسحها.",
                            bodyEn = "Your partner unlinked from their device. Keep or wipe your data.",
                            createdAt = System.currentTimeMillis()
                        )
                    )
                    disconnectTransportOnly()
                    _partnerDisconnectPrompt.value = true
                }
            }
            return
        }
        when (pkt.type) {
            TYPE_HELLO -> {
                val h = pkt.handshake ?: return
                scope.launch(Dispatchers.IO) {
                    val savedKey = crypto.getSavedPartnerPublicKey()
                    val pendingUnpairKey = crypto.getPendingUnpairPartnerKey()

                    // Offline unpair notification: if peer still believes they are paired (`isPairedReconnect`)
                    // while we already unpaired (`savedKey == null`) or we previously unpaired them (`pendingUnpairKey`),
                    // send TYPE_UNPAIR_NOTICE cleanly instead of showing a 15-digit SAS dialog.
                    if (savedKey == null &&
                        (h.isPairedReconnect || crypto.isSamePublicKeyConstantTime(pendingUnpairKey, h.publicKeyBase64))
                    ) {
                        val devId = prefs.ensureDeviceId()
                        val unpairPkt = SyncPacket(
                            packetId = UUID.randomUUID().toString(),
                            type = TYPE_UNPAIR_NOTICE,
                            senderDeviceId = devId,
                            unpairNotice = true
                        )
                        sendRawJson(packetAdapter.toJson(unpairPkt))
                        delay(180)
                        disconnectTransportOnly()
                        return@launch
                    }

                    // If not actively in Pairing UI, never show SAS dialog over Walkthrough/Splash/Lock/Home
                    if (savedKey == null && !isPairingUiActive) {
                        if (h.isPairedReconnect) {
                            val devId = prefs.ensureDeviceId()
                            sendRawJson(
                                packetAdapter.toJson(
                                    SyncPacket(
                                        packetId = UUID.randomUUID().toString(),
                                        type = TYPE_UNPAIR_NOTICE,
                                        senderDeviceId = devId,
                                        unpairNotice = true
                                    )
                                )
                            )
                            delay(150)
                        }
                        disconnectTransportOnly()
                        return@launch
                    }

                    if (savedKey != null && !crypto.isSamePublicKeyConstantTime(savedKey, h.publicKeyBase64)) {
                        if (!isPairingUiActive) {
                            disconnectTransportOnly()
                            return@launch
                        }
                    }

                    val v3Supported = h.cryptoProtocolVersion >= 3 &&
                        !h.x25519PublicKeyBase64.isNullOrBlank() &&
                        !h.mlKemPublicKeyBase64.isNullOrBlank() &&
                        !h.ed25519PublicKeyBase64.isNullOrBlank() &&
                        !h.ephemeralX25519PubBase64.isNullOrBlank()

                    if (v3Supported) {
                        val validSig = crypto.verifyHandshakeBundle(
                            ed25519PubBase64 = h.ed25519PublicKeyBase64,
                            signatureBase64 = h.handshakeSignatureBase64,
                            deviceId = h.deviceId,
                            ecdhPubBase64 = h.publicKeyBase64,
                            x25519PubBase64 = h.x25519PublicKeyBase64,
                            mlKemPubBase64 = h.mlKemPublicKeyBase64,
                            ephemeralX25519PubBase64 = h.ephemeralX25519PubBase64
                        )
                        if (!validSig) {
                            disconnectTransportOnly()
                            return@launch
                        }
                    }

                    val derivedKey = runCatching { crypto.deriveSharedSessionKey(h.publicKeyBase64) }.getOrNull()
                        ?: return@launch
                    val myCode15 = runCatching { crypto.computeMy15DigitCode(h.publicKeyBase64) }.getOrNull()
                        ?: return@launch

                    val isSavedPartner = crypto.isSamePublicKeyConstantTime(savedKey, h.publicKeyBase64)
                    if (isSavedPartner && v3Supported) {
                        val existingPq = crypto.getSavedPartnerHybridKeys()
                        if (existingPq != null &&
                            (!crypto.isSamePublicKeyConstantTime(existingPq.ed25519PublicKeyBase64, h.ed25519PublicKeyBase64) ||
                                !crypto.isSamePublicKeyConstantTime(existingPq.x25519PublicKeyBase64, h.x25519PublicKeyBase64))
                        ) {
                            // Reject silent identity key swap on a previously pinned PQ peer
                            disconnectTransportOnly()
                            return@launch
                        }
                        if (existingPq == null) {
                            crypto.savePartnerHybridKeys(
                                h.x25519PublicKeyBase64,
                                h.mlKemPublicKeyBase64,
                                h.ed25519PublicKeyBase64
                            )
                        }
                    }

                    // Store handshake snapshot and optionally initiate ML-KEM-768 hybrid ratchet
                    var hybridRootKey: ByteArray? = null
                    var hybridRatchet: DoubleRatchetEngine? = null
                    if (v3Supported) {
                        val devId = prefs.ensureDeviceId()
                        synchronized(ratchetInitLock) {
                            peerHandshakeSnapshot = h
                            val myPub = crypto.getPublicKeyBase64()
                            val iAmInitiator = myPub < h.publicKeyBase64
                            if (iAmInitiator && !kemInitiatedForSession) {
                                kemInitiatedForSession = true
                                val ephem = ensureMyHandshakeEphemX25519()
                                val ephemB64 = Base64.encodeToString(ephem.publicKey, Base64.NO_WRAP)
                                val peerKemPub = Base64.decode(h.mlKemPublicKeyBase64!!, Base64.NO_WRAP)
                                val kem = HybridPostQuantumCrypto.mlKem768Encapsulate(peerKemPub)
                                val kemCtB64 = Base64.encodeToString(kem.ciphertext, Base64.NO_WRAP)
                                val epoch = System.currentTimeMillis()
                                activeSessionEpoch = epoch

                                hybridRootKey = runCatching {
                                    crypto.deriveHybridSessionRootKey2048(
                                        partnerEcdhPublicKeyBase64 = h.publicKeyBase64,
                                        partnerX25519PublicKeyBase64 = h.x25519PublicKeyBase64!!,
                                        myEphemeralX25519PrivateKey = ephem.privateKey,
                                        partnerEphemeralX25519PublicKeyBase64 = h.ephemeralX25519PubBase64!!,
                                        mlKemSharedSecret = kem.sharedSecret
                                    )
                                }.getOrNull()
                                ParanoiaC4Cipher.zeroize(kem.sharedSecret)

                                val myHybrid = crypto.getMyHybridPublicKeys()
                                val sig = crypto.signHandshakeBundle(
                                    deviceId = devId,
                                    ecdhPubBase64 = myHybrid.ecdhPublicKeyBase64,
                                    x25519PubBase64 = myHybrid.x25519PublicKeyBase64,
                                    mlKemPubBase64 = myHybrid.mlKemPublicKeyBase64,
                                    ephemeralX25519PubBase64 = ephemB64,
                                    kemCiphertextBase64 = kemCtB64
                                )
                                if (hybridRootKey != null) {
                                    val peerEphemBytes = Base64.decode(h.ephemeralX25519PubBase64!!, Base64.NO_WRAP)
                                    hybridRatchet = DoubleRatchetEngine.initialize(
                                        sharedHybridRoot2048 = hybridRootKey!!,
                                        myInitialDhPair = ephem,
                                        peerInitialDhPub = peerEphemBytes,
                                        isInitiator = true,
                                        sessionEpoch = epoch
                                    )
                                }
                                sendRawJson(
                                    packetAdapter.toJson(
                                        SyncPacket(
                                            packetId = UUID.randomUUID().toString(),
                                            type = TYPE_KEM_FINISH,
                                            senderDeviceId = devId,
                                            kemFinish = KemFinishPayload(
                                                deviceId = devId,
                                                ecdhPublicKeyBase64 = myHybrid.ecdhPublicKeyBase64,
                                                x25519PublicKeyBase64 = myHybrid.x25519PublicKeyBase64,
                                                mlKemPublicKeyBase64 = myHybrid.mlKemPublicKeyBase64,
                                                ed25519PublicKeyBase64 = myHybrid.ed25519PublicKeyBase64,
                                                ephemeralX25519PubBase64 = ephemB64,
                                                kemCiphertextBase64 = kemCtB64,
                                                handshakeSignatureBase64 = sig,
                                                sessionEpoch = epoch
                                            )
                                        )
                                    )
                                )
                            }
                        }
                    }

                    val effectiveKey = hybridRootKey ?: derivedKey
                    if (isSavedPartner) {
                        if (hybridRatchet != null) {
                            synchronized(ratchetInitLock) {
                                activeDoubleRatchet?.destroy()
                                activeDoubleRatchet = hybridRatchet
                            }
                        }
                        sessionKey = effectiveKey
                        pendingSessionKey = null
                        val avatarPath = savePartnerAvatarFromBase64(h.avatarBase64)
                        prefs.updatePartnerFromSync(
                            name = h.displayName,
                            partnerNickname = h.myNickname.ifBlank { h.partnerNickname },
                            deviceModel = h.deviceModel,
                            mood = h.mood,
                            weather = h.weather,
                            locationLabel = h.locationLabel,
                            socialLinksJson = h.socialLinksJson,
                            age = h.age,
                            birthdayEpochDay = h.birthdayEpochDay,
                            weatherTempC = h.weatherTempC,
                            weatherTempMaxC = h.weatherTempMaxC,
                            weatherTempMinC = h.weatherTempMinC,
                            weatherCondition = h.weatherCondition,
                            statusMessage = h.statusMessage,
                            statusEmoji = h.statusEmoji,
                            gender = h.gender,
                            avatarPath = avatarPath
                        )
                        persistPartnerEndpointsFromSync(
                            remoteIp = lastRemoteIp,
                            reportedLocalIp = h.localIp,
                            reportedZtIp = h.zeroTierIp,
                            reportedPort = h.listeningPort
                        )
                        _state.value = _state.value.copy(
                            isVerifiedSession = true,
                            isPostQuantumActive = activeDoubleRatchet != null,
                            isDoubleRatchetActive = activeDoubleRatchet != null,
                            isPartnerForeground = h.isForeground,
                            sasPrompt = null,
                            connectedPeerLabel = h.displayName
                        )
                        if (!isAppForegroundLocal) {
                            transmitEncryptedInner(
                                InnerAction(
                                    action = ACTION_PRESENCE,
                                    itemId = "presence",
                                    jsonBody = presenceAdapter.toJson(PresenceSyncPayload(online = false))
                                ),
                                effectiveKey
                            )
                        }
                        replayEarlyE2eeBuffer(effectiveKey)
                        pushFullStateSnapshotToPartner(effectiveKey)
                        flushPendingOutbox()
                    } else {
                        // Strict gate: do NOT assign sessionKey or trust profile data until 15-digit code is verified
                        sasFailedAttempts = 0
                        sessionKey = null
                        pendingSessionKey = effectiveKey
                        if (hybridRatchet != null) {
                            synchronized(ratchetInitLock) {
                                pendingRatchet?.destroy()
                                pendingRatchet = hybridRatchet
                            }
                        }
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
            TYPE_KEM_FINISH -> {
                val kf = pkt.kemFinish ?: return
                scope.launch(Dispatchers.IO) {
                    val savedKey = crypto.getSavedPartnerPublicKey()
                    val peerHs = synchronized(ratchetInitLock) { peerHandshakeSnapshot }
                    val expectedEcdh = peerHs?.publicKeyBase64 ?: savedKey ?: return@launch
                    if (!crypto.isSamePublicKeyConstantTime(expectedEcdh, kf.ecdhPublicKeyBase64)) {
                        disconnectTransportOnly()
                        return@launch
                    }
                    val validSig = crypto.verifyHandshakeBundle(
                        ed25519PubBase64 = kf.ed25519PublicKeyBase64,
                        signatureBase64 = kf.handshakeSignatureBase64,
                        deviceId = kf.deviceId,
                        ecdhPubBase64 = kf.ecdhPublicKeyBase64,
                        x25519PubBase64 = kf.x25519PublicKeyBase64,
                        mlKemPubBase64 = kf.mlKemPublicKeyBase64,
                        ephemeralX25519PubBase64 = kf.ephemeralX25519PubBase64,
                        kemCiphertextBase64 = kf.kemCiphertextBase64
                    )
                    if (!validSig) {
                        disconnectTransportOnly()
                        return@launch
                    }
                    val existingPq = crypto.getSavedPartnerHybridKeys()
                    if (existingPq != null &&
                        (!crypto.isSamePublicKeyConstantTime(existingPq.ed25519PublicKeyBase64, kf.ed25519PublicKeyBase64) ||
                            !crypto.isSamePublicKeyConstantTime(existingPq.x25519PublicKeyBase64, kf.x25519PublicKeyBase64))
                    ) {
                        disconnectTransportOnly()
                        return@launch
                    }
                    val myKem = crypto.getOrCreateMlKem768KeyPair()
                    val kemCt = runCatching { Base64.decode(kf.kemCiphertextBase64, Base64.NO_WRAP) }.getOrNull() ?: return@launch
                    val kemSecret = runCatching { HybridPostQuantumCrypto.mlKem768Decapsulate(myKem.privateKey, kemCt) }
                        .also { ParanoiaC4Cipher.zeroize(myKem.privateKey) }
                        .getOrNull() ?: return@launch

                    val ephem = ensureMyHandshakeEphemX25519()
                    val hybridRoot = runCatching {
                        crypto.deriveHybridSessionRootKey2048(
                            partnerEcdhPublicKeyBase64 = kf.ecdhPublicKeyBase64,
                            partnerX25519PublicKeyBase64 = kf.x25519PublicKeyBase64,
                            myEphemeralX25519PrivateKey = ephem.privateKey,
                            partnerEphemeralX25519PublicKeyBase64 = kf.ephemeralX25519PubBase64,
                            mlKemSharedSecret = kemSecret
                        )
                    }.also { ParanoiaC4Cipher.zeroize(kemSecret) }.getOrNull() ?: return@launch

                    val peerEphemBytes = Base64.decode(kf.ephemeralX25519PubBase64, Base64.NO_WRAP)
                    val ratchet = DoubleRatchetEngine.initialize(
                        sharedHybridRoot2048 = hybridRoot,
                        myInitialDhPair = ephem,
                        peerInitialDhPub = peerEphemBytes,
                        isInitiator = false,
                        sessionEpoch = kf.sessionEpoch
                    )
                    activeSessionEpoch = kf.sessionEpoch

                    val isSavedPartner = crypto.isSamePublicKeyConstantTime(savedKey, kf.ecdhPublicKeyBase64)
                    if (isSavedPartner) {
                        crypto.savePartnerHybridKeys(
                            kf.x25519PublicKeyBase64,
                            kf.mlKemPublicKeyBase64,
                            kf.ed25519PublicKeyBase64
                        )
                        synchronized(ratchetInitLock) {
                            activeDoubleRatchet?.destroy()
                            activeDoubleRatchet = ratchet
                        }
                        sessionKey = hybridRoot
                        pendingSessionKey = null
                        _state.value = _state.value.copy(
                            isVerifiedSession = true,
                            isPostQuantumActive = true,
                            isDoubleRatchetActive = true
                        )
                        replayEarlyE2eeBuffer(hybridRoot)
                    } else {
                        // Hold strictly behind 15-digit SAS gate
                        pendingSessionKey = hybridRoot
                        synchronized(ratchetInitLock) {
                            pendingRatchet?.destroy()
                            pendingRatchet = ratchet
                        }
                    }
                }
            }
            TYPE_PING -> {
                scope.launch(Dispatchers.IO) {
                    val devId = prefs.ensureDeviceId()
                    sendRawJson(
                        packetAdapter.toJson(
                            SyncPacket(
                                packetId = UUID.randomUUID().toString(),
                                type = TYPE_PONG,
                                senderDeviceId = devId
                            )
                        )
                    )
                }
            }
            TYPE_PONG -> Unit
            TYPE_E2EE -> {
                val enc = pkt.encryptedPayload ?: return
                val rHeader = pkt.ratchetHeader
                if (!_state.value.isVerifiedSession) {
                    val prompt = _state.value.sasPrompt
                    val pKey = pendingSessionKey
                    if (prompt != null && pKey != null) {
                        val inner = runCatching {
                            val plain = crypto.decryptString(enc, pKey)
                            innerAdapter.fromJson(plain)
                        }.getOrNull()
                        if (inner != null && inner.action == ACTION_PAIR_CONFIRMED) {
                            val confirmed = runCatching { pairConfirmedAdapter.fromJson(inner.jsonBody) }.getOrNull()
                            if (confirmed != null &&
                                crypto.verifyPartner15DigitCode(prompt.partnerPublicKeyBase64, confirmed.verifierCode15)
                            ) {
                                confirmVerifiedSession(prompt, sendAckToPartner = false)
                                return
                            }
                        }
                        synchronized(earlyE2eeBuffer) {
                            if (earlyE2eeBuffer.size >= 40) earlyE2eeBuffer.removeFirst()
                            earlyE2eeBuffer.addLast(Triple(enc, rHeader, pkt.senderDeviceId))
                        }
                    }
                    return
                }
                val key = sessionKey ?: return
                val ratchet = activeDoubleRatchet
                if (rHeader != null && ratchet == null) {
                    synchronized(earlyE2eeBuffer) {
                        if (earlyE2eeBuffer.size >= 40) earlyE2eeBuffer.removeFirst()
                        earlyE2eeBuffer.addLast(Triple(enc, rHeader, pkt.senderDeviceId))
                    }
                    return
                }
                val plain = runCatching {
                    if (rHeader != null && ratchet != null) {
                        String(
                            ratchet.decrypt(
                                DoubleRatchetEngine.RatchetHeader(
                                    dhPublicKeyBase64 = rHeader.dhPublicKeyBase64,
                                    msgNumber = rHeader.msgNumber,
                                    prevChainLen = rHeader.prevChainLen,
                                    epoch = rHeader.epoch
                                ),
                                enc,
                                pkt.senderDeviceId
                            ),
                            Charsets.UTF_8
                        )
                    } else {
                        crypto.decryptString(enc, key)
                    }
                }.getOrNull() ?: return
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
                    val batchAttachments = if (payload.mediaItems.isNotEmpty()) {
                        payload.mediaItems.mapNotNull { item ->
                            val path = decodeMediaIfPresent(
                                "${payload.id}_${item.id}",
                                item.mediaBase64,
                                item.mediaName
                            ) ?: return@mapNotNull null
                            ChatMediaAttachment(
                                id = item.id,
                                localPath = path,
                                mediaName = item.mediaName,
                                isVideo = item.isVideo
                            )
                        }
                    } else emptyList()

                    val savedPath = batchAttachments.firstOrNull()?.localPath
                        ?: decodeMediaIfPresent(payload.id, payload.mediaBase64, payload.mediaName)
                    val savedMediaName = batchAttachments.firstOrNull()?.mediaName ?: payload.mediaName
                    val batchJson = if (batchAttachments.isNotEmpty()) {
                        ChatMediaBatchUtils.serializeAttachments(batchAttachments)
                    } else null
                    val resolvedMsgType = when {
                        payload.msgType == "MEDIA_BATCH" && batchAttachments.size > 1 -> "MEDIA_BATCH"
                        payload.msgType == "MEDIA_BATCH" && batchAttachments.size == 1 ->
                            if (batchAttachments[0].isVideo) "VIDEO" else "IMAGE"
                        else -> payload.msgType
                    }

                    val ackStatus = if (isActivelyViewingChat()) "READ" else "DELIVERED"
                    val entity = ChatMessageEntity(
                        id = payload.id,
                        senderId = "PARTNER",
                        msgType = resolvedMsgType,
                        text = payload.text,
                        stickerId = payload.stickerId,
                        localFilePath = savedPath,
                        mediaName = savedMediaName,
                        mediaItemsJson = batchJson,
                        replyToId = payload.replyToId,
                        status = ackStatus,
                        recalled = payload.recalled,
                        epochDay = EpochDayUtils.millisToLocalEpochDay(payload.createdAt),
                        createdAt = payload.createdAt
                    )
                    db.chatDao().upsert(entity)
                    val chatNotif = ActivityNotificationEntity(
                        id = UUID.randomUUID().toString(),
                        kind = "chat",
                        titleAr = "رسالة جديدة من شريكك",
                        titleEn = "New message from partner",
                        bodyAr = payload.text.ifBlank {
                            if (batchAttachments.size > 1) "بعتلك ${batchAttachments.size} صور/فيديوهات"
                            else "بعتلك وسائط أو ملصق جديد"
                        },
                        bodyEn = payload.text.ifBlank {
                            if (batchAttachments.size > 1) "Sent you ${batchAttachments.size} photos/videos"
                            else "Sent you a sticker or media"
                        },
                        createdAt = System.currentTimeMillis()
                    )
                    db.notificationDao().insert(chatNotif)
                    _backgroundAlerts.tryEmit(chatNotif)
                    sendEncryptedAction(
                        ACTION_ACK,
                        payload.id,
                        ackAdapter.toJson(AckSyncPayload(payload.id, ackStatus)),
                        enqueueIfOffline = true
                    )
                }
                ACTION_ACK -> {
                    val ack = ackAdapter.fromJson(inner.jsonBody) ?: return@launch
                    val prevStatus = db.chatDao().getStatusById(ack.messageId)
                    db.chatDao().updateStatus(ack.messageId, ack.status)
                    if (ack.status == "READ" && prevStatus != null && prevStatus != "READ") {
                        _messageReadEvents.tryEmit(ack.messageId)
                    }
                }
                ACTION_RECALL -> {
                    db.chatDao().markRecalled(inner.itemId)
                }
                ACTION_CHAT_EDIT -> {
                    val e = chatEditAdapter.fromJson(inner.jsonBody) ?: return@launch
                    db.chatDao().editMessageText(e.id, e.text, e.editedAt)
                }
                ACTION_PRESENCE -> {
                    val p = presenceAdapter.fromJson(inner.jsonBody) ?: return@launch
                    _state.value = _state.value.copy(isPartnerForeground = p.online)
                }
                ACTION_TYPING -> {
                    val t = typingAdapter.fromJson(inner.jsonBody) ?: return@launch
                    _partnerTyping.value = t.typing
                    typingTimeoutJob?.cancel()
                    if (t.typing) {
                        typingTimeoutJob = scope.launch {
                            delay(12_000L)
                            _partnerTyping.value = false
                        }
                    }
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
                    val letterNotif = ActivityNotificationEntity(
                        id = UUID.randomUUID().toString(),
                        kind = "letter",
                        titleAr = "جواب حب جديد وصل",
                        titleEn = "New Love Letter received",
                        bodyAr = l.title,
                        bodyEn = l.title,
                        createdAt = System.currentTimeMillis()
                    )
                    db.notificationDao().insert(letterNotif)
                    _backgroundAlerts.tryEmit(letterNotif)
                }
                ACTION_LOVE_LETTER_DELETE -> {
                    val d = deleteAdapter.fromJson(inner.jsonBody) ?: return@launch
                    db.loveLetterDao().deleteById(d.id)
                }
                ACTION_MEMORY -> {
                    val m = memoryAdapter.fromJson(inner.jsonBody) ?: return@launch
                    val fileName = m.mediaName?.takeIf { it.isNotBlank() }
                        ?: if (m.albumName.equals("Videos", ignoreCase = true)) "${m.id}.mp4" else "${m.id}.jpg"
                    val path = decodeMediaIfPresent(m.id, m.imageBase64, fileName) ?: return@launch
                    db.memoryPhotoDao().upsert(
                        MemoryPhotoEntity(
                            id = m.id,
                            storyDateEpochDay = m.storyDateEpochDay,
                            albumName = m.albumName,
                            caption = m.caption,
                            localImagePath = path,
                            isGifSelfie = m.isGifSelfie,
                            isFavorite = m.isFavorite,
                            addedBy = "PARTNER",
                            createdAt = m.createdAt,
                            updatedAt = m.updatedAt
                        )
                    )
                    val memNotif = ActivityNotificationEntity(
                        id = UUID.randomUUID().toString(),
                        kind = "memory",
                        titleAr = "ذكرى جديدة في ألبومكم",
                        titleEn = "New memory in Stories",
                        bodyAr = m.caption.ifBlank { m.albumName },
                        bodyEn = m.caption.ifBlank { m.albumName },
                        createdAt = System.currentTimeMillis()
                    )
                    db.notificationDao().insert(memNotif)
                    _backgroundAlerts.tryEmit(memNotif)
                }
                ACTION_MEMORY_UPDATE -> {
                    val m = memoryMetaAdapter.fromJson(inner.jsonBody) ?: return@launch
                    db.memoryPhotoDao().updateMeta(m.id, m.caption, m.albumName, m.storyDateEpochDay, m.updatedAt)
                    m.isFavorite?.let { db.memoryPhotoDao().setFavorite(m.id, it) }
                }
                ACTION_MEMORY_DELETE -> {
                    val d = deleteAdapter.fromJson(inner.jsonBody) ?: return@launch
                    db.memoryPhotoDao().deleteById(d.id)
                }
                ACTION_NOTE -> {
                    val n = noteAdapter.fromJson(inner.jsonBody) ?: return@launch
                    val existed = db.sharedNoteDao().getAllNotes().any { it.id == n.id }
                    db.sharedNoteDao().upsert(
                        SharedNoteEntity(
                            id = n.id,
                            title = n.title,
                            content = n.content,
                            mode = n.mode,
                            authorId = "PARTNER",
                            displayEpochDay = n.displayEpochDay,
                            isDraft = false,
                            isFavorite = n.isFavorite,
                            updatedAt = n.updatedAt
                        )
                    )
                    if (!existed) {
                        val noteNotif = ActivityNotificationEntity(
                            id = UUID.randomUUID().toString(),
                            kind = "note",
                            titleAr = "ملاحظة جديدة من شريكك",
                            titleEn = "New shared note from partner",
                            bodyAr = n.title.ifBlank { n.content.take(40) },
                            bodyEn = n.title.ifBlank { n.content.take(40) },
                            createdAt = System.currentTimeMillis()
                        )
                        db.notificationDao().insert(noteNotif)
                        _backgroundAlerts.tryEmit(noteNotif)
                    }
                }
                ACTION_NOTE_DELETE -> {
                    val d = deleteAdapter.fromJson(inner.jsonBody) ?: return@launch
                    db.sharedNoteDao().deleteById(d.id)
                }
                ACTION_CALENDAR -> {
                    val c = calendarAdapter.fromJson(inner.jsonBody) ?: return@launch
                    val existed = db.calendarDao().getAllItems().any { it.id == c.id }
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
                            alertMinutes = c.alertMinutes,
                            countFromDayOne = c.countFromDayOne,
                            repeatAnnually = c.repeatAnnually,
                            showOnHome = c.showOnHome,
                            colorTag = c.colorTag,
                            createdAt = c.createdAt.takeIf { it > 0L } ?: c.updatedAt,
                            updatedAt = c.updatedAt
                        )
                    )
                    if (!existed && c.id != "special_first_day") {
                        val calNotif = ActivityNotificationEntity(
                            id = UUID.randomUUID().toString(),
                            kind = "calendar",
                            titleAr = "موعد أو يوم مميز جديد",
                            titleEn = "New calendar event from partner",
                            bodyAr = c.title,
                            bodyEn = c.title,
                            createdAt = System.currentTimeMillis()
                        )
                        db.notificationDao().insert(calNotif)
                        _backgroundAlerts.tryEmit(calNotif)
                    }
                }
                ACTION_CALENDAR_DELETE -> {
                    val d = deleteAdapter.fromJson(inner.jsonBody) ?: return@launch
                    db.calendarDao().deleteById(d.id)
                }
                ACTION_ALBUM -> {
                    val a = albumAdapter.fromJson(inner.jsonBody) ?: return@launch
                    val existing = db.albumDao().getById(a.id)
                    val coverPath = decodeMediaIfPresent("album_cover_${a.id}", a.coverBase64, "cover_${a.id}.jpg")
                        ?: existing?.coverPath
                    if (existing != null && existing.name != a.name) {
                        db.memoryPhotoDao().updateAlbumNameForMemories(existing.name, a.name, a.updatedAt)
                    } else if (!a.oldName.isNullOrBlank() && a.oldName != a.name) {
                        db.memoryPhotoDao().updateAlbumNameForMemories(a.oldName, a.name, a.updatedAt)
                    }
                    if (a.assignedMemoryIds.isNotEmpty()) {
                        db.memoryPhotoDao().assignMemoriesToAlbum(a.assignedMemoryIds, a.name, a.updatedAt)
                    }
                    if (a.removedMemoryIds.isNotEmpty()) {
                        db.memoryPhotoDao().assignMemoriesToAlbum(a.removedMemoryIds, "Photos", a.updatedAt)
                    }
                    db.albumDao().upsert(
                        AlbumEntity(
                            id = a.id,
                            name = a.name,
                            coverPath = coverPath,
                            updatedAt = a.updatedAt
                        )
                    )
                }
                ACTION_ALBUM_DELETE -> {
                    val d = deleteAdapter.fromJson(inner.jsonBody) ?: return@launch
                    val existing = db.albumDao().getById(d.id)
                    if (existing != null) {
                        db.memoryPhotoDao().moveAlbumMemoriesToFallback(existing.name, "Photos", System.currentTimeMillis())
                        db.albumDao().deleteById(d.id)
                    }
                }
                ACTION_PAIR_CONFIRMED -> Unit
                ACTION_ENDPOINT_UPDATE -> {
                    val ep = endpointAdapter.fromJson(inner.jsonBody) ?: return@launch
                    persistPartnerEndpointsFromSync(
                        remoteIp = lastRemoteIp,
                        reportedLocalIp = ep.localIp,
                        reportedZtIp = ep.zeroTierIp,
                        reportedPort = ep.listeningPort
                    )
                }
                ACTION_PROFILE -> {
                    val p = profileAdapter.fromJson(inner.jsonBody) ?: return@launch
                    val avatarPath = savePartnerAvatarFromBase64(p.avatarBase64)
                    prefs.updatePartnerFromSync(
                        name = p.displayName,
                        partnerNickname = p.myNickname.ifBlank { p.partnerNickname },
                        deviceModel = p.deviceModel,
                        mood = p.mood,
                        weather = p.weather,
                        locationLabel = p.locationLabel,
                        socialLinksJson = p.socialLinksJson,
                        age = p.age,
                        birthdayEpochDay = p.birthdayEpochDay,
                        weatherTempC = p.weatherTempC,
                        weatherTempMaxC = p.weatherTempMaxC,
                        weatherTempMinC = p.weatherTempMinC,
                        weatherCondition = p.weatherCondition,
                        statusMessage = p.statusMessage,
                        statusEmoji = p.statusEmoji,
                        gender = p.gender,
                        avatarPath = avatarPath
                    )
                }
                ACTION_HOME_COVER -> {
                    val hc = homeCoverAdapter.fromJson(inner.jsonBody) ?: return@launch
                    when {
                        hc.isReset || hc.actionType == "RESET" -> prefs.resetHomeDecoration()
                        hc.actionType == "FLOATING_HEARTS" -> {
                            hc.floatingHeartsEnabled?.let { prefs.setFloatingHomeHearts(it) }
                        }
                        hc.actionType == "MODE" -> {
                            hc.displayMode?.let { prefs.setHomeCoverMode(it) }
                        }
                        hc.actionType == "DELETE" -> {
                            if (hc.coverId.isNotBlank()) prefs.removeHomeCoverEntry(hc.coverId)
                        }
                        hc.actionType == "UPDATE" && !hc.coverBase64.isNullOrBlank() -> {
                            val id = hc.coverId.ifBlank { UUID.randomUUID().toString() }
                            val coverPath = decodeMediaIfPresent(
                                "home_cover_upd_${id}_${System.currentTimeMillis()}",
                                hc.coverBase64,
                                "partner_cover_${id}.jpg"
                            )
                            if (coverPath != null) {
                                prefs.updateHomeCoverEntry(id, coverPath)
                            }
                        }
                        !hc.coverBase64.isNullOrBlank() -> {
                            val id = hc.coverId.ifBlank { UUID.randomUUID().toString() }
                            val coverPath = decodeMediaIfPresent(
                                "home_cover_${id}",
                                hc.coverBase64,
                                "partner_cover_${id}.jpg"
                            )
                            if (coverPath != null) {
                                val ownerTag = if (hc.addedBy == "PARTNER") "ME" else "PARTNER"
                                prefs.addHomeCoverEntry(HomeCoverEntry(id = id, path = coverPath, addedBy = ownerTag))
                            }
                        }
                        else -> prefs.setHomeDecoration(null, hc.preset)
                    }
                }
                ACTION_HEART_BURST -> {
                    _heartBurstEvents.tryEmit(burstSeq.incrementAndGet())
                    if (!isAppForegroundLocal) {
                        prefs.setPendingHeartPulseForHome(true)
                    }
                    _backgroundAlerts.tryEmit(
                        ActivityNotificationEntity(
                            id = UUID.randomUUID().toString(),
                            kind = "home",
                            titleAr = "💖 شريكك بعتلك نبضة قلب",
                            titleEn = "💖 Partner sent you a Heart Pulse",
                            bodyAr = "بحبك موت 💕",
                            bodyEn = "Love you lots! 💕",
                            createdAt = System.currentTimeMillis()
                        )
                    )
                }
                ACTION_VOICE_SIGNAL -> {
                    val v = voiceAdapter.fromJson(inner.jsonBody) ?: return@launch
                    when (v.command) {
                        "OFFER" -> {
                            callInitiatedByMe = false
                            _remoteVideoFrame.value = null
                            clearWebCallMediaBuffers()
                            _state.value = _state.value.copy(
                                callStatus = VoiceCallStatus.INCOMING_RINGING,
                                isVideoCall = false,
                                isLocalVideoEnabled = false,
                                isRemoteVideoEnabled = false,
                                callStartedAtMs = 0L,
                                isCallRingbackActive = false
                            )
                            voiceCallEngine.startIncomingRingtone()
                            sendEncryptedAction(
                                ACTION_VOICE_SIGNAL,
                                "call_ring",
                                voiceAdapter.toJson(VoiceSignalPayload("RINGING")),
                                enqueueIfOffline = false
                            )
                        }
                        "VIDEO_OFFER" -> {
                            callInitiatedByMe = false
                            _remoteVideoFrame.value = null
                            clearWebCallMediaBuffers()
                            _state.value = _state.value.copy(
                                callStatus = VoiceCallStatus.INCOMING_RINGING,
                                isVideoCall = true,
                                isLocalVideoEnabled = false,
                                isRemoteVideoEnabled = true,
                                callStartedAtMs = 0L,
                                isCallRingbackActive = false
                            )
                            voiceCallEngine.startIncomingRingtone()
                            sendEncryptedAction(
                                ACTION_VOICE_SIGNAL,
                                "call_ring",
                                voiceAdapter.toJson(VoiceSignalPayload("RINGING")),
                                enqueueIfOffline = false
                            )
                        }
                        "RINGING" -> {
                            val cur = _state.value
                            if (cur.callStatus == VoiceCallStatus.OUTGOING_RINGING &&
                                cur.isConnected && cur.isVerifiedSession &&
                                !cur.isCallRingbackActive
                            ) {
                                _state.value = cur.copy(isCallRingbackActive = true)
                                voiceCallEngine.startOutgoingRingback()
                            }
                        }
                        "ACCEPT" -> {
                            val startMs = if (_state.value.callStartedAtMs > 0L) _state.value.callStartedAtMs else System.currentTimeMillis()
                            _state.value = _state.value.copy(
                                callStatus = VoiceCallStatus.ACTIVE,
                                callStartedAtMs = startMs,
                                isCallRingbackActive = false
                            )
                            voiceCallEngine.startAudioStream()
                        }
                        "VIDEO_ACCEPT" -> {
                            val startMs = if (_state.value.callStartedAtMs > 0L) _state.value.callStartedAtMs else System.currentTimeMillis()
                            _state.value = _state.value.copy(
                                callStatus = VoiceCallStatus.ACTIVE,
                                isVideoCall = true,
                                isRemoteVideoEnabled = true,
                                callStartedAtMs = startMs,
                                isCallRingbackActive = false
                            )
                            voiceCallEngine.startAudioStream()
                        }
                        "VIDEO_ON" -> {
                            lastVideoOffAtMs = 0L
                            lastRemoteVideoSeq = -1L
                            lastRemoteVideoFrameAtMs = 0L
                            _state.value = _state.value.copy(
                                isVideoCall = true,
                                isRemoteVideoEnabled = true
                            )
                        }
                        "VIDEO_OFF" -> {
                            clearRemoteVideoState(markOffCooldown = true)
                            _state.value = _state.value.copy(
                                isRemoteVideoEnabled = false
                            )
                        }
                        "VIDEO_FRAME" -> {
                            val nowMs = System.currentTimeMillis()
                            if (lastVideoOffAtMs > 0L && (nowMs - lastVideoOffAtMs) < 750L) {
                                // Ignore stale trailing frames arriving immediately after VIDEO_OFF
                            } else {
                                val seq = v.sequence
                                if (seq >= 0L && lastRemoteVideoSeq >= 0L && seq <= lastRemoteVideoSeq && (lastRemoteVideoSeq - seq) < 120L) {
                                    // Drop stale out-of-order frame
                                } else {
                                    if (seq >= 0L) lastRemoteVideoSeq = seq
                                    val b64 = v.videoBase64
                                    if (!b64.isNullOrBlank()) {
                                        val bytes = runCatching { Base64.decode(b64, Base64.NO_WRAP) }.getOrNull()
                                        if (bytes != null && bytes.isNotEmpty()) {
                                            lastRemoteVideoFrameAtMs = nowMs
                                            _remoteVideoFrame.value = bytes
                                            synchronized(webMediaLock) {
                                                webIncomingVideoBase64 = b64
                                                webIncomingVideoSeq++
                                            }
                                            if (!_state.value.isRemoteVideoEnabled) {
                                                _state.value = _state.value.copy(
                                                    isVideoCall = true,
                                                    isRemoteVideoEnabled = true
                                                )
                                            }
                                            ensureRemoteVideoStaleWatchdog()
                                        }
                                    }
                                }
                            }
                        }
                        "REJECT", "END" -> {
                            val prevState = _state.value
                            val wasInCall = prevState.callStatus != VoiceCallStatus.IDLE
                            voiceCallEngine.stopAudioStream()
                            localVideoSessionEpoch++
                            drainVideoSendChannel()
                            clearRemoteVideoState(markOffCooldown = false)
                            clearWebCallMediaBuffers()
                            _state.value = prevState.copy(
                                callStatus = VoiceCallStatus.IDLE,
                                isVideoCall = false,
                                isLocalVideoEnabled = false,
                                isRemoteVideoEnabled = false,
                                isScreenSharing = false,
                                callStartedAtMs = 0L,
                                isCallRingbackActive = false
                            )
                            if (wasInCall) {
                                logCallHistoryRecord(prevState, endedByPartner = true)
                                val now = System.currentTimeMillis()
                                _lastCallEndedAtMs.value = now
                                _callEndedEvents.tryEmit(now)
                            }
                        }
                        "AUDIO" -> {
                            v.audioBase64?.let { b64 ->
                                voiceCallEngine.playIncomingAudioFrame(b64, v.sequence)
                                synchronized(webMediaLock) {
                                    val seq = ++webIncomingAudioSeq
                                    webIncomingAudioBuffer.addLast(seq to b64)
                                    while (webIncomingAudioBuffer.size > 40) {
                                        webIncomingAudioBuffer.removeFirst()
                                    }
                                }
                            }
                        }
                    }
                }
                ACTION_DISCONNECT -> {
                    crypto.savePartnerPublicKey(null)
                    prefs.saveLastPartnerEndpoint("", 0, "")
                    prefs.setDisconnected()
                    db.notificationDao().insert(
                        ActivityNotificationEntity(
                            id = UUID.randomUUID().toString(),
                            kind = "system",
                            titleAr = "شريكك قطع الاتصال",
                            titleEn = "Partner disconnected",
                            bodyAr = "تقدر تحتفظ ببياناتك أو تمسحها قبل ما ترجع لصفحة الربط",
                            bodyEn = "Choose whether to keep or wipe your local data",
                            createdAt = System.currentTimeMillis()
                        )
                    )
                    disconnectTransportOnly()
                    _partnerDisconnectPrompt.value = true
                }
            }
        }
    }

    fun startVoiceCallOffer(withVideo: Boolean = false) {
        callInitiatedByMe = true
        _remoteVideoFrame.value = null
        clearWebCallMediaBuffers()
        _state.value = _state.value.copy(
            callStatus = VoiceCallStatus.OUTGOING_RINGING,
            isVideoCall = withVideo,
            isLocalVideoEnabled = withVideo,
            isRemoteVideoEnabled = false,
            callStartedAtMs = 0L,
            isCallRingbackActive = false
        )
        scope.launch(Dispatchers.IO) {
            if (!_state.value.isConnected || !_state.value.isVerifiedSession || sessionKey == null) {
                attemptAutoReconnectToPairedPartner(forceImmediate = true)
                repeat(15) {
                    if (_state.value.callStatus != VoiceCallStatus.OUTGOING_RINGING) {
                        return@launch
                    }
                    if (_state.value.isConnected && _state.value.isVerifiedSession && sessionKey != null) {
                        return@repeat
                    }
                    delay(120)
                }
            }
            if (_state.value.callStatus != VoiceCallStatus.OUTGOING_RINGING) return@launch
            val key = sessionKey
            if (!_state.value.isConnected || !_state.value.isVerifiedSession || key == null) {
                val prev = _state.value
                voiceCallEngine.stopCallTones()
                _state.value = prev.copy(
                    callStatus = VoiceCallStatus.IDLE,
                    isVideoCall = false,
                    isLocalVideoEnabled = false,
                    isRemoteVideoEnabled = false,
                    callStartedAtMs = 0L,
                    isCallRingbackActive = false
                )
                logCallHistoryRecord(prev, endedByPartner = false, forcedOutcome = "NO_ANSWER")
                val now = System.currentTimeMillis()
                _lastCallOfflineAtMs.value = now
                _callOfflineEvents.tryEmit(now)
                return@launch
            }
            val sent = transmitEncryptedInner(
                InnerAction(
                    action = ACTION_VOICE_SIGNAL,
                    itemId = "call",
                    jsonBody = voiceAdapter.toJson(VoiceSignalPayload(if (withVideo) "VIDEO_OFFER" else "OFFER"))
                ),
                key
            )
            if (!sent) {
                val prev = _state.value
                voiceCallEngine.stopCallTones()
                _state.value = prev.copy(
                    callStatus = VoiceCallStatus.IDLE,
                    isVideoCall = false,
                    isLocalVideoEnabled = false,
                    isRemoteVideoEnabled = false,
                    callStartedAtMs = 0L,
                    isCallRingbackActive = false
                )
                logCallHistoryRecord(prev, endedByPartner = false, forcedOutcome = "NO_ANSWER")
                val now = System.currentTimeMillis()
                _lastCallOfflineAtMs.value = now
                _callOfflineEvents.tryEmit(now)
                return@launch
            }
            // Start ringback tone ONLY after verifying the partner is connected and the offer packet was delivered.
            val cur = _state.value
            val linkFresh = lastRemotePacketAtMs > 0L && (System.currentTimeMillis() - lastRemotePacketAtMs) <= 35_000L
            if (cur.callStatus == VoiceCallStatus.OUTGOING_RINGING &&
                cur.isConnected && cur.isVerifiedSession && linkFresh &&
                !cur.isCallRingbackActive
            ) {
                _state.value = cur.copy(isCallRingbackActive = true)
                voiceCallEngine.startOutgoingRingback()
            }
        }
    }

    fun acceptIncomingCall(enableVideo: Boolean = _state.value.isVideoCall) {
        val videoActive = enableVideo
        val startMs = if (_state.value.callStartedAtMs > 0L) _state.value.callStartedAtMs else System.currentTimeMillis()
        _state.value = _state.value.copy(
            callStatus = VoiceCallStatus.ACTIVE,
            isVideoCall = _state.value.isVideoCall || videoActive,
            isLocalVideoEnabled = videoActive,
            callStartedAtMs = startMs,
            isCallRingbackActive = false
        )
        sendEncryptedAction(
            ACTION_VOICE_SIGNAL,
            "call",
            voiceAdapter.toJson(VoiceSignalPayload(if (videoActive) "VIDEO_ACCEPT" else "ACCEPT")),
            enqueueIfOffline = false
        )
        if (videoActive) {
            sendEncryptedAction(
                ACTION_VOICE_SIGNAL,
                "call_cam",
                voiceAdapter.toJson(VoiceSignalPayload("VIDEO_ON")),
                enqueueIfOffline = false
            )
        }
        voiceCallEngine.startAudioStream()
    }

    fun toggleCallVideo() {
        if (_state.value.callStatus != VoiceCallStatus.ACTIVE) return
        val next = !_state.value.isLocalVideoEnabled
        localVideoSessionEpoch++
        if (!next) {
            drainVideoSendChannel()
        }
        _state.value = _state.value.copy(
            isVideoCall = _state.value.isVideoCall || next || _state.value.isRemoteVideoEnabled,
            isLocalVideoEnabled = next
        )
        val cmd = if (next) "VIDEO_ON" else "VIDEO_OFF"
        sendEncryptedAction(
            ACTION_VOICE_SIGNAL,
            "call_cam",
            voiceAdapter.toJson(VoiceSignalPayload(cmd)),
            enqueueIfOffline = false
        )
        if (!next) {
            scope.launch(Dispatchers.IO) {
                delay(220L)
                val cur = _state.value
                if (cur.callStatus == VoiceCallStatus.ACTIVE && !cur.isLocalVideoEnabled && !cur.isScreenSharing) {
                    sendEncryptedAction(
                        ACTION_VOICE_SIGNAL,
                        "call_cam_off",
                        voiceAdapter.toJson(VoiceSignalPayload("VIDEO_OFF")),
                        enqueueIfOffline = false
                    )
                }
            }
        }
    }

    fun switchCallCamera() {
        _state.value = _state.value.copy(isFrontCamera = !_state.value.isFrontCamera)
    }

    fun endOrRejectVoiceCall() {
        val prevState = _state.value
        val wasInCall = prevState.callStatus != VoiceCallStatus.IDLE
        voiceCallEngine.stopAudioStream()
        localVideoSessionEpoch++
        drainVideoSendChannel()
        clearRemoteVideoState(markOffCooldown = false)
        clearWebCallMediaBuffers()
        _state.value = prevState.copy(
            callStatus = VoiceCallStatus.IDLE,
            isVideoCall = false,
            isLocalVideoEnabled = false,
            isRemoteVideoEnabled = false,
            isScreenSharing = false,
            callStartedAtMs = 0L,
            isCallRingbackActive = false
        )
        sendEncryptedAction(
            ACTION_VOICE_SIGNAL,
            "call",
            voiceAdapter.toJson(VoiceSignalPayload(if (prevState.callStatus == VoiceCallStatus.INCOMING_RINGING) "REJECT" else "END")),
            enqueueIfOffline = false
        )
        if (wasInCall) {
            logCallHistoryRecord(prevState, endedByPartner = false)
            val now = System.currentTimeMillis()
            _lastCallEndedAtMs.value = now
            _callEndedEvents.tryEmit(now)
        }
    }

    fun setScreenSharingActive(active: Boolean) {
        val st = _state.value
        if (st.callStatus != VoiceCallStatus.ACTIVE && active) return
        localVideoSessionEpoch++
        val keepLocalVideo = if (active) false else st.isLocalVideoEnabled
        if (!active && !keepLocalVideo) {
            drainVideoSendChannel()
        }
        _state.value = st.copy(
            isScreenSharing = active,
            isVideoCall = st.isVideoCall || active,
            isLocalVideoEnabled = keepLocalVideo
        )
        if (st.callStatus == VoiceCallStatus.ACTIVE) {
            val cmd = if (active || keepLocalVideo) "VIDEO_ON" else "VIDEO_OFF"
            sendEncryptedAction(
                ACTION_VOICE_SIGNAL,
                "call_cam",
                voiceAdapter.toJson(VoiceSignalPayload(cmd)),
                enqueueIfOffline = false
            )
            if (cmd == "VIDEO_OFF") {
                scope.launch(Dispatchers.IO) {
                    delay(220L)
                    val cur = _state.value
                    if (cur.callStatus == VoiceCallStatus.ACTIVE && !cur.isLocalVideoEnabled && !cur.isScreenSharing) {
                        sendEncryptedAction(
                            ACTION_VOICE_SIGNAL,
                            "call_cam_off",
                            voiceAdapter.toJson(VoiceSignalPayload("VIDEO_OFF")),
                            enqueueIfOffline = false
                        )
                    }
                }
            }
        }
    }

    fun sendScreenShareFrame(jpegBytes: ByteArray, seq: Long) {
        val st = _state.value
        if (st.callStatus != VoiceCallStatus.ACTIVE || !st.isScreenSharing) return
        if (sessionKey == null) return
        videoSendChannel.trySend(Triple(jpegBytes, seq, localVideoSessionEpoch))
    }

    fun sendTypingIndicator(typing: Boolean) {
        if (!_state.value.isConnected || !_state.value.isVerifiedSession) return
        sendEncryptedAction(
            ACTION_TYPING,
            "typing",
            typingAdapter.toJson(TypingSyncPayload(typing)),
            enqueueIfOffline = false
        )
    }

    fun editChatMessage(id: String, newText: String) {
        val clean = newText.trim()
        if (clean.isBlank()) return
        scope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            db.chatDao().editMessageText(id, clean, now)
            sendEncryptedAction(
                ACTION_CHAT_EDIT,
                id,
                chatEditAdapter.toJson(ChatEditSyncPayload(id = id, text = clean, editedAt = now)),
                enqueueIfOffline = true
            )
        }
    }

    fun deleteCallLogsByIds(ids: List<String>) {
        if (ids.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            db.chatDao().deleteByIds(ids)
        }
    }

    private fun logCallHistoryRecord(
        prevState: P2pUiState,
        endedByPartner: Boolean,
        forcedOutcome: String? = null
    ) {
        val outcome = forcedOutcome ?: when {
            prevState.callStatus == VoiceCallStatus.ACTIVE && prevState.callStartedAtMs > 0L -> "ANSWERED"
            prevState.callStatus == VoiceCallStatus.OUTGOING_RINGING ->
                if (endedByPartner) "NO_ANSWER" else "CANCELED"
            prevState.callStatus == VoiceCallStatus.INCOMING_RINGING -> "MISSED"
            else -> "ANSWERED"
        }
        val durationSec = if (outcome == "ANSWERED" && prevState.callStartedAtMs > 0L) {
            ((System.currentTimeMillis() - prevState.callStartedAtMs) / 1000L).coerceAtLeast(1L)
        } else {
            0L
        }
        val mm = durationSec / 60L
        val ss = durationSec % 60L
        val durStr = "%02d:%02d".format(Locale.US, mm, ss)
        val kind = if (prevState.isVideoCall) "VIDEO" else "VOICE"
        val sender = if (callInitiatedByMe) "ME" else "PARTNER"
        val now = System.currentTimeMillis()
        scope.launch(Dispatchers.IO) {
            db.chatDao().upsert(
                ChatMessageEntity(
                    id = "call_${UUID.randomUUID()}",
                    senderId = sender,
                    msgType = "CALL",
                    text = "$outcome|$durStr|$kind",
                    status = "READ",
                    epochDay = EpochDayUtils.millisToLocalEpochDay(now),
                    createdAt = now
                )
            )
        }
    }

    fun sendVideoFrame(jpegBytes: ByteArray, seq: Long) {
        if (_state.value.callStatus != VoiceCallStatus.ACTIVE || !_state.value.isLocalVideoEnabled) return
        val now = System.currentTimeMillis()
        if (now - lastVideoSentMs < 50L) return
        if (sessionKey == null) return
        lastVideoSentMs = now
        videoSendChannel.trySend(Triple(jpegBytes, seq, localVideoSessionEpoch))
    }

    private fun sendVoiceAudioFrame(pcmBase64: String, seq: Long) {
        if (_state.value.callStatus != VoiceCallStatus.ACTIVE) return
        if (sessionKey == null) return
        audioSendChannel.trySend(pcmBase64 to seq)
    }

    fun sendExternalAudioFrame(pcmBase64: String, seq: Long) {
        if (_state.value.callStatus != VoiceCallStatus.ACTIVE) return
        if (sessionKey == null || pcmBase64.isBlank()) return
        audioSendChannel.trySend(pcmBase64 to seq)
    }

    fun sendExternalVideoFrame(jpegBytes: ByteArray, seq: Long) {
        val st = _state.value
        if (st.callStatus != VoiceCallStatus.ACTIVE || (!st.isLocalVideoEnabled && !st.isScreenSharing)) return
        if (sessionKey == null || jpegBytes.isEmpty()) return
        val now = System.currentTimeMillis()
        if (now - lastVideoSentMs < 55L) return
        lastVideoSentMs = now
        videoSendChannel.trySend(Triple(jpegBytes, seq, localVideoSessionEpoch))
    }

    private fun drainVideoSendChannel() {
        while (videoSendChannel.tryReceive().isSuccess) {
            // discard queued stale frames
        }
    }

    private fun clearRemoteVideoState(markOffCooldown: Boolean) {
        videoStaleWatchdogJob?.cancel()
        videoStaleWatchdogJob = null
        lastRemoteVideoSeq = -1L
        lastRemoteVideoFrameAtMs = 0L
        if (markOffCooldown) {
            lastVideoOffAtMs = System.currentTimeMillis()
        } else {
            lastVideoOffAtMs = 0L
        }
        _remoteVideoFrame.value = null
        synchronized(webMediaLock) {
            webIncomingVideoBase64 = ""
            webIncomingVideoSeq++
        }
    }

    private fun ensureRemoteVideoStaleWatchdog() {
        if (videoStaleWatchdogJob?.isActive == true) return
        videoStaleWatchdogJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(1000L)
                val cur = _state.value
                if (cur.callStatus != VoiceCallStatus.ACTIVE || !cur.isRemoteVideoEnabled) {
                    break
                }
                val lastAt = lastRemoteVideoFrameAtMs
                if (lastAt > 0L && (System.currentTimeMillis() - lastAt) > 4000L) {
                    clearRemoteVideoState(markOffCooldown = true)
                    _state.value = _state.value.copy(isRemoteVideoEnabled = false)
                    break
                }
            }
        }
    }

    fun getWebIncomingMedia(afterAudioSeq: Long, afterVideoSeq: Long): WebIncomingMediaSnapshot {
        synchronized(webMediaLock) {
            val frames = if (afterAudioSeq < 0L) {
                emptyList()
            } else {
                webIncomingAudioBuffer
                    .filter { it.first > afterAudioSeq }
                    .map { it.second }
            }
            val latestVidSeq = webIncomingVideoSeq
            val vid = if (latestVidSeq > afterVideoSeq && _state.value.isRemoteVideoEnabled) {
                webIncomingVideoBase64
            } else {
                ""
            }
            return WebIncomingMediaSnapshot(
                audioSeq = webIncomingAudioSeq,
                audioFramesBase64 = frames,
                videoSeq = latestVidSeq,
                videoFrameBase64 = vid
            )
        }
    }

    private fun clearWebCallMediaBuffers() {
        synchronized(webMediaLock) {
            webIncomingAudioBuffer.clear()
            webIncomingVideoBase64 = ""
        }
    }

    fun encodeImageForSync(path: String?, maxDim: Int = 1080, quality: Int = 82): String? {
        if (path.isNullOrBlank()) return null
        return runCatching {
            val file = File(path)
            if (!file.exists() || file.length() <= 0L) return null
            if (file.length() <= 900 * 1024L) {
                return Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            var sample = 1
            while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
            val ratio = minOf(maxDim.toFloat() / bmp.width.coerceAtLeast(1), maxDim.toFloat() / bmp.height.coerceAtLeast(1), 1f)
            val scaled = if (ratio < 1f) {
                bmp.scale((bmp.width * ratio).toInt().coerceAtLeast(1), (bmp.height * ratio).toInt().coerceAtLeast(1))
            } else {
                bmp
            }
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
            if (scaled !== bmp) scaled.recycle()
            bmp.recycle()
            Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        }.getOrNull()
    }

    private fun savePartnerAvatarFromBase64(b64: String?): String? {
        if (b64.isNullOrBlank()) return null
        return runCatching {
            val bytes = Base64.decode(b64, Base64.NO_WRAP)
            if (bytes.isEmpty() || bytes.size > 10 * 1024 * 1024) return null
            val baseDir = File(context.filesDir, "media").apply { mkdirs() }
            baseDir.listFiles { f -> f.name.startsWith("partner_avatar_") }?.forEach { it.delete() }
            val target = File(baseDir, "partner_avatar_${System.currentTimeMillis()}.jpg")
            target.writeBytes(bytes)
            target.absolutePath
        }.getOrNull()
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
            TransportChannel.NONE -> false
        }
    }

    companion object {
        const val PAIRING_CODE_PREFIX = "BAYNANA1:"

        const val TYPE_HELLO = "HELLO"
        const val TYPE_KEM_FINISH = "KEM_FINISH"
        const val TYPE_E2EE = "E2EE"
        const val TYPE_PING = "PING"
        const val TYPE_PONG = "PONG"
        const val TYPE_UNPAIR_NOTICE = "UNPAIR_NOTICE"

        const val ACTION_PAIR_CONFIRMED = "PAIR_CONFIRMED"
        const val ACTION_CHAT = "CHAT"
        const val ACTION_CHAT_EDIT = "CHAT_EDIT"
        const val ACTION_PRESENCE = "PRESENCE"
        const val ACTION_TYPING = "TYPING"
        const val ACTION_ACK = "ACK"
        const val ACTION_RECALL = "RECALL"
        const val ACTION_LOVE_LETTER = "LOVE_LETTER"
        const val ACTION_LOVE_LETTER_DELETE = "LOVE_LETTER_DELETE"
        const val ACTION_MEMORY = "MEMORY"
        const val ACTION_MEMORY_UPDATE = "MEMORY_UPDATE"
        const val ACTION_MEMORY_DELETE = "MEMORY_DELETE"
        const val ACTION_NOTE = "NOTE"
        const val ACTION_NOTE_DELETE = "NOTE_DELETE"
        const val ACTION_CALENDAR = "CALENDAR"
        const val ACTION_CALENDAR_DELETE = "CALENDAR_DELETE"
        const val ACTION_ALBUM = "ALBUM"
        const val ACTION_ALBUM_DELETE = "ALBUM_DELETE"
        const val ACTION_PROFILE = "PROFILE"
        const val ACTION_HOME_COVER = "HOME_COVER"
        const val ACTION_HEART_BURST = "HEART_BURST"
        const val ACTION_VOICE_SIGNAL = "VOICE"
        const val ACTION_ENDPOINT_UPDATE = "ENDPOINT_UPDATE"
        const val ACTION_DISCONNECT = "DISCONNECT"
        const val PENDING_FILE_PREFIX = "@FILE:"

        internal fun classifyPartnerEndpointUpdate(
            remoteIp: String?,
            reportedLocalIp: String?,
            reportedZtIp: String?,
            isRemoteZeroTier: Boolean
        ): Pair<String?, String?> {
            val cleanRemote = remoteIp?.trim()?.takeIf { it.isNotBlank() }
            val cleanLocal = reportedLocalIp?.trim()?.takeIf { it.isNotBlank() }
            val cleanZt = reportedZtIp?.trim()?.takeIf { it.isNotBlank() }
            val resolvedZt = cleanZt ?: cleanRemote?.takeIf { isRemoteZeroTier }
            val resolvedLan = cleanLocal ?: cleanRemote?.takeIf { !isRemoteZeroTier && it != resolvedZt }
            return resolvedLan to resolvedZt
        }
    }
}
