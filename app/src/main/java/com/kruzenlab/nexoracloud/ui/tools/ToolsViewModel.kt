package com.kruzenlab.nexoracloud.ui.tools

import android.app.Application
import android.net.Uri
import android.text.format.Formatter
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kruzenlab.nexoracloud.data.backup.NexoraBackup
import com.kruzenlab.nexoracloud.data.backup.NexoraBackupSummary
import com.kruzenlab.nexoracloud.data.cache.CacheOverviewStats
import com.kruzenlab.nexoracloud.data.cache.IntegrityScanReport
import com.kruzenlab.nexoracloud.data.cache.NexoraCacheManager
import com.kruzenlab.nexoracloud.data.local.DriveSortField
import com.kruzenlab.nexoracloud.data.local.DuplicateGroup
import com.kruzenlab.nexoracloud.data.local.GlobalStorageAnalysis
import com.kruzenlab.nexoracloud.data.local.IndexedFileRecord
import com.kruzenlab.nexoracloud.data.local.LabelRecord
import com.kruzenlab.nexoracloud.data.local.LocalFileDatabase
import com.kruzenlab.nexoracloud.data.local.LocalSearchCriteria
import com.kruzenlab.nexoracloud.data.local.StorageSourceRecord
import com.kruzenlab.nexoracloud.tdlib.TdCloud
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

enum class NexoraToolTab(val label: String) {
    SEARCH("Search"),
    ANALYZER("Analyzer"),
    DUPLICATES("Duplicates"),
    BACKUP("Backup"),
    INTEGRITY_CACHE("Integrity & Cache")
}

enum class SearchDatePreset(val label: String) {
    ANY("Any Time"),
    TODAY("Today"),
    YESTERDAY("Yesterday"),
    LAST_7_DAYS("Last 7 Days"),
    LAST_30_DAYS("Last 30 Days"),
    CUSTOM("Custom Range")
}

data class PendingBackupImport(
    val uri: Uri,
    val bytes: ByteArray,
    val decryptedPayload: JSONObject? = null,
    val summary: NexoraBackupSummary? = null,
    val decryptError: String? = null
)

data class ToolsUiState(
    val selectedTool: NexoraToolTab = NexoraToolTab.SEARCH,
    val activeChatId: Long = 0L,
    val sources: List<StorageSourceRecord> = emptyList(),
    val allLabels: List<LabelRecord> = emptyList(),
    // 1. Advanced Local Search
    val searchQuery: String = "",
    val searchExtension: String = "",
    val searchMime: String = "",
    val searchMinMb: String = "",
    val searchMaxMb: String = "",
    val searchDatePreset: SearchDatePreset = SearchDatePreset.ANY,
    val searchCustomFromDate: String = "",
    val searchCustomToDate: String = "",
    val searchChatIdFilter: Long? = null, // null = All sources
    val searchFolderPath: String = "",
    val searchFavoritesOnly: Boolean = false,
    val searchSelectedLabelName: String = "",
    val searchDuplicatesOnly: Boolean = false,
    val searchIncludeTrashed: Boolean = false,
    val searchSortBy: DriveSortField = DriveSortField.DATE,
    val searchAscending: Boolean = false,
    val searchResults: List<IndexedFileRecord> = emptyList(),
    val searchBusy: Boolean = false,
    // 2. Storage Analyzer
    val analysis: GlobalStorageAnalysis? = null,
    val analyzerBusy: Boolean = false,
    // 3. Duplicate Manager
    val duplicateAllSources: Boolean = false,
    val duplicateGroups: List<DuplicateGroup> = emptyList(),
    val duplicateBusy: Boolean = false,
    // 4. Encrypted Backup Manager
    val backupBusy: Boolean = false,
    val lastBackupSummary: NexoraBackupSummary? = null,
    val pendingImport: PendingBackupImport? = null,
    // 5. Integrity Checker & Cache Manager
    val integrityAllSources: Boolean = false,
    val integrityBusy: Boolean = false,
    val integrityReport: IntegrityScanReport? = null,
    val cacheStats: CacheOverviewStats? = null,
    val cacheBusy: Boolean = false,
    // Feedback
    val noticeMessage: String? = null
)

class ToolsViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val db = LocalFileDatabase.get(application)
    private val tdCloud = TdCloud.get(application)

    private val _uiState = MutableStateFlow(ToolsUiState())
    val uiState: StateFlow<ToolsUiState> = _uiState.asStateFlow()

    @Volatile
    private var pendingExportPassphrase: String? = null

    init {
        viewModelScope.launch {
            db.mutationTick.collectLatest {
                refreshBaseAndActiveTool()
            }
        }
    }

    fun selectTool(tab: NexoraToolTab) {
        _uiState.update { it.copy(selectedTool = tab) }
        refreshBaseAndActiveTool()
    }

    fun refreshBaseAndActiveTool() {
        viewModelScope.launch {
            val activeId = withContext(Dispatchers.IO) { db.activeChatId() }
            val sources = withContext(Dispatchers.IO) { db.listStorageSources() }
            val labels = withContext(Dispatchers.IO) { db.listAllLabels() }
            val cache = withContext(Dispatchers.IO) { NexoraCacheManager.inspectCaches(appContext) }
            _uiState.update {
                it.copy(
                    activeChatId = activeId,
                    sources = sources,
                    allLabels = labels,
                    cacheStats = cache
                )
            }
            when (_uiState.value.selectedTool) {
                NexoraToolTab.SEARCH -> runSearch()
                NexoraToolTab.ANALYZER -> refreshStorageAnalysis()
                NexoraToolTab.DUPLICATES -> refreshDuplicates()
                NexoraToolTab.BACKUP -> Unit
                NexoraToolTab.INTEGRITY_CACHE -> refreshCachesOnly()
            }
        }
    }

    // ------------------------------------------------------------------ 1. Advanced Local Search

    fun updateSearchQuery(v: String) { _uiState.update { it.copy(searchQuery = v) }; runSearch() }
    fun updateSearchExtension(v: String) { _uiState.update { it.copy(searchExtension = v) }; runSearch() }
    fun updateSearchMime(v: String) { _uiState.update { it.copy(searchMime = v) }; runSearch() }
    fun updateSearchMinMb(v: String) { _uiState.update { it.copy(searchMinMb = v) }; runSearch() }
    fun updateSearchMaxMb(v: String) { _uiState.update { it.copy(searchMaxMb = v) }; runSearch() }
    fun updateSearchDatePreset(p: SearchDatePreset) { _uiState.update { it.copy(searchDatePreset = p) }; runSearch() }
    fun updateSearchCustomDates(from: String, to: String) {
        _uiState.update { it.copy(searchCustomFromDate = from, searchCustomToDate = to) }
        runSearch()
    }
    fun updateSearchSourceFilter(chatId: Long?) { _uiState.update { it.copy(searchChatIdFilter = chatId) }; runSearch() }
    fun updateSearchFolder(path: String) { _uiState.update { it.copy(searchFolderPath = path) }; runSearch() }
    fun toggleSearchFavoritesOnly() { _uiState.update { it.copy(searchFavoritesOnly = !it.searchFavoritesOnly) }; runSearch() }
    fun updateSearchLabelName(name: String) { _uiState.update { it.copy(searchSelectedLabelName = name) }; runSearch() }
    fun toggleSearchDuplicatesOnly() { _uiState.update { it.copy(searchDuplicatesOnly = !it.searchDuplicatesOnly) }; runSearch() }
    fun toggleSearchIncludeTrashed() { _uiState.update { it.copy(searchIncludeTrashed = !it.searchIncludeTrashed) }; runSearch() }
    fun updateSearchSort(field: DriveSortField, ascending: Boolean) {
        _uiState.update { it.copy(searchSortBy = field, searchAscending = ascending) }
        runSearch()
    }

    fun resetSearchFilters() {
        _uiState.update {
            it.copy(
                searchQuery = "",
                searchExtension = "",
                searchMime = "",
                searchMinMb = "",
                searchMaxMb = "",
                searchDatePreset = SearchDatePreset.ANY,
                searchCustomFromDate = "",
                searchCustomToDate = "",
                searchChatIdFilter = null,
                searchFolderPath = "",
                searchFavoritesOnly = false,
                searchSelectedLabelName = "",
                searchDuplicatesOnly = false,
                searchIncludeTrashed = false
            )
        }
        runSearch()
    }

    fun runSearch() {
        viewModelScope.launch {
            _uiState.update { it.copy(searchBusy = true) }
            val s = _uiState.value
            val (fromMs, toMs) = resolveJakartaDateRange(s.searchDatePreset, s.searchCustomFromDate, s.searchCustomToDate)
            val minBytes = s.searchMinMb.trim().toDoubleOrNull()?.let { (it * 1024.0 * 1024.0).toLong() }
            val maxBytes = s.searchMaxMb.trim().toDoubleOrNull()?.let { (it * 1024.0 * 1024.0).toLong() }

            val criteria = LocalSearchCriteria(
                query = s.searchQuery,
                extension = s.searchExtension,
                mimeFilter = s.searchMime,
                minSizeBytes = minBytes,
                maxSizeBytes = maxBytes,
                dateFromMs = fromMs,
                dateToMs = toMs,
                chatIdFilter = s.searchChatIdFilter,
                folderPathFilter = s.searchFolderPath,
                favoritesOnly = s.searchFavoritesOnly,
                labelName = s.searchSelectedLabelName,
                duplicatesOnly = s.searchDuplicatesOnly,
                includeTrashed = s.searchIncludeTrashed,
                sortBy = s.searchSortBy,
                ascending = s.searchAscending,
                limit = 500
            )
            val results = withContext(Dispatchers.IO) { db.searchIndexedFiles(criteria) }
            _uiState.update { it.copy(searchResults = results, searchBusy = false) }
        }
    }

    // ------------------------------------------------------------------ 2. Storage Analyzer

    fun refreshStorageAnalysis() {
        viewModelScope.launch {
            _uiState.update { it.copy(analyzerBusy = true) }
            val analysis = withContext(Dispatchers.IO) { db.getGlobalStorageAnalysis(largestLimit = 20) }
            _uiState.update { it.copy(analysis = analysis, analyzerBusy = false) }
        }
    }

    // ------------------------------------------------------------------ 3. Duplicate Manager

    fun toggleDuplicateScopeAllSources(allSources: Boolean) {
        _uiState.update { it.copy(duplicateAllSources = allSources) }
        refreshDuplicates()
    }

    fun refreshDuplicates() {
        viewModelScope.launch {
            _uiState.update { it.copy(duplicateBusy = true) }
            val s = _uiState.value
            val scopeChat = if (s.duplicateAllSources) null else s.activeChatId
            val groups = withContext(Dispatchers.IO) { db.listDuplicateGroups(chatIdFilter = scopeChat) }
            _uiState.update { it.copy(duplicateGroups = groups, duplicateBusy = false) }
        }
    }

    fun removeLocalDuplicateIndex(fileIds: List<Long>) {
        if (fileIds.isEmpty()) return
        viewModelScope.launch {
            val activeId = _uiState.value.activeChatId
            val removed = withContext(Dispatchers.IO) {
                db.removeDuplicateIndexReferences(fileIds, activeId)
            }
            _uiState.update {
                it.copy(noticeMessage = "Removed $removed local index reference(s). Telegram messages untouched.")
            }
            refreshDuplicates()
        }
    }

    /**
     * Only invoked after explicit user confirmation inside the Duplicate Manager confirmation modal.
     */
    fun deleteDuplicatesFromIndexAndTelegram(files: List<IndexedFileRecord>) {
        if (files.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(duplicateBusy = true) }
            var tgSucceededChats = 0
            var tgFailedChats = 0
            val byChat = files.groupBy { it.chatId }
            withContext(Dispatchers.IO) {
                byChat.forEach { (chatId, list) ->
                    val msgIds = list.mapNotNull { it.tdMessageId.takeIf { id -> id != 0L } }.toLongArray()
                    if (msgIds.isNotEmpty()) {
                        val res = tdCloud.deleteTelegramMessages(chatId, msgIds)
                        if (res.isSuccess) tgSucceededChats++ else tgFailedChats++
                    }
                }
                db.removeDuplicateIndexReferences(files.map { it.id }, _uiState.value.activeChatId)
            }
            val msg = if (tgFailedChats == 0) {
                "Removed ${files.size} index entry(s) and requested TDLib deletion."
            } else {
                "Removed ${files.size} local index entry(s); TDLib deletion unavailable/failed on $tgFailedChats source(s)."
            }
            _uiState.update { it.copy(duplicateBusy = false, noticeMessage = msg) }
            refreshDuplicates()
        }
    }

    // ------------------------------------------------------------------ 4. Encrypted Backup Manager

    fun prepareExportPassphrase(passphrase: String) {
        pendingExportPassphrase = passphrase
    }

    fun exportBackupToUri(destUri: Uri) {
        val pass = pendingExportPassphrase
        pendingExportPassphrase = null
        if (pass.isNullOrBlank()) {
            _uiState.update { it.copy(noticeMessage = "Backup passphrase is missing.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(backupBusy = true) }
            val result = withContext(Dispatchers.IO) {
                runCatching { NexoraBackup.exportToUri(appContext, destUri, pass) }
            }
            result.onSuccess { summary ->
                _uiState.update {
                    it.copy(
                        backupBusy = false,
                        lastBackupSummary = summary,
                        noticeMessage = "Encrypted .nexora backup exported (${summary.filesCount} files, auth secrets excluded)."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(backupBusy = false, noticeMessage = err.message ?: "Backup export failed.")
                }
            }
        }
    }

    fun loadBackupFileForImport(sourceUri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(backupBusy = true) }
            val readResult = withContext(Dispatchers.IO) {
                runCatching { NexoraBackup.readBytesFromUri(appContext, sourceUri) }
            }
            readResult.onSuccess { bytes ->
                _uiState.update {
                    it.copy(
                        backupBusy = false,
                        pendingImport = PendingBackupImport(uri = sourceUri, bytes = bytes)
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(backupBusy = false, noticeMessage = err.message ?: "Unable to read backup file.")
                }
            }
        }
    }

    fun decryptPendingBackup(passphrase: String) {
        val pending = _uiState.value.pendingImport ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(backupBusy = true) }
            val res = withContext(Dispatchers.IO) {
                runCatching { NexoraBackup.inspectAndDecrypt(pending.bytes, passphrase) }
            }
            res.onSuccess { (payload, summary) ->
                _uiState.update {
                    it.copy(
                        backupBusy = false,
                        pendingImport = pending.copy(
                            decryptedPayload = payload,
                            summary = summary,
                            decryptError = null
                        )
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        backupBusy = false,
                        pendingImport = pending.copy(decryptError = err.message ?: "Decryption failed.")
                    )
                }
            }
        }
    }

    fun confirmRestorePendingBackup() {
        val payload = _uiState.value.pendingImport?.decryptedPayload ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(backupBusy = true) }
            val res = withContext(Dispatchers.IO) {
                runCatching { NexoraBackup.restoreFromPayload(appContext, payload) }
            }
            res.onSuccess { restored ->
                _uiState.update {
                    it.copy(
                        backupBusy = false,
                        pendingImport = null,
                        lastBackupSummary = restored.summary,
                        noticeMessage = "Restored ${restored.counts.filesRestored} files, ${restored.counts.foldersRestored} folders, ${restored.counts.sourcesRestored} sources."
                    )
                }
                refreshBaseAndActiveTool()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(backupBusy = false, noticeMessage = err.message ?: "Restore failed.")
                }
            }
        }
    }

    fun dismissPendingImport() {
        _uiState.update { it.copy(pendingImport = null) }
    }

    // ------------------------------------------------------------------ 5. Integrity Checker & Cache Manager

    fun toggleIntegrityAllSources(allSources: Boolean) {
        _uiState.update { it.copy(integrityAllSources = allSources) }
    }

    fun runIntegrityScan() {
        viewModelScope.launch {
            _uiState.update { it.copy(integrityBusy = true) }
            val s = _uiState.value
            val scopeChat = if (s.integrityAllSources) null else s.activeChatId
            val report = withContext(Dispatchers.IO) {
                NexoraCacheManager.runIntegrityScan(appContext, db, scopeChat)
            }
            _uiState.update {
                it.copy(
                    integrityBusy = false,
                    integrityReport = report,
                    noticeMessage = "Integrity scan finished: ${report.verifiedCount} verified, ${report.mismatchCount} mismatch(es)."
                )
            }
        }
    }

    fun refreshCachesOnly() {
        viewModelScope.launch {
            val stats = withContext(Dispatchers.IO) { NexoraCacheManager.inspectCaches(appContext) }
            _uiState.update { it.copy(cacheStats = stats) }
        }
    }

    fun clearCacheBucket(bucketId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(cacheBusy = true) }
            val clearedBytes = withContext(Dispatchers.IO) {
                when (bucketId) {
                    "thumbnails" -> NexoraCacheManager.clearThumbnailCache(appContext)
                    "previews" -> NexoraCacheManager.clearPreviewCache(appContext)
                    "transfers" -> NexoraCacheManager.clearTempTransferCache(appContext)
                    else -> NexoraCacheManager.clearAllCaches(appContext)
                }
            }
            val updated = withContext(Dispatchers.IO) { NexoraCacheManager.inspectCaches(appContext) }
            val human = Formatter.formatShortFileSize(appContext, clearedBytes)
            _uiState.update {
                it.copy(
                    cacheBusy = false,
                    cacheStats = updated,
                    noticeMessage = "Cleared $human from ${if (bucketId == "all") "all caches" else bucketId}."
                )
            }
        }
    }

    fun clearNotice() {
        _uiState.update { it.copy(noticeMessage = null) }
    }

    private fun resolveJakartaDateRange(
        preset: SearchDatePreset,
        customFrom: String,
        customTo: String
    ): Pair<Long?, Long?> {
        val tz = TimeZone.getTimeZone("Asia/Jakarta")
        fun startOfDay(cal: Calendar): Long {
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            return cal.timeInMillis
        }
        fun endOfDay(cal: Calendar): Long {
            cal.set(Calendar.HOUR_OF_DAY, 23)
            cal.set(Calendar.MINUTE, 59)
            cal.set(Calendar.SECOND, 59)
            cal.set(Calendar.MILLISECOND, 999)
            return cal.timeInMillis
        }
        val nowCal = Calendar.getInstance(tz)
        return when (preset) {
            SearchDatePreset.ANY -> null to null
            SearchDatePreset.TODAY -> startOfDay(nowCal) to endOfDay(Calendar.getInstance(tz))
            SearchDatePreset.YESTERDAY -> {
                val y = Calendar.getInstance(tz).apply { add(Calendar.DAY_OF_YEAR, -1) }
                startOfDay(y) to endOfDay(Calendar.getInstance(tz).apply { add(Calendar.DAY_OF_YEAR, -1) })
            }
            SearchDatePreset.LAST_7_DAYS -> {
                val s = Calendar.getInstance(tz).apply { add(Calendar.DAY_OF_YEAR, -6) }
                startOfDay(s) to endOfDay(Calendar.getInstance(tz))
            }
            SearchDatePreset.LAST_30_DAYS -> {
                val s = Calendar.getInstance(tz).apply { add(Calendar.DAY_OF_YEAR, -29) }
                startOfDay(s) to endOfDay(Calendar.getInstance(tz))
            }
            SearchDatePreset.CUSTOM -> {
                val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                    timeZone = tz
                    isLenient = false
                }
                val fromMs = customFrom.trim().takeIf { it.isNotEmpty() }?.let { txt ->
                    runCatching { parser.parse(txt)?.time }.getOrNull()
                }
                val toMs = customTo.trim().takeIf { it.isNotEmpty() }?.let { txt ->
                    runCatching { parser.parse(txt)?.time?.let { it + 86_399_999L } }.getOrNull()
                }
                fromMs to toMs
            }
        }
    }
}
