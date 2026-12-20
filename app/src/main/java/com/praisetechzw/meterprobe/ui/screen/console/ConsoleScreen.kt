package com.praisetechzw.meterprobe.ui.screen.console

import android.bluetooth.BluetoothGattCharacteristic
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.ui.components.*
import com.praisetechzw.meterprobe.ui.theme.*
import com.praisetechzw.meterprobe.util.GattUtils
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConsoleScreen(
    navController: NavController,
    uuid: String,
    service: String,
    bleRepository: BleRepository,
    viewModel: ConsoleViewModel = viewModel(factory = ConsoleViewModel.Factory(uuid, service, bleRepository))
) {
    val state by viewModel.uiState.collectAsState()
    val friendlyName = remember(uuid) {
        runCatching { GattUtils.getCharacteristicName(UUID.fromString(uuid)) }.getOrNull() ?: "Characteristic Write"
    }

    if (state.showConfirmDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissConfirm() },
            containerColor = DarkSurface,
            title = { Text("Confirm Characteristic Write", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Transmit this ${if (state.asciiMode) "ASCII" else "HEX"} payload to $friendlyName?", color = TextGray)
                    NeuInsetWell(cornerRadius = 12.dp, contentPadding = PaddingValues(10.dp)) {
                        Text(state.input, style = MaterialTheme.typography.bodyMedium, fontFamily = MonoFontFamily, color = CyanAccent)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.confirmSend() }) {
                    Text("CONFIRM", color = TxGreen, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissConfirm() }) { Text("CANCEL", color = TextMuted) }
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
                            Text(friendlyName, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                            Text("Characteristic Write Console", style = MaterialTheme.typography.labelSmall, color = CyanAccent)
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
                            contentDescription = "Clear Feed",
                            onClick = { viewModel.clearFeed() }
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
                NeuCard(accentGlow = CyanAccent.copy(alpha = 0.35f), contentPadding = PaddingValues(14.dp)) {
                    Text("TARGET UUID", style = MaterialTheme.typography.labelSmall, color = CyanAccent)
                    Text(uuid, style = MaterialTheme.typography.bodySmall, fontFamily = MonoFontFamily, color = TextPrimary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("SVC: $service", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                }

                // Live TX/RX stream
                NeuInsetWell(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    cornerRadius = 16.dp,
                    contentPadding = PaddingValues(10.dp)
                ) {
                    if (state.liveFeed.isEmpty()) {
                        EmptyStatePanel(
                            icon = Icons.Default.Terminal,
                            title = "Awaiting Traffic",
                            subtitle = "Writes, ACKs, reads, and notifications for this characteristic appear here live."
                        )
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(state.liveFeed) { item ->
                                val c = when (item.direction) {
                                    "TX" -> TxGreen
                                    "ACK" -> AmberWarn
                                    else -> RxBlue
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(c.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
                                        .padding(10.dp)
                                ) {
                                    Text("${item.direction}  •  ${item.hex}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = c)
                                    Text(item.text, style = MaterialTheme.typography.labelSmall, color = TextGray)
                                }
                            }
                        }
                    }
                }

                // Composer
                NeuCard(contentPadding = PaddingValues(14.dp)) {
                    NeuSegmentedControl(
                        options = listOf(false to "HEX Bytes", true to "ASCII Text"),
                        selected = state.asciiMode,
                        onSelect = { viewModel.setAsciiMode(it) }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = state.input,
                        onValueChange = { viewModel.updateInput(it) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(if (state.asciiMode) "ASCII Payload" else "HEX Payload") },
                        placeholder = { Text(if (state.asciiMode) "e.g. READ" else "e.g. 00 01 AB FF", color = TextMuted) },
                        isError = !state.isInputValid,
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = InsetWell,
                            unfocusedContainerColor = InsetWell,
                            focusedBorderColor = CyanAccent,
                            unfocusedBorderColor = OutlineGray
                        )
                    )
                    if (!state.asciiMode) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("00", "01", "00 01", "01 00", "FF", "FF FF").forEach { chip ->
                                SuggestionChip(onClick = { viewModel.updateInput(chip) }, label = { Text(chip, fontFamily = MonoFontFamily) })
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = state.writeType == BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT,
                            onClick = { viewModel.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) },
                            label = { Text("With Response") }
                        )
                        FilterChip(
                            selected = state.writeType == BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE,
                            onClick = { viewModel.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE) },
                            label = { Text("No Response") }
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    NeuPrimaryButton(
                        text = "TRANSMIT PAYLOAD",
                        icon = Icons.Default.Upload,
                        enabled = state.isInputValid && state.input.isNotEmpty(),
                        onClick = { viewModel.requestSend() }
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}
