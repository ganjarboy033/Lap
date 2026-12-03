package com.kruzenlab.nexoracloud.ui.telegram

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kruzenlab.nexoracloud.data.local.LocalFileDatabase
import com.kruzenlab.nexoracloud.data.local.StorageSourceRecord
import com.kruzenlab.nexoracloud.tdlib.TdAuthState
import com.kruzenlab.nexoracloud.tdlib.TdClient
import com.kruzenlab.nexoracloud.tdlib.TdCloud
import com.kruzenlab.nexoracloud.tdlib.TelegramChatKind
import com.kruzenlab.nexoracloud.tdlib.TelegramChatMetadata
import com.kruzenlab.nexoracloud.tdlib.TelegramForumTopic
import com.kruzenlab.nexoracloud.tdlib.TelegramTopicMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class TelegramExplorerUiState(
    val nativeLinked: Boolean = TdClient.isNativeLibraryLinked(),
    val authState: TdAuthState = TdClient.state.value,
    val storageSources: List<StorageSourceRecord> = emptyList(),
    val activeChatId: Long = LocalFileDatabase.CHAT_ID_SAVED_MESSAGES,
    val indexedChatIds: Set<Long> = emptySet(),
    val activeFilter: TelegramChatKind = TelegramChatKind.ALL,
    val searchQuery: String = "",
    val chats: List<TelegramChatMetadata> = emptyList(),
    val totalFetchedFromTelegram: Int = 0,
    val hasMore: Boolean = false,
    val nextOffset: Int = 0,
    val explorerNote: String? = null,
    val isLoadingChats: Boolean = false,
    val isLoadingMore: Boolean = false,
    val syncingChatId: Long? = null,
    val busyAction: Boolean = false,
    val selectedForumChat: TelegramChatMetadata? = null,
    val forumTopics: List<TelegramForumTopic> = emptyList(),
    val loadingTopics: Boolean = false,
    val selectedTopic: TelegramForumTopic? = null,
    val topicMessages: List<TelegramTopicMessage> = emptyList(),
    val topicMessagesHookLinked: Boolean = false,
    val topicMessagesNote: String? = null,
    val loadingTopicMessages: Boolean = false,
    val notice: String? = null,
    val error: String? = null
)

class TelegramExplorerViewModel(application: Application) : AndroidViewModel(application) {
    private val db = LocalFileDatabase.get(application)
    private val cloud = TdCloud.get(application)

    private val mutableUi = MutableStateFlow(TelegramExplorerUiState())
    val ui: StateFlow<TelegramExplorerUiState> = mutableUi.asStateFlow()

    init {
        viewModelScope.launch {
            db.mutationTick.collectLatest {
                refreshLocalSources()
            }
        }
        viewModelScope.launch {
            TdClient.state.collectLatest { auth ->
                mutableUi.update {
                    it.copy(
                        nativeLinked = cloud.isNativeTdLibLinked(),
                        authState = auth
                    )
                }
                if (auth is TdAuthState.Ready) {
                    loadChats(reset = true, forceReloadFromTelegram = false)
                }
            }
        }
    }

    private suspend fun refreshLocalSources() {
        val (sources, activeId, indexedIds) = withContext(Dispatchers.IO) {
            Triple(db.listStorageSources(), db.activeChatId(), db.getIndexedChatIds())
        }
        mutableUi.update { state ->
            state.copy(
                storageSources = sources,
                activeChatId = activeId,
                indexedChatIds = indexedIds,
                chats = state.chats.map { chat ->
                    val normalized = if (chat.isSavedMessages) LocalFileDatabase.CHAT_ID_SAVED_MESSAGES else chat.chatId
                    chat.copy(
                        isIndexedInDb = normalized in indexedIds || chat.chatId in indexedIds,
                        isRegisteredSource = sources.any { s -> s.chatId == normalized || s.chatId == chat.chatId },
                        isActiveStorage = activeId == chat.chatId || (chat.isSavedMessages && activeId == LocalFileDatabase.CHAT_ID_SAVED_MESSAGES)
                    )
                }
            )
        }
    }

    fun selectFilter(filter: TelegramChatKind) {
        if (mutableUi.value.activeFilter == filter) return
        mutableUi.update { it.copy(activeFilter = filter) }
        loadChats(reset = true, forceReloadFromTelegram = false)
    }

    fun updateSearchQuery(query: String) {
        mutableUi.update { it.copy(searchQuery = query) }
        loadChats(reset = true, forceReloadFromTelegram = false)
    }

    fun loadChats(reset: Boolean = true, forceReloadFromTelegram: Boolean = false) {
        val current = mutableUi.value
        val offset = if (reset) 0 else current.nextOffset
        viewModelScope.launch {
            mutableUi.update {
                if (reset) it.copy(isLoadingChats = true, error = null)
                else it.copy(isLoadingMore = true, error = null)
            }
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    cloud.loadChatsPage(
                        filter = mutableUi.value.activeFilter,
                        offset = offset,
                        pageSize = 60,
                        searchQuery = mutableUi.value.searchQuery,
                        forceReloadFromTelegram = forceReloadFromTelegram
                    )
                }
            }
            res.onSuccess { page ->
                mutableUi.update { state ->
                    val merged = if (reset) {
                        page.chats
                    } else {
                        val existingIds = state.chats.map { it.chatId }.toSet()
                        state.chats + page.chats.filterNot { it.chatId in existingIds }
                    }
                    state.copy(
                        chats = merged,
                        totalFetchedFromTelegram = page.totalFetchedFromTelegram,
                        hasMore = page.hasMore,
                        nextOffset = page.nextOffset,
                        explorerNote = page.note,
                        isLoadingChats = false,
                        isLoadingMore = false
                    )
                }
            }.onFailure { err ->
                mutableUi.update {
                    it.copy(
                        isLoadingChats = false,
                        isLoadingMore = false,
                        error = err.message ?: "Failed to load Telegram chats."
                    )
                }
            }
        }
    }

    fun loadMoreChats() {
        val state = mutableUi.value
        if (state.isLoadingChats || state.isLoadingMore || !state.hasMore) return
        loadChats(reset = false, forceReloadFromTelegram = false)
    }

    fun activateChatAsStorage(chat: TelegramChatMetadata) {
        val guard = cloud.verifyPostingAllowed(chat)
        if (guard.isFailure) {
            mutableUi.update { it.copy(error = guard.exceptionOrNull()?.message) }
            return
        }
        viewModelScope.launch {
            mutableUi.update { it.copy(busyAction = true, error = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching { cloud.addStorageSource(chat, activate = true) }
            }
            result.onSuccess { target ->
                refreshLocalSources()
                mutableUi.update {
                    it.copy(
                        busyAction = false,
                        notice = "Active storage switched to ${target.title} (${target.chatId})."
                    )
                }
            }.onFailure { err ->
                mutableUi.update {
                    it.copy(
                        busyAction = false,
                        error = err.message ?: "Unable to switch storage target."
                    )
                }
            }
        }
    }

    fun indexChat(chatId: Long, displayName: String) {
        viewModelScope.launch {
            mutableUi.update { it.copy(syncingChatId = chatId, error = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching { cloud.indexChatIntoLocalDb(chatId) }
            }
            result.onSuccess { count ->
                refreshLocalSources()
                mutableUi.update {
                    it.copy(
                        syncingChatId = null,
                        notice = "Indexed $count file(s) from '$displayName' into SQLite catalog."
                    )
                }
            }.onFailure { err ->
                mutableUi.update {
                    it.copy(
                        syncingChatId = null,
                        error = err.message ?: "Failed to index chat."
                    )
                }
            }
        }
    }

    fun switchLocalStorageSource(chatId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            db.setActiveStorageSource(chatId)
            mutableUi.update { it.copy(notice = "Switched active storage to chat ID $chatId.") }
        }
    }

    /**
     * Removes the storage source from NEXORA CLOUD local SQLite catalog only.
     * Telegram messages are never modified or deleted.
     */
    fun removeStorageSourceFromNexora(chatId: Long, title: String) {
        viewModelScope.launch {
            mutableUi.update { it.copy(busyAction = true, error = null) }
            val removed = withContext(Dispatchers.IO) {
                cloud.removeStorageSourceFromNexora(chatId)
            }
            refreshLocalSources()
            mutableUi.update {
                it.copy(
                    busyAction = false,
                    notice = if (removed) {
                        "Removed '$title' from NEXORA storage sources. Telegram messages were NOT deleted."
                    } else {
                        "Default Saved Messages source cannot be removed."
                    }
                )
            }
        }
    }

    fun createPrivateNexoraChannel(title: String) {
        viewModelScope.launch {
            mutableUi.update { it.copy(busyAction = true, error = null) }
            val res = withContext(Dispatchers.IO) {
                runCatching { cloud.createPrivateChannel(title = title.ifBlank { "Nexora Cloud" }, reuseExisting = false) }
            }
            res.onSuccess { target ->
                refreshLocalSources()
                loadChats(reset = true, forceReloadFromTelegram = true)
                mutableUi.update {
                    it.copy(
                        busyAction = false,
                        notice = "Created & activated channel '${target.title}' (${target.chatId})."
                    )
                }
            }.onFailure { err ->
                mutableUi.update {
                    it.copy(
                        busyAction = false,
                        error = err.message ?: "Failed to create Telegram channel."
                    )
                }
            }
        }
    }

    fun connectManualChatReference(reference: String) {
        viewModelScope.launch {
            mutableUi.update { it.copy(busyAction = true, error = null) }
            val res = withContext(Dispatchers.IO) {
                runCatching { cloud.useChat(reference) }
            }
            res.onSuccess { target ->
                refreshLocalSources()
                mutableUi.update {
                    it.copy(
                        busyAction = false,
                        notice = "Connected storage '${target.title}' (${target.chatId})."
                    )
                }
            }.onFailure { err ->
                mutableUi.update {
                    it.copy(
                        busyAction = false,
                        error = err.message ?: "Could not connect chat reference."
                    )
                }
            }
        }
    }

    fun openForumTopics(chat: TelegramChatMetadata) {
        mutableUi.update {
            it.copy(
                selectedForumChat = chat,
                forumTopics = emptyList(),
                selectedTopic = null,
                topicMessages = emptyList(),
                topicMessagesNote = null,
                loadingTopics = true,
                error = null
            )
        }
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching { cloud.loadForumTopics(chat.chatId) }
            }
            res.onSuccess { topics ->
                mutableUi.update { it.copy(forumTopics = topics, loadingTopics = false) }
            }.onFailure { err ->
                mutableUi.update {
                    it.copy(
                        loadingTopics = false,
                        error = err.message ?: "Failed to load forum topics."
                    )
                }
            }
        }
    }

    fun closeForumTopics() {
        mutableUi.update {
            it.copy(
                selectedForumChat = null,
                forumTopics = emptyList(),
                selectedTopic = null,
                topicMessages = emptyList(),
                topicMessagesNote = null
            )
        }
    }

    fun openTopicMessages(topic: TelegramForumTopic) {
        val chat = mutableUi.value.selectedForumChat ?: return
        mutableUi.update {
            it.copy(
                selectedTopic = topic,
                topicMessages = emptyList(),
                topicMessagesNote = null,
                loadingTopicMessages = true
            )
        }
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching { cloud.loadTopicMessages(chat.chatId, topic.topicId) }
            }
            res.onSuccess { hookRes ->
                mutableUi.update {
                    it.copy(
                        topicMessages = hookRes.messages,
                        topicMessagesHookLinked = hookRes.hookLinked,
                        topicMessagesNote = hookRes.note,
                        loadingTopicMessages = false
                    )
                }
            }.onFailure { err ->
                mutableUi.update {
                    it.copy(
                        loadingTopicMessages = false,
                        topicMessagesNote = err.message ?: "Unable to query topic messages."
                    )
                }
            }
        }
    }

    fun importForumTopicsAsFolders(topicsToImport: List<TelegramForumTopic>? = null) {
        val chat = mutableUi.value.selectedForumChat ?: return
        viewModelScope.launch {
            mutableUi.update { it.copy(busyAction = true, error = null) }
            val res = withContext(Dispatchers.IO) {
                runCatching { cloud.importForumTopicsAsFolders(chat.chatId, topicsToImport) }
            }
            res.onSuccess { count ->
                refreshLocalSources()
                mutableUi.update {
                    it.copy(
                        busyAction = false,
                        notice = "Imported $count topic(s) as virtual folders in SQLite."
                    )
                }
            }.onFailure { err ->
                mutableUi.update {
                    it.copy(
                        busyAction = false,
                        error = err.message ?: "Failed to import forum topics."
                    )
                }
            }
        }
    }

    fun clearFeedback() {
        mutableUi.update { it.copy(notice = null, error = null) }
    }
}
