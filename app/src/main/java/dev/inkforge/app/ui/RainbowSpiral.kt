package dev.inkforge.app.ui

import androidx.compose.animation.core.LinearAnimationSpec
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Rainbow-colored spiral that spins. Shown while a generation or other
 * long-running task is in progress.
 */
@Composable
fun RainbowSpiral(visible: Boolean) {
    if (!visible) return
    val transition = rememberInfiniteTransition(label = "rainbow-spiral")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        animationSpec = infiniteRepeatable(LinearAnimationSpec(), RepeatMode.Restart),
    )
    Canvas(modifier = Modifier.size(120.dp)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val maxR = min(size.width, size.height) / 2f
        val turns = 3f
        val steps = 240
        var path = Path()
        for (i in 0..steps) {
            val t = (i.toFloat() / steps) * turns * 2 * PI + rotation
            val r = (i.toFloat() / steps) * maxR
            val x = cx + r * cos(t)
            val y = cy + r * sin(t)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            brush = Brush.sweepGradient(*RAINBOW.toTypedArray()),
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}
