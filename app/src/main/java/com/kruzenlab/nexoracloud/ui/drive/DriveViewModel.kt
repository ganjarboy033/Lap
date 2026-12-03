package com.kruzenlab.nexoracloud.ui.drive

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kruzenlab.nexoracloud.core.AppLog
import com.kruzenlab.nexoracloud.data.local.DriveCategoryFilter
import com.kruzenlab.nexoracloud.data.local.DriveSortField
import com.kruzenlab.nexoracloud.data.local.IndexedFileRecord
import com.kruzenlab.nexoracloud.data.local.LabelRecord
import com.kruzenlab.nexoracloud.data.local.LocalFileDatabase
import com.kruzenlab.nexoracloud.data.local.StorageSourceRecord
import com.kruzenlab.nexoracloud.data.local.VirtualFolderRecord
import com.kruzenlab.nexoracloud.tdlib.TdClient
import com.kruzenlab.nexoracloud.tdlib.TdCloud
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DriveUiState(
    val activeChatId: Long = LocalFileDatabase.CHAT_ID_SAVED_MESSAGES,
    val activeSource: StorageSourceRecord? = null,
    val storageSources: List<StorageSourceRecord> = emptyList(),
    val selectedCategory: DriveCategoryFilter = DriveCategoryFilter.ALL,
    val currentFolderPath: String = "",
    val searchQuery: String = "",
    val sortBy: DriveSortField = DriveSortField.DATE,
    val ascending: Boolean = false,
    val selectedLabelId: Long? = null,
    val labels: List<LabelRecord> = emptyList(),
    val fileLabelsMap: Map<Long, List<LabelRecord>> = emptyMap(),
    val allChatFolders: List<VirtualFolderRecord> = emptyList(),
    val currentFolders: List<VirtualFolderRecord> = emptyList(),
    val files: List<IndexedFileRecord> = emptyList(),
    val selectionMode: Boolean = false,
    val selectedFileIds: Set<Long> = emptySet(),
    val isBusy: Boolean = false,
    val noticeMessage: String? = null
)

class DriveViewModel(application: Application) : AndroidViewModel(application) {

    private val db = LocalFileDatabase.get(application)
    private val tdCloud = TdCloud.get(application)

    private val _uiState = MutableStateFlow(DriveUiState())
    val uiState: StateFlow<DriveUiState> = _uiState.asStateFlow()

    init {
        val (defaultField, defaultAsc) = readSortDefaults()
        _uiState.update { it.copy(sortBy = defaultField, ascending = defaultAsc) }
        viewModelScope.launch {
            db.mutationTick.collect {
                refresh()
            }
        }
    }

    private fun readSortDefaults(): Pair<DriveSortField, Boolean> {
        val fieldName = db.getSetting(LocalFileDatabase.SETTING_DEFAULT_SORT_FIELD, DriveSortField.DATE.name)
        val field = DriveSortField.entries.firstOrNull { it.name == fieldName } ?: DriveSortField.DATE
        val asc = db.getSetting(LocalFileDatabase.SETTING_DEFAULT_SORT_ASC, "false") == "true"
        return field to asc
    }

    fun reloadPreferences() {
        val (field, asc) = readSortDefaults()
        _uiState.update { it.copy(sortBy = field, ascending = asc) }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val prev = _uiState.value
            val loaded = withContext(Dispatchers.IO) {
                val activeId = db.activeChatId()
                val sources = db.listStorageSources()
                val activeSrc = sources.firstOrNull { it.chatId == activeId } ?: sources.firstOrNull()
                val folderToUse = if (prev.activeChatId != activeId) "" else prev.currentFolderPath
                val selectedLabel = if (prev.activeChatId != activeId) null else prev.selectedLabelId

                val allFolders = db.listVirtualFolders(activeId, parentPath = null)
                val visibleFolders = if (
                    prev.selectedCategory == DriveCategoryFilter.ALL &&
                    prev.searchQuery.isBlank()
                ) {
                    db.listVirtualFolders(activeId, parentPath = folderToUse)
                } else {
                    emptyList()
                }
                val files = db.listFilesByDriveQuery(
                    chatId = activeId,
                    categoryFilter = prev.selectedCategory,
                    folderPath = folderToUse,
                    searchQuery = prev.searchQuery,
                    labelId = selectedLabel,
                    sortBy = prev.sortBy,
                    ascending = prev.ascending
                )
                val labels = db.listLabels(activeId)
                val labelMap = db.getFileLabelsMap(activeId)

                prev.copy(
                    activeChatId = activeId,
                    activeSource = activeSrc,
                    storageSources = sources,
                    currentFolderPath = folderToUse,
                    selectedLabelId = selectedLabel,
                    allChatFolders = allFolders,
                    currentFolders = visibleFolders,
                    files = files,
                    labels = labels,
                    fileLabelsMap = labelMap,
                    selectedFileIds = if (prev.activeChatId != activeId) {
                        emptySet()
                    } else {
                        prev.selectedFileIds.intersect(files.map { it.id }.toSet())
                    },
                    selectionMode = if (prev.activeChatId != activeId) false else prev.selectionMode
                )
            }
            _uiState.value = loaded
        }
    }

    fun selectCategory(category: DriveCategoryFilter) {
        _uiState.update {
            it.copy(
                selectedCategory = category,
                selectedFileIds = emptySet(),
                selectionMode = false
            )
        }
        refresh()
    }

    fun openFolder(folderPath: String) {
        val clean = LocalFileDatabase.normalizeFolderPath(folderPath)
        _uiState.update {
            it.copy(
                selectedCategory = DriveCategoryFilter.ALL,
                currentFolderPath = clean,
                selectedFileIds = emptySet(),
                selectionMode = false
            )
        }
        refresh()
    }

    fun navigateUp() {
        val cur = _uiState.value.currentFolderPath
        if (cur.isNotEmpty()) {
            val parent = cur.substringBeforeLast('/', "")
            openFolder(parent)
        }
    }

    fun updateSearch(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        refresh()
    }

    fun setSort(field: DriveSortField, ascending: Boolean) {
        _uiState.update { it.copy(sortBy = field, ascending = ascending) }
        refresh()
    }

    fun selectLabelFilter(labelId: Long?) {
        _uiState.update { it.copy(selectedLabelId = labelId) }
        refresh()
    }

    fun toggleSelectionMode() {
        _uiState.update {
            val next = !it.selectionMode
            it.copy(
                selectionMode = next,
                selectedFileIds = if (next) it.selectedFileIds else emptySet()
            )
        }
    }

    fun toggleFileSelection(fileId: Long) {
        _uiState.update { st ->
            val updated = if (fileId in st.selectedFileIds) {
                st.selectedFileIds - fileId
            } else {
                st.selectedFileIds + fileId
            }
            st.copy(
                selectionMode = updated.isNotEmpty() || st.selectionMode,
                selectedFileIds = updated
            )
        }
    }

    fun selectAllVisible() {
        _uiState.update { st ->
            st.copy(
                selectionMode = true,
                selectedFileIds = st.files.map { it.id }.toSet()
            )
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectionMode = false, selectedFileIds = emptySet()) }
    }

    fun createFolder(rawInput: String) {
        viewModelScope.launch {
            val trimmed = rawInput.trim()
            if (trimmed.isEmpty()) return@launch
            val state = _uiState.value
            val fullPath = if (trimmed.startsWith("/") || state.currentFolderPath.isEmpty()) {
                LocalFileDatabase.normalizeFolderPath(trimmed)
            } else {
                LocalFileDatabase.normalizeFolderPath("${state.currentFolderPath}/$trimmed")
            }
            if (fullPath.isEmpty()) {
                postNotice("Enter a valid folder name.")
                return@launch
            }
            val created = withContext(Dispatchers.IO) {
                db.createVirtualFolder(state.activeChatId, fullPath)
            }
            postNotice("Created folder /$created")
        }
    }

    fun renameFile(fileId: Long, newName: String) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { db.renameFileRecord(fileId, newName) }
            }.onSuccess { ok ->
                if (ok) postNotice("Renamed file to $newName") else postNotice("File not found.")
            }.onFailure { err ->
                postNotice(err.message ?: "Rename failed.")
            }
        }
    }

    fun renameFolder(oldPath: String, newNameOrPath: String) {
        viewModelScope.launch {
            val state = _uiState.value
            runCatching {
                withContext(Dispatchers.IO) {
                    db.renameVirtualFolder(state.activeChatId, oldPath, newNameOrPath)
                }
            }.onSuccess { updatedCount ->
                val oldNormalized = LocalFileDatabase.normalizeFolderPath(oldPath)
                if (state.currentFolderPath == oldNormalized || state.currentFolderPath.startsWith("$oldNormalized/")) {
                    _uiState.update { it.copy(currentFolderPath = "") }
                }
                postNotice("Folder updated ($updatedCount file(s) relocated).")
            }.onFailure { err ->
                postNotice(err.message ?: "Folder rename failed.")
            }
        }
    }

    fun moveFilesToFolder(fileIds: List<Long>, targetFolder: String) {
        if (fileIds.isEmpty()) return
        viewModelScope.launch {
            val chatId = _uiState.value.activeChatId
            val clean = LocalFileDatabase.normalizeFolderPath(targetFolder)
            val count = withContext(Dispatchers.IO) {
                db.moveFilesToFolder(chatId, fileIds, clean)
            }
            clearSelection()
            postNotice("Moved $count file(s) to /${clean.ifEmpty { "Root" }}")
        }
    }

    fun moveFolder(oldPath: String, targetParent: String) {
        viewModelScope.launch {
            val chatId = _uiState.value.activeChatId
            runCatching {
                withContext(Dispatchers.IO) {
                    db.moveVirtualFolder(chatId, oldPath, targetParent)
                }
            }.onSuccess { movedFiles ->
                clearSelection()
                postNotice("Moved folder (${movedFiles} file(s) updated).")
            }.onFailure { err ->
                postNotice(err.message ?: "Failed to move folder.")
            }
        }
    }

    fun copyFilesToSource(
        fileIds: List<Long>,
        targetChatId: Long,
        targetFolder: String,
        forwardOnTelegram: Boolean
    ) {
        if (fileIds.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val state = _uiState.value
            val sourceChatId = state.activeChatId
            val result = withContext(Dispatchers.IO) {
                val copied = db.copyFilesBetweenSources(fileIds, targetChatId, targetFolder)
                var forwardedMsg = ""
                if (forwardOnTelegram && TdClient.isReady && tdCloud.isNativeTdLibLinked() && sourceChatId != targetChatId) {
                    val msgIds = fileIds.mapNotNull { id -> db.getFileById(id)?.tdMessageId?.takeIf { it != 0L } }.toLongArray()
                    if (msgIds.isNotEmpty()) {
                        tdCloud.forwardMessagesBetweenChats(sourceChatId, targetChatId, msgIds)
                            .onSuccess { count -> forwardedMsg = " · forwarded $count Telegram message(s)" }
                            .onFailure { err -> AppLog.warn("TDLib forward skipped: ${err.message}") }
                    }
                }
                copied to forwardedMsg
            }
            _uiState.update { it.copy(isBusy = false) }
            clearSelection()
            val targetTitle = state.storageSources.firstOrNull { it.chatId == targetChatId }?.title ?: "chat $targetChatId"
            postNotice("Copied ${result.first} file(s) to $targetTitle${result.second}")
        }
    }

    fun copyFolderToSource(folderPath: String, targetChatId: Long, targetParent: String) {
        viewModelScope.launch {
            val state = _uiState.value
            val copied = withContext(Dispatchers.IO) {
                db.copyVirtualFolderToSource(state.activeChatId, folderPath, targetChatId, targetParent)
            }
            val targetTitle = state.storageSources.firstOrNull { it.chatId == targetChatId }?.title ?: "chat $targetChatId"
            postNotice("Copied folder ($copied file(s)) to $targetTitle")
        }
    }

    fun moveFileToTrash(fileId: Long) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { db.moveToTrash(fileId) }
            postNotice("Moved to Trash")
        }
    }

    fun moveFolderToTrash(folderPath: String) {
        viewModelScope.launch {
            val chatId = _uiState.value.activeChatId
            val count = withContext(Dispatchers.IO) { db.moveFolderToTrash(chatId, folderPath) }
            postNotice("Moved folder and $count file(s) to Trash")
        }
    }

    fun trashSelected() {
        val ids = _uiState.value.selectedFileIds.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val count = withContext(Dispatchers.IO) { db.moveFilesToTrash(ids) }
            clearSelection()
            postNotice("Moved $count file(s) to Trash")
        }
    }

    fun restoreFile(fileId: Long) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { db.restoreFromTrash(fileId) }
            postNotice("Restored from Trash")
        }
    }

    fun restoreSelected() {
        val ids = _uiState.value.selectedFileIds.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val count = withContext(Dispatchers.IO) { db.restoreFilesFromTrash(ids) }
            clearSelection()
            postNotice("Restored $count file(s)")
        }
    }

    fun deleteFilesPermanently(fileIds: List<Long>, alsoDeleteOnTelegram: Boolean) {
        if (fileIds.isEmpty()) return
        viewModelScope.launch {
            val chatId = _uiState.value.activeChatId
            val result = withContext(Dispatchers.IO) {
                var tgDeleted = false
                if (alsoDeleteOnTelegram && TdClient.isReady && tdCloud.isNativeTdLibLinked()) {
                    val msgIds = fileIds.mapNotNull { id -> db.getFileById(id)?.tdMessageId?.takeIf { it != 0L } }.toLongArray()
                    if (msgIds.isNotEmpty()) {
                        tgDeleted = tdCloud.deleteTelegramMessages(chatId, msgIds).isSuccess
                    }
                }
                val deleted = db.deleteFilesPermanently(fileIds)
                deleted to tgDeleted
            }
            clearSelection()
            val suffix = if (result.second) " (including Telegram messages)" else ""
            postNotice("Permanently deleted ${result.first} file(s)$suffix")
        }
    }

    fun emptyTrash(alsoDeleteOnTelegram: Boolean) {
        viewModelScope.launch {
            val chatId = _uiState.value.activeChatId
            val deleted = withContext(Dispatchers.IO) {
                if (alsoDeleteOnTelegram && TdClient.isReady && tdCloud.isNativeTdLibLinked()) {
                    val msgIds = db.listTrash(chatId).mapNotNull { it.tdMessageId.takeIf { id -> id != 0L } }.toLongArray()
                    if (msgIds.isNotEmpty()) {
                        tdCloud.deleteTelegramMessages(chatId, msgIds)
                    }
                }
                db.purgeTrash(chatId)
            }
            clearSelection()
            postNotice("Purged $deleted item(s) from Trash")
        }
    }

    fun toggleFavorite(fileId: Long) {
        viewModelScope.launch {
            val chatId = _uiState.value.activeChatId
            val nowFav = withContext(Dispatchers.IO) { db.toggleFavorite(fileId, chatId) }
            postNotice(if (nowFav) "Added to Favorites" else "Removed from Favorites")
        }
    }

    fun toggleStarred(fileId: Long) {
        viewModelScope.launch {
            val nowStar = withContext(Dispatchers.IO) { db.toggleStarred(fileId) }
            postNotice(if (nowStar) "Starred" else "Removed star")
        }
    }

    fun toggleArchived(fileId: Long) {
        viewModelScope.launch {
            val nowArch = withContext(Dispatchers.IO) { db.toggleArchived(fileId) }
            postNotice(if (nowArch) "Archived" else "Unarchived")
        }
    }

    fun batchToggleFavorite(mark: Boolean) {
        val ids = _uiState.value.selectedFileIds.toList()
        val chatId = _uiState.value.activeChatId
        if (ids.isEmpty()) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                for (id in ids) {
                    val file = db.getFileById(id) ?: continue
                    if (file.isFavorite != mark) db.toggleFavorite(id, chatId)
                }
            }
            clearSelection()
            postNotice(if (mark) "Added ${ids.size} item(s) to Favorites" else "Removed Favorites")
        }
    }

    fun batchToggleStarred(mark: Boolean) {
        val ids = _uiState.value.selectedFileIds.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                for (id in ids) {
                    val file = db.getFileById(id) ?: continue
                    if (file.isStarred != mark) db.toggleStarred(id)
                }
            }
            clearSelection()
            postNotice(if (mark) "Starred ${ids.size} item(s)" else "Unstarred ${ids.size} item(s)")
        }
    }

    fun batchToggleArchived(mark: Boolean) {
        val ids = _uiState.value.selectedFileIds.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                for (id in ids) {
                    val file = db.getFileById(id) ?: continue
                    if (file.isArchived != mark) db.toggleArchived(id)
                }
            }
            clearSelection()
            postNotice(if (mark) "Archived ${ids.size} item(s)" else "Unarchived ${ids.size} item(s)")
        }
    }

    fun createAndAssignLabel(fileIds: List<Long>, name: String, colorHex: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val chatId = _uiState.value.activeChatId
            runCatching {
                withContext(Dispatchers.IO) {
                    val labelId = db.createLabel(chatId, clean, colorHex)
                    for (fid in fileIds) {
                        db.assignLabel(fid, labelId)
                    }
                }
            }.onSuccess {
                postNotice("Label '$clean' applied")
            }.onFailure { err ->
                postNotice(err.message ?: "Failed to create label.")
            }
        }
    }

    fun toggleLabelOnFiles(fileIds: List<Long>, labelId: Long, attach: Boolean) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                for (fid in fileIds) {
                    if (attach) db.assignLabel(fid, labelId) else db.removeLabelFromFile(fid, labelId)
                }
            }
        }
    }

    private fun postNotice(msg: String) {
        _uiState.update { it.copy(noticeMessage = msg) }
    }

    fun clearNotice() {
        _uiState.update { it.copy(noticeMessage = null) }
    }
}
