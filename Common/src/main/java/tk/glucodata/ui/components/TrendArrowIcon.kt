package tk.glucodata.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import tk.glucodata.ui.model.TrendArrow
import kotlin.math.cos
import kotlin.math.sin

/**
 * Vector geometric trend arrow drawn with Material 3 rounded strokes.
 *
 * Replaces every Unicode arrow glyph across phone and watch surfaces: single chevron for standard
 * rise/fall/steady, double parallel chevron for rapid changes, and a clean rounded dash when
 * unknown or stale. Smoothly rotates with expressive spring physics when the trend changes.
 */
@Composable
fun TrendArrowIcon(
    trend: TrendArrow,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    strokeFraction: Float = 0.125f,
    contentDescription: String? = null
) {
    val animatedAngle by animateFloatAsState(
        targetValue = trend.angleDegrees,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "trendArrowAngle"
    )

    val semanticModifier = if (contentDescription != null) {
        modifier.semantics { this.contentDescription = contentDescription }
    } else {
        modifier
    }

    Canvas(modifier = semanticModifier.size(size)) {
        val edge = this.size.minDimension
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val strokeWidth = (edge * strokeFraction).coerceAtLeast(1.5.dp.toPx())
        val stroke = Stroke(
            width = strokeWidth,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )

        if (trend == TrendArrow.UNKNOWN) {
            val half = edge * 0.24f
            drawLine(
                color = tint,
                start = Offset(cx - half, cy),
                end = Offset(cx + half, cy),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
            return@Canvas
        }

        val isRapid = trend == TrendArrow.RAPIDLY_RISING || trend == TrendArrow.RAPIDLY_FALLING
        val halfSpan = edge * 0.31f
        val headSize = edge * 0.24f
        val wingRad = Math.toRadians(38.0)
        val dx = (headSize * cos(wingRad)).toFloat()
        val dy = (headSize * sin(wingRad)).toFloat()

        rotate(degrees = animatedAngle, pivot = Offset(cx, cy)) {
            val tipX = cx + halfSpan
            val tailX = cx - halfSpan

            drawLine(
                color = tint,
                start = Offset(tailX, cy),
                end = Offset(tipX, cy),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )

            val head = Path().apply {
                moveTo(tipX - dx, cy - dy)
                lineTo(tipX, cy)
                lineTo(tipX - dx, cy + dy)
            }
            drawPath(path = head, color = tint, style = stroke)

            if (isRapid) {
                val shift = headSize * 0.68f
                val secondHead = Path().apply {
                    moveTo(tipX - shift - dx, cy - dy)
                    lineTo(tipX - shift, cy)
                    lineTo(tipX - shift - dx, cy + dy)
                }
                drawPath(path = secondHead, color = tint, style = stroke)
            }
        }
    }
}
