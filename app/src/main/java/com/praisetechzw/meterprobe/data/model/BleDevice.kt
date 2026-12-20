package com.praisetechzw.meterprobe.data.model

import android.bluetooth.BluetoothDevice
import java.util.UUID

data class BleDevice(
    val name: String,
    val address: String,
    val rssi: Int,
    val lastSeenMs: Long,
    val isConnectable: Boolean = false,
    val advertisedServiceUuids: List<UUID>? = null,
    val rawAdvertisementHex: String? = null,
    val txPowerLevel: Int? = null,
    val manufacturerId: Int? = null,
    val manufacturerDataHex: String? = null,
    val primaryPhy: Int? = null,
    val bondState: Int = BluetoothDevice.BOND_NONE,
    val advertisingSid: Int? = null
)

data class ClassicDeviceInfo(
    val name: String,
    val address: String,
    val rssi: Int? = null,
    val isBonded: Boolean = false,
    val deviceClass: String = "Unknown",
    val uuidCount: Int = 0
)

data class PhyInfo(
    val txPhy: Int = 1,
    val rxPhy: Int = 1,
    val status: Int = 0
) {
    fun phyLabel(phy: Int): String = when (phy) {
        1 -> "1M"
        2 -> "2M"
        3 -> "CODED"
        else -> "PHY($phy)"
    }
    val txLabel: String get() = phyLabel(txPhy)
    val rxLabel: String get() = phyLabel(rxPhy)
}
