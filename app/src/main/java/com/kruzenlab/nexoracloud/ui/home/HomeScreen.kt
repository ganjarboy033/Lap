package com.kruzenlab.nexoracloud.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kruzenlab.nexoracloud.data.local.ActivityRecord
import com.kruzenlab.nexoracloud.data.local.CategoryMetric
import com.kruzenlab.nexoracloud.data.local.FileCategory
import com.kruzenlab.nexoracloud.data.local.IndexedFileRecord
import com.kruzenlab.nexoracloud.data.local.LocalFileDatabase
import com.kruzenlab.nexoracloud.data.local.StorageOverviewStats
import com.kruzenlab.nexoracloud.data.local.StorageSourceRecord
import com.kruzenlab.nexoracloud.data.local.TransferSummary
import com.kruzenlab.nexoracloud.ui.components.NexoraCard
import com.kruzenlab.nexoracloud.ui.components.NexoraEmptyState
import com.kruzenlab.nexoracloud.ui.components.NexoraSectionHeader
import com.kruzenlab.nexoracloud.ui.components.categoryIcon
import com.kruzenlab.nexoracloud.ui.components.formatBytes
import com.kruzenlab.nexoracloud.ui.components.formatDurationMs
import com.kruzenlab.nexoracloud.ui.theme.LocalNexoraColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    state: HomeDashboardUiState,
    onUploadFile: () -> Unit,
    onUploadFolder: () -> Unit,
    onDownloadAction: () -> Unit,
    onBrowseDrive: () -> Unit,
    onOpenGallery: () -> Unit,
    onViewTransfers: () -> Unit,
    onSwitchStorage: (Long) -> Unit,
    onAddStorageSource: (Long, String, String) -> Unit,
    onOpenTelegramExplorer: () -> Unit,
    onOpenTelegramAuth: () -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onOpenFile: (IndexedFileRecord) -> Unit = {}
) {
    val cs = MaterialTheme.colorScheme
    val ext = LocalNexoraColors.current
    var showSourceSheet by remember { mutableStateOf(false) }
    var showAddChannelDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Storage Overview (real SQLite totals + category breakdown)
        item {
            StorageOverviewCard(
                overview = state.overview,
                activeSource = state.activeSource,
                onOpenSwitcher = { showSourceSheet = true }
            )
        }

        // 2. Quick Actions (all 7 required actions)
        item {
            QuickActionsCard(
                onUploadFile = onUploadFile,
                onUploadFolder = onUploadFolder,
                onDownload = onDownloadAction,
                onBrowseDrive = onBrowseDrive,
                onOpenGallery = onOpenGallery,
                onSwitchStorage = { showSourceSheet = true },
                onViewTransfers = onViewTransfers
            )
        }

        // 3. Active Transfers Summary
        item {
            ActiveTransfersSummaryCard(
                summary = state.transferSummary,
                onViewTransfers = onViewTransfers
            )
        }

        // 4. Storage Sources Switcher Strip
        item {
            StorageSourcesCard(
                sources = state.storageSources,
                activeChatId = state.activeChatId,
                onSelect = onSwitchStorage,
                onAddSource = { showAddChannelDialog = true },
                onOpenExplorer = onOpenTelegramExplorer
            )
        }

        // 5. Recent Files (strictly from SQLite)
        item {
            RecentFilesCard(
                files = state.recentFiles,
                onBrowseDrive = onBrowseDrive,
                onToggleFavorite = onToggleFavorite,
                onOpenFile = onOpenFile
            )
        }

        // 6. Recent Activities (Asia/Jakarta WIB timestamps)
        item {
            RecentActivitiesCard(activities = state.recentActivities)
        }
    }

    if (showSourceSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSourceSheet = false },
            containerColor = cs.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Switch Storage Source",
                    style = MaterialTheme.typography.titleLarge,
                    color = cs.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Each Telegram chatId maintains an isolated SQLite catalog, folder tree, and transfer queue.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(14.dp))
                state.storageSources.forEach { src ->
                    val selected = src.chatId == state.activeChatId
                    Surface(
                        onClick = {
                            onSwitchStorage(src.chatId)
                            showSourceSheet = false
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) cs.primaryContainer else ext.cardSurfaceElevated,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (selected) cs.primary else ext.hairlineBorder
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Storage,
                                contentDescription = null,
                                tint = if (selected) cs.onPrimaryContainer else cs.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = src.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (selected) cs.onPrimaryContainer else cs.onSurface
                                )
                                Text(
                                    text = "${src.kind} • chatId: ${src.chatId}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (selected) cs.onPrimaryContainer.copy(alpha = 0.8f) else cs.onSurfaceVariant
                                )
                            }
                            if (selected) {
                                Text(
                                    text = "ACTIVE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onPrimaryContainer,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            showSourceSheet = false
                            onOpenTelegramExplorer()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Telegram Explorer")
                    }
                    OutlinedButton(
                        onClick = {
                            showSourceSheet = false
                            onOpenTelegramAuth()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Telegram Auth")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        showSourceSheet = false
                        showAddChannelDialog = true
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Register Channel / Storage ID")
                }
                Spacer(modifier = Modifier.height(18.dp))
            }
        }
    }

    if (showAddChannelDialog) {
        AddStorageSourceDialog(
            onDismiss = { showAddChannelDialog = false },
            onSave = { chatId, title, kind ->
                onAddStorageSource(chatId, title, kind)
                showAddChannelDialog = false
            }
        )
    }
}

@Composable
private fun StorageOverviewCard(
    overview: StorageOverviewStats?,
    activeSource: StorageSourceRecord?,
    onOpenSwitcher: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val totalFiles = overview?.totalFiles ?: 0L
    val totalBytes = overview?.totalBytes ?: 0L

    NexoraCard(elevated = true) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "STORAGE OVERVIEW",
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.primary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = formatBytes(totalBytes),
                    style = MaterialTheme.typography.headlineSmall,
                    color = cs.onSurface
                )
                Text(
                    text = "$totalFiles files · ${overview?.totalFolders ?: 0} folders · ${overview?.favoriteCount ?: 0} favorites",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
            FilledTonalButton(onClick = onOpenSwitcher) {
                Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = activeSource?.title?.take(16) ?: "Saved Messages",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(color = LocalNexoraColors.current.hairlineBorder)
        Spacer(modifier = Modifier.height(12.dp))

        val categories = overview?.breakdownList ?: listOf(
            CategoryMetric(FileCategory.IMAGE, "Images", 0, 0),
            CategoryMetric(FileCategory.VIDEO, "Videos", 0, 0),
            CategoryMetric(FileCategory.AUDIO, "Audio", 0, 0),
            CategoryMetric(FileCategory.DOCUMENT, "Documents", 0, 0),
            CategoryMetric(FileCategory.ARCHIVE, "Archives", 0, 0)
        )

        categories.forEach { metric ->
            val ratio = if (totalBytes > 0L) (metric.bytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
            CategoryBreakdownRow(metric = metric, fraction = ratio)
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (totalFiles == 0L) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = cs.primaryContainer.copy(alpha = 0.55f)
            ) {
                Text(
                    text = "This storage source currently has 0 indexed files. Use Upload File or Upload Folder below to stage media & documents with real SHA-256 and metadata.",
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
private fun CategoryBreakdownRow(metric: CategoryMetric, fraction: Float) {
    val cs = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = categoryIcon(metric.category),
                    contentDescription = null,
                    tint = cs.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = metric.label,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface
                )
            }
            Text(
                text = "${metric.count} · ${formatBytes(metric.bytes)}",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = cs.primary,
            trackColor = cs.surfaceVariant
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickActionsCard(
    onUploadFile: () -> Unit,
    onUploadFolder: () -> Unit,
    onDownload: () -> Unit,
    onBrowseDrive: () -> Unit,
    onOpenGallery: () -> Unit,
    onSwitchStorage: () -> Unit,
    onViewTransfers: () -> Unit
) {
    val actions = listOf(
        Triple("Upload File", Icons.Rounded.UploadFile, onUploadFile),
        Triple("Upload Folder", Icons.Rounded.CreateNewFolder, onUploadFolder),
        Triple("Download", Icons.Rounded.Download, onDownload),
        Triple("Browse Drive", Icons.Rounded.FolderOpen, onBrowseDrive),
        Triple("Open Gallery", Icons.Rounded.PhotoLibrary, onOpenGallery),
        Triple("Switch Storage", Icons.Rounded.SwapHoriz, onSwitchStorage),
        Triple("View Transfers", Icons.Rounded.SwapVert, onViewTransfers)
    )

    NexoraCard {
        NexoraSectionHeader(
            title = "Quick Actions",
            subtitle = "SAF pickers, navigation & storage switching"
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            actions.forEach { (label, icon, click) ->
                QuickActionTile(
                    label = label,
                    icon = icon,
                    onClick = click
                )
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = cs.secondaryContainer.copy(alpha = 0.72f),
        border = androidx.compose.foundation.BorderStroke(1.dp, LocalNexoraColors.current.hairlineBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = cs.onSecondaryContainer,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSecondaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ActiveTransfersSummaryCard(
    summary: TransferSummary,
    onViewTransfers: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    NexoraCard {
        NexoraSectionHeader(
            title = "Active Transfers",
            subtitle = "${summary.runningCount} running · ${summary.queuedCount} queued · ${summary.completedCount} done · ${summary.failedCount} failed",
            trailing = {
                TextButton(onClick = onViewTransfers) {
                    Text("View All")
                }
            }
        )
        if (summary.activeItems.isEmpty()) {
            NexoraEmptyState(
                icon = Icons.Rounded.SwapVert,
                title = "No Active Transfers",
                description = "Queued uploads and downloads for this Telegram chatId will track live progress here."
            )
        } else {
            summary.activeItems.forEach { item ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = item.fileName,
                            style = MaterialTheme.typography.titleSmall,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${item.direction} · ${item.status}",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { (item.progress / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                    Text(
                        text = "${formatBytes(item.bytesDone)} / ${formatBytes(item.bytesTotal)} • ${item.timestampWib}",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun StorageSourcesCard(
    sources: List<StorageSourceRecord>,
    activeChatId: Long,
    onSelect: (Long) -> Unit,
    onAddSource: () -> Unit,
    onOpenExplorer: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val ext = LocalNexoraColors.current
    NexoraCard {
        NexoraSectionHeader(
            title = "Storage Sources",
            subtitle = "Isolated SQLite stores per Telegram chatId",
            trailing = {
                Row {
                    TextButton(onClick = onOpenExplorer) {
                        Text("Explore")
                    }
                    TextButton(onClick = onAddSource) {
                        Text("+ Add")
                    }
                }
            }
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            sources.forEach { src ->
                val selected = src.chatId == activeChatId
                Surface(
                    onClick = { onSelect(src.chatId) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) cs.primaryContainer else ext.cardSurfaceElevated,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (selected) cs.primary else ext.hairlineBorder
                    )
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text(
                            text = src.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (selected) cs.onPrimaryContainer else cs.onSurface
                        )
                        Text(
                            text = "ID: ${src.chatId} · ${src.kind}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = if (selected) cs.onPrimaryContainer.copy(alpha = 0.8f) else cs.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentFilesCard(
    files: List<IndexedFileRecord>,
    onBrowseDrive: () -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onOpenFile: (IndexedFileRecord) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    NexoraCard {
        NexoraSectionHeader(
            title = "Recent Files",
            subtitle = "Latest indexed entries in active storage",
            trailing = {
                TextButton(onClick = onBrowseDrive) {
                    Text("Drive")
                }
            }
        )
        if (files.isEmpty()) {
            NexoraEmptyState(
                icon = Icons.Rounded.CloudQueue,
                title = "No Files Yet",
                description = "Tap Upload File or Upload Folder to index local items or connect Telegram TDLib in Settings."
            )
        } else {
            files.forEachIndexed { idx, file ->
                if (idx > 0) HorizontalDivider(color = LocalNexoraColors.current.hairlineBorder)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenFile(file) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(cs.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = categoryIcon(file.category),
                            contentDescription = null,
                            tint = cs.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = file.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val dims = if (file.width > 0 && file.height > 0) " · ${file.width}×${file.height}" else ""
                        val dur = if (file.durationMs > 0L) " · ${formatDurationMs(file.durationMs)}" else ""
                        Text(
                            text = "${formatBytes(file.sizeBytes)}$dims$dur · ${file.timestampWib}",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { onToggleFavorite(file.id) }) {
                        Icon(
                            imageVector = if (file.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                            contentDescription = "Favorite",
                            tint = if (file.isFavorite) cs.primary else cs.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentActivitiesCard(activities: List<ActivityRecord>) {
    val cs = MaterialTheme.colorScheme
    NexoraCard {
        NexoraSectionHeader(
            title = "Recent Activities",
            subtitle = "Audit trail in Asia/Jakarta (WIB)"
        )
        if (activities.isEmpty()) {
            NexoraEmptyState(
                icon = Icons.Rounded.History,
                title = "No Recorded Activity",
                description = "Folder creations, imports, transfers, and storage switches appear here with WIB timestamps."
            )
        } else {
            activities.forEachIndexed { idx, act ->
                if (idx > 0) HorizontalDivider(color = LocalNexoraColors.current.hairlineBorder)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(cs.primary)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${act.action.uppercase()} · ${act.targetName}",
                            style = MaterialTheme.typography.titleSmall,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = act.timestampWib,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AddStorageSourceDialog(
    onDismiss: () -> Unit,
    onSave: (Long, String, String) -> Unit
) {
    var chatIdRaw by remember { mutableStateOf("") }
    var titleRaw by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(LocalFileDatabase.SOURCE_CHANNEL) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Storage Source") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Register a Telegram channel/supergroup chatId (e.g. -1001234567890) or a custom vault ID.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = chatIdRaw,
                    onValueChange = { chatIdRaw = it; errorText = null },
                    label = { Text("Telegram chatId") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = titleRaw,
                    onValueChange = { titleRaw = it },
                    label = { Text("Display Title") },
                    placeholder = { Text("Nexora Archive Channel") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        LocalFileDatabase.SOURCE_CHANNEL to "Channel",
                        LocalFileDatabase.SOURCE_SUPERGROUP to "Supergroup",
                        LocalFileDatabase.SOURCE_LOCAL to "Local"
                    ).forEach { (k, label) ->
                        OutlinedButton(
                            onClick = { kind = k },
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (kind == k) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            )
                        ) {
                            Text(label, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val id = chatIdRaw.trim().toLongOrNull()
                    if (id == null) {
                        errorText = "Enter a valid numeric chatId."
                    } else {
                        onSave(id, titleRaw.ifBlank { "Telegram Storage ($id)" }, kind)
                    }
                }
            ) {
                Text("Save & Switch")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
