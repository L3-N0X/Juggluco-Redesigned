package tk.glucodata.ui.graph

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import tk.glucodata.alerts.AlertEvent
import tk.glucodata.ui.model.DisplayConfig
import tk.glucodata.ui.model.GlucosePoint
import tk.glucodata.ui.model.LogRecord
import kotlin.math.abs
import kotlin.math.max

/**
 * One drawable layer stored as parallel primitive arrays, sorted by time.
 *
 * Drawing reads it straight from the draw phase: the visible slice is found with a binary search,
 * so panning never filters, copies or allocates - which is what used to make the graph stutter.
 */
@Immutable
class GraphSeries(
    val times: LongArray,
    val values: FloatArray,
    /** Ordinal of [tk.glucodata.ui.model.GlucoseStatus] per point. */
    val statuses: ByteArray,
    /** [tk.glucodata.ui.model.GlucosePoint.sensorIndex] per point, so overlapping sensors can be told apart. */
    val sensorIds: IntArray
) {
    val size: Int get() = times.size
    val isEmpty: Boolean get() = times.isEmpty()

    /** Index of the first point at or after [time] (may be [size]). */
    fun firstIndexAtOrAfter(time: Long): Int {
        var low = 0
        var high = times.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (times[mid] < time) low = mid + 1 else high = mid
        }
        return low
    }

    /** Index of the last point at or before [time] (may be -1). */
    fun lastIndexAtOrBefore(time: Long): Int = firstIndexAtOrAfter(time + 1) - 1

    fun hasPointNear(time: Long, tolerance: Long): Boolean {
        val next = firstIndexAtOrAfter(time - tolerance)
        return next < size && times[next] <= time + tolerance
    }

    fun maxValueBetween(startTime: Long, endTime: Long): Float {
        var result = 0f
        var i = firstIndexAtOrAfter(startTime)
        while (i < times.size && times[i] <= endTime) {
            if (values[i] > result) result = values[i]
            i++
        }
        return result
    }

    fun minValueBetween(startTime: Long, endTime: Long): Float {
        var result = Float.MAX_VALUE
        var i = firstIndexAtOrAfter(startTime)
        while (i < times.size && times[i] <= endTime) {
            if (values[i] < result) result = values[i]
            i++
        }
        return if (result == Float.MAX_VALUE) 0f else result
    }

    companion object {
        val Empty = GraphSeries(LongArray(0), FloatArray(0), ByteArray(0), IntArray(0))
    }
}

/**
 * The stream of one sensor. Sensors worn in parallel each keep their own curve: in a shared one
 * their readings alternate, and a curve that is cut at every change of sensor has nothing left to
 * draw.
 */
@Immutable
class SensorCurve(
    val series: GraphSeries,
    /** Per point, whether a newer sensor was measuring by then as well; null if none ever was. */
    val secondary: BooleanArray?
) {
    fun isSecondary(index: Int): Boolean = secondary != null && secondary[index]
}

/** Log entries of the timeline strip, kept sorted with a parallel time array for binary search. */
@Immutable
class GraphEvents(val times: LongArray, val records: List<LogRecord>) {
    val size: Int get() = times.size

    fun firstIndexAtOrAfter(time: Long): Int {
        var low = 0
        var high = times.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (times[mid] < time) low = mid + 1 else high = mid
        }
        return low
    }

    companion object {
        val Empty = GraphEvents(LongArray(0), emptyList())
    }
}

/** Carbs entries that carry a composed meal, kept sorted with a parallel time array for binary search. */
@Immutable
class GraphMeals(val times: LongArray, val records: List<LogRecord>) {
    val size: Int get() = times.size

    fun firstIndexAtOrAfter(time: Long): Int {
        var low = 0
        var high = times.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (times[mid] < time) low = mid + 1 else high = mid
        }
        return low
    }

    companion object {
        val Empty = GraphMeals(LongArray(0), emptyList())
    }
}

@Immutable
class GraphAlertEvents(val times: LongArray, val events: List<AlertEvent>) {
    val size: Int get() = times.size

    fun firstIndexAtOrAfter(time: Long): Int {
        var low = 0
        var high = times.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (times[mid] < time) low = mid + 1 else high = mid
        }
        return low
    }

    companion object {
        val Empty = GraphAlertEvents(LongArray(0), emptyList())
    }
}

/** Everything the canvas needs, precomputed once per data change instead of once per frame. */
@Immutable
class GraphRenderData(
    /** Every sensor's stream readings together, for lookups by time. Drawn as [streamCurves]. */
    val stream: GraphSeries,
    /** One curve per sensor, in drawing order: the most recently started sensor comes last. */
    val streamCurves: List<SensorCurve>,
    val calibratedStream: GraphSeries,
    val history: GraphSeries,
    val calibratedHistory: GraphSeries,
    val scans: GraphSeries,
    val calibratedScans: GraphSeries,
    val events: GraphEvents,
    val meals: GraphMeals,
    val alertEvents: GraphAlertEvents,
    val oldestTime: Long,
    val newestTime: Long
) {
    val isEmpty: Boolean
        get() = stream.isEmpty && calibratedStream.isEmpty && history.isEmpty &&
            calibratedHistory.isEmpty && scans.isEmpty && calibratedScans.isEmpty

    /** Highest curve value inside the window, used to scale the Y axis without clipping peaks. */
    fun maxValueBetween(startTime: Long, endTime: Long, config: DisplayConfig): Float {
        var result = 0f
        if (config.showStream) result = max(result, stream.maxValueBetween(startTime, endTime))
        if (config.showCalibratedStream) result = max(result, calibratedStream.maxValueBetween(startTime, endTime))
        if (config.showHistory) result = max(result, history.maxValueBetween(startTime, endTime))
        if (config.showCalibratedHistory) result = max(result, calibratedHistory.maxValueBetween(startTime, endTime))
        if (config.showScans) result = max(result, scans.maxValueBetween(startTime, endTime))
        if (config.showCalibratedScans) result = max(result, calibratedScans.maxValueBetween(startTime, endTime))
        return result
    }

    companion object {
        val Empty = GraphRenderData(
            GraphSeries.Empty, emptyList(), GraphSeries.Empty, GraphSeries.Empty,
            GraphSeries.Empty, GraphSeries.Empty, GraphSeries.Empty,
            GraphEvents.Empty, GraphMeals.Empty, GraphAlertEvents.Empty, 0L, 0L
        )

        fun build(
            readings: List<GlucosePoint>,
            logs: List<LogRecord>,
            alertEvents: List<AlertEvent>
        ): GraphRenderData {
            if (readings.isEmpty() && logs.isEmpty() && alertEvents.isEmpty()) return Empty

            val stream = ArrayList<GlucosePoint>(readings.size)
            val calibratedStream = ArrayList<GlucosePoint>()
            val history = ArrayList<GlucosePoint>()
            val calibratedHistory = ArrayList<GlucosePoint>()
            val scans = ArrayList<GlucosePoint>()
            val calibratedScans = ArrayList<GlucosePoint>()

            for (pt in readings) {
                val bucket = when {
                    pt.isScan && pt.isCalibrated -> calibratedScans
                    pt.isScan -> scans
                    pt.isHistory && pt.isCalibrated -> calibratedHistory
                    pt.isHistory -> history
                    pt.isCalibrated -> calibratedStream
                    else -> stream
                }
                bucket.add(pt)
            }

            val sortedLogs = logs.sortedBy { it.timestamp }
            val eventTimes = LongArray(sortedLogs.size) { sortedLogs[it].timestamp }
            val mealRecords = sortedLogs.filter { it.hasMeal }
            val mealTimes = LongArray(mealRecords.size) { mealRecords[it].timestamp }
            val sortedAlerts = alertEvents.sortedBy { it.timestamp }
            val alertTimes = LongArray(sortedAlerts.size) { sortedAlerts[it].timestamp }

            val oldest = minOf(
                readings.firstOrNull()?.timestamp ?: Long.MAX_VALUE,
                sortedLogs.firstOrNull()?.timestamp ?: Long.MAX_VALUE,
                sortedAlerts.firstOrNull()?.timestamp ?: Long.MAX_VALUE
            ).takeIf { it != Long.MAX_VALUE } ?: 0L
            val newest = maxOf(
                readings.lastOrNull()?.timestamp ?: 0L,
                sortedLogs.lastOrNull()?.timestamp ?: 0L,
                sortedAlerts.lastOrNull()?.timestamp ?: 0L
            )

            return GraphRenderData(
                stream = toSeries(stream),
                streamCurves = toSensorCurves(stream),
                calibratedStream = toSeries(calibratedStream),
                history = toSeries(history),
                calibratedHistory = toSeries(calibratedHistory),
                scans = toSeries(scans),
                calibratedScans = toSeries(calibratedScans),
                events = GraphEvents(eventTimes, sortedLogs),
                meals = GraphMeals(mealTimes, mealRecords),
                alertEvents = GraphAlertEvents(alertTimes, sortedAlerts),
                oldestTime = oldest,
                newestTime = newest
            )
        }

        /**
         * Splits the stream into one curve per sensor and marks where an older one ran alongside a
         * newer one. Sensors rank by when they started, not by who reported last: two active
         * sensors take turns at that, and the curves would swap colours with every reading.
         */
        private fun toSensorCurves(stream: List<GlucosePoint>): List<SensorCurve> {
            val bySensor = stream.groupBy { it.sensorIndex }.values
                .map { toSeries(it) }
                .sortedBy { it.times.first() }
            return bySensor.mapIndexed { rank, series ->
                var secondary: BooleanArray? = null
                for (newer in rank + 1 until bySensor.size) {
                    val other = bySensor[newer]
                    for (i in other.overlapOf(series)) {
                        if (other.hasPointNear(series.times[i], STREAM_GAP_MILLIS)) {
                            val marks = secondary ?: BooleanArray(series.size).also { secondary = it }
                            marks[i] = true
                        }
                    }
                }
                SensorCurve(series, secondary)
            }
        }

        /** Indices of [older] that lie within the time this series covers. */
        private fun GraphSeries.overlapOf(older: GraphSeries): IntRange =
            older.firstIndexAtOrAfter(times.first())..older.lastIndexAtOrBefore(times.last())

        private fun toSeries(points: List<GlucosePoint>): GraphSeries {
            if (points.isEmpty()) return GraphSeries.Empty
            val sorted = if (isSortedByTime(points)) points else points.sortedBy { it.timestamp }
            val n = sorted.size
            val times = LongArray(n)
            val values = FloatArray(n)
            val statuses = ByteArray(n)
            val sensorIds = IntArray(n)
            for (i in 0 until n) {
                val pt = sorted[i]
                times[i] = pt.timestamp
                values[i] = pt.valueMgDl
                statuses[i] = pt.status.ordinal.toByte()
                sensorIds[i] = pt.sensorIndex
            }
            return GraphSeries(times, values, statuses, sensorIds)
        }

        private fun isSortedByTime(points: List<GlucosePoint>): Boolean {
            for (i in 1 until points.size) {
                if (points[i].timestamp < points[i - 1].timestamp) return false
            }
            return true
        }
    }
}

/**
 * Builds [GraphRenderData] off the main thread, keeping the previous frame's data on screen while
 * the new one is prepared.
 */
@Composable
fun rememberGraphRenderData(
    readings: List<GlucosePoint>,
    logs: List<LogRecord>,
    alertEvents: List<AlertEvent>
): State<GraphRenderData> = produceState(
    initialValue = GraphRenderData.Empty,
    key1 = readings,
    key2 = logs,
    key3 = alertEvents
) {
    value = withContext(Dispatchers.Default) { GraphRenderData.build(readings, logs, alertEvents) }
}

/** An immutable snapshot of the visible window, safe to use as a key for expensive work. */
@Immutable
data class TimeWindow(
    val startMillis: Long,
    val endMillis: Long,
    val isLive: Boolean
) {
    val durationMillis: Long get() = endMillis - startMillis
}

/**
 * Observes the viewport from *outside* composition and republishes it only once the gesture has
 * settled, so stats, labels and logbook filters recompute once per interaction instead of once per
 * frame. While the graph is live, sub-[LIVE_QUANTUM_MILLIS] clock drift is ignored as well.
 */
@Composable
fun rememberSettledWindow(
    viewportState: GraphViewportState,
    debounceMillis: Long = 150L
): TimeWindow {
    var settled by remember {
        mutableStateOf(
            TimeWindow(viewportState.startTimeMillis, viewportState.endTimeMillis, viewportState.isLive)
        )
    }
    LaunchedEffect(viewportState) {
        snapshotFlow {
            TimeWindow(viewportState.startTimeMillis, viewportState.endTimeMillis, viewportState.isLive)
        }
            .distinctUntilChanged()
            .collectLatest { window ->
                val current = settled
                // While live the window creeps forward every second; ignore that drift entirely.
                val threshold = if (window.isLive && current.isLive) LIVE_QUANTUM_MILLIS else 0L
                val movedEnough = abs(window.endMillis - current.endMillis) > threshold ||
                    window.durationMillis != current.durationMillis ||
                    window.isLive != current.isLive
                if (!movedEnough) return@collectLatest
                delay(debounceMillis)
                settled = window
            }
    }
    return settled
}

private const val LIVE_QUANTUM_MILLIS = 30_000L
