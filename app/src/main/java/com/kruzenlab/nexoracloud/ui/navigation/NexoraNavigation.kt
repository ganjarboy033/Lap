package com.kruzenlab.nexoracloud.ui.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kruzenlab.nexoracloud.data.local.DriveCategoryFilter
import com.kruzenlab.nexoracloud.data.local.DriveSortField
import com.kruzenlab.nexoracloud.data.local.IndexedFileRecord
import com.kruzenlab.nexoracloud.data.local.TransferRecord
import com.kruzenlab.nexoracloud.ui.drive.DriveScreen
import com.kruzenlab.nexoracloud.ui.drive.DriveUiState
import com.kruzenlab.nexoracloud.ui.gallery.GalleryCategory
import com.kruzenlab.nexoracloud.ui.gallery.GalleryScreen
import com.kruzenlab.nexoracloud.ui.gallery.GalleryUiState
import com.kruzenlab.nexoracloud.ui.home.HomeDashboardUiState
import com.kruzenlab.nexoracloud.ui.home.HomeScreen
import com.kruzenlab.nexoracloud.ui.screens.SettingsTabScreen
import com.kruzenlab.nexoracloud.ui.theme.LocalNexoraColors
import com.kruzenlab.nexoracloud.ui.theme.ThemePreferences
import com.kruzenlab.nexoracloud.ui.tools.NexoraToolTab
import com.kruzenlab.nexoracloud.ui.tools.ToolsSuiteScreen
import com.kruzenlab.nexoracloud.ui.tools.ToolsUiState
import com.kruzenlab.nexoracloud.ui.tools.ToolsViewModel
import com.kruzenlab.nexoracloud.ui.transfers.TransferCenterScreen
import com.kruzenlab.nexoracloud.ui.transfers.TransferCenterTab
import com.kruzenlab.nexoracloud.ui.transfers.TransferCenterUiState

enum class NexoraTab(
    val label: String,
    val icon: ImageVector
) {
    HOME("Home", Icons.Rounded.Home),
    DRIVE("Drive", Icons.Rounded.Folder),
    GALLERY("Gallery", Icons.Rounded.PhotoLibrary),
    TRANSFERS("Transfers", Icons.Rounded.SwapVert),
    TOOLS("Tools", Icons.Rounded.Build),
    SETTINGS("Settings", Icons.Rounded.Settings)
}

@Composable
fun NexoraNavigationShell(
    selectedTab: NexoraTab,
    onSelectTab: (NexoraTab) -> Unit,
    homeState: HomeDashboardUiState,
    driveState: DriveUiState,
    galleryState: GalleryUiState,
    transferState: TransferCenterUiState,
    toolsState: ToolsUiState,
    toolsViewModel: ToolsViewModel,
    themePrefs: ThemePreferences,
    onUpdateTheme: (ThemePreferences) -> Unit,
    onUploadFile: () -> Unit,
    onUploadFolder: () -> Unit,
    onDownloadAction: () -> Unit,
    onSwitchStorage: (Long) -> Unit,
    onAddStorageSource: (Long, String, String) -> Unit,
    onOpenTelegramAuth: () -> Unit,
    onOpenTelegramExplorer: () -> Unit,
    onToggleFavorite: (Long) -> Unit,
    // Drive actions
    onDriveSelectCategory: (DriveCategoryFilter) -> Unit,
    onDriveOpenFolder: (String) -> Unit,
    onDriveNavigateUp: () -> Unit,
    onDriveUpdateSearch: (String) -> Unit,
    onDriveSetSort: (DriveSortField, Boolean) -> Unit,
    onDriveSelectLabelFilter: (Long?) -> Unit,
    onDriveCreateFolder: (String) -> Unit,
    onDriveRenameFile: (Long, String) -> Unit,
    onDriveRenameFolder: (String, String) -> Unit,
    onDriveMoveFiles: (List<Long>, String) -> Unit,
    onDriveMoveFolder: (String, String) -> Unit,
    onDriveCopyFilesToSource: (List<Long>, Long, String, Boolean) -> Unit,
    onDriveCopyFolderToSource: (String, Long, String) -> Unit,
    onDriveMoveFileToTrash: (Long) -> Unit,
    onDriveMoveFolderToTrash: (String) -> Unit,
    onDriveTrashSelected: () -> Unit,
    onDriveRestoreFile: (Long) -> Unit,
    onDriveRestoreSelected: () -> Unit,
    onDriveDeletePermanently: (List<Long>, Boolean) -> Unit,
    onDriveEmptyTrash: (Boolean) -> Unit,
    onDriveToggleStarred: (Long) -> Unit,
    onDriveToggleArchived: (Long) -> Unit,
    onDriveBatchFavorite: (Boolean) -> Unit,
    onDriveBatchStarred: (Boolean) -> Unit,
    onDriveBatchArchived: (Boolean) -> Unit,
    onDriveCreateAndAssignLabel: (List<Long>, String, String) -> Unit,
    onDriveToggleLabelOnFiles: (List<Long>, Long, Boolean) -> Unit,
    onDriveToggleSelectionMode: () -> Unit,
    onDriveToggleFileSelection: (Long) -> Unit,
    onDriveSelectAllVisible: () -> Unit,
    onDriveClearSelection: () -> Unit,
    onDriveDownloadFile: (IndexedFileRecord) -> Unit,
    onDriveDownloadFiles: (List<IndexedFileRecord>) -> Unit,
    // Gallery actions
    onGallerySelectCategory: (GalleryCategory) -> Unit,
    onGalleryToggleViewMode: () -> Unit,
    onGalleryToggleSmartTimeline: () -> Unit,
    onGalleryUpdateSearch: (String) -> Unit,
    onGalleryUpdateCacheLimitMb: (Int) -> Unit,
    onGalleryClearThumbnailCache: () -> Unit,
    // Transfer Center actions
    onTransferSelectTab: (TransferCenterTab) -> Unit,
    onPickDownloadFolder: (preferRemovable: Boolean) -> Unit,
    onToggleWifiOnly: (Boolean) -> Unit,
    onTransferPauseAll: () -> Unit,
    onTransferResumeAll: () -> Unit,
    onTransferCancelAll: () -> Unit,
    onTransferRetryFailed: () -> Unit,
    onTransferClearCompleted: () -> Unit,
    onTransferPauseItem: (TransferRecord) -> Unit,
    onTransferResumeItem: (TransferRecord) -> Unit,
    onTransferCancelItem: (TransferRecord) -> Unit,
    onTransferRetryItem: (TransferRecord) -> Unit,
    onTransferDeleteItem: (TransferRecord) -> Unit,
    // Tools & Backup
    onLaunchBackupExport: (suggestedFilename: String) -> Unit,
    onLaunchBackupImport: () -> Unit,
    // Viewer + Theme + Settings
    onOpenViewer: (IndexedFileRecord, List<IndexedFileRecord>) -> Unit,
    onPickGalleryWallpaper: () -> Unit,
    onClearGalleryWallpaper: () -> Unit,
    onOpenToolsBackup: () -> Unit,
    onLogoutTelegram: () -> Unit,
    onPreferencesChanged: () -> Unit,
    onShowMessage: (String) -> Unit,
    onClearToast: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val ext = LocalNexoraColors.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(homeState.toastMessage) {
        val msg = homeState.toastMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            onClearToast()
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            NexoraTopHeader(
                activeStorageTitle = homeState.activeSource?.title ?: "Saved Messages",
                activeChatId = homeState.activeChatId,
                onTapSource = onOpenTelegramExplorer,
                onTapGlobalSearch = {
                    toolsViewModel.selectTool(NexoraToolTab.SEARCH)
                    onSelectTab(NexoraTab.TOOLS)
                }
            )
        },
        bottomBar = {
            Surface(
                color = ext.navBarSurface,
                border = BorderStroke(1.dp, ext.hairlineBorder),
                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                NavigationBar(
                    containerColor = Color.Transparent,
                    tonalElevation = 0.dp,
                    modifier = Modifier.navigationBarsPadding()
                ) {
                    NexoraTab.entries.forEach { tab ->
                        val active = tab == selectedTab
                        NavigationBarItem(
                            selected = active,
                            onClick = { onSelectTab(tab) },
                            icon = {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.label,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Clip
                                )
                            },
                            alwaysShowLabel = true,
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = cs.onPrimaryContainer,
                                selectedTextColor = cs.primary,
                                indicatorColor = cs.primaryContainer,
                                unselectedIconColor = cs.onSurfaceVariant,
                                unselectedTextColor = cs.onSurfaceVariant
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                NexoraTab.HOME -> HomeScreen(
                    state = homeState,
                    onUploadFile = onUploadFile,
                    onUploadFolder = onUploadFolder,
                    onDownloadAction = onDownloadAction,
                    onBrowseDrive = { onSelectTab(NexoraTab.DRIVE) },
                    onOpenGallery = { onSelectTab(NexoraTab.GALLERY) },
                    onViewTransfers = { onSelectTab(NexoraTab.TRANSFERS) },
                    onSwitchStorage = onSwitchStorage,
                    onAddStorageSource = onAddStorageSource,
                    onOpenTelegramExplorer = onOpenTelegramExplorer,
                    onOpenTelegramAuth = onOpenTelegramAuth,
                    onToggleFavorite = onToggleFavorite,
                    onOpenFile = { file -> onOpenViewer(file, homeState.recentFiles) }
                )

                NexoraTab.DRIVE -> DriveScreen(
                    state = driveState,
                    onSelectCategory = onDriveSelectCategory,
                    onOpenFolder = onDriveOpenFolder,
                    onNavigateUp = onDriveNavigateUp,
                    onUpdateSearch = onDriveUpdateSearch,
                    onSetSort = onDriveSetSort,
                    onSelectLabelFilter = onDriveSelectLabelFilter,
                    onUploadFile = onUploadFile,
                    onCreateFolder = onDriveCreateFolder,
                    onRenameFile = onDriveRenameFile,
                    onRenameFolder = onDriveRenameFolder,
                    onMoveFiles = onDriveMoveFiles,
                    onMoveFolder = onDriveMoveFolder,
                    onCopyFilesToSource = onDriveCopyFilesToSource,
                    onCopyFolderToSource = onDriveCopyFolderToSource,
                    onMoveFileToTrash = onDriveMoveFileToTrash,
                    onMoveFolderToTrash = onDriveMoveFolderToTrash,
                    onTrashSelected = onDriveTrashSelected,
                    onRestoreFile = onDriveRestoreFile,
                    onRestoreSelected = onDriveRestoreSelected,
                    onDeletePermanently = onDriveDeletePermanently,
                    onEmptyTrash = onDriveEmptyTrash,
                    onToggleFavorite = onToggleFavorite,
                    onToggleStarred = onDriveToggleStarred,
                    onToggleArchived = onDriveToggleArchived,
                    onBatchFavorite = onDriveBatchFavorite,
                    onBatchStarred = onDriveBatchStarred,
                    onBatchArchived = onDriveBatchArchived,
                    onCreateAndAssignLabel = onDriveCreateAndAssignLabel,
                    onToggleLabelOnFiles = onDriveToggleLabelOnFiles,
                    onToggleSelectionMode = onDriveToggleSelectionMode,
                    onToggleFileSelection = onDriveToggleFileSelection,
                    onSelectAllVisible = onDriveSelectAllVisible,
                    onClearSelection = onDriveClearSelection,
                    onOpenViewer = onOpenViewer,
                    onDownloadFile = onDriveDownloadFile,
                    onDownloadFiles = onDriveDownloadFiles
                )

                NexoraTab.GALLERY -> GalleryScreen(
                    state = galleryState,
                    onSelectCategory = onGallerySelectCategory,
                    onToggleViewMode = onGalleryToggleViewMode,
                    onToggleSmartTimeline = onGalleryToggleSmartTimeline,
                    onUpdateSearch = onGalleryUpdateSearch,
                    onUpdateCacheLimitMb = onGalleryUpdateCacheLimitMb,
                    onClearThumbnailCache = onGalleryClearThumbnailCache,
                    onUploadMedia = onUploadFile,
                    onOpenViewer = onOpenViewer
                )

                NexoraTab.TRANSFERS -> TransferCenterScreen(
                    state = transferState,
                    onSelectTab = onTransferSelectTab,
                    onUploadFiles = onUploadFile,
                    onUploadFolder = onUploadFolder,
                    onPickDownloadFolder = onPickDownloadFolder,
                    onToggleWifiOnly = onToggleWifiOnly,
                    onPauseAll = onTransferPauseAll,
                    onResumeAll = onTransferResumeAll,
                    onCancelAll = onTransferCancelAll,
                    onRetryFailed = onTransferRetryFailed,
                    onClearCompleted = onTransferClearCompleted,
                    onPauseItem = onTransferPauseItem,
                    onResumeItem = onTransferResumeItem,
                    onCancelItem = onTransferCancelItem,
                    onRetryItem = onTransferRetryItem,
                    onDeleteItem = onTransferDeleteItem
                )

                NexoraTab.TOOLS -> ToolsSuiteScreen(
                    toolsState = toolsState,
                    toolsViewModel = toolsViewModel,
                    homeState = homeState,
                    onSwitchStorage = onSwitchStorage,
                    onToggleFavorite = onToggleFavorite,
                    onOpenViewer = onOpenViewer,
                    onDownloadFile = onDriveDownloadFile,
                    onLaunchBackupExport = onLaunchBackupExport,
                    onLaunchBackupImport = onLaunchBackupImport,
                    onOpenSettings = { onSelectTab(NexoraTab.SETTINGS) },
                    onOpenTelegramAuth = onOpenTelegramAuth,
                    onOpenTelegramExplorer = onOpenTelegramExplorer
                )

                NexoraTab.SETTINGS -> SettingsTabScreen(
                    themePrefs = themePrefs,
                    onUpdateTheme = onUpdateTheme,
                    onPickGalleryWallpaper = onPickGalleryWallpaper,
                    onClearGalleryWallpaper = onClearGalleryWallpaper,
                    onOpenTelegramAuth = onOpenTelegramAuth,
                    onOpenTelegramExplorer = onOpenTelegramExplorer,
                    onPickDownloadFolder = onPickDownloadFolder,
                    onOpenToolsBackup = onOpenToolsBackup,
                    onLogoutTelegram = onLogoutTelegram,
                    onPreferencesChanged = onPreferencesChanged,
                    onShowMessage = onShowMessage
                )
            }
        }
    }
}

@Composable
private fun NexoraTopHeader(
    activeStorageTitle: String,
    activeChatId: Long,
    onTapSource: () -> Unit,
    onTapGlobalSearch: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val ext = LocalNexoraColors.current
    Surface(
        color = ext.navBarSurface,
        border = BorderStroke(1.dp, ext.hairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = cs.primaryContainer
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Cloud,
                        contentDescription = null,
                        tint = cs.onPrimaryContainer,
                        modifier = Modifier.padding(8.dp).size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "NEXORA CLOUD",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = cs.onSurface
                    )
                    Text(
                        text = "DEV BAGJA · KRUZENLAB",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.primary
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(onClick = onTapGlobalSearch) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Global Search",
                        tint = cs.primary
                    )
                }
                Surface(
                    onClick = onTapSource,
                    shape = RoundedCornerShape(10.dp),
                    color = cs.secondaryContainer.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, ext.hairlineBorder)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Text(
                            text = activeStorageTitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "ID $activeChatId",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSecondaryContainer.copy(alpha = 0.75f)
                        )
                    }
                }
            }
        }
    }
}
