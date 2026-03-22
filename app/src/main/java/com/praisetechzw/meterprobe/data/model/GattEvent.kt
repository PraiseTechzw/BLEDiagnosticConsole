package com.praisetechzw.meterprobe.data.model

import java.util.UUID

sealed class GattEvent {
    data class ReadResult(val uuid: UUID, val data: ByteArray, val status: Int) : GattEvent()
    data class WriteResult(val uuid: UUID, val status: Int) : GattEvent()
    data class NotificationReceived(val uuid: UUID, val data: ByteArray) : GattEvent()
    data class GattError(val status: Int, val message: String) : GattEvent()
    data class ConnectionChanged(val state: ConnectionState) : GattEvent()
    data class ServicesDiscovered(val status: Int) : GattEvent()
    data class MtuChanged(val mtuSize: Int, val status: Int) : GattEvent()
    data class DescriptorWriteResult(val charUuid: UUID, val status: Int) : GattEvent()
}
