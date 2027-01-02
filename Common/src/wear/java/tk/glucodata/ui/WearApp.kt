package tk.glucodata.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.currentBackStackEntryAsState
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import tk.glucodata.ui.components.WearQuickLogPreferences
import tk.glucodata.ui.data.GlucoseRepository
import tk.glucodata.ui.screens.WearAlertEditScreen
import tk.glucodata.ui.screens.WearAlertsScreen
import tk.glucodata.ui.screens.WearAppearanceScreen
import tk.glucodata.ui.screens.WearGraphScreen
import tk.glucodata.ui.screens.WearHomeScreen
import tk.glucodata.ui.screens.WearQuickLogDialScreen
import tk.glucodata.ui.screens.WearQuickLogFavoriteScreen
import tk.glucodata.ui.screens.WearQuickLogScreen
import tk.glucodata.ui.screens.WearQuickLogSettingsScreen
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
    const val QUICK_LOG_SETTINGS = "quickLogSettings"
}

/** What goes around every screen: the theme, and on the home screen the swipe that leaves the app. */
@Composable
private fun WearAppFrame(atHome: Boolean, content: @Composable () -> Unit) {
    WearJugglucoTheme {
        SwipeToLeave(enabled = atHome, content = content)
    }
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
        }
    }

    // Watched from here rather than on the home screen, so a label that is deleted and replaced while
    // another screen is open is still noticed.
    LaunchedEffect(repository) {
        repository.labelConfig.collect { WearQuickLogPreferences.onLabels(it) }
    }

    // Auto-return to Home after inactivity in background. The repository reloads by itself when the
    // app comes back (GlucoseRepository.followVisibility), so nothing is refreshed from here.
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

    // The activity sends the whole app to the background on back (button, or a gesture the system
    // turns into one), which is only right on the home screen.
    val currentEntry by navController.currentBackStackEntryAsState()
    BackHandler(enabled = currentEntry != null && currentEntry?.destination?.route != WearNavRoutes.HOME) {
        navController.popBackStack()
    }

    WearAppFrame(atHome = currentEntry?.destination?.route == WearNavRoutes.HOME) {
        AppScaffold {
            SwipeDismissableNavHost(
                navController = navController,
                startDestination = WearNavRoutes.HOME
            ) {
                composable(WearNavRoutes.HOME) {
                    WearHomeScreen(
                        repository = repository,
                        onNavigateToGraph = { navigateSingleTop(WearNavRoutes.GRAPH) },
                        onLog = { label -> navigateSingleTop("${WearNavRoutes.LOG}/$label") },
                        onLogOther = { navigateSingleTop(WearNavRoutes.LOG) },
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
                        onLog = { label -> navigateSingleTop("${WearNavRoutes.LOG}/$label") }
                    )
                }

                composable("${WearNavRoutes.LOG}/{label}") { entry ->
                    WearQuickLogDialScreen(
                        repository = repository,
                        labelIndex = entry.arguments?.getString("label")?.toIntOrNull() ?: -1,
                        onDone = { returnToHome() }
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
                        onOpenAppearance = { navigateSingleTop(WearNavRoutes.APPEARANCE) },
                        onOpenQuickLog = { navigateSingleTop(WearNavRoutes.QUICK_LOG_SETTINGS) }
                    )
                }

                composable(WearNavRoutes.APPEARANCE) {
                    WearAppearanceScreen()
                }

                composable(WearNavRoutes.QUICK_LOG_SETTINGS) {
                    WearQuickLogSettingsScreen(
                        repository = repository,
                        onPickFavorite = { slot -> navigateSingleTop("${WearNavRoutes.QUICK_LOG_SETTINGS}/$slot") }
                    )
                }

                composable("${WearNavRoutes.QUICK_LOG_SETTINGS}/{slot}") { entry ->
                    WearQuickLogFavoriteScreen(
                        repository = repository,
                        slot = entry.arguments?.getString("slot")?.toIntOrNull() ?: 0,
                        onDone = { navController.popBackStack() }
                    )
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
