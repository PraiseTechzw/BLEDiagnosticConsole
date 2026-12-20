package com.praisetechzw.meterprobe.repository

import android.bluetooth.BluetoothDevice
import com.praisetechzw.meterprobe.ble.BleManager
import com.praisetechzw.meterprobe.bluetooth.ClassicBluetoothEvent
import com.praisetechzw.meterprobe.bluetooth.ClassicBluetoothManager
import com.praisetechzw.meterprobe.data.AppPreferences
import com.praisetechzw.meterprobe.data.db.*
import com.praisetechzw.meterprobe.data.model.*
import com.praisetechzw.meterprobe.util.GattUtils
import com.praisetechzw.meterprobe.util.HexUtils.hexToByteArray
import com.praisetechzw.meterprobe.util.HexUtils.toHexString
import com.praisetechzw.meterprobe.util.HexUtils.toPrintableAscii
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class BleRepository(
    private val bleManager: BleManager,
    private val classicManager: ClassicBluetoothManager,
    val preferences: AppPreferences,
    private val packetLogDao: PacketLogDao,
    private val sessionDao: SessionDao,
    private val favoriteProtocolDao: FavoriteProtocolDao,
    private val deviceProfileDao: DeviceProfileDao
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    // --- Session & Device State ---
    private val _currentSessionId = MutableStateFlow<Long?>(null)
    val currentSessionIdFlow: StateFlow<Long?> = _currentSessionId.asStateFlow()

    private var currentDeviceAddress: String? = null

    private val _selectedDevice = MutableStateFlow<SelectedBleDevice?>(null)
    val selectedDevice: StateFlow<SelectedBleDevice?> = _selectedDevice.asStateFlow()

    private val _currentProfileId = MutableStateFlow<Long?>(null)

    // --- BLE State Flows ---
    val scanResults: StateFlow<List<BleDevice>> = bleManager.scanResults
    val isScanning: StateFlow<Boolean> = bleManager.isScanning
    val isBluetoothEnabled: StateFlow<Boolean> = bleManager.isBluetoothEnabled
    val connectionState: StateFlow<ConnectionState> = bleManager.connectionState
    val isConnected: StateFlow<Boolean> = connectionState
        .map { it is ConnectionState.Connected || it is ConnectionState.Discovering || it is ConnectionState.Ready }
        .stateIn(scope, SharingStarted.Eagerly, false)

    val discoveredGattServices: StateFlow<List<DiscoveredGattService>> = bleManager.discoveredGattServices
    val bleEvents: SharedFlow<BleEvent> = bleManager.bleEvents
    val mtuSize: StateFlow<Int> = bleManager.mtuSize
    val remoteRssi: StateFlow<Int?> = bleManager.remoteRssi
    val phyInfo: StateFlow<PhyInfo?> = bleManager.phyInfo
    val bondState: StateFlow<Int> = bleManager.bondState
    val connectionPriority: StateFlow<Int> = bleManager.connectionPriority
    val activeSubscriptions: StateFlow<Set<UUID>> = bleManager.activeSubscriptions

    // --- Classic Bluetooth State Flows ---
    val classicEvents: SharedFlow<ClassicBluetoothEvent> = classicManager.events
    val connectedClassicDevice: StateFlow<BluetoothDevice?> = classicManager.connectedDevice
    val classicIsConnecting: StateFlow<Boolean> = classicManager.isConnecting
    val classicIsDiscovering: StateFlow<Boolean> = classicManager.isDiscovering
    val classicDiscoveredDevices: StateFlow<List<ClassicDeviceInfo>> = classicManager.discoveredDevices
    fun getBondedDevices() = classicManager.getBondedDevices()
    fun getBondedDeviceInfos() = classicManager.getBondedDeviceInfos()

    // --- Enriched Protocol Layer (SIG names + User Labels) ---
    @OptIn(ExperimentalCoroutinesApi::class)
    val enrichedGattServices: Flow<List<DiscoveredGattService>> = combine(
        discoveredGattServices,
        _currentProfileId.flatMapLatest { id ->
            if (id != null) deviceProfileDao.getLabelsForProfile(id)
            else flowOf(emptyList())
        }
    ) { services, labels ->
        val labelMap = labels.associateBy { it.characteristicUuid }
        services.map { service ->
            service.copy(
                name = service.name ?: GattUtils.getServiceName(service.uuid),
                isNUS = service.uuid == GattUtils.UART_SERVICE_UUID || service.uuid == GattUtils.NORDIC_NUS_UUID,
                characteristics = service.characteristics.map { ch ->
                    ch.copy(
                        name = ch.name ?: GattUtils.getCharacteristicName(ch.uuid),
                        label = labelMap[ch.uuid.toString()]?.label,
                        isNUS = ch.uuid == GattUtils.UART_RX_CHAR_UUID || ch.uuid == GattUtils.UART_TX_CHAR_UUID,
                        descriptors = ch.descriptors.map { d ->
                            d.copy(name = d.name ?: GattUtils.getDescriptorName(d.uuid))
                        }
                    )
                }
            )
        }
    }

    private val pendingReadBytes: ConcurrentHashMap<UUID, CompletableDeferred<ByteArray?>> = ConcurrentHashMap()

    init {
        // Sync persisted preferences directly into BLE hardware manager
        scope.launch { preferences.scanMode.collect { bleManager.scanMode = it } }
        scope.launch { preferences.preferredMtu.collect { bleManager.preferredMtu = it } }
        scope.launch { preferences.autoReconnect.collect { bleManager.autoReconnect = it } }
        scope.launch { preferences.queueDelayMs.collect { bleManager.queueDelayMs = it } }

        scope.launch { bleEvents.collect { handleBleEvent(it) } }
        scope.launch { classicEvents.collect { handleClassicEvent(it) } }
    }

    // --- BLE Scan & Hardware Controls ---
    fun startScan() = bleManager.startScan()
    fun stopScan() = bleManager.stopScan()
    fun clearScanResults() = bleManager.clearScanResults()
    fun refreshAdapterState() = bleManager.refreshAdapterState()
    fun setAutoReconnect(enabled: Boolean) {
        bleManager.autoReconnect = enabled
        preferences.setAutoReconnect(enabled)
    }
    fun readRemoteRssi() = bleManager.readRemoteRssi()
    fun readPhy() = bleManager.readPhy()
    fun setPreferredPhy(txPhy: Int, rxPhy: Int) = bleManager.setPreferredPhy(txPhy, rxPhy)
    fun requestMtu(mtu: Int) = bleManager.requestMtu(mtu)
    fun requestConnectionPriority(priority: Int) = bleManager.requestConnectionPriority(priority)
    fun refreshGattCache() = bleManager.refreshDeviceCache()
    fun createBond(address: String? = currentDeviceAddress) = bleManager.createBond(address)

    // --- Classic Bluetooth Controls ---
    fun startClassicDiscovery() = classicManager.startDiscovery()
    fun stopClassicDiscovery() = classicManager.stopDiscovery()
    suspend fun connectClassic(address: String, uuid: UUID = classicManager.sppUuid) {
        startSession(address, isClassic = true)
        classicManager.connect(address, uuid)
    }
    fun disconnectClassic() = classicManager.disconnect()
    fun sendClassicData(data: ByteArray) {
        val sessionId = _currentSessionId.value
        if (sessionId != null) {
            scope.launch {
                packetLogDao.insert(
                    PacketLogEntity(
                        sessionId = sessionId,
                        deviceAddress = currentDeviceAddress ?: "UNKNOWN",
                        transportType = "CLASSIC",
                        direction = "TX",
                        eventType = "TX_STREAM_ATTEMPT",
                        timestamp = System.currentTimeMillis(),
                        payloadHex = data.toHexString(),
                        payloadSize = data.size,
                        payloadTextPreview = data.toPrintableAscii()
                    )
                )
            }
        }
        classicManager.send(data)
    }

    // --- BLE Connection Controls ---
    fun setSelectedDevice(device: SelectedBleDevice?) {
        _selectedDevice.value = device
    }

    suspend fun connectBle(address: String) {
        if (currentDeviceAddress == address && isConnected.value) return
        startSession(address, isClassic = false)
        bleManager.connect(address)
    }

    suspend fun disconnect() {
        bleManager.disconnect()
        classicManager.disconnect()
    }

    private suspend fun startSession(address: String, isClassic: Boolean) {
        if (address.isBlank()) return
        val existing = _currentSessionId.value
        if (existing != null) {
            endSession(existing)
        }

        val now = System.currentTimeMillis()
        val selected = _selectedDevice.value
        val session = SessionEntity(
            deviceName = selected?.name ?: if (isClassic) "Classic Device" else "BLE Device",
            macAddress = address,
            connectedAt = now,
            mtuAtConnect = if (isClassic) 0 else mtuSize.value,
            deviceIdentifier = address
        )
        _currentSessionId.value = sessionDao.insert(session)
        currentDeviceAddress = address

        val profile = deviceProfileDao.getProfileForDevice(address, selected?.name)
        _currentProfileId.value = profile?.id
    }

    private suspend fun endSession(sessionId: Long) {
        val session = sessionDao.getSessionById(sessionId)
        if (session != null) {
            sessionDao.update(session.copy(disconnectedAt = System.currentTimeMillis()))
        }
        if (_currentSessionId.value == sessionId) {
            _currentSessionId.value = null
            _currentProfileId.value = null
        }
    }

    // --- Characteristic Labels ---
    suspend fun updateCharacteristicLabel(characteristicUuid: UUID, labelText: String) {
        var profileId = _currentProfileId.value
        if (profileId == null) {
            val address = currentDeviceAddress ?: "GLOBAL"
            profileId = deviceProfileDao.insertProfile(
                DeviceProfileEntity(
                    name = _selectedDevice.value?.name ?: "Captured Device",
                    deviceAddress = address
                )
            )
            _currentProfileId.value = profileId
        }
        deviceProfileDao.insertLabel(
            GattLabelEntity(
                profileId = profileId,
                characteristicUuid = characteristicUuid.toString(),
                label = labelText.trim()
            )
        )
    }

    fun discoverBleServices() = bleManager.discoverServices()

    suspend fun readCharacteristicWithResult(serviceUuid: UUID, charUuid: UUID, timeoutMs: Long = 3500L): ByteArray? {
        val deferred = CompletableDeferred<ByteArray?>()
        pendingReadBytes[charUuid] = deferred
        bleManager.readCharacteristic(serviceUuid, charUuid)
        return try {
            withTimeout(timeoutMs) { deferred.await() }
        } catch (_: Exception) {
            pendingReadBytes.remove(charUuid)
            null
        }
    }

    fun readCharacteristic(serviceUuid: UUID, charUuid: UUID) {
        bleManager.readCharacteristic(serviceUuid, charUuid)
    }

    fun readDescriptor(serviceUuid: UUID, charUuid: UUID, descriptorUuid: UUID) {
        bleManager.readDescriptor(serviceUuid, charUuid, descriptorUuid)
    }

    fun enableNotifications(serviceUuid: UUID, charUuid: UUID) {
        bleManager.enableNotifications(serviceUuid, charUuid)
    }

    fun enableIndications(serviceUuid: UUID, charUuid: UUID) {
        bleManager.enableIndications(serviceUuid, charUuid)
    }

    fun disableNotifications(serviceUuid: UUID, charUuid: UUID) {
        bleManager.disableNotifications(serviceUuid, charUuid)
    }

    fun writeCharacteristic(serviceUuid: UUID, charUuid: UUID, data: ByteArray, writeType: Int) {
        val sessionId = _currentSessionId.value
        val addr = currentDeviceAddress ?: "UNKNOWN"
        if (sessionId != null) {
            scope.launch {
                packetLogDao.insert(
                    PacketLogEntity(
                        sessionId = sessionId,
                        deviceAddress = addr,
                        transportType = "BLE",
                        direction = "TX",
                        eventType = "TX_WRITE",
                        timestamp = System.currentTimeMillis(),
                        serviceUuid = serviceUuid.toString(),
                        characteristicUuid = charUuid.toString(),
                        payloadHex = data.toHexString(),
                        payloadSize = data.size,
                        payloadTextPreview = data.toPrintableAscii()
                    )
                )
            }
        }
        bleManager.writeCharacteristic(serviceUuid, charUuid, data, writeType)
    }

    fun writeCharacteristic(charUuid: UUID, hexData: String, writeType: Int) {
        val serviceUuid = bleManager.resolveServiceUuidForCharacteristic(charUuid) ?: return
        writeCharacteristic(serviceUuid, charUuid, hexData.hexToByteArray(), writeType)
    }

    // --- Forensic Event Recording ---
    private suspend fun handleBleEvent(event: BleEvent) {
        if (event is BleEvent.ScanResultFound) return
        val sessionId = _currentSessionId.value ?: return
        val addr = currentDeviceAddress ?: "UNKNOWN"
        val level = preferences.loggingLevel.value
        val logInternal = level != "PACKETS ONLY"

        when (event) {
            is BleEvent.ConnectionStateChanged -> {
                if (logInternal) {
                    packetLogDao.insert(
                        PacketLogEntity(
                            sessionId = sessionId, deviceAddress = addr, transportType = "BLE",
                            direction = "INTERNAL", eventType = "CONNECTION_STATE", timestamp = event.occurredAt,
                            errorMessage = event.state::class.simpleName
                        )
                    )
                }
                if (event.state is ConnectionState.Disconnected) endSession(sessionId)
            }
            is BleEvent.ServicesDiscovered -> {
                if (logInternal) {
                    packetLogDao.insert(
                        PacketLogEntity(
                            sessionId = sessionId, deviceAddress = addr, transportType = "BLE",
                            direction = "INTERNAL", eventType = "SERVICES_DISCOVERED", timestamp = event.occurredAt,
                            status = event.status,
                            payloadTextPreview = "${discoveredGattServices.value.size} services found"
                        )
                    )
                }
            }
            is BleEvent.MtuChanged -> {
                if (logInternal) {
                    packetLogDao.insert(
                        PacketLogEntity(
                            sessionId = sessionId, deviceAddress = addr, transportType = "BLE",
                            direction = "INTERNAL", eventType = "MTU_CHANGED", timestamp = event.occurredAt,
                            status = event.status, payloadSize = event.mtuSize,
                            payloadTextPreview = "Negotiated MTU: ${event.mtuSize} B"
                        )
                    )
                }
            }
            is BleEvent.PhyChanged -> {
                if (level == "VERBOSE") {
                    val phy = PhyInfo(event.txPhy, event.rxPhy, event.status)
                    packetLogDao.insert(
                        PacketLogEntity(
                            sessionId = sessionId, deviceAddress = addr, transportType = "BLE",
                            direction = "INTERNAL", eventType = "PHY_UPDATE", timestamp = event.occurredAt,
                            status = event.status,
                            payloadTextPreview = "TX:${phy.txLabel} / RX:${phy.rxLabel}"
                        )
                    )
                }
            }
            is BleEvent.RssiRead -> {
                if (level == "VERBOSE") {
                    packetLogDao.insert(
                        PacketLogEntity(
                            sessionId = sessionId, deviceAddress = addr, transportType = "BLE",
                            direction = "INTERNAL", eventType = "RSSI_READ", timestamp = event.occurredAt,
                            status = event.status,
                            payloadTextPreview = "${event.rssi} dBm"
                        )
                    )
                }
            }
            is BleEvent.BondStateChanged -> {
                if (logInternal) {
                    val label = when (event.bondState) {
                        BluetoothDevice.BOND_BONDED -> "BONDED"
                        BluetoothDevice.BOND_BONDING -> "BONDING"
                        else -> "UNBONDED"
                    }
                    packetLogDao.insert(
                        PacketLogEntity(
                            sessionId = sessionId, deviceAddress = addr, transportType = "BLE",
                            direction = "INTERNAL", eventType = "BOND_STATE", timestamp = event.occurredAt,
                            payloadTextPreview = "Bond: $label"
                        )
                    )
                }
            }
            is BleEvent.CharacteristicRead -> {
                packetLogDao.insert(
                    PacketLogEntity(
                        sessionId = sessionId, deviceAddress = addr, transportType = "BLE",
                        direction = "RX", eventType = "RX_READ", timestamp = event.occurredAt,
                        serviceUuid = event.serviceUuid?.toString(), characteristicUuid = event.characteristicUuid.toString(),
                        payloadHex = event.value.toHexString(), payloadSize = event.value.size,
                        payloadTextPreview = GattUtils.decodeSmartSummary(event.characteristicUuid, event.value)
                            ?: event.value.toPrintableAscii(),
                        status = event.status
                    )
                )
                pendingReadBytes.remove(event.characteristicUuid)?.complete(event.value)
            }
            is BleEvent.CharacteristicWrite -> {
                if (logInternal || event.status != 0) {
                    packetLogDao.insert(
                        PacketLogEntity(
                            sessionId = sessionId, deviceAddress = addr, transportType = "BLE",
                            direction = "INTERNAL", eventType = "TX_ACK", timestamp = event.occurredAt,
                            serviceUuid = event.serviceUuid?.toString(), characteristicUuid = event.characteristicUuid.toString(),
                            payloadHex = event.value?.toHexString(), payloadSize = event.value?.size ?: 0,
                            status = event.status,
                            payloadTextPreview = GattUtils.gattStatusName(event.status)
                        )
                    )
                }
            }
            is BleEvent.CharacteristicChanged -> {
                packetLogDao.insert(
                    PacketLogEntity(
                        sessionId = sessionId, deviceAddress = addr, transportType = "BLE",
                        direction = "RX", eventType = if (event.indication) "RX_INDICATION" else "RX_NOTIFICATION",
                        timestamp = event.occurredAt, serviceUuid = event.serviceUuid?.toString(),
                        characteristicUuid = event.characteristicUuid.toString(),
                        payloadHex = event.value.toHexString(), payloadSize = event.value.size,
                        payloadTextPreview = GattUtils.decodeSmartSummary(event.characteristicUuid, event.value)
                            ?: event.value.toPrintableAscii()
                    )
                )
            }
            is BleEvent.DescriptorRead -> {
                packetLogDao.insert(
                    PacketLogEntity(
                        sessionId = sessionId, deviceAddress = addr, transportType = "BLE",
                        direction = "RX", eventType = "DESC_READ", timestamp = event.occurredAt,
                        serviceUuid = event.serviceUuid?.toString(), characteristicUuid = event.characteristicUuid.toString(),
                        descriptorUuid = event.descriptorUuid.toString(),
                        payloadHex = event.value?.toHexString(), payloadSize = event.value?.size ?: 0,
                        payloadTextPreview = event.value?.let { GattUtils.decodeSmartSummary(event.descriptorUuid, it) ?: it.toPrintableAscii() },
                        status = event.status
                    )
                )
            }
            is BleEvent.DescriptorWrite -> {
                if (logInternal || event.status != 0) {
                    packetLogDao.insert(
                        PacketLogEntity(
                            sessionId = sessionId, deviceAddress = addr, transportType = "BLE",
                            direction = "TX", eventType = "DESC_WRITE", timestamp = event.occurredAt,
                            serviceUuid = event.serviceUuid?.toString(), characteristicUuid = event.characteristicUuid.toString(),
                            descriptorUuid = event.descriptorUuid.toString(),
                            payloadHex = event.value?.toHexString(), payloadSize = event.value?.size ?: 0,
                            status = event.status
                        )
                    )
                }
            }
            is BleEvent.OperationFailed -> {
                if (logInternal) {
                    packetLogDao.insert(
                        PacketLogEntity(
                            sessionId = sessionId, deviceAddress = addr, transportType = "BLE",
                            direction = "INTERNAL", eventType = "ERROR", timestamp = event.occurredAt,
                            errorMessage = event.message
                        )
                    )
                }
            }
            is BleEvent.ProtocolSuggestion -> {
                if (level == "VERBOSE") {
                    packetLogDao.insert(
                        PacketLogEntity(
                            sessionId = sessionId, deviceAddress = addr, transportType = "BLE",
                            direction = "INTERNAL", eventType = "PROTOCOL_HINT", timestamp = event.occurredAt,
                            serviceUuid = event.serviceUuid.toString(),
                            payloadTextPreview = event.description
                        )
                    )
                }
            }
            else -> {}
        }
    }

    private suspend fun handleClassicEvent(event: ClassicBluetoothEvent) {
        val sessionId = _currentSessionId.value ?: return
        val addr = currentDeviceAddress ?: "UNKNOWN"
        when (event) {
            is ClassicBluetoothEvent.ConnectionStateChanged -> {
                packetLogDao.insert(
                    PacketLogEntity(
                        sessionId = sessionId, deviceAddress = addr, transportType = "CLASSIC",
                        direction = "INTERNAL", eventType = "RFCOMM_STATE", timestamp = event.timestamp,
                        payloadTextPreview = if (event.connected) "SPP CONNECTED" else "SPP DISCONNECTED"
                    )
                )
                if (!event.connected) endSession(sessionId)
            }
            is ClassicBluetoothEvent.DataReceived -> {
                packetLogDao.insert(
                    PacketLogEntity(
                        sessionId = sessionId, deviceAddress = addr, transportType = "CLASSIC",
                        direction = "RX", eventType = "RX_STREAM", timestamp = event.timestamp,
                        payloadHex = event.data.toHexString(), payloadSize = event.data.size,
                        payloadTextPreview = event.data.toPrintableAscii()
                    )
                )
            }
            is ClassicBluetoothEvent.DataSent -> {
                packetLogDao.insert(
                    PacketLogEntity(
                        sessionId = sessionId, deviceAddress = addr, transportType = "CLASSIC",
                        direction = "TX", eventType = "TX_STREAM", timestamp = event.timestamp,
                        payloadHex = event.data.toHexString(), payloadSize = event.data.size,
                        payloadTextPreview = event.data.toPrintableAscii()
                    )
                )
            }
            is ClassicBluetoothEvent.Error -> {
                packetLogDao.insert(
                    PacketLogEntity(
                        sessionId = sessionId, deviceAddress = addr, transportType = "CLASSIC",
                        direction = "INTERNAL", eventType = "ERROR", timestamp = event.timestamp,
                        errorMessage = event.message
                    )
                )
            }
        }
    }

    // --- Favorites ---
    fun getFavoriteProtocols(): Flow<List<FavoriteProtocolEntity>> = favoriteProtocolDao.getAll()
    suspend fun saveFavoriteProtocol(favorite: FavoriteProtocolEntity) = favoriteProtocolDao.insert(favorite)
    suspend fun deleteFavoriteProtocol(favorite: FavoriteProtocolEntity) = favoriteProtocolDao.delete(favorite)

    // --- History ---
    fun getAllSessions(): Flow<List<SessionEntity>> = sessionDao.getAllSessionsFlow()
    fun getLogs(): Flow<List<PacketLogEntity>> = packetLogDao.getAllLogs()
    fun getLogsForSession(sessionId: Long): Flow<List<PacketLogEntity>> = packetLogDao.getLogsBySession(sessionId)
    suspend fun deleteSession(sessionId: Long) = sessionDao.deleteById(sessionId)
    suspend fun deleteLogsForSession(sessionId: Long) = packetLogDao.deleteBySession(sessionId)
    suspend fun clearSessions() = sessionDao.deleteAll()
    suspend fun clearLogs() = packetLogDao.deleteAll()
    suspend fun clearHistory() {
        packetLogDao.deleteAll()
        sessionDao.deleteAll()
    }
}
