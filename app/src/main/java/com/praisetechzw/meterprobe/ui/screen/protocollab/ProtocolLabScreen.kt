package com.praisetechzw.meterprobe.ui.screen.protocollab

import android.bluetooth.BluetoothGattCharacteristic
import androidx.compose.animation.*
import androidx.compose.foundation.*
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.scale
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.praisetechzw.meterprobe.ui.navigation.BottomNavItem
import com.praisetechzw.meterprobe.data.db.FavoriteProtocolEntity
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.ui.theme.*
import com.praisetechzw.meterprobe.util.TimestampUtils.toReadableTimestamp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProtocolLabScreen(
    navController: NavController,
    bleRepository: BleRepository,
    viewModel: ProtocolLabViewModel = viewModel(factory = ProtocolLabViewModel.Factory(bleRepository))
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var showFavoriteDialog by remember { mutableStateOf(false) }
    var favoriteName by remember { mutableStateOf("") }

    if (state.showConfirmation) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissConfirmation() },
            title = { Text("UNVERIFIED PROTOCOL WRITE") },
            text = {
                Column {
                    Text(
                        "Executing manual writes may cause device instability or data loss. Proceed?",
                        color = ErrorRed
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Card(colors = CardDefaults.cardColors(containerColor = Color.Black)) {
                        Text(
                            state.payloadInput.ifEmpty { "[NULL]" },
                            modifier = Modifier.padding(12.dp),
                            color = CyanAccent,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.confirmSend() }) {
                    Text("EXECUTE", color = ErrorRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissConfirmation() }) {
                    Text("ABORT")
                }
            }
        )
    }

    if (showFavoriteDialog) {
        AlertDialog(
            onDismissRequest = { showFavoriteDialog = false },
            title = { Text("SAVE PROTOCOL FAVORITE") },
            text = {
                OutlinedTextField(
                    value = favoriteName,
                    onValueChange = { favoriteName = it },
                    label = { Text("Name label") },
                    placeholder = { Text("e.g. Energy Reading Command") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.saveToFavorites(favoriteName)
                    showFavoriteDialog = false
                    favoriteName = ""
                }) {
                    Text("SAVE", color = CyanAccent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showFavoriteDialog = false }) {
                    Text("CANCEL")
                }
            }
        )
    }

    val canPop = navController.previousBackStackEntry != null

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "Protocol Lab",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            "Active Forensics Terminal",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanAccent.copy(alpha = 0.6f)
                        )
                    }
                },
                navigationIcon = {
                    if (canPop) {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    } else {
                        IconButton(onClick = { }) {
                            Icon(
                                Icons.Default.Terminal,
                                contentDescription = null,
                                tint = CyanAccent
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.toggleExpertMode() }) {
                        Icon(
                            Icons.Default.VerifiedUser,
                            contentDescription = "Expert Mode",
                            tint = if (state.isExpertMode) CyanAccent else Color.Gray
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkBackground)
            )
        },
        containerColor = DarkBackground
    ) { padding ->
        if (state.services.isEmpty()) {
            Box(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.BluetoothDisabled,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = Color.DarkGray
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "NO ACTIVE DEVICE TARGET",
                        fontWeight = FontWeight.Black,
                        color = Color.White
                    )
                    Text(
                        "Connect to a device to enable lab functions",
                        fontSize = 12.sp,
                        color = Color.Gray
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(
                        onClick = { navController.navigate(BottomNavItem.Scan.route) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyanAccent,
                            contentColor = Color.Black
                        )
                    ) {
                        Text("SCAN DEVICES", fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            Column(modifier = Modifier.padding(padding).fillMaxSize()) {
                // Lab Console (Interactions)
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (state.interactions.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                if (state.isUartMode) {
                                    Card(
                                        colors = CardDefaults.cardColors(
                                            containerColor = CyanAccent.copy(
                                                alpha = 0.1f
                                            )
                                        ), modifier = Modifier.padding(bottom = 16.dp)
                                    ) {
                                        Text(
                                            "UART PROTOCOL DETECTED",
                                            modifier = Modifier.padding(
                                                horizontal = 12.dp,
                                                vertical = 4.dp
                                            ),
                                            color = CyanAccent,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Text(
                                    "INJECTION TERMINAL READY\nWAITING FOR DATA",
                                    color = Color.DarkGray,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    style = androidx.compose.ui.text.TextStyle(textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            items(state.interactions) { interaction ->
                                LabInteractionItem(interaction) {
                                    viewModel.replayInteraction(interaction)
                                }
                            }
                        }
                    }
                }

                // Command History (Phase 3)
                if (state.commandHistory.isNotEmpty()) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text(
                            "RECENT COMMANDS",
                            fontSize = 10.sp,
                            color = Color.Gray,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            state.commandHistory.forEach { log ->
                                AssistChip(
                                    onClick = { viewModel.updatePayload(log.payloadHex ?: "") },
                                    label = {
                                        Text(
                                            log.payloadHex?.take(8) ?: "...",
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp
                                        )
                                    },
                                    colors = AssistChipDefaults.assistChipColors(labelColor = CyanAccent)
                                )
                            }
                        }
                    }
                }

                // Controls Panel
                ControlPanel(
                    state = state,
                    onServiceSelect = { viewModel.selectService(it) },
                    onCharSelect = { viewModel.selectCharacteristic(it) },
                    onPayloadChange = { viewModel.updatePayload(it) },
                    onPayloadTypeSelect = { viewModel.setPayloadType(it) },
                    onWriteTypeSelect = { viewModel.setWriteType(it) },
                    onSend = { viewModel.requestSend() },
                    onFavorite = { showFavoriteDialog = true },
                    onLoadFavorite = { viewModel.loadFavorite(it) }
                )
            }
        }
    }

    @Composable
    fun LabInteractionItem(interaction: LabInteraction, onReplay: () -> Unit) {
        Column {
            Card(
                modifier = Modifier.fillMaxWidth().padding(end = 40.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceVariant.copy(alpha = 0.3f)),
                shape = RoundedCornerShape(
                    topStart = 4.dp,
                    topEnd = 16.dp,
                    bottomEnd = 16.dp,
                    bottomStart = 16.dp
                ),
                border = BorderStroke(1.dp, TxGreen.copy(alpha = 0.1f))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Upload,
                            contentDescription = null,
                            tint = TxGreen,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "WRITE COMMAND",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            color = TxGreen
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        IconButton(onClick = onReplay, modifier = Modifier.size(24.dp)) {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = "Replay",
                                tint = Color.Gray,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Text(
                        interaction.write.characteristicUuid?.take(8) ?: "--",
                        fontSize = 11.sp,
                        color = Color.Gray,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                    Text(
                        interaction.write.payloadHex ?: "",
                        color = Color.White,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp
                    )
                }
            }

            interaction.responses.forEach { response ->
                Spacer(modifier = Modifier.height(8.dp))
                Card(
                    modifier = Modifier.fillMaxWidth().padding(start = 40.dp),
                    colors = CardDefaults.cardColors(containerColor = RxBlue.copy(alpha = 0.05f)),
                    shape = RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 4.dp,
                        bottomEnd = 16.dp,
                        bottomStart = 16.dp
                    ),
                    border = BorderStroke(1.dp, RxBlue.copy(alpha = 0.1f))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Download,
                                contentDescription = null,
                                tint = RxBlue,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "GATT NOTIFICATION",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                color = RxBlue
                            )
                            if (interaction.isPending) {
                                Spacer(modifier = Modifier.width(8.dp))
                                LinearProgressIndicator(
                                    modifier = Modifier.width(20.dp).height(2.dp), color = RxBlue
                                )
                            }
                        }
                        Text(
                            response.payloadHex ?: "",
                            color = CyanAccent,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }
        }
    }

    @Composable
    fun ControlPanel(
        state: ProtocolLabUiState,
        onServiceSelect: (String?) -> Unit,
        onCharSelect: (String?) -> Unit,
        onPayloadChange: (String) -> Unit,
        onPayloadTypeSelect: (PayloadType) -> Unit,
        onWriteTypeSelect: (Int) -> Unit,
        onSend: () -> Unit,
        onFavorite: () -> Unit,
        onLoadFavorite: (FavoriteProtocolEntity) -> Unit
    ) {
        Surface(
            color = DarkSurface,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            tonalElevation = 8.dp
        ) {
            Column(modifier = Modifier.padding(16.dp).navigationBarsPadding()) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.favorites.forEach { fav ->
                        AssistChip(
                            onClick = { onLoadFavorite(fav) },
                            label = { Text(fav.name, fontSize = 10.sp) },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Star,
                                    contentDescription = null,
                                    modifier = Modifier.size(12.dp)
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                labelColor = CyanAccent,
                                leadingIconContentColor = CyanAccent
                            )
                        )
                    }
                    if (state.selectedCharacteristic != null) {
                        AssistChip(
                            onClick = onFavorite,
                            label = { Text("SAVE", fontSize = 10.sp) },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        DynamicSelector(
                            label = "Service",
                            options = state.services,
                            selected = state.selectedService,
                            onSelect = onServiceSelect
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        DynamicSelector(
                            label = "Characteristic",
                            options = state.characteristics[state.selectedService] ?: emptyList(),
                            selected = state.selectedCharacteristic,
                            onSelect = onCharSelect
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = state.payloadInput,
                    onValueChange = onPayloadChange,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Enter payload...", color = Color.DarkGray) },
                    label = { Text("COMMAND PAYLOAD") },
                    isError = !state.isHexValid,
                    trailingIcon = {
                        IconButton(
                            onClick = onSend,
                            enabled = state.selectedCharacteristic != null && state.isHexValid
                        ) {
                            Icon(
                                Icons.Default.Send,
                                contentDescription = null,
                                tint = if (state.isHexValid) CyanAccent else Color.Gray
                            )
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanAccent,
                        unfocusedTextColor = Color.White,
                        focusedTextColor = Color.White
                    )
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "MODE: ",
                        fontSize = 10.sp,
                        color = Color.Gray,
                        fontWeight = FontWeight.Bold
                    )
                    PayloadType.entries.forEach { type ->
                        TextButton(
                            onClick = { onPayloadTypeSelect(type) },
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Text(
                                type.name,
                                fontSize = 11.sp,
                                color = if (state.payloadType == type) CyanAccent else Color.Gray,
                                fontWeight = if (state.payloadType == type) FontWeight.Black else FontWeight.Normal
                            )
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        "RESPONSE: ",
                        fontSize = 10.sp,
                        color = Color.Gray,
                        fontWeight = FontWeight.Bold
                    )
                    Switch(
                        checked = state.writeType == BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT,
                        onCheckedChange = {
                            onWriteTypeSelect(if (it) BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT else BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE)
                        },
                        modifier = Modifier.scale(0.7f)
                    )
                }
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun DynamicSelector(
        label: String,
        options: List<String>,
        selected: String?,
        onSelect: (String) -> Unit
    ) {
        var expanded by remember { mutableStateOf(false) }

        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded }
        ) {
            OutlinedTextField(
                value = selected?.take(8) ?: "SELECT",
                onValueChange = {},
                readOnly = true,
                label = { Text(label, fontSize = 9.sp) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                modifier = Modifier.menuAnchor(),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedTextColor = Color.Gray,
                    focusedTextColor = Color.White,
                    focusedBorderColor = CyanAccent,
                    unfocusedBorderColor = Color.Gray.copy(alpha = 0.3f)
                ),
                textStyle = androidx.compose.ui.text.TextStyle(
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.background(DarkSurface)
            ) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                option,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        },
                        onClick = { onSelect(option); expanded = false }
                    )
                }
            }
        }
    }
}