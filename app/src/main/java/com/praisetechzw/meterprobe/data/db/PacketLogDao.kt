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

    @Query("SELECT * FROM packet_logs WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    fun getLogsBySession(sessionId: Long): Flow<List<PacketLogEntity>>

    @Query("SELECT * FROM packet_logs WHERE sessionId = :sessionId AND direction = :direction ORDER BY timestamp ASC")
    fun getLogsBySessionAndDirection(sessionId: Long, direction: String): Flow<List<PacketLogEntity>>

    @Query("SELECT * FROM packet_logs WHERE sessionId = :sessionId AND characteristicUuid = :uuid ORDER BY timestamp ASC")
    fun getLogsBySessionAndUuid(sessionId: Long, uuid: String): Flow<List<PacketLogEntity>>

    @Query("SELECT DISTINCT serviceUuid FROM packet_logs WHERE sessionId = :sessionId AND serviceUuid IS NOT NULL")
    suspend fun getDistinctServiceUuids(sessionId: Long): List<String>

    @Query("DELETE FROM packet_logs")
    suspend fun deleteAll()

    @Query("DELETE FROM packet_logs WHERE sessionId = :sessionId")
    suspend fun deleteBySession(sessionId: Long)
}
