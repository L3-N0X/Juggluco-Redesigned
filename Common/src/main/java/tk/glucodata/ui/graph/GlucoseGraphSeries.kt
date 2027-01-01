package tk.glucodata.ui.graph

import tk.glucodata.ui.model.GlucoseRange
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import tk.glucodata.ui.theme.ClinicalColors

/** Readings further apart than this are not joined: nobody knows what happened in between. */
internal const val STREAM_GAP_MILLIS = 25 * 60 * 1000L
private const val HISTORY_GAP_MILLIS = 35 * 60 * 1000L

/**
 * The main sensor curves, one per sensor ([SensorCurve]). Each has two modes: a smooth curve while
 * individual readings are resolvable, and a per-column min/max envelope once the window holds more
 * points than the chart has columns - which keeps multi-day views both honest (peaks survive) and
 * cheap.
 *
 * Where a newer sensor was worn at the same time, the older one is drawn muted beneath it. On its
 * own it keeps the normal colours, so the muting always marks the overlap.
 */
internal fun DrawScope.drawStreamCurves(
    chart: ChartTransform,
    curves: List<SensorCurve>,
    clinicalColors: ClinicalColors,
    range: GlucoseRange,
    scratch: GraphScratch
) {
    for (curve in curves) {
        val series = curve.series
        val first = series.firstIndexAtOrAfter(chart.startTime)
        val last = series.lastIndexAtOrBefore(chart.endTime)
        // Two readings beyond either edge: one to run the line off the chart, and its neighbour so
        // that the slope there doesn't depend on where the edge happens to be
        val from = (first - 2).coerceAtLeast(0)
        val to = (last + 2).coerceAtMost(series.size - 1)
        if (to < from) continue

        val brushes = scratch.zoneBrushes(chart, clinicalColors, range, dimmed = false)
        val dimmedBrushes = if (curve.secondary != null) {
            scratch.zoneBrushes(chart, clinicalColors, range, dimmed = true)
        } else {
            brushes
        }
        if (last - first + 1 > chart.metrics.chartWidth * 1.2f) {
            drawEnvelope(chart, curve, from, to, brushes, dimmedBrushes, scratch)
        } else {
            drawSmoothCurve(chart, curve, from, to, brushes, dimmedBrushes, scratch)
        }
    }
}

/** Marks the newest reading, with a faint line down to the time axis. */
internal fun DrawScope.drawCurveHead(
    chart: ChartTransform,
    stream: GraphSeries,
    clinicalColors: ClinicalColors,
    surfaceColor: Color
) {
    val last = stream.size - 1
    if (last < 0 || stream.times[last] !in chart.startTime..chart.endTime) return
    val hx = chart.x(stream.times[last])
    val hy = chart.y(stream.values[last])
    val color = statusColor(stream.statuses[last].toInt(), clinicalColors)
    drawLine(
        color = color.copy(alpha = 0.20f),
        start = Offset(hx, hy + chart.px(5f)),
        end = Offset(hx, chart.metrics.chartBottom),
        strokeWidth = chart.px(1f)
    )
    drawCircle(color.copy(alpha = 0.22f), chart.px(8.5f), Offset(hx, hy))
    drawCircle(surfaceColor, chart.px(4.5f), Offset(hx, hy))
    drawCircle(color, chart.px(3.2f), Offset(hx, hy))
}

private const val PROJECTION_MINUTES = 15
private const val PROJECTION_MILLIS = PROJECTION_MINUTES * 60 * 1000L

/**
 * Subtle 15-minute trend projection forward from the live reading using the sensor's current
 * rate of change (mg/dL/min), helping the user anticipate imminent highs or lows.
 */
internal fun DrawScope.drawTrendProjection(
    chart: ChartTransform,
    headTime: Long,
    headValueMgDl: Float,
    ratePerMinute: Float,
    range: GlucoseRange,
    clinicalColors: ClinicalColors,
    surfaceColor: Color
) {
    if (!ratePerMinute.isFinite() || headTime < chart.startTime || headTime > chart.endTime) return
    // Zoomed in far enough the 15 minutes don't fit; the line then simply leaves the chart
    val projectedTime = headTime + PROJECTION_MILLIS

    val projectedValue = (headValueMgDl + ratePerMinute * PROJECTION_MINUTES)
        .coerceIn(chart.minValue, chart.maxValue)

    val startX = chart.x(headTime)
    val startY = chart.y(headValueMgDl)
    val endX = chart.x(projectedTime)
    val endY = chart.y(projectedValue)
    if (endX - startX < chart.px(6f)) return

    val projectedStatus = range.statusOf(projectedValue)
    val color = statusColor(projectedStatus.ordinal, clinicalColors)
    val dash = PathEffect.dashPathEffect(floatArrayOf(chart.px(3.5f), chart.px(3.5f)), 0f)

    drawLine(
        color = color.copy(alpha = 0.65f),
        start = Offset(startX, startY),
        end = Offset(endX, endY),
        strokeWidth = chart.px(1.8f),
        cap = StrokeCap.Round,
        pathEffect = dash
    )
    drawCircle(surfaceColor, chart.px(3.2f), Offset(endX, endY))
    drawCircle(
        color = color.copy(alpha = 0.78f),
        radius = chart.px(2.8f),
        center = Offset(endX, endY),
        style = Stroke(width = chart.px(1.4f))
    )
}

/** A new run starts after a gap, and where the curve changes between its normal and muted colours. */
private fun SensorCurve.breaksRunAt(index: Int): Boolean =
    series.times[index] - series.times[index - 1] > STREAM_GAP_MILLIS ||
        isSecondary(index) != isSecondary(index - 1)

private fun DrawScope.drawSmoothCurve(
    chart: ChartTransform,
    curve: SensorCurve,
    from: Int,
    to: Int,
    brushes: ZoneBrushes,
    dimmedBrushes: ZoneBrushes,
    scratch: GraphScratch
) {
    val series = curve.series
    val count = to - from + 1
    scratch.preparePoints(count)
    val xs = scratch.pointX
    val ys = scratch.pointY
    for (i in 0 until count) {
        xs[i] = chart.x(series.times[from + i])
        ys[i] = chart.y(series.values[from + i])
    }

    var runStart = 0
    for (i in 1..count) {
        if (i < count && !curve.breaksRunAt(from + i)) continue
        val runBrushes = if (curve.isSecondary(from + runStart)) dimmedBrushes else brushes
        // Where only the colour changes the curve carries on, so this run reaches the next point
        val joinsNext = i < count && series.times[from + i] - series.times[from + i - 1] <= STREAM_GAP_MILLIS
        drawRun(chart, scratch, runStart, if (joinsNext) i else i - 1, runBrushes)
        runStart = i
    }
}

/**
 * Draws the points [first]..[last] of the scratch buffers as one monotone cubic curve: it passes
 * through every reading, and between two of them never leaves their range. So there are no peaks that
 * were not measured, nor the stair steps that level control points give a steady rise.
 */
private fun DrawScope.drawRun(
    chart: ChartTransform,
    scratch: GraphScratch,
    first: Int,
    last: Int,
    brushes: ZoneBrushes
) {
    val xs = scratch.pointX
    val ys = scratch.pointY
    if (first == last) {
        // A reading without neighbours, cut off by gaps on both sides
        drawCircle(brushes.line, chart.px(1.8f), Offset(xs[first], ys[first]))
        return
    }

    val line = scratch.linePath.apply { reset() }
    val area = scratch.areaPath.apply { reset() }
    line.moveTo(xs[first], ys[first])
    area.moveTo(xs[first], chart.metrics.chartBottom)
    area.lineTo(xs[first], ys[first])
    var slope = monotoneSlope(xs, ys, first, first, last)
    for (i in first + 1..last) {
        val nextSlope = monotoneSlope(xs, ys, i, first, last)
        val third = (xs[i] - xs[i - 1]) / 3f
        val c1x = xs[i - 1] + third
        val c1y = ys[i - 1] + slope * third
        val c2x = xs[i] - third
        val c2y = ys[i] - nextSlope * third
        line.cubicTo(c1x, c1y, c2x, c2y, xs[i], ys[i])
        area.cubicTo(c1x, c1y, c2x, c2y, xs[i], ys[i])
        slope = nextSlope
    }
    area.lineTo(xs[last], chart.metrics.chartBottom)
    area.close()
    drawPath(area, brushes.area)
    drawPath(line, brushes.line, style = curveStroke(chart))
}

private fun curveStroke(chart: ChartTransform) =
    Stroke(width = chart.px(2.6f), cap = StrokeCap.Round, join = StrokeJoin.Round)

/** Fritsch-Carlson slope at point [i] of the run [first]..[last]. */
private fun monotoneSlope(xs: FloatArray, ys: FloatArray, i: Int, first: Int, last: Int): Float {
    val before = if (i > first) secant(xs, ys, i - 1) else secant(xs, ys, i)
    val after = if (i < last) secant(xs, ys, i) else before
    if (before * after <= 0f) return 0f
    if (i == first || i == last) return before
    val h0 = xs[i] - xs[i - 1]
    val h1 = xs[i + 1] - xs[i]
    val w0 = 2f * h1 + h0
    val w1 = h1 + 2f * h0
    return (w0 + w1) / (w0 / before + w1 / after)
}

private fun secant(xs: FloatArray, ys: FloatArray, i: Int): Float {
    val dx = xs[i + 1] - xs[i]
    return if (dx > 0f) (ys[i + 1] - ys[i]) / dx else 0f
}

/**
 * Per-column min/max band with a mean line, used once the window holds more points than the chart
 * has columns.
 *
 * Columns are cut at fixed times rather than at fixed pixels, so a reading stays with the same
 * neighbours and the curve doesn't flicker while it is panned. A column without a reading is skipped
 * over; only a real gap interrupts the line.
 */
private fun DrawScope.drawEnvelope(
    chart: ChartTransform,
    curve: SensorCurve,
    from: Int,
    to: Int,
    brushes: ZoneBrushes,
    dimmedBrushes: ZoneBrushes,
    scratch: GraphScratch
) {
    val series = curve.series
    val columnMillis = (chart.spanMillis * chart.px(ENVELOPE_COLUMN_DP) / chart.metrics.chartWidth)
        .toLong().coerceAtLeast(1L)
    scratch.preparePoints(to - from + 1)
    val xs = scratch.pointX
    val means = scratch.pointY
    val tops = scratch.pointTop
    val bottoms = scratch.pointBottom
    var columns = 0

    fun flushRun(dimmed: Boolean) {
        if (columns == 0) return
        val runBrushes = if (dimmed) dimmedBrushes else brushes
        if (columns > 1) {
            val band = scratch.markerPath.apply { reset() }
            band.moveTo(xs[0], tops[0])
            for (c in 1 until columns) band.lineTo(xs[c], tops[c])
            for (c in columns - 1 downTo 0) band.lineTo(xs[c], bottoms[c])
            band.close()
            drawPath(band, runBrushes.line, alpha = 0.28f)
        }
        drawRun(chart, scratch, 0, columns - 1, runBrushes)
        columns = 0
    }

    var i = from
    while (i <= to) {
        if (i > from && curve.breaksRunAt(i)) flushRun(curve.isSecondary(i - 1))
        val column = series.times[i] / columnMillis
        var low = series.values[i]
        var high = low
        var sum = 0f
        var timeSum = 0L
        val start = i
        do {
            val value = series.values[i]
            if (value < low) low = value
            if (value > high) high = value
            sum += value
            timeSum += series.times[i] - series.times[start]
            i++
        } while (i <= to && series.times[i] / columnMillis == column && !curve.breaksRunAt(i))
        val readings = i - start
        xs[columns] = chart.x(series.times[start] + timeSum / readings)
        means[columns] = chart.y(sum / readings)
        tops[columns] = chart.y(high)
        bottoms[columns] = chart.y(low)
        columns++
    }
    flushRun(curve.isSecondary(to))
}

private const val ENVELOPE_COLUMN_DP = 1.5f

/** 15-minute sensor history: dots joined by a light dashed line. */
internal fun DrawScope.drawPointLayer(
    chart: ChartTransform,
    series: GraphSeries,
    color: Color,
    scratch: GraphScratch
) {
    if (series.isEmpty) return
    val from = (series.firstIndexAtOrAfter(chart.startTime) - 1).coerceAtLeast(0)
    val to = (series.lastIndexAtOrBefore(chart.endTime) + 1).coerceAtMost(series.size - 1)
    if (to < from) return

    val path = scratch.dashedPath.apply { reset() }
    var started = false
    for (i in from..to) {
        val x = chart.x(series.times[i])
        val y = chart.y(series.values[i])
        val gap = i > from && (series.times[i] - series.times[i - 1] > HISTORY_GAP_MILLIS)
        if (!started || gap) path.moveTo(x, y) else path.lineTo(x, y)
        started = true
    }
    drawPath(
        path = path,
        color = color.copy(alpha = 0.55f),
        style = Stroke(
            width = chart.px(1.2f),
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(chart.px(4f), chart.px(4f)), 0f)
        )
    )

    val radius = chart.px(1.8f)
    val minSpacing = chart.px(6f)
    var lastX = -Float.MAX_VALUE
    for (i in from..to) {
        val x = chart.x(series.times[i])
        if (x - lastX < minSpacing) continue
        lastX = x
        drawCircle(color, radius, Offset(x, chart.y(series.values[i])))
    }
}

internal fun DrawScope.drawDashedCurve(
    chart: ChartTransform,
    series: GraphSeries,
    color: Color,
    scratch: GraphScratch
) {
    if (series.isEmpty) return
    val from = (series.firstIndexAtOrAfter(chart.startTime) - 1).coerceAtLeast(0)
    val to = (series.lastIndexAtOrBefore(chart.endTime) + 1).coerceAtMost(series.size - 1)
    if (to < from) return

    val path = scratch.dashedPath.apply { reset() }
    var started = false
    for (i in from..to) {
        val x = chart.x(series.times[i])
        val y = chart.y(series.values[i])
        val gap = i > from && (series.times[i] - series.times[i - 1] > STREAM_GAP_MILLIS)
        if (!started || gap) path.moveTo(x, y) else path.lineTo(x, y)
        started = true
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(
            width = chart.px(1.8f),
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(chart.px(6f), chart.px(4f)), 0f)
        )
    )
}

internal fun DrawScope.drawScanLayer(
    chart: ChartTransform,
    series: GraphSeries,
    color: Color,
    surfaceColor: Color,
    scratch: GraphScratch
) {
    if (series.isEmpty) return
    val from = series.firstIndexAtOrAfter(chart.startTime)
    val to = series.lastIndexAtOrBefore(chart.endTime)
    if (to < from) return

    val path = scratch.markerPath
    val r = chart.px(4.5f)
    for (i in from..to) {
        val x = chart.x(series.times[i])
        val y = chart.y(series.values[i])
        path.reset()
        path.moveTo(x, y - r)
        path.lineTo(x + r, y)
        path.lineTo(x, y + r)
        path.lineTo(x - r, y)
        path.close()
        drawPath(path, color)
        drawPath(path, surfaceColor, style = Stroke(width = chart.px(1f)))
    }
}
