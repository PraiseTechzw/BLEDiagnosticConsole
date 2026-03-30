package com.praisetechzw.meterprobe.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector

sealed class BottomNavItem(
    val route: String,
    val title: String,
    val icon: ImageVector
) {
    object Dashboard : BottomNavItem("dashboard", "Home", Icons.Default.Home)
    object Scan : BottomNavItem("scan", "Scanner", Icons.Default.Radar)
    object Lab : BottomNavItem("lab", "Lab", Icons.Default.Science)
    object Log : BottomNavItem("log", "Logs", Icons.AutoMirrored.Filled.ReceiptLong)
    object Settings : BottomNavItem("settings", "Settings", Icons.Default.Settings)
}
