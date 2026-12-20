package com.praisetechzw.meterprobe.ui.screen.snapshot

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.ui.components.*
import com.praisetechzw.meterprobe.ui.theme.*
import com.praisetechzw.meterprobe.util.GattUtils
import com.praisetechzw.meterprobe.util.HexUtils.toBinaryString
import com.praisetechzw.meterprobe.util.HexUtils.toDecodedNumbers
import com.praisetechzw.meterprobe.util.HexUtils.toHexString
import com.praisetechzw.meterprobe.util.HexUtils.toPrintableAscii
import com.praisetechzw.meterprobe.util.TimestampUtils.toReadableTimestamp
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

private data class SnapshotEntry(
    val serviceUuid: UUID,
    val serviceName: String,
    val charUuid: UUID,
    val charName: String,
    val isKeyMeter: Boolean,
    val rawBytes: ByteArray?,
    val capturedAt: Long
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SnapshotScreen(
    navController: NavController,
    bleRepository: BleRepository
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val services by bleRepository.enrichedGattServices.collectAsState(initial = emptyList())
    val selectedDevice by bleRepository.selectedDevice.collectAsState()

    var isCapturing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    val entries = remember { mutableStateListOf<SnapshotEntry>() }

    fun runCapture() {
        val readable = services.flatMap { svc ->
            svc.characteristics
                .filter { it.isReadable() }
                .map { ch -> Triple(svc, ch, GattUtils.isKnownMeterChar(ch.uuid)) }
        }.sortedByDescending { it.third }

        if (readable.isEmpty()) {
            Toast.makeText(context, "No readable characteristics discovered", Toast.LENGTH_SHORT).show()
            return
        }

        scope.launch {
            isCapturing = true
            progress = 0f
            entries.clear()
            readable.forEachIndexed { idx, (svc, ch, isKey) ->
                val bytes = bleRepository.readCharacteristicWithResult(svc.uuid, ch.uuid, timeoutMs = 3000L)
                entries.add(
                    SnapshotEntry(
                        serviceUuid = svc.uuid,
                        serviceName = svc.name ?: "Service ${GattUtils.shortUuid(svc.uuid)}",
                        charUuid = ch.uuid,
                        charName = ch.label ?: ch.name ?: "Char ${GattUtils.shortUuid(ch.uuid)}",
                        isKeyMeter = isKey,
                        rawBytes = bytes,
                        capturedAt = System.currentTimeMillis()
                    )
                )
                progress = (idx + 1).toFloat() / readable.size.toFloat()
            }
            isCapturing = false
        }
    }

    fun exportSnapshot() {
        if (entries.isEmpty()) {
            Toast.makeText(context, "Capture a snapshot first", Toast.LENGTH_SHORT).show()
            return
        }
        val content = buildString {
            appendLine("MeterProbe GATT Snapshot")
            appendLine("Device: ${selectedDevice?.name ?: "Unknown"} (${selectedDevice?.address ?: "--"})")
            appendLine("Captured: ${System.currentTimeMillis().toReadableTimestamp()}")
            appendLine("==================================================")
            entries.forEach { e ->
                appendLine()
                appendLine("[${e.serviceName}] ${e.charName} (${e.charUuid})")
                if (e.rawBytes != null) {
                    val smart = GattUtils.decodeSmartSummary(e.charUuid, e.rawBytes)
                    if (smart != null) appendLine("  Decoded: $smart")
                    appendLine("  HEX    : ${e.rawBytes.toHexString()}")
                    appendLine("  ASCII  : ${e.rawBytes.toPrintableAscii()}")
                    appendLine("  NUM    : ${e.rawBytes.toDecodedNumbers()}")
                    appendLine("  BIN    : ${e.rawBytes.toBinaryString()}")
                } else {
                    appendLine("  STATUS : Timeout / Unreadable")
                }
            }
        }
        val name = "MeterProbe_Snapshot_${System.currentTimeMillis()}.txt"
        try {
            saveTextFileToDownloads(context, name, content)
            Toast.makeText(context, "Exported to Downloads/$name", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Export failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    ProbeBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = {
                        Column {
                            Text("State Snapshot", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                            Text("Bulk read & decode all attributes", style = MaterialTheme.typography.labelSmall, color = TxGreen)
                        }
                    },
                    navigationIcon = {
                        NeuIconButton(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            onClick = { navController.popBackStack() }
                        )
                    },
                    actions = {
                        NeuIconButton(
                            icon = Icons.Default.FileDownload,
                            contentDescription = "Export Snapshot",
                            activeColor = if (entries.isNotEmpty()) CyanAccent else null,
                            enabled = entries.isNotEmpty(),
                            onClick = { exportSnapshot() }
                        )
                    }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .padding(padding)
                    .navigationBarsPadding()
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                NeuPrimaryButton(
                    text = if (isCapturing) "CAPTURING ${(progress * 100).toInt()}%..." else "CAPTURE FULL SNAPSHOT",
                    icon = Icons.Default.PhotoCamera,
                    enabled = !isCapturing && services.isNotEmpty(),
                    containerColor = TxGreen,
                    onClick = { runCapture() }
                )

                if (isCapturing) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(4.dp),
                        color = TxGreen,
                        trackColor = SurfaceVariant
                    )
                }

                if (services.isEmpty()) {
                    EmptyStatePanel(
                        icon = Icons.Default.BluetoothDisabled,
                        title = "No active GATT table",
                        subtitle = "Connect to a BLE device first to capture a characteristic snapshot.",
                        actionLabel = "OPEN SCANNER",
                        onAction = { navController.navigate("scan") },
                        modifier = Modifier.weight(1f)
                    )
                } else if (entries.isEmpty() && !isCapturing) {
                    val count = services.sumOf { s -> s.characteristics.count { it.isReadable() } }
                    EmptyStatePanel(
                        icon = Icons.Default.PhotoCamera,
                        title = "$count readable attributes ready",
                        subtitle = "Tap Capture to serially read every readable characteristic and decode HEX, ASCII, numbers, and bits.",
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(entries, key = { it.charUuid.toString() }) { entry ->
                            val smart = entry.rawBytes?.let { GattUtils.decodeSmartSummary(entry.charUuid, it) }
                            NeuCard(
                                accentGlow = if (entry.isKeyMeter) TxGreen else null,
                                contentPadding = PaddingValues(14.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(entry.charName, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                            if (entry.isKeyMeter) StatusPill("KEY METER", TxGreen)
                                        }
                                        Text(
                                            "${entry.serviceName}  •  ${GattUtils.shortUuid(entry.charUuid)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextMuted
                                        )
                                    }
                                    StatusPill(
                                        text = if (entry.rawBytes != null) "${entry.rawBytes.size} B" else "ERR",
                                        color = if (entry.rawBytes != null) CyanAccent else ErrorRed
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                if (entry.rawBytes != null) {
                                    if (smart != null) {
                                        Text(smart, style = MaterialTheme.typography.titleMedium, color = TxGreen, fontWeight = FontWeight.Bold)
                                        Spacer(modifier = Modifier.height(6.dp))
                                    }
                                    NeuInsetWell(cornerRadius = 12.dp, contentPadding = PaddingValues(10.dp)) {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("HEX: ${entry.rawBytes.toHexString()}", style = MaterialTheme.typography.labelSmall, color = CyanAccent)
                                            Text("ASC: ${entry.rawBytes.toPrintableAscii()}", style = MaterialTheme.typography.labelSmall, color = TextGray)
                                            Text("NUM: ${entry.rawBytes.toDecodedNumbers()}", style = MaterialTheme.typography.labelSmall, color = AmberWarn)
                                            if (entry.rawBytes.size <= 8) {
                                                Text("BIN: ${entry.rawBytes.toBinaryString()}", style = MaterialTheme.typography.labelSmall, color = RxBlue)
                                            }
                                        }
                                    }
                                } else {
                                    Text("Read timed out or denied by peripheral", style = MaterialTheme.typography.bodySmall, color = ErrorRed)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun saveTextFileToDownloads(context: Context, name: String, content: String) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Unable to create MediaStore entry")
        resolver.openOutputStream(uri)?.use { it.write(content.toByteArray()) }
    } else {
        val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        FileOutputStream(File(dir, name)).use { it.write(content.toByteArray()) }
    }
}
