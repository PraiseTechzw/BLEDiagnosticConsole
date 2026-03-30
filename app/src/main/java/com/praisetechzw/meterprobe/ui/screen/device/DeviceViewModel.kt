package com.praisetechzw.meterprobe.ui.screen.device

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.praisetechzw.meterprobe.data.model.BleDevice
import com.praisetechzw.meterprobe.data.model.ConnectionState
import com.praisetechzw.meterprobe.repository.BleRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class DeviceUiState(
    val device: BleDevice? = null,
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val mtu: Int = 23,
    val autoReconnect: Boolean = false
)

class DeviceViewModel(
    private val address: String,
    private val repository: BleRepository
) : ViewModel() {

    private val _autoReconnect = MutableStateFlow(false)

    val uiState: StateFlow<DeviceUiState> = combine(
        _autoReconnect,
        repository.connectionState,
        repository.mtuSize,
        repository.scanResults.map { list -> list.find { it.address == address } }
    ) { autoRec: Boolean, connState: com.praisetechzw.meterprobe.data.model.ConnectionState, mtu: Int, foundDevice: com.praisetechzw.meterprobe.data.model.BleDevice? ->
        DeviceUiState(
            device = foundDevice,
            connectionState = connState,
            mtu = mtu,
            autoReconnect = autoRec
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DeviceUiState())

    fun connect() {
        viewModelScope.launch {
            repository.connectBle(address)
        }
    }

    fun disconnect() {
        viewModelScope.launch {
            repository.disconnect()
        }
    }

    fun toggleAutoReconnect() {
        _autoReconnect.value = !_autoReconnect.value
        // Pass to manager
        // repository.bleManager.autoReconnect = _autoReconnect.value
    }

    class Factory(private val address: String, private val repository: BleRepository) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            @Suppress("UNCHECKED_CAST")
            return DeviceViewModel(address, repository) as T
        }
    }
}
