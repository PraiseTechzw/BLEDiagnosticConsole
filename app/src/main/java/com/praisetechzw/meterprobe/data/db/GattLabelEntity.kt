package com.praisetechzw.meterprobe.data.db

import androidx.room.*
import java.util.*

/**
 * Custom annotation/label for a GATT characteristic.
 * Labels are scoped to a [DeviceProfileEntity] but can be "global" if profileId is null.
 */
@Entity(
    tableName = "gatt_labels",
    indices = [Index(value = ["profileId", "characteristicUuid"], unique = true)]
)
data class GattLabelEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long?, // Null means global label (e.g. standard GATT labels)
    val characteristicUuid: String,
    val label: String,
    val description: String? = null,
    val colorHex: String? = null,
    val addedAt: Long = System.currentTimeMillis()
)
