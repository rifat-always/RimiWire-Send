package com.example.sharedrop.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.sharedrop.core.FileUtils
import com.example.sharedrop.domain.FileCategory
import com.example.sharedrop.domain.PeerDevice
import com.example.sharedrop.domain.SharedFileItem
import com.example.sharedrop.ui.components.AppTopBar
import com.example.sharedrop.ui.components.CenteredContentColumn
import com.example.sharedrop.ui.components.ConnectionOptionRow
import com.example.sharedrop.ui.components.EmptyState
import com.example.sharedrop.ui.components.FileListItem
import com.example.sharedrop.ui.components.IconActionButton
import com.example.sharedrop.ui.components.PrimaryButton
import com.example.sharedrop.ui.components.SecondaryButton
import com.example.sharedrop.ui.components.SpecCard
import com.example.ui.theme.ShareDropRadius
import com.example.ui.theme.ShareDropSpacing
import com.example.ui.theme.tabular

private enum class PickerCategory(val label: String, val mapped: FileCategory?) {
    RECENT("Recent", null),
    IMAGES("Images", FileCategory.PHOTOS),
    VIDEOS("Videos", FileCategory.VIDEOS),
    AUDIO("Audio", FileCategory.AUDIO),
    DOCUMENTS("Documents", FileCategory.DOCUMENTS),
    OTHER("Other", FileCategory.OTHER)
}

/**
 * Send Step 1 — Choose files.
 */
@Composable
fun FileSelectionScreen(
    localFiles: List<SharedFileItem>,
    selectedFiles: List<SharedFileItem>,
    zipProgress: String? = null,
    onAddUris: (List<Uri>) -> Unit,
    onAddFolderUri: (Uri) -> Unit = {},
    onPickApps: () -> Unit = {},
    onToggleFile: (SharedFileItem) -> Unit,
    onClearSelection: () -> Unit,
    onContinue: () -> Unit,
    onBack: () -> Unit
) {
    var activeCategory by remember { mutableStateOf(PickerCategory.RECENT) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
    ) { uris -> onAddUris(uris) }

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> onAddUris(uris) }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri -> if (uri != null) onAddFolderUri(uri) }

    val items = remember(localFiles, selectedFiles, activeCategory) {
        val merged = linkedMapOf<String, SharedFileItem>()
        selectedFiles.forEach { merged[it.uriString] = it }
        localFiles.forEach { if (!merged.containsKey(it.uriString)) merged[it.uriString] = it }
        merged.values.filter { item ->
            when (activeCategory) {
                PickerCategory.RECENT -> true
                PickerCategory.OTHER -> item.category == FileCategory.OTHER ||
                    item.category == FileCategory.APKS ||
                    item.category == FileCategory.ARCHIVES
                else -> item.category == activeCategory.mapped
            }
        }
    }

    val totalBytes = remember(selectedFiles) { selectedFiles.sumOf { it.sizeBytes } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CenteredContentColumn {
            AppTopBar(
                title = "Choose files",
                onBack = onBack,
                actions = {
                    if (selectedFiles.isNotEmpty()) {
                        IconActionButton(
                            icon = Icons.Outlined.Close,
                            contentDescription = "Clear selected files",
                            onClick = onClearSelection
                        )
                    }
                }
            )
        }

        CenteredContentColumn(modifier = Modifier.weight(1f)) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = ShareDropSpacing.screen),
                    horizontalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)
                ) {
                    SecondaryButton(
                        text = "Photos",
                        icon = Icons.Outlined.PhotoLibrary,
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_photos_button")
                    )
                    SecondaryButton(
                        text = "Browse",
                        icon = Icons.Outlined.FolderOpen,
                        onClick = { docPicker.launch(arrayOf("*/*")) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_documents_button")
                    )
                }

                Spacer(Modifier.height(ShareDropSpacing.sm))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = ShareDropSpacing.screen),
                    horizontalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)
                ) {
                    SecondaryButton(
                        text = "Folder (ZIP)",
                        icon = Icons.Outlined.FolderZip,
                        enabled = zipProgress == null,
                        onClick = { folderPicker.launch(null) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_folder_button")
                    )
                    SecondaryButton(
                        text = "Apps (APK)",
                        icon = Icons.Outlined.Android,
                        onClick = onPickApps,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_apps_button")
                    )
                }

                if (zipProgress != null) {
                    Spacer(Modifier.height(ShareDropSpacing.sm))
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = ShareDropSpacing.screen),
                        shape = RoundedCornerShape(ShareDropRadius.control),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.width(18.dp).height(18.dp),
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = zipProgress,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(ShareDropSpacing.md))

                LazyRow(
                    contentPadding = PaddingValues(horizontal = ShareDropSpacing.screen),
                    horizontalArrangement = Arrangement.spacedBy(ShareDropSpacing.sm)
                ) {
                    items(PickerCategory.entries) { category ->
                        FilterChip(
                            selected = activeCategory == category,
                            onClick = { activeCategory = category },
                            label = { Text(category.label) },
                            shape = RoundedCornerShape(ShareDropRadius.chip),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }
                }

                Spacer(Modifier.height(ShareDropSpacing.sm))

                if (items.isEmpty()) {
                    EmptyState(
                        icon = Icons.Outlined.Add,
                        title = "No files yet.",
                        description = "Tap Photos or Browse to select files."
                    )
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(items, key = { _, item -> item.uriString }) { idx, item ->
                            val isSelected = selectedFiles.any { it.uriString == item.uriString }
                            FileListItem(
                                item = item,
                                selected = isSelected,
                                onClick = { onToggleFile(item) },
                                trailing = if (isSelected) {
                                    {
                                        IconActionButton(
                                            icon = Icons.Outlined.Close,
                                            contentDescription = "Remove ${item.name}",
                                            onClick = { onToggleFile(item) },
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                } else null
                            )
                            if (idx < items.lastIndex) {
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

        // Sticky bottom action area
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            CenteredContentColumn {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = ShareDropSpacing.screen, vertical = ShareDropSpacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (selectedFiles.isEmpty()) "No files selected"
                            else "${selectedFiles.size} file${if (selectedFiles.size == 1) "" else "s"} selected",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (selectedFiles.isNotEmpty()) {
                            Text(
                                text = FileUtils.formatBytes(totalBytes),
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    PrimaryButton(
                        text = "Continue",
                        enabled = selectedFiles.isNotEmpty(),
                        onClick = onContinue,
                        modifier = Modifier
                            .width(148.dp)
                            .testTag("proceed_send_button")
                    )
                }
            }
        }
    }
}

/**
 * Send Step 2 — Choose a connection method.
 */
@Composable
fun ChooseConnectionScreen(
    selectedCount: Int,
    totalBytes: Long,
    onNearbyClick: () -> Unit,
    onQrClick: () -> Unit,
    onWebShareClick: () -> Unit,
    onGroupClick: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CenteredContentColumn {
            AppTopBar(
                title = "Choose a connection",
                subtitle = "$selectedCount file${if (selectedCount == 1) "" else "s"} • ${FileUtils.formatBytes(totalBytes)}",
                onBack = onBack
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = ShareDropSpacing.screen, vertical = ShareDropSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.section)
            ) {
                Text(
                    text = "Pick how to send. No internet needed.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SpecCard(modifier = Modifier.fillMaxWidth()) {
                    val extra = com.example.ui.theme.ShareDropThemeTokens.colors
                    Column {
                        ConnectionOptionRow(
                            icon = Icons.Outlined.Devices,
                            title = "Nearby devices",
                            description = "Local Wi-Fi & Wi-Fi Direct",
                            accent = MaterialTheme.colorScheme.primary,
                            onClick = onNearbyClick
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = ShareDropSpacing.screen),
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        )
                        ConnectionOptionRow(
                            icon = Icons.Outlined.QrCodeScanner,
                            title = "Scan QR",
                            description = "Pair with receiver's code",
                            accent = MaterialTheme.colorScheme.secondary,
                            onClick = onQrClick
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = ShareDropSpacing.screen),
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        )
                        ConnectionOptionRow(
                            icon = Icons.Outlined.Language,
                            title = "Web Share",
                            description = "Open in any browser",
                            accent = extra.warning,
                            onClick = onWebShareClick
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = ShareDropSpacing.screen),
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        )
                        ConnectionOptionRow(
                            icon = Icons.Outlined.Group,
                            title = "Group share",
                            description = "Send to multiple devices",
                            accent = extra.success,
                            onClick = onGroupClick
                        )
                    }
                }
            }
        }
    }
}

/**
 * Send Step 4 — Explicit confirmation before starting any transfer.
 */
@Composable
fun ConfirmSendScreen(
    peer: PeerDevice?,
    selectedFiles: List<SharedFileItem>,
    onConfirmSend: () -> Unit,
    onCancel: () -> Unit
) {
    val totalBytes = remember(selectedFiles) { selectedFiles.sumOf { it.sizeBytes } }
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
                AppTopBar(title = "Confirm sharing", onBack = onCancel)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = ShareDropSpacing.screen, vertical = ShareDropSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.section)
                ) {
                    SpecCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(ShareDropSpacing.screen),
                            verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)
                        ) {
                            ConfirmSummaryRow("Send to", peer?.name ?: "Selected device")
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                            ConfirmSummaryRow("Connection", peer?.method?.label ?: "Local Wi-Fi")
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                            ConfirmSummaryRow(
                                "Files",
                                "${selectedFiles.size} file${if (selectedFiles.size == 1) "" else "s"}"
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                            ConfirmSummaryRow("Total size", FileUtils.formatBytes(totalBytes))
                        }
                    }
                    Text(
                        text = "The recipient will be asked to accept this transfer before any file data is sent.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = ShareDropSpacing.screen),
                    horizontalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)
                ) {
                    SecondaryButton(
                        text = "Cancel",
                        onClick = onCancel,
                        modifier = Modifier.weight(1f)
                    )
                    PrimaryButton(
                        text = "Send files",
                        onClick = onConfirmSend,
                        enabled = peer != null && selectedFiles.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ConfirmSummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(ShareDropSpacing.md))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.tabular(),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}
