package com.kruzenlab.nexoracloud.ui.tools

import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileCopy
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kruzenlab.nexoracloud.data.local.IndexedFileRecord
import com.kruzenlab.nexoracloud.ui.components.NexoraBadge
import com.kruzenlab.nexoracloud.ui.components.NexoraCard
import com.kruzenlab.nexoracloud.ui.components.NexoraEmptyState
import com.kruzenlab.nexoracloud.ui.components.NexoraSectionHeader

@Composable
fun StorageAnalyzerPanel(
    state: ToolsUiState,
    viewModel: ToolsViewModel,
    onSwitchStorage: (Long) -> Unit,
    onOpenViewer: (IndexedFileRecord, List<IndexedFileRecord>) -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val analysis = state.analysis

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.analyzerBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        NexoraCard(elevated = true) {
            NexoraSectionHeader(
                title = "Storage Analyzer",
                subtitle = "Real SQLite metrics across all indexed storage sources",
                trailing = {
                    IconButton(onClick = viewModel::refreshStorageAnalysis) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh Analysis")
                    }
                }
            )
            if (analysis == null) {
                Text("Calculating SQLite storage metrics...", style = MaterialTheme.typography.bodyMedium)
            } else {
                Text(
                    text = Formatter.formatFileSize(context, analysis.totalBytes),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = cs.primary
                )
                Text(
                    text = "${analysis.totalFiles} active file(s) · ${analysis.totalFolders} folder(s) · ${analysis.totalSources} source(s) · ${analysis.totalFavorites} favorite(s) · ${analysis.totalTrashed} in Trash",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(12.dp))
                Text("Breakdown by Category", style = MaterialTheme.typography.labelLarge, color = cs.onSurface)
                Spacer(modifier = Modifier.height(6.dp))

                val denom = analysis.totalBytes.coerceAtLeast(1L).toFloat()
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    analysis.categoryTotals.forEach { metric ->
                        val ratio = (metric.bytes.toFloat() / denom).coerceIn(0f, 1f)
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${metric.label} (${metric.count})",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = Formatter.formatShortFileSize(context, metric.bytes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.primary
                                )
                            }
                            LinearProgressIndicator(
                                progress = { ratio },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        if (analysis != null) {
            NexoraCard {
                NexoraSectionHeader(
                    title = "Source-to-Source Comparison",
                    subtitle = "Isolated metrics per Telegram chatId"
                )
                if (analysis.perSource.isEmpty()) {
                    NexoraEmptyState(
                        icon = Icons.Rounded.Storage,
                        title = "No Storage Sources",
                        description = "Add a Telegram chat, channel, or supergroup in Telegram Explorer."
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val maxSourceBytes = analysis.perSource.maxOfOrNull { it.overview.totalBytes }?.coerceAtLeast(1L) ?: 1L
                        analysis.perSource.forEach { item ->
                            val ratio = (item.overview.totalBytes.toFloat() / maxSourceBytes.toFloat()).coerceIn(0f, 1f)
                            NexoraCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSwitchStorage(item.source.chatId) }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                text = item.source.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (item.source.isActive) {
                                                NexoraBadge("ACTIVE")
                                            }
                                        }
                                        Text(
                                            text = "ID ${item.source.chatId} · ${item.overview.totalFiles} files · ${item.overview.totalFolders} folders",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = cs.onSurfaceVariant
                                        )
                                        Text(
                                            text = "Starred ${item.starredCount} · Archived ${item.archivedCount} · Trash ${item.overview.trashCount} · Dup Extra ${Formatter.formatShortFileSize(context, item.duplicateReclaimableBytes)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = cs.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = Formatter.formatShortFileSize(context, item.overview.totalBytes),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = cs.primary
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

            NexoraCard {
                NexoraSectionHeader(
                    title = "Largest Indexed Files",
                    subtitle = "Top ${analysis.largestFiles.size} by byte size across all sources"
                )
                if (analysis.largestFiles.isEmpty()) {
                    NexoraEmptyState(
                        icon = Icons.Rounded.Analytics,
                        title = "No Indexed Files Yet",
                        description = "Upload files or index a Telegram chat to inspect largest items."
                    )
                } else {
                    val sourceTitles = state.sources.associate { it.chatId to it.title }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        analysis.largestFiles.forEachIndexed { idx, file ->
                            NexoraCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenViewer(file, analysis.largestFiles) }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "#${idx + 1}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = cs.primary,
                                            modifier = Modifier.width(30.dp)
                                        )
                                        Icon(Icons.Rounded.InsertDriveFile, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(20.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = file.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${sourceTitles[file.chatId] ?: "Chat ${file.chatId}"} · ${file.folderPath.ifBlank { "/" }}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = cs.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Text(
                                        text = Formatter.formatShortFileSize(context, file.sizeBytes),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = cs.primary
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
fun DuplicateManagerPanel(
    state: ToolsUiState,
    viewModel: ToolsViewModel,
    onOpenViewer: (IndexedFileRecord, List<IndexedFileRecord>) -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val sourceTitles = remember(state.sources) { state.sources.associate { it.chatId to it.title } }

    var pendingLocalRemove by remember { mutableStateOf<List<IndexedFileRecord>?>(null) }
    var pendingTelegramDelete by remember { mutableStateOf<List<IndexedFileRecord>?>(null) }

    val totalGroups = state.duplicateGroups.size
    val extraCopies = state.duplicateGroups.sumOf { (it.files.size - 1).coerceAtLeast(0) }
    val reclaimableBytes = state.duplicateGroups.sumOf { it.reclaimableBytes }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.duplicateBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        NexoraCard(elevated = true) {
            NexoraSectionHeader(
                title = "SHA-256 Duplicate Manager",
                subtitle = "Manual inspection & cleanup only — NEXORA never auto-deletes files",
                trailing = {
                    IconButton(onClick = viewModel::refreshDuplicates) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Rescan Duplicates")
                    }
                }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !state.duplicateAllSources,
                    onClick = { viewModel.toggleDuplicateScopeAllSources(false) },
                    label = { Text("Active Storage") }
                )
                FilterChip(
                    selected = state.duplicateAllSources,
                    onClick = { viewModel.toggleDuplicateScopeAllSources(true) },
                    label = { Text("All Sources") }
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "$totalGroups duplicate group(s) · $extraCopies redundant copy(s) · ${Formatter.formatShortFileSize(context, reclaimableBytes)} reclaimable",
                style = MaterialTheme.typography.bodySmall,
                color = cs.primary,
                fontWeight = FontWeight.Medium
            )
        }

        if (state.duplicateGroups.isEmpty()) {
            NexoraCard {
                NexoraEmptyState(
                    icon = Icons.Rounded.FileCopy,
                    title = "No SHA-256 Duplicates Found",
                    description = "All indexed files with SHA-256 hashes in this scope are unique."
                )
            }
        } else {
            state.duplicateGroups.forEach { group ->
                val extras = group.files.drop(1)
                NexoraCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${group.files.size} identical copies · ${Formatter.formatShortFileSize(context, group.fileSizeBytes)} each",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "SHA-256: ${group.sha256.take(24)}...",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = cs.onSurfaceVariant
                            )
                        }
                        NexoraBadge(text = "Extra ${Formatter.formatShortFileSize(context, group.reclaimableBytes)}")
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        group.files.forEachIndexed { idx, file ->
                            NexoraCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenViewer(file, group.files) }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                text = file.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (idx == 0) {
                                                NexoraBadge("OLDEST")
                                            }
                                        }
                                        Text(
                                            text = "${sourceTitles[file.chatId] ?: "Chat ${file.chatId}"} · ${file.folderPath.ifBlank { "/" }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = cs.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${file.timestampWib} · msg=${file.tdMessageId}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                            color = cs.onSurfaceVariant
                                        )
                                    }
                                    Row {
                                        IconButton(onClick = { pendingLocalRemove = listOf(file) }) {
                                            Icon(
                                                Icons.Rounded.DeleteOutline,
                                                contentDescription = "Remove Local Index",
                                                tint = cs.primary
                                            )
                                        }
                                        if (file.tdMessageId != 0L) {
                                            IconButton(onClick = { pendingTelegramDelete = listOf(file) }) {
                                                Icon(
                                                    Icons.Rounded.DeleteForever,
                                                    contentDescription = "Delete from Telegram & Index",
                                                    tint = cs.error
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (extras.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { pendingLocalRemove = extras },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Unindex ${extras.size} Extra(s)")
                            }
                            if (extras.any { it.tdMessageId != 0L }) {
                                OutlinedButton(
                                    onClick = { pendingTelegramDelete = extras },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Delete ${extras.size} via TDLib", color = cs.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingLocalRemove?.let { targets ->
        AlertDialog(
            onDismissRequest = { pendingLocalRemove = null },
            title = { Text("Remove Local Index Reference(s)?") },
            text = {
                Text(
                    "Remove ${targets.size} duplicate entry(s) from NEXORA's local SQLite catalog? " +
                        "Telegram messages remain completely untouched."
                )
            },
            confirmButton = {
                Button(onClick = {
                    val ids = targets.map { it.id }
                    pendingLocalRemove = null
                    viewModel.removeLocalDuplicateIndex(ids)
                }) {
                    Text("Remove Local Index")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingLocalRemove = null }) { Text("Cancel") }
            }
        )
    }

    pendingTelegramDelete?.let { targets ->
        AlertDialog(
            onDismissRequest = { pendingTelegramDelete = null },
            title = { Text("Confirm Telegram Message Deletion") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "You are explicitly requesting TDLib to permanently delete ${targets.size} duplicate message(s) from Telegram:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    targets.take(5).forEach { f ->
                        Text(
                            text = "• ${f.name} (chat ${f.chatId}, msg ${f.tdMessageId})",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    if (targets.size > 5) {
                        Text("...and ${targets.size - 5} more.", style = MaterialTheme.typography.labelSmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError),
                    onClick = {
                        val list = targets
                        pendingTelegramDelete = null
                        viewModel.deleteDuplicatesFromIndexAndTelegram(list)
                    }
                ) {
                    Text("Confirm Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingTelegramDelete = null }) { Text("Cancel") }
            }
        )
    }
}
