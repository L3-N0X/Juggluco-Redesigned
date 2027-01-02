package tk.glucodata.ui.screens

import android.text.format.DateUtils
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.ConfirmationDialogDefaults
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.IconButtonDefaults
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SuccessConfirmationDialog
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import androidx.wear.compose.material3.confirmationDialogCurvedText
import tk.glucodata.R
import tk.glucodata.StaleReading
import tk.glucodata.ui.components.DialState
import tk.glucodata.ui.components.WearQuickLogDial
import tk.glucodata.ui.components.WearQuickLogPreferences
import tk.glucodata.ui.components.dialSpec
import tk.glucodata.ui.components.homeTargets
import tk.glucodata.ui.components.icon
import tk.glucodata.ui.components.rememberDialState
import tk.glucodata.ui.components.rememberQuickLogTargets
import tk.glucodata.ui.components.shortLabelRes
import tk.glucodata.ui.data.GlucoseRepository
import tk.glucodata.ui.model.LogLabel
import tk.glucodata.ui.model.LogType
import tk.glucodata.ui.model.toStoredLogValue
import tk.glucodata.ui.theme.LocalLogbookColors

@Composable
internal fun LogLabel.displayName(): String = name.ifBlank { stringResource(type.shortLabelRes) }

@Composable
private fun LogLabel.shortDisplayName(): String = shortName.ifBlank { displayName() }

/**
 * Two labels one tap away from the home screen, the ones logged most or the user's favorites, and
 * the way to all the others.
 */
@Composable
fun WearQuickLogRow(
    repository: GlucoseRepository,
    onLog: (Int) -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val labels by repository.labelConfig.collectAsState()
    val logs by repository.logs.collectAsState()
    val targets by rememberQuickLogTargets(labels, logs)
    val choice by WearQuickLogPreferences.choice.collectAsState()
    val shown = remember(targets, choice) { choice.homeTargets(targets.orEmpty()) }
    val colors = LocalLogbookColors.current

    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        shown.forEach { target ->
            val type = colors.forType(target.label.type)
            QuickLogButton(
                icon = target.label.type.icon,
                text = target.label.shortDisplayName(),
                container = type.container,
                content = type.primary,
                onClick = { onLog(target.label.index) },
                // Shares what "More" leaves over, so that long names can't push a button out of the row.
                modifier = Modifier.weight(1f, fill = false)
            )
        }
        QuickLogButton(
            icon = Icons.Default.MoreHoriz,
            text = stringResource(R.string.loc_action_more),
            container = MaterialTheme.colorScheme.surfaceContainerHigh,
            content = MaterialTheme.colorScheme.onSurface,
            onClick = onMore
        )
    }
}

@Composable
private fun QuickLogButton(
    icon: ImageVector,
    text: String,
    container: Color,
    content: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    // The name below belongs to the button too, it is where a thumb often lands. Only the circle
    // shows the press: clipping the whole button to a rounded shape would cut into the name.
    Column(
        modifier = modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            role = Role.Button,
            onClick = onClick
        ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(IconButtonDefaults.DefaultButtonSize)
                .clip(CircleShape)
                .background(container)
                .indication(interactionSource, LocalIndication.current),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(26.dp))
        }
        QuickLogName(text, modifier = Modifier.padding(start = 2.dp, top = 2.dp, end = 2.dp))
    }
}

/**
 * One line that gives up some of its size before it gives up letters: a large system font grows a
 * name only as far as there is room. What is still too long at [MIN_NAME_SIZE] ends in "…".
 */
@Composable
private fun QuickLogName(text: String, modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.labelSmall
    // In dp, so that the smallest size doesn't grow along with the system font.
    val minSize = with(LocalDensity.current) { MIN_NAME_SIZE.toSp() }
    BasicText(
        text = text,
        style = style.copy(color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(
            minFontSize = if (minSize < style.fontSize) minSize else style.fontSize,
            maxFontSize = style.fontSize
        ),
        modifier = modifier
    )
}

/** How long ago an entry was made, or its date once that is more than a day. */
@Composable
private fun timeAgo(timestamp: Long): String {
    val context = LocalContext.current
    val minutes = remember(timestamp) { ((System.currentTimeMillis() - timestamp) / 60_000L).toInt() }
    return when {
        minutes < 1 -> stringResource(R.string.wear_ui_just_now)
        minutes < 60 -> stringResource(R.string.wear_ui_mins_ago, minutes)
        minutes < 24 * 60 -> stringResource(R.string.wear_ui_hours_ago, minutes / 60)
        else -> remember(timestamp) {
            DateUtils.formatDateTime(context, timestamp, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_ALL)
        }
    }
}

/** Every label that can be logged, the most used first, each with what was last logged under it. */
@Composable
fun WearQuickLogScreen(
    repository: GlucoseRepository,
    onLog: (Int) -> Unit
) {
    val labels by repository.labelConfig.collectAsState()
    val logs by repository.logs.collectAsState()
    val unit by repository.unit.collectAsState()
    val targets by rememberQuickLogTargets(labels, logs)
    val context = LocalContext.current
    val colors = LocalLogbookColors.current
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
            item { ListHeader { Text(stringResource(R.string.wear_ui_quick_log)) } }
            items(targets.orEmpty(), key = { it.label.index }) { target ->
                val type = colors.forType(target.label.type)
                val last = target.last?.let { "${it.formattedValue(context, unit)} · ${timeAgo(it.timestamp)}" }
                FilledTonalButton(
                    onClick = { onLog(target.label.index) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.filledTonalButtonColors(iconColor = type.primary),
                    icon = {
                        Icon(
                            target.label.type.icon,
                            contentDescription = null,
                            modifier = Modifier.size(ButtonDefaults.LargeIconSize)
                        )
                    },
                    label = {
                        Text(target.label.displayName(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    },
                    secondaryLabel = last?.let { text ->
                        { Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                )
            }
        }
    }
}

/** Sets the amount for one label on the dial and logs it. */
@Composable
fun WearQuickLogDialScreen(
    repository: GlucoseRepository,
    labelIndex: Int,
    onDone: () -> Unit
) {
    val labels by repository.labelConfig.collectAsState()
    val label = labels.label(labelIndex) ?: return
    val unit by repository.unit.collectAsState()
    // Taken once: a reading or an entry arriving meanwhile must not move the dial.
    val spec = remember(labelIndex, unit) {
        val now = System.currentTimeMillis()
        val current = repository.currentReading.value?.takeIf { !StaleReading.isStale(it.timestamp, now) }
        dialSpec(label, repository.logs.value, unit, current?.valueMgDl, now)
    }
    val state = rememberDialState(spec)
    val colors = LocalLogbookColors.current.forType(label.type)
    val haptic = LocalHapticFeedback.current
    var logged by remember { mutableStateOf<String?>(null) }

    val unitText = when (label.type) {
        LogType.BLOOD_GLUCOSE -> stringResource(unit.labelRes)
        else -> label.type.unitLabelRes?.let { stringResource(it) }
    }
    // Read where it is needed instead of here, so turning the dial doesn't recompose the screen.
    fun amount() = spec.format(state.steps) + unitText?.let { " $it" }.orEmpty()
    val canLog by remember(state) { derivedStateOf { state.steps > 0 } }

    ScreenScaffold(timeText = {}) {
        WearQuickLogDial(
            state = state,
            valueText = ::amount,
            contentDescription = label.displayName(),
            accentColor = colors.primary,
            trackColor = colors.container,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 40.dp)
                    .padding(bottom = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    label.type.icon,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = label.displayName(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                DialAmount(state)
                if (unitText != null) {
                    Text(
                        text = unitText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        EdgeButton(
            onClick = {
                if (logged == null) {
                    val value = toStoredLogValue(label.type, state.value, unit)
                    if (repository.addLogEntry(label.type, value, "", label = labelIndex)) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        logged = amount()
                    }
                }
            },
            enabled = canLog,
            modifier = Modifier.align(Alignment.BottomCenter),
            buttonSize = EdgeButtonSize.ExtraSmall,
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.primary,
                contentColor = colors.container
            )
        ) {
            Icon(Icons.Default.Check, contentDescription = stringResource(R.string.save))
        }
    }

    val confirmation = "${label.shortDisplayName()} ${logged.orEmpty()}"
    val curvedStyle = ConfirmationDialogDefaults.curvedTextStyle
    SuccessConfirmationDialog(
        visible = logged != null,
        onDismissRequest = onDone,
        curvedText = { confirmationDialogCurvedText(confirmation, curvedStyle) },
        durationMillis = CONFIRMATION_MILLIS
    )
}

/** The amount in large digits, on its own so that turning the dial recomposes only this. */
@Composable
private fun DialAmount(state: DialState) {
    Text(
        text = state.spec.format(state.steps),
        fontSize = 50.sp,
        lineHeight = 52.sp,
        letterSpacing = (-1).sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1
    )
}

private val MIN_NAME_SIZE = 11.dp

/** Long enough to read the amount, short enough not to wait for it. */
private const val CONFIRMATION_MILLIS = 1500L
