package com.praisetechzw.meterprobe.ui.screen.protocollab

import android.bluetooth.BluetoothGattCharacteristic
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.praisetechzw.meterprobe.data.db.FavoriteProtocolEntity
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.ui.components.*
import com.praisetechzw.meterprobe.ui.navigation.BottomNavItem
import com.praisetechzw.meterprobe.ui.theme.*
import com.praisetechzw.meterprobe.util.GattUtils
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProtocolLabScreen(
    navController: NavController,
    bleRepository: BleRepository,
    viewModel: ProtocolLabViewModel = viewModel(factory = ProtocolLabViewModel.Factory(bleRepository))
) {
    val state by viewModel.uiState.collectAsState()
    var showFavoriteDialog by remember { mutableStateOf(false) }
    var favoriteName by remember { mutableStateOf("") }

    if (state.showConfirmation) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissConfirmation() },
            containerColor = DarkSurface,
            title = { Text("Confirm Protocol Write", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Sending raw bytes directly to hardware. Verify payload before executing.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AmberWarn
                    )
                    NeuInsetWell(cornerRadius = 12.dp, contentPadding = PaddingValues(10.dp)) {
                        Text(
                            state.payloadInput.ifEmpty { "[EMPTY]" },
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = MonoFontFamily,
                            color = CyanAccent
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.confirmSend() }) {
                    Text("EXECUTE", color = TxGreen, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissConfirmation() }) {
                    Text("CANCEL", color = TextMuted)
                }
            }
        )
    }

    if (showFavoriteDialog) {
        AlertDialog(
            onDismissRequest = { showFavoriteDialog = false },
            containerColor = DarkSurface,
            title = { Text("Save Favorite Command", color = TextPrimary) },
            text = {
                OutlinedTextField(
                    value = favoriteName,
                    onValueChange = { favoriteName = it },
                    label = { Text("Label") },
                    placeholder = { Text("e.g. Poll Meter Voltage") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.saveToFavorites(favoriteName)
                    showFavoriteDialog = false
                    favoriteName = ""
                }) { Text("SAVE", color = CyanAccent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showFavoriteDialog = false }) { Text("CANCEL", color = TextMuted) }
            }
        )
    }

    ProbeBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = {
                        Column {
                            Text("Protocol Lab", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                            Text(
                                if (state.isExpertMode) "Expert Mode (Instant Write)" else "Safe Mode (Confirm Writes)",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.isExpertMode) AmberWarn else TxGreen
                            )
                        }
                    },
                    actions = {
                        if (state.interactions.isNotEmpty()) {
                            NeuIconButton(
                                icon = Icons.Default.DeleteSweep,
                                contentDescription = "Clear Terminal",
                                onClick = { viewModel.clearInteractions() }
                            )
                        }
                        NeuIconButton(
                            icon = if (state.isExpertMode) Icons.Default.Bolt else Icons.Default.VerifiedUser,
                            contentDescription = "Toggle Expert Mode",
                            activeColor = if (state.isExpertMode) AmberWarn else TxGreen,
                            onClick = { viewModel.toggleExpertMode() }
                        )
                    }
                )
            }
        ) { padding ->
            if (state.services.isEmpty()) {
                EmptyStatePanel(
                    icon = Icons.Default.Science,
                    title = "No Active Target",
                    subtitle = "Connect to a BLE peripheral to unlock raw command injection, UART streaming, and saved command favorites.",
                    actionLabel = "OPEN SCANNER",
                    onAction = { navController.navigate(BottomNavItem.Scan.route) },
                    modifier = Modifier.padding(padding).fillMaxSize()
                )
            } else {
                Column(
                    modifier = Modifier
                        .padding(padding)
                        .imePadding()
                        .fillMaxSize()
                ) {
                    // Protocol Suggestion Hints
                    if (state.suggestions.isNotEmpty()) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            state.suggestions.take(2).forEach { suggestion ->
                                NeuCard(
                                    accentGlow = CyanAccent,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            suggestion.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextPrimary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(onClick = { viewModel.dismissSuggestion(suggestion.serviceUuid) }) {
                                            Icon(Icons.Default.Close, contentDescription = "Dismiss Hint", tint = TextMuted, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Interaction Terminal Stream
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (state.interactions.isEmpty()) {
                            EmptyStatePanel(
                                icon = Icons.Default.Terminal,
                                title = if (state.isUartMode) "UART Protocol Ready" else "Terminal Ready",
                                subtitle = "Pick a service and characteristic below, enter HEX / ASCII / BYTES, and transmit."
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(state.interactions, key = { it.id }) { interaction ->
                                    LabInteractionCard(interaction) {
                                        viewModel.replayInteraction(interaction)
                                    }
                                }
                            }
                        }
                    }

                    // Recent History Chips
                    if (state.commandHistory.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            state.commandHistory.forEach { log ->
                                AssistChip(
                                    onClick = { viewModel.updatePayload(log.payloadHex ?: "") },
                                    label = {
                                        Text(
                                            log.payloadHex?.take(12) ?: "...",
                                            fontFamily = MonoFontFamily,
                                            fontSize = 11.sp
                                        )
                                    }
                                )
                            }
                        }
                    }

                    // Bottom Control Dock
                    LabControlDock(
                        state = state,
                        onServiceSelect = { viewModel.selectService(it) },
                        onCharSelect = { viewModel.selectCharacteristic(it) },
                        onPayloadChange = { viewModel.updatePayload(it) },
                        onPayloadTypeSelect = { viewModel.setPayloadType(it) },
                        onWriteTypeSelect = { viewModel.setWriteType(it) },
                        onSend = { viewModel.requestSend() },
                        onSaveFavorite = { showFavoriteDialog = true },
                        onLoadFavorite = { viewModel.loadFavorite(it) },
                        onDeleteFavorite = { viewModel.deleteFavorite(it) }
                    )
                }
            }
        }
    }
}

@Composable
private fun LabInteractionCard(interaction: LabInteraction, onReplay: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        NeuCard(
            accentGlow = TxGreen.copy(alpha = 0.4f),
            modifier = Modifier.padding(end = 32.dp),
            contentPadding = PaddingValues(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusPill("TX WRITE", TxGreen, icon = Icons.Default.Upload)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    interaction.write.characteristicUuid?.let {
                        runCatching { GattUtils.shortUuid(UUID.fromString(it)) }.getOrDefault(it.take(8))
                    } ?: "--",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onReplay) {
                    Icon(Icons.Default.Refresh, contentDescription = "Replay Command", tint = CyanAccent, modifier = Modifier.size(18.dp))
                }
            }
            Text(
                interaction.write.payloadHex ?: "",
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            if (!interaction.write.payloadTextPreview.isNullOrEmpty()) {
                Text(
                    "ASC: ${interaction.write.payloadTextPreview}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }

        if (interaction.isPending && interaction.responses.isEmpty()) {
            Row(
                modifier = Modifier.padding(start = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 2.dp, color = RxBlue)
                Text("Awaiting notification reply...", style = MaterialTheme.typography.labelSmall, color = RxBlue)
            }
        }

        interaction.responses.forEach { rx ->
            NeuCard(
                accentGlow = RxBlue.copy(alpha = 0.4f),
                modifier = Modifier.padding(start = 32.dp),
                contentPadding = PaddingValues(12.dp)
            ) {
                StatusPill(rx.eventType, RxBlue, icon = Icons.Default.Download)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    rx.payloadHex ?: "",
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = CyanAccent
                )
                if (!rx.payloadTextPreview.isNullOrEmpty()) {
                    Text(
                        "ASC: ${rx.payloadTextPreview}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextGray
                    )
                }
            }
        }
    }
}

@Composable
private fun LabControlDock(
    state: ProtocolLabUiState,
    onServiceSelect: (String?) -> Unit,
    onCharSelect: (String?) -> Unit,
    onPayloadChange: (String) -> Unit,
    onPayloadTypeSelect: (PayloadType) -> Unit,
    onWriteTypeSelect: (Int) -> Unit,
    onSend: () -> Unit,
    onSaveFavorite: () -> Unit,
    onLoadFavorite: (FavoriteProtocolEntity) -> Unit,
    onDeleteFavorite: (FavoriteProtocolEntity) -> Unit
) {
    Surface(
        color = DarkSurface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        tonalElevation = 8.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Favorites strip
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                state.favorites.forEach { fav ->
                    InputChip(
                        selected = false,
                        onClick = { onLoadFavorite(fav) },
                        label = { Text(fav.name, fontSize = 11.sp) },
                        leadingIcon = { Icon(Icons.Default.Bookmark, contentDescription = null, modifier = Modifier.size(14.dp), tint = CyanAccent) },
                        trailingIcon = {
                            IconButton(
                                onClick = { onDeleteFavorite(fav) },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Delete Favorite", modifier = Modifier.size(14.dp), tint = TextMuted)
                            }
                        }
                    )
                }
                if (state.selectedCharacteristic != null && state.payloadInput.isNotBlank()) {
                    AssistChip(
                        onClick = onSaveFavorite,
                        label = { Text("SAVE CMD", fontSize = 11.sp) },
                        leadingIcon = { Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(14.dp)) }
                    )
                }
            }

            // Service / Characteristic Pickers with Friendly Names
            val serviceOptions = state.services.map {
                it.uuid.toString() to (it.name ?: GattUtils.shortUuid(it.uuid))
            }
            val charOptions = state.services
                .firstOrNull { it.uuid.toString() == state.selectedService }
                ?.characteristics?.map {
                    val tag = if (it.canWrite()) " [W]" else " [R]"
                    it.uuid.toString() to ((it.label ?: it.name ?: GattUtils.shortUuid(it.uuid)) + tag)
                } ?: emptyList()

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LabeledDropdown(
                    label = "Service",
                    options = serviceOptions,
                    selectedKey = state.selectedService,
                    onSelect = onServiceSelect,
                    modifier = Modifier.weight(1f)
                )
                LabeledDropdown(
                    label = "Characteristic",
                    options = charOptions,
                    selectedKey = state.selectedCharacteristic,
                    onSelect = onCharSelect,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = state.payloadInput,
                onValueChange = onPayloadChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Payload (${state.payloadType.name})") },
                placeholder = {
                    Text(
                        when (state.payloadType) {
                            PayloadType.HEX -> "e.g. 00 01 AB FF"
                            PayloadType.ASCII -> "e.g. AT+READ"
                            PayloadType.BYTES -> "e.g. 1, 0, 255"
                        },
                        color = TextMuted
                    )
                },
                isError = !state.isInputValid,
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                trailingIcon = {
                    IconButton(
                        onClick = onSend,
                        enabled = state.selectedCharacteristic != null && state.isInputValid && state.payloadInput.isNotBlank()
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send Payload",
                            tint = if (state.selectedCharacteristic != null && state.isInputValid && state.payloadInput.isNotBlank())
                                CyanAccent else TextMuted
                        )
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = InsetWell,
                    unfocusedContainerColor = InsetWell,
                    focusedBorderColor = CyanAccent,
                    unfocusedBorderColor = OutlineGray
                )
            )

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PayloadType.entries.forEach { mode ->
                    FilterChip(
                        selected = state.payloadType == mode,
                        onClick = { onPayloadTypeSelect(mode) },
                        label = { Text(mode.name, fontSize = 11.sp) }
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                FilterChip(
                    selected = state.writeType == BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT,
                    onClick = {
                        val next = if (state.writeType == BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
                            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                        else BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                        onWriteTypeSelect(next)
                    },
                    label = {
                        Text(
                            if (state.writeType == BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) "ACK" else "NO-ACK",
                            fontSize = 10.sp
                        )
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LabeledDropdown(
    label: String,
    options: List<Pair<String, String>>,
    selectedKey: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = options.firstOrNull { it.first == selectedKey }?.second ?: "Select"

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = selectedLabel,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label, fontSize = 10.sp) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = InsetWell,
                unfocusedContainerColor = InsetWell,
                focusedBorderColor = CyanAccent,
                unfocusedBorderColor = OutlineGray
            ),
            textStyle = MaterialTheme.typography.bodySmall
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(SurfaceElevated)
        ) {
            options.forEach { (key, display) ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(display, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(key.take(18), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                    },
                    onClick = {
                        onSelect(key)
                        expanded = false
                    }
                )
            }
        }
    }
}