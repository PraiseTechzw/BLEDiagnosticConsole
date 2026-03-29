package com.praisetechzw.meterprobe.data.model

import java.util.UUID

data class DescriptorInfo(
    val uuid: UUID,
    val lastValueHex: String? = null,
    val lastUpdatedTimestamp: Long? = null,
)

data class CharacteristicInfo(
    val uuid: UUID,
    val serviceUuid: UUID,
    val properties: Int,
    val descriptors: List<DescriptorInfo> = emptyList(),
    val lastReadHex: String? = null,
    val lastReadTimestamp: Long? = null
)
