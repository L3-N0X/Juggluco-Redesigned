package tk.glucodata.ui.components

import android.content.Intent
import android.provider.CalendarContract
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import tk.glucodata.R
import tk.glucodata.ui.data.SensorActivationState
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/**
 * Automatic bottom-sheet style overlay shown whenever an NFC scan or sensor
 * activation is underway — users never need to click through a setup wizard first.
 */
@Composable
fun NfcActivationOverlay(
    activationState: SensorActivationState,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (activationState == SensorActivationState.Idle) return

    val context = LocalContext.current
    var addToCalendar by remember(activationState) {
        mutableStateOf(activationState is SensorActivationState.Success && activationState.canAddToCalendar)
    }

    val isBusy = activationState is SensorActivationState.Waiting ||
        activationState is SensorActivationState.Reading ||
        activationState is SensorActivationState.Activating ||
        activationState is SensorActivationState.AwaitingSecondScan ||
        activationState is SensorActivationState.Verifying

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f)),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                val icon = when (activationState) {
                    is SensorActivationState.Success -> Icons.Default.CheckCircle
                    is SensorActivationState.Failure -> Icons.Default.ErrorOutline
                    SensorActivationState.Cancelled -> Icons.Default.Sensors
                    else -> Icons.Default.Nfc
                }
                val iconContainer = when (activationState) {
                    is SensorActivationState.Failure -> MaterialTheme.colorScheme.errorContainer
                    else -> MaterialTheme.colorScheme.primaryContainer
                }
                val iconTint = when (activationState) {
                    is SensorActivationState.Failure -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.primary
                }

                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .background(iconContainer, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(32.dp)
                    )
                }

                Text(
                    text = when (activationState) {
                        SensorActivationState.Idle -> ""
                        SensorActivationState.Waiting -> stringResource(R.string.sensor_activation_waiting_title)
                        SensorActivationState.Reading -> stringResource(R.string.sensor_activation_reading_title)
                        SensorActivationState.Activating -> stringResource(R.string.sensor_activation_activating_title)
                        SensorActivationState.AwaitingSecondScan -> stringResource(R.string.sensor_activation_second_scan_title)
                        SensorActivationState.Verifying -> stringResource(R.string.sensor_activation_verifying_title)
                        is SensorActivationState.Success -> stringResource(R.string.sensor_started_success)
                        is SensorActivationState.Failure -> stringResource(R.string.sensor_activation_failed_title)
                        SensorActivationState.Cancelled -> stringResource(R.string.sensor_activation_cancelled_title)
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                when (activationState) {
                    SensorActivationState.Waiting,
                    SensorActivationState.Reading,
                    SensorActivationState.Activating,
                    SensorActivationState.AwaitingSecondScan,
                    SensorActivationState.Verifying -> {
                        Text(
                            text = when (activationState) {
                                SensorActivationState.Waiting -> stringResource(R.string.sensor_activation_waiting_desc)
                                SensorActivationState.Reading -> stringResource(R.string.sensor_activation_reading_desc)
                                SensorActivationState.Activating -> stringResource(R.string.sensor_activation_activating_desc)
                                SensorActivationState.AwaitingSecondScan -> stringResource(R.string.sensor_activation_second_scan_desc)
                                else -> stringResource(R.string.sensor_activation_verifying_desc)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        CircularProgressIndicator(modifier = Modifier.size(30.dp))
                    }
                    is SensorActivationState.Success -> {
                        val activatedSensorName = activationState.sensorTypeName?.takeIf { it.isNotBlank() }
                            ?: activationState.sensorName
                        Text(
                            text = stringResource(
                                R.string.sensor_started_warmup_desc,
                                activatedSensorName,
                                activationState.warmupMinutes
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        if (activationState.canAddToCalendar) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CalendarMonth,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.addsensorenddate),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = formatSensorExpiry(activationState.endTime),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = addToCalendar,
                                        onCheckedChange = { addToCalendar = it }
                                    )
                                }
                            }
                        }
                    }
                    is SensorActivationState.Failure -> {
                        Text(
                            text = stringResource(R.string.sensor_activation_failed_retry_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                    SensorActivationState.Cancelled -> {
                        Text(
                            text = stringResource(R.string.sensor_activation_cancelled_retry_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                    SensorActivationState.Idle -> Unit
                }

                Spacer(modifier = Modifier.height(4.dp))

                when {
                    isBusy -> {
                        OutlinedButton(
                            onClick = onCancel,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text(stringResource(R.string.cancel))
                        }
                    }
                    activationState is SensorActivationState.Success -> {
                        Button(
                            onClick = {
                                if (addToCalendar && activationState.canAddToCalendar) {
                                    try {
                                        context.startActivity(
                                            Intent(Intent.ACTION_INSERT)
                                                .setData(CalendarContract.Events.CONTENT_URI)
                                                .putExtra(
                                                    CalendarContract.Events.TITLE,
                                                    context.getString(R.string.enddatesensor) + activationState.sensorName
                                                )
                                                .putExtra(
                                                    CalendarContract.Events.DESCRIPTION,
                                                    context.getString(R.string.sensor) + " " + activationState.sensorName + context.getString(R.string.endstime)
                                                )
                                                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, activationState.endTime)
                                                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, activationState.endTime + 1000L)
                                        )
                                    } catch (error: Throwable) {
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.sensor_expiry_calendar_failed, error.message ?: ""),
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                                onDismiss()
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Text(stringResource(R.string.dialog_done), fontWeight = FontWeight.SemiBold)
                        }
                    }
                    else -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onDismiss,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text(stringResource(R.string.closename))
                            }
                            Button(
                                onClick = onRetry,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text(stringResource(R.string.sensor_activation_retry), fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatSensorExpiry(endTime: Long): String {
    if (endTime <= 0L) return ""
    return DateFormat.getDateTimeInstance(
        DateFormat.MEDIUM,
        DateFormat.SHORT,
        Locale.getDefault()
    ).format(Date(endTime))
}
