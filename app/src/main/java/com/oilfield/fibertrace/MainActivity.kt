package com.oilfield.fibertrace

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.viewmodel.compose.viewModel
import com.oilfield.fibertrace.ui.MainViewModel
import com.oilfield.fibertrace.ui.screens.*
import com.oilfield.fibertrace.ui.theme.FiberTraceTheme
import com.oilfield.fibertrace.ui.theme.NavyPrimary
import com.oilfield.fibertrace.ui.theme.SafetyAmber

private enum class AppTab(val labelAr: String, val icon: ImageVector) {
    OTDR("القطع", Icons.Default.MyLocation),
    ROUTES("المسارات", Icons.Default.Route),
    MAP("الخريطة", Icons.Default.Map),
    FAULTS("الأعطال", Icons.Default.ReportProblem),
    TOOLS("الأدوات", Icons.Default.Build)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FiberTraceTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    FiberTraceRoot()
                }
            }
        }
    }
}

@Composable
private fun FiberTraceRoot(viewModel: MainViewModel = viewModel()) {
    var currentTab by remember { mutableStateOf(AppTab.OTDR) }
    var routeIdToOpen by remember { mutableStateOf<Long?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshLocationPermission()
    }

    LaunchedEffect(Unit) {
        viewModel.statusMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val requestLocation: () -> Unit = {
        locationPermissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar(
                containerColor = NavyPrimary,
                contentColor = Color.White
            ) {
                AppTab.entries.forEach { tab ->
                    val selected = currentTab == tab
                    NavigationBarItem(
                        selected = selected,
                        onClick = { currentTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.labelAr) },
                        label = {
                            Text(
                                text = tab.labelAr,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = NavyPrimary,
                            selectedTextColor = SafetyAmber,
                            indicatorColor = SafetyAmber,
                            unselectedIconColor = Color(0xFFCBD5E1),
                            unselectedTextColor = Color(0xFFCBD5E1)
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                AppTab.OTDR -> OtdrScreen(
                    viewModel = viewModel,
                    onRequestLocationPermission = requestLocation,
                    onNavigateToRoutes = { currentTab = AppTab.ROUTES },
                    onCreateFaultFromResult = { currentTab = AppTab.FAULTS }
                )
                AppTab.ROUTES -> RoutesScreen(
                    viewModel = viewModel,
                    initialRouteId = routeIdToOpen,
                    onRequestLocationPermission = requestLocation,
                    onClearInitialRoute = { routeIdToOpen = null }
                )
                AppTab.MAP -> MapScreen(
                    viewModel = viewModel,
                    onRequestLocationPermission = requestLocation,
                    onOpenRoute = { rId ->
                        routeIdToOpen = rId
                        currentTab = AppTab.ROUTES
                    }
                )
                AppTab.FAULTS -> FaultsScreen(viewModel = viewModel)
                AppTab.TOOLS -> ToolsScreen(viewModel = viewModel)
            }
        }
    }
}
