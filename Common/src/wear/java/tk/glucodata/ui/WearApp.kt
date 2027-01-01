package tk.glucodata.ui

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import tk.glucodata.ui.data.GlucoseRepository
import tk.glucodata.ui.screens.WearAlertEditScreen
import tk.glucodata.ui.screens.WearAlertsScreen
import tk.glucodata.ui.screens.WearAppearanceScreen
import tk.glucodata.ui.screens.WearGraphScreen
import tk.glucodata.ui.screens.WearHomeScreen
import tk.glucodata.ui.screens.WearQuickLogScreen
import tk.glucodata.ui.screens.WearSensorsScreen
import tk.glucodata.ui.screens.WearSettingsScreen
import tk.glucodata.ui.theme.WearJugglucoTheme

private const val WEAR_INACTIVITY_RESET_MS = 3 * 60_000L

object WearNavRoutes {
    const val HOME = "home"
    const val GRAPH = "graph"
    const val LOG = "log"
    const val SENSORS = "sensors"
    const val SETTINGS = "settings"
    const val ALERTS = "alerts"
    const val ALERT_EDIT = "alertEdit"
    const val APPEARANCE = "appearance"
}

@Composable
fun WearApp(
    repository: GlucoseRepository,
    onTriggerNfcScan: () -> Unit,
    onSyncPhone: () -> Unit,
    onOpenLegacyView: (() -> Unit)? = null
) {
    val navController = rememberSwipeDismissableNavController()
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val resetHomeNonce by WearComposeUiBridge.resetHomeNonce.collectAsState()
    var lastStoppedElapsed by remember { mutableLongStateOf(0L) }

    fun navigateSingleTop(route: String) {
        navController.navigate(route) {
            launchSingleTop = true
        }
    }

    fun returnToHome() {
        val currentRoute = navController.currentBackStackEntry?.destination?.route
        if (currentRoute != null && currentRoute != WearNavRoutes.HOME) {
            navController.popBackStack(WearNavRoutes.HOME, inclusive = false)
        }
    }

    // Re-launching from watch face / complication always returns cleanly to Home
    LaunchedEffect(resetHomeNonce) {
        if (resetHomeNonce > 0L) {
            returnToHome()
            scope.launch(Dispatchers.IO) { repository.refreshAll() }
        }
    }

    // Auto-return to Home after inactivity in background & refresh readings immediately on resume
    DisposableEffect(lifecycleOwner, navController, repository) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    lastStoppedElapsed = SystemClock.elapsedRealtime()
                }
                Lifecycle.Event.ON_START -> {
                    val stoppedAt = lastStoppedElapsed
                    if (stoppedAt > 0L) {
                        val elapsed = SystemClock.elapsedRealtime() - stoppedAt
                        if (elapsed >= WEAR_INACTIVITY_RESET_MS) {
                            returnToHome()
                        }
                        scope.launch(Dispatchers.IO) { repository.refreshAll() }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    WearJugglucoTheme {
        AppScaffold {
            SwipeDismissableNavHost(
                navController = navController,
                startDestination = WearNavRoutes.HOME
            ) {
                composable(WearNavRoutes.HOME) {
                    WearHomeScreen(
                        repository = repository,
                        onNavigateToGraph = { navigateSingleTop(WearNavRoutes.GRAPH) },
                        onNavigateToLog = { navigateSingleTop(WearNavRoutes.LOG) },
                        onNavigateToSensors = { navigateSingleTop(WearNavRoutes.SENSORS) },
                        onNavigateToSettings = { navigateSingleTop(WearNavRoutes.SETTINGS) },
                        onNavigateToAlerts = { navigateSingleTop(WearNavRoutes.ALERTS) }
                    )
                }

                composable(WearNavRoutes.GRAPH) {
                    WearGraphScreen(
                        repository = repository,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(WearNavRoutes.LOG) {
                    WearQuickLogScreen(
                        repository = repository,
                        onSaved = { navController.popBackStack() }
                    )
                }

                composable(WearNavRoutes.SENSORS) {
                    WearSensorsScreen(
                        repository = repository,
                        onTriggerNfcScan = onTriggerNfcScan,
                        onSyncPhone = onSyncPhone
                    )
                }

                composable(WearNavRoutes.SETTINGS) {
                    WearSettingsScreen(
                        repository = repository,
                        onOpenAlerts = { navigateSingleTop(WearNavRoutes.ALERTS) },
                        onOpenAppearance = { navigateSingleTop(WearNavRoutes.APPEARANCE) }
                    )
                }

                composable(WearNavRoutes.APPEARANCE) {
                    WearAppearanceScreen()
                }

                composable(WearNavRoutes.ALERTS) {
                    WearAlertsScreen(
                        repository = repository,
                        onEditRule = { id -> navigateSingleTop("${WearNavRoutes.ALERT_EDIT}/$id") }
                    )
                }

                composable("${WearNavRoutes.ALERT_EDIT}/{id}") { entry ->
                    val unit by repository.unit.collectAsState()
                    WearAlertEditScreen(
                        ruleId = entry.arguments?.getString("id").orEmpty(),
                        unit = unit,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }
}
