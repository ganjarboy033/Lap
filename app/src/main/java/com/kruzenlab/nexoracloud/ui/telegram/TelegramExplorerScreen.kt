package com.kruzenlab.nexoracloud.ui.telegram

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Topic
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kruzenlab.nexoracloud.data.local.LocalFileDatabase
import com.kruzenlab.nexoracloud.data.local.StorageSourceRecord
import com.kruzenlab.nexoracloud.tdlib.ChatPostingStatus
import com.kruzenlab.nexoracloud.tdlib.TdAuthState
import com.kruzenlab.nexoracloud.tdlib.TelegramChatKind
import com.kruzenlab.nexoracloud.tdlib.TelegramChatMetadata
import com.kruzenlab.nexoracloud.tdlib.TelegramForumTopic
import com.kruzenlab.nexoracloud.ui.components.NexoraCard
import com.kruzenlab.nexoracloud.ui.components.NexoraEmptyState
import com.kruzenlab.nexoracloud.ui.components.NexoraSectionHeader
import com.kruzenlab.nexoracloud.ui.theme.LocalNexoraColors
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TelegramExplorerScreen(
    viewModel: TelegramExplorerViewModel,
    onBack: () -> Unit,
    onOpenAuth: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val ext = LocalNexoraColors.current
    val ui by viewModel.ui.collectAsState()

    var showCreateChannelDialog by remember { mutableStateOf(false) }
    var newChannelTitle by remember { mutableStateOf("Nexora Cloud Vault") }
    var showConnectManualDialog by remember { mutableStateOf(false) }
    var manualChatRef by remember { mutableStateOf("") }
    var pendingRemoveSource by remember { mutableStateOf<StorageSourceRecord?>(null) }

    val isAuthenticated = ui.authState is TdAuthState.Ready

    Column(modifier = Modifier.fillMaxSize()) {
        // Header Bar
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
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Telegram Explorer & Storage",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface
                    )
                    Text(
                        text = "Multi-storage isolation · Unlimited chats · Forum topics",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                }
                FilledTonalButton(onClick = onOpenAuth) {
                    Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isAuthenticated) "Account" else "Login", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Feedback Notices / Errors
            if (!ui.error.isNullOrBlank() || !ui.notice.isNullOrBlank()) {
                item {
                    val isErr = !ui.error.isNullOrBlank()
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isErr) cs.errorContainer else cs.primaryContainer
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = ui.error ?: ui.notice.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isErr) cs.onErrorContainer else cs.onPrimaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { viewModel.clearFeedback() }) {
                                Text("OK")
                            }
                        }
                    }
                }
            }

            // ------------------------------------------------------------ Multi-Storage Manager
            item {
                NexoraCard(elevated = true) {
                    NexoraSectionHeader(
                        title = "Multi-Storage Manager",
                        subtitle = "Isolated SQLite stores per chatId · Removing from NEXORA never deletes Telegram messages",
                        trailing = {
                            if (ui.busyAction) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            }
                        }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showCreateChannelDialog = true },
                            enabled = isAuthenticated && ui.nativeLinked && !ui.busyAction,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("New Channel", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { showConnectManualDialog = true },
                            enabled = isAuthenticated && ui.nativeLinked && !ui.busyAction,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Connect ID/@", maxLines = 1)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = ext.hairlineBorder)
                    Spacer(modifier = Modifier.height(10.dp))

                    ui.storageSources.forEach { source ->
                        val active = source.chatId == ui.activeChatId
                        val indexed = source.chatId in ui.indexedChatIds || source.lastSyncedAt > 0L
                        val isSyncing = ui.syncingChatId == source.chatId
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = if (active) cs.primaryContainer.copy(alpha = 0.65f) else ext.cardSurfaceElevated,
                            border = BorderStroke(1.dp, if (active) cs.primary else ext.hairlineBorder)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Storage,
                                        contentDescription = null,
                                        tint = if (active) cs.primary else cs.onSurfaceVariant
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = source.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = cs.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${source.kind} · chatId: ${source.chatId}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                            color = cs.onSurfaceVariant
                                        )
                                    }
                                    StatusTag(
                                        label = if (active) ChatPostingStatus.ACTIVE_STORAGE.label
                                        else if (indexed) "Indexed"
                                        else ChatPostingStatus.NOT_YET_INDEXED.label,
                                        highlighted = active,
                                        warn = !active && !indexed
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (!active) {
                                        FilledTonalButton(
                                            onClick = { viewModel.switchLocalStorageSource(source.chatId) },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text("Switch Active", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { viewModel.indexChat(source.chatId, source.title) },
                                        enabled = isAuthenticated && ui.nativeLinked && !isSyncing,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        if (isSyncing) {
                                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                        } else {
                                            Icon(Icons.Rounded.CloudSync, contentDescription = null, modifier = Modifier.size(14.dp))
                                        }
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Sync Index", style = MaterialTheme.typography.labelSmall)
                                    }
                                    if (source.chatId != LocalFileDatabase.CHAT_ID_SAVED_MESSAGES) {
                                        TextButton(
                                            onClick = { pendingRemoveSource = source },
                                            colors = ButtonDefaults.textButtonColors(contentColor = cs.error)
                                        ) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(2.dp))
                                            Text("Remove", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ------------------------------------------------------------ Explorer Guard or Chat List
            if (!ui.nativeLinked || !isAuthenticated) {
                item {
                    NexoraCard {
                        NexoraEmptyState(
                            icon = if (!ui.nativeLinked) Icons.Rounded.WarningAmber else Icons.Rounded.Login,
                            title = if (!ui.nativeLinked) "TDLib Native Runtime Unavailable"
                            else "Telegram Account Not Authenticated",
                            description = if (!ui.nativeLinked) {
                                "Link the prebuilt TDLib AAR & JNI binaries in app/libs and src/main/jniLibs to browse live chats, channels, and forum topics."
                            } else {
                                "Sign in with your Telegram phone number or QR code to explore all chats, groups, channels, and forum topics without a 300-chat cap."
                            }
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Button(
                            onClick = onOpenAuth,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (!ui.nativeLinked) "Inspect TDLib Status & Config" else "Authenticate with Telegram")
                        }
                    }
                }
            } else {
                // Search & 8 Category Filter Strip
                item {
                    NexoraCard {
                        NexoraSectionHeader(
                            title = "Telegram Chat & Channel Explorer",
                            subtitle = "Fetched ${ui.totalFetchedFromTelegram} chat(s) from TDLib · No 300-chat limit",
                            trailing = {
                                IconButton(
                                    onClick = { viewModel.loadChats(reset = true, forceReloadFromTelegram = true) },
                                    enabled = !ui.isLoadingChats
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Reload Chats")
                                }
                            }
                        )

                        OutlinedTextField(
                            value = ui.searchQuery,
                            onValueChange = { viewModel.updateSearchQuery(it) },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            placeholder = { Text("Search title, @username, description, or chatId…") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TelegramChatKind.entries.forEach { kind ->
                                val selected = kind == ui.activeFilter
                                Surface(
                                    onClick = { viewModel.selectFilter(kind) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) cs.primaryContainer else ext.cardSurfaceElevated,
                                    border = BorderStroke(1.dp, if (selected) cs.primary else ext.hairlineBorder)
                                ) {
                                    Text(
                                        text = kind.label,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) cs.onPrimaryContainer else cs.onSurface
                                    )
                                }
                            }
                        }

                        if (!ui.explorerNote.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = cs.secondaryContainer.copy(alpha = 0.7f)
                            ) {
                                Text(
                                    text = ui.explorerNote.orEmpty(),
                                    modifier = Modifier.padding(10.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSecondaryContainer
                                )
                            }
                        }
                    }
                }

                if (ui.isLoadingChats && ui.chats.isEmpty()) {
                    item {
                        NexoraCard {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Paginating Telegram chats via TDLib…", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                } else if (ui.chats.isEmpty()) {
                    item {
                        NexoraCard {
                            NexoraEmptyState(
                                icon = Icons.Rounded.Forum,
                                title = "No Chats in '${ui.activeFilter.label}'",
                                description = "Try switching category filters, clearing the search query, or tapping Refresh."
                            )
                        }
                    }
                } else {
                    items(ui.chats, key = { "chat_${it.chatId}_${it.isArchived}" }) { chat ->
                        TelegramChatExplorerCard(
                            chat = chat,
                            isSyncing = ui.syncingChatId == chat.chatId,
                            onActivateStorage = { viewModel.activateChatAsStorage(chat) },
                            onIndexChat = { viewModel.indexChat(chat.chatId, chat.title) },
                            onOpenTopics = { viewModel.openForumTopics(chat) }
                        )
                    }

                    if (ui.hasMore) {
                        item {
                            FilledTonalButton(
                                onClick = { viewModel.loadMoreChats() },
                                enabled = !ui.isLoadingMore,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (ui.isLoadingMore) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Loading next TDLib page…")
                                } else {
                                    Text("Load More Chats from Telegram")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Forum Topic Explorer Modal Sheet
    ui.selectedForumChat?.let { forumChat ->
        ModalBottomSheet(
            onDismissRequest = { viewModel.closeForumTopics() },
            containerColor = cs.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 320.dp, max = 640.dp)
                    .padding(horizontal = 18.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Forum Topics · ${forumChat.title}",
                            style = MaterialTheme.typography.titleLarge,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "chatId: ${forumChat.chatId}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = cs.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = { viewModel.importForumTopicsAsFolders(null) },
                        enabled = ui.forumTopics.isNotEmpty() && !ui.busyAction
                    ) {
                        Icon(Icons.Rounded.FolderCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Import All")
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (ui.loadingTopics) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else if (ui.forumTopics.isEmpty()) {
                    NexoraEmptyState(
                        icon = Icons.Rounded.Topic,
                        title = "No Forum Topics Found",
                        description = "This forum supergroup does not expose active topics yet."
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(ui.forumTopics, key = { "topic_${it.topicId}_${it.name}" }) { topic ->
                            val isSelected = ui.selectedTopic?.topicId == topic.topicId
                            ForumTopicRowCard(
                                topic = topic,
                                isSelected = isSelected,
                                onBrowseMessages = { viewModel.openTopicMessages(topic) },
                                onImportFolder = { viewModel.importForumTopicsAsFolders(listOf(topic)) }
                            )
                        }

                        ui.selectedTopic?.let { topic ->
                            item {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = ext.cardSurfaceElevated,
                                    border = BorderStroke(1.dp, ext.hairlineBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(
                                            text = "Topic Messages · ${topic.name}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = cs.primary
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        if (ui.loadingTopicMessages) {
                                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                        } else if (ui.topicMessages.isNotEmpty()) {
                                            ui.topicMessages.forEach { msg ->
                                                Text(
                                                    text = "• ${msg.fileName ?: msg.caption.ifBlank { "Message #${msg.messageId}" }} (${msg.timestampWib})",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = cs.onSurface
                                                )
                                            }
                                        } else {
                                            Text(
                                                text = ui.topicMessagesNote ?: "No messages returned for this topic.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = cs.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Create Private Channel Dialog
    if (showCreateChannelDialog) {
        AlertDialog(
            onDismissRequest = { showCreateChannelDialog = false },
            title = { Text("Create Private Storage Channel") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Creates a private Telegram channel tagged for NEXORA CLOUD and activates it as an isolated storage source.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = newChannelTitle,
                        onValueChange = { newChannelTitle = it },
                        label = { Text("Channel Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    showCreateChannelDialog = false
                    viewModel.createPrivateNexoraChannel(newChannelTitle)
                }) { Text("Create & Activate") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateChannelDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Connect by Numeric ID or @username Dialog
    if (showConnectManualDialog) {
        AlertDialog(
            onDismissRequest = { showConnectManualDialog = false },
            title = { Text("Connect Telegram Chat by ID / @username") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter a numeric Telegram chatId (e.g. -1001234567890) or public @username. Read-only chats cannot be used as writable storage.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = manualChatRef,
                        onValueChange = { manualChatRef = it },
                        label = { Text("chatId or @username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val ref = manualChatRef.trim()
                        if (ref.isNotEmpty()) {
                            showConnectManualDialog = false
                            manualChatRef = ""
                            viewModel.connectManualChatReference(ref)
                        }
                    }
                ) { Text("Connect") }
            },
            dismissButton = {
                TextButton(onClick = { showConnectManualDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Non-destructive Remove Storage Source Confirmation
    pendingRemoveSource?.let { src ->
        AlertDialog(
            onDismissRequest = { pendingRemoveSource = null },
            title = { Text("Remove Storage Source from NEXORA?") },
            text = {
                Text(
                    "Removing '${src.title}' (chatId: ${src.chatId}) deletes only its local NEXORA CLOUD index and folder catalog on this device. Your Telegram chat, files, and messages will NOT be deleted."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingRemoveSource = null
                        viewModel.removeStorageSourceFromNexora(src.chatId, src.title)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = cs.error)
                ) { Text("Remove from NEXORA") }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoveSource = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TelegramChatExplorerCard(
    chat: TelegramChatMetadata,
    isSyncing: Boolean,
    onActivateStorage: () -> Unit,
    onIndexChat: () -> Unit,
    onOpenTopics: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val ext = LocalNexoraColors.current
    val avatarBitmap = remember(chat.avatarLocalPath) {
        if (chat.avatarLocalPath.isNotBlank() && File(chat.avatarLocalPath).isFile) {
            runCatching { BitmapFactory.decodeFile(chat.avatarLocalPath)?.asImageBitmap() }.getOrNull()
        } else null
    }

    NexoraCard(elevated = chat.isActiveStorage) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Avatar
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(if (chat.canPost) cs.primaryContainer else cs.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (avatarBitmap != null) {
                    Image(
                        bitmap = avatarBitmap,
                        contentDescription = chat.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        text = chat.title.trim().take(2).uppercase().ifBlank { "TG" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (chat.canPost) cs.onPrimaryContainer else cs.onSurfaceVariant
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = chat.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val userPart = if (chat.username.isNotBlank()) " · @${chat.username}" else ""
                val memberPart = if (chat.memberCount > 0) " · ${chat.memberCount} members" else ""
                Text(
                    text = "${chat.kind.label}$userPart$memberPart",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.primary
                )
                Text(
                    text = "chatId: ${chat.chatId} · Posting: ${if (chat.canPost) "Allowed" else "Restricted"}",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = cs.onSurfaceVariant
                )
                if (chat.description.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = chat.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Status Badges
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            chat.statusBadges.forEach { badge ->
                StatusTag(
                    label = badge.label,
                    highlighted = badge == ChatPostingStatus.ACTIVE_STORAGE || badge == ChatPostingStatus.AVAILABLE,
                    warn = badge == ChatPostingStatus.READ_ONLY || badge == ChatPostingStatus.NO_POSTING_PERMISSION
                )
            }
            if (chat.isForum) {
                StatusTag(label = "Forum Topics", highlighted = false, warn = false)
            }
            if (chat.isArchived) {
                StatusTag(label = "Archived", highlighted = false, warn = false)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Actions (read-only restriction enforced)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onActivateStorage,
                enabled = chat.canPost && !chat.isActiveStorage,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = when {
                        chat.isActiveStorage -> Icons.Rounded.CheckCircle
                        !chat.canPost -> Icons.Rounded.Lock
                        else -> Icons.Rounded.Storage
                    },
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = when {
                        chat.isActiveStorage -> "Active"
                        !chat.canPost -> "Read Only"
                        else -> "Use Storage"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1
                )
            }

            OutlinedButton(
                onClick = onIndexChat,
                enabled = !isSyncing,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.CloudSync, contentDescription = null, modifier = Modifier.size(15.dp))
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text("Index", style = MaterialTheme.typography.labelSmall)
            }

            if (chat.isForum) {
                FilledTonalButton(
                    onClick = onOpenTopics,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Topic, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Topics", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun ForumTopicRowCard(
    topic: TelegramForumTopic,
    isSelected: Boolean,
    onBrowseMessages: () -> Unit,
    onImportFolder: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val ext = LocalNexoraColors.current
    val badgeColor = if (topic.iconColorRgb != 0) Color(topic.iconColorRgb or 0xFF000000.toInt()) else cs.primary

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) cs.primaryContainer.copy(alpha = 0.7f) else ext.cardSurfaceElevated,
        border = BorderStroke(1.dp, if (isSelected) cs.primary else ext.hairlineBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onBrowseMessages() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(badgeColor.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = topic.iconEmoji.ifBlank { "#" },
                    style = MaterialTheme.typography.titleSmall,
                    color = badgeColor
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = topic.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val flags = buildList {
                    add("Topic ID: ${topic.topicId}")
                    if (topic.isPinned) add("Pinned")
                    if (topic.isClosed) add("Closed")
                }.joinToString(" · ")
                Text(
                    text = flags,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = cs.onSurfaceVariant
                )
            }
            OutlinedButton(
                onClick = onImportFolder,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Folder", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun StatusTag(
    label: String,
    highlighted: Boolean,
    warn: Boolean
) {
    val cs = MaterialTheme.colorScheme
    val bg = when {
        warn -> cs.errorContainer.copy(alpha = 0.85f)
        highlighted -> cs.primaryContainer
        else -> cs.secondaryContainer.copy(alpha = 0.7f)
    }
    val fg = when {
        warn -> cs.onErrorContainer
        highlighted -> cs.onPrimaryContainer
        else -> cs.onSecondaryContainer
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium
        )
    }
}
