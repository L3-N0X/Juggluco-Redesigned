package tk.glucodata.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tk.glucodata.R
import tk.glucodata.ui.model.DeltaReference
import tk.glucodata.ui.model.GlucosePoint
import tk.glucodata.ui.model.GlucoseStatus
import tk.glucodata.ui.model.GlucoseUnit
import tk.glucodata.ui.model.SensorDetail
import tk.glucodata.ui.model.SensorErrorState
import tk.glucodata.ui.model.TrendArrow
import tk.glucodata.ui.screens.ScreenLayout
import tk.glucodata.ui.theme.LocalClinicalColors
import tk.glucodata.ui.theme.logbookColors

/**
 * Open, cardless Material 3 Expressive glucose hero readout.
 *
 * Sits directly on the screen canvas with a whisper-light vertical range wash (no card container,
 * no rounded box around the arrow), large tabular display numerals, a spring-animated vector
 * [TrendArrowIcon], and a slim full-bleed inline alert strip only when a sensor needs attention.
 */
@Composable
fun CurrentGlucoseHeroCard(
    currentReading: GlucosePoint?,
    deltaReference: DeltaReference?,
    unit: GlucoseUnit,
    sensors: List<SensorDetail> = emptyList(),
    sensorName: String? = sensors.firstOrNull()?.name,
    minimalistUnits: Boolean = true,
    insulinOnboard: Float? = null,
    onSensorClick: (() -> Unit)? = null,
    horizontalPadding: Dp = ScreenLayout.Gutter,
    modifier: Modifier = Modifier
) {
    val clinicalColors = LocalClinicalColors.current
    val primarySensor = sensors.firstOrNull()
    val extraSensorCount = (sensors.size - 1).coerceAtLeast(0)

    // One clock for the whole card so freshness and strike-through never disagree.
    val age = rememberReadingAge(currentReading?.timestamp)
    val isStale = age.isStale && currentReading != null
    val hasLiveReading = currentReading != null && !isStale

    val statusColor = if (hasLiveReading && currentReading != null) {
        when (currentReading.status) {
            GlucoseStatus.VERY_LOW -> clinicalColors.veryLow
            GlucoseStatus.LOW -> clinicalColors.low
            GlucoseStatus.IN_RANGE -> clinicalColors.inRange
            GlucoseStatus.HIGH -> clinicalColors.high
            GlucoseStatus.VERY_HIGH -> clinicalColors.veryHigh
        }
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    val ambientWashColor = if (hasLiveReading) {
        statusColor.copy(alpha = 0.08f)
    } else {
        Color.Transparent
    }

    val animatedWashColor by animateColorAsState(
        targetValue = ambientWashColor,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "heroAmbientWash"
    )
    val animatedStatusColor by animateColorAsState(
        targetValue = statusColor,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "heroStatusColor"
    )

    val statusLabel = when {
        currentReading == null -> stringResource(R.string.no_reading)
        isStale -> stringResource(R.string.status_stale)
        else -> stringResource(currentReading.status.labelRes)
    }

    val trendArrow = if (hasLiveReading && currentReading != null) {
        TrendArrow.fromRate(currentReading.rate)
    } else {
        TrendArrow.UNKNOWN
    }

    val timeAgoText = if (currentReading != null) {
        when {
            age.minutes <= 1 -> stringResource(R.string.just_now)
            age.minutes < 60 -> stringResource(R.string.min_ago, age.minutes)
            else -> stringResource(R.string.hours_min_ago, age.minutes / 60, age.minutes % 60)
        }
    } else {
        stringResource(R.string.waiting_for_readings)
    }

    val decimalSep = java.text.DecimalFormatSymbols.getInstance(java.util.Locale.getDefault()).decimalSeparator
    val deltaText = if (hasLiveReading && currentReading != null && deltaReference != null) {
        val deltaMgDl = currentReading.valueMgDl - deltaReference.reading.valueMgDl
        val sign = if (deltaMgDl >= 0f) "+" else ""
        val numStr = when (unit) {
            GlucoseUnit.MG_DL -> "$sign${deltaMgDl.toInt()}"
            GlucoseUnit.MMOL_L -> "$sign${String.format(java.util.Locale.getDefault(), "%.1f", unit.toDisplay(deltaMgDl))}"
        }
        "$numStr ${stringResource(unit.labelRes)}"
    } else null

    val deltaWindowText = if (hasLiveReading && deltaReference != null) {
        stringResource(R.string.hero_delta_window, deltaReference.minutes)
    } else null

    val trendLabel = if (hasLiveReading && trendArrow != TrendArrow.UNKNOWN) {
        stringResource(trendArrow.labelRes)
    } else null

    Column(
        modifier = modifier.fillMaxWidth()
    ) {
        // Open, cardless hero readout sitting directly on the canvas with a soft ambient range wash
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(animatedWashColor, Color.Transparent)
                    )
                )
                .padding(horizontal = horizontalPadding, vertical = 10.dp)
        ) {
            // Main Expressive Readout Row: Big Numeral + Unit + Vector Trend Arrow on left, Delta & Trend on right
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        val formattedValue = currentReading?.formatted(unit) ?: "--"
                        Text(
                            text = formattedValue,
                            style = MaterialTheme.typography.displayLarge.copy(
                                fontSize = 68.sp,
                                lineHeight = 70.sp,
                                letterSpacing = (-2.5).sp
                            ),
                            color = if (isStale) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
                            textDecoration = if (isStale) TextDecoration.LineThrough else null,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(unit.labelRes),
                            style = MaterialTheme.typography.labelMedium,
                            fontSize = if (minimalistUnits) 12.sp else 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 11.dp)
                        )
                    }

                    // Clean open vector trend arrow directly beside the glucose value (no boxy tile)
                    TrendArrowIcon(
                        trend = trendArrow,
                        tint = if (hasLiveReading) animatedStatusColor else MaterialTheme.colorScheme.outline,
                        size = 34.dp,
                        strokeFraction = 0.145f,
                        contentDescription = stringResource(trendArrow.labelRes)
                    )
                }

                // Right-aligned Delta + Window + Trend description
                if (deltaText != null || trendLabel != null) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(start = 8.dp)
                    ) {
                        if (deltaText != null) {
                            Text(
                                text = deltaText,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                        if (deltaWindowText != null) {
                            Text(
                                text = deltaWindowText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        if (trendLabel != null) {
                            Text(
                                text = trendLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = if (trendArrow == TrendArrow.RAPIDLY_RISING || trendArrow == TrendArrow.RAPIDLY_FALLING) {
                                    animatedStatusColor
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Open Bottom Metadata Strip: Range Status, Reading Age, and Active IOB
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = animatedStatusColor,
                        maxLines = 1
                    )

                    Text(
                        text = timeAgoText,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                insulinOnboard?.let { onBoard ->
                    val formattedIob = plainAmount(onBoard, 1).replace('.', decimalSep)
                    Text(
                        text = stringResource(
                            R.string.iob_value,
                            stringResource(R.string.iob),
                            stringResource(R.string.log_value_insulin, formattedIob)
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.logbookColors.rapidInsulin,
                        maxLines = 1,
                        modifier = Modifier.padding(start = 12.dp)
                    )
                }
            }
        }

        // Contextual Slim Full-Bleed Sensor Alert / Warmup Strip (no pill card)
        val errorSensor = sensors.firstOrNull {
            it.errorState != SensorErrorState.NONE || it.isCurrentlyWarmingUp
        }
        val isSecondaryOnly = errorSensor != null && primarySensor != null && errorSensor != primarySensor
        when {
            errorSensor != null && errorSensor.errorState != SensorErrorState.NONE -> {
                SensorAlertBanner(
                    sensor = errorSensor,
                    isSecondaryOnly = isSecondaryOnly,
                    horizontalPadding = horizontalPadding,
                    onClick = onSensorClick
                )
            }
            errorSensor != null && errorSensor.isCurrentlyWarmingUp -> {
                SensorWarmupBanner(
                    sensor = errorSensor,
                    horizontalPadding = horizontalPadding,
                    onClick = onSensorClick
                )
            }
        }
    }
}

@Composable
private fun SensorAlertBanner(
    sensor: SensorDetail,
    isSecondaryOnly: Boolean,
    horizontalPadding: Dp,
    onClick: (() -> Unit)?
) {
    // Same severity color mapping as SensorsScreen so Home and Sensors never disagree
    val isCritical = sensor.errorState == SensorErrorState.REPLACE_SENSOR ||
        sensor.errorState == SensorErrorState.ENDED ||
        sensor.errorState == SensorErrorState.SENSOR_ERROR
    val isSyncing = sensor.errorState == SensorErrorState.RECEIVING_HISTORY ||
        sensor.errorState == SensorErrorState.NOT_READY

    val stripBg = when {
        isCritical -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
    }
    val contentColor = when {
        isCritical -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onTertiaryContainer
    }
    val iconColor = when {
        isCritical -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.tertiary
    }
    val icon = when {
        isCritical -> Icons.Default.ErrorOutline
        isSyncing -> Icons.Default.Sync
        else -> Icons.Default.WarningAmber
    }
    val titleRes = when (sensor.errorState) {
        SensorErrorState.SENSOR_ERROR -> R.string.sensor_error_temporary
        SensorErrorState.REPLACE_SENSOR -> R.string.sensor_error_replace
        SensorErrorState.RECEIVING_HISTORY -> R.string.sensor_error_receiving_history
        SensorErrorState.NOT_READY -> R.string.sensor_error_not_ready
        SensorErrorState.ENDED -> R.string.sensor_error_ended
        SensorErrorState.NO_SIGNAL -> R.string.sensor_error_no_signal
        SensorErrorState.NONE -> R.string.sensor_error_temporary
    }
    val descRes = when (sensor.errorState) {
        SensorErrorState.SENSOR_ERROR -> R.string.sensor_error_temporary_desc
        SensorErrorState.REPLACE_SENSOR -> R.string.sensor_error_replace_desc
        SensorErrorState.RECEIVING_HISTORY -> R.string.sensor_error_receiving_history_desc
        SensorErrorState.NOT_READY -> R.string.sensor_error_not_ready_desc
        SensorErrorState.ENDED -> R.string.sensor_error_ended_desc
        SensorErrorState.NO_SIGNAL -> R.string.sensor_error_no_signal_desc
        SensorErrorState.NONE -> R.string.sensor_error_temporary_desc
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(stripBg)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(
                horizontal = horizontalPadding,
                vertical = if (isSecondaryOnly) 8.dp else 10.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        if (isSecondaryOnly) {
            Text(
                text = "${stringResource(R.string.sensor_secondary_label)}: ${stringResource(titleRes)}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        } else {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(titleRes),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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
private fun SensorWarmupBanner(
    sensor: SensorDetail,
    horizontalPadding: Dp,
    onClick: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = horizontalPadding, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.Timer,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = pluralStringResource(
                R.plurals.sensor_warmup_minutes_remaining,
                sensor.warmupRemainingMinutes,
                sensor.warmupRemainingMinutes
            ),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onTertiaryContainer
        )
    }
}

@Composable
private fun NoSensorHintBanner(onClick: (() -> Unit)?) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Nfc,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.home_no_sensor_cta),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
