package tk.glucodata.ui.components

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import tk.glucodata.R
import tk.glucodata.ui.model.GlucosePoint
import tk.glucodata.ui.model.GlucoseStatus
import tk.glucodata.ui.model.GlucoseUnit
import tk.glucodata.ui.theme.ClinicalColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * What the graph is showing right now: an inspected reading and its time, the hours scrolled back
 * to, or the current reading and its age.
 */
@Composable
internal fun WearGraphHeader(
    selectedPoint: GlucosePoint?,
    currentReading: GlucosePoint?,
    unit: GlucoseUnit,
    /** Start and end of the window while it is scrolled back, null while it ends at now. */
    window: LongRange?,
    clinicalColors: ClinicalColors
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .padding(top = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        when {
            selectedPoint != null -> HeaderReading(
                value = selectedPoint.formatted(unit),
                color = glucoseStatusColor(selectedPoint.status, clinicalColors),
                detail = remember(selectedPoint.timestamp) { timeLabel(selectedPoint.timestamp) }
            )
            window != null -> Text(
                text = remember(window) { windowLabel(window) },
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            currentReading != null -> {
                val age = rememberReadingAge(currentReading.timestamp)
                HeaderReading(
                    value = currentReading.formatted(unit),
                    color = if (age.isStale) MaterialTheme.colorScheme.onSurfaceVariant
                    else glucoseStatusColor(currentReading.status, clinicalColors),
                    detail = when {
                        age.minutes < 1 -> stringResource(R.string.wear_ui_just_now)
                        age.minutes < 60 -> stringResource(R.string.wear_ui_mins_ago, age.minutes)
                        else -> stringResource(R.string.wear_ui_hours_ago, age.minutes / 60)
                    },
                    struckThrough = age.isStale
                )
            }
        }
    }
}

@Composable
private fun HeaderReading(value: String, color: Color, detail: String, struckThrough: Boolean = false) {
    Text(
        text = value,
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        color = color,
        textDecoration = if (struckThrough) TextDecoration.LineThrough else null
    )
    Spacer(modifier = Modifier.width(6.dp))
    Text(text = detail, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
}

private val TIME_RANGE_HOURS = intArrayOf(1, 3, 6, 12)

/**
 * One formatter for the whole process, rather than one per header. Compose headers recompose on every
 * inspected-point change, and a `SimpleDateFormat` per pass - plus the `Date` it formats - is pure
 * churn on a watch. Formatter construction is expensive enough that it is worth hoisting even though
 * the call itself is now memoised.
 */
private val headerTimeFormatter = SimpleDateFormat("HH:mm", Locale.getDefault())

private fun timeLabel(timestamp: Long): String = headerTimeFormatter.format(Date(timestamp))

/** "14:05 – 17:05", with the day in front once the window starts before today. */
private fun windowLabel(window: LongRange): String {
    val times = "${timeLabel(window.first)} – ${timeLabel(window.last)}"
    if (DateUtils.isToday(window.first)) return times
    return "${SimpleDateFormat("EEE", Locale.getDefault()).format(Date(window.first))} $times"
}

@Composable
internal fun WearTimeRangeSelector(
    selectedHours: Int,
    onSelected: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // Low on a round screen, so the row has to be narrower than the graph above it.
            .padding(start = 22.dp, end = 22.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (hours in TIME_RANGE_HOURS) {
            WearTimeRangePill(
                hours = hours,
                isSelected = selectedHours == hours,
                onClick = { onSelected(hours) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun WearTimeRangePill(
    hours: Int,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    CompactButton(
        onClick = onClick,
        modifier = modifier,
        contentPadding = PaddingValues(0.dp),
        colors = if (isSelected) {
            ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        } else {
            ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface
            )
        }
    ) {
        Text(
            text = stringResource(R.string.wear_ui_hours_short, hours),
            fontSize = 13.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

private fun glucoseStatusColor(status: GlucoseStatus, colors: ClinicalColors) = when (status) {
    GlucoseStatus.VERY_LOW -> colors.veryLow
    GlucoseStatus.LOW -> colors.low
    GlucoseStatus.IN_RANGE -> colors.inRange
    GlucoseStatus.HIGH -> colors.high
    GlucoseStatus.VERY_HIGH -> colors.veryHigh
}
