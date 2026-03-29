package com.praisetechzw.meterprobe.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Radar
import androidx.compose.ui.graphics.vector.ImageVector

sealed class BottomNavItem(
    val route: String,
    val title: String,
    val icon: ImageVector
) {
    object Scan : BottomNavItem("scan", "Scanner", Icons.Default.Radar)
    object Log : BottomNavItem("log", "Logs", Icons.Default.List)
    object Diagnostic : BottomNavItem("diagnostic/{address}", "Diagnostic", Icons.Default.Assessment)
    object Snapshot : BottomNavItem("snapshot", "Snapshot", Icons.Default.Assessment) // Re-using assessment icon for snapshot too
}
