package com.praisetechzw.meterprobe.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PacketLogDao {
    @Insert
    suspend fun insert(log: PacketLogEntity)

    @Query("SELECT * FROM packet_logs ORDER BY timestamp DESC")
    fun getAllLogs(): Flow<List<PacketLogEntity>>

    @Query("SELECT * FROM packet_logs WHERE direction = :direction ORDER BY timestamp DESC")
    fun getLogsByDirection(direction: String): Flow<List<PacketLogEntity>>

    @Query("SELECT * FROM packet_logs WHERE characteristicUuid = :uuid ORDER BY timestamp DESC")
    fun getLogsByUuid(uuid: String): Flow<List<PacketLogEntity>>

    @Query("DELETE FROM packet_logs")
    suspend fun deleteAll()
}
