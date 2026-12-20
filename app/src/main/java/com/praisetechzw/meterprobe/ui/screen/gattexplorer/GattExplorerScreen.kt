package com.praisetechzw.meterprobe.ui.screen.gattexplorer

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.ui.components.*
import com.praisetechzw.meterprobe.ui.theme.*
import com.praisetechzw.meterprobe.util.GattUtils
import com.praisetechzw.meterprobe.util.HexUtils.toDecodedNumbers
import com.praisetechzw.meterprobe.util.HexUtils.toPrintableAscii
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GattExplorerScreen(
    navController: NavController,
    bleRepository: BleRepository,
    viewModel: GattExplorerViewModel = viewModel(factory = GattExplorerViewModel.Factory(bleRepository))
) {
    val state by viewModel.uiState.collectAsState()
    var labelTarget by remember { mutableStateOf<EnrichedCharItem?>(null) }
    var labelDraft by remember { mutableStateOf("") }

    if (labelTarget != null) {
        AlertDialog(
            onDismissRequest = { labelTarget = null },
            containerColor = DarkSurface,
            title = { Text("Rename Characteristic", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(labelTarget!!.info.uuid.toString(), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    OutlinedTextField(
                        value = labelDraft,
                        onValueChange = { labelDraft = it },
                        label = { Text("Custom Label") },
                        placeholder = { Text("e.g. Active Energy kWh") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val target = labelTarget ?: return@TextButton
                    if (labelDraft.isNotBlank()) viewModel.saveLabel(target.info.uuid, labelDraft)
                    labelTarget = null
                }) {
                    Text("SAVE", color = CyanAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { labelTarget = null }) { Text("CANCEL", color = TextMuted) }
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
                            Text("GATT Explorer", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                            Text(
                                "${state.services.size} services • ${state.activeSubscriptions.size} active streams",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanAccent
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
                        NeuIconButton(
                            icon = Icons.Default.Refresh,
                            contentDescription = "Rediscover GATT Services",
                            activeColor = CyanAccent,
                            onClick = { viewModel.refreshServices() }
                        )
                    }
                )
            }
        ) { padding ->
            if (state.services.isEmpty()) {
                EmptyStatePanel(
                    icon = Icons.Default.AccountTree,
                    title = "No GATT Services Discovered",
                    subtitle = "Connect to a BLE peripheral to inspect its services, characteristics, and descriptors.",
                    actionLabel = "SCAN DEVICES",
                    onAction = { navController.navigate("scan") },
                    modifier = Modifier.padding(padding).fillMaxSize()
                )
            } else {
                LazyColumn(
                    modifier = Modifier.padding(padding).navigationBarsPadding().fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(state.services, key = { it.uuid.toString() }) { service ->
                        ServiceCard(
                            service = service,
                            viewModel = viewModel,
                            onRename = { ch ->
                                labelTarget = ch
                                labelDraft = ch.customLabel ?: ch.displayName
                            },
                            onWrite = { svcUuid, charUuid ->
                                navController.navigate("console?uuid=${Uri.encode(charUuid.toString())}&service=${Uri.encode(svcUuid.toString())}")
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ServiceCard(
    service: ServiceInfo,
    viewModel: GattExplorerViewModel,
    onRename: (EnrichedCharItem) -> Unit,
    onWrite: (UUID, UUID) -> Unit
) {
    var expanded by remember { mutableStateOf(true) }

    NeuCard(
        accentGlow = if (service.isNus) TxGreen else CyanAccent.copy(alpha = 0.25f),
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(service.name, style = MaterialTheme.typography.titleMedium, color = CyanAccent)
                    if (service.isNus) StatusPill("UART", TxGreen)
                }
                Text(service.uuid.toString(), style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }
            IconButton(onClick = { expanded = !expanded }) {
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse Service" else "Expand Service",
                    tint = TextGray
                )
            }
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.padding(top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                service.characteristics.forEach { ch ->
                    HorizontalDivider(color = SubtleDivider)
                    CharacteristicBlock(
                        serviceUuid = service.uuid,
                        item = ch,
                        viewModel = viewModel,
                        onRename = { onRename(ch) },
                        onWrite = { onWrite(service.uuid, ch.info.uuid) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CharacteristicBlock(
    serviceUuid: UUID,
    item: EnrichedCharItem,
    viewModel: GattExplorerViewModel,
    onRename: () -> Unit,
    onWrite: () -> Unit
) {
    val ch = item.info
    val canRead = GattUtils.isReadable(ch.properties)
    val canWrite = GattUtils.isAnyWritable(ch.properties)
    val canNotify = GattUtils.isNotifiable(ch.properties)
    val canIndicate = GattUtils.isIndicatable(ch.properties)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(item.displayName, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text(ch.uuid.toString(), style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }
            IconButton(onClick = onRename) {
                Icon(Icons.Default.Edit, contentDescription = "Rename Characteristic", tint = TextMuted, modifier = Modifier.size(18.dp))
            }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (canRead) StatusPill("READ", RxBlue)
            if (canWrite) StatusPill("WRITE", TxGreen)
            if (canNotify) StatusPill(if (item.isSubscribed) "NOTIFY ON" else "NOTIFY", if (item.isSubscribed) TxGreen else AmberWarn, showDot = item.isSubscribed)
            if (canIndicate) StatusPill("INDICATE", VioletAccent)
        }

        if (item.lastBytes != null) {
            val smart = GattUtils.decodeSmartSummary(ch.uuid, item.lastBytes)
            NeuInsetWell(cornerRadius = 12.dp, contentPadding = PaddingValues(10.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    if (smart != null) {
                        Text(smart, style = MaterialTheme.typography.bodyMedium, color = TxGreen, fontWeight = FontWeight.Bold)
                    }
                    Text("HEX: ${ch.lastReadHex ?: "--"}", style = MaterialTheme.typography.labelSmall, color = CyanAccent)
                    Text("ASC: ${item.lastBytes.toPrintableAscii()}", style = MaterialTheme.typography.labelSmall, color = TextGray)
                    Text("NUM: ${item.lastBytes.toDecodedNumbers()}", style = MaterialTheme.typography.labelSmall, color = AmberWarn)
                }
            }
        }

        // Action row with 48dp accessible touch targets
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (canRead) {
                FilledTonalButton(
                    onClick = { viewModel.read(serviceUuid, ch.uuid) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = RxBlue.copy(alpha = 0.14f),
                        contentColor = RxBlue
                    )
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("READ")
                }
            }
            if (canWrite) {
                FilledTonalButton(
                    onClick = onWrite,
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = TxGreen.copy(alpha = 0.14f),
                        contentColor = TxGreen
                    )
                ) {
                    Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("WRITE")
                }
            }
            if (canNotify) {
                FilledTonalButton(
                    onClick = {
                        if (item.isSubscribed) viewModel.disableCccd(serviceUuid, ch.uuid)
                        else viewModel.enableNotifications(serviceUuid, ch.uuid)
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = if (item.isSubscribed) ErrorRed.copy(alpha = 0.14f) else AmberWarn.copy(alpha = 0.14f),
                        contentColor = if (item.isSubscribed) ErrorRed else AmberWarn
                    )
                ) {
                    Icon(
                        if (item.isSubscribed) Icons.Default.NotificationsOff else Icons.Default.NotificationsActive,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (item.isSubscribed) "STOP" else "NOTIFY")
                }
            }
            if (canIndicate && !item.isSubscribed) {
                FilledTonalButton(
                    onClick = { viewModel.enableIndications(serviceUuid, ch.uuid) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = VioletAccent.copy(alpha = 0.14f),
                        contentColor = VioletAccent
                    )
                ) {
                    Text("INDICATE")
                }
            }
        }

        if (ch.descriptors.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            ch.descriptors.forEach { desc ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            GattUtils.getDescriptorName(desc.uuid),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextGray
                        )
                        Text(
                            "${GattUtils.shortUuid(desc.uuid)}  •  ${desc.lastValueHex ?: "--"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = RxBlue
                        )
                    }
                    TextButton(
                        onClick = { viewModel.readDescriptor(serviceUuid, ch.uuid, desc.uuid) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("READ", color = CyanAccent, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
