package com.praisetechzw.meterprobe.ui.screen.protocollab

import android.bluetooth.BluetoothGattCharacteristic
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.praisetechzw.meterprobe.data.db.FavoriteProtocolEntity
import com.praisetechzw.meterprobe.data.db.PacketLogEntity
import com.praisetechzw.meterprobe.data.model.BleEvent
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.util.HexUtils.hexToByteArray
import com.praisetechzw.meterprobe.util.HexUtils.toHexString
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.*

data class LabInteraction(
    val id: String = UUID.randomUUID().toString(),
    val write: PacketLogEntity,
    val responses: MutableList<PacketLogEntity> = mutableListOf(),
    val isPending: Boolean = false
)

data class ProtocolLabUiState(
    val services: List<String> = emptyList(),
    val characteristics: Map<String, List<String>> = emptyMap(),
    val selectedService: String? = null,
    val selectedCharacteristic: String? = null,
    val payloadInput: String = "",
    val payloadType: PayloadType = PayloadType.HEX,
    val writeType: Int = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT,
    val interactions: List<LabInteraction> = emptyList(),
    val favorites: List<FavoriteProtocolEntity> = emptyList(),
    val isExpertMode: Boolean = false,
    val isHexValid: Boolean = true,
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
            repository.discoveredGattServices.collect { services ->
                val serviceUuids: List<String> = services.map { it.uuid.toString() }
                val charMap = services.associate { s ->
                    s.uuid.toString() to s.characteristics.map { it.uuid.toString() }
                }
                val isUart = serviceUuids.any { it.contains("6e40fc00-b5a3-f393-e0a9-e50e24dcca9e", ignoreCase = true) }
                _uiState.update { it.copy(
                    services = serviceUuids,
                    characteristics = charMap,
                    isUartMode = isUart
                ) }
            }
        }

        viewModelScope.launch {
            repository.getFavoriteProtocols().collect { favs ->
                _uiState.update { it.copy(favorites = favs) }
            }
        }

        // Listen for notifications and suggestions
        viewModelScope.launch {
            repository.bleEvents.collect { event ->
                when (event) {
                    is BleEvent.CharacteristicChanged -> correlateNotification(event)
                    is BleEvent.ProtocolSuggestion -> {
                        _uiState.update { it.copy(suggestions = it.suggestions + event) }
                    }
                    else -> {}
                }
            }
        }
    }

    fun selectService(uuid: String?) {
        _uiState.update { it.copy(selectedService = uuid, selectedCharacteristic = null) }
    }

    fun selectCharacteristic(uuid: String?) {
        _uiState.update { it.copy(selectedCharacteristic = uuid) }
    }

    fun updatePayload(input: String) {
        val isValid = if (_uiState.value.payloadType == PayloadType.HEX) {
            input.isEmpty() || input.matches(Regex("^[0-9A-Fa-f\\s]*$"))
        } else true
        _uiState.update { it.copy(payloadInput = input, isHexValid = isValid) }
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

    fun requestSend() {
        if (_uiState.value.isExpertMode) {
            confirmSend()
        } else {
            _uiState.update { it.copy(showConfirmation = true) }
        }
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
            PayloadType.ASCII -> state.payloadInput.toByteArray()
            PayloadType.BYTES -> state.payloadInput.split(",").mapNotNull { it.trim().toIntOrNull()?.toByte() }.toByteArray()
        }
        executeRawSend(service, characteristic, payload, state.writeType)
    }

    private fun executeRawSend(service: String, characteristic: String, payload: ByteArray, writeType: Int) {
        viewModelScope.launch {
            _uiState.update { it.copy(showConfirmation = false) }
            
            // Interaction tracking for the terminal
            val writeEntity = PacketLogEntity(
                sessionId = repository.currentSessionIdFlow.value ?: 0,
                deviceIdentifier = "LAB_INJ",
                timestamp = System.currentTimeMillis(),
                direction = "TX",
                eventType = "WRITE",
                serviceUuid = service,
                characteristicUuid = characteristic,
                payloadHex = payload.toHexString(),
                payloadSize = payload.size,
                writeType = writeType
            )

            val interaction = LabInteraction(write = writeEntity, isPending = true)
            _uiState.update { 
                it.copy(
                    interactions = it.interactions + interaction,
                    commandHistory = (listOf(writeEntity) + it.commandHistory).take(10)
                ) 
            }

            repository.writeCharacteristic(UUID.fromString(service), UUID.fromString(characteristic), payload, writeType)
            
            // Interaction stays pending for a few seconds to catch replies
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
        val char = interaction.write.characteristicUuid ?: return
        val payload = interaction.write.payloadHex?.hexToByteArray() ?: return
        executeRawSend(service, char, payload, interaction.write.writeType ?: BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
    }

    private fun correlateNotification(event: BleEvent.CharacteristicChanged) {
        val lastPending = _uiState.value.interactions.findLast { it.isPending } ?: return
        
        val responseEntity = PacketLogEntity(
            sessionId = 0, // Lab view doesn't necessarily care about session consistency for correlation
            deviceIdentifier = "LAB",
            timestamp = event.occurredAt,
            direction = "RX",
            eventType = "NOTIFICATION",
            serviceUuid = event.serviceUuid.toString(),
            characteristicUuid = event.characteristicUuid.toString(),
            payloadHex = event.value.toHexString(),
            payloadSize = event.value.size
        )

        _uiState.update { s ->
            s.copy(interactions = s.interactions.map { 
                if (it.id == lastPending.id) {
                    it.copy(responses = (it.responses + responseEntity).toMutableList())
                } else it
            })
        }
    }

    fun saveToFavorites(name: String) {
        val state = _uiState.value
        viewModelScope.launch {
            repository.saveFavoriteProtocol(
                FavoriteProtocolEntity(
                    name = name,
                    serviceUuid = state.selectedService ?: "",
                    characteristicUuid = state.selectedCharacteristic ?: "",
                    payloadHex = state.payloadInput,
                    writeType = state.writeType
                )
            )
        }
    }

    fun loadFavorite(favorite: FavoriteProtocolEntity) {
        _uiState.update { 
            it.copy(
                selectedService = favorite.serviceUuid,
                selectedCharacteristic = favorite.characteristicUuid,
                payloadInput = favorite.payloadHex,
                writeType = favorite.writeType,
                payloadType = PayloadType.HEX
            )
        }
    }

    suspend fun delay(ms: Long) = kotlinx.coroutines.delay(ms)

    class Factory(private val repository: BleRepository) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            @Suppress("UNCHECKED_CAST")
            return ProtocolLabViewModel(repository) as T
        }
    }
}
