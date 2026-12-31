package com.example.sharedrop.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.BuildConfig
import com.example.R
import com.example.sharedrop.core.FileUtils
import com.example.sharedrop.domain.AppSettings
import com.example.sharedrop.domain.ThemeMode
import com.example.sharedrop.ui.components.AppTopBar
import com.example.sharedrop.ui.components.CenteredContentColumn
import com.example.sharedrop.ui.components.ConfirmDialog
import com.example.sharedrop.ui.components.IconActionButton
import com.example.sharedrop.ui.components.SpecCard
import com.example.sharedrop.update.AppUpdateManager
import com.example.sharedrop.update.UpdateCheckState
import com.example.ui.theme.ShareDropRadius
import com.example.ui.theme.ShareDropSpacing
import com.example.ui.theme.ShareDropThemeTokens
import com.example.ui.theme.tabular
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    trustedDevicesCount: Int = 0,
    tempCacheBytes: Long = 0L,
    updateState: UpdateCheckState,
    onUpdateTheme: (ThemeMode) -> Unit,
    onUpdateDeviceName: (String) -> Unit,
    onUpdateAutoAcceptTrusted: (Boolean) -> Unit,
    onUpdateNotifications: (Boolean) -> Unit,
    onUpdateAutoReconnect: (Boolean) -> Unit,
    onUpdateMaxConcurrent: (Int) -> Unit,
    onUpdateWebShareTimeout: (Int) -> Unit,
    onUpdateWebSharePinEnabled: (Boolean) -> Unit = {},
    onUpdateHapticFeedback: (Boolean) -> Unit = {},
    onUpdateTransferSound: (Boolean) -> Unit = {},
    onUpdateAutoCheckUpdates: (Boolean) -> Unit,
    onPickCustomFolder: (Uri) -> Unit = {},
    onResetCustomFolder: () -> Unit = {},
    onClearTempCache: () -> Unit = {},
    onCheckForUpdates: () -> Unit,
    onOpenChangelog: () -> Unit = {},
    onClearHistory: () -> Unit,
    onOpenTrustedDevices: () -> Unit = {},
    onOpenAbout: () -> Unit,
    onBack: () -> Unit
) {
    var editingName by remember { mutableStateOf(false) }
    var nameDraft by remember(settings.deviceName) { mutableStateOf(settings.deviceName) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmClearCache by remember { mutableStateOf(false) }
    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) onPickCustomFolder(uri)
    }

    if (editingName) {
        AlertDialog(
            onDismissRequest = { editingName = false },
            containerColor = ShareDropThemeTokens.colors.surfaceElevated,
            title = { Text("Device name", style = MaterialTheme.typography.titleLarge) },
            text = {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    singleLine = true,
                    label = { Text("Visible to nearby devices") },
                    shape = RoundedCornerShape(ShareDropRadius.control),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onUpdateDeviceName(nameDraft)
                    editingName = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingName = false }) { Text("Cancel") }
            }
        )
    }

    if (confirmClear) {
        ConfirmDialog(
            title = "Clear transfer history?",
            message = "This removes history entries only. Your files remain safe on this device.",
            confirmLabel = "Clear",
            onConfirm = {
                onClearHistory()
                confirmClear = false
            },
            onDismiss = { confirmClear = false }
        )
    }

    if (confirmClearCache) {
        ConfirmDialog(
            title = "Clean temporary cache?",
            message = "Deletes temporary staged APKs, downloaded update APKs, zipped folders, and incomplete resume files (${FileUtils.formatBytes(tempCacheBytes)}). Your saved files and history are untouched.",
            confirmLabel = "Clean",
            onConfirm = {
                onClearTempCache()
                confirmClearCache = false
            },
            onDismiss = { confirmClearCache = false }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CenteredContentColumn {
            AppTopBar(title = "Settings", onBack = onBack)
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
                // Appearance
                item {
                    SettingsSection("Appearance") {
                        Column(
                            modifier = Modifier.padding(ShareDropSpacing.screen),
                            verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.sm)
                        ) {
                            Text("Theme", style = MaterialTheme.typography.titleMedium)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(ShareDropSpacing.sm),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                ThemeMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = settings.themeMode == mode,
                                        onClick = { onUpdateTheme(mode) },
                                        label = { Text(mode.label.substringBefore(" ")) },
                                        shape = RoundedCornerShape(ShareDropRadius.chip),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.primary
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                // Sharing
                item {
                    SettingsSection("Sharing") {
                        Column {
                            SettingsValueRow(
                                title = "Device name",
                                value = settings.deviceName,
                                onClick = { editingName = true }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = ShareDropSpacing.screen),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            )
                            Column(modifier = Modifier.fillMaxWidth()) {
                                SettingsValueRow(
                                    title = "Default download location",
                                    value = if (settings.customSaveFolderUri != null) {
                                        "Custom: ${settings.defaultFolderLabel}"
                                    } else {
                                        "${settings.defaultFolderLabel} (tap to change)"
                                    },
                                    onClick = { folderPicker.launch(null) },
                                    modifier = Modifier.testTag("pick_custom_folder_row")
                                )
                                if (settings.customSaveFolderUri != null) {
                                    TextButton(
                                        onClick = onResetCustomFolder,
                                        modifier = Modifier
                                            .padding(horizontal = 8.dp)
                                            .testTag("reset_custom_folder_button")
                                    ) {
                                        Text("Reset to default folder")
                                    }
                                }
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = ShareDropSpacing.screen),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            )
                            SettingsSwitchRow(
                                title = "Auto reconnect",
                                subtitle = "Retry briefly if dropped.",
                                checked = settings.autoReconnect,
                                onCheckedChange = onUpdateAutoReconnect
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = ShareDropSpacing.screen),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                            )
                            Column(
                                modifier = Modifier.padding(horizontal = ShareDropSpacing.screen, vertical = 14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Group limit", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${settings.maxConcurrentTransfers} devices",
                                        style = MaterialTheme.typography.bodySmall.tabular(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Slider(
                                    value = settings.maxConcurrentTransfers.toFloat(),
                                    onValueChange = { onUpdateMaxConcurrent(it.roundToInt()) },
                                    valueRange = 1f..5f,
                                    steps = 3
                                )
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = ShareDropSpacing.screen),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                            )
                            SettingsSwitchRow(
                                title = "Auto-accept trusted",
                                subtitle = "Skip prompt for trusted devices.",
                                checked = settings.autoAcceptTrusted,
                                onCheckedChange = onUpdateAutoAcceptTrusted
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = ShareDropSpacing.screen),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                            )
                            SettingsValueRow(
                                title = "Trusted devices",
                                value = if (trustedDevicesCount == 0) "Manage saved devices"
                                else "$trustedDevicesCount saved device${if (trustedDevicesCount == 1) "" else "s"}",
                                onClick = onOpenTrustedDevices
                            )
                        }
                    }
                }

                // Web Share
                item {
                    SettingsSection("Web Share") {
                        Column {
                            Column(
                                modifier = Modifier.padding(ShareDropSpacing.screen),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Session timeout", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${settings.webShareTimeoutMinutes} min",
                                        style = MaterialTheme.typography.bodySmall.tabular(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Slider(
                                    value = settings.webShareTimeoutMinutes.toFloat(),
                                    onValueChange = { onUpdateWebShareTimeout(it.roundToInt()) },
                                    valueRange = 2f..30f
                                )
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = ShareDropSpacing.screen),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            )
                            SettingsSwitchRow(
                                title = "Require 4-digit PIN",
                                subtitle = "Ask browsers for a PIN before approving access.",
                                checked = settings.webSharePinEnabled,
                                onCheckedChange = onUpdateWebSharePinEnabled
                            )
                        }
                    }
                }

                // Notifications & feedback
                item {
                    SettingsSection("Notifications & feedback") {
                        Column {
                            SettingsSwitchRow(
                                title = "Transfer notifications",
                                subtitle = "Show progress while transferring in the background.",
                                checked = settings.transferNotifications,
                                onCheckedChange = onUpdateNotifications
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = ShareDropSpacing.screen),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            )
                            SettingsSwitchRow(
                                title = "Haptic feedback",
                                subtitle = "Vibrate briefly when a transfer finishes or fails.",
                                checked = settings.hapticFeedbackEnabled,
                                onCheckedChange = onUpdateHapticFeedback
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = ShareDropSpacing.screen),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            )
                            SettingsSwitchRow(
                                title = "Transfer sound",
                                subtitle = "Play a gentle tone when a transfer finishes or fails.",
                                checked = settings.transferSoundEnabled,
                                onCheckedChange = onUpdateTransferSound
                            )
                        }
                    }
                }

                // Privacy & storage
                item {
                    SettingsSection("Privacy & storage") {
                        Column {
                            SettingsValueRow(
                                title = "Clean temporary cache",
                                value = if (tempCacheBytes > 0L) {
                                    "${FileUtils.formatBytes(tempCacheBytes)} • Temp zips, APKs & partial files"
                                } else {
                                    "Nothing to clean"
                                },
                                onClick = {
                                    if (tempCacheBytes > 0L) confirmClearCache = true
                                },
                                modifier = Modifier.testTag("clean_cache_row")
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = ShareDropSpacing.screen),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            )
                            SettingsValueRow(
                                title = "Clear transfer history",
                                value = "Removes records only; keeps files",
                                onClick = { confirmClear = true }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = ShareDropSpacing.screen),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            )
                            Column(modifier = Modifier.padding(horizontal = ShareDropSpacing.screen, vertical = 14.dp)) {
                                Text("Local-only operation", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "RimiWire Send stores transfer history and received files only on this device. No cloud uploads or accounts are used.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Updates
                item {
                    val isChecking = updateState is UpdateCheckState.Checking
                    val updateSubtitle = when (updateState) {
                        UpdateCheckState.Idle -> "Current version: v${BuildConfig.VERSION_NAME}"
                        UpdateCheckState.Checking -> "Checking GitHub Releases…"
                        is UpdateCheckState.UpToDate -> "Up to date (v${updateState.currentVersion})"
                        is UpdateCheckState.UpdateAvailable -> "New version available: ${updateState.info.tagName}"
                        is UpdateCheckState.Error -> updateState.message
                    }
                    SettingsSection("Updates") {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !isChecking, onClick = onCheckForUpdates)
                                    .padding(horizontal = ShareDropSpacing.screen, vertical = 14.dp)
                                    .testTag("check_updates_row"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "Check for updates",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        updateSubtitle,
                                        style = MaterialTheme.typography.bodySmall.tabular(),
                                        color = if (updateState is UpdateCheckState.UpdateAvailable) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                                if (isChecking) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.ChevronRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = ShareDropSpacing.screen),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            )
                            SettingsSwitchRow(
                                title = "Check automatically",
                                subtitle = "Alert me when a new RimiWire Send version is released.",
                                checked = settings.autoCheckUpdates,
                                onCheckedChange = onUpdateAutoCheckUpdates
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = ShareDropSpacing.screen),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            )
                            SettingsValueRow(
                                title = "What's new & changelog",
                                value = "View release notes from GitHub",
                                onClick = onOpenChangelog,
                                modifier = Modifier.testTag("settings_changelog_row")
                            )
                        }
                    }
                }

                // About
                item {
                    SettingsSection("About") {
                        Column {
                            SettingsValueRow(
                                title = "RimiWire Send",
                                value = "Version ${BuildConfig.VERSION_NAME}",
                                onClick = onOpenAbout,
                                modifier = Modifier.testTag("settings_about_row")
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = ShareDropSpacing.screen),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            )
                            SettingsValueRow(
                                title = "Developer",
                                value = "Rifat • @${AppUpdateManager.GITHUB_OWNER}",
                                onClick = onOpenAbout,
                                modifier = Modifier.testTag("settings_developer_row")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.sm)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        SpecCard(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun SettingsValueRow(
    title: String,
    value: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val rowMod = if (onClick != null) modifier.fillMaxWidth().clickable(onClick = onClick)
    else modifier.fillMaxWidth()
    Row(
        modifier = rowMod.padding(horizontal = ShareDropSpacing.screen, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (onClick != null) {
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ShareDropSpacing.screen, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(ShareDropSpacing.sm))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun AboutShareDropScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val githubProfileUrl = "https://github.com/${AppUpdateManager.GITHUB_OWNER}"
    val repoUrl = "https://github.com/${AppUpdateManager.GITHUB_OWNER}/${AppUpdateManager.GITHUB_REPO}"
    val developerEmail = "rifat.mrx.mee@gmail.com"

    val openUrl: (String) -> Unit = { url ->
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            Toast.makeText(context, "No browser found to open link.", Toast.LENGTH_SHORT).show()
        }
    }

    val sendEmail: () -> Unit = {
        runCatching {
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("mailto:$developerEmail")
                putExtra(Intent.EXTRA_SUBJECT, "RimiWire Send v${BuildConfig.VERSION_NAME} Feedback")
            }
            context.startActivity(intent)
        }.onFailure {
            clipboard.setText(AnnotatedString(developerEmail))
            Toast.makeText(context, "Email copied: $developerEmail", Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CenteredContentColumn {
            AppTopBar(title = "About RimiWire Send", onBack = onBack)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = ShareDropSpacing.screen, vertical = ShareDropSpacing.major),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.section)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_launcher_emblem),
                    contentDescription = "RimiWire Send logo",
                    modifier = Modifier
                        .size(68.dp)
                        .clip(RoundedCornerShape(ShareDropRadius.card))
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("RimiWire Send", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Version ${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Developer Profile Card
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.sm)
                ) {
                    Text(
                        text = "Developer",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    SpecCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("developer_profile_card")
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(ShareDropSpacing.screen),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer)
                                        .border(
                                            BorderStroke(
                                                1.dp,
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                                            ),
                                            CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "R",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data("https://github.com/${AppUpdateManager.GITHUB_OWNER}.png")
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = "Rifat GitHub profile picture",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = "Rifat",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "@${AppUpdateManager.GITHUB_OWNER}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(ShareDropRadius.chip),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                    ) {
                                        Text(
                                            text = "Creator & Developer",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = ShareDropSpacing.screen),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            )
                            DeveloperLinkRow(
                                icon = Icons.Outlined.Person,
                                title = "GitHub Profile",
                                subtitle = "github.com/${AppUpdateManager.GITHUB_OWNER}",
                                accent = MaterialTheme.colorScheme.primary,
                                onClick = { openUrl(githubProfileUrl) },
                                modifier = Modifier.testTag("developer_github_row")
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = ShareDropSpacing.screen),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            )
                            DeveloperLinkRow(
                                icon = Icons.Outlined.Code,
                                title = "Source Code & Releases",
                                subtitle = "${AppUpdateManager.GITHUB_OWNER}/${AppUpdateManager.GITHUB_REPO}",
                                accent = MaterialTheme.colorScheme.secondary,
                                onClick = { openUrl(repoUrl) },
                                modifier = Modifier.testTag("developer_repo_row")
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = ShareDropSpacing.screen),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            )
                            DeveloperLinkRow(
                                icon = Icons.Outlined.Email,
                                title = "Email",
                                subtitle = developerEmail,
                                accent = ShareDropThemeTokens.colors.success,
                                onClick = sendEmail,
                                trailing = {
                                    IconActionButton(
                                        icon = Icons.Outlined.ContentCopy,
                                        contentDescription = "Copy developer email",
                                        onClick = {
                                            clipboard.setText(AnnotatedString(developerEmail))
                                            Toast.makeText(context, "Email copied", Toast.LENGTH_SHORT).show()
                                        },
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.testTag("developer_copy_email_button")
                                    )
                                },
                                modifier = Modifier.testTag("developer_email_row")
                            )
                        }
                    }
                }

                // Privacy card
                SpecCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(ShareDropSpacing.screen),
                        verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.sm)
                    ) {
                        Text("Privacy", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "• Local-only transfers without cloud servers or accounts.\n" +
                                "• Encrypted per session using ECDH P-256 and AES-256-GCM.\n" +
                                "• Every received file is verified with SHA-256 checksums.\n" +
                                "• Received APKs and files are never opened or installed automatically.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeveloperLinkRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(
                start = ShareDropSpacing.screen,
                end = if (trailing != null) 8.dp else ShareDropSpacing.screen,
                top = 12.dp,
                bottom = 12.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(Modifier.width(ShareDropSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(ShareDropSpacing.sm))
        if (trailing != null) {
            trailing()
        } else {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
