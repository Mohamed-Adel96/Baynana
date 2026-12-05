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
    private val onConnectionStateChanged: (Boolean, String?) -> Unit
) {
    private val bluetoothManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter

    private val _peers = MutableStateFlow<List<DiscoveredBluetoothPeer>>(emptyList())
    val peers: StateFlow<List<DiscoveredBluetoothPeer>> = _peers.asStateFlow()

    private var serverSocket: BluetoothServerSocket? = null
    private var activeSocket: BluetoothSocket? = null
    private var outputStream: DataOutputStream? = null
    private var serverJob: Job? = null
    private var readerJob: Job? = null
    private var receiverRegistered = false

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
    fun getLocalAdapterAddress(): String? = runCatching { adapter?.address }.getOrNull()

    fun isBluetoothEnabled(): Boolean = runCatching { adapter?.isEnabled == true }.getOrDefault(false)

    @SuppressLint("MissingPermission")
    fun refreshBondedDevices() {
        val bonded = runCatching { adapter?.bondedDevices }.getOrNull().orEmpty()
        val list = bonded.map { dev ->
            val name = runCatching { dev.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: dev.address
            DiscoveredBluetoothPeer(name, dev.address, isBonded = true)
        }
        _peers.value = list
    }

    @SuppressLint("MissingPermission")
    fun startServer() {
        stopServer()
        val btAdapter = adapter ?: return
        if (!btAdapter.isEnabled) return
        serverJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val ss = btAdapter.listenUsingRfcommWithServiceRecord(SERVICE_NAME, SERVICE_UUID)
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

    @SuppressLint("MissingPermission")
    fun connectToAddress(address: String) {
        val btAdapter = adapter ?: return
        scope.launch(Dispatchers.IO) {
            runCatching {
                if (btAdapter.isDiscovering) btAdapter.cancelDiscovery()
                val device = btAdapter.getRemoteDevice(address)
                val socket = device.createRfcommSocketToServiceRecord(SERVICE_UUID)
                socket.connect()
                attachSocket(socket)
            }.onFailure {
                onConnectionStateChanged(false, it.message)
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

    @SuppressLint("MissingPermission")
    private fun attachSocket(socket: BluetoothSocket) {
        closeActiveSocket()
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
            closeActiveSocket()
        }
    }

    fun closeActiveSocket() {
        readerJob?.cancel()
        readerJob = null
        runCatching { outputStream?.close() }
        runCatching { activeSocket?.close() }
        outputStream = null
        activeSocket = null
        onConnectionStateChanged(false, null)
    }

    @SuppressLint("MissingPermission")
    fun stopDiscovery() {
        runCatching { adapter?.cancelDiscovery() }
        if (receiverRegistered) {
            runCatching { context.unregisterReceiver(discoveryReceiver) }
            receiverRegistered = false
        }
    }

    fun stopServer() {
        closeActiveSocket()
        stopDiscovery()
        runCatching { serverSocket?.close() }
        serverSocket = null
        serverJob?.cancel()
        serverJob = null
    }

    companion object {
        private const val SERVICE_NAME = "BaynanaEncryptedSync"
        private val SERVICE_UUID: UUID = UUID.fromString("8d8d4b22-6e11-4d8e-b3c2-9f7e1c2a9b41")
        private const val MAX_PACKET_BYTES = 32 * 1024 * 1024
    }
}
