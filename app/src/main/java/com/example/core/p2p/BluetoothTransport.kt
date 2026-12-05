package com.example.core.p2p

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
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
import java.util.UUID

data class DiscoveredBluetoothPeer(
    val name: String,
    val address: String,
    val isBonded: Boolean
)

class BluetoothTransport(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onPacketReceived: (String) -> Unit,
    private val onConnectionStateChanged: (Boolean, String?) -> Unit,
    private val onConnectionError: (String) -> Unit = {}
) {
    private val bluetoothManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter

    private val _peers = MutableStateFlow<List<DiscoveredBluetoothPeer>>(emptyList())
    val peers: StateFlow<List<DiscoveredBluetoothPeer>> = _peers.asStateFlow()

    private var serverSocket: BluetoothServerSocket? = null
    @Volatile private var activeSocket: BluetoothSocket? = null
    @Volatile private var outputStream: DataOutputStream? = null
    private var serverJob: Job? = null
    private var readerJob: Job? = null
    private var receiverRegistered = false
    @Volatile private var isConnectingOutbound = false

    private val discoveryReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == BluetoothDevice.ACTION_FOUND) {
                val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                }
                device?.let { dev ->
                    val name = runCatching { dev.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: dev.address
                    val entry = DiscoveredBluetoothPeer(name, dev.address, dev.bondState == BluetoothDevice.BOND_BONDED)
                    _peers.value = (_peers.value.filterNot { it.address == dev.address } + entry)
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun getLocalAdapterAddress(): String? {
        val raw = runCatching { adapter?.address }.getOrNull()
        return if (raw.isNullOrBlank() || raw == "02:00:00:00:00:00") null else raw
    }

    fun isBluetoothEnabled(): Boolean = runCatching { adapter?.isEnabled == true }.getOrDefault(false)

    @SuppressLint("MissingPermission")
    fun refreshBondedDevices() {
        val bonded = runCatching { adapter?.bondedDevices }.getOrNull().orEmpty()
        val list = bonded.map { dev ->
            val name = runCatching { dev.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: dev.address
            DiscoveredBluetoothPeer(name, dev.address, isBonded = true)
        }
        if (list.isNotEmpty()) {
            val merged = (list + _peers.value).distinctBy { it.address }
            _peers.value = merged
        }
    }

    fun findPeerAddressByName(displayName: String): String? {
        val target = displayName.trim()
        if (target.isBlank()) return null
        return _peers.value.firstOrNull {
            it.name.contains(target, ignoreCase = true) || target.contains(it.name, ignoreCase = true)
        }?.address
    }

    fun ensureServerStarted() {
        if (serverJob?.isActive == true && serverSocket != null) return
        startServer()
    }

    @SuppressLint("MissingPermission")
    fun startServer() {
        stopServerOnly()
        val btAdapter = adapter ?: return
        if (!btAdapter.isEnabled) return
        serverJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val ss = runCatching {
                    btAdapter.listenUsingRfcommWithServiceRecord(SERVICE_NAME, SERVICE_UUID)
                }.getOrElse {
                    btAdapter.listenUsingInsecureRfcommWithServiceRecord(SERVICE_NAME, SERVICE_UUID)
                }
                serverSocket = ss
                while (isActive) {
                    val client = ss.accept()
                    attachSocket(client)
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startDiscovery() {
        ensureServerStarted()
        refreshBondedDevices()
        val btAdapter = adapter ?: return
        if (!btAdapter.isEnabled) return
        if (!receiverRegistered) {
            runCatching {
                val filter = IntentFilter(BluetoothDevice.ACTION_FOUND)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.registerReceiver(discoveryReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
                } else {
                    context.registerReceiver(discoveryReceiver, filter)
                }
                receiverRegistered = true
            }
        }
        runCatching {
            if (btAdapter.isDiscovering) btAdapter.cancelDiscovery()
            btAdapter.startDiscovery()
        }
    }

    fun hasActiveSocket(): Boolean = activeSocket?.isConnected == true

    @SuppressLint("MissingPermission")
    fun connectToAddress(address: String, silent: Boolean = false) {
        val btAdapter = adapter ?: run {
            if (!silent) onConnectionError("Bluetooth unavailable")
            return
        }
        if (!btAdapter.isEnabled) {
            if (!silent) onConnectionError("Bluetooth is turned off")
            return
        }
        if (isConnectingOutbound) return
        scope.launch(Dispatchers.IO) {
            isConnectingOutbound = true
            try {
                runCatching {
                    if (btAdapter.isDiscovering) btAdapter.cancelDiscovery()
                    val device = btAdapter.getRemoteDevice(address)
                    val socket = runCatching {
                        device.createRfcommSocketToServiceRecord(SERVICE_UUID).apply { connect() }
                    }.getOrElse {
                        device.createInsecureRfcommSocketToServiceRecord(SERVICE_UUID).apply { connect() }
                    }
                    attachSocket(socket)
                }.onFailure { err ->
                    if (!silent) {
                        onConnectionError(err.localizedMessage ?: "Bluetooth connection failed")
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
        if (!sock.isConnected) {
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

    @SuppressLint("MissingPermission")
    private fun attachSocket(socket: BluetoothSocket) {
        closeActiveSocketInternal(notifyDisconnected = false)
        activeSocket = socket
        outputStream = DataOutputStream(socket.outputStream)
        val label = runCatching { socket.remoteDevice.name }.getOrNull() ?: socket.remoteDevice.address
        onConnectionStateChanged(true, label)

        readerJob = scope.launch(Dispatchers.IO) {
            val input = DataInputStream(socket.inputStream)
            runCatching {
                while (isActive && socket.isConnected) {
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

    @SuppressLint("MissingPermission")
    fun stopDiscovery() {
        runCatching { adapter?.cancelDiscovery() }
        if (receiverRegistered) {
            runCatching { context.unregisterReceiver(discoveryReceiver) }
            receiverRegistered = false
        }
    }

    private fun stopServerOnly() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        serverJob?.cancel()
        serverJob = null
    }

    fun stopServer() {
        closeActiveSocketInternal(notifyDisconnected = true)
        stopDiscovery()
        stopServerOnly()
    }

    companion object {
        private const val SERVICE_NAME = "BaynanaEncryptedSync"
        private val SERVICE_UUID: UUID = UUID.fromString("8d8d4b22-6e11-4d8e-b3c2-9f7e1c2a9b41")
        private const val MAX_PACKET_BYTES = 32 * 1024 * 1024
    }
}
