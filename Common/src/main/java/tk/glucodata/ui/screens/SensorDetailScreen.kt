package tk.glucodata.ui.screens

import android.app.Activity
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import tk.glucodata.R
import tk.glucodata.ui.data.GlucoseRepository
import tk.glucodata.ui.model.SensorDetail
import tk.glucodata.ui.model.SensorErrorState
import tk.glucodata.ui.model.SensorStatus
import tk.glucodata.ui.screens.settings.SettingsActionRow
import tk.glucodata.ui.screens.settings.SettingsDetailScaffold
import tk.glucodata.ui.screens.settings.SettingsSection
import tk.glucodata.ui.screens.settings.SettingsSwitchRow
import tk.glucodata.ui.theme.LocalClinicalColors
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SensorDetailScreen(
    repository: GlucoseRepository,
    sensorPtr: Long,
    onOpenCalibration: (SensorDetail) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sensorDetails by repository.sensorDetails.collectAsState()
    val sensor = remember(sensorDetails, sensorPtr) {
        sensorDetails.firstOrNull { it.sensorPtr == sensorPtr }
    }
    val context = LocalContext.current
    val clinicalColors = LocalClinicalColors.current

    var showDiagnostics by remember { mutableStateOf(false) }
    var showEndConfirmDialog by remember { mutableStateOf(false) }
    var showForgetConfirmDialog by remember { mutableStateOf(false) }

    SettingsDetailScaffold(
        title = sensor?.sensorTypeName?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.sensor_detail_title),
        onNavigateBack = onNavigateBack,
        modifier = modifier
    ) {
        if (sensor == null) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = ScreenLayout.cardContainerColor,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.sensor_session_ended),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.sensor_no_active_cgm_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            return@SettingsDetailScaffold
        }

        // 1. Sensor Overview directly on background (no nested card box, no repeated title)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.sensor_id, sensor.id),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )

                val statusColor = when {
                    sensor.hasError -> MaterialTheme.colorScheme.error
                    sensor.status == SensorStatus.CONNECTED_STREAMING ->
                        if (sensor.isMirrored) MaterialTheme.colorScheme.secondary else clinicalColors.inRange
                    sensor.status == SensorStatus.CONNECTED_IDLE -> MaterialTheme.colorScheme.primary
                    sensor.status == SensorStatus.CONNECTING || sensor.status == SensorStatus.WARMING_UP ->
                        clinicalColors.high
                    else -> MaterialTheme.colorScheme.outline
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = when {
                            sensor.isPaused -> Icons.Default.BluetoothDisabled
                            sensor.isMirrored -> Icons.Default.Sync
                            else -> Icons.Default.Bluetooth
                        },
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when {
                            sensor.isPaused -> stringResource(R.string.sensor_status_paused)
                            sensor.isMirrored -> stringResource(R.string.sensor_mirrored_status)
                            sensor.isStreaming -> stringResource(R.string.sensor_connected_streaming)
                            sensor.isConnected -> stringResource(R.string.sensor_bluetooth_connected)
                            else -> stringResource(sensor.status.labelRes)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = statusColor
                    )
                }
            }

            // Error banner when present
            if (sensor.hasError) {
                SensorErrorBanner(errorState = sensor.errorState)
            }

            // Warmup indicator
            if (sensor.isCurrentlyWarmingUp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Timer,
                        contentDescription = null,
                        tint = clinicalColors.high,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = pluralStringResource(
                            R.plurals.sensor_warmup_minutes_remaining,
                            sensor.warmupRemainingMinutes,
                            sensor.warmupRemainingMinutes
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = clinicalColors.high
                    )
                }
            }

            if (sensor.isMirrored) {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = Icons.Default.Sync,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.sensor_mirrored_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // Lifespan & Dates
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.sensor_lifetime_gauge),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = formatSensorTimeRemaining(context, sensor.daysRemaining),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (sensor.daysRemaining > 0f) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
            }

            LinearProgressIndicator(
                progress = { (1f - sensor.progressPercent).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = if (sensor.daysRemaining > 1f) clinicalColors.inRange else clinicalColors.high,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                InfoKeyValueRow(
                    label = stringResource(R.string.sensor_expected_end),
                    value = resolveExpectedEnd(context, sensor),
                    emphasize = true
                )
                val startStr = resolveStartTime(sensor)
                if (!startStr.isNullOrBlank()) {
                    InfoKeyValueRow(
                        label = stringResource(R.string.sensor_started),
                        value = startStr
                    )
                }
                if (sensor.lastReadingTime > 0L) {
                    val elapsedMin = ((System.currentTimeMillis() - sensor.lastReadingTime) / 60_000L).toInt().coerceAtLeast(0)
                    val lastReadingStr = when {
                        elapsedMin <= 1 -> stringResource(R.string.just_now)
                        elapsedMin < 60 -> stringResource(R.string.min_ago, elapsedMin)
                        else -> DateFormat.getTimeInstance(DateFormat.SHORT, Locale.getDefault()).format(Date(sensor.lastReadingTime))
                    }
                    InfoKeyValueRow(
                        label = stringResource(R.string.sensor_reading_at, "").trim().removeSuffix(":"),
                        value = lastReadingStr
                    )
                }
            }
        }

        // 2. Display & Calibration Controls
        SettingsSection(title = stringResource(R.string.sensor_actions_section)) {
            SettingsSwitchRow(
                title = stringResource(R.string.sensor_hide_graph),
                subtitle = stringResource(R.string.sensor_hide_graph_desc),
                icon = if (sensor.isHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                checked = sensor.isHidden,
                onCheckedChange = { hidden -> repository.setSensorHidden(sensor.sensorPtr, hidden) }
            )

            SettingsActionRow(
                title = stringResource(R.string.calibration_title),
                subtitle = stringResource(
                    if (sensor.hasCalibration) R.string.sensor_user_calibrated else R.string.sensor_factory_calibration
                ),
                icon = Icons.Default.Tune,
                onClick = { onOpenCalibration(sensor) }
            )

            SettingsActionRow(
                title = if (sensor.isPaused) stringResource(R.string.sensor_resume_connection) else stringResource(R.string.sensor_reconnect),
                subtitle = stringResource(
                    if (sensor.isPaused) R.string.sensor_resume_connection_desc else R.string.sensor_reconnect_desc
                ),
                icon = if (sensor.isPaused) Icons.Default.PlayArrow else Icons.Default.Refresh,
                onClick = {
                    if (sensor.isPaused) {
                        repository.resumeSensor(sensor)
                    } else {
                        repository.useSensorAgain(sensor.sensorPtr, context as? Activity)
                    }
                    Toast.makeText(
                        context,
                        context.getString(R.string.sensor_reconnecting, sensor.name),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            )

            if (!sensor.isMirrored) {
                SettingsActionRow(
                    title = stringResource(R.string.sensor_forget),
                    subtitle = stringResource(R.string.sensor_forget_desc),
                    icon = Icons.AutoMirrored.Filled.BluetoothSearching,
                    onClick = { showForgetConfirmDialog = true }
                )
            }
        }

        // 3. Session Control (Pause / End)
        SettingsSection(title = stringResource(R.string.sensor_stop)) {
            if (!sensor.isMirrored) {
                if (sensor.isPaused) {
                    SettingsActionRow(
                        title = stringResource(R.string.sensor_resume_connection),
                        subtitle = stringResource(R.string.sensor_resume_connection_desc),
                        icon = Icons.Default.PlayArrow,
                        onClick = {
                            repository.resumeSensor(sensor)
                            Toast.makeText(
                                context,
                                context.getString(R.string.sensor_resumed, sensor.name),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    )
                } else {
                    SettingsActionRow(
                        title = stringResource(R.string.sensor_pause_disconnect),
                        subtitle = stringResource(R.string.sensor_pause_disconnect_desc),
                        icon = Icons.Default.PauseCircleOutline,
                        onClick = {
                            repository.pauseSensor(sensor)
                            Toast.makeText(
                                context,
                                context.getString(R.string.sensor_connection_paused),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    )
                }
            }

            SettingsActionRow(
                title = stringResource(R.string.sensor_end_replace),
                subtitle = stringResource(R.string.sensor_end_replace_desc),
                icon = Icons.Default.PowerSettingsNew,
                iconTint = MaterialTheme.colorScheme.error,
                iconBackground = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                onClick = { showEndConfirmDialog = true }
            )
        }

        // 4. Collapsible Technical Diagnostics
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = ScreenLayout.cardContainerColor,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showDiagnostics = !showDiagnostics },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.sensor_technical_details),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Icon(
                        imageVector = if (showDiagnostics) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                AnimatedVisibility(
                    visible = showDiagnostics,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        InfoKeyValueRow(
                            label = stringResource(R.string.sensor_mac_address),
                            value = sensor.macAddress ?: stringResource(R.string.sensor_not_paired)
                        )
                        InfoKeyValueRow(
                            label = stringResource(R.string.sensor_generation),
                            value = sensor.sensorGen.toString()
                        )
                        InfoKeyValueRow(
                            label = stringResource(R.string.sensor_calibration_status),
                            value = stringResource(
                                if (sensor.hasCalibration) R.string.sensor_user_calibrated else R.string.sensor_factory_calibration
                            )
                        )

                        val diagItems = remember(sensor.rawDiagnosticText) { parseDiagnosticLog(sensor.rawDiagnosticText) }
                        val filteredDiagItems = remember(diagItems, sensor.id, sensor.name) {
                            diagItems.filterNot { item ->
                                item.label.isEmpty() && (item.value.trim() == sensor.id.trim() || item.value.trim() == sensor.name.trim())
                            }
                        }

                        if (filteredDiagItems.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            Spacer(modifier = Modifier.height(6.dp))
                            filteredDiagItems.forEach { item ->
                                if (item.label.isNotEmpty()) {
                                    InfoKeyValueRow(label = item.label, value = item.value)
                                } else {
                                    Text(
                                        text = item.value,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showForgetConfirmDialog && sensor != null) {
        AlertDialog(
            onDismissRequest = { showForgetConfirmDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.sensor_forget_confirm_title),
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.sensor_forget_confirm_body, sensor.name),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showForgetConfirmDialog = false
                        repository.forgetAndRescan(sensor.id)
                        Toast.makeText(
                            context,
                            context.getString(R.string.sensor_scanning_cgm),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                ) {
                    Text(stringResource(R.string.sensor_forget))
                }
            },
            dismissButton = {
                TextButton(onClick = { showForgetConfirmDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showEndConfirmDialog && sensor != null) {
        AlertDialog(
            onDismissRequest = { showEndConfirmDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.sensor_end_session_title),
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.sensor_end_session_confirm, sensor.name, sensor.id),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEndConfirmDialog = false
                        repository.endSensorPermanently(sensor)
                        Toast.makeText(context, context.getString(R.string.sensor_session_ended), Toast.LENGTH_LONG).show()
                        onNavigateBack()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(R.string.sensor_end_replace))
                }
            },
            dismissButton = {
                TextButton(onClick = { showEndConfirmDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
internal fun SensorErrorBanner(
    errorState: SensorErrorState,
    modifier: Modifier = Modifier
) {
    val isCritical = errorState == SensorErrorState.REPLACE_SENSOR ||
        errorState == SensorErrorState.ENDED ||
        errorState == SensorErrorState.SENSOR_ERROR
    val containerColor = if (isCritical) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.tertiaryContainer
    }
    val contentColor = if (isCritical) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onTertiaryContainer
    }

    val titleRes = when (errorState) {
        SensorErrorState.SENSOR_ERROR -> R.string.sensor_error_temporary
        SensorErrorState.REPLACE_SENSOR -> R.string.sensor_error_replace
        SensorErrorState.RECEIVING_HISTORY -> R.string.sensor_error_receiving_history
        SensorErrorState.NOT_READY -> R.string.sensor_error_not_ready
        SensorErrorState.ENDED -> R.string.sensor_error_ended
        SensorErrorState.NO_SIGNAL -> R.string.sensor_error_no_signal
        SensorErrorState.NONE -> return
    }
    val descRes = when (errorState) {
        SensorErrorState.SENSOR_ERROR -> R.string.sensor_error_temporary_desc
        SensorErrorState.REPLACE_SENSOR -> R.string.sensor_error_replace_desc
        SensorErrorState.RECEIVING_HISTORY -> R.string.sensor_error_receiving_history_desc
        SensorErrorState.NOT_READY -> R.string.sensor_error_not_ready_desc
        SensorErrorState.ENDED -> R.string.sensor_error_ended_desc
        SensorErrorState.NO_SIGNAL -> R.string.sensor_error_no_signal_desc
        SensorErrorState.NONE -> return
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(20.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(titleRes),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor
                )
                Text(
                    text = stringResource(descRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.88f)
                )
            }
        }
    }
}

@Composable
private fun InfoKeyValueRow(
    label: String,
    value: String,
    emphasize: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f, fill = false).padding(end = 12.dp)
        )
        Text(
            text = value,
            style = if (emphasize) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
            fontWeight = if (emphasize) FontWeight.SemiBold else FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
