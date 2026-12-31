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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.sharedrop.core.FileUtils
import com.example.sharedrop.domain.TransferDirection
import com.example.sharedrop.domain.TransferHistoryRecord
import com.example.sharedrop.domain.TransferStatus
import com.example.sharedrop.ui.components.AppTopBar
import com.example.sharedrop.ui.components.CenteredContentColumn
import com.example.sharedrop.ui.components.ConfirmDialog
import com.example.sharedrop.ui.components.EmptyState
import com.example.sharedrop.ui.components.IconActionButton
import com.example.sharedrop.ui.components.PrimaryButton
import com.example.sharedrop.ui.components.SpecCard
import com.example.sharedrop.ui.components.StatusBadge
import com.example.sharedrop.ui.components.TransferListItem
import com.example.ui.theme.ShareDropRadius
import com.example.ui.theme.ShareDropSpacing
import com.example.ui.theme.tabular
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class HistoryFilter(val label: String) {
    ALL("All"),
    SENT("Sent"),
    RECEIVED("Received"),
    FAILED("Failed")
}

@Composable
fun TransferHistoryScreen(
    history: List<TransferHistoryRecord>,
    onItemClick: (String) -> Unit,
    onOpenStats: () -> Unit = {},
    onClearHistory: () -> Unit
) {
    var activeFilter by remember { mutableStateOf(HistoryFilter.ALL) }
    var showClearDialog by remember { mutableStateOf(false) }

    val filtered = remember(history, activeFilter) {
        when (activeFilter) {
            HistoryFilter.ALL -> history
            HistoryFilter.SENT -> history.filter { it.direction == TransferDirection.SEND }
            HistoryFilter.RECEIVED -> history.filter { it.direction == TransferDirection.RECEIVE }
            HistoryFilter.FAILED -> history.filter { it.status == TransferStatus.FAILED }
        }
    }

    if (showClearDialog) {
        ConfirmDialog(
            title = "Clear transfer history?",
            message = "This removes history entries only. Your files will stay on the device.",
            confirmLabel = "Clear",
            onConfirm = {
                onClearHistory()
                showClearDialog = false
            },
            onDismiss = { showClearDialog = false }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CenteredContentColumn {
            AppTopBar(
                title = "History",
                actions = {
                    IconActionButton(
                        icon = Icons.Outlined.BarChart,
                        contentDescription = "Transfer stats",
                        onClick = onOpenStats
                    )
                    if (history.isNotEmpty()) {
                        IconActionButton(
                            icon = Icons.Outlined.DeleteSweep,
                            contentDescription = "Clear history",
                            onClick = { showClearDialog = true }
                        )
                    }
                }
            )
        }

        CenteredContentColumn(modifier = Modifier.weight(1f)) {
            Column(modifier = Modifier.fillMaxSize()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = ShareDropSpacing.screen),
                    horizontalArrangement = Arrangement.spacedBy(ShareDropSpacing.sm)
                ) {
                    items(HistoryFilter.entries) { filter ->
                        FilterChip(
                            selected = activeFilter == filter,
                            onClick = { activeFilter = filter },
                            label = { Text(filter.label) },
                            shape = RoundedCornerShape(ShareDropRadius.chip),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }
                }
                Spacer(Modifier.height(ShareDropSpacing.sm))

                if (filtered.isEmpty()) {
                    EmptyState(
                        icon = Icons.Outlined.History,
                        title = "Your recent transfers will appear here.",
                        description = "History is stored locally on this device."
                    )
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(filtered, key = { _, rec -> rec.transferId }) { idx, rec ->
                            TransferListItem(
                                record = rec,
                                onClick = { onItemClick(rec.transferId) }
                            )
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
        }
    }
}

@Composable
fun TransferDetailsScreen(
    record: TransferHistoryRecord?,
    onSendAgain: ((TransferHistoryRecord) -> Unit)? = null,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CenteredContentColumn(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                AppTopBar(
                    title = "Transfer details",
                    onBack = onBack
                )
                if (record == null) {
                    Box(modifier = Modifier.fillMaxWidth().padding(ShareDropSpacing.xl), contentAlignment = Alignment.Center) {
                        Text("Transfer record not found.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    return@Column
                }
                val fmt = remember { SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault()) }
                val durationSec = record.completedAt?.let { ((it - record.timestamp) / 1000L).coerceAtLeast(1L) }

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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = record.fileName,
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(ShareDropSpacing.sm))
                            StatusBadge(status = record.status)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                        DetailRow("Direction", record.direction.label)
                        DetailRow("Device", record.peerName)
                        DetailRow("Connection", record.method.label)
                        DetailRow("Files", "${record.fileCount}")
                        DetailRow("Total size", FileUtils.formatBytes(record.fileSize))
                        DetailRow("Date", fmt.format(Date(record.timestamp)))
                        if (durationSec != null) {
                            DetailRow("Duration", "${durationSec}s")
                        }
                        record.checksumHex?.let {
                            DetailRow("SHA-256", it.take(16) + "…")
                        }
                        record.errorMessage?.let {
                            DetailRow("Note", it)
                        }
                    }
                }
                if (onSendAgain != null && !record.fileType.contains("sharedrop-note")) {
                    PrimaryButton(
                        text = "Send again",
                        icon = Icons.AutoMirrored.Outlined.Send,
                        onClick = { onSendAgain(record) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = ShareDropSpacing.screen, vertical = ShareDropSpacing.md)
                    )
                }
            }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(ShareDropSpacing.md))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.tabular(),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}
