package org.ekusa.ekusapp.core.design

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import org.ekusa.ekusapp.R

@Composable
fun EkusLoadingIndicator(modifier: Modifier = Modifier, message: String = "Getting things ready") {
    if (ThemePreference.reducedMotion) {
        Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
            Image(painterResource(R.drawable.ekusa_logo), "EKUSA", Modifier.size(88.dp))
            Spacer(Modifier.height(18.dp))
            Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val transition = rememberInfiniteTransition(label = "ekusa-loading")
    val rotation = transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1500)),
        label = "brand-ring-rotation",
    )
    val pulse = transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "brand-logo-pulse",
    )

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(132.dp)) {
            Canvas(Modifier.size(116.dp).graphicsLayer { rotationZ = rotation.value }) {
                val stroke = 4.dp.toPx()
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = EkusBrandColors.loginGradient,
                        center = Offset(size.width / 2f, size.height / 2f),
                    ),
                    startAngle = 16f,
                    sweepAngle = 292f,
                    useCenter = false,
                    topLeft = Offset(stroke / 2f, stroke / 2f),
                    size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
            Image(
                painter = painterResource(R.drawable.ekusa_logo),
                contentDescription = "EKUSA",
                modifier = Modifier.size(88.dp).graphicsLayer {
                    scaleX = pulse.value
                    scaleY = pulse.value
                },
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}
