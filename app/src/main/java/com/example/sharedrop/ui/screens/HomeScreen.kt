package com.example.sharedrop.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.sharedrop.domain.PeerDevice
import com.example.sharedrop.domain.TransferHistoryRecord
import com.example.sharedrop.ui.components.ActionCard
import com.example.sharedrop.ui.components.CenteredContentColumn
import com.example.sharedrop.ui.components.EmptyState
import com.example.sharedrop.ui.components.IconActionButton
import com.example.sharedrop.ui.components.SectionHeader
import com.example.sharedrop.ui.components.SpecCard
import com.example.sharedrop.ui.components.TransferListItem
import com.example.ui.theme.ShareDropRadius
import com.example.ui.theme.ShareDropSpacing
import com.example.ui.theme.ShareDropThemeTokens

@Composable
fun HomeScreen(
    recentHistory: List<TransferHistoryRecord>,
    trustedDevices: List<PeerDevice> = emptyList(),
    isWebShareRunning: Boolean,
    defaultFolderLabel: String = "Gallery & Downloads/ShareDrop",
    onSendClick: () -> Unit,
    onReceiveClick: () -> Unit,
    onDiscoveryClick: () -> Unit,
    onScanQrClick: () -> Unit,
    onWebShareClick: () -> Unit,
    onGroupShareClick: () -> Unit,
    onShareTextClick: () -> Unit,
    onShareAppsClick: () -> Unit,
    onQuickSendTrusted: (PeerDevice) -> Unit = {},
    onHistoryItemClick: (String) -> Unit,
    onSeeAllHistory: () -> Unit,
    onSettingsClick: () -> Unit
) {
    val extra = ShareDropThemeTokens.colors
    CenteredContentColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = ShareDropSpacing.md),
            verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.section)
        ) {
            // Brand header with live status indicator
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = ShareDropSpacing.screen, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_launcher_emblem),
                        contentDescription = "RimiWire Send logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(11.dp))
                    )
                    Spacer(Modifier.width(ShareDropSpacing.md))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "RimiWire Send",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (isWebShareRunning) extra.success else MaterialTheme.colorScheme.primary)
                            )
                            Text(
                                text = if (isWebShareRunning) "Web Share live" else "Ready to share offline",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconActionButton(
                        icon = Icons.Outlined.Settings,
                        contentDescription = "Settings",
                        onClick = onSettingsClick,
                        modifier = Modifier.testTag("home_settings_button")
                    )
                }
            }

            // Atmospheric Hero Send & Receive cards
            item {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = ShareDropSpacing.screen)
                ) {
                    if (maxWidth >= 300.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)
                        ) {
                            ActionCard(
                                title = "Send",
                                description = "Pick & share",
                                icon = Icons.Outlined.Upload,
                                emphasized = true,
                                onClick = onSendClick,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .testTag("home_send_button")
                            )
                            ActionCard(
                                title = "Receive",
                                description = "Accept files",
                                icon = Icons.Outlined.Download,
                                emphasized = false,
                                badgeLabel = "Open",
                                onClick = onReceiveClick,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .testTag("home_receive_button")
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)) {
                            ActionCard(
                                title = "Send",
                                description = "Pick & share",
                                icon = Icons.Outlined.Upload,
                                emphasized = true,
                                onClick = onSendClick,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_send_button")
                            )
                            ActionCard(
                                title = "Receive",
                                description = "Accept files",
                                icon = Icons.Outlined.Download,
                                emphasized = false,
                                badgeLabel = "Open",
                                onClick = onReceiveClick,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_receive_button")
                            )
                        }
                    }
                }
            }

            // Compact Save Location Hint Pill
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = ShareDropSpacing.screen),
                    shape = RoundedCornerShape(ShareDropRadius.control),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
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
                            text = "Saves to $defaultFolderLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (trustedDevices.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.sm)
                    ) {
                        SectionHeader(
                            title = "Quick send",
                            modifier = Modifier.padding(horizontal = ShareDropSpacing.screen)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = ShareDropSpacing.screen),
                            horizontalArrangement = Arrangement.spacedBy(ShareDropSpacing.sm),
                            modifier = Modifier.testTag("home_quick_send_row")
                        ) {
                            items(trustedDevices.take(8), key = { it.id }) { peer ->
                                Surface(
                                    onClick = { onQuickSendTrusted(peer) },
                                    shape = RoundedCornerShape(ShareDropRadius.control),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
                                    ),
                                    modifier = Modifier.testTag("quick_send_${peer.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Smartphone,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Text(
                                            text = peer.name,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Quick Share 2x2 Tile Grid
            item {
                Column(
                    verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.sm),
                    modifier = Modifier.padding(horizontal = ShareDropSpacing.screen)
                ) {
                    SectionHeader(title = "Quick share")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)
                    ) {
                        QuickShareTile(
                            icon = Icons.Outlined.Devices,
                            title = "Nearby",
                            subtitle = "Wi-Fi & Direct",
                            accent = MaterialTheme.colorScheme.primary,
                            onClick = onDiscoveryClick,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("home_nearby_row")
                        )
                        QuickShareTile(
                            icon = Icons.Outlined.QrCodeScanner,
                            title = "Scan QR",
                            subtitle = "Instant pair",
                            accent = MaterialTheme.colorScheme.secondary,
                            onClick = onScanQrClick,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("home_qr_row")
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)
                    ) {
                        QuickShareTile(
                            icon = Icons.Outlined.Language,
                            title = "Web Share",
                            subtitle = if (isWebShareRunning) "Active now" else "Browser link",
                            accent = if (isWebShareRunning) extra.success else extra.warning,
                            showActiveDot = isWebShareRunning,
                            onClick = onWebShareClick,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("home_web_share_row")
                        )
                        QuickShareTile(
                            icon = Icons.Outlined.Group,
                            title = "Group",
                            subtitle = "Multi-device",
                            accent = MaterialTheme.colorScheme.primary,
                            onClick = onGroupShareClick,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("home_group_share_row")
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)
                    ) {
                        QuickShareTile(
                            icon = Icons.Outlined.TextFields,
                            title = "Text / Link",
                            subtitle = "Clipboard note",
                            accent = MaterialTheme.colorScheme.secondary,
                            onClick = onShareTextClick,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("home_text_share_row")
                        )
                        QuickShareTile(
                            icon = Icons.Outlined.Android,
                            title = "Apps",
                            subtitle = "Share APKs",
                            accent = extra.success,
                            onClick = onShareAppsClick,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("home_apps_share_row")
                        )
                    }
                }
            }

            // Recent transfers
            item {
                Column(verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.sm)) {
                    SectionHeader(
                        title = "Recent",
                        actionLabel = if (recentHistory.size > 3) "See all" else null,
                        onAction = onSeeAllHistory,
                        modifier = Modifier.padding(horizontal = ShareDropSpacing.screen)
                    )
                    if (recentHistory.isEmpty()) {
                        SpecCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = ShareDropSpacing.screen)
                        ) {
                            EmptyState(
                                icon = Icons.Outlined.Upload,
                                title = "No transfers yet",
                                description = "Tap Send or Receive to share files locally."
                            )
                        }
                    } else {
                        val latest = recentHistory.take(3)
                        SpecCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = ShareDropSpacing.screen)
                        ) {
                            Column {
                                latest.forEachIndexed { index, record ->
                                    TransferListItem(
                                        record = record,
                                        onClick = { onHistoryItemClick(record.transferId) }
                                    )
                                    if (index < latest.lastIndex) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(horizontal = ShareDropSpacing.screen),
                                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(ShareDropSpacing.sm)) }
        }
    }
}

@Composable
private fun QuickShareTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showActiveDot: Boolean = false
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "quickTileScale"
    )
    Surface(
        modifier = modifier
            .scale(scale)
            .clip(RoundedCornerShape(ShareDropRadius.card))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            ),
        shape = RoundedCornerShape(ShareDropRadius.card),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.42f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (showActiveDot) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(accent)
                        )
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
