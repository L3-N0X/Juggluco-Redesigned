package tk.glucodata.ui.screens

import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import tk.glucodata.Applic
import tk.glucodata.Log
import tk.glucodata.R
import tk.glucodata.ui.components.AdaptiveButtonRow
import tk.glucodata.ui.components.SpreadRow
import tk.glucodata.ui.data.GlucoseRepository
import tk.glucodata.ui.model.SensorDetail
import tk.glucodata.ui.model.SensorStatus
import tk.glucodata.ui.theme.LocalClinicalColors
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SensorsScreen(
    repository: GlucoseRepository,
    onTriggerNfcScan: () -> Unit = {},
    onTriggerQrScan: () -> Unit = {},
    onOpenSensorDetail: (SensorDetail) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val sensorDetails by repository.sensorDetails.collectAsState()
    val previousSensors by repository.previousSensors.collectAsState()

    ScreenContent(modifier = modifier) {
        if (sensorDetails.any { !it.isMirrored }) BluetoothProblem()

        // 1. Active & Connected Sensors (shows ALL active sensors, not just the first)
        if (sensorDetails.isNotEmpty()) {
            val sectionHeader = if (sensorDetails.size > 1) {
                stringResource(R.string.sensor_active_count, sensorDetails.size)
            } else {
                stringResource(R.string.sensor_current_state)
            }
            SectionTitle(text = sectionHeader)

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                sensorDetails.forEachIndexed { index, sensor ->
                    ActiveSensorCard(
                        sensor = sensor,
                        roleLabel = when {
                            sensorDetails.size <= 1 -> null
                            index == 0 -> stringResource(R.string.sensor_primary_label)
                            else -> stringResource(R.string.sensor_secondary_label)
                        },
                        onClick = { onOpenSensorDetail(sensor) }
                    )
                }
            }
        } else {
            EmptySensorsHero(
                onTriggerNfcScan = onTriggerNfcScan,
                onTriggerQrScan = onTriggerQrScan
            )
        }

        // 2. Connect Another Sensor (always visible when sensors exist so overlapping a new sensor takes zero effort)
        if (sensorDetails.isNotEmpty()) {
            SectionTitle(text = stringResource(R.string.sensor_start_new))
            ConnectSensorPanel(
                onTriggerNfcScan = onTriggerNfcScan,
                onTriggerQrScan = onTriggerQrScan
            )
        }

        // 3. Previous Sensors
        if (previousSensors.isNotEmpty()) {
            SectionTitle(text = stringResource(R.string.sensor_previous_sensors))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                previousSensors.forEach { prev ->
                    PreviousSensorItem(sensor = prev)
                }
            }
        }
    }
}

/** Says why no sensor can connect, for as long as that is the case, with the way to solve it. */
@Composable
private fun BluetoothProblem() {
    val context = LocalContext.current
    var problem by remember { mutableIntStateOf(Applic.bluetoothProblem(context)) }
    LifecycleResumeEffect(context) {
        // Permissions change while another window is in front, Bluetooth also from the quick settings.
        problem = Applic.bluetoothProblem(context)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context, intent: Intent) {
                problem = Applic.bluetoothProblem(context)
            }
        }
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED), ContextCompat.RECEIVER_EXPORTED
        )
        onPauseOrDispose { context.unregisterReceiver(receiver) }
    }
    if (problem == 0) return
    val bluetoothOff = problem == R.string.bluetooth_is_turned_off
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = Icons.Default.BluetoothDisabled,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error
        )
        Text(
            text = stringResource(problem),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f)
        )
        FilledTonalButton(
            onClick = {
                if (bluetoothOff) {
                    try {
                        context.startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                    } catch (e: Throwable) {
                        Log.stack("SensorsScreen", "enable Bluetooth", e)
                        runCatching { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
                    }
                } else {
                    Applic.requestBluetoothPermissions(context as? Activity)
                }
            },
            modifier = Modifier.heightIn(min = 40.dp)
        ) {
            Text(stringResource(if (bluetoothOff) R.string.enable_bluetooth else R.string.allow_permission))
        }
    }
}

@Composable
private fun ActiveSensorCard(
    sensor: SensorDetail,
    roleLabel: String?,
    onClick: () -> Unit
) {
    val clinicalColors = LocalClinicalColors.current
    val context = LocalContext.current

    val statusColor = when {
        sensor.hasError -> MaterialTheme.colorScheme.error
        sensor.status == SensorStatus.CONNECTED_STREAMING ->
            if (sensor.isMirrored) MaterialTheme.colorScheme.secondary else clinicalColors.inRange
        sensor.status == SensorStatus.CONNECTED_IDLE -> MaterialTheme.colorScheme.primary
        sensor.status == SensorStatus.CONNECTING || sensor.status == SensorStatus.WARMING_UP ->
            clinicalColors.high
        else -> MaterialTheme.colorScheme.outline
    }

    val statusLabel = when {
        sensor.isPaused -> stringResource(R.string.sensor_status_paused)
        sensor.isMirrored -> stringResource(R.string.sensor_mirrored_status)
        sensor.isStreaming -> stringResource(R.string.sensor_connected_streaming)
        sensor.isConnected -> stringResource(R.string.sensor_bluetooth_connected)
        else -> stringResource(sensor.status.labelRes)
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = ScreenLayout.cardContainerColor,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Row: Model + ID + Chevron
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(
                            color = statusColor.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(14.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when {
                            sensor.isPaused -> Icons.Default.BluetoothDisabled
                            sensor.isMirrored -> Icons.Default.Sync
                            else -> Icons.Default.Sensors
                        },
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = sensor.sensorTypeName ?: stringResource(R.string.cgm_sensor),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (roleLabel != null) {
                            Text(
                                text = roleLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Text(
                        text = sensor.id,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = stringResource(R.string.sensor_manage_action),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Sensor Error Callout (prominent when active)
            if (sensor.hasError) {
                SensorErrorBanner(errorState = sensor.errorState)
            }

            // Warmup Countdown
            if (sensor.isCurrentlyWarmingUp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Timer,
                        contentDescription = null,
                        tint = clinicalColors.high,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = pluralStringResource(
                            R.plurals.sensor_warmup_minutes_remaining,
                            sensor.warmupRemainingMinutes,
                            sensor.warmupRemainingMinutes
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = clinicalColors.high
                    )
                }
            }

            // Connection Status & Last Reading Row
            SpreadRow(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (sensor.isPaused) Icons.Default.BluetoothDisabled
                        else if (sensor.isMirrored) Icons.Default.Sync else Icons.Default.Bluetooth,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                        color = statusColor
                    )
                }

                if (sensor.lastReadingTime > 0L) {
                    val elapsedMin = ((System.currentTimeMillis() - sensor.lastReadingTime) / 60_000L).toInt().coerceAtLeast(0)
                    val lastReadingStr = when {
                        elapsedMin <= 1 -> stringResource(R.string.just_now)
                        elapsedMin < 60 -> stringResource(R.string.min_ago, elapsedMin)
                        else -> DateFormat.getTimeInstance(DateFormat.SHORT, Locale.getDefault()).format(Date(sensor.lastReadingTime))
                    }
                    Text(
                        text = stringResource(R.string.sensor_reading_at, lastReadingStr),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

            // Lifespan Bar + Days Remaining + Expected End
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SpreadRow(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = formatSensorTimeRemaining(context, sensor.daysRemaining),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (sensor.daysRemaining > 0f) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = resolveExpectedEnd(context, sensor),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                LinearProgressIndicator(
                    progress = { (1f - sensor.progressPercent).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = if (sensor.daysRemaining > 1f) clinicalColors.inRange else clinicalColors.high,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            }
        }
    }
}

@Composable
private fun EmptySensorsHero(
    onTriggerNfcScan: () -> Unit,
    onTriggerQrScan: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier
                .size(60.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Nfc,
                contentDescription = stringResource(R.string.content_desc_nfc),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(30.dp)
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.sensor_nfc_always_ready_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.sensor_nfc_always_ready_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onTriggerQrScan,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.QrCodeScanner,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.sensor_scan_qr_button),
                    fontWeight = FontWeight.SemiBold
                )
            }

            Text(
                text = stringResource(R.string.sensor_scan_qr_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FilledTonalButton(
                onClick = onTriggerNfcScan,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Nfc,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.sensor_scan_nfc_now))
            }
        }
    }
}

@Composable
private fun ConnectSensorPanel(
    onTriggerNfcScan: () -> Unit,
    onTriggerQrScan: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = ScreenLayout.cardContainerColor,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Nfc,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.sensor_nfc_always_ready_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.sensor_nfc_always_ready_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            AdaptiveButtonRow(modifier = Modifier.fillMaxWidth(), spacing = 10.dp) {
                FilledTonalButton(
                    onClick = onTriggerQrScan,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.QrCodeScanner,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.sensor_scan_qr_button)
                    )
                }
                FilledTonalButton(
                    onClick = onTriggerNfcScan,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Nfc,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = stringResource(R.string.content_desc_nfc))
                }
            }
        }
    }
}

@Composable
private fun PreviousSensorItem(sensor: SensorDetail) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = ScreenLayout.cardContainerColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ScreenLayout.CardPadding, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = sensor.sensorTypeName?.takeIf { it.isNotBlank() } ?: sensor.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val dateText = if (sensor.startTime > 0) {
                        SimpleDateFormat(
                            android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "MMMd"),
                            Locale.getDefault()
                        ).format(Date(sensor.startTime))
                    } else {
                        stringResource(R.string.sensor_past_wear)
                    }
                    Text(
                        text = "${sensor.id}, $dateText",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Text(
                text = stringResource(sensor.status.labelRes),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

data class DiagnosticItem(
    val label: String,
    val value: String
)

/**
 * Parses raw diagnostic HTML / text from Juggluco native backend,
 * stripping tags, decoding entities like &nbsp; and &nbps;, and aligning tab/colon key-values.
 */
fun parseDiagnosticLog(rawText: String): List<DiagnosticItem> {
    if (rawText.isBlank()) return emptyList()

    val cleanedHtml = rawText
        .replace("&nbps;", " ")
        .replace("&nbsp;", " ")
        .replace("&emsp;", " ")
        .replace("&ensp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#160;", " ")
        .replace("\u00A0", " ")

    val withNewlines = cleanedHtml
        .replace(Regex("(?i)<br\\s*/?>"), "\n")
        .replace(Regex("(?i)</p>"), "\n")
        .replace(Regex("(?i)</h1>"), "\n")
        .replace(Regex("(?i)</h2>"), "\n")
        .replace(Regex("(?i)</div>"), "\n")

    val textOnly = withNewlines.replace(Regex("<[^>]+>"), "")

    val items = mutableListOf<DiagnosticItem>()
    val lines = textOnly.lines()
    var i = 0
    while (i < lines.size) {
        val rawLine = lines[i].trim()
        i++
        if (rawLine.isBlank()) continue

        if (rawLine.contains('\t')) {
            val parts = rawLine.split(Regex("\t+")).map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.size >= 2) {
                val label = parts[0].removeSuffix(":")
                val value = parts.drop(1).joinToString(" ")
                items.add(DiagnosticItem(label, value))
                continue
            }
        }

        if (rawLine.contains(':')) {
            val colonIndex = rawLine.indexOf(':')
            val label = rawLine.substring(0, colonIndex).trim()
            val value = rawLine.substring(colonIndex + 1).trim()
            if (value.isNotEmpty()) {
                items.add(DiagnosticItem(label, value))
                continue
            } else if (i < lines.size && lines[i].trim().isNotEmpty() && !lines[i].contains(':')) {
                val nextVal = lines[i].trim()
                i++
                items.add(DiagnosticItem(label, nextVal))
                continue
            }
        }

        items.add(DiagnosticItem("", rawLine))
    }

    return items
}

internal fun resolveExpectedEnd(context: Context, sensor: SensorDetail): String {
    if (sensor.formattedExpectedEnd.isNotEmpty()) {
        return sensor.formattedExpectedEnd
    }
    val diagItems = parseDiagnosticLog(sensor.rawDiagnosticText)
    val endItem = diagItems.firstOrNull {
        it.label.contains("expected", ignoreCase = true) ||
            it.label.contains("end", ignoreCase = true) ||
            it.label.contains("fin", ignoreCase = true) ||
            it.label.contains("ende", ignoreCase = true)
    }
    return endItem?.value ?: context.resources.getQuantityString(R.plurals.day_count, 14, 14)
}

internal fun resolveStartTime(sensor: SensorDetail): String? {
    if (sensor.formattedStartTime.isNotEmpty()) {
        return sensor.formattedStartTime
    }
    val diagItems = parseDiagnosticLog(sensor.rawDiagnosticText)
    val startItem = diagItems.firstOrNull {
        it.label.contains("start", ignoreCase = true) ||
            it.label.contains("début", ignoreCase = true) ||
            it.label.contains("inicio", ignoreCase = true)
    }
    val rawValue = startItem?.value ?: return null
    return try {
        val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).parse(rawValue.take(10))
        if (parsed != null) {
            SimpleDateFormat(
                android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "yEEEMMMd"),
                Locale.getDefault()
            ).format(parsed)
        } else {
            rawValue.substringBefore(" ")
        }
    } catch (_: Throwable) {
        rawValue.substringBefore(" ")
    }
}

internal fun formatSensorTimeRemaining(context: Context, daysRemaining: Float): String {
    if (daysRemaining <= 0f) return context.getString(R.string.sensor_status_expired)
    val days = daysRemaining.toInt()
    val hours = ((daysRemaining - days) * 24).toInt()
    return when {
        days > 1 -> context.resources.getQuantityString(R.plurals.sensor_days_remaining, days, days)
        days == 1 -> if (hours > 0) {
            context.getString(R.string.sensor_day_hour_remaining, 1, hours)
        } else {
            context.resources.getQuantityString(R.plurals.sensor_days_remaining, 1, 1)
        }
        hours > 0 -> context.resources.getQuantityString(R.plurals.sensor_hours_remaining, hours, hours)
        else -> context.getString(R.string.sensor_less_than_hour_remaining)
    }
}
