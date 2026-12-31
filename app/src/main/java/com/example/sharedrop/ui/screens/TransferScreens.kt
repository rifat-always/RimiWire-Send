package com.example.sharedrop.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.sharedrop.core.FileUtils
import com.example.sharedrop.domain.TransferDirection
import com.example.sharedrop.domain.TransferProgressItem
import com.example.sharedrop.domain.TransferStatus
import com.example.sharedrop.ui.components.AppTopBar
import com.example.sharedrop.ui.components.CenteredContentColumn
import com.example.sharedrop.ui.components.ConfirmDialog
import com.example.sharedrop.ui.components.ErrorState
import com.example.sharedrop.ui.components.PrimaryButton
import com.example.sharedrop.ui.components.SecondaryButton
import com.example.sharedrop.ui.components.TransferProgressPanel
import com.example.ui.theme.ShareDropRadius
import com.example.ui.theme.ShareDropSpacing
import com.example.ui.theme.ShareDropThemeTokens
import com.example.ui.theme.tabular

@Composable
fun TransferProgressScreen(
    transfer: TransferProgressItem?,
    onPause: () -> Unit = {},
    onResume: () -> Unit = {},
    onCancel: () -> Unit,
    onCompleted: (String) -> Unit,
    onFailed: (String) -> Unit,
    onBack: () -> Unit
) {
    var showCancelConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(transfer?.status) {
        when (transfer?.status) {
            TransferStatus.COMPLETED -> onCompleted(transfer.transferId)
            TransferStatus.FAILED -> onFailed(transfer.transferId)
            TransferStatus.CANCELLED -> onBack()
            else -> {}
        }
    }

    if (showCancelConfirm) {
        ConfirmDialog(
            title = "Cancel transfer?",
            message = "This transfer is still in progress. Stopping now will discard any incomplete data.",
            confirmLabel = "Cancel transfer",
            dismissLabel = "Keep going",
            onConfirm = {
                showCancelConfirm = false
                onCancel()
            },
            onDismiss = { showCancelConfirm = false }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CenteredContentColumn(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = ShareDropSpacing.major)
            ) {
                AppTopBar(
                    title = if (transfer?.direction == TransferDirection.RECEIVE) "Receiving files" else "Sending files",
                    onBack = {
                        if (transfer?.status == TransferStatus.IN_PROGRESS || transfer?.status == TransferStatus.PAIRING) {
                            showCancelConfirm = true
                        } else {
                            onBack()
                        }
                    }
                )

                if (transfer == null) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "No active transfer.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    return@Column
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = ShareDropSpacing.screen),
                    verticalArrangement = Arrangement.Center
                ) {
                    TransferProgressPanel(transfer = transfer)
                }

                val canPauseOrResume = transfer.direction == TransferDirection.SEND &&
                    (transfer.status == TransferStatus.IN_PROGRESS || transfer.status == TransferStatus.PAUSED)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = ShareDropSpacing.screen),
                    horizontalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)
                ) {
                    SecondaryButton(
                        text = if (canPauseOrResume) "Cancel" else "Cancel transfer",
                        onClick = { showCancelConfirm = true },
                        modifier = Modifier.weight(1f)
                    )
                    if (canPauseOrResume) {
                        val isPaused = transfer.status == TransferStatus.PAUSED
                        PrimaryButton(
                            text = if (isPaused) "Resume" else "Pause",
                            icon = if (isPaused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                            onClick = if (isPaused) onResume else onPause,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TransferCompletedScreen(
    transfer: TransferProgressItem?,
    defaultFolderLabel: String = "Gallery & Downloads/ShareDrop",
    onOpenFiles: () -> Unit,
    onDone: () -> Unit
) {
    val successColor = ShareDropThemeTokens.colors.success
    var appeared by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (appeared) 1f else 0.72f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "completeScale"
    )
    LaunchedEffect(Unit) { appeared = true }
    val isReceive = transfer?.direction == TransferDirection.RECEIVE

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        successColor.copy(alpha = 0.08f),
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
    ) {
        CenteredContentColumn(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(ShareDropSpacing.screen),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Layered celebratory badge
                Box(
                    modifier = Modifier
                        .size(104.dp)
                        .scale(scale)
                        .clip(CircleShape)
                        .background(successColor.copy(alpha = 0.10f)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(successColor.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = "Complete",
                            tint = successColor,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }
                Spacer(Modifier.height(ShareDropSpacing.section))
                Text(
                    text = if (isReceive) "Files received!" else "Sent successfully!",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(ShareDropSpacing.sm))
                Text(
                    text = transfer?.let {
                        "${it.totalFiles} file${if (it.totalFiles == 1) "" else "s"} • ${FileUtils.formatBytes(it.fileSize)}"
                    } ?: "Your files have been transferred and verified.",
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(ShareDropSpacing.section))

                // Crisp verification & save location card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(ShareDropRadius.card),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.50f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.VerifiedUser,
                                contentDescription = null,
                                tint = successColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Encrypted & SHA-256 verified",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (isReceive) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Saved to $defaultFolderLabel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(ShareDropSpacing.xl))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)
                ) {
                    SecondaryButton(
                        text = "Done",
                        onClick = onDone,
                        modifier = Modifier.weight(1f)
                    )
                    PrimaryButton(
                        text = "Open files",
                        onClick = onOpenFiles,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
fun TransferFailedScreen(
    transfer: TransferProgressItem?,
    onRetry: () -> Unit,
    onHome: () -> Unit
) {
    val plainMessage = when {
        transfer?.errorMessage?.contains("declined", ignoreCase = true) == true ->
            "The other device declined this transfer request."
        transfer?.errorMessage?.contains("checksum", ignoreCase = true) == true ||
            transfer?.errorMessage?.contains("integrity", ignoreCase = true) == true ->
            "A file didn't pass the integrity check, so it wasn't saved. Please try sending it again."
        transfer?.errorMessage?.contains("Could not read", ignoreCase = true) == true ->
            "Couldn't read the selected file. Please pick it again and retry."
        transfer?.errorMessage?.contains("storage", ignoreCase = true) == true ->
            "There isn't enough free storage space on the receiving device."
        transfer?.errorMessage?.contains("address", ignoreCase = true) == true ->
            "Couldn't reach the other device. Make sure both phones are on the same network or pair with QR code."
        else ->
            "The connection was lost before the transfer finished. Move closer and try again."
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CenteredContentColumn(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(ShareDropSpacing.screen),
                verticalArrangement = Arrangement.Center
            ) {
                ErrorState(
                    title = "Transfer didn't finish",
                    description = if (transfer != null) "${transfer.fileName}\n$plainMessage" else plainMessage,
                    actionLabel = "Try again",
                    onAction = onRetry
                )
                Spacer(Modifier.height(ShareDropSpacing.sm))
                SecondaryButton(
                    text = "Back to home",
                    onClick = onHome,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
