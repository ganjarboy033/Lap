package com.kruzenlab.nexoracloud.ui.tools

import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kruzenlab.nexoracloud.data.local.DriveSortField
import com.kruzenlab.nexoracloud.data.local.IndexedFileRecord
import com.kruzenlab.nexoracloud.ui.components.NexoraBadge
import com.kruzenlab.nexoracloud.ui.components.NexoraCard
import com.kruzenlab.nexoracloud.ui.components.NexoraEmptyState
import com.kruzenlab.nexoracloud.ui.components.NexoraSectionHeader

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GlobalSearchPanel(
    state: ToolsUiState,
    viewModel: ToolsViewModel,
    onOpenViewer: (IndexedFileRecord, List<IndexedFileRecord>) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onDownloadFile: (IndexedFileRecord) -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var filtersExpanded by remember { mutableStateOf(true) }

    val sourceTitles = remember(state.sources) {
        state.sources.associate { it.chatId to it.title }
    }
    val distinctLabelNames = remember(state.allLabels) {
        state.allLabels.map { it.name }.distinct()
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        NexoraCard(elevated = true) {
            NexoraSectionHeader(
                title = "Advanced Local Search",
                subtitle = "Queries local SQLite index across storage sources (distinct from live TDLib message search)"
            )
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::updateSearchQuery,
                label = { Text("Search filename, folder, MIME, or SHA-256") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { filtersExpanded = !filtersExpanded }) {
                    Icon(Icons.Rounded.FilterList, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (filtersExpanded) "Hide Filters" else "Show Filters")
                    Icon(
                        if (filtersExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
                OutlinedButton(onClick = viewModel::resetSearchFilters) {
                    Text("Reset Filters")
                }
            }

            if (filtersExpanded) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = state.searchExtension,
                        onValueChange = viewModel::updateSearchExtension,
                        label = { Text("Extension (e.g. pdf)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = state.searchMime,
                        onValueChange = viewModel::updateSearchMime,
                        label = { Text("MIME / Type (image/)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = state.searchMinMb,
                        onValueChange = viewModel::updateSearchMinMb,
                        label = { Text("Min Size (MB)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = state.searchMaxMb,
                        onValueChange = viewModel::updateSearchMaxMb,
                        label = { Text("Max Size (MB)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = state.searchFolderPath,
                    onValueChange = viewModel::updateSearchFolder,
                    label = { Text("Virtual folder filter (e.g. Work/Invoices)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))
                Text("Date Range (Asia/Jakarta WIB)", style = MaterialTheme.typography.labelMedium, color = cs.primary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SearchDatePreset.entries.forEach { preset ->
                        FilterChip(
                            selected = state.searchDatePreset == preset,
                            onClick = { viewModel.updateSearchDatePreset(preset) },
                            label = { Text(preset.label) }
                        )
                    }
                }
                if (state.searchDatePreset == SearchDatePreset.CUSTOM) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = state.searchCustomFromDate,
                            onValueChange = { viewModel.updateSearchCustomDates(it, state.searchCustomToDate) },
                            label = { Text("From (yyyy-MM-dd)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = state.searchCustomToDate,
                            onValueChange = { viewModel.updateSearchCustomDates(state.searchCustomFromDate, it) },
                            label = { Text("To (yyyy-MM-dd)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text("Storage Source", style = MaterialTheme.typography.labelMedium, color = cs.primary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = state.searchChatIdFilter == null,
                        onClick = { viewModel.updateSearchSourceFilter(null) },
                        label = { Text("All Sources") }
                    )
                    state.sources.forEach { src ->
                        FilterChip(
                            selected = state.searchChatIdFilter == src.chatId,
                            onClick = { viewModel.updateSearchSourceFilter(src.chatId) },
                            label = { Text(src.title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text("Flags & Sort", style = MaterialTheme.typography.labelMedium, color = cs.primary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = state.searchFavoritesOnly,
                        onClick = viewModel::toggleSearchFavoritesOnly,
                        label = { Text("Favorites") }
                    )
                    FilterChip(
                        selected = state.searchDuplicatesOnly,
                        onClick = viewModel::toggleSearchDuplicatesOnly,
                        label = { Text("Duplicates Only") }
                    )
                    FilterChip(
                        selected = state.searchIncludeTrashed,
                        onClick = viewModel::toggleSearchIncludeTrashed,
                        label = { Text("Include Trash") }
                    )
                    DriveSortField.entries.forEach { field ->
                        FilterChip(
                            selected = state.searchSortBy == field,
                            onClick = {
                                val nextAsc = if (state.searchSortBy == field) !state.searchAscending else false
                                viewModel.updateSearchSort(field, nextAsc)
                            },
                            label = {
                                val arrow = if (state.searchSortBy == field) {
                                    if (state.searchAscending) " ↑" else " ↓"
                                } else ""
                                Text("${field.label}$arrow")
                            }
                        )
                    }
                }

                if (distinctLabelNames.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Label Filter", style = MaterialTheme.typography.labelMedium, color = cs.primary)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = state.searchSelectedLabelName.isEmpty(),
                            onClick = { viewModel.updateSearchLabelName("") },
                            label = { Text("Any Label") }
                        )
                        distinctLabelNames.forEach { labelName ->
                            FilterChip(
                                selected = state.searchSelectedLabelName == labelName,
                                onClick = { viewModel.updateSearchLabelName(labelName) },
                                label = { Text(labelName) }
                            )
                        }
                    }
                }
            }
        }

        if (state.searchBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        NexoraCard {
            NexoraSectionHeader(
                title = "Indexed Results",
                subtitle = "${state.searchResults.size} matching file(s) in local SQLite catalog"
            )
            if (state.searchResults.isEmpty()) {
                NexoraEmptyState(
                    icon = Icons.Rounded.Search,
                    title = "No Indexed Files Match",
                    description = "Adjust your local search filters, switch storage sources, or upload/sync files into NEXORA CLOUD first."
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.searchResults.forEach { file ->
                        val sourceLabel = sourceTitles[file.chatId] ?: "Chat ${file.chatId}"
                        SearchResultRow(
                            file = file,
                            sourceLabel = sourceLabel,
                            sizeText = Formatter.formatShortFileSize(context, file.sizeBytes),
                            onOpen = { onOpenViewer(file, state.searchResults) },
                            onToggleFav = { onToggleFavorite(file.id) },
                            onDownload = { onDownloadFile(file) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultRow(
    file: IndexedFileRecord,
    sourceLabel: String,
    sizeText: String,
    onOpen: () -> Unit,
    onToggleFav: () -> Unit,
    onDownload: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    NexoraCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.InsertDriveFile,
                    contentDescription = null,
                    tint = cs.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = file.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$sizeText · ${file.mimeType} · ${file.folderPath.ifBlank { "/" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${file.timestampWib} · $sourceLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (file.sha256.isNotBlank()) {
                        Text(
                            text = "SHA-256: ${file.sha256.take(16)}...",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (file.isTrashed) {
                    NexoraBadge(text = "TRASH", containerColor = cs.errorContainer, contentColor = cs.onErrorContainer)
                }
                IconButton(onClick = onToggleFav) {
                    Icon(
                        imageVector = if (file.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (file.isFavorite) cs.error else cs.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDownload) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Download",
                        tint = cs.primary
                    )
                }
            }
        }
    }
}
