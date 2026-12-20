package com.praisetechzw.meterprobe.ui.screen.gattexplorer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.praisetechzw.meterprobe.data.model.BleEvent
import com.praisetechzw.meterprobe.data.model.CharacteristicInfo
import com.praisetechzw.meterprobe.data.model.DescriptorInfo
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.util.GattUtils
import com.praisetechzw.meterprobe.util.HexUtils.toHexString
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID

data class EnrichedCharItem(
    val info: CharacteristicInfo,
    val displayName: String,
    val customLabel: String?,
    val isNus: Boolean,
    val isSubscribed: Boolean,
    val lastBytes: ByteArray? = null
)

data class ServiceInfo(
    val uuid: UUID,
    val name: String,
    val isNus: Boolean,
    val characteristics: List<EnrichedCharItem>
)

data class GattExplorerUiState(
    val services: List<ServiceInfo> = emptyList(),
    val activeSubscriptions: Set<UUID> = emptySet(),
    val isLoading: Boolean = false
)

class GattExplorerViewModel(private val repository: BleRepository) : ViewModel() {

    private val latestCharBytes = MutableStateFlow<Map<UUID, ByteArray>>(emptyMap())
    private val latestDescHex = MutableStateFlow<Map<UUID, String>>(emptyMap())

    val uiState: StateFlow<GattExplorerUiState> = combine(
        repository.enrichedGattServices,
        repository.activeSubscriptions,
        latestCharBytes,
        latestDescHex
    ) { discovered, subs, charBytes, descHex ->
        val mapped = discovered.map { svc ->
            ServiceInfo(
                uuid = svc.uuid,
                name = svc.name ?: "Custom Service (${GattUtils.shortUuid(svc.uuid)})",
                isNus = svc.isNUS,
                characteristics = svc.characteristics.map { c ->
                    val raw = charBytes[c.uuid]
                    EnrichedCharItem(
                        info = CharacteristicInfo(
                            uuid = c.uuid,
                            serviceUuid = svc.uuid,
                            properties = c.properties,
                            descriptors = c.descriptors.map { d ->
                                DescriptorInfo(
                                    uuid = d.uuid,
                                    lastValueHex = descHex[d.uuid] ?: d.valueHex,
                                    lastUpdatedTimestamp = null
                                )
                            },
                            lastReadHex = raw?.toHexString(),
                            lastReadTimestamp = if (raw != null) System.currentTimeMillis() else null
                        ),
                        displayName = c.label ?: c.name ?: "Characteristic ${GattUtils.shortUuid(c.uuid)}",
                        customLabel = c.label,
                        isNus = c.isNUS,
                        isSubscribed = c.uuid in subs,
                        lastBytes = raw
                    )
                }
            )
        }
        GattExplorerUiState(services = mapped, activeSubscriptions = subs)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), GattExplorerUiState())

    init {
        viewModelScope.launch {
            repository.bleEvents.collect { event ->
                when (event) {
                    is BleEvent.CharacteristicRead -> {
                        latestCharBytes.update { it + (event.characteristicUuid to event.value) }
                    }
                    is BleEvent.CharacteristicChanged -> {
                        latestCharBytes.update { it + (event.characteristicUuid to event.value) }
                    }
                    is BleEvent.DescriptorRead -> {
                        event.value?.let { v ->
                            latestDescHex.update { it + (event.descriptorUuid to v.toHexString()) }
                        }
                    }
                    is BleEvent.DescriptorWrite -> {
                        event.value?.let { v ->
                            latestDescHex.update { it + (event.descriptorUuid to v.toHexString()) }
                        }
                    }
                    else -> {}
                }
            }
        }
    }

    fun refreshServices() = repository.discoverBleServices()
    fun read(serviceUuid: UUID, charUuid: UUID) = repository.readCharacteristic(serviceUuid, charUuid)
    fun readDescriptor(serviceUuid: UUID, charUuid: UUID, descriptorUuid: UUID) =
        repository.readDescriptor(serviceUuid, charUuid, descriptorUuid)
    fun enableNotifications(serviceUuid: UUID, charUuid: UUID) = repository.enableNotifications(serviceUuid, charUuid)
    fun enableIndications(serviceUuid: UUID, charUuid: UUID) = repository.enableIndications(serviceUuid, charUuid)
    fun disableCccd(serviceUuid: UUID, charUuid: UUID) = repository.disableNotifications(serviceUuid, charUuid)

    fun saveLabel(charUuid: UUID, label: String) {
        viewModelScope.launch {
            repository.updateCharacteristicLabel(charUuid, label)
        }
    }

    class Factory(private val repository: BleRepository) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            @Suppress("UNCHECKED_CAST")
            return GattExplorerViewModel(repository) as T
        }
    }
}
