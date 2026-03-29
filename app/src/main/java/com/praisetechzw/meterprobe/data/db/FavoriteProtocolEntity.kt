package com.praisetechzw.meterprobe.data.db

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "protocol_favorites")
data class FavoriteProtocolEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val serviceUuid: String,
    val characteristicUuid: String,
    val payloadHex: String,
    val payloadAscii: String? = null,
    val writeType: Int,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface FavoriteProtocolDao {
    @Query("SELECT * FROM protocol_favorites ORDER BY name ASC")
    fun getAll(): Flow<List<FavoriteProtocolEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(favorite: FavoriteProtocolEntity)

    @Delete
    suspend fun delete(favorite: FavoriteProtocolEntity)
}
