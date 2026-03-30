package com.praisetechzw.meterprobe.ui.screen.log

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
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
import com.praisetechzw.meterprobe.ui.theme.DarkBackground
import com.praisetechzw.meterprobe.ui.theme.ErrorRed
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
                title = { 
                    Column {
                        Text("Forensic Evidence", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                        Text("${state.sessions.size} capture sessions", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                    }
                },
                navigationIcon = {
                    val canPop = navController.previousBackStackEntry != null
                    if (canPop) {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Box(
                            modifier = Modifier.size(36.dp).background(ErrorRed.copy(alpha = 0.1f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Clear All Sessions", tint = ErrorRed, modifier = Modifier.size(18.dp))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkBackground)
            )
        },
        containerColor = DarkBackground
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            OutlinedTextField(
                value = state.search,
                onValueChange = { viewModel.updateSearch(it) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp),
                placeholder = { Text("Search by device, MAC, or name...", color = Color.DarkGray) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = CyanAccent) },
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = SurfaceVariant.copy(alpha = 0.5f),
                    unfocusedContainerColor = SurfaceVariant.copy(alpha = 0.3f),
                    focusedBorderColor = CyanAccent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = Color.White
                ),
                singleLine = true
            )

            if (state.sessions.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(64.dp), tint = Color.DarkGray)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text("No forensic evidence found.", color = Color.Gray, fontWeight = FontWeight.Medium)
                        Text("Capture BLE traffic to see them here.", color = Color.DarkGray, fontSize = 12.sp)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(state.sessions) { session ->
                        SessionItem(
                            session = session,
                            onClick = { navController.navigate("timeline/${session.id}") },
                            onDelete = { viewModel.deleteSession(session.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SessionItem(
    session: com.praisetechzw.meterprobe.data.db.SessionEntity,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = SurfaceVariant.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(48.dp).background(CyanAccent.copy(alpha = 0.1f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack, // Temporary placeholder for actual BLE icon if available
                    contentDescription = null,
                    tint = CyanAccent,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    session.deviceName ?: "Unknown Device",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = Color.White,
                    maxLines = 1
                )
                Text(
                    session.macAddress ?: "--",
                    fontSize = 11.sp,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    color = CyanAccent.copy(alpha = 0.7f)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.MoreVert, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(12.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        session.connectedAt.toReadableTimestamp(),
                        fontSize = 11.sp,
                        color = Color.Gray
                    )
                }
            }
            
            IconButton(onClick = { showMenu = true }) {
                Icon(Icons.Default.MoreVert, contentDescription = "Options", tint = Color.Gray)
                DropdownMenu(
                    expanded = showMenu, 
                    onDismissRequest = { showMenu = false },
                    modifier = Modifier.background(SurfaceVariant)
                ) {
                    DropdownMenuItem(
                        text = { Text("Delete Entry", color = ErrorRed) },
                        onClick = { onDelete(); showMenu = false },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = ErrorRed, modifier = Modifier.size(18.dp)) }
                    )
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
            log.payloadTextPreview ?: "",
            color = Color.DarkGray,
            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
            fontSize = 12.sp
        )
    }
}
