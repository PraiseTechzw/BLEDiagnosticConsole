package com.praisetechzw.meterprobe.ui.screen.console

import android.bluetooth.BluetoothGattCharacteristic
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Upload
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
import com.praisetechzw.meterprobe.ui.theme.DarkBackground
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
                title = { 
                    Column {
                        Text("Write Console", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                        Text("Interactive forensic injection", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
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
        Column(modifier = Modifier.padding(padding).fillMaxSize().padding(horizontal = 20.dp)) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceVariant.copy(alpha = 0.3f)),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("TARGET CHARACTERISTIC", style = MaterialTheme.typography.labelSmall, color = CyanAccent, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(uuid, fontWeight = FontWeight.Black, fontSize = 14.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("SERVICE: $service", color = Color.Gray, fontSize = 10.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                }
            }
            
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = state.hexInput,
                onValueChange = { viewModel.updateHex(it) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("e.g. 00 01 AB FF", color = Color.DarkGray) },
                label = { Text("PAYLOAD (HEX STRING)") },
                supportingText = {
                    if (!state.isHexValid) Text("Invalid HEX format detected", color = ErrorRed)
                },
                isError = !state.isHexValid,
                shape = RoundedCornerShape(12.dp),
                textStyle = androidx.compose.ui.text.TextStyle(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, fontSize = 16.sp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.Black.copy(alpha = 0.2f),
                    unfocusedContainerColor = Color.Transparent,
                    focusedBorderColor = CyanAccent,
                    unfocusedBorderColor = Color.DarkGray.copy(alpha = 0.5f),
                    focusedTextColor = CyanAccent,
                    unfocusedTextColor = CyanAccent
                )
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text("QUICK INJECT", style = MaterialTheme.typography.labelSmall, color = Color.Gray, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                listOf("00", "01", "00 01", "01 00", "FF", "FF FF").forEach { phrase ->
                    SuggestionChip(
                        onClick = { viewModel.updateHex(phrase) },
                        label = { Text(phrase, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, fontSize = 12.sp) },
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = SurfaceVariant.copy(alpha = 0.5f),
                            labelColor = CyanAccent
                        ),
                        border = null,
                        shape = RoundedCornerShape(8.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text("GATT WRITE PARAMETERS", style = MaterialTheme.typography.labelSmall, color = Color.Gray, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                color = SurfaceVariant.copy(alpha = 0.2f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    WriteTypeOption(
                        label = "WITH RESPONSE",
                        selected = state.writeType == BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT,
                        onClick = { viewModel.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) },
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    WriteTypeOption(
                        label = "NO RESPONSE",
                        selected = state.writeType == BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE,
                        onClick = { viewModel.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            Button(
                onClick = { viewModel.requestSend() },
                modifier = Modifier.fillMaxWidth().height(60.dp).padding(bottom = 8.dp),
                shape = RoundedCornerShape(16.dp),
                enabled = state.isHexValid && state.hexInput.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyanAccent, 
                    contentColor = DarkBackground,
                    disabledContainerColor = Color.DarkGray.copy(alpha = 0.3f),
                    disabledContentColor = Color.Gray
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 8.dp)
            ) {
                Icon(Icons.Default.Upload, contentDescription = null)
                Spacer(modifier = Modifier.width(12.dp))
                Text("EXECUTE INJECTION", fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
            }
        }
    }
}

@Composable
fun WriteTypeOption(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        color = if (selected) CyanAccent.copy(alpha = 0.1f) else Color.Transparent,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, if (selected) CyanAccent else Color.Transparent)
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            RadioButton(selected = selected, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = CyanAccent))
            Spacer(modifier = Modifier.width(4.dp))
            Text(label, fontSize = 10.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, color = if (selected) Color.White else Color.Gray)
        }
    }
}
