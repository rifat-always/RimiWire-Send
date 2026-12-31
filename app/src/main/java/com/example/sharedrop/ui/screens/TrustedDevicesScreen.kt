package com.example.sharedrop.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.sharedrop.domain.PeerDevice
import com.example.sharedrop.ui.components.AppTopBar
import com.example.sharedrop.ui.components.CenteredContentColumn
import com.example.sharedrop.ui.components.ConfirmDialog
import com.example.sharedrop.ui.components.EmptyState
import com.example.sharedrop.ui.components.IconActionButton
import com.example.sharedrop.ui.components.SpecCard
import com.example.ui.theme.ShareDropRadius
import com.example.ui.theme.ShareDropSpacing
import com.example.ui.theme.ShareDropThemeTokens
import com.example.ui.theme.tabular
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TrustedDevicesScreen(
    devices: List<PeerDevice>,
    onQuickSend: (PeerDevice) -> Unit,
    onRenameDevice: (String, String) -> Unit,
    onRemoveDevice: (String) -> Unit,
    onBack: () -> Unit
) {
    var renameTarget by remember { mutableStateOf<PeerDevice?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    var removeTarget by remember { mutableStateOf<PeerDevice?>(null) }
    val fmt = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }

    if (renameTarget != null) {
        val target = renameTarget!!
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = ShareDropThemeTokens.colors.surfaceElevated,
            shape = RoundedCornerShape(ShareDropRadius.card),
            title = { Text("Rename trusted device", style = MaterialTheme.typography.titleLarge) },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    singleLine = true,
                    label = { Text("Device label") },
                    shape = RoundedCornerShape(ShareDropRadius.control),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = renameDraft.isNotBlank(),
                    onClick = {
                        onRenameDevice(target.id, renameDraft.trim())
                        renameTarget = null
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    if (removeTarget != null) {
        val target = removeTarget!!
        ConfirmDialog(
            title = "Remove ${target.name}?",
            message = "This device will no longer be trusted for auto-accepting transfers.",
            confirmLabel = "Remove",
            onConfirm = {
                onRemoveDevice(target.id)
                removeTarget = null
            },
            onDismiss = { removeTarget = null }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CenteredContentColumn {
            AppTopBar(
                title = "Trusted devices",
                subtitle = if (devices.isNotEmpty()) "${devices.size} saved" else null,
                onBack = onBack
            )
        }

        CenteredContentColumn(modifier = Modifier.weight(1f)) {
            if (devices.isEmpty()) {
                EmptyState(
                    icon = Icons.Outlined.VerifiedUser,
                    title = "No trusted devices yet",
                    description = "When receiving files, enable \"Trust this device\" on the pairing confirmation screen to save it here."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        horizontal = ShareDropSpacing.screen,
                        vertical = ShareDropSpacing.md
                    )
                ) {
                    item {
                        SpecCard(modifier = Modifier.fillMaxWidth()) {
                            Column {
                                devices.forEachIndexed { idx, device ->
                                    var menuOpen by remember { mutableStateOf(false) }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = ShareDropSpacing.screen, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(42.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Devices,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(ShareDropSpacing.md))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = device.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${device.method.label} • Seen ${fmt.format(Date(device.lastSeenAt))}",
                                                style = MaterialTheme.typography.bodySmall.tabular(),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (!device.host.isNullOrBlank()) {
                                            IconActionButton(
                                                icon = Icons.AutoMirrored.Outlined.Send,
                                                contentDescription = "Send to ${device.name}",
                                                onClick = { onQuickSend(device) },
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Box {
                                            IconActionButton(
                                                icon = Icons.Outlined.MoreVert,
                                                contentDescription = "Options for ${device.name}",
                                                onClick = { menuOpen = true }
                                            )
                                            DropdownMenu(
                                                expanded = menuOpen,
                                                onDismissRequest = { menuOpen = false },
                                                containerColor = ShareDropThemeTokens.colors.surfaceElevated
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text("Rename") },
                                                    leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                                                    onClick = {
                                                        menuOpen = false
                                                        renameDraft = device.name
                                                        renameTarget = device
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Remove trust") },
                                                    leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                                                    onClick = {
                                                        menuOpen = false
                                                        removeTarget = device
                                                    }
                                                )
                                            }
                                        }
                                    }
                                    if (idx < devices.lastIndex) {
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
