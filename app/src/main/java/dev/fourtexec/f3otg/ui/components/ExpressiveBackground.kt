package dev.fourtexec.f3otg.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun ExpressiveBackground(
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        colors.surface,
                        colors.surfaceContainerLow,
                        colors.surface,
                    ),
                ),
            ),
    ) {
        Box(
            modifier = Modifier
                .size(360.dp)
                .offset(x = 180.dp, y = (-140).dp)
                .background(
                    Brush.radialGradient(
                        listOf(colors.primary.copy(alpha = 0.20f), Color.Transparent),
                    ),
                    CircleShape,
                ),
        )
        Box(
            modifier = Modifier
                .size(280.dp)
                .align(Alignment.BottomStart)
                .offset(x = (-110).dp, y = 100.dp)
                .background(
                    Brush.radialGradient(
                        listOf(colors.tertiary.copy(alpha = 0.14f), Color.Transparent),
                    ),
                    CircleShape,
                ),
        )
        content()
    }
}
