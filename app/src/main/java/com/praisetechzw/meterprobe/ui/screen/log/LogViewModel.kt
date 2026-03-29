package com.praisetechzw.meterprobe.ui.screen.log

import android.content.Context
import android.os.Environment
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.praisetechzw.meterprobe.data.db.PacketLogEntity
import com.praisetechzw.meterprobe.data.db.SessionEntity
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.util.TimestampUtils.toReadableTimestamp
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

import java.io.File
import java.io.FileOutputStream

data class LogUiState(
    val sessions: List<SessionEntity> = emptyList(),
    val logs: List<PacketLogEntity> = emptyList(),
    val search: String = ""
)

class LogViewModel(private val repository: BleRepository) : ViewModel() {

    private val _search = MutableStateFlow("")

    val uiState: StateFlow<LogUiState> = combine(
        repository.getAllSessions(),
        repository.getLogs(),
        _search
    ) { sessionList, logList, currentSearch ->
        val filtered = sessionList.filter { session ->
            if (currentSearch.isEmpty()) true
            else {
                (session.deviceName?.contains(currentSearch, ignoreCase = true) == true) ||
                (session.macAddress?.contains(currentSearch, ignoreCase = true) == true) ||
                (session.sessionName?.contains(currentSearch, ignoreCase = true) == true)
            }
        }
        LogUiState(
            sessions = filtered,
            logs = logList,
            search = currentSearch
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LogUiState())

    fun updateSearch(search: String) {
        _search.value = search
    }

    fun clearSessions() {
        viewModelScope.launch { 
            repository.clearSessions()
            repository.clearLogs()
        }
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch {
            repository.deleteSession(sessionId)
            repository.deleteLogsForSession(sessionId)
        }
    }

    fun clearLogs() {
        viewModelScope.launch { repository.clearLogs() }
    }

    fun exportLogs(context: Context) {
        viewModelScope.launch {
            val logs = uiState.value.logs
            if (logs.isEmpty()) {
                Toast.makeText(context, "No logs to export", Toast.LENGTH_SHORT).show()
                return@launch
            }

            try {
                val timestamp = System.currentTimeMillis()
                val filename = "MeterProbe_log_$timestamp.txt"
                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val file = File(downloadsDir, filename)
                
                FileOutputStream(file).use { out ->
                    out.write("MeterProbe Packet Log — ${timestamp.toReadableTimestamp()}\n".toByteArray())
                    out.write("=========================================\n\n".toByteArray())
                    logs.forEach { log ->
                        val uuidShort = log.characteristicUuid?.take(8) ?: "--"
                        val hex = log.payloadHex ?: ""
                        val ascii = log.payloadAscii ?: ""
                        val line = "[${log.timestamp.toReadableTimestamp()}] ${log.direction}  UUID:${uuidShort}  HEX:${hex}  ASCII:${ascii}\n"
                        out.write(line.toByteArray())
                    }
                }
                Toast.makeText(context, "Log exported to Downloads/$filename", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Export failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    class Factory(private val repository: BleRepository) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            @Suppress("UNCHECKED_CAST")
            return LogViewModel(repository) as T
        }
    }
}
