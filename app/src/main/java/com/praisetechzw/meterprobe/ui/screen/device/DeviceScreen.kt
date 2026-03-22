package com.praisetechzw.meterprobe.ui.screen.device

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.praisetechzw.meterprobe.data.model.ConnectionState
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.ui.theme.CyanAccent
import com.praisetechzw.meterprobe.ui.theme.ErrorRed
import com.praisetechzw.meterprobe.ui.theme.RxBlue

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceScreen(
    navController: NavController,
    address: String,
    bleRepository: BleRepository,
    viewModel: DeviceViewModel = viewModel(factory = DeviceViewModel.Factory(address, bleRepository))
) {
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.connect()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.device?.name ?: "Connecting...") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Hero section
            Card(
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (state.connectionState is ConnectionState.Ready) Icons.Default.BluetoothConnected else Icons.Default.BluetoothDisabled,
                            contentDescription = null,
                            tint = if (state.connectionState is ConnectionState.Ready) CyanAccent else ErrorRed
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = when (state.connectionState) {
                                is ConnectionState.Connecting -> "Connecting..."
                                is ConnectionState.Connected -> "Connected / Negotiating MTU..."
                                is ConnectionState.Discovering -> "Discovering Services..."
                                is ConnectionState.Ready -> "Ready"
                                is ConnectionState.Disconnected -> "Disconnected"
                                is ConnectionState.Error -> "Error: ${(state.connectionState as ConnectionState.Error).message}"
                            },
                            fontWeight = FontWeight.Bold,
                            color = if (state.connectionState is ConnectionState.Ready) CyanAccent else LocalContentColor.current
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("MAC: $address", fontSize = 12.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, color = Color.Gray)
                    if (state.connectionState is ConnectionState.Ready) {
                        Text("Negotiated MTU: ${state.mtu}", fontSize = 12.sp, color = RxBlue)
                    }
                }
            }

            // Info Block
            InfoRow("Manufacturer", "Dialog Semi")
            InfoRow("Model", "DA14531")
            InfoRow("Firmware", "v_6.0.14.1116")
            InfoRow("Software", "V01.08")

            Spacer(modifier = Modifier.height(24.dp))

            if (state.connectionState is ConnectionState.Ready) {
                Button(
                    onClick = { navController.navigate("gatt") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CyanAccent, contentColor = Color.Black)
                ) {
                    Text("GATT EXPLORER", fontWeight = FontWeight.Bold)
                }
            } else if (state.connectionState is ConnectionState.Disconnected || state.connectionState is ConnectionState.Error) {
                Button(
                    onClick = { viewModel.connect() },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CyanAccent, contentColor = Color.Black)
                ) {
                    Text("RECONNECT", fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = { viewModel.disconnect() },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                enabled = state.connectionState !is ConnectionState.Disconnected
            ) {
                Text("DISCONNECT")
            }

            Spacer(modifier = Modifier.weight(1f))

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Auto-reconnect (default OFF)", color = Color.Gray, modifier = Modifier.weight(1f))
                Switch(checked = state.autoReconnect, onCheckedChange = { viewModel.toggleAutoReconnect() })
            }
        }
    }
}

@Composable
fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, modifier = Modifier.width(120.dp), color = Color.Gray, fontSize = 14.sp)
        Text(value, fontWeight = FontWeight.Medium, fontSize = 14.sp)
    }
}
