package com.praisetechzw.meterprobe.ui.screen.log

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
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
    val packetCounts: Map<Long, Int> = emptyMap(),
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
            if (currentSearch.isBlank()) true
            else {
                (session.deviceName?.contains(currentSearch, ignoreCase = true) == true) ||
                    (session.macAddress?.contains(currentSearch, ignoreCase = true) == true) ||
                    (session.sessionName?.contains(currentSearch, ignoreCase = true) == true)
            }
        }
        val counts = logList.groupingBy { it.sessionId }.eachCount()
        LogUiState(
            sessions = filtered,
            logs = logList,
            packetCounts = counts,
            search = currentSearch
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LogUiState())

    fun updateSearch(search: String) {
        _search.value = search
    }

    fun clearAll() {
        viewModelScope.launch { repository.clearHistory() }
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch {
            repository.deleteSession(sessionId)
            repository.deleteLogsForSession(sessionId)
        }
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
                val content = buildString {
                    appendLine("MeterProbe Packet Log — ${timestamp.toReadableTimestamp()}")
                    appendLine("=========================================")
                    appendLine()
                    logs.forEach { log ->
                        val uuidShort = log.characteristicUuid?.take(8) ?: "--"
                        val hex = log.payloadHex ?: ""
                        val ascii = log.payloadTextPreview ?: ""
                        appendLine("[${log.timestamp.toReadableTimestamp()}] [${log.transportType}] ${log.direction} ${log.eventType} UUID:$uuidShort HEX:$hex TXT:$ascii")
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val resolver = context.contentResolver
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
                        put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                        put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    }
                    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: throw IllegalStateException("Could not create export file")
                    resolver.openOutputStream(uri)?.use { it.write(content.toByteArray()) }
                } else {
                    val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                    FileOutputStream(File(downloadsDir, filename)).use { it.write(content.toByteArray()) }
                }
                Toast.makeText(context, "Exported to Downloads/$filename", Toast.LENGTH_LONG).show()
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
