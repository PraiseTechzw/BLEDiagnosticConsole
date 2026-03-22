package com.praisetechzw.meterprobe.ui.screen.snapshot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.ui.theme.CyanAccent
import com.praisetechzw.meterprobe.ui.theme.RxBlue
import com.praisetechzw.meterprobe.ui.theme.SurfaceVariant
import com.praisetechzw.meterprobe.util.TimestampUtils.toRelativeSeconds

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SnapshotScreen(
    navController: NavController,
    bleRepository: BleRepository,
    viewModel: SnapshotViewModel = viewModel(factory = SnapshotViewModel.Factory(bleRepository))
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Characteristic Snapshot") },
                actions = {
                    IconButton(onClick = { viewModel.readAll() }, enabled = !state.isReading) {
                        if (state.isReading) CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Default.Refresh, contentDescription = "Read All")
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp)) {
            Text("Sequential diagnostic read for proprietary UUIDs.", color = Color.Gray, fontSize = 12.sp)
            Spacer(modifier = Modifier.height(16.dp))
            
            LazyColumn(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                items(state.entries) { entry ->
                    SnapshotCard(entry)
                }
            }
            
            Spacer(modifier = Modifier.weight(1f))
            
            Button(
                onClick = { viewModel.readAll() },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(8.dp),
                enabled = !state.isReading,
                colors = ButtonDefaults.buttonColors(containerColor = CyanAccent, contentColor = Color.Black)
            ) {
                Text("READ ALL (200ms INTERVAL)", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun SnapshotCard(entry: SnapshotEntry) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = SurfaceVariant)
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(entry.label, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = CyanAccent)
                Text(entry.uuid.toString(), fontSize = 10.sp, color = Color.Gray, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
            }
            
            Column(horizontalAlignment = Alignment.End) {
                if (entry.hexValue != null) {
                    Text(
                        entry.hexValue, 
                        fontWeight = FontWeight.Black, 
                        fontSize = 18.sp, 
                        color = RxBlue, 
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                    )
                    Text(
                        entry.lastReadTimestamp?.toRelativeSeconds() ?: "", 
                        fontSize = 10.sp, 
                        color = Color.Gray
                    )
                } else {
                    Text("--", color = Color.Gray, fontWeight = FontWeight.Black, fontSize = 18.sp)
                }
            }
        }
    }
}
