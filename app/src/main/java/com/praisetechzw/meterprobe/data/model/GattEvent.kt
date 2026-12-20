package com.praisetechzw.meterprobe.data.model

import java.util.UUID

/**
 * Authoritative BLE event stream emitted by [com.praisetechzw.meterprobe.ble.BleManager].
 */
sealed class BleEvent(open val occurredAt: Long) {
    data class ScanResultFound(
        val deviceName: String,
        val address: String,
        val rssi: Int,
        val isConnectable: Boolean,
        val advertisedServiceUuids: List<UUID>?,
        val rawAdvertisementHex: String?,
        override val occurredAt: Long,
    ) : BleEvent(occurredAt)

    data class ConnectionStateChanged(
        val state: ConnectionState,
        override val occurredAt: Long,
    ) : BleEvent(occurredAt)

    data class ServicesDiscovered(
        val status: Int,
        override val occurredAt: Long,
    ) : BleEvent(occurredAt)

    data class MtuChanged(
        val mtuSize: Int,
        val status: Int,
        override val occurredAt: Long,
    ) : BleEvent(occurredAt)

    data class PhyChanged(
        val txPhy: Int,
        val rxPhy: Int,
        val status: Int,
        override val occurredAt: Long,
    ) : BleEvent(occurredAt)

    data class RssiRead(
        val rssi: Int,
        val status: Int,
        override val occurredAt: Long,
    ) : BleEvent(occurredAt)

    data class BondStateChanged(
        val address: String,
        val bondState: Int,
        override val occurredAt: Long,
    ) : BleEvent(occurredAt)

    data class CharacteristicRead(
        val serviceUuid: UUID?,
        val characteristicUuid: UUID,
        val value: ByteArray,
        val status: Int,
        override val occurredAt: Long,
    ) : BleEvent(occurredAt)

    data class CharacteristicWrite(
        val serviceUuid: UUID?,
        val characteristicUuid: UUID,
        val value: ByteArray? = null,
        val status: Int,
        val writeType: Int,
        override val occurredAt: Long,
    ) : BleEvent(occurredAt)

    data class CharacteristicChanged(
        val serviceUuid: UUID?,
        val characteristicUuid: UUID,
        val value: ByteArray,
        val indication: Boolean,
        override val occurredAt: Long,
    ) : BleEvent(occurredAt)

    data class DescriptorRead(
        val serviceUuid: UUID?,
        val characteristicUuid: UUID,
        val descriptorUuid: UUID,
        val value: ByteArray?,
        val status: Int,
        override val occurredAt: Long,
    ) : BleEvent(occurredAt)

    data class DescriptorWrite(
        val serviceUuid: UUID?,
        val characteristicUuid: UUID,
        val descriptorUuid: UUID,
        val value: ByteArray?,
        val status: Int,
        override val occurredAt: Long,
    ) : BleEvent(occurredAt)

    data class OperationFailed(
        val message: String,
        override val occurredAt: Long,
    ) : BleEvent(occurredAt)

    data class ProtocolSuggestion(
        val serviceUuid: UUID,
        val suggestionType: SuggestionType,
        val confidence: Float,
        val description: String,
        override val occurredAt: Long,
    ) : BleEvent(occurredAt)

    enum class SuggestionType {
        POTENTIAL_STREAM,
        KNOWN_SERVICE_NUS,
        KNOWN_SERVICE_OTA,
        FIRMWARE_SPECIFIC_HELPER
    }
}
