package tk.glucodata.ui.graph

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import tk.glucodata.ui.model.GlucoseUnit
import tk.glucodata.ui.model.LogRecord
import tk.glucodata.ui.theme.ClinicalColors
import tk.glucodata.ui.theme.LogbookColors

internal fun DrawScope.drawAlertIndicators(
    chart: ChartTransform,
    events: GraphAlertEvents,
    alertColor: Color,
    markerColor: Color,
    markerContentColor: Color
) {
    if (events.size == 0) return
    var index = events.firstIndexAtOrAfter(chart.startTime)
    val groupingDistance = chart.px(8f)
    val radius = chart.px(5.5f)
    val centerY = chart.metrics.chartTop + radius
    val dash = PathEffect.dashPathEffect(floatArrayOf(chart.px(3f), chart.px(4f)), 0f)

    while (index < events.size && events.times[index] <= chart.endTime) {
        var markerX = chart.x(events.times[index])
        var count = 1
        while (index + 1 < events.size && events.times[index + 1] <= chart.endTime) {
            val nextX = chart.x(events.times[index + 1])
            if (nextX - markerX > groupingDistance) break
            index++
            markerX = nextX
            count++
        }

        drawLine(
            color = alertColor.copy(alpha = 0.38f),
            start = Offset(markerX, centerY + radius + chart.px(2f)),
            end = Offset(markerX, chart.metrics.chartBottom),
            strokeWidth = chart.px(1.2f),
            pathEffect = dash
        )
        drawCircle(markerColor, radius, Offset(markerX, centerY))
        drawCircle(
            color = alertColor,
            radius = radius,
            center = Offset(markerX, centerY),
            style = Stroke(width = chart.px(1.2f))
        )
        drawLine(
            color = markerContentColor,
            start = Offset(markerX, centerY - chart.px(2.4f)),
            end = Offset(markerX, centerY + chart.px(0.8f)),
            strokeWidth = chart.px(1.2f),
            cap = StrokeCap.Round
        )
        drawCircle(
            color = markerContentColor,
            radius = chart.px(0.7f),
            center = Offset(markerX, centerY + chart.px(2.7f))
        )
        if (count > 1) {
            drawCircle(
                color = alertColor,
                radius = radius + chart.px(2f),
                center = Offset(markerX, centerY),
                style = Stroke(width = chart.px(0.8f))
            )
        }
        index++
    }
}

/**
 * Draws logged treatments in a dedicated lane below [ChartMetrics.chartBottom] so markers
 * never sit inside the low-glucose zone. Co-occurring events (such as carbs + bolus at the
 * same timestamp) render side-by-side dots and a combined label in their matching hues.
 */
internal fun DrawScope.drawEventStrip(
    context: Context,
    chart: ChartTransform,
    data: GraphRenderData,
    unit: GlucoseUnit,
    surfaceColor: Color,
    paints: GraphPaints,
    logbookColors: LogbookColors,
    scratch: GraphScratch
) {
    val events = data.events
    if (events.size == 0) return
    val dotY = chart.metrics.eventDotY
    val labelY = chart.metrics.eventLabelY
    val radius = chart.px(3.6f)
    val clusterGapPx = chart.px(20f)
    val labelMinGap = chart.px(8f)
    val edgeInset = chart.metrics.edgeInset
    val stemDash = PathEffect.dashPathEffect(floatArrayOf(chart.px(2.5f), chart.px(3f)), 0f)

    // Over several days entries are never far apart on screen and would all chain into one cluster,
    // so there they are grouped by fixed stretches of time instead
    val clusterGapMillis = (clusterGapPx / chart.metrics.chartWidth * chart.spanMillis).toLong().coerceAtLeast(1L)
    val groupByStretch = clusterGapMillis > MAX_CHAINED_GAP_MILLIS
    fun belongTogether(earlier: Long, later: Long): Boolean =
        if (groupByStretch) earlier / clusterGapMillis == later / clusterGapMillis
        else later - earlier <= clusterGapMillis

    // 1. Collect all visible clusters left-to-right (carrying cluster center time for curve ticks)
    val clusters = ArrayList<Triple<Float, Long, List<LogRecord>>>()
    // A cluster is complete even where part of it is off the chart: cut at the edge it would
    // regroup, and its label jump, while it is panned out of view
    var index = events.firstIndexAtOrAfter(chart.startTime)
    while (index > 0 && index < events.size && belongTogether(events.times[index - 1], events.times[index])) index--
    while (index < events.size && events.times[index] <= chart.endTime) {
        val anchorTime = events.times[index]
        val anchorX = chart.x(anchorTime)
        var lastX = anchorX
        var lastTime = anchorTime
        val group = ArrayList<LogRecord>(4)
        group.add(events.records[index])
        index++

        while (index < events.size) {
            if (!belongTogether(lastTime, events.times[index])) break
            val nextX = chart.x(events.times[index])
            group.add(events.records[index])
            lastX = nextX
            lastTime = events.times[index]
            index++
        }
        val centerX = (anchorX + lastX) / 2f
        val centerTime = (anchorTime + lastTime) / 2L
        val ordered = group.sortedBy { eventPriority(it.type) }
        clusters.add(Triple(centerX, centerTime, ordered))
    }

    // 2. Draw subtle vertical hairline connectors up to the curve + colored dots in the bottom lane
    for ((centerX, centerTime, cluster) in clusters) {
        val primaryColor = logbookColors.colorFor(cluster.first().type)
        val curveValue = data.streamCurves.asReversed().firstNotNullOfOrNull {
            interpolateGlucoseAt(it.series, centerTime)
        }
        if (curveValue != null) {
            val curveY = chart.y(curveValue)
            drawLine(
                color = primaryColor.copy(alpha = 0.28f),
                start = Offset(centerX, chart.metrics.chartBottom),
                end = Offset(centerX, curveY + chart.px(3.5f)),
                strokeWidth = chart.px(1f),
                pathEffect = stemDash
            )
            drawCircle(surfaceColor, chart.px(3.2f), Offset(centerX, curveY))
            drawCircle(
                color = primaryColor.copy(alpha = 0.85f),
                radius = chart.px(2.6f),
                center = Offset(centerX, curveY),
                style = Stroke(width = chart.px(1.4f))
            )
        }

        val visibleDots = cluster.take(4)
        val dotStep = radius * 2.15f
        val startDotX = centerX - ((visibleDots.size - 1) * dotStep) / 2f
        visibleDots.forEachIndexed { dotIdx, rec ->
            val dx = startDotX + dotIdx * dotStep
            val color = logbookColors.colorFor(rec.type)
            drawCircle(color, radius, Offset(dx, dotY))
            drawCircle(surfaceColor, radius * 0.38f, Offset(dx, dotY))
        }
    }

    // 3. Draw labels right-to-left (newest first) so the most recent entry always keeps its label
    val separatorText = " "
    var earliestLabelLeft = Float.MAX_VALUE
    val prevAlign = paints.event.textAlign
    paints.event.textAlign = android.graphics.Paint.Align.LEFT
    for (cIdx in clusters.lastIndex downTo 0) {
        val (centerX, _, cluster) = clusters[cIdx]
        val baseLabels = cluster.take(2).mapNotNull { rec ->
            val text = scratch.labelOf(context, events, rec, unit)
            if (text.isBlank()) null else text to logbookColors.colorFor(rec.type)
        }
        val extraCount = (cluster.size - baseLabels.size).coerceAtLeast(0)
        val labels = if (extraCount > 0 && baseLabels.isNotEmpty()) {
            baseLabels + ("+$extraCount" to logbookColors.colorFor(tk.glucodata.ui.model.LogType.CUSTOM))
        } else {
            baseLabels
        }
        if (labels.isEmpty()) continue

        val totalWidth = labels.sumOf { paints.event.measureText(it.first).toDouble() }.toFloat() +
            (labels.size - 1).coerceAtLeast(0) * paints.event.measureText(separatorText)
        val halfW = totalWidth / 2f
        // Kept inside the chart while its dot is, then leaves together with it
        val left = chart.metrics.chartLeft
        val right = chart.metrics.chartRight
        val clampedCenterX = when {
            centerX - halfW < left + edgeInset -> minOf(centerX, left) + edgeInset + halfW
            centerX + halfW > right - edgeInset -> maxOf(centerX, right) - edgeInset - halfW
            else -> centerX
        }
        val leftEdge = clampedCenterX - halfW
        val rightEdge = clampedCenterX + halfW
        if (rightEdge + labelMinGap <= earliestLabelLeft) {
            earliestLabelLeft = leftEdge
            var cursorX = leftEdge
            labels.forEachIndexed { i, (text, color) ->
                paints.event.color = color.toArgb()
                drawContext.canvas.nativeCanvas.drawText(text, cursorX, labelY, paints.event)
                cursorX += paints.event.measureText(text)
                if (i < labels.lastIndex) {
                    cursorX += paints.event.measureText(separatorText)
                }
            }
        }
    }
    paints.event.textAlign = prevAlign
}

private const val MAX_CHAINED_GAP_MILLIS = 2 * 3600 * 1000L
private const val MAX_CONNECTOR_GAP_MILLIS = 12 * 60 * 1000L

private fun interpolateGlucoseAt(stream: GraphSeries, time: Long): Float? {
    if (stream.isEmpty) return null
    val idx = stream.firstIndexAtOrAfter(time)
    val prevIdx = idx - 1
    val hasPrev = prevIdx >= 0 && (time - stream.times[prevIdx]) <= MAX_CONNECTOR_GAP_MILLIS
    val hasNext = idx < stream.size && (stream.times[idx] - time) <= MAX_CONNECTOR_GAP_MILLIS
    return when {
        hasPrev && hasNext -> {
            val t0 = stream.times[prevIdx]
            val t1 = stream.times[idx]
            if (t1 <= t0) stream.values[prevIdx]
            else {
                val f = (time - t0).toFloat() / (t1 - t0).toFloat()
                stream.values[prevIdx] + f * (stream.values[idx] - stream.values[prevIdx])
            }
        }
        hasPrev -> stream.values[prevIdx]
        hasNext -> stream.values[idx]
        else -> null
    }
}

private fun eventPriority(type: tk.glucodata.ui.model.LogType): Int = when (type) {
    tk.glucodata.ui.model.LogType.CARBS, tk.glucodata.ui.model.LogType.MEAL -> 0
    tk.glucodata.ui.model.LogType.RAPID_INSULIN -> 1
    tk.glucodata.ui.model.LogType.BASAL_INSULIN -> 2
    tk.glucodata.ui.model.LogType.BLOOD_GLUCOSE -> 3
    tk.glucodata.ui.model.LogType.CUSTOM -> 4
}

/**
 * Draws meal ingredient names for carbs entries that carry a composed meal.
 *
 * When [drawDots] is true (Amounts layer hidden), the carbs dot is drawn here as well so meals
 * remain visible without the event strip.
 */
internal fun DrawScope.drawMealLayer(
    chart: ChartTransform,
    meals: GraphMeals,
    surfaceColor: Color,
    paints: GraphPaints,
    logbookColors: LogbookColors,
    drawDots: Boolean
) {
    if (meals.size == 0) return
    val dotY = chart.metrics.eventDotY
    val radius = chart.px(3.6f)
    val lineHeight = chart.px(10f)
    var index = meals.firstIndexAtOrAfter(chart.startTime)

    while (index < meals.size && meals.times[index] <= chart.endTime) {
        val record = meals.records[index]
        val x = chart.x(record.timestamp).coerceIn(
            chart.metrics.chartLeft + radius,
            chart.metrics.chartRight - radius
        )
        val color = logbookColors.colorFor(record.type)

        if (drawDots) {
            drawCircle(color, radius, Offset(x, dotY))
            drawCircle(surfaceColor, radius * 0.38f, Offset(x, dotY))
        }

        val ingredients = record.mealSummary.split(", ").filter { it.isNotBlank() }
        if (ingredients.isNotEmpty()) {
            paints.event.color = color.toArgb()
            var textY = chart.metrics.chartBottom - chart.px(6f)
            for (ingredient in ingredients) {
                val halfW = paints.event.measureText(ingredient) / 2f
                val clampedX = x
                    .coerceAtMost(chart.metrics.chartRight - halfW - chart.px(2f))
                    .coerceAtLeast(chart.metrics.chartLeft + halfW + chart.px(2f))
                drawContext.canvas.nativeCanvas.drawText(
                    ingredient,
                    clampedX,
                    textY,
                    paints.event
                )
                textY -= lineHeight
            }
        }
        index++
    }
}

/**
 * Draws a crisp vertical accent beam and beacon dot on the graph when the user is stepping
 * through search results so the active match is unmistakably highlighted.
 */
internal fun DrawScope.drawSearchHighlight(
    chart: ChartTransform,
    timestamp: Long,
    accentColor: Color,
    surfaceColor: Color
) {
    if (timestamp < chart.startTime || timestamp > chart.endTime) return
    val x = chart.x(timestamp)
    // Stop beam at chartBottom so it stays clear of event-lane labels and dots
    drawLine(
        color = accentColor.copy(alpha = 0.72f),
        start = Offset(x, chart.metrics.chartTop),
        end = Offset(x, chart.metrics.chartBottom),
        strokeWidth = chart.px(2f)
    )
    val beaconY = chart.metrics.chartTop + chart.px(6f)
    drawCircle(accentColor.copy(alpha = 0.25f), chart.px(9f), Offset(x, beaconY))
    drawCircle(surfaceColor, chart.px(5f), Offset(x, beaconY))
    drawCircle(accentColor, chart.px(3.5f), Offset(x, beaconY))
}

internal fun DrawScope.drawScrubber(
    chart: ChartTransform,
    reading: InspectedReading,
    clinicalColors: ClinicalColors,
    textPrimary: Color,
    surfaceColor: Color
) {
    if (reading.timestamp < chart.startTime || reading.timestamp > chart.endTime) return
    val x = chart.x(reading.timestamp)
    val y = chart.y(reading.valueMgDl)
    drawLine(
        color = textPrimary.copy(alpha = 0.55f),
        start = Offset(x, chart.metrics.chartTop),
        end = Offset(x, chart.metrics.chartBottom),
        strokeWidth = chart.px(1f),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(chart.px(3f), chart.px(3f)), 0f)
    )
    val color = statusColor(reading.statusOrdinal, clinicalColors)
    drawCircle(color.copy(alpha = 0.22f), chart.px(9f), Offset(x, y))
    drawCircle(surfaceColor, chart.px(4.5f), Offset(x, y))
    drawCircle(color, chart.px(3.2f), Offset(x, y))
}
