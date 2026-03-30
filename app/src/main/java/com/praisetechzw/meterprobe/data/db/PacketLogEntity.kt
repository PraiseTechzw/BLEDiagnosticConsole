package com.praisetechzw.meterprobe.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "packet_logs")
data class PacketLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val deviceAddress: String,
    val transportType: String, // "BLE" or "CLASSIC"
    val direction: String, // "TX", "RX", or "INTERNAL"
    val eventType: String,
    val timestamp: Long,
    val serviceUuid: String? = null,
    val characteristicUuid: String? = null,
    val descriptorUuid: String? = null,
    val classicServiceUuid: String? = null,
    val payloadHex: String? = null,
    val payloadTextPreview: String? = null,
    val payloadSize: Int? = 0,
    val status: Int? = null, // GATT status or RFCOMM status
    val errorMessage: String? = null
)
