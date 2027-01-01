package tk.glucodata.ui.graph

import tk.glucodata.ui.model.GlucoseRange
import android.graphics.Paint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import tk.glucodata.ui.model.GlucoseUnit
import tk.glucodata.ui.theme.ClinicalColors
import java.util.Calendar
import java.util.Date
import kotlin.math.abs
import kotlin.math.ceil

private const val MINUTE_MILLIS = 60 * 1000L
private const val HOUR_MILLIS = 60 * MINUTE_MILLIS
private const val DAY_MINUTES = 24 * 60

internal fun DrawScope.drawTargetBand(
    chart: ChartTransform,
    range: GlucoseRange,
    bandColor: Color
) {
    val topY = chart.y(range.highMgDl)
    val bottomY = chart.y(range.lowMgDl)
    drawRect(
        color = bandColor,
        topLeft = Offset(chart.metrics.chartLeft, topY),
        size = Size(chart.metrics.chartWidth, (bottomY - topY).coerceAtLeast(1f))
    )
}

/**
 * Full-bleed horizontal grid lines & dashed target boundary lines spanning edge-to-edge.
 * Drawn underneath the glucose curve so lines never obscure data.
 */
internal fun DrawScope.drawValueGrid(
    chart: ChartTransform,
    unit: GlucoseUnit,
    range: GlucoseRange,
    gridColor: Color,
    clinicalColors: ClinicalColors
) {
    val metrics = chart.metrics
    val step = if (unit == GlucoseUnit.MMOL_L) 36f else 50f
    val strokeWidth = chart.px(0.75f)

    var value = ceil(chart.minValue / step) * step
    if (value == chart.minValue) value += step
    while (value < chart.maxValue) {
        if (abs(value - range.lowMgDl) > step * 0.35f && abs(value - range.highMgDl) > step * 0.35f) {
            val y = chart.y(value)
            drawLine(gridColor, Offset(metrics.chartLeft, y), Offset(metrics.chartRight, y), strokeWidth)
        }
        value += step
    }

    val dash = PathEffect.dashPathEffect(floatArrayOf(chart.px(6f), chart.px(4f)), 0f)
    val targetLineColor = clinicalColors.inRange.copy(alpha = 0.58f)
    val highY = chart.y(range.highMgDl)
    val lowY = chart.y(range.lowMgDl)
    drawLine(targetLineColor, Offset(metrics.chartLeft, highY), Offset(metrics.chartRight, highY), chart.px(1.1f), pathEffect = dash)
    drawLine(targetLineColor, Offset(metrics.chartLeft, lowY), Offset(metrics.chartRight, lowY), chart.px(1.1f), pathEffect = dash)
}

/**
 * Floating right-aligned Y-axis labels drawn above the curve with a soft translucent backdrop
 * so labels stay crisp edge-to-edge even when historical readings scroll underneath them.
 */
internal fun DrawScope.drawValueLabels(
    chart: ChartTransform,
    unit: GlucoseUnit,
    range: GlucoseRange,
    surfaceColor: Color,
    paints: GraphPaints
) {
    val step = if (unit == GlucoseUnit.MMOL_L) 36f else 50f
    var value = ceil(chart.minValue / step) * step
    if (value == chart.minValue) value += step
    while (value < chart.maxValue) {
        if (abs(value - range.lowMgDl) > step * 0.35f && abs(value - range.highMgDl) > step * 0.35f) {
            drawFloatingAxisLabel(chart, chart.y(value), unit.format(value), paints.axis, surfaceColor, paints.axisBaselineOffset)
        }
        value += step
    }

    drawFloatingAxisLabel(chart, chart.y(range.highMgDl), unit.format(range.highMgDl), paints.target, surfaceColor, paints.axisBaselineOffset)
    drawFloatingAxisLabel(chart, chart.y(range.lowMgDl), unit.format(range.lowMgDl), paints.target, surfaceColor, paints.axisBaselineOffset)
}

private fun DrawScope.drawFloatingAxisLabel(
    chart: ChartTransform,
    y: Float,
    label: String,
    paint: Paint,
    surfaceColor: Color,
    baselineOffset: Float
) {
    val metrics = chart.metrics
    val labelWidth = paint.measureText(label)
    val padX = chart.px(4f)
    val padY = chart.px(2.5f)
    val boxH = paint.textSize + padY * 2f
    val left = metrics.labelAnchorX - labelWidth - padX
    val top = y - boxH / 2f
    drawRoundRect(
        color = surfaceColor.copy(alpha = 0.80f),
        topLeft = Offset(left, top),
        size = Size(labelWidth + padX * 2f, boxH),
        cornerRadius = CornerRadius(chart.px(5f), chart.px(5f))
    )
    drawContext.canvas.nativeCanvas.drawText(label, metrics.labelAnchorX, y + baselineOffset, paint)
}

/** Adaptive time grid. Midnight gets a stronger line and a date label instead of "00:00". */
internal fun DrawScope.drawTimeAxis(
    chart: ChartTransform,
    windowDuration: Long,
    gridColor: Color,
    dayLineColor: Color,
    paints: GraphPaints
) {
    val metrics = chart.metrics
    val hours = windowDuration / HOUR_MILLIS.toFloat()
    val stepMinutes = when {
        hours <= 0.8f -> 10
        hours <= 1.6f -> 15
        hours <= 2.6f -> 30
        hours <= 5f -> 60
        hours <= 9f -> 2 * 60
        hours <= 16f -> 3 * 60
        hours <= 32f -> 6 * 60
        hours <= 80f -> 12 * 60
        else -> DAY_MINUTES
    }
    // As many dates as fit side by side, in whatever length the language gives them
    val dayWidth = metrics.chartWidth * (DAY_MINUTES * MINUTE_MILLIS) / chart.spanMillis
    val dateWidth = paints.dayLabel.measureText(paints.dayFormat.format(Date(chart.startTime))) * 1.1f + chart.px(10f)
    val dayStep = ceil(dateWidth / dayWidth).toInt().coerceIn(1, 7)

    val labelY = metrics.timeLabelY
    val gridStroke = chart.px(0.8f)
    val dayStroke = chart.px(1.2f)

    // Hairline separating glucose plot from the dedicated bottom event lane
    drawLine(
        color = gridColor,
        start = Offset(metrics.chartLeft, metrics.chartBottom),
        end = Offset(metrics.chartRight, metrics.chartBottom),
        strokeWidth = gridStroke
    )

    // Ticks are counted from each local midnight, never from the edge of the window: the grid has
    // to stand still on the curve while it is panned. The day before and after come along for
    // labels that reach into the chart from just outside.
    val cal = Calendar.getInstance()
    cal.timeInMillis = chart.startTime
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    val margin = (chart.spanMillis * chart.px(48f) / metrics.chartWidth).toLong()
    if (cal.timeInMillis > chart.startTime - margin) cal.add(Calendar.DAY_OF_YEAR, -1)

    while (cal.timeInMillis <= chart.endTime + margin) {
        val midnight = cal.timeInMillis
        val dayNumber = Math.floorDiv(midnight + cal.timeZone.getOffset(midnight), DAY_MINUTES * MINUTE_MILLIS)
        cal.add(Calendar.DAY_OF_YEAR, 1)
        if (Math.floorMod(dayNumber, dayStep.toLong()) != 0L) continue

        val nextMidnight = cal.timeInMillis
        val firstStep = ((chart.startTime - margin - midnight) / (stepMinutes * MINUTE_MILLIS)).coerceAtLeast(0L)
        var tick = midnight + firstStep * stepMinutes * MINUTE_MILLIS
        while (tick < nextMidnight && tick <= chart.endTime + margin) {
            val x = chart.x(tick)
            val isMidnight = tick == midnight
            drawLine(
                color = if (isMidnight) dayLineColor else gridColor,
                start = Offset(x, metrics.chartTop),
                end = Offset(x, metrics.chartBottom),
                strokeWidth = if (isMidnight) dayStroke else gridStroke
            )
            val format = if (isMidnight) paints.dayFormat else paints.timeFormat
            val paint = if (isMidnight) paints.dayLabel else paints.time
            drawContext.canvas.nativeCanvas.drawText(format.format(Date(tick)), x, labelY, paint)
            tick += stepMinutes * MINUTE_MILLIS
        }
    }
}
