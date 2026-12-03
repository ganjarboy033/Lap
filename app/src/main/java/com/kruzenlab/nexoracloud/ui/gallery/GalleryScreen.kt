package com.kruzenlab.nexoracloud.ui.gallery

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayCircleFilled
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kruzenlab.nexoracloud.data.cache.ThumbnailCacheManager
import com.kruzenlab.nexoracloud.data.local.FileCategory
import com.kruzenlab.nexoracloud.data.local.IndexedFileRecord
import com.kruzenlab.nexoracloud.data.local.LocalFileDatabase
import com.kruzenlab.nexoracloud.ui.components.NexoraCard
import com.kruzenlab.nexoracloud.ui.components.NexoraEmptyState
import com.kruzenlab.nexoracloud.ui.components.categoryIcon
import com.kruzenlab.nexoracloud.ui.components.formatBytes
import com.kruzenlab.nexoracloud.ui.components.formatDurationMs
import com.kruzenlab.nexoracloud.ui.theme.LocalNexoraColors
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun GalleryScreen(
    state: GalleryUiState,
    onSelectCategory: (GalleryCategory) -> Unit,
    onToggleViewMode: () -> Unit,
    onToggleSmartTimeline: () -> Unit,
    onUpdateSearch: (String) -> Unit,
    onUpdateCacheLimitMb: (Int) -> Unit,
    onClearThumbnailCache: () -> Unit,
    onUploadMedia: () -> Unit,
    onOpenViewer: (IndexedFileRecord, List<IndexedFileRecord>) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val ext = LocalNexoraColors.current
    var showCacheDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // ------------------------------------------------------------ Header & Controls
        item {
            NexoraCard(elevated = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "SMART GALLERY · ${state.activeSource?.title ?: "Saved Messages"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${state.items.size} item(s) · ${if (state.smartTimelineEnabled) "Timeline (${state.timezoneLabel})" else "Flat"}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { showCacheDialog = true }) {
                            Icon(Icons.Rounded.Storage, contentDescription = "Thumbnail Cache Settings")
                        }
                        IconButton(onClick = onToggleViewMode) {
                            Icon(
                                imageVector = if (state.viewMode == GalleryViewMode.GRID) {
                                    Icons.AutoMirrored.Rounded.ViewList
                                } else {
                                    Icons.Rounded.GridView
                                },
                                contentDescription = "Toggle Grid/List"
                            )
                        }
                        FilledTonalButton(onClick = onUploadMedia) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null, tint = cs.primary, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Smart Timeline (Year → Month → Day → Hour)",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurface
                        )
                    }
                    Switch(
                        checked = state.smartTimelineEnabled,
                        onCheckedChange = { onToggleSmartTimeline() }
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onUpdateSearch,
                    placeholder = { Text("Filter gallery by name or MIME...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (state.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onUpdateSearch("") }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Clear", modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // ------------------------------------------------------------ Category Selector
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GalleryCategory.entries.forEach { cat ->
                    val selected = state.category == cat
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

        // ------------------------------------------------------------ Empty State
        if (state.items.isEmpty()) {
            item {
                NexoraCard {
                    NexoraEmptyState(
                        icon = Icons.Rounded.PhotoLibrary,
                        title = "${state.category.label} is Empty",
                        description = "Indexed photos, videos, audio, documents, and files in chatId ${state.activeChatId} will be grouped here into your Asia/Jakarta Smart Timeline."
                    )
                }
            }
        } else if (!state.smartTimelineEnabled) {
            if (state.viewMode == GalleryViewMode.GRID) {
                val cols = state.gridColumns.coerceIn(2, 4)
                val rows = state.items.chunked(cols)
                items(rows, key = { row -> "flat_row_${row.first().id}" }) { rowItems ->
                    GalleryGridRow(
                        items = rowItems,
                        columns = cols,
                        onOpenItem = { item -> onOpenViewer(item, state.items) }
                    )
                }
            } else {
                items(state.items, key = { "flat_list_${it.id}" }) { item ->
                    GalleryListRow(
                        item = item,
                        onOpen = { onOpenViewer(item, state.items) }
                    )
                }
            }
        } else {
            // Smart Timeline: Year -> Month -> Day -> Hour (Asia/Jakarta WIB)
            state.timelineYears.forEach { yearBucket ->
                item(key = "year_${yearBucket.key}") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = cs.primary, modifier = Modifier.size(18.dp))
                            Text(
                                text = yearBucket.yearLabel,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = cs.onSurface
                            )
                        }
                        Text(
                            text = "${yearBucket.totalCount} items",
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.primary
                        )
                    }
                }

                yearBucket.months.forEach { monthBucket ->
                    item(key = "month_${monthBucket.key}") {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ext.cardSurfaceElevated,
                            border = BorderStroke(1.dp, ext.hairlineBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = monthBucket.monthLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = cs.onSurface
                                )
                                Text(
                                    text = "${monthBucket.totalCount} items",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSurfaceVariant
                                )
                            }
                        }
                    }

                    monthBucket.days.forEach { dayBucket ->
                        item(key = "day_${dayBucket.key}") {
                            Text(
                                text = "${dayBucket.dayLabel} (${dayBucket.totalCount})",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.primary,
                                modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                            )
                        }

                        dayBucket.hours.forEach { hourBucket ->
                            item(key = "hour_${hourBucket.key}") {
                                Row(
                                    modifier = Modifier.padding(start = 8.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Rounded.Schedule, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(13.dp))
                                    Text(
                                        text = "${hourBucket.hourLabel} · ${hourBucket.items.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant
                                    )
                                }
                            }

                            if (state.viewMode == GalleryViewMode.GRID) {
                                val cols = state.gridColumns.coerceIn(2, 4)
                                val rows = hourBucket.items.chunked(cols)
                                items(rows, key = { row -> "tl_grid_${hourBucket.key}_${row.first().id}" }) { rowItems ->
                                    GalleryGridRow(
                                        items = rowItems,
                                        columns = cols,
                                        onOpenItem = { item -> onOpenViewer(item, state.items) }
                                    )
                                }
                            } else {
                                items(hourBucket.items, key = { "tl_list_${hourBucket.key}_${it.id}" }) { item ->
                                    GalleryListRow(
                                        item = item,
                                        onOpen = { onOpenViewer(item, state.items) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCacheDialog) {
        ThumbnailCacheDialog(
            stats = state.cacheStats,
            onSaveLimit = { limit ->
                onUpdateCacheLimitMb(limit)
                showCacheDialog = false
            },
            onClearCache = {
                onClearThumbnailCache()
            },
            onDismiss = { showCacheDialog = false }
        )
    }
}

@Composable
private fun GalleryGridRow(
    items: List<IndexedFileRecord>,
    columns: Int = 3,
    onOpenItem: (IndexedFileRecord) -> Unit
) {
    val cols = columns.coerceIn(2, 4)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        for (idx in 0 until cols) {
            if (idx < items.size) {
                val item = items[idx]
                GalleryGridTile(
                    item = item,
                    modifier = Modifier.weight(1f),
                    onClick = { onOpenItem(item) }
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun GalleryGridTile(
    item: IndexedFileRecord,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val ext = LocalNexoraColors.current

    var thumb by remember(item.id, item.localPath, item.contentUri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(item.id, item.localPath, item.contentUri) {
        thumb = withContext(Dispatchers.IO) {
            ThumbnailCacheManager.loadOrGenerateThumbnail(
                context = context,
                db = LocalFileDatabase.get(context),
                record = item,
                maxDimPx = 320
            )
        }
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = ext.cardSurface,
        border = BorderStroke(1.dp, ext.hairlineBorder),
        modifier = modifier.aspectRatio(1f)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (thumb != null) {
                Image(
                    bitmap = thumb!!.asImageBitmap(),
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = categoryIcon(item.category),
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (item.category == FileCategory.VIDEO) {
                Icon(
                    imageVector = Icons.Rounded.PlayCircleFilled,
                    contentDescription = "Video",
                    tint = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(30.dp)
                )
            }

            val badgeText = when {
                item.durationMs > 0L -> formatDurationMs(item.durationMs)
                item.width > 0 && item.height > 0 -> "${item.width}×${item.height}"
                else -> formatBytes(item.sizeBytes)
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.54f))
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun GalleryListRow(
    item: IndexedFileRecord,
    onOpen: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var thumb by remember(item.id, item.localPath, item.contentUri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(item.id, item.localPath, item.contentUri) {
        thumb = withContext(Dispatchers.IO) {
            ThumbnailCacheManager.loadOrGenerateThumbnail(
                context = context,
                db = LocalFileDatabase.get(context),
                record = item,
                maxDimPx = 180
            )
        }
    }

    NexoraCard(onClick = onOpen) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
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
                        imageVector = categoryIcon(item.category),
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${formatBytes(item.sizeBytes)} · ${item.mimeType}",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.timestampWib,
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.primary
                )
            }
        }
    }
}

@Composable
private fun ThumbnailCacheDialog(
    stats: com.kruzenlab.nexoracloud.data.cache.ThumbnailCacheStats,
    onSaveLimit: (Int) -> Unit,
    onClearCache: () -> Unit,
    onDismiss: () -> Unit
) {
    var sliderMb by remember(stats.maxLimitMb) { mutableFloatStateOf(stats.maxLimitMb.toFloat()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Local Thumbnail Cache") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Cached: ${stats.fileCount} thumbnail(s) (${formatBytes(stats.totalBytes)})",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Size Limit: ${sliderMb.roundToInt()} MB",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Slider(
                    value = sliderMb,
                    onValueChange = { sliderMb = it },
                    valueRange = 16f..1024f
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(64, 128, 256, 512, 1024).forEach { preset ->
                        OutlinedButton(onClick = { sliderMb = preset.toFloat() }) {
                            Text("$preset MB")
                        }
                    }
                }
                OutlinedButton(
                    onClick = onClearCache,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Clear Thumbnail Cache")
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSaveLimit(sliderMb.roundToInt()) }) { Text("Save Limit") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
