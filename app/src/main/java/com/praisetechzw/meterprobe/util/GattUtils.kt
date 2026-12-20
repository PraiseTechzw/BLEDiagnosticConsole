package com.praisetechzw.meterprobe.util

import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.UUID

object GattUtils {
    // NUS/UART Service and Characteristics
    val UART_SERVICE_UUID: UUID = UUID.fromString("6e40fc00-b5a3-f393-e0a9-e50e24dcca9e")
    val UART_RX_CHAR_UUID: UUID = UUID.fromString("6e40fc21-b5a3-f393-e0a9-e50e24dcca9e")
    val UART_TX_CHAR_UUID: UUID = UUID.fromString("6e40fc20-b5a3-f393-e0a9-e50e24dcca9e")

    // Standard Nordic NUS (alternative official UUID)
    val NORDIC_NUS_UUID: UUID = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e")

    // Key MeterProbe proprietary prefixes for Snapshot highlight
    val KEY_METER_PREFIXES = mapOf(
        "5f78df94" to "Status Byte",
        "64b4e8b5" to "Value A",
        "42c3dfdd" to "Value B",
        "b7de1eea" to "Value C"
    )

    private val STANDARD_SERVICES = mapOf(
        "1800" to "Generic Access",
        "1801" to "Generic Attribute",
        "1802" to "Immediate Alert",
        "1803" to "Link Loss",
        "1804" to "Tx Power",
        "1805" to "Current Time",
        "1808" to "Glucose",
        "1809" to "Health Thermometer",
        "180a" to "Device Information",
        "180d" to "Heart Rate",
        "180f" to "Battery Service",
        "1810" to "Blood Pressure",
        "1812" to "Human Interface Device",
        "1814" to "Running Speed & Cadence",
        "1816" to "Cycling Speed & Cadence",
        "181a" to "Environmental Sensing",
        "181c" to "User Data",
        "181d" to "Weight Scale",
        "1826" to "Fitness Machine",
        "fe59" to "Nordic DFU Service",
        "fee0" to "Vendor Telemetry Service",
        "ffe0" to "HM-10 Serial (BLE UART)"
    )

    private val STANDARD_CHARACTERISTICS = mapOf(
        "2a00" to "Device Name",
        "2a01" to "Appearance",
        "2a04" to "Peripheral Preferred Params",
        "2a05" to "Service Changed",
        "2a06" to "Alert Level",
        "2a07" to "Tx Power Level",
        "2a19" to "Battery Level",
        "2a23" to "System ID",
        "2a24" to "Model Number",
        "2a25" to "Serial Number",
        "2a26" to "Firmware Revision",
        "2a27" to "Hardware Revision",
        "2a28" to "Software Revision",
        "2a29" to "Manufacturer Name",
        "2a2b" to "Current Time",
        "2a37" to "Heart Rate Measurement",
        "2a38" to "Body Sensor Location",
        "2a6e" to "Temperature",
        "2a6f" to "Humidity",
        "2aa6" to "Central Address Resolution",
        "2b29" to "Client Supported Features",
        "2b2a" to "Database Hash",
        "ffe1" to "HM-10 Serial RX/TX"
    )

    private val STANDARD_DESCRIPTORS = mapOf(
        "2900" to "Characteristic Extended Properties",
        "2901" to "Characteristic User Description",
        "2902" to "Client Characteristic Config (CCCD)",
        "2903" to "Server Characteristic Config",
        "2904" to "Presentation Format",
        "2905" to "Aggregate Format",
        "2906" to "Valid Range"
    )

    fun isReadable(properties: Int): Boolean = (properties and BluetoothGattCharacteristic.PROPERTY_READ) != 0
    fun isWritable(properties: Int): Boolean = (properties and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0
    fun isWritableNoResponse(properties: Int): Boolean = (properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
    fun isSignedWritable(properties: Int): Boolean = (properties and BluetoothGattCharacteristic.PROPERTY_SIGNED_WRITE) != 0
    fun isNotifiable(properties: Int): Boolean = (properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0
    fun isIndicatable(properties: Int): Boolean = (properties and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0

    fun isAnyWritable(properties: Int): Boolean = isWritable(properties) || isWritableNoResponse(properties) || isSignedWritable(properties)

    fun shortUuid(uuid: UUID): String {
        val str = uuid.toString().lowercase(Locale.US)
        return if (str.endsWith("-0000-1000-8000-00805f9b34fb") && str.startsWith("0000")) {
            str.substring(4, 8).uppercase(Locale.US)
        } else {
            str.take(8).uppercase(Locale.US)
        }
    }

    fun getServiceName(uuid: UUID): String? {
        val full = uuid.toString().lowercase(Locale.US)
        return when {
            full == UART_SERVICE_UUID.toString().lowercase(Locale.US) -> "Nordic UART (NUS)"
            full == NORDIC_NUS_UUID.toString().lowercase(Locale.US) -> "Nordic UART Service"
            full.endsWith("-0000-1000-8000-00805f9b34fb") && full.startsWith("0000") ->
                STANDARD_SERVICES[full.substring(4, 8)]
            else -> null
        }
    }

    fun getCharacteristicName(uuid: UUID): String? {
        val full = uuid.toString().lowercase(Locale.US)
        val prefix = full.take(8)
        KEY_METER_PREFIXES[prefix]?.let { return "Meter $it" }
        return when {
            full == UART_RX_CHAR_UUID.toString().lowercase(Locale.US) -> "NUS RX (Notify)"
            full == UART_TX_CHAR_UUID.toString().lowercase(Locale.US) -> "NUS TX (Write)"
            full.endsWith("-0000-1000-8000-00805f9b34fb") && full.startsWith("0000") ->
                STANDARD_CHARACTERISTICS[full.substring(4, 8)]
            else -> null
        }
    }

    fun getDescriptorName(uuid: UUID): String {
        val full = uuid.toString().lowercase(Locale.US)
        return if (full.endsWith("-0000-1000-8000-00805f9b34fb") && full.startsWith("0000")) {
            STANDARD_DESCRIPTORS[full.substring(4, 8)] ?: "Descriptor 0x${full.substring(4, 8).uppercase(Locale.US)}"
        } else {
            "Custom Descriptor"
        }
    }

    fun isKnownMeterChar(uuid: UUID): Boolean {
        return KEY_METER_PREFIXES.containsKey(uuid.toString().lowercase(Locale.US).take(8))
    }

    fun gattStatusName(status: Int): String = when (status) {
        BluetoothGatt.GATT_SUCCESS -> "SUCCESS (0)"
        BluetoothGatt.GATT_READ_NOT_PERMITTED -> "READ_NOT_PERMITTED (2)"
        BluetoothGatt.GATT_WRITE_NOT_PERMITTED -> "WRITE_NOT_PERMITTED (3)"
        BluetoothGatt.GATT_INSUFFICIENT_AUTHENTICATION -> "INSUFFICIENT_AUTH (5)"
        BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED -> "NOT_SUPPORTED (6)"
        BluetoothGatt.GATT_INVALID_OFFSET -> "INVALID_OFFSET (7)"
        8 -> "CONN_TIMEOUT (8)"
        BluetoothGatt.GATT_INSUFFICIENT_ENCRYPTION -> "INSUFFICIENT_ENCRYPT (15)"
        19 -> "PEER_TERMINATED (19)"
        22 -> "LOCAL_TERMINATED (22)"
        34 -> "LMP_RESPONSE_TIMEOUT (34)"
        62 -> "CONN_FAILED_ESTABLISH (62)"
        133 -> "GATT_ERROR_133 (Busy/Collision)"
        BluetoothGatt.GATT_FAILURE -> "GATT_FAILURE (257)"
        else -> "GATT_STATUS ($status)"
    }

    fun decodeSmartSummary(uuid: UUID, bytes: ByteArray): String? {
        if (bytes.isEmpty()) return "Empty (0 B)"
        val short = shortUuid(uuid).lowercase(Locale.US)
        return when (short) {
            "2a19" -> "${bytes[0].toInt() and 0xFF}% Battery"
            "2a00", "2a24", "2a25", "2a26", "2a27", "2a28", "2a29" ->
                String(bytes, Charsets.UTF_8).trim { it <= ' ' || it == '\u0000' }
            "2a07" -> "${bytes[0].toInt()} dBm"
            "2a6e" -> if (bytes.size >= 2) {
                val raw = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).short
                String.format(Locale.US, "%.2f °C", raw / 100f)
            } else null
            "2a6f" -> if (bytes.size >= 2) {
                val raw = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).short.toInt() and 0xFFFF
                String.format(Locale.US, "%.2f %% RH", raw / 100f)
            } else null
            "2902" -> if (bytes.size >= 2) {
                when {
                    bytes[0].toInt() == 1 -> "Notifications ENABLED"
                    bytes[0].toInt() == 2 -> "Indications ENABLED"
                    else -> "Disabled (0x0000)"
                }
            } else null
            else -> null
        }
    }

    fun manufacturerName(id: Int?): String? = when (id) {
        0x004C -> "Apple"
        0x0006 -> "Microsoft"
        0x00E0 -> "Google"
        0x0075 -> "Samsung"
        0x0059 -> "Nordic Semi"
        0x000A -> "Qualcomm"
        0x000D -> "Texas Instruments"
        0x0057 -> "Harman"
        0x0131 -> "Cypress/Infineon"
        0x02E5 -> "Espressif"
        0x0157 -> "Anhui Huami"
        0x038F -> "Xiaomi"
        else -> id?.let { "Mfr 0x${it.toString(16).uppercase(Locale.US).padStart(4, '0')}" }
    }
}
