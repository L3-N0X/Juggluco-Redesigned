package tk.glucodata.ui.graph

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import tk.glucodata.R
import tk.glucodata.ui.components.TrendArrowIcon
import tk.glucodata.ui.model.GlucoseUnit
import tk.glucodata.ui.model.TrendArrow
import tk.glucodata.ui.theme.ClinicalColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Minimal, expressive header above the plot: tappable date/window pill on the left, live indicator
 * or "Now" jump-back pill + optional compact Layers & Fullscreen actions on the right.
 */
@Composable
internal fun GraphHeader(
    viewportState: GraphViewportState,
    inspected: InspectedReading?,
    unit: GlucoseUnit,
    clinicalColors: ClinicalColors,
    minimalistUnits: Boolean,
    hasData: Boolean = true,
    isStale: Boolean = false,
    onDismissInspection: () -> Unit,
    onOpenDatePicker: (() -> Unit)? = null,
    onOpenLayers: (() -> Unit)? = null,
    isFullscreen: Boolean = false,
    onToggleFullscreen: (() -> Unit)? = null
) {
    val dayKey = viewportState.dayKey
    val isLive = viewportState.isLive
    val locale = Locale.getDefault()
    val context = LocalContext.current
    val windowLabel = remember(dayKey, isLive, locale, context) {
        Snapshot.withoutReadObservation {
            // The window reaches ahead of now, which late in the evening is already tomorrow
            val end = viewportState.endTimeMillis.coerceAtMost(System.currentTimeMillis())
            formatWindowLabel(context, viewportState.startTimeMillis, end, isLive, locale)
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (inspected != null) {
            InspectionSummary(
                reading = inspected,
                unit = unit,
                clinicalColors = clinicalColors,
                minimalistUnits = minimalistUnits,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismissInspection,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.closename),
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (!isLive && hasData) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        Color.Transparent
                    },
                    modifier = Modifier.then(
                        if (onOpenDatePicker != null && hasData) Modifier.clickable(onClick = onOpenDatePicker)
                        else Modifier
                    )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(
                            horizontal = if (!isLive && hasData) 10.dp else 4.dp,
                            vertical = 6.dp
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = stringResource(R.string.date),
                            tint = if (!isLive && hasData) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = windowLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (!isLive && hasData) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (hasData) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    LiveIndicator(
                        isLive = isLive,
                        isStale = isStale,
                        clinicalColors = clinicalColors,
                        onJumpToNow = { viewportState.jumpToNow() }
                    )

                    if (onOpenLayers != null) {
                        IconButton(
                            onClick = onOpenLayers,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Layers,
                                contentDescription = stringResource(R.string.graph_layers),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    if (onToggleFullscreen != null) {
                        IconButton(
                            onClick = onToggleFullscreen,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                contentDescription = stringResource(
                                    if (isFullscreen) R.string.exit_fullscreen else R.string.fullscreen_graph
                                ),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveIndicator(
    isLive: Boolean,
    isStale: Boolean = false,
    clinicalColors: ClinicalColors,
    onJumpToNow: () -> Unit
) {
    if (isLive) {
        val indicatorColor = if (isStale) MaterialTheme.colorScheme.outline else clinicalColors.inRange
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp)
        ) {
            Canvas(modifier = Modifier.size(7.dp)) {
                drawCircle(color = indicatorColor)
            }
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = stringResource(if (isStale) R.string.status_stale else R.string.live_label),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = indicatorColor
            )
        }
    } else {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            onClick = onJumpToNow
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Update,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.now),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun InspectionSummary(
    reading: InspectedReading,
    unit: GlucoseUnit,
    clinicalColors: ClinicalColors,
    minimalistUnits: Boolean,
    modifier: Modifier = Modifier
) {
    val locale = Locale.getDefault()
    val timeLabel = remember(reading.timestamp, locale) {
        val sameDay = isSameDay(reading.timestamp, System.currentTimeMillis())
        val skeleton = if (sameDay) "Hm" else "MMMd, Hm"
        SimpleDateFormat(
            android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton),
            locale
        ).format(Date(reading.timestamp))
    }
    val statusColor = statusColor(reading.statusOrdinal, clinicalColors)
    val trend = TrendArrow.fromRate(reading.ratePerMinute)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.padding(start = 4.dp)
    ) {
        Text(
            text = timeLabel,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = unit.format(reading.valueMgDl),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.ExtraBold,
            color = statusColor
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = stringResource(unit.labelRes),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (trend != TrendArrow.UNKNOWN && trend != TrendArrow.STABLE) {
            Spacer(modifier = Modifier.width(6.dp))
            TrendArrowIcon(
                trend = trend,
                tint = statusColor,
                size = 18.dp
            )
        }
        if (reading.hasDelta) {
            Spacer(modifier = Modifier.width(8.dp))
            val delta = reading.valueMgDl - reading.previousValueMgDl
            val sign = if (delta >= 0f) "+" else "-"
            Text(
                text = "$sign${unit.format(abs(delta))}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun EmptyDataState(
    onConnectSensor: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = stringResource(R.string.graph_no_data_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (onConnectSensor != null) {
            Spacer(modifier = Modifier.height(14.dp))
            FilledTonalButton(
                onClick = onConnectSensor,
                shape = CircleShape
            ) {
                Icon(
                    imageVector = Icons.Default.Sensors,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.home_empty_connect_sensor),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

private fun isSameDay(a: Long, b: Long): Boolean {
    val cal = Calendar.getInstance()
    cal.timeInMillis = a
    val dayA = cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
    cal.timeInMillis = b
    return dayA == cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
}

/**
 * Human label for the visible window: "Today", "Yesterday", "Mon, 15 Sep" or a range across days.
 */
internal fun formatWindowLabel(
    context: android.content.Context,
    startMillis: Long,
    endMillis: Long,
    isLive: Boolean,
    locale: Locale
): String {
    val cal = Calendar.getInstance()
    cal.timeInMillis = endMillis
    val endDay = cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
    cal.timeInMillis = startMillis
    val startDay = cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
    cal.timeInMillis = System.currentTimeMillis()
    val today = cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)

    val dayFormat = SimpleDateFormat(
        android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEMMMd"),
        locale
    )
    val shortFormat = SimpleDateFormat(
        android.text.format.DateFormat.getBestDateTimePattern(locale, "dMMM"),
        locale
    )
    val yearFormat = SimpleDateFormat(
        android.text.format.DateFormat.getBestDateTimePattern(locale, "yEEEMMMd"),
        locale
    )

    fun dayName(dayIndex: Int, timeMillis: Long): String = when (dayIndex) {
        today -> context.getString(R.string.loc_graph_today)
        today - 1 -> context.getString(R.string.loc_graph_yesterday)
        else -> {
            val targetCal = Calendar.getInstance().apply { this.timeInMillis = timeMillis }
            if (targetCal.get(Calendar.YEAR) == cal.get(Calendar.YEAR)) {
                dayFormat.format(Date(timeMillis))
            } else {
                yearFormat.format(Date(timeMillis))
            }
        }
    }

    return when {
        isLive -> context.getString(R.string.loc_graph_today_date, shortFormat.format(Date(System.currentTimeMillis())))
        startDay == endDay -> {
            val name = dayName(endDay, endMillis)
            if (endDay == today || endDay == today - 1) {
                context.getString(R.string.loc_graph_day_time, name, shortFormat.format(Date(endMillis)))
            } else {
                name
            }
        }
        else -> "${shortFormat.format(Date(startMillis))} - ${shortFormat.format(Date(endMillis))}"
    }
}
