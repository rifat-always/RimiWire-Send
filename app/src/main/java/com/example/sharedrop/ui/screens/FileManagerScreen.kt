package com.example.sharedrop.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.sharedrop.core.FileUtils
import com.example.sharedrop.domain.FileCategory
import com.example.sharedrop.domain.FileSortOrder
import com.example.sharedrop.domain.SharedFileItem
import com.example.sharedrop.ui.components.AppTopBar
import com.example.sharedrop.ui.components.CenteredContentColumn
import com.example.sharedrop.ui.components.ConfirmDialog
import com.example.sharedrop.ui.components.EmptyState
import com.example.sharedrop.ui.components.FileListItem
import com.example.sharedrop.ui.components.IconActionButton
import com.example.sharedrop.ui.components.fileCategoryAccent
import com.example.sharedrop.ui.components.fileCategoryIcon
import com.example.ui.theme.ShareDropRadius
import com.example.ui.theme.ShareDropSpacing
import com.example.ui.theme.ShareDropThemeTokens
import com.example.ui.theme.tabular
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class BrowserCategory(val label: String, val mapped: FileCategory?) {
    RECENT("All", null),
    IMAGES("Photos", FileCategory.PHOTOS),
    VIDEOS("Videos", FileCategory.VIDEOS),
    AUDIO("Audio", FileCategory.AUDIO),
    DOCUMENTS("Docs", FileCategory.DOCUMENTS),
    APKS("APKs", FileCategory.APKS),
    ARCHIVES("ZIP", FileCategory.ARCHIVES),
    OTHER("Other", FileCategory.OTHER)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileManagerScreen(
    files: List<SharedFileItem>,
    onRefresh: (FileCategory?, String, FileSortOrder) -> Unit,
    onRename: (SharedFileItem, String) -> Unit,
    onDelete: (SharedFileItem) -> Unit,
    onBuildShareIntent: (SharedFileItem) -> Intent?,
    onPickAndSend: () -> Unit
) {
    val context = LocalContext.current
    var activeCategory by remember { mutableStateOf(BrowserCategory.RECENT) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var sortOrder by remember { mutableStateOf(FileSortOrder.DATE_DESC) }
    var sortMenuOpen by remember { mutableStateOf(false) }
    var isGridView by remember { mutableStateOf(false) }

    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    val multiSelectActive = selectedIds.isNotEmpty()

    var renameTarget by remember { mutableStateOf<SharedFileItem?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<SharedFileItem?>(null) }
    var deleteBulkConfirm by remember { mutableStateOf(false) }
    var detailsTarget by remember { mutableStateOf<SharedFileItem?>(null) }
    var previewTarget by remember { mutableStateOf<SharedFileItem?>(null) }

    val openExternal: (SharedFileItem) -> Unit = { item ->
        runCatching {
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(item.uriString), item.mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(viewIntent)
        }.onFailure {
            Toast.makeText(context, "No app found to open this file.", Toast.LENGTH_SHORT).show()
        }
    }

    val openOrPreview: (SharedFileItem) -> Unit = { item ->
        if (isPreviewableInApp(item)) {
            previewTarget = item
        } else {
            openExternal(item)
        }
    }

    LaunchedEffect(activeCategory, searchQuery, sortOrder) {
        selectedIds = emptySet()
        val cat = if (activeCategory == BrowserCategory.RECENT) null else activeCategory.mapped
        onRefresh(cat, searchQuery, sortOrder)
    }

    val displayedFiles = files

    if (renameTarget != null) {
        val target = renameTarget!!
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = ShareDropThemeTokens.colors.surfaceElevated,
            title = { Text("Rename file", style = MaterialTheme.typography.titleLarge) },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    singleLine = true,
                    label = { Text("File name") },
                    shape = RoundedCornerShape(ShareDropRadius.control),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = renameInput.isNotBlank(),
                    onClick = {
                        onRename(target, renameInput.trim())
                        renameTarget = null
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    if (deleteTarget != null) {
        val target = deleteTarget!!
        ConfirmDialog(
            title = "Delete file?",
            message = "Remove ${target.name} from RimiWire Send storage? This cannot be undone.",
            confirmLabel = "Delete",
            onConfirm = {
                onDelete(target)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null }
        )
    }

    if (deleteBulkConfirm) {
        ConfirmDialog(
            title = "Delete ${selectedIds.size} files?",
            message = "Remove the selected files from RimiWire Send storage? This cannot be undone.",
            confirmLabel = "Delete",
            onConfirm = {
                displayedFiles.filter { it.id in selectedIds }.forEach(onDelete)
                selectedIds = emptySet()
                deleteBulkConfirm = false
            },
            onDismiss = { deleteBulkConfirm = false }
        )
    }

    if (detailsTarget != null) {
        val item = detailsTarget!!
        val dateText = SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault()).format(Date(item.lastModified))
        val savedLocation = if (item.localPath == null) {
            FileUtils.publicFolderLabel(item.name, item.mimeType)
        } else {
            "RimiWire Send app storage"
        }
        AlertDialog(
            onDismissRequest = { detailsTarget = null },
            containerColor = ShareDropThemeTokens.colors.surfaceElevated,
            title = { Text("File details", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(item.name, style = MaterialTheme.typography.titleMedium)
                    Text("Saved in: $savedLocation", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    Text("Size: ${FileUtils.formatBytes(item.sizeBytes)}", style = MaterialTheme.typography.bodySmall.tabular())
                    Text("Type: ${item.mimeType}", style = MaterialTheme.typography.bodySmall)
                    Text("Modified: $dateText", style = MaterialTheme.typography.bodySmall.tabular())
                }
            },
            confirmButton = {
                TextButton(onClick = { detailsTarget = null }) { Text("Close") }
            }
        )
    }

    if (previewTarget != null) {
        val item = previewTarget!!
        FilePreviewDialog(
            item = item,
            onOpenExternal = { openExternal(item) },
            onShare = {
                val intent = onBuildShareIntent(item)
                if (intent != null) {
                    runCatching {
                        context.startActivity(Intent.createChooser(intent, "Share file"))
                    }.onFailure {
                        Toast.makeText(context, "Unable to share this file.", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    Toast.makeText(context, "File is no longer available.", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { previewTarget = null }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CenteredContentColumn {
            if (multiSelectActive) {
                AppTopBar(
                    title = "${selectedIds.size} selected",
                    actions = {
                        IconActionButton(
                            icon = Icons.Outlined.Delete,
                            contentDescription = "Delete selected",
                            onClick = { deleteBulkConfirm = true }
                        )
                        IconActionButton(
                            icon = Icons.Outlined.Close,
                            contentDescription = "Exit selection",
                            onClick = { selectedIds = emptySet() }
                        )
                    }
                )
            } else {
                AppTopBar(
                    title = "Files",
                    actions = {
                        IconActionButton(
                            icon = if (isGridView) Icons.AutoMirrored.Outlined.ViewList else Icons.Outlined.GridView,
                            contentDescription = if (isGridView) "List view" else "Grid view",
                            onClick = { isGridView = !isGridView }
                        )
                        IconActionButton(
                            icon = Icons.Outlined.Search,
                            contentDescription = "Search files",
                            onClick = {
                                searchOpen = !searchOpen
                                if (!searchOpen) searchQuery = ""
                            }
                        )
                        Box {
                            IconActionButton(
                                icon = Icons.AutoMirrored.Outlined.Sort,
                                contentDescription = "Sort files",
                                onClick = { sortMenuOpen = true }
                            )
                            DropdownMenu(
                                expanded = sortMenuOpen,
                                onDismissRequest = { sortMenuOpen = false },
                                containerColor = ShareDropThemeTokens.colors.surfaceElevated
                            ) {
                                FileSortOrder.entries.forEach { order ->
                                    DropdownMenuItem(
                                        text = { Text(order.label) },
                                        onClick = {
                                            sortOrder = order
                                            sortMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                )
            }
        }

        CenteredContentColumn(modifier = Modifier.weight(1f)) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (searchOpen) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search files by name…") },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconActionButton(
                                    icon = Icons.Outlined.Close,
                                    contentDescription = "Clear search",
                                    onClick = { searchQuery = "" }
                                )
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(ShareDropRadius.control),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = ShareDropSpacing.screen)
                    )
                    Spacer(Modifier.height(ShareDropSpacing.sm))
                }

                val totalSize = remember(displayedFiles) { displayedFiles.sumOf { it.sizeBytes } }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = ShareDropSpacing.screen),
                    shape = RoundedCornerShape(ShareDropRadius.card),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.FolderOpen,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "Where files are saved",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Visible in Gallery & File Manager",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (displayedFiles.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "${displayedFiles.size} • ${FileUtils.formatBytes(totalSize)}",
                                        style = MaterialTheme.typography.labelSmall.tabular(),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.PhotoLibrary,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "Gallery/ShareDrop",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Folder,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "Downloads/ShareDrop",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(ShareDropSpacing.sm))

                LazyRow(
                    contentPadding = PaddingValues(horizontal = ShareDropSpacing.screen),
                    horizontalArrangement = Arrangement.spacedBy(ShareDropSpacing.sm)
                ) {
                    items(BrowserCategory.entries) { category ->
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

                if (displayedFiles.isEmpty()) {
                    EmptyState(
                        icon = Icons.Outlined.Folder,
                        title = if (searchQuery.isNotBlank()) "No matching files" else "No files yet",
                        description = if (searchQuery.isNotBlank()) "Try a different keyword or category."
                        else "Photos go to Gallery/ShareDrop and other files go to Downloads/ShareDrop.",
                        actionLabel = if (searchQuery.isNotBlank()) null else "Send files",
                        onAction = if (searchQuery.isNotBlank()) null else onPickAndSend
                    )
                } else if (isGridView) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 104.dp),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            horizontal = ShareDropSpacing.screen,
                            vertical = ShareDropSpacing.sm
                        ),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(displayedFiles, key = { it.id }) { item ->
                            val isSelected = item.id in selectedIds
                            val accent = fileCategoryAccent(item.category)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                ),
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .combinedClickable(
                                        onClick = {
                                            if (multiSelectActive) {
                                                selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                            } else {
                                                openOrPreview(item)
                                            }
                                        },
                                        onLongClick = {
                                            selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                        }
                                    )
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    if (item.category == FileCategory.PHOTOS) {
                                        AsyncImage(
                                            model = item.uriString,
                                            contentDescription = item.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(accent.copy(alpha = 0.12f))
                                                .padding(8.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clip(CircleShape)
                                                    .background(accent.copy(alpha = 0.20f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = if (item.category == FileCategory.VIDEOS) {
                                                        Icons.Outlined.PlayArrow
                                                    } else {
                                                        fileCategoryIcon(item.category)
                                                    },
                                                    contentDescription = item.category.label,
                                                    tint = accent,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                            Spacer(Modifier.height(6.dp))
                                            Text(
                                                text = item.name,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.20f))
                                        )
                                        Icon(
                                            imageVector = Icons.Outlined.CheckCircle,
                                            contentDescription = "Selected",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(6.dp)
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.surface)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(displayedFiles, key = { _, item -> item.id }) { idx, item ->
                            var menuExpanded by remember { mutableStateOf(false) }
                            val isSelected = item.id in selectedIds
                            FileListItem(
                                item = item,
                                selected = isSelected,
                                onClick = {
                                    if (multiSelectActive) {
                                        selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                    } else {
                                        openOrPreview(item)
                                    }
                                },
                                onLongClick = {
                                    selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                },
                                trailing = if (!multiSelectActive) {
                                    {
                                        Box {
                                            IconActionButton(
                                                icon = Icons.Outlined.MoreVert,
                                                contentDescription = "Options for ${item.name}",
                                                onClick = { menuExpanded = true }
                                            )
                                            DropdownMenu(
                                                expanded = menuExpanded,
                                                onDismissRequest = { menuExpanded = false },
                                                containerColor = ShareDropThemeTokens.colors.surfaceElevated
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text("Share") },
                                                    leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                                                    onClick = {
                                                        menuExpanded = false
                                                        val intent = onBuildShareIntent(item)
                                                        if (intent != null) {
                                                            runCatching {
                                                                context.startActivity(Intent.createChooser(intent, "Share file"))
                                                            }.onFailure {
                                                                Toast.makeText(context, "Unable to share this file.", Toast.LENGTH_SHORT).show()
                                                            }
                                                        } else {
                                                            Toast.makeText(context, "File is no longer available.", Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Rename") },
                                                    leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                                                    onClick = {
                                                        menuExpanded = false
                                                        renameInput = item.name
                                                        renameTarget = item
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Details") },
                                                    leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
                                                    onClick = {
                                                        menuExpanded = false
                                                        detailsTarget = item
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Delete") },
                                                    leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                                                    onClick = {
                                                        menuExpanded = false
                                                        deleteTarget = item
                                                    }
                                                )
                                            }
                                        }
                                    }
                                } else null
                            )
                            if (idx < displayedFiles.lastIndex) {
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
