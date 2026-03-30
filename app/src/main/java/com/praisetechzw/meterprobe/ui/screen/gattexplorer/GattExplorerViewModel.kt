package com.praisetechzw.meterprobe.ui.screen.gattexplorer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.praisetechzw.meterprobe.data.model.CharacteristicInfo
import com.praisetechzw.meterprobe.data.model.DescriptorInfo
import com.praisetechzw.meterprobe.data.model.BleEvent
import com.praisetechzw.meterprobe.repository.BleRepository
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
        // Bind runtime-discovered services to the UI.
        viewModelScope.launch {
            repository.discoveredGattServices.collect { discovered ->
                _services.value = discovered.map { service ->
                    ServiceInfo(
                        uuid = service.uuid,
                        name = service.name ?: service.uuid.toString(),
                        characteristics = service.characteristics.map { c ->
                            CharacteristicInfo(
                                uuid = c.uuid,
                                serviceUuid = service.uuid,
                                properties = c.properties,
                                descriptors = c.descriptors.map { d ->
                                    DescriptorInfo(
                                        uuid = d.uuid,
                                        lastValueHex = d.valueHex,
                                        lastUpdatedTimestamp = null
                                    )
                                },
                                lastReadHex = null,
                                lastReadTimestamp = null,
                            )
                        }
                    )
                }
            }
        }

        // Collect GATT events to update characteristic values in real-time.
        viewModelScope.launch {
            repository.bleEvents.collect { event ->
                handleGattEvent(event)
            }
        }
    }

    private fun handleGattEvent(event: BleEvent) {
        when (event) {
            is BleEvent.CharacteristicRead -> updateCharValue(event.characteristicUuid, event.value.toHexString())
            is BleEvent.CharacteristicChanged -> updateCharValue(event.characteristicUuid, event.value.toHexString())
            is BleEvent.DescriptorRead -> updateDescriptorValue(
                characteristicUuid = event.characteristicUuid,
                descriptorUuid = event.descriptorUuid,
                value = event.value
            )
            is BleEvent.DescriptorWrite -> updateDescriptorValue(
                characteristicUuid = event.characteristicUuid,
                descriptorUuid = event.descriptorUuid,
                value = event.value
            )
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

    private fun updateDescriptorValue(characteristicUuid: UUID, descriptorUuid: UUID, value: ByteArray?) {
        val hex = value?.toHexString()
        val now = System.currentTimeMillis()
        _services.value = _services.value.map { service ->
            service.copy(characteristics = service.characteristics.map { char ->
                if (char.uuid != characteristicUuid) return@map char
                char.copy(
                    descriptors = char.descriptors.map { desc ->
                        if (desc.uuid != descriptorUuid) desc
                        else desc.copy(lastValueHex = hex, lastUpdatedTimestamp = now)
                    }
                )
            })
        }
    }

    fun read(serviceUuid: UUID, charUuid: UUID) {
        viewModelScope.launch {
            repository.readCharacteristic(serviceUuid, charUuid)
        }
    }

    fun readDescriptor(serviceUuid: UUID, charUuid: UUID, descriptorUuid: UUID) {
        repository.readDescriptor(serviceUuid, charUuid, descriptorUuid)
    }

    fun toggleNotifications(serviceUuid: UUID, charUuid: UUID, enabled: Boolean) {
        if (enabled) repository.enableNotifications(serviceUuid, charUuid)
        else repository.disableNotifications(serviceUuid, charUuid)
    }

    fun enableIndications(serviceUuid: UUID, charUuid: UUID) {
        repository.enableIndications(serviceUuid, charUuid)
    }

    fun disableCccd(serviceUuid: UUID, charUuid: UUID) {
        repository.disableNotifications(serviceUuid, charUuid)
    }

    class Factory(private val repository: BleRepository) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            @Suppress("UNCHECKED_CAST")
            return GattExplorerViewModel(repository) as T
        }
    }
}
