package com.praisetechzw.meterprobe.ui.screen.dashboard

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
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

@Composable
fun DashboardScreen(
    navController: NavController,
    bleRepository: BleRepository,
    viewModel: DashboardViewModel = viewModel(factory = DashboardViewModel.Factory(bleRepository))
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    LaunchedEffect(Unit) {
        viewModel.refreshAdapterState()
    }

    ProbeBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "METERPROBE",
                        style = MaterialTheme.typography.displaySmall,
                        fontSize = 26.sp,
                        color = TextPrimary,
                        letterSpacing = 0.8.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    StatusPill(
                        text = when {
                            !state.isBluetoothEnabled -> "BT RADIO OFF"
                            state.connectionState is ConnectionState.Ready -> "GATT LINK ACTIVE"
                            state.isScanning -> "SCANNING AIRWAVES"
                            else -> "RADIO STANDBY"
                        },
                        color = when {
                            !state.isBluetoothEnabled -> ErrorRed
                            state.connectionState is ConnectionState.Ready -> TxGreen
                            state.isScanning -> CyanAccent
                            else -> TextMuted
                        },
                        showDot = true
                    )
                }

                NeuIconButton(
                    icon = if (state.isBluetoothEnabled) Icons.Default.Bluetooth else Icons.Default.BluetoothDisabled,
                    contentDescription = "Bluetooth Radio Status",
                    activeColor = if (state.isBluetoothEnabled) CyanAccent else ErrorRed,
                    onClick = {
                        if (!state.isBluetoothEnabled) {
                            try {
                                context.startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                            } catch (_: Exception) {}
                        } else {
                            navController.navigate(BottomNavItem.Scan.route)
                        }
                    }
                )
            }

            // Active Connection Live Banner
            if (state.connectionState is ConnectionState.Ready && state.activeDeviceAddress != null) {
                NeuCard(
                    accentGlow = TxGreen,
                    onClick = {
                        navController.navigate("device/${Uri.encode(state.activeDeviceAddress!!)}")
                    },
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .background(TxGreen.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                                .border(1.dp, TxGreen.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.BluetoothConnected, contentDescription = null, tint = TxGreen)
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.activeDeviceName ?: "Connected Device",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "MTU ${state.mtu}B  •  ${state.serviceCount} Services" +
                                    (state.phyInfo?.let { "  •  ${it.txLabel}/${it.rxLabel}" } ?: ""),
                                style = MaterialTheme.typography.labelSmall,
                                color = TxGreen
                            )
                        }
                        if (state.remoteRssi != null) {
                            SignalStrengthMeter(rssi = state.remoteRssi!!)
                        } else {
                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = TxGreen)
                        }
                    }
                }
            }

            // Central Pulsing Radar Scan Orb
            RadarInitiatorOrb(
                isScanning = state.isScanning,
                isBluetoothEnabled = state.isBluetoothEnabled,
                onClick = { navController.navigate(BottomNavItem.Scan.route) }
            )

            // Real Telemetry Stat Grid
            SectionHeader(title = "Live Telemetry", icon = Icons.Default.Analytics)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TelemetryStatTile(
                    label = "Sessions",
                    value = "${state.sessionCount}",
                    icon = Icons.Default.History,
                    color = CyanAccent,
                    subtitle = "Recorded",
                    modifier = Modifier.weight(1f)
                )
                TelemetryStatTile(
                    label = "Packets",
                    value = "${state.totalLogCount}",
                    icon = Icons.Default.DataArray,
                    color = TxGreen,
                    subtitle = "TX / RX Logged",
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TelemetryStatTile(
                    label = "Favorites",
                    value = "${state.favoriteCount}",
                    icon = Icons.Default.Bookmark,
                    color = RxBlue,
                    subtitle = "Saved Cmds",
                    modifier = Modifier.weight(1f)
                )
                TelemetryStatTile(
                    label = "MTU Size",
                    value = if (state.connectionState is ConnectionState.Ready) "${state.mtu}B" else "${state.bondedCount}",
                    icon = if (state.connectionState is ConnectionState.Ready) Icons.Default.Speed else Icons.Default.Devices,
                    color = AmberWarn,
                    subtitle = if (state.connectionState is ConnectionState.Ready) "Active Channel" else "Paired Devices",
                    modifier = Modifier.weight(1f)
                )
            }

            // Quick Modules Grid
            SectionHeader(title = "Hardware Modules", icon = Icons.Default.Memory)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QuickModuleCard(
                    title = "GATT Tree",
                    subtitle = "Inspect Services",
                    icon = Icons.Default.AccountTree,
                    color = CyanAccent,
                    modifier = Modifier.weight(1f),
                    onClick = { navController.navigate("gatt") }
                )
                QuickModuleCard(
                    title = "Snapshot",
                    subtitle = "Read All State",
                    icon = Icons.Default.PhotoCamera,
                    color = TxGreen,
                    modifier = Modifier.weight(1f),
                    onClick = { navController.navigate("snapshot") }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QuickModuleCard(
                    title = "Protocol Lab",
                    subtitle = "HEX Injector",
                    icon = Icons.Default.Science,
                    color = VioletAccent,
                    modifier = Modifier.weight(1f),
                    onClick = { navController.navigate(BottomNavItem.Lab.route) }
                )
                QuickModuleCard(
                    title = "Evidence Logs",
                    subtitle = "Export CSV / TXT",
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    color = RxBlue,
                    modifier = Modifier.weight(1f),
                    onClick = { navController.navigate(BottomNavItem.Log.route) }
                )
            }

            // Last Session Resume Card
            if (state.lastDeviceAddress != null && state.connectionState !is ConnectionState.Ready) {
                SectionHeader(title = "Recent Target", icon = Icons.Default.History)
                NeuCard(
                    onClick = {
                        bleRepository.setSelectedDevice(
                            com.praisetechzw.meterprobe.data.model.SelectedBleDevice(
                                state.lastDeviceName ?: "BLE Device",
                                state.lastDeviceAddress!!
                            )
                        )
                        navController.navigate("device/${Uri.encode(state.lastDeviceAddress!!)}")
                    },
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Bluetooth,
                            contentDescription = null,
                            tint = CyanAccent,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                state.lastDeviceName ?: "Unknown Device",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                state.lastDeviceAddress!!,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                        StatusPill(text = "RECONNECT", color = CyanAccent)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun RadarInitiatorOrb(
    isScanning: Boolean,
    isBluetoothEnabled: Boolean,
    onClick: () -> Unit
) {
    val infinite = rememberInfiniteTransition(label = "radar_pulse")
    val pulseScale by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 1.24f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_scale"
    )
    val pulseAlpha by infinite.animateFloat(
        initialValue = 0.45f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_alpha"
    )

    val ringColor = if (isBluetoothEnabled) CyanAccent else ErrorRed

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        // Outer ambient pulse ring
        Box(
            modifier = Modifier
                .size(164.dp)
                .scale(if (isScanning) pulseScale else 1.08f)
                .border(
                    width = 1.5.dp,
                    color = ringColor.copy(alpha = if (isScanning) pulseAlpha else 0.14f),
                    shape = CircleShape
                )
        )

        // Tactile neumorphic orb
        Box(
            modifier = Modifier
                .size(152.dp)
                .shadow(
                    elevation = 18.dp,
                    shape = CircleShape,
                    ambientColor = NeuShadow,
                    spotColor = ringColor.copy(alpha = 0.35f)
                )
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(SurfaceElevated, DarkSurface, InsetWell)
                    )
                )
                .border(
                    width = 2.dp,
                    brush = Brush.sweepGradient(
                        listOf(ringColor, TxGreen, ringColor.copy(alpha = 0.35f), ringColor)
                    ),
                    shape = CircleShape
                )
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = if (isScanning) Icons.Default.BluetoothSearching else Icons.Default.Radar,
                    contentDescription = "Start Scan",
                    tint = ringColor,
                    modifier = Modifier.size(44.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = when {
                        !isBluetoothEnabled -> "ENABLE BT"
                        isScanning -> "SCANNING..."
                        else -> "START SCAN"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "BLE & CLASSIC",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }
    }
}

@Composable
private fun QuickModuleCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    NeuCard(
        modifier = modifier,
        cornerRadius = 18.dp,
        accentGlow = color.copy(alpha = 0.3f),
        onClick = onClick,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(color.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
