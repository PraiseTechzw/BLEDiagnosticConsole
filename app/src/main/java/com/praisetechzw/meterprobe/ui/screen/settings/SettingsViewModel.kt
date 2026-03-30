package com.praisetechzw.meterprobe.ui.screen.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class SettingsUiState(
    val loggingLevel: String = "VERBOSE",
    val automationDelay: String = "500ms",
    val forensicTheme: Boolean = true,
    val dataViewerFormat: String = "HEX / ASCII",
    val autoSnapshot: Boolean = false,
    val retentionPolicy: String = "30 SESSIONS"
)

class SettingsViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    fun updateLoggingLevel(level: String) {
        _uiState.update { it.copy(loggingLevel = level) }
    }

    fun updateAutomationDelay(delay: String) {
        _uiState.update { it.copy(automationDelay = delay) }
    }

    fun toggleForensicTheme(enabled: Boolean) {
        _uiState.update { it.copy(forensicTheme = enabled) }
    }

    fun updateDataViewerFormat(format: String) {
        _uiState.update { it.copy(dataViewerFormat = format) }
    }

    fun toggleAutoSnapshot(enabled: Boolean) {
        _uiState.update { it.copy(autoSnapshot = enabled) }
    }

    fun updateRetentionPolicy(policy: String) {
        _uiState.update { it.copy(retentionPolicy = policy) }
    }

    class Factory : ViewModelProvider.Factory {
        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel() as T
        }
    }
}
