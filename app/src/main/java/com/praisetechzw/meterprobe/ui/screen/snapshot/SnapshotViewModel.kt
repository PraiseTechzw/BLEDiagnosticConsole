package com.praisetechzw.meterprobe.ui.screen.snapshot

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.praisetechzw.meterprobe.data.model.GattEvent
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.util.Constants
import com.praisetechzw.meterprobe.util.HexUtils.toHexString
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID

data class SnapshotEntry(
    val label: String,
    val uuid: UUID,
    val hexValue: String? = null,
    val lastReadTimestamp: Long? = null
)

data class SnapshotUiState(
    val entries: List<SnapshotEntry> = emptyList(),
    val isReading: Boolean = false
)

class SnapshotViewModel(private val repository: BleRepository) : ViewModel() {

    private val _entries = MutableStateFlow(listOf(
        SnapshotEntry("Status Byte", Constants.CHAR_5F78),
        SnapshotEntry("Value A", Constants.CHAR_64B4),
        SnapshotEntry("Value B", Constants.CHAR_42C3),
        SnapshotEntry("Value C", Constants.CHAR_B7DE)
    ))

    private val _isReading = MutableStateFlow(false)

    val uiState: StateFlow<SnapshotUiState> = combine(_entries, _isReading) { entries, reading ->
        SnapshotUiState(entries = entries, isReading = reading)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SnapshotUiState())

    init {
        viewModelScope.launch {
            repository.gattEvents.collect { event ->
                if (event is GattEvent.ReadResult) {
                    updateEntry(event.uuid, event.data.toHexString())
                }
            }
        }
    }

    private fun updateEntry(uuid: UUID, hex: String) {
        _entries.value = _entries.value.map { entry ->
            if (entry.uuid == uuid) entry.copy(hexValue = hex, lastReadTimestamp = System.currentTimeMillis())
            else entry
        }
    }

    fun readAll() {
        viewModelScope.launch {
            _isReading.value = true
            val targetService = Constants.SERVICE_FEF5
            _entries.value.forEach { entry ->
                repository.readCharacteristic(targetService, entry.uuid)
                delay(200) // Sequential read with 200ms delay as requested
            }
            _isReading.value = false
        }
    }

    class Factory(private val repository: BleRepository) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            @Suppress("UNCHECKED_CAST")
            return SnapshotViewModel(repository) as T
        }
    }
}
