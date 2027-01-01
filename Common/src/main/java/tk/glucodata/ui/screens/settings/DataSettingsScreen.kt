package tk.glucodata.ui.screens.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tk.glucodata.Natives
import tk.glucodata.R
import tk.glucodata.ui.data.GlucoseRepository
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Release builds are compiled without logging; the sizes come back as -1 then. */
private fun logSize(read: () -> Long): Long = try {
    read()
} catch (_: Throwable) {
    -1L
}

private fun formatLogSize(context: android.content.Context, bytes: Long): String = when {
    bytes < 0L -> context.getString(R.string.dialog_ip_unavailable)
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> String.format(Locale.getDefault(), "%.1f KB", bytes / 1024.0)
    bytes < 1024L * 1024L * 1024L -> String.format(Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0))
    else -> String.format(Locale.getDefault(), "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
}

@Composable
fun DataSettingsScreen(
    repository: GlucoseRepository,
    onExportData: () -> Unit,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val readings by repository.readings.collectAsState()
    val logs by repository.logs.collectAsState()
    val numberFmt = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }
    val dateRangeInfo = remember(readings) {
        val minValidEpoch = 946_684_800_000L // 2000-01-01
        try {
            val fromListOldest = readings.firstOrNull()?.timestamp?.takeIf { it >= minValidEpoch }
            val fromListNewest = readings.lastOrNull()?.timestamp?.takeIf { it >= minValidEpoch }
            val nativeOldest = try { Natives.oldestdatatime().takeIf { it >= minValidEpoch } } catch (_: Throwable) { null }
            val nativeNewest = try { Natives.lastglucose()?.time?.let { it * 1000L }?.takeIf { it >= minValidEpoch } } catch (_: Throwable) { null }
            val oldest = fromListOldest ?: nativeOldest
            val newest = fromListNewest ?: nativeNewest
            if (oldest != null && newest != null && oldest <= newest) {
                val pattern = android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "yMMMd")
                val fmt = SimpleDateFormat(pattern, Locale.getDefault())
                "${fmt.format(Date(oldest))} - ${fmt.format(Date(newest))}"
            } else {
                context.getString(R.string.tir_no_readings)
            }
        } catch (_: Throwable) {
            context.getString(R.string.tir_no_readings)
        }
    }

    var traceBytes by remember { mutableStateOf(logSize { Natives.getLogfilesize() }) }
    var logcatBytes by remember { mutableStateOf(logSize { Natives.getLogcatfilesize() }) }
    var traceEnabled by remember { mutableStateOf(logSize { if (Natives.islogging()) 1L else 0L } == 1L) }
    var logcatEnabled by remember { mutableStateOf(logSize { if (Natives.islogcat()) 1L else 0L } == 1L) }
    val loggingBuild = traceBytes >= 0L || logcatBytes >= 0L

    SettingsDetailScaffold(
        title = stringResource(R.string.settings_group_data_title),
        onNavigateBack = onNavigateBack
    ) {
        // EXPORT GLUCOSE DATA
        SettingsSection(title = stringResource(R.string.loc_data_records_backup)) {
            SettingsNavRow(
                title = stringResource(R.string.settings_export_sensor_data),
                subtitle = stringResource(R.string.settings_export_sensor_data_desc),
                icon = Icons.Default.FileUpload,
                onClick = onExportData
            )
        }

        // STORAGE STATUS
        SettingsSection(title = stringResource(R.string.loc_local_database_storage)) {
            SettingsActionRow(
                title = stringResource(R.string.loc_recorded_data_span),
                subtitle = dateRangeInfo,
                icon = Icons.Default.Storage
            )
            SettingsActionRow(
                title = stringResource(R.string.settings_data_readings_count),
                subtitle = numberFmt.format(readings.size),
                icon = Icons.Default.ShowChart
            )
            SettingsActionRow(
                title = stringResource(R.string.settings_data_logs_count),
                subtitle = numberFmt.format(logs.size),
                icon = Icons.Default.EventNote
            )
        }

        // DIAGNOSTIC LOGS
        if (loggingBuild) {
            SettingsSection(title = stringResource(R.string.loc_diagnostic_logs)) {
                SettingsSwitchRow(
                    title = stringResource(R.string.loc_write_debug_log),
                    subtitle = stringResource(R.string.loc_write_debug_log_desc, formatLogSize(context, 4L * 1024L * 1024L)),
                    icon = Icons.Default.BugReport,
                    checked = traceEnabled,
                    onCheckedChange = { enabled ->
                        Natives.dolog(enabled)
                        traceEnabled = enabled
                        traceBytes = logSize { Natives.getLogfilesize() }
                    }
                )
                SettingsActionRow(
                    title = "trace.log",
                    subtitle = formatLogSize(context, traceBytes),
                    icon = Icons.Default.Description,
                    trailingContent = {
                        OutlinedButton(
                            onClick = {
                                Natives.zeroLog()
                                traceBytes = logSize { Natives.getLogfilesize() }
                            },
                            modifier = Modifier.padding(start = 4.dp)
                        ) {
                            Text(stringResource(R.string.delete), fontSize = 12.sp)
                        }
                    }
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.loc_capture_system_log),
                    subtitle = stringResource(R.string.loc_capture_system_log_desc, formatLogSize(context, 8L * 1024L * 1024L)),
                    icon = Icons.Default.BugReport,
                    checked = logcatEnabled,
                    onCheckedChange = { enabled ->
                        Natives.dologcat(enabled)
                        logcatEnabled = enabled
                        logcatBytes = logSize { Natives.getLogcatfilesize() }
                    }
                )
                SettingsActionRow(
                    title = "logcat.txt",
                    subtitle = formatLogSize(context, logcatBytes),
                    icon = Icons.Default.Description,
                    trailingContent = {
                        OutlinedButton(
                            onClick = {
                                Natives.zeroLogcat()
                                logcatBytes = logSize { Natives.getLogcatfilesize() }
                            },
                            modifier = Modifier.padding(start = 4.dp)
                        ) {
                            Text(stringResource(R.string.delete), fontSize = 12.sp)
                        }
                    }
                )
            }
        }

        // INFO
        SettingsInfoCard(
            text = stringResource(R.string.loc_data_privacy_info),
            icon = Icons.Default.Info
        )
    }
}
