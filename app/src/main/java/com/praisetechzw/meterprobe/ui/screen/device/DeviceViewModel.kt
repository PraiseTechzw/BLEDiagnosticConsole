package com.praisetechzw.meterprobe.ui.screen.device

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.praisetechzw.meterprobe.data.model.BleDevice
import com.praisetechzw.meterprobe.data.model.ConnectionState
import com.praisetechzw.meterprobe.data.model.PhyInfo
import com.praisetechzw.meterprobe.repository.BleRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class DeviceUiState(
    val device: BleDevice? = null,
    val fallbackName: String = "BLE Device",
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val mtu: Int = 23,
    val remoteRssi: Int? = null,
    val phyInfo: PhyInfo? = null,
    val bondState: Int = BluetoothDevice.BOND_NONE,
    val connectionPriority: Int = BluetoothGatt.CONNECTION_PRIORITY_BALANCED,
    val serviceCount: Int = 0,
    val charCount: Int = 0,
    val autoReconnect: Boolean = false,
    val isPollingRssi: Boolean = false,
    val activeSessionId: Long? = null
)

class DeviceViewModel(
    private val address: String,
    private val repository: BleRepository
) : ViewModel() {

    private val _isPollingRssi = MutableStateFlow(false)
    private var rssiPollJob: Job? = null
    private var autoConnectAttempted = false

    val uiState: StateFlow<DeviceUiState> = combine(
        combine(
            repository.connectionState,
            repository.mtuSize,
            repository.remoteRssi,
            repository.phyInfo,
            repository.bondState
        ) { conn, mtu, rssi, phy, bond -> HwA(conn, mtu, rssi, phy, bond) },
        combine(
            repository.connectionPriority,
            repository.discoveredGattServices,
            repository.preferences.autoReconnect,
            _isPollingRssi,
            repository.currentSessionIdFlow
        ) { prio, services, autoRec, poll, sid -> HwB(prio, services.size, services.sumOf { it.characteristics.size }, autoRec, poll, sid) },
        repository.scanResults.map { list -> list.find { it.address == address } },
        repository.selectedDevice
    ) { a, b, found, selected ->
        DeviceUiState(
            device = found,
            fallbackName = found?.name ?: selected?.name ?: "BLE Device",
            connectionState = a.conn,
            mtu = a.mtu,
            remoteRssi = a.rssi ?: found?.rssi,
            phyInfo = a.phy,
            bondState = a.bond,
            connectionPriority = b.prio,
            serviceCount = b.svcCount,
            charCount = b.charCount,
            autoReconnect = b.autoRec,
            isPollingRssi = b.poll,
            activeSessionId = b.sid
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DeviceUiState())

    fun connectIfNeeded() {
        if (!autoConnectAttempted && repository.connectionState.value is ConnectionState.Disconnected) {
            autoConnectAttempted = true
            connect()
        }
    }

    fun connect() {
        viewModelScope.launch { repository.connectBle(address) }
    }

    fun disconnect() {
        stopRssiPolling()
        viewModelScope.launch { repository.disconnect() }
    }

    fun toggleAutoReconnect(enabled: Boolean) {
        repository.setAutoReconnect(enabled)
    }

    fun requestMtu(mtu: Int) {
        repository.requestMtu(mtu)
    }

    fun readRssiOnce() {
        repository.readRemoteRssi()
    }

    fun toggleRssiPolling() {
        if (_isPollingRssi.value) stopRssiPolling() else startRssiPolling()
    }

    private fun startRssiPolling() {
        rssiPollJob?.cancel()
        _isPollingRssi.value = true
        rssiPollJob = viewModelScope.launch {
            while (isActive && repository.connectionState.value is ConnectionState.Ready) {
                repository.readRemoteRssi()
                delay(2000L)
            }
            _isPollingRssi.value = false
        }
    }

    private fun stopRssiPolling() {
        rssiPollJob?.cancel()
        rssiPollJob = null
        _isPollingRssi.value = false
    }

    fun setPreferredPhy(txPhy: Int, rxPhy: Int) {
        repository.setPreferredPhy(txPhy, rxPhy)
        repository.readPhy()
    }

    fun readPhy() = repository.readPhy()

    fun setConnectionPriority(priority: Int) {
        repository.requestConnectionPriority(priority)
    }

    fun refreshGattCache() {
        repository.refreshGattCache()
    }

    fun rediscoverServices() {
        repository.discoverBleServices()
    }

    fun createBond() {
        repository.createBond(address)
    }

    override fun onCleared() {
        super.onCleared()
        stopRssiPolling()
    }

    private data class HwA(
        val conn: ConnectionState,
        val mtu: Int,
        val rssi: Int?,
        val phy: PhyInfo?,
        val bond: Int
    )

    private data class HwB(
        val prio: Int,
        val svcCount: Int,
        val charCount: Int,
        val autoRec: Boolean,
        val poll: Boolean,
        val sid: Long?
    )

    class Factory(private val address: String, private val repository: BleRepository) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            @Suppress("UNCHECKED_CAST")
            return DeviceViewModel(address, repository) as T
        }
    }
}
