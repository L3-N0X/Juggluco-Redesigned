package tk.glucodata.ui.graph

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.DecayAnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import tk.glucodata.ui.model.TimeRange
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

/**
 * Visible time window of the glucose graph.
 *
 * The window is kept in plain snapshot state so that the graph can read it from the *draw* phase
 * only: panning and zooming then invalidate drawing without ever recomposing the screen around it.
 * Nothing in here does list work - callers that need the settled window for expensive calculations
 * should observe it through [tk.glucodata.ui.graph.rememberSettledWindow].
 *
 * [startTimeMillis]..[endTimeMillis] is exactly what the canvas shows, always. Following the clock,
 * the window reaches a bit past it ([headroom]), and that is the furthest right it goes: the newest
 * reading and its projection keep clear of the axis labels. The headroom must stay part of the
 * window. Added on top of it while drawing, it came and went with [isLive], so the curve jumped the
 * moment a zoom left the live edge, and the newest readings could not be zoomed into at all.
 */
@Stable
class GraphViewportState(
    private val scope: CoroutineScope,
    initialHistoryMillis: Long = TimeRange.SIX_HOURS.durationMillis
) {
    /** Width of the window, including whatever part of it lies in the future. */
    var durationMillis by mutableLongStateOf(
        durationForHistory(initialHistoryMillis).coerceIn(MIN_DURATION_MILLIS, MAX_DURATION_MILLIS)
    )
        private set

    /** Right edge of the window; up to [headroom] ahead of the clock. */
    var endTimeMillis by mutableLongStateOf(liveEnd(durationMillis))
        private set

    /**
     * Oldest timestamp present in the dataset. Used to stop panning into empty prehistory.
     * `0` disables the lower bound.
     */
    var oldestDataMillis by mutableLongStateOf(0L)

    /**
     * True while the window tracks the wall clock. Any manual pan into the past clears it, panning
     * back to the right edge (or tapping "Now") restores it.
     */
    var isLive by mutableStateOf(true)
        private set

    val startTimeMillis: Long
        get() = endTimeMillis - durationMillis

    /** Day-level identity of the window, so UI can recompose only when the shown day changes. */
    private val dayKeyState = derivedStateOf {
        val start = startTimeMillis
        val end = endTimeMillis.coerceAtMost(System.currentTimeMillis())
        dayIndex(start) * 100_000L + dayIndex(end)
    }
    val dayKey: Long
        get() = dayKeyState.value

    private var animationJob: Job? = null

    /** True while fingers are on the graph: nothing but them moves the window then. */
    private var isInteracting = false

    fun beginInteraction() {
        stopAnimation()
        isInteracting = true
    }

    fun endInteraction() {
        isInteracting = false
    }

    private fun stopAnimation() {
        animationJob?.cancel()
        animationJob = null
    }

    private fun clampEnd(end: Long, duration: Long): Long {
        val newest = liveEnd(duration)
        val oldest = oldestDataMillis
        // A sensor that only just started has less data than the window is wide
        val earliest = if (oldest <= 0L) Long.MIN_VALUE / 4 else minOf(oldest + duration / 5, newest)
        return end.coerceIn(earliest, newest)
    }

    private fun applyWindow(newEnd: Long, newDuration: Long = durationMillis) {
        val duration = newDuration.coerceIn(MIN_DURATION_MILLIS, MAX_DURATION_MILLIS)
        val clamped = clampEnd(newEnd, duration)
        if (duration != durationMillis) durationMillis = duration
        if (clamped != endTimeMillis) endTimeMillis = clamped
        isLive = liveEnd(duration) - clamped <= duration / LIVE_TOLERANCE_DIVISOR
    }

    fun panBy(deltaMillis: Long) {
        if (deltaMillis == 0L) return
        applyWindow(endTimeMillis + deltaMillis)
    }

    /** Pans by a horizontal drag distance in pixels across a chart [chartWidthPx] wide. */
    fun panByPixels(deltaPx: Float, chartWidthPx: Float) {
        if (chartWidthPx <= 0f || deltaPx == 0f) return
        panBy((-(deltaPx / chartWidthPx) * durationMillis).toLong())
    }

    /**
     * Zooms around the instant at [focalFraction] of the window's width, or with [keepLive] around
     * the live edge.
     */
    fun zoomBy(scaleFactor: Float, focalFraction: Float, keepLive: Boolean = false) {
        if (!scaleFactor.isFinite() || scaleFactor <= 0f) return
        val duration = (durationMillis / scaleFactor.toDouble()).toLong()
            .coerceIn(MIN_DURATION_MILLIS, MAX_DURATION_MILLIS)
        if (duration == durationMillis) return
        applyWindow(zoomedEnd(duration, focalFraction, keepLive), duration)
    }

    /** One animated zoom step for a double tap; at the closest zoom it goes back out. */
    fun zoomStep(focalFraction: Float, keepLive: Boolean) {
        val target = if (durationMillis <= MIN_DURATION_MILLIS * 11 / 10) {
            durationForHistory(TimeRange.SIX_HOURS.durationMillis)
        } else {
            (durationMillis / 2).coerceAtLeast(MIN_DURATION_MILLIS)
        }
        animateWindow(zoomedEnd(target, focalFraction, keepLive), target, animate = true)
    }

    private fun zoomedEnd(duration: Long, focalFraction: Float, keepLive: Boolean): Long {
        if (keepLive) return liveEnd(duration)
        val fraction = focalFraction.coerceIn(0f, 1f).toDouble()
        return endTimeMillis + ((1.0 - fraction) * (duration - durationMillis)).toLong()
    }

    /** Momentum scroll after a horizontal drag. */
    fun fling(velocityXPxPerSec: Float, chartWidthPx: Float, decaySpec: DecayAnimationSpec<Float>) {
        stopAnimation()
        if (chartWidthPx <= 0f || abs(velocityXPxPerSec) < MIN_FLING_VELOCITY) {
            settle()
            return
        }
        animationJob = scope.launch {
            var lastValue = 0f
            AnimationState(initialValue = 0f, initialVelocity = -velocityXPxPerSec)
                .animateDecay(decaySpec) {
                    val delta = value - lastValue
                    lastValue = value
                    val before = endTimeMillis
                    panBy((delta / chartWidthPx * durationMillis).toLong())
                    // Stop cleanly once we hit either edge of the data
                    if (endTimeMillis == before && abs(velocity) > 1f && delta != 0f) cancelAnimation()
                }
            settle()
        }
    }

    /** Glides the last bit to the live edge when a gesture ends just short of it. */
    fun settle() {
        val distance = liveEnd(durationMillis) - endTimeMillis
        if (distance > 0L && distance < durationMillis / SNAP_DIVISOR) jumpToNow()
    }

    /** Shows [historyMillis] of readings, plus the room ahead of now while following the clock. */
    fun showHistory(historyMillis: Long, animate: Boolean = true) {
        val duration = durationForHistory(historyMillis).coerceIn(MIN_DURATION_MILLIS, MAX_DURATION_MILLIS)
        // Someone looking at now keeps it on screen; anywhere else the centre stays where it is
        val showsNow = endTimeMillis >= System.currentTimeMillis()
        animateWindow(zoomedEnd(duration, 0.5f, keepLive = showsNow), duration, animate)
    }

    fun jumpTo(targetEndTime: Long, newDuration: Long? = null, animate: Boolean = true) {
        animateWindow(targetEndTime, newDuration ?: durationMillis, animate)
    }

    fun jumpToNow(animate: Boolean = true) {
        animateWindow(liveEnd(durationMillis), durationMillis, animate)
    }

    /** Centres the window on midday of the local date encoded in [dateUtcMillis] (date picker). */
    fun jumpToDate(dateUtcMillis: Long, animate: Boolean = true) {
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = dateUtcMillis
        }
        val localCal = Calendar.getInstance().apply {
            set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
            set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        animateWindow(localCal.timeInMillis + (durationMillis / 2), durationMillis, animate)
    }

    private fun animateWindow(targetEnd: Long, targetDuration: Long, animate: Boolean) {
        stopAnimation()
        val duration = targetDuration.coerceIn(MIN_DURATION_MILLIS, MAX_DURATION_MILLIS)
        val end = clampEnd(targetEnd, duration)
        // The clock ticks on between picking the target and getting here
        val toLive = liveEnd(duration) - targetEnd < 1_000L
        if (!animate) {
            applyWindow(end, duration)
            return
        }

        val fromEnd = endTimeMillis
        val fromDuration = durationMillis
        if (end == fromEnd && duration == fromDuration) return
        val staysLive = toLive && isLive
        val logRatio = ln(duration.toDouble() / fromDuration)

        animationJob = scope.launch {
            animate(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = tween(durationMillis = JUMP_ANIMATION_MILLIS, easing = FastOutSlowInEasing)
            ) { fraction, _ ->
                // Zooming at a constant rate, and moving the edge along with the width, keeps the
                // point the zoom is centred on still.
                val width = (fromDuration * exp(logRatio * fraction)).toLong()
                val progress = if (duration == fromDuration) {
                    fraction.toDouble()
                } else {
                    (width - fromDuration).toDouble() / (duration - fromDuration)
                }
                val edge = if (staysLive) liveEnd(width) else fromEnd + ((end - fromEnd) * progress).toLong()
                applyWindow(edge, width)
            }
            // Land exactly on the requested window, against a clock that moved on meanwhile
            applyWindow(if (toLive) liveEnd(duration) else end, duration)
        }
    }

    /** Called by the live ticker while [isLive]; keeps the right edge pinned to the wall clock. */
    internal fun advanceToNow() {
        if (!isLive || isInteracting || animationJob?.isActive == true) return
        endTimeMillis = liveEnd(durationMillis)
    }

    private fun dayIndex(timeMillis: Long): Long {
        val cal = sharedCalendar
        cal.timeInMillis = timeMillis
        return cal.get(Calendar.YEAR) * 1000L + cal.get(Calendar.DAY_OF_YEAR)
    }

    companion object {
        const val MIN_DURATION_MILLIS = 30 * 60 * 1000L // 30 minutes
        const val MAX_DURATION_MILLIS = 14 * 24 * 3600 * 1000L // 14 days
        /** Within 1% of the live edge the window counts as live. */
        private const val LIVE_TOLERANCE_DIVISOR = 100
        /** Within 6% of the live edge a finished gesture glides the rest of the way. */
        private const val SNAP_DIVISOR = 16
        private const val MIN_FLING_VELOCITY = 80f
        private const val JUMP_ANIMATION_MILLIS = 300

        private const val HEADROOM_FRACTION = 0.11
        private const val MIN_HEADROOM_MILLIS = 20 * 60 * 1000L
        private const val MAX_HEADROOM_DIVISOR = 4

        private val sharedCalendar: Calendar = Calendar.getInstance()

        /**
         * Room ahead of now in a live window of [duration]: enough for the trend projection, but
         * never more than a quarter of the window.
         */
        internal fun headroom(duration: Long): Long =
            (duration * HEADROOM_FRACTION).toLong()
                .coerceAtLeast(MIN_HEADROOM_MILLIS)
                .coerceAtMost(duration / MAX_HEADROOM_DIVISOR)

        /** How much history a live window of [duration] shows. */
        fun historyOf(duration: Long): Long = duration - headroom(duration)

        /** Inverse of [historyOf]: the window that shows [history] up to now. */
        internal fun durationForHistory(history: Long): Long = when {
            history <= MIN_HEADROOM_MILLIS * (MAX_HEADROOM_DIVISOR - 1) ->
                history * MAX_HEADROOM_DIVISOR / (MAX_HEADROOM_DIVISOR - 1)
            history + MIN_HEADROOM_MILLIS <= MIN_HEADROOM_MILLIS / HEADROOM_FRACTION ->
                history + MIN_HEADROOM_MILLIS
            else -> (history / (1.0 - HEADROOM_FRACTION)).toLong()
        }

        private fun liveEnd(duration: Long): Long = System.currentTimeMillis() + headroom(duration)
    }
}

@Composable
fun rememberGraphViewportState(
    initialHistoryMillis: Long = TimeRange.SIX_HOURS.durationMillis
): GraphViewportState {
    val scope = rememberCoroutineScope()
    val state = remember { GraphViewportState(scope, initialHistoryMillis) }

    // Keep the live window pinned to the clock. Only the draw phase observes the window, so this
    // costs one canvas redraw per second and never a recomposition.
    LaunchedEffect(state) {
        while (isActive) {
            delay(1_000L)
            state.advanceToNow()
        }
    }
    return state
}
