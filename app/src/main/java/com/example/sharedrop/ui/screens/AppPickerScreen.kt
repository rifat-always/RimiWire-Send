package com.example.sharedrop.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.sharedrop.core.FileUtils
import com.example.sharedrop.core.InstalledAppsHelper
import com.example.sharedrop.domain.InstalledAppItem
import com.example.sharedrop.ui.components.AppTopBar
import com.example.sharedrop.ui.components.CenteredContentColumn
import com.example.sharedrop.ui.components.EmptyState
import com.example.sharedrop.ui.components.IconActionButton
import com.example.sharedrop.ui.components.LoadingState
import com.example.sharedrop.ui.components.PrimaryButton
import com.example.ui.theme.ShareDropRadius
import com.example.ui.theme.ShareDropSpacing
import com.example.ui.theme.tabular

@Composable
fun AppPickerScreen(
    apps: List<InstalledAppItem>,
    isLoading: Boolean,
    isStaging: Boolean,
    onLoadApps: (Boolean) -> Unit,
    onAddSelectedApps: (List<InstalledAppItem>) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedPackages by remember { mutableStateOf(setOf<String>()) }

    LaunchedEffect(Unit) {
        onLoadApps(false)
    }

    val filtered = remember(apps, searchQuery) {
        if (searchQuery.isBlank()) apps
        else apps.filter {
            it.label.contains(searchQuery, ignoreCase = true) ||
                it.packageName.contains(searchQuery, ignoreCase = true)
        }
    }

    val selectedItems = remember(apps, selectedPackages) {
        apps.filter { it.packageName in selectedPackages }
    }
    val totalBytes = remember(selectedItems) { selectedItems.sumOf { it.sizeBytes } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CenteredContentColumn {
            AppTopBar(
                title = "Share apps (APK)",
                subtitle = if (apps.isNotEmpty()) "${apps.size} installed" else null,
                onBack = onBack,
                actions = {
                    IconActionButton(
                        icon = Icons.Outlined.Refresh,
                        contentDescription = "Refresh apps",
                        onClick = { onLoadApps(true) }
                    )
                }
            )
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search installed apps") },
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

        CenteredContentColumn(modifier = Modifier.weight(1f)) {
            when {
                isLoading -> LoadingState(message = "Loading installed apps…")
                filtered.isEmpty() -> EmptyState(
                    icon = Icons.Outlined.Android,
                    title = if (searchQuery.isBlank()) "No apps found" else "No matching apps",
                    description = "Only launchable apps with readable APKs are shown."
                )
                else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                    itemsIndexed(filtered, key = { _, app -> app.packageName }) { idx, app ->
                        val isSelected = app.packageName in selectedPackages
                        val iconBitmap = remember(app.packageName) {
                            InstalledAppsHelper.loadAppIconBitmap(context, app.packageName)?.asImageBitmap()
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    else MaterialTheme.colorScheme.background
                                )
                                .clickable {
                                    selectedPackages = if (isSelected) {
                                        selectedPackages - app.packageName
                                    } else {
                                        selectedPackages + app.packageName
                                    }
                                }
                                .padding(horizontal = ShareDropSpacing.screen, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (iconBitmap != null) {
                                Image(
                                    bitmap = iconBitmap,
                                    contentDescription = app.label,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Android,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Spacer(Modifier.width(ShareDropSpacing.md))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "v${app.versionName} • ${FileUtils.formatBytes(app.sizeBytes)}",
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isSelected) {
                                Spacer(Modifier.width(ShareDropSpacing.sm))
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        if (idx < filtered.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = ShareDropSpacing.screen),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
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
                            text = if (selectedItems.isEmpty()) "Select apps to share"
                            else "${selectedItems.size} app${if (selectedItems.size == 1) "" else "s"} selected",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (selectedItems.isNotEmpty()) {
                            Text(
                                text = FileUtils.formatBytes(totalBytes),
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (isStaging) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                    } else {
                        PrimaryButton(
                            text = "Add APKs",
                            enabled = selectedItems.isNotEmpty(),
                            onClick = { onAddSelectedApps(selectedItems) },
                            modifier = Modifier
                                .width(148.dp)
                                .testTag("add_apks_button")
                        )
                    }
                }
            }
        }
    }
}
