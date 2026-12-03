package com.kruzenlab.nexoracloud.ui.home

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kruzenlab.nexoracloud.data.local.ActivityRecord
import com.kruzenlab.nexoracloud.data.local.IndexedFileRecord
import com.kruzenlab.nexoracloud.data.local.LocalFileDatabase
import com.kruzenlab.nexoracloud.data.local.StorageOverviewStats
import com.kruzenlab.nexoracloud.data.local.StorageSourceRecord
import com.kruzenlab.nexoracloud.data.local.TransferRecord
import com.kruzenlab.nexoracloud.data.local.TransferSummary
import com.kruzenlab.nexoracloud.data.local.VirtualFolderRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class HomeDashboardUiState(
    val isLoading: Boolean = true,
    val activeChatId: Long = LocalFileDatabase.CHAT_ID_SAVED_MESSAGES,
    val activeSource: StorageSourceRecord? = null,
    val storageSources: List<StorageSourceRecord> = emptyList(),
    val overview: StorageOverviewStats? = null,
    val transferSummary: TransferSummary = TransferSummary(0, 0, 0, 0, 0, 0, emptyList()),
    val recentFiles: List<IndexedFileRecord> = emptyList(),
    val recentActivities: List<ActivityRecord> = emptyList(),
    val driveFolders: List<VirtualFolderRecord> = emptyList(),
    val driveFiles: List<IndexedFileRecord> = emptyList(),
    val galleryMedia: List<IndexedFileRecord> = emptyList(),
    val allTransfers: List<TransferRecord> = emptyList(),
    val currentDriveFolder: String = "",
    val toastMessage: String? = null
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val db = LocalFileDatabase.get(application)

    private val mutableUi = MutableStateFlow(HomeDashboardUiState())
    val uiState: StateFlow<HomeDashboardUiState> = mutableUi.asStateFlow()

    init {
        viewModelScope.launch {
            db.mutationTick.collectLatest {
                refreshDashboard()
            }
        }
    }

    fun refreshDashboard() {
        viewModelScope.launch {
            val folder = mutableUi.value.currentDriveFolder
            val snapshot = withContext(Dispatchers.IO) {
                val activeId = db.activeChatId()
                val sources = db.listStorageSources()
                val activeSource = sources.firstOrNull { it.chatId == activeId } ?: sources.firstOrNull()
                HomeDashboardUiState(
                    isLoading = false,
                    activeChatId = activeId,
                    activeSource = activeSource,
                    storageSources = sources,
                    overview = db.getStorageOverview(activeId),
                    transferSummary = db.getTransferSummary(activeId),
                    recentFiles = db.listRecentFiles(activeId, limit = 8),
                    recentActivities = db.listRecentActivities(activeId, limit = 8),
                    driveFolders = db.listVirtualFolders(activeId, folder),
                    driveFiles = db.listFilesInFolder(activeId, folder),
                    galleryMedia = db.listMediaFiles(activeId),
                    allTransfers = db.listTransfers(activeId),
                    currentDriveFolder = folder,
                    toastMessage = mutableUi.value.toastMessage
                )
            }
            mutableUi.value = snapshot
        }
    }

    fun switchStorageSource(chatId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = db.setActiveStorageSource(chatId)
            if (ok) {
                mutableUi.value = mutableUi.value.copy(
                    currentDriveFolder = "",
                    toastMessage = "Switched storage to chat ID $chatId"
                )
            }
        }
    }

    fun addAndSwitchStorageSource(chatId: Long, title: String, kind: String) {
        viewModelScope.launch(Dispatchers.IO) {
            db.upsertStorageSource(chatId = chatId, title = title, kind = kind, activate = true)
            mutableUi.value = mutableUi.value.copy(
                currentDriveFolder = "",
                toastMessage = "Added storage source: ${title.trim()}"
            )
        }
    }

    fun importSafFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val activeId = db.activeChatId()
            val targetFolder = mutableUi.value.currentDriveFolder
            var count = 0
            for (uri in uris) {
                if (db.indexAndQueueSafUri(activeId, uri, targetFolder) != null) {
                    count++
                }
            }
            mutableUi.value = mutableUi.value.copy(
                toastMessage = if (count > 0) "Indexed & queued $count file(s)" else "No readable files selected"
            )
        }
    }

    fun importSafFolder(treeUri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val activeId = db.activeChatId()
            val targetFolder = mutableUi.value.currentDriveFolder
            val count = db.indexAndQueueSafFolder(activeId, treeUri, targetFolder)
            mutableUi.value = mutableUi.value.copy(
                toastMessage = "Folder imported ($count file(s) queued)"
            )
        }
    }

    fun createFolder(name: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val activeId = db.activeChatId()
                val parent = mutableUi.value.currentDriveFolder
                val full = if (parent.isBlank()) name else "$parent/$name"
                db.createVirtualFolder(activeId, full)
            }.onSuccess { created ->
                mutableUi.value = mutableUi.value.copy(toastMessage = "Created folder: $created")
            }.onFailure { err ->
                mutableUi.value = mutableUi.value.copy(toastMessage = err.message ?: "Invalid folder name")
            }
        }
    }

    fun openDriveFolder(path: String) {
        mutableUi.value = mutableUi.value.copy(currentDriveFolder = path)
        refreshDashboard()
    }

    fun toggleFavorite(fileId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            db.toggleFavorite(fileId, db.activeChatId())
        }
    }

    fun clearFinishedTransfers() {
        viewModelScope.launch(Dispatchers.IO) {
            val removed = db.clearFinishedTransfers(db.activeChatId())
            mutableUi.value = mutableUi.value.copy(toastMessage = "Cleared $removed finished transfer(s)")
        }
    }

    fun clearToast() {
        mutableUi.value = mutableUi.value.copy(toastMessage = null)
    }
}
