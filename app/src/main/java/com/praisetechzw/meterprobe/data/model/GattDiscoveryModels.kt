package com.praisetechzw.meterprobe.data.model

import java.util.UUID
import android.bluetooth.BluetoothGattCharacteristic

data class DiscoveredGattService(
    val uuid: UUID,
    val name: String? = null,
    val characteristics: List<DiscoveredGattCharacteristic>,
    val isNUS: Boolean = false,
)

data class DiscoveredGattCharacteristic(
    val uuid: UUID,
    val properties: Int,
    val descriptors: List<DiscoveredGattDescriptor>,
    val name: String? = null,
    val label: String? = null,
    val isNUS: Boolean = false,
) {
    fun isReadable(): Boolean = (properties and BluetoothGattCharacteristic.PROPERTY_READ) != 0
    fun isWritable(): Boolean = (properties and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0
    fun isWritableNoResponse(): Boolean = (properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
    fun isNotifiable(): Boolean = (properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0
    fun isIndicatable(): Boolean = (properties and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0
    
    fun canWrite(): Boolean = isWritable() || isWritableNoResponse()
    fun canSubscribe(): Boolean = isNotifiable() || isIndicatable()
}

data class DiscoveredGattDescriptor(
    val uuid: UUID,
    val valueHex: String? = null,
    val name: String? = null,
)

