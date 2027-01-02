package tk.glucodata.ui.components

import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tk.glucodata.ui.model.GlucoseRange
import tk.glucodata.ui.model.GlucoseStatus
import tk.glucodata.ui.model.GlucoseUnit
import tk.glucodata.ui.theme.ClinicalColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Everything the canvas needs for one frame, in mutable form.
 *
 * This is deliberately *not* a data class and is not built in composition. It is owned by the screen
 * and updated in place from the draw phase, which is what lets panning invalidate drawing alone: the
 * window lives in a snapshot state that only the draw lambda reads, so a drag re-runs
 * [WearGraphChartRenderer.draw] and nothing else - no recomposition of the screen and, crucially, no
 * fresh immutable spec allocated per frame.
 */
internal class WearGraphChartSpec {
    var series: WearSeries = WearSeries.Empty

    /** Inclusive index range of the points inside the window; `toIndex < fromIndex` means empty. */
    var fromIndex = 0
    var toIndex = -1

    var windowStart = 0L
    var windowEnd = 0L
    var selectedHours = 3
    var axisMax = 200f
    var unit: GlucoseUnit = GlucoseUnit.MG_DL
    var range = GlucoseRange()

    /** The inspected reading, which need not be one of the curve's own points. 0 for none. */
    var selectedTime = 0L
    var selectedValue = 0f
    var selectedStatus = GlucoseStatus.IN_RANGE

    var clinicalColors: ClinicalColors? = null
    var gridColor: Color = Color.Transparent
    var surfaceColor: Color = Color.Transparent
    var crosshairColor: Color = Color.Transparent

    val visibleCount: Int get() = if (toIndex < fromIndex) 0 else toIndex - fromIndex + 1
    val isEmpty: Boolean get() = visibleCount == 0
}

/**
 * Draws the wear glucose chart without allocating.
 *
 * The previous version of this renderer built, on *every* frame including every frame of a pan: a
 * new spec, a new geometry object, a new transform object, two gradient brushes (each one an
 * `ArrayList` of ten boxed `Pair`s plus a fresh `Shader`), a new `PathEffect`, a new `Stroke`, a
 * `Calendar.getInstance()`, and a `Date` plus a formatted `String` per gridline. On a watch that is
 * enough churn to hold the render thread behind the GC.
 *
 * Everything that depends only on the chart's size or palette is now created once and reused; what
 * remains per frame is arithmetic and draw calls.
 */
internal class WearGraphChartRenderer(
    density: Density,
    textColor: Color,
    clinicalColors: ClinicalColors
) {
    private val axisTextSize = with(density) { 9.sp.toPx() }
    private val timeTextSize = with(density) { 8.5.sp.toPx() }

    private val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = textColor.toArgb()
        textSize = axisTextSize
        textAlign = Paint.Align.RIGHT
    }
    private val targetPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = clinicalColors.inRange.toArgb()
        textSize = axisTextSize
        textAlign = Paint.Align.RIGHT
        isFakeBoldText = true
    }
    private val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = textColor.copy(alpha = 0.8f).toArgb()
        textSize = timeTextSize
        textAlign = Paint.Align.CENTER
    }

    /** Reused rather than `Calendar.getInstance()` per frame. */
    private val calendar = Calendar.getInstance()
    private val timeFormatter = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val axisBaselineOffset = axisTextSize * 0.36f

    // Padding, resolved once per density.
    private val leftPadPx = with(density) { 2.dp.toPx() }
    private val topPadPx = with(density) { 4.dp.toPx() }
    private val rightGutterPx = with(density) { 30.dp.toPx() }
    private val bottomGutterPx = with(density) { 17.dp.toPx() }
    private val minGutterPx = with(density) { 3.dp.toPx() }
    private val minPlotHeightPx = with(density) { 5.dp.toPx() }
    private val axisInsetPx = with(density) { 3.dp.toPx() }
    private val thinStrokePx = with(density) { 0.8.dp.toPx() }
    private val crosshairStrokePx = with(density) { 1.dp.toPx() }
    private val dashOnPx = with(density) { 5.dp.toPx() }
    private val dashOffPx = with(density) { 3.dp.toPx() }
    private val headGlowPx = with(density) { 6.dp.toPx() }
    private val headRadiusPx = with(density) { 2.2.dp.toPx() }
    private val selectGlowPx = with(density) { 7.dp.toPx() }
    private val selectRadiusPx = with(density) { 4.dp.toPx() }
    private val selectCorePx = with(density) { 2.dp.toPx() }
    private val curveStrokePx = with(density) { 2.dp.toPx() }

    // Reusable geometry and paths.
    private val linePath = Path()

    private val curveStroke = Stroke(curveStrokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
    private val dashEffect = PathEffect.dashPathEffect(floatArrayOf(dashOnPx, dashOffPx), 0f)

    // Chart rectangle and value mapping, refreshed at the start of each frame.
    private var chartLeft = 0f
    private var chartTop = 0f
    private var chartRight = 0f
    private var chartBottom = 0f
    private var chartWidth = 0f
    private var chartHeight = 0f
    private var windowStart = 0L
    private var windowSpanMillis = 1L
    private var minValue = AXIS_MIN_MGDL
    private var maxValue = 200f
    private var valueRange = 1f

    // Value-zone gradient, rebuilt only when the mapping or the palette changes.
    private var cachedBrush: Brush? = null
    private var brushTop = Float.NaN
    private var brushBottom = Float.NaN
    private var brushMin = Float.NaN
    private var brushMax = Float.NaN
    private var brushRange: GlucoseRange? = null
    private var brushPalette: ClinicalColors? = null

    // Ring of recently formatted tick labels. Panning advances ticks one step at a time, so this
    // turns a `SimpleDateFormat.format` per gridline per frame into a cache hit almost every time.
    private val tickLabelTimes = LongArray(TICK_CACHE_SIZE) { Long.MIN_VALUE }
    private val tickLabelTexts = arrayOfNulls<String>(TICK_CACHE_SIZE)
    private var tickLabelCursor = 0

    fun axisCeiling(highest: Float): Float {
        val wanted = highest + 20f
        var i = 0
        while (i < AXIS_LADDER.size) {
            if (AXIS_LADDER[i] >= wanted) return AXIS_LADDER[i]
            i++
        }
        return AXIS_LADDER[AXIS_LADDER.size - 1]
    }

    fun draw(scope: DrawScope, spec: WearGraphChartSpec) {
        val colors = spec.clinicalColors ?: return
        with(scope) {
            if (size.width <= 0f || size.height <= 0f) return
            updateGeometry(size.width, size.height, spec)

            drawTargetBand(spec, colors)
            drawValueAxis(spec)
            drawTimeAxis(spec)
            drawCurve(spec, colors)
            drawSelection(spec, colors)
        }
    }

    private fun updateGeometry(width: Float, height: Float, spec: WearGraphChartSpec) {
        chartLeft = leftPadPx
        chartTop = topPadPx
        chartRight = max(minGutterPx, width - rightGutterPx)
        chartBottom = max(minPlotHeightPx, height - bottomGutterPx)
        chartWidth = max(1f, chartRight - chartLeft)
        chartHeight = max(1f, chartBottom - chartTop)
        windowStart = spec.windowStart
        windowSpanMillis = max(1L, spec.windowEnd - spec.windowStart)
        minValue = AXIS_MIN_MGDL
        maxValue = max(spec.axisMax, spec.range.veryHighMgDl + 40f)
        valueRange = max(1f, maxValue - minValue)
    }

    private fun xFor(timestamp: Long): Float {
        val progress = (timestamp - windowStart).toFloat() / windowSpanMillis
        return chartLeft + progress * chartWidth
    }

    private fun yFor(value: Float): Float {
        val clamped = if (value < minValue) minValue else if (value > maxValue) maxValue else value
        return chartBottom - ((clamped - minValue) / valueRange) * chartHeight
    }

    private fun DrawScope.drawTargetBand(spec: WearGraphChartSpec, colors: ClinicalColors) {
        val top = yFor(spec.range.highMgDl)
        val bottom = yFor(spec.range.lowMgDl)
        drawRect(
            color = colors.targetRangeShade,
            topLeft = Offset(chartLeft, top),
            size = Size(chartWidth, max(1f, bottom - top))
        )
    }

    private fun DrawScope.drawValueAxis(spec: WearGraphChartSpec) {
        val axisX = size.width - axisInsetPx
        val step = if (spec.unit == GlucoseUnit.MMOL_L) 36f else 50f
        // A line of text apart, whatever the scale, or the numbers run into each other.
        val skipMargin = axisPaint.textSize * 1.1f
        val lowY = yFor(spec.range.lowMgDl)
        val highY = yFor(spec.range.highMgDl)
        var axisValue = ceil(minValue / step) * step
        while (axisValue <= maxValue) {
            val y = yFor(axisValue)
            // The screen's curve cuts off a number at the very top.
            if (abs(y - lowY) > skipMargin && abs(y - highY) > skipMargin && y > chartTop + skipMargin) {
                val label = spec.unit.format(axisValue)
                val labelWidth = axisPaint.measureText(label)
                drawLine(
                    color = spec.gridColor,
                    start = Offset(chartLeft, y),
                    end = Offset(axisX - labelWidth - axisInsetPx, y),
                    strokeWidth = thinStrokePx
                )
                drawContext.canvas.nativeCanvas.drawText(label, axisX, y + axisBaselineOffset, axisPaint)
            }
            axisValue += step
        }

        drawTargetLine(spec, spec.range.lowMgDl, axisX)
        drawTargetLine(spec, spec.range.highMgDl, axisX)
    }

    private fun DrawScope.drawTargetLine(spec: WearGraphChartSpec, value: Float, axisX: Float) {
        val y = yFor(value)
        val label = spec.unit.format(value)
        val labelWidth = targetPaint.measureText(label)
        drawLine(
            color = spec.clinicalColors!!.inRange.copy(alpha = 0.65f),
            start = Offset(chartLeft, y),
            end = Offset(axisX - labelWidth - axisInsetPx, y),
            strokeWidth = crosshairStrokePx,
            pathEffect = dashEffect
        )
        drawContext.canvas.nativeCanvas.drawText(label, axisX, y + axisBaselineOffset, targetPaint)
    }

    private fun DrawScope.drawTimeAxis(spec: WearGraphChartSpec) {
        val timeStep = when {
            spec.selectedHours <= 1 -> 15 * 60 * 1000L
            spec.selectedHours <= 3 -> 60 * 60 * 1000L
            spec.selectedHours <= 6 -> 2 * 60 * 60 * 1000L
            else -> 3 * 60 * 60 * 1000L
        }
        calendar.timeInMillis = spec.windowStart
        calendar.set(Calendar.MILLISECOND, 0)
        calendar.set(Calendar.SECOND, 0)
        if (timeStep >= 60 * 60 * 1000L) calendar.set(Calendar.MINUTE, 0)
        var tick = calendar.timeInMillis
        if (tick < spec.windowStart) tick += timeStep
        val baseline = size.height - axisInsetPx
        var guard = 0

        while (tick <= spec.windowEnd && guard++ < MAX_TIME_TICKS) {
            val x = xFor(tick)
            val label = tickLabel(tick)
            val half = timePaint.measureText(label) / 2f
            val labelX = if (x < chartLeft + half) chartLeft + half
            else if (x > chartRight - half) chartRight - half
            else x
            drawLine(
                color = spec.gridColor,
                start = Offset(x, chartTop),
                end = Offset(x, chartBottom),
                strokeWidth = thinStrokePx
            )
            drawContext.canvas.nativeCanvas.drawText(label, labelX, baseline, timePaint)
            tick += timeStep
        }
    }

    private fun tickLabel(tick: Long): String {
        var i = 0
        while (i < TICK_CACHE_SIZE) {
            if (tickLabelTimes[i] == tick) {
                tickLabelTexts[i]?.let { return it }
                break
            }
            i++
        }
        val text = timeFormatter.format(Date(tick))
        tickLabelTimes[tickLabelCursor] = tick
        tickLabelTexts[tickLabelCursor] = text
        tickLabelCursor = if (tickLabelCursor + 1 == TICK_CACHE_SIZE) 0 else tickLabelCursor + 1
        return text
    }

    private fun DrawScope.drawCurve(spec: WearGraphChartSpec, colors: ClinicalColors) {
        if (spec.series.isEmpty) return
        val series = spec.series
        // One point more on either side, cut off at the edge, so the curve runs through it instead
        // of ending a few minutes short.
        val from = max(0, spec.fromIndex - 1)
        val to = min(series.size - 1, spec.toIndex + 1)
        if (to < from) return

        val line = linePath.apply { reset() }
        var previousX = 0f
        var previousY = 0f
        for (i in from..to) {
            val x = xFor(series.times[i])
            val y = yFor(series.values[i])
            if (i == from || series.startsSegment(i)) {
                line.moveTo(x, y)
                // A reading on its own still shows, as the dot its round caps make.
                line.lineTo(x, y)
            } else {
                val midpointX = (previousX + x) / 2f
                line.cubicTo(midpointX, previousY, midpointX, y, x, y)
            }
            previousX = x
            previousY = y
        }
        clipRect(left = chartLeft, top = 0f, right = chartRight, bottom = size.height) {
            drawPath(path = line, brush = zoneBrush(spec, colors), style = curveStroke)
        }
        if (spec.toIndex == series.size - 1 && !spec.isEmpty) drawHead(spec, colors)
    }

    private fun DrawScope.drawHead(spec: WearGraphChartSpec, colors: ClinicalColors) {
        val series = spec.series
        val last = spec.toIndex
        val center = Offset(xFor(series.times[last]), yFor(series.values[last]))
        val color = wearStatusColor(series.statusAt(last), colors)
        drawCircle(color.copy(alpha = 0.22f), headGlowPx, center)
        drawCircle(color, headRadiusPx, center)
    }

    private fun DrawScope.drawSelection(spec: WearGraphChartSpec, colors: ClinicalColors) {
        val time = spec.selectedTime
        if (time < spec.windowStart || time > spec.windowEnd) return
        val x = xFor(time)
        val y = yFor(spec.selectedValue)
        drawLine(
            color = spec.crosshairColor,
            start = Offset(x, chartTop),
            end = Offset(x, chartBottom),
            strokeWidth = crosshairStrokePx
        )
        val color = wearStatusColor(spec.selectedStatus, colors)
        drawCircle(color.copy(alpha = 0.25f), selectGlowPx, Offset(x, y))
        drawCircle(color, selectRadiusPx, Offset(x, y))
        drawCircle(spec.surfaceColor, selectCorePx, Offset(x, y))
    }

    /**
     * Gradient that paints the curve in the colour of the range it passes through, rebuilt only when
     * the axis mapping or the palette changes rather than on every frame. Panning changes the mapping
     * on the first frame after the window is resized and then holds it steady, so in practice this
     * runs a handful of times over a drag instead of once per frame.
     */
    private fun zoneBrush(spec: WearGraphChartSpec, palette: ClinicalColors): Brush {
        val cached = cachedBrush
        if (cached != null && brushTop == chartTop && brushBottom == chartBottom &&
            brushMin == minValue && brushMax == maxValue &&
            brushRange == spec.range && brushPalette === palette
        ) {
            return cached
        }

        val top = chartTop
        val bottom = chartBottom
        val span = max(1f, bottom - top)
        val eps = 0.0008f

        fun stopAt(value: Float): Float = ((yFor(value) - top) / span).coerceIn(0f, 1f)

        val positions = FloatArray(ZONE_STOP_COUNT)
        val stopColors = arrayOfNulls<Color>(ZONE_STOP_COUNT)
        var previous = 0f
        var slot = 0
        fun append(position: Float, color: Color) {
            val monotonic = max(previous, min(1f, position))
            previous = monotonic
            positions[slot] = monotonic
            stopColors[slot] = color
            slot++
        }

        append(0f, palette.veryHigh)
        append(stopAt(spec.range.veryHighMgDl), palette.veryHigh)
        append(stopAt(spec.range.veryHighMgDl) + eps, palette.high)
        append(stopAt(spec.range.highMgDl), palette.high)
        append(stopAt(spec.range.highMgDl) + eps, palette.inRange)
        append(stopAt(spec.range.lowMgDl), palette.inRange)
        append(stopAt(spec.range.lowMgDl) + eps, palette.low)
        append(stopAt(spec.range.veryLowMgDl), palette.low)
        append(stopAt(spec.range.veryLowMgDl) + eps, palette.veryLow)
        append(1f, palette.veryLow)

        val colorStops = Array(slot) { index -> positions[index] to requireNotNull(stopColors[index]) }
        val brush = Brush.verticalGradient(colorStops = colorStops, startY = top, endY = bottom)
        cachedBrush = brush
        brushTop = top
        brushBottom = bottom
        brushMin = minValue
        brushMax = maxValue
        brushRange = spec.range
        brushPalette = palette
        return brush
    }

    private companion object {
        const val AXIS_MIN_MGDL = 40f
        const val MAX_TIME_TICKS = 32
        const val TICK_CACHE_SIZE = 16
        const val ZONE_STOP_COUNT = 10

        val AXIS_LADDER = floatArrayOf(200f, 240f, 280f, 320f, 360f, 420f, 500f, 600f)
    }
}

internal fun wearStatusColor(status: GlucoseStatus, colors: ClinicalColors): Color = when (status) {
    GlucoseStatus.VERY_LOW -> colors.veryLow
    GlucoseStatus.LOW -> colors.low
    GlucoseStatus.IN_RANGE -> colors.inRange
    GlucoseStatus.HIGH -> colors.high
    GlucoseStatus.VERY_HIGH -> colors.veryHigh
}
