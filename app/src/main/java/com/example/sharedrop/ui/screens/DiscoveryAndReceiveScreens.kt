package com.example.sharedrop.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.QrCode
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.sharedrop.core.PermissionHelper
import com.example.sharedrop.core.ShareDropError
import com.example.sharedrop.domain.ConnectionStatus
import com.example.sharedrop.domain.GroupTransferState
import com.example.sharedrop.domain.HotspotInfo
import com.example.sharedrop.domain.PeerDevice
import com.example.sharedrop.domain.TransferStatus
import com.example.sharedrop.ui.components.AppTopBar
import com.example.sharedrop.ui.components.CenteredContentColumn
import com.example.sharedrop.ui.components.DeviceListItem
import com.example.sharedrop.ui.components.EmptyState
import com.example.sharedrop.ui.components.IconActionButton
import com.example.sharedrop.ui.components.InfoBadge
import com.example.sharedrop.ui.components.PermissionExplanationSheet
import com.example.sharedrop.ui.components.PrimaryButton
import com.example.sharedrop.ui.components.SecondaryButton
import com.example.sharedrop.ui.components.SpecCard
import com.example.sharedrop.ui.components.StatusBadge
import com.example.ui.theme.ShareDropSpacing
import com.example.ui.theme.ShareDropThemeTokens
import com.example.ui.theme.tabular

/**
 * Send Step 3 — Looking for devices.
 */
@Composable
fun DiscoveryScreen(
    peers: List<PeerDevice>,
    status: ConnectionStatus,
    hotspotInfo: HotspotInfo,
    error: ShareDropError?,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onStartHotspot: () -> Unit,
    onStopHotspot: () -> Unit,
    onSelectPeer: (PeerDevice) -> Unit,
    onScanQrClick: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var showRationale by remember { mutableStateOf(false) }
    var showTroubleshooting by remember { mutableStateOf(false) }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) onStartScan()
    }

    DisposableEffect(Unit) {
        // Always start local Wi-Fi UDP/NSD discovery immediately (no runtime permission required)
        onStartScan()
        onDispose { onStopScan() }
    }

    if (showRationale) {
        PermissionExplanationSheet(
            title = "Find nearby devices",
            message = PermissionHelper.discoveryRationale(),
            onAllow = {
                showRationale = false
                permLauncher.launch(PermissionHelper.requiredDiscoveryPermissions())
            },
            onDismiss = { showRationale = false }
        )
    }

    if (showTroubleshooting) {
        AlertDialog(
            onDismissRequest = { showTroubleshooting = false },
            containerColor = ShareDropThemeTokens.colors.surfaceElevated,
            title = { Text("Having trouble?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "• Make sure both phones have Wi-Fi turned on.\n" +
                        "• Open Receive files on the other device.\n" +
                        "• Connect both phones to the same Wi-Fi or turn on a hotspot.\n" +
                        "• Try pairing with a QR code if discovery is blocked by your router.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(onClick = { showTroubleshooting = false }) { Text("Got it") }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CenteredContentColumn {
            AppTopBar(
                title = "Looking for devices",
                onBack = onBack,
                actions = {
                    IconActionButton(
                        icon = Icons.Outlined.Refresh,
                        contentDescription = "Refresh devices",
                        onClick = { onStartScan() }
                    )
                    IconActionButton(
                        icon = Icons.Outlined.QrCodeScanner,
                        contentDescription = "Scan QR code",
                        onClick = onScanQrClick
                    )
                }
            )
            if (status == ConnectionStatus.DISCOVERING || status == ConnectionStatus.CONNECTING) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }
        }

        CenteredContentColumn(modifier = Modifier.weight(1f)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = ShareDropSpacing.md),
                verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.section)
            ) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = ShareDropSpacing.screen),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            RadarPulseBadge(
                                icon = Icons.Outlined.Devices,
                                active = status == ConnectionStatus.DISCOVERING || status == ConnectionStatus.CONNECTING,
                                sizeDp = 42
                            )
                            Text(
                                text = when (status) {
                                    ConnectionStatus.DISCOVERING -> "Scanning nearby…"
                                    ConnectionStatus.CONNECTING -> "Connecting…"
                                    ConnectionStatus.ERROR -> error?.message ?: "Check Wi-Fi and permissions"
                                    else -> "Ready to scan"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(ShareDropSpacing.sm))
                        TextButton(onClick = { showTroubleshooting = true }) {
                            Text("Help?", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                if (!PermissionHelper.hasDiscoveryPermission(context)) {
                    item {
                        SpecCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = ShareDropSpacing.screen)
                        ) {
                            Column(
                                modifier = Modifier.padding(ShareDropSpacing.screen),
                                verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.sm)
                            ) {
                                Text("Permission needed", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    PermissionHelper.discoveryRationale(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(4.dp))
                                PrimaryButton(
                                    text = "Allow access",
                                    onClick = { showRationale = true }
                                )
                            }
                        }
                    }
                }

                if (peers.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Outlined.Devices,
                            title = "No devices found",
                            description = "Open Receive on the other phone or pair with QR.",
                            actionLabel = "Scan QR",
                            onAction = onScanQrClick
                        )
                    }
                } else {
                    item {
                        SpecCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = ShareDropSpacing.screen)
                        ) {
                            Column {
                                peers.forEachIndexed { index, peer ->
                                    DeviceListItem(
                                        peer = peer,
                                        onClick = { onSelectPeer(peer) }
                                    )
                                    if (index < peers.lastIndex) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(horizontal = ShareDropSpacing.screen),
                                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Offline hotspot option
                item {
                    SpecCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = ShareDropSpacing.screen)
                    ) {
                        Column(
                            modifier = Modifier.padding(ShareDropSpacing.screen),
                            verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.sm)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Outlined.WifiTethering,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(ShareDropSpacing.sm))
                                Text("Local hotspot", style = MaterialTheme.typography.titleMedium)
                            }
                            Text(
                                text = if (hotspotInfo.isActive) {
                                    "Network: ${hotspotInfo.ssid ?: "Active"} • Password: ${hotspotInfo.passphrase ?: "See settings"}"
                                } else if (hotspotInfo.instruction.isNotBlank()) {
                                    hotspotInfo.instruction
                                } else {
                                    "No Wi-Fi network available? Create a temporary local hotspot so another phone can join directly."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(ShareDropSpacing.sm)
                            ) {
                                SecondaryButton(
                                    text = if (hotspotInfo.isActive) "Stop hotspot" else "Start hotspot",
                                    onClick = {
                                        if (hotspotInfo.isActive) onStopHotspot() else onStartHotspot()
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                SecondaryButton(
                                    text = "Settings",
                                    icon = Icons.Outlined.Settings,
                                    onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Receive flow — Ready to receive.
 */
@Composable
fun ReceiveFilesScreen(
    deviceName: String,
    isListening: Boolean,
    hotspotInfo: HotspotInfo,
    onScreenOpened: () -> Unit,
    onToggleReceiving: () -> Unit,
    onShowQrClick: () -> Unit,
    onStartHotspot: () -> Unit,
    onStopHotspot: () -> Unit,
    onBack: () -> Unit
) {
    val extra = ShareDropThemeTokens.colors
    LaunchedEffect(Unit) {
        onScreenOpened()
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
                AppTopBar(title = "Ready to receive", onBack = onBack)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = ShareDropSpacing.screen),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    RadarPulseBadge(
                        icon = Icons.Outlined.Download,
                        active = isListening,
                        sizeDp = 112
                    )
                    Spacer(Modifier.height(ShareDropSpacing.section))
                    Text(
                        text = deviceName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(ShareDropSpacing.sm))
                    InfoBadge(
                        label = if (isListening) "Ready" else "Off",
                        color = if (isListening) extra.success else extra.textSecondary
                    )
                    Spacer(Modifier.height(ShareDropSpacing.md))
                    Text(
                        text = "You'll confirm every incoming transfer before it saves.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    if (hotspotInfo.isActive) {
                        Spacer(Modifier.height(ShareDropSpacing.section))
                        SpecCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(ShareDropSpacing.screen)) {
                                Text("Hotspot active", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Network: ${hotspotInfo.ssid ?: "Active"} • Password: ${hotspotInfo.passphrase ?: "See settings"}",
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = ShareDropSpacing.screen),
                    verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)
                ) {
                    if (isListening) {
                        SecondaryButton(
                            text = "Stop receiving",
                            onClick = onToggleReceiving,
                            modifier = Modifier.fillMaxWidth()
                        )
                        PrimaryButton(
                            text = "Show my QR code",
                            icon = Icons.Outlined.QrCode,
                            onClick = onShowQrClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("show_pairing_qr_button")
                        )
                    } else {
                        PrimaryButton(
                            text = "Start receiving",
                            onClick = onToggleReceiving,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("start_receiving_button")
                        )
                        SecondaryButton(
                            text = "Show my QR code",
                            icon = Icons.Outlined.QrCode,
                            onClick = onShowQrClick,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    TextButton(
                        onClick = { if (hotspotInfo.isActive) onStopHotspot() else onStartHotspot() },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text(
                            text = if (hotspotInfo.isActive) "Stop local hotspot" else "Start local hotspot",
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }
    }
}

/**
 * Group sharing — Share with a group.
 */
@Composable
fun GroupSharingScreen(
    peers: List<PeerDevice>,
    selectedFilesCount: Int,
    groupTransfer: GroupTransferState?,
    onStartScan: () -> Unit,
    onSendToGroup: (List<PeerDevice>) -> Unit,
    onRetryPeer: (PeerDevice) -> Unit,
    onCancelRecipient: (String) -> Unit,
    onCancelAll: () -> Unit,
    onBack: () -> Unit
) {
    var selectedPeerIds by remember { mutableStateOf(setOf<String>()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CenteredContentColumn {
            AppTopBar(
                title = "Share with a group",
                subtitle = "$selectedFilesCount file${if (selectedFilesCount == 1) "" else "s"} selected",
                onBack = onBack,
                actions = {
                    IconActionButton(
                        icon = Icons.Outlined.Refresh,
                        contentDescription = "Refresh devices",
                        onClick = onStartScan
                    )
                }
            )
        }

        CenteredContentColumn(modifier = Modifier.weight(1f)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    horizontal = ShareDropSpacing.screen,
                    vertical = ShareDropSpacing.md
                ),
                verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.section)
            ) {
                if (groupTransfer != null) {
                    item {
                        SpecCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(ShareDropSpacing.screen),
                                verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Overall progress", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${groupTransfer.completedCount} of ${groupTransfer.recipients.size} done",
                                        style = MaterialTheme.typography.bodySmall.tabular(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { groupTransfer.overallProgressFraction },
                                    modifier = Modifier.fillMaxWidth().height(6.dp)
                                )
                                groupTransfer.recipients.forEach { recipient ->
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = recipient.device.name,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    "${recipient.progress.percent}%",
                                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Spacer(Modifier.width(ShareDropSpacing.sm))
                                            StatusBadge(status = recipient.progress.status)
                                        }
                                        if (recipient.progress.status == TransferStatus.FAILED || recipient.progress.status == TransferStatus.IN_PROGRESS) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.End
                                            ) {
                                                if (recipient.progress.status == TransferStatus.FAILED) {
                                                    TextButton(onClick = { onRetryPeer(recipient.device) }) {
                                                        Text("Retry")
                                                    }
                                                } else {
                                                    TextButton(onClick = { onCancelRecipient(recipient.transferId) }) {
                                                        Text("Cancel")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                if (groupTransfer.isRunning) {
                                    SecondaryButton(
                                        text = "Cancel all",
                                        onClick = onCancelAll,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }

                if (peers.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Outlined.Group,
                            title = "No devices found yet",
                            description = "Ask recipients to open Receive files, then tap Refresh.",
                            actionLabel = "Refresh",
                            onAction = onStartScan
                        )
                    }
                } else {
                    item {
                        SpecCard(modifier = Modifier.fillMaxWidth()) {
                            Column {
                                peers.forEachIndexed { idx, peer ->
                                    val chosen = peer.id in selectedPeerIds
                                    DeviceListItem(
                                        peer = peer,
                                        onClick = {
                                            selectedPeerIds = if (chosen) selectedPeerIds - peer.id
                                            else selectedPeerIds + peer.id
                                        },
                                        trailing = {
                                            if (chosen) {
                                                Icon(
                                                    imageVector = Icons.Outlined.CheckCircle,
                                                    contentDescription = "Selected",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    )
                                    if (idx < peers.lastIndex) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(horizontal = ShareDropSpacing.screen),
                                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        val chosenPeers = peers.filter { it.id in selectedPeerIds }
        CenteredContentColumn {
            PrimaryButton(
                text = if (chosenPeers.isEmpty()) "Select recipients" else "Send to ${chosenPeers.size} device${if (chosenPeers.size == 1) "" else "s"}",
                enabled = chosenPeers.isNotEmpty() && selectedFilesCount > 0,
                onClick = { onSendToGroup(chosenPeers) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ShareDropSpacing.screen, vertical = ShareDropSpacing.md)
            )
        }
    }
}

@Composable
private fun RadarPulseBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    sizeDp: Int
) {
    val primary = MaterialTheme.colorScheme.primary
    val transition = rememberInfiniteTransition(label = "radarPulse")
    val pulse1 by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse1"
    )
    val pulse2 by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, delayMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse2"
    )
    val innerSize = (sizeDp * 0.60f).dp
    Box(
        modifier = Modifier.size(sizeDp.dp),
        contentAlignment = Alignment.Center
    ) {
        if (active) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val maxR = size.minDimension / 2f
                drawCircle(
                    color = primary.copy(alpha = (1f - pulse1) * 0.35f),
                    radius = maxR * pulse1
                )
                drawCircle(
                    color = primary.copy(alpha = (1f - pulse2) * 0.30f),
                    radius = maxR * pulse2
                )
            }
        }
        Box(
            modifier = Modifier
                .size(innerSize)
                .clip(CircleShape)
                .background(
                    if (active) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size((innerSize.value * 0.48f).dp)
            )
        }
    }
}
