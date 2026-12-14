package com.example.core.p2p

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import kotlinx.coroutines.delay
import org.json.JSONObject

data class DiscoveredWifiPeer(
    val serviceName: String,
    val host: String,
    val port: Int,
    val displayName: String = cleanPeerDisplayName(serviceName, null)
)

internal fun cleanPeerDisplayName(rawServiceName: String, txtName: String?): String {
    val fromTxt = txtName?.trim().orEmpty()
    if (fromTxt.isNotEmpty()) return fromTxt
    val unescaped = unescapeMdnsString(rawServiceName).trim()
    val withoutAppPrefix = unescaped
        .replace(Regex("^Baynana[-_ ]+", RegexOption.IGNORE_CASE), "")
    val withoutSuffix = withoutAppPrefix
        .replace(Regex("(?:\\s*\\(\\d+\\))+$"), "")
        .replace(Regex("[-_]\\d{4}$"), "")
        .trim()
    return withoutSuffix.ifBlank { withoutAppPrefix.ifBlank { unescaped } }
}

private fun unescapeMdnsString(raw: String): String {
    if (!raw.contains('\\')) return raw
    val bytes = ArrayList<Byte>(raw.length)
    var i = 0
    while (i < raw.length) {
        if (raw[i] == '\\' && i + 3 < raw.length &&
            raw[i + 1].isDigit() && raw[i + 2].isDigit() && raw[i + 3].isDigit()
        ) {
            val code = raw.substring(i + 1, i + 4).toIntOrNull()
            if (code != null && code in 0..255) {
                bytes.add(code.toByte())
                i += 4
                continue
            }
        }
        bytes.addAll(raw[i].toString().toByteArray(Charsets.UTF_8).toList())
        i++
    }
    return String(bytes.toByteArray(), Charsets.UTF_8)
}

class WifiP2pTransport(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onPacketReceived: (String) -> Unit,
    private val onConnectionStateChanged: (Boolean, String?) -> Unit,
    private val onConnectionError: (String) -> Unit = {},
    private val onServerListening: (String?, Int) -> Unit = { _, _ -> }
) {
    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private var multicastLock: WifiManager.MulticastLock? = null
    private var multicastBurstJob: Job? = null
    private var wifiLock: WifiManager.WifiLock? = null

    private val _discoveredPeers = MutableStateFlow<List<DiscoveredWifiPeer>>(emptyList())
    val discoveredPeers: StateFlow<List<DiscoveredWifiPeer>> = _discoveredPeers.asStateFlow()

    private var serverSocket: ServerSocket? = null
    @Volatile private var activeSocket: Socket? = null
    @Volatile private var outputStream: DataOutputStream? = null
    private var serverJob: Job? = null
    private var readerJob: Job? = null
    private var beaconListenerJob: Job? = null
    @Volatile private var beaconSocket: DatagramSocket? = null

    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    @Volatile private var registeredServiceName: String? = null
    @Volatile private var lastAdvertisedLabel: String? = null
    @Volatile private var localPort: Int = 0
    @Volatile private var isConnectingOutbound: Boolean = false
    @Volatile private var cachedLocalIp: String? = null
    @Volatile private var cachedZtIp: String? = null
    @Volatile private var lastIpScanMs: Long = 0L
    private val socketLock = Any()
    private val resolveQueue = ArrayDeque<NsdServiceInfo>()
    private var isResolvingNsd = false

    fun getListeningPort(): Int = localPort

    fun isServerRunning(): Boolean =
        serverJob?.isActive == true && serverSocket?.isClosed == false && localPort > 0

    fun isDiscovering(): Boolean = discoveryListener != null

    fun invalidateIpCache() {
        lastIpScanMs = 0L
    }

    fun getLocalIpv4Address(): String? {
        val now = System.currentTimeMillis()
        val cached = cachedLocalIp
        if (now - lastIpScanMs < 4_000L && lastIpScanMs > 0L && cached != null) {
            return cached
        }
        val candidates = mutableListOf<Pair<Int, String>>()
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching
            while (interfaces.hasMoreElements()) {
                val nif = interfaces.nextElement()
                if (!nif.isUp || nif.isLoopback) continue
                val ifName = nif.name.orEmpty().lowercase()
                val baseScore = when {
                    ifName.contains("wlan") || ifName.startsWith("ap") || ifName.contains("wifi") || ifName.startsWith("p2p") -> 100
                    ifName.startsWith("eth") -> 80
                    ifName.startsWith("rmnet") || ifName.startsWith("ccmni") ||
                        ifName.startsWith("pdp") || ifName.startsWith("tun") ||
                        ifName.startsWith("ppp") || ifName.startsWith("dummy") -> -100
                    else -> 10
                }
                val addrs = nif.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        val siteScore = if (addr.isSiteLocalAddress) 50 else 0
                        candidates.add((baseScore + siteScore) to ip)
                    }
                }
            }
        }
        val best = candidates.maxByOrNull { it.first }?.takeIf { it.first > 0 }?.second
        if (!best.isNullOrBlank()) {
            cachedLocalIp = best
            lastIpScanMs = System.currentTimeMillis()
            return best
        }

        @Suppress("DEPRECATION")
        val wifiIp = runCatching {
            val ip = wifiManager?.connectionInfo?.ipAddress ?: 0
            if (ip != 0) {
                "${ip and 0xff}.${ip shr 8 and 0xff}.${ip shr 16 and 0xff}.${ip shr 24 and 0xff}"
            } else null
        }.getOrNull()
        if (!wifiIp.isNullOrBlank()) {
            cachedLocalIp = wifiIp
            lastIpScanMs = System.currentTimeMillis()
            return wifiIp
        }

        return candidates.maxByOrNull { it.first }?.second.also {
            cachedLocalIp = it
            lastIpScanMs = System.currentTimeMillis()
        }
    }

    fun getZeroTierIpv4Address(): String? {
        val candidates = mutableListOf<Pair<Int, String>>()
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching
            while (interfaces.hasMoreElements()) {
                val nif = interfaces.nextElement()
                if (!nif.isUp || nif.isLoopback) continue
                val ifName = nif.name.orEmpty().lowercase()
                val isTunnel = ifName.startsWith("zt") || ifName.startsWith("tun") || ifName.startsWith("tap")
                if (!isTunnel) continue
                val addrs = nif.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        val score = if (ifName.startsWith("zt")) 100 else 60
                        candidates.add(score to ip)
                    }
                }
            }
        }
        return candidates.maxByOrNull { it.first }?.second.also { cachedZtIp = it }
    }

    fun acquireDiscoveryMulticastBurst(durationMs: Long = 10_000L) {
        runCatching {
            if (multicastLock == null) {
                multicastLock = wifiManager?.createMulticastLock("BaynanaNsdLock")?.apply {
                    setReferenceCounted(false)
                }
            }
            if (multicastLock?.isHeld == false) {
                multicastLock?.acquire()
            }
        }
        multicastBurstJob?.cancel()
        multicastBurstJob = scope.launch {
            delay(durationMs)
            releaseMulticastLock()
        }
    }

    fun releaseMulticastLock() {
        multicastBurstJob?.cancel()
        multicastBurstJob = null
        runCatching {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        }
    }

    fun setCallLowLatencyLock(active: Boolean) {
        runCatching {
            if (active) {
                if (wifiLock == null) {
                    @Suppress("DEPRECATION")
                    val mode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                        WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                    } else {
                        WifiManager.WIFI_MODE_FULL_HIGH_PERF
                    }
                    wifiLock = wifiManager?.createWifiLock(mode, "BaynanaP2pWifiLock")?.apply {
                        setReferenceCounted(false)
                    }
                }
                if (wifiLock?.isHeld == false) {
                    wifiLock?.acquire()
                }
            } else {
                if (wifiLock?.isHeld == true) {
                    wifiLock?.release()
                }
            }
        }
    }

    fun pauseDiscoveryForConnectedSession() {
        stopDiscovery()
        releaseMulticastLock()
    }

    fun startServerAndAdvertise(deviceLabel: String) {
        stopServerAndAdvertise()
        serverJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val ss = runCatching {
                    ServerSocket().apply {
                        reuseAddress = true
                        bind(InetSocketAddress(PREFERRED_P2P_PORT))
                    }
                }.getOrElse {
                    ServerSocket(0)
                }
                serverSocket = ss
                localPort = ss.localPort
                registerNsdService(deviceLabel, localPort)
                startBeaconListener()
                sendDiscoveryBeaconBurst()
                invalidateIpCache()
                onServerListening(getLocalIpv4Address(), localPort)
                while (isActive && !ss.isClosed) {
                    val client = runCatching { ss.accept() }.getOrNull() ?: break
                    runCatching { attachSocket(client) }
                }
            }.onFailure { err ->
                onConnectionError(err.localizedMessage ?: "Server socket error")
            }
        }
    }

    private fun startBeaconListener() {
        beaconListenerJob?.cancel()
        runCatching { beaconSocket?.close() }
        beaconListenerJob = scope.launch(Dispatchers.IO) {
            val sock = runCatching {
                DatagramSocket(null).apply {
                    reuseAddress = true
                    broadcast = true
                    soTimeout = 0
                    bind(InetSocketAddress(BEACON_PORT))
                }
            }.getOrNull() ?: return@launch
            beaconSocket = sock
            val buf = ByteArray(1024)
            while (isActive && !sock.isClosed) {
                try {
                    val pkt = DatagramPacket(buf, buf.size)
                    sock.receive(pkt)
                    val senderIp = pkt.address?.hostAddress ?: continue
                    val myIp = cachedLocalIp ?: getLocalIpv4Address()
                    val myZt = cachedZtIp ?: getZeroTierIpv4Address()
                    if (senderIp == "127.0.0.1" || senderIp == myIp || senderIp == myZt) continue
                    val raw = String(pkt.data, pkt.offset, pkt.length, Charsets.UTF_8)
                    val obj = runCatching { JSONObject(raw) }.getOrNull() ?: continue
                    if (obj.optInt("baynana_beacon", 0) != 1) continue
                    val peerPort = obj.optInt("port", PREFERRED_P2P_PORT)
                    if (peerPort !in 1..65535) continue
                    val peerName = obj.optString("dn", "").trim().ifBlank { "Baynana" }
                    val isReply = obj.optBoolean("reply", false)
                    val peer = DiscoveredWifiPeer(
                        serviceName = "Beacon-$senderIp-$peerPort",
                        host = senderIp,
                        port = peerPort,
                        displayName = peerName
                    )
                    val existing = _discoveredPeers.value
                    _discoveredPeers.value = existing.filterNot { it.host == senderIp } + peer
                    if (!isReply && localPort > 0) {
                        sendBeaconPacketToAddress(pkt.address, isReply = true)
                    }
                } catch (_: Throwable) {
                    if (sock.isClosed) break
                }
            }
        }
    }

    fun sendDiscoveryBeaconBurst() {
        val port = localPort
        if (port <= 0) return
        scope.launch(Dispatchers.IO) {
            val targets = LinkedHashSet<InetAddress>()
            runCatching { targets.add(InetAddress.getByName("255.255.255.255")) }
            runCatching {
                val nifs = NetworkInterface.getNetworkInterfaces()
                while (nifs != null && nifs.hasMoreElements()) {
                    val nif = nifs.nextElement()
                    if (!nif.isUp || nif.isLoopback) continue
                    for (ia in nif.interfaceAddresses) {
                        val bc = ia.broadcast
                        if (bc is Inet4Address) targets.add(bc)
                    }
                }
            }
            for (addr in targets) {
                sendBeaconPacketToAddress(addr, isReply = false)
            }
        }
    }

    private fun sendBeaconPacketToAddress(addr: InetAddress, isReply: Boolean) {
        val port = localPort
        if (port <= 0) return
        runCatching {
            val name = (lastAdvertisedLabel ?: android.os.Build.MODEL ?: "Baynana").take(32)
            val payload = JSONObject().apply {
                put("baynana_beacon", 1)
                put("port", port)
                put("dn", name)
                put("reply", isReply)
            }.toString().toByteArray(Charsets.UTF_8)
            val pkt = DatagramPacket(payload, payload.size, addr, BEACON_PORT)
            val sock = beaconSocket
            if (sock != null && !sock.isClosed) {
                sock.send(pkt)
            } else {
                DatagramSocket().use { tmp ->
                    tmp.broadcast = true
                    tmp.send(pkt)
                }
            }
        }
    }

    fun startDiscovery(acquireMulticast: Boolean = true, forceRestart: Boolean = true) {
        if (!forceRestart && discoveryListener != null) {
            if (acquireMulticast) acquireDiscoveryMulticastBurst()
            return
        }
        stopDiscovery()
        if (acquireMulticast) {
            acquireDiscoveryMulticastBurst()
        }
        val mgr = nsdManager ?: return
        synchronized(resolveQueue) {
            resolveQueue.clear()
            isResolvingNsd = false
        }
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}
            override fun onServiceFound(service: NsdServiceInfo) {
                val cleanType = service.serviceType.trim('.')
                if (!cleanType.contains(SERVICE_TYPE_NO_DOT, ignoreCase = true)) return
                if (service.serviceName == registeredServiceName) return
                enqueueResolve(mgr, service)
            }

            override fun onServiceLost(service: NsdServiceInfo) {
                _discoveredPeers.value = _discoveredPeers.value.filterNot {
                    it.serviceName == service.serviceName
                }
            }

            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                runCatching { mgr.stopServiceDiscovery(this) }
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                runCatching { mgr.stopServiceDiscovery(this) }
            }
        }
        discoveryListener = listener
        runCatching {
            mgr.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    private fun enqueueResolve(mgr: NsdManager, service: NsdServiceInfo) {
        val nextToResolve: NsdServiceInfo?
        synchronized(resolveQueue) {
            if (resolveQueue.none { it.serviceName == service.serviceName }) {
                resolveQueue.addLast(service)
            }
            if (isResolvingNsd) return
            nextToResolve = resolveQueue.removeFirstOrNull()
            if (nextToResolve != null) isResolvingNsd = true
        }
        if (nextToResolve != null) {
            resolveNext(mgr, nextToResolve)
        }
    }

    private fun resolveNext(mgr: NsdManager, service: NsdServiceInfo) {
        runCatching {
            @Suppress("DEPRECATION")
            mgr.resolveService(service, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    advanceResolveQueue(mgr)
                }

                override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                    @Suppress("DEPRECATION")
                    val host = serviceInfo.host?.hostAddress
                    val port = serviceInfo.port
                    if (!host.isNullOrBlank() && port > 0) {
                        val myIp = getLocalIpv4Address()
                        if (!(host == myIp && port == localPort)) {
                            val txtDisplay = runCatching {
                                serviceInfo.attributes?.get("dn")
                                    ?.takeIf { it.isNotEmpty() }
                                    ?.let { String(it, Charsets.UTF_8) }
                            }.getOrNull()
                            val friendlyName = cleanPeerDisplayName(serviceInfo.serviceName, txtDisplay)
                            val peer = DiscoveredWifiPeer(
                                serviceName = serviceInfo.serviceName,
                                host = host,
                                port = port,
                                displayName = friendlyName
                            )
                            val updated = (_discoveredPeers.value.filterNot {
                                it.host == host && it.port == port
                            } + peer)
                            _discoveredPeers.value = updated
                        }
                    }
                    advanceResolveQueue(mgr)
                }
            })
        }.onFailure {
            advanceResolveQueue(mgr)
        }
    }

    private fun advanceResolveQueue(mgr: NsdManager) {
        val next: NsdServiceInfo?
        synchronized(resolveQueue) {
            next = resolveQueue.removeFirstOrNull()
            if (next == null) {
                isResolvingNsd = false
            }
        }
        if (next != null) {
            resolveNext(mgr, next)
        }
    }

    fun hasActiveSocket(): Boolean =
        activeSocket?.let { it.isConnected && !it.isClosed } == true

    fun connectToPeer(host: String, port: Int, silent: Boolean = false) {
        connectToPeerWithFallback(listOf(host), port, silent)
    }

    fun connectToPeerWithFallback(
        hosts: List<String>,
        port: Int,
        silent: Boolean = false,
        fallbackPort: Int = 0
    ) {
        val uniqueHosts = hosts.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        val uniquePorts = listOf(port, fallbackPort).filter { it in 1..65535 }.distinct()
        if (uniqueHosts.isEmpty() || uniquePorts.isEmpty()) return
        val existing = activeSocket
        if (existing != null && existing.isConnected && !existing.isClosed &&
            existing.inetAddress?.hostAddress in uniqueHosts && existing.port in uniquePorts
        ) {
            return
        }
        if (isConnectingOutbound) return
        scope.launch(Dispatchers.IO) {
            isConnectingOutbound = true
            try {
                var lastErr: Throwable? = null
                var connected = false
                outer@ for (cleanHost in uniqueHosts) {
                    for (targetPort in uniquePorts) {
                        val attempt = runCatching {
                            val socket = Socket()
                            socket.tcpNoDelay = true
                            socket.keepAlive = true
                            socket.connect(InetSocketAddress(cleanHost, targetPort), 3_000)
                            attachSocket(socket)
                        }
                        if (attempt.isSuccess) {
                            connected = true
                            break@outer
                        } else {
                            lastErr = attempt.exceptionOrNull()
                        }
                    }
                }
                if (!connected) {
                    if (!silent) {
                        onConnectionError(lastErr?.localizedMessage ?: "Connection failed")
                    }
                    if (activeSocket == null) {
                        onConnectionStateChanged(false, null)
                    }
                }
            } finally {
                isConnectingOutbound = false
            }
        }
    }

    fun sendPacketJson(json: String): Boolean {
        val sock = activeSocket ?: return false
        if (sock.isClosed || !sock.isConnected) {
            closeActiveSocket()
            return false
        }
        val out = outputStream ?: return false
        return runCatching {
            val bytes = json.toByteArray(Charsets.UTF_8)
            synchronized(out) {
                out.writeInt(bytes.size)
                out.write(bytes)
                out.flush()
            }
            true
        }.getOrElse {
            closeActiveSocket()
            false
        }
    }

    private fun attachSocket(socket: Socket) {
        val remoteLabel: String?
        val openedOut = runCatching { DataOutputStream(socket.getOutputStream()) }.getOrNull() ?: run {
            runCatching { socket.close() }
            return
        }
        val openedIn = runCatching { DataInputStream(socket.getInputStream()) }.getOrNull() ?: run {
            runCatching { openedOut.close() }
            runCatching { socket.close() }
            return
        }
        synchronized(socketLock) {
            closeActiveSocketInternal(notifyDisconnected = false)
            runCatching {
                socket.tcpNoDelay = true
                socket.keepAlive = true
            }
            activeSocket = socket
            outputStream = openedOut
            remoteLabel = socket.inetAddress?.hostAddress
        }
        onConnectionStateChanged(true, remoteLabel)

        readerJob = scope.launch(Dispatchers.IO) {
            runCatching {
                while (isActive && !socket.isClosed) {
                    val length = openedIn.readInt()
                    if (length <= 0 || length > MAX_PACKET_BYTES) break
                    val buf = ByteArray(length)
                    openedIn.readFully(buf)
                    onPacketReceived(String(buf, Charsets.UTF_8))
                }
            }
            if (activeSocket === socket) {
                closeActiveSocketInternal(notifyDisconnected = true)
            }
        }
    }

    fun updateAdvertisedName(deviceLabel: String) {
        val trimmed = deviceLabel.trim()
        if (trimmed.isBlank() || trimmed == lastAdvertisedLabel) return
        val port = localPort
        if (port <= 0 || serverSocket?.isClosed != false) return
        registrationListener?.let { old ->
            runCatching { nsdManager?.unregisterService(old) }
        }
        registrationListener = null
        registerNsdService(trimmed, port)
    }

    private fun registerNsdService(deviceLabel: String, port: Int) {
        val mgr = nsdManager ?: return
        val cleanName = deviceLabel
            .replace(Regex("[.\\r\\n\\u0000]"), " ")
            .trim()
            .take(32)
            .ifBlank { android.os.Build.MODEL.orEmpty().ifBlank { "Device" } }
        lastAdvertisedLabel = cleanName
        val suffix = (System.currentTimeMillis() % 10000).toString().padStart(4, '0')
        val instanceName = "$cleanName-$suffix"
        val serviceInfo = NsdServiceInfo().apply {
            serviceName = instanceName
            serviceType = SERVICE_TYPE
            setPort(port)
            runCatching { setAttribute("dn", cleanName) }
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(nsdServiceInfo: NsdServiceInfo) {
                registeredServiceName = nsdServiceInfo.serviceName
            }

            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
            override fun onServiceUnregistered(arg0: NsdServiceInfo) {}
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
        }
        registrationListener = listener
        runCatching {
            mgr.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    fun stopDiscovery() {
        discoveryListener?.let { listener ->
            runCatching { nsdManager?.stopServiceDiscovery(listener) }
        }
        discoveryListener = null
    }

    fun closeActiveSocket() {
        closeActiveSocketInternal(notifyDisconnected = true)
    }

    private fun closeActiveSocketInternal(notifyDisconnected: Boolean) {
        synchronized(socketLock) {
            readerJob?.cancel()
            readerJob = null
            runCatching { outputStream?.close() }
            runCatching { activeSocket?.close() }
            outputStream = null
            activeSocket = null
        }
        if (notifyDisconnected) {
            onConnectionStateChanged(false, null)
        }
    }

    fun stopServerAndAdvertise() {
        closeActiveSocketInternal(notifyDisconnected = true)
        stopDiscovery()
        beaconListenerJob?.cancel()
        beaconListenerJob = null
        runCatching { beaconSocket?.close() }
        beaconSocket = null
        releaseMulticastLock()
        setCallLowLatencyLock(false)
        registrationListener?.let { listener ->
            runCatching { nsdManager?.unregisterService(listener) }
        }
        registrationListener = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        serverJob?.cancel()
        serverJob = null
    }

    companion object {
        const val PREFERRED_P2P_PORT = 45882
        private const val BEACON_PORT = 45883
        private const val SERVICE_TYPE = "_baynana._tcp."
        private const val SERVICE_TYPE_NO_DOT = "_baynana._tcp"
        private const val MAX_PACKET_BYTES = 64 * 1024 * 1024
    }
}
