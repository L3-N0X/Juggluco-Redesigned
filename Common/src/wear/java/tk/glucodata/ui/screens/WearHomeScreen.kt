package tk.glucodata.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Settings
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.font.FontWeight
import tk.glucodata.ui.model.SensorDetail
import tk.glucodata.ui.model.SensorErrorState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListAnchorType
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import tk.glucodata.R
import tk.glucodata.ui.components.WearAlertIcon
import tk.glucodata.ui.components.WearGlucoseHero
import tk.glucodata.ui.components.WearMiniGraph
import tk.glucodata.ui.data.GlucoseRepository

@Composable
fun WearHomeScreen(
    repository: GlucoseRepository,
    onNavigateToGraph: () -> Unit,
    onLog: (Int) -> Unit,
    onLogOther: () -> Unit,
    onNavigateToSensors: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToAlerts: () -> Unit
) {
    // Only what decides which rows there are is read here. Each row reads its own values, so a new
    // reading redraws the value and the graph instead of the whole list.
    val sensorDetails by repository.sensorDetails.collectAsState()
    val errorSensor = sensorDetails.firstOrNull { it.hasError }

    val listState = rememberScalingLazyListState(
        initialCenterItemIndex = 0,
        initialCenterItemScrollOffset = 0
    )

    ScreenScaffold(
        scrollState = listState,
        timeText = { TimeText() }
    ) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            anchorType = ScalingLazyListAnchorType.ItemStart,
            autoCentering = null,
            rotaryScrollableBehavior = RotaryScrollableDefaults.behavior(scrollableState = listState),
            contentPadding = PaddingValues(start = 10.dp, top = 20.dp, end = 10.dp, bottom = 72.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    WearAlertIcon(onOpenAlerts = onNavigateToAlerts, modifier = Modifier.size(40.dp))
                    CurrentGlucose(repository, onClick = onNavigateToGraph)
                }
            }

            if (errorSensor != null) {
                item { SensorErrorCard(errorSensor, onClick = onNavigateToSensors) }
            }

            item { RecentTrend(repository, onClick = onNavigateToGraph) }

            item { WearQuickLogRow(repository, onLog = onLog, onMore = onLogOther) }

            item {
                MenuButton(Icons.Default.Sensors, stringResource(R.string.wear_ui_sensors), onNavigateToSensors)
            }

            item {
                MenuButton(Icons.Default.Settings, stringResource(R.string.wear_ui_settings), onNavigateToSettings)
            }
        }
    }
}

@Composable
private fun CurrentGlucose(repository: GlucoseRepository, onClick: () -> Unit) {
    val currentReading by repository.currentReading.collectAsState()
    val readings by repository.readings.collectAsState()
    val unit by repository.unit.collectAsState()
    val displayConfig by repository.displayConfig.collectAsState()
    val insulinOnboard by repository.insulinOnboard.collectAsState()
    WearGlucoseHero(
        currentReading = currentReading,
        readings = readings,
        unit = unit,
        deltaCalculation = displayConfig.deltaCalculation,
        insulinOnboard = insulinOnboard,
        onClick = onClick
    )
}

/** The last two hours, straight on the background; tapping it opens the full graph. */
@Composable
private fun RecentTrend(repository: GlucoseRepository, onClick: () -> Unit) {
    val readings by repository.readings.collectAsState()
    val range by repository.range.collectAsState()
    WearMiniGraph(
        readings = readings,
        range = range,
        hoursToShow = 2,
        surfaceColor = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clickable(onClickLabel = stringResource(R.string.wear_ui_graph), onClick = onClick)
    )
}

@Composable
private fun MenuButton(icon: ImageVector, text: String, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        icon = { Icon(icon, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize)) },
        label = { Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    )
}

/** Shown while a sensor reports an error or lost its signal. */
@Composable
private fun SensorErrorCard(sensor: SensorDetail, onClick: () -> Unit) {
    val errorTitleRes = when (sensor.errorState) {
        SensorErrorState.SENSOR_ERROR -> R.string.sensor_error_temporary
        SensorErrorState.REPLACE_SENSOR -> R.string.sensor_error_replace
        SensorErrorState.RECEIVING_HISTORY -> R.string.sensor_error_receiving_history
        SensorErrorState.NOT_READY -> R.string.sensor_error_not_ready
        SensorErrorState.ENDED -> R.string.sensor_error_ended
        SensorErrorState.NO_SIGNAL -> R.string.sensor_error_no_signal
        SensorErrorState.NONE -> R.string.sensor_error_temporary
    }
    val isCritical = sensor.errorState == SensorErrorState.REPLACE_SENSOR ||
        sensor.errorState == SensorErrorState.ENDED ||
        sensor.errorState == SensorErrorState.SENSOR_ERROR
    val cardContainer = if (isCritical) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val cardContent = if (isCritical) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = cardContainer)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = cardContent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(errorTitleRes),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = cardContent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = sensor.sensorTypeName ?: sensor.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = cardContent.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
