package com.kruzenlab.nexoracloud.ui.transfers

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import com.kruzenlab.nexoracloud.data.local.LocalFileDatabase
import com.kruzenlab.nexoracloud.transfer.NexoraUploadStaging
import com.kruzenlab.nexoracloud.transfer.UploadReviewItem
import com.kruzenlab.nexoracloud.ui.components.NexoraCard
import com.kruzenlab.nexoracloud.ui.components.NexoraEmptyState
import com.kruzenlab.nexoracloud.ui.components.categoryIcon
import com.kruzenlab.nexoracloud.ui.components.formatBytes
import com.kruzenlab.nexoracloud.ui.components.formatDurationMs
import com.kruzenlab.nexoracloud.ui.theme.LocalNexoraColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BatchUploadReviewScreen(
    state: BatchUploadReviewState,
    onSelectTargetChat: (Long) -> Unit,
    onUpdateDestinationFolder: (String) -> Unit,
    onToggleItem: (String) -> Unit,
    onSelectAll: () -> Unit,
    onSkipDuplicates: () -> Unit,
    onDeselectAll: () -> Unit,
    onRemoveItem: (String) -> Unit,
    onCancel: () -> Unit,
    onConfirmStart: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val ext = LocalNexoraColors.current

    Scaffold(
        containerColor = cs.background.copy(alpha = 0.96f),
        topBar = {
            Surface(
                color = ext.navBarSurface,
                border = BorderStroke(1.dp, ext.hairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = onCancel, enabled = !state.isStarting) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Close review")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Batch Upload Review",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface
                        )
                        Text(
                            text = "${state.sourceKindLabel} · ${state.selectedCount}/${state.items.size} selected · ${formatBytes(state.selectedTotalBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.primary
                        )
                    }
                }
            }
        },
        bottomBar = {
            Surface(
                color = ext.navBarSurface,
                border = BorderStroke(1.dp, ext.hairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onCancel,
                        enabled = !state.isStarting
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = onConfirmStart,
                        enabled = !state.isPreparing && !state.isStarting && state.selectedCount > 0,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (state.isStarting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = cs.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Staging Upload...")
                        } else {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Start Upload (${state.selectedCount} · ${formatBytes(state.selectedTotalBytes)})")
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Destination Storage Source + Virtual Folder + Chunk Rule
            item {
                NexoraCard(elevated = true) {
                    Text(
                        text = "Target Telegram Storage Source",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.storageSources.forEach { src ->
                            val selected = src.chatId == state.targetChatId
                            Surface(
                                onClick = { onSelectTargetChat(src.chatId) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) cs.primaryContainer else ext.cardSurfaceElevated,
                                border = BorderStroke(1.dp, if (selected) cs.primary else ext.hairlineBorder)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                    Text(
                                        text = src.title,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) cs.onPrimaryContainer else cs.onSurface
                                    )
                                    Text(
                                        text = "chatId ${src.chatId}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = state.destinationFolder,
                        onValueChange = onUpdateDestinationFolder,
                        label = { Text("Destination Virtual Folder (blank = Root)") },
                        placeholder = { Text("e.g. Work/2026/Invoices") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (state.availableFolders.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                onClick = { onUpdateDestinationFolder("") },
                                shape = RoundedCornerShape(8.dp),
                                color = if (state.destinationFolder.isBlank()) cs.primaryContainer else ext.cardSurfaceElevated,
                                border = BorderStroke(1.dp, ext.hairlineBorder)
                            ) {
                                Text("Root", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                            }
                            state.availableFolders.take(15).forEach { folder ->
                                val active = state.destinationFolder == folder.path
                                Surface(
                                    onClick = { onUpdateDestinationFolder(folder.path) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (active) cs.primaryContainer else ext.cardSurfaceElevated,
                                    border = BorderStroke(1.dp, ext.hairlineBorder)
                                ) {
                                    Text(
                                        text = "/${folder.path}",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Chunk Split Limit: ${state.chunkSizeMb} MiB per part · Telegram API max 2000 MiB/part · SHA-256 verified before upload.",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }

            // Selection + Duplicate Summary Bar
            if (!state.isPreparing && state.items.isNotEmpty()) {
                item {
                    NexoraCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${state.items.size} file(s) staged for review",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = cs.onSurface
                                )
                                if (state.duplicateCount > 0 || state.invalidCount > 0) {
                                    Text(
                                        text = buildString {
                                            if (state.duplicateCount > 0) append("${state.duplicateCount} SHA-256 duplicate(s)")
                                            if (state.duplicateCount > 0 && state.invalidCount > 0) append(" · ")
                                            if (state.invalidCount > 0) append("${state.invalidCount} invalid")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.error
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TextButton(onClick = onSelectAll) { Text("Select All") }
                            if (state.duplicateCount > 0) {
                                TextButton(onClick = onSkipDuplicates) { Text("Skip Duplicates") }
                            }
                            TextButton(onClick = onDeselectAll) { Text("Deselect All") }
                        }
                    }
                }
            }

            if (state.isPreparing) {
                item {
                    NexoraCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                            Column {
                                Text("Inspecting SAF files & computing SHA-256...", style = MaterialTheme.typography.titleSmall)
                                Text("Checking duplicates and Telegram chunk boundaries.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            }
                        }
                    }
                }
            } else if (state.items.isEmpty()) {
                item {
                    NexoraCard {
                        NexoraEmptyState(
                            icon = Icons.Rounded.UploadFile,
                            title = "No Readable Files Found",
                            description = "No files remained in the batch selection. Pick files or another folder to upload."
                        )
                    }
                }
            } else {
                items(state.items, key = { it.id }) { item ->
                    ReviewItemCard(
                        item = item,
                        baseFolder = state.destinationFolder,
                        chunkSizeMb = state.chunkSizeMb,
                        onToggle = { onToggleItem(item.id) },
                        onRemove = { onRemoveItem(item.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ReviewItemCard(
    item: UploadReviewItem,
    baseFolder: String,
    chunkSizeMb: Int,
    onToggle: () -> Unit,
    onRemove: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val ext = LocalNexoraColors.current
    val category = LocalFileDatabase.classifyCategory(item.mimeType, item.name)
    val effectiveDest = NexoraUploadStaging.joinFolder(baseFolder, item.relativeDir).ifEmpty { "Root" }

    var thumb by remember(item.id) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(item.id) {
        thumb = withContext(Dispatchers.IO) {
            NexoraUploadStaging.decodePreviewBitmap(context, item.uri, item.mimeType, maxDimPx = 160)
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (item.selected) ext.cardSurfaceElevated else ext.cardSurface.copy(alpha = 0.72f),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                item.validationError != null -> cs.error.copy(alpha = 0.7f)
                item.hasDuplicate -> Color(0xFFD97706).copy(alpha = 0.75f)
                item.selected -> cs.primary.copy(alpha = 0.75f)
                else -> ext.hairlineBorder
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Checkbox(
                    checked = item.selected,
                    onCheckedChange = { onToggle() },
                    enabled = item.validationError == null
                )

                Box(
                    modifier = Modifier
                        .size(50.dp)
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
                            imageVector = categoryIcon(category),
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            if (item.extension.isNotBlank()) append(".${item.extension.uppercase()} · ")
                            append(formatBytes(item.sizeBytes))
                            append(" · ")
                            append(item.mimeType)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Destination: /$effectiveDest",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.width > 0 && item.height > 0 || item.durationMs > 0L) {
                        val meta = buildString {
                            if (item.width > 0 && item.height > 0) append("${item.width}×${item.height}")
                            if (item.durationMs > 0L) {
                                if (isNotEmpty()) append(" · ")
                                append(formatDurationMs(item.durationMs))
                            }
                        }
                        Text(meta, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                    }
                    if (item.sha256.isNotBlank()) {
                        Text(
                            text = "SHA-256: ${item.sha256.take(18)}…",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = cs.onSurfaceVariant
                        )
                    }
                }

                IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Remove from batch", modifier = Modifier.size(18.dp))
                }
            }

            if (item.isChunked) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = cs.secondaryContainer.copy(alpha = 0.7f)
                ) {
                    Text(
                        text = "Chunked Upload: splits into ${item.estimatedChunks} parts (≤ $chunkSizeMb MiB each, resumable)",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            item.duplicateFile?.let { dup ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFD97706).copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color(0xFFD97706).copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Warning, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(16.dp))
                        Text(
                            text = "Duplicate SHA-256 already exists in this storage: '${dup.name}' (/${dup.folderPath.ifEmpty { "Root" }})",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurface
                        )
                    }
                }
            }

            item.validationError?.let { err ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = cs.errorContainer.copy(alpha = 0.65f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = cs.error, modifier = Modifier.size(16.dp))
                        Text(
                            text = err,
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onErrorContainer
                        )
                    }
                }
            }
        }
    }
}
