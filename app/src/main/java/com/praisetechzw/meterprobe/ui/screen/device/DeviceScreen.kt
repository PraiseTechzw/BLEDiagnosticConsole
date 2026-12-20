package com.praisetechzw.meterprobe.ui.screen.device

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.praisetechzw.meterprobe.data.model.ConnectionState
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.ui.components.*
import com.praisetechzw.meterprobe.ui.navigation.BottomNavItem
import com.praisetechzw.meterprobe.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceScreen(
    navController: NavController,
    address: String,
    bleRepository: BleRepository,
    viewModel: DeviceViewModel = viewModel(factory = DeviceViewModel.Factory(address, bleRepository))
) {
    val state by viewModel.uiState.collectAsState()
    val isReady = state.connectionState is ConnectionState.Ready
    val isDisconnectedOrError = state.connectionState is ConnectionState.Disconnected || state.connectionState is ConnectionState.Error

    LaunchedEffect(address) {
        viewModel.connectIfNeeded()
    }

    ProbeBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = {
                        Column {
                            Text(
                                text = state.fallbackName,
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = address.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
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
                        if (isReady) {
                            NeuIconButton(
                                icon = Icons.Default.Refresh,
                                contentDescription = "Refresh GATT Services",
                                activeColor = CyanAccent,
                                onClick = { viewModel.rediscoverServices() }
                            )
                        }
                    }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .padding(padding)
                    .navigationBarsPadding()
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Connection HUD
                val (statusLabel, statusColor, statusIcon) = when (val cs = state.connectionState) {
                    is ConnectionState.Ready -> Triple("LINK READY", TxGreen, Icons.Default.BluetoothConnected)
                    is ConnectionState.Connecting -> Triple("CONNECTING...", CyanAccent, Icons.Default.Sync)
                    is ConnectionState.Connected -> Triple("NEGOTIATING MTU", RxBlue, Icons.Default.Speed)
                    is ConnectionState.Discovering -> Triple("DISCOVERING GATT", RxBlue, Icons.Default.AccountTree)
                    is ConnectionState.Disconnected -> Triple("DISCONNECTED", TextMuted, Icons.Default.BluetoothDisabled)
                    is ConnectionState.Error -> Triple(cs.message, ErrorRed, Icons.Default.ErrorOutline)
                }

                NeuCard(
                    accentGlow = statusColor,
                    contentPadding = PaddingValues(18.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .background(statusColor.copy(alpha = 0.14f), CircleShape)
                                .border(1.5.dp, statusColor.copy(alpha = 0.45f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(statusIcon, contentDescription = null, tint = statusColor, modifier = Modifier.size(26.dp))
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            StatusPill(text = statusLabel, color = statusColor, showDot = true)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "${state.serviceCount} Services  •  ${state.charCount} Characteristics",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextGray
                            )
                        }
                        if (state.remoteRssi != null) {
                            SignalStrengthMeter(rssi = state.remoteRssi!!)
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = SubtleDivider)
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        HudMetric("MTU", "${state.mtu} B", CyanAccent)
                        HudMetric(
                            "PHY",
                            state.phyInfo?.let { "${it.txLabel}/${it.rxLabel}" } ?: "1M/1M",
                            RxBlue
                        )
                        HudMetric(
                            "BOND",
                            when (state.bondState) {
                                BluetoothDevice.BOND_BONDED -> "PAIRED"
                                BluetoothDevice.BOND_BONDING -> "PAIRING"
                                else -> "NONE"
                            },
                            if (state.bondState == BluetoothDevice.BOND_BONDED) TxGreen else TextMuted
                        )
                        HudMetric(
                            "PRIO",
                            when (state.connectionPriority) {
                                BluetoothGatt.CONNECTION_PRIORITY_HIGH -> "HIGH"
                                BluetoothGatt.CONNECTION_PRIORITY_LOW_POWER -> "LOW"
                                else -> "BAL"
                            },
                            AmberWarn
                        )
                    }
                }

                // Diagnostic Modules Grid
                SectionHeader(title = "Diagnostic Modules", icon = Icons.Default.Dashboard)

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ModuleTile(
                        title = "GATT Explorer",
                        subtitle = "Read, Notify, Label",
                        icon = Icons.Default.AccountTree,
                        color = CyanAccent,
                        enabled = isReady,
                        modifier = Modifier.weight(1f),
                        onClick = { navController.navigate("gatt") }
                    )
                    ModuleTile(
                        title = "Protocol Lab",
                        subtitle = "Command Terminal",
                        icon = Icons.Default.Science,
                        color = VioletAccent,
                        enabled = isReady,
                        modifier = Modifier.weight(1f),
                        onClick = { navController.navigate(BottomNavItem.Lab.route) }
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ModuleTile(
                        title = "Snapshot",
                        subtitle = "Capture All Values",
                        icon = Icons.Default.PhotoCamera,
                        color = TxGreen,
                        enabled = isReady,
                        modifier = Modifier.weight(1f),
                        onClick = { navController.navigate("snapshot") }
                    )
                    ModuleTile(
                        title = "Timeline",
                        subtitle = "Session Packets",
                        icon = Icons.Default.Timeline,
                        color = RxBlue,
                        enabled = state.activeSessionId != null,
                        modifier = Modifier.weight(1f),
                        onClick = { state.activeSessionId?.let { navController.navigate("timeline/$it") } }
                    )
                }

                // Hardware Radio Controls
                SectionHeader(title = "Hardware Radio Layer", icon = Icons.Default.Memory)

                NeuCard(contentPadding = PaddingValues(16.dp)) {
                    // RSSI Live Polling
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Remote RSSI Probe", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text(
                                text = state.remoteRssi?.let { "Current link signal: $it dBm" } ?: "Tap to read live signal strength",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        }
                        TextButton(
                            enabled = isReady,
                            onClick = { viewModel.readRssiOnce() }
                        ) { Text("READ", color = CyanAccent, fontWeight = FontWeight.Bold) }
                        TextButton(
                            enabled = isReady,
                            onClick = { viewModel.toggleRssiPolling() }
                        ) {
                            Text(
                                if (state.isPollingRssi) "STOP" else "LIVE",
                                color = if (state.isPollingRssi) ErrorRed else TxGreen,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = SubtleDivider)

                    // MTU Negotiation
                    Text("Request MTU Size (bytes)", style = MaterialTheme.typography.labelMedium, color = TextGray)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(23, 128, 247, 517).forEach { mtuVal ->
                            FilterChip(
                                selected = state.mtu == mtuVal,
                                enabled = isReady,
                                onClick = { viewModel.requestMtu(mtuVal) },
                                label = { Text("${mtuVal}B", fontFamily = MonoFontFamily) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Connection Priority
                    Text("Connection Interval Priority", style = MaterialTheme.typography.labelMedium, color = TextGray)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            BluetoothGatt.CONNECTION_PRIORITY_LOW_POWER to "Low Power",
                            BluetoothGatt.CONNECTION_PRIORITY_BALANCED to "Balanced",
                            BluetoothGatt.CONNECTION_PRIORITY_HIGH to "High Speed"
                        ).forEach { (prio, label) ->
                            FilterChip(
                                selected = state.connectionPriority == prio,
                                enabled = isReady,
                                onClick = { viewModel.setConnectionPriority(prio) },
                                label = { Text(label, fontSize = 11.sp) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Preferred PHY
                    Text("Preferred LE PHY", style = MaterialTheme.typography.labelMedium, color = TextGray)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = state.phyInfo?.txPhy == BluetoothDevice.PHY_LE_1M,
                            enabled = isReady,
                            onClick = { viewModel.setPreferredPhy(BluetoothDevice.PHY_LE_1M_MASK, BluetoothDevice.PHY_LE_1M_MASK) },
                            label = { Text("1M") }
                        )
                        FilterChip(
                            selected = state.phyInfo?.txPhy == BluetoothDevice.PHY_LE_2M,
                            enabled = isReady,
                            onClick = { viewModel.setPreferredPhy(BluetoothDevice.PHY_LE_2M_MASK, BluetoothDevice.PHY_LE_2M_MASK) },
                            label = { Text("2M High") }
                        )
                        FilterChip(
                            selected = state.phyInfo?.txPhy == BluetoothDevice.PHY_LE_CODED,
                            enabled = isReady,
                            onClick = { viewModel.setPreferredPhy(BluetoothDevice.PHY_LE_CODED_MASK, BluetoothDevice.PHY_LE_CODED_MASK) },
                            label = { Text("Coded LR") }
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = SubtleDivider)

                    // Bond + GATT Cache Refresh
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.refreshGattCache() },
                            enabled = isReady,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Clear Cache", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { viewModel.createBond() },
                            enabled = state.bondState == BluetoothDevice.BOND_NONE,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                if (state.bondState == BluetoothDevice.BOND_BONDED) "Bonded" else "Pair / Bond",
                                fontSize = 12.sp
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = SubtleDivider)

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Reconnect", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text("Retry link automatically on unexpected drop", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        }
                        Switch(
                            checked = state.autoReconnect,
                            onCheckedChange = { viewModel.toggleAutoReconnect(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = OnAccentDark,
                                checkedTrackColor = CyanAccent
                            )
                        )
                    }
                }

                // Connect / Disconnect CTA
                NeuPrimaryButton(
                    text = if (isDisconnectedOrError) "CONNECT TO DEVICE" else "DISCONNECT",
                    icon = if (isDisconnectedOrError) Icons.Default.BluetoothConnected else Icons.Default.LinkOff,
                    containerColor = if (isDisconnectedOrError) CyanAccent else ErrorRed.copy(alpha = 0.16f),
                    contentColor = if (isDisconnectedOrError) OnAccentDark else ErrorRed,
                    onClick = { if (isDisconnectedOrError) viewModel.connect() else viewModel.disconnect() }
                )

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun HudMetric(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Spacer(modifier = Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.titleSmall, fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold, color = color)
    }
}

@Composable
private fun ModuleTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    color: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    NeuCard(
        modifier = modifier,
        cornerRadius = 18.dp,
        accentGlow = if (enabled) color.copy(alpha = 0.45f) else null,
        enabled = enabled,
        onClick = onClick,
        contentPadding = PaddingValues(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .background(
                    if (enabled) color.copy(alpha = 0.15f) else SurfaceVariant,
                    RoundedCornerShape(12.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (enabled) color else TextMuted,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = if (enabled) TextPrimary else TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
