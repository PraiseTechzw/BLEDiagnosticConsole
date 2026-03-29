package com.praisetechzw.meterprobe.ui.screen.log

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.praisetechzw.meterprobe.data.db.PacketLogEntity
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.ui.theme.CyanAccent
import com.praisetechzw.meterprobe.ui.theme.RxBlue
import com.praisetechzw.meterprobe.ui.theme.SurfaceVariant
import com.praisetechzw.meterprobe.ui.theme.TxGreen
import com.praisetechzw.meterprobe.util.TimestampUtils.toReadableTimestamp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogScreen(
    navController: NavController,
    bleRepository: BleRepository,
    viewModel: LogViewModel = viewModel(factory = LogViewModel.Factory(bleRepository))
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var showDeleteConfirm by remember { mutableStateOf(false) }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Clear Logs") },
            text = { Text("Permanently delete all captured traffic? This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = { viewModel.clearLogs(); showDeleteConfirm = false }) {
                    Text("CLEAR ALL", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("CANCEL")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Traffic Logs") },
                actions = {
                    IconButton(onClick = { viewModel.exportLogs(context) }) {
                        Icon(Icons.Default.FileDownload, contentDescription = "Export")
                    }
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(Icons.Default.Delete, contentDescription = "Clear")
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            // Filter Bar
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                listOf("ALL", "TX", "RX").forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = state.filter == label,
                        onClick = { viewModel.setFilter(label) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = 3)
                    ) {
                        Text(label)
                    }
                }
            }

            TextField(
                value = state.search,
                onValueChange = { viewModel.updateSearch(it) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                placeholder = { Text("Filter by UUID or Hex...") },
                colors = TextFieldDefaults.colors(focusedContainerColor = SurfaceVariant, unfocusedContainerColor = SurfaceVariant)
            )

            LazyColumn(modifier = Modifier.fillMaxSize().padding(top = 8.dp)) {
                items(state.logs) { log ->
                    LogItem(log)
                    HorizontalDivider(color = Color.DarkGray)
                }
            }
        }
    }
}

@Composable
fun LogItem(log: PacketLogEntity) {
    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val directionLabel = when (log.direction) {
                "TX" -> "TX ↑"
                "RX" -> "RX ↓"
                else -> "${log.direction} •"
            }
            val directionColor = when (log.direction) {
                "TX" -> TxGreen
                "RX" -> RxBlue
                else -> Color.Gray
            }
            Text(
                directionLabel,
                color = directionColor,
                fontWeight = FontWeight.Black,
                fontSize = 12.sp,
                modifier = Modifier.width(40.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                log.characteristicUuid ?: "--",
                fontSize = 11.sp,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                color = Color.Gray,
                modifier = Modifier.weight(1f)
            )
            Text(
                log.timestamp.toReadableTimestamp().split(" ")[1],
                fontSize = 11.sp,
                color = Color.Gray
            )
        }
        
        Spacer(modifier = Modifier.height(8.dp))
        
        Text(
            log.payloadHex ?: "",
            color = CyanAccent,
            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
            fontSize = 14.sp
        )
        Text(
            log.payloadAscii ?: "",
            color = Color.DarkGray,
            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
            fontSize = 12.sp
        )
    }
}
