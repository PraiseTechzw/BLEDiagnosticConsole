package com.praisetechzw.meterprobe.data.model

import java.util.UUID

data class DiscoveredGattService(
    val uuid: UUID,
    val name: String? = null,
    val characteristics: List<DiscoveredGattCharacteristic>,
)

data class DiscoveredGattCharacteristic(
    val uuid: UUID,
    val properties: Int,
    val descriptors: List<DiscoveredGattDescriptor>,
)

data class DiscoveredGattDescriptor(
    val uuid: UUID,
    val valueHex: String? = null,
)

