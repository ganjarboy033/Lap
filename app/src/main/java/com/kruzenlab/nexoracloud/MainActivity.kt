package com.kruzenlab.nexoracloud

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
// Catatan: Import FragmentActivity dihapus karena aplikasi 100% Jetpack Compose tanpa Fragment XML lama.
import com.kruzenlab.nexoracloud.core.BiometricLockHelper
import com.kruzenlab.nexoracloud.data.local.LocalFileDatabase
import com.kruzenlab.nexoracloud.tdlib.TdClient
import com.kruzenlab.nexoracloud.tdlib.TdCloud
import com.kruzenlab.nexoracloud.tdlib.TelegramAuthViewModel
import com.kruzenlab.nexoracloud.transfer.NexoraSaf
import com.kruzenlab.nexoracloud.ui.drive.DriveViewModel
import com.kruzenlab.nexoracloud.ui.gallery.GalleryViewModel
import com.kruzenlab.nexoracloud.ui.home.HomeViewModel
import com.kruzenlab.nexoracloud.ui.navigation.NexoraNavigationShell
import com.kruzenlab.nexoracloud.ui.navigation.NexoraTab
import com.kruzenlab.nexoracloud.ui.telegram.TelegramAuthScreen
import com.kruzenlab.nexoracloud.ui.telegram.TelegramExplorerScreen
import com.kruzenlab.nexoracloud.ui.telegram.TelegramExplorerViewModel
import com.kruzenlab.nexoracloud.ui.theme.LocalNexoraColors
import com.kruzenlab.nexoracloud.ui.theme.NexoraCloudTheme
import com.kruzenlab.nexoracloud.ui.theme.ThemeSettingsStore
import com.kruzenlab.nexoracloud.ui.tools.NexoraToolTab
import com.kruzenlab.nexoracloud.ui.tools.ToolsViewModel
import com.kruzenlab.nexoracloud.ui.transfers.BatchUploadReviewScreen
import com.kruzenlab.nexoracloud.ui.transfers.TransferViewModel
import com.kruzenlab.nexoracloud.ui.viewer.NexoraViewerOverlay
import com.kruzenlab.nexoracloud.ui.viewer.ViewerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class NexoraModal {
    NONE,
    TELEGRAM_AUTH,
    TELEGRAM_EXPLORER
}

// Mewarisi ComponentActivity() murni (bukan FragmentActivity) karena seluruh UI memakai Jetpack Compose
// tanpa Fragment XML lama. Hal ini mencegah error:
// "IllegalArgumentException: Can only use lower 16 bits for requestCode" pada FragmentActivity.checkForValidRequestCode,
// karena requestCode 32-bit dari ActivityResultRegistry tidak lagi melewati validasi 16-bit milik FragmentActivity lama.
class MainActivity : ComponentActivity() {

    private val homeViewModel: HomeViewModel by viewModels()
    private val driveViewModel: DriveViewModel by viewModels()
    private val galleryViewModel: GalleryViewModel by viewModels()
    private val transferViewModel: TransferViewModel by viewModels()
    private val toolsViewModel: ToolsViewModel by viewModels()
    private val viewerViewModel: ViewerViewModel by viewModels()
    private val telegramAuthViewModel: TelegramAuthViewModel by viewModels()
    private val telegramExplorerViewModel: TelegramExplorerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val db = LocalFileDatabase.get(this)
        if (TdClient.isNativeLibraryLinked() && TdClient.hasValidCredentials(this) && TdClient.hasSavedSession(this)) {
            TdClient.start(this)
        }

        setContent {
            val scope = rememberCoroutineScope()
            val homeState by homeViewModel.uiState.collectAsState()
            val driveState by driveViewModel.uiState.collectAsState()
            val galleryState by galleryViewModel.uiState.collectAsState()
            val transferCenterState by transferViewModel.centerState.collectAsState()
            val uploadReviewState by transferViewModel.reviewState.collectAsState()
            val toolsState by toolsViewModel.uiState.collectAsState()
            val viewerState by viewerViewModel.uiState.collectAsState()

            var selectedTab by rememberSaveable { mutableStateOf(NexoraTab.HOME) }
            var activeModal by rememberSaveable { mutableStateOf(NexoraModal.NONE) }
            var themePrefs by remember { mutableStateOf(ThemeSettingsStore.load(db)) }
            var localSnackMessage by remember { mutableStateOf<String?>(null) }
            val lockEnabledOnLaunch = remember {
                db.getSetting(LocalFileDatabase.SETTING_BIOMETRIC_LOCK, "false") == "true" &&
                    BiometricLockHelper.checkCapability(this@MainActivity).isAvailable
            }
            var appUnlocked by rememberSaveable { mutableStateOf(!lockEnabledOnLaunch) }
            var lockError by remember { mutableStateOf<String?>(null) }

            // Launcher Compose modern untuk konfirmasi kunci perangkat pada Android 8.0-8.1 (API 26-27)
            // agar tetap memakai ActivityResultRegistry tanpa startActivityForResult manual.
            val legacyUnlockLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) { result ->
                if (result.resultCode == Activity.RESULT_OK) {
                    appUnlocked = true
                    lockError = null
                } else {
                    lockError = "Device credential verification cancelled."
                }
            }

            val triggerBiometricUnlock: () -> Unit = {
                lockError = null
                BiometricLockHelper.authenticate(
                    activity = this@MainActivity,
                    onLaunchLegacyCredential = { intent ->
                        legacyUnlockLauncher.launch(intent)
                    },
                    onSuccess = {
                        appUnlocked = true
                        lockError = null
                    },
                    onFailure = { msg ->
                        lockError = msg
                    }
                )
            }

            LaunchedEffect(lockEnabledOnLaunch, appUnlocked) {
                if (lockEnabledOnLaunch && !appUnlocked) {
                    triggerBiometricUnlock()
                }
            }

            BackHandler(enabled = !viewerState.visible && uploadReviewState.visible) {
                transferViewModel.dismissReview()
            }

            BackHandler(enabled = !viewerState.visible && !uploadReviewState.visible && activeModal != NexoraModal.NONE) {
                activeModal = NexoraModal.NONE
            }

            // Pemilih multi-file SAF menggunakan rememberLauncherForActivityResult (tanpa requestCode manual 16-bit)
            val filePickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenMultipleDocuments()
            ) { uris ->
                if (uris.isNotEmpty()) {
                    val defaultDest = if (selectedTab == NexoraTab.DRIVE) driveState.currentFolderPath else ""
                    transferViewModel.openReviewForFiles(uris, defaultFolder = defaultDest)
                }
            }

            // Pemilih folder SAF (OpenDocumentTree) dengan rememberLauncherForActivityResult.
            // Karena MainActivity memakai ComponentActivity murni, pemanggilan .launch(null) tidak
            // lagi terblokir batas 16-bit (<= 65535) dari FragmentActivity lama.
            val folderPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocumentTree()
            ) { treeUri ->
                if (treeUri != null) {
                    NexoraSaf.persistTreePermission(this@MainActivity, treeUri, writeAccess = false)
                    val defaultDest = if (selectedTab == NexoraTab.DRIVE) driveState.currentFolderPath else ""
                    transferViewModel.openReviewForFolder(treeUri, defaultFolder = defaultDest)
                }
            }

            // SAF Download folder chooser (Internal Storage / SD Card / USB OTG)
            val downloadTreePickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocumentTree()
            ) { treeUri ->
                if (treeUri != null) {
                    transferViewModel.onDownloadTreeSelected(treeUri)
                }
            }

            val launchDownloadFolderPicker: (Boolean) -> Unit = { preferRemovable ->
                val initial = if (preferRemovable) NexoraSaf.removableVolumeInitialUri(this@MainActivity) else null
                downloadTreePickerLauncher.launch(initial)
            }

            val exportFileLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("*/*")
            ) { destUri ->
                if (destUri != null) {
                    viewerViewModel.exportToUri(destUri)
                }
            }

            // Encrypted .nexora backup SAF Export & Import
            val backupExportLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/octet-stream")
            ) { destUri ->
                if (destUri != null) {
                    toolsViewModel.exportBackupToUri(destUri)
                }
            }

            val backupImportLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { srcUri ->
                if (srcUri != null) {
                    toolsViewModel.loadBackupFileForImport(srcUri)
                }
            }

            val galleryWallpaperLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.PickVisualMedia()
            ) { uri ->
                if (uri != null) {
                    scope.launch {
                        val savedPath = withContext(Dispatchers.IO) {
                            ThemeSettingsStore.importGalleryWallpaper(this@MainActivity, db, uri)
                        }
                        if (savedPath != null) {
                            val updated = themePrefs.copy(wallpaperPath = savedPath)
                            ThemeSettingsStore.save(db, updated)
                            themePrefs = updated
                            localSnackMessage = "Custom gallery background applied."
                        } else {
                            localSnackMessage = "Failed to import gallery image."
                        }
                    }
                }
            }

            val combinedToast = localSnackMessage
                ?: toolsState.noticeMessage
                ?: transferCenterState.noticeMessage
                ?: driveState.noticeMessage
                ?: galleryState.noticeMessage
                ?: homeState.toastMessage

            val mergedState = homeState.copy(toastMessage = combinedToast)

            NexoraCloudTheme(prefs = themePrefs) {
                Box(modifier = Modifier.fillMaxSize()) {
                    when (activeModal) {
                        NexoraModal.TELEGRAM_AUTH -> TelegramAuthScreen(
                            viewModel = telegramAuthViewModel,
                            onBack = { activeModal = NexoraModal.NONE },
                            onOpenExplorer = { activeModal = NexoraModal.TELEGRAM_EXPLORER },
                            onOpenSettings = {
                                activeModal = NexoraModal.NONE
                                selectedTab = NexoraTab.SETTINGS
                            }
                        )

                        NexoraModal.TELEGRAM_EXPLORER -> TelegramExplorerScreen(
                            viewModel = telegramExplorerViewModel,
                            onBack = { activeModal = NexoraModal.NONE },
                            onOpenAuth = { activeModal = NexoraModal.TELEGRAM_AUTH }
                        )

                        NexoraModal.NONE -> NexoraNavigationShell(
                            selectedTab = selectedTab,
                            onSelectTab = { selectedTab = it },
                            homeState = mergedState,
                            driveState = driveState,
                            galleryState = galleryState,
                            transferState = transferCenterState,
                            toolsState = toolsState,
                            toolsViewModel = toolsViewModel,
                            themePrefs = themePrefs,
                            onUpdateTheme = { updated ->
                                themePrefs = updated
                                scope.launch(Dispatchers.IO) {
                                    ThemeSettingsStore.save(db, updated)
                                }
                            },
                            onUploadFile = {
                                // Memicu pemilih file SAF lewat Compose ActivityResultLauncher (aman terhadap requestCode > 65535)
                                filePickerLauncher.launch(arrayOf("*/*"))
                            },
                            onUploadFolder = {
                                // Titik pemicu crash sebelumnya (~baris 274): OpenDocumentTree diluncurkan lewat
                                // rememberLauncherForActivityResult pada ComponentActivity agar aman dari checkForValidRequestCode.
                                folderPickerLauncher.launch(null)
                            },
                            onDownloadAction = {
                                if (homeState.recentFiles.isEmpty()) {
                                    localSnackMessage = "No indexed files to download yet. Upload or sync Telegram files first."
                                } else {
                                    selectedTab = NexoraTab.DRIVE
                                }
                            },
                            onSwitchStorage = { chatId ->
                                homeViewModel.switchStorageSource(chatId)
                            },
                            onAddStorageSource = { chatId, title, kind ->
                                homeViewModel.addAndSwitchStorageSource(chatId, title, kind)
                            },
                            onOpenTelegramAuth = {
                                activeModal = NexoraModal.TELEGRAM_AUTH
                            },
                            onOpenTelegramExplorer = {
                                activeModal = NexoraModal.TELEGRAM_EXPLORER
                            },
                            onToggleFavorite = { fileId ->
                                driveViewModel.toggleFavorite(fileId)
                            },
                            // Drive actions
                            onDriveSelectCategory = driveViewModel::selectCategory,
                            onDriveOpenFolder = driveViewModel::openFolder,
                            onDriveNavigateUp = driveViewModel::navigateUp,
                            onDriveUpdateSearch = driveViewModel::updateSearch,
                            onDriveSetSort = driveViewModel::setSort,
                            onDriveSelectLabelFilter = driveViewModel::selectLabelFilter,
                            onDriveCreateFolder = driveViewModel::createFolder,
                            onDriveRenameFile = driveViewModel::renameFile,
                            onDriveRenameFolder = driveViewModel::renameFolder,
                            onDriveMoveFiles = driveViewModel::moveFilesToFolder,
                            onDriveMoveFolder = driveViewModel::moveFolder,
                            onDriveCopyFilesToSource = driveViewModel::copyFilesToSource,
                            onDriveCopyFolderToSource = driveViewModel::copyFolderToSource,
                            onDriveMoveFileToTrash = driveViewModel::moveFileToTrash,
                            onDriveMoveFolderToTrash = driveViewModel::moveFolderToTrash,
                            onDriveTrashSelected = driveViewModel::trashSelected,
                            onDriveRestoreFile = driveViewModel::restoreFile,
                            onDriveRestoreSelected = driveViewModel::restoreSelected,
                            onDriveDeletePermanently = driveViewModel::deleteFilesPermanently,
                            onDriveEmptyTrash = driveViewModel::emptyTrash,
                            onDriveToggleStarred = driveViewModel::toggleStarred,
                            onDriveToggleArchived = driveViewModel::toggleArchived,
                            onDriveBatchFavorite = driveViewModel::batchToggleFavorite,
                            onDriveBatchStarred = driveViewModel::batchToggleStarred,
                            onDriveBatchArchived = driveViewModel::batchToggleArchived,
                            onDriveCreateAndAssignLabel = driveViewModel::createAndAssignLabel,
                            onDriveToggleLabelOnFiles = driveViewModel::toggleLabelOnFiles,
                            onDriveToggleSelectionMode = driveViewModel::toggleSelectionMode,
                            onDriveToggleFileSelection = driveViewModel::toggleFileSelection,
                            onDriveSelectAllVisible = driveViewModel::selectAllVisible,
                            onDriveClearSelection = driveViewModel::clearSelection,
                            onDriveDownloadFile = { file ->
                                transferViewModel.requestDownload(listOf(file)) {
                                    launchDownloadFolderPicker(false)
                                }
                            },
                            onDriveDownloadFiles = { files ->
                                transferViewModel.requestDownload(files) {
                                    launchDownloadFolderPicker(false)
                                }
                                driveViewModel.clearSelection()
                            },
                            // Gallery actions
                            onGallerySelectCategory = galleryViewModel::selectCategory,
                            onGalleryToggleViewMode = galleryViewModel::toggleViewMode,
                            onGalleryToggleSmartTimeline = galleryViewModel::toggleSmartTimeline,
                            onGalleryUpdateSearch = galleryViewModel::updateSearch,
                            onGalleryUpdateCacheLimitMb = galleryViewModel::updateThumbnailCacheLimit,
                            onGalleryClearThumbnailCache = galleryViewModel::clearThumbnailCache,
                            // Transfer Center actions
                            onTransferSelectTab = transferViewModel::selectTab,
                            onPickDownloadFolder = launchDownloadFolderPicker,
                            onToggleWifiOnly = transferViewModel::setWifiOnly,
                            onTransferPauseAll = transferViewModel::pauseAll,
                            onTransferResumeAll = transferViewModel::resumeAll,
                            onTransferCancelAll = transferViewModel::cancelAll,
                            onTransferRetryFailed = transferViewModel::retryAllFailed,
                            onTransferClearCompleted = transferViewModel::clearCompleted,
                            onTransferPauseItem = transferViewModel::pauseTransfer,
                            onTransferResumeItem = transferViewModel::resumeTransfer,
                            onTransferCancelItem = transferViewModel::cancelTransfer,
                            onTransferRetryItem = transferViewModel::retryTransfer,
                            onTransferDeleteItem = transferViewModel::deleteTransfer,
                            // Tools & Backup
                            onLaunchBackupExport = { suggestedName ->
                                backupExportLauncher.launch(suggestedName)
                            },
                            onLaunchBackupImport = {
                                backupImportLauncher.launch(arrayOf("application/octet-stream", "application/json", "*/*"))
                            },
                            // Viewer + Theme
                            onOpenViewer = { file, siblings ->
                                viewerViewModel.openViewer(file, siblings)
                            },
                            onPickGalleryWallpaper = {
                                galleryWallpaperLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onClearGalleryWallpaper = {
                                scope.launch(Dispatchers.IO) {
                                    ThemeSettingsStore.clearWallpaper(this@MainActivity, db)
                                }
                                val updated = themePrefs.copy(wallpaperPath = "")
                                themePrefs = updated
                                localSnackMessage = "Custom gallery background removed."
                            },
                            onOpenToolsBackup = {
                                toolsViewModel.selectTool(NexoraToolTab.BACKUP)
                                selectedTab = NexoraTab.TOOLS
                            },
                            onLogoutTelegram = {
                                scope.launch {
                                    runCatching {
                                        TdClient.logOut()
                                    }.onSuccess {
                                        TdCloud.get(this@MainActivity).onLoggedOut()
                                        localSnackMessage = "Logged out from Telegram TDLib session."
                                    }.onFailure { err ->
                                        TdCloud.get(this@MainActivity).onLoggedOut()
                                        localSnackMessage = "Cleared local TDLib state (${err.message ?: "offline"})."
                                    }
                                }
                            },
                            onPreferencesChanged = {
                                themePrefs = ThemeSettingsStore.load(db)
                                driveViewModel.reloadPreferences()
                                galleryViewModel.refresh()
                                transferViewModel.refreshCenter()
                                homeViewModel.refreshDashboard()
                            },
                            onShowMessage = { msg ->
                                localSnackMessage = msg
                            },
                            onClearToast = {
                                localSnackMessage = null
                                homeViewModel.clearToast()
                                driveViewModel.clearNotice()
                                galleryViewModel.clearNotice()
                                transferViewModel.clearNotice()
                                toolsViewModel.clearNotice()
                            }
                        )
                    }

                    if (uploadReviewState.visible) {
                        BatchUploadReviewScreen(
                            state = uploadReviewState,
                            onSelectTargetChat = transferViewModel::setReviewTargetChat,
                            onUpdateDestinationFolder = transferViewModel::setReviewDestinationFolder,
                            onToggleItem = transferViewModel::toggleReviewItem,
                            onSelectAll = transferViewModel::selectAllReviewItems,
                            onSkipDuplicates = transferViewModel::skipDuplicateReviewItems,
                            onDeselectAll = transferViewModel::deselectAllReviewItems,
                            onRemoveItem = transferViewModel::removeReviewItem,
                            onCancel = transferViewModel::dismissReview,
                            onConfirmStart = {
                                transferViewModel.confirmAndStartBatchUpload { result ->
                                    if (result.queuedCount > 0) {
                                        selectedTab = NexoraTab.TRANSFERS
                                    }
                                }
                            }
                        )
                    }

                    if (viewerState.visible) {
                        NexoraViewerOverlay(
                            state = viewerState,
                            playbackHook = viewerViewModel.playbackHook,
                            onClose = viewerViewModel::closeViewer,
                            onSwitchSibling = viewerViewModel::switchFile,
                            onCancelLoad = viewerViewModel::cancelLoad,
                            onRetryLoad = viewerViewModel::retryLoad,
                            onToggleInspector = viewerViewModel::toggleInspector,
                            onToggleFavorite = viewerViewModel::toggleFavorite,
                            onToggleStarred = viewerViewModel::toggleStarred,
                            onMoveToTrash = {
                                viewerViewModel.moveToTrash()
                                localSnackMessage = "Moved file to Trash."
                            },
                            onRequestExport = { f ->
                                exportFileLauncher.launch(f.name)
                            },
                            onShare = { viewerViewModel.shareCurrent(this@MainActivity) },
                            onOpenExternally = { viewerViewModel.openExternally(this@MainActivity) },
                            onShowMessage = { msg ->
                                localSnackMessage = msg
                                viewerViewModel.clearNotice()
                            }
                        )
                    }
                    if (!appUnlocked) {
                        val cs = MaterialTheme.colorScheme
                        val ext = LocalNexoraColors.current
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = cs.background.copy(alpha = 0.96f)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(28.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(24.dp),
                                    color = ext.cardSurfaceElevated,
                                    border = BorderStroke(1.dp, ext.hairlineBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lock,
                                            contentDescription = null,
                                            tint = cs.primary,
                                            modifier = Modifier.size(44.dp)
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text(
                                            text = "NEXORA CLOUD Locked",
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = cs.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "Authenticate with fingerprint, face, or device credential to open your Telegram cloud workspace.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = cs.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                        if (!lockError.isNullOrBlank()) {
                                            Spacer(modifier = Modifier.height(10.dp))
                                            Text(
                                                text = lockError!!,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = cs.error,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(16.dp))
                                        Button(
                                            onClick = triggerBiometricUnlock,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.size(8.dp))
                                            Text("Unlock Workspace")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
