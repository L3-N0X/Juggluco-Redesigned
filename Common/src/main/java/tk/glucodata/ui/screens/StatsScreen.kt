package tk.glucodata.ui.screens

import android.content.Intent
import android.graphics.Paint
import android.net.Uri
import android.widget.Toast
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.sp
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardDoubleArrowDown
import androidx.compose.material.icons.filled.KeyboardDoubleArrowUp
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tk.glucodata.Applic
import tk.glucodata.Natives
import tk.glucodata.R
import tk.glucodata.ui.data.GlucoseRepository
import tk.glucodata.ui.graph.AgpGraph
import tk.glucodata.ui.model.GlucoseRange
import tk.glucodata.ui.model.GlucoseStats
import tk.glucodata.ui.model.GlucoseStatus
import tk.glucodata.ui.model.GlucoseUnit
import tk.glucodata.ui.model.StatsPeriod
import tk.glucodata.ui.theme.DarkClinicalColors
import tk.glucodata.ui.theme.LocalClinicalColors
import java.util.Locale

private const val MIN_OBSERVED_FOR_GMI_MS = 24 * 3600 * 1000L

@Composable
fun StatsScreen(
    repository: GlucoseRepository,
    modifier: Modifier = Modifier,
    onExportData: () -> Unit = {},
    onOpenMetricsGuide: () -> Unit = {},
    onOpenWebServerSettings: () -> Unit = {}
) {
    val stats by repository.stats.collectAsState()
    val agpProfile by repository.agpProfile.collectAsState()
    val selectedPeriod by repository.statsPeriod.collectAsState()
    val useHistory by repository.statsUseHistory.collectAsState()
    val unit by repository.unit.collectAsState()
    val glucoseRange by repository.range.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showWebServerActivationDialog by remember { mutableStateOf(false) }

    // Enforce multi-day periods (standard 7d / 14d / 30d / 90d) so clinical stats and AGP always make sense.
    val periods = remember {
        listOf(
            StatsPeriod.SEVEN_DAYS,
            StatsPeriod.FOURTEEN_DAYS,
            StatsPeriod.THIRTY_DAYS,
            StatsPeriod.NINETY_DAYS
        )
    }

    fun openWebReport() {
        try {
            if (Applic.Nativesloaded) {
                try {
                    Natives.analysedays(selectedPeriod.days, useHistory)
                } catch (_: Throwable) {}
            }
            var endtime = try {
                Natives.percentileEndtime(selectedPeriod.days)
            } catch (_: Throwable) { 0L }
            if (endtime < 1577829600L) {
                endtime = System.currentTimeMillis() / 1000L
            }
            val key = try { Natives.getApiSecret() ?: "" } catch (_: Throwable) { "" }
            val addkey = if (key.isNotEmpty()) "$key/" else ""
            val effectiveHistory = if (Applic.Nativesloaded) {
                try { Natives.getAnalysehistory() } catch (_: Throwable) { useHistory }
            } else useHistory
            val type = (if (Natives.getDoCalibrate()) (if (Natives.getCalibratePast()) "&pastvalues" else "") + "&calibrated" else "&") +
                if (effectiveHistory) "history" else "stream"
            val rawPort = try { Natives.gethttpport() } catch (_: Throwable) { 17580 }
            val port = if (rawPort > 0) rawPort else 17580
            val url = "http://127.0.0.1:$port/$addkey" + "x/report?amounts&days=${selectedPeriod.days}&endtime=$endtime$type&hl=${Applic.curlang}"
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Throwable) {
            Toast.makeText(context, context.getString(R.string.report_error, e.message), Toast.LENGTH_SHORT).show()
        }
    }

    val hasEnoughForGmi = stats.observedMillis >= MIN_OBSERVED_FOR_GMI_MS

    ScreenContent(modifier = modifier, spacing = 16.dp) {
        // 1. Expressive Segmented Period Pill Track
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                periods.forEach { period ->
                    val isSelected = period.days == selectedPeriod.days
                    val bg by animateColorAsState(
                        targetValue = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "statsPeriodBg"
                    )
                    val fg by animateColorAsState(
                        targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "statsPeriodFg"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(CircleShape)
                            .background(bg)
                            .clickable { repository.setStatsPeriod(period) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = period.labelRes?.let { stringResource(it) }
                                ?: pluralStringResource(R.plurals.day_count, period.days, period.days),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = fg,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        if (stats.readingsCount > 0 && !hasEnoughForGmi) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
            ) {
                Text(
                    text = stringResource(R.string.stats_short_window_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
        }

        // 2. Expressive KPI Tiles Grid
        ClinicalKpiCards(
            stats = stats,
            unit = unit,
            range = glucoseRange,
            hasEnoughForGmi = hasEnoughForGmi,
            onOpenGuide = onOpenMetricsGuide
        )

        // 3. Time in Range Breakdown Section (open on background, separated by divider)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        TimeInRangeBreakdownCard(
            stats = stats,
            unit = unit,
            range = glucoseRange,
            onOpenGuide = onOpenMetricsGuide
        )

        // 4. Ambulatory Glucose Profile (AGP) Section
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.agp_card_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(
                            R.string.agp_card_subtitle,
                            selectedPeriod.labelRes?.let { stringResource(it) }
                                ?: pluralStringResource(R.plurals.day_count, selectedPeriod.days, selectedPeriod.days)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onOpenMetricsGuide) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                        contentDescription = stringResource(R.string.metrics_guide_title),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            AgpGraph(
                profile = agpProfile,
                unit = unit,
                range = glucoseRange
            )

            Spacer(modifier = Modifier.height(10.dp))

            AgpLegend()
        }

        // 4b. Time-of-Day Pattern Insights (derived directly from AGP hourly buckets)
        if (agpProfile.hasAnyData) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            TimeOfDayPatternsSection(
                profile = agpProfile,
                unit = unit,
                range = glucoseRange
            )
        }

        // 5. Reports & Export Section
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.reports_export_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.reports_export_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        if (Applic.Nativesloaded && Natives.getusexdripwebserver()) {
                            openWebReport()
                        } else {
                            showWebServerActivationDialog = true
                        }
                    },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    shape = CircleShape
                ) {
                    Icon(imageVector = Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.btn_web_report),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onExportData,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    shape = CircleShape
                ) {
                    Icon(imageVector = Icons.Default.Assessment, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.btn_export_data),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    if (showWebServerActivationDialog) {
        AlertDialog(
            onDismissRequest = { showWebServerActivationDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.Language,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.web_report_server_required_title),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.web_report_server_required_desc),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showWebServerActivationDialog = false
                        repository.setXdripWebServer(true)
                        try {
                            Natives.setusexdripwebserver(true)
                        } catch (_: Throwable) {}
                        scope.launch {
                            val rawPort = try { Natives.gethttpport() } catch (_: Throwable) { 17580 }
                            val port = if (rawPort > 0) rawPort else 17580
                            withContext(Dispatchers.IO) {
                                var ready = false
                                val start = System.currentTimeMillis()
                                while (!ready && System.currentTimeMillis() - start < 2500) {
                                    try {
                                        java.net.Socket("127.0.0.1", port).use { ready = true }
                                    } catch (_: Throwable) {
                                        delay(100)
                                    }
                                }
                            }
                            openWebReport()
                        }
                    }
                ) {
                    Text(stringResource(R.string.web_report_activate_and_open))
                }
            },
            dismissButton = {
                TextButton(onClick = { showWebServerActivationDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun ClinicalKpiCards(
    stats: GlucoseStats,
    unit: GlucoseUnit,
    range: GlucoseRange,
    hasEnoughForGmi: Boolean,
    onOpenGuide: () -> Unit
) {
    val clinicalColors = LocalClinicalColors.current
    val hasData = stats.readingsCount > 0 && stats.averageMgDl > 0f

    val onTarget = MaterialTheme.colorScheme.onSurface
    val avgColor = when {
        !hasData || stats.averageMgDl in range.lowMgDl..GOAL_AVERAGE_MGDL -> onTarget
        stats.averageMgDl > GOAL_AVERAGE_MGDL -> clinicalColors.high
        else -> clinicalColors.low
    }
    val gmiColor = if (!hasData || !hasEnoughForGmi || stats.estimatedA1c <= 0f || stats.estimatedA1c in 4.0f..7.0f) {
        onTarget
    } else {
        clinicalColors.high
    }
    val cvColor = if (!hasData || stats.cvPercent <= 0f || stats.cvPercent < 36f) onTarget else clinicalColors.veryHigh
    val activeColor = if (!hasData || stats.activeTimePercent >= 70f) onTarget else clinicalColors.high

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val unitLabel = stringResource(unit.labelRes)
            KpiTile(
                title = stringResource(R.string.kpi_average_glucose),
                value = if (hasData) "${unit.format(stats.averageMgDl)} $unitLabel" else "--",
                subtitle = stringResource(R.string.target_average_sub, unit.format(GOAL_AVERAGE_MGDL)),
                valueColor = avgColor,
                onClick = onOpenGuide,
                modifier = Modifier.weight(1f)
            )
            KpiTile(
                title = stringResource(R.string.kpi_gmi),
                value = when {
                    !hasData -> "--"
                    !hasEnoughForGmi -> stringResource(R.string.stats_insufficient_data_gmi)
                    stats.estimatedA1c > 0 -> "${String.format(Locale.getDefault(), "%.1f", stats.estimatedA1c)}%"
                    else -> "--"
                },
                subtitle = stringResource(R.string.target_gmi_sub),
                valueColor = gmiColor,
                onClick = onOpenGuide,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            KpiTile(
                title = stringResource(R.string.kpi_cv),
                value = if (hasData && stats.cvPercent > 0) "${String.format(Locale.getDefault(), "%.1f", stats.cvPercent)}%" else "--",
                subtitle = stringResource(R.string.target_cv_sub),
                valueColor = cvColor,
                onClick = onOpenGuide,
                modifier = Modifier.weight(1f)
            )
            KpiTile(
                title = stringResource(R.string.kpi_active_time),
                value = if (hasData) "${String.format(Locale.getDefault(), "%.1f", stats.activeTimePercent)}%" else "--",
                subtitle = stringResource(R.string.target_active_sub),
                valueColor = activeColor,
                onClick = onOpenGuide,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun KpiTile(
    title: String,
    value: String,
    subtitle: String,
    valueColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TimeInRangeBreakdownCard(
    stats: GlucoseStats,
    unit: GlucoseUnit,
    range: GlucoseRange,
    onOpenGuide: () -> Unit
) {
    val clinicalColors = LocalClinicalColors.current

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.tir_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.tir_guidelines),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onOpenGuide) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                    contentDescription = stringResource(R.string.metrics_guide_title),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        val hasData = stats.readingsCount > 0 && stats.averageMgDl > 0f
        if (!hasData) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.tir_no_readings),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            val segments = listOf(
                stats.timeVeryLowPercent to clinicalColors.veryLow,
                stats.timeBelowPercent to clinicalColors.low,
                stats.timeInRangePercent to clinicalColors.inRange,
                stats.timeAbovePercent to clinicalColors.high,
                stats.timeVeryHighPercent to clinicalColors.veryHigh
            ).filter { it.first > 0 }
            val weighted = segments.map { (pct, color) -> pct.coerceAtLeast(3).toFloat() to color }
            val totalWeight = weighted.sumOf { it.first.toDouble() }.toFloat().coerceAtLeast(1f)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                weighted.forEach { (w, color) ->
                    Box(
                        modifier = Modifier
                            .weight(w / totalWeight)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(4.dp))
                            .background(color)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = stringResource(
                    R.string.tir_observed_coverage,
                    formatTirDuration(stats.observedMillis),
                    formatTirDuration(stats.expectedWindowMillis)
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )

            Spacer(modifier = Modifier.height(6.dp))

            TirRow(
                icon = Icons.Default.KeyboardDoubleArrowUp,
                label = stringResource(R.string.status_very_high),
                rangeDesc = stringResource(R.string.tir_range_greater_than, unit.format(range.veryHighMgDl)),
                percent = stats.timeVeryHighPercent,
                duration = stats.millisIn(GlucoseStatus.VERY_HIGH),
                target = stringResource(R.string.tir_target_very_high),
                color = clinicalColors.veryHigh
            )
            TirRow(
                icon = Icons.Default.ArrowUpward,
                label = stringResource(R.string.status_high),
                rangeDesc = stringResource(R.string.tir_range_between, unit.format(range.highMgDl + 1f), unit.format(range.veryHighMgDl)),
                percent = stats.timeAbovePercent,
                duration = stats.millisIn(GlucoseStatus.HIGH),
                target = stringResource(R.string.tir_target_high),
                color = clinicalColors.high
            )
            TirRow(
                icon = Icons.Default.Check,
                label = stringResource(R.string.status_in_range),
                rangeDesc = stringResource(R.string.tir_range_between, unit.format(range.lowMgDl), unit.format(range.highMgDl)),
                percent = stats.timeInRangePercent,
                duration = stats.millisIn(GlucoseStatus.IN_RANGE),
                target = stringResource(R.string.tir_target_in_range),
                color = clinicalColors.inRange,
                isPrimary = true
            )
            TirRow(
                icon = Icons.Default.ArrowDownward,
                label = stringResource(R.string.status_low),
                rangeDesc = stringResource(R.string.tir_range_between, unit.format(range.veryLowMgDl), unit.format(range.lowMgDl - 1f)),
                percent = stats.timeBelowPercent,
                duration = stats.millisIn(GlucoseStatus.LOW),
                target = stringResource(R.string.tir_target_low),
                color = clinicalColors.low
            )
            TirRow(
                icon = Icons.Default.KeyboardDoubleArrowDown,
                label = stringResource(R.string.status_very_low),
                rangeDesc = stringResource(R.string.tir_range_less_than, unit.format(range.veryLowMgDl)),
                percent = stats.timeVeryLowPercent,
                duration = stats.millisIn(GlucoseStatus.VERY_LOW),
                target = stringResource(R.string.tir_target_very_low),
                color = clinicalColors.veryLow
            )
        }
    }
}

@Composable
private fun TirRow(
    icon: ImageVector,
    label: String,
    rangeDesc: String,
    percent: Int,
    duration: Long,
    target: String,
    color: Color,
    isPrimary: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(color.copy(alpha = 0.14f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isPrimary) FontWeight.Bold else FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.tir_range_with_target, rangeDesc, target),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = stringResource(R.string.tir_percent, percent),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (isPrimary) color else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = formatTirDuration(duration),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}

@Composable
private fun AgpLegend() {
    val isDark = LocalClinicalColors.current == DarkClinicalColors
    val medianColor = if (isDark) Color(0xFF93C5FD) else Color(0xFF1D4ED8)
    val iqrColor = if (isDark) Color(0xFF60A5FA).copy(alpha = 0.65f) else Color(0xFF3B82F6).copy(alpha = 0.58f)
    val outerColor = if (isDark) Color(0xFF60A5FA).copy(alpha = 0.28f) else Color(0xFF60A5FA).copy(alpha = 0.28f)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceAround
    ) {
        // Line swatch for 50% median curve
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(18.dp)
                    .height(3.dp)
                    .background(medianColor, CircleShape)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.agp_median),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LegendBandItem(color = iqrColor, label = stringResource(R.string.agp_iqr))
        LegendBandItem(color = outerColor, label = stringResource(R.string.agp_outer_range))
    }
}

@Composable
private fun LegendBandItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .width(14.dp)
                .height(10.dp)
                .background(color, RoundedCornerShape(3.dp))
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private const val GOAL_AVERAGE_MGDL = 154f

private data class TimeOfDaySummary(
    val titleRes: Int,
    val hoursRes: Int,
    val medianMgDl: Float,
    val p25MgDl: Float,
    val p75MgDl: Float,
    val hasData: Boolean
)

@Composable
private fun TimeOfDayPatternsSection(
    profile: tk.glucodata.ui.model.AgpProfile,
    unit: GlucoseUnit,
    range: GlucoseRange
) {
    val clinicalColors = LocalClinicalColors.current
    val trackBg = MaterialTheme.colorScheme.surfaceContainerHighest
    val unitLabel = stringResource(unit.labelRes)
    val density = LocalDensity.current

    val blocks = remember(profile) {
        val specs = listOf(
            Triple(R.string.stats_tod_overnight, R.string.stats_tod_hours_overnight, 0..5),
            Triple(R.string.stats_tod_morning, R.string.stats_tod_hours_morning, 6..11),
            Triple(R.string.stats_tod_afternoon, R.string.stats_tod_hours_afternoon, 12..17),
            Triple(R.string.stats_tod_evening, R.string.stats_tod_hours_evening, 18..23)
        )
        specs.map { (titleRes, hoursRes, hourRange) ->
            val active = profile.hourlyPercentiles.filter { it.hour in hourRange && it.hasData }
            if (active.isEmpty()) {
                TimeOfDaySummary(titleRes, hoursRes, 0f, 0f, 0f, false)
            } else {
                val totalCount = active.sumOf { it.count }.coerceAtLeast(1)
                val median = active.sumOf { (it.p50 * it.count).toDouble() }.toFloat() / totalCount
                val p25 = active.sumOf { (it.p25 * it.count).toDouble() }.toFloat() / totalCount
                val p75 = active.sumOf { (it.p75 * it.count).toDouble() }.toFloat() / totalCount
                TimeOfDaySummary(titleRes, hoursRes, median, p25, p75, true)
            }
        }
    }

    // Shared tight scale across all 4 bars so the target band and IQR ranges read clearly
    val minVal = 40f
    val maxP75 = blocks.filter { it.hasData }.maxOfOrNull { it.p75MgDl } ?: 180f
    val maxVal = maxOf(220f, range.highMgDl + 35f, maxP75 + 20f)
    fun scaleFrac(v: Float): Float = ((v - minVal) / (maxVal - minVal)).coerceIn(0f, 1f)

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.stats_tod_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = stringResource(R.string.stats_tod_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))

        // Shared target scale header (low & high target ticks aligned to the bar positions)
        val lowLabel = unit.format(range.lowMgDl)
        val highLabel = unit.format(range.highMgDl)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(16.dp)
        ) {
            val textSizePx = with(density) { 10.5.sp.toPx() }
            val paint = Paint().apply {
                isAntiAlias = true
                textSize = textSizePx
                color = clinicalColors.inRange.toArgb()
                textAlign = Paint.Align.CENTER
                isFakeBoldText = true
            }
            val lowX = scaleFrac(range.lowMgDl) * size.width
            val highX = scaleFrac(range.highMgDl) * size.width
            val baseline = textSizePx + with(density) { 1.dp.toPx() }
            drawContext.canvas.nativeCanvas.drawText(lowLabel, lowX, baseline, paint)
            drawContext.canvas.nativeCanvas.drawText(highLabel, highX, baseline, paint)
        }
        Spacer(modifier = Modifier.height(4.dp))

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            blocks.forEach { block ->
                val medianStatus = if (block.hasData) range.statusOf(block.medianMgDl) else GlucoseStatus.IN_RANGE
                val medianColor = when (medianStatus) {
                    GlucoseStatus.VERY_LOW -> clinicalColors.veryLow
                    GlucoseStatus.LOW -> clinicalColors.low
                    GlucoseStatus.IN_RANGE -> clinicalColors.inRange
                    GlucoseStatus.HIGH -> clinicalColors.high
                    GlucoseStatus.VERY_HIGH -> clinicalColors.veryHigh
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(block.titleRes),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(block.hoursRes),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                        if (block.hasData) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${unit.format(block.medianMgDl)} $unitLabel",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = medianColor
                                )
                                Text(
                                    text = stringResource(
                                        R.string.stats_tod_iqr_label,
                                        unit.format(block.p25MgDl),
                                        unit.format(block.p75MgDl)
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                        } else {
                            Text(
                                text = "--",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                    }

                    if (block.hasData) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(12.dp)
                        ) {
                            val h = size.height
                            val radius = CornerRadius(h / 2f, h / 2f)

                            // Full neutral track
                            drawRoundRect(
                                color = trackBg,
                                topLeft = Offset.Zero,
                                size = size,
                                cornerRadius = radius
                            )

                            // Target range band inside track
                            val targetLeft = scaleFrac(range.lowMgDl) * size.width
                            val targetRight = scaleFrac(range.highMgDl) * size.width
                            drawRoundRect(
                                color = clinicalColors.inRange.copy(alpha = 0.22f),
                                topLeft = Offset(targetLeft, 0f),
                                size = Size((targetRight - targetLeft).coerceAtLeast(4f), h),
                                cornerRadius = radius
                            )

                            // User's middle 50% (p25 - p75) bar
                            val iqrLeft = scaleFrac(block.p25MgDl) * size.width
                            val iqrRight = scaleFrac(block.p75MgDl) * size.width
                            drawRoundRect(
                                color = medianColor.copy(alpha = 0.56f),
                                topLeft = Offset(iqrLeft, h * 0.12f),
                                size = Size((iqrRight - iqrLeft).coerceAtLeast(h * 0.9f), h * 0.76f),
                                cornerRadius = radius
                            )

                            // Median dot
                            val medX = scaleFrac(block.medianMgDl) * size.width
                            drawCircle(
                                color = medianColor,
                                radius = h * 0.46f,
                                center = Offset(medX.coerceIn(h / 2f, size.width - h / 2f), h / 2f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun formatTirDuration(millis: Long): String {
    val context = LocalContext.current
    val totalMinutes = (millis.coerceAtLeast(0L) / 60_000L).toInt()
    val days = totalMinutes / (24 * 60)
    val hours = (totalMinutes / 60) % 24
    val minutes = totalMinutes % 60
    return when {
        days > 0 && hours == 0 -> context.resources.getQuantityString(R.plurals.day_count, days, days)
        days > 0 -> context.getString(R.string.duration_days_hours, days, hours)
        hours > 0 -> context.getString(R.string.tir_duration_format, hours, minutes)
        else -> context.getString(R.string.tir_duration_minutes, minutes)
    }
}
