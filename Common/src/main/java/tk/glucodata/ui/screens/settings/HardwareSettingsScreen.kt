package tk.glucodata.ui.screens.settings

import android.content.Intent
import android.nfc.NfcAdapter
import android.provider.Settings
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import tk.glucodata.R
import tk.glucodata.ui.data.GlucoseRepository

@Composable
fun HardwareSettingsScreen(
    repository: GlucoseRepository,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val hardwareConfig by repository.hardwareConfig.collectAsState()
    val nfcAdapter = remember(context) {
        try {
            NfcAdapter.getDefaultAdapter(context)
        } catch (_: Throwable) {
            null
        }
    }
    val nfcAvailable = nfcAdapter != null
    val nfcEnabled = nfcAdapter?.isEnabled == true

    val nfcActivation = stringResource(R.string.loc_nfc_activation)
    val nfcActivationDesc = stringResource(R.string.loc_nfc_activation_desc)
    val bleHeading = stringResource(R.string.loc_ble_heading)
    val bleDesc = stringResource(R.string.loc_ble_desc)

    SettingsDetailScaffold(
        title = stringResource(R.string.settings_group_hardware_title),
        onNavigateBack = onNavigateBack
    ) {
        // LIVE NFC HARDWARE STATUS & OPTIONS
        SettingsSection(title = stringResource(R.string.loc_nfc_scanner_options)) {
            SettingsActionRow(
                title = stringResource(R.string.settings_nfc_status_title),
                subtitle = stringResource(
                    when {
                        !nfcAvailable -> R.string.settings_nfc_status_unavailable
                        nfcEnabled -> R.string.settings_nfc_status_enabled
                        else -> R.string.settings_nfc_status_disabled
                    }
                ),
                icon = when {
                    nfcEnabled -> Icons.Default.CheckCircle
                    nfcAvailable -> Icons.Default.WarningAmber
                    else -> Icons.Default.Nfc
                },
                iconTint = when {
                    nfcEnabled -> MaterialTheme.colorScheme.primary
                    nfcAvailable -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                iconBackground = when {
                    nfcEnabled -> MaterialTheme.colorScheme.primaryContainer
                    nfcAvailable -> MaterialTheme.colorScheme.errorContainer
                    else -> MaterialTheme.colorScheme.surfaceContainerHighest
                },
                onClick = if (nfcAvailable && !nfcEnabled) {
                    {
                        try {
                            context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS))
                        } catch (_: Throwable) {}
                    }
                } else null
            )

            SettingsSwitchRow(
                title = stringResource(R.string.settings_nfc_sound),
                subtitle = stringResource(R.string.settings_nfc_sound_desc),
                icon = Icons.Default.Nfc,
                checked = hardwareConfig.nfcSound,
                onCheckedChange = { enabled ->
                    repository.setNfcSound(enabled)
                }
            )

            SettingsSwitchRow(
                title = stringResource(R.string.settings_nfc_launch),
                subtitle = stringResource(R.string.settings_nfc_launch_desc),
                icon = Icons.Default.TouchApp,
                checked = hardwareConfig.globalScanStartsApp,
                onCheckedChange = { enabled ->
                    repository.setNfcLaunchEnabled(enabled)
                }
            )
        }

        // HARDWARE PROTOCOLS & TIPS (COMMENT)
        SettingsInfoCard(icon = Icons.Default.Info) {
            Text(
                text = stringResource(R.string.loc_hardware_protocols),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)) {
                        append(nfcActivation.trimEnd())
                    }
                    append(" ")
                    append(nfcActivationDesc.trimStart())
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 20.sp
            )

            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)) {
                        append(bleHeading.trimEnd())
                    }
                    append(" ")
                    append(bleDesc.trimStart())
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 20.sp
            )

            Text(
                text = stringResource(R.string.loc_nfc_troubleshoot),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                lineHeight = 18.sp
            )
        }
    }
}
