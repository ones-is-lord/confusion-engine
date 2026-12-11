package dev.confusionengine.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Rainbow vortex drawn with Canvas paths, not a raster image. Rotation is slow
 * and the swirl sits at low alpha when used as a backdrop. With system
 * animations off it renders a single static frame.
 */
@Composable
fun RainbowSwirl(
    modifier: Modifier = Modifier,
    periodMillis: Int = 24_000,
    strokeWidth: Dp = 3.dp,
    alpha: Float = 0.4f,
    arms: Int = 3,
    animated: Boolean = true,
) {
    val reducedMotion = rememberReducedMotion()
    val spinning = animated && !reducedMotion
    val rotation = if (spinning) {
        val transition = rememberInfiniteTransition(label = "swirl")
        val angle by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = periodMillis, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "swirl-rotation",
        )
        angle
    } else {
        0f
    }

    Canvas(modifier) {
        drawRainbowSwirl(rotation, arms, strokeWidth.toPx(), alpha)
    }
}

private fun DrawScope.drawRainbowSwirl(
    rotation: Float,
    arms: Int,
    strokeWidth: Float,
    alpha: Float,
) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val maxRadius = min(size.width, size.height) / 2f
    val turns = 2.1f
    val steps = 96

    for (arm in 0 until arms) {
        val armOffset = arm * 360f / arms
        var previous: Offset? = null
        for (step in 0..steps) {
            val t = step.toFloat() / steps
            val angle = Math.toRadians((armOffset + rotation + t * turns * 360f).toDouble())
            val radius = maxRadius * (0.06f + 0.94f * t)
            val point = Offset(
                x = cx + radius * cos(angle).toFloat(),
                y = cy + radius * sin(angle).toFloat(),
            )
            previous?.let { start ->
                drawLine(
                    color = rainbowAt(t),
                    start = start,
                    end = point,
                    strokeWidth = strokeWidth * (0.35f + 0.65f * t),
                    cap = StrokeCap.Round,
                    alpha = alpha,
                )
            }
            previous = point
        }
    }
}

private fun rainbowAt(t: Float): Color {
    val scaled = (t * RAINBOW.size) % RAINBOW.size
    val index = scaled.toInt()
    return lerp(RAINBOW[index], RAINBOW[(index + 1) % RAINBOW.size], scaled - index)
}
