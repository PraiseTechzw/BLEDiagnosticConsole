package com.praisetechzw.meterprobe.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.ui.screen.console.ConsoleScreen
import com.praisetechzw.meterprobe.ui.screen.device.DeviceScreen
import com.praisetechzw.meterprobe.ui.screen.gattexplorer.GattExplorerScreen
import com.praisetechzw.meterprobe.ui.screen.log.LogScreen
import com.praisetechzw.meterprobe.ui.screen.scan.ScanScreen
import com.praisetechzw.meterprobe.ui.screen.snapshot.SnapshotScreen

@Composable
fun AppNavigation(
    navController: NavHostController,
    bleRepository: BleRepository
) {
    NavHost(
        navController = navController,
        startDestination = BottomNavItem.Scan.route
    ) {
        composable(BottomNavItem.Scan.route) {
            ScanScreen(navController, bleRepository)
        }
        composable(BottomNavItem.Log.route) {
            LogScreen(navController, bleRepository)
        }
        composable(BottomNavItem.Snapshot.route) {
            SnapshotScreen(navController, bleRepository)
        }

        composable(
            route = "device/{address}",
            arguments = listOf(navArgument("address") { type = NavType.StringType })
        ) { backStackEntry ->
            val address = backStackEntry.arguments?.getString("address") ?: ""
            DeviceScreen(navController, address, bleRepository)
        }

        composable("gatt") {
            GattExplorerScreen(navController, bleRepository)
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

        composable(
            route = "diagnostic/{address}",
            arguments = listOf(navArgument("address") { defaultValue = "none" })
        ) { backStackEntry ->
            val address = backStackEntry.arguments?.getString("address") ?: "none"
            com.praisetechzw.meterprobe.ui.screen.diagnostic.DiagnosticScreen(navController, address, bleRepository)
        }
    }
}
