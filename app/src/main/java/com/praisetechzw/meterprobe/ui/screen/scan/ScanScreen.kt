package com.praisetechzw.meterprobe.ui.screen.scan

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.praisetechzw.meterprobe.data.model.BleDevice
import com.praisetechzw.meterprobe.data.model.ClassicDeviceInfo
import com.praisetechzw.meterprobe.data.model.SelectedBleDevice
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.ui.components.*
import com.praisetechzw.meterprobe.ui.theme.*
import com.praisetechzw.meterprobe.util.GattUtils
import com.praisetechzw.meterprobe.util.TimestampUtils.toRelativeSeconds

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanScreen(
    navController: NavController,
    bleRepository: BleRepository,
    viewModel: ScanViewModel = viewModel(factory = ScanViewModel.Factory(bleRepository))
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    var query by remember { mutableStateOf("") }
    var uuidFilter by remember { mutableStateOf("") }
    var connectableOnly by remember { mutableStateOf(false) }
    var showFilters by remember { mutableStateOf(false) }
    var minRssi by remember { mutableFloatStateOf(-105f) }
    var permissionDenied by remember { mutableStateOf(false) }

    val requiredPermissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    fun hasPermissions(): Boolean = requiredPermissions.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result.values.all { it }
        permissionDenied = !granted
        if (granted) {
            if (state.activeTab == ScanTab.BLE) viewModel.toggleBleScan()
            else viewModel.toggleClassicDiscovery()
        }
    }

    val triggerScanAction = {
        if (hasPermissions()) {
            permissionDenied = false
            if (state.activeTab == ScanTab.BLE) viewModel.toggleBleScan()
            else viewModel.toggleClassicDiscovery()
        } else {
            permissionLauncher.launch(requiredPermissions)
        }
    }

    LaunchedEffect(Unit) {
        if (hasPermissions()) viewModel.refreshBondedDevices()
    }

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
                            Text("Radio Scanner", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                            Text(
                                text = if (state.activeTab == ScanTab.BLE) {
                                    if (state.isScanning) "BLE Active • ${state.devices.size} discovered" else "BLE Low Energy Probe"
                                } else {
                                    if (state.classicDiscovering) "Classic Discovery Active..." else "Classic BT / RFCOMM SPP"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.isScanning || state.classicDiscovering) CyanAccent else TextMuted
                            )
                        }
                    },
                    navigationIcon = {
                        if (navController.previousBackStackEntry != null) {
                            NeuIconButton(
                                icon = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                onClick = { navController.popBackStack() }
                            )
                        }
                    },
                    actions = {
                        if (state.activeTab == ScanTab.BLE) {
                            NeuIconButton(
                                icon = Icons.Default.Tune,
                                contentDescription = "Toggle Filters",
                                activeColor = if (showFilters || connectableOnly || uuidFilter.isNotBlank()) CyanAccent else null,
                                onClick = { showFilters = !showFilters }
                            )
                            NeuIconButton(
                                icon = Icons.Default.DeleteSweep,
                                contentDescription = "Clear Results",
                                onClick = { viewModel.clearResults() }
                            )
                        }
                        val active = if (state.activeTab == ScanTab.BLE) state.isScanning else state.classicDiscovering
                        NeuIconButton(
                            icon = if (active) Icons.Default.Stop else Icons.Default.BluetoothSearching,
                            contentDescription = if (active) "Stop Scan" else "Start Scan",
                            activeColor = if (active) ErrorRed else CyanAccent,
                            onClick = triggerScanAction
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
                NeuSegmentedControl(
                    options = listOf(ScanTab.BLE to "BLE LE", ScanTab.CLASSIC to "Classic / Paired"),
                    selected = state.activeTab,
                    onSelect = { viewModel.selectTab(it) }
                )

                // Adapter Disabled Banner
                if (!state.isBluetoothEnabled) {
                    NeuCard(
                        accentGlow = ErrorRed,
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.BluetoothDisabled, contentDescription = null, tint = ErrorRed)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Bluetooth is Off", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                Text("Enable the radio to scan nearby hardware.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                            }
                            TextButton(onClick = {
                                try {
                                    context.startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                                } catch (_: Exception) {}
                            }) {
                                Text("ENABLE", color = CyanAccent, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Permission Rationale Banner
                if (permissionDenied) {
                    NeuCard(
                        accentGlow = AmberWarn,
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = AmberWarn)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Permission Required", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                Text("Grant Nearby Devices access to discover hardware.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                            }
                            TextButton(onClick = { permissionLauncher.launch(requiredPermissions) }) {
                                Text("GRANT", color = AmberWarn, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Search bar + collapsible hardware filters
                if (state.activeTab == ScanTab.BLE) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Search name, MAC address...", color = TextMuted) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = CyanAccent) },
                        trailingIcon = if (query.isNotEmpty()) {
                            {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear", tint = TextMuted)
                                }
                            }
                        } else null,
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = InsetWell,
                            unfocusedContainerColor = InsetWell,
                            focusedBorderColor = CyanAccent,
                            unfocusedBorderColor = OutlineGray,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )

                    AnimatedVisibility(visible = showFilters) {
                        NeuCard(contentPadding = PaddingValues(14.dp)) {
                            OutlinedTextField(
                                value = uuidFilter,
                                onValueChange = { uuidFilter = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Service UUID Filter") },
                                placeholder = { Text("e.g. 180F, 6E40", color = TextMuted) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = InsetWell,
                                    unfocusedContainerColor = InsetWell,
                                    focusedBorderColor = CyanAccent,
                                    unfocusedBorderColor = OutlineGray
                                )
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                FilterChip(
                                    selected = connectableOnly,
                                    onClick = { connectableOnly = !connectableOnly },
                                    label = { Text("Connectable Only") },
                                    leadingIcon = {
                                        Icon(
                                            if (connectableOnly) Icons.Default.Check else Icons.Default.Link,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = TxGreen.copy(alpha = 0.16f),
                                        selectedLabelColor = TxGreen,
                                        selectedLeadingIconColor = TxGreen
                                    )
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                Text(
                                    "Min ${minRssi.toInt()} dBm",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanAccent
                                )
                            }
                            Slider(
                                value = minRssi,
                                onValueChange = { minRssi = it },
                                valueRange = -105f..-35f,
                                colors = SliderDefaults.colors(
                                    thumbColor = CyanAccent,
                                    activeTrackColor = CyanAccent,
                                    inactiveTrackColor = OutlineGray
                                )
                            )
                        }
                    }

                    if (state.isScanning) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(3.dp),
                            color = CyanAccent,
                            trackColor = SurfaceVariant
                        )
                    }

                    val filtered = remember(state.devices, query, uuidFilter, connectableOnly, minRssi) {
                        state.devices.filter { d ->
                            val matchQuery = query.isBlank() ||
                                d.name.contains(query, ignoreCase = true) ||
                                d.address.contains(query, ignoreCase = true)
                            val matchUuid = uuidFilter.isBlank() ||
                                d.advertisedServiceUuids?.any { it.toString().contains(uuidFilter, ignoreCase = true) } == true
                            val matchConn = !connectableOnly || d.isConnectable
                            val matchRssi = d.rssi >= minRssi.toInt()
                            matchQuery && matchUuid && matchConn && matchRssi
                        }
                    }

                    if (filtered.isEmpty()) {
                        EmptyStatePanel(
                            icon = if (state.isScanning) Icons.Default.BluetoothSearching else Icons.Default.Radar,
                            title = if (state.isScanning) "Listening for BLE packets..." else "No devices yet",
                            subtitle = if (state.isScanning) "Hold nearby Bluetooth hardware close or adjust filters."
                            else "Tap Scan to discover nearby BLE peripherals and smart meters.",
                            actionLabel = if (state.isScanning) "STOP SCAN" else "START BLE SCAN",
                            onAction = triggerScanAction,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(bottom = 24.dp)
                        ) {
                            items(filtered, key = { it.address }) { device ->
                                BleDeviceCard(
                                    device = device,
                                    onConnect = {
                                        bleRepository.setSelectedDevice(SelectedBleDevice(device.name, device.address))
                                        navController.navigate("device/${Uri.encode(device.address)}")
                                    }
                                )
                            }
                        }
                    }
                } else {
                    // Classic Bluetooth / Bonded Devices Tab
                    if (state.classicDiscovering) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(3.dp),
                            color = VioletAccent,
                            trackColor = SurfaceVariant
                        )
                    }

                    if (state.bondedDevices.isEmpty() && state.discoveredClassicDevices.isEmpty()) {
                        EmptyStatePanel(
                            icon = Icons.Default.SettingsBluetooth,
                            title = "No Classic devices found",
                            subtitle = "Pair a Classic SPP device in Android Settings or run discovery to inspect nearby radios.",
                            actionLabel = if (state.classicDiscovering) "STOP DISCOVERY" else "DISCOVER CLASSIC",
                            onAction = triggerScanAction,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(bottom = 24.dp)
                        ) {
                            if (state.bondedDevices.isNotEmpty()) {
                                item {
                                    SectionHeader(
                                        title = "Paired / Bonded Devices",
                                        icon = Icons.Default.Link,
                                        trailing = "${state.bondedDevices.size}"
                                    )
                                }
                                items(state.bondedDevices, key = { "b_${it.address}" }) { device ->
                                    ClassicDeviceCard(device) {
                                        bleRepository.setSelectedDevice(SelectedBleDevice(device.name, device.address))
                                        navController.navigate("classic/${Uri.encode(device.address)}")
                                    }
                                }
                            }
                            if (state.discoveredClassicDevices.isNotEmpty()) {
                                item {
                                    SectionHeader(
                                        title = "Discovered Nearby",
                                        icon = Icons.Default.BluetoothSearching,
                                        trailing = "${state.discoveredClassicDevices.size}"
                                    )
                                }
                                items(state.discoveredClassicDevices, key = { "d_${it.address}" }) { device ->
                                    ClassicDeviceCard(device) {
                                        bleRepository.setSelectedDevice(SelectedBleDevice(device.name, device.address))
                                        navController.navigate("classic/${Uri.encode(device.address)}")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BleDeviceCard(device: BleDevice, onConnect: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val isMeter = device.name.startsWith("IHM", ignoreCase = true)

    NeuCard(
        accentGlow = when {
            isMeter -> TxGreen
            device.bondState == BluetoothDevice.BOND_BONDED -> RxBlue
            else -> null
        },
        onClick = onConnect,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SignalStrengthMeter(
                rssi = device.rssi,
                modifier = Modifier.width(42.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = device.name.ifBlank { "Unnamed Device" },
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isMeter) {
                        Spacer(modifier = Modifier.width(6.dp))
                        StatusPill(text = "METER", color = TxGreen)
                    }
                }
                Text(
                    text = device.address,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (device.isConnectable) {
                        StatusPill(text = "CONNECT", color = TxGreen)
                    }
                    if (device.bondState == BluetoothDevice.BOND_BONDED) {
                        StatusPill(text = "BONDED", color = RxBlue)
                    }
                    val mfr = GattUtils.manufacturerName(device.manufacturerId)
                    if (mfr != null) {
                        StatusPill(text = mfr, color = AmberWarn)
                    } else if (!device.advertisedServiceUuids.isNullOrEmpty()) {
                        StatusPill(text = "${device.advertisedServiceUuids.size} SVC", color = CyanAccent)
                    }
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                IconButton(onClick = { expanded = !expanded }) {
                    Icon(
                        if (expanded) Icons.Default.ExpandLess else Icons.Default.Info,
                        contentDescription = "Inspect Advertisement",
                        tint = TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = device.lastSeenMs.toRelativeSeconds(),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    fontSize = 9.sp
                )
            }
        }

        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = 12.dp)) {
                HorizontalDivider(color = SubtleDivider)
                Spacer(modifier = Modifier.height(10.dp))
                NeuInsetWell(cornerRadius = 12.dp, contentPadding = PaddingValues(10.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (device.txPowerLevel != null) {
                            Text("TX Power: ${device.txPowerLevel} dBm", style = MaterialTheme.typography.labelSmall, color = CyanAccent)
                        }
                        if (device.primaryPhy != null) {
                            val phyName = when (device.primaryPhy) { 1 -> "LE 1M"; 3 -> "LE Coded"; else -> "PHY ${device.primaryPhy}" }
                            Text("Advertising PHY: $phyName", style = MaterialTheme.typography.labelSmall, color = TextGray)
                        }
                        if (!device.advertisedServiceUuids.isNullOrEmpty()) {
                            Text(
                                "UUIDs: ${device.advertisedServiceUuids.joinToString { GattUtils.shortUuid(it) }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = RxBlue
                            )
                        }
                        if (!device.manufacturerDataHex.isNullOrEmpty()) {
                            Text("Mfr Data: ${device.manufacturerDataHex}", style = MaterialTheme.typography.labelSmall, color = AmberWarn)
                        }
                        if (!device.rawAdvertisementHex.isNullOrEmpty()) {
                            Text(
                                "RAW ADV: ${device.rawAdvertisementHex.take(72)}${if (device.rawAdvertisementHex.length > 72) "..." else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ClassicDeviceCard(device: ClassicDeviceInfo, onClick: () -> Unit) {
    NeuCard(
        accentGlow = if (device.isBonded) VioletAccent else null,
        onClick = onClick,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(VioletAccent.copy(alpha = 0.14f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.SettingsBluetooth, contentDescription = null, tint = VioletAccent)
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = device.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(device.address, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill(text = device.deviceClass.uppercase(), color = VioletAccent)
                    if (device.isBonded) StatusPill(text = "PAIRED", color = TxGreen)
                    if (device.rssi != null) StatusPill(text = "${device.rssi} dBm", color = CyanAccent)
                }
            }
            Icon(Icons.Default.ChevronRight, contentDescription = "Open SPP Console", tint = TextMuted)
        }
    }
}
