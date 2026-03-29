package com.praisetechzw.meterprobe.ui.screen.timeline

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.praisetechzw.meterprobe.data.db.PacketLogEntity
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.ui.theme.*
import com.praisetechzw.meterprobe.util.TimestampUtils.toReadableTimestamp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelineScreen(
    navController: NavController,
    sessionId: Long,
    bleRepository: BleRepository,
    viewModel: TimelineViewModel = viewModel(factory = TimelineViewModel.Factory(sessionId, bleRepository))
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { 
                    Column {
                        Text("Packet Timeline", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("Forensic Session #$sessionId", style = MaterialTheme.typography.labelSmall, color = CyanAccent.copy(alpha = 0.6f))
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.exportSession(context) }) {
                        Box(
                            modifier = Modifier.size(36.dp).background(CyanAccent.copy(alpha = 0.1f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Export Session", tint = CyanAccent, modifier = Modifier.size(18.dp))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkBackground)
            )
        },
        containerColor = DarkBackground
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            TimelineFilterBar(
                filter = state.filter,
                onFilterChange = { viewModel.setFilter(it) },
                availableChars = state.availableCharacteristics,
                selectedChar = state.selectedChar,
                onCharChange = { viewModel.setSelectedChar(it) }
            )

            if (state.logs.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(48.dp), tint = Color.DarkGray)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text("No packets captured for this session.", color = Color.Gray)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(state.logs) { log ->
                        TimelineItem(log)
                    }
                }
            }
        }
    }
}

@Composable
fun TimelineFilterBar(
    filter: String,
    onFilterChange: (String) -> Unit,
    availableChars: List<String>,
    selectedChar: String?,
    onCharChange: (String?) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().background(DarkSurface).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            listOf("ALL", "TX", "RX", "INTERNAL").forEach { label ->
                FilterChip(
                    selected = filter == label,
                    onClick = { onFilterChange(label) },
                    label = { Text(label, fontWeight = FontWeight.Bold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CyanAccent,
                        selectedLabelColor = Color.Black,
                        containerColor = SurfaceVariant.copy(alpha = 0.5f),
                        labelColor = Color.Gray
                    ),
                    border = null
                )
            }
        }
        
        if (availableChars.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                FilterChip(
                    selected = selectedChar == null,
                    onClick = { onCharChange(null) },
                    label = { Text("ALL CHARACTERISTICS") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color.White.copy(alpha = 0.1f),
                        selectedLabelColor = Color.White,
                        containerColor = Color.Transparent,
                        labelColor = Color.DarkGray
                    ),
                    border = null
                )
                availableChars.forEach { char ->
                    FilterChip(
                        selected = selectedChar == char,
                        onClick = { onCharChange(char) },
                        label = { Text(char.take(8).uppercase(), fontFamily = FontFamily.Monospace) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyanAccent.copy(alpha = 0.2f),
                            selectedLabelColor = CyanAccent,
                            containerColor = Color.Transparent,
                            labelColor = Color.Gray
                        ),
                        border = null
                    )
                }
            }
        }
    }
}

@Composable
fun TimelineItem(log: PacketLogEntity) {
    val (icon, color) = when (log.direction) {
        "TX" -> Icons.Default.VerticalAlignTop to TxGreen
        "RX" -> Icons.Default.VerticalAlignBottom to RxBlue
        else -> Icons.Default.Settings to Color.Gray
    }

    Row(modifier = Modifier.fillMaxWidth()) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(40.dp)) {
            Box(
                modifier = Modifier.size(32.dp).background(color.copy(alpha = 0.15f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Box(modifier = Modifier.width(1.dp).weight(1f).background(Color.White.copy(alpha = 0.05f)))
        }

        Card(
            modifier = Modifier.weight(1f).padding(bottom = 12.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceVariant.copy(alpha = 0.4f)),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.03f))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        log.eventType.replace("_", " "),
                        fontWeight = FontWeight.Black,
                        fontSize = 11.sp,
                        color = color,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        log.timestamp.toReadableTimestamp().split(" ")[1],
                        fontSize = 11.sp,
                        color = Color.DarkGray,
                        fontFamily = FontFamily.Monospace
                    )
                }

                if (log.characteristicUuid != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        log.characteristicUuid,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = Color.Gray.copy(alpha = 0.7f)
                    )
                }

                if (!log.payloadHex.isNullOrEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(
                        modifier = Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.2f), RoundedCornerShape(8.dp)).padding(10.dp)
                    ) {
                        Text(
                            log.payloadHex.chunked(2).joinToString(" "),
                            color = CyanAccent,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (!log.payloadAscii.isNullOrEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                log.payloadAscii,
                                color = TextGray.copy(alpha = 0.6f),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                style = androidx.compose.ui.text.TextStyle(letterSpacing = 0.5.sp)
                            )
                        }
                    }
                }

                if ((log.gattStatus != null && log.gattStatus != 0) || !log.errorMessage.isNullOrEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().background(ErrorRed.copy(alpha = 0.1f), RoundedCornerShape(6.dp)).padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = ErrorRed, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            log.errorMessage ?: "GATT Error: ${log.gattStatus}",
                            color = ErrorRed,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}
