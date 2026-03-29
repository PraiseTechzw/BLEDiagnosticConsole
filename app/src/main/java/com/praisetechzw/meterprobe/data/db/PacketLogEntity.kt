package com.praisetechzw.meterprobe.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "packet_logs")
data class PacketLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long, // Mandatory link to a session
    val deviceIdentifier: String, // Mandatory MAC or name
    val timestamp: Long,
    val direction: String, // "TX" (Client to Server), "RX" (Server to Client), or "INTERNAL" (Events/Errors)
    val eventType: String, // TX_WRITE, RX_READ, RX_NOTIFY, RX_INDICATE, SERVICES_DISCOVERED, MTU_CHANGED, DISCONNECT, etc.
    val serviceUuid: String? = null,
    val characteristicUuid: String? = null,
    val descriptorUuid: String? = null,
    val payloadHex: String? = "",
    val payloadSize: Int? = 0,
    val payloadAscii: String? = "",
    val gattStatus: Int? = null,
    val writeType: Int? = null,
    val mtuAtTime: Int? = null,
    val errorMessage: String? = null,
)
