package tk.glucodata.ui.screens.settings

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tk.glucodata.R
import tk.glucodata.ui.data.GlucoseRepository
import tk.glucodata.ui.model.GlucoseRange
import tk.glucodata.ui.model.GlucoseUnit
import tk.glucodata.ui.model.RangeLevel
import tk.glucodata.ui.theme.LocalClinicalColors
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlucoseTargetsSettingsScreen(
    repository: GlucoseRepository,
    onNavigateBack: () -> Unit
) {
    val unit by repository.unit.collectAsState()
    val range by repository.range.collectAsState()
    val clinicalColors = LocalClinicalColors.current

    // Local mirror so the thumb tracks the finger; the repository is only written on release.
    var pendingVeryLow by remember(range) { mutableFloatStateOf(range.veryLowMgDl) }
    var pendingLow by remember(range) { mutableFloatStateOf(range.lowMgDl) }
    var pendingHigh by remember(range) { mutableFloatStateOf(range.highMgDl) }
    var pendingVeryHigh by remember(range) { mutableFloatStateOf(range.veryHighMgDl) }

    // Each slider's window is set by its neighbours, so the bounds are derived from the range the
    // other three currently propose. Normalizing the proposal keeps the windows meaningful even in
    // the one frame between a drag and the write that resolves it.
    val preview = remember(pendingVeryLow, pendingLow, pendingHigh, pendingVeryHigh) {
        GlucoseRange(
            veryLowMgDl = pendingVeryLow,
            lowMgDl = pendingLow,
            highMgDl = pendingHigh,
            veryHighMgDl = pendingVeryHigh
        ).normalized()
    }
    val bounds = remember(preview) { RangeLevel.entries.associateWith { preview.sliderBoundsFor(it) } }

    fun commit(level: RangeLevel, value: Float) {
        val next = preview.withLevel(level, value)
        pendingVeryLow = next.veryLowMgDl
        pendingLow = next.lowMgDl
        pendingHigh = next.highMgDl
        pendingVeryHigh = next.veryHighMgDl
        repository.setGlucoseRange(next)
    }

    SettingsDetailScaffold(
        title = stringResource(R.string.settings_card_target_range),
        onNavigateBack = onNavigateBack
    ) {
        // ONE-TAP UNIT SELECTION
        SettingsSection(title = stringResource(R.string.loc_common_unit)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = unit == GlucoseUnit.MG_DL,
                        onClick = { repository.setUnit(GlucoseUnit.MG_DL) },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        label = { Text(stringResource(R.string.mgdL), maxLines = 1) }
                    )
                    SegmentedButton(
                        selected = unit == GlucoseUnit.MMOL_L,
                        onClick = { repository.setUnit(GlucoseUnit.MMOL_L) },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        label = { Text(stringResource(R.string.mmolL), maxLines = 1) }
                    )
                }
            }
        }

        // LIVE 5-ZONE PREVIEW + THE FOUR CUT POINTS
        SettingsSection(title = stringResource(R.string.loc_target_range)) {
            LiveZonePreviewBar(
                preview = preview,
                unit = unit
            )

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            )

            RangeSlider(
                label = stringResource(R.string.target_slider_very_low),
                description = stringResource(
                    R.string.loc_range_desc,
                    stringResource(R.string.tir_range_less_than, unit.format(preview.veryLowMgDl))
                ),
                value = pendingVeryLow,
                bounds = bounds.getValue(RangeLevel.VERY_LOW),
                defaultValue = GlucoseRange.DEFAULT_VERY_LOW,
                unit = unit,
                accent = clinicalColors.veryLow,
                onValueChange = { pendingVeryLow = it },
                onValueChangeFinished = { commit(RangeLevel.VERY_LOW, pendingVeryLow) },
                onReset = { commit(RangeLevel.VERY_LOW, GlucoseRange.DEFAULT_VERY_LOW) }
            )

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            )

            RangeSlider(
                label = stringResource(R.string.target_slider_low),
                description = stringResource(R.string.target_slider_low_desc, unit.format(preview.lowMgDl)),
                value = pendingLow,
                bounds = bounds.getValue(RangeLevel.LOW),
                defaultValue = GlucoseRange.DEFAULT_LOW,
                unit = unit,
                accent = clinicalColors.low,
                onValueChange = { pendingLow = it },
                onValueChangeFinished = { commit(RangeLevel.LOW, pendingLow) },
                onReset = { commit(RangeLevel.LOW, GlucoseRange.DEFAULT_LOW) }
            )

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            )

            RangeSlider(
                label = stringResource(R.string.target_slider_high),
                description = stringResource(R.string.target_slider_high_desc, unit.format(preview.highMgDl)),
                value = pendingHigh,
                bounds = bounds.getValue(RangeLevel.HIGH),
                defaultValue = GlucoseRange.DEFAULT_HIGH,
                unit = unit,
                accent = clinicalColors.high,
                onValueChange = { pendingHigh = it },
                onValueChangeFinished = { commit(RangeLevel.HIGH, pendingHigh) },
                onReset = { commit(RangeLevel.HIGH, GlucoseRange.DEFAULT_HIGH) }
            )

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            )

            RangeSlider(
                label = stringResource(R.string.target_slider_very_high),
                description = stringResource(
                    R.string.loc_range_desc,
                    stringResource(R.string.tir_range_greater_than, unit.format(preview.veryHighMgDl))
                ),
                value = pendingVeryHigh,
                bounds = bounds.getValue(RangeLevel.VERY_HIGH),
                defaultValue = GlucoseRange.DEFAULT_VERY_HIGH,
                unit = unit,
                accent = clinicalColors.veryHigh,
                onValueChange = { pendingVeryHigh = it },
                onValueChangeFinished = { commit(RangeLevel.VERY_HIGH, pendingVeryHigh) },
                onReset = { commit(RangeLevel.VERY_HIGH, GlucoseRange.DEFAULT_VERY_HIGH) }
            )
        }

        // CLINICAL GUIDANCE
        SettingsInfoCard(
            text = stringResource(
                R.string.target_range_consensus,
                unit.format(GlucoseRange.DEFAULT_LOW),
                unit.format(GlucoseRange.DEFAULT_HIGH),
                stringResource(unit.labelRes)
            ),
            icon = Icons.Default.Info
        )
    }
}

@Composable
private fun LiveZonePreviewBar(
    preview: GlucoseRange,
    unit: GlucoseUnit
) {
    val clinicalColors = LocalClinicalColors.current
    val floor = 40f
    val ceiling = maxOf(300f, preview.veryHighMgDl + 50f)
    val wVeryLow = (preview.veryLowMgDl - floor).coerceAtLeast(10f)
    val wLow = (preview.lowMgDl - preview.veryLowMgDl).coerceAtLeast(10f)
    val wInRange = (preview.highMgDl - preview.lowMgDl).coerceAtLeast(20f)
    val wHigh = (preview.veryHighMgDl - preview.highMgDl).coerceAtLeast(10f)
    val wVeryHigh = (ceiling - preview.veryHighMgDl).coerceAtLeast(15f)
    val total = wVeryLow + wLow + wInRange + wHigh + wVeryHigh

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.settings_targets_preview_title),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "${unit.format(preview.lowMgDl)} - ${unit.format(preview.highMgDl)} ${stringResource(unit.labelRes)}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = clinicalColors.inRange
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Box(Modifier.weight(wVeryLow / total).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(clinicalColors.veryLow))
            Box(Modifier.weight(wLow / total).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(clinicalColors.low))
            Box(Modifier.weight(wInRange / total).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(clinicalColors.inRange))
            Box(Modifier.weight(wHigh / total).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(clinicalColors.high))
            Box(Modifier.weight(wVeryHigh / total).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(clinicalColors.veryHigh))
        }

        // Position each cut-point label directly beneath its exact proportional bar edge
        val density = LocalDensity.current
        val ticks = listOf(
            Triple(wVeryLow / total, unit.format(preview.veryLowMgDl), clinicalColors.veryLow to false),
            Triple((wVeryLow + wLow) / total, unit.format(preview.lowMgDl), clinicalColors.inRange to true),
            Triple((wVeryLow + wLow + wInRange) / total, unit.format(preview.highMgDl), clinicalColors.inRange to true),
            Triple((wVeryLow + wLow + wInRange + wHigh) / total, unit.format(preview.veryHighMgDl), clinicalColors.veryHigh to false)
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(16.dp)
        ) {
            val textSizePx = with(density) { 11.sp.toPx() }
            val minGap = with(density) { 6.dp.toPx() }
            val paint = Paint().apply {
                isAntiAlias = true
                textSize = textSizePx
                textAlign = Paint.Align.CENTER
            }
            var prevRight = -Float.MAX_VALUE
            val baseline = textSizePx + with(density) { 1.dp.toPx() }
            ticks.forEach { (fraction, label, style) ->
                val (color, bold) = style
                paint.color = color.toArgb()
                paint.isFakeBoldText = bold
                val half = paint.measureText(label) / 2f
                val idealX = (fraction * size.width).coerceIn(half, size.width - half)
                val x = if (idealX - half < prevRight + minGap) {
                    (prevRight + minGap + half).coerceAtMost(size.width - half)
                } else {
                    idealX
                }
                prevRight = x + half
                drawContext.canvas.nativeCanvas.drawText(label, x, baseline, paint)
            }
        }
    }
}

/**
 * One band edge: its name, the slice of values it owns, a slider tinted with that band's colour and
 * a way back to the consensus value. The value sits in the thumb, so there is no separate readout
 * and no pill next to the title.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RangeSlider(
    label: String,
    description: String,
    value: Float,
    bounds: ClosedFloatingPointRange<Float>,
    defaultValue: Float,
    unit: GlucoseUnit,
    accent: Color,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    onReset: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (abs(value - defaultValue) > 0.5f) {
                Text(
                    text = stringResource(R.string.loc_reset),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(start = 12.dp)
                        .clickable(onClick = onReset)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Slider(
            value = value.coerceIn(bounds.start, bounds.endInclusive),
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = bounds,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
            ),
            modifier = Modifier.fillMaxWidth(),
            thumb = {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accent,
                    shadowElevation = 2.dp
                ) {
                    Text(
                        text = unit.format(value),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        )
    }
}
