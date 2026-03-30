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
import com.praisetechzw.meterprobe.data.model.BleEvent
import com.praisetechzw.meterprobe.data.model.DiscoveredGattCharacteristic
import com.praisetechzw.meterprobe.data.model.DiscoveredGattDescriptor
import com.praisetechzw.meterprobe.data.model.DiscoveredGattService
import com.praisetechzw.meterprobe.util.Constants
import com.praisetechzw.meterprobe.util.HexUtils.toHexString
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.*
import kotlin.collections.emptyList
import kotlin.collections.map
import kotlin.takeIf
import kotlin.collections.mutableMapOf
import kotlin.collections.toMutableList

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

    private val _bleEvents = MutableSharedFlow<BleEvent>(extraBufferCapacity = 128)
    val bleEvents = _bleEvents.asSharedFlow()

    private val _mtuSize = MutableStateFlow(23)
    val mtuSize = _mtuSize.asStateFlow()

    private var isScanning = false
    var autoReconnect = false

    // Runtime-discovered GATT snapshot (authoritative for mapping UUIDs -> objects/properties)
    private val _discoveredGattServices = MutableStateFlow<List<DiscoveredGattService>>(emptyList())
    val discoveredGattServices = _discoveredGattServices.asStateFlow()

    // UUID -> runtime objects (valid for the lifetime of the active BluetoothGatt connection)
    private val charUuidToServiceUuid: MutableMap<UUID, UUID> = mutableMapOf()
    private val charUuidToCharacteristic: MutableMap<UUID, BluetoothGattCharacteristic> = mutableMapOf()

    /**
     * Resolve the runtime GATT service UUID for a known characteristic UUID.
     * Returns null until services have been discovered for the active connection.
     */
    fun resolveServiceUuidForCharacteristic(characteristicUuid: UUID): UUID? {
        return charUuidToServiceUuid[characteristicUuid]
    }

    // Used to enrich TX completion events with writeType.
    private data class PendingWriteContext(
        val serviceUuid: UUID?,
        val characteristicUuid: UUID,
        val writeType: Int,
    )
    private var pendingWriteContext: PendingWriteContext? = null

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
            val scanRecord = result.scanRecord
            val advertisedServiceUuids = scanRecord?.getServiceUuids()?.map { it.uuid }
            val rawAdvertisementHex = scanRecord?.getBytes()?.toHexString()
            val bleDevice = BleDevice(
                name = device.name ?: "Unknown",
                address = device.address,
                rssi = result.rssi,
                lastSeenMs = System.currentTimeMillis(),
                isConnectable = result.isConnectable,
                advertisedServiceUuids = advertisedServiceUuids,
                rawAdvertisementHex = rawAdvertisementHex
            )
            val currentList = _scanResults.value.toMutableList()
            val existingIndex = currentList.indexOfFirst { it.address == bleDevice.address }
            if (existingIndex != -1) {
                currentList[existingIndex] = bleDevice
            } else {
                currentList.add(bleDevice)
            }
            _scanResults.value = currentList.sortedByDescending { it.rssi }

            scope.launch {
                _bleEvents.emit(
                    BleEvent.ScanResultFound(
                        deviceName = bleDevice.name,
                        address = bleDevice.address,
                        rssi = bleDevice.rssi,
                        isConnectable = result.isConnectable(),
                        advertisedServiceUuids = advertisedServiceUuids,
                        rawAdvertisementHex = rawAdvertisementHex,
                        occurredAt = System.currentTimeMillis()
                    )
                )
            }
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
        // Clear mapping for the new connection attempt.
        charUuidToServiceUuid.clear()
        charUuidToCharacteristic.clear()
        pendingWriteContext = null
        _discoveredGattServices.value = emptyList()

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
            val mappedServiceUuid = charUuidToServiceUuid[charUuid]
            val characteristic = charUuidToCharacteristic[charUuid]
            if (characteristic == null) {
                Log.e(TAG, "Characteristic not found for read: $charUuid")
                return@enqueue
            }
            if (mappedServiceUuid != null && mappedServiceUuid != serviceUuid) {
                Log.e(TAG, "Characteristic $charUuid does not belong to service $serviceUuid (mapped: $mappedServiceUuid)")
                return@enqueue
            }
            Log.d(TAG, "Reading characteristic: $charUuid")
            bluetoothGatt?.readCharacteristic(characteristic)
        }
    }

    fun readCharacteristic(charUuid: UUID) {
        val serviceUuid = charUuidToServiceUuid[charUuid]
        if (serviceUuid == null) {
            Log.e(TAG, "Characteristic not mapped for read: $charUuid")
            return
        }
        readCharacteristic(serviceUuid, charUuid)
    }

    fun readDescriptor(serviceUuid: UUID, charUuid: UUID, descriptorUuid: UUID) {
        enqueue {
            val mappedServiceUuid = charUuidToServiceUuid[charUuid]
            if (mappedServiceUuid != null && mappedServiceUuid != serviceUuid) return@enqueue

            val characteristic = charUuidToCharacteristic[charUuid]
            if (characteristic == null) {
                Log.e(TAG, "Characteristic not found for descriptor read: $charUuid")
                return@enqueue
            }

            val descriptor = characteristic.getDescriptor(descriptorUuid)
            if (descriptor == null) {
                Log.e(TAG, "Descriptor not found for read: $descriptorUuid (char=$charUuid)")
                return@enqueue
            }
            bluetoothGatt?.readDescriptor(descriptor)
        }
    }

    fun readDescriptor(charUuid: UUID, descriptorUuid: UUID) {
        val serviceUuid = charUuidToServiceUuid[charUuid] ?: return
        readDescriptor(serviceUuid, charUuid, descriptorUuid)
    }

    fun writeCharacteristic(serviceUuid: UUID, charUuid: UUID, data: ByteArray, writeType: Int) {
        enqueue {
            val mappedServiceUuid = charUuidToServiceUuid[charUuid]
            val characteristic = charUuidToCharacteristic[charUuid]
            if (characteristic == null) {
                Log.e(TAG, "Characteristic not found for write: $charUuid")
                return@enqueue
            }
            if (mappedServiceUuid != null && mappedServiceUuid != serviceUuid) {
                Log.e(TAG, "Characteristic $charUuid does not belong to service $serviceUuid (mapped: $mappedServiceUuid)")
                return@enqueue
            }
            pendingWriteContext = PendingWriteContext(serviceUuid = serviceUuid, characteristicUuid = charUuid, writeType = writeType)
            characteristic.value = data
            characteristic.writeType = writeType
            Log.d(TAG, "Writing characteristic: $charUuid, len=${data.size}, writeType=$writeType")
            bluetoothGatt?.writeCharacteristic(characteristic)
        }
    }

    fun writeCharacteristic(charUuid: UUID, data: ByteArray, writeType: Int) {
        val serviceUuid = charUuidToServiceUuid[charUuid]
        if (serviceUuid == null) {
            Log.e(TAG, "Characteristic not mapped for write: $charUuid")
            return
        }
        writeCharacteristic(serviceUuid, charUuid, data, writeType)
    }

    fun enableNotifications(serviceUuid: UUID, charUuid: UUID) {
        enqueue {
            setNotification(serviceUuid, charUuid, true, Constants.ENABLE_NOTIFICATION)
        }
    }

    fun enableNotifications(charUuid: UUID) {
        val serviceUuid = charUuidToServiceUuid[charUuid] ?: return
        enableNotifications(serviceUuid, charUuid)
    }

    fun enableIndications(serviceUuid: UUID, charUuid: UUID) {
        enqueue {
            setNotification(serviceUuid, charUuid, true, Constants.ENABLE_INDICATION)
        }
    }

    fun enableIndications(charUuid: UUID) {
        val serviceUuid = charUuidToServiceUuid[charUuid] ?: return
        enableIndications(serviceUuid, charUuid)
    }

    fun disableNotifications(serviceUuid: UUID, charUuid: UUID) {
        enqueue {
            setNotification(serviceUuid, charUuid, false, Constants.DISABLE_NOTIFICATION)
        }
    }

    fun disableNotifications(charUuid: UUID) {
        val serviceUuid = charUuidToServiceUuid[charUuid] ?: return
        disableNotifications(serviceUuid, charUuid)
    }

    private fun setNotification(serviceUuid: UUID, charUuid: UUID, enable: Boolean, cccdValue: ByteArray) {
        val mappedServiceUuid = charUuidToServiceUuid[charUuid]
        val characteristic = charUuidToCharacteristic[charUuid]
        if (characteristic == null) {
            Log.e(TAG, "Characteristic not found for notify/indicate: $charUuid")
            return
        }
        if (mappedServiceUuid != null && mappedServiceUuid != serviceUuid) {
            Log.e(TAG, "Service mismatch for notify on $charUuid")
            return
        }

        val success = bluetoothGatt?.setCharacteristicNotification(characteristic, enable) ?: false
        if (!success) {
            Log.e(TAG, "setCharacteristicNotification failed locally for $charUuid")
            scope.launch { _bleEvents.emit(BleEvent.OperationFailed("Local notification enable failed", System.currentTimeMillis())) }
            return
        }

        val descriptor = characteristic.getDescriptor(Constants.CCCD_UUID)
        if (descriptor != null) {
            descriptor.value = cccdValue
            Log.d(TAG, "Writing CCCD for $charUuid to ${cccdValue.toHexString()}")
            val writeSuccess = bluetoothGatt?.writeDescriptor(descriptor) ?: false
            if (!writeSuccess) {
                Log.e(TAG, "writeDescriptor failed locally for CCCD of $charUuid")
            }
        } else {
            Log.e(TAG, "CCCD descriptor NOT FOUND for characteristic: $charUuid. Device might not support notify/indicate on this char.")
            scope.launch { 
                _bleEvents.emit(BleEvent.OperationFailed("CCCD missing for $charUuid", System.currentTimeMillis()))
            }
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (status == 133) {
                Log.e(TAG, "GATT error 133 — likely connection collision or device busy")
                _connectionState.value = ConnectionState.Error("GATT error 133 — Device busy or connection collision")
                scope.launch { _bleEvents.emit(BleEvent.OperationFailed("GATT error 133 — Device busy or connection collision", System.currentTimeMillis())) }
                return
            }

            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    Log.d(TAG, "Connected to GATT server")
                    _connectionState.value = ConnectionState.Connected
                    gatt.requestMtu(512)
                    scope.launch { _bleEvents.emit(BleEvent.ConnectionStateChanged(ConnectionState.Connected, System.currentTimeMillis())) }
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    Log.d(TAG, "Disconnected from GATT server")
                    _connectionState.value = ConnectionState.Disconnected
                    scope.launch { _bleEvents.emit(BleEvent.ConnectionStateChanged(ConnectionState.Disconnected, System.currentTimeMillis())) }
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

                // Build a runtime discovery snapshot and mapping for UUID lookups.
                val discoveredServices = gatt.services.map { service ->
                    val discoveredCharacteristics = service.characteristics.map { characteristic ->
                        val discoveredDescriptors = characteristic.descriptors.map { descriptor ->
                            DiscoveredGattDescriptor(
                                uuid = descriptor.uuid,
                                valueHex = descriptor.value?.toHexString()
                            )
                        }
                        DiscoveredGattCharacteristic(
                            uuid = characteristic.uuid,
                            properties = characteristic.properties,
                            descriptors = discoveredDescriptors
                        )
                    }
                    DiscoveredGattService(
                        uuid = service.uuid,
                        name = null,
                        characteristics = discoveredCharacteristics
                    )
                }

                // Build UUID -> runtime object maps for safe operations.
                charUuidToServiceUuid.clear()
                charUuidToCharacteristic.clear()
                gatt.services.forEach { service ->
                    val serviceUuid = service.uuid
                    service.characteristics.forEach { characteristic ->
                        charUuidToServiceUuid[characteristic.uuid] = serviceUuid
                        charUuidToCharacteristic[characteristic.uuid] = characteristic
                    }
                }
                
                _discoveredGattServices.value = discoveredServices
                
                // ANALYSIS LAYER: Protocol Suggestions
                gatt.services.forEach { service ->
                    analyzeServiceForSuggestions(service)
                }
            } else {
                _connectionState.value = ConnectionState.Error("Service discovery failed: $status")
            }
            scope.launch { _bleEvents.emit(BleEvent.ServicesDiscovered(status, System.currentTimeMillis())) }
        }

        private fun analyzeServiceForSuggestions(service: BluetoothGattService) {
            val now = System.currentTimeMillis()
            
            // Check for Nordic UART (NUS)
            if (service.uuid == com.praisetechzw.meterprobe.util.GattUtils.UART_SERVICE_UUID) {
                scope.launch {
                    _bleEvents.emit(BleEvent.ProtocolSuggestion(
                        serviceUuid = service.uuid,
                        suggestionType = BleEvent.SuggestionType.KNOWN_SERVICE_NUS,
                        confidence = 1.0f,
                        description = "Nordic UART Service detected. Standard stream logging available.",
                        occurredAt = now
                    ))
                }
                return
            }

            // Generic Stream Detection: Writable + Notifiable/Indicatable
            val hasWrite = service.characteristics.any { com.praisetechzw.meterprobe.util.GattUtils.isAnyWritable(it.properties) }
            val hasNotify = service.characteristics.any { 
                com.praisetechzw.meterprobe.util.GattUtils.isNotifiable(it.properties) || 
                com.praisetechzw.meterprobe.util.GattUtils.isIndicatable(it.properties) 
            }
            
            if (hasWrite && hasNotify) {
                scope.launch {
                    _bleEvents.emit(BleEvent.ProtocolSuggestion(
                        serviceUuid = service.uuid,
                        suggestionType = BleEvent.SuggestionType.POTENTIAL_STREAM,
                        confidence = 0.7f,
                        description = "Detected bi-directional characteristic set. Potential stream transport candidate.",
                        occurredAt = now
                    ))
                }
            }
        }

        override fun onCharacteristicRead(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            Log.d(TAG, "onCharacteristicRead: ${characteristic.uuid}, status: $status")
            val serviceUuid = charUuidToServiceUuid[characteristic.uuid]
            scope.launch {
                _bleEvents.emit(
                    BleEvent.CharacteristicRead(
                        serviceUuid = serviceUuid,
                        characteristicUuid = characteristic.uuid,
                        value = characteristic.value ?: byteArrayOf(),
                        status = status,
                        occurredAt = System.currentTimeMillis()
                    )
                )
            }
        }

        override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            Log.d(TAG, "onCharacteristicWrite: ${characteristic.uuid}, status: $status")
            val serviceUuid = charUuidToServiceUuid[characteristic.uuid]
            val writeType = pendingWriteContext?.takeIf { it.characteristicUuid == characteristic.uuid }?.writeType
            if (pendingWriteContext?.characteristicUuid == characteristic.uuid) pendingWriteContext = null

            scope.launch {
                _bleEvents.emit(
                    BleEvent.CharacteristicWrite(
                        serviceUuid = serviceUuid,
                        characteristicUuid = characteristic.uuid,
                        value = characteristic.value,
                        status = status,
                        writeType = writeType ?: BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT,
                        occurredAt = System.currentTimeMillis()
                    )
                )
            }
        }

        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            Log.d(TAG, "onCharacteristicChanged: ${characteristic.uuid}")
            val serviceUuid = charUuidToServiceUuid[characteristic.uuid]
            val indication = characteristic.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0
            scope.launch {
                _bleEvents.emit(
                    BleEvent.CharacteristicChanged(
                        serviceUuid = serviceUuid,
                        characteristicUuid = characteristic.uuid,
                        value = characteristic.value ?: byteArrayOf(),
                        indication = indication,
                        occurredAt = System.currentTimeMillis()
                    )
                )
            }
        }

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            Log.d(TAG, "onDescriptorWrite: ${descriptor.uuid}, status: $status")
            scope.launch {
                val serviceUuid = charUuidToServiceUuid[descriptor.characteristic.uuid]
                _bleEvents.emit(
                    BleEvent.DescriptorWrite(
                        serviceUuid = serviceUuid,
                        characteristicUuid = descriptor.characteristic.uuid,
                        descriptorUuid = descriptor.uuid,
                        value = descriptor.value,
                        status = status,
                        occurredAt = System.currentTimeMillis()
                    )
                )
            }
        }

        override fun onDescriptorRead(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int,
        ) {
            Log.d(TAG, "onDescriptorRead: ${descriptor.uuid}, status: $status")
            val serviceUuid = charUuidToServiceUuid[descriptor.characteristic.uuid]
            scope.launch {
                _bleEvents.emit(
                    BleEvent.DescriptorRead(
                        serviceUuid = serviceUuid,
                        characteristicUuid = descriptor.characteristic.uuid,
                        descriptorUuid = descriptor.uuid,
                        value = descriptor.value,
                        status = status,
                        occurredAt = System.currentTimeMillis()
                    )
                )
            }
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            Log.d(TAG, "onMtuChanged: $mtu, status: $status")
            if (status == BluetoothGatt.GATT_SUCCESS) {
                _mtuSize.value = mtu
            }
            _connectionState.value = ConnectionState.Connected // Ensure we move to Connected state before discovery
            discoverServices() // Automatically discover services after MTU request per spec
            scope.launch { _bleEvents.emit(BleEvent.MtuChanged(mtu, status, System.currentTimeMillis())) }
        }
    }
}
