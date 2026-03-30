package com.praisetechzw.meterprobe.repository

import com.praisetechzw.meterprobe.ble.BleManager
import android.bluetooth.BluetoothGatt
import com.praisetechzw.meterprobe.bluetooth.ClassicBluetoothEvent
import com.praisetechzw.meterprobe.bluetooth.ClassicBluetoothManager
import com.praisetechzw.meterprobe.data.db.*
import com.praisetechzw.meterprobe.data.model.*
import com.praisetechzw.meterprobe.util.Constants
import com.praisetechzw.meterprobe.util.GattUtils
import com.praisetechzw.meterprobe.util.HexUtils.toHexString
import com.praisetechzw.meterprobe.util.HexUtils.toPrintableAscii
import com.praisetechzw.meterprobe.util.HexUtils.hexToByteArray
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.Locale

/**
 * Unified Repository for all Bluetooth interactions (BLE & Classic).
 * OrchestratesManagers, provides forensic data persistence, and enriches protocol data with user annotations.
 */
class BleRepository(
    private val bleManager: BleManager,
    private val classicManager: ClassicBluetoothManager,
    private val packetLogDao: PacketLogDao,
    private val sessionDao: SessionDao,
    private val favoriteProtocolDao: FavoriteProtocolDao,
    private val deviceProfileDao: DeviceProfileDao
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    
    // --- Session & State ---
    private val _currentSessionId = MutableStateFlow<Long?>(null)
    val currentSessionIdFlow: StateFlow<Long?> = _currentSessionId.asStateFlow()
    
    private var currentDeviceAddress: String? = null
    
    private val _selectedDevice = MutableStateFlow<SelectedBleDevice?>(null)
    val selectedDevice: StateFlow<SelectedBleDevice?> = _selectedDevice.asStateFlow()
    
    private val _currentProfileId = MutableStateFlow<Long?>(null)

    // --- BLE State Flows ---
    val scanResults = bleManager.scanResults
    val connectionState = bleManager.connectionState
    val isConnected: StateFlow<Boolean> = connectionState
        .map { it is ConnectionState.Connected }
        .stateIn(scope, SharingStarted.Eagerly, false)
    
    val discoveredGattServices = bleManager.discoveredGattServices
    val bleEvents = bleManager.bleEvents
    val mtuSize = bleManager.mtuSize

    // --- Classic Bluetooth State Flows ---
    val classicEvents = classicManager.events
    val connectedClassicDevice = classicManager.connectedDevice
    fun getBondedDevices() = classicManager.getBondedDevices()

    // --- Enriched Protocol Layer ---
    @OptIn(ExperimentalCoroutinesApi::class)
    val enrichedGattServices: Flow<List<DiscoveredGattService>> = combine(
        discoveredGattServices,
        _currentProfileId.flatMapLatest { id ->
            if (id != null) deviceProfileDao.getLabelsForProfile(id)
            else flowOf(emptyList<GattLabelEntity>())
        }
    ) { services: List<DiscoveredGattService>, labels: List<GattLabelEntity> ->
        val labelMap = labels.associateBy { it.characteristicUuid }
        services.map { service ->
            service.copy(
                name = GattUtils.getServiceName(service.uuid),
                isNUS = service.uuid == GattUtils.UART_SERVICE_UUID,
                characteristics = service.characteristics.map { char ->
                    char.copy(
                        name = GattUtils.getCharacteristicName(char.uuid),
                        label = labelMap[char.uuid.toString()]?.label,
                        isNUS = char.uuid == GattUtils.UART_RX_CHAR_UUID || 
                                char.uuid == GattUtils.UART_TX_CHAR_UUID
                    )
                }
            )
        }
    }

    // --- Diagnostics & Wait Hooks ---
    private val pendingReadHex: ConcurrentHashMap<UUID, CompletableDeferred<String>> = ConcurrentHashMap()

    init {
        // BLE Evidence recorder: persist all protocol activity
        scope.launch {
            bleEvents.collect { event ->
                handleBleEvent(event)
            }
        }
        // Classic Evidence recorder: persist SPP stream activity
        scope.launch {
            classicEvents.collect { event ->
                handleClassicEvent(event)
            }
        }
    }

    // --- Actions ---
    fun setSelectedDevice(device: SelectedBleDevice?) {
        _selectedDevice.value = device
    }

    suspend fun connectBle(address: String) {
        startSession(address)
        bleManager.connect(address)
    }

    suspend fun connectClassic(address: String) {
        startSession(address)
        classicManager.connect(address)
    }

    suspend fun disconnect() {
        bleManager.disconnect()
        classicManager.disconnect()
        // Note: endSession is triggered via ConnectionState callbacks in handleBleEvent/handleClassicEvent
    }

    private suspend fun startSession(address: String) {
        if (address.isBlank()) return
        if (_currentSessionId.value != null) {
            disconnect()
        }

        val now = System.currentTimeMillis()
        val selected = _selectedDevice.value
        val session = SessionEntity(
            deviceName = selected?.name,
            macAddress = address,
            connectedAt = now,
            mtuAtConnect = mtuSize.value,
            deviceIdentifier = address,
        )
        _currentSessionId.value = sessionDao.insert(session)
        currentDeviceAddress = address

        // Profile & Annotation Layer resolution
        val profile = deviceProfileDao.getProfileForDevice(address, selected?.name)
        _currentProfileId.value = profile?.id
    }

    private suspend fun endSession(sessionId: Long) {
        val endedAt = System.currentTimeMillis()
        val session = sessionDao.getSessionById(sessionId)
        if (session != null) {
            sessionDao.update(session.copy(disconnectedAt = endedAt))
        }
        _currentSessionId.value = null
        _currentProfileId.value = null
        currentDeviceAddress = null
    }

    // --- Characteristic & Descriptor Logic ---
    suspend fun updateCharacteristicLabel(characteristicUuid: UUID, labelText: String) {
        var profileId = _currentProfileId.value
        if (profileId == null) {
            val address = currentDeviceAddress ?: return
            profileId = deviceProfileDao.insertProfile(
                DeviceProfileEntity(name = _selectedDevice.value?.name ?: "Captured Device", deviceAddress = address)
            )
            _currentProfileId.value = profileId
        }

        deviceProfileDao.insertLabel(
            GattLabelEntity(
                profileId = profileId,
                characteristicUuid = characteristicUuid.toString(),
                label = labelText
            )
        )
    }

    fun discoverBleServices() = bleManager.discoverServices()

    suspend fun readCharacteristic(charUuid: UUID): String {
        val deferred = CompletableDeferred<String>()
        pendingReadHex[charUuid] = deferred
        bleManager.readCharacteristic(charUuid)
        return try {
            withTimeout(2500) {
                deferred.await()
            }
        } catch (_: Exception) {
            pendingReadHex.remove(charUuid)
            "timeout"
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
                packetLogDao.insert(PacketLogEntity(
                    sessionId = sessionId, deviceAddress = addr, transportType = "BLE",
                    direction = "TX", eventType = "TX_WRITE_ATTEMPT", timestamp = System.currentTimeMillis(),
                    serviceUuid = serviceUuid.toString(), characteristicUuid = charUuid.toString(),
                    payloadHex = data.toHexString(), payloadSize = data.size,
                    payloadTextPreview = data.toPrintableAscii()
                ))
            }
        }
        bleManager.writeCharacteristic(serviceUuid, charUuid, data, writeType)
    }

    fun writeCharacteristic(charUuid: UUID, hexData: String, writeType: Int) {
        val data = hexData.hexToByteArray()
        val sessionId = _currentSessionId.value
        if (data.isNotEmpty() && sessionId != null) {
            val serviceUuid = bleManager.resolveServiceUuidForCharacteristic(charUuid)
            scope.launch {
                packetLogDao.insert(
                    PacketLogEntity(
                        sessionId = sessionId,
                        deviceAddress = currentDeviceAddress ?: "UNKNOWN",
                        transportType = "BLE",
                        direction = "TX",
                        eventType = "TX_WRITE_ATTEMPT",
                        timestamp = System.currentTimeMillis(),
                        serviceUuid = serviceUuid?.toString(),
                        characteristicUuid = charUuid.toString(),
                        payloadHex = hexData,
                        payloadSize = data.size,
                        payloadTextPreview = data.toPrintableAscii(),
                    )
                )
            }
        }
        bleManager.writeCharacteristic(charUuid, data, writeType)
    }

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
                        payloadTextPreview = data.toPrintableAscii(),
                    )
                )
            }
        }
        classicManager.send(data)
    }

    // --- Forensic Event Handlers ---
    private suspend fun handleBleEvent(event: BleEvent) {
        if (event is BleEvent.ScanResultFound) return
        val sessionId = _currentSessionId.value ?: return
        val addr = currentDeviceAddress ?: "UNKNOWN"

        when (event) {
            is BleEvent.ConnectionStateChanged -> {
                packetLogDao.insert(PacketLogEntity(
                    sessionId = sessionId, deviceAddress = addr, transportType = "BLE",
                    direction = "INTERNAL", eventType = "CONNECTION_STATE", timestamp = event.occurredAt,
                    errorMessage = event.state.toString()
                ))
                if (event.state is ConnectionState.Disconnected) endSession(sessionId)
            }
            is BleEvent.ServicesDiscovered -> {
                packetLogDao.insert(PacketLogEntity(
                    sessionId = sessionId, deviceAddress = addr, transportType = "BLE",
                    direction = "INTERNAL", eventType = "SERVICES_DISCOVERED", timestamp = event.occurredAt,
                    status = event.status
                ))
            }
            is BleEvent.MtuChanged -> {
                packetLogDao.insert(PacketLogEntity(
                    sessionId = sessionId, deviceAddress = addr, transportType = "BLE",
                    direction = "INTERNAL", eventType = "MTU_CHANGED", timestamp = event.occurredAt,
                    status = event.status, payloadSize = event.mtuSize
                ))
            }
            is BleEvent.CharacteristicRead -> {
                packetLogDao.insert(PacketLogEntity(
                    sessionId = sessionId, deviceAddress = addr, transportType = "BLE",
                    direction = "RX", eventType = "RX_READ", timestamp = event.occurredAt,
                    serviceUuid = event.serviceUuid?.toString(), characteristicUuid = event.characteristicUuid.toString(),
                    payloadHex = event.value.toHexString(), payloadSize = event.value.size,
                    payloadTextPreview = event.value.toPrintableAscii(), status = event.status
                ))
                pendingReadHex.remove(event.characteristicUuid)?.complete(event.value.toHexString())
            }
            is BleEvent.CharacteristicChanged -> {
                packetLogDao.insert(PacketLogEntity(
                    sessionId = sessionId, deviceAddress = addr, transportType = "BLE",
                    direction = "RX", eventType = if (event.indication) "RX_INDICATION" else "RX_NOTIFICATION",
                    timestamp = event.occurredAt, serviceUuid = event.serviceUuid?.toString(),
                    characteristicUuid = event.characteristicUuid.toString(), payloadHex = event.value.toHexString(),
                    payloadSize = event.value.size, payloadTextPreview = event.value.toPrintableAscii()
                ))
            }
            is BleEvent.ProtocolSuggestion -> {
                packetLogDao.insert(PacketLogEntity(
                    sessionId = sessionId, deviceAddress = addr, transportType = "BLE",
                    direction = "INTERNAL", eventType = "PROTOCOL_SUGGESTION", timestamp = event.occurredAt,
                    serviceUuid = event.serviceUuid.toString(),
                    payloadTextPreview = "${event.suggestionType}: ${event.description}"
                ))
            }
            else -> {} // Handle others as needed
        }
    }

    private suspend fun handleClassicEvent(event: ClassicBluetoothEvent) {
        val sessionId = _currentSessionId.value ?: return
        val addr = currentDeviceAddress ?: "UNKNOWN"
        when (event) {
            is ClassicBluetoothEvent.ConnectionStateChanged -> {
                packetLogDao.insert(PacketLogEntity(
                    sessionId = sessionId, deviceAddress = addr, transportType = "CLASSIC",
                    direction = "INTERNAL", eventType = "CONNECTION_STATE", timestamp = event.timestamp,
                    errorMessage = if (event.connected) "CONNECTED" else "DISCONNECTED"
                ))
                if (!event.connected) endSession(sessionId)
            }
            is ClassicBluetoothEvent.DataReceived -> {
                packetLogDao.insert(PacketLogEntity(
                    sessionId = sessionId, deviceAddress = addr, transportType = "CLASSIC",
                    direction = "RX", eventType = "RX_STREAM", timestamp = event.timestamp,
                    payloadHex = event.data.toHexString(), payloadSize = event.data.size,
                    payloadTextPreview = event.data.toPrintableAscii()
                ))
            }
            is ClassicBluetoothEvent.DataSent -> {
                packetLogDao.insert(PacketLogEntity(
                    sessionId = sessionId, deviceAddress = addr, transportType = "CLASSIC",
                    direction = "TX", eventType = "TX_STREAM", timestamp = event.timestamp,
                    payloadHex = event.data.toHexString(), payloadSize = event.data.size,
                    payloadTextPreview = event.data.toPrintableAscii()
                ))
            }
            else -> {}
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
    suspend fun clearHistory() {
        packetLogDao.deleteAll()
        sessionDao.deleteAll()
    }
}
