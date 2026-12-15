package dev.fourtexec.f3otg.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.fourtexec.f3otg.R
import dev.fourtexec.f3otg.data.ProbeRecord
import dev.fourtexec.f3otg.probe.ProbeMath
import dev.fourtexec.f3otg.ui.MainViewModel
import dev.fourtexec.f3otg.ui.components.EmptyState
import dev.fourtexec.f3otg.ui.components.ExpressiveCard
import dev.fourtexec.f3otg.ui.components.ExpressiveTopBar
import dev.fourtexec.f3otg.ui.components.IconBubble
import dev.fourtexec.f3otg.ui.components.LabeledValue
import dev.fourtexec.f3otg.ui.components.StatTile
import dev.fourtexec.f3otg.ui.components.VerdictBadge
import dev.fourtexec.f3otg.ui.components.verdictVisuals
import dev.fourtexec.f3otg.ui.theme.expressiveSpring
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(viewModel: MainViewModel) {
    val records by viewModel.records.collectAsStateWithLifecycle()
    var showClearDialog by rememberSaveable { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        ExpressiveTopBar(
            title = stringResource(R.string.history_title),
            actions = {
                IconButton(
                    onClick = { showClearDialog = true },
                    enabled = records.isNotEmpty(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = stringResource(R.string.history_clear),
                    )
                }
            },
        )

        if (records.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.History,
                title = stringResource(R.string.history_empty_title),
                body = stringResource(R.string.history_empty_body),
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(20.dp),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Text(
                        text = stringResource(R.string.history_count, records.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                items(records, key = { it.id }) { record ->
                    HistoryCard(
                        record = record,
                        onDelete = { viewModel.deleteRecord(record.id) },
                    )
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(stringResource(R.string.history_clear)) },
            text = { Text(stringResource(R.string.history_clear_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearHistory()
                        showClearDialog = false
                    },
                ) {
                    Text(stringResource(R.string.action_clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun HistoryCard(
    record: ProbeRecord,
    onDelete: () -> Unit,
) {
    var expanded by rememberSaveable(record.id) { mutableStateOf(false) }
    val visuals = verdictVisuals(record.verdict)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded },
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier
                .animateContentSize(expressiveSpring())
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBubble(
                    icon = visuals.icon,
                    containerColor = visuals.container,
                    contentColor = visuals.content,
                    size = 48,
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = record.deviceName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = DateFormat.getDateTimeInstance(
                            DateFormat.MEDIUM,
                            DateFormat.SHORT,
                        ).format(Date(record.timestamp)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = stringResource(R.string.action_delete),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(
                    label = stringResource(R.string.label_announced),
                    value = ProbeMath.formatBytes(record.announcedBytes),
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    label = stringResource(R.string.label_usable),
                    value = ProbeMath.formatBytes(record.usableBytes),
                    modifier = Modifier.weight(1f),
                    accent = visuals.content,
                )
            }

            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                VerdictBadge(record.verdict)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(record.mode.labelRes),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                Icon(
                    imageVector = if (expanded) {
                        Icons.Rounded.ExpandLess
                    } else {
                        Icons.Rounded.ExpandMore
                    },
                    contentDescription = stringResource(
                        if (expanded) R.string.action_hide_details else R.string.action_show_details,
                    ),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }

            if (expanded) {
                Spacer(Modifier.height(14.dp))
                ExpressiveCard(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    LabeledValue(
                        label = stringResource(R.string.label_cache),
                        value = ProbeMath.formatBytes(record.cacheBytes),
                    )
                    Spacer(Modifier.height(7.dp))
                    LabeledValue(
                        label = stringResource(R.string.label_module),
                        value = record.moduleBytes?.let { ProbeMath.formatBytes(it) }
                            ?: stringResource(R.string.label_none),
                    )
                    Spacer(Modifier.height(7.dp))
                    LabeledValue(
                        label = stringResource(R.string.label_block_size),
                        value = "${record.blockSize} B",
                    )
                    Spacer(Modifier.height(7.dp))
                    LabeledValue(
                        label = stringResource(R.string.label_wrap),
                        value = "2^${record.wrap}",
                    )
                    Spacer(Modifier.height(7.dp))
                    LabeledValue(
                        label = stringResource(R.string.label_seq_write),
                        value = ProbeMath.formatSpeed(record.seqWrite),
                    )
                    Spacer(Modifier.height(7.dp))
                    LabeledValue(
                        label = stringResource(R.string.label_rand_write),
                        value = ProbeMath.formatSpeed(record.randWrite),
                    )
                    Spacer(Modifier.height(7.dp))
                    LabeledValue(
                        label = stringResource(R.string.label_rand_read),
                        value = ProbeMath.formatSpeed(record.randRead),
                    )
                    Spacer(Modifier.height(7.dp))
                    LabeledValue(
                        label = stringResource(R.string.label_duration),
                        value = ProbeMath.formatDuration(record.durationMs),
                    )
                    val error = record.error
                    if (error != null) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}
