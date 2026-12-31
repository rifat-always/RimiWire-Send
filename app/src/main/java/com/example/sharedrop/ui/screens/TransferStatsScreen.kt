package com.example.sharedrop.ui.screens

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.sharedrop.core.FileUtils
import com.example.sharedrop.domain.ConnectionMethod
import com.example.sharedrop.domain.TransferDirection
import com.example.sharedrop.domain.TransferHistoryRecord
import com.example.sharedrop.domain.TransferStatus
import com.example.sharedrop.ui.components.AppTopBar
import com.example.sharedrop.ui.components.CenteredContentColumn
import com.example.sharedrop.ui.components.EmptyState
import com.example.sharedrop.ui.components.SpecCard
import com.example.ui.theme.ShareDropRadius
import com.example.ui.theme.ShareDropSpacing
import com.example.ui.theme.ShareDropThemeTokens
import com.example.ui.theme.tabular
import kotlin.math.roundToInt

data class MethodStatBreakdown(
    val method: ConnectionMethod,
    val count: Int,
    val bytes: Long
)

data class TransferStatsSummary(
    val totalTransfers: Int,
    val completedTransfers: Int,
    val failedTransfers: Int,
    val sentBytes: Long,
    val receivedBytes: Long,
    val sentCount: Int,
    val receivedCount: Int,
    val successRatePercent: Int,
    val avgDurationSeconds: Long,
    val methodBreakdown: List<MethodStatBreakdown>
) {
    val totalBytes: Long get() = sentBytes + receivedBytes
}

fun computeTransferStats(history: List<TransferHistoryRecord>): TransferStatsSummary {
    if (history.isEmpty()) {
        return TransferStatsSummary(
            totalTransfers = 0,
            completedTransfers = 0,
            failedTransfers = 0,
            sentBytes = 0L,
            receivedBytes = 0L,
            sentCount = 0,
            receivedCount = 0,
            successRatePercent = 0,
            avgDurationSeconds = 0L,
            methodBreakdown = emptyList()
        )
    }
    val completed = history.filter { it.status == TransferStatus.COMPLETED }
    val failed = history.count { it.status == TransferStatus.FAILED }
    val sent = history.filter { it.direction == TransferDirection.SEND }
    val received = history.filter { it.direction == TransferDirection.RECEIVE }

    val sentBytes = sent.filter { it.status == TransferStatus.COMPLETED }.sumOf { it.fileSize }
    val receivedBytes = received.filter { it.status == TransferStatus.COMPLETED }.sumOf { it.fileSize }
    val finishedCount = completed.size + failed
    val successRate = if (finishedCount > 0) {
        ((completed.size.toFloat() / finishedCount.toFloat()) * 100f).roundToInt()
    } else {
        100
    }

    val durations = completed.mapNotNull { rec ->
        rec.completedAt?.let { end -> ((end - rec.timestamp) / 1000L).coerceAtLeast(1L) }
    }
    val avgDuration = if (durations.isNotEmpty()) durations.average().toLong() else 0L

    val breakdown = ConnectionMethod.entries
        .map { method ->
            val items = history.filter { it.method == method }
            MethodStatBreakdown(
                method = method,
                count = items.size,
                bytes = items.filter { it.status == TransferStatus.COMPLETED }.sumOf { it.fileSize }
            )
        }
        .filter { it.count > 0 }
        .sortedByDescending { it.bytes }

    return TransferStatsSummary(
        totalTransfers = history.size,
        completedTransfers = completed.size,
        failedTransfers = failed,
        sentBytes = sentBytes,
        receivedBytes = receivedBytes,
        sentCount = sent.size,
        receivedCount = received.size,
        successRatePercent = successRate,
        avgDurationSeconds = avgDuration,
        methodBreakdown = breakdown
    )
}

@Composable
fun TransferStatsScreen(
    history: List<TransferHistoryRecord>,
    onBack: () -> Unit
) {
    val stats = remember(history) { computeTransferStats(history) }
    val extra = ShareDropThemeTokens.colors
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CenteredContentColumn {
            AppTopBar(title = "Transfer stats", onBack = onBack)
        }

        CenteredContentColumn(modifier = Modifier.weight(1f)) {
            if (stats.totalTransfers == 0) {
                EmptyState(
                    icon = Icons.Outlined.BarChart,
                    title = "No stats yet",
                    description = "Complete a transfer to see your sent, received, and connection breakdown here."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        horizontal = ShareDropSpacing.screen,
                        vertical = ShareDropSpacing.md
                    ),
                    verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.section)
                ) {
                    // KPI Summary Grid (2x2)
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.sm)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(ShareDropSpacing.sm)
                            ) {
                                StatKpiCard(
                                    icon = Icons.Outlined.SwapVert,
                                    label = "Total moved",
                                    value = FileUtils.formatBytes(stats.totalBytes),
                                    accent = primaryColor,
                                    modifier = Modifier.weight(1f)
                                )
                                StatKpiCard(
                                    icon = Icons.Outlined.CheckCircle,
                                    label = "Success rate",
                                    value = "${stats.successRatePercent}%",
                                    accent = extra.success,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(ShareDropSpacing.sm)
                            ) {
                                StatKpiCard(
                                    icon = Icons.Outlined.BarChart,
                                    label = "Transfers",
                                    value = "${stats.totalTransfers}",
                                    accent = secondaryColor,
                                    modifier = Modifier.weight(1f)
                                )
                                StatKpiCard(
                                    icon = Icons.Outlined.Schedule,
                                    label = "Avg time",
                                    value = if (stats.avgDurationSeconds > 0L) "${stats.avgDurationSeconds}s" else "—",
                                    accent = extra.warning,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // Sent vs Received Chart Card
                    item {
                        SpecCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(ShareDropSpacing.screen),
                                verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)
                            ) {
                                Text(
                                    text = "Sent vs received",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                val maxBytes = maxOf(stats.sentBytes, stats.receivedBytes, 1L)
                                val sentRatio = (stats.sentBytes.toFloat() / maxBytes.toFloat()).coerceIn(0f, 1f)
                                val receivedRatio = (stats.receivedBytes.toFloat() / maxBytes.toFloat()).coerceIn(0f, 1f)

                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(64.dp)
                                ) {
                                    val barHeight = 20.dp.toPx()
                                    val gap = 16.dp.toPx()
                                    val radius = CornerRadius(barHeight / 2f, barHeight / 2f)

                                    // Sent track & bar
                                    drawRoundRect(
                                        color = trackColor,
                                        topLeft = Offset(0f, 4.dp.toPx()),
                                        size = Size(size.width, barHeight),
                                        cornerRadius = radius
                                    )
                                    if (sentRatio > 0f) {
                                        drawRoundRect(
                                            color = primaryColor,
                                            topLeft = Offset(0f, 4.dp.toPx()),
                                            size = Size((size.width * sentRatio).coerceAtLeast(barHeight), barHeight),
                                            cornerRadius = radius
                                        )
                                    }

                                    // Received track & bar
                                    val y2 = 4.dp.toPx() + barHeight + gap
                                    drawRoundRect(
                                        color = trackColor,
                                        topLeft = Offset(0f, y2),
                                        size = Size(size.width, barHeight),
                                        cornerRadius = radius
                                    )
                                    if (receivedRatio > 0f) {
                                        drawRoundRect(
                                            color = secondaryColor,
                                            topLeft = Offset(0f, y2),
                                            size = Size((size.width * receivedRatio).coerceAtLeast(barHeight), barHeight),
                                            cornerRadius = radius
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    LegendStat(
                                        color = primaryColor,
                                        icon = Icons.Outlined.Upload,
                                        label = "Sent (${stats.sentCount})",
                                        value = FileUtils.formatBytes(stats.sentBytes)
                                    )
                                    LegendStat(
                                        color = secondaryColor,
                                        icon = Icons.Outlined.Download,
                                        label = "Received (${stats.receivedCount})",
                                        value = FileUtils.formatBytes(stats.receivedBytes)
                                    )
                                }
                            }
                        }
                    }

                    // Breakdown by Connection Method
                    if (stats.methodBreakdown.isNotEmpty()) {
                        item {
                            SpecCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(ShareDropSpacing.screen),
                                    verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)
                                ) {
                                    Text(
                                        text = "By connection method",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    val totalCount = stats.totalTransfers.coerceAtLeast(1)
                                    stats.methodBreakdown.forEachIndexed { idx, row ->
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = row.method.label,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = "${row.count} • ${FileUtils.formatBytes(row.bytes)}",
                                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            LinearProgressIndicator(
                                                progress = { (row.count.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f) },
                                                color = if (idx % 2 == 0) primaryColor else secondaryColor,
                                                trackColor = trackColor,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(6.dp)
                                                    .clip(RoundedCornerShape(ShareDropRadius.chip))
                                            )
                                        }
                                        if (idx < stats.methodBreakdown.lastIndex) {
                                            HorizontalDivider(
                                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Completed / Failed summary
                    item {
                        SpecCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(ShareDropSpacing.screen),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "${stats.completedTransfers}",
                                        style = MaterialTheme.typography.headlineSmall.tabular(),
                                        color = extra.success,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Completed",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "${stats.failedTransfers}",
                                        style = MaterialTheme.typography.headlineSmall.tabular(),
                                        color = if (stats.failedTransfers > 0) extra.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Failed",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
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

@Composable
private fun StatKpiCard(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    SpecCard(modifier = modifier) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.tabular(),
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LegendStat(
    color: Color,
    icon: ImageVector,
    label: String,
    value: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.tabular(),
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
