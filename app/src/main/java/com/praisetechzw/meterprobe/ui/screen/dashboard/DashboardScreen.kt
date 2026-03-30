package com.praisetechzw.meterprobe.ui.screen.dashboard

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ReceiptLong

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.ui.navigation.BottomNavItem
import com.praisetechzw.meterprobe.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    navController: NavController,
    bleRepository: BleRepository,
    viewModel: DashboardViewModel = viewModel(factory = DashboardViewModel.Factory(bleRepository))
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        containerColor = DarkBackground
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Forensic Hardware Aesthetic Header
            HeaderTerminal()

            Spacer(modifier = Modifier.height(32.dp))

            // Stats Dashboard
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                StatCard(
                    modifier = Modifier.weight(1f),
                    label = "SESSIONS",
                    value = "${state.sessionCount}",
                    icon = Icons.Default.History,
                    color = CyanAccent
                )
                StatCard(
                    modifier = Modifier.weight(1f),
                    label = "PACKETS",
                    value = "${state.totalLogCount}",
                    icon = Icons.Default.Dataset,
                    color = TxGreen
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                StatCard(
                    modifier = Modifier.weight(1f),
                    label = "FAVORITES",
                    value = "${state.favoriteCount}",
                    icon = Icons.Default.Star,
                    color = RxBlue
                )
                StatCard(
                    modifier = Modifier.weight(1f),
                    label = "UPTIME",
                    value = "99.9%",
                    icon = Icons.Default.Bolt,
                    color = Color.Yellow
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            // Primary Command
            MainScanInitiator {
                navController.navigate("scan")
            }

            Spacer(modifier = Modifier.weight(1f))

            // Quick Access Shelf
            QuickAccessShelf(navController)

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                "METERPROBE ENGINE // v2.5 STABLE",
                style = MaterialTheme.typography.labelSmall,
                color = Color.DarkGray,
                letterSpacing = 2.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
fun HeaderTerminal() {
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.Start) {
        Text(
            "METREPROBE CMD", 
            style = MaterialTheme.typography.headlineMedium, 
            fontWeight = FontWeight.Black,
            color = Color.White
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(TxGreen, CircleShape)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                "SECURE FORENSIC NODE ACTIVE // RSA-2048", 
                style = MaterialTheme.typography.labelSmall,
                color = TxGreen.copy(alpha = 0.7f),
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
fun StatCard(modifier: Modifier = Modifier, label: String, value: String, icon: ImageVector, color: Color) {
    Surface(
        modifier = modifier.height(100.dp),
        color = DarkSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.15f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(label, fontSize = 9.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(value, fontSize = 28.sp, fontWeight = FontWeight.Black, color = Color.White, fontFamily = FontFamily.Monospace)
        }
    }
}

@Composable
fun MainScanInitiator(onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            modifier = Modifier
                .size(160.dp)
                .clickable { onClick() },
            shape = CircleShape,
            color = DarkSurface,
            border = BorderStroke(2.dp, Brush.sweepGradient(listOf(CyanAccent, RxBlue, CyanAccent))),
            shadowElevation = 12.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                // Pulse effect can be added with animation
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Radar, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(48.dp))
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("START SCAN", fontWeight = FontWeight.Black, color = Color.White, fontSize = 14.sp)
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text("DISCOVER NEARBY FREQUENCIES", color = Color.Gray, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun QuickAccessShelf(navController: NavController) {
    Surface(
        color = DarkSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, OutlineGray.copy(alpha = 0.5f))
    ) {
        Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            QuickAction(Icons.Default.ReceiptLong, "LOGS") { navController.navigate(BottomNavItem.Log.route) }
            QuickAction(Icons.Default.Science, "LAB") { navController.navigate(BottomNavItem.Lab.route) }
            QuickAction(Icons.Default.Security, "MODES") { /* Navigation or dialog for security modes */ }
            QuickAction(Icons.Default.Settings, "SET") { navController.navigate(BottomNavItem.Settings.route) }
        }
    }
}

@Composable
fun QuickAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable { onClick() }.padding(horizontal = 8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.height(4.dp))
        Text(label, fontSize = 8.sp, color = Color.Gray, fontWeight = FontWeight.Black)
    }
}
