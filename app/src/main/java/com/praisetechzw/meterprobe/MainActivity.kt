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
import com.praisetechzw.meterprobe.ui.theme.BleDiagnosticTheme
import kotlin.collections.listOf
import kotlin.collections.any

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val app = (LocalContext.current.applicationContext as MeterProbeApp)
            val bleRepository = app.bleRepository
            val navController = rememberNavController()
            
            BleDiagnosticTheme {
                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val currentDestination = navBackStackEntry?.destination
                
                // Only show bottom nav on top-level destinations
                val topLevelRoutes = listOf(
                    BottomNavItem.Dashboard.route,
                    BottomNavItem.Scan.route,
                    BottomNavItem.Lab.route,
                    BottomNavItem.Log.route,
                    BottomNavItem.Settings.route
                )
                val showBottomNav = currentDestination?.route in topLevelRoutes

                Scaffold(
                    bottomBar = {
                        if (showBottomNav) {
                                    NavigationBar(containerColor = DarkSurface) {
                                        val items = listOf(
                                            BottomNavItem.Dashboard,
                                            BottomNavItem.Scan, 
                                            BottomNavItem.Lab,
                                            BottomNavItem.Log,
                                            BottomNavItem.Settings
                                        )
                                        items.forEach { item ->
                                            NavigationBarItem(
                                                icon = { Icon(item.icon, contentDescription = item.title) },
                                                label = { Text(item.title) },
                                                selected = currentDestination?.hierarchy?.any { it.route?.startsWith(item.route) == true } == true,
                                                onClick = {
                                                    val route = item.route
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
