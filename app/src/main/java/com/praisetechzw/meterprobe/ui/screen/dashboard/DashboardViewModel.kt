package com.praisetechzw.meterprobe.ui.screen.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.praisetechzw.meterprobe.repository.BleRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class DashboardUiState(
    val sessionCount: Int = 0,
    val favoriteCount: Int = 0,
    val totalLogCount: Int = 0,
    val lastDeviceName: String? = null,
    val lastDeviceAddress: String? = null
)

class DashboardViewModel(private val repository: BleRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                repository.getAllSessions(),
                repository.getFavoriteProtocols(),
                repository.getLogs()
            ) { sessions: List<com.praisetechzw.meterprobe.data.db.SessionEntity>, 
                favorites: List<com.praisetechzw.meterprobe.data.db.FavoriteProtocolEntity>, 
                logs: List<com.praisetechzw.meterprobe.data.db.PacketLogEntity> ->
                DashboardUiState(
                    sessionCount = sessions.size,
                    favoriteCount = favorites.size,
                    totalLogCount = logs.size,
                    lastDeviceName = sessions.firstOrNull()?.deviceName,
                    lastDeviceAddress = sessions.firstOrNull()?.macAddress
                )
            }.collect { newState ->
                _uiState.value = newState
            }
        }
    }

    class Factory(private val repository: BleRepository) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            @Suppress("UNCHECKED_CAST")
            return DashboardViewModel(repository) as T
        }
    }
}
