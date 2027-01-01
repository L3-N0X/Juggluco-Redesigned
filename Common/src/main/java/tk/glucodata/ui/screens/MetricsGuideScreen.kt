package tk.glucodata.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tk.glucodata.R
import tk.glucodata.ui.screens.settings.SettingsDetailScaffold

/**
 * Dedicated full-screen guide explaining TIR, AGP, GMI, CV, Active Time, Data Sources,
 * Calibration, and Exchanges. Replaces the previous text-heavy AlertDialogs and Help sheet.
 */
@Composable
fun MetricsGuideScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    SettingsDetailScaffold(
        title = stringResource(R.string.metrics_guide_title),
        onNavigateBack = onNavigateBack,
        modifier = modifier
    ) {
        val entries = listOf(
            R.string.help_tir_title to R.string.help_tir_desc,
            R.string.help_agp_title to R.string.help_agp_desc,
            R.string.help_gmi_title to R.string.help_gmi_desc,
            R.string.help_cv_title to R.string.help_cv_desc,
            R.string.help_avg_title to R.string.help_avg_desc,
            R.string.help_active_title to R.string.help_active_desc,
            R.string.help_data_sources_title to R.string.help_data_sources_desc,
            R.string.help_calibration_title to R.string.help_calibration_desc,
            R.string.help_exchanges_title to R.string.help_exchanges_desc
        )

        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            entries.forEachIndexed { index, (titleRes, descRes) ->
                if (index > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                }
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    Text(
                        text = stringResource(titleRes),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(descRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 21.sp
                    )
                }
            }
        }
    }
}
