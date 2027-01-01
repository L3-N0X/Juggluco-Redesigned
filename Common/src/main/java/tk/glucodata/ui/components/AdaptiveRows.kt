package tk.glucodata.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * Rows whose content is translated text. Label lengths differ a lot between languages and font
 * sizes, so these measure what they hold and rearrange it instead of squeezing, clipping or
 * ellipsizing it.
 */

/**
 * Buttons next to each other. They share the width equally while every label fits, take the width
 * their labels need when only that keeps them on one line, and otherwise stack at full width.
 * Don't give the buttons a width or a fixed height; use `heightIn(min = ...)`.
 */
@Composable
fun AdaptiveButtonRow(
    modifier: Modifier = Modifier,
    spacing: Dp = 8.dp,
    stackSpacing: Dp = 4.dp,
    content: @Composable () -> Unit
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        if (measurables.isEmpty()) return@Layout layout(constraints.minWidth, constraints.minHeight) {}
        val gap = spacing.roundToPx()
        val gaps = gap * (measurables.size - 1)
        val wanted = measurables.map { it.maxIntrinsicWidth(Constraints.Infinity) }
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else wanted.max() * wanted.size + gaps
        val share = (width - gaps) / measurables.size
        val spare = width - gaps - wanted.sum()

        val widths = when {
            wanted.all { it <= share } -> wanted.map { share }
            spare >= 0 -> wanted.map { it + spare / wanted.size }
            else -> null
        }
        if (widths != null) {
            val placeables = measurables.mapIndexed { i, it -> it.measure(Constraints.fixedWidth(widths[i])) }
            val height = placeables.maxOf { it.height }
            layout(width, height) {
                var x = 0
                placeables.forEach {
                    it.placeRelative(x, (height - it.height) / 2)
                    x += it.width + gap
                }
            }
        } else {
            val placeables = measurables.map { it.measure(Constraints.fixedWidth(width)) }
            val stackGap = stackSpacing.roundToPx()
            layout(width, placeables.sumOf { it.height } + stackGap * (placeables.size - 1)) {
                var y = 0
                placeables.forEach {
                    it.placeRelative(0, y)
                    y += it.height + stackGap
                }
            }
        }
    }
}

/**
 * A label and its value, or a few short facts, on one line. What no longer fits moves to the next
 * line as a whole, so texts neither touch nor break up in a narrow leftover column.
 *
 * @param spread pushes the items to both edges while they fit on one line
 */
@Composable
fun SpreadRow(
    modifier: Modifier = Modifier,
    spacing: Dp = 12.dp,
    lineSpacing: Dp = 4.dp,
    spread: Boolean = true,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    content: @Composable () -> Unit
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val gap = spacing.roundToPx()
        val lineGap = lineSpacing.roundToPx()
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = measurables.map { it.measure(loose) }

        val lines = mutableListOf<MutableList<Placeable>>()
        var used = 0
        placeables.forEach {
            if (lines.isEmpty() || (constraints.hasBoundedWidth && used + gap + it.width > constraints.maxWidth)) {
                lines += mutableListOf(it)
                used = it.width
            } else {
                lines.last() += it
                used += gap + it.width
            }
        }

        fun contentWidth(line: List<Placeable>) = line.sumOf { it.width } + gap * (line.size - 1)
        val heights = lines.map { line -> line.maxOf { it.height } }
        val width = constraints.constrainWidth(lines.maxOfOrNull(::contentWidth) ?: 0)
        val height = constraints.constrainHeight(heights.sum() + lineGap * (lines.size - 1).coerceAtLeast(0))
        layout(width, height) {
            var y = 0
            lines.forEachIndexed { index, line ->
                val extra = if (spread && lines.size == 1 && line.size > 1) {
                    (width - contentWidth(line)).coerceAtLeast(0) / (line.size - 1)
                } else {
                    0
                }
                var x = 0
                line.forEach {
                    it.placeRelative(x, y + verticalAlignment.align(it.height, heights[index]))
                    x += it.width + gap + extra
                }
                y += heights[index] + lineGap
            }
        }
    }
}

private fun Constraints.constrainWidth(width: Int) = width.coerceIn(minWidth, maxWidth)
private fun Constraints.constrainHeight(height: Int) = height.coerceIn(minHeight, maxHeight)

/** Horizontal content padding of one Material segment, both sides together. */
private val SegmentPadding = 24.dp
private val SegmentIconSpace = 26.dp

/**
 * Single choice as a segmented button. When a label is too long for its segment the icons go
 * first, and if that is not enough the options become chips that wrap.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun <T> AdaptiveSegmentedRow(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ((T) -> ImageVector)? = null
) {
    val labels = options.map { label(it) }
    val textMeasurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge
    val longest = with(LocalDensity.current) {
        (labels.maxOfOrNull { textMeasurer.measure(it, style, softWrap = false, maxLines = 1).size.width } ?: 0).toDp()
    }
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val room = maxWidth / options.size.coerceAtLeast(1) - SegmentPadding
        if (longest <= room) {
            val showIcons = longest + SegmentIconSpace <= room
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                options.forEachIndexed { index, option ->
                    val isSelected = option == selected
                    SegmentedButton(
                        selected = isSelected,
                        enabled = enabled,
                        onClick = { onSelect(option) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                        icon = {
                            when {
                                !showIcons -> Unit
                                icon == null -> SegmentedButtonDefaults.Icon(isSelected)
                                else -> Icon(
                                    imageVector = icon(option),
                                    contentDescription = null,
                                    modifier = Modifier.size(SegmentedButtonDefaults.IconSize)
                                )
                            }
                        },
                        label = { Text(labels[index], maxLines = 1) }
                    )
                }
            }
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEachIndexed { index, option ->
                    FilterChip(
                        selected = option == selected,
                        enabled = enabled,
                        onClick = { onSelect(option) },
                        label = { Text(labels[index]) }
                    )
                }
            }
        }
    }
}
