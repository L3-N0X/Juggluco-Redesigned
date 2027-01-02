package tk.glucodata.ui.screens

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.tween
import androidx.compose.animation.splineBasedDecay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.TimeText
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import tk.glucodata.ui.components.WearGraphChartRenderer
import tk.glucodata.ui.components.WearGraphChartSpec
import tk.glucodata.ui.components.WearGraphHeader
import tk.glucodata.ui.components.WearSeries
import tk.glucodata.ui.components.WearTimeRangeSelector
import tk.glucodata.ui.components.rememberWearSeriesTail
import tk.glucodata.ui.data.GlucoseRepository
import tk.glucodata.ui.model.GlucoseStatus
import tk.glucodata.ui.theme.LocalClinicalColors
import kotlin.math.abs

/** How far back the graph can be scrolled, which is all the watch loads. */
private const val HISTORY_HOURS = 48

/** A drag starting this close to the left edge goes back instead of moving the graph. */
private val EDGE_BACK = 40.dp

/** The header follows a pan in steps of this, rather than on every frame. */
private const val HEADER_STEP_MILLIS = 5 * 60_000L

/**
 * Wear glucose graph.
 *
 * [panOffset], how far the window is scrolled back from the latest reading, is read by the canvas'
 * draw lambda, so dragging it redraws the chart and recomposes nothing. The header
 * reads it through `derivedStateOf`, which only lets a change through that it shows.
 *
 * Two versions of the readings are at hand: the thinned curve that is drawn, and all of them for
 * inspecting, so a tap or the crown still reaches every single one.
 */
@Composable
fun WearGraphScreen(
    repository: GlucoseRepository,
    onBack: () -> Unit
) {
    val readings by repository.readings.collectAsState()
    val currentReading by repository.currentReading.collectAsState()
    val unit by repository.unit.collectAsState()
    val glucoseRange by repository.range.collectAsState()

    var selectedHours by rememberSaveable { mutableIntStateOf(3) }

    // Time of the inspected reading, or 0. A time rather than an index, which a new reading shifts.
    var inspectedTime by remember { mutableLongStateOf(0L) }
    val panOffset = remember { mutableLongStateOf(0L) }
    val scope = rememberCoroutineScope()
    var glide by remember { mutableStateOf<Job?>(null) }

    val clinicalColors = LocalClinicalColors.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val focusRequester = remember { FocusRequester() }

    val series by rememberWearSeriesTail(readings, HISTORY_HOURS)
    val curve = remember(series, selectedHours) { series.thinned(WearSeries.bucketFor(selectedHours)) }

    val windowDurationMillis = selectedHours * 3600 * 1000L
    val newestTime = series.lastTime
    val maxOffsetMillis = (newestTime - windowDurationMillis - series.firstTime).coerceAtLeast(0L)

    LaunchedEffect(maxOffsetMillis) {
        if (panOffset.longValue > maxOffsetMillis) panOffset.longValue = maxOffsetMillis
    }

    // A reading arriving while scrolled back must not push the hours on screen along.
    val previousNewest = remember { longArrayOf(0L) }
    LaunchedEffect(newestTime) {
        val before = previousNewest[0]
        previousNewest[0] = newestTime
        if (before in 1 until newestTime && panOffset.longValue > 0L) panOffset.longValue += newestTime - before
    }

    LaunchedEffect(Unit) {
        try {
            focusRequester.requestFocus()
        } catch (_: Throwable) {}
    }

    fun backToNow() {
        inspectedTime = 0L
        glide?.cancel()
        glide = scope.launch {
            val from = panOffset.longValue
            animate(1f, 0f, animationSpec = tween(350)) { left, _ -> panOffset.longValue = (from * left).toLong() }
            panOffset.longValue = 0L
        }
    }

    // Values the draw lambda and the gesture handler both need, without subscribing them to
    // recomposition.
    val currentNewest by rememberUpdatedState(newestTime)
    val currentMaxOffset by rememberUpdatedState(maxOffsetMillis)
    val currentSeries by rememberUpdatedState(series)
    val currentDuration by rememberUpdatedState(windowDurationMillis)
    val chartSpec = remember { WearGraphChartSpec() }
    val axisTextColor = MaterialTheme.colorScheme.onSurfaceVariant
    val graphGridColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val graphSurfaceColor = MaterialTheme.colorScheme.surfaceContainer
    val graphCrosshairColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
    val renderer = remember(density, axisTextColor, clinicalColors) {
        WearGraphChartRenderer(
            density = density,
            textColor = axisTextColor,
            clinicalColors = clinicalColors
        )
    }

    val shownWindow by remember(newestTime, windowDurationMillis) {
        derivedStateOf {
            if (panOffset.longValue <= 0L) return@derivedStateOf null
            val end = (newestTime - panOffset.longValue) / HEADER_STEP_MILLIS * HEADER_STEP_MILLIS
            end - windowDurationMillis..end
        }
    }
    val inspectedPoint = remember(series, inspectedTime) {
        if (inspectedTime > 0L && !series.isEmpty) series.pointAt(series.nearestIndexTo(inspectedTime)) else null
    }

    ScreenScaffold(
        timeText = { TimeText() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .focusRequester(focusRequester)
                .focusable()
                .onRotaryScrollEvent { event ->
                    val data = currentSeries
                    if (!data.isEmpty) {
                        val last = data.lastIndexAtOrBefore(currentNewest - panOffset.longValue)
                        if (last >= 0) {
                            // Start from the newest point, then walk from wherever the crown left us.
                            val current = if (inspectedTime <= 0L) last
                            else data.nearestIndexTo(inspectedTime).coerceIn(0, last)
                            val next = if (event.verticalScrollPixels > 0) {
                                (current + 1).coerceAtMost(last)
                            } else {
                                (current - 1).coerceAtLeast(0)
                            }
                            if (next != current || inspectedTime <= 0L) {
                                inspectedTime = data.times[next]
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    }
                    true
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            WearGraphHeader(
                selectedPoint = inspectedPoint,
                currentReading = currentReading,
                unit = unit,
                window = shownWindow,
                clinicalColors = clinicalColors
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    // Where the back swipe belongs to the system (Android 16), it gets the same edge.
                    .systemGestureExclusion { plot ->
                        Rect(with(density) { EDGE_BACK.toPx() }, 0f, plot.size.width.toFloat(), plot.size.height.toFloat())
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val touchSlopPx = with(density) { 12.dp.toPx() }
                            val edgeBackPx = with(density) { EDGE_BACK.toPx() }
                            if (down.position.x < edgeBackPx) return@awaitEachGesture
                            glide?.cancel()
                            val velocity = VelocityTracker()

                            val plotLeftPx = with(density) { 2.dp.toPx() }
                            val plotRightPx = size.width - with(density) { 30.dp.toPx() }
                            val plotWidth = (plotRightPx - plotLeftPx).coerceAtLeast(1f)

                            var totalDragX = 0f
                            var totalDragY = 0f
                            var isPan = false

                            do {
                                val event = awaitPointerEvent()
                                if (event.changes.size != 1) break
                                val change = event.changes[0]
                                velocity.addPosition(change.uptimeMillis, change.position)
                                val deltaX = change.position.x - change.previousPosition.x
                                val deltaY = change.position.y - change.previousPosition.y
                                totalDragX += abs(deltaX)
                                totalDragY += abs(deltaY)

                                if (!isPan && totalDragX > touchSlopPx && totalDragX > totalDragY * 1.15f) {
                                    isPan = true
                                    inspectedTime = 0L
                                }
                                if (isPan) {
                                    val maxOffset = currentMaxOffset
                                    if (deltaX != 0f && maxOffset > 0L) {
                                        val deltaMillis = (-(deltaX / plotWidth) * currentDuration).toLong()
                                        val newEnd = (currentNewest - panOffset.longValue + deltaMillis)
                                            .coerceIn(currentNewest - maxOffset, currentNewest)
                                        panOffset.longValue = (currentNewest - newEnd)
                                            .coerceIn(0L, maxOffset)
                                    }
                                    change.consume()
                                }
                            } while (event.changes.any { it.pressed })

                            if (isPan) {
                                val millisPerPx = currentDuration / plotWidth
                                val speed = velocity.calculateVelocity().x
                                glide = scope.launch {
                                    var last = 0f
                                    AnimationState(0f, speed).animateDecay(splineBasedDecay(density)) {
                                        val moved = ((value - last) * millisPerPx).toLong()
                                        last = value
                                        val next = (panOffset.longValue + moved).coerceIn(0L, currentMaxOffset)
                                        panOffset.longValue = next
                                        if (next == 0L || next == currentMaxOffset) cancelAnimation()
                                    }
                                }
                            } else if (totalDragX < touchSlopPx && totalDragY < touchSlopPx) {
                                val data = currentSeries
                                if (!data.isEmpty && size.width > 0) {
                                    val windowEnd = currentNewest - panOffset.longValue
                                    val windowStart = windowEnd - currentDuration
                                    val progress = ((down.position.x - plotLeftPx) / plotWidth)
                                        .coerceIn(0f, 1f)
                                    val touchedTime = windowStart + (progress * currentDuration).toLong()
                                    val nearest = data.nearestIndexTo(touchedTime)
                                    if (nearest >= 0) {
                                        if (data.times[nearest] == inspectedTime) {
                                            inspectedTime = 0L
                                        } else {
                                            inspectedTime = data.times[nearest]
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                }
                            }
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val data = curve
                    val windowEnd = newestTime - panOffset.longValue
                    val windowStart = windowEnd - windowDurationMillis
                    val from = data.firstIndexAtOrAfter(windowStart)
                    val to = data.lastIndexAtOrBefore(windowEnd)

                    chartSpec.series = data
                    chartSpec.fromIndex = from
                    chartSpec.toIndex = to
                    chartSpec.windowStart = windowStart
                    chartSpec.windowEnd = windowEnd
                    chartSpec.selectedHours = selectedHours
                    chartSpec.unit = unit
                    chartSpec.range = glucoseRange
                    chartSpec.clinicalColors = clinicalColors
                    chartSpec.gridColor = graphGridColor
                    chartSpec.surfaceColor = graphSurfaceColor
                    chartSpec.crosshairColor = graphCrosshairColor
                    chartSpec.selectedTime = inspectedPoint?.timestamp ?: 0L
                    chartSpec.selectedValue = inspectedPoint?.valueMgDl ?: 0f
                    chartSpec.selectedStatus = inspectedPoint?.status ?: GlucoseStatus.IN_RANGE
                    chartSpec.axisMax = renderer.axisCeiling(
                        data.maxValueBetween(windowStart, windowEnd).coerceAtLeast(glucoseRange.veryHighMgDl)
                    )
                    renderer.draw(this, chartSpec)
                }
            }

            WearTimeRangeSelector(
                selectedHours = selectedHours,
                // Tapping the range that is already shown brings it back to now.
                onSelected = { if (it == selectedHours) backToNow() else selectedHours = it }
            )
        }
    }
}
