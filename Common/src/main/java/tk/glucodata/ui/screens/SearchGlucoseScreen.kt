package tk.glucodata.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import tk.glucodata.R
import tk.glucodata.ui.components.shortDisplayName
import tk.glucodata.ui.model.GlucoseRange
import tk.glucodata.ui.model.GlucoseUnit
import tk.glucodata.ui.model.LabelConfig
import tk.glucodata.ui.model.LogType
import tk.glucodata.ui.screens.settings.SettingsDetailScaffold

@Composable
fun SearchGlucoseScreen(
    unit: GlucoseUnit,
    range: GlucoseRange,
    labels: LabelConfig,
    onNavigateBack: () -> Unit,
    onExecuteSearch: (under: Float, above: Float, label: Int, keyword: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var underText by remember { mutableStateOf("") }
    var aboveText by remember { mutableStateOf("") }
    var keywordText by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableIntStateOf(-1) }

    val defaultLow = unit.format(range.lowMgDl)
    val defaultHigh = unit.format(range.highMgDl)

    fun triggerSearch() {
        val rawUnder = underText.replace(',', '.').toFloatOrNull() ?: 0f
        val rawAbove = aboveText.replace(',', '.').toFloatOrNull() ?: 0f
        val under = if (unit == GlucoseUnit.MMOL_L && rawUnder > 0f) GlucoseUnit.MMOL_L.toMgDl(rawUnder) else rawUnder
        val above = if (unit == GlucoseUnit.MMOL_L && rawAbove > 0f) GlucoseUnit.MMOL_L.toMgDl(rawAbove) else rawAbove
        onExecuteSearch(under, above, selectedCategory, keywordText.trim())
    }

    SettingsDetailScaffold(
        title = stringResource(R.string.search),
        onNavigateBack = onNavigateBack,
        modifier = modifier
    ) {
        Text(
            text = stringResource(R.string.search_dialog_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Glucose range thresholds directly on background
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.home_range_low_high),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = underText,
                    onValueChange = { underText = it },
                    label = { Text(stringResource(R.string.below)) },
                    suffix = {
                        Text(
                            text = stringResource(unit.labelRes),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    placeholder = { Text(defaultLow) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next
                    ),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                )

                OutlinedTextField(
                    value = aboveText,
                    onValueChange = { aboveText = it },
                    label = { Text(stringResource(R.string.above)) },
                    suffix = {
                        Text(
                            text = stringResource(unit.labelRes),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    placeholder = { Text(defaultHigh) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next
                    ),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = underText == defaultLow,
                    onClick = {
                        underText = if (underText == defaultLow) "" else defaultLow
                        if (underText.isNotEmpty()) aboveText = ""
                    },
                    label = { Text(stringResource(R.string.lows_below, defaultLow)) }
                )
                FilterChip(
                    selected = aboveText == defaultHigh,
                    onClick = {
                        aboveText = if (aboveText == defaultHigh) "" else defaultHigh
                        if (aboveText.isNotEmpty()) underText = ""
                    },
                    label = { Text(stringResource(R.string.highs_above, defaultHigh)) }
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

        // Event category and keyword directly on background
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.event_category),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == -1,
                    onClick = { selectedCategory = -1 },
                    label = { Text(stringResource(R.string.log_all)) }
                )
                FilterChip(
                    selected = selectedCategory == 0,
                    onClick = { selectedCategory = 0 },
                    label = { Text(labels.shortDisplayName(LogType.RAPID_INSULIN)) }
                )
                FilterChip(
                    selected = selectedCategory == 1,
                    onClick = { selectedCategory = 1 },
                    label = { Text(labels.shortDisplayName(LogType.CARBS)) }
                )
                FilterChip(
                    selected = selectedCategory == 2,
                    onClick = { selectedCategory = 2 },
                    label = { Text(labels.shortDisplayName(LogType.BASAL_INSULIN)) }
                )
                FilterChip(
                    selected = selectedCategory == 3,
                    onClick = { selectedCategory = 3 },
                    label = { Text(labels.shortDisplayName(LogType.BLOOD_GLUCOSE, R.string.log_short_bg)) }
                )
            }

            OutlinedTextField(
                value = keywordText,
                onValueChange = { keywordText = it },
                label = { Text(stringResource(R.string.search_notes_food)) },
                placeholder = { Text(stringResource(R.string.search_food_examples)) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { triggerSearch() }),
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        Button(
            onClick = { triggerSearch() },
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.search),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
