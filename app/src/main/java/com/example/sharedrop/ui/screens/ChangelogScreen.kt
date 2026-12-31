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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.sharedrop.ui.components.AppTopBar
import com.example.sharedrop.ui.components.CenteredContentColumn
import com.example.sharedrop.ui.components.EmptyState
import com.example.sharedrop.ui.components.IconActionButton
import com.example.sharedrop.ui.components.InfoBadge
import com.example.sharedrop.ui.components.SpecCard
import com.example.sharedrop.update.AppUpdateInfo
import com.example.ui.theme.ShareDropSpacing
import com.example.ui.theme.ShareDropThemeTokens
import com.example.ui.theme.tabular

@Composable
fun ChangelogScreen(
    releases: List<AppUpdateInfo>,
    isLoading: Boolean,
    errorMessage: String?,
    onLoad: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val extra = ShareDropThemeTokens.colors

    LaunchedEffect(Unit) {
        onLoad(false)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CenteredContentColumn {
            AppTopBar(
                title = "What's new",
                onBack = onBack,
                actions = {
                    IconActionButton(
                        icon = Icons.Outlined.Refresh,
                        contentDescription = "Refresh release notes",
                        onClick = { onLoad(true) },
                        modifier = Modifier.testTag("changelog_refresh_button")
                    )
                }
            )
        }

        CenteredContentColumn(modifier = Modifier.weight(1f)) {
            when {
                isLoading && releases.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
                releases.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(ShareDropSpacing.screen),
                        verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.section)
                    ) {
                        CurrentVersionHighlightsCard()
                        EmptyState(
                            icon = Icons.Outlined.NewReleases,
                            title = "Release history unavailable",
                            description = errorMessage ?: "Connect to the internet to fetch previous releases from GitHub."
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("changelog_list"),
                        contentPadding = PaddingValues(
                            horizontal = ShareDropSpacing.screen,
                            vertical = ShareDropSpacing.md
                        ),
                        verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)
                    ) {
                        itemsIndexed(releases, key = { _, item -> item.tagName }) { index, release ->
                            ReleaseNoteCard(
                                info = release,
                                isLatest = index == 0,
                                isInstalled = release.versionName == BuildConfig.VERSION_NAME,
                                accentColor = if (index == 0) MaterialTheme.colorScheme.primary else extra.textSecondary
                            )
                        }
                        item {
                            Spacer(Modifier.height(ShareDropSpacing.md))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CurrentVersionHighlightsCard() {
    SpecCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(ShareDropSpacing.screen),
            verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Installed • v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.titleMedium.tabular(),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                InfoBadge(label = "Current", color = MaterialTheme.colorScheme.primary)
            }
            Text(
                text = "Includes Android Share Menu text/file support, Web Share PIN lock, Quick Settings tile, Home widget, in-app video preview, haptic & sound feedback, trusted Quick-Send, and live GitHub developer avatar.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ReleaseNoteCard(
    info: AppUpdateInfo,
    isLatest: Boolean,
    isInstalled: Boolean,
    accentColor: androidx.compose.ui.graphics.Color
) {
    val dateLabel = info.publishedAt?.substringBefore("T")?.takeIf { it.isNotBlank() }
    val extra = ShareDropThemeTokens.colors

    SpecCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(ShareDropSpacing.screen),
            verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = info.title.ifBlank { "RimiWire Send ${info.tagName}" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (dateLabel != null) {
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isInstalled) {
                        InfoBadge(label = "Installed", color = extra.success)
                    }
                    InfoBadge(
                        label = if (isLatest) "Latest" else info.tagName,
                        color = accentColor
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            Text(
                text = info.releaseNotes.replace("### ", "").replace("**", "").trim(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
