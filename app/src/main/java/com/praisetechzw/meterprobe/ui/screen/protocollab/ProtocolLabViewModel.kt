package com.praisetechzw.meterprobe.ui.screen.protocollab

import android.bluetooth.BluetoothGattCharacteristic
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.praisetechzw.meterprobe.data.db.FavoriteProtocolEntity
import com.praisetechzw.meterprobe.data.db.PacketLogEntity
import com.praisetechzw.meterprobe.data.model.BleEvent
import com.praisetechzw.meterprobe.data.model.DiscoveredGattService
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.util.GattUtils
import com.praisetechzw.meterprobe.util.HexUtils.hexToByteArray
import com.praisetechzw.meterprobe.util.HexUtils.isValidHex
import com.praisetechzw.meterprobe.util.HexUtils.toHexString
import com.praisetechzw.meterprobe.util.HexUtils.toPrintableAscii
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID

data class LabInteraction(
    val id: String = UUID.randomUUID().toString(),
    val write: PacketLogEntity,
    val responses: List<PacketLogEntity> = emptyList(),
    val isPending: Boolean = false,
    val writeType: Int = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
)

data class ProtocolLabUiState(
    val services: List<DiscoveredGattService> = emptyList(),
    val selectedService: String? = null,
    val selectedCharacteristic: String? = null,
    val payloadInput: String = "",
    val payloadType: PayloadType = PayloadType.HEX,
    val writeType: Int = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT,
    val interactions: List<LabInteraction> = emptyList(),
    val favorites: List<FavoriteProtocolEntity> = emptyList(),
    val isExpertMode: Boolean = false,
    val isInputValid: Boolean = true,
    val showConfirmation: Boolean = false,
    val commandHistory: List<PacketLogEntity> = emptyList(),
    val isUartMode: Boolean = false,
    val suggestions: List<BleEvent.ProtocolSuggestion> = emptyList()
)

enum class PayloadType { HEX, ASCII, BYTES }

class ProtocolLabViewModel(private val repository: BleRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(ProtocolLabUiState())
    val uiState = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.enrichedGattServices.collect { services ->
                val isUart = services.any { it.isNUS }
                _uiState.update { state ->
                    val autoSvc = state.selectedService ?: services.firstOrNull { it.isNUS }?.uuid?.toString()
                        ?: services.firstOrNull { s -> s.characteristics.any { it.canWrite() } }?.uuid?.toString()
                    val autoChar = state.selectedCharacteristic ?: services
                        .firstOrNull { it.uuid.toString() == autoSvc }
                        ?.characteristics?.firstOrNull { it.canWrite() }?.uuid?.toString()
                    state.copy(
                        services = services,
                        isUartMode = isUart,
                        selectedService = autoSvc,
                        selectedCharacteristic = autoChar
                    )
                }
            }
        }

        viewModelScope.launch {
            repository.getFavoriteProtocols().collect { favs ->
                _uiState.update { it.copy(favorites = favs) }
            }
        }

        viewModelScope.launch {
            repository.bleEvents.collect { event ->
                when (event) {
                    is BleEvent.CharacteristicChanged -> correlateNotification(event)
                    is BleEvent.ProtocolSuggestion -> {
                        _uiState.update { state ->
                            if (state.suggestions.any { it.serviceUuid == event.serviceUuid }) state
                            else state.copy(suggestions = state.suggestions + event)
                        }
                    }
                    else -> {}
                }
            }
        }
    }

    fun selectService(uuid: String?) {
        val firstWritable = _uiState.value.services
            .firstOrNull { it.uuid.toString() == uuid }
            ?.characteristics?.firstOrNull { it.canWrite() }?.uuid?.toString()
        _uiState.update { it.copy(selectedService = uuid, selectedCharacteristic = firstWritable) }
    }

    fun selectCharacteristic(uuid: String?) {
        _uiState.update { it.copy(selectedCharacteristic = uuid) }
    }

    fun updatePayload(input: String) {
        val valid = when (_uiState.value.payloadType) {
            PayloadType.HEX -> input.isValidHex()
            PayloadType.ASCII -> true
            PayloadType.BYTES -> input.isBlank() || input.split(",").all { tok ->
                val v = tok.trim().toIntOrNull()
                v != null && v in 0..255
            }
        }
        _uiState.update { it.copy(payloadInput = input, isInputValid = valid) }
    }

    fun setPayloadType(type: PayloadType) {
        _uiState.update { it.copy(payloadType = type) }
        updatePayload(_uiState.value.payloadInput)
    }

    fun setWriteType(type: Int) {
        _uiState.update { it.copy(writeType = type) }
    }

    fun toggleExpertMode() {
        _uiState.update { it.copy(isExpertMode = !it.isExpertMode) }
    }

    fun clearInteractions() {
        _uiState.update { it.copy(interactions = emptyList()) }
    }

    fun dismissSuggestion(serviceUuid: UUID) {
        _uiState.update { s -> s.copy(suggestions = s.suggestions.filterNot { it.serviceUuid == serviceUuid }) }
    }

    fun requestSend() {
        val state = _uiState.value
        if (!state.isInputValid || state.payloadInput.isBlank() || state.selectedCharacteristic == null) return
        if (state.isExpertMode) confirmSend()
        else _uiState.update { it.copy(showConfirmation = true) }
    }

    fun dismissConfirmation() {
        _uiState.update { it.copy(showConfirmation = false) }
    }

    fun confirmSend() {
        val state = _uiState.value
        val service = state.selectedService ?: return
        val characteristic = state.selectedCharacteristic ?: return
        val payload = when (state.payloadType) {
            PayloadType.HEX -> state.payloadInput.hexToByteArray()
            PayloadType.ASCII -> state.payloadInput.toByteArray(Charsets.UTF_8)
            PayloadType.BYTES -> state.payloadInput.split(",")
                .mapNotNull { it.trim().toIntOrNull()?.toByte() }.toByteArray()
        }
        if (payload.isEmpty()) return
        executeRawSend(service, characteristic, payload, state.writeType)
    }

    private fun executeRawSend(service: String, characteristic: String, payload: ByteArray, writeType: Int) {
        viewModelScope.launch {
            _uiState.update { it.copy(showConfirmation = false) }
            val writeEntity = PacketLogEntity(
                sessionId = repository.currentSessionIdFlow.value ?: 0L,
                deviceAddress = repository.selectedDevice.value?.address ?: "LAB",
                transportType = "BLE",
                timestamp = System.currentTimeMillis(),
                direction = "TX",
                eventType = "WRITE",
                serviceUuid = service,
                characteristicUuid = characteristic,
                payloadHex = payload.toHexString(),
                payloadTextPreview = payload.toPrintableAscii(),
                payloadSize = payload.size
            )

            val interaction = LabInteraction(write = writeEntity, isPending = true, writeType = writeType)
            _uiState.update {
                it.copy(
                    interactions = it.interactions + interaction,
                    commandHistory = (listOf(writeEntity) + it.commandHistory.filterNot { h -> h.payloadHex == writeEntity.payloadHex }).take(10)
                )
            }

            repository.writeCharacteristic(UUID.fromString(service), UUID.fromString(characteristic), payload, writeType)

            delay(5000)
            _uiState.update { s ->
                s.copy(interactions = s.interactions.map {
                    if (it.id == interaction.id) it.copy(isPending = false) else it
                })
            }
        }
    }

    fun replayInteraction(interaction: LabInteraction) {
        val service = interaction.write.serviceUuid ?: return
        val ch = interaction.write.characteristicUuid ?: return
        val payload = interaction.write.payloadHex?.hexToByteArray() ?: return
        executeRawSend(service, ch, payload, interaction.writeType)
    }

    private fun correlateNotification(event: BleEvent.CharacteristicChanged) {
        val lastPending = _uiState.value.interactions.findLast { it.isPending } ?: return
        val responseEntity = PacketLogEntity(
            sessionId = repository.currentSessionIdFlow.value ?: 0L,
            deviceAddress = repository.selectedDevice.value?.address ?: "LAB",
            transportType = "BLE",
            timestamp = event.occurredAt,
            direction = "RX",
            eventType = if (event.indication) "INDICATION" else "NOTIFICATION",
            serviceUuid = event.serviceUuid?.toString(),
            characteristicUuid = event.characteristicUuid.toString(),
            payloadHex = event.value.toHexString(),
            payloadTextPreview = GattUtils.decodeSmartSummary(event.characteristicUuid, event.value)
                ?: event.value.toPrintableAscii(),
            payloadSize = event.value.size
        )

        _uiState.update { s ->
            s.copy(interactions = s.interactions.map {
                if (it.id == lastPending.id) it.copy(responses = it.responses + responseEntity) else it
            })
        }
    }

    fun saveToFavorites(name: String) {
        val state = _uiState.value
        val svc = state.selectedService ?: return
        val ch = state.selectedCharacteristic ?: return
        if (name.isBlank() || state.payloadInput.isBlank()) return
        viewModelScope.launch {
            repository.saveFavoriteProtocol(
                FavoriteProtocolEntity(
                    name = name.trim(),
                    serviceUuid = svc,
                    characteristicUuid = ch,
                    payloadHex = state.payloadInput,
                    writeType = state.writeType
                )
            )
        }
    }

    fun deleteFavorite(favorite: FavoriteProtocolEntity) {
        viewModelScope.launch {
            repository.deleteFavoriteProtocol(favorite)
        }
    }

    fun loadFavorite(favorite: FavoriteProtocolEntity) {
        _uiState.update {
            it.copy(
                selectedService = favorite.serviceUuid,
                selectedCharacteristic = favorite.characteristicUuid,
                payloadInput = favorite.payloadHex,
                writeType = favorite.writeType,
                payloadType = PayloadType.HEX,
                isInputValid = favorite.payloadHex.isValidHex()
            )
        }
    }

    class Factory(private val repository: BleRepository) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            @Suppress("UNCHECKED_CAST")
            return ProtocolLabViewModel(repository) as T
        }
    }
}
