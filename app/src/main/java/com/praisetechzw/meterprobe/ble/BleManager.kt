package com.praisetechzw.meterprobe.ble

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.praisetechzw.meterprobe.data.model.BleDevice
import com.praisetechzw.meterprobe.data.model.ConnectionState
import com.praisetechzw.meterprobe.data.model.GattEvent
import com.praisetechzw.meterprobe.util.Constants
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.*

@SuppressLint("MissingPermission")
class BleManager(private val context: Context) {
    private val TAG = "BleManager"
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val adapter = bluetoothManager.adapter
    private val scanner = adapter?.bluetoothLeScanner

    private var bluetoothGatt: BluetoothGatt? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    // State Flows
    private val _scanResults = MutableStateFlow<List<BleDevice>>(emptyList())
    val scanResults = _scanResults.asStateFlow()

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState = _connectionState.asStateFlow()

    private val _gattEvents = MutableSharedFlow<GattEvent>(extraBufferCapacity = 64)
    val gattEvents = _gattEvents.asSharedFlow()

    private val _mtuSize = MutableStateFlow(23)
    val mtuSize = _mtuSize.asStateFlow()

    private var isScanning = false
    var autoReconnect = false

    // GATT Operation Queue to avoid 133
    private val operationQueue = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private var currentOperation: Job? = null

    init {
        scope.launch {
            for (op in operationQueue) {
                currentOperation = launch { op() }
                currentOperation?.join()
            }
        }
    }

    private fun enqueue(op: suspend () -> Unit) {
        operationQueue.trySend(op)
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device
            val bleDevice = BleDevice(
                name = device.name ?: "Unknown",
                address = device.address,
                rssi = result.rssi,
                lastSeenMs = System.currentTimeMillis(),
                isTargetDevice = device.name == Constants.TARGET_DEVICE_NAME
            )
            val currentList = _scanResults.value.toMutableList()
            val existingIndex = currentList.indexOfFirst { it.address == bleDevice.address }
            if (existingIndex != -1) {
                currentList[existingIndex] = bleDevice
            } else {
                currentList.add(bleDevice)
            }
            _scanResults.value = currentList.sortedByDescending { it.isTargetDevice }.sortedByDescending { it.rssi }
        }

        override fun onScanFailed(errorCode: Int) {
            Log.e(TAG, "Scan failed with error: $errorCode")
        }
    }

    fun startScan() {
        if (isScanning || adapter == null || !adapter.isEnabled) return
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        scanner?.startScan(null, settings, scanCallback)
        isScanning = true
    }

    fun stopScan() {
        if (!isScanning) return
        scanner?.stopScan(scanCallback)
        isScanning = false
    }

    fun connect(address: String) {
        val device = adapter?.getRemoteDevice(address) ?: return
        _connectionState.value = ConnectionState.Connecting
        bluetoothGatt = device.connectGatt(context, false, gattCallback)
    }

    fun disconnect() {
        bluetoothGatt?.disconnect()
        autoReconnect = false
    }

    fun discoverServices() {
        enqueue {
            Log.d(TAG, "Discovering services...")
            _connectionState.value = ConnectionState.Discovering
            if (bluetoothGatt?.discoverServices() != true) {
                _connectionState.value = ConnectionState.Error("Failed to start service discovery")
            }
        }
    }

    fun readCharacteristic(serviceUuid: UUID, charUuid: UUID) {
        enqueue {
            val service = bluetoothGatt?.getService(serviceUuid)
            val characteristic = service?.getCharacteristic(charUuid)
            if (characteristic != null) {
                Log.d(TAG, "Reading characteristic: $charUuid")
                bluetoothGatt?.readCharacteristic(characteristic)
            } else {
                Log.e(TAG, "Characteristic not found for read: $charUuid")
            }
        }
    }

    fun writeCharacteristic(serviceUuid: UUID, charUuid: UUID, data: ByteArray, writeType: Int) {
        enqueue {
            val service = bluetoothGatt?.getService(serviceUuid)
            val characteristic = service?.getCharacteristic(charUuid)
            if (characteristic != null) {
                characteristic.value = data
                characteristic.writeType = writeType
                Log.d(TAG, "Writing characteristic: $charUuid, data: ${data.contentToString()}")
                bluetoothGatt?.writeCharacteristic(characteristic)
            } else {
                Log.e(TAG, "Characteristic not found for write: $charUuid")
            }
        }
    }

    fun enableNotifications(serviceUuid: UUID, charUuid: UUID) {
        enqueue {
            setNotification(serviceUuid, charUuid, true, Constants.CCCD_NOTIFY)
        }
    }

    fun enableIndications(serviceUuid: UUID, charUuid: UUID) {
        enqueue {
            setNotification(serviceUuid, charUuid, true, Constants.CCCD_INDICATE)
        }
    }

    fun disableNotifications(serviceUuid: UUID, charUuid: UUID) {
        enqueue {
            setNotification(serviceUuid, charUuid, false, Constants.CCCD_DISABLE)
        }
    }

    private fun setNotification(serviceUuid: UUID, charUuid: UUID, enable: Boolean, cccdValue: ByteArray) {
        val service = bluetoothGatt?.getService(serviceUuid)
        val characteristic = service?.getCharacteristic(charUuid)
        if (characteristic != null) {
            bluetoothGatt?.setCharacteristicNotification(characteristic, enable)
            val descriptor = characteristic.getDescriptor(Constants.CCCD_UUID)
            if (descriptor != null) {
                descriptor.value = cccdValue
                bluetoothGatt?.writeDescriptor(descriptor)
            }
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (status == 133) {
                Log.e(TAG, "GATT error 133 — likely connection collision or device busy")
                _connectionState.value = ConnectionState.Error("GATT error 133 — Device busy or connection collision")
                scope.launch { _gattEvents.emit(GattEvent.GattError(133, "Connection failed (133)")) }
                return
            }

            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    Log.d(TAG, "Connected to GATT server")
                    _connectionState.value = ConnectionState.Connected
                    gatt.requestMtu(512)
                    scope.launch { _gattEvents.emit(GattEvent.ConnectionChanged(ConnectionState.Connected)) }
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    Log.d(TAG, "Disconnected from GATT server")
                    _connectionState.value = ConnectionState.Disconnected
                    scope.launch { _gattEvents.emit(GattEvent.ConnectionChanged(ConnectionState.Disconnected)) }
                    if (autoReconnect) {
                        Handler(Looper.getMainLooper()).postDelayed({
                            connect(gatt.device.address)
                        }, 2000)
                    }
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            Log.d(TAG, "onServicesDiscovered: $status")
            if (status == BluetoothGatt.GATT_SUCCESS) {
                _connectionState.value = ConnectionState.Ready
            } else {
                _connectionState.value = ConnectionState.Error("Service discovery failed: $status")
            }
            scope.launch { _gattEvents.emit(GattEvent.ServicesDiscovered(status)) }
        }

        override fun onCharacteristicRead(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            Log.d(TAG, "onCharacteristicRead: ${characteristic.uuid}, status: $status")
            scope.launch { 
                _gattEvents.emit(GattEvent.ReadResult(characteristic.uuid, characteristic.value ?: byteArrayOf(), status))
            }
        }

        override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            Log.d(TAG, "onCharacteristicWrite: ${characteristic.uuid}, status: $status")
            scope.launch { 
                _gattEvents.emit(GattEvent.WriteResult(characteristic.uuid, status))
            }
        }

        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            Log.d(TAG, "onCharacteristicChanged: ${characteristic.uuid}")
            scope.launch { 
                _gattEvents.emit(GattEvent.NotificationReceived(characteristic.uuid, characteristic.value ?: byteArrayOf()))
            }
        }

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            Log.d(TAG, "onDescriptorWrite: ${descriptor.uuid}, status: $status")
            scope.launch {
                _gattEvents.emit(GattEvent.DescriptorWriteResult(descriptor.characteristic.uuid, status))
            }
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            Log.d(TAG, "onMtuChanged: $mtu, status: $status")
            if (status == BluetoothGatt.GATT_SUCCESS) {
                _mtuSize.value = mtu
            }
            _connectionState.value = ConnectionState.Connected // Ensure we move to Connected state before discovery
            discoverServices() // Automatically discover services after MTU request per spec
            scope.launch { _gattEvents.emit(GattEvent.MtuChanged(mtu, status)) }
        }
    }
}
