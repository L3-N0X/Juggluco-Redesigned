package tk.glucodata.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.wear.compose.material3.MaterialTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** The amount on the dial, in steps of [spec], and the scale the dial currently covers. */
@Stable
class DialState(val spec: DialSpec, steps: Int = spec.initialSteps) {
    var steps by mutableIntStateOf(steps)
        private set
    var scale by mutableIntStateOf(spec.scaleFor(steps))
        private set

    val value: Float get() = spec.valueOf(steps)

    /** Sets the amount within the current scale. Returns whether it changed. */
    fun moveTo(target: Int): Boolean {
        val next = target.coerceIn(spec.minSteps, scale)
        if (next == steps) return false
        steps = next
        return true
    }

    /** Changes the amount by [delta], on to the next scale if it passes the end of this one. */
    fun nudge(delta: Int): Boolean {
        if (steps + delta > scale) scale = spec.scaleAfter(scale)
        return moveTo(steps + delta)
    }

    /** Let go at the end of the scale: widen it, so the next drag can go on from there. */
    fun settle() {
        if (steps == scale) scale = spec.scaleAfter(scale)
    }

    fun fractionOf(steps: Int): Float = (steps - spec.minSteps) / (scale - spec.minSteps).toFloat()

    fun stepsAt(fraction: Float): Int = spec.minSteps + (fraction * (scale - spec.minSteps)).roundToInt()

    /** What a quick movement snaps to, so a flick lands on round amounts. */
    val coarseSteps: Int
        get() = listOf(1, 5, 10, 50, 100).first { (scale - spec.minSteps) / it <= 60 || it == 100 }

    companion object {
        fun saver(spec: DialSpec) = Saver<DialState, Int>(save = { it.steps }, restore = { DialState(spec, it) })
    }
}

@Composable
fun rememberDialState(spec: DialSpec): DialState =
    rememberSaveable(spec, saver = DialState.saver(spec)) { DialState(spec) }

// The ring is open at the bottom, where the save button sits.
private const val SWEEP = 232f
private const val START = 90f + (360f - SWEEP) / 2f

/** Where the ring is and which touches belong to it. */
private class DialGeometry(size: Size, density: Density) {
    val knobRadius = with(density) { 13.dp.toPx() }
    val center = Offset(size.width / 2f, size.height / 2f)
    val radius = minOf(size.width, size.height) / 2f - knobRadius - with(density) { 2.dp.toPx() }
    private val bandStart = radius - with(density) { 24.dp.toPx() }
    private val grabRadius = with(density) { 32.dp.toPx() }

    /** The top of the ring, down to where it runs at 45°: turning the dial is a sideways drag there. */
    val sidewaysPart = Rect(0f, 0f, size.width, (center.y - bandStart * 0.7f).coerceAtLeast(0f))

    fun pointAt(fraction: Float, radius: Float = this.radius): Offset {
        val angle = (START + SWEEP * fraction) * PI.toFloat() / 180f
        return Offset(center.x + radius * cos(angle), center.y + radius * sin(angle))
    }

    fun onKnob(position: Offset, fraction: Float): Boolean = (position - pointAt(fraction)).getDistance() <= grabRadius

    fun onRing(position: Offset): Boolean =
        hypot(position.x - center.x, position.y - center.y) >= bandStart && sweepTo(position) <= SWEEP + 8f

    /** The place on the ring under [position]; in the gap that is whichever end is nearer. */
    fun fractionAt(position: Offset): Float {
        val sweep = sweepTo(position)
        return when {
            sweep <= SWEEP -> sweep / SWEEP
            sweep < SWEEP + (360f - SWEEP) / 2f -> 1f
            else -> 0f
        }
    }

    private fun sweepTo(position: Offset): Float {
        val degrees = atan2(position.y - center.y, position.x - center.x) * 180f / PI.toFloat()
        return (degrees - START + 720f) % 360f
    }
}

/**
 * Turns finger positions on the ring into steps.
 *
 * The knob sits under the finger. Moving quickly lands on round amounts, moving slowly goes step
 * by step, which makes a single gram reachable without buttons. Lifting a finger always rolls it a
 * little, so a small change right before that is taken back.
 */
private class RingDrag(private val state: DialState, private val offset: Float, private val slowSpeed: Float) {
    private var fraction = -1f
    private var lastTime = 0L
    private var lastPosition = Offset.Zero
    private var speed = 0f
    private var fine = false
    private var restedSteps = state.steps
    private var changedAt = 0L

    fun move(change: PointerInputChange, geometry: DialGeometry): Boolean {
        val time = change.uptimeMillis
        if (lastTime != 0L && time > lastTime) {
            val now = (change.position - lastPosition).getDistance() / (time - lastTime)
            speed += (now - speed) * 0.4f
            // Needs a clearly quicker movement to become coarse again than to stay fine.
            fine = speed < if (fine) slowSpeed * 2.5f else slowSpeed
        }
        lastTime = time
        lastPosition = change.position

        var next = (geometry.fractionAt(change.position) + offset).coerceIn(0f, 1f)
        // Crossing the gap must not jump from one end of the scale to the other.
        if (fraction >= 0f && abs(next - fraction) > 0.5f) next = if (fraction > 0.5f) 1f else 0f
        fraction = next

        val exact = state.stepsAt(next)
        val coarse = state.coarseSteps
        val target = if (fine || coarse == 1 || next == 0f || next == 1f) exact
        else (exact / coarse.toFloat()).roundToInt() * coarse
        if (time - changedAt > REST_MILLIS) restedSteps = state.steps
        if (!state.moveTo(target)) return false
        changedAt = time
        return true
    }

    fun end(time: Long) {
        if (time - changedAt < REST_MILLIS && abs(state.steps - restedSteps) <= 2) state.moveTo(restedSteps)
    }

    private companion object {
        const val REST_MILLIS = 120L
    }
}

/**
 * The dial along the edge of the screen that an amount is set with.
 *
 * Drag the knob, or touch the ring anywhere to bring it there. Turning the crown, or dragging up
 * and down inside the ring, goes one step at a time. [content] sits inside the ring.
 */
@Composable
fun WearQuickLogDial(
    state: DialState,
    valueText: () -> String,
    contentDescription: String,
    accentColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

    var held by remember { mutableStateOf(false) }
    // Read while drawing only, so turning the dial recomposes nothing but the amount.
    val shownScale = animateFloatAsState(state.scale.toFloat(), tween(350), label = "dialScale")
    val knobScale = animateFloatAsState(if (held) 1.15f else 1f, tween(120), label = "dialKnob")
    val tickColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
    val knobCenter = MaterialTheme.colorScheme.background

    fun tick(changed: Boolean) {
        if (changed) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    Box(
        modifier = modifier
            .semantics {
                this.contentDescription = contentDescription
                stateDescription = valueText()
                progressBarRangeInfo = ProgressBarRangeInfo(
                    state.steps.toFloat(),
                    state.spec.minSteps.toFloat()..state.scale.toFloat()
                )
                setProgress { target -> state.moveTo(target.roundToInt()) }
            }
            .onRotaryScrollEvent { event ->
                val pixels = event.verticalScrollPixels
                if (pixels != 0f) tick(state.nudge(if (pixels > 0f) 1 else -1))
                true
            }
            .focusRequester(focusRequester)
            .focusable()
            // Where the back swipe belongs to the system (Android 16), it must not take the dial's drag.
            .systemGestureExclusion { DialGeometry(it.size.toSize(), density).sidewaysPart }
            .pointerInput(state) {
                val slop = 8.dp.toPx()
                val stepDistance = 12.dp.toPx()
                val slowSpeed = 45.dp.toPx() / 1000f
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val geometry = DialGeometry(Size(size.width.toFloat(), size.height.toFloat()), this)
                    val knobAt = state.fractionOf(state.steps)
                    val onKnob = geometry.onKnob(down.position, knobAt)
                    val onRing = geometry.onRing(down.position)
                    // Keeps the knob from jumping when it is grabbed off centre.
                    var drag = if (onKnob) {
                        down.consume()
                        held = true
                        RingDrag(state, knobAt - geometry.fractionAt(down.position), slowSpeed)
                    } else null
                    var fineFrom = 0f
                    var fine = false
                    var moved = false

                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (change.isConsumed) break
                            val travel = change.position - down.position
                            if (!change.pressed) {
                                if (drag != null) {
                                    if (moved) drag.end(change.uptimeMillis)
                                } else if (onRing && !fine && !moved) {
                                    val exact = state.stepsAt(geometry.fractionAt(change.position))
                                    val coarse = state.coarseSteps
                                    tick(state.moveTo((exact / coarse.toFloat()).roundToInt() * coarse))
                                }
                                if (drag != null || onRing) state.settle()
                                change.consume()
                                break
                            }
                            if (!moved && travel.getDistance() > slop) {
                                moved = true
                                if (drag == null) {
                                    val out = down.position - geometry.center
                                    val along = abs(travel.x * -out.y + travel.y * out.x) / out.getDistance().coerceAtLeast(1f)
                                    if (onRing && along > travel.getDistance() * 0.6f) {
                                        held = true
                                        drag = RingDrag(state, 0f, slowSpeed)
                                    } else if (!onRing && abs(travel.y) > abs(travel.x) * 1.3f) {
                                        fine = true
                                        fineFrom = change.position.y
                                    } else {
                                        // Anything else is the swipe that closes the screen.
                                        break
                                    }
                                }
                            }
                            if (drag != null) {
                                if (moved) tick(drag.move(change, geometry))
                                change.consume()
                            } else if (fine) {
                                val steps = ((fineFrom - change.position.y) / stepDistance).toInt()
                                if (steps != 0) {
                                    fineFrom -= steps * stepDistance
                                    tick(state.nudge(steps))
                                }
                                change.consume()
                            }
                        }
                    } finally {
                        held = false
                    }
                }
            }
            .drawWithCache {
                val geometry = DialGeometry(size, this)
                val stroke = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round)
                val topLeft = geometry.center - Offset(geometry.radius, geometry.radius)
                val arc = Size(geometry.radius * 2f, geometry.radius * 2f)
                val tickRadius = 1.5.dp.toPx()
                onDrawBehind {
                    val min = state.spec.minSteps
                    val span = (shownScale.value - min).coerceAtLeast(1f)
                    val fraction = ((state.steps - min) / span).coerceIn(0f, 1f)
                    drawArc(trackColor, START, SWEEP, false, topLeft, arc, style = stroke)
                    for (i in 1 until TICKS) {
                        val at = i / TICKS.toFloat()
                        if (at > fraction) drawCircle(tickColor, tickRadius, geometry.pointAt(at))
                    }
                    drawArc(accentColor, START, SWEEP * fraction, false, topLeft, arc, style = stroke)
                    val knob = geometry.pointAt(fraction)
                    drawCircle(accentColor, geometry.knobRadius * knobScale.value, knob)
                    drawCircle(knobCenter, geometry.knobRadius * 0.4f, knob)
                }
            },
        content = content
    )
}

private const val TICKS = 10
