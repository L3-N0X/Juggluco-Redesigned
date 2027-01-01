package tk.glucodata.ui.graph

import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

/**
 * Edge-to-edge full-bleed plot rectangle with floating right-edge Y-axis labels and a dedicated
 * bottom event lane between [chartBottom] and [timeLabelY], so insulin/carb markers never sit
 * inside the low-glucose zone and curves span the full screen width.
 */
internal class ChartMetrics(val width: Float, val height: Float, density: Density) {
    val chartLeft = 0f
    val chartTop = with(density) { 10.dp.toPx() }
    val chartRight = width
    val eventLaneHeight = with(density) { 28.dp.toPx() }
    val timeAxisHeight = with(density) { 20.dp.toPx() }
    val chartBottom = (height - eventLaneHeight - timeAxisHeight).coerceAtLeast(chartTop + 1f)
    val eventLaneTop get() = chartBottom
    val eventLaneBottom get() = chartBottom + eventLaneHeight
    val eventDotY = eventLaneBottom - with(density) { 5.dp.toPx() }
    val eventLabelY = eventLaneTop + with(density) { 12.dp.toPx() }
    val timeLabelY = eventLaneBottom + with(density) { 14.dp.toPx() }
    val chartWidth get() = (chartRight - chartLeft).coerceAtLeast(1f)
    val chartHeight get() = (chartBottom - chartTop).coerceAtLeast(1f)
    val edgeInset = with(density) { 8.dp.toPx() }
    val labelAnchorX = width - edgeInset
    val labelGap = with(density) { 4.dp.toPx() }
}

/** Maps time and glucose values onto the plot; carries the density for dp-correct stroke sizes. */
internal class ChartTransform(
    val metrics: ChartMetrics,
    val startTime: Long,
    val endTime: Long,
    val minValue: Float,
    val maxValue: Float,
    val scope: DrawScope
) {
    val spanMillis = (endTime - startTime).coerceAtLeast(1L)

    fun x(time: Long): Float =
        metrics.chartLeft + ((time - startTime).toFloat() / spanMillis) * metrics.chartWidth

    fun xClamped(time: Long): Float = x(time).coerceIn(metrics.chartLeft, metrics.chartRight)

    fun y(value: Float): Float {
        val fraction = ((value - minValue) / (maxValue - minValue)).coerceIn(0f, 1f)
        return metrics.chartBottom - fraction * metrics.chartHeight
    }

    fun timeAt(x: Float): Long =
        startTime + (((x - metrics.chartLeft) / metrics.chartWidth).coerceIn(0f, 1f) * spanMillis).toLong()

    fun px(dp: Float): Float = with(scope) { dp.dp.toPx() }
}
