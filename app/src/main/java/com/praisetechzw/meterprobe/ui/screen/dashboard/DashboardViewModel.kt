package com.praisetechzw.meterprobe.ui.screen.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.praisetechzw.meterprobe.data.model.ConnectionState
import com.praisetechzw.meterprobe.data.model.PhyInfo
import com.praisetechzw.meterprobe.repository.BleRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class DashboardUiState(
    val sessionCount: Int = 0,
    val favoriteCount: Int = 0,
    val totalLogCount: Int = 0,
    val bondedCount: Int = 0,
    val isBluetoothEnabled: Boolean = false,
    val isScanning: Boolean = false,
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val activeDeviceName: String? = null,
    val activeDeviceAddress: String? = null,
    val mtu: Int = 23,
    val remoteRssi: Int? = null,
    val phyInfo: PhyInfo? = null,
    val serviceCount: Int = 0,
    val lastDeviceName: String? = null,
    val lastDeviceAddress: String? = null
)

class DashboardViewModel(private val repository: BleRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val countsFlow = combine(
                repository.getAllSessions(),
                repository.getFavoriteProtocols(),
                repository.getLogs()
            ) { sessions, favorites, logs ->
                Triple(sessions, favorites.size, logs.size)
            }

            val hwFlow = combine(
                repository.isBluetoothEnabled,
                repository.isScanning,
                repository.connectionState,
                repository.selectedDevice,
                repository.mtuSize
            ) { btOn, scanning, conn, selected, mtu ->
                HwSnapshot(btOn, scanning, conn, selected?.name, selected?.address, mtu)
            }

            combine(
                countsFlow,
                hwFlow,
                repository.remoteRssi,
                repository.phyInfo,
                repository.discoveredGattServices
            ) { (sessions, favCount, logCount), hw, rssi, phy, services ->
                val bonded = try { repository.getBondedDevices().size } catch (_: Exception) { 0 }
                DashboardUiState(
                    sessionCount = sessions.size,
                    favoriteCount = favCount,
                    totalLogCount = logCount,
                    bondedCount = bonded,
                    isBluetoothEnabled = hw.btOn,
                    isScanning = hw.scanning,
                    connectionState = hw.conn,
                    activeDeviceName = hw.deviceName,
                    activeDeviceAddress = hw.deviceAddress,
                    mtu = hw.mtu,
                    remoteRssi = rssi,
                    phyInfo = phy,
                    serviceCount = services.size,
                    lastDeviceName = sessions.firstOrNull()?.deviceName,
                    lastDeviceAddress = sessions.firstOrNull()?.macAddress
                )
            }.collect { _uiState.value = it }
        }
    }

    fun refreshAdapterState() {
        repository.refreshAdapterState()
    }

    private data class HwSnapshot(
        val btOn: Boolean,
        val scanning: Boolean,
        val conn: ConnectionState,
        val deviceName: String?,
        val deviceAddress: String?,
        val mtu: Int
    )

    class Factory(private val repository: BleRepository) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            @Suppress("UNCHECKED_CAST")
            return DashboardViewModel(repository) as T
        }
    }
}
