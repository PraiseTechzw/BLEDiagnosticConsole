package com.praisetechzw.meterprobe.data.model

data class BleDevice(
    val name: String,
    val address: String,
    val rssi: Int,
    val lastSeenMs: Long,
    val isTargetDevice: Boolean = false
)
