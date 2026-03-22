package com.praisetechzw.meterprobe.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "packet_logs")
data class PacketLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val direction: String, // "TX" (Client to Server) or "RX" (Server to Client)
    val characteristicUuid: String,
    val serviceUuid: String,
    val payloadHex: String,
    val payloadAscii: String,
    val gattStatus: Int
)
