package com.praisetechzw.meterprobe.ui.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.ui.screen.classic.ClassicConsoleScreen
import com.praisetechzw.meterprobe.ui.screen.console.ConsoleScreen
import com.praisetechzw.meterprobe.ui.screen.dashboard.DashboardScreen
import com.praisetechzw.meterprobe.ui.screen.device.DeviceScreen
import com.praisetechzw.meterprobe.ui.screen.gattexplorer.GattExplorerScreen
import com.praisetechzw.meterprobe.ui.screen.log.LogScreen
import com.praisetechzw.meterprobe.ui.screen.protocollab.ProtocolLabScreen
import com.praisetechzw.meterprobe.ui.screen.scan.ScanScreen
import com.praisetechzw.meterprobe.ui.screen.settings.SettingsScreen
import com.praisetechzw.meterprobe.ui.screen.snapshot.SnapshotScreen
import com.praisetechzw.meterprobe.ui.screen.timeline.TimelineScreen

@Composable
fun AppNavigation(
    navController: NavHostController,
    bleRepository: BleRepository
) {
    NavHost(
        navController = navController,
        startDestination = BottomNavItem.Dashboard.route
    ) {
        composable(BottomNavItem.Dashboard.route) {
            DashboardScreen(navController, bleRepository)
        }
        composable(BottomNavItem.Scan.route) {
            ScanScreen(navController, bleRepository)
        }
        composable(BottomNavItem.Lab.route) {
            ProtocolLabScreen(navController, bleRepository)
        }
        composable(BottomNavItem.Log.route) {
            LogScreen(navController, bleRepository)
        }
        composable(BottomNavItem.Settings.route) {
            SettingsScreen(navController, bleRepository)
        }

        composable(
            route = "timeline/{sessionId}",
            arguments = listOf(navArgument("sessionId") { type = NavType.LongType })
        ) { backStackEntry ->
            val sessionId = backStackEntry.arguments?.getLong("sessionId") ?: 0L
            TimelineScreen(navController, sessionId, bleRepository)
        }

        composable(
            route = "device/{address}",
            arguments = listOf(navArgument("address") { type = NavType.StringType })
        ) { backStackEntry ->
            val address = Uri.decode(backStackEntry.arguments?.getString("address") ?: "")
            DeviceScreen(navController, address, bleRepository)
        }

        composable(
            route = "classic/{address}",
            arguments = listOf(navArgument("address") { type = NavType.StringType })
        ) { backStackEntry ->
            val address = Uri.decode(backStackEntry.arguments?.getString("address") ?: "")
            ClassicConsoleScreen(navController, address, bleRepository)
        }

        composable("gatt") {
            GattExplorerScreen(navController, bleRepository)
        }

        composable("snapshot") {
            SnapshotScreen(navController, bleRepository)
        }

        composable(
            route = "console?uuid={uuid}&service={service}",
            arguments = listOf(
                navArgument("uuid") { defaultValue = "" },
                navArgument("service") { defaultValue = "" }
            )
        ) { backStackEntry ->
            val uuid = backStackEntry.arguments?.getString("uuid") ?: ""
            val service = backStackEntry.arguments?.getString("service") ?: ""
            ConsoleScreen(navController, uuid, service, bleRepository)
        }
    }
}
