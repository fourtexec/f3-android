package dev.fourtexec.f3otg.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import dev.fourtexec.f3otg.R
import dev.fourtexec.f3otg.probe.Verdict

data class VerdictVisuals(
    val label: String,
    val icon: ImageVector,
    val container: Color,
    val content: Color,
)

@Composable
fun verdictVisuals(verdict: Verdict): VerdictVisuals {
    val colors = MaterialTheme.colorScheme
    return when (verdict) {
        Verdict.GENUINE -> VerdictVisuals(
            label = stringResource(R.string.probe_result_genuine),
            icon = Icons.Rounded.CheckCircle,
            container = colors.secondaryContainer,
            content = colors.onSecondaryContainer,
        )

        Verdict.FAKE -> VerdictVisuals(
            label = stringResource(R.string.probe_result_fake),
            icon = Icons.Rounded.Warning,
            container = colors.errorContainer,
            content = colors.onErrorContainer,
        )

        Verdict.INCONCLUSIVE -> VerdictVisuals(
            label = stringResource(R.string.probe_result_inconclusive),
            icon = Icons.Rounded.Info,
            container = colors.tertiaryContainer,
            content = colors.onTertiaryContainer,
        )

        Verdict.ERROR -> VerdictVisuals(
            label = stringResource(R.string.probe_result_error),
            icon = Icons.Rounded.Error,
            container = colors.errorContainer,
            content = colors.onErrorContainer,
        )
    }
}

@Composable
fun VerdictBadge(verdict: Verdict) {
    val visuals = verdictVisuals(verdict)
    StatusChip(
        text = visuals.label,
        containerColor = visuals.container,
        contentColor = visuals.content,
        icon = visuals.icon,
    )
}
