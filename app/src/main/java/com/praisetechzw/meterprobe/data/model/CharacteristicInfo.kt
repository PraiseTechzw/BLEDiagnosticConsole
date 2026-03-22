package com.praisetechzw.meterprobe.data.model

import java.util.UUID

data class CharacteristicInfo(
    val uuid: UUID,
    val serviceUuid: UUID,
    val properties: Int,
    val lastReadHex: String? = null,
    val lastReadTimestamp: Long? = null
)
