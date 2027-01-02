package tk.glucodata.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.RadioButton
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import tk.glucodata.R
import tk.glucodata.ui.components.HISTORY_DAYS
import tk.glucodata.ui.components.QUICK_LOG_SLOTS
import tk.glucodata.ui.components.WearQuickLogPreferences
import tk.glucodata.ui.components.homeTargets
import tk.glucodata.ui.components.icon
import tk.glucodata.ui.components.rememberQuickLogTargets
import tk.glucodata.ui.components.resolve
import tk.glucodata.ui.data.GlucoseRepository
import tk.glucodata.ui.theme.LocalLogbookColors

private val slotNames = listOf(R.string.wear_ui_quick_log_first, R.string.wear_ui_quick_log_second)

/** Which labels the home screen offers: the ones used most, or two favorites. */
@Composable
fun WearQuickLogSettingsScreen(
    repository: GlucoseRepository,
    onPickFavorite: (Int) -> Unit
) {
    val labels by repository.labelConfig.collectAsState()
    val logs by repository.logs.collectAsState()
    val loaded by rememberQuickLogTargets(labels, logs)
    val choice by WearQuickLogPreferences.choice.collectAsState()
    val haptic = LocalHapticFeedback.current

    QuickLogSettingsList(stringResource(R.string.wear_ui_quick_log)) {
        item {
            RadioButton(
                selected = !choice.useFavorites,
                onSelect = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    WearQuickLogPreferences.setAutomatic()
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.wear_ui_quick_log_automatic)) },
                secondaryLabel = { Text(stringResource(R.string.wear_ui_quick_log_automatic_desc, HISTORY_DAYS)) }
            )
        }
        item {
            RadioButton(
                selected = choice.useFavorites,
                onSelect = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    loaded?.let { WearQuickLogPreferences.setFavorites(it) }
                },
                enabled = loaded != null,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.wear_ui_quick_log_favorites)) },
                secondaryLabel = { Text(stringResource(R.string.wear_ui_quick_log_favorites_desc)) }
            )
        }
        val targets = loaded
        if (choice.useFavorites && targets != null) {
            val chosen = choice.favorites.resolve(targets.map { it.label })
            val shown = choice.homeTargets(targets)
            items(QUICK_LOG_SLOTS) { slot ->
                val label = shown.getOrNull(slot)?.label
                FilledTonalButton(
                    onClick = { onPickFavorite(slot) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        iconColor = label?.let { LocalLogbookColors.current.forType(it.type).primary }
                            ?: ButtonDefaults.filledTonalButtonColors().iconColor
                    ),
                    icon = label?.let {
                        {
                            Icon(
                                it.type.icon,
                                contentDescription = null,
                                modifier = Modifier.size(ButtonDefaults.LargeIconSize)
                            )
                        }
                    },
                    label = { Text(stringResource(slotNames[slot])) },
                    secondaryLabel = label?.let {
                        {
                            // A deleted favorite says so, instead of passing its stand-in off as the choice.
                            val name = it.displayName()
                            Text(
                                if (chosen.getOrNull(slot) != null) name
                                else stringResource(R.string.wear_ui_quick_log_deleted, name),
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                )
            }
        }
    }
}

/** Every label, the most used first, to put one of them in [slot] on the home screen. */
@Composable
fun WearQuickLogFavoriteScreen(
    repository: GlucoseRepository,
    slot: Int,
    onDone: () -> Unit
) {
    val labels by repository.labelConfig.collectAsState()
    val logs by repository.logs.collectAsState()
    val targets by rememberQuickLogTargets(labels, logs)
    val choice by WearQuickLogPreferences.choice.collectAsState()
    val colors = LocalLogbookColors.current
    val haptic = LocalHapticFeedback.current
    val chosen = choice.favorites.resolve(targets.orEmpty().map { it.label })

    QuickLogSettingsList(slotNames.getOrNull(slot)?.let { stringResource(it) }.orEmpty()) {
        items(targets.orEmpty(), key = { it.label.index }) { target ->
            val label = target.label
            val current = chosen.indexOf(label)
            RadioButton(
                selected = current == slot,
                onSelect = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    WearQuickLogPreferences.setFavorite(slot, label, labels)
                    onDone()
                },
                modifier = Modifier.fillMaxWidth(),
                icon = {
                    Icon(
                        label.type.icon,
                        contentDescription = null,
                        tint = colors.forType(label.type).primary,
                        modifier = Modifier.size(ButtonDefaults.IconSize)
                    )
                },
                label = { Text(label.displayName(), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                // Picking it makes the two change places.
                secondaryLabel = if (current >= 0 && current != slot) {
                    { Text(stringResource(slotNames[current])) }
                } else {
                    null
                }
            )
        }
    }
}

@Composable
private fun QuickLogSettingsList(title: String, content: ScalingLazyListScope.() -> Unit) {
    val listState = rememberScalingLazyListState()
    ScreenScaffold(scrollState = listState, timeText = { TimeText() }) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            rotaryScrollableBehavior = RotaryScrollableDefaults.behavior(scrollableState = listState),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item { ListHeader { Text(title) } }
            content()
        }
    }
}
