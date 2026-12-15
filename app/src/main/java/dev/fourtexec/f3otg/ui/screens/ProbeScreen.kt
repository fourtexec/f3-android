package dev.fourtexec.f3otg.ui.screens

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.fourtexec.f3otg.R
import dev.fourtexec.f3otg.probe.ProbeConfig
import dev.fourtexec.f3otg.probe.ProbeController
import dev.fourtexec.f3otg.probe.ProbeMath
import dev.fourtexec.f3otg.probe.ProbeMode
import dev.fourtexec.f3otg.probe.ProbeProgress
import dev.fourtexec.f3otg.probe.ProbeResult
import dev.fourtexec.f3otg.probe.ProbeRunState
import dev.fourtexec.f3otg.probe.Verdict
import dev.fourtexec.f3otg.ui.MainViewModel
import dev.fourtexec.f3otg.ui.components.ExpressiveCard
import dev.fourtexec.f3otg.ui.components.ExpressiveTopBar
import dev.fourtexec.f3otg.ui.components.LabeledValue
import dev.fourtexec.f3otg.ui.components.LogConsole
import dev.fourtexec.f3otg.ui.components.StatTile
import dev.fourtexec.f3otg.ui.components.StatusChip
import dev.fourtexec.f3otg.ui.components.WavyProgress
import dev.fourtexec.f3otg.ui.components.verdictVisuals
import dev.fourtexec.f3otg.usb.UsbDrive
import kotlinx.coroutines.launch

@Composable
fun ProbeScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onProbeAgain: () -> Unit,
) {
    val context = LocalContext.current
    val selectedDrive by viewModel.selectedDrive.collectAsStateWithLifecycle()
    val runState by ProbeController.state.collectAsStateWithLifecycle()

    BackHandler(onBack = onBack)

    Column(modifier = Modifier.fillMaxSize()) {
        ExpressiveTopBar(
            title = stringResource(R.string.probe_title),
            onBack = onBack,
        )

        when (val state = runState) {
            is ProbeRunState.Running -> RunningContent(
                state = state,
                onCancel = { ProbeController.cancel(context) },
            )

            is ProbeRunState.Completed -> CompletedContent(
                result = state.result,
                onShare = {
                    shareResult(context, state.result, state.record.deviceName)
                },
                onProbeAgain = onProbeAgain,
            )

            is ProbeRunState.Failed -> FailedContent(
                message = state.message,
                onRetry = onProbeAgain,
            )

            is ProbeRunState.Cancelled -> CancelledContent(
                onRetry = onProbeAgain,
            )

            ProbeRunState.Idle -> {
                val drive = selectedDrive
                if (drive == null) {
                    NoDeviceContent()
                } else {
                    ConfigContent(
                        viewModel = viewModel,
                        drive = drive,
                    )
                }
            }
        }
    }
}

@Composable
private fun ConfigContent(
    viewModel: MainViewModel,
    drive: UsbDrive,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var modeName by rememberSaveable { mutableStateOf(ProbeMode.BALANCED.name) }
    var timeoutSeconds by rememberSaveable { mutableIntStateOf(10) }
    var acknowledged by rememberSaveable { mutableStateOf(false) }
    var starting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val mode = ProbeMode.valueOf(modeName)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            DeviceSummary(drive)
        }

        item {
            ExpressiveCard(containerColor = MaterialTheme.colorScheme.errorContainer) {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.home_safety_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.probe_start_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }
        }

        item {
            ExpressiveCard {
                Text(
                    text = stringResource(R.string.probe_config),
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ProbeMode.entries.forEach { candidate ->
                        FilterChip(
                            selected = candidate == mode,
                            onClick = {
                                modeName = candidate.name
                                timeoutSeconds = candidate.defaultTimeoutMs / 1000
                            },
                            label = { Text(stringResource(candidate.labelRes)) },
                            leadingIcon = if (candidate == mode) {
                                {
                                    Icon(
                                        imageVector = Icons.Rounded.Bolt,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            } else {
                                null
                            },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(mode.descriptionRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            ExpressiveCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.probe_timeout),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    StatusChip(
                        text = stringResource(R.string.probe_timeout_value, timeoutSeconds),
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = timeoutSeconds.toFloat(),
                    onValueChange = { timeoutSeconds = it.toInt().coerceIn(5, 15) },
                    valueRange = 5f..15f,
                    steps = 9,
                )
                Text(
                    text = stringResource(R.string.probe_timeout_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { acknowledged = !acknowledged },
                verticalAlignment = Alignment.Top,
            ) {
                Checkbox(
                    checked = acknowledged,
                    onCheckedChange = { acknowledged = it },
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.probe_ack),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        }

        if (error != null) {
            item {
                Text(
                    text = error ?: "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }

        item {
            Button(
                onClick = {
                    error = null
                    starting = true
                    scope.launch {
                        val device = viewModel.findDevice(drive)
                        if (device == null) {
                            error = context.getString(R.string.error_disconnected)
                            starting = false
                            return@launch
                        }
                        val granted = viewModel.ensurePermission(drive)
                        if (!granted) {
                            error = context.getString(R.string.error_permission)
                            starting = false
                            return@launch
                        }
                        val config = ProbeConfig(
                            mode = mode,
                            timeoutMs = timeoutSeconds * 1000,
                            maxCacheScanBytes = mode.maxCacheScanBytes,
                            samplingMax = mode.samplingMax,
                        )
                        ProbeController.start(context, drive, config)
                        starting = false
                    }
                },
                enabled = acknowledged && !starting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (starting) {
                        stringResource(R.string.notification_preparing)
                    } else {
                        stringResource(R.string.probe_start)
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

@Composable
private fun DeviceSummary(drive: UsbDrive) {
    ExpressiveCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(52.dp),
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Usb,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = drive.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = stringResource(R.string.home_vid_pid, drive.vendorHex, drive.productHex),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val serial = drive.serial?.takeIf { it.isNotBlank() }
                if (serial != null) {
                    Text(
                        text = stringResource(R.string.home_serial, serial),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun RunningContent(
    state: ProbeRunState.Running,
    onCancel: () -> Unit,
) {
    val progress = state.progress
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            ExpressiveCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                Text(
                    text = stringResource(R.string.probe_running),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = state.drive.displayName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = stringResource(progress.phase.labelRes),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.height(10.dp))
                WavyProgress(
                    progress = progress.fraction,
                    indeterminate = progress.indeterminate,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.18f),
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = progress.detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                val rangeStart = progress.rangeStart
                val rangeEnd = progress.rangeEnd
                if (rangeStart != null && rangeEnd != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(
                            R.string.probe_range,
                            ProbeMath.formatBytes(rangeStart),
                            ProbeMath.formatBytes(rangeEnd),
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }

        item {
            ProgressStats(progress)
        }

        item {
            LogConsole(lines = progress.log)
        }

        item {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Stop,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.probe_cancel),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

@Composable
private fun ProgressStats(progress: ProbeProgress) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(
                label = stringResource(R.string.probe_blocks_written),
                value = ProbeMath.formatBytes(progress.writtenBytes),
                icon = Icons.Rounded.Storage,
                modifier = Modifier.weight(1f),
            )
            StatTile(
                label = stringResource(R.string.probe_blocks_read),
                value = ProbeMath.formatBytes(progress.readBytes),
                icon = Icons.Rounded.Shield,
                modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(
                label = stringResource(R.string.probe_speed),
                value = ProbeMath.formatSpeed(progress.speedBytesPerSecond),
                icon = Icons.Rounded.Speed,
                modifier = Modifier.weight(1f),
            )
            StatTile(
                label = stringResource(R.string.probe_elapsed),
                value = ProbeMath.formatDuration(progress.elapsedMs),
                icon = Icons.Rounded.Timer,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun CompletedContent(
    result: ProbeResult,
    onShare: () -> Unit,
    onProbeAgain: () -> Unit,
) {
    val visuals = verdictVisuals(result.verdict)
    val body = when (result.verdict) {
        Verdict.GENUINE -> stringResource(R.string.probe_result_genuine_body)
        Verdict.FAKE -> stringResource(R.string.probe_result_fake_body)
        else -> stringResource(R.string.probe_result_error_body)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            ExpressiveCard(containerColor = visuals.container) {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = visuals.icon,
                        contentDescription = null,
                        tint = visuals.content,
                        modifier = Modifier.size(36.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = visuals.label,
                            style = MaterialTheme.typography.headlineSmall,
                            color = visuals.content,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = body,
                            style = MaterialTheme.typography.bodyMedium,
                            color = visuals.content,
                        )
                        val error = result.error
                        if (error != null) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = error,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                ),
                                color = visuals.content,
                            )
                        }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(
                        label = stringResource(R.string.probe_result_announced),
                        value = ProbeMath.formatBytes(result.announcedBytes),
                        icon = Icons.Rounded.Usb,
                        modifier = Modifier.weight(1f),
                    )
                    StatTile(
                        label = stringResource(R.string.probe_result_usable),
                        value = ProbeMath.formatBytes(result.usableBytes),
                        icon = Icons.Rounded.Shield,
                        modifier = Modifier.weight(1f),
                        accent = visuals.content,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(
                        label = stringResource(R.string.probe_result_cache),
                        value = ProbeMath.formatBytes(result.cacheBytes),
                        icon = Icons.Rounded.Storage,
                        modifier = Modifier.weight(1f),
                    )
                    StatTile(
                        label = stringResource(R.string.probe_result_module),
                        value = result.moduleBytes?.let { ProbeMath.formatBytes(it) }
                            ?: stringResource(R.string.label_none),
                        icon = Icons.Rounded.Science,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(
                        label = stringResource(R.string.probe_result_block),
                        value = "${result.blockSize} B",
                        icon = Icons.Rounded.Storage,
                        modifier = Modifier.weight(1f),
                    )
                    StatTile(
                        label = stringResource(R.string.probe_result_duration),
                        value = ProbeMath.formatDuration(result.durationMs),
                        icon = Icons.Rounded.Timer,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        item {
            ExpressiveCard {
                LabeledValue(
                    label = stringResource(R.string.label_seq_write),
                    value = ProbeMath.formatSpeed(result.seqWriteBytesPerSecond),
                )
                Spacer(Modifier.height(8.dp))
                LabeledValue(
                    label = stringResource(R.string.label_rand_write),
                    value = ProbeMath.formatSpeed(result.randWriteBytesPerSecond),
                )
                Spacer(Modifier.height(8.dp))
                LabeledValue(
                    label = stringResource(R.string.label_rand_read),
                    value = ProbeMath.formatSpeed(result.randReadBytesPerSecond),
                )
                Spacer(Modifier.height(8.dp))
                LabeledValue(
                    label = stringResource(R.string.probe_result_wrap),
                    value = "2^${result.wrap}",
                )
            }
        }

        item {
            LogConsole(lines = result.log)
        }

        item {
            Button(
                onClick = onShare,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(18.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.probe_result_share),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }

        item {
            OutlinedButton(
                onClick = onProbeAgain,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(18.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.probe_result_again),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

@Composable
private fun FailedContent(
    message: String,
    onRetry: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            ExpressiveCard(containerColor = MaterialTheme.colorScheme.errorContainer) {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(34.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.probe_result_error),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.probe_result_error_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }
        }

        item {
            Button(
                onClick = onRetry,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(18.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.action_retry),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

@Composable
private fun CancelledContent(onRetry: () -> Unit) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            ExpressiveCard(containerColor = MaterialTheme.colorScheme.tertiaryContainer) {
                Text(
                    text = stringResource(R.string.probe_cancelled),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.probe_cancelled_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
        }

        item {
            Button(
                onClick = onRetry,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(18.dp),
            ) {
                Text(
                    text = stringResource(R.string.action_retry),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

@Composable
private fun NoDeviceContent() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Rounded.Usb,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(48.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.probe_error_no_device),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun shareResult(context: Context, result: ProbeResult, deviceName: String) {
    val verdict = when (result.verdict) {
        Verdict.GENUINE -> context.getString(R.string.probe_result_genuine)
        Verdict.FAKE -> context.getString(R.string.probe_result_fake)
        Verdict.INCONCLUSIVE -> context.getString(R.string.probe_result_inconclusive)
        Verdict.ERROR -> context.getString(R.string.probe_result_error)
    }
    val text = context.getString(
        R.string.probe_share_text,
        deviceName,
        ProbeMath.formatBytes(result.announcedBytes),
        ProbeMath.formatBytes(result.usableBytes),
        verdict,
        ProbeMath.formatBytes(result.cacheBytes),
        result.moduleBytes?.let { ProbeMath.formatBytes(it) }
            ?: context.getString(R.string.label_none),
        result.blockSize,
        ProbeMath.formatSpeed(result.seqWriteBytesPerSecond),
        ProbeMath.formatSpeed(result.randWriteBytesPerSecond),
        ProbeMath.formatSpeed(result.randReadBytesPerSecond),
        ProbeMath.formatDuration(result.durationMs),
    )
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.probe_share_subject))
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching {
        context.startActivity(
            Intent.createChooser(intent, context.getString(R.string.probe_result_share)),
        )
    }
}
