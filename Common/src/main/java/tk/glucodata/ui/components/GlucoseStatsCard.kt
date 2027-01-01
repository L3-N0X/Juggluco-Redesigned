package tk.glucodata.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import tk.glucodata.R
import tk.glucodata.ui.model.GlucoseStats
import tk.glucodata.ui.model.GlucoseUnit
import tk.glucodata.ui.model.LogRecord
import tk.glucodata.ui.theme.LocalClinicalColors
import tk.glucodata.ui.theme.LocalLogbookColors
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Actionable daily glucose and treatment snapshot for the Home screen.
 *
 * Sits directly on the screen background (no outer grey card, no nested inner cards) separated
 * cleanly by a hairline divider. Intentionally decoupled from the live graph's zoom window so
 * metrics stay stable while panning or zooming.
 */
@Composable
fun GlucoseStatsCard(
    stats: GlucoseStats,
    unit: GlucoseUnit,
    timeRangeLabel: String = "",
    minimalistUnits: Boolean = true,
    lastBolus: LogRecord? = null,
    lastCarbs: LogRecord? = null,
    onOpenInsights: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val clinicalColors = LocalClinicalColors.current
    val logbookColors = LocalLogbookColors.current
    val hasData = stats.readingsCount > 0 && stats.averageMgDl > 0f
    val unitLabel = stringResource(unit.labelRes)
    val lowTotal = (stats.timeVeryLowPercent + stats.timeBelowPercent).coerceAtLeast(0)
    val highTotal = (stats.timeAbovePercent + stats.timeVeryHighPercent).coerceAtLeast(0)

    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = timeRangeLabel.ifEmpty { stringResource(R.string.home_today_summary) },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (onOpenInsights != null) {
                TextButton(onClick = onOpenInsights) {
                    Text(
                        text = stringResource(R.string.home_view_insights),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        if (!hasData) {
            Text(
                text = stringResource(R.string.tir_no_readings),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        } else {
            Spacer(modifier = Modifier.height(4.dp))

            // Big In-Range Hero Percentage + concise 3-zone breakdown
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "${stats.timeInRangePercent}%",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = clinicalColors.inRange
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.status_in_range),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 5.dp)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ZonePercentLabel(
                        label = stringResource(R.string.status_low),
                        percent = lowTotal,
                        color = if (stats.timeVeryLowPercent > 0) clinicalColors.veryLow else clinicalColors.low
                    )
                    ZonePercentLabel(
                        label = stringResource(R.string.status_high),
                        percent = highTotal,
                        color = if (stats.timeVeryHighPercent > 0) clinicalColors.veryHigh else clinicalColors.high
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            TimeInRangeBar(stats = stats)

            Spacer(modifier = Modifier.height(14.dp))

            // Open 3-column daily metric strip directly on the background
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SummaryMetricColumn(
                    title = stringResource(R.string.stat_average),
                    value = "${unit.format(stats.averageMgDl)} $unitLabel",
                    modifier = Modifier.weight(1f)
                )
                SummaryMetricColumn(
                    title = stringResource(R.string.home_range_low_high),
                    value = "${unit.format(stats.minMgDl)} - ${unit.format(stats.maxMgDl)}",
                    modifier = Modifier.weight(1.05f)
                )
                SummaryMetricColumn(
                    title = stringResource(R.string.home_stat_cv),
                    value = if (stats.cvPercent > 0f) {
                        "${String.format(Locale.getDefault(), "%.0f", stats.cvPercent)}%"
                    } else "--",
                    valueColor = if (stats.cvPercent >= 36f) clinicalColors.high else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(0.78f)
                )
            }

            // Actionable recent treatment context (last bolus & last carbs timing)
            if (lastBolus != null || lastCarbs != null) {
                Spacer(modifier = Modifier.height(12.dp))
                val sep = DecimalFormatSymbols.getInstance(Locale.getDefault()).decimalSeparator
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (lastBolus != null) {
                        val bolusStr = plainAmount(lastBolus.value, 1).replace('.', sep)
                        TreatmentRecencyItem(
                            title = stringResource(R.string.home_last_bolus),
                            amount = stringResource(R.string.log_value_insulin, bolusStr),
                            timestamp = lastBolus.timestamp,
                            accentColor = logbookColors.bolus.primary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (lastCarbs != null) {
                        TreatmentRecencyItem(
                            title = stringResource(R.string.home_last_carbs),
                            amount = stringResource(R.string.log_value_carbs, lastCarbs.value.roundToInt().toString()),
                            timestamp = lastCarbs.timestamp,
                            accentColor = logbookColors.carbs.primary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TreatmentRecencyItem(
    title: String,
    amount: String,
    timestamp: Long,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val elapsedMinutes = ((System.currentTimeMillis() - timestamp).coerceAtLeast(0L) / 60_000L).toInt()
    val ageText = when {
        elapsedMinutes <= 1 -> stringResource(R.string.just_now)
        elapsedMinutes < 60 -> stringResource(R.string.home_ago_min, elapsedMinutes)
        else -> stringResource(R.string.home_ago_hours_min, elapsedMinutes / 60, elapsedMinutes % 60)
    }

    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = amount,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                maxLines = 1
            )
            Text(
                text = ageText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ZonePercentLabel(
    label: String,
    percent: Int,
    color: Color
) {
    val isZero = percent <= 0
    val dotColor = if (isZero) MaterialTheme.colorScheme.outline.copy(alpha = 0.45f) else color
    val textColor = if (isZero) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = "$percent% $label",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (isZero) FontWeight.Normal else FontWeight.SemiBold,
            color = textColor,
            maxLines = 1
        )
    }
}

@Composable
private fun TimeInRangeBar(stats: GlucoseStats) {
    val clinicalColors = LocalClinicalColors.current

    val segments = listOf(
        stats.timeVeryLowPercent.coerceAtLeast(0) to clinicalColors.veryLow,
        stats.timeBelowPercent.coerceAtLeast(0) to clinicalColors.low,
        stats.timeInRangePercent.coerceAtLeast(0) to clinicalColors.inRange,
        stats.timeAbovePercent.coerceAtLeast(0) to clinicalColors.high,
        stats.timeVeryHighPercent.coerceAtLeast(0) to clinicalColors.veryHigh
    ).filter { it.first > 0 }

    // Give tiny non-zero segments a minimum visual share (3%) so 1% never renders as a broken sliver
    val weighted = segments.map { (pct, color) -> pct.coerceAtLeast(3).toFloat() to color }
    val totalWeight = weighted.sumOf { it.first.toDouble() }.toFloat().coerceAtLeast(1f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(12.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        weighted.forEach { (w, color) ->
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .weight(w / totalWeight)
                    .clip(RoundedCornerShape(4.dp))
                    .background(color)
            )
        }
    }
}

@Composable
private fun SummaryMetricColumn(
    title: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
