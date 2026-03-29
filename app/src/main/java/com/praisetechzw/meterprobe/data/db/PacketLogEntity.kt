package com.praisetechzw.meterprobe.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "packet_logs")
data class PacketLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long? = null,
    val deviceIdentifier: String? = null,
    val timestamp: Long,
    val direction: String, // "TX" (Client to Server) or "RX" (Server to Client) or "INTERNAL"
    val eventType: String, // e.g. TX_WRITE_ATTEMPT, RX_NOTIFICATION, SERVICE_DISCOVERED, MTU_CHANGED, etc.
    val serviceUuid: String? = null,
    val characteristicUuid: String? = null,
    val descriptorUuid: String? = null,
    val payloadHex: String? = null,
    val payloadSize: Int? = null,
    val payloadAscii: String? = null,
    val gattStatus: Int? = null,
    val writeType: Int? = null,
    val mtuAtTime: Int? = null,
    val errorMessage: String? = null,
)
