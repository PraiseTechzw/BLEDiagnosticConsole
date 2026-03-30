package com.praisetechzw.meterprobe.ui.screen.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.praisetechzw.meterprobe.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen() {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkBackground)
            )
        },
        containerColor = DarkBackground
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                Icons.Default.Settings,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = Color.DarkGray
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text("Engine Configuration", fontWeight = FontWeight.Bold, color = Color.White)
            Text("v2.5 Stable Build", fontSize = 12.sp, color = CyanAccent)
            
            Spacer(modifier = Modifier.height(32.dp))
            
            SettingsCategory("DIAGNOSTIC ENGINE")
            SettingsItem("Logging Level", "VERBOSE")
            SettingsItem("Automation Delay", "500ms")
            
            Spacer(modifier = Modifier.height(16.dp))
            
            SettingsCategory("FORENSIC UI")
            SettingsToggle("Forensic Theme", true)
            SettingsItem("Data Viewer Format", "HEX / ASCII")
            
            Spacer(modifier = Modifier.height(16.dp))
            
            SettingsCategory("ANALYTICS")
            SettingsToggle("Auto-Snapshot", false)
            SettingsItem("Retention Policy", "30 SESSIONS")
            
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
fun SettingsToggle(label: String, checked: Boolean) {
    Surface(
        color = DarkSurface,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, modifier = Modifier.weight(1f), color = Color.White)
            Switch(checked = checked, onCheckedChange = {}, colors = SwitchDefaults.colors(checkedThumbColor = CyanAccent))
        }
    }
}

@Composable
fun SettingsItem(label: String, value: String) {
    Surface(
        color = DarkSurface,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, modifier = Modifier.weight(1f), color = Color.Gray)
            Text(value, fontWeight = FontWeight.Bold, color = CyanAccent)
        }
    }
}
