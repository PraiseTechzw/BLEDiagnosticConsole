package com.praisetechzw.meterprobe.data.db

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "device_profiles")
data class DeviceProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val deviceAddress: String? = null, // Optional limit to specific device
    val protocolNotes: String? = null,
    val txCharacteristicUuid: String? = null, // Mapping suggestions
    val rxCharacteristicUuid: String? = null,
    val classicServiceUuid: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)
