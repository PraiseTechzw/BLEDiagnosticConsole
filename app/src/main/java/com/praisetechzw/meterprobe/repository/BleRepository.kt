package com.praisetechzw.meterprobe.repository

import com.praisetechzw.meterprobe.ble.BleManager
import android.bluetooth.BluetoothGatt
import com.praisetechzw.meterprobe.data.db.PacketLogDao
import com.praisetechzw.meterprobe.data.db.PacketLogEntity
import com.praisetechzw.meterprobe.data.db.SessionDao
import com.praisetechzw.meterprobe.data.db.SessionEntity
import com.praisetechzw.meterprobe.data.model.BleEvent
import com.praisetechzw.meterprobe.data.model.ConnectionState
import com.praisetechzw.meterprobe.util.Constants
import com.praisetechzw.meterprobe.util.HexUtils.toHexString
import com.praisetechzw.meterprobe.util.HexUtils.toPrintableAscii
import com.praisetechzw.meterprobe.util.HexUtils.hexToByteArray
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import com.praisetechzw.meterprobe.data.model.SelectedBleDevice

import com.praisetechzw.meterprobe.data.db.*

class BleRepository(
    private val bleManager: BleManager,
    private val packetLogDao: PacketLogDao,
    private val sessionDao: SessionDao,
    private val favoriteProtocolDao: FavoriteProtocolDao
) {
    fun getFavoriteProtocols(): Flow<List<FavoriteProtocolEntity>> = favoriteProtocolDao.getAll()

    suspend fun saveFavoriteProtocol(favorite: FavoriteProtocolEntity) {
        favoriteProtocolDao.insert(favorite)
    }

    suspend fun deleteFavoriteProtocol(favorite: FavoriteProtocolEntity) {
        favoriteProtocolDao.delete(favorite)
    }
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val _currentSessionId = MutableStateFlow<Long?>(null)
    val currentSessionIdFlow = _currentSessionId.asStateFlow()
    private var currentDeviceIdentifier: String? = null

    val scanResults = bleManager.scanResults
    val connectionState = bleManager.connectionState
    val isConnected = connectionState.map { it is ConnectionState.Connected }.stateIn(scope, SharingStarted.Eagerly, false)
    val discoveredGattServices = bleManager.discoveredGattServices
    val bleEvents = bleManager.bleEvents
    val mtuSize = bleManager.mtuSize

    // Used by synchronous "read and wait" flows (snapshot/diagnostics).
    private val pendingReadHex: ConcurrentHashMap<UUID, CompletableDeferred<String>> = ConcurrentHashMap()

    private val _selectedDevice = MutableStateFlow<SelectedBleDevice?>(null)
    val selectedDevice = _selectedDevice.asStateFlow()

    fun setSelectedDevice(device: SelectedBleDevice?) {
        _selectedDevice.value = device
    }

    init {
        // Evidence recorder: persist every relevant BLE event, tied to the active session.
        scope.launch {
            bleEvents.collect { event ->
                handleBleEvent(event)
            }
        }
    }

    private suspend fun handleBleEvent(event: BleEvent) {
        if (event is BleEvent.ScanResultFound) {
            // Scanning is not tied to a forensic session by default.
            // We intentionally avoid persisting every advertisement to Room to prevent DB spam.
            return
        }

        val sessionId = _currentSessionId.value ?: return
        val deviceIdentifier = currentDeviceIdentifier ?: "UNKNOWN"

        when (event) {
            is BleEvent.ConnectionStateChanged -> {
                packetLogDao.insert(
                    PacketLogEntity(
                        sessionId = sessionId,
                        deviceIdentifier = deviceIdentifier,
                        timestamp = event.occurredAt,
                        direction = "INTERNAL",
                        eventType = "CONNECTION_STATE",
                        serviceUuid = null,
                        characteristicUuid = null,
                        descriptorUuid = null,
                        payloadHex = null,
                        payloadSize = null,
                        payloadAscii = null,
                        gattStatus = null,
                        writeType = null,
                        mtuAtTime = null,
                        errorMessage = event.state.toString(),
                    )
                )

                if (event.state is ConnectionState.Disconnected) {
                    // Mark session end when the OS notifies disconnect.
                    val endedAt = System.currentTimeMillis()
                    val last = sessionDao.getLastSession()
                    val toUpdate = last?.takeIf { it.id == sessionId }
                    if (toUpdate != null) {
                        sessionDao.update(
                            toUpdate.copy(
                                disconnectedAt = endedAt,
                            )
                        )
                    }
                    _currentSessionId.value = null
                    currentDeviceIdentifier = null
                }
            }

            is BleEvent.ServicesDiscovered -> {
                packetLogDao.insert(
                    PacketLogEntity(
                        sessionId = sessionId,
                        deviceIdentifier = deviceIdentifier,
                        timestamp = event.occurredAt,
                        direction = "INTERNAL",
                        eventType = "SERVICES_DISCOVERED",
                        gattStatus = event.status,
                    )
                )
            }

            is BleEvent.MtuChanged -> {
                packetLogDao.insert(
                    PacketLogEntity(
                        sessionId = sessionId,
                        deviceIdentifier = deviceIdentifier,
                        timestamp = event.occurredAt,
                        direction = "INTERNAL",
                        eventType = "MTU_CHANGED",
                        gattStatus = event.status,
                        mtuAtTime = event.mtuSize,
                    )
                )
            }

            is BleEvent.CharacteristicRead -> {
                packetLogDao.insert(
                    PacketLogEntity(
                        sessionId = sessionId,
                        deviceIdentifier = deviceIdentifier,
                        timestamp = event.occurredAt,
                        direction = "RX",
                        eventType = "RX_READ",
                        serviceUuid = event.serviceUuid?.toString(),
                        characteristicUuid = event.characteristicUuid.toString(),
                        descriptorUuid = null,
                        payloadHex = event.value.toHexString(),
                        payloadSize = event.value.size,
                        payloadAscii = event.value.toPrintableAscii(),
                        gattStatus = event.status,
                        writeType = null,
                        mtuAtTime = mtuSize.value,
                        errorMessage = null,
                    )
                )

                pendingReadHex.remove(event.characteristicUuid)?.let { deferred ->
                    if (!deferred.isCompleted) deferred.complete(event.value.toHexString())
                }
            }

            is BleEvent.CharacteristicWrite -> {
                packetLogDao.insert(
                    PacketLogEntity(
                        sessionId = sessionId,
                        deviceIdentifier = deviceIdentifier,
                        timestamp = event.occurredAt,
                        direction = "TX",
                        eventType = "TX_WRITE_RESULT",
                        serviceUuid = event.serviceUuid?.toString(),
                        characteristicUuid = event.characteristicUuid.toString(),
                        descriptorUuid = null,
                        payloadHex = event.value?.toHexString(),
                        payloadSize = event.value?.size,
                        payloadAscii = event.value?.toPrintableAscii(),
                        gattStatus = event.status,
                        writeType = event.writeType,
                        mtuAtTime = mtuSize.value,
                        errorMessage = if (event.status == BluetoothGatt.GATT_SUCCESS) null else "GATT write status=${
                            event.status
                        }",
                    )
                )
            }

            is BleEvent.CharacteristicChanged -> {
                val type = if (event.indication) "RX_INDICATION" else "RX_NOTIFICATION"
                packetLogDao.insert(
                    PacketLogEntity(
                        sessionId = sessionId,
                        deviceIdentifier = deviceIdentifier,
                        timestamp = event.occurredAt,
                        direction = "RX",
                        eventType = type,
                        serviceUuid = event.serviceUuid?.toString(),
                        characteristicUuid = event.characteristicUuid.toString(),
                        descriptorUuid = null,
                        payloadHex = event.value.toHexString(),
                        payloadSize = event.value.size,
                        payloadAscii = event.value.toPrintableAscii(),
                        gattStatus = null,
                        writeType = null,
                        mtuAtTime = mtuSize.value,
                        errorMessage = null,
                    )
                )
            }

            is BleEvent.DescriptorRead -> {
                packetLogDao.insert(
                    PacketLogEntity(
                        sessionId = sessionId,
                        deviceIdentifier = deviceIdentifier,
                        timestamp = event.occurredAt,
                        direction = "INTERNAL",
                        eventType = "DESCRIPTOR_READ",
                        serviceUuid = event.serviceUuid?.toString(),
                        characteristicUuid = event.characteristicUuid.toString(),
                        descriptorUuid = event.descriptorUuid.toString(),
                        payloadHex = event.value?.toHexString(),
                        payloadSize = event.value?.size,
                        payloadAscii = event.value?.toPrintableAscii(),
                        gattStatus = event.status,
                        writeType = null,
                        mtuAtTime = null,
                        errorMessage = null,
                    )
                )
            }

            is BleEvent.DescriptorWrite -> {
                val cccdChanged = event.descriptorUuid == Constants.CCCD_UUID
                val eventType = if (cccdChanged) "CCCD_CHANGED" else "DESCRIPTOR_WRITE"
                packetLogDao.insert(
                    PacketLogEntity(
                        sessionId = sessionId,
                        deviceIdentifier = deviceIdentifier,
                        timestamp = event.occurredAt,
                        direction = "INTERNAL",
                        eventType = eventType,
                        serviceUuid = event.serviceUuid?.toString(),
                        characteristicUuid = event.characteristicUuid.toString(),
                        descriptorUuid = event.descriptorUuid.toString(),
                        payloadHex = event.value?.toHexString(),
                        payloadSize = event.value?.size,
                        payloadAscii = event.value?.toPrintableAscii(),
                        gattStatus = event.status,
                        writeType = null,
                        mtuAtTime = null,
                        errorMessage = null,
                    )
                )
            }

            is BleEvent.OperationFailed -> {
                packetLogDao.insert(
                    PacketLogEntity(
                        sessionId = sessionId,
                        deviceIdentifier = deviceIdentifier,
                        timestamp = event.occurredAt,
                        direction = "INTERNAL",
                        eventType = "OPERATION_FAILED",
                        serviceUuid = null,
                        characteristicUuid = null,
                        descriptorUuid = null,
                        payloadHex = null,
                        payloadSize = null,
                        payloadAscii = null,
                        gattStatus = null,
                        writeType = null,
                        mtuAtTime = mtuSize.value,
                        errorMessage = event.message,
                    )
                )
            }
            else -> {} 
        }
    }

    fun startScan() = bleManager.startScan()
    fun stopScan() = bleManager.stopScan()

    suspend fun connect(address: String) {
        // Ensure any previous session is ended (best-effort). We primarily rely on DISCONNECTED callbacks.
        if (_currentSessionId.value != null) {
            try {
                bleManager.disconnect()
            } catch (_: Exception) {
                // ignore; we'll rely on callback ordering
            }
        }

        val now = System.currentTimeMillis()
        val selected = selectedDevice.value
        val session = SessionEntity(
            deviceName = selected?.name,
            macAddress = address,
            connectedAt = now,
            disconnectedAt = null,
            sessionName = null,
            tags = null,
            noteText = "",
            appVersion = null,
            androidVersion = null,
            mtuAtConnect = mtuSize.value,
        )
        _currentSessionId.value = sessionDao.insert(session)
        currentDeviceIdentifier = address
        bleManager.connect(address)
    }

    suspend fun disconnect() {
        bleManager.disconnect()
    }

    fun discoverServices() = bleManager.discoverServices()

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

    fun enableNotifications(charUuid: UUID) {
        bleManager.enableNotifications(charUuid)
    }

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

    fun writeCharacteristic(serviceUuid: UUID, charUuid: UUID, data: ByteArray, writeType: Int) {
        val sessionId = _currentSessionId.value
        val deviceIdentifier = currentDeviceIdentifier ?: "UNKNOWN"
        val hexData = data.toHexString()
        val asciiPreview = data.toPrintableAscii()

        if (sessionId != null) {
            scope.launch {
                packetLogDao.insert(
                    PacketLogEntity(
                        sessionId = sessionId,
                        deviceIdentifier = deviceIdentifier,
                        timestamp = System.currentTimeMillis(),
                        direction = "TX",
                        eventType = "TX_WRITE_ATTEMPT",
                        serviceUuid = serviceUuid.toString(),
                        characteristicUuid = charUuid.toString(),
                        descriptorUuid = null,
                        payloadHex = hexData,
                        payloadSize = data.size,
                        payloadAscii = asciiPreview,
                        gattStatus = null,
                        writeType = writeType,
                        mtuAtTime = mtuSize.value,
                        errorMessage = null,
                    )
                )
            }
        }
        bleManager.writeCharacteristic(serviceUuid, charUuid, data, writeType)
    }

    fun writeCharacteristic(charUuid: UUID, hexData: String, writeType: Int) {
        // This path is used by the diagnostic workflow. We must resolve the actual service at runtime.
        val data = hexData.hexToByteArray()
        val sessionId = _currentSessionId.value
        val deviceIdentifier = currentDeviceIdentifier ?: "UNKNOWN"
        if (data.isNotEmpty() && sessionId != null) {
            // Runtime-resolve the actual service for evidence correctness.
            val serviceUuid = bleManager.resolveServiceUuidForCharacteristic(charUuid)

            scope.launch {
                packetLogDao.insert(
                    PacketLogEntity(
                        sessionId = sessionId,
                        deviceIdentifier = deviceIdentifier,
                        timestamp = System.currentTimeMillis(),
                        direction = "TX",
                        eventType = "TX_WRITE_ATTEMPT",
                        serviceUuid = serviceUuid?.toString(),
                        characteristicUuid = charUuid.toString(),
                        descriptorUuid = null,
                        payloadHex = hexData,
                        payloadSize = data.size,
                        payloadAscii = data.toPrintableAscii(),
                        gattStatus = null,
                        writeType = writeType,
                        mtuAtTime = mtuSize.value,
                        errorMessage = null,
                    )
                )
            }
        }
        bleManager.writeCharacteristic(charUuid, data, writeType)
    }

    fun getLogs(): Flow<List<PacketLogEntity>> = packetLogDao.getAllLogs()
    fun getLogsForSession(sessionId: Long): Flow<List<PacketLogEntity>> = packetLogDao.getLogsBySession(sessionId)
    fun getAllSessions(): Flow<List<SessionEntity>> = sessionDao.getAllSessionsFlow()
    suspend fun clearLogs() = packetLogDao.deleteAll()
    suspend fun clearSessions() = sessionDao.deleteAll()
    suspend fun deleteLogsForSession(sessionId: Long) = packetLogDao.deleteBySession(sessionId)
    suspend fun deleteSession(sessionId: Long) = sessionDao.deleteById(sessionId)
}
