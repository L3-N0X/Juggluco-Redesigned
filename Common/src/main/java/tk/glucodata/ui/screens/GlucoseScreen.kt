package tk.glucodata.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tk.glucodata.R
import tk.glucodata.alerts.AlertStore
import tk.glucodata.ui.components.CurrentGlucoseHeroCard
import tk.glucodata.ui.components.GlucoseStatsCard
import tk.glucodata.ui.components.shortDisplayName
import tk.glucodata.ui.data.GlucoseRepository
import tk.glucodata.ui.graph.GlucoseGraph
import tk.glucodata.ui.graph.GraphViewportState
import tk.glucodata.ui.graph.TimeRangeSelector
import tk.glucodata.ui.graph.rememberGraphViewportState
import tk.glucodata.ui.graph.rememberSettledWindow
import tk.glucodata.ui.model.DeltaCalculation
import tk.glucodata.ui.model.GlucosePoint
import tk.glucodata.ui.model.GlucoseStats
import tk.glucodata.ui.model.LogRecord
import tk.glucodata.ui.model.LogType
import tk.glucodata.ui.model.TimeRange
import tk.glucodata.ui.theme.LocalLogbookColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private const val DAY_MILLIS = 24 * 3600 * 1000L
private const val MIN_TODAY_SPAN_MILLIS = 4 * 3600 * 1000L
private const val TREATMENT_RECENCY_WINDOW_MILLIS = 12 * 3600 * 1000L

private data class HomeSummaryData(
    val stats: GlucoseStats = GlucoseStats(),
    val isTodayCalendar: Boolean = false,
    val lastBolus: LogRecord? = null,
    val lastCarbs: LogRecord? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlucoseScreen(
    repository: GlucoseRepository,
    onOpenAddEntry: () -> Unit,
    onEditLogEntry: (LogRecord) -> Unit = {},
    onOpenFullLogbook: () -> Unit = {},
    onOpenInsights: () -> Unit = {},
    onOpenSensors: () -> Unit = {},
    onOpenSearch: () -> Unit = {},
    pendingSearchJumpMillis: Long? = null,
    onConsumeSearchJump: () -> Unit = {},
    searchMatches: List<Long> = emptyList(),
    searchSummaryText: String = "",
    onClearSearch: () -> Unit = {},
    isFullscreen: Boolean = false,
    onToggleFullscreen: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val currentReading by repository.currentReading.collectAsState()
    val readings by repository.readings.collectAsState()
    val logs by repository.logs.collectAsState()
    val unit by repository.unit.collectAsState()
    val glucoseRange by repository.range.collectAsState()
    val selectedRange by repository.selectedTimeRange.collectAsState()
    val sensorDetails by repository.sensorDetails.collectAsState()
    val displayConfig by repository.displayConfig.collectAsState()
    val insulinOnboard by repository.insulinOnboard.collectAsState()
    remember { AlertStore.ensureLoaded() }
    val alertEvents by AlertStore.events.collectAsState()
    val context = LocalContext.current

    val deltaReference = remember(currentReading, readings, displayConfig.deltaCalculation) {
        DeltaCalculation.findDeltaReference(currentReading, readings, displayConfig.deltaCalculation)
    }

    val viewportState = rememberGraphViewportState(
        initialDurationMillis = selectedRange?.durationMillis ?: TimeRange.SIX_HOURS.durationMillis
    )

    LaunchedEffect(selectedRange) {
        val range = selectedRange ?: return@LaunchedEffect
        val currentDuration = viewportState.durationMillis
        val tolerance = (range.durationMillis * 0.15).toLong()
        if (abs(currentDuration - range.durationMillis) > tolerance) {
            viewportState.setDuration(range.durationMillis)
        }
    }

    val settledWindow = rememberSettledWindow(viewportState)

    LaunchedEffect(settledWindow.durationMillis) {
        val currentDuration = settledWindow.durationMillis
        val matched = TimeRange.matchPreset(currentDuration)
        if (matched != null) {
            if (selectedRange != matched) repository.setTimeRange(matched)
        } else if (selectedRange != null) {
            repository.setTimeRange(null)
        }
    }

    // Handle external jump from dedicated SearchGlucoseScreen
    var searchMatchIndex by remember(searchMatches) { mutableIntStateOf(searchMatches.lastIndex.coerceAtLeast(0)) }
    val highlightedTimestamp = searchMatches.getOrNull(searchMatchIndex)
    LaunchedEffect(pendingSearchJumpMillis) {
        val target = pendingSearchJumpMillis ?: return@LaunchedEffect
        val idx = searchMatches.indexOf(target)
        if (idx >= 0) searchMatchIndex = idx
        viewportState.jumpTo(target + (viewportState.durationMillis / 2))
        onConsumeSearchJump()
    }

    // Actionable daily summary (Today since midnight when >= 4h elapsed, else rolling 24h)
    // plus recent bolus/carbs timing, strictly decoupled from the live graph's zoom window.
    val homeSummary by produceState(
        initialValue = HomeSummaryData(),
        readings,
        logs,
        displayConfig,
        glucoseRange
    ) {
        value = withContext(Dispatchers.Default) {
            val now = System.currentTimeMillis()
            val recencyCutoff = now - TREATMENT_RECENCY_WINDOW_MILLIS
            val lastBolus = logs
                .asSequence()
                .filter { it.type == LogType.RAPID_INSULIN && it.value > 0f && it.timestamp in recencyCutoff..now }
                .maxByOrNull { it.timestamp }
            val lastCarbs = logs
                .asSequence()
                .filter { (it.type == LogType.CARBS || it.type == LogType.MEAL) && it.value > 0f && it.timestamp in recencyCutoff..now }
                .maxByOrNull { it.timestamp }

            if (readings.isEmpty()) {
                return@withContext HomeSummaryData(
                    stats = GlucoseStats(),
                    isTodayCalendar = false,
                    lastBolus = lastBolus,
                    lastCarbs = lastCarbs
                )
            }

            val midnightCal = Calendar.getInstance().apply {
                timeInMillis = now
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val elapsedToday = now - midnightCal.timeInMillis
            val useToday = elapsedToday >= MIN_TODAY_SPAN_MILLIS
            val start = if (useToday) midnightCal.timeInMillis else (now - DAY_MILLIS)
            val expectedDuration = if (useToday) elapsedToday else DAY_MILLIS

            val range = findIndexRange(readings, start, now)
            if (range.isEmpty()) {
                return@withContext HomeSummaryData(
                    stats = GlucoseStats(),
                    isTodayCalendar = useToday,
                    lastBolus = lastBolus,
                    lastCarbs = lastCarbs
                )
            }

            val filtered = ArrayList<GlucosePoint>(range.last - range.first + 1)
            for (i in range) {
                val pt = readings[i]
                val include = when {
                    pt.isScan -> displayConfig.showScans || (pt.isCalibrated && displayConfig.showCalibratedScans)
                    pt.isHistory -> displayConfig.showHistory || (pt.isCalibrated && displayConfig.showCalibratedHistory)
                    pt.isCalibrated -> displayConfig.showCalibratedStream
                    else -> displayConfig.showStream
                }
                if (include) filtered.add(pt)
            }
            val pointsToUse = if (filtered.isNotEmpty()) filtered else readings.subList(range.first, range.last + 1)
            val calculated = GlucoseStats.calculate(pointsToUse, glucoseRange, expectedDuration)
            HomeSummaryData(
                stats = calculated,
                isTodayCalendar = useToday,
                lastBolus = lastBolus,
                lastCarbs = lastCarbs
            )
        }
    }

    BackHandler(enabled = isFullscreen) {
        onToggleFullscreen()
    }

    var showLayersSheet by remember { mutableStateOf(false) }
    val layersSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showDatePicker by remember { mutableStateOf(false) }
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = System.currentTimeMillis())

    val activeSearchBar: @Composable () -> Unit = {
        if (searchMatches.isNotEmpty()) {
            val canPrev = searchMatchIndex > 0
            val canNext = searchMatchIndex < searchMatches.lastIndex
            SearchActiveBar(
                summaryText = stringResource(
                    R.string.search_match_position,
                    searchMatchIndex + 1,
                    searchMatches.size,
                    searchSummaryText
                ),
                canPrev = canPrev,
                canNext = canNext,
                onPrev = {
                    if (canPrev) {
                        searchMatchIndex -= 1
                        viewportState.jumpTo(searchMatches[searchMatchIndex] + (viewportState.durationMillis / 2))
                    }
                },
                onNext = {
                    if (canNext) {
                        searchMatchIndex += 1
                        viewportState.jumpTo(searchMatches[searchMatchIndex] + (viewportState.durationMillis / 2))
                    }
                },
                onClose = onClearSearch
            )
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isLandscape = maxWidth > maxHeight && maxWidth > 550.dp
        val portraitGraphHeight = (maxHeight * 0.45f).coerceIn(340.dp, 420.dp)
        val homeSummaryLabel = stringResource(
            if (homeSummary.isTodayCalendar) R.string.home_today_title else R.string.home_today_summary
        )

        if (isFullscreen) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(modifier = Modifier.padding(horizontal = ScreenLayout.Gutter)) {
                    activeSearchBar()
                }
                GlucoseGraph(
                    readings = readings,
                    logs = logs,
                    viewportState = viewportState,
                    unit = unit,
                    range = glucoseRange,
                    displayConfig = displayConfig,
                    alertEvents = alertEvents,
                    currentReading = currentReading,
                    onLogEntryClicked = { if (it.nativeSource != null) onEditLogEntry(it) },
                    onOpenDatePicker = { showDatePicker = true },
                    onOpenLayers = { showLayersSheet = true },
                    highlightedTimestamp = highlightedTimestamp,
                    isFullscreen = true,
                    onToggleFullscreen = onToggleFullscreen,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
                Box(modifier = Modifier.padding(horizontal = ScreenLayout.Gutter)) {
                    TimeRangeSelector(
                        selectedRange = selectedRange,
                        onRangeSelected = {
                            repository.setTimeRange(it)
                            viewportState.setDuration(it.durationMillis)
                        }
                    )
                }
            }
        } else if (isLandscape) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(ScreenLayout.Gutter),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.42f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CurrentGlucoseHeroCard(
                        currentReading = currentReading,
                        deltaReference = deltaReference,
                        unit = unit,
                        sensors = sensorDetails,
                        minimalistUnits = displayConfig.minimalistUnits,
                        insulinOnboard = insulinOnboard,
                        onSensorClick = onOpenSensors,
                        horizontalPadding = 0.dp
                    )
                    GlucoseStatsCard(
                        stats = homeSummary.stats,
                        unit = unit,
                        timeRangeLabel = homeSummaryLabel,
                        minimalistUnits = displayConfig.minimalistUnits,
                        lastBolus = homeSummary.lastBolus,
                        lastCarbs = homeSummary.lastCarbs,
                        onOpenInsights = onOpenInsights
                    )
                    HomeLogbookPreview(
                        repository = repository,
                        onEditLogEntry = onEditLogEntry,
                        onViewAll = onOpenFullLogbook,
                        unit = unit,
                        minimalistUnits = displayConfig.minimalistUnits
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(0.58f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    activeSearchBar()
                    GlucoseGraph(
                        readings = readings,
                        logs = logs,
                        viewportState = viewportState,
                        unit = unit,
                        range = glucoseRange,
                        displayConfig = displayConfig,
                        alertEvents = alertEvents,
                        currentReading = currentReading,
                        onLogEntryClicked = { if (it.nativeSource != null) onEditLogEntry(it) },
                        onOpenDatePicker = { showDatePicker = true },
                        onOpenLayers = { showLayersSheet = true },
                        highlightedTimestamp = highlightedTimestamp,
                        isFullscreen = false,
                        onToggleFullscreen = onToggleFullscreen,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                    if (readings.isNotEmpty()) {
                        TimeRangeSelector(
                            selectedRange = selectedRange,
                            onRangeSelected = {
                                repository.setTimeRange(it)
                                viewportState.setDuration(it.durationMillis)
                            }
                        )
                    }
                }
            }
        } else {
            // Portrait Open Cardless Home Screen: seamless full-bleed hero + edge-to-edge tall graph
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = ScreenLayout.BottomPadding),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Open Cardless Glucose Hero & Full-Bleed Contextual Sensor Alert Strip
                CurrentGlucoseHeroCard(
                    currentReading = currentReading,
                    deltaReference = deltaReference,
                    unit = unit,
                    sensors = sensorDetails,
                    minimalistUnits = displayConfig.minimalistUnits,
                    insulinOnboard = insulinOnboard,
                    onSensorClick = onOpenSensors,
                    horizontalPadding = ScreenLayout.Gutter
                )

                if (searchMatches.isNotEmpty()) {
                    Box(modifier = Modifier.padding(horizontal = ScreenLayout.Gutter)) {
                        activeSearchBar()
                    }
                }

                // 2. Full-bleed edge-to-edge tall interactive graph
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlucoseGraph(
                        readings = readings,
                        logs = logs,
                        viewportState = viewportState,
                        unit = unit,
                        range = glucoseRange,
                        displayConfig = displayConfig,
                        alertEvents = alertEvents,
                        currentReading = currentReading,
                        onLogEntryClicked = { if (it.nativeSource != null) onEditLogEntry(it) },
                        onOpenDatePicker = { showDatePicker = true },
                        onOpenLayers = { showLayersSheet = true },
                        onConnectSensor = onOpenSensors,
                        highlightedTimestamp = highlightedTimestamp,
                        isFullscreen = false,
                        onToggleFullscreen = onToggleFullscreen,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (readings.isEmpty()) 140.dp else portraitGraphHeight)
                    )

                    if (readings.isNotEmpty()) {
                        TimeRangeSelector(
                            selectedRange = selectedRange,
                            onRangeSelected = {
                                repository.setTimeRange(it)
                                viewportState.setDuration(it.durationMillis)
                            },
                            modifier = Modifier.padding(horizontal = ScreenLayout.Gutter)
                        )
                    }
                }

                // 3. Today's Actionable Snapshot (decoupled from short graph zoom)
                GlucoseStatsCard(
                    stats = homeSummary.stats,
                    unit = unit,
                    timeRangeLabel = homeSummaryLabel,
                    minimalistUnits = displayConfig.minimalistUnits,
                    lastBolus = homeSummary.lastBolus,
                    lastCarbs = homeSummary.lastCarbs,
                    onOpenInsights = onOpenInsights,
                    modifier = Modifier.padding(horizontal = ScreenLayout.Gutter)
                )

                // 4. Recent Activity / Logbook Preview
                Box(modifier = Modifier.padding(horizontal = ScreenLayout.Gutter)) {
                    HomeLogbookPreview(
                        repository = repository,
                        onEditLogEntry = onEditLogEntry,
                        onViewAll = onOpenFullLogbook,
                        unit = unit,
                        minimalistUnits = displayConfig.minimalistUnits
                    )
                }
            }
        }

        // Graph Layers Bottom Sheet (quick switches only)
        if (showLayersSheet) {
            ModalBottomSheet(
                onDismissRequest = { showLayersSheet = false },
                sheetState = layersSheetState
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = ScreenLayout.Gutter)
                        .padding(bottom = 36.dp)
                ) {
                    Text(
                        text = stringResource(R.string.graph_options_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    LayerToggleItem(
                        title = stringResource(R.string.layer_stream),
                        subtitle = stringResource(R.string.layer_stream_desc),
                        checked = displayConfig.showStream,
                        onCheckedChange = { repository.toggleGraphLayer("stream", it) }
                    )
                    if (displayConfig.calibrationEnabled) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        LayerToggleItem(
                            title = stringResource(R.string.layer_calibrated_stream),
                            subtitle = stringResource(R.string.layer_calibrated_stream_desc),
                            checked = displayConfig.showCalibratedStream,
                            onCheckedChange = { repository.toggleGraphLayer("calibratedstream", it) }
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    LayerToggleItem(
                        title = stringResource(R.string.layer_scans),
                        subtitle = stringResource(R.string.layer_scans_desc),
                        checked = displayConfig.showScans,
                        onCheckedChange = { repository.toggleGraphLayer("scans", it) }
                    )
                    if (displayConfig.calibrationEnabled) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        LayerToggleItem(
                            title = stringResource(R.string.layer_calibrated_scans),
                            subtitle = stringResource(R.string.layer_calibrated_scans_desc),
                            checked = displayConfig.showCalibratedScans,
                            onCheckedChange = { repository.toggleGraphLayer("calibratedscans", it) }
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    LayerToggleItem(
                        title = stringResource(R.string.layer_history),
                        subtitle = stringResource(R.string.layer_history_desc),
                        checked = displayConfig.showHistory,
                        onCheckedChange = { repository.toggleGraphLayer("history", it) }
                    )
                    if (displayConfig.calibrationEnabled) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        LayerToggleItem(
                            title = stringResource(R.string.layer_calibrated_history),
                            subtitle = stringResource(R.string.layer_calibrated_history_desc),
                            checked = displayConfig.showCalibratedHistory,
                            onCheckedChange = { repository.toggleGraphLayer("calibratedhistory", it) }
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    LayerToggleItem(
                        title = stringResource(R.string.layer_amounts),
                        subtitle = stringResource(R.string.layer_amounts_desc),
                        checked = displayConfig.showAmounts,
                        onCheckedChange = { repository.toggleGraphLayer("amounts", it) }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    LayerToggleItem(
                        title = stringResource(R.string.meals_ingredients),
                        subtitle = stringResource(R.string.layer_meals_desc),
                        checked = displayConfig.showMeals,
                        onCheckedChange = { repository.toggleGraphLayer("meals", it) }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    LayerToggleItem(
                        title = stringResource(R.string.layer_alerts),
                        subtitle = stringResource(R.string.layer_alerts_desc),
                        checked = displayConfig.showAlertLines,
                        onCheckedChange = { repository.toggleGraphLayer("alerts", it) }
                    )
                }
            }
        }

        if (showDatePicker) {
            DatePickerDialog(
                onDismissRequest = { showDatePicker = false },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showDatePicker = false
                            val selectedMillis = datePickerState.selectedDateMillis
                            if (selectedMillis != null) {
                                val oldest = viewportState.oldestDataMillis
                                val clamped = oldest > 0L && selectedMillis < oldest
                                val targetMillis = if (clamped) oldest else selectedMillis
                                if (clamped) {
                                    // Position the window starting at the earliest reading so it fills with data
                                    viewportState.jumpTo(oldest + viewportState.durationMillis)
                                } else {
                                    viewportState.jumpToDate(targetMillis)
                                }
                                val cal = Calendar.getInstance().apply { timeInMillis = targetMillis }
                                repository.moveToDate(
                                    cal.get(Calendar.YEAR),
                                    cal.get(Calendar.MONTH) + 1,
                                    cal.get(Calendar.DAY_OF_MONTH)
                                )
                                val dateFmt = SimpleDateFormat(
                                    android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "yMMMd"),
                                    Locale.getDefault()
                                )
                                val msg = if (clamped) {
                                    context.getString(R.string.date_navigated_clamped, dateFmt.format(Date(targetMillis)))
                                } else {
                                    context.getString(R.string.date_navigated, dateFmt.format(Date(targetMillis)))
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) {
                        Text(stringResource(android.R.string.ok))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDatePicker = false }) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            ) {
                DatePicker(state = datePickerState)
            }
        }
    }
}

@Composable
private fun SearchActiveBar(
    summaryText: String,
    canPrev: Boolean,
    canNext: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = summaryText.ifEmpty { stringResource(R.string.search) },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPrev, enabled = canPrev, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.previous_match),
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = if (canPrev) 1f else 0.35f)
                    )
                }
                IconButton(onClick = onNext, enabled = canNext, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = stringResource(R.string.next_match),
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = if (canNext) 1f else 0.35f)
                    )
                }
                IconButton(onClick = onClose, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.close_search),
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeLogbookPreview(
    repository: GlucoseRepository,
    onEditLogEntry: (LogRecord) -> Unit,
    onViewAll: () -> Unit,
    unit: tk.glucodata.ui.model.GlucoseUnit,
    minimalistUnits: Boolean
) {
    val logs by repository.logs.collectAsState()
    val labels by repository.labelConfig.collectAsState()
    val logbookColors = LocalLogbookColors.current

    val todayLogs = remember(logs) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        logs.filter { it.timestamp >= cal.timeInMillis }
    }

    val todayBolus = remember(todayLogs) {
        todayLogs.filter { it.type == LogType.RAPID_INSULIN }.sumOf { it.value.toDouble() }
    }
    val todayBasal = remember(todayLogs) {
        todayLogs.filter { it.type == LogType.BASAL_INSULIN }.sumOf { it.value.toDouble() }
    }
    val todayCarbs = remember(todayLogs) {
        todayLogs.filter { it.type == LogType.CARBS || it.type == LogType.MEAL }.sumOf { it.value.toDouble() }
    }
    val recentLogs = remember(logs, todayLogs) {
        (if (todayLogs.isNotEmpty()) todayLogs else logs).take(4)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionTitle(text = stringResource(R.string.tab_logbook))
            TextButton(onClick = onViewAll) {
                Text(
                    text = stringResource(R.string.logbook_view_all),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (todayBolus > 0 || todayBasal > 0 || todayCarbs > 0) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.home_totals_today_label),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.outline
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    DailyTotalPill(
                        label = labels.shortDisplayName(LogType.CARBS),
                        value = stringResource(R.string.log_value_carbs, todayCarbs.toInt().toString()),
                        color = logbookColors.carbs.primary
                    )
                    DailyTotalPill(
                        label = labels.shortDisplayName(LogType.RAPID_INSULIN),
                        value = stringResource(R.string.log_value_insulin, String.format(Locale.getDefault(), "%.1f", todayBolus)),
                        color = logbookColors.bolus.primary
                    )
                    DailyTotalPill(
                        label = labels.shortDisplayName(LogType.BASAL_INSULIN),
                        value = stringResource(R.string.log_value_insulin, String.format(Locale.getDefault(), "%.1f", todayBasal)),
                        color = logbookColors.basal.primary
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        }

        if (recentLogs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.logbook_no_entries_today),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Column {
                recentLogs.forEachIndexed { index, logItem ->
                    if (index > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    }
                    LogItemCard(
                        record = logItem,
                        unit = unit,
                        minimalistUnits = minimalistUnits,
                        onClick = if (logItem.nativeSource != null) ({ onEditLogEntry(logItem) }) else null
                    )
                }
            }
        }
    }
}

@Composable
private fun LayerToggleItem(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun findIndexRange(readings: List<GlucosePoint>, startTime: Long, endTime: Long): IntRange {
    if (readings.isEmpty()) return IntRange.EMPTY
    var low = 0
    var high = readings.size
    while (low < high) {
        val mid = (low + high) ushr 1
        if (readings[mid].timestamp < startTime) low = mid + 1 else high = mid
    }
    val startIdx = low

    low = startIdx
    high = readings.size
    while (low < high) {
        val mid = (low + high) ushr 1
        if (readings[mid].timestamp <= endTime) low = mid + 1 else high = mid
    }
    val endIdx = low
    return if (startIdx < endIdx) startIdx until endIdx else IntRange.EMPTY
}
