package com.kruzenlab.nexoracloud.ui.transfers

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kruzenlab.nexoracloud.data.local.TransferRecord
import com.kruzenlab.nexoracloud.data.local.TransferStatus
import com.kruzenlab.nexoracloud.transfer.NexoraTransferControl
import com.kruzenlab.nexoracloud.ui.components.NexoraCard
import com.kruzenlab.nexoracloud.ui.components.NexoraEmptyState
import com.kruzenlab.nexoracloud.ui.components.NexoraSectionHeader
import com.kruzenlab.nexoracloud.ui.components.formatBytes
import com.kruzenlab.nexoracloud.ui.theme.LocalNexoraColors
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransferCenterScreen(
    state: TransferCenterUiState,
    onSelectTab: (TransferCenterTab) -> Unit,
    onUploadFiles: () -> Unit,
    onUploadFolder: () -> Unit,
    onPickDownloadFolder: (preferRemovable: Boolean) -> Unit,
    onToggleWifiOnly: (Boolean) -> Unit,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onCancelAll: () -> Unit,
    onRetryFailed: () -> Unit,
    onClearCompleted: () -> Unit,
    onPauseItem: (TransferRecord) -> Unit,
    onResumeItem: (TransferRecord) -> Unit,
    onCancelItem: (TransferRecord) -> Unit,
    onRetryItem: (TransferRecord) -> Unit,
    onDeleteItem: (TransferRecord) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val ext = LocalNexoraColors.current

    val hasActive = state.allTransfers.any { NexoraTransferControl.isActive(it) }
    val hasPaused = state.allTransfers.any { NexoraTransferControl.isPaused(it) }
    val hasFailed = state.allTransfers.any { it.status == TransferStatus.FAILED }
    val hasFinished = state.allTransfers.any {
        it.status == TransferStatus.COMPLETED || it.status == TransferStatus.FAILED || it.status == TransferStatus.CANCELLED
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // ------------------------------------------------------------ Header + SAF Target + Wi-Fi Only
        item {
            NexoraCard(elevated = true) {
                NexoraSectionHeader(
                    title = "Transfer Center",
                    subtitle = "${state.activeSource?.title ?: "Saved Messages"} (chatId ${state.activeChatId})",
                    trailing = {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(onClick = onUploadFolder) {
                                Text("Folder")
                            }
                            Button(onClick = onUploadFiles) {
                                Text("Upload")
                            }
                        }
                    }
                )

                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ext.cardSurfaceElevated,
                    border = BorderStroke(1.dp, ext.hairlineBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "SAF Download Destination (Internal / SD Card / USB OTG)",
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.primary
                        )
                        Text(
                            text = if (state.downloadTreeWritable) {
                                "${state.downloadTreeLabel} · Write granted"
                            } else if (state.downloadTreeUri != null) {
                                "${state.downloadTreeLabel} · Re-grant write permission needed"
                            } else {
                                "No download destination folder selected yet"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurface
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = { onPickDownloadFolder(false) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Pick SAF Folder")
                            }
                            OutlinedButton(
                                onClick = { onPickDownloadFolder(true) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.SdStorage, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(state.removableStorageLabel ?: "SD / USB OTG", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Wi-Fi Only Transfers", style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                        Text(
                            text = if (state.wifiOnly) "Waiting for unmetered Wi-Fi before WorkManager runs" else "Allowed on Wi-Fi or cellular data",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                    Switch(checked = state.wifiOnly, onCheckedChange = onToggleWifiOnly)
                }
            }
        }

        // ------------------------------------------------------------ Global Controls
        item {
            NexoraCard {
                Text("Global Queue Controls", style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(onClick = onPauseAll, enabled = hasActive) {
                        Icon(Icons.Rounded.Pause, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Pause All")
                    }
                    FilledTonalButton(onClick = onResumeAll, enabled = hasPaused) {
                        Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Resume All")
                    }
                    OutlinedButton(onClick = onCancelAll, enabled = hasActive || hasPaused) {
                        Icon(Icons.Rounded.Cancel, null, modifier = Modifier.size(16.dp), tint = cs.error)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Cancel All", color = if (hasActive || hasPaused) cs.error else cs.onSurfaceVariant)
                    }
                    OutlinedButton(onClick = onRetryFailed, enabled = hasFailed) {
                        Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Retry Failed")
                    }
                    OutlinedButton(onClick = onClearCompleted, enabled = hasFinished) {
                        Icon(Icons.Rounded.DoneAll, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Clear Completed")
                    }
                }
            }
        }

        // ------------------------------------------------------------ 7 Tabs Strip
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TransferCenterTab.entries.forEach { tab ->
                    val selected = tab == state.selectedTab
                    val count = state.countsByTab[tab] ?: 0
                    Surface(
                        onClick = { onSelectTab(tab) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) cs.primaryContainer else ext.cardSurface,
                        border = BorderStroke(1.dp, if (selected) cs.primary else ext.hairlineBorder)
                    ) {
                        Text(
                            text = "${tab.label} ($count)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) cs.onPrimaryContainer else cs.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        // ------------------------------------------------------------ List / Empty State
        if (state.filteredTransfers.isEmpty()) {
            item {
                NexoraCard {
                    NexoraEmptyState(
                        icon = Icons.Rounded.SwapVert,
                        title = "No ${state.selectedTab.label} Transfers",
                        description = "Queue files or folders to upload to Telegram TDLib, or download files via SAF to Internal Storage, SD Card, or USB OTG."
                    )
                }
            }
        } else {
            items(state.filteredTransfers, key = { it.id }) { item ->
                TransferItemCard(
                    record = item,
                    nowMs = state.nowMs,
                    onPause = { onPauseItem(item) },
                    onResume = { onResumeItem(item) },
                    onCancel = { onCancelItem(item) },
                    onRetry = { onRetryItem(item) },
                    onDelete = { onDeleteItem(item) }
                )
            }
        }
    }
}

@Composable
private fun TransferItemCard(
    record: TransferRecord,
    nowMs: Long,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val ext = LocalNexoraColors.current
    val isUpload = record.direction == "UPLOAD"
    val statusColor = when (record.status) {
        TransferStatus.RUNNING -> cs.primary
        TransferStatus.COMPLETED -> Color(0xFF16A34A)
        TransferStatus.PAUSED -> Color(0xFFD97706)
        TransferStatus.FAILED -> cs.error
        TransferStatus.CANCELLED -> cs.onSurfaceVariant
        else -> cs.secondary
    }

    NexoraCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = statusColor.copy(alpha = 0.14f)
            ) {
                Icon(
                    imageVector = if (isUpload) Icons.Rounded.CloudUpload else Icons.Rounded.CloudDownload,
                    contentDescription = record.direction,
                    tint = statusColor,
                    modifier = Modifier.padding(8.dp).size(20.dp)
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = record.fileName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${record.direction} · ${record.status} · /${record.folderPath.ifEmpty { "Root" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor
                )
            }

            Text(
                text = "${record.progress}%",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = statusColor
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { (record.progress / 100f).coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = statusColor
        )

        Spacer(modifier = Modifier.height(8.dp))
        // Live real transfer telemetry row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            MetricLabel("Transferred", "${formatBytes(record.bytesDone)} / ${formatBytes(record.bytesTotal)}")
            MetricLabel(
                "Speed",
                if (record.status == TransferStatus.RUNNING && record.speedBps > 0L) {
                    "${formatBytes(record.speedBps)}/s"
                } else "—"
            )
            MetricLabel("Elapsed", formatSecondsHms(record.elapsedMs(nowMs) / 1000L))
            MetricLabel(
                "ETA",
                if (record.etaSeconds >= 0L) formatSecondsHms(record.etaSeconds) else "—"
            )
        }

        if (record.chunkTotal > 1) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = buildString {
                    append("Chunk ${record.chunkIndex.coerceAtLeast(1)}/${record.chunkTotal}")
                    if (record.chunkGroup.isNotBlank()) append(" · Group ${record.chunkGroup}")
                    if (record.chunkSizeBytes > 0L) append(" · Split ${record.chunkSizeBytes / (1024L * 1024L)} MiB")
                },
                style = MaterialTheme.typography.labelSmall,
                color = cs.primary
            )
        }

        if (record.message.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = record.message,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant
            )
        }

        if (record.sha256.isNotBlank()) {
            Text(
                text = "SHA-256: ${record.sha256.take(16)}… · ${record.timestampWib}",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = cs.onSurfaceVariant
            )
        } else {
            Text(
                text = record.timestampWib,
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant
            )
        }

        if (record.errorDetail.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = cs.errorContainer.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, cs.error.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Rounded.ErrorOutline, null, tint = cs.error, modifier = Modifier.size(16.dp))
                    Text(
                        text = record.errorDetail,
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onErrorContainer
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            when {
                NexoraTransferControl.isActive(record) -> {
                    TextButton(onClick = onPause) {
                        Icon(Icons.Rounded.Pause, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Pause")
                    }
                    TextButton(onClick = onCancel) {
                        Icon(Icons.Rounded.Cancel, null, modifier = Modifier.size(16.dp), tint = cs.error)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Cancel", color = cs.error)
                    }
                }
                NexoraTransferControl.isPaused(record) -> {
                    TextButton(onClick = onResume) {
                        Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Resume")
                    }
                    TextButton(onClick = onCancel) {
                        Icon(Icons.Rounded.Cancel, null, modifier = Modifier.size(16.dp), tint = cs.error)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Cancel", color = cs.error)
                    }
                }
                NexoraTransferControl.isRetryable(record) -> {
                    TextButton(onClick = onRetry) {
                        Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Retry")
                    }
                    TextButton(onClick = onDelete) {
                        Icon(Icons.Rounded.DeleteOutline, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Remove")
                    }
                }
                else -> {
                    TextButton(onClick = onDelete) {
                        Icon(Icons.Rounded.DeleteOutline, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Remove")
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricLabel(title: String, value: String) {
    val cs = MaterialTheme.colorScheme
    Column {
        Text(title, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
    }
}

private fun formatSecondsHms(totalSeconds: Long): String {
    val s = totalSeconds.coerceAtLeast(0L)
    val hrs = s / 3600L
    val mins = (s % 3600L) / 60L
    val secs = s % 60L
    return if (hrs > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}
