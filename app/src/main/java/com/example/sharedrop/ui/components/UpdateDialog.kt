package com.example.sharedrop.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.sharedrop.core.FileUtils
import com.example.sharedrop.update.AppUpdateInfo
import com.example.sharedrop.update.UpdateDownloadState
import com.example.ui.theme.ShareDropRadius
import com.example.ui.theme.ShareDropSpacing
import com.example.ui.theme.ShareDropThemeTokens
import com.example.ui.theme.tabular

/**
 * In-app update dialog that fetches the GitHub Release APK directly inside RimiWire Send
 * with live download progress and triggers Android's package installer when ready.
 */
@Composable
fun UpdateAvailableDialog(
    info: AppUpdateInfo,
    downloadState: UpdateDownloadState = UpdateDownloadState.Idle,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit = {},
    onInstallUpdate: () -> Unit = {},
    onLater: () -> Unit,
    onSkipVersion: () -> Unit
) {
    val extra = ShareDropThemeTokens.colors
    val isDownloading = downloadState is UpdateDownloadState.Downloading
    val hasApk = !info.apkDownloadUrl.isNullOrBlank()

    val badgeIcon = when (downloadState) {
        is UpdateDownloadState.ReadyToInstall -> Icons.Outlined.CheckCircle
        is UpdateDownloadState.Error -> Icons.Outlined.ErrorOutline
        else -> Icons.Outlined.SystemUpdate
    }
    val badgeColor = when (downloadState) {
        is UpdateDownloadState.ReadyToInstall -> extra.success
        is UpdateDownloadState.Error -> extra.error
        else -> MaterialTheme.colorScheme.primary
    }
    val titleText = when (downloadState) {
        is UpdateDownloadState.Downloading -> "Downloading update…"
        is UpdateDownloadState.ReadyToInstall -> "Ready to install"
        is UpdateDownloadState.Error -> "Download failed"
        UpdateDownloadState.Idle -> "Update available"
    }

    AlertDialog(
        onDismissRequest = { if (!isDownloading) onLater() },
        properties = DialogProperties(
            dismissOnBackPress = !isDownloading,
            dismissOnClickOutside = !isDownloading
        ),
        containerColor = extra.surfaceElevated,
        shape = RoundedCornerShape(ShareDropRadius.card),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(badgeColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = badgeIcon,
                        contentDescription = titleText,
                        tint = badgeColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "v${BuildConfig.VERSION_NAME} → ${info.tagName}",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = badgeColor
                    )
                }
            }
        },
        text = {
            when (downloadState) {
                is UpdateDownloadState.Downloading -> {
                    val hasKnownTotal = downloadState.totalBytes > 0L
                    val targetFraction = if (hasKnownTotal) {
                        (downloadState.downloadedBytes.toFloat() / downloadState.totalBytes.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    val animatedProgress by animateFloatAsState(
                        targetValue = targetFraction,
                        animationSpec = tween(durationMillis = 150),
                        label = "updateDownloadProgress"
                    )
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)
                    ) {
                        Text(
                            text = "Downloading inside RimiWire Send. You don't need to leave the app.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (hasKnownTotal) {
                            LinearProgressIndicator(
                                progress = { animatedProgress },
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .testTag("update_progress_bar")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${downloadState.percent}%",
                                    style = MaterialTheme.typography.labelLarge.tabular(),
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "${FileUtils.formatBytes(downloadState.downloadedBytes)} / ${FileUtils.formatBytes(downloadState.totalBytes)}",
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            LinearProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(999.dp))
                            )
                            Text(
                                text = "Downloaded ${FileUtils.formatBytes(downloadState.downloadedBytes)}",
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                is UpdateDownloadState.ReadyToInstall -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.sm)
                    ) {
                        Text(
                            text = "RimiWire Send ${info.tagName} has finished downloading.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Tap Install below to update now. If Android asks, allow installing apps from RimiWire Send.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                is UpdateDownloadState.Error -> {
                    Text(
                        text = downloadState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                UpdateDownloadState.Idle -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)
                    ) {
                        if (info.apkSizeBytes != null && info.apkSizeBytes > 0L) {
                            Surface(
                                shape = RoundedCornerShape(ShareDropRadius.chip),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = "APK size: ${FileUtils.formatBytes(info.apkSizeBytes)}",
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                        if (!hasApk) {
                            Text(
                                text = "This release doesn't include a direct APK file yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = extra.warning
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        Text(
                            text = "What's new",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 180.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = info.releaseNotes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        TextButton(
                            onClick = onSkipVersion,
                            modifier = Modifier
                                .align(Alignment.Start)
                                .testTag("update_skip_button")
                        ) {
                            Text(
                                text = "Skip this version",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            when (downloadState) {
                is UpdateDownloadState.Downloading -> {
                    TextButton(
                        onClick = onCancelDownload,
                        modifier = Modifier.testTag("update_cancel_button")
                    ) {
                        Text("Cancel")
                    }
                }
                is UpdateDownloadState.ReadyToInstall -> {
                    PrimaryButton(
                        text = "Install",
                        onClick = onInstallUpdate,
                        modifier = Modifier.testTag("update_install_button")
                    )
                }
                is UpdateDownloadState.Error -> {
                    PrimaryButton(
                        text = "Retry",
                        onClick = onDownload,
                        modifier = Modifier.testTag("update_retry_button")
                    )
                }
                UpdateDownloadState.Idle -> {
                    PrimaryButton(
                        text = "Update now",
                        enabled = hasApk,
                        onClick = onDownload,
                        modifier = Modifier.testTag("update_download_button")
                    )
                }
            }
        },
        dismissButton = {
            when (downloadState) {
                is UpdateDownloadState.Downloading -> {}
                is UpdateDownloadState.ReadyToInstall -> {
                    TextButton(onClick = onLater) { Text("Later") }
                }
                is UpdateDownloadState.Error -> {
                    TextButton(onClick = onLater) { Text("Close") }
                }
                UpdateDownloadState.Idle -> {
                    TextButton(
                        onClick = onLater,
                        modifier = Modifier.testTag("update_later_button")
                    ) {
                        Text("Later")
                    }
                }
            }
        }
    )
}
