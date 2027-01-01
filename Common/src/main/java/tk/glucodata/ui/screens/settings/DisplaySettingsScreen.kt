package tk.glucodata.ui.screens.settings

import android.app.Activity
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShortText
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import tk.glucodata.Applic
import tk.glucodata.R
import tk.glucodata.ui.components.AdaptiveSegmentedRow
import tk.glucodata.ui.data.GlucoseRepository
import tk.glucodata.ui.model.DeltaCalculation
import tk.glucodata.ui.theme.AppThemePreferences

@Composable
fun DisplaySettingsScreen(
    repository: GlucoseRepository,
    darkThemeOverride: Boolean? = null,
    onDarkThemeChanged: (Boolean?) -> Unit = {},
    onOpenFloatingWidgetConfig: () -> Unit = {},
    onOpenCalibrationConfig: () -> Unit = {},
    onOpenLanguage: () -> Unit = {},
    onNavigateBack: () -> Unit
) {
    val displayConfig by repository.displayConfig.collectAsState()
    val customColorArgb by AppThemePreferences.customColorArgb.collectAsState()
    val customColor = customColorArgb?.let { Color(it) }
    val context = LocalContext.current
    var showColorPicker by remember { mutableStateOf(false) }
    val currentLanguageCode = AppLanguageManager.getCurrentLanguageCode()

    SettingsDetailScaffold(
        title = stringResource(R.string.settings_group_display_title),
        onNavigateBack = onNavigateBack
    ) {
        // THEME PREFERENCE & LANGUAGE
        SettingsSection(title = stringResource(R.string.loc_appearance)) {
            SettingsSegmentedRow(
                title = stringResource(R.string.settings_theme_pref),
                subtitle = stringResource(R.string.settings_theme_pref_desc),
                icon = Icons.Default.Palette
            ) {
                AdaptiveSegmentedRow(
                    options = listOf(null, false, true),
                    selected = darkThemeOverride,
                    onSelect = onDarkThemeChanged,
                    label = {
                        stringResource(
                            when (it) {
                                null -> R.string.settings_theme_system
                                false -> R.string.settings_theme_light
                                true -> R.string.settings_theme_dark
                            }
                        )
                    },
                    icon = {
                        when (it) {
                            null -> Icons.Default.BrightnessAuto
                            false -> Icons.Default.LightMode
                            true -> Icons.Default.DarkMode
                        }
                    },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            SettingsActionRow(
                title = stringResource(R.string.settings_custom_color),
                subtitle = stringResource(
                    if (customColor == null) {
                        R.string.settings_custom_color_system
                    } else {
                        R.string.settings_custom_color_custom
                    }
                ),
                icon = Icons.Default.Palette,
                onClick = { showColorPicker = true },
                trailingContent = {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .background(
                                brush = if (customColor == null) {
                                    Brush.linearGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.primary,
                                            MaterialTheme.colorScheme.secondary,
                                            MaterialTheme.colorScheme.tertiary
                                        )
                                    )
                                } else {
                                    SolidColor(customColor)
                                },
                                shape = CircleShape
                            )
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    )
                }
            )

            SettingsNavRow(
                title = stringResource(R.string.languagename),
                subtitle = AppLanguageManager.getLanguageDisplayName(currentLanguageCode, context),
                icon = Icons.Default.Language,
                onClick = onOpenLanguage
            )
        }

        if (showColorPicker) {
            ColorPickerDialog(
                initialColorArgb = customColorArgb,
                onColorSelected = { colorArgb ->
                    AppThemePreferences.setCustomColor(colorArgb)
                    showColorPicker = false
                },
                onUseSystemColors = {
                    AppThemePreferences.useSystemColors()
                    showColorPicker = false
                },
                onDismiss = { showColorPicker = false }
            )
        }

        // SYSTEM UI & LAYOUT
        SettingsSection(title = stringResource(R.string.loc_system_ui_curve)) {
            SettingsSwitchRow(
                title = stringResource(R.string.settings_fullscreen),
                subtitle = stringResource(R.string.settings_fullscreen_desc),
                icon = Icons.Default.Fullscreen,
                checked = displayConfig.systemUiFullscreen,
                onCheckedChange = {
                    repository.setSystemUiFullscreen(it, context as? Activity)
                }
            )

            SettingsSwitchRow(
                title = stringResource(R.string.minimalist_units),
                subtitle = stringResource(R.string.minimalist_units_desc),
                icon = Icons.AutoMirrored.Filled.ShortText,
                checked = displayConfig.minimalistUnits,
                onCheckedChange = { repository.setMinimalistUnits(it) }
            )

            SettingsSegmentedRow(
                title = stringResource(R.string.settings_delta_calculation),
                subtitle = stringResource(R.string.settings_delta_calculation_desc),
                icon = Icons.AutoMirrored.Filled.TrendingUp
            ) {
                AdaptiveSegmentedRow(
                    options = listOf(DeltaCalculation.ONE_MINUTE, DeltaCalculation.FIVE_MINUTES),
                    selected = displayConfig.deltaCalculation,
                    onSelect = { repository.setDeltaCalculation(it) },
                    label = {
                        stringResource(
                            if (it == DeltaCalculation.ONE_MINUTE) R.string.settings_delta_1min else R.string.settings_delta_5min
                        )
                    },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }

        // ADVANCED TOOLS
        SettingsSection(title = stringResource(R.string.loc_advanced_tools)) {
            if (!Applic.isWearable) {
                SettingsNavRow(
                    title = stringResource(R.string.widget_settings_title),
                    subtitle = stringResource(R.string.widget_settings_desc),
                    icon = Icons.Default.Widgets,
                    onClick = {
                        // Lives in the mobile source set, so it is started by name.
                        context.startActivity(Intent().setClassName(context, "tk.glucodata.widgets.WidgetConfigActivity"))
                    }
                )
            }
            SettingsNavRow(
                title = stringResource(R.string.settings_floating_widget),
                subtitle = stringResource(R.string.settings_floating_widget_desc),
                icon = Icons.Default.Layers,
                checked = displayConfig.floatingGlucose,
                onCheckedChange = {
                    if (context is Activity) {
                        repository.setFloatingGlucose(it, context)
                    }
                },
                onClick = onOpenFloatingWidgetConfig
            )

            SettingsNavRow(
                title = stringResource(R.string.calibration_title),
                subtitle = stringResource(R.string.calibration_enable_desc),
                icon = Icons.Default.Tune,
                checked = displayConfig.calibrationEnabled,
                onCheckedChange = { repository.setCalibrationEnabled(it) },
                onClick = onOpenCalibrationConfig
            )
        }
    }
}
