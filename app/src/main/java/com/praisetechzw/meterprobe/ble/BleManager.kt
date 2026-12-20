package com.praisetechzw.meterprobe.ble

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.praisetechzw.meterprobe.data.model.*
import com.praisetechzw.meterprobe.util.Constants
import com.praisetechzw.meterprobe.util.GattUtils
import com.praisetechzw.meterprobe.util.HexUtils.toHexString
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

@SuppressLint("MissingPermission")
class BleManager(private val context: Context) {
    private val tag = "BleManager"
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter

    private var bluetoothGatt: BluetoothGatt? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val mainHandler = Handler(Looper.getMainLooper())

    // --- State Flows ---
    private val _scanResults = MutableStateFlow<List<BleDevice>>(emptyList())
    val scanResults = _scanResults.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning = _isScanning.asStateFlow()

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState = _connectionState.asStateFlow()

    private val _bleEvents = MutableSharedFlow<BleEvent>(extraBufferCapacity = 256)
    val bleEvents = _bleEvents.asSharedFlow()

    private val _mtuSize = MutableStateFlow(23)
    val mtuSize = _mtuSize.asStateFlow()

    private val _remoteRssi = MutableStateFlow<Int?>(null)
    val remoteRssi = _remoteRssi.asStateFlow()

    private val _phyInfo = MutableStateFlow<PhyInfo?>(null)
    val phyInfo = _phyInfo.asStateFlow()

    private val _bondState = MutableStateFlow(BluetoothDevice.BOND_NONE)
    val bondState = _bondState.asStateFlow()

    private val _connectionPriority = MutableStateFlow(BluetoothGatt.CONNECTION_PRIORITY_BALANCED)
    val connectionPriority = _connectionPriority.asStateFlow()

    private val _isBluetoothEnabled = MutableStateFlow(adapter?.isEnabled == true)
    val isBluetoothEnabled = _isBluetoothEnabled.asStateFlow()

    private val _activeSubscriptions = MutableStateFlow<Set<UUID>>(emptySet())
    val activeSubscriptions = _activeSubscriptions.asStateFlow()

    private val _discoveredGattServices = MutableStateFlow<List<DiscoveredGattService>>(emptyList())
    val discoveredGattServices = _discoveredGattServices.asStateFlow()

    // --- Configurable Hardware Parameters ---
    @Volatile var autoReconnect: Boolean = false
    @Volatile var scanMode: Int = ScanSettings.SCAN_MODE_LOW_LATENCY
    @Volatile var preferredMtu: Int = 512
    @Volatile var queueDelayMs: Long = 60L

    private var activeDeviceAddress: String? = null
    private var userInitiatedDisconnect: Boolean = false

    // Runtime UUID maps for safe lookups
    private val charUuidToServiceUuid: MutableMap<UUID, UUID> = mutableMapOf()
    private val charUuidToCharacteristic: MutableMap<UUID, BluetoothGattCharacteristic> = mutableMapOf()

    private data class PendingWriteContext(
        val serviceUuid: UUID?,
        val characteristicUuid: UUID,
        val writeType: Int,
        val payload: ByteArray?
    )
    private var pendingWriteContext: PendingWriteContext? = null

    // Serialized GATT operation queue with true callback completion gate (prevents GATT Error 133)
    private val operationQueue = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    @Volatile private var activeGate: CompletableDeferred<Unit>? = null

    private fun completeActiveGate() {
        activeGate?.complete(Unit)
        activeGate = null
    }

    private suspend fun awaitGate(timeoutMs: Long = 4000L, trigger: () -> Boolean) {
        val gate = CompletableDeferred<Unit>()
        activeGate = gate
        val started = try {
            trigger()
        } catch (e: Exception) {
            Log.e(tag, "GATT trigger exception: ${e.message}")
            false
        }
        if (!started) {
            completeActiveGate()
            return
        }
        try {
            withTimeout(timeoutMs) { gate.await() }
        } catch (_: TimeoutCancellationException) {
            Log.w(tag, "GATT operation timed out after ${timeoutMs}ms")
            completeActiveGate()
        }
        val d = queueDelayMs
        if (d > 0) delay(d)
    }

    private fun enqueue(op: suspend () -> Unit) {
        operationQueue.trySend(op)
    }

    // Broadcast receiver for live adapter & bonding changes
    private val btStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                    val enabled = state == BluetoothAdapter.STATE_ON
                    _isBluetoothEnabled.value = enabled
                    if (!enabled && _isScanning.value) {
                        _isScanning.value = false
                    }
                }
                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                    val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    val bond = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE)
                    if (device != null) {
                        if (device.address == activeDeviceAddress) {
                            _bondState.value = bond
                        }
                        // Update scan list bond state live
                        _scanResults.value = _scanResults.value.map {
                            if (it.address == device.address) it.copy(bondState = bond) else it
                        }
                        scope.launch {
                            _bleEvents.emit(BleEvent.BondStateChanged(device.address, bond, System.currentTimeMillis()))
                        }
                    }
                }
            }
        }
    }

    init {
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(btStateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                context.registerReceiver(btStateReceiver, filter)
            }
        } catch (e: Exception) {
            Log.w(tag, "Receiver registration warning: ${e.message}")
        }

        // Single-threaded serialized consumer for GATT operations
        scope.launch {
            for (op in operationQueue) {
                try {
                    op()
                } catch (e: Exception) {
                    Log.e(tag, "Queued GATT op failed: ${e.message}")
                    completeActiveGate()
                }
            }
        }
    }

    fun isAdapterReady(): Boolean = adapter?.isEnabled == true

    fun refreshAdapterState() {
        _isBluetoothEnabled.value = adapter?.isEnabled == true
    }

    fun resolveServiceUuidForCharacteristic(characteristicUuid: UUID): UUID? {
        return charUuidToServiceUuid[characteristicUuid]
    }

    // --- Scanning ---
    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device
            val scanRecord = result.scanRecord
            val advertisedServiceUuids = scanRecord?.serviceUuids?.map { it.uuid }
            val rawAdvertisementHex = scanRecord?.bytes?.toHexString()

            var mfrId: Int? = null
            var mfrHex: String? = null
            val mfrData = scanRecord?.manufacturerSpecificData
            if (mfrData != null && mfrData.size() > 0) {
                mfrId = mfrData.keyAt(0)
                mfrHex = mfrData.valueAt(0)?.toHexString()
            }

            val txPower = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && result.txPower != ScanResult.TX_POWER_NOT_PRESENT) {
                result.txPower
            } else scanRecord?.txPowerLevel?.takeIf { it != Int.MIN_VALUE }

            val primaryPhy = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) result.primaryPhy else null
            val sid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && result.advertisingSid != ScanResult.SID_NOT_PRESENT) {
                result.advertisingSid
            } else null

            val bleDevice = BleDevice(
                name = device.name ?: scanRecord?.deviceName ?: "Unknown Device",
                address = device.address,
                rssi = result.rssi,
                lastSeenMs = System.currentTimeMillis(),
                isConnectable = result.isConnectable,
                advertisedServiceUuids = advertisedServiceUuids,
                rawAdvertisementHex = rawAdvertisementHex,
                txPowerLevel = txPower,
                manufacturerId = mfrId,
                manufacturerDataHex = mfrHex,
                primaryPhy = primaryPhy,
                bondState = device.bondState,
                advertisingSid = sid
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
                        isConnectable = result.isConnectable,
                        advertisedServiceUuids = advertisedServiceUuids,
                        rawAdvertisementHex = rawAdvertisementHex,
                        occurredAt = System.currentTimeMillis()
                    )
                )
            }
        }

        override fun onScanFailed(errorCode: Int) {
            Log.e(tag, "Scan failed with error: $errorCode")
            _isScanning.value = false
            scope.launch {
                _bleEvents.emit(BleEvent.OperationFailed("BLE Scan failed (code $errorCode)", System.currentTimeMillis()))
            }
        }
    }

    fun startScan() {
        val currentAdapter = adapter
        _isBluetoothEnabled.value = currentAdapter?.isEnabled == true
        if (_isScanning.value || currentAdapter == null || !currentAdapter.isEnabled) return
        val scanner = currentAdapter.bluetoothLeScanner ?: return
        try {
            val settings = ScanSettings.Builder()
                .setScanMode(scanMode)
                .build()
            scanner.startScan(null, settings, scanCallback)
            _isScanning.value = true
        } catch (e: Exception) {
            Log.e(tag, "startScan error: ${e.message}")
            _isScanning.value = false
            scope.launch { _bleEvents.emit(BleEvent.OperationFailed("Scan error: ${e.message}", System.currentTimeMillis())) }
        }
    }

    fun stopScan() {
        if (!_isScanning.value) return
        try {
            adapter?.bluetoothLeScanner?.stopScan(scanCallback)
        } catch (e: Exception) {
            Log.w(tag, "stopScan error: ${e.message}")
        } finally {
            _isScanning.value = false
        }
    }

    fun clearScanResults() {
        _scanResults.value = emptyList()
    }

    // --- Connection Lifecycle ---
    fun connect(address: String) {
        val currentAdapter = adapter ?: return
        if (!currentAdapter.isEnabled) {
            _connectionState.value = ConnectionState.Error("Bluetooth adapter is disabled")
            return
        }
        val device = try {
            currentAdapter.getRemoteDevice(address)
        } catch (e: Exception) {
            _connectionState.value = ConnectionState.Error("Invalid MAC address: $address")
            return
        }

        // Clean up any existing GATT handle to avoid leaking connections
        if (bluetoothGatt != null) {
            try {
                bluetoothGatt?.disconnect()
                bluetoothGatt?.close()
            } catch (_: Exception) {}
            bluetoothGatt = null
        }

        stopScan()
        userInitiatedDisconnect = false
        activeDeviceAddress = address
        charUuidToServiceUuid.clear()
        charUuidToCharacteristic.clear()
        pendingWriteContext = null
        _discoveredGattServices.value = emptyList()
        _activeSubscriptions.value = emptySet()
        _remoteRssi.value = null
        _phyInfo.value = null
        _mtuSize.value = 23
        _bondState.value = device.bondState
        _connectionPriority.value = BluetoothGatt.CONNECTION_PRIORITY_BALANCED
        _connectionState.value = ConnectionState.Connecting

        bluetoothGatt = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
    }

    fun disconnect() {
        userInitiatedDisconnect = true
        completeActiveGate()
        val gatt = bluetoothGatt
        if (gatt != null) {
            try {
                gatt.disconnect()
            } catch (_: Exception) {}
        } else {
            _connectionState.value = ConnectionState.Disconnected
        }
    }

    fun closeGatt() {
        completeActiveGate()
        try {
            bluetoothGatt?.close()
        } catch (_: Exception) {}
        bluetoothGatt = null
        _activeSubscriptions.value = emptySet()
    }

    // --- Hardware Diagnostics ---
    fun discoverServices() {
        enqueue {
            val gatt = bluetoothGatt ?: return@enqueue
            Log.d(tag, "Discovering services...")
            _connectionState.value = ConnectionState.Discovering
            awaitGate(timeoutMs = 8000L) {
                val ok = gatt.discoverServices()
                if (!ok) _connectionState.value = ConnectionState.Error("Failed to start service discovery")
                ok
            }
        }
    }

    fun refreshDeviceCache() {
        enqueue {
            val gatt = bluetoothGatt ?: return@enqueue
            val refreshed = try {
                val method = gatt.javaClass.getMethod("refresh")
                method.invoke(gatt) as? Boolean ?: false
            } catch (e: Exception) {
                Log.w(tag, "GATT cache refresh unavailable: ${e.message}")
                false
            }
            scope.launch {
                _bleEvents.emit(
                    BleEvent.OperationFailed(
                        if (refreshed) "GATT cache cleared — rediscovering services" else "Cache refresh not supported on this device",
                        System.currentTimeMillis()
                    )
                )
            }
            if (refreshed) {
                delay(400)
                _connectionState.value = ConnectionState.Discovering
                awaitGate(timeoutMs = 8000L) { gatt.discoverServices() }
            }
        }
    }

    fun requestMtu(mtu: Int) {
        val clamped = mtu.coerceIn(23, 517)
        enqueue {
            val gatt = bluetoothGatt ?: return@enqueue
            awaitGate { gatt.requestMtu(clamped) }
        }
    }

    fun readRemoteRssi() {
        enqueue {
            val gatt = bluetoothGatt ?: return@enqueue
            awaitGate { gatt.readRemoteRssi() }
        }
    }

    fun readPhy() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        enqueue {
            val gatt = bluetoothGatt ?: return@enqueue
            gatt.readPhy()
            delay(150)
        }
    }

    fun setPreferredPhy(txPhy: Int, rxPhy: Int, phyOptions: Int = BluetoothDevice.PHY_OPTION_NO_PREFERRED) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        enqueue {
            val gatt = bluetoothGatt ?: return@enqueue
            gatt.setPreferredPhy(txPhy, rxPhy, phyOptions)
            delay(200)
        }
    }

    fun requestConnectionPriority(priority: Int): Boolean {
        val gatt = bluetoothGatt ?: return false
        val ok = gatt.requestConnectionPriority(priority)
        if (ok) _connectionPriority.value = priority
        return ok
    }

    fun createBond(address: String? = activeDeviceAddress): Boolean {
        val target = address ?: return false
        val device = try { adapter?.getRemoteDevice(target) } catch (_: Exception) { null } ?: return false
        return if (device.bondState == BluetoothDevice.BOND_NONE) {
            device.createBond()
        } else false
    }

    // --- GATT Reads / Writes / Subscriptions ---
    fun readCharacteristic(serviceUuid: UUID, charUuid: UUID) {
        enqueue {
            val gatt = bluetoothGatt ?: return@enqueue
            val characteristic = charUuidToCharacteristic[charUuid] ?: return@enqueue
            val mappedServiceUuid = charUuidToServiceUuid[charUuid]
            if (mappedServiceUuid != null && mappedServiceUuid != serviceUuid) return@enqueue
            awaitGate { gatt.readCharacteristic(characteristic) }
        }
    }

    fun readCharacteristic(charUuid: UUID) {
        val serviceUuid = charUuidToServiceUuid[charUuid] ?: return
        readCharacteristic(serviceUuid, charUuid)
    }

    fun readDescriptor(serviceUuid: UUID, charUuid: UUID, descriptorUuid: UUID) {
        enqueue {
            val gatt = bluetoothGatt ?: return@enqueue
            val mappedServiceUuid = charUuidToServiceUuid[charUuid]
            if (mappedServiceUuid != null && mappedServiceUuid != serviceUuid) return@enqueue
            val characteristic = charUuidToCharacteristic[charUuid] ?: return@enqueue
            val descriptor = characteristic.getDescriptor(descriptorUuid) ?: return@enqueue
            awaitGate { gatt.readDescriptor(descriptor) }
        }
    }

    fun writeCharacteristic(serviceUuid: UUID, charUuid: UUID, data: ByteArray, writeType: Int) {
        enqueue {
            val gatt = bluetoothGatt ?: return@enqueue
            val mappedServiceUuid = charUuidToServiceUuid[charUuid]
            val characteristic = charUuidToCharacteristic[charUuid] ?: return@enqueue
            if (mappedServiceUuid != null && mappedServiceUuid != serviceUuid) return@enqueue

            pendingWriteContext = PendingWriteContext(serviceUuid, charUuid, writeType, data.copyOf())
            awaitGate {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val res = gatt.writeCharacteristic(characteristic, data, writeType)
                    res == BluetoothStatusCodes.SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    characteristic.value = data
                    characteristic.writeType = writeType
                    @Suppress("DEPRECATION")
                    gatt.writeCharacteristic(characteristic)
                }
            }
        }
    }

    fun writeCharacteristic(charUuid: UUID, data: ByteArray, writeType: Int) {
        val serviceUuid = charUuidToServiceUuid[charUuid] ?: return
        writeCharacteristic(serviceUuid, charUuid, data, writeType)
    }

    fun enableNotifications(serviceUuid: UUID, charUuid: UUID) {
        enqueue {
            setNotification(serviceUuid, charUuid, true, Constants.ENABLE_NOTIFICATION)
        }
    }

    fun enableIndications(serviceUuid: UUID, charUuid: UUID) {
        enqueue {
            setNotification(serviceUuid, charUuid, true, Constants.ENABLE_INDICATION)
        }
    }

    fun disableNotifications(serviceUuid: UUID, charUuid: UUID) {
        enqueue {
            setNotification(serviceUuid, charUuid, false, Constants.DISABLE_NOTIFICATION)
        }
    }

    private suspend fun setNotification(serviceUuid: UUID, charUuid: UUID, enable: Boolean, cccdValue: ByteArray) {
        val gatt = bluetoothGatt ?: return
        val mappedServiceUuid = charUuidToServiceUuid[charUuid]
        val characteristic = charUuidToCharacteristic[charUuid] ?: return
        if (mappedServiceUuid != null && mappedServiceUuid != serviceUuid) return

        val success = gatt.setCharacteristicNotification(characteristic, enable)
        if (!success) {
            scope.launch {
                _bleEvents.emit(BleEvent.OperationFailed("Local notification toggle failed for ${GattUtils.shortUuid(charUuid)}", System.currentTimeMillis()))
            }
            return
        }

        val descriptor = characteristic.getDescriptor(Constants.CCCD_UUID)
        if (descriptor != null) {
            awaitGate {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val res = gatt.writeDescriptor(descriptor, cccdValue)
                    res == BluetoothStatusCodes.SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    descriptor.value = cccdValue
                    @Suppress("DEPRECATION")
                    gatt.writeDescriptor(descriptor)
                }
            }
            _activeSubscriptions.value = if (enable) {
                _activeSubscriptions.value + charUuid
            } else {
                _activeSubscriptions.value - charUuid
            }
        } else {
            scope.launch {
                _bleEvents.emit(BleEvent.OperationFailed("CCCD (0x2902) missing on ${GattUtils.shortUuid(charUuid)}", System.currentTimeMillis()))
            }
        }
    }

    // --- BluetoothGattCallback (API 26 -> 35 compatible) ---
    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            val now = System.currentTimeMillis()
            if (status != BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_DISCONNECTED) {
                val msg = GattUtils.gattStatusName(status)
                Log.e(tag, "GATT disconnected with error: $msg")
                completeActiveGate()
                _activeSubscriptions.value = emptySet()
                _connectionState.value = ConnectionState.Error(msg)
                scope.launch {
                    _bleEvents.emit(BleEvent.OperationFailed("Disconnected: $msg", now))
                    _bleEvents.emit(BleEvent.ConnectionStateChanged(ConnectionState.Disconnected, now))
                }
                if (autoReconnect && !userInitiatedDisconnect) {
                    mainHandler.postDelayed({ connect(gatt.device.address) }, 2200)
                } else {
                    try { gatt.close() } catch (_: Exception) {}
                    if (bluetoothGatt === gatt) bluetoothGatt = null
                }
                return
            }

            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    Log.d(tag, "Connected to GATT server")
                    _connectionState.value = ConnectionState.Connected
                    _bondState.value = gatt.device.bondState
                    scope.launch { _bleEvents.emit(BleEvent.ConnectionStateChanged(ConnectionState.Connected, now)) }
                    // Request preferred MTU then auto-discover services
                    val targetMtu = preferredMtu.coerceIn(23, 517)
                    if (targetMtu > 23) {
                        enqueue {
                            awaitGate { gatt.requestMtu(targetMtu) }
                        }
                    } else {
                        discoverServices()
                    }
                    readPhy()
                    readRemoteRssi()
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    Log.d(tag, "Disconnected from GATT server")
                    completeActiveGate()
                    _activeSubscriptions.value = emptySet()
                    _connectionState.value = ConnectionState.Disconnected
                    scope.launch { _bleEvents.emit(BleEvent.ConnectionStateChanged(ConnectionState.Disconnected, now)) }
                    if (autoReconnect && !userInitiatedDisconnect) {
                        mainHandler.postDelayed({ connect(gatt.device.address) }, 2000)
                    } else {
                        try { gatt.close() } catch (_: Exception) {}
                        if (bluetoothGatt === gatt) bluetoothGatt = null
                    }
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            Log.d(tag, "onServicesDiscovered: $status")
            completeActiveGate()
            if (status == BluetoothGatt.GATT_SUCCESS) {
                _connectionState.value = ConnectionState.Ready
                val discoveredServices = gatt.services.map { service ->
                    val discoveredChars = service.characteristics.map { ch ->
                        val discoveredDescs = ch.descriptors.map { d ->
                            DiscoveredGattDescriptor(
                                uuid = d.uuid,
                                valueHex = null,
                                name = GattUtils.getDescriptorName(d.uuid)
                            )
                        }
                        DiscoveredGattCharacteristic(
                            uuid = ch.uuid,
                            properties = ch.properties,
                            descriptors = discoveredDescs,
                            name = GattUtils.getCharacteristicName(ch.uuid),
                            isNUS = ch.uuid == GattUtils.UART_RX_CHAR_UUID || ch.uuid == GattUtils.UART_TX_CHAR_UUID
                        )
                    }
                    DiscoveredGattService(
                        uuid = service.uuid,
                        name = GattUtils.getServiceName(service.uuid),
                        characteristics = discoveredChars,
                        isNUS = service.uuid == GattUtils.UART_SERVICE_UUID || service.uuid == GattUtils.NORDIC_NUS_UUID
                    )
                }

                charUuidToServiceUuid.clear()
                charUuidToCharacteristic.clear()
                gatt.services.forEach { service ->
                    service.characteristics.forEach { ch ->
                        charUuidToServiceUuid[ch.uuid] = service.uuid
                        charUuidToCharacteristic[ch.uuid] = ch
                    }
                }
                _discoveredGattServices.value = discoveredServices
                gatt.services.forEach { analyzeServiceForSuggestions(it) }
            } else {
                _connectionState.value = ConnectionState.Error("Discovery failed: ${GattUtils.gattStatusName(status)}")
            }
            scope.launch { _bleEvents.emit(BleEvent.ServicesDiscovered(status, System.currentTimeMillis())) }
        }

        private fun analyzeServiceForSuggestions(service: BluetoothGattService) {
            val now = System.currentTimeMillis()
            if (service.uuid == GattUtils.UART_SERVICE_UUID || service.uuid == GattUtils.NORDIC_NUS_UUID) {
                scope.launch {
                    _bleEvents.emit(
                        BleEvent.ProtocolSuggestion(
                            serviceUuid = service.uuid,
                            suggestionType = BleEvent.SuggestionType.KNOWN_SERVICE_NUS,
                            confidence = 1.0f,
                            description = "Nordic UART serial stream service detected.",
                            occurredAt = now
                        )
                    )
                }
                return
            }
            val hasWrite = service.characteristics.any { GattUtils.isAnyWritable(it.properties) }
            val hasNotify = service.characteristics.any {
                GattUtils.isNotifiable(it.properties) || GattUtils.isIndicatable(it.properties)
            }
            if (hasWrite && hasNotify) {
                scope.launch {
                    _bleEvents.emit(
                        BleEvent.ProtocolSuggestion(
                            serviceUuid = service.uuid,
                            suggestionType = BleEvent.SuggestionType.POTENTIAL_STREAM,
                            confidence = 0.78f,
                            description = "Bi-directional write + notify service detected (${GattUtils.shortUuid(service.uuid)}).",
                            occurredAt = now
                        )
                    )
                }
            }
        }

        // Modern API 33+ callback
        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int
        ) {
            completeActiveGate()
            val serviceUuid = charUuidToServiceUuid[characteristic.uuid]
            scope.launch {
                _bleEvents.emit(BleEvent.CharacteristicRead(serviceUuid, characteristic.uuid, value.copyOf(), status, System.currentTimeMillis()))
            }
        }

        // Legacy API < 33 callback
        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicRead(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
            completeActiveGate()
            val serviceUuid = charUuidToServiceUuid[characteristic.uuid]
            @Suppress("DEPRECATION")
            val value = characteristic.value?.copyOf() ?: byteArrayOf()
            scope.launch {
                _bleEvents.emit(BleEvent.CharacteristicRead(serviceUuid, characteristic.uuid, value, status, System.currentTimeMillis()))
            }
        }

        override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            completeActiveGate()
            val serviceUuid = charUuidToServiceUuid[characteristic.uuid]
            val ctx = pendingWriteContext?.takeIf { it.characteristicUuid == characteristic.uuid }
            if (ctx != null) pendingWriteContext = null
            scope.launch {
                _bleEvents.emit(
                    BleEvent.CharacteristicWrite(
                        serviceUuid = serviceUuid,
                        characteristicUuid = characteristic.uuid,
                        value = ctx?.payload,
                        status = status,
                        writeType = ctx?.writeType ?: BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT,
                        occurredAt = System.currentTimeMillis()
                    )
                )
            }
        }

        // Modern API 33+ callback
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            val serviceUuid = charUuidToServiceUuid[characteristic.uuid]
            val indication = (characteristic.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0 &&
                (characteristic.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) == 0
            scope.launch {
                _bleEvents.emit(BleEvent.CharacteristicChanged(serviceUuid, characteristic.uuid, value.copyOf(), indication, System.currentTimeMillis()))
            }
        }

        // Legacy API < 33 callback
        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
            val serviceUuid = charUuidToServiceUuid[characteristic.uuid]
            val indication = (characteristic.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0 &&
                (characteristic.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) == 0
            @Suppress("DEPRECATION")
            val value = characteristic.value?.copyOf() ?: byteArrayOf()
            scope.launch {
                _bleEvents.emit(BleEvent.CharacteristicChanged(serviceUuid, characteristic.uuid, value, indication, System.currentTimeMillis()))
            }
        }

        // Modern API 33+ callback
        override fun onDescriptorRead(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int,
            value: ByteArray
        ) {
            completeActiveGate()
            val serviceUuid = charUuidToServiceUuid[descriptor.characteristic.uuid]
            scope.launch {
                _bleEvents.emit(BleEvent.DescriptorRead(serviceUuid, descriptor.characteristic.uuid, descriptor.uuid, value.copyOf(), status, System.currentTimeMillis()))
            }
        }

        // Legacy API < 33 callback
        @Deprecated("Deprecated in API 33")
        override fun onDescriptorRead(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
            completeActiveGate()
            val serviceUuid = charUuidToServiceUuid[descriptor.characteristic.uuid]
            @Suppress("DEPRECATION")
            val value = descriptor.value?.copyOf()
            scope.launch {
                _bleEvents.emit(BleEvent.DescriptorRead(serviceUuid, descriptor.characteristic.uuid, descriptor.uuid, value, status, System.currentTimeMillis()))
            }
        }

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            completeActiveGate()
            val serviceUuid = charUuidToServiceUuid[descriptor.characteristic.uuid]
            @Suppress("DEPRECATION")
            val value = descriptor.value?.copyOf()
            scope.launch {
                _bleEvents.emit(BleEvent.DescriptorWrite(serviceUuid, descriptor.characteristic.uuid, descriptor.uuid, value, status, System.currentTimeMillis()))
            }
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            completeActiveGate()
            if (status == BluetoothGatt.GATT_SUCCESS) {
                _mtuSize.value = mtu
            }
            if (_discoveredGattServices.value.isEmpty()) {
                discoverServices()
            }
            scope.launch { _bleEvents.emit(BleEvent.MtuChanged(mtu, status, System.currentTimeMillis())) }
        }

        override fun onReadRemoteRssi(gatt: BluetoothGatt, rssi: Int, status: Int) {
            completeActiveGate()
            if (status == BluetoothGatt.GATT_SUCCESS) {
                _remoteRssi.value = rssi
            }
            scope.launch { _bleEvents.emit(BleEvent.RssiRead(rssi, status, System.currentTimeMillis())) }
        }

        override fun onPhyRead(gatt: BluetoothGatt, txPhy: Int, rxPhy: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                _phyInfo.value = PhyInfo(txPhy, rxPhy, status)
            }
            scope.launch { _bleEvents.emit(BleEvent.PhyChanged(txPhy, rxPhy, status, System.currentTimeMillis())) }
        }

        override fun onPhyUpdate(gatt: BluetoothGatt, txPhy: Int, rxPhy: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                _phyInfo.value = PhyInfo(txPhy, rxPhy, status)
            }
            scope.launch { _bleEvents.emit(BleEvent.PhyChanged(txPhy, rxPhy, status, System.currentTimeMillis())) }
        }
    }
}
