package tk.glucodata.ui.graph

import android.content.Context
import android.graphics.Paint
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tk.glucodata.R
import tk.glucodata.ui.model.GlucoseRange
import tk.glucodata.ui.model.GlucoseUnit
import tk.glucodata.ui.model.LogRecord
import tk.glucodata.ui.model.LogType
import tk.glucodata.ui.theme.ClinicalColors
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal val HISTORY_COLOR = Color(0xFF818CF8)
internal val CALIBRATED_COLOR = Color(0xFF06B6D4)
internal val SCAN_COLOR = Color(0xFFF43F5E)
internal const val AXIS_MIN = 40f

/** Reusable native paints; text sizes resolved once per density/colour change. */
internal class GraphPaints(density: Density, textColor: Color, clinicalColors: ClinicalColors) {
    private val axisTextSize = with(density) { 10.5.sp.toPx() }
    private val timeTextSize = with(density) { 10.sp.toPx() }
    private val eventTextSize = with(density) { 9.5.sp.toPx() }

    val axis = Paint().apply {
        isAntiAlias = true
        color = textColor.toArgb()
        textSize = axisTextSize
        textAlign = Paint.Align.RIGHT
    }
    val target = Paint().apply {
        isAntiAlias = true
        color = clinicalColors.inRange.toArgb()
        textSize = axisTextSize
        textAlign = Paint.Align.RIGHT
        isFakeBoldText = true
    }
    val time = Paint().apply {
        isAntiAlias = true
        color = textColor.toArgb()
        textSize = timeTextSize
        textAlign = Paint.Align.CENTER
    }
    val dayLabel = Paint().apply {
        isAntiAlias = true
        color = textColor.toArgb()
        textSize = timeTextSize
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    val event = Paint().apply {
        isAntiAlias = true
        textSize = eventTextSize
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    /** Vertical offset that centres axis text on its grid line. */
    val axisBaselineOffset = axisTextSize * 0.36f
    val timeLabelOffset = with(density) { 16.dp.toPx() }

    private val locale = Locale.getDefault()
    val timeFormat: DateFormat = DateFormat.getTimeInstance(DateFormat.SHORT, locale)
    val dayFormat: SimpleDateFormat = SimpleDateFormat(
        android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEMMMd"),
        locale
    )
}

internal class ZoneBrushes(val line: Brush, val area: Brush)

/**
 * Translucent alpha for a secondary overlapping sensor's curve. Keeps the range hue readable
 * in both light and dark modes instead of darkening toward black.
 */
private const val SECONDARY_SENSOR_ALPHA = 0.40f

/**
 * Per-frame scratch space: paths, curve point buffers and cached value-zone gradients.
 * Normal and secondary-sensor brushes are cached together under one shared geometry key so
 * alternating calls never evict each other or reallocate shaders during panning.
 */
internal class GraphScratch {
    val linePath = Path()
    val areaPath = Path()
    val dashedPath = Path()
    val markerPath = Path()

    /** Screen positions of the curve being drawn; an envelope adds the edges of its band. */
    var pointX = FloatArray(0)
        private set
    var pointY = FloatArray(0)
        private set
    var pointTop = FloatArray(0)
        private set
    var pointBottom = FloatArray(0)
        private set

    fun preparePoints(count: Int) {
        if (pointX.size >= count) return
        val size = count + count / 2
        pointX = FloatArray(size)
        pointY = FloatArray(size)
        pointTop = FloatArray(size)
        pointBottom = FloatArray(size)
    }

    private val eventLabels = java.util.IdentityHashMap<LogRecord, String>()
    private var eventLabelsOf: GraphEvents? = null
    private var eventLabelsUnit: GlucoseUnit? = null

    /** [eventLabel], formatted once per entry instead of once per frame. */
    fun labelOf(context: Context, events: GraphEvents, record: LogRecord, unit: GlucoseUnit): String {
        if (eventLabelsOf !== events || eventLabelsUnit != unit) {
            eventLabels.clear()
            eventLabelsOf = events
            eventLabelsUnit = unit
        }
        return eventLabels.getOrPut(record) { eventLabel(context, record, unit) }
    }

    private var normalBrushes: ZoneBrushes? = null
    private var secondaryBrushes: ZoneBrushes? = null
    private var brushTop = Float.NaN
    private var brushBottom = Float.NaN
    private var brushMin = Float.NaN
    private var brushMax = Float.NaN
    private var brushRange: GlucoseRange? = null
    private var brushPalette: ClinicalColors? = null

    fun zoneBrushes(
        chart: ChartTransform,
        colors: ClinicalColors,
        range: GlucoseRange,
        dimmed: Boolean = false
    ): ZoneBrushes {
        val top = chart.metrics.chartTop
        val bottom = chart.metrics.chartBottom
        val geometryMatches = brushTop == top && brushBottom == bottom &&
            brushMin == chart.minValue && brushMax == chart.maxValue &&
            brushRange == range && brushPalette === colors

        if (!geometryMatches || normalBrushes == null || secondaryBrushes == null) {
            normalBrushes = buildZoneBrushes(chart, colors, range, lineAlpha = 1f, areaAlpha = 0.16f)
            secondaryBrushes = buildZoneBrushes(chart, colors, range, lineAlpha = SECONDARY_SENSOR_ALPHA, areaAlpha = 0.06f)
            brushTop = top
            brushBottom = bottom
            brushMin = chart.minValue
            brushMax = chart.maxValue
            brushRange = range
            brushPalette = colors
        }
        return if (dimmed) secondaryBrushes!! else normalBrushes!!
    }

    private fun buildZoneBrushes(
        chart: ChartTransform,
        colors: ClinicalColors,
        range: GlucoseRange,
        lineAlpha: Float,
        areaAlpha: Float
    ): ZoneBrushes {
        val top = chart.metrics.chartTop
        val bottom = chart.metrics.chartBottom
        fun stopAt(value: Float): Float =
            ((chart.y(value) - top) / (bottom - top).coerceAtLeast(1f)).coerceIn(0f, 1f)

        val eps = 0.0008f
        val raw = ArrayList<Pair<Float, Color>>(10)
        raw.add(0f to colors.veryHigh.copy(alpha = lineAlpha))
        raw.add(stopAt(range.veryHighMgDl) to colors.veryHigh.copy(alpha = lineAlpha))
        raw.add((stopAt(range.veryHighMgDl) + eps) to colors.high.copy(alpha = lineAlpha))
        raw.add(stopAt(range.highMgDl) to colors.high.copy(alpha = lineAlpha))
        raw.add((stopAt(range.highMgDl) + eps) to colors.inRange.copy(alpha = lineAlpha))
        raw.add(stopAt(range.lowMgDl) to colors.inRange.copy(alpha = lineAlpha))
        raw.add((stopAt(range.lowMgDl) + eps) to colors.low.copy(alpha = lineAlpha))
        raw.add(stopAt(range.veryLowMgDl) to colors.low.copy(alpha = lineAlpha))
        raw.add((stopAt(range.veryLowMgDl) + eps) to colors.veryLow.copy(alpha = lineAlpha))
        raw.add(1f to colors.veryLow.copy(alpha = lineAlpha))

        var previous = 0f
        val stops = Array(raw.size) { index ->
            val (position, color) = raw[index]
            val monotonic = max(previous, min(1f, position))
            previous = monotonic
            monotonic to color
        }
        // Keep crisp 5-zone color stops on the curve stroke, while fading the area fill smoothly
        // to transparent before the low-glucose zone so an in-range curve never casts a false
        // amber/red stripe beneath y=70 that abruptly terminates at "now".
        val lowStop = stopAt(range.lowMgDl)
        val areaStops = arrayOf(
            0f to colors.veryHigh.copy(alpha = areaAlpha * 1.15f),
            stopAt(range.highMgDl) to colors.high.copy(alpha = areaAlpha),
            (stopAt(range.highMgDl) + eps).coerceAtMost(1f) to colors.inRange.copy(alpha = areaAlpha),
            lowStop to colors.inRange.copy(alpha = areaAlpha * 0.25f),
            (lowStop + 0.08f).coerceAtMost(1f) to Color.Transparent,
            1f to Color.Transparent
        )

        return ZoneBrushes(
            line = Brush.verticalGradient(colorStops = stops, startY = top, endY = bottom),
            area = Brush.verticalGradient(colorStops = areaStops, startY = top, endY = bottom)
        )
    }
}

internal fun statusColor(ordinal: Int, colors: ClinicalColors): Color = when (ordinal) {
    0 -> colors.veryLow
    1 -> colors.low
    2 -> colors.inRange
    3 -> colors.high
    else -> colors.veryHigh
}

internal fun eventLabel(context: Context, record: LogRecord, unit: GlucoseUnit): String {
    val sep = java.text.DecimalFormatSymbols.getInstance(Locale.getDefault()).decimalSeparator
    fun fmt(v: Float, decimals: Int): String =
        tk.glucodata.ui.components.plainAmount(v, decimals).replace('.', sep)
    return when (record.type) {
        LogType.RAPID_INSULIN ->
            context.getString(R.string.value_with_unit, fmt(record.value, 1), context.getString(R.string.unit_insulin_short))
        LogType.BASAL_INSULIN ->
            context.getString(R.string.value_with_unit, fmt(record.value, 1), context.getString(R.string.unit_insulin_short))
        LogType.CARBS, LogType.MEAL ->
            context.getString(R.string.value_with_unit, "${record.value.roundToInt()}", context.getString(R.string.unit_carbs_short))
        LogType.BLOOD_GLUCOSE -> unit.format(record.value)
        LogType.CUSTOM -> if (record.value != 0f) LogRecord.formatCustomAmount(record.value).replace('.', sep) else ""
    }
}

/** Auto-fit ladder for the top of the value axis with a comfortable 220 mg/dL floor. */
internal fun axisCeiling(highest: Float): Float {
    val ladder = floatArrayOf(220f, 250f, 300f, 350f, 400f, 450f, 500f, 600f)
    val wanted = highest + 15f
    for (step in ladder) if (wanted <= step) return step
    return ladder.last()
}
