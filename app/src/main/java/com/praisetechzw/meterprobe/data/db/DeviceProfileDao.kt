package com.praisetechzw.meterprobe.data.db

import androidx.room.*
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for device profiles and characteristic labels.
 * Enables the "Profile / Annotation Layer" by persisting custom names for GATT services/characteristics.
 */
@Dao
interface DeviceProfileDao {
    // --- Profile Operations ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfile(profile: DeviceProfileEntity): Long

    @Query("SELECT * FROM device_profiles WHERE deviceAddress = :address OR name = :model LIMIT 1")
    suspend fun getProfileForDevice(address: String, model: String?): DeviceProfileEntity?

    @Query("SELECT * FROM device_profiles")
    fun getAllProfilesFlow(): Flow<List<DeviceProfileEntity>>

    // --- Label Operations ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLabel(label: GattLabelEntity)

    @Update
    suspend fun updateLabel(label: GattLabelEntity)

    @Delete
    suspend fun deleteLabel(label: GattLabelEntity)

    @Query("SELECT * FROM gatt_labels WHERE profileId = :profileId OR profileId IS NULL")
    fun getLabelsForProfile(profileId: Long?): Flow<List<GattLabelEntity>>

    @Query("SELECT * FROM gatt_labels WHERE characteristicUuid = :uuid LIMIT 1")
    suspend fun getLabelByUuid(uuid: String): GattLabelEntity?
}
