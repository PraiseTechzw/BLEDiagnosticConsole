package com.praisetechzw.meterprobe.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.util.Log
import com.praisetechzw.meterprobe.data.model.ClassicDeviceInfo
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import java.io.InputStream
import java.util.UUID

sealed class ClassicBluetoothEvent {
    data class ConnectionStateChanged(val device: BluetoothDevice, val connected: Boolean, val timestamp: Long) : ClassicBluetoothEvent()
    data class DataReceived(val data: ByteArray, val timestamp: Long) : ClassicBluetoothEvent()
    data class DataSent(val data: ByteArray, val timestamp: Long) : ClassicBluetoothEvent()
    data class Error(val message: String, val timestamp: Long) : ClassicBluetoothEvent()
}

@SuppressLint("MissingPermission")
class ClassicBluetoothManager(private val context: Context) {
    private val tag = "ClassicBTManager"
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter

    private val _events = MutableSharedFlow<ClassicBluetoothEvent>(extraBufferCapacity = 128)
    val events = _events.asSharedFlow()

    private val _connectedDevice = MutableStateFlow<BluetoothDevice?>(null)
    val connectedDevice = _connectedDevice.asStateFlow()

    private val _isConnecting = MutableStateFlow(false)
    val isConnecting = _isConnecting.asStateFlow()

    private val _isDiscovering = MutableStateFlow(false)
    val isDiscovering = _isDiscovering.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<ClassicDeviceInfo>>(emptyList())
    val discoveredDevices = _discoveredDevices.asStateFlow()

    private var socket: BluetoothSocket? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var receiveJob: Job? = null

    val sppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    private val discoveryReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE).toInt()
                        .takeIf { it != Short.MIN_VALUE.toInt() }
                    if (device != null) {
                        val info = device.toClassicInfo(rssi)
                        val list = _discoveredDevices.value.toMutableList()
                        val idx = list.indexOfFirst { it.address == info.address }
                        if (idx >= 0) list[idx] = info else list.add(info)
                        _discoveredDevices.value = list
                    }
                }
                BluetoothAdapter.ACTION_DISCOVERY_STARTED -> _isDiscovering.value = true
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> _isDiscovering.value = false
            }
        }
    }

    init {
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(discoveryReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                context.registerReceiver(discoveryReceiver, filter)
            }
        } catch (e: Exception) {
            Log.w(tag, "Discovery receiver warning: ${e.message}")
        }
    }

    private fun BluetoothDevice.toClassicInfo(rssi: Int? = null): ClassicDeviceInfo {
        val major = bluetoothClass?.majorDeviceClass
        val cls = when (major) {
            BluetoothClass.Device.Major.AUDIO_VIDEO -> "Audio / Video"
            BluetoothClass.Device.Major.COMPUTER -> "Computer"
            BluetoothClass.Device.Major.PHONE -> "Phone"
            BluetoothClass.Device.Major.PERIPHERAL -> "Peripheral"
            BluetoothClass.Device.Major.HEALTH -> "Health"
            BluetoothClass.Device.Major.WEARABLE -> "Wearable"
            BluetoothClass.Device.Major.NETWORKING -> "Networking"
            BluetoothClass.Device.Major.IMAGING -> "Imaging"
            else -> "Classic BT"
        }
        return ClassicDeviceInfo(
            name = name ?: "Classic Device",
            address = address,
            rssi = rssi,
            isBonded = bondState == BluetoothDevice.BOND_BONDED,
            deviceClass = cls,
            uuidCount = uuids?.size ?: 0
        )
    }

    fun getBondedDevices(): List<BluetoothDevice> {
        return try {
            adapter?.bondedDevices?.toList() ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getBondedDeviceInfos(): List<ClassicDeviceInfo> {
        return getBondedDevices().map { it.toClassicInfo() }
    }

    fun startDiscovery() {
        val current = adapter ?: return
        if (!current.isEnabled) return
        try {
            if (current.isDiscovering) current.cancelDiscovery()
            _discoveredDevices.value = emptyList()
            current.startDiscovery()
        } catch (e: Exception) {
            Log.e(tag, "startDiscovery error: ${e.message}")
        }
    }

    fun stopDiscovery() {
        try {
            if (adapter?.isDiscovering == true) adapter?.cancelDiscovery()
        } catch (_: Exception) {}
        _isDiscovering.value = false
    }

    fun connect(address: String, uuid: UUID = sppUuid) {
        val device = try { adapter?.getRemoteDevice(address) } catch (_: Exception) { null } ?: return
        stopDiscovery()
        _isConnecting.value = true

        scope.launch {
            try {
                disconnectInternal(emit = false)
                val newSocket = device.createRfcommSocketToServiceRecord(uuid)
                newSocket.connect()
                socket = newSocket
                _connectedDevice.value = device
                _isConnecting.value = false
                _events.emit(ClassicBluetoothEvent.ConnectionStateChanged(device, true, System.currentTimeMillis()))
                startReceiving()
            } catch (e: Exception) {
                Log.e(tag, "RFCOMM connection failed", e)
                _isConnecting.value = false
                _events.emit(ClassicBluetoothEvent.Error("RFCOMM failed: ${e.message}", System.currentTimeMillis()))
                disconnectInternal(emit = true)
            }
        }
    }

    private fun startReceiving() {
        receiveJob?.cancel()
        receiveJob = scope.launch {
            val inputStream: InputStream = socket?.inputStream ?: return@launch
            val buffer = ByteArray(1024)
            while (isActive && socket?.isConnected == true) {
                try {
                    val bytes = inputStream.read(buffer)
                    if (bytes > 0) {
                        val data = buffer.copyOfRange(0, bytes)
                        _events.emit(ClassicBluetoothEvent.DataReceived(data, System.currentTimeMillis()))
                    } else if (bytes < 0) {
                        disconnectInternal(emit = true)
                        break
                    }
                } catch (e: IOException) {
                    Log.d(tag, "Input stream disconnected", e)
                    disconnectInternal(emit = true)
                    break
                }
            }
        }
    }

    fun send(data: ByteArray) {
        scope.launch {
            try {
                val out = socket?.outputStream
                if (out == null) {
                    _events.emit(ClassicBluetoothEvent.Error("Not connected to RFCOMM socket", System.currentTimeMillis()))
                    return@launch
                }
                out.write(data)
                out.flush()
                _events.emit(ClassicBluetoothEvent.DataSent(data, System.currentTimeMillis()))
            } catch (e: IOException) {
                Log.e(tag, "Send failed", e)
                _events.emit(ClassicBluetoothEvent.Error("Send failed: ${e.message}", System.currentTimeMillis()))
            }
        }
    }

    fun disconnect() {
        scope.launch { disconnectInternal(emit = true) }
    }

    private suspend fun disconnectInternal(emit: Boolean) {
        receiveJob?.cancel()
        try { socket?.close() } catch (_: Exception) {}
        socket = null
        val device = _connectedDevice.value
        _connectedDevice.value = null
        _isConnecting.value = false
        if (emit && device != null) {
            _events.emit(ClassicBluetoothEvent.ConnectionStateChanged(device, false, System.currentTimeMillis()))
        }
    }
}
