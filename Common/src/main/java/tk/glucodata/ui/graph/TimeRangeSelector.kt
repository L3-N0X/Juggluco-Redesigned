package tk.glucodata.ui.graph

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import tk.glucodata.ui.model.TimeRange

/**
 * Material 3 Expressive segmented pill selector for the live glucose curve timeframe.
 *
 * Focuses on the four clinically useful live curve windows (3h, 6h, 12h, 24h) inside one cohesive
 * pill track so the home screen stays uncluttered and readable; pinch-to-zoom on the graph still
 * allows zooming smoothly from 30 min up to 14 days.
 */
private val LIVE_GRAPH_RANGES = listOf(
    TimeRange.THREE_HOURS,
    TimeRange.SIX_HOURS,
    TimeRange.TWELVE_HOURS,
    TimeRange.TWENTY_FOUR_HOURS
)

@Composable
fun TimeRangeSelector(
    selectedRange: TimeRange?,
    onRangeSelected: (TimeRange) -> Unit,
    modifier: Modifier = Modifier
) {
    // Open, cardless timeframe strip directly on the background: only the active window gets a pill
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LIVE_GRAPH_RANGES.forEach { range ->
            val isSelected = selectedRange?.durationMillis == range.durationMillis
            val containerColor by animateColorAsState(
                targetValue = if (isSelected) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    Color.Transparent
                },
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "timeRangeContainer"
            )
            val contentColor by animateColorAsState(
                targetValue = if (isSelected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "timeRangeContent"
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(CircleShape)
                    .background(containerColor)
                    .clickable { onRangeSelected(range) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = range.labelRes?.let { stringResource(it) } ?: "",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = contentColor,
                    maxLines = 1
                )
            }
        }
    }
}
