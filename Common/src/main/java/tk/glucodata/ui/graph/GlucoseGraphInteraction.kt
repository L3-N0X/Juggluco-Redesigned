package tk.glucodata.ui.graph

import androidx.compose.animation.core.DecayAnimationSpec
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.dp
import tk.glucodata.ui.model.DisplayConfig
import tk.glucodata.ui.model.LogRecord
import kotlin.math.abs
import kotlin.math.max

@Immutable
internal data class InspectedReading(
    val timestamp: Long,
    val valueMgDl: Float,
    val statusOrdinal: Int,
    val previousTimestamp: Long,
    val previousValueMgDl: Float
) {
    val hasDelta: Boolean get() = previousTimestamp > 0L
    val deltaMinutes: Long get() = max(1L, (timestamp - previousTimestamp) / 60_000L)
    val ratePerMinute: Float
        get() = if (!hasDelta) 0f else (valueMgDl - previousValueMgDl) / deltaMinutes.toFloat()
}

internal fun handleTap(
    touchX: Float,
    touchY: Float,
    metrics: ChartMetrics,
    viewportState: GraphViewportState,
    data: GraphRenderData,
    config: DisplayConfig,
    currentSelection: InspectedReading?,
    onLogTapped: (LogRecord) -> Unit,
    onSelectionChanged: (InspectedReading?) -> Unit
) {
    val fraction = ((touchX - metrics.chartLeft) / metrics.chartWidth).coerceIn(0f, 1f)
    val start = viewportState.startTimeMillis
    val span = viewportState.durationMillis
    val touchTime = start + (fraction * span).toLong()

    if (config.showAmounts && touchY >= metrics.chartBottom - metrics.chartHeight * 0.08f) {
        val log = findNearestEvent(data.events, touchTime, (span * 0.045f).toLong())
        if (log != null) {
            onLogTapped(log)
            return
        }
    }

    if (config.showMeals && touchY >= metrics.chartBottom - metrics.chartHeight * 0.08f) {
        val meal = findNearestMeal(data.meals, touchTime, (span * 0.045f).toLong())
        if (meal != null) {
            onLogTapped(meal)
            return
        }
    }

    val nearest = findNearestReading(data, config, touchTime, (span * 0.05f).toLong())
    onSelectionChanged(
        if (nearest != null && nearest.timestamp == currentSelection?.timestamp) null else nearest
    )
}

/** The reading under a finger that is being dragged along the curve; null inside a wide gap. */
internal fun readingAt(
    touchX: Float,
    metrics: ChartMetrics,
    viewportState: GraphViewportState,
    data: GraphRenderData,
    config: DisplayConfig
): InspectedReading? {
    val fraction = ((touchX - metrics.chartLeft) / metrics.chartWidth).coerceIn(0f, 1f)
    val span = viewportState.durationMillis
    val touchTime = viewportState.startTimeMillis + (fraction * span).toLong()
    // Wide enough to reach the newest reading from anywhere in the room ahead of now
    return findNearestReading(data, config, touchTime, span * 3 / 10)
}

private fun findNearestEvent(events: GraphEvents, targetTime: Long, tolerance: Long): LogRecord? {
    if (events.size == 0) return null
    val index = events.firstIndexAtOrAfter(targetTime)
    var best: LogRecord? = null
    var bestDistance = Long.MAX_VALUE
    for (i in (index - 1)..index) {
        if (i < 0 || i >= events.size) continue
        val distance = abs(events.times[i] - targetTime)
        if (distance < bestDistance) {
            bestDistance = distance
            best = events.records[i]
        }
    }
    return if (bestDistance <= tolerance) best else null
}

private fun findNearestMeal(meals: GraphMeals, targetTime: Long, tolerance: Long): LogRecord? {
    if (meals.size == 0) return null
    val index = meals.firstIndexAtOrAfter(targetTime)
    var best: LogRecord? = null
    var bestDistance = Long.MAX_VALUE
    for (i in (index - 1)..index) {
        if (i < 0 || i >= meals.size) continue
        val distance = abs(meals.times[i] - targetTime)
        if (distance < bestDistance) {
            bestDistance = distance
            best = meals.records[i]
        }
    }
    return if (bestDistance <= tolerance) best else null
}

private fun findNearestReading(
    data: GraphRenderData,
    config: DisplayConfig,
    targetTime: Long,
    tolerance: Long
): InspectedReading? {
    var best: InspectedReading? = null
    var bestDistance = Long.MAX_VALUE

    fun consider(series: GraphSeries, enabled: Boolean) {
        if (!enabled || series.isEmpty) return
        val index = series.firstIndexAtOrAfter(targetTime)
        for (i in (index - 1)..index) {
            if (i < 0 || i >= series.size) continue
            val distance = abs(series.times[i] - targetTime)
            if (distance < bestDistance) {
                bestDistance = distance
                // The change is measured against the same sensor, and not across a gap
                var previous = i - 1
                while (previous >= 0 && series.sensorIds[previous] != series.sensorIds[i]) previous--
                if (previous >= 0 && series.times[i] - series.times[previous] > STREAM_GAP_MILLIS) previous = -1
                best = InspectedReading(
                    timestamp = series.times[i],
                    valueMgDl = series.values[i],
                    statusOrdinal = series.statuses[i].toInt(),
                    previousTimestamp = if (previous >= 0) series.times[previous] else 0L,
                    previousValueMgDl = if (previous >= 0) series.values[previous] else 0f
                )
            }
        }
    }

    consider(data.stream, config.showStream)
    consider(data.calibratedStream, config.showCalibratedStream)
    consider(data.history, config.showHistory)
    consider(data.calibratedHistory, config.showCalibratedHistory)
    consider(data.scans, config.showScans)
    consider(data.calibratedScans, config.showCalibratedScans)

    return if (bestDistance <= tolerance) best else null
}

/** What the graph does with the gestures it recognises. */
internal interface GraphGestureCallbacks {
    fun onTap(position: Offset)
    /** Second tap of a double tap, which had [onTap] called for the first one. */
    fun onDoubleTap(position: Offset)
    fun onScrubStart()
    fun onScrub(x: Float)
}

private enum class GraphGesture { UNDECIDED, PAN, PINCH, SCRUB, IGNORED }

/**
 * Pan, pinch, fling, tap, double tap, and hold to scrub along the curve.
 *
 * The graph sits in a vertically scrolling page, so a mostly vertical drag is left alone for the
 * page to scroll; a second finger still turns it into a pinch.
 */
internal suspend fun PointerInputScope.detectGraphGestures(
    viewportState: GraphViewportState,
    decaySpec: DecayAnimationSpec<Float>,
    callbacks: GraphGestureCallbacks
) {
    var lastTapTime = Long.MIN_VALUE / 2
    var lastTapPosition = Offset.Zero

    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val metrics = ChartMetrics(size.width.toFloat(), size.height.toFloat(), this)
        viewportState.beginInteraction()
        try {
            when (trackGesture(down.id, down.position, down.uptimeMillis, metrics, viewportState, decaySpec, callbacks)) {
                GraphGesture.UNDECIDED -> {
                    val isDoubleTap = down.uptimeMillis - lastTapTime < viewConfiguration.doubleTapTimeoutMillis &&
                        (down.position - lastTapPosition).getDistance() < DOUBLE_TAP_DISTANCE.toPx()
                    if (isDoubleTap) {
                        lastTapTime = Long.MIN_VALUE / 2
                        callbacks.onDoubleTap(down.position)
                    } else {
                        lastTapTime = down.uptimeMillis
                        lastTapPosition = down.position
                        callbacks.onTap(down.position)
                    }
                }
                GraphGesture.PINCH -> viewportState.settle()
                else -> Unit
            }
        } finally {
            viewportState.endInteraction()
        }
    }
}

/** Follows one gesture until all fingers are up, and returns what it turned out to be. */
private suspend fun AwaitPointerEventScope.trackGesture(
    firstPointer: PointerId,
    downPosition: Offset,
    downTime: Long,
    metrics: ChartMetrics,
    viewportState: GraphViewportState,
    decaySpec: DecayAnimationSpec<Float>,
    callbacks: GraphGestureCallbacks
): GraphGesture {
    val chartWidth = metrics.chartWidth
    val touchSlop = viewConfiguration.touchSlop
    val velocityTracker = VelocityTracker()
    var gesture = GraphGesture.UNDECIDED
    var lastEventTime = downTime

    var panPointer = firstPointer
    var panStartTime = downTime
    var pannedAfterPinch = false

    var pinchFirst = firstPointer
    var pinchSecond = firstPointer
    var pinchDistance = 0f
    var pinchMidX = 0f
    var pinchStartDistance = 0f
    var keepLive = false
    var heldBackPan = 0f

    while (true) {
        val event = if (gesture == GraphGesture.UNDECIDED) {
            val untilLongPress = (viewConfiguration.longPressTimeoutMillis - (lastEventTime - downTime)).coerceAtLeast(1L)
            val next = withTimeoutOrNull(untilLongPress) { awaitPointerEvent() }
            if (next == null) {
                gesture = GraphGesture.SCRUB
                callbacks.onScrubStart()
                callbacks.onScrub(downPosition.x)
                continue
            }
            next
        } else {
            awaitPointerEvent()
        }
        lastEventTime = event.changes.maxOf { it.uptimeMillis }

        val pressed = event.changes.filter { it.pressed }
        if (pressed.isEmpty()) {
            if (gesture != GraphGesture.UNDECIDED && gesture != GraphGesture.IGNORED) {
                event.changes.forEach { it.consume() }
            }
            if (gesture == GraphGesture.PAN) {
                // Fingers never leave a pinch at the same instant; what the last one does in
                // between is not meant as a swipe
                val isSwipe = !pannedAfterPinch || lastEventTime - panStartTime > PINCH_RELEASE_MILLIS
                viewportState.fling(
                    if (isSwipe) velocityTracker.calculateVelocity().x else 0f,
                    chartWidth,
                    decaySpec
                )
            }
            return gesture
        }

        if (gesture == GraphGesture.SCRUB) {
            callbacks.onScrub(pressed.first().position.x)
            event.changes.forEach { it.consume() }
            continue
        }

        if (pressed.size >= 2) {
            val a = pressed[0]
            val b = pressed[1]
            val distance = (a.position - b.position).getDistance()
            val midX = (a.position.x + b.position.x) / 2f
            if (gesture != GraphGesture.PINCH) {
                gesture = GraphGesture.PINCH
                pinchStartDistance = distance
                heldBackPan = 0f
                keepLive = viewportState.keepsLiveAt(midX / chartWidth)
            } else if (a.id == pinchFirst && b.id == pinchSecond) {
                if (pinchDistance > MIN_PINCH_DISTANCE.toPx() && distance > MIN_PINCH_DISTANCE.toPx()) {
                    viewportState.zoomBy(distance / pinchDistance, (midX - metrics.chartLeft) / chartWidth, keepLive)
                }
                if (keepLive) {
                    // Spreading the fingers unevenly shifts their centre too. Only moving both
                    // of them the same way lets go of the live edge.
                    heldBackPan += midX - pinchMidX
                    if (heldBackPan > RELEASE_LIVE_DISTANCE.toPx() + abs(distance - pinchStartDistance) / 2f) {
                        keepLive = false
                    }
                } else {
                    viewportState.panByPixels(midX - pinchMidX, chartWidth)
                }
            }
            // Another pair of fingers only sets the new reference, or the window would jump
            pinchFirst = a.id
            pinchSecond = b.id
            pinchDistance = distance
            pinchMidX = midX
            event.changes.forEach { it.consume() }
            continue
        }

        val change = pressed.first()
        when (gesture) {
            GraphGesture.PINCH -> {
                gesture = GraphGesture.PAN
                pannedAfterPinch = true
                panPointer = change.id
                panStartTime = change.uptimeMillis
                velocityTracker.resetTracking()
                change.consume()
            }
            GraphGesture.UNDECIDED -> {
                velocityTracker.addPosition(change.uptimeMillis, change.position)
                val moved = change.position - downPosition
                if (abs(moved.x) > touchSlop && abs(moved.x) > abs(moved.y)) {
                    gesture = GraphGesture.PAN
                    panPointer = change.id
                    change.consume()
                } else if (abs(moved.y) > touchSlop) {
                    gesture = GraphGesture.IGNORED
                }
            }
            GraphGesture.PAN -> {
                if (change.id != panPointer) {
                    panPointer = change.id
                    velocityTracker.resetTracking()
                }
                velocityTracker.addPosition(change.uptimeMillis, change.position)
                viewportState.panByPixels(change.position.x - change.previousPosition.x, chartWidth)
                change.consume()
            }
            else -> Unit
        }
    }
}

/**
 * Whether zooming at [fraction] of the width stays with the newest readings. Two fingers can't both
 * be put at the edge of the screen, so anywhere in its right half means "zoom into now"; zooming
 * around the exact point between them would push the newest readings out of view.
 */
internal fun GraphViewportState.keepsLiveAt(fraction: Float): Boolean =
    isLive && fraction >= KEEP_LIVE_FRACTION

private const val KEEP_LIVE_FRACTION = 0.45f
private const val PINCH_RELEASE_MILLIS = 120L
private val MIN_PINCH_DISTANCE = 16.dp
private val RELEASE_LIVE_DISTANCE = 40.dp
private val DOUBLE_TAP_DISTANCE = 48.dp
