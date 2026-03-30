package com.praisetechzw.meterprobe.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.*

sealed class ClassicBluetoothEvent {
    data class ConnectionStateChanged(val device: BluetoothDevice, val connected: Boolean, val timestamp: Long) : ClassicBluetoothEvent()
    data class DataReceived(val data: ByteArray, val timestamp: Long) : ClassicBluetoothEvent()
    data class DataSent(val data: ByteArray, val timestamp: Long) : ClassicBluetoothEvent()
    data class Error(val message: String, val timestamp: Long) : ClassicBluetoothEvent()
}

@SuppressLint("MissingPermission")
class ClassicBluetoothManager(private val context: Context) {
    private val TAG = "ClassicBTManager"
    private val adapter: BluetoothAdapter? = BluetoothAdapter.getDefaultAdapter()
    
    private val _events = MutableSharedFlow<ClassicBluetoothEvent>(extraBufferCapacity = 64)
    val events = _events.asSharedFlow()

    private val _connectedDevice = MutableStateFlow<BluetoothDevice?>(null)
    val connectedDevice = _connectedDevice.asStateFlow()

    private var socket: BluetoothSocket? = null
    private var scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var receiveJob: Job? = null

    // Standard SPP UUID
    private val SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    fun getBondedDevices(): List<BluetoothDevice> {
        return adapter?.bondedDevices?.toList() ?: emptyList()
    }

    fun connect(address: String, uuid: UUID = SPP_UUID) {
        val device = adapter?.getRemoteDevice(address) ?: return
        
        scope.launch {
            try {
                disconnect()
                socket = device.createRfcommSocketToServiceRecord(uuid)
                socket?.connect()
                
                _connectedDevice.value = device
                _events.emit(ClassicBluetoothEvent.ConnectionStateChanged(device, true, System.currentTimeMillis()))
                
                startReceiving()
            } catch (e: Exception) {
                Log.e(TAG, "Connection failed", e)
                _events.emit(ClassicBluetoothEvent.Error("Connection failed: ${e.message}", System.currentTimeMillis()))
                disconnect()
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
                    }
                } catch (e: IOException) {
                    Log.d(TAG, "Input stream disconnected", e)
                    handleDisconnect()
                    break
                }
            }
        }
    }

    fun send(data: ByteArray) {
        scope.launch {
            try {
                socket?.outputStream?.write(data)
                _events.emit(ClassicBluetoothEvent.DataSent(data, System.currentTimeMillis()))
            } catch (e: IOException) {
                Log.e(TAG, "Send failed", e)
                _events.emit(ClassicBluetoothEvent.Error("Send failed: ${e.message}", System.currentTimeMillis()))
            }
        }
    }

    fun disconnect() {
        receiveJob?.cancel()
        try {
            socket?.close()
        } catch (_: Exception) {}
        socket = null
        val device = _connectedDevice.value
        if (device != null) {
            _connectedDevice.value = null
            scope.launch {
                _events.emit(ClassicBluetoothEvent.ConnectionStateChanged(device, false, System.currentTimeMillis()))
            }
        }
    }

    private fun handleDisconnect() {
        disconnect()
    }
}
