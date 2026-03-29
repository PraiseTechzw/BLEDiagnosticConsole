package com.praisetechzw.meterprobe

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.praisetechzw.meterprobe.ui.navigation.AppNavigation
import com.praisetechzw.meterprobe.ui.navigation.BottomNavItem
import com.praisetechzw.meterprobe.ui.theme.DarkBackground
import com.praisetechzw.meterprobe.ui.theme.DarkSurface
import com.praisetechzw.meterprobe.ui.theme.MeterProbeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val app = (LocalContext.current.applicationContext as MeterProbeApp)
            val bleRepository = app.bleRepository
            val navController = rememberNavController()
            
            MeterProbeTheme {
                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val currentDestination = navBackStackEntry?.destination
                
                // Only show bottom nav on top-level destinations
                val showBottomNav = currentDestination?.route in listOf(
                    BottomNavItem.Scan.route,
                    BottomNavItem.Log.route,
                    BottomNavItem.Snapshot.route
                )

                Scaffold(
                    bottomBar = {
                        if (showBottomNav) {
                                    NavigationBar(containerColor = DarkSurface) {
                                        val selectedDevice by bleRepository.selectedDevice.collectAsState()
                                        val items = listOf(
                                            BottomNavItem.Scan, 
                                            BottomNavItem.Log, 
                                            BottomNavItem.Diagnostic,
                                            BottomNavItem.Snapshot
                                        )
                                        items.forEach { item ->
                                            NavigationBarItem(
                                                icon = { Icon(item.icon, contentDescription = item.title) },
                                                label = { Text(item.title) },
                                                selected = currentDestination?.hierarchy?.any { it.route?.startsWith(item.route) == true } == true,
                                                onClick = {
                                                    val route = if (item == BottomNavItem.Diagnostic) {
                                                        "diagnostic/${selectedDevice?.address ?: "none"}"
                                                    } else {
                                                        item.route
                                                    }
                                                    navController.navigate(route) {
                                                popUpTo(navController.graph.findStartDestination().id) {
                                                    saveState = true
                                                }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Surface(
                        modifier = Modifier.padding(
                            bottom = if (showBottomNav) innerPadding.calculateBottomPadding() else 0.dp
                        ),
                        color = DarkBackground
                    ) {
                        AppNavigation(navController, bleRepository)
                    }
                }
            }
        }
    }
}
