package com.praisetechzw.meterprobe.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deviceName: String? = null,
    val macAddress: String? = null,
    val connectedAt: Long,
    val disconnectedAt: Long? = null,
    val sessionName: String? = null,
    val tags: String? = null,
    val noteText: String = "",
    val appVersion: String? = null,
    val androidVersion: String? = null,
    val mtuAtConnect: Int? = null,
    val deviceIdentifier: String?,
)
