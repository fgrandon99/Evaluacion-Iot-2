package com.example.iot2.ui.navigation

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.iot2.ui.screens.DashboardScreen
import com.example.iot2.ui.screens.HistoryScreen
import com.example.iot2.ui.screens.LoginScreen
import com.example.iot2.ui.screens.MonitoringScreen
import com.example.iot2.ui.state.IoTViewModel

private enum class MainTab(
    val route: String,
    val title: String,
    val navLabel: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DASHBOARD(
        route = "dashboard",
        title = "Panel principal",
        navLabel = "Panel",
        selectedIcon = Icons.Rounded.Lightbulb,
        unselectedIcon = Icons.Outlined.Lightbulb
    ),
    MONITORING(
        route = "monitoring",
        title = "Monitoreo",
        navLabel = "Monitoreo",
        selectedIcon = Icons.Rounded.Sensors,
        unselectedIcon = Icons.Outlined.Sensors
    ),
    HISTORY(
        route = "history",
        title = "Historial",
        navLabel = "Historial",
        selectedIcon = Icons.Rounded.History,
        unselectedIcon = Icons.Outlined.History
    )
}

@Composable
fun LuminaIoTApp(
    viewModel: IoTViewModel = viewModel()
) {
    val loginState by viewModel.loginUiState.collectAsStateWithLifecycle()
    val deviceState by viewModel.deviceState.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val historyFilter by viewModel.historyFilter.collectAsStateWithLifecycle()
    val pairedBluetoothDevices by viewModel.pairedBluetoothDevices.collectAsStateWithLifecycle()
    val discoveredBluetoothDevices by viewModel.discoveredBluetoothDevices.collectAsStateWithLifecycle()
    val isScanningBluetooth by viewModel.isScanningBluetooth.collectAsStateWithLifecycle()
    val savedWifiHost by viewModel.savedWifiHost.collectAsStateWithLifecycle()

    Crossfade(
        targetState = loginState.isAuthenticated,
        animationSpec = tween(durationMillis = 300),
        label = "authTransition"
    ) { isAuthenticated ->
        if (!isAuthenticated) {
            LoginScreen(
                uiState = loginState,
                onIdentifierChanged = viewModel::onIdentifierChanged,
                onPasswordChanged = viewModel::onPasswordChanged,
                onConfirmPasswordChanged = viewModel::onConfirmPasswordChanged,
                onToggleRegisterMode = viewModel::toggleRegisterMode,
                onSignInClick = viewModel::signIn
            )
        } else {
            AuthenticatedShell(
                signedInUser = loginState.signedInUser,
                onSignOut = viewModel::signOut,
                content = { navController, innerPadding ->
                    NavHost(
                        navController = navController,
                        startDestination = MainTab.DASHBOARD.route,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        composable(MainTab.DASHBOARD.route) {
                            DashboardScreen(
                                deviceState = deviceState,
                                pairedBluetoothDevices = pairedBluetoothDevices,
                                discoveredBluetoothDevices = discoveredBluetoothDevices,
                                isScanningBluetooth = isScanningBluetooth,
                                savedWifiHost = savedWifiHost,
                                hasBluetoothPermission = viewModel::hasBluetoothPermission,
                                hasBluetoothScanPermission = viewModel::hasBluetoothScanPermission,
                                isBluetoothEnabled = viewModel::isBluetoothEnabled,
                                onRefreshBluetoothDevices = {
                                    viewModel.refreshPairedBluetoothDevices()
                                },
                                onStartBluetoothDiscovery = viewModel::startBluetoothDiscovery,
                                onStopBluetoothDiscovery = viewModel::stopBluetoothDiscovery,
                                onConnectBluetooth = viewModel::connectBluetooth,
                                onConnectWifi = viewModel::connectWifi,
                                onEnableSimulatedMode = viewModel::enableSimulatedMode,
                                onDisconnect = viewModel::disconnect,
                                onTurnLightOn = viewModel::turnLightOn,
                                onTurnLightOff = viewModel::turnLightOff,
                                contentPadding = innerPadding
                            )
                        }
                        composable(MainTab.MONITORING.route) {
                            MonitoringScreen(
                                deviceState = deviceState,
                                onTogglePirState = viewModel::togglePirSensorState,
                                onSimulateMotion = viewModel::simulateMotion,
                                contentPadding = innerPadding
                            )
                        }
                        composable(MainTab.HISTORY.route) {
                            HistoryScreen(
                                entries = history,
                                selectedFilter = historyFilter,
                                onFilterSelected = viewModel::setHistoryFilter,
                                onClearHistory = viewModel::clearHistory,
                                contentPadding = innerPadding
                            )
                        }
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedShell(
    signedInUser: String?,
    onSignOut: () -> Unit,
    content: @Composable (androidx.navigation.NavHostController, androidx.compose.foundation.layout.PaddingValues) -> Unit
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val currentTab = MainTab.entries.find { it.route == currentRoute } ?: MainTab.DASHBOARD

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                CenterAlignedTopAppBar(
                    title = {
                        Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                            Text(
                                text = currentTab.title,
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!signedInUser.isNullOrBlank()) {
                                Text(
                                    text = signedInUser,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = onSignOut) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = "Cerrar sesión",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
            }
        },
        bottomBar = {
            Column {
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp
                ) {
                    MainTab.entries.forEach { tab ->
                        val selected = currentTab == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (!selected) {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.title
                                )
                            },
                            label = {
                                Text(
                                    text = tab.navLabel,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.surfaceVariant,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        content(navController, innerPadding)
    }
}
