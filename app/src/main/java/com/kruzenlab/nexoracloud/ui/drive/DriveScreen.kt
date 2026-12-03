package com.kruzenlab.nexoracloud.ui.drive

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kruzenlab.nexoracloud.data.cache.ThumbnailCacheManager
import com.kruzenlab.nexoracloud.data.local.DriveCategoryFilter
import com.kruzenlab.nexoracloud.data.local.DriveSortField
import com.kruzenlab.nexoracloud.data.local.IndexedFileRecord
import com.kruzenlab.nexoracloud.data.local.LabelRecord
import com.kruzenlab.nexoracloud.data.local.LocalFileDatabase
import com.kruzenlab.nexoracloud.data.local.StorageSourceRecord
import com.kruzenlab.nexoracloud.data.local.VirtualFolderRecord
import com.kruzenlab.nexoracloud.ui.components.NexoraCard
import com.kruzenlab.nexoracloud.ui.components.NexoraEmptyState
import com.kruzenlab.nexoracloud.ui.components.categoryIcon
import com.kruzenlab.nexoracloud.ui.components.formatBytes
import com.kruzenlab.nexoracloud.ui.components.formatDurationMs
import com.kruzenlab.nexoracloud.ui.theme.LocalNexoraColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private sealed interface DriveDialogState {
    data object None : DriveDialogState
    data object CreateFolder : DriveDialogState
    data class RenameFile(val file: IndexedFileRecord) : DriveDialogState
    data class RenameFolder(val folder: VirtualFolderRecord) : DriveDialogState
    data class MoveFiles(val fileIds: List<Long>) : DriveDialogState
    data class MoveFolder(val folder: VirtualFolderRecord) : DriveDialogState
    data class CopyFiles(val fileIds: List<Long>) : DriveDialogState
    data class CopyFolder(val folder: VirtualFolderRecord) : DriveDialogState
    data class ManageLabels(val fileIds: List<Long>) : DriveDialogState
    data class ConfirmPermanentDelete(val fileIds: List<Long>, val isEmptyTrash: Boolean = false) : DriveDialogState
    data class FileDetails(val file: IndexedFileRecord) : DriveDialogState
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DriveScreen(
    state: DriveUiState,
    onSelectCategory: (DriveCategoryFilter) -> Unit,
    onOpenFolder: (String) -> Unit,
    onNavigateUp: () -> Unit,
    onUpdateSearch: (String) -> Unit,
    onSetSort: (DriveSortField, Boolean) -> Unit,
    onSelectLabelFilter: (Long?) -> Unit,
    onUploadFile: () -> Unit,
    onCreateFolder: (String) -> Unit,
    onRenameFile: (Long, String) -> Unit,
    onRenameFolder: (String, String) -> Unit,
    onMoveFiles: (List<Long>, String) -> Unit,
    onMoveFolder: (String, String) -> Unit,
    onCopyFilesToSource: (List<Long>, Long, String, Boolean) -> Unit,
    onCopyFolderToSource: (String, Long, String) -> Unit,
    onMoveFileToTrash: (Long) -> Unit,
    onMoveFolderToTrash: (String) -> Unit,
    onTrashSelected: () -> Unit,
    onRestoreFile: (Long) -> Unit,
    onRestoreSelected: () -> Unit,
    onDeletePermanently: (List<Long>, Boolean) -> Unit,
    onEmptyTrash: (Boolean) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onToggleStarred: (Long) -> Unit,
    onToggleArchived: (Long) -> Unit,
    onBatchFavorite: (Boolean) -> Unit,
    onBatchStarred: (Boolean) -> Unit,
    onBatchArchived: (Boolean) -> Unit,
    onCreateAndAssignLabel: (List<Long>, String, String) -> Unit,
    onToggleLabelOnFiles: (List<Long>, Long, Boolean) -> Unit,
    onToggleSelectionMode: () -> Unit,
    onToggleFileSelection: (Long) -> Unit,
    onSelectAllVisible: () -> Unit,
    onClearSelection: () -> Unit,
    onOpenViewer: (IndexedFileRecord, List<IndexedFileRecord>) -> Unit,
    onDownloadFile: (IndexedFileRecord) -> Unit,
    onDownloadFiles: (List<IndexedFileRecord>) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val ext = LocalNexoraColors.current
    var dialog by remember { mutableStateOf<DriveDialogState>(DriveDialogState.None) }
    var showSortMenu by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // ------------------------------------------------------------ Header, Breadcrumbs, Search & Sort
        item {
            NexoraCard(elevated = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (state.selectedCategory == DriveCategoryFilter.ALL && state.currentFolderPath.isNotEmpty()) {
                            IconButton(onClick = onNavigateUp) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Parent folder")
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "CLOUD DRIVE · ${state.activeSource?.title ?: "Saved Messages"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = cs.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (state.selectedCategory == DriveCategoryFilter.ALL) {
                                    "/${state.currentFolderPath.ifEmpty { "Root" }}"
                                } else {
                                    state.selectedCategory.label
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            IconButton(onClick = { showSortMenu = true }) {
                                Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort")
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false }
                            ) {
                                DriveSortField.entries.forEach { field ->
                                    val active = state.sortBy == field
                                    DropdownMenuItem(
                                        text = {
                                            val arrow = if (active) (if (state.ascending) " ↑" else " ↓") else ""
                                            Text("Sort by ${field.label}$arrow")
                                        },
                                        onClick = {
                                            val nextAsc = if (active) !state.ascending else (field == DriveSortField.NAME)
                                            onSetSort(field, nextAsc)
                                            showSortMenu = false
                                        }
                                    )
                                }
                            }
                        }
                        IconButton(onClick = onToggleSelectionMode) {
                            Icon(
                                Icons.Rounded.Checklist,
                                contentDescription = "Multi-select",
                                tint = if (state.selectionMode) cs.primary else cs.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { dialog = DriveDialogState.CreateFolder }) {
                            Icon(Icons.Rounded.CreateNewFolder, contentDescription = "New Folder")
                        }
                        FilledTonalButton(onClick = onUploadFile) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                // Breadcrumbs for ALL view
                if (state.selectedCategory == DriveCategoryFilter.ALL && state.currentFolderPath.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            onClick = { onOpenFolder("") },
                            shape = RoundedCornerShape(8.dp),
                            color = cs.surfaceContainerHighest.copy(alpha = 0.6f)
                        ) {
                            Text(
                                text = "Root",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        val segments = state.currentFolderPath.split('/')
                        var acc = ""
                        segments.forEach { seg ->
                            acc = if (acc.isEmpty()) seg else "$acc/$seg"
                            val pathTarget = acc
                            Text("/", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                            Surface(
                                onClick = { onOpenFolder(pathTarget) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (pathTarget == state.currentFolderPath) cs.primaryContainer else cs.surfaceContainerHighest.copy(alpha = 0.6f)
                            ) {
                                Text(
                                    text = seg,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (pathTarget == state.currentFolderPath) cs.onPrimaryContainer else cs.onSurface,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onUpdateSearch,
                    placeholder = { Text("Search file name, MIME type, or folder...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (state.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onUpdateSearch("") }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (state.isBusy) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        }

        // ------------------------------------------------------------ 13 Categories Strip
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DriveCategoryFilter.entries.forEach { cat ->
                    val selected = state.selectedCategory == cat
                    Surface(
                        onClick = { onSelectCategory(cat) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) cs.primaryContainer else ext.cardSurface,
                        border = BorderStroke(1.dp, if (selected) cs.primary else ext.hairlineBorder)
                    ) {
                        Text(
                            text = cat.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) cs.onPrimaryContainer else cs.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        // ------------------------------------------------------------ Labels Filter Row
        if (state.selectedCategory == DriveCategoryFilter.LABELS) {
            item {
                NexoraCard {
                    Text("Filter by Label", style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                    Spacer(modifier = Modifier.height(8.dp))
                    if (state.labels.isEmpty()) {
                        Text(
                            text = "No labels created in this storage source yet. Open any file's menu to assign or create labels.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val allSel = state.selectedLabelId == null
                            Surface(
                                onClick = { onSelectLabelFilter(null) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (allSel) cs.primaryContainer else ext.cardSurfaceElevated,
                                border = BorderStroke(1.dp, if (allSel) cs.primary else ext.hairlineBorder)
                            ) {
                                Text("All Labeled", modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium)
                            }
                            state.labels.forEach { lbl ->
                                val sel = state.selectedLabelId == lbl.id
                                val dotColor = parseHexColorOrDefault(lbl.colorHex, cs.primary)
                                Surface(
                                    onClick = { onSelectLabelFilter(lbl.id) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (sel) cs.primaryContainer else ext.cardSurfaceElevated,
                                    border = BorderStroke(1.dp, if (sel) cs.primary else ext.hairlineBorder)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(dotColor)
                                        )
                                        Text(lbl.name, style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // ------------------------------------------------------------ Trash Action Banner
        if (state.selectedCategory == DriveCategoryFilter.TRASH && state.files.isNotEmpty()) {
            item {
                NexoraCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Trash (${state.files.size} items)", style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                            Text("Restore items or permanently remove them from catalog.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        }
                        OutlinedButton(
                            onClick = {
                                dialog = DriveDialogState.ConfirmPermanentDelete(
                                    fileIds = state.files.map { it.id },
                                    isEmptyTrash = true
                                )
                            }
                        ) {
                            Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp), tint = cs.error)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Empty Trash", color = cs.error)
                        }
                    }
                }
            }
        }

        // ------------------------------------------------------------ Multi-Select Batch Action Bar
        if (state.selectionMode || state.selectedFileIds.isNotEmpty()) {
            item {
                NexoraCard(elevated = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${state.selectedFileIds.size} selected",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = cs.primary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = onSelectAllVisible) { Text("Select All") }
                            TextButton(onClick = onClearSelection) { Text("Clear") }
                        }
                    }
                    if (state.selectedFileIds.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        val selectedIds = state.selectedFileIds.toList()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (state.selectedCategory == DriveCategoryFilter.TRASH) {
                                FilledTonalButton(onClick = onRestoreSelected) {
                                    Icon(Icons.Rounded.RestoreFromTrash, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Restore")
                                }
                                OutlinedButton(onClick = {
                                    dialog = DriveDialogState.ConfirmPermanentDelete(selectedIds, isEmptyTrash = false)
                                }) {
                                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp), tint = cs.error)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Delete", color = cs.error)
                                }
                            } else {
                                FilledTonalButton(onClick = {
                                    val chosen = state.files.filter { it.id in state.selectedFileIds }
                                    onDownloadFiles(chosen)
                                }) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Download")
                                }
                                FilledTonalButton(onClick = { dialog = DriveDialogState.MoveFiles(selectedIds) }) {
                                    Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Move")
                                }
                                FilledTonalButton(onClick = { dialog = DriveDialogState.CopyFiles(selectedIds) }) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Copy Source")
                                }
                                OutlinedButton(onClick = { dialog = DriveDialogState.ManageLabels(selectedIds) }) {
                                    Icon(Icons.Rounded.Label, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Labels")
                                }
                                OutlinedButton(onClick = { onBatchStarred(true) }) { Text("Star") }
                                OutlinedButton(onClick = { onBatchFavorite(true) }) { Text("Favorite") }
                                OutlinedButton(onClick = { onBatchArchived(state.selectedCategory != DriveCategoryFilter.ARCHIVED) }) {
                                    Text(if (state.selectedCategory == DriveCategoryFilter.ARCHIVED) "Unarchive" else "Archive")
                                }
                                OutlinedButton(onClick = onTrashSelected) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp), tint = cs.error)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Trash", color = cs.error)
                                }
                            }
                        }
                    }
                }
            }
        }

        // ------------------------------------------------------------ Empty State
        if (state.currentFolders.isEmpty() && state.files.isEmpty()) {
            item {
                NexoraCard {
                    NexoraEmptyState(
                        icon = Icons.Rounded.FolderOpen,
                        title = if (state.searchQuery.isNotBlank()) "No Matching Files" else "${state.selectedCategory.label} is Empty",
                        description = if (state.searchQuery.isNotBlank()) {
                            "No indexed records matched \"${state.searchQuery}\" in this view."
                        } else {
                            "No items found in ${state.selectedCategory.label} for chatId ${state.activeChatId}. Create a virtual folder, upload local files, or sync Telegram chat history."
                        }
                    )
                }
            }
        }

        // ------------------------------------------------------------ Virtual Folders
        items(state.currentFolders, key = { "folder_${it.id}" }) { folder ->
            DriveFolderRow(
                folder = folder,
                onClick = { onOpenFolder(folder.path) },
                onRename = { dialog = DriveDialogState.RenameFolder(folder) },
                onMove = { dialog = DriveDialogState.MoveFolder(folder) },
                onCopyToSource = { dialog = DriveDialogState.CopyFolder(folder) },
                onTrash = { onMoveFolderToTrash(folder.path) }
            )
        }

        // ------------------------------------------------------------ File Rows
        items(state.files, key = { "file_${it.id}" }) { file ->
            val selected = file.id in state.selectedFileIds
            val labels = state.fileLabelsMap[file.id].orEmpty()
            DriveFileRow(
                file = file,
                labels = labels,
                selectionMode = state.selectionMode || state.selectedFileIds.isNotEmpty(),
                selected = selected,
                inTrashView = state.selectedCategory == DriveCategoryFilter.TRASH,
                showFolderHint = state.selectedCategory != DriveCategoryFilter.ALL || state.searchQuery.isNotBlank(),
                onTap = {
                    if (state.selectionMode || state.selectedFileIds.isNotEmpty()) {
                        onToggleFileSelection(file.id)
                    } else {
                        onOpenViewer(file, state.files)
                    }
                },
                onLongPress = { onToggleFileSelection(file.id) },
                onOpenDetails = { dialog = DriveDialogState.FileDetails(file) },
                onRename = { dialog = DriveDialogState.RenameFile(file) },
                onMove = { dialog = DriveDialogState.MoveFiles(listOf(file.id)) },
                onCopyToSource = { dialog = DriveDialogState.CopyFiles(listOf(file.id)) },
                onManageLabels = { dialog = DriveDialogState.ManageLabels(listOf(file.id)) },
                onToggleFavorite = { onToggleFavorite(file.id) },
                onToggleStarred = { onToggleStarred(file.id) },
                onToggleArchived = { onToggleArchived(file.id) },
                onMoveToTrash = { onMoveFileToTrash(file.id) },
                onRestore = { onRestoreFile(file.id) },
                onDeletePermanent = { dialog = DriveDialogState.ConfirmPermanentDelete(listOf(file.id), isEmptyTrash = false) },
                onDownload = { onDownloadFile(file) }
            )
        }
    }

    // ------------------------------------------------------------ Dialogs
    when (val d = dialog) {
        DriveDialogState.None -> Unit

        DriveDialogState.CreateFolder -> {
            var input by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { dialog = DriveDialogState.None },
                title = { Text("Create Virtual Folder") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Base: /${state.currentFolderPath.ifEmpty { "Root" }} (supports nested paths like Docs/2026)",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = input,
                            onValueChange = { input = it },
                            label = { Text("Folder name or nested path") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        if (input.isNotBlank()) {
                            onCreateFolder(input)
                            dialog = DriveDialogState.None
                        }
                    }) { Text("Create") }
                },
                dismissButton = {
                    TextButton(onClick = { dialog = DriveDialogState.None }) { Text("Cancel") }
                }
            )
        }

        is DriveDialogState.RenameFile -> {
            var name by remember { mutableStateOf(d.file.name) }
            AlertDialog(
                onDismissRequest = { dialog = DriveDialogState.None },
                title = { Text("Rename File") },
                text = {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("File name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        if (name.isNotBlank()) {
                            onRenameFile(d.file.id, name)
                            dialog = DriveDialogState.None
                        }
                    }) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { dialog = DriveDialogState.None }) { Text("Cancel") } }
            )
        }

        is DriveDialogState.RenameFolder -> {
            var name by remember { mutableStateOf(d.folder.name) }
            AlertDialog(
                onDismissRequest = { dialog = DriveDialogState.None },
                title = { Text("Rename Virtual Folder") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Path: /${d.folder.path}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("New folder name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        if (name.isNotBlank()) {
                            onRenameFolder(d.folder.path, name)
                            dialog = DriveDialogState.None
                        }
                    }) { Text("Rename") }
                },
                dismissButton = { TextButton(onClick = { dialog = DriveDialogState.None }) { Text("Cancel") } }
            )
        }

        is DriveDialogState.MoveFiles -> {
            FolderTargetPickerDialog(
                title = "Move ${d.fileIds.size} File(s) To",
                existingFolders = state.allChatFolders,
                initialPath = state.currentFolderPath,
                onConfirm = { target ->
                    onMoveFiles(d.fileIds, target)
                    dialog = DriveDialogState.None
                },
                onDismiss = { dialog = DriveDialogState.None }
            )
        }

        is DriveDialogState.MoveFolder -> {
            FolderTargetPickerDialog(
                title = "Move '/${d.folder.name}' Into",
                existingFolders = state.allChatFolders.filterNot {
                    it.path == d.folder.path || it.path.startsWith("${d.folder.path}/")
                },
                initialPath = d.folder.parentPath,
                onConfirm = { targetParent ->
                    onMoveFolder(d.folder.path, targetParent)
                    dialog = DriveDialogState.None
                },
                onDismiss = { dialog = DriveDialogState.None }
            )
        }

        is DriveDialogState.CopyFiles -> {
            CopyBetweenSourcesDialog(
                title = "Copy ${d.fileIds.size} File(s) to Storage Source",
                sources = state.storageSources,
                activeChatId = state.activeChatId,
                existingFolders = state.allChatFolders,
                allowTelegramForwardToggle = true,
                onConfirm = { targetChatId, targetFolder, forwardTg ->
                    onCopyFilesToSource(d.fileIds, targetChatId, targetFolder, forwardTg)
                    dialog = DriveDialogState.None
                },
                onDismiss = { dialog = DriveDialogState.None }
            )
        }

        is DriveDialogState.CopyFolder -> {
            CopyBetweenSourcesDialog(
                title = "Copy Folder '/${d.folder.name}' to Source",
                sources = state.storageSources,
                activeChatId = state.activeChatId,
                existingFolders = emptyList(),
                allowTelegramForwardToggle = false,
                onConfirm = { targetChatId, targetParent, _ ->
                    onCopyFolderToSource(d.folder.path, targetChatId, targetParent)
                    dialog = DriveDialogState.None
                },
                onDismiss = { dialog = DriveDialogState.None }
            )
        }

        is DriveDialogState.ManageLabels -> {
            ManageLabelsDialog(
                labels = state.labels,
                assignedLabelIds = if (d.fileIds.size == 1) {
                    state.fileLabelsMap[d.fileIds.first()].orEmpty().map { it.id }.toSet()
                } else emptySet(),
                onCreateLabel = { name, hex -> onCreateAndAssignLabel(d.fileIds, name, hex) },
                onToggleLabel = { labelId, attach -> onToggleLabelOnFiles(d.fileIds, labelId, attach) },
                onDismiss = { dialog = DriveDialogState.None }
            )
        }

        is DriveDialogState.ConfirmPermanentDelete -> {
            var deleteOnTelegram by remember { mutableStateOf(false) }
            AlertDialog(
                onDismissRequest = { dialog = DriveDialogState.None },
                title = { Text(if (d.isEmptyTrash) "Empty Trash Permanently?" else "Delete Permanently?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "This will permanently remove ${d.fileIds.size} file record(s) from the local SQLite catalog.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = deleteOnTelegram, onCheckedChange = { deleteOnTelegram = it })
                            Text(
                                text = "Also delete Telegram messages (when TDLib is linked & ready)",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        if (d.isEmptyTrash) onEmptyTrash(deleteOnTelegram)
                        else onDeletePermanently(d.fileIds, deleteOnTelegram)
                        dialog = DriveDialogState.None
                    }) { Text("Delete Forever") }
                },
                dismissButton = { TextButton(onClick = { dialog = DriveDialogState.None }) { Text("Cancel") } }
            )
        }

        is DriveDialogState.FileDetails -> {
            val f = d.file
            AlertDialog(
                onDismissRequest = { dialog = DriveDialogState.None },
                title = { Text(f.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        DetailRow("Size", "${formatBytes(f.sizeBytes)} (${f.sizeBytes} B)")
                        DetailRow("MIME / Category", "${f.mimeType} (${f.category})")
                        DetailRow("Folder", "/${f.folderPath.ifEmpty { "Root" }}")
                        DetailRow("Storage Chat ID", "${f.chatId} (${state.activeSource?.title ?: "Saved Messages"})")
                        if (f.tdMessageId != 0L || f.tdFileId != 0) {
                            DetailRow("TDLib IDs", "msg=${f.tdMessageId} · file=${f.tdFileId}")
                        }
                        if (f.width > 0 && f.height > 0) {
                            DetailRow("Dimensions", "${f.width} × ${f.height}")
                        }
                        if (f.durationMs > 0L) {
                            DetailRow("Duration", formatDurationMs(f.durationMs))
                        }
                        DetailRow("Timestamp (WIB)", f.timestampWib)
                        if (f.sha256.isNotBlank()) {
                            DetailRow("SHA-256", f.sha256, monospace = true)
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        dialog = DriveDialogState.None
                        onOpenViewer(f, state.files)
                    }) { Text("Open Viewer") }
                },
                dismissButton = {
                    TextButton(onClick = { dialog = DriveDialogState.None }) { Text("Close") }
                }
            )
        }
    }
}

@Composable
private fun DriveFolderRow(
    folder: VirtualFolderRecord,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onCopyToSource: () -> Unit,
    onTrash: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var menuOpen by remember { mutableStateOf(false) }

    NexoraCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Folder,
                contentDescription = null,
                tint = cs.primary,
                modifier = Modifier.size(30.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = folder.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Virtual folder · ${folder.createdAtWib}",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Folder actions")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("Open") }, onClick = { menuOpen = false; onClick() })
                    DropdownMenuItem(text = { Text("Rename") }, onClick = { menuOpen = false; onRename() })
                    DropdownMenuItem(text = { Text("Move") }, onClick = { menuOpen = false; onMove() })
                    DropdownMenuItem(text = { Text("Copy to Storage Source") }, onClick = { menuOpen = false; onCopyToSource() })
                    DropdownMenuItem(text = { Text("Move to Trash", color = cs.error) }, onClick = { menuOpen = false; onTrash() })
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DriveFileRow(
    file: IndexedFileRecord,
    labels: List<LabelRecord>,
    selectionMode: Boolean,
    selected: Boolean,
    inTrashView: Boolean,
    showFolderHint: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onOpenDetails: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onCopyToSource: () -> Unit,
    onManageLabels: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleStarred: () -> Unit,
    onToggleArchived: () -> Unit,
    onMoveToTrash: () -> Unit,
    onRestore: () -> Unit,
    onDeletePermanent: () -> Unit,
    onDownload: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val ext = LocalNexoraColors.current
    var menuOpen by remember { mutableStateOf(false) }

    var thumb by remember(file.id, file.localPath, file.contentUri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(file.id, file.localPath, file.contentUri) {
        thumb = withContext(Dispatchers.IO) {
            ThumbnailCacheManager.loadOrGenerateThumbnail(
                context = context,
                db = LocalFileDatabase.get(context),
                record = file,
                maxDimPx = 160
            )
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (selected) cs.primaryContainer.copy(alpha = 0.65f) else ext.cardSurface,
        border = BorderStroke(1.dp, if (selected) cs.primary else ext.hairlineBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .combinedClickable(onClick = onTap, onLongClick = onLongPress)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (selectionMode) {
                Icon(
                    imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (selected) cs.primary else cs.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(cs.surfaceContainerHighest.copy(alpha = 0.7f)),
                contentAlignment = Alignment.Center
            ) {
                if (thumb != null) {
                    Image(
                        bitmap = thumb!!.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = categoryIcon(file.category),
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${formatBytes(file.sizeBytes)} · ${file.mimeType} · ${file.timestampWib}",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (showFolderHint || file.isStarred || file.isArchived || labels.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (showFolderHint) {
                            Text(
                                text = "/${file.folderPath.ifEmpty { "Root" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.primary
                            )
                        }
                        if (file.isStarred) {
                            Text("★ Starred", style = MaterialTheme.typography.labelSmall, color = cs.primary)
                        }
                        if (file.isArchived) {
                            Text("Archived", style = MaterialTheme.typography.labelSmall, color = cs.tertiary)
                        }
                        labels.take(3).forEach { lbl ->
                            val c = parseHexColorOrDefault(lbl.colorHex, cs.primary)
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = c.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, c.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = lbl.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSurface,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onToggleFavorite, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = if (file.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (file.isFavorite) cs.primary else cs.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Box {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "More", modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Open in Viewer") },
                            onClick = { menuOpen = false; onTap() }
                        )
                        DropdownMenuItem(
                            text = { Text("Details") },
                            leadingIcon = { Icon(Icons.Rounded.Info, null) },
                            onClick = { menuOpen = false; onOpenDetails() }
                        )
                        if (inTrashView) {
                            DropdownMenuItem(
                                text = { Text("Restore") },
                                leadingIcon = { Icon(Icons.Rounded.RestoreFromTrash, null) },
                                onClick = { menuOpen = false; onRestore() }
                            )
                            DropdownMenuItem(
                                text = { Text("Delete Permanently", color = cs.error) },
                                leadingIcon = { Icon(Icons.Rounded.DeleteForever, null, tint = cs.error) },
                                onClick = { menuOpen = false; onDeletePermanent() }
                            )
                        } else {
                            DropdownMenuItem(
                                text = { Text("Download via SAF") },
                                leadingIcon = { Icon(Icons.Rounded.Download, null) },
                                onClick = { menuOpen = false; onDownload() }
                            )
                            DropdownMenuItem(
                                text = { Text("Rename") },
                                leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, null) },
                                onClick = { menuOpen = false; onRename() }
                            )
                            DropdownMenuItem(
                                text = { Text("Move to Folder") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.DriveFileMove, null) },
                                onClick = { menuOpen = false; onMove() }
                            )
                            DropdownMenuItem(
                                text = { Text("Copy to Storage Source") },
                                leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) },
                                onClick = { menuOpen = false; onCopyToSource() }
                            )
                            DropdownMenuItem(
                                text = { Text("Labels") },
                                leadingIcon = { Icon(Icons.Rounded.Label, null) },
                                onClick = { menuOpen = false; onManageLabels() }
                            )
                            DropdownMenuItem(
                                text = { Text(if (file.isStarred) "Unstar" else "Star") },
                                leadingIcon = {
                                    Icon(if (file.isStarred) Icons.Rounded.Star else Icons.Rounded.StarOutline, null)
                                },
                                onClick = { menuOpen = false; onToggleStarred() }
                            )
                            DropdownMenuItem(
                                text = { Text(if (file.isArchived) "Unarchive" else "Archive") },
                                leadingIcon = { Icon(Icons.Rounded.Archive, null) },
                                onClick = { menuOpen = false; onToggleArchived() }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Move to Trash", color = cs.error) },
                                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = cs.error) },
                                onClick = { menuOpen = false; onMoveToTrash() }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderTargetPickerDialog(
    title: String,
    existingFolders: List<VirtualFolderRecord>,
    initialPath: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var target by remember { mutableStateOf(initialPath) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = target,
                    onValueChange = { target = it },
                    label = { Text("Target folder path (blank = Root)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilledTonalButton(onClick = { target = "" }) { Text("/Root") }
                    existingFolders.take(16).forEach { fld ->
                        OutlinedButton(onClick = { target = fld.path }) {
                            Text("/${fld.path}", maxLines = 1)
                        }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { onConfirm(target) }) { Text("Confirm") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun CopyBetweenSourcesDialog(
    title: String,
    sources: List<StorageSourceRecord>,
    activeChatId: Long,
    existingFolders: List<VirtualFolderRecord>,
    allowTelegramForwardToggle: Boolean,
    onConfirm: (Long, String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val defaultTarget = sources.firstOrNull { it.chatId != activeChatId }?.chatId ?: activeChatId
    var selectedChatId by remember { mutableStateOf(defaultTarget) }
    var targetFolder by remember { mutableStateOf("") }
    var forwardOnTelegram by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Select Destination Storage Source:", style = MaterialTheme.typography.labelMedium)
                sources.forEach { src ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        RadioButton(
                            selected = selectedChatId == src.chatId,
                            onClick = { selectedChatId = src.chatId }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(src.title, style = MaterialTheme.typography.bodyMedium)
                            Text("chatId: ${src.chatId} · ${src.kind}", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                OutlinedTextField(
                    value = targetFolder,
                    onValueChange = { targetFolder = it },
                    label = { Text("Destination folder (blank = Root)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (existingFolders.isNotEmpty() && selectedChatId == activeChatId) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        existingFolders.take(8).forEach { fld ->
                            OutlinedButton(onClick = { targetFolder = fld.path }) { Text("/${fld.path}") }
                        }
                    }
                }
                if (allowTelegramForwardToggle && selectedChatId != activeChatId) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = forwardOnTelegram, onCheckedChange = { forwardOnTelegram = it })
                        Text("Forward TDLib message copy when connected", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(selectedChatId, targetFolder, forwardOnTelegram) }) { Text("Copy") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ManageLabelsDialog(
    labels: List<LabelRecord>,
    assignedLabelIds: Set<Long>,
    onCreateLabel: (String, String) -> Unit,
    onToggleLabel: (Long, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var newLabelName by remember { mutableStateOf("") }
    val palette = listOf("#7C68EE", "#2E90FA", "#12B76A", "#F79009", "#EE46BC", "#F04438")
    var selectedHex by remember { mutableStateOf(palette.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Manage Labels") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (labels.isNotEmpty()) {
                    Text("Toggle Existing Labels", style = MaterialTheme.typography.labelMedium)
                    labels.forEach { lbl ->
                        var checked by remember(lbl.id, assignedLabelIds) {
                            mutableStateOf(lbl.id in assignedLabelIds)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { next ->
                                    checked = next
                                    onToggleLabel(lbl.id, next)
                                }
                            )
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColorOrDefault(lbl.colorHex, MaterialTheme.colorScheme.primary))
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(lbl.name, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                HorizontalDivider()
                OutlinedTextField(
                    value = newLabelName,
                    onValueChange = { newLabelName = it },
                    label = { Text("Create & assign new label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    palette.forEach { hex ->
                        val c = parseHexColorOrDefault(hex, MaterialTheme.colorScheme.primary)
                        Surface(
                            onClick = { selectedHex = hex },
                            shape = CircleShape,
                            color = c,
                            border = BorderStroke(if (selectedHex == hex) 3.dp else 1.dp, Color.White),
                            modifier = Modifier.size(26.dp)
                        ) {}
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (newLabelName.isNotBlank()) {
                    onCreateLabel(newLabelName, selectedHex)
                    newLabelName = ""
                } else {
                    onDismiss()
                }
            }) {
                Text(if (newLabelName.isNotBlank()) "Add Label" else "Done")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun DetailRow(label: String, value: String, monospace: Boolean = false) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun parseHexColorOrDefault(hex: String, fallback: Color): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)
