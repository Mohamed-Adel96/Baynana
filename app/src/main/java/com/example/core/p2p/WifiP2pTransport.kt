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
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket

data class DiscoveredWifiPeer(
    val serviceName: String,
    val host: String,
    val port: Int
)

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

    private val _discoveredPeers = MutableStateFlow<List<DiscoveredWifiPeer>>(emptyList())
    val discoveredPeers: StateFlow<List<DiscoveredWifiPeer>> = _discoveredPeers.asStateFlow()

    private var serverSocket: ServerSocket? = null
    private var activeSocket: Socket? = null
    private var outputStream: DataOutputStream? = null
    private var serverJob: Job? = null
    private var readerJob: Job? = null

    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var registeredServiceName: String? = null
    private var localPort: Int = 0

    fun getListeningPort(): Int = localPort

    fun isServerRunning(): Boolean =
        serverJob?.isActive == true && serverSocket?.isClosed == false && localPort > 0

    fun getLocalIpv4Address(): String? {
        val candidates = mutableListOf<Pair<Int, String>>()
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching
            while (interfaces.hasMoreElements()) {
                val nif = interfaces.nextElement()
                if (!nif.isUp || nif.isLoopback) continue
                val ifName = nif.name.orEmpty().lowercase()
                val baseScore = when {
                    ifName.startsWith("wlan") || ifName.startsWith("ap") || ifName.contains("wifi") -> 100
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
        if (!best.isNullOrBlank()) return best

        @Suppress("DEPRECATION")
        val wifiIp = runCatching {
            val ip = wifiManager?.connectionInfo?.ipAddress ?: 0
            if (ip != 0) {
                "${ip and 0xff}.${ip shr 8 and 0xff}.${ip shr 16 and 0xff}.${ip shr 24 and 0xff}"
            } else null
        }.getOrNull()
        if (!wifiIp.isNullOrBlank()) return wifiIp

        return candidates.maxByOrNull { it.first }?.second
    }

    private fun acquireMulticastLock() {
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
    }

    private fun releaseMulticastLock() {
        runCatching {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        }
    }

    fun startServerAndAdvertise(deviceLabel: String) {
        stopServerAndAdvertise()
        acquireMulticastLock()
        serverJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val ss = ServerSocket(0)
                serverSocket = ss
                localPort = ss.localPort
                registerNsdService(deviceLabel, localPort)
                onServerListening(getLocalIpv4Address(), localPort)
                while (isActive && !ss.isClosed) {
                    val client = ss.accept()
                    attachSocket(client)
                }
            }.onFailure { err ->
                onConnectionError(err.localizedMessage ?: "Server socket error")
            }
        }
    }

    fun startDiscovery() {
        stopDiscovery()
        acquireMulticastLock()
        val mgr = nsdManager ?: return
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}
            override fun onServiceFound(service: NsdServiceInfo) {
                val cleanType = service.serviceType.trimEnd('.')
                if (cleanType != SERVICE_TYPE_NO_DOT) return
                if (service.serviceName == registeredServiceName) return
                runCatching {
                    @Suppress("DEPRECATION")
                    mgr.resolveService(service, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                        override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                            @Suppress("DEPRECATION")
                            val host = serviceInfo.host?.hostAddress ?: return
                            val port = serviceInfo.port
                            if (port <= 0) return
                            val myIp = getLocalIpv4Address()
                            if (host == myIp && port == localPort) return
                            val peer = DiscoveredWifiPeer(serviceInfo.serviceName, host, port)
                            val updated = (_discoveredPeers.value.filterNot {
                                it.host == host && it.port == port
                            } + peer)
                            _discoveredPeers.value = updated
                        }
                    })
                }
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

    fun connectToPeer(host: String, port: Int) {
        scope.launch(Dispatchers.IO) {
            runCatching {
                val socket = Socket()
                socket.tcpNoDelay = true
                socket.connect(InetSocketAddress(host.trim(), port), 8000)
                attachSocket(socket)
            }.onFailure { err ->
                onConnectionError(err.localizedMessage ?: "Wi-Fi connection failed")
                if (activeSocket == null) {
                    onConnectionStateChanged(false, null)
                }
            }
        }
    }

    fun sendPacketJson(json: String): Boolean {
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
        closeActiveSocketInternal(notifyDisconnected = false)
        runCatching { socket.tcpNoDelay = true }
        activeSocket = socket
        outputStream = DataOutputStream(socket.getOutputStream())
        val remoteLabel = socket.inetAddress?.hostAddress
        onConnectionStateChanged(true, remoteLabel)

        readerJob = scope.launch(Dispatchers.IO) {
            val input = DataInputStream(socket.getInputStream())
            runCatching {
                while (isActive && !socket.isClosed) {
                    val length = input.readInt()
                    if (length <= 0 || length > MAX_PACKET_BYTES) break
                    val buf = ByteArray(length)
                    input.readFully(buf)
                    onPacketReceived(String(buf, Charsets.UTF_8))
                }
            }
            if (activeSocket === socket) {
                closeActiveSocketInternal(notifyDisconnected = true)
            }
        }
    }

    private fun registerNsdService(deviceLabel: String, port: Int) {
        val mgr = nsdManager ?: return
        val asciiLabel = deviceLabel
            .replace(Regex("[^a-zA-Z0-9_-]"), "")
            .take(24)
            .ifBlank { "Device" }
        val suffix = (System.currentTimeMillis() % 10000).toString().padStart(4, '0')
        val serviceInfo = NsdServiceInfo().apply {
            serviceName = "Baynana-$asciiLabel-$suffix"
            serviceType = SERVICE_TYPE
            setPort(port)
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
        readerJob?.cancel()
        readerJob = null
        runCatching { outputStream?.close() }
        runCatching { activeSocket?.close() }
        outputStream = null
        activeSocket = null
        if (notifyDisconnected) {
            onConnectionStateChanged(false, null)
        }
    }

    fun stopServerAndAdvertise() {
        closeActiveSocketInternal(notifyDisconnected = true)
        stopDiscovery()
        releaseMulticastLock()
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
        private const val SERVICE_TYPE = "_baynana._tcp."
        private const val SERVICE_TYPE_NO_DOT = "_baynana._tcp"
        private const val MAX_PACKET_BYTES = 32 * 1024 * 1024
    }
}
