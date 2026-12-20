package com.praisetechzw.meterprobe.ui.screen.timeline

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.praisetechzw.meterprobe.data.db.PacketLogEntity
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.ui.components.*
import com.praisetechzw.meterprobe.ui.theme.*
import com.praisetechzw.meterprobe.util.GattUtils
import com.praisetechzw.meterprobe.util.TimestampUtils.toReadableTimestamp
import java.util.UUID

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

    ProbeBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = {
                        Column {
                            Text("Packet Timeline", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                            Text("Session #$sessionId  •  ${state.logs.size} events", style = MaterialTheme.typography.labelSmall, color = CyanAccent)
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
                            contentDescription = "Export CSV",
                            activeColor = if (state.logs.isNotEmpty()) CyanAccent else null,
                            enabled = state.logs.isNotEmpty(),
                            onClick = { viewModel.exportSession(context) }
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
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("ALL", "TX", "RX", "INTERNAL").forEach { label ->
                            FilterChip(
                                selected = state.filter == label,
                                onClick = { viewModel.setFilter(label) },
                                label = { Text(label, fontWeight = FontWeight.Bold) }
                            )
                        }
                    }

                    if (state.availableCharacteristics.isNotEmpty()) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = state.selectedChar == null,
                                onClick = { viewModel.setSelectedChar(null) },
                                label = { Text("All Chars") }
                            )
                            state.availableCharacteristics.forEach { uuidStr ->
                                val short = runCatching { GattUtils.shortUuid(UUID.fromString(uuidStr)) }.getOrDefault(uuidStr.take(8))
                                FilterChip(
                                    selected = state.selectedChar == uuidStr,
                                    onClick = { viewModel.setSelectedChar(uuidStr) },
                                    label = { Text(short, fontFamily = MonoFontFamily) }
                                )
                            }
                        }
                    }
                }

                if (state.logs.isEmpty()) {
                    EmptyStatePanel(
                        icon = Icons.Default.Timeline,
                        title = "No matching events",
                        subtitle = "No packets match the active filter for session #$sessionId.",
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(state.logs, key = { it.id }) { log ->
                            TimelineNode(log)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineNode(log: PacketLogEntity) {
    val (icon, color) = when (log.direction) {
        "TX" -> Icons.Default.Upload to TxGreen
        "RX" -> Icons.Default.Download to RxBlue
        else -> Icons.Default.Tune to AmberWarn
    }
    val timeOnly = remember(log.timestamp) {
        log.timestamp.toReadableTimestamp().substringAfter(' ', log.timestamp.toReadableTimestamp())
    }

    Row(modifier = Modifier.fillMaxWidth()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(38.dp).padding(top = 6.dp)
        ) {
            Box(
                modifier = Modifier.size(32.dp).background(color.copy(alpha = 0.14f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = log.direction, tint = color, modifier = Modifier.size(16.dp))
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        NeuCard(
            accentGlow = color.copy(alpha = 0.35f),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusPill(text = log.eventType.replace("_", " "), color = color)
                Spacer(modifier = Modifier.weight(1f))
                Text(timeOnly, style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }

            if (log.characteristicUuid != null) {
                Spacer(modifier = Modifier.height(6.dp))
                val friendly = runCatching { GattUtils.getCharacteristicName(UUID.fromString(log.characteristicUuid)) }.getOrNull()
                Text(
                    friendly?.let { "$it  •  ${log.characteristicUuid.take(8)}" } ?: log.characteristicUuid,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextGray
                )
            }

            if (!log.payloadHex.isNullOrEmpty() || !log.payloadTextPreview.isNullOrEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                NeuInsetWell(cornerRadius = 10.dp, contentPadding = PaddingValues(10.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        if (!log.payloadHex.isNullOrEmpty()) {
                            Text(log.payloadHex, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = CyanAccent)
                        }
                        if (!log.payloadTextPreview.isNullOrEmpty()) {
                            Text(log.payloadTextPreview, style = MaterialTheme.typography.labelSmall, color = TextGray)
                        }
                    }
                }
            }

            if ((log.status != null && log.status != 0) || !log.errorMessage.isNullOrEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ErrorRed.copy(alpha = 0.12f), RoundedCornerShape(8.dp))
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = ErrorRed, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        log.errorMessage ?: GattUtils.gattStatusName(log.status ?: 0),
                        style = MaterialTheme.typography.labelSmall,
                        color = ErrorRed
                    )
                }
            }
        }
    }
}
