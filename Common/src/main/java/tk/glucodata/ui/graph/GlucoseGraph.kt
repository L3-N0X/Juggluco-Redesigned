package tk.glucodata.ui.graph

import tk.glucodata.ui.model.GlucoseRange
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import tk.glucodata.alerts.AlertEvent
import tk.glucodata.ui.components.rememberReadingAge
import tk.glucodata.ui.model.DisplayConfig
import tk.glucodata.ui.model.GlucosePoint
import tk.glucodata.ui.model.GlucoseUnit
import tk.glucodata.ui.model.LogRecord
import tk.glucodata.ui.theme.LocalClinicalColors
import tk.glucodata.ui.theme.LocalLogbookColors
import kotlin.math.max
import kotlin.math.min

/**
 * Interactive glucose graph.
 *
 * The visible window lives in [GraphViewportState] and is read **only from the draw phase**, so
 * panning, flinging and zooming invalidate drawing alone - no recomposition of this composable or
 * of the screen hosting it. All point data is pre-bucketed into primitive arrays
 * ([GraphRenderData]) and sliced with binary search, so a frame costs work proportional to what is
 * actually on screen rather than to the size of the whole dataset.
 */
@Composable
fun GlucoseGraph(
    readings: List<GlucosePoint>,
    logs: List<LogRecord> = emptyList(),
    viewportState: GraphViewportState,
    unit: GlucoseUnit = GlucoseUnit.MG_DL,
    range: GlucoseRange = GlucoseRange(),
    displayConfig: DisplayConfig = DisplayConfig(),
    alertEvents: List<AlertEvent> = emptyList(),
    currentReading: GlucosePoint? = null,
    onLogEntryClicked: (LogRecord) -> Unit = {},
    onOpenDatePicker: (() -> Unit)? = null,
    onOpenLayers: (() -> Unit)? = null,
    onConnectSensor: (() -> Unit)? = null,
    highlightedTimestamp: Long? = null,
    isFullscreen: Boolean = false,
    onToggleFullscreen: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val clinicalColors = LocalClinicalColors.current
    val logbookColors = LocalLogbookColors.current
    val density = LocalDensity.current
    val surfaceColor = MaterialTheme.colorScheme.background
    val accentColor = MaterialTheme.colorScheme.primary
    val textPrimary = MaterialTheme.colorScheme.onSurface
    val textSecondary = MaterialTheme.colorScheme.onSurfaceVariant
    val gridColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val dayLineColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.26f)
    val targetRangeColor = clinicalColors.inRange.copy(alpha = 0.10f)
    val alertColor = MaterialTheme.colorScheme.error
    val alertMarkerColor = MaterialTheme.colorScheme.errorContainer
    val alertMarkerContentColor = MaterialTheme.colorScheme.onErrorContainer
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current

    val renderData by rememberGraphRenderData(readings, logs, alertEvents)

    LaunchedEffect(renderData) {
        viewportState.oldestDataMillis = renderData.oldestTime
    }

    var inspected by remember { mutableStateOf<InspectedReading?>(null) }
    LaunchedEffect(displayConfig) { inspected = null }
    // A selection that is no longer on screen would only keep the header from showing where one is
    LaunchedEffect(viewportState) {
        snapshotFlow {
            val selected = inspected?.timestamp
            selected != null && selected !in viewportState.startTimeMillis..viewportState.endTimeMillis
        }.collect { isOffScreen -> if (isOffScreen) inspected = null }
    }
    BackHandler(enabled = inspected != null) { inspected = null }
    BackHandler(enabled = inspected == null && !isFullscreen && !viewportState.isLive) {
        viewportState.jumpToNow()
    }

    // One shared reading clock so the graph header's Live/Stale indicator and trend projection
    // always agree with the Home Hero card.
    val readingAge = rememberReadingAge(currentReading?.timestamp)
    val isCurrentStale = readingAge.isStale && currentReading != null

    val paints = remember(textSecondary, clinicalColors, density) {
        GraphPaints(density, textSecondary, clinicalColors)
    }
    val scratch = remember { GraphScratch() }

    // Scale Y axis from the settled window (auto-fitting above target high instead of forcing 300)
    val settledAxisWindow = rememberSettledWindow(viewportState, debounceMillis = 120L)
    val axisTarget = remember(renderData, settledAxisWindow, displayConfig, range) {
        val highest = renderData.maxValueBetween(
            settledAxisWindow.startMillis,
            settledAxisWindow.endMillis,
            displayConfig
        )
        axisCeiling(max(highest, range.highMgDl + 20f))
    }
    val axisMax = remember { Animatable(axisTarget) }
    LaunchedEffect(axisTarget) {
        if (axisMax.value == 0f) axisMax.snapTo(axisTarget)
        else axisMax.animateTo(axisTarget, tween(320, easing = FastOutSlowInEasing))
    }

    val currentDisplayConfig by rememberUpdatedState(displayConfig)
    val currentRenderData by rememberUpdatedState(renderData)
    val currentOnLogEntryClicked by rememberUpdatedState(onLogEntryClicked)
    val decaySpec = remember(density) { androidx.compose.animation.core.exponentialDecay<Float>(frictionMultiplier = 1.4f) }

    val graphModifier = if (modifier == Modifier) {
        Modifier
            .fillMaxWidth()
            .height(if (readings.isEmpty()) 172.dp else 310.dp)
    } else {
        modifier
    }

    Column(modifier = graphModifier) {
        if (readings.isNotEmpty()) {
            GraphHeader(
                viewportState = viewportState,
                inspected = inspected,
                unit = unit,
                clinicalColors = clinicalColors,
                minimalistUnits = displayConfig.minimalistUnits,
                hasData = true,
                isStale = isCurrentStale,
                onDismissInspection = { inspected = null },
                onOpenDatePicker = onOpenDatePicker,
                onOpenLayers = onOpenLayers,
                isFullscreen = isFullscreen,
                onToggleFullscreen = onToggleFullscreen
            )
        }

        if (readings.isEmpty()) {
            EmptyDataState(onConnectSensor = onConnectSensor)
        } else {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .pointerInput(viewportState) {
                        fun metrics() = ChartMetrics(size.width.toFloat(), size.height.toFloat(), this)

                        detectGraphGestures(viewportState, decaySpec, object : GraphGestureCallbacks {
                            override fun onTap(position: Offset) = handleTap(
                                touchX = position.x,
                                touchY = position.y,
                                metrics = metrics(),
                                viewportState = viewportState,
                                data = currentRenderData,
                                config = currentDisplayConfig,
                                currentSelection = inspected,
                                onLogTapped = {
                                    currentOnLogEntryClicked(it)
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onSelectionChanged = { selection ->
                                    if (selection != null && selection.timestamp != inspected?.timestamp) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    inspected = selection
                                }
                            )

                            override fun onDoubleTap(position: Offset) {
                                // The first tap already selected something
                                inspected = null
                                val fraction = position.x / size.width
                                viewportState.zoomStep(fraction, viewportState.keepsLiveAt(fraction))
                            }

                            override fun onScrubStart() {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }

                            override fun onScrub(x: Float) {
                                readingAt(x, metrics(), viewportState, currentRenderData, currentDisplayConfig)
                                    ?.let { inspected = it }
                            }
                        })
                    }
            ) {
                val windowStart = viewportState.startTimeMillis
                val windowDuration = viewportState.durationMillis
                val windowEnd = viewportState.endTimeMillis
                val data = renderData
                val maxY = axisMax.value
                val minY = min(AXIS_MIN, range.veryLowMgDl - 10f)

                val metrics = ChartMetrics(size.width, size.height, this)
                val chart = ChartTransform(metrics, windowStart, windowEnd, minY, maxY, this)

                drawTargetBand(chart, range, targetRangeColor)
                drawValueGrid(chart, unit, range, gridColor, clinicalColors)
                drawTimeAxis(chart, windowDuration, gridColor, dayLineColor, paints)

                // Clip glucose curves strictly to plot area
                clipRect(
                    left = metrics.chartLeft,
                    top = metrics.chartTop - chart.px(8f),
                    right = metrics.chartRight,
                    bottom = metrics.chartBottom + chart.px(2f)
                ) {
                    if (displayConfig.showHistory) {
                        drawPointLayer(chart, data.history, HISTORY_COLOR, scratch)
                    }
                    if (displayConfig.showCalibratedHistory) {
                        drawPointLayer(chart, data.calibratedHistory, CALIBRATED_COLOR, scratch)
                    }
                    if (displayConfig.showStream) {
                        drawStreamCurves(chart, data.streamCurves, clinicalColors, range, scratch)
                        drawCurveHead(chart, data.stream, clinicalColors, surfaceColor)
                        if (currentReading != null && !isCurrentStale && !data.stream.isEmpty) {
                            val lastIdx = data.stream.size - 1
                            drawTrendProjection(
                                chart = chart,
                                headTime = data.stream.times[lastIdx],
                                headValueMgDl = data.stream.values[lastIdx],
                                ratePerMinute = currentReading.rate,
                                range = range,
                                clinicalColors = clinicalColors,
                                surfaceColor = surfaceColor
                            )
                        }
                    }
                    if (displayConfig.showCalibratedStream) {
                        drawDashedCurve(chart, data.calibratedStream, CALIBRATED_COLOR, scratch)
                    }
                    if (displayConfig.showScans) {
                        drawScanLayer(chart, data.scans, SCAN_COLOR, surfaceColor, scratch)
                    }
                    if (displayConfig.showCalibratedScans) {
                        drawScanLayer(chart, data.calibratedScans, CALIBRATED_COLOR, surfaceColor, scratch)
                    }
                    if (displayConfig.showAlertLines) {
                        drawAlertIndicators(
                            chart = chart,
                            events = data.alertEvents,
                            alertColor = alertColor,
                            markerColor = alertMarkerColor,
                            markerContentColor = alertMarkerContentColor
                        )
                    }
                }

                // Draw event markers, vertical curve connectors & highlights
                clipRect(
                    left = metrics.chartLeft,
                    top = metrics.chartTop - chart.px(8f),
                    right = metrics.chartRight,
                    bottom = metrics.eventLaneBottom + chart.px(2f)
                ) {
                    if (displayConfig.showAmounts) {
                        drawEventStrip(context, chart, data, unit, surfaceColor, paints, logbookColors, scratch)
                    }
                    if (displayConfig.showMeals) {
                        drawMealLayer(chart, data.meals, surfaceColor, paints, logbookColors, !displayConfig.showAmounts)
                    }
                    highlightedTimestamp?.let { ts ->
                        drawSearchHighlight(chart, ts, accentColor, surfaceColor)
                    }
                    inspected?.let { drawScrubber(chart, it, clinicalColors, textPrimary, surfaceColor) }
                }

                // Floating right-edge Y-axis labels drawn above curves with subtle backdrop
                drawValueLabels(chart, unit, range, surfaceColor, paints)
            }
        }
    }
}
