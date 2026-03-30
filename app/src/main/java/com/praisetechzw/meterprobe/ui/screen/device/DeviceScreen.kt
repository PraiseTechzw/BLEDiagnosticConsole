package com.praisetechzw.meterprobe.ui.screen.device

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.Camera
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.praisetechzw.meterprobe.data.model.ConnectionState
import com.praisetechzw.meterprobe.ui.navigation.BottomNavItem

import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.ui.theme.CyanAccent
import com.praisetechzw.meterprobe.ui.theme.DarkBackground
import com.praisetechzw.meterprobe.ui.theme.DarkSurface
import com.praisetechzw.meterprobe.ui.theme.ErrorRed
import com.praisetechzw.meterprobe.ui.theme.OutlineGray
import com.praisetechzw.meterprobe.ui.theme.RxBlue
import com.praisetechzw.meterprobe.ui.theme.TxGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceScreen(
    navController: NavController,
    address: String,
    bleRepository: BleRepository,
    viewModel: DeviceViewModel = viewModel(factory = DeviceViewModel.Factory(address, bleRepository))
) {
    val state by viewModel.uiState.collectAsState()
    val currentSessionId by bleRepository.currentSessionIdFlow.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.connect()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(state.device?.name ?: "Unknown Device", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                        Text(address.uppercase(), style = MaterialTheme.typography.labelSmall, color = Color.Gray, fontFamily = FontFamily.Monospace)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkBackground)
            )
        },
        containerColor = DarkBackground
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Connection HUD
            ConnectionHUD(state = state)

            Spacer(modifier = Modifier.height(24.dp))

            // Module Grid
            Text(
                "DIAGNOSTIC MODULES", 
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                style = MaterialTheme.typography.labelMedium,
                color = Color.Gray,
                fontWeight = FontWeight.Bold
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ModuleTile(
                    modifier = Modifier.weight(1f),
                    title = "Protocol Lab",
                    subtitle = "Command Injection",
                    icon = Icons.Default.Science,
                    color = CyanAccent,
                    enabled = state.connectionState is ConnectionState.Ready,
                    onClick = { navController.navigate(BottomNavItem.Lab.route) }
                )
                ModuleTile(
                    modifier = Modifier.weight(1f),
                    title = "GATT Explorer",
                    subtitle = "Attribute Forest",
                    icon = Icons.Default.Search,
                    color = RxBlue,
                    enabled = state.connectionState is ConnectionState.Ready,
                    onClick = { navController.navigate("gatt") }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ModuleTile(
                    modifier = Modifier.weight(1f),
                    title = "Timeline",
                    subtitle = "Data Forensic Stream",
                    icon = Icons.Default.Timeline,
                    color = TxGreen,
                    enabled = currentSessionId != null,
                    onClick = { currentSessionId?.let { navController.navigate("timeline/$it") } }
                )
                ModuleTile(
                    modifier = Modifier.weight(1f),
                    title = "Snapshot",
                    subtitle = "State Capture",
                    icon = Icons.Default.Camera,
                    color = Color.White,
                    enabled = state.connectionState is ConnectionState.Ready,
                    onClick = { /* Not implemented node */ }
                )
            }

            Spacer(modifier = Modifier.height(32.dp))

            // Control Actions
            Surface(
                color = DarkSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, OutlineGray.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-reconnect System", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("Retry connection on signal drop", color = Color.Gray, fontSize = 11.sp)
                        }
                        Switch(
                            checked = state.autoReconnect, 
                            onCheckedChange = { viewModel.toggleAutoReconnect() },
                            colors = SwitchDefaults.colors(checkedThumbColor = CyanAccent, checkedTrackColor = CyanAccent.copy(alpha = 0.3f))
                        )
                    }
                    
                    Divider(modifier = Modifier.padding(vertical = 12.dp), color = OutlineGray.copy(alpha = 0.5f))

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = { 
                                if (state.connectionState is ConnectionState.Disconnected || state.connectionState is ConnectionState.Error) {
                                    viewModel.connect() 
                                } else {
                                    viewModel.disconnect()
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.connectionState is ConnectionState.Disconnected) CyanAccent else ErrorRed.copy(alpha = 0.1f),
                                contentColor = if (state.connectionState is ConnectionState.Disconnected) Color.Black else ErrorRed
                            )
                        ) {
                            Text(
                                if (state.connectionState is ConnectionState.Disconnected) "INITIATE CONNECTION" else "TERMINATE CONNECTION",
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ConnectionHUD(state: DeviceUiState) {
    val statusColor = when (state.connectionState) {
        is ConnectionState.Ready -> CyanAccent
        is ConnectionState.Connecting, is ConnectionState.Connected, is ConnectionState.Discovering -> RxBlue
        is ConnectionState.Disconnected -> Color.Gray
        is ConnectionState.Error -> ErrorRed
    }

    Surface(
        modifier = Modifier.fillMaxWidth().height(120.dp),
        color = DarkSurface,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(2.dp, statusColor.copy(alpha = 0.3f))
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    when (state.connectionState) {
                        is ConnectionState.Ready -> Icons.Default.BluetoothConnected
                        is ConnectionState.Disconnected -> Icons.Default.BluetoothDisabled
                        else -> Icons.Default.CloudSync
                    },
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(32.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = when (state.connectionState) {
                        is ConnectionState.Connecting -> "ESTABLISHING HANDSHAKE..."
                        is ConnectionState.Connected -> "NEGOTIATING MTU LAYER..."
                        is ConnectionState.Discovering -> "MAPPING GATT SERVICES..."
                        is ConnectionState.Ready -> "SYSTEM ACTIVE"
                        is ConnectionState.Disconnected -> "STANDBY"
                        is ConnectionState.Error -> "ENCOUNTERED EXCEPTION"
                    },
                    fontWeight = FontWeight.Black,
                    fontSize = 12.sp,
                    color = statusColor
                )
                if (state.connectionState is ConnectionState.Ready) {
                    Text("DATA CHANNEL MTU: ${state.mtu}", fontSize = 10.sp, color = statusColor.copy(alpha = 0.6f))
                }
            }
        }
    }
}

@Composable
fun ModuleTile(
    modifier: Modifier = Modifier,
    title: String,
    subtitle: String,
    icon: ImageVector,
    color: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.height(100.dp).clickable(enabled = enabled) { onClick() },
        color = if (enabled) DarkSurface else Color.Black.copy(alpha = 0.3f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, if (enabled) color.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.05f))
    ) {
        Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.Start) {
            Icon(
                icon, 
                contentDescription = null, 
                tint = if (enabled) color else Color.DarkGray, 
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = if (enabled) Color.White else Color.DarkGray)
            Text(subtitle, fontSize = 9.sp, color = Color.Gray)
        }
    }
}

@Composable
fun InfoRow(label: String, value: String, valueColor: Color = Color.Unspecified) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, modifier = Modifier.width(120.dp), color = Color.Gray, fontSize = 14.sp)
        Text(value, fontWeight = FontWeight.Medium, fontSize = 14.sp, color = valueColor)
    }
}
