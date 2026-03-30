package com.praisetechzw.meterprobe.ui.screen.scan

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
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
import com.praisetechzw.meterprobe.data.model.BleDevice
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.ui.theme.CyanAccent
import com.praisetechzw.meterprobe.ui.theme.DarkBackground
import com.praisetechzw.meterprobe.ui.theme.DarkSurface
import com.praisetechzw.meterprobe.ui.theme.OutlineGray
import com.praisetechzw.meterprobe.ui.theme.RxBlue
import com.praisetechzw.meterprobe.ui.theme.TxGreen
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
                title = {
                    Column {
                        Text("Protocol Scanner", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                        Text("Active BLE Forensic Signal Capture", style = MaterialTheme.typography.labelSmall, color = CyanAccent.copy(alpha = 0.6f))
                    }
                },
                navigationIcon = {
                    val canPop = navController.previousBackStackEntry != null
                    if (canPop) {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = { permissionLauncher.launch(permissions.toTypedArray()) },
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (state.isScanning) CyanAccent.copy(alpha = 0.1f) else Color.Transparent,
                            border = BorderStroke(1.dp, if (state.isScanning) CyanAccent else OutlineGray)
                        ) {
                            Icon(
                                if (state.isScanning) Icons.Default.BluetoothSearching else Icons.Default.Bluetooth,
                                contentDescription = "Scan",
                                tint = if (state.isScanning) CyanAccent else Color.Gray,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkBackground)
            )
        },
        containerColor = DarkBackground
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            
            // Search / Filter Header
            Surface(
                color = DarkSurface,
                shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
                tonalElevation = 4.dp
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    OutlinedTextField(
                        value = nameFilter,
                        onValueChange = { nameFilter = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Filter by Name, Address or Alias...", color = Color.DarkGray) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = CyanAccent) },
                        label = { Text("FILTER DEVICES") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyanAccent,
                            unfocusedBorderColor = OutlineGray,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )
                    
                    Spacer(modifier = Modifier.height(12.dp))
                    
                    OutlinedTextField(
                        value = serviceUuidFilter,
                        onValueChange = { serviceUuidFilter = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Service UUID (e.g. 180A)...", color = Color.DarkGray) },
                        leadingIcon = { Icon(Icons.Default.FilterList, contentDescription = null, tint = CyanAccent) },
                        label = { Text("ADVERTISED SERVICES") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyanAccent,
                            unfocusedBorderColor = OutlineGray,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }

            if (state.devices.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(48.dp),
                            color = if (state.isScanning) CyanAccent else Color.Transparent,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        Text(
                            if (state.isScanning) "SCANNING FREQUENCIES..." else "INACTIVE\nSTART SCAN TO DISCOVER DEVICES",
                            color = Color.DarkGray,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            style = androidx.compose.ui.text.TextStyle(textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        )
                    }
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

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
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

@Composable
fun DeviceItem(device: BleDevice, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, OutlineGray.copy(alpha = 0.5f))
    ) {
        Row(modifier = Modifier.padding(16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // Signal Strength Visualization
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(end = 12.dp)) {
                SignalStrengthBar(rssi = device.rssi)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "${device.rssi}", 
                    color = CyanAccent, 
                    fontWeight = FontWeight.Bold, 
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    device.name.ifBlank { "UNNAMED_DEVICE" }, 
                    fontWeight = FontWeight.Black, 
                    fontSize = 16.sp,
                    color = if (device.name.isEmpty()) Color.Gray else Color.White
                )
                Text(
                    device.address, 
                    fontSize = 11.sp, 
                    color = Color.Gray, 
                    fontFamily = FontFamily.Monospace
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (device.isConnectable) {
                        Surface(
                            shape = CircleShape,
                            color = TxGreen.copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, TxGreen.copy(alpha = 0.3f))
                        ) {
                            Text(
                                "CONNECTABLE", 
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                fontSize = 8.sp, 
                                fontWeight = FontWeight.Black,
                                color = TxGreen
                            )
                        }
                    }
                    
                    val serviceCount = device.advertisedServiceUuids?.size ?: 0
                    if (serviceCount > 0) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = RxBlue.copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, RxBlue.copy(alpha = 0.3f))
                        ) {
                            Text(
                                "$serviceCount SERVICES", 
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                fontSize = 8.sp, 
                                fontWeight = FontWeight.Black,
                                color = RxBlue
                            )
                        }
                    }
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Icon(
                    Icons.Default.ArrowForwardIos, 
                    contentDescription = null, 
                    modifier = Modifier.size(16.dp),
                    tint = CyanAccent.copy(alpha = 0.5f)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    device.lastSeenMs.toRelativeSeconds().uppercase(), 
                    fontSize = 9.sp, 
                    color = Color.DarkGray,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun SignalStrengthBar(rssi: Int) {
    val level = when {
        rssi > -60 -> 4
        rssi > -70 -> 3
        rssi > -80 -> 2
        rssi > -90 -> 1
        else -> 0
    }
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (i in 1..4) {
            val color = if (i <= level) CyanAccent else Color.DarkGray
            val height = (i * 4).dp
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(height)
                    .background(color, RoundedCornerShape(topStart = 1.dp, topEnd = 1.dp))
            )
        }
    }
}
