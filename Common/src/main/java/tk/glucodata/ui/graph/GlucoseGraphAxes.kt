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

private const val HOUR_MILLIS = 3600 * 1000L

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
    val stepHours = when {
        hours <= 1.5f -> 0.25f
        hours <= 3.5f -> 1f
        hours <= 8f -> 2f
        hours <= 16f -> 3f
        hours <= 30f -> 6f
        hours <= 80f -> 12f
        hours <= 200f -> 24f
        else -> 48f
    }
    val stepMillis = (stepHours * HOUR_MILLIS).toLong()
    val showTimeOfDay = hours <= 80f

    val cal = Calendar.getInstance()
    cal.timeInMillis = chart.startTime
    cal.set(Calendar.MILLISECOND, 0)
    cal.set(Calendar.SECOND, 0)
    if (stepMillis >= HOUR_MILLIS) cal.set(Calendar.MINUTE, 0)
    if (stepMillis >= 24 * HOUR_MILLIS) cal.set(Calendar.HOUR_OF_DAY, 0)

    var tick = cal.timeInMillis
    while (tick < chart.startTime) tick += stepMillis
    val labelY = metrics.timeLabelY
    val gridStroke = chart.px(0.8f)
    val dayStroke = chart.px(1.2f)
    var guard = 0

    // Hairline separating glucose plot from the dedicated bottom event lane
    drawLine(
        color = gridColor,
        start = Offset(metrics.chartLeft, metrics.chartBottom),
        end = Offset(metrics.chartRight, metrics.chartBottom),
        strokeWidth = gridStroke
    )

    while (tick <= chart.endTime && guard++ < 256) {
        val x = chart.x(tick)
        val isMidnight = isMidnight(tick, cal)
        drawLine(
            color = if (isMidnight) dayLineColor else gridColor,
            start = Offset(x, metrics.chartTop),
            end = Offset(x, metrics.chartBottom),
            strokeWidth = if (isMidnight) dayStroke else gridStroke
        )

        val label: String
        val paint: Paint
        if (isMidnight || !showTimeOfDay) {
            label = paints.dayFormat.format(Date(tick))
            paint = paints.dayLabel
        } else {
            label = paints.timeFormat.format(Date(tick))
            paint = paints.time
        }
        val half = paint.measureText(label) / 2f
        val inset = metrics.edgeInset
        val labelX = x.coerceIn(metrics.chartLeft + half + inset, metrics.chartRight - half - inset)
        drawContext.canvas.nativeCanvas.drawText(label, labelX, labelY, paint)
        tick += stepMillis
    }
}

private fun isMidnight(timeMillis: Long, cal: Calendar): Boolean {
    cal.timeInMillis = timeMillis
    return cal.get(Calendar.HOUR_OF_DAY) == 0 && cal.get(Calendar.MINUTE) == 0
}
