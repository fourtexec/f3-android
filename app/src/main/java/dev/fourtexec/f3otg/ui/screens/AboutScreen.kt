package dev.fourtexec.f3otg.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.fourtexec.f3otg.BuildConfig
import dev.fourtexec.f3otg.R
import dev.fourtexec.f3otg.ui.components.ExpressiveCard
import dev.fourtexec.f3otg.ui.components.ExpressiveTopBar
import dev.fourtexec.f3otg.ui.components.IconBubble
import dev.fourtexec.f3otg.ui.components.StatusChip

@Composable
fun AboutScreen() {
    val context = LocalContext.current

    Column(modifier = Modifier.fillMaxSize()) {
        ExpressiveTopBar(title = stringResource(R.string.about_title))

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(88.dp),
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Usb,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(44.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "F3 OTG",
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.about_tagline),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusChip(
                            text = stringResource(
                                R.string.about_version,
                                BuildConfig.VERSION_NAME,
                            ),
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        StatusChip(
                            text = "GPL-3.0",
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            icon = Icons.Rounded.Gavel,
                        )
                    }
                }
            }

            item {
                InfoCard(
                    icon = Icons.Rounded.Usb,
                    title = stringResource(R.string.about_title),
                    body = stringResource(R.string.about_body),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                )
            }

            item {
                InfoCard(
                    icon = Icons.Rounded.Shield,
                    title = stringResource(R.string.about_safety_title),
                    body = stringResource(R.string.about_safety_body),
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                )
            }

            item {
                InfoCard(
                    icon = Icons.Rounded.Code,
                    title = stringResource(R.string.about_native_title),
                    body = stringResource(R.string.about_native_body),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                )
            }

            item {
                InfoCard(
                    icon = Icons.Rounded.Science,
                    title = stringResource(R.string.about_algorithm_title),
                    body = stringResource(R.string.about_algorithm_body),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                )
            }

            item {
                InfoCard(
                    icon = Icons.Rounded.Gavel,
                    title = stringResource(R.string.about_license_title),
                    body = stringResource(R.string.about_license_body),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                )
            }

            item {
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://github.com/FourTExec/f3-android"),
                                ),
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp),
                    shape = MaterialTheme.shapes.large,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.about_source),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = stringResource(R.string.about_source_url),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoCard(
    icon: ImageVector,
    title: String,
    body: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
) {
    ExpressiveCard(containerColor = containerColor) {
        Row(verticalAlignment = Alignment.Top) {
            IconBubble(
                icon = icon,
                containerColor = contentColor.copy(alpha = 0.12f),
                contentColor = contentColor,
                size = 44,
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = contentColor,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentColor,
                )
            }
        }
    }
}
