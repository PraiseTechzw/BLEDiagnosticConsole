package com.praisetechzw.meterprobe.ui.screen.settings

import android.bluetooth.le.ScanSettings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.praisetechzw.meterprobe.repository.BleRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class SettingsUiState(
    val loggingLevel: String = "STANDARD",
    val queueDelayMs: Long = 60L,
    val dataViewerFormat: String = "HEX / ASCII",
    val scanMode: Int = ScanSettings.SCAN_MODE_LOW_LATENCY,
    val preferredMtu: Int = 512,
    val autoReconnect: Boolean = false,
    val autoSnapshot: Boolean = false,
    val retentionPolicy: String = "30 SESSIONS"
) {
    val scanModeLabel: String
        get() = when (scanMode) {
            ScanSettings.SCAN_MODE_LOW_LATENCY -> "LOW LATENCY"
            ScanSettings.SCAN_MODE_BALANCED -> "BALANCED"
            else -> "LOW POWER"
        }
}

class SettingsViewModel(private val repository: BleRepository) : ViewModel() {
    private val prefs = repository.preferences

    val uiState: StateFlow<SettingsUiState> = combine(
        combine(prefs.loggingLevel, prefs.queueDelayMs, prefs.dataViewerFormat, prefs.scanMode) { log, delay, fmt, scan ->
            PartA(log, delay, fmt, scan)
        },
        combine(prefs.preferredMtu, prefs.autoReconnect, prefs.autoSnapshot, prefs.retentionPolicy) { mtu, rec, snap, ret ->
            PartB(mtu, rec, snap, ret)
        }
    ) { a, b ->
        SettingsUiState(
            loggingLevel = a.log,
            queueDelayMs = a.delay,
            dataViewerFormat = a.fmt,
            scanMode = a.scan,
            preferredMtu = b.mtu,
            autoReconnect = b.rec,
            autoSnapshot = b.snap,
            retentionPolicy = b.ret
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsUiState())

    fun setLoggingLevel(value: String) = prefs.setLoggingLevel(value)
    fun setQueueDelayMs(value: Long) = prefs.setQueueDelayMs(value)
    fun setDataViewerFormat(value: String) = prefs.setDataViewerFormat(value)
    fun setScanMode(value: Int) = prefs.setScanMode(value)
    fun setPreferredMtu(value: Int) = prefs.setPreferredMtu(value)
    fun setAutoReconnect(enabled: Boolean) = repository.setAutoReconnect(enabled)
    fun setAutoSnapshot(enabled: Boolean) = prefs.setAutoSnapshot(enabled)
    fun setRetentionPolicy(value: String) = prefs.setRetentionPolicy(value)

    fun clearAllData() {
        viewModelScope.launch { repository.clearHistory() }
    }

    private data class PartA(val log: String, val delay: Long, val fmt: String, val scan: Int)
    private data class PartB(val mtu: Int, val rec: Boolean, val snap: Boolean, val ret: String)

    class Factory(private val repository: BleRepository) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            @Suppress("UNCHECKED_CAST")
            return SettingsViewModel(repository) as T
        }
    }
}
