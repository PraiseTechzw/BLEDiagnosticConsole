package com.praisetechzw.meterprobe.ui.screen.console

import android.bluetooth.BluetoothGattCharacteristic
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.ui.theme.CyanAccent
import com.praisetechzw.meterprobe.ui.theme.ErrorRed
import com.praisetechzw.meterprobe.ui.theme.SurfaceVariant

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

    if (state.showConfirmDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissConfirm() },
            title = { Text("Confirm Write") },
            text = { 
                Column {
                    Text("Are you sure you want to send this payload to the device?")
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(color = Color.Black, shape = RoundedCornerShape(4.dp)) {
                        Text(
                            state.hexInput, 
                            modifier = Modifier.padding(8.dp), 
                            color = CyanAccent, 
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.confirmSend() }) {
                    Text("CONFIRM", color = CyanAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissConfirm() }) {
                    Text("CANCEL")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Write Console") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp)) {
            Text("Target Characteristic:", color = Color.Gray, fontSize = 12.sp)
            Text(uuid, fontWeight = FontWeight.Black, fontSize = 14.sp)
            Text("Service: $service", color = Color.Gray, fontSize = 10.sp)
            
            Spacer(modifier = Modifier.height(24.dp))

            TextField(
                value = state.hexInput,
                onValueChange = { viewModel.updateHex(it) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Enter HEX e.g. 00 01 FF") },
                label = { Text("Payload (HEX)") },
                supportingText = {
                    if (!state.isHexValid) Text("Invalid HEX format", color = ErrorRed)
                },
                isError = !state.isHexValid,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = SurfaceVariant,
                    unfocusedContainerColor = SurfaceVariant,
                    focusedTextColor = CyanAccent,
                    unfocusedTextColor = CyanAccent
                )
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("00", "01", "01 00", "FF").forEach { phrase ->
                    OutlinedButton(
                        onClick = { viewModel.updateHex(phrase) },
                        modifier = Modifier.height(40.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Text(phrase, fontSize = 12.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text("Write Type:", color = Color.Gray, fontSize = 12.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(
                    selected = state.writeType == BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT,
                    onClick = { viewModel.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) }
                )
                Text("With Response", fontSize = 14.sp)
                Spacer(modifier = Modifier.width(16.dp))
                RadioButton(
                    selected = state.writeType == BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE,
                    onClick = { viewModel.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE) }
                )
                Text("Without Response", fontSize = 14.sp)
            }

            Spacer(modifier = Modifier.height(32.dp))

            Button(
                onClick = { viewModel.requestSend() },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(8.dp),
                enabled = state.isHexValid && state.hexInput.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = CyanAccent, contentColor = Color.Black)
            ) {
                Text("SEND PAYLOAD", fontWeight = FontWeight.Bold)
            }
        }
    }
}
