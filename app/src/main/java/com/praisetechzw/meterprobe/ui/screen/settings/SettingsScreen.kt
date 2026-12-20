package com.praisetechzw.meterprobe.ui.screen.settings

import android.bluetooth.le.ScanSettings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.ui.components.*
import com.praisetechzw.meterprobe.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    navController: NavController,
    bleRepository: BleRepository,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory(bleRepository))
) {
    val state by viewModel.uiState.collectAsState()
    var activeDialog by remember { mutableStateOf<String?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = DarkSurface,
            title = { Text("Wipe Local Database", color = TextPrimary) },
            text = { Text("Delete all recorded capture sessions and packet logs permanently?", color = TextGray) },
            confirmButton = {
                TextButton(onClick = { viewModel.clearAllData(); showClearConfirm = false }) {
                    Text("DELETE ALL", color = ErrorRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("CANCEL", color = TextMuted) }
            }
        )
    }

    when (activeDialog) {
        "scan_mode" -> OptionPickerDialog(
            title = "BLE Scan Mode",
            options = listOf(
                ScanSettings.SCAN_MODE_LOW_LATENCY to "Low Latency (Fastest, High Power)",
                ScanSettings.SCAN_MODE_BALANCED to "Balanced",
                ScanSettings.SCAN_MODE_LOW_POWER to "Low Power (Background Friendly)"
            ),
            selected = state.scanMode,
            onDismiss = { activeDialog = null },
            onSelect = { viewModel.setScanMode(it); activeDialog = null }
        )
        "mtu" -> OptionPickerDialog(
            title = "Preferred MTU Size",
            options = listOf(23 to "23 B (Default)", 128 to "128 B", 247 to "247 B (Standard BLE 5)", 517 to "517 B (Max)"),
            selected = state.preferredMtu,
            onDismiss = { activeDialog = null },
            onSelect = { viewModel.setPreferredMtu(it); activeDialog = null }
        )
        "delay" -> OptionPickerDialog(
            title = "GATT Queue Spacing",
            options = listOf(0L to "0 ms (Fastest)", 60L to "60 ms (Recommended)", 150L to "150 ms (Safe)", 300L to "300 ms", 500L to "500 ms (Legacy Meters)"),
            selected = state.queueDelayMs,
            onDismiss = { activeDialog = null },
            onSelect = { viewModel.setQueueDelayMs(it); activeDialog = null }
        )
        "log_level" -> OptionPickerDialog(
            title = "Logging Detail Level",
            options = listOf(
                "VERBOSE" to "Verbose (TX/RX + PHY/RSSI/Hints)",
                "STANDARD" to "Standard (TX/RX + State Events)",
                "PACKETS ONLY" to "Packets Only (Smallest Logs)"
            ),
            selected = state.loggingLevel,
            onDismiss = { activeDialog = null },
            onSelect = { viewModel.setLoggingLevel(it); activeDialog = null }
        )
        "format" -> OptionPickerDialog(
            title = "Default Data Format",
            options = listOf("HEX / ASCII" to "HEX / ASCII", "HEX ONLY" to "HEX Only", "ASCII ONLY" to "ASCII Only", "BINARY" to "HEX / Binary"),
            selected = state.dataViewerFormat,
            onDismiss = { activeDialog = null },
            onSelect = { viewModel.setDataViewerFormat(it); activeDialog = null }
        )
        "retention" -> OptionPickerDialog(
            title = "Log Retention Policy",
            options = listOf("10 SESSIONS" to "10 Sessions", "30 SESSIONS" to "30 Sessions", "100 SESSIONS" to "100 Sessions", "UNLIMITED" to "Unlimited"),
            selected = state.retentionPolicy,
            onDismiss = { activeDialog = null },
            onSelect = { viewModel.setRetentionPolicy(it); activeDialog = null }
        )
    }

    ProbeBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = {
                        Column {
                            Text("Settings", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                            Text("Persistent Hardware & Engine Config", style = MaterialTheme.typography.labelSmall, color = CyanAccent)
                        }
                    }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SectionHeader("BLE Radio & Transport", icon = Icons.Default.Bluetooth)
                NeuCard(contentPadding = PaddingValues(6.dp)) {
                    SettingsRow(Icons.Default.Speed, "Scan Mode", state.scanModeLabel) { activeDialog = "scan_mode" }
                    HorizontalDivider(color = SubtleDivider)
                    SettingsRow(Icons.Default.SwapHoriz, "Preferred MTU", "${state.preferredMtu} bytes") { activeDialog = "mtu" }
                    HorizontalDivider(color = SubtleDivider)
                    SettingsRow(Icons.Default.Timer, "GATT Queue Delay", "${state.queueDelayMs} ms") { activeDialog = "delay" }
                    HorizontalDivider(color = SubtleDivider)
                    SettingsSwitchRow(Icons.Default.Sync, "Auto-Reconnect", "Retry dropped BLE links automatically", state.autoReconnect) {
                        viewModel.setAutoReconnect(it)
                    }
                }

                SectionHeader("Capture & Display", icon = Icons.Default.Tune)
                NeuCard(contentPadding = PaddingValues(6.dp)) {
                    SettingsRow(Icons.Default.BugReport, "Logging Level", state.loggingLevel) { activeDialog = "log_level" }
                    HorizontalDivider(color = SubtleDivider)
                    SettingsRow(Icons.Default.Code, "Data Viewer Format", state.dataViewerFormat) { activeDialog = "format" }
                    HorizontalDivider(color = SubtleDivider)
                    SettingsSwitchRow(Icons.Default.PhotoCamera, "Auto-Snapshot", "Hint snapshot capture on connect", state.autoSnapshot) {
                        viewModel.setAutoSnapshot(it)
                    }
                    HorizontalDivider(color = SubtleDivider)
                    SettingsRow(Icons.Default.Storage, "Retention Policy", state.retentionPolicy) { activeDialog = "retention" }
                }

                SectionHeader("Database & Storage", icon = Icons.Default.DeleteSweep)
                NeuPrimaryButton(
                    text = "CLEAR ALL SESSIONS & LOGS",
                    icon = Icons.Default.DeleteForever,
                    containerColor = ErrorRed.copy(alpha = 0.14f),
                    contentColor = ErrorRed,
                    onClick = { showClearConfirm = true }
                )

                Spacer(modifier = Modifier.height(12.dp))
                Column(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("METERPROBE DIAGNOSTIC ENGINE", style = MaterialTheme.typography.labelSmall, color = CyanAccent)
                    Text("v2.5 • Direct Android BluetoothGatt & RFCOMM SPP", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                }
            }
        }
    }
}

@Composable
private fun SettingsRow(icon: ImageVector, label: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = TextPrimary, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.labelSmall, color = CyanAccent, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.width(4.dp))
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = TextMuted, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    label: String,
    subtitle: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!checked) }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = TxGreen, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(checkedThumbColor = OnAccentDark, checkedTrackColor = TxGreen)
        )
    }
}

@Composable
private fun <T> OptionPickerDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onDismiss: () -> Unit,
    onSelect: (T) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkSurface,
        title = { Text(title, color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                options.forEach { (value, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { onSelect(value) }
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = value == selected,
                            onClick = { onSelect(value) },
                            colors = RadioButtonDefaults.colors(selectedColor = CyanAccent)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("CLOSE", color = TextMuted) }
        }
    )
}
