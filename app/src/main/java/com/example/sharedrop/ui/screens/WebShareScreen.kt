package com.example.sharedrop.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.sharedrop.domain.WebShareState
import com.example.sharedrop.pairing.QrCodeUtils
import com.example.sharedrop.ui.components.AppTopBar
import com.example.sharedrop.ui.components.CenteredContentColumn
import com.example.sharedrop.ui.components.IconActionButton
import com.example.sharedrop.ui.components.InfoBadge
import com.example.sharedrop.ui.components.PrimaryButton
import com.example.sharedrop.ui.components.SecondaryButton
import com.example.sharedrop.ui.components.SpecCard
import com.example.ui.theme.ShareDropRadius
import com.example.ui.theme.ShareDropSpacing
import com.example.ui.theme.ShareDropThemeTokens
import com.example.ui.theme.tabular
import kotlinx.coroutines.delay

@Composable
fun WebShareScreen(
    state: WebShareState,
    onStartServer: () -> Unit,
    onStopServer: () -> Unit,
    onAddFilesClick: () -> Unit,
    onApproveClient: (String) -> Unit,
    onRejectClient: (String) -> Unit,
    onSendClipboard: (String) -> Unit = {},
    onTogglePinLock: (Boolean) -> Unit = {},
    onRegeneratePin: () -> Unit = {},
    onBack: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val extra = ShareDropThemeTokens.colors
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var copied by remember { mutableStateOf(false) }
    var pinCopied by remember { mutableStateOf(false) }
    var clipboardDraft by remember { mutableStateOf("") }

    LaunchedEffect(state.isRunning) {
        while (state.isRunning) {
            delay(1_000)
            nowMs = System.currentTimeMillis()
        }
    }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1_600)
            copied = false
        }
    }
    LaunchedEffect(pinCopied) {
        if (pinCopied) {
            delay(1_600)
            pinCopied = false
        }
    }

    val remainingSecs = remember(state.expiresAtMs, nowMs, state.isRunning) {
        if (!state.isRunning || state.expiresAtMs <= 0L) 0L
        else ((state.expiresAtMs - nowMs) / 1000L).coerceAtLeast(0L)
    }

    val qrBitmap = remember(state.url) {
        state.url?.let { QrCodeUtils.generateQrBitmap(it, 520) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CenteredContentColumn {
            AppTopBar(
                title = "Web Share",
                onBack = onBack,
                actions = {
                    IconActionButton(
                        icon = Icons.Outlined.Add,
                        contentDescription = "Choose files",
                        onClick = onAddFilesClick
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
                                Text("Browser link", style = MaterialTheme.typography.titleMedium)
                                InfoBadge(
                                    label = if (state.isRunning) {
                                        val m = remainingSecs / 60
                                        val s = remainingSecs % 60
                                        "${m}:${s.toString().padStart(2, '0')}"
                                    } else "Off",
                                    color = if (state.isRunning) extra.success else extra.textSecondary
                                )
                            }
                            Text(
                                text = "Share via any browser on the same Wi-Fi or hotspot.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (state.error != null) {
                                Text(
                                    text = state.error.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extra.error
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)) {
                                if (state.isRunning) {
                                    SecondaryButton(
                                        text = "Stop",
                                        onClick = onStopServer,
                                        modifier = Modifier.weight(1f)
                                    )
                                } else {
                                    PrimaryButton(
                                        text = "Start",
                                        onClick = onStartServer,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                SecondaryButton(
                                    text = "Files (${state.sharedFiles.size})",
                                    onClick = onAddFilesClick
                                )
                            }
                        }
                    }
                }

                item {
                    SpecCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("webshare_pin_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(ShareDropSpacing.screen),
                            verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.sm)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = null,
                                    tint = if (state.pinEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Require 4-digit PIN", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = if (state.pinEnabled) "Browsers must enter this PIN before connecting." else "Optional extra lock alongside phone approval.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = state.pinEnabled,
                                    onCheckedChange = onTogglePinLock,
                                    modifier = Modifier.testTag("webshare_pin_switch")
                                )
                            }
                            if (state.pinEnabled && state.accessPin.length == 4) {
                                Surface(
                                    shape = RoundedCornerShape(ShareDropRadius.control),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = ShareDropSpacing.md, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = state.accessPin.toCharArray().joinToString("  "),
                                            style = MaterialTheme.typography.headlineSmall.tabular(),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Row {
                                            IconActionButton(
                                                icon = if (pinCopied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                                                contentDescription = "Copy PIN",
                                                tint = if (pinCopied) extra.success else MaterialTheme.colorScheme.onSurface,
                                                onClick = {
                                                    clipboard.setText(AnnotatedString(state.accessPin))
                                                    pinCopied = true
                                                }
                                            )
                                            IconActionButton(
                                                icon = Icons.Outlined.Refresh,
                                                contentDescription = "Regenerate PIN",
                                                onClick = onRegeneratePin
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (state.isRunning && state.url != null) {
                    item {
                        SpecCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(ShareDropSpacing.screen),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)
                            ) {
                                if (qrBitmap != null) {
                                    Surface(
                                        shape = RoundedCornerShape(ShareDropRadius.card),
                                        color = Color.White,
                                        modifier = Modifier.size(196.dp)
                                    ) {
                                        Box(modifier = Modifier.padding(ShareDropSpacing.md)) {
                                            Image(
                                                bitmap = qrBitmap.asImageBitmap(),
                                                contentDescription = "Web Share QR code",
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(ShareDropRadius.control),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = ShareDropSpacing.md, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        SelectionContainer(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = state.url,
                                                style = MaterialTheme.typography.bodySmall.tabular(),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconActionButton(
                                            icon = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                                            contentDescription = if (copied) "Copied" else "Copy address",
                                            tint = if (copied) extra.success else MaterialTheme.colorScheme.onSurface,
                                            onClick = {
                                                clipboard.setText(AnnotatedString(state.url))
                                                copied = true
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (state.pendingClients.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.sm)) {
                            Text(
                                text = "Approval required",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            SpecCard(modifier = Modifier.fillMaxWidth()) {
                                Column {
                                    state.pendingClients.forEachIndexed { idx, client ->
                                        Column(
                                            modifier = Modifier.padding(ShareDropSpacing.screen),
                                            verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.sm)
                                        ) {
                                            Text(
                                                text = "Browser at ${client.remoteAddress}",
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                            Text(
                                                text = client.userAgent,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)) {
                                                SecondaryButton(
                                                    text = "Decline",
                                                    onClick = { onRejectClient(client.requestId) },
                                                    modifier = Modifier.weight(1f)
                                                )
                                                PrimaryButton(
                                                    text = "Allow",
                                                    onClick = { onApproveClient(client.requestId) },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                        if (idx < state.pendingClients.lastIndex) {
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (state.isRunning) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.sm)) {
                            Text(
                                text = "Live clipboard",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            SpecCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(ShareDropSpacing.screen),
                                    verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.sm)
                                ) {
                                    Text(
                                        text = "Send text or links directly between this phone and connected browsers.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedTextField(
                                        value = clipboardDraft,
                                        onValueChange = { if (it.length <= 20_000) clipboardDraft = it },
                                        placeholder = { Text("Write a note or paste a link…") },
                                        shape = RoundedCornerShape(ShareDropRadius.control),
                                        maxLines = 4,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(ShareDropSpacing.sm)) {
                                        SecondaryButton(
                                            text = "Paste",
                                            icon = Icons.Outlined.ContentPaste,
                                            onClick = {
                                                val text = clipboard.getText()?.text
                                                if (!text.isNullOrBlank()) clipboardDraft = text
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                        PrimaryButton(
                                            text = "Send",
                                            icon = Icons.AutoMirrored.Outlined.Send,
                                            enabled = clipboardDraft.isNotBlank(),
                                            onClick = {
                                                onSendClipboard(clipboardDraft.trim())
                                                clipboardDraft = ""
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (state.clipboardMessages.isNotEmpty()) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                                        state.clipboardMessages.take(8).forEach { msg ->
                                            Surface(
                                                shape = RoundedCornerShape(ShareDropRadius.control),
                                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = msg.senderLabel,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.primary
                                                        )
                                                        SelectionContainer {
                                                            Text(
                                                                text = msg.text,
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = MaterialTheme.colorScheme.onSurface,
                                                                maxLines = 4,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                    }
                                                    IconActionButton(
                                                        icon = Icons.Outlined.ContentCopy,
                                                        contentDescription = "Copy note",
                                                        onClick = { clipboard.setText(AnnotatedString(msg.text)) }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (state.recentEvents.isNotEmpty()) {
                    item {
                        val events = state.recentEvents.take(6)
                        Column(verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.sm)) {
                            Text(
                                text = "Activity",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            SpecCard(modifier = Modifier.fillMaxWidth()) {
                                Column {
                                    events.forEachIndexed { idx, event ->
                                        Text(
                                            text = event,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(
                                                horizontal = ShareDropSpacing.screen,
                                                vertical = 12.dp
                                            )
                                        )
                                        if (idx < events.lastIndex) {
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
            }
        }
    }
}
