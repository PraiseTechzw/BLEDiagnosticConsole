package com.praisetechzw.meterprobe.ui.screen.gattexplorer

import android.bluetooth.BluetoothGattCharacteristic
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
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
import com.praisetechzw.meterprobe.data.model.CharacteristicInfo
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.ui.theme.CyanAccent
import com.praisetechzw.meterprobe.ui.theme.RxBlue
import com.praisetechzw.meterprobe.ui.theme.SurfaceVariant
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GattExplorerScreen(
    navController: NavController,
    bleRepository: BleRepository,
    viewModel: GattExplorerViewModel = viewModel(factory = GattExplorerViewModel.Factory(bleRepository))
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("GATT Explorer") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(modifier = Modifier.padding(padding).fillMaxSize().padding(horizontal = 16.dp)) {
            items(state.services) { service ->
                ServiceCard(service, viewModel, navController)
            }
            item { Spacer(modifier = Modifier.height(32.dp)) }
        }
    }
}

@Composable
fun ServiceCard(service: ServiceInfo, viewModel: GattExplorerViewModel, navController: NavController) {
    var expanded by remember { mutableStateOf(true) }

    Column(modifier = Modifier.padding(vertical = 8.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            onClick = { expanded = !expanded },
            color = SurfaceVariant,
            shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = if (expanded) 0.dp else 8.dp, bottomEnd = if (expanded) 0.dp else 8.dp)
        ) {
            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(service.name, fontWeight = FontWeight.Black, fontSize = 14.sp, color = CyanAccent)
                    Text(service.uuid.toString(), fontSize = 10.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, color = Color.Gray)
                }
                Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
            }
        }

        if (expanded) {
            Column(modifier = Modifier.background(MaterialTheme.colorScheme.surface).padding(8.dp)) {
                service.characteristics.forEach { char ->
                    CharacteristicItem(service.uuid, char, viewModel, navController)
                }
            }
        }
    }
}

@Composable
fun CharacteristicItem(serviceUuid: UUID, char: CharacteristicInfo, viewModel: GattExplorerViewModel, navController: NavController) {
    Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
        Text("UUID: ${char.uuid.toString().take(8)}...", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text(char.uuid.toString(), fontSize = 10.sp, color = Color.Gray, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
        
        Spacer(modifier = Modifier.height(4.dp))

        // Characteristic properties summary (derived from runtime discovery).
        val canRead = char.properties and BluetoothGattCharacteristic.PROPERTY_READ != 0
        val canWrite = (char.properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) ||
            (char.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0)
        val canNotify = char.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0
        val canIndicate = char.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0

        val propertySummary = buildString {
            if (canRead) append("READ ")
            if (canWrite) append("WRITE ")
            if (canNotify) append("NOTIFY ")
            if (canIndicate) append("INDICATE ")
        }.trim()
        if (propertySummary.isNotEmpty()) {
            Text("Properties: $propertySummary", color = Color.Gray, fontSize = 12.sp)
        }
        
        if (char.lastReadHex != null) {
            Surface(color = Color.Black, shape = RoundedCornerShape(4.dp)) {
                Text(
                    char.lastReadHex,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    color = RxBlue,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    fontSize = 12.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (canRead) {
                TextButton(
                    onClick = { viewModel.read(serviceUuid, char.uuid) },
                    modifier = Modifier.height(32.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                ) {
                    Text("READ", fontSize = 12.sp)
                }
            }

            if (canNotify) {
                TextButton(
                    onClick = { viewModel.toggleNotifications(serviceUuid, char.uuid, enabled = true) },
                    modifier = Modifier.height(32.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                ) {
                    Text("NOTIFY", fontSize = 12.sp)
                }
            }

            if (canIndicate) {
                TextButton(
                    onClick = { viewModel.enableIndications(serviceUuid, char.uuid) },
                    modifier = Modifier.height(32.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                ) {
                    Text("INDICATE", fontSize = 12.sp)
                }
            }

            if (canNotify || canIndicate) {
                TextButton(
                    onClick = { viewModel.disableCccd(serviceUuid, char.uuid) },
                    modifier = Modifier.height(32.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                ) {
                    Text("DISABLE", fontSize = 12.sp)
                }
            }

            if (canWrite) {
                TextButton(
                    onClick = {
                        navController.navigate("console?uuid=${char.uuid}&service=$serviceUuid")
                    },
                    modifier = Modifier.height(32.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                ) {
                    Text("WRITE", fontSize = 12.sp)
                }
            }
        }

        if (char.descriptors.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text("Descriptors:", color = Color.Gray, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            char.descriptors.forEach { desc ->
                Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            desc.uuid.toString(),
                            fontSize = 10.sp,
                            color = Color.Gray,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            desc.lastValueHex ?: "--",
                            fontSize = 10.sp,
                            color = RxBlue,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = { viewModel.readDescriptor(serviceUuid, char.uuid, desc.uuid) },
                            modifier = Modifier.height(28.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Text("READ", fontSize = 10.sp)
                        }
                    }
                }
            }
        }
        Divider(color = Color.DarkGray, modifier = Modifier.padding(top = 8.dp))
    }
}
