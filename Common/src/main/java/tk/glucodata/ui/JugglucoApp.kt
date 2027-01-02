package tk.glucodata.ui

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import tk.glucodata.Applic
import tk.glucodata.R
import tk.glucodata.ui.components.AlertIndicatorAction
import tk.glucodata.ui.components.LogEntryEditor
import tk.glucodata.ui.components.MessageBar
import tk.glucodata.ui.components.NfcActivationOverlay
import tk.glucodata.ui.data.GlucoseRepository
import tk.glucodata.ui.data.SensorActivationState
import tk.glucodata.ui.model.LogRecord
import tk.glucodata.ui.model.LogType
import tk.glucodata.ui.model.NavigationTab
import tk.glucodata.ui.navigation.JugglucoBottomNavBar
import tk.glucodata.ui.navigation.JugglucoNavigationRail
import tk.glucodata.ui.screens.ExportScreen
import tk.glucodata.ui.screens.GlucoseScreen
import tk.glucodata.ui.screens.LogbookScreen
import tk.glucodata.ui.screens.MetricsGuideScreen
import tk.glucodata.ui.screens.SearchGlucoseScreen
import tk.glucodata.ui.screens.SensorCalibrationScreen
import tk.glucodata.ui.screens.SensorDetailScreen
import tk.glucodata.ui.screens.SensorsScreen
import tk.glucodata.ui.screens.SettingsScreen
import tk.glucodata.ui.screens.StatsScreen
import tk.glucodata.ui.screens.settings.AboutSettingsScreen
import tk.glucodata.ui.screens.settings.AlarmsSettingsScreen
import tk.glucodata.ui.screens.settings.BroadcastsSettingsScreen
import tk.glucodata.ui.screens.settings.CalibrationSettingsScreen
import tk.glucodata.ui.screens.settings.DataSettingsScreen
import tk.glucodata.ui.screens.settings.DisplaySettingsScreen
import tk.glucodata.ui.screens.settings.FloatingWidgetSettingsScreen
import tk.glucodata.ui.screens.settings.GarminConfigScreen
import tk.glucodata.ui.screens.settings.GarminShortcutsScreen
import tk.glucodata.ui.screens.settings.GarminStatusScreen
import tk.glucodata.ui.screens.settings.GlucoseTargetsSettingsScreen
import tk.glucodata.ui.screens.settings.HardwareSettingsScreen
import tk.glucodata.ui.screens.settings.IngredientsSettingsScreen
import tk.glucodata.ui.screens.settings.InsulinOnboardSettingsScreen
import tk.glucodata.ui.screens.settings.LanguageSettingsScreen
import tk.glucodata.ui.screens.settings.LibreViewSettingsScreen
import tk.glucodata.ui.screens.settings.LibreViewTreatmentsScreen
import tk.glucodata.ui.screens.settings.LogbookSettingsScreen
import tk.glucodata.ui.screens.settings.MetersSettingsScreen
import tk.glucodata.ui.screens.settings.MirrorConnectionEditScreen
import tk.glucodata.ui.screens.settings.MirrorSettingsScreen
import tk.glucodata.ui.screens.settings.SettingsDestination
import tk.glucodata.ui.screens.settings.TurnServerSettingsScreen
import tk.glucodata.ui.screens.settings.UploaderSettingsScreen
import tk.glucodata.ui.screens.settings.VoiceSettingsScreen
import tk.glucodata.ui.screens.settings.WatchSettingsScreen
import tk.glucodata.ui.screens.settings.WebServerSettingsScreen
import tk.glucodata.ui.theme.JugglucoTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JugglucoApp(
    repository: GlucoseRepository,
    onTriggerNfcScan: () -> Unit = {},
    onTriggerQrScan: () -> Unit = {},
    onOpenLegacyView: () -> Unit = {},
    onExportData: () -> Unit = {}
) {
    var selectedTab by rememberSaveable { mutableStateOf(NavigationTab.GLUCOSE) }
    var isExportScreenOpen by rememberSaveable { mutableStateOf(false) }
    var isFullLogbookOpen by rememberSaveable { mutableStateOf(false) }
    var isSearchScreenOpen by rememberSaveable { mutableStateOf(false) }
    var isMetricsGuideOpen by rememberSaveable { mutableStateOf(false) }
    var selectedSensorDetailPtr by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedSensorCalibrationPtr by rememberSaveable { mutableStateOf<Long?>(null) }
    var activeSettingsDestination by rememberSaveable { mutableStateOf<SettingsDestination?>(null) }
    var selectedMirrorIndex by rememberSaveable { mutableStateOf(-1) }
    var selectedGarminPeerId by rememberSaveable { mutableStateOf(-1L) }

    var showAddEntryScreen by rememberSaveable { mutableStateOf(false) }
    var editingLogEntry by remember { mutableStateOf<LogRecord?>(null) }
    var isFullscreenGraph by rememberSaveable { mutableStateOf(false) }
    var showHomeOverflowMenu by remember { mutableStateOf(false) }

    var searchMatches by remember { mutableStateOf<List<Long>>(emptyList()) }
    var searchSummaryText by remember { mutableStateOf("") }
    var pendingSearchJumpMillis by remember { mutableStateOf<Long?>(null) }

    val settingsScrollState = rememberScrollState()
    val context = LocalContext.current

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val systemDark = isSystemInDarkTheme()
    val displayConfig by repository.displayConfig.collectAsState()
    val unit by repository.unit.collectAsState()
    val glucoseRange by repository.range.collectAsState()
    val labelConfig by repository.labelConfig.collectAsState()
    val activationState by repository.sensorActivationState.collectAsState()

    var isDarkThemeOverride by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val darkTheme = isDarkThemeOverride ?: if (displayConfig.invertColors) true else systemDark

    val handleOpenExport = {
        isExportScreenOpen = true
    }

    val undoLabel = stringResource(R.string.action_undo)
    val isOnTopLevelSubTab = selectedTab != NavigationTab.GLUCOSE &&
        activeSettingsDestination == null &&
        !isExportScreenOpen &&
        !isFullLogbookOpen &&
        !isSearchScreenOpen &&
        !isMetricsGuideOpen &&
        selectedSensorDetailPtr == null &&
        selectedSensorCalibrationPtr == null &&
        !showAddEntryScreen &&
        editingLogEntry == null &&
        !isFullscreenGraph
    BackHandler(enabled = isOnTopLevelSubTab) {
        selectedTab = NavigationTab.GLUCOSE
    }
    val showWithUndo: (String, () -> Unit) -> Unit = { message, undo ->
        Applic.showMessage(message, undoLabel, undo)
    }

    JugglucoTheme(darkTheme = darkTheme) {
        Box(modifier = Modifier.fillMaxSize()) {
            when {
                showAddEntryScreen || editingLogEntry != null -> {
                    LogEntryEditor(
                        repository = repository,
                        entry = editingLogEntry,
                        onDismiss = {
                            showAddEntryScreen = false
                            editingLogEntry = null
                        },
                        onSaved = { message -> Applic.showMessage(message) },
                        onFeedbackWithUndo = showWithUndo
                    )
                }

                isExportScreenOpen -> {
                    ExportScreen(
                        repository = repository,
                        onNavigateBack = { isExportScreenOpen = false }
                    )
                }

                isFullLogbookOpen -> {
                    LogbookScreen(
                        repository = repository,
                        onOpenAddEntry = { showAddEntryScreen = true },
                        onClose = { isFullLogbookOpen = false },
                        onFeedbackWithUndo = showWithUndo
                    )
                }

                isSearchScreenOpen -> {
                    SearchGlucoseScreen(
                        unit = unit,
                        range = glucoseRange,
                        labels = labelConfig,
                        onNavigateBack = { isSearchScreenOpen = false },
                        onExecuteSearch = { under, above, label, keyword ->
                            val typeLabels = mapOf(
                                LogType.RAPID_INSULIN to context.getString(R.string.log_type_rapid_insulin),
                                LogType.BASAL_INSULIN to context.getString(R.string.log_type_basal_insulin),
                                LogType.CARBS to context.getString(R.string.log_type_carbs),
                                LogType.MEAL to context.getString(R.string.log_type_meal),
                                LogType.BLOOD_GLUCOSE to context.getString(R.string.log_type_finger_prick),
                                LogType.CUSTOM to context.getString(R.string.log_type_custom)
                            )
                            val matches = repository.searchGlucose(
                                label = label,
                                under = under,
                                above = above,
                                keyword = keyword,
                                typeLabels = typeLabels
                            )
                            isSearchScreenOpen = false
                            if (matches.isNotEmpty()) {
                                searchMatches = matches
                                searchSummaryText = when {
                                    under > 0f -> context.getString(R.string.lows_below, unit.format(under))
                                    above > 0f -> context.getString(R.string.highs_above, unit.format(above))
                                    keyword.isNotEmpty() -> keyword
                                    else -> context.getString(R.string.search)
                                }
                                pendingSearchJumpMillis = matches.last()
                                selectedTab = NavigationTab.GLUCOSE
                            } else {
                                Applic.showMessage(R.string.notfound)
                            }
                        }
                    )
                }

                isMetricsGuideOpen -> {
                    MetricsGuideScreen(
                        onNavigateBack = { isMetricsGuideOpen = false }
                    )
                }

                selectedSensorCalibrationPtr != null -> {
                    SensorCalibrationScreen(
                        repository = repository,
                        sensorPtr = selectedSensorCalibrationPtr!!,
                        onNavigateBack = { selectedSensorCalibrationPtr = null }
                    )
                }

                selectedSensorDetailPtr != null -> {
                    SensorDetailScreen(
                        repository = repository,
                        sensorPtr = selectedSensorDetailPtr!!,
                        onOpenCalibration = { sensor -> selectedSensorCalibrationPtr = sensor.sensorPtr },
                        onNavigateBack = { selectedSensorDetailPtr = null }
                    )
                }

                activeSettingsDestination != null -> {
                    when (activeSettingsDestination) {
                        SettingsDestination.GLUCOSE_TARGETS -> GlucoseTargetsSettingsScreen(
                            repository = repository,
                            onNavigateBack = { activeSettingsDestination = null }
                        )
                        SettingsDestination.ALARMS -> AlarmsSettingsScreen(
                            repository = repository,
                            onNavigateBack = { activeSettingsDestination = null }
                        )
                        SettingsDestination.DISPLAY -> DisplaySettingsScreen(
                            repository = repository,
                            darkThemeOverride = isDarkThemeOverride,
                            onDarkThemeChanged = {
                                isDarkThemeOverride = it
                                repository.setInvertColors(it ?: systemDark)
                            },
                            onOpenFloatingWidgetConfig = { activeSettingsDestination = SettingsDestination.FLOATING_WIDGET },
                            onOpenCalibrationConfig = { activeSettingsDestination = SettingsDestination.CALIBRATION },
                            onOpenLanguage = { activeSettingsDestination = SettingsDestination.LANGUAGE },
                            onNavigateBack = { activeSettingsDestination = null }
                        )
                        SettingsDestination.LANGUAGE -> LanguageSettingsScreen(
                            onNavigateBack = { activeSettingsDestination = SettingsDestination.DISPLAY }
                        )
                        SettingsDestination.FLOATING_WIDGET -> FloatingWidgetSettingsScreen(
                            repository = repository,
                            onNavigateBack = { activeSettingsDestination = SettingsDestination.DISPLAY }
                        )
                        SettingsDestination.CALIBRATION -> CalibrationSettingsScreen(
                            repository = repository,
                            onNavigateBack = { activeSettingsDestination = SettingsDestination.DISPLAY }
                        )
                        SettingsDestination.VOICE -> VoiceSettingsScreen(
                            repository = repository,
                            onNavigateBack = { activeSettingsDestination = null }
                        )
                        SettingsDestination.WATCH -> WatchSettingsScreen(
                            repository = repository,
                            onNavigateBack = { activeSettingsDestination = null },
                            onOpenMirrorConfig = { activeSettingsDestination = SettingsDestination.MIRROR },
                            onOpenGarminStatus = {
                                selectedGarminPeerId = -1L
                                activeSettingsDestination = SettingsDestination.GARMIN_STATUS
                            }
                        )
                        SettingsDestination.BROADCASTS -> BroadcastsSettingsScreen(
                            repository = repository,
                            onOpenWebServerConfig = { activeSettingsDestination = SettingsDestination.WEB_SERVER },
                            onOpenLibreViewConfig = { activeSettingsDestination = SettingsDestination.LIBRE_VIEW },
                            onOpenUploaderConfig = { activeSettingsDestination = SettingsDestination.UPLOADER },
                            onNavigateBack = { activeSettingsDestination = null }
                        )
                        SettingsDestination.MIRROR -> MirrorSettingsScreen(
                            repository = repository,
                            onOpenConnectionEdit = { idx ->
                                selectedMirrorIndex = idx
                                activeSettingsDestination = SettingsDestination.MIRROR_CONNECTION_EDIT
                            },
                            onOpenTurnServerConfig = { activeSettingsDestination = SettingsDestination.TURN_SERVER },
                            onNavigateBack = { activeSettingsDestination = null }
                        )
                        SettingsDestination.HARDWARE -> HardwareSettingsScreen(
                            repository = repository,
                            onNavigateBack = { activeSettingsDestination = null }
                        )
                        SettingsDestination.DATA -> DataSettingsScreen(
                            repository = repository,
                            onExportData = handleOpenExport,
                            onNavigateBack = { activeSettingsDestination = null }
                        )
                        SettingsDestination.ABOUT -> AboutSettingsScreen(
                            repository = repository,
                            onNavigateBack = { activeSettingsDestination = null }
                        )
                        SettingsDestination.WEB_SERVER -> WebServerSettingsScreen(
                            repository = repository,
                            onNavigateBack = { activeSettingsDestination = SettingsDestination.BROADCASTS }
                        )
                        SettingsDestination.LIBRE_VIEW -> LibreViewSettingsScreen(
                            repository = repository,
                            onOpenTreatments = { activeSettingsDestination = SettingsDestination.LIBRE_VIEW_TREATMENTS },
                            onNavigateBack = { activeSettingsDestination = SettingsDestination.BROADCASTS }
                        )
                        SettingsDestination.UPLOADER -> UploaderSettingsScreen(
                            repository = repository,
                            onNavigateBack = { activeSettingsDestination = SettingsDestination.BROADCASTS }
                        )
                        SettingsDestination.LIBRE_VIEW_TREATMENTS -> LibreViewTreatmentsScreen(
                            repository = repository,
                            onNavigateBack = { activeSettingsDestination = SettingsDestination.LIBRE_VIEW }
                        )
                        SettingsDestination.MIRROR_CONNECTION_EDIT -> MirrorConnectionEditScreen(
                            repository = repository,
                            connectionIndex = selectedMirrorIndex,
                            onNavigateBack = { activeSettingsDestination = SettingsDestination.MIRROR }
                        )
                        SettingsDestination.TURN_SERVER -> TurnServerSettingsScreen(
                            repository = repository,
                            onNavigateBack = { activeSettingsDestination = SettingsDestination.MIRROR }
                        )
                        SettingsDestination.GARMIN_STATUS -> GarminStatusScreen(
                            repository = repository,
                            selectedPeerId = selectedGarminPeerId,
                            onSelectPeer = { selectedGarminPeerId = it },
                            onOpenConfig = { activeSettingsDestination = SettingsDestination.GARMIN_CONFIG },
                            onNavigateBack = { activeSettingsDestination = SettingsDestination.WATCH }
                        )
                        SettingsDestination.GARMIN_CONFIG -> GarminConfigScreen(
                            repository = repository,
                            peerId = selectedGarminPeerId,
                            onOpenShortcuts = { activeSettingsDestination = SettingsDestination.GARMIN_SHORTCUTS },
                            onNavigateBack = { activeSettingsDestination = SettingsDestination.GARMIN_STATUS }
                        )
                        SettingsDestination.GARMIN_SHORTCUTS -> GarminShortcutsScreen(
                            repository = repository,
                            onNavigateBack = { activeSettingsDestination = SettingsDestination.GARMIN_CONFIG }
                        )
                        SettingsDestination.LOGBOOK -> LogbookSettingsScreen(
                            repository = repository,
                            onOpenIngredients = { activeSettingsDestination = SettingsDestination.INGREDIENTS },
                            onNavigateBack = { activeSettingsDestination = null }
                        )
                        SettingsDestination.INGREDIENTS -> IngredientsSettingsScreen(
                            onNavigateBack = { activeSettingsDestination = SettingsDestination.LOGBOOK }
                        )
                        SettingsDestination.METERS -> MetersSettingsScreen(
                            repository = repository,
                            onNavigateBack = { activeSettingsDestination = null }
                        )
                        SettingsDestination.INSULIN_ONBOARD -> InsulinOnboardSettingsScreen(
                            repository = repository,
                            onNavigateBack = { activeSettingsDestination = null }
                        )
                        null -> Unit
                    }
                }

                else -> {
                    val showTopBar = !isFullscreenGraph && (!isLandscape || selectedTab != NavigationTab.GLUCOSE)
                    val showBottomBar = !isFullscreenGraph && !isLandscape
                    val showNavRail = !isFullscreenGraph && isLandscape
                    val showAddEntryFab = !isFullscreenGraph && selectedTab == NavigationTab.GLUCOSE

                    Scaffold(
                        topBar = {
                            if (showTopBar) {
                                TopAppBar(
                                    title = {
                                        Text(
                                            text = if (selectedTab == NavigationTab.GLUCOSE) {
                                                "Juggluco"
                                            } else {
                                                stringResource(selectedTab.titleRes)
                                            },
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                    },
                                    actions = {
                                        AlertIndicatorAction(
                                            onOpenAlertSettings = { activeSettingsDestination = SettingsDestination.ALARMS },
                                            showWhenIdle = selectedTab == NavigationTab.GLUCOSE
                                        )
                                        if (selectedTab == NavigationTab.GLUCOSE) {
                                            Box {
                                                IconButton(onClick = { showHomeOverflowMenu = true }) {
                                                    Icon(
                                                        imageVector = Icons.Default.MoreVert,
                                                        contentDescription = stringResource(R.string.graph_more_actions)
                                                    )
                                                }
                                                DropdownMenu(
                                                    expanded = showHomeOverflowMenu,
                                                    onDismissRequest = { showHomeOverflowMenu = false }
                                                ) {
                                                    DropdownMenuItem(
                                                        text = { Text(stringResource(R.string.search)) },
                                                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                                        onClick = {
                                                            showHomeOverflowMenu = false
                                                            isSearchScreenOpen = true
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text(stringResource(R.string.sensor_scan_nfc_now)) },
                                                        leadingIcon = { Icon(Icons.Default.Nfc, contentDescription = null) },
                                                        onClick = {
                                                            showHomeOverflowMenu = false
                                                            repository.beginSensorActivation()
                                                            onTriggerNfcScan()
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text(stringResource(R.string.metrics_guide_title)) },
                                                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null) },
                                                        onClick = {
                                                            showHomeOverflowMenu = false
                                                            isMetricsGuideOpen = true
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    colors = TopAppBarDefaults.topAppBarColors(
                                        containerColor = MaterialTheme.colorScheme.background,
                                        titleContentColor = MaterialTheme.colorScheme.onSurface
                                    )
                                )
                            }
                        },
                        bottomBar = {
                            if (showBottomBar) {
                                Column {
                                    MessageBar()
                                    JugglucoBottomNavBar(
                                        selectedTab = selectedTab,
                                        onTabSelected = { selectedTab = it }
                                    )
                                }
                            } else if (!isFullscreenGraph) {
                                MessageBar(
                                    modifier = Modifier.windowInsetsPadding(
                                        ScaffoldDefaults.contentWindowInsets.only(
                                            WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                                        )
                                    )
                                )
                            }
                        },
                        floatingActionButton = {
                            if (showAddEntryFab) {
                                ExtendedFloatingActionButton(
                                    onClick = { showAddEntryScreen = true },
                                    shape = RoundedCornerShape(20.dp),
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    icon = {
                                        Icon(
                                            imageVector = Icons.Default.Add,
                                            contentDescription = stringResource(R.string.logbook_add_description)
                                        )
                                    },
                                    text = {
                                        Text(
                                            text = stringResource(R.string.home_log_action),
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                )
                            }
                        }
                    ) { innerPadding ->
                        val contentPadding = if (isFullscreenGraph) PaddingValues(0.dp) else innerPadding

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(contentPadding)
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            ) {
                                if (showNavRail) {
                                    JugglucoNavigationRail(
                                        selectedTab = selectedTab,
                                        onTabSelected = { selectedTab = it }
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .weight(1f)
                                ) {
                                    when (selectedTab) {
                                        NavigationTab.GLUCOSE -> {
                                            GlucoseScreen(
                                                repository = repository,
                                                onOpenAddEntry = { showAddEntryScreen = true },
                                                onEditLogEntry = { record -> editingLogEntry = record },
                                                onOpenFullLogbook = { isFullLogbookOpen = true },
                                                onOpenInsights = { selectedTab = NavigationTab.STATS },
                                                onOpenSensors = { selectedTab = NavigationTab.SENSORS },
                                                onOpenSearch = { isSearchScreenOpen = true },
                                                pendingSearchJumpMillis = pendingSearchJumpMillis,
                                                onConsumeSearchJump = { pendingSearchJumpMillis = null },
                                                searchMatches = searchMatches,
                                                searchSummaryText = searchSummaryText,
                                                onClearSearch = {
                                                    searchMatches = emptyList()
                                                    searchSummaryText = ""
                                                    repository.stopSearch()
                                                },
                                                isFullscreen = isFullscreenGraph,
                                                onToggleFullscreen = { isFullscreenGraph = !isFullscreenGraph }
                                            )
                                        }
                                        NavigationTab.STATS -> {
                                            StatsScreen(
                                                repository = repository,
                                                onExportData = handleOpenExport,
                                                onOpenMetricsGuide = { isMetricsGuideOpen = true },
                                                onOpenWebServerSettings = { activeSettingsDestination = SettingsDestination.WEB_SERVER }
                                            )
                                        }
                                        NavigationTab.SENSORS -> {
                                            SensorsScreen(
                                                repository = repository,
                                                onTriggerNfcScan = {
                                                    repository.beginSensorActivation()
                                                    onTriggerNfcScan()
                                                },
                                                onTriggerQrScan = onTriggerQrScan,
                                                onOpenSensorDetail = { sensor -> selectedSensorDetailPtr = sensor.sensorPtr }
                                            )
                                        }
                                        NavigationTab.SETTINGS -> {
                                            SettingsScreen(
                                                repository = repository,
                                                isDarkTheme = darkTheme,
                                                darkThemeOverride = isDarkThemeOverride,
                                                onDarkThemeChanged = {
                                                    isDarkThemeOverride = it
                                                    repository.setInvertColors(it ?: systemDark)
                                                },
                                                onOpenLegacyView = onOpenLegacyView,
                                                onExportData = handleOpenExport,
                                                currentDestination = activeSettingsDestination,
                                                onNavigateToDestination = { activeSettingsDestination = it },
                                                selectedMirrorIndex = selectedMirrorIndex,
                                                onSelectMirrorIndex = { selectedMirrorIndex = it },
                                                scrollState = settingsScrollState
                                            )
                                        }
                                    }
                                }
                            }
                            if (isFullscreenGraph) {
                                MessageBar(shownInsets = WindowInsets.safeDrawing.only(
                                    WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                                ))
                            }
                        }
                    }
                }
            }

            // Automatic non-blocking NFC activation overlay (works from any tab with zero setup wizard)
            if (activationState != SensorActivationState.Idle) {
                NfcActivationOverlay(
                    activationState = activationState,
                    onRetry = {
                        repository.beginSensorActivation()
                        onTriggerNfcScan()
                    },
                    onCancel = { repository.cancelSensorActivation() },
                    onDismiss = { repository.resetSensorActivation() }
                )
            }
        }
    }
}
