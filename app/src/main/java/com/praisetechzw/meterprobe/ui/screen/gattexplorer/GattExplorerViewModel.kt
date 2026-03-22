package com.praisetechzw.meterprobe.ui.screen.gattexplorer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.praisetechzw.meterprobe.data.model.CharacteristicInfo
import com.praisetechzw.meterprobe.data.model.GattEvent
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.util.Constants
import com.praisetechzw.meterprobe.util.HexUtils.toHexString
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID

data class ServiceInfo(
    val uuid: UUID,
    val name: String,
    val characteristics: List<CharacteristicInfo>
)

data class GattExplorerUiState(
    val services: List<ServiceInfo> = emptyList(),
    val isLoading: Boolean = false
)

class GattExplorerViewModel(private val repository: BleRepository) : ViewModel() {

    private val _services = MutableStateFlow<List<ServiceInfo>>(emptyList())
    
    val uiState: StateFlow<GattExplorerUiState> = _services
        .map { GattExplorerUiState(services = it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), GattExplorerUiState())

    init {
        // Collect GATT events to update characteristic values in real-time
        viewModelScope.launch {
            repository.gattEvents.collect { event ->
                handleGattEvent(event)
            }
        }
        discover()
    }

    private fun discover() {
        repository.discoverServices()
        // Here we'd normally get a list of discovered services from the BleManager via repository
        // For this diagnostic tool, we'll construct them from the spec but link to discovery
    }

    private fun handleGattEvent(event: GattEvent) {
        when (event) {
            is GattEvent.ReadResult -> updateCharValue(event.uuid, event.data.toHexString())
            is GattEvent.NotificationReceived -> updateCharValue(event.uuid, event.data.toHexString())
            is GattEvent.ServicesDiscovered -> {
                // In a real implementation we would iterate bluetoothGatt.services
                // For target device we'll show the proprietary ones from spec
                val props1 = listOf(
                    Constants.CHAR_8082, Constants.CHAR_7242, Constants.CHAR_6C53, 
                    Constants.CHAR_9D84, Constants.CHAR_4578, Constants.CHAR_5F78,
                    Constants.CHAR_64B4, Constants.CHAR_42C3, Constants.CHAR_B7DE
                ).map { CharacteristicInfo(it, Constants.SERVICE_FEF5, 0) } // properties would be fetched in real life

                val props2 = listOf(
                    Constants.CHAR_E973, Constants.CHAR_D973_1, Constants.CHAR_D973_2
                ).map { CharacteristicInfo(it, Constants.SERVICE_B973, 0) }

                _services.value = listOf(
                    ServiceInfo(Constants.SERVICE_FEF5, "Proprietary Service 1", props1),
                    ServiceInfo(Constants.SERVICE_B973, "Proprietary Service 2", props2)
                )
            }
            else -> {}
        }
    }

    private fun updateCharValue(uuid: UUID, hex: String) {
        _services.value = _services.value.map { service ->
            service.copy(characteristics = service.characteristics.map { char ->
                if (char.uuid == uuid) char.copy(lastReadHex = hex, lastReadTimestamp = System.currentTimeMillis())
                else char
            })
        }
    }

    fun read(serviceUuid: UUID, charUuid: UUID) {
        repository.readCharacteristic(serviceUuid, charUuid)
    }

    fun toggleNotifications(serviceUuid: UUID, charUuid: UUID, enabled: Boolean) {
        if (enabled) repository.enableNotifications(serviceUuid, charUuid)
        else repository.disableNotifications(serviceUuid, charUuid)
    }

    class Factory(private val repository: BleRepository) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            @Suppress("UNCHECKED_CAST")
            return GattExplorerViewModel(repository) as T
        }
    }
}
