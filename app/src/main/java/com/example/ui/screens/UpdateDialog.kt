package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.VortexEmber
import com.example.ui.theme.VortexTeal
import com.example.updater.AppUpdateInfo
import com.example.updater.UpdateDownloadState
import java.util.Locale

@Composable
fun UpdateDialog(
    update: AppUpdateInfo,
    downloadState: UpdateDownloadState,
    onDownloadUpdate: () -> Unit,
    onOpenDownloadPage: () -> Unit,
    onDismiss: () -> Unit
) {
    val isDownloading = downloadState is UpdateDownloadState.Downloading
    val canDismiss = !update.isMandatory && !isDownloading

    Dialog(
        onDismissRequest = { if (canDismiss) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = canDismiss,
            dismissOnClickOutside = canDismiss
        )
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, VortexEmber.copy(alpha = 0.4f), RoundedCornerShape(24.dp))
                .testTag("update_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(VortexEmber.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = "Update available",
                            tint = VortexEmber,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = update.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "v${update.currentVersion}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = VortexTeal,
                                modifier = Modifier.size(12.dp)
                            )
                            Surface(
                                color = VortexTeal.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "v${update.latestVersion}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = VortexTeal,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            if (update.releasedAt.isNotBlank()) {
                                Text(
                                    text = "• ${update.releasedAt}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "What's New",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Scrollable changelog box
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 72.dp, max = 220.dp)
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                            RoundedCornerShape(14.dp)
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp)
                    ) {
                        Text(
                            text = update.whatsNew,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("update_whats_new_text")
                        )
                    }
                }

                // Live download progress or status
                when (downloadState) {
                    is UpdateDownloadState.Downloading -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            val pct = downloadState.progressPercent
                            if (pct != null) {
                                LinearProgressIndicator(
                                    progress = { pct / 100f },
                                    color = VortexEmber,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                )
                                Text(
                                    text = "Downloading update… $pct% (${formatMb(downloadState.downloadedBytes)} / ${formatMb(downloadState.totalBytes)})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = VortexEmber
                                )
                            } else {
                                LinearProgressIndicator(
                                    color = VortexEmber,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                )
                                Text(
                                    text = "Downloading update… ${formatMb(downloadState.downloadedBytes)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = VortexEmber
                                )
                            }
                        }
                    }
                    is UpdateDownloadState.NeedsInstallPermission -> {
                        Surface(
                            color = VortexEmber.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Security,
                                    contentDescription = null,
                                    tint = VortexEmber,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Allow \"Install unknown apps\" for Vortex to install the downloaded update automatically.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    is UpdateDownloadState.Ready -> {
                        val locationNote = if (downloadState.savedToDownloads) {
                            "Ready to install (also saved in Downloads/Vortex/${downloadState.fileName})."
                        } else {
                            "Ready to install. Tap below if the system prompt did not appear."
                        }
                        Text(
                            text = locationNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = VortexTeal
                        )
                    }
                    is UpdateDownloadState.Error -> {
                        Text(
                            text = downloadState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusDanger
                        )
                    }
                    UpdateDownloadState.Idle -> Unit
                }

                // Actions
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = onDownloadUpdate,
                        enabled = !isDownloading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = VortexEmber,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("download_update_button")
                    ) {
                        Icon(
                            imageVector = when (downloadState) {
                                is UpdateDownloadState.Ready,
                                is UpdateDownloadState.NeedsInstallPermission -> Icons.Rounded.InstallMobile
                                else -> Icons.Rounded.Download
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when (downloadState) {
                                is UpdateDownloadState.Downloading -> "Downloading…"
                                is UpdateDownloadState.NeedsInstallPermission -> "Allow & Install Update"
                                is UpdateDownloadState.Ready -> "Install Update"
                                is UpdateDownloadState.Error -> "Retry Download"
                                UpdateDownloadState.Idle -> "Download & Install"
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    if (downloadState is UpdateDownloadState.Error) {
                        TextButton(
                            onClick = onOpenDownloadPage,
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .testTag("open_update_link_button")
                        ) {
                            Text(
                                text = "Open Download Link in Browser",
                                color = VortexTeal
                            )
                        }
                    }

                    if (canDismiss) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .testTag("update_later_button")
                        ) {
                            Text(
                                text = "Later",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatMb(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}
