package dev.fourtexec.f3otg.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring

/** Spatial motion: gentle settle, no rubber-banding. */
fun <T> expressiveSpring(): androidx.compose.animation.core.SpringSpec<T> =
    spring(
        dampingRatio = 0.9f,
        stiffness = Spring.StiffnessMedium,
    )

/** Effects motion: critically damped, strictly no overshoot. */
fun <T> effectsSpring(): androidx.compose.animation.core.SpringSpec<T> =
    spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessHigh,
    )
