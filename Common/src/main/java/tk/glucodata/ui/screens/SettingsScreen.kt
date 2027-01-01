package tk.glucodata.ui.screens

import android.content.Intent
import android.nfc.NfcAdapter
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import tk.glucodata.Applic
import tk.glucodata.BuildConfig
import tk.glucodata.R
import tk.glucodata.ui.data.GlucoseRepository
import tk.glucodata.ui.model.DeltaCalculation
import tk.glucodata.ui.screens.settings.AboutSettingsScreen
import tk.glucodata.ui.screens.settings.AlarmsSettingsScreen
import tk.glucodata.ui.screens.settings.BroadcastsSettingsScreen
import tk.glucodata.ui.screens.settings.CalibrationSettingsScreen
import tk.glucodata.ui.screens.settings.DataSettingsScreen
import tk.glucodata.ui.screens.settings.DisplaySettingsScreen
import tk.glucodata.ui.screens.settings.FloatingWidgetSettingsScreen
import tk.glucodata.ui.screens.settings.GarminConfigScreen
import tk.glucodata.ui.screens.settings.GarminShortcutsScreen
import tk.glucodata.ui.screens.settings.GarminStatusScreen
import tk.glucodata.ui.screens.settings.GlucoseTargetsSettingsScreen
import tk.glucodata.ui.screens.settings.HardwareSettingsScreen
import tk.glucodata.ui.screens.settings.IngredientsSettingsScreen
import tk.glucodata.ui.screens.settings.InsulinOnboardSettingsScreen
import tk.glucodata.ui.screens.settings.LanguageSettingsScreen
import tk.glucodata.ui.screens.settings.LibreViewSettingsScreen
import tk.glucodata.ui.screens.settings.LibreViewTreatmentsScreen
import tk.glucodata.ui.screens.settings.LogbookSettingsScreen
import tk.glucodata.ui.screens.settings.MetersSettingsScreen
import tk.glucodata.ui.screens.settings.MirrorConnectionEditScreen
import tk.glucodata.ui.screens.settings.MirrorSettingsScreen
import tk.glucodata.ui.screens.settings.SettingsActionRow
import tk.glucodata.ui.screens.settings.SettingsDestination
import tk.glucodata.ui.screens.settings.SettingsNavRow
import tk.glucodata.ui.screens.settings.SettingsSection
import tk.glucodata.ui.screens.settings.TurnServerSettingsScreen
import tk.glucodata.ui.screens.settings.UploaderSettingsScreen
import tk.glucodata.ui.screens.settings.VoiceSettingsScreen
import tk.glucodata.ui.screens.settings.WatchSettingsScreen
import tk.glucodata.ui.screens.settings.WebServerSettingsScreen

private data class SettingsEntryItem(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val keywords: String = "",
    val isAction: Boolean = false,
    val checked: Boolean? = null,
    val onCheckedChange: ((Boolean) -> Unit)? = null,
    val onClick: () -> Unit
)

@Composable
fun SettingsScreen(
    repository: GlucoseRepository,
    isDarkTheme: Boolean = false,
    darkThemeOverride: Boolean? = null,
    onDarkThemeChanged: (Boolean?) -> Unit = {},
    onOpenLegacyView: () -> Unit = {},
    onExportData: () -> Unit = {},
    currentDestination: SettingsDestination? = null,
    onNavigateToDestination: (SettingsDestination?) -> Unit = {},
    onSelectMirrorIndex: (Int) -> Unit = {},
    selectedMirrorIndex: Int = -1,
    onSelectGarminPeerId: (Long) -> Unit = {},
    selectedGarminPeerId: Long = -1L,
    scrollState: ScrollState = rememberScrollState(),
    modifier: Modifier = Modifier
) {
    var internalDestination by rememberSaveable { mutableStateOf<SettingsDestination?>(null) }
    var internalMirrorIndex by rememberSaveable { mutableStateOf(-1) }
    var internalGarminPeerId by rememberSaveable { mutableStateOf(-1L) }

    LaunchedEffect(currentDestination) {
        if (currentDestination == null) {
            internalDestination = null
        }
    }

    val activeDestination = currentDestination ?: internalDestination
    val activeMirrorIndex = if (selectedMirrorIndex != -1) selectedMirrorIndex else internalMirrorIndex
    val activeGarminPeerId =
        if (selectedGarminPeerId != -1L) selectedGarminPeerId else internalGarminPeerId

    val handleNavigate: (SettingsDestination?) -> Unit = { dest ->
        internalDestination = dest
        onNavigateToDestination(dest)
    }

    val handleMirrorSelect: (Int) -> Unit = { idx ->
        internalMirrorIndex = idx
        onSelectMirrorIndex(idx)
    }

    val handleGarminPeerSelect: (Long) -> Unit = { id ->
        internalGarminPeerId = id
        onSelectGarminPeerId(id)
    }

    if (activeDestination != null) {
        when (activeDestination) {
            SettingsDestination.GLUCOSE_TARGETS -> GlucoseTargetsSettingsScreen(
                repository = repository,
                onNavigateBack = { handleNavigate(null) }
            )
            SettingsDestination.ALARMS -> AlarmsSettingsScreen(
                repository = repository,
                onNavigateBack = { handleNavigate(null) }
            )
            SettingsDestination.DISPLAY -> DisplaySettingsScreen(
                repository = repository,
                darkThemeOverride = darkThemeOverride,
                onDarkThemeChanged = onDarkThemeChanged,
                onOpenFloatingWidgetConfig = { handleNavigate(SettingsDestination.FLOATING_WIDGET) },
                onOpenCalibrationConfig = { handleNavigate(SettingsDestination.CALIBRATION) },
                onOpenLanguage = { handleNavigate(SettingsDestination.LANGUAGE) },
                onNavigateBack = { handleNavigate(null) }
            )
            SettingsDestination.LANGUAGE -> LanguageSettingsScreen(
                onNavigateBack = { handleNavigate(SettingsDestination.DISPLAY) }
            )
            SettingsDestination.FLOATING_WIDGET -> FloatingWidgetSettingsScreen(
                repository = repository,
                onNavigateBack = { handleNavigate(SettingsDestination.DISPLAY) }
            )
            SettingsDestination.CALIBRATION -> CalibrationSettingsScreen(
                repository = repository,
                onNavigateBack = { handleNavigate(SettingsDestination.DISPLAY) }
            )
            SettingsDestination.VOICE -> VoiceSettingsScreen(
                repository = repository,
                onNavigateBack = { handleNavigate(null) }
            )
            SettingsDestination.WATCH -> WatchSettingsScreen(
                repository = repository,
                onNavigateBack = { handleNavigate(null) },
                onOpenMirrorConfig = { handleNavigate(SettingsDestination.MIRROR) },
                onOpenGarminStatus = {
                    handleGarminPeerSelect(-1L)
                    handleNavigate(SettingsDestination.GARMIN_STATUS)
                }
            )
            SettingsDestination.BROADCASTS -> BroadcastsSettingsScreen(
                repository = repository,
                onOpenWebServerConfig = { handleNavigate(SettingsDestination.WEB_SERVER) },
                onOpenLibreViewConfig = { handleNavigate(SettingsDestination.LIBRE_VIEW) },
                onOpenUploaderConfig = { handleNavigate(SettingsDestination.UPLOADER) },
                onNavigateBack = { handleNavigate(null) }
            )
            SettingsDestination.MIRROR -> MirrorSettingsScreen(
                repository = repository,
                onOpenConnectionEdit = { idx ->
                    handleMirrorSelect(idx)
                    handleNavigate(SettingsDestination.MIRROR_CONNECTION_EDIT)
                },
                onOpenTurnServerConfig = { handleNavigate(SettingsDestination.TURN_SERVER) },
                onNavigateBack = { handleNavigate(null) }
            )
            SettingsDestination.HARDWARE -> HardwareSettingsScreen(
                repository = repository,
                onNavigateBack = { handleNavigate(null) }
            )
            SettingsDestination.DATA -> DataSettingsScreen(
                repository = repository,
                onExportData = onExportData,
                onNavigateBack = { handleNavigate(null) }
            )
            SettingsDestination.ABOUT -> AboutSettingsScreen(
                repository = repository,
                onNavigateBack = { handleNavigate(null) }
            )
            SettingsDestination.WEB_SERVER -> WebServerSettingsScreen(
                repository = repository,
                onNavigateBack = { handleNavigate(SettingsDestination.BROADCASTS) }
            )
            SettingsDestination.LIBRE_VIEW -> LibreViewSettingsScreen(
                repository = repository,
                onOpenTreatments = { handleNavigate(SettingsDestination.LIBRE_VIEW_TREATMENTS) },
                onNavigateBack = { handleNavigate(SettingsDestination.BROADCASTS) }
            )
            SettingsDestination.UPLOADER -> UploaderSettingsScreen(
                repository = repository,
                onNavigateBack = { handleNavigate(SettingsDestination.BROADCASTS) }
            )
            SettingsDestination.LIBRE_VIEW_TREATMENTS -> LibreViewTreatmentsScreen(
                repository = repository,
                onNavigateBack = { handleNavigate(SettingsDestination.LIBRE_VIEW) }
            )
            SettingsDestination.MIRROR_CONNECTION_EDIT -> MirrorConnectionEditScreen(
                repository = repository,
                connectionIndex = activeMirrorIndex,
                onNavigateBack = { handleNavigate(SettingsDestination.MIRROR) }
            )
            SettingsDestination.TURN_SERVER -> TurnServerSettingsScreen(
                repository = repository,
                onNavigateBack = { handleNavigate(SettingsDestination.MIRROR) }
            )
            SettingsDestination.GARMIN_STATUS -> GarminStatusScreen(
                repository = repository,
                selectedPeerId = activeGarminPeerId,
                onSelectPeer = { handleGarminPeerSelect(it) },
                onOpenConfig = { handleNavigate(SettingsDestination.GARMIN_CONFIG) },
                onNavigateBack = { handleNavigate(SettingsDestination.WATCH) }
            )
            SettingsDestination.GARMIN_CONFIG -> GarminConfigScreen(
                repository = repository,
                peerId = activeGarminPeerId,
                onOpenShortcuts = { handleNavigate(SettingsDestination.GARMIN_SHORTCUTS) },
                onNavigateBack = { handleNavigate(SettingsDestination.GARMIN_STATUS) }
            )
            SettingsDestination.GARMIN_SHORTCUTS -> GarminShortcutsScreen(
                repository = repository,
                onNavigateBack = { handleNavigate(SettingsDestination.GARMIN_CONFIG) }
            )
            SettingsDestination.LOGBOOK -> LogbookSettingsScreen(
                repository = repository,
                onOpenIngredients = { handleNavigate(SettingsDestination.INGREDIENTS) },
                onNavigateBack = { handleNavigate(null) }
            )
            SettingsDestination.INGREDIENTS -> IngredientsSettingsScreen(
                onNavigateBack = { handleNavigate(SettingsDestination.LOGBOOK) }
            )
            SettingsDestination.METERS -> MetersSettingsScreen(
                repository = repository,
                onNavigateBack = { handleNavigate(null) }
            )
            SettingsDestination.INSULIN_ONBOARD -> InsulinOnboardSettingsScreen(
                repository = repository,
                onNavigateBack = { handleNavigate(null) }
            )
        }
        return
    }

    val context = LocalContext.current
    val unit by repository.unit.collectAsState()
    val glucoseRange by repository.range.collectAsState()
    val alertRules by tk.glucodata.alerts.AlertStore.rules.collectAsState()
    val alertSettings by tk.glucodata.alerts.AlertStore.settings.collectAsState()
    val enabledAlertCount = alertRules.count { it.enabled }
    val alertsOn = alertSettings.enabled && enabledAlertCount > 0
    val labelConfig by repository.labelConfig.collectAsState()
    val iobEnabled by repository.insulinOnboardEnabled.collectAsState()
    val displayConfig by repository.displayConfig.collectAsState()
    val voiceAnnounce by repository.voiceAnnounce.collectAsState()
    val wearDevices by repository.wearDevices.collectAsState()
    val exchanges by repository.exchanges.collectAsState()
    val uploader by repository.uploader.collectAsState()
    val mirrorConnections by repository.mirrorConnections.collectAsState()
    val metersEnabled by repository.metersEnabled.collectAsState()
    val readings by repository.readings.collectAsState()
    val logs by repository.logs.collectAsState()
    val numberFmt = remember { java.text.NumberFormat.getIntegerInstance(java.util.Locale.getDefault()) }

    val nfcEnabled = remember(context) {
        try {
            NfcAdapter.getDefaultAdapter(context)?.isEnabled == true
        } catch (_: Throwable) {
            false
        }
    }

    val activeBroadcastCount = remember(exchanges, uploader) {
        listOf(
            exchanges.glucodataBroadcast,
            exchanges.xdripBroadcast,
            exchanges.librelinkBroadcast,
            exchanges.healthConnect,
            exchanges.libreViewEnabled,
            uploader.active,
            exchanges.xdripWebServer
        ).count { it }
    }

    val themeName = stringResource(
        when (darkThemeOverride) {
            true -> R.string.settings_theme_dark
            false -> R.string.settings_theme_light
            null -> R.string.settings_theme_system
        }
    )
    val deltaLabel = stringResource(
        if (displayConfig.deltaCalculation == DeltaCalculation.ONE_MINUTE) {
            R.string.settings_delta_1min
        } else {
            R.string.settings_delta_5min
        }
    )

    var searchQuery by rememberSaveable { mutableStateOf("") }

    val sections = listOf(
        stringResource(R.string.settings_section_glucose_alerts) to listOf(
            SettingsEntryItem(
                title = stringResource(R.string.settings_group_glucose_title),
                subtitle = stringResource(
                    R.string.settings_live_glucose,
                    stringResource(unit.labelRes),
                    unit.format(glucoseRange.lowMgDl),
                    unit.format(glucoseRange.highMgDl)
                ),
                icon = SettingsDestination.GLUCOSE_TARGETS.icon,
                keywords = "unit einheit mg dl mmol target zielbereich range",
                onClick = { handleNavigate(SettingsDestination.GLUCOSE_TARGETS) }
            ),
            SettingsEntryItem(
                title = stringResource(R.string.settings_group_alarms_title),
                subtitle = if (alertsOn) {
                    stringResource(R.string.settings_live_alerts_on, enabledAlertCount)
                } else {
                    stringResource(R.string.settings_live_alerts_off)
                },
                icon = SettingsDestination.ALARMS.icon,
                keywords = "alarm alert ton vibration erinnerung reminder",
                onClick = { handleNavigate(SettingsDestination.ALARMS) }
            ),
            SettingsEntryItem(
                title = stringResource(R.string.settings_group_logbook_title),
                subtitle = if (labelConfig.labels.isNotEmpty()) {
                    stringResource(R.string.settings_live_logbook, labelConfig.labels.size)
                } else {
                    stringResource(
                        if (Applic.isWearable) R.string.settings_group_logbook_desc_labels else R.string.settings_group_logbook_desc
                    )
                },
                icon = SettingsDestination.LOGBOOK.icon,
                keywords = "label kategorie meal zutaten ingredients carbs bolus basal",
                onClick = { handleNavigate(SettingsDestination.LOGBOOK) }
            ),
            SettingsEntryItem(
                title = stringResource(SettingsDestination.INSULIN_ONBOARD.titleRes),
                subtitle = stringResource(
                    if (iobEnabled) R.string.settings_live_iob_on else R.string.settings_live_iob_off
                ),
                icon = SettingsDestination.INSULIN_ONBOARD.icon,
                keywords = "iob insulin onboard aktiv bolus",
                onClick = { handleNavigate(SettingsDestination.INSULIN_ONBOARD) }
            )
        ),
        stringResource(R.string.settings_section_display_speech) to buildList {
            add(
                SettingsEntryItem(
                    title = stringResource(R.string.settings_group_display_title),
                    subtitle = stringResource(R.string.settings_live_display, themeName, deltaLabel),
                    icon = SettingsDestination.DISPLAY.icon,
                    keywords = "display theme dark light sprache language color farbe widget kalibrierung calibration delta",
                    onClick = { handleNavigate(SettingsDestination.DISPLAY) }
                )
            )
            if (!Applic.isWearable) {
                add(
                    SettingsEntryItem(
                        title = stringResource(R.string.notif_settings_title),
                        subtitle = stringResource(R.string.notif_settings_desc),
                        icon = Icons.Default.Notifications,
                        keywords = "notification benachrichtigung statusleiste status bar live update",
                        onClick = {
                            context.startActivity(
                                Intent().setClassName(context, "tk.glucodata.notifications.NotificationSettingsActivity")
                            )
                        }
                    )
                )
            }
            add(
                SettingsEntryItem(
                    title = stringResource(R.string.settings_group_voice_title),
                    subtitle = stringResource(
                        if (voiceAnnounce) R.string.settings_live_voice_on else R.string.settings_live_voice_off
                    ),
                    icon = SettingsDestination.VOICE.icon,
                    keywords = "voice sprachausgabe tts speech talk",
                    onClick = { handleNavigate(SettingsDestination.VOICE) }
                )
            )
        },
        stringResource(R.string.settings_section_connectivity_sharing) to buildList {
            add(
                SettingsEntryItem(
                    title = stringResource(R.string.settings_group_watch_title),
                    subtitle = if (wearDevices.isNotEmpty()) {
                        stringResource(R.string.settings_live_watch_connected, wearDevices.size)
                    } else {
                        stringResource(R.string.settings_live_watch_none)
                    },
                    icon = SettingsDestination.WATCH.icon,
                    keywords = "watch uhr wear os garmin smartwatch",
                    onClick = { handleNavigate(SettingsDestination.WATCH) }
                )
            )
            add(
                SettingsEntryItem(
                    title = stringResource(R.string.settings_group_broadcasts_title),
                    subtitle = if (activeBroadcastCount > 0) {
                        stringResource(R.string.settings_live_broadcasts_active, activeBroadcastCount)
                    } else {
                        stringResource(R.string.settings_live_broadcasts_none)
                    },
                    icon = SettingsDestination.BROADCASTS.icon,
                    keywords = "broadcast xdrip nightscout libreview health connect webserver api",
                    onClick = { handleNavigate(SettingsDestination.BROADCASTS) }
                )
            )
            add(
                SettingsEntryItem(
                    title = stringResource(R.string.settings_group_mirror_title),
                    subtitle = if (mirrorConnections.isNotEmpty()) {
                        stringResource(R.string.settings_live_mirror_active, mirrorConnections.size)
                    } else {
                        stringResource(R.string.settings_live_mirror_standalone)
                    },
                    icon = SettingsDestination.MIRROR.icon,
                    keywords = "mirror clone sync server receiver sender",
                    onClick = { handleNavigate(SettingsDestination.MIRROR) }
                )
            )
            if (!Applic.isWearable) {
                add(
                    SettingsEntryItem(
                        title = stringResource(SettingsDestination.METERS.titleRes),
                        subtitle = stringResource(SettingsDestination.METERS.descRes),
                        icon = SettingsDestination.METERS.icon,
                        keywords = "meter blutzuckermessgerät bluetooth fingerprick",
                        checked = metersEnabled,
                        onCheckedChange = { repository.setMetersEnabled(it) },
                        onClick = { handleNavigate(SettingsDestination.METERS) }
                    )
                )
            }
            add(
                SettingsEntryItem(
                    title = stringResource(R.string.settings_group_hardware_title),
                    subtitle = stringResource(
                        if (nfcEnabled) R.string.settings_live_hardware_nfc_on else R.string.settings_live_hardware_nfc_off
                    ),
                    icon = SettingsDestination.HARDWARE.icon,
                    keywords = "nfc bluetooth hardware scan sound",
                    onClick = { handleNavigate(SettingsDestination.HARDWARE) }
                )
            )
        },
        stringResource(R.string.settings_section_system_data) to listOf(
            SettingsEntryItem(
                title = stringResource(R.string.settings_group_data_title),
                subtitle = if (readings.isNotEmpty() || logs.isNotEmpty()) {
                    stringResource(
                        R.string.settings_live_data_summary,
                        numberFmt.format(readings.size),
                        numberFmt.format(logs.size)
                    )
                } else {
                    stringResource(R.string.settings_group_data_desc)
                },
                icon = SettingsDestination.DATA.icon,
                keywords = "data daten export backup tsv storage log",
                onClick = { handleNavigate(SettingsDestination.DATA) }
            ),
            SettingsEntryItem(
                title = stringResource(R.string.loc_classic_interface),
                subtitle = stringResource(R.string.settings_classic_view_desc),
                icon = Icons.Default.Timeline,
                keywords = "classic klassisch opengl legacy landscape",
                isAction = true,
                onClick = onOpenLegacyView
            ),
            SettingsEntryItem(
                title = stringResource(R.string.settings_group_about_title),
                subtitle = stringResource(R.string.settings_live_about, BuildConfig.VERSION_NAME),
                icon = SettingsDestination.ABOUT.icon,
                keywords = "about über version license privacy",
                onClick = { handleNavigate(SettingsDestination.ABOUT) }
            )
        )
    )

    val trimmedQuery = searchQuery.trim()
    val visibleSections = remember(sections, trimmedQuery) {
        if (trimmedQuery.isEmpty()) {
            sections
        } else {
            val q = trimmedQuery.lowercase()
            sections.mapNotNull { (title, items) ->
                val matches = items.filter { item ->
                    item.title.lowercase().contains(q) ||
                        item.subtitle.lowercase().contains(q) ||
                        item.keywords.contains(q)
                }
                if (matches.isEmpty()) null else title to matches
            }
        }
    }

    ScreenContent(modifier = modifier, scrollState = scrollState) {
        // Expressive Pill Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
                Text(
                    text = stringResource(R.string.settings_search_hint),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            trailingIcon = if (searchQuery.isNotEmpty()) {
                {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.loc_action_clear_search),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else null,
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                unfocusedBorderColor = Color.Transparent
            ),
            modifier = Modifier.fillMaxWidth()
        )

        if (visibleSections.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 36.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.settings_no_matches),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            visibleSections.forEach { (sectionTitle, items) ->
                SettingsSection(title = sectionTitle) {
                    items.forEach { item ->
                        if (item.isAction) {
                            SettingsActionRow(
                                title = item.title,
                                subtitle = item.subtitle,
                                icon = item.icon,
                                onClick = item.onClick
                            )
                        } else {
                            SettingsNavRow(
                                title = item.title,
                                subtitle = item.subtitle,
                                icon = item.icon,
                                checked = item.checked,
                                onCheckedChange = item.onCheckedChange,
                                onClick = item.onClick
                            )
                        }
                    }
                }
            }
        }
    }
}
