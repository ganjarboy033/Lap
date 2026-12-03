package com.kruzenlab.nexoracloud.ui.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.FileCopy
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.kruzenlab.nexoracloud.core.AppLog
import com.kruzenlab.nexoracloud.data.local.IndexedFileRecord
import com.kruzenlab.nexoracloud.tdlib.TdClient
import com.kruzenlab.nexoracloud.ui.components.NexoraCard
import com.kruzenlab.nexoracloud.ui.components.NexoraSectionHeader
import com.kruzenlab.nexoracloud.ui.home.HomeDashboardUiState
import com.kruzenlab.nexoracloud.ui.theme.LocalNexoraColors

@Composable
fun ToolsSuiteScreen(
    toolsState: ToolsUiState,
    toolsViewModel: ToolsViewModel,
    homeState: HomeDashboardUiState,
    onSwitchStorage: (Long) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onOpenViewer: (IndexedFileRecord, List<IndexedFileRecord>) -> Unit,
    onDownloadFile: (IndexedFileRecord) -> Unit,
    onLaunchBackupExport: (suggestedFilename: String) -> Unit,
    onLaunchBackupImport: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTelegramAuth: () -> Unit,
    onOpenTelegramExplorer: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val authState by TdClient.state.collectAsState()
    val logs by AppLog.lines.collectAsState()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            NexoraCard(elevated = true) {
                NexoraSectionHeader(
                    title = "NEXORA Tools Suite",
                    subtitle = "Search, analytics, deduplication, encrypted backup & integrity"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NexoraToolTab.entries.forEach { tab ->
                        val icon = when (tab) {
                            NexoraToolTab.SEARCH -> Icons.Rounded.Search
                            NexoraToolTab.ANALYZER -> Icons.Rounded.Analytics
                            NexoraToolTab.DUPLICATES -> Icons.Rounded.FileCopy
                            NexoraToolTab.BACKUP -> Icons.Rounded.EnhancedEncryption
                            NexoraToolTab.INTEGRITY_CACHE -> Icons.Rounded.VerifiedUser
                        }
                        FilterChip(
                            selected = toolsState.selectedTool == tab,
                            onClick = { toolsViewModel.selectTool(tab) },
                            leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        }

        item {
            when (toolsState.selectedTool) {
                NexoraToolTab.SEARCH -> GlobalSearchPanel(
                    state = toolsState,
                    viewModel = toolsViewModel,
                    onOpenViewer = onOpenViewer,
                    onToggleFavorite = onToggleFavorite,
                    onDownloadFile = onDownloadFile
                )

                NexoraToolTab.ANALYZER -> StorageAnalyzerPanel(
                    state = toolsState,
                    viewModel = toolsViewModel,
                    onSwitchStorage = onSwitchStorage,
                    onOpenViewer = onOpenViewer
                )

                NexoraToolTab.DUPLICATES -> DuplicateManagerPanel(
                    state = toolsState,
                    viewModel = toolsViewModel,
                    onOpenViewer = onOpenViewer
                )

                NexoraToolTab.BACKUP -> BackupManagerPanel(
                    state = toolsState,
                    viewModel = toolsViewModel,
                    onLaunchBackupExport = onLaunchBackupExport,
                    onLaunchBackupImport = onLaunchBackupImport
                )

                NexoraToolTab.INTEGRITY_CACHE -> IntegrityAndCachePanel(
                    state = toolsState,
                    viewModel = toolsViewModel,
                    onOpenViewer = onOpenViewer
                )
            }
        }

        item {
            NexoraCard {
                NexoraSectionHeader(
                    title = "TDLib & Runtime Diagnostics",
                    subtitle = "Active Storage ID ${homeState.activeChatId} (${homeState.activeSource?.title ?: "Saved Messages"}) · ${authState.javaClass.simpleName}"
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onOpenTelegramAuth,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Telegram Auth")
                    }
                    FilledTonalButton(
                        onClick = onOpenTelegramExplorer,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Chat Explorer")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("API / Proxy Settings")
                    }
                    OutlinedButton(onClick = { AppLog.clear() }) {
                        Text("Clear Logs")
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(LocalNexoraColors.current.palette.surfaceContainerHighest.copy(alpha = 0.7f))
                        .padding(12.dp)
                ) {
                    Text(
                        text = if (logs.isEmpty()) "No diagnostic events yet." else logs.takeLast(20).joinToString("\n"),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = cs.onSurface
                    )
                }
            }
        }
    }
}
