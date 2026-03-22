package com.praisetechzw.meterprobe.ui.screen.scan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.praisetechzw.meterprobe.data.model.BleDevice
import com.praisetechzw.meterprobe.repository.BleRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class ScanUiState(
    val isScanning: Boolean = false,
    val devices: List<BleDevice> = emptyList()
)

class ScanViewModel(private val repository: BleRepository) : ViewModel() {
    private val _isScanning = MutableStateFlow(false)

    val uiState: StateFlow<ScanUiState> = combine(
        _isScanning,
        repository.scanResults
    ) { scanning, deviceList ->
        ScanUiState(isScanning = scanning, devices = deviceList)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ScanUiState())

    fun toggleScan() {
        if (_isScanning.value) {
            repository.stopScan()
            _isScanning.value = false
        } else {
            repository.startScan()
            _isScanning.value = true
        }
    }

    override fun onCleared() {
        super.onCleared()
        repository.stopScan()
    }

    class Factory(private val repository: BleRepository) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            @Suppress("UNCHECKED_CAST")
            return ScanViewModel(repository) as T
        }
    }
}
