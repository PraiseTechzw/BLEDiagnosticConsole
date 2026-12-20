package com.praisetechzw.meterprobe.ui.screen.log

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.praisetechzw.meterprobe.data.db.SessionEntity
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.ui.components.*
import com.praisetechzw.meterprobe.ui.theme.*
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
            containerColor = DarkSurface,
            title = { Text("Clear All Evidence", color = TextPrimary) },
            text = { Text("Permanently delete all captured sessions and packet logs?", color = TextGray) },
            confirmButton = {
                TextButton(onClick = { viewModel.clearAll(); showDeleteConfirm = false }) {
                    Text("DELETE ALL", color = ErrorRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("CANCEL", color = TextMuted) }
            }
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
                            Text("Evidence Logs", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                            Text(
                                "${state.sessions.size} sessions  •  ${state.logs.size} packets",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanAccent
                            )
                        }
                    },
                    actions = {
                        NeuIconButton(
                            icon = Icons.Default.FileDownload,
                            contentDescription = "Export All Logs",
                            activeColor = if (state.logs.isNotEmpty()) CyanAccent else null,
                            enabled = state.logs.isNotEmpty(),
                            onClick = { viewModel.exportLogs(context) }
                        )
                        NeuIconButton(
                            icon = Icons.Default.DeleteOutline,
                            contentDescription = "Clear All Sessions",
                            activeColor = if (state.sessions.isNotEmpty() || state.logs.isNotEmpty()) ErrorRed else null,
                            enabled = state.sessions.isNotEmpty() || state.logs.isNotEmpty(),
                            onClick = { showDeleteConfirm = true }
                        )
                    }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = state.search,
                    onValueChange = { viewModel.updateSearch(it) },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search device name, MAC, or session...", color = TextMuted) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = CyanAccent) },
                    trailingIcon = if (state.search.isNotEmpty()) {
                        {
                            IconButton(onClick = { viewModel.updateSearch("") }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear Search", tint = TextMuted)
                            }
                        }
                    } else null,
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = InsetWell,
                        unfocusedContainerColor = InsetWell,
                        focusedBorderColor = CyanAccent,
                        unfocusedBorderColor = OutlineGray
                    )
                )

                if (state.sessions.isEmpty()) {
                    EmptyStatePanel(
                        icon = Icons.AutoMirrored.Filled.ReceiptLong,
                        title = "No capture sessions yet",
                        subtitle = "Connect to any BLE or Classic Bluetooth device to automatically record packet timelines.",
                        actionLabel = "OPEN SCANNER",
                        onAction = { navController.navigate("scan") },
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(state.sessions, key = { it.id }) { session ->
                            SessionCard(
                                session = session,
                                packetCount = state.packetCounts[session.id] ?: 0,
                                onClick = { navController.navigate("timeline/${session.id}") },
                                onDelete = { viewModel.deleteSession(session.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionCard(
    session: SessionEntity,
    packetCount: Int,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }

    NeuCard(onClick = onClick, contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .background(CyanAccent.copy(alpha = 0.13f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Bluetooth,
                    contentDescription = null,
                    tint = CyanAccent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    session.deviceName ?: "Unknown Device",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    session.macAddress ?: "--",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanAccent.copy(alpha = 0.85f)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Schedule, contentDescription = null, tint = TextMuted, modifier = Modifier.size(12.dp))
                    Text(
                        session.connectedAt.toReadableTimestamp().substringBeforeLast('.'),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                    StatusPill("$packetCount PKT", RxBlue)
                }
            }

            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Session Options", tint = TextMuted)
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    modifier = Modifier.background(SurfaceElevated)
                ) {
                    DropdownMenuItem(
                        text = { Text("Delete Session", color = ErrorRed) },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = ErrorRed) },
                        onClick = { showMenu = false; onDelete() }
                    )
                }
            }
        }
    }
}
