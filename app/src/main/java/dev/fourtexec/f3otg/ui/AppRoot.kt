package dev.fourtexec.f3otg.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dev.fourtexec.f3otg.probe.ProbeController
import dev.fourtexec.f3otg.ui.components.ExpressiveBackground
import dev.fourtexec.f3otg.ui.components.F3BottomBar
import dev.fourtexec.f3otg.ui.screens.AboutScreen
import dev.fourtexec.f3otg.ui.screens.HistoryScreen
import dev.fourtexec.f3otg.ui.screens.HomeScreen
import dev.fourtexec.f3otg.ui.screens.ProbeScreen

@Composable
fun AppRoot(viewModel: MainViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute == "devices" ||
        currentRoute == "history" ||
        currentRoute == "about"

    val context = LocalContext.current
    val notificationPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = {},
    )

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    ExpressiveBackground {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0f),
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (showBottomBar) {
                    F3BottomBar(
                        currentRoute = currentRoute,
                        onNavigate = { route ->
                            navController.navigate(route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                    )
                }
            },
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = "devices",
                modifier = Modifier.padding(innerPadding),
            ) {
                composable("devices") {
                    HomeScreen(
                        viewModel = viewModel,
                        onProbe = { drive ->
                            viewModel.selectDrive(drive)
                            ProbeController.resetIfFinished()
                            navController.navigate("probe")
                        },
                    )
                }

                composable("history") {
                    HistoryScreen(viewModel = viewModel)
                }

                composable("about") {
                    AboutScreen()
                }

                composable("probe") {
                    ProbeScreen(
                        viewModel = viewModel,
                        onBack = {
                            ProbeController.resetIfFinished()
                            navController.popBackStack()
                        },
                        onProbeAgain = {
                            ProbeController.resetIfFinished()
                        },
                    )
                }
            }
        }
    }
}
