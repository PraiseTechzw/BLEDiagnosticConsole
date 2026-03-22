package com.praisetechzw.meterprobe.repository

import com.praisetechzw.meterprobe.ble.BleManager
import com.praisetechzw.meterprobe.data.db.PacketLogDao
import com.praisetechzw.meterprobe.data.db.PacketLogEntity
import com.praisetechzw.meterprobe.data.db.SessionDao
import com.praisetechzw.meterprobe.data.db.SessionEntity
import com.praisetechzw.meterprobe.data.model.GattEvent
import com.praisetechzw.meterprobe.util.HexUtils.toHexString
import com.praisetechzw.meterprobe.util.HexUtils.toPrintableAscii
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.util.UUID

class BleRepository(
    private val bleManager: BleManager,
    private val packetLogDao: PacketLogDao,
    private val sessionDao: SessionDao
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var currentSessionId: Long? = null

    val scanResults = bleManager.scanResults
    val connectionState = bleManager.connectionState
    val gattEvents = bleManager.gattEvents
    val mtuSize = bleManager.mtuSize

    init {
        scope.launch {
            gattEvents.collect { event ->
                handleGattEvent(event)
            }
        }
    }

    private suspend fun handleGattEvent(event: GattEvent) {
        when (event) {
            is GattEvent.ReadResult -> logPacket("RX", event.uuid, event.data, event.status)
            is GattEvent.WriteResult -> logPacket("TX", event.uuid, byteArrayOf(), event.status) // Note: actual data should be passed if available
            is GattEvent.NotificationReceived -> logPacket("RX", event.uuid, event.data, 0)
            is GattEvent.ConnectionChanged -> {
                if (event.state is com.praisetechzw.meterprobe.data.model.ConnectionState.Connected) {
                    val lastScan = scanResults.value.firstOrNull { it.address != null } ?: return
                    currentSessionId = sessionDao.insert(
                        SessionEntity(
                            deviceName = lastScan.name,
                            macAddress = lastScan.address,
                            connectedAt = System.currentTimeMillis()
                        )
                    )
                } else if (event.state is com.praisetechzw.meterprobe.data.model.ConnectionState.Disconnected) {
                    currentSessionId?.let { id ->
                        val lastSession = sessionDao.getLastSession()
                        if (lastSession != null && lastSession.id == id) {
                            sessionDao.update(lastSession.copy(disconnectedAt = System.currentTimeMillis()))
                        }
                    }
                    currentSessionId = null
                }
            }
            else -> {}
        }
    }

    private suspend fun logPacket(direction: String, uuid: java.util.UUID, data: ByteArray, status: Int) {
        packetLogDao.insert(
            PacketLogEntity(
                timestamp = System.currentTimeMillis(),
                direction = direction,
                characteristicUuid = uuid.toString(),
                serviceUuid = "unknown", // Potentially pass service UUID from BleManager or keep a map
                payloadHex = data.toHexString(),
                payloadAscii = data.toPrintableAscii(),
                gattStatus = status
            )
        )
    }

    fun startScan() = bleManager.startScan()
    fun stopScan() = bleManager.stopScan()
    fun connect(address: String) = bleManager.connect(address)
    fun disconnect() = bleManager.disconnect()
    fun discoverServices() = bleManager.discoverServices()
    fun readCharacteristic(serviceUuid: UUID, charUuid: UUID) = bleManager.readCharacteristic(serviceUuid, charUuid)
    
    fun writeCharacteristic(serviceUuid: UUID, charUuid: UUID, data: ByteArray, writeType: Int) {
        // Log TX before sending so we have the payload stored
        scope.launch {
            packetLogDao.insert(
                PacketLogEntity(
                    timestamp = System.currentTimeMillis(),
                    direction = "TX",
                    characteristicUuid = charUuid.toString(),
                    serviceUuid = serviceUuid.toString(),
                    payloadHex = data.toHexString(),
                    payloadAscii = data.toPrintableAscii(),
                    gattStatus = 0
                )
            )
        }
        bleManager.writeCharacteristic(serviceUuid, charUuid, data, writeType)
    }

    fun enableNotifications(serviceUuid: UUID, charUuid: UUID) = bleManager.enableNotifications(serviceUuid, charUuid)
    fun enableIndications(serviceUuid: UUID, charUuid: UUID) = bleManager.enableIndications(serviceUuid, charUuid)
    fun disableNotifications(serviceUuid: UUID, charUuid: UUID) = bleManager.disableNotifications(serviceUuid, charUuid)

    fun getLogs(): Flow<List<PacketLogEntity>> = packetLogDao.getAllLogs()
    suspend fun clearLogs() = packetLogDao.deleteAll()
}
