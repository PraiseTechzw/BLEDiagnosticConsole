package com.praisetechzw.meterprobe.util

import android.bluetooth.BluetoothGattCharacteristic
import java.util.UUID
import java.util.Locale

object GattUtils {
    // NUS/UART Service and Characteristics
    val UART_SERVICE_UUID: UUID = UUID.fromString("6e40fc00-b5a3-f393-e0a9-e50e24dcca9e")
    val UART_RX_CHAR_UUID: UUID = UUID.fromString("6e40fc21-b5a3-f393-e0a9-e50e24dcca9e") // NOTIFY/READ
    val UART_TX_CHAR_UUID: UUID = UUID.fromString("6e40fc20-b5a3-f393-e0a9-e50e24dcca9e") // WRITE

    fun isReadable(properties: Int): Boolean = (properties and BluetoothGattCharacteristic.PROPERTY_READ) != 0
    fun isWritable(properties: Int): Boolean = (properties and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0
    fun isWritableNoResponse(properties: Int): Boolean = (properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
    fun isNotifiable(properties: Int): Boolean = (properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0
    fun isIndicatable(properties: Int): Boolean = (properties and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0

    fun isAnyWritable(properties: Int): Boolean = isWritable(properties) || isWritableNoResponse(properties)

    fun getServiceName(uuid: UUID): String? = when (uuid.toString().toLowerCase(Locale.US)) {
        "00001800-0000-1000-8000-00805f9b34fb" -> "Generic Access"
        "00001801-0000-1000-8000-00805f9b34fb" -> "Generic Attribute"
        "0000180a-0000-1000-8000-00805f9b34fb" -> "Device Information"
        UART_SERVICE_UUID.toString().toLowerCase(Locale.US) -> "Nordic UART (NUS)"
        else -> null
    }

    fun getCharacteristicName(uuid: UUID): String? = when (uuid.toString().toLowerCase(Locale.US)) {
        "00002a00-0000-1000-8000-00805f9b34fb" -> "Device Name"
        "00002a01-0000-1000-8000-00805f9b34fb" -> "Appearance"
        "00002a24-0000-1000-8000-00805f9b34fb" -> "Model Number String"
        "00002a29-0000-1000-8000-00805f9b34fb" -> "Manufacturer Name String"
        UART_RX_CHAR_UUID.toString().toLowerCase(Locale.US) -> "NUS RX"
        UART_TX_CHAR_UUID.toString().toLowerCase(Locale.US) -> "NUS TX"
        else -> null
    }
}
