package com.praisetechzw.meterprobe.ui.screen.console

import android.bluetooth.BluetoothGattCharacteristic
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.praisetechzw.meterprobe.data.model.BleEvent
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.util.GattUtils
import com.praisetechzw.meterprobe.util.HexUtils.hexToByteArray
import com.praisetechzw.meterprobe.util.HexUtils.isValidHex
import com.praisetechzw.meterprobe.util.HexUtils.toHexString
import com.praisetechzw.meterprobe.util.HexUtils.toPrintableAscii
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID

data class ConsoleEntry(
    val direction: String,
    val hex: String,
    val text: String,
    val timestamp: Long
)

data class ConsoleUiState(
    val selectedUuid: String = "",
    val serviceUuid: String = "",
    val input: String = "",
    val asciiMode: Boolean = false,
    val isInputValid: Boolean = true,
    val writeType: Int = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT,
    val showConfirmDialog: Boolean = false,
    val liveFeed: List<ConsoleEntry> = emptyList()
)

class ConsoleViewModel(
    private val initialUuid: String,
    private val initialService: String,
    private val repository: BleRepository
) : ViewModel() {

    private val _state = MutableStateFlow(ConsoleUiState(selectedUuid = initialUuid, serviceUuid = initialService))
    val uiState: StateFlow<ConsoleUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repository.bleEvents.collect { event ->
                val target = initialUuid.lowercase()
                when (event) {
                    is BleEvent.CharacteristicRead -> if (event.characteristicUuid.toString().lowercase() == target) {
                        appendEntry("RX", event.value, event.occurredAt, event.characteristicUuid)
                    }
                    is BleEvent.CharacteristicChanged -> if (event.characteristicUuid.toString().lowercase() == target) {
                        appendEntry(if (event.indication) "IND" else "NTF", event.value, event.occurredAt, event.characteristicUuid)
                    }
                    is BleEvent.CharacteristicWrite -> if (event.characteristicUuid.toString().lowercase() == target) {
                        val statusText = GattUtils.gattStatusName(event.status)
                        _state.update {
                            it.copy(
                                liveFeed = listOf(
                                    ConsoleEntry("ACK", event.value?.toHexString() ?: "--", statusText, event.occurredAt)
                                ) + it.liveFeed.take(49)
                            )
                        }
                    }
                    else -> {}
                }
            }
        }
    }

    private fun appendEntry(dir: String, bytes: ByteArray, ts: Long, uuid: UUID) {
        val text = GattUtils.decodeSmartSummary(uuid, bytes) ?: bytes.toPrintableAscii()
        _state.update {
            it.copy(liveFeed = listOf(ConsoleEntry(dir, bytes.toHexString(), text, ts)) + it.liveFeed.take(49))
        }
    }

    fun updateInput(value: String) {
        val ascii = _state.value.asciiMode
        val cleaned = if (ascii) value else value.filter { it.isDigit() || it.lowercaseChar() in 'a'..'f' || it == ' ' }
        _state.update {
            it.copy(
                input = cleaned,
                isInputValid = if (ascii) true else cleaned.isValidHex()
            )
        }
    }

    fun setAsciiMode(enabled: Boolean) {
        _state.update {
            it.copy(
                asciiMode = enabled,
                isInputValid = if (enabled) true else it.input.isValidHex()
            )
        }
    }

    fun setWriteType(type: Int) = _state.update { it.copy(writeType = type) }
    fun requestSend() {
        val s = _state.value
        if (s.isInputValid && s.input.isNotEmpty()) _state.update { it.copy(showConfirmDialog = true) }
    }
    fun dismissConfirm() = _state.update { it.copy(showConfirmDialog = false) }
    fun clearFeed() = _state.update { it.copy(liveFeed = emptyList()) }

    fun confirmSend() {
        val s = _state.value
        _state.update { it.copy(showConfirmDialog = false) }
        val data = if (s.asciiMode) s.input.toByteArray(Charsets.UTF_8) else s.input.hexToByteArray()
        if (data.isNotEmpty() && initialUuid.isNotEmpty() && initialService.isNotEmpty()) {
            val cUuid = runCatching { UUID.fromString(initialUuid) }.getOrNull() ?: return
            val sUuid = runCatching { UUID.fromString(initialService) }.getOrNull() ?: return
            repository.writeCharacteristic(sUuid, cUuid, data, s.writeType)
            appendEntry("TX", data, System.currentTimeMillis(), cUuid)
        }
    }

    class Factory(private val uuid: String, private val service: String, private val repository: BleRepository) :
        ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            @Suppress("UNCHECKED_CAST")
            return ConsoleViewModel(uuid, service, repository) as T
        }
    }
}
