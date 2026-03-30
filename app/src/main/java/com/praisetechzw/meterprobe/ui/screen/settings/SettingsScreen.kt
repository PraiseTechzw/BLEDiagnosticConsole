package com.praisetechzw.meterprobe.ui.screen.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.praisetechzw.meterprobe.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    navController: NavController,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory())
) {
    val state by viewModel.uiState.collectAsState()
    val canPop = navController.previousBackStackEntry != null

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black) },
                navigationIcon = {
                    if (canPop) {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkBackground)
            )
        },
        containerColor = DarkBackground
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                Icons.Default.Settings,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = CyanAccent.copy(alpha = 0.5f)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text("Engine Configuration", fontWeight = FontWeight.Bold, color = Color.White)
            Text("v2.5 Stable Build", fontSize = 12.sp, color = CyanAccent)
            
            Spacer(modifier = Modifier.height(32.dp))
            
            SettingsCategory("DIAGNOSTIC ENGINE")
            SettingsItem("Logging Level", state.loggingLevel) {
                // In real app, show a dialog to pick level
            }
            SettingsItem("Automation Delay", state.automationDelay) {
                // In real app, show a dialog to pick delay (e.g. 100ms, 500ms, 1s)
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            
            SettingsCategory("FORENSIC UI")
            SettingsToggle("Forensic Theme", state.forensicTheme) {
                viewModel.toggleForensicTheme(it)
            }
            SettingsItem("Data Viewer Format", state.dataViewerFormat) {
                // Toggle between formats
                val next = if (state.dataViewerFormat.contains("HEX")) "ASCII ONLY" else "HEX / ASCII"
                viewModel.updateDataViewerFormat(next)
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            
            SettingsCategory("ANALYTICS")
            SettingsToggle("Auto-Snapshot", state.autoSnapshot) {
                viewModel.toggleAutoSnapshot(it)
            }
            SettingsItem("Retention Policy", state.retentionPolicy) {
                // Show policy options
            }
            
            Spacer(modifier = Modifier.weight(1f))
            
            Text("ENGINE: V2.5-STABLE", fontSize = 10.sp, color = CyanAccent, fontWeight = FontWeight.Black)
            Text("© 2026 PRAISETECHZW FORENSICS", fontSize = 10.sp, color = Color.DarkGray)
        }
    }
}

@Composable
fun SettingsCategory(label: String) {
    Text(
        label, 
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), 
        fontSize = 10.sp, 
        fontWeight = FontWeight.Black, 
        color = Color.Gray,
        letterSpacing = 1.sp
    )
}

@Composable
fun SettingsToggle(label: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Surface(
        color = DarkSurface,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { onToggle(!checked) }
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, modifier = Modifier.weight(1f), color = Color.White)
            Switch(
                checked = checked, 
                onCheckedChange = { onToggle(it) }, 
                colors = SwitchDefaults.colors(
                    checkedThumbColor = CyanAccent,
                    checkedTrackColor = CyanAccent.copy(alpha = 0.3f),
                    uncheckedThumbColor = Color.DarkGray,
                    uncheckedTrackColor = Color.Black
                )
            )
        }
    }
}

@Composable
fun SettingsItem(label: String, value: String, onClick: () -> Unit) {
    Surface(
        color = DarkSurface,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { onClick() }
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, modifier = Modifier.weight(1f), color = Color.Gray)
            Text(value, fontWeight = FontWeight.Bold, color = CyanAccent)
        }
    }
}

