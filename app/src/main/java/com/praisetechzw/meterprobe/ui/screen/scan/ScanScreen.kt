package com.praisetechzw.meterprobe.ui.screen.scan

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.praisetechzw.meterprobe.data.model.BleDevice
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.ui.theme.CyanAccent
import com.praisetechzw.meterprobe.util.TimestampUtils.toRelativeSeconds

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanScreen(
    navController: NavController,
    bleRepository: BleRepository,
    viewModel: ScanViewModel = viewModel(factory = ScanViewModel.Factory(bleRepository))
) {
    val state by viewModel.uiState.collectAsState()
    var nameFilter by remember { mutableStateOf("") }
    var serviceUuidFilter by remember { mutableStateOf("") }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions.entries.all { it.value }
        if (granted) viewModel.toggleScan()
    }

    val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        listOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("MeterProbe Scanner") },
                actions = {
                    IconButton(onClick = {
                        permissionLauncher.launch(permissions.toTypedArray())
                    }) {
                        Icon(
                            if (state.isScanning) Icons.Default.BluetoothSearching else Icons.Default.Bluetooth,
                            contentDescription = "Scan",
                            tint = if (state.isScanning) CyanAccent else LocalContentColor.current
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            if (state.devices.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No devices found. Tap Bluetooth icon to scan.", color = Color.Gray)
                }
            } else {
                val filtered = state.devices.filter { device ->
                    val matchesName = if (nameFilter.isBlank()) true else
                        device.name.contains(nameFilter, ignoreCase = true) || device.address.contains(nameFilter, ignoreCase = true)

                    val matchesService = if (serviceUuidFilter.isBlank()) true else {
                        device.advertisedServiceUuids?.any { it.toString().contains(serviceUuidFilter, ignoreCase = true) } == true
                    }
                    matchesName && matchesService
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    TextField(
                        value = nameFilter,
                        onValueChange = { nameFilter = it },
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        placeholder = { Text("Filter by name or address") }
                    )

                    TextField(
                        value = serviceUuidFilter,
                        onValueChange = { serviceUuidFilter = it },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        placeholder = { Text("Filter by advertised service UUID (substring)") }
                    )

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        items(filtered) { device ->
                            DeviceItem(device) {
                                bleRepository.setSelectedDevice(
                                    com.praisetechzw.meterprobe.data.model.SelectedBleDevice(
                                        device.name,
                                        device.address
                                    )
                                )
                                navController.navigate("device/${device.address}")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DeviceItem(device: BleDevice, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(device.name, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    if (device.isTargetDevice) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            color = CyanAccent,
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                "METER",
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.Black
                            )
                        }
                    }
                }
                Text(device.address, fontSize = 12.sp, color = Color.Gray, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)

                val connectableLabel = if (device.isConnectable) "YES" else "NO"
                Text(
                    text = "Connectable: $connectableLabel",
                    fontSize = 11.sp,
                    color = Color.Gray
                )

                val servicesPreview = device.advertisedServiceUuids
                    ?.take(3)
                    ?.map { it.toString().take(8) + "..." } ?: emptyList()

                if (servicesPreview.isNotEmpty()) {
                    Text(
                        text = "Services: ${servicesPreview.joinToString(", ")}" +
                            if ((device.advertisedServiceUuids?.size ?: 0) > 3) " +${(device.advertisedServiceUuids?.size ?: 0) - 3}" else "",
                        fontSize = 11.sp,
                        color = CyanAccent
                    )
                }

                device.rawAdvertisementHex?.let { adv ->
                    Text(
                        text = "ADV HEX: ${adv.take(32)}${if (adv.length > 32) "..." else ""}",
                        fontSize = 10.sp,
                        color = Color.Gray,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${device.rssi} dBm", color = CyanAccent, fontWeight = FontWeight.Bold)
                Text(device.lastSeenMs.toRelativeSeconds(), fontSize = 10.sp, color = Color.Gray)
            }
        }
    }
}
