package org.ekusa.ekusapp.core.design

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.cos
import kotlin.math.sin

/** A small animated sparkle mark used for creation actions. */
@Composable
fun CreateSpark(modifier: Modifier = Modifier, tint: Color, active: Boolean = false) {
    val phase: Float
    val pulse: Float
    if (ThemePreference.reducedMotion || !active) {
        phase = 0f
        pulse = 1f
    } else {
        val motion = rememberInfiniteTransition(label = "Create sparkle")
        phase = motion.animateFloat(0f, 360f, infiniteRepeatable(tween(7000, easing = LinearEasing)), label = "Orbit").value
        pulse = motion.animateFloat(.92f, 1.06f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "Pulse").value
    }
    Canvas(modifier) {
        val center = Offset(size.width / 2, size.height / 2)
        val r = size.minDimension / 2
        fun sparkle(at: Offset, radius: Float, color: Color) {
            val p = Path().apply {
                moveTo(at.x, at.y - radius)
                quadraticTo(at.x + radius * .12f, at.y - radius * .12f, at.x + radius, at.y)
                quadraticTo(at.x + radius * .12f, at.y + radius * .12f, at.x, at.y + radius)
                quadraticTo(at.x - radius * .12f, at.y + radius * .12f, at.x - radius, at.y)
                quadraticTo(at.x - radius * .12f, at.y - radius * .12f, at.x, at.y - radius)
                close()
            }
            drawPath(p, color)
        }
        rotate(if (active) sin(phase * Math.PI / 180).toFloat() * 12f else 0f, center) {
            sparkle(center, r * .68f * if (active) pulse else 1f, tint)
        }
        val angle = (phase * Math.PI / 180).toFloat()
        val dot = Offset(center.x + cos(angle) * r * .85f, center.y + sin(angle) * r * .85f)
        drawCircle(tint.copy(alpha = .8f), r * .085f, dot)
        sparkle(Offset(center.x + r * .64f, center.y - r * .65f), r * .20f, tint)
    }
}

