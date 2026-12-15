package dev.fourtexec.f3otg.ui.components

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.fourtexec.f3otg.ui.theme.expressiveSpring
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }
}

@Composable
fun WavyProgress(
    progress: Float,
    indeterminate: Boolean,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
) {
    val reducedMotion = rememberReducedMotion()
    val transition = rememberInfiniteTransition(label = "wavy-progress")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "phase",
    )
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = expressiveSpring(),
        label = "progress",
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(20.dp),
    ) {
        val strokeWidth = 7.dp.toPx()
        val centerY = size.height / 2f
        val amplitude = 3.2.dp.toPx()
        val wavelength = 28.dp.toPx()
        val wavePhase = if (reducedMotion) 0f else phase

        drawLine(
            color = trackColor,
            start = Offset(0f, centerY),
            end = Offset(size.width, centerY),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )

        val endX = if (indeterminate) {
            size.width * 0.34f
        } else {
            size.width * animatedProgress
        }
        if (endX <= 0f) return@Canvas

        val path = Path()
        var x = 0f
        val step = 2.dp.toPx()
        while (x <= endX) {
            val y = centerY + sin((x / wavelength) * 2f * PI.toFloat() + wavePhase) * amplitude
            if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
            x += step
        }

        drawPath(
            path = path,
            color = color,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
        )

        val endY = centerY + sin((endX / wavelength) * 2f * PI.toFloat() + wavePhase) * amplitude
        drawCircle(color = color, radius = strokeWidth / 2f, center = Offset(endX, endY))
    }
}
