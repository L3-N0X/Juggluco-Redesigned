package tk.glucodata.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tk.glucodata.ui.model.GlucoseUnit
import tk.glucodata.ui.model.LabelConfig
import tk.glucodata.ui.model.LogLabel
import tk.glucodata.ui.model.LogRecord
import tk.glucodata.ui.model.LogType
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.pow
import kotlin.math.roundToInt

private const val DAY_MILLIS = 24 * 3600 * 1000L

/** How far back the logbook is looked at for what is logged often and in which amounts. */
const val HISTORY_DAYS = 90
private const val HISTORY_MILLIS = HISTORY_DAYS * DAY_MILLIS

/** A label that can be logged from the watch, with the entry last saved under it. */
@Immutable
data class QuickLogTarget(val label: LogLabel, val last: LogRecord?)

/** Entries under a label before it counts as one that is used, rather than tried once. */
private const val REGULAR_USES = 5

/** The labels entries can be logged under; native also keeps nameless ones. */
fun LabelConfig.loggable(): List<LogLabel> =
    labels.filter { it.name.isNotBlank() || it.type != LogType.CUSTOM }

/**
 * Everything that can be logged, the most used first. Labels hardly used lately follow in the
 * order carbs, bolus, basal, finger-prick, and then as they are numbered.
 */
fun quickLogTargets(labels: LabelConfig, logs: List<LogRecord>, now: Long): List<QuickLogTarget> {
    val uses = HashMap<Int, Int>()
    val last = HashMap<Int, LogRecord>()
    // The logbook is sorted newest first.
    for (record in logs) {
        val label = record.nativeLabel ?: continue
        if (label !in last) last[label] = record
        if (record.timestamp >= now - HISTORY_MILLIS) uses[label] = (uses[label] ?: 0) + 1
    }
    fun role(label: LogLabel): Int =
        LabelConfig.ROLE_TYPES.indexOf(label.type).let { if (it < 0) LabelConfig.ROLE_TYPES.size else it }
    return labels.loggable()
        .sortedWith(
            compareByDescending<LogLabel> { label -> uses[label.index]?.takeIf { it >= REGULAR_USES } ?: 0 }
                .thenBy { role(it) }.thenBy { it.index }
        )
        .map { QuickLogTarget(it, last[it.index]) }
}

/** [quickLogTargets], prepared off the main thread. Null until the labels have been read. */
@Composable
fun rememberQuickLogTargets(labels: LabelConfig, logs: List<LogRecord>): State<List<QuickLogTarget>?> =
    produceState<List<QuickLogTarget>?>(null, labels, logs) {
        if (labels.labels.isEmpty()) return@produceState
        value = withContext(Dispatchers.Default) { quickLogTargets(labels, logs, System.currentTimeMillis()) }
    }

/**
 * How the dial covers the amounts of one label, counted in whole [step]s so that turning it back
 * and forth never drifts off a value.
 *
 * [scales] are the end values the dial can have. It starts with the smallest one that covers what
 * is usually logged, which leaves the most room per step, and moves on to the next one when the
 * amount reaches the end.
 */
@Immutable
data class DialSpec(
    val step: Float,
    val decimals: Int,
    val minSteps: Int,
    val scales: List<Int>,
    val initialSteps: Int
) {
    fun valueOf(steps: Int): Float = (steps * step.toDouble()).toBigDecimal()
        .setScale(decimals, java.math.RoundingMode.HALF_UP).toFloat()

    fun format(steps: Int): String =
        String.format(Locale.getDefault(), "%.${decimals}f", valueOf(steps))

    fun scaleFor(steps: Int): Int = scales.firstOrNull { it >= steps } ?: scales.last()

    fun scaleAfter(scale: Int): Int = scales.firstOrNull { it > scale } ?: scale
}

/**
 * The dial for [label]. Range and precision come from the user's own entries; the fixed numbers
 * only stand in while there are none.
 */
fun dialSpec(
    label: LogLabel,
    logs: List<LogRecord>,
    unit: GlucoseUnit,
    currentMgDl: Float?,
    now: Long
): DialSpec {
    val mine = logs.filter { it.nativeLabel == label.index }
    val recent = mine.filter { it.timestamp >= now - HISTORY_MILLIS && it.value > 0f }.map { it.value }.sorted()
    val last = mine.firstOrNull()?.value?.takeIf { it > 0f }
    // A single feast should not coarsen the dial for months, so the largest few don't count.
    val usualMax = maxOf(last ?: 0f, recent.getOrNull(((recent.size - 1) * 0.95f).toInt()) ?: 0f)

    return when (label.type) {
        LogType.CARBS, LogType.MEAL -> spec(
            step = 1f,
            min = 0f,
            scales = listOf(50f, 100f, 150f, 250f, 500f),
            cover = if (recent.isEmpty()) 100f else usualMax * 1.1f,
            initial = last ?: 20f
        )
        LogType.RAPID_INSULIN, LogType.BASAL_INSULIN -> spec(
            step = finestStep(recent, 0.5f),
            min = 0f,
            scales = listOf(10f, 20f, 30f, 50f, 100f, 200f),
            cover = if (recent.isEmpty()) 20f else usualMax * 1.1f,
            initial = last ?: if (label.type == LogType.RAPID_INSULIN) 2f else 10f
        )
        // A finger-prick is taken to check the sensor, so that is where it will be close to.
        LogType.BLOOD_GLUCOSE -> {
            val start = unit.toDisplay(currentMgDl ?: last ?: 100f)
            if (unit == GlucoseUnit.MMOL_L) {
                spec(0.1f, 1f, listOf(16f, 33f), start * 1.1f, start)
            } else {
                spec(1f, 20f, listOf(300f, 600f), start * 1.1f, start)
            }
        }
        LogType.CUSTOM -> {
            val step = finestStep(recent, label.roundTo.takeIf { it in 0.01f..50f } ?: 1f)
            val scales = (0..3).flatMap { power -> listOf(10f, 20f, 50f).map { it * step * 10f.pow(power) } }
            spec(step, 0f, scales, if (recent.isEmpty()) step * 100f else usualMax * 1.1f, last ?: 0f)
        }
    }
}

private fun spec(step: Float, min: Float, scales: List<Float>, cover: Float, initial: Float): DialSpec {
    val minSteps = ceil(min / step - 0.001f).toInt()
    val all = scales.map { (it / step).roundToInt() }
    val needed = (cover / step).roundToInt()
    return DialSpec(
        step = step,
        decimals = (0..2).first { it == 2 || isMultiple(step, 10f.pow(-it)) },
        minSteps = minSteps,
        scales = all.filter { it >= needed }.ifEmpty { listOf(all.last()) },
        initialSteps = (initial / step).roundToInt().coerceIn(minSteps, all.last())
    )
}

/** [usual], unless the amounts logged lately need a finer one. */
private fun finestStep(values: List<Float>, usual: Float): Float =
    (listOf(usual) + listOf(1f, 0.5f, 0.1f, 0.05f).filter { it < usual })
        .firstOrNull { step -> values.all { isMultiple(it, step) } } ?: 0.05f

private fun isMultiple(value: Float, step: Float): Boolean {
    val steps = value / step
    return abs(steps - steps.roundToInt()) < 0.01f
}
