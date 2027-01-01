package tk.glucodata.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import tk.glucodata.R
import tk.glucodata.ui.data.GlucoseRepository
import tk.glucodata.ui.model.GlucoseUnit
import tk.glucodata.ui.model.TrendArrow
import tk.glucodata.ui.screens.settings.SettingsDetailScaffold
import tk.glucodata.ui.screens.settings.SettingsInfoCard
import tk.glucodata.ui.screens.settings.SettingsSection
import tk.glucodata.ui.screens.settings.SettingsSwitchRow

@Composable
fun SensorCalibrationScreen(
    repository: GlucoseRepository,
    sensorPtr: Long = 0L,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val unit by repository.unit.collectAsState()
    val displayConfig by repository.displayConfig.collectAsState()
    val currentReading by repository.currentReading.collectAsState()
    val sensorDetails by repository.sensorDetails.collectAsState()
    val context = LocalContext.current

    val bloodLabelConfigured = displayConfig.bloodLabelIndex >= 0
    var bloodGlucoseText by remember { mutableStateOf("") }

    val targetSensor = remember(sensorDetails, sensorPtr) {
        if (sensorPtr != 0L) sensorDetails.firstOrNull { it.sensorPtr == sensorPtr }
        else sensorDetails.firstOrNull()
    }
    val sensorHasError = targetSensor?.hasError == true
    val trend = currentReading?.let { TrendArrow.fromRate(it.rate) } ?: TrendArrow.UNKNOWN
    val trendRapid = trend == TrendArrow.RISING ||
        trend == TrendArrow.RAPIDLY_RISING ||
        trend == TrendArrow.FALLING ||
        trend == TrendArrow.RAPIDLY_FALLING

    fun submitReference() {
        val raw = bloodGlucoseText.replace(',', '.').toFloatOrNull() ?: return
        if (raw <= 0f) return
        val mgdl = if (unit == GlucoseUnit.MMOL_L) GlucoseUnit.MMOL_L.toMgDl(raw) else raw
        if (repository.addCalibrationReference(mgdl, context.getString(R.string.calibration_reference_input))) {
            Toast.makeText(
                context,
                context.getString(
                    R.string.sensor_calibration_reference_saved,
                    unit.format(mgdl),
                    context.getString(unit.labelRes)
                ),
                Toast.LENGTH_SHORT
            ).show()
            bloodGlucoseText = ""
            if (!displayConfig.calibrationEnabled) {
                repository.setCalibrationEnabled(true)
                repository.markCalibrationPromptShown()
            }
            onNavigateBack()
        } else {
            Toast.makeText(context, R.string.savefailed, Toast.LENGTH_SHORT).show()
        }
    }

    SettingsDetailScaffold(
        title = stringResource(R.string.calibration_title),
        onNavigateBack = onNavigateBack,
        modifier = modifier
    ) {
        if (sensorHasError) {
            CalibrationWarningBanner(
                text = stringResource(R.string.calibration_warning_sensor_error),
                isError = true
            )
        } else if (trendRapid) {
            CalibrationWarningBanner(
                text = stringResource(R.string.calibration_warning_trend),
                isError = false
            )
        } else {
            SettingsInfoCard(text = stringResource(R.string.calibration_guidance))
        }

        SettingsSection {
            SettingsSwitchRow(
                title = stringResource(R.string.calibration_title),
                subtitle = stringResource(R.string.calibration_enable_desc),
                icon = Icons.Default.Tune,
                checked = displayConfig.calibrationEnabled,
                onCheckedChange = { repository.setCalibrationEnabled(it) }
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

        // Open reference input section directly on background (no unnecessary grey card)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.calibration_new_ref),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = stringResource(R.string.calibration_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!bloodLabelConfigured) {
                Text(
                    text = stringResource(R.string.specifyblood),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.error
                )
            }

            OutlinedTextField(
                value = bloodGlucoseText,
                onValueChange = { input ->
                    if (input.isEmpty() || input.matches(Regex("^\\d*([.,]\\d*)?$"))) {
                        bloodGlucoseText = input
                    }
                },
                enabled = bloodLabelConfigured,
                label = {
                    Text(
                        stringResource(
                            R.string.log_value_blood_glucose,
                            stringResource(unit.labelRes)
                        )
                    )
                },
                suffix = {
                    Text(
                        text = stringResource(unit.labelRes),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { submitReference() }),
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            val validValue = bloodGlucoseText.replace(',', '.').toFloatOrNull()?.let { it > 0f } == true
            Button(
                onClick = { submitReference() },
                enabled = bloodLabelConfigured && validValue,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.save),
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun CalibrationWarningBanner(
    text: String,
    isError: Boolean
) {
    val clinical = tk.glucodata.ui.theme.LocalClinicalColors.current
    val container = if (isError) MaterialTheme.colorScheme.errorContainer else clinical.lowContainer
    val content = if (isError) MaterialTheme.colorScheme.onErrorContainer else clinical.onLowContainer

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = container,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.WarningAmber,
                contentDescription = null,
                tint = content,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(20.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = content
            )
        }
    }
}
