package com.praisetechzw.meterprobe.ui.screen.scan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.praisetechzw.meterprobe.data.model.BleDevice
import com.praisetechzw.meterprobe.data.model.ClassicDeviceInfo
import com.praisetechzw.meterprobe.repository.BleRepository
import kotlinx.coroutines.flow.*

enum class ScanTab { BLE, CLASSIC }

data class ScanUiState(
    val activeTab: ScanTab = ScanTab.BLE,
    val isBluetoothEnabled: Boolean = false,
    val isScanning: Boolean = false,
    val devices: List<BleDevice> = emptyList(),
    val classicDiscovering: Boolean = false,
    val bondedDevices: List<ClassicDeviceInfo> = emptyList(),
    val discoveredClassicDevices: List<ClassicDeviceInfo> = emptyList()
)

class ScanViewModel(private val repository: BleRepository) : ViewModel() {
    private val _activeTab = MutableStateFlow(ScanTab.BLE)
    private val _bondedDevices = MutableStateFlow<List<ClassicDeviceInfo>>(emptyList())

    val uiState: StateFlow<ScanUiState> = combine(
        _activeTab,
        repository.isBluetoothEnabled,
        repository.isScanning,
        repository.scanResults,
        combine(
            repository.classicIsDiscovering,
            _bondedDevices,
            repository.classicDiscoveredDevices
        ) { disc, bonded, found -> Triple(disc, bonded, found) }
    ) { tab, btOn, scanning, bleDevices, (classicDisc, bonded, foundClassic) ->
        ScanUiState(
            activeTab = tab,
            isBluetoothEnabled = btOn,
            isScanning = scanning,
            devices = bleDevices,
            classicDiscovering = classicDisc,
            bondedDevices = bonded,
            discoveredClassicDevices = foundClassic
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ScanUiState())

    fun selectTab(tab: ScanTab) {
        _activeTab.value = tab
        if (tab == ScanTab.CLASSIC) refreshBondedDevices()
    }

    fun refreshBondedDevices() {
        repository.refreshAdapterState()
        _bondedDevices.value = repository.getBondedDeviceInfos()
    }

    fun toggleBleScan() {
        repository.refreshAdapterState()
        if (repository.isScanning.value) {
            repository.stopScan()
        } else {
            repository.startScan()
        }
    }

    fun clearResults() {
        repository.clearScanResults()
    }

    fun toggleClassicDiscovery() {
        repository.refreshAdapterState()
        refreshBondedDevices()
        if (repository.classicIsDiscovering.value) {
            repository.stopClassicDiscovery()
        } else {
            repository.startClassicDiscovery()
        }
    }

    override fun onCleared() {
        super.onCleared()
        repository.stopScan()
        repository.stopClassicDiscovery()
    }

    class Factory(private val repository: BleRepository) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            @Suppress("UNCHECKED_CAST")
            return ScanViewModel(repository) as T
        }
    }
}
