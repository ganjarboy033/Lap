package com.kruzenlab.nexoracloud.ui.transfers

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kruzenlab.nexoracloud.core.TelegramAppConfiguration
import com.kruzenlab.nexoracloud.data.local.IndexedFileRecord
import com.kruzenlab.nexoracloud.data.local.LocalFileDatabase
import com.kruzenlab.nexoracloud.data.local.StorageSourceRecord
import com.kruzenlab.nexoracloud.data.local.TransferRecord
import com.kruzenlab.nexoracloud.data.local.TransferStatus
import com.kruzenlab.nexoracloud.data.local.VirtualFolderRecord
import com.kruzenlab.nexoracloud.transfer.BatchStartResult
import com.kruzenlab.nexoracloud.transfer.NexoraSaf
import com.kruzenlab.nexoracloud.transfer.NexoraTransferControl
import com.kruzenlab.nexoracloud.transfer.NexoraTransferEngine
import com.kruzenlab.nexoracloud.transfer.NexoraUploadStaging
import com.kruzenlab.nexoracloud.transfer.UploadReviewItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class TransferCenterTab(val label: String) {
    ALL("All"),
    UPLOADING("Uploading"),
    DOWNLOADING("Downloading"),
    PAUSED("Paused"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    CANCELLED("Cancelled")
}

data class BatchUploadReviewState(
    val visible: Boolean = false,
    val isPreparing: Boolean = false,
    val isStarting: Boolean = false,
    val sourceKindLabel: String = "Files",
    val targetChatId: Long = LocalFileDatabase.CHAT_ID_SAVED_MESSAGES,
    val destinationFolder: String = "",
    val storageSources: List<StorageSourceRecord> = emptyList(),
    val availableFolders: List<VirtualFolderRecord> = emptyList(),
    val chunkSizeMb: Int = 1900,
    val items: List<UploadReviewItem> = emptyList()
) {
    val selectedItems: List<UploadReviewItem>
        get() = items.filter { it.selected && it.validationError == null }
    val selectedCount: Int
        get() = selectedItems.size
    val selectedTotalBytes: Long
        get() = selectedItems.sumOf { it.sizeBytes }
    val duplicateCount: Int
        get() = items.count { it.hasDuplicate }
    val invalidCount: Int
        get() = items.count { it.validationError != null }
}

data class TransferCenterUiState(
    val activeChatId: Long = LocalFileDatabase.CHAT_ID_SAVED_MESSAGES,
    val activeSource: StorageSourceRecord? = null,
    val selectedTab: TransferCenterTab = TransferCenterTab.ALL,
    val allTransfers: List<TransferRecord> = emptyList(),
    val filteredTransfers: List<TransferRecord> = emptyList(),
    val countsByTab: Map<TransferCenterTab, Int> = emptyMap(),
    val downloadTreeUri: String? = null,
    val downloadTreeLabel: String = "Not selected",
    val downloadTreeWritable: Boolean = false,
    val removableStorageLabel: String? = null,
    val wifiOnly: Boolean = false,
    val nowMs: Long = System.currentTimeMillis(),
    val noticeMessage: String? = null
)

class TransferViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application
    private val db = LocalFileDatabase.get(application)

    private val _centerState = MutableStateFlow(TransferCenterUiState())
    val centerState: StateFlow<TransferCenterUiState> = _centerState.asStateFlow()

    private val _reviewState = MutableStateFlow(BatchUploadReviewState())
    val reviewState: StateFlow<BatchUploadReviewState> = _reviewState.asStateFlow()

    private var pendingDownloadFiles: List<IndexedFileRecord> = emptyList()

    init {
        viewModelScope.launch {
            db.mutationTick.collectLatest {
                refreshCenter()
            }
        }
        // Live 1-second ticker while any transfer is actively RUNNING so elapsed/ETA stay current.
        viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                if (_centerState.value.allTransfers.any { it.status == TransferStatus.RUNNING }) {
                    _centerState.update { it.copy(nowMs = System.currentTimeMillis()) }
                }
            }
        }
    }

    fun refreshCenter() {
        viewModelScope.launch {
            val prev = _centerState.value
            val loaded = withContext(Dispatchers.IO) {
                val activeId = db.activeChatId()
                val sources = db.listStorageSources()
                val activeSrc = sources.firstOrNull { it.chatId == activeId } ?: sources.firstOrNull()
                val transfers = db.listTransfers(activeId, limit = 300)
                val treeUri = NexoraSaf.savedDownloadTreeUri(db)
                val writable = NexoraSaf.canWrite(app, treeUri)
                val counts = buildCounts(transfers)
                val filtered = filterTransfers(transfers, prev.selectedTab)

                prev.copy(
                    activeChatId = activeId,
                    activeSource = activeSrc,
                    allTransfers = transfers,
                    filteredTransfers = filtered,
                    countsByTab = counts,
                    downloadTreeUri = treeUri,
                    downloadTreeLabel = NexoraSaf.label(treeUri),
                    downloadTreeWritable = writable,
                    removableStorageLabel = NexoraSaf.removableVolumeLabel(app),
                    wifiOnly = NexoraTransferEngine.isWifiOnly(db),
                    nowMs = System.currentTimeMillis()
                )
            }
            _centerState.value = loaded
        }
    }

    fun selectTab(tab: TransferCenterTab) {
        _centerState.update { cur ->
            cur.copy(
                selectedTab = tab,
                filteredTransfers = filterTransfers(cur.allTransfers, tab)
            )
        }
    }

    // ------------------------------------------------------------------ Mandatory Batch Upload Review

    private fun resolveDestinationFolder(
        requestedDefault: String,
        cfg: TelegramAppConfiguration
    ): String {
        val base = requestedDefault.ifBlank {
            db.getSetting(LocalFileDatabase.SETTING_DEFAULT_FOLDER, "")
        }
        val autoOrg = db.getSetting(LocalFileDatabase.SETTING_AUTO_ORGANIZE_BY_DATE, "false") == "true"
        if (!autoOrg) return LocalFileDatabase.normalizeFolderPath(base)
        val tzId = db.getSetting(LocalFileDatabase.SETTING_TIMEZONE_ID, "Asia/Jakarta").ifBlank { "Asia/Jakarta" }
        val tz = if (tzId == "DEVICE_LOCAL") TimeZone.getDefault() else TimeZone.getTimeZone(tzId)
        val dateSegment = runCatching {
            SimpleDateFormat(cfg.archivePattern.ifBlank { "yyyy/MM/dd" }, Locale.US).apply {
                timeZone = tz
            }.format(Date())
        }.getOrDefault("")
        return NexoraUploadStaging.joinFolder(base, dateSegment)
    }

    fun openReviewForFiles(uris: List<Uri>, defaultFolder: String = "") {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val activeId = withContext(Dispatchers.IO) { db.activeChatId() }
            val cfg = withContext(Dispatchers.IO) { TelegramAppConfiguration.load(app) }
            val sources = withContext(Dispatchers.IO) { db.listStorageSources() }
            val folders = withContext(Dispatchers.IO) { db.listVirtualFolders(activeId, parentPath = null) }
            val resolvedDest = withContext(Dispatchers.IO) { resolveDestinationFolder(defaultFolder, cfg) }
            _reviewState.value = BatchUploadReviewState(
                visible = true,
                isPreparing = true,
                sourceKindLabel = if (uris.size == 1) "Single File" else "${uris.size} Files",
                targetChatId = activeId,
                destinationFolder = resolvedDest,
                storageSources = sources,
                availableFolders = folders,
                chunkSizeMb = cfg.chunkSizeMb
            )
            val prepared = withContext(Dispatchers.IO) {
                NexoraUploadStaging.prepareFromUris(app, db, activeId, uris)
            }
            _reviewState.update { st ->
                st.copy(
                    isPreparing = false,
                    items = prepared
                )
            }
        }
    }

    fun openReviewForFolder(treeUri: Uri, defaultFolder: String = "") {
        viewModelScope.launch {
            val activeId = withContext(Dispatchers.IO) { db.activeChatId() }
            val cfg = withContext(Dispatchers.IO) { TelegramAppConfiguration.load(app) }
            val sources = withContext(Dispatchers.IO) { db.listStorageSources() }
            val folders = withContext(Dispatchers.IO) { db.listVirtualFolders(activeId, parentPath = null) }
            val resolvedDest = withContext(Dispatchers.IO) { resolveDestinationFolder(defaultFolder, cfg) }
            _reviewState.value = BatchUploadReviewState(
                visible = true,
                isPreparing = true,
                sourceKindLabel = "SAF Folder Tree",
                targetChatId = activeId,
                destinationFolder = resolvedDest,
                storageSources = sources,
                availableFolders = folders,
                chunkSizeMb = cfg.chunkSizeMb
            )
            val prepared = withContext(Dispatchers.IO) {
                NexoraUploadStaging.prepareFromFolderTree(app, db, activeId, treeUri)
            }
            _reviewState.update { st ->
                st.copy(
                    isPreparing = false,
                    items = prepared
                )
            }
        }
    }

    fun setReviewTargetChat(chatId: Long) {
        viewModelScope.launch {
            val (folders, refreshedItems) = withContext(Dispatchers.IO) {
                val f = db.listVirtualFolders(chatId, parentPath = null)
                val updated = NexoraUploadStaging.refreshDuplicatesForTarget(db, chatId, _reviewState.value.items)
                f to updated
            }
            _reviewState.update {
                it.copy(
                    targetChatId = chatId,
                    availableFolders = folders,
                    items = refreshedItems
                )
            }
        }
    }

    fun setReviewDestinationFolder(folder: String) {
        _reviewState.update { it.copy(destinationFolder = folder) }
    }

    fun toggleReviewItem(itemId: String) {
        _reviewState.update { st ->
            st.copy(
                items = st.items.map { item ->
                    if (item.id == itemId && item.validationError == null) {
                        item.copy(selected = !item.selected)
                    } else item
                }
            )
        }
    }

    fun selectAllReviewItems() {
        _reviewState.update { st ->
            st.copy(items = st.items.map { it.copy(selected = it.validationError == null) })
        }
    }

    fun skipDuplicateReviewItems() {
        _reviewState.update { st ->
            st.copy(items = st.items.map { it.copy(selected = it.validationError == null && !it.hasDuplicate) })
        }
    }

    fun deselectAllReviewItems() {
        _reviewState.update { st ->
            st.copy(items = st.items.map { it.copy(selected = false) })
        }
    }

    fun removeReviewItem(itemId: String) {
        _reviewState.update { st ->
            st.copy(items = st.items.filterNot { it.id == itemId })
        }
    }

    fun dismissReview() {
        _reviewState.value = BatchUploadReviewState()
    }

    fun confirmAndStartBatchUpload(onQueued: (BatchStartResult) -> Unit) {
        val current = _reviewState.value
        if (current.isStarting || current.selectedCount == 0) return
        viewModelScope.launch {
            _reviewState.update { it.copy(isStarting = true) }
            val result = withContext(Dispatchers.IO) {
                if (db.activeChatId() != current.targetChatId) {
                    db.setActiveStorageSource(current.targetChatId)
                }
                NexoraTransferEngine.startBatchUpload(
                    context = app,
                    db = db,
                    targetChatId = current.targetChatId,
                    baseFolder = current.destinationFolder,
                    selectedItems = current.selectedItems
                )
            }
            _reviewState.value = BatchUploadReviewState()
            postNotice(
                buildString {
                    append("Queued ${result.queuedCount} upload(s)")
                    if (result.failedStagingCount > 0) append(" · ${result.failedStagingCount} staging error(s)")
                    if (result.skippedInvalidCount > 0) append(" · ${result.skippedInvalidCount} skipped")
                }
            )
            onQueued(result)
        }
    }

    // ------------------------------------------------------------------ Downloads & SAF Target

    fun requestDownload(files: List<IndexedFileRecord>, onNeedFolderPicker: () -> Unit) {
        if (files.isEmpty()) {
            postNotice("No files selected to download.")
            return
        }
        viewModelScope.launch {
            val savedTree = withContext(Dispatchers.IO) { NexoraSaf.savedDownloadTreeUri(db) }
            val writable = withContext(Dispatchers.IO) { NexoraSaf.canWrite(app, savedTree) }
            if (savedTree == null || !writable) {
                pendingDownloadFiles = files
                onNeedFolderPicker()
                return@launch
            }
            val queued = withContext(Dispatchers.IO) {
                NexoraTransferEngine.enqueueBatchDownloads(app, db, files, savedTree)
            }
            postNotice("Queued $queued download(s) to ${NexoraSaf.label(savedTree)}")
        }
    }

    fun onDownloadTreeSelected(treeUri: Uri) {
        viewModelScope.launch {
            val treeStr = treeUri.toString()
            withContext(Dispatchers.IO) {
                NexoraSaf.persistTreePermission(app, treeUri, writeAccess = true)
                NexoraSaf.saveDownloadTreeUri(db, treeStr)
            }
            val pending = pendingDownloadFiles
            pendingDownloadFiles = emptyList()
            if (pending.isNotEmpty()) {
                val queued = withContext(Dispatchers.IO) {
                    NexoraTransferEngine.enqueueBatchDownloads(app, db, pending, treeStr)
                }
                postNotice("Download folder set (${NexoraSaf.label(treeStr)}) · Queued $queued download(s)")
            } else {
                postNotice("SAF download target set: ${NexoraSaf.label(treeStr)}")
            }
            refreshCenter()
        }
    }

    fun setWifiOnly(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            NexoraTransferEngine.setWifiOnly(db, enabled)
            refreshCenter()
        }
    }

    // ------------------------------------------------------------------ Global & Per-Item Controls

    fun pauseTransfer(record: TransferRecord) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = NexoraTransferControl.pause(app, db, record)
            if (!ok) postNotice("Unable to pause '${record.fileName}'.")
        }
    }

    fun resumeTransfer(record: TransferRecord) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = NexoraTransferControl.resume(app, db, record)
            if (!ok) postNotice("Unable to resume '${record.fileName}'.")
        }
    }

    fun cancelTransfer(record: TransferRecord) {
        viewModelScope.launch(Dispatchers.IO) {
            NexoraTransferControl.cancel(app, db, record)
        }
    }

    fun retryTransfer(record: TransferRecord) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = NexoraTransferControl.retry(app, db, record)
            postNotice(if (ok) "Retrying '${record.fileName}'" else "Retry data unavailable for '${record.fileName}'")
        }
    }

    fun deleteTransfer(record: TransferRecord) {
        viewModelScope.launch(Dispatchers.IO) {
            NexoraTransferEngine.removeSpec(app, record.id)
            db.deleteTransfer(record.id)
        }
    }

    fun pauseAll() {
        viewModelScope.launch(Dispatchers.IO) {
            val count = NexoraTransferControl.pauseAll(app, db, _centerState.value.allTransfers)
            postNotice(if (count > 0) "Paused $count transfer(s)" else "No active resumable transfers to pause")
        }
    }

    fun resumeAll() {
        viewModelScope.launch(Dispatchers.IO) {
            val count = NexoraTransferControl.resumeAll(app, db, _centerState.value.allTransfers)
            postNotice(if (count > 0) "Resumed $count transfer(s)" else "No paused transfers to resume")
        }
    }

    fun cancelAll() {
        viewModelScope.launch(Dispatchers.IO) {
            val count = NexoraTransferControl.cancelAll(app, db, _centerState.value.allTransfers)
            postNotice(if (count > 0) "Cancelled $count transfer(s)" else "No active or paused transfers to cancel")
        }
    }

    fun retryAllFailed() {
        viewModelScope.launch(Dispatchers.IO) {
            val count = NexoraTransferControl.retryFailed(app, db, _centerState.value.allTransfers)
            postNotice(if (count > 0) "Retrying $count failed transfer(s)" else "No retryable failed transfers")
        }
    }

    fun clearCompleted() {
        viewModelScope.launch(Dispatchers.IO) {
            val removed = db.clearFinishedTransfers(db.activeChatId())
            postNotice("Cleared $removed finished transfer(s)")
        }
    }

    fun postNotice(message: String) {
        _centerState.update { it.copy(noticeMessage = message) }
    }

    fun clearNotice() {
        _centerState.update { it.copy(noticeMessage = null) }
    }

    private fun buildCounts(list: List<TransferRecord>): Map<TransferCenterTab, Int> {
        val map = linkedMapOf<TransferCenterTab, Int>()
        TransferCenterTab.entries.forEach { tab ->
            map[tab] = filterTransfers(list, tab).size
        }
        return map
    }

    private fun filterTransfers(list: List<TransferRecord>, tab: TransferCenterTab): List<TransferRecord> =
        when (tab) {
            TransferCenterTab.ALL -> list
            TransferCenterTab.UPLOADING -> list.filter {
                it.direction == "UPLOAD" && (it.status == TransferStatus.QUEUED || it.status == TransferStatus.RUNNING)
            }
            TransferCenterTab.DOWNLOADING -> list.filter {
                it.direction == "DOWNLOAD" && (it.status == TransferStatus.QUEUED || it.status == TransferStatus.RUNNING)
            }
            TransferCenterTab.PAUSED -> list.filter { it.status == TransferStatus.PAUSED }
            TransferCenterTab.COMPLETED -> list.filter { it.status == TransferStatus.COMPLETED }
            TransferCenterTab.FAILED -> list.filter { it.status == TransferStatus.FAILED }
            TransferCenterTab.CANCELLED -> list.filter { it.status == TransferStatus.CANCELLED }
        }
}
