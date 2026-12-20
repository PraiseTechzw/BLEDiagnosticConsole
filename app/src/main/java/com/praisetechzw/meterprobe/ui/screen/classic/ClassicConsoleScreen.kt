package com.praisetechzw.meterprobe.ui.screen.classic

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.praisetechzw.meterprobe.bluetooth.ClassicBluetoothEvent
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.ui.components.*
import com.praisetechzw.meterprobe.ui.theme.*
import com.praisetechzw.meterprobe.util.HexUtils.hexToByteArray
import com.praisetechzw.meterprobe.util.HexUtils.isValidHex
import com.praisetechzw.meterprobe.util.HexUtils.toHexString
import com.praisetechzw.meterprobe.util.HexUtils.toPrintableAscii
import kotlinx.coroutines.launch

private data class ClassicLine(
    val direction: String,
    val text: String,
    val hex: String,
    val timestamp: Long
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClassicConsoleScreen(
    navController: NavController,
    address: String,
    bleRepository: BleRepository
) {
    val scope = rememberCoroutineScope()
    val connectedDevice by bleRepository.connectedClassicDevice.collectAsState()
    val isConnecting by bleRepository.classicIsConnecting.collectAsState()
    val selectedDevice by bleRepository.selectedDevice.collectAsState()

    var input by remember { mutableStateOf("") }
    var hexMode by remember { mutableStateOf(false) }
    var appendCrlf by remember { mutableStateOf(true) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    val lines = remember { mutableStateListOf<ClassicLine>() }

    LaunchedEffect(Unit) {
        bleRepository.classicEvents.collect { event ->
            when (event) {
                is ClassicBluetoothEvent.DataReceived -> {
                    lines.add(
                        ClassicLine("RX", event.data.toPrintableAscii(), event.data.toHexString(), event.timestamp)
                    )
                }
                is ClassicBluetoothEvent.DataSent -> {
                    lines.add(
                        ClassicLine("TX", event.data.toPrintableAscii(), event.data.toHexString(), event.timestamp)
                    )
                }
                is ClassicBluetoothEvent.Error -> statusMessage = event.message
                is ClassicBluetoothEvent.ConnectionStateChanged -> {
                    statusMessage = if (event.connected) "RFCOMM SPP Connected" else "Disconnected"
                }
            }
        }
    }

    val isConnected = connectedDevice?.address == address
    val isHexValid = !hexMode || input.isValidHex()

    ProbeBackground {
        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = androidx.compose.ui.graphics.Color.Transparent
                    ),
                    title = {
                        Column {
                            Text(selectedDevice?.name ?: "Classic SPP Console", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                            Text(address, style = MaterialTheme.typography.labelSmall, color = VioletAccent)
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
                            icon = Icons.Default.DeleteSweep,
                            contentDescription = "Clear Terminal",
                            onClick = { lines.clear() }
                        )
                        NeuIconButton(
                            icon = if (isConnected) Icons.Default.LinkOff else Icons.Default.Link,
                            contentDescription = if (isConnected) "Disconnect" else "Connect",
                            activeColor = if (isConnected) ErrorRed else TxGreen,
                            onClick = {
                                scope.launch {
                                    if (isConnected) bleRepository.disconnectClassic()
                                    else bleRepository.connectClassic(address)
                                }
                            }
                        )
                    }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .padding(padding)
                    .navigationBarsPadding()
                    .imePadding()
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                NeuCard(
                    accentGlow = when {
                        isConnected -> TxGreen
                        isConnecting -> AmberWarn
                        else -> null
                    },
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusPill(
                            text = when {
                                isConnected -> "SPP CONNECTED"
                                isConnecting -> "CONNECTING..."
                                else -> "STANDBY"
                            },
                            color = when {
                                isConnected -> TxGreen
                                isConnecting -> AmberWarn
                                else -> TextMuted
                            },
                            showDot = true
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Text("UUID 0x1101", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                    if (!statusMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(statusMessage!!, style = MaterialTheme.typography.bodySmall, color = AmberWarn)
                    }
                }

                // Live stream terminal
                NeuInsetWell(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    cornerRadius = 18.dp,
                    contentPadding = PaddingValues(12.dp)
                ) {
                    if (lines.isEmpty()) {
                        EmptyStatePanel(
                            icon = Icons.Default.Terminal,
                            title = "RFCOMM Serial Ready",
                            subtitle = if (isConnected) "Send ASCII or HEX bytes to communicate over SPP."
                            else "Tap Connect in the top bar to open the serial socket.",
                            actionLabel = if (!isConnected && !isConnecting) "CONNECT SPP" else null,
                            onAction = if (!isConnected && !isConnecting) {
                                { scope.launch { bleRepository.connectClassic(address) } }
                            } else null
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(lines) { line ->
                                val c = if (line.direction == "TX") TxGreen else RxBlue
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(c.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        "${line.direction}  •  ${if (hexMode) line.hex else line.text}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = c
                                    )
                                    Text(
                                        if (hexMode) line.text else line.hex,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                }
                            }
                        }
                    }
                }

                // Input controls
                NeuCard(contentPadding = PaddingValues(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(
                            selected = !hexMode,
                            onClick = { hexMode = false },
                            label = { Text("ASCII") }
                        )
                        FilterChip(
                            selected = hexMode,
                            onClick = { hexMode = true },
                            label = { Text("HEX") }
                        )
                        if (!hexMode) {
                            FilterChip(
                                selected = appendCrlf,
                                onClick = { appendCrlf = !appendCrlf },
                                label = { Text("\\r\\n") }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(if (hexMode) "e.g. 01 03 00 00" else "AT+INFO", color = TextMuted) },
                        isError = !isHexValid,
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        trailingIcon = {
                            IconButton(
                                enabled = isConnected && input.isNotEmpty() && isHexValid,
                                onClick = {
                                    val bytes = if (hexMode) input.hexToByteArray()
                                    else (input + if (appendCrlf) "\r\n" else "").toByteArray()
                                    if (bytes.isNotEmpty()) {
                                        bleRepository.sendClassicData(bytes)
                                        input = ""
                                    }
                                }
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Send",
                                    tint = if (isConnected && input.isNotEmpty() && isHexValid) CyanAccent else TextMuted
                                )
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = InsetWell,
                            unfocusedContainerColor = InsetWell,
                            focusedBorderColor = CyanAccent,
                            unfocusedBorderColor = OutlineGray
                        )
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}
