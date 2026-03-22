package com.praisetechzw.meterprobe.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deviceName: String,
    val macAddress: String,
    val connectedAt: Long,
    val disconnectedAt: Long? = null,
    val noteText: String = ""
)
