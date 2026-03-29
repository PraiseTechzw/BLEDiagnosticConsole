package com.praisetechzw.meterprobe.util

import java.util.UUID

object Constants {
    // CCCD (Client Characteristic Configuration Descriptor)
    val CCCD_UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    val ENABLE_NOTIFICATION = byteArrayOf(0x01, 0x00)
    val ENABLE_INDICATION = byteArrayOf(0x02, 0x00)
    val DISABLE_NOTIFICATION = byteArrayOf(0x00, 0x00)
}
