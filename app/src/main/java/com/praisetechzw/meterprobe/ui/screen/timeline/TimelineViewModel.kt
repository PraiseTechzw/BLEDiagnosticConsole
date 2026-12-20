package com.praisetechzw.meterprobe.ui.screen.timeline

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
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.util.GattUtils
import com.praisetechzw.meterprobe.util.TimestampUtils.toReadableTimestamp
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class TimelineUiState(
    val logs: List<PacketLogEntity> = emptyList(),
    val availableCharacteristics: List<String> = emptyList(),
    val filter: String = "ALL",
    val selectedChar: String? = null
)

class TimelineViewModel(
    private val sessionId: Long,
    private val repository: BleRepository
) : ViewModel() {

    private val _filter = MutableStateFlow("ALL")
    private val _selectedChar = MutableStateFlow<String?>(null)

    val uiState: StateFlow<TimelineUiState> = combine(
        repository.getLogsForSession(sessionId),
        _filter,
        _selectedChar
    ) { logList, currentFilter, currentChar ->
        val chars = logList.mapNotNull { it.characteristicUuid }.distinct()
        val filtered = logList.filter { log ->
            val matchFilter = when (currentFilter) {
                "TX" -> log.direction == "TX"
                "RX" -> log.direction == "RX"
                "INTERNAL" -> log.direction == "INTERNAL"
                else -> true
            }
            val matchChar = currentChar == null || log.characteristicUuid == currentChar
            matchFilter && matchChar
        }
        TimelineUiState(
            logs = filtered,
            availableCharacteristics = chars,
            filter = currentFilter,
            selectedChar = currentChar
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TimelineUiState())

    fun setFilter(filter: String) {
        _filter.value = filter
    }

    fun setSelectedChar(charUuid: String?) {
        _selectedChar.value = charUuid
    }

    fun exportSession(context: Context) {
        viewModelScope.launch {
            val logs = uiState.value.logs
            if (logs.isEmpty()) {
                Toast.makeText(context, "No logs to export", Toast.LENGTH_SHORT).show()
                return@launch
            }
            try {
                val csvContent = buildString {
                    appendLine("Timestamp,Transport,Direction,EventType,Service,Characteristic,Bytes,HEX,Preview,Status,Error")
                    logs.forEach { log ->
                        val line = listOf(
                            log.timestamp.toReadableTimestamp(),
                            log.transportType,
                            log.direction,
                            log.eventType,
                            log.serviceUuid ?: "",
                            log.characteristicUuid ?: "",
                            (log.payloadSize ?: 0).toString(),
                            log.payloadHex?.replace(",", " ") ?: "",
                            log.payloadTextPreview?.replace(",", " ")?.replace("\n", " ") ?: "",
                            log.status?.let { GattUtils.gattStatusName(it) } ?: "",
                            log.errorMessage?.replace(",", ";") ?: ""
                        ).joinToString(",")
                        appendLine(line)
                    }
                }
                val fileName = "Session_${sessionId}_${System.currentTimeMillis()}.csv"
                saveFileToDownloads(context, fileName, "text/csv", csvContent)
                Toast.makeText(context, "Exported to Downloads/$fileName", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Export failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun saveFileToDownloads(context: Context, name: String, mimeType: String, content: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
                ?: throw IllegalStateException("Could not create MediaStore file")
            resolver.openOutputStream(uri)?.use { it.write(content.toByteArray()) }
        } else {
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            java.io.FileOutputStream(java.io.File(downloadsDir, name)).use { it.write(content.toByteArray()) }
        }
    }

    class Factory(private val sessionId: Long, private val repository: BleRepository) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            @Suppress("UNCHECKED_CAST")
            return TimelineViewModel(sessionId, repository) as T
        }
    }
}
