package com.praisetechzw.meterprobe

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.praisetechzw.meterprobe.data.model.ConnectionState
import com.praisetechzw.meterprobe.ui.navigation.AppNavigation
import com.praisetechzw.meterprobe.ui.navigation.BottomNavItem
import com.praisetechzw.meterprobe.ui.theme.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val app = (LocalContext.current.applicationContext as MeterProbeApp)
            val bleRepository = app.bleRepository
            val navController = rememberNavController()

            BleDiagnosticTheme {
                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val currentDestination = navBackStackEntry?.destination
                val connectionState by bleRepository.connectionState.collectAsState()
                val isScanning by bleRepository.isScanning.collectAsState()
                val isReady = connectionState is ConnectionState.Ready

                val items = remember {
                    listOf(
                        BottomNavItem.Dashboard,
                        BottomNavItem.Scan,
                        BottomNavItem.Lab,
                        BottomNavItem.Log,
                        BottomNavItem.Settings
                    )
                }
                val topLevelRoutes = remember(items) { items.map { it.route }.toSet() }
                val showBottomNav = currentDestination?.route in topLevelRoutes

                Scaffold(
                    containerColor = DarkBackground,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    bottomBar = {
                        if (showBottomNav) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(DarkSurface)
                            ) {
                                HorizontalDivider(thickness = 1.dp, color = NeuHighlight.copy(alpha = 0.35f))
                                NavigationBar(
                                    containerColor = DarkSurface,
                                    tonalElevation = 0.dp,
                                    windowInsets = WindowInsets.navigationBars
                                ) {
                                    items.forEach { item ->
                                        val selected = currentDestination?.hierarchy?.any {
                                            it.route?.startsWith(item.route) == true
                                        } == true

                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = {
                                                navController.navigate(item.route) {
                                                    popUpTo(navController.graph.findStartDestination().id) {
                                                        saveState = true
                                                    }
                                                    launchSingleTop = true
                                                    restoreState = true
                                                }
                                            },
                                            icon = {
                                                Box(contentAlignment = Alignment.TopEnd) {
                                                    Icon(
                                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                        contentDescription = item.title
                                                    )
                                                    if (item == BottomNavItem.Scan && isScanning) {
                                                        Box(
                                                            modifier = Modifier
                                                                .offset(x = 4.dp, y = (-2).dp)
                                                                .size(8.dp)
                                                                .background(CyanAccent, CircleShape)
                                                                .border(1.dp, DarkSurface, CircleShape)
                                                        )
                                                    } else if (item == BottomNavItem.Lab && isReady) {
                                                        Box(
                                                            modifier = Modifier
                                                                .offset(x = 4.dp, y = (-2).dp)
                                                                .size(8.dp)
                                                                .background(TxGreen, CircleShape)
                                                                .border(1.dp, DarkSurface, CircleShape)
                                                        )
                                                    }
                                                }
                                            },
                                            label = {
                                                Text(
                                                    text = item.title,
                                                    fontSize = 11.sp,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                                )
                                            },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = CyanAccent,
                                                selectedTextColor = CyanAccent,
                                                indicatorColor = CyanAccent.copy(alpha = 0.14f),
                                                unselectedIconColor = TextMuted,
                                                unselectedTextColor = TextMuted
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = if (showBottomNav) innerPadding.calculateBottomPadding() else 0.dp)
                    ) {
                        AppNavigation(navController, bleRepository)
                    }
                }
            }
        }
    }
}
