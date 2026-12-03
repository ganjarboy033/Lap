package com.kruzenlab.nexoracloud.tdlib

import kotlinx.coroutines.flow.StateFlow
import org.drinkless.tdlib.TdApi

enum class TelegramChatKind(val label: String) {
    ALL("All Chats"),
    PRIVATE("Private Chats"),
    BASIC_GROUP("Basic Groups"),
    SUPERGROUP("Supergroups"),
    CHANNEL("Channels"),
    SAVED_MESSAGES("Saved Messages"),
    FORUM_GROUP("Forum Groups"),
    ARCHIVED("Archived Chats")
}

enum class ChatPostingStatus(val label: String) {
    ACTIVE_STORAGE("Active Storage"),
    AVAILABLE("Available"),
    READ_ONLY("Read Only"),
    NO_POSTING_PERMISSION("No Posting Permission"),
    NOT_YET_INDEXED("Not Yet Indexed")
}

data class TelegramChatMetadata(
    val chatId: Long,
    val title: String,
    val username: String = "",
    val description: String = "",
    val avatarLocalPath: String = "",
    val memberCount: Int = 0,
    val kind: TelegramChatKind,
    val isForum: Boolean = false,
    val isArchived: Boolean = false,
    val isSavedMessages: Boolean = false,
    val canPost: Boolean = false,
    val isIndexedInDb: Boolean = false,
    val isRegisteredSource: Boolean = false,
    val isActiveStorage: Boolean = false,
    val isNexoraTagged: Boolean = false
) {
    val postingBadge: ChatPostingStatus
        get() = when {
            isActiveStorage -> ChatPostingStatus.ACTIVE_STORAGE
            !canPost && kind == TelegramChatKind.CHANNEL -> ChatPostingStatus.NO_POSTING_PERMISSION
            !canPost -> ChatPostingStatus.READ_ONLY
            !isIndexedInDb -> ChatPostingStatus.NOT_YET_INDEXED
            else -> ChatPostingStatus.AVAILABLE
        }

    val statusBadges: List<ChatPostingStatus>
        get() = buildList {
            if (isActiveStorage) add(ChatPostingStatus.ACTIVE_STORAGE)
            if (!canPost) {
                add(if (kind == TelegramChatKind.CHANNEL) ChatPostingStatus.NO_POSTING_PERMISSION else ChatPostingStatus.READ_ONLY)
            } else {
                add(ChatPostingStatus.AVAILABLE)
            }
            if (!isIndexedInDb) add(ChatPostingStatus.NOT_YET_INDEXED)
        }
}

data class TelegramForumTopic(
    val topicId: Long,
    val name: String,
    val iconEmoji: String = "",
    val iconColorRgb: Int = 0,
    val isPinned: Boolean = false,
    val isClosed: Boolean = false,
    val unreadCount: Int = 0,
    val lastActivityWib: String = ""
)

data class TelegramTopicMessage(
    val messageId: Long,
    val topicId: Long,
    val senderLabel: String,
    val fileName: String?,
    val mimeType: String?,
    val sizeBytes: Long,
    val caption: String,
    val timestampWib: String,
    val hasMedia: Boolean
)

data class PagedChatsResult(
    val chats: List<TelegramChatMetadata>,
    val totalFetchedFromTelegram: Int,
    val hasMore: Boolean,
    val nextOffset: Int,
    val note: String? = null
)

data class TdStorageTarget(
    val chatId: Long,
    val title: String,
    val isSavedMessages: Boolean,
    val canPost: Boolean = true
)

/**
 * Clean hook contract for TDLib version-specific chat/topic details (such as archive lists,
 * basic group / user metadata, chat avatars, and forum thread message queries) so core code
 * never fabricates unverified `TdApi` constructors or field names.
 */
interface TdNativeExtensionHook {
    fun listArchivedChatIds(limit: Int): LongArray
    fun inspectExtendedChatInfo(chat: TdApi.Chat): ExtendedChatNativeDetails?
    fun inspectForumTopicDetails(topic: TdApi.ForumTopic, fallbackIndex: Int): TelegramForumTopic
    fun fetchTopicMessages(
        chatId: Long,
        topicId: Long,
        fromMessageId: Long,
        limit: Int
    ): TopicMessagesHookResult
}

data class ExtendedChatNativeDetails(
    val kind: TelegramChatKind? = null,
    val username: String = "",
    val description: String = "",
    val avatarLocalPath: String = "",
    val memberCount: Int = 0,
    val canPost: Boolean? = null
)

data class TopicMessagesHookResult(
    val messages: List<TelegramTopicMessage>,
    val hookLinked: Boolean,
    val note: String? = null
)

/**
 * Contract for NEXORA CLOUD Telegram integration & multi-storage management.
 */
interface TelegramCloudGateway {
    val authState: StateFlow<TdAuthState>

    fun isNativeTdLibLinked(): Boolean
    fun currentTarget(): TdStorageTarget
    fun useSavedMessages(): TdStorageTarget
    fun useChat(reference: String): TdStorageTarget
    fun useChannel(chatId: Long): TdStorageTarget
    fun createPrivateChannel(title: String = "Nexora Cloud", reuseExisting: Boolean = true): TdStorageTarget

    fun loadChatsPage(
        filter: TelegramChatKind,
        offset: Int,
        pageSize: Int = 50,
        searchQuery: String = "",
        forceReloadFromTelegram: Boolean = false
    ): PagedChatsResult

    fun loadForumTopics(chatId: Long, query: String = "", limit: Int = 100): List<TelegramForumTopic>
    fun loadTopicMessages(chatId: Long, topicId: Long, fromMessageId: Long = 0L, limit: Int = 40): TopicMessagesHookResult
    fun importForumTopicsAsFolders(chatId: Long, selectedTopics: List<TelegramForumTopic>? = null): Int

    fun verifyPostingAllowed(chat: TelegramChatMetadata): Result<Unit>
    fun indexChatIntoLocalDb(chatId: Long): Int

    fun addStorageSource(chat: TelegramChatMetadata, activate: Boolean = true): TdStorageTarget
    fun removeStorageSourceFromNexora(chatId: Long): Boolean
}
