package com.praisetechzw.meterprobe.ui.screen.console

import android.bluetooth.BluetoothGattCharacteristic
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.util.HexUtils.hexToByteArray
import com.praisetechzw.meterprobe.util.HexUtils.isValidHex
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.util.UUID

data class ConsoleUiState(
    val selectedUuid: String = "",
    val serviceUuid: String = "",
    val hexInput: String = "",
    val isHexValid: Boolean = true,
    val writeType: Int = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT,
    val showConfirmDialog: Boolean = false
)

class ConsoleViewModel(
    private val initialUuid: String,
    private val initialService: String,
    private val repository: BleRepository
) : ViewModel() {

    private val _hexInput = MutableStateFlow("")
    private val _writeType = MutableStateFlow(BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
    private val _showConfirmDialog = MutableStateFlow(false)

    val uiState: StateFlow<ConsoleUiState> = combine(
        _hexInput,
        _writeType,
        _showConfirmDialog
    ) { hex, wType, confirm ->
        ConsoleUiState(
            selectedUuid = initialUuid,
            serviceUuid = initialService,
            hexInput = hex,
            isHexValid = hex.isValidHex(),
            writeType = wType,
            showConfirmDialog = confirm
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ConsoleUiState())

    fun updateHex(input: String) {
        _hexInput.value = input.filter { it.isDigit() || it.lowercaseChar() in 'a'..'f' || it == ' ' }
    }

    fun setWriteType(type: Int) {
        _writeType.value = type
    }

    fun requestSend() {
        if (_hexInput.value.isValidHex()) {
            _showConfirmDialog.value = true
        }
    }

    fun dismissConfirm() {
        _showConfirmDialog.value = false
    }

    fun confirmSend() {
        _showConfirmDialog.value = false
        val data = _hexInput.value.hexToByteArray()
        if (initialUuid.isNotEmpty() && initialService.isNotEmpty()) {
            repository.writeCharacteristic(
                UUID.fromString(initialService),
                UUID.fromString(initialUuid),
                data,
                _writeType.value
            )
        }
    }

    class Factory(private val uuid: String, private val service: String, private val repository: BleRepository) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            @Suppress("UNCHECKED_CAST")
            return ConsoleViewModel(uuid, service, repository) as T
        }
    }
}
