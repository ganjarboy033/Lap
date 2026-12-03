package com.kruzenlab.nexoracloud.tdlib

import android.content.Context
import com.kruzenlab.nexoracloud.core.AppLog
import com.kruzenlab.nexoracloud.data.local.IndexedFileRecord
import com.kruzenlab.nexoracloud.data.local.LocalFileDatabase
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.StateFlow
import org.drinkless.tdlib.TdApi
import org.json.JSONArray
import org.json.JSONObject

/**
 * Default hook implementation using only verified TDLib APIs.
 * Version-specific extensions (such as archive lists, basic group full info, avatar paths,
 * and topic-thread history queries) can be injected cleanly via [TdCloud.nativeExtensionHook]
 * once compiled against the user's exact `td_api.tl`.
 */
class DefaultTdNativeExtensionHook : TdNativeExtensionHook {
    override fun listArchivedChatIds(limit: Int): LongArray {
        val safeLimit = limit.coerceIn(1, 1000)
        runCatching {
            TdClient.call(TdApi.LoadChats(TdApi.ChatListArchive(), safeLimit), 45)
        }
        return runCatching {
            TdClient.call(TdApi.GetChats(TdApi.ChatListArchive(), safeLimit), 45).chatIds
        }.getOrDefault(LongArray(0))
    }

    override fun inspectExtendedChatInfo(chat: TdApi.Chat): ExtendedChatNativeDetails? {
        val avatarPath = chat.photo?.small?.local?.path.orEmpty()
        return when (val type = chat.type) {
            is TdApi.ChatTypePrivate -> {
                val user = runCatching { TdClient.call(TdApi.GetUser(type.userId), 30) }.getOrNull()
                val full = runCatching { TdClient.call(TdApi.GetUserFullInfo(type.userId), 30) }.getOrNull()
                val username = user?.usernames?.editableUsername?.takeIf { it.isNotBlank() }
                    ?: user?.usernames?.activeUsernames?.firstOrNull().orEmpty()
                ExtendedChatNativeDetails(
                    kind = TelegramChatKind.PRIVATE,
                    username = username,
                    description = full?.bio?.text.orEmpty(),
                    avatarLocalPath = avatarPath,
                    memberCount = 2,
                    canPost = true
                )
            }
            is TdApi.ChatTypeBasicGroup -> {
                val bg = runCatching { TdClient.call(TdApi.GetBasicGroup(type.basicGroupId), 30) }.getOrNull()
                val full = runCatching { TdClient.call(TdApi.GetBasicGroupFullInfo(type.basicGroupId), 30) }.getOrNull()
                val canPost = when (bg?.status) {
                    is TdApi.ChatMemberStatusLeft, is TdApi.ChatMemberStatusBanned -> false
                    null -> null
                    else -> bg.isActive
                }
                ExtendedChatNativeDetails(
                    kind = TelegramChatKind.BASIC_GROUP,
                    description = full?.description.orEmpty(),
                    avatarLocalPath = avatarPath,
                    memberCount = bg?.memberCount ?: 0,
                    canPost = canPost
                )
            }
            is TdApi.ChatTypeSupergroup -> {
                val sg = runCatching { TdClient.call(TdApi.GetSupergroup(type.supergroupId), 30) }.getOrNull()
                val full = runCatching { TdClient.call(TdApi.GetSupergroupFullInfo(type.supergroupId), 30) }.getOrNull()
                val username = sg?.usernames?.editableUsername?.takeIf { it.isNotBlank() }
                    ?: sg?.usernames?.activeUsernames?.firstOrNull().orEmpty()
                ExtendedChatNativeDetails(
                    username = username,
                    description = full?.description.orEmpty(),
                    avatarLocalPath = avatarPath,
                    memberCount = maxOf(sg?.memberCount ?: 0, full?.memberCount ?: 0)
                )
            }
            else -> ExtendedChatNativeDetails(avatarLocalPath = avatarPath)
        }
    }

    override fun inspectForumTopicDetails(topic: TdApi.ForumTopic, fallbackIndex: Int): TelegramForumTopic {
        val info = topic.info
        val topicId = info?.forumTopicId?.toLong()?.takeIf { it != 0L } ?: fallbackIndex.toLong()
        val topicName = info?.name?.trim().orEmpty().ifBlank { "Topic #$fallbackIndex" }
        val lastSec = topic.lastMessage?.date ?: 0
        val wib = if (lastSec > 0) {
            val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm 'WIB'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("Asia/Jakarta")
            }
            fmt.format(Date(lastSec.toLong() * 1000L))
        } else {
            ""
        }
        return TelegramForumTopic(
            topicId = topicId,
            name = topicName,
            iconEmoji = if (info?.isGeneral == true) "#" else "",
            iconColorRgb = info?.icon?.color ?: 0,
            isPinned = topic.isPinned,
            isClosed = info?.isClosed == true,
            unreadCount = topic.unreadCount,
            lastActivityWib = wib
        )
    }

    override fun fetchTopicMessages(
        chatId: Long,
        topicId: Long,
        fromMessageId: Long,
        limit: Int
    ): TopicMessagesHookResult {
        val found = TdClient.call(
            TdApi.SearchChatMessages(
                chatId,
                TdApi.MessageTopicForum(topicId.toInt()),
                "",
                null,
                fromMessageId,
                0,
                limit.coerceIn(1, 100),
                null
            ),
            60
        )
        val wibFmt = SimpleDateFormat("yyyy-MM-dd HH:mm 'WIB'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Asia/Jakarta")
        }
        val items = found.messages.map { msg ->
            val senderLabel = when (val s = msg.senderId) {
                is TdApi.MessageSenderUser -> "User ${s.userId}"
                is TdApi.MessageSenderChat -> "Chat ${s.chatId}"
                else -> "Member"
            }
            var fileName: String? = null
            var mimeType: String? = null
            var sizeBytes = 0L
            var caption = ""
            var hasMedia = true
            when (val content = msg.content) {
                is TdApi.MessageDocument -> {
                    fileName = content.document.fileName.ifBlank { "document-${msg.id}" }
                    mimeType = content.document.mimeType
                    sizeBytes = maxOf(content.document.document.size, content.document.document.expectedSize)
                    caption = content.caption?.text.orEmpty()
                }
                is TdApi.MessageVideo -> {
                    fileName = content.video.fileName.ifBlank { "video-${msg.id}.mp4" }
                    mimeType = content.video.mimeType.ifBlank { "video/mp4" }
                    sizeBytes = maxOf(content.video.video.size, content.video.video.expectedSize)
                    caption = content.caption?.text.orEmpty()
                }
                is TdApi.MessageAudio -> {
                    fileName = content.audio.fileName.ifBlank { "audio-${msg.id}.mp3" }
                    mimeType = content.audio.mimeType.ifBlank { "audio/mpeg" }
                    sizeBytes = maxOf(content.audio.audio.size, content.audio.audio.expectedSize)
                    caption = content.caption?.text.orEmpty()
                }
                is TdApi.MessagePhoto -> {
                    val best = content.photo.sizes.maxByOrNull { it.width.toLong() * it.height }
                    fileName = "photo-${msg.id}.jpg"
                    mimeType = "image/jpeg"
                    sizeBytes = best?.photo?.let { maxOf(it.size, it.expectedSize) } ?: 0L
                    caption = content.caption?.text.orEmpty()
                }
                is TdApi.MessageText -> {
                    hasMedia = false
                    caption = content.text?.text.orEmpty()
                }
                else -> {
                    hasMedia = false
                }
            }
            TelegramTopicMessage(
                messageId = msg.id,
                topicId = topicId,
                senderLabel = senderLabel,
                fileName = fileName,
                mimeType = mimeType,
                sizeBytes = sizeBytes,
                caption = caption,
                timestampWib = if (msg.date > 0) wibFmt.format(Date(msg.date.toLong() * 1000L)) else "",
                hasMedia = hasMedia
            )
        }
        return TopicMessagesHookResult(
            messages = items,
            hookLinked = true,
            note = if (items.isEmpty()) "No messages found in this forum topic." else null
        )
    }
}

class TdResumeHook(
    val key: String,
    val isPaused: () -> Boolean
)

data class TdUploadResult(
    val headMessageId: Long,
    val tdFileId: Int,
    val sha256: String,
    val chunkGroup: String,
    val chunkTotal: Int,
    val chunkSizeBytes: Long
)

data class TdDownloadResult(
    val bytesCopied: Long,
    val actualSha256: String,
    val expectedSha256: String,
    val sha256Verified: Boolean,
    val sha256Matches: Boolean
)

private class SendOutcome(val message: TdApi.Message?, val error: String?)

private class SendWaiter(
    val fileId: Int,
    val onProgress: (Long) -> Unit
) {
    private val latch = CountDownLatch(1)
    @Volatile var outcome: SendOutcome? = null

    fun finish(result: SendOutcome) {
        outcome = result
        latch.countDown()
    }

    fun await() {
        latch.await()
    }
}

internal data class NexoraCaption(
    val folder: String?,
    val fileName: String?,
    val sha256: String?,
    val trashedAt: Long,
    val chunkGroup: String?,
    val chunkIndex: Int,
    val chunkTotal: Int,
    val chunkTotalSize: Long
) {
    fun render(): String = buildString {
        append(HEADER)
        if (folder != null) append("\nFolder: ").append(if (folder.isEmpty()) "/" else folder)
        if (!fileName.isNullOrEmpty()) append("\nFile: ").append(fileName)
        if (!sha256.isNullOrEmpty()) append("\nSHA256: ").append(sha256)
        if (!chunkGroup.isNullOrBlank()) {
            append("\nChunk: ").append(chunkGroup)
                .append(' ').append(chunkIndex)
                .append('/').append(chunkTotal)
                .append(' ').append(chunkTotalSize)
        }
        if (trashedAt > 0L) append("\nTrash: ").append(trashedAt)
    }

    companion object {
        const val HEADER = "NEXORA CLOUD"
        private val CHUNK_PATTERN = Regex("""^(\S+)\s+(\d+)/(\d+)\s+(\d+)$""")

        fun parse(text: String): NexoraCaption {
            var folder: String? = null
            var file: String? = null
            var sha: String? = null
            var trashed = 0L
            var group: String? = null
            var index = 0
            var total = 0
            var totalSize = 0L
            for (raw in text.split('\n')) {
                val line = raw.trim()
                when {
                    line.startsWith("Folder:") -> {
                        val value = line.substringAfter(':').trim().removeSuffix("WIB").trim().trim('/')
                        folder = if (value == "-") "" else value
                    }
                    line.startsWith("File:") -> file = line.substringAfter(':').trim()
                    line.startsWith("SHA256:") -> sha = line.substringAfter(':').trim()
                    line.startsWith("Trash:") -> trashed = line.substringAfter(':').trim().toLongOrNull() ?: 0L
                    line.startsWith("Chunk:") -> CHUNK_PATTERN.matchEntire(line.substringAfter(':').trim())?.let { m ->
                        group = m.groupValues[1]
                        index = m.groupValues[2].toInt()
                        total = m.groupValues[3].toInt()
                        totalSize = m.groupValues[4].toLong()
                    }
                }
            }
            return NexoraCaption(folder, file, sha, trashed, group, index, total, totalSize)
        }
    }
}

/**
 * NEXORA CLOUD Telegram TDLib gateway implementing [TelegramCloudGateway].
 * Uses ONLY verified `org.drinkless.tdlib.TdApi` methods and isolates multi-storage
 * records strictly inside [LocalFileDatabase] keyed by Telegram `chatId`.
 */
class TdCloud private constructor(private val context: Context) : TelegramCloudGateway {

    private val db = LocalFileDatabase.get(context)
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val chatCacheLock = Any()

    @Volatile private var meId: Long = 0L
    @Volatile private var savedMessagesChatId: Long = 0L
    @Volatile private var cachedMainChats: List<TelegramChatMetadata> = emptyList()
    @Volatile private var allMainChatsLoadedFromTelegram: Boolean = false

    @Volatile
    var nativeExtensionHook: TdNativeExtensionHook = DefaultTdNativeExtensionHook()

    override val authState: StateFlow<TdAuthState> = TdClient.state

    private val sendWaiters = ConcurrentHashMap<Long, SendWaiter>()
    private val earlyOutcomes = ConcurrentHashMap<Long, SendOutcome>()
    private val downloadProgress = ConcurrentHashMap<Int, (Long, Long) -> Unit>()
    private val chunkPrefs get() = context.getSharedPreferences(PREFS_CHUNK_RESUME, Context.MODE_PRIVATE)

    init {
        TdClient.onLoggedOutHook = { onLoggedOut() }
        TdClient.addUpdateListener { update ->
            when (update) {
                is TdApi.UpdateFile -> {
                    val f = update.file
                    val uploaded = f.remote?.uploadedSize ?: 0L
                    for (waiter in sendWaiters.values) {
                        if (waiter.fileId == f.id) {
                            waiter.onProgress(uploaded)
                        }
                    }
                    val total = if (f.size > 0L) f.size else f.expectedSize
                    downloadProgress[f.id]?.invoke(f.local.downloadedSize, total)
                }
                is TdApi.UpdateMessageSendSucceeded -> {
                    deliverSendOutcome(update.oldMessageId, SendOutcome(update.message, null))
                }
                is TdApi.UpdateMessageSendFailed -> {
                    deliverSendOutcome(
                        update.oldMessageId,
                        SendOutcome(null, update.error?.message ?: "Telegram rejected document upload.")
                    )
                }
                else -> Unit
            }
        }
    }

    private fun deliverSendOutcome(oldMessageId: Long, outcome: SendOutcome) {
        val waiter = sendWaiters[oldMessageId]
        if (waiter != null) {
            waiter.finish(outcome)
        } else {
            if (earlyOutcomes.size > 200) earlyOutcomes.clear()
            earlyOutcomes[oldMessageId] = outcome
        }
    }

    override fun isNativeTdLibLinked(): Boolean = TdClient.isNativeLibraryLinked()

    private fun ensureReady(): Long {
        if (!isNativeTdLibLinked()) {
            throw IllegalStateException("Native TDLib library is not linked in this build.")
        }
        if (!TdClient.isReady) {
            throw IllegalStateException("Telegram account is not authenticated.")
        }
        return ensureOwner()
    }

    private fun ensureOwner(): Long {
        if (meId != 0L) return meId
        val me = TdClient.call(TdApi.GetMe())
        val prevOwner = prefs.getLong(KEY_OWNER_USER_ID, 0L)
        if (prevOwner != 0L && prevOwner != me.id) {
            cachedMainChats = emptyList()
            allMainChatsLoadedFromTelegram = false
        }
        prefs.edit().putLong(KEY_OWNER_USER_ID, me.id).apply()
        meId = me.id
        return me.id
    }

    private fun resolveSavedMessagesChatId(): Long {
        val owner = ensureOwner()
        if (savedMessagesChatId != 0L) return savedMessagesChatId
        val chat = TdClient.call(TdApi.CreatePrivateChat(owner, false))
        savedMessagesChatId = chat.id
        return chat.id
    }

    override fun currentTarget(): TdStorageTarget {
        val activeId = db.activeChatId()
        val storedSource = db.listStorageSources().firstOrNull { it.chatId == activeId }
        if (activeId == LocalFileDatabase.CHAT_ID_SAVED_MESSAGES) {
            val resolvedId = if (TdClient.isReady && isNativeTdLibLinked()) {
                runCatching { resolveSavedMessagesChatId() }.getOrDefault(LocalFileDatabase.CHAT_ID_SAVED_MESSAGES)
            } else {
                LocalFileDatabase.CHAT_ID_SAVED_MESSAGES
            }
            return TdStorageTarget(
                chatId = resolvedId,
                title = storedSource?.title ?: "Saved Messages",
                isSavedMessages = true,
                canPost = true
            )
        }
        if (TdClient.isReady && isNativeTdLibLinked()) {
            val chat = runCatching { TdClient.call(TdApi.GetChat(activeId)) }.getOrNull()
            if (chat != null) {
                val meta = inspectChatMetadata(
                    chat = chat,
                    selfChatId = runCatching { resolveSavedMessagesChatId() }.getOrDefault(0L),
                    isArchived = false,
                    indexedIds = db.getIndexedChatIds(),
                    registeredIds = db.listStorageSources().map { it.chatId }.toSet(),
                    activeStorageId = activeId
                )
                return TdStorageTarget(chat.id, chat.title, false, meta.canPost)
            }
        }
        return TdStorageTarget(
            chatId = activeId,
            title = storedSource?.title ?: "Telegram Storage ($activeId)",
            isSavedMessages = false,
            canPost = true
        )
    }

    override fun useSavedMessages(): TdStorageTarget {
        db.setActiveStorageSource(LocalFileDatabase.CHAT_ID_SAVED_MESSAGES)
        return currentTarget()
    }

    override fun useChat(reference: String): TdStorageTarget {
        ensureReady()
        val ref = reference.trim()
        require(ref.isNotEmpty()) { "Enter a numeric chatId or public @username." }
        runCatching { TdClient.call(TdApi.LoadChats(TdApi.ChatListMain(), 100), 30) }
        val chat = ref.toLongOrNull()?.let { TdClient.call(TdApi.GetChat(it)) }
            ?: TdClient.call(TdApi.SearchPublicChat(ref.removePrefix("https://t.me/").removePrefix("@")))
        val selfChatId = resolveSavedMessagesChatId()
        val meta = inspectChatMetadata(
            chat = chat,
            selfChatId = selfChatId,
            isArchived = false,
            indexedIds = db.getIndexedChatIds(),
            registeredIds = db.listStorageSources().map { it.chatId }.toSet(),
            activeStorageId = db.activeChatId()
        )
        verifyPostingAllowed(meta).getOrThrow()
        return addStorageSource(meta, activate = true)
    }

    override fun useChannel(chatId: Long): TdStorageTarget {
        if (chatId == LocalFileDatabase.CHAT_ID_SAVED_MESSAGES) {
            return useSavedMessages()
        }
        ensureReady()
        val chat = TdClient.call(TdApi.GetChat(chatId))
        val selfChatId = resolveSavedMessagesChatId()
        val meta = inspectChatMetadata(
            chat = chat,
            selfChatId = selfChatId,
            isArchived = false,
            indexedIds = db.getIndexedChatIds(),
            registeredIds = db.listStorageSources().map { it.chatId }.toSet(),
            activeStorageId = db.activeChatId()
        )
        verifyPostingAllowed(meta).getOrThrow()
        return addStorageSource(meta, activate = true)
    }

    override fun createPrivateChannel(title: String, reuseExisting: Boolean): TdStorageTarget {
        ensureReady()
        val cleanTitle = title.trim().ifBlank { "Nexora Cloud" }
        if (reuseExisting) {
            val loaded = loadChatsPage(
                filter = TelegramChatKind.CHANNEL,
                offset = 0,
                pageSize = 200,
                forceReloadFromTelegram = false
            )
            val existing = loaded.chats.firstOrNull { it.isNexoraTagged && it.canPost }
            if (existing != null) {
                return addStorageSource(existing, activate = true)
            }
        }
        val createdChat = TdClient.call(
            TdApi.CreateNewSupergroupChat(
                cleanTitle,
                false,
                true,
                CHANNEL_MARKER,
                null,
                0,
                false
            )
        )
        val dbKind = LocalFileDatabase.SOURCE_CHANNEL
        db.upsertStorageSource(createdChat.id, createdChat.title, dbKind, activate = true)
        cachedMainChats = emptyList()
        AppLog.ok("Created private Nexora channel: ${createdChat.title} (${createdChat.id})")
        return TdStorageTarget(createdChat.id, createdChat.title, false, canPost = true)
    }

    /**
     * Unlimited TDLib chat pagination across [TelegramChatKind] filters (no 300-chat cap).
     */
    override fun loadChatsPage(
        filter: TelegramChatKind,
        offset: Int,
        pageSize: Int,
        searchQuery: String,
        forceReloadFromTelegram: Boolean
    ): PagedChatsResult {
        if (!isNativeTdLibLinked()) {
            return PagedChatsResult(
                chats = emptyList(),
                totalFetchedFromTelegram = 0,
                hasMore = false,
                nextOffset = 0,
                note = "Native TDLib library is not linked in app/libs or src/main/jniLibs."
            )
        }
        if (!TdClient.isReady) {
            return PagedChatsResult(
                chats = emptyList(),
                totalFetchedFromTelegram = 0,
                hasMore = false,
                nextOffset = 0,
                note = "Authenticate with your Telegram account to browse chats, groups, channels, and forum topics."
            )
        }

        val indexedIds = db.getIndexedChatIds()
        val registeredIds = db.listStorageSources().map { it.chatId }.toSet()
        val activeStorageId = db.activeChatId()
        val selfChatId = runCatching { resolveSavedMessagesChatId() }.getOrDefault(0L)

        val safePageSize = pageSize.coerceIn(10, 250)
        val safeOffset = offset.coerceAtLeast(0)

        if (filter == TelegramChatKind.ARCHIVED) {
            val archiveIds = nativeExtensionHook.listArchivedChatIds(safeOffset + safePageSize + 100)
            if (archiveIds.isEmpty()) {
                return PagedChatsResult(
                    chats = emptyList(),
                    totalFetchedFromTelegram = 0,
                    hasMore = false,
                    nextOffset = 0,
                    note = "No archived chats found in your Telegram account."
                )
            }
            val allArchived = archiveIds.toList().mapNotNull { id ->
                val chat = runCatching { TdClient.call(TdApi.GetChat(id)) }.getOrNull() ?: return@mapNotNull null
                inspectChatMetadata(chat, selfChatId, isArchived = true, indexedIds, registeredIds, activeStorageId)
            }
            val matching = applySearchAndSort(allArchived, searchQuery)
            val slice = matching.drop(safeOffset).take(safePageSize)
            val next = safeOffset + slice.size
            return PagedChatsResult(
                chats = slice,
                totalFetchedFromTelegram = allArchived.size,
                hasMore = next < matching.size,
                nextOffset = next
            )
        }

        val sourceList = loadOrExpandMainChats(
            minRequiredCount = safeOffset + safePageSize,
            forceReload = forceReloadFromTelegram,
            selfChatId = selfChatId,
            indexedIds = indexedIds,
            registeredIds = registeredIds,
            activeStorageId = activeStorageId
        )

        val filteredByKind = sourceList.filter { meta ->
            when (filter) {
                TelegramChatKind.ALL -> true
                TelegramChatKind.PRIVATE -> meta.kind == TelegramChatKind.PRIVATE
                TelegramChatKind.BASIC_GROUP -> meta.kind == TelegramChatKind.BASIC_GROUP
                TelegramChatKind.SUPERGROUP -> meta.kind == TelegramChatKind.SUPERGROUP || meta.kind == TelegramChatKind.FORUM_GROUP
                TelegramChatKind.CHANNEL -> meta.kind == TelegramChatKind.CHANNEL
                TelegramChatKind.SAVED_MESSAGES -> meta.isSavedMessages
                TelegramChatKind.FORUM_GROUP -> meta.isForum
                TelegramChatKind.ARCHIVED -> meta.isArchived
            }
        }

        val matching = applySearchAndSort(filteredByKind, searchQuery)
        val slice = matching.drop(safeOffset).take(safePageSize)
        val next = safeOffset + slice.size
        val hasMore = next < matching.size || !allMainChatsLoadedFromTelegram

        return PagedChatsResult(
            chats = slice,
            totalFetchedFromTelegram = sourceList.size,
            hasMore = hasMore,
            nextOffset = next
        )
    }

    private fun loadOrExpandMainChats(
        minRequiredCount: Int,
        forceReload: Boolean,
        selfChatId: Long,
        indexedIds: Set<Long>,
        registeredIds: Set<Long>,
        activeStorageId: Long
    ): List<TelegramChatMetadata> {
        synchronized(chatCacheLock) {
            if (forceReload) {
                cachedMainChats = emptyList()
                allMainChatsLoadedFromTelegram = false
            }

            if (cachedMainChats.isEmpty() || (!allMainChatsLoadedFromTelegram && cachedMainChats.size < minRequiredCount)) {
                var guard = 0
                val batchLoadLimit = 200
                // Drain TDLib LoadChats in pages beyond any 300 cap until 404 or safe memory bound
                while (!allMainChatsLoadedFromTelegram && guard++ < 50) {
                    val outcome = runCatching {
                        TdClient.call(TdApi.LoadChats(TdApi.ChatListMain(), batchLoadLimit), 45)
                    }
                    if (outcome.isFailure) {
                        val err = outcome.exceptionOrNull()
                        if (err is TdException && err.code == 404) {
                            allMainChatsLoadedFromTelegram = true
                        }
                        break
                    }
                    // Inspect GetChats count to see if we have enough when user isn't scrolling to infinity
                    val probeIds = runCatching {
                        TdClient.call(TdApi.GetChats(TdApi.ChatListMain(), (minRequiredCount + 200).coerceAtLeast(350)), 45).chatIds
                    }.getOrDefault(LongArray(0))
                    if (probeIds.size >= minRequiredCount + 150) {
                        break
                    }
                }

                val targetFetchLimit = maxOf(cachedMainChats.size + 400, minRequiredCount + 250, 500)
                    .coerceAtMost(MAX_MAIN_CHATS_FETCH)
                val ids = TdClient.call(TdApi.GetChats(TdApi.ChatListMain(), targetFetchLimit), 90).chatIds
                if (ids.size < targetFetchLimit) {
                    allMainChatsLoadedFromTelegram = true
                }

                val existingMap = cachedMainChats.associateBy { it.chatId }
                val rebuilt = ArrayList<TelegramChatMetadata>(ids.size)
                for (id in ids) {
                    val cached = existingMap[id]
                    if (cached != null && !forceReload) {
                        rebuilt += cached.copy(
                            isIndexedInDb = id in indexedIds || (cached.isSavedMessages && LocalFileDatabase.CHAT_ID_SAVED_MESSAGES in indexedIds),
                            isRegisteredSource = id in registeredIds || (cached.isSavedMessages && LocalFileDatabase.CHAT_ID_SAVED_MESSAGES in registeredIds),
                            isActiveStorage = id == activeStorageId || (cached.isSavedMessages && activeStorageId == LocalFileDatabase.CHAT_ID_SAVED_MESSAGES)
                        )
                    } else {
                        val chat = runCatching { TdClient.call(TdApi.GetChat(id)) }.getOrNull() ?: continue
                        rebuilt += inspectChatMetadata(chat, selfChatId, false, indexedIds, registeredIds, activeStorageId)
                    }
                }
                cachedMainChats = rebuilt
            } else {
                cachedMainChats = cachedMainChats.map { item ->
                    item.copy(
                        isIndexedInDb = item.chatId in indexedIds || (item.isSavedMessages && LocalFileDatabase.CHAT_ID_SAVED_MESSAGES in indexedIds),
                        isRegisteredSource = item.chatId in registeredIds || (item.isSavedMessages && LocalFileDatabase.CHAT_ID_SAVED_MESSAGES in registeredIds),
                        isActiveStorage = item.chatId == activeStorageId || (item.isSavedMessages && activeStorageId == LocalFileDatabase.CHAT_ID_SAVED_MESSAGES)
                    )
                }
            }
            return cachedMainChats
        }
    }

    private fun inspectChatMetadata(
        chat: TdApi.Chat,
        selfChatId: Long,
        isArchived: Boolean,
        indexedIds: Set<Long>,
        registeredIds: Set<Long>,
        activeStorageId: Long
    ): TelegramChatMetadata {
        val isSaved = selfChatId != 0L && chat.id == selfChatId
        var kind = TelegramChatKind.PRIVATE
        var isForum = false
        var canPost = true
        var description = ""
        var isNexora = chat.title.contains("nexora", ignoreCase = true)

        when (val type = chat.type) {
            is TdApi.ChatTypeSupergroup -> {
                val sg = runCatching { TdClient.call(TdApi.GetSupergroup(type.supergroupId)) }.getOrNull()
                isForum = sg?.isForum == true
                kind = when {
                    isForum -> TelegramChatKind.FORUM_GROUP
                    type.isChannel -> TelegramChatKind.CHANNEL
                    else -> TelegramChatKind.SUPERGROUP
                }
                canPost = when (val status = sg?.status) {
                    is TdApi.ChatMemberStatusCreator -> true
                    is TdApi.ChatMemberStatusAdministrator -> status.rights.canPostMessages || !type.isChannel
                    is TdApi.ChatMemberStatusMember -> !type.isChannel
                    is TdApi.ChatMemberStatusLeft, is TdApi.ChatMemberStatusBanned -> false
                    else -> false
                }
                if (canPost || type.isChannel) {
                    description = runCatching {
                        TdClient.call(TdApi.GetSupergroupFullInfo(type.supergroupId)).description.orEmpty()
                    }.getOrDefault("")
                }
                if (description.contains("nexora cloud", ignoreCase = true)) {
                    isNexora = true
                }
            }
            else -> {
                val typeName = type?.javaClass?.simpleName.orEmpty()
                kind = when {
                    isSaved -> TelegramChatKind.SAVED_MESSAGES
                    typeName.contains("BasicGroup") -> TelegramChatKind.BASIC_GROUP
                    else -> TelegramChatKind.PRIVATE
                }
                canPost = true
            }
        }

        val hookInfo = runCatching { nativeExtensionHook.inspectExtendedChatInfo(chat) }.getOrNull()
        if (hookInfo != null) {
            if (hookInfo.kind != null && !isSaved) kind = hookInfo.kind
            if (hookInfo.canPost != null) canPost = hookInfo.canPost
            if (hookInfo.description.isNotBlank()) description = hookInfo.description
        }

        val normalizedId = if (isSaved) LocalFileDatabase.CHAT_ID_SAVED_MESSAGES else chat.id

        return TelegramChatMetadata(
            chatId = chat.id,
            title = if (isSaved) "Saved Messages" else chat.title.ifBlank { "Chat ${chat.id}" },
            username = hookInfo?.username.orEmpty(),
            description = description,
            avatarLocalPath = hookInfo?.avatarLocalPath.orEmpty(),
            memberCount = hookInfo?.memberCount ?: 0,
            kind = kind,
            isForum = isForum,
            isArchived = isArchived,
            isSavedMessages = isSaved,
            canPost = canPost,
            isIndexedInDb = normalizedId in indexedIds || chat.id in indexedIds,
            isRegisteredSource = normalizedId in registeredIds || chat.id in registeredIds,
            isActiveStorage = activeStorageId == chat.id || (isSaved && activeStorageId == LocalFileDatabase.CHAT_ID_SAVED_MESSAGES),
            isNexoraTagged = isNexora
        )
    }

    private fun applySearchAndSort(list: List<TelegramChatMetadata>, query: String): List<TelegramChatMetadata> {
        val clean = query.trim()
        val filtered = if (clean.isEmpty()) {
            list
        } else {
            list.filter {
                it.title.contains(clean, ignoreCase = true) ||
                    it.username.contains(clean, ignoreCase = true) ||
                    it.chatId.toString().contains(clean) ||
                    it.description.contains(clean, ignoreCase = true)
            }
        }
        return filtered.sortedWith(
            compareByDescending<TelegramChatMetadata> { it.isActiveStorage }
                .thenByDescending { it.isSavedMessages }
                .thenByDescending { it.isNexoraTagged }
                .thenByDescending { it.canPost }
                .thenBy { it.title.lowercase(Locale.US) }
        )
    }

    override fun loadForumTopics(chatId: Long, query: String, limit: Int): List<TelegramForumTopic> {
        ensureReady()
        val topics = TdClient.call(
            TdApi.GetForumTopics(chatId, query.trim(), 0, 0L, 0, limit.coerceIn(1, 100)),
            60
        ).topics
        return topics.mapIndexed { idx, topic ->
            nativeExtensionHook.inspectForumTopicDetails(topic, idx + 1)
        }
    }

    override fun loadTopicMessages(
        chatId: Long,
        topicId: Long,
        fromMessageId: Long,
        limit: Int
    ): TopicMessagesHookResult {
        ensureReady()
        return nativeExtensionHook.fetchTopicMessages(chatId, topicId, fromMessageId, limit)
    }

    override fun importForumTopicsAsFolders(chatId: Long, selectedTopics: List<TelegramForumTopic>?): Int {
        val topics = selectedTopics ?: loadForumTopics(chatId)
        val dbChatId = mapToDbChatId(chatId)
        var imported = 0
        for (topic in topics) {
            val clean = LocalFileDatabase.normalizeFolderPath(topic.name)
            if (clean.isNotEmpty()) {
                db.createVirtualFolder(dbChatId, clean)
                imported++
            }
        }
        if (imported > 0) {
            db.recordActivity(
                chatId = dbChatId,
                action = "import_forum_topics",
                targetName = "$imported forum topic(s)",
                detail = JSONObject().put("telegram_chat_id", chatId).put("count", imported)
            )
            AppLog.ok("Imported $imported forum topic(s) into virtual folders for chat $dbChatId")
        }
        return imported
    }

    override fun verifyPostingAllowed(chat: TelegramChatMetadata): Result<Unit> {
        if (!chat.canPost) {
            return Result.failure(
                SecurityException("Read-only chat: you do not have posting permission in '${chat.title}'.")
            )
        }
        return Result.success(Unit)
    }

    override fun indexChatIntoLocalDb(chatId: Long): Int {
        ensureReady()
        val selfChatId = runCatching { resolveSavedMessagesChatId() }.getOrDefault(0L)
        val tdChatId = if (chatId == LocalFileDatabase.CHAT_ID_SAVED_MESSAGES) selfChatId else chatId
        val dbChatId = if (selfChatId != 0L && chatId == selfChatId) LocalFileDatabase.CHAT_ID_SAVED_MESSAGES else chatId

        val seen = HashSet<Long>()
        val collected = ArrayList<TdApi.Message>()
        var from = 0L
        var pages = 0
        while (pages++ < 50) {
            val page = TdClient.call(TdApi.GetChatHistory(tdChatId, from, 0, 100, false), 90)
            if (page.messages.isEmpty()) break
            var added = 0
            for (msg in page.messages) {
                if (seen.add(msg.id)) {
                    collected += msg
                    added++
                }
            }
            if (added == 0) break
            from = page.messages.minOf { it.id }
        }

        var indexedCount = 0
        for (msg in collected) {
            if (upsertMessageToLocalDb(dbChatId, msg)) {
                indexedCount++
            }
        }
        db.markStorageSourceSynced(dbChatId)
        db.recordActivity(
            chatId = dbChatId,
            action = "index_telegram_chat",
            targetName = "Indexed $indexedCount file(s)",
            detail = JSONObject().put("telegram_chat_id", tdChatId).put("count", indexedCount)
        )
        AppLog.ok("Indexed $indexedCount file(s) from Telegram chat $tdChatId")
        return indexedCount
    }

    private fun upsertMessageToLocalDb(dbChatId: Long, message: TdApi.Message): Boolean {
        val file: TdApi.File
        val rawName: String?
        val rawMime: String?
        val captionText: String
        var width = 0
        var height = 0
        var durationMs = 0L

        when (val content = message.content) {
            is TdApi.MessageDocument -> {
                file = content.document.document
                rawName = content.document.fileName
                rawMime = content.document.mimeType
                captionText = content.caption?.text.orEmpty()
            }
            is TdApi.MessageVideo -> {
                file = content.video.video
                rawName = content.video.fileName
                rawMime = content.video.mimeType.orEmpty().ifBlank { "video/mp4" }
                width = content.video.width
                height = content.video.height
                durationMs = content.video.duration.toLong() * 1000L
                captionText = content.caption?.text.orEmpty()
            }
            is TdApi.MessageAudio -> {
                file = content.audio.audio
                rawName = content.audio.fileName
                rawMime = content.audio.mimeType.orEmpty().ifBlank { "audio/mpeg" }
                durationMs = content.audio.duration.toLong() * 1000L
                captionText = content.caption?.text.orEmpty()
            }
            is TdApi.MessagePhoto -> {
                val best = content.photo.sizes.maxByOrNull { it.width.toLong() * it.height } ?: return false
                file = best.photo
                rawName = "photo-${message.id}.jpg"
                rawMime = "image/jpeg"
                width = best.width
                height = best.height
                captionText = content.caption?.text.orEmpty()
            }
            else -> return false
        }

        val parsed = NexoraCaption.parse(captionText)
        if (parsed.chunkGroup != null && parsed.chunkIndex > 1) {
            // Chunk parts are represented by chunk 1 head entry
            return false
        }

        val name = parsed.fileName?.takeIf { it.isNotBlank() }
            ?: rawName.orEmpty().ifBlank { "telegram-file-${message.id}" }
        val size = when {
            parsed.chunkTotalSize > 0L -> parsed.chunkTotalSize
            file.size > 0L -> file.size
            else -> file.expectedSize
        }
        val tsMs = message.date.toLong() * 1000L
        val folder = parsed.folder ?: dateFolderWib(tsMs)

        val rowId = db.upsertFileRecord(
            chatId = dbChatId,
            uniqueKey = "td:$dbChatId:${message.id}",
            tdMessageId = message.id,
            tdFileId = file.id,
            folderPath = folder,
            name = name,
            mimeType = rawMime.orEmpty().ifBlank { LocalFileDatabase.mimeForName(name) },
            sizeBytes = size,
            sha256 = parsed.sha256.orEmpty(),
            width = width,
            height = height,
            durationMs = durationMs,
            localPath = file.local?.path.orEmpty(),
            source = "tdlib",
            createdAtMs = tsMs,
            modifiedAtMs = tsMs,
            importedAtMs = System.currentTimeMillis()
        )
        if (!parsed.chunkGroup.isNullOrBlank() && rowId > 0L) {
            db.updateFileUploadResult(
                fileId = rowId,
                tdMessageId = message.id,
                tdFileId = file.id,
                sha256 = parsed.sha256.orEmpty(),
                chunkGroup = parsed.chunkGroup,
                chunkTotal = parsed.chunkTotal,
                chunkSizeBytes = if (parsed.chunkTotalSize > 0L) parsed.chunkTotalSize else size
            )
        }
        if (parsed.trashedAt > 0L && rowId > 0L) {
            db.moveToTrash(rowId)
        }
        return true
    }

    override fun addStorageSource(chat: TelegramChatMetadata, activate: Boolean): TdStorageTarget {
        verifyPostingAllowed(chat).getOrThrow()
        val dbChatId = if (chat.isSavedMessages) LocalFileDatabase.CHAT_ID_SAVED_MESSAGES else chat.chatId
        val dbKind = when (chat.kind) {
            TelegramChatKind.SAVED_MESSAGES -> LocalFileDatabase.SOURCE_SAVED_MESSAGES
            TelegramChatKind.CHANNEL -> LocalFileDatabase.SOURCE_CHANNEL
            TelegramChatKind.FORUM_GROUP, TelegramChatKind.SUPERGROUP -> LocalFileDatabase.SOURCE_SUPERGROUP
            TelegramChatKind.BASIC_GROUP -> "basic_group"
            TelegramChatKind.PRIVATE -> "private_chat"
            else -> LocalFileDatabase.SOURCE_CHANNEL
        }
        db.upsertStorageSource(dbChatId, chat.title, dbKind, activate = activate)
        AppLog.ok("Registered storage source: ${chat.title} ($dbChatId)")
        return TdStorageTarget(
            chatId = dbChatId,
            title = chat.title,
            isSavedMessages = chat.isSavedMessages,
            canPost = chat.canPost
        )
    }

    /**
     * Removes a chat source from NEXORA CLOUD's local SQLite database only.
     * Never deletes or modifies any messages on Telegram servers.
     */
    override fun removeStorageSourceFromNexora(chatId: Long): Boolean {
        val removed = db.removeStorageSource(chatId, clearLocalCache = true)
        if (removed) {
            AppLog.info("Removed storage source $chatId from NEXORA local database (Telegram messages untouched).")
        }
        return removed
    }

    /**
     * Downloads a Telegram TDLib file into [destinationFile] for media/document preview playback.
     * Uses only verified [TdApi.DownloadFile], [TdApi.CancelDownloadFile], and [TdApi.DeleteFile].
     */
    fun downloadPreviewToCache(
        fileId: Int,
        destinationFile: File,
        expectedSizeBytes: Long = 0L,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): File {
        require(fileId != 0) { "File has no Telegram TDLib fileId." }
        ensureReady()
        destinationFile.parentFile?.mkdirs()
        if (destinationFile.isFile && destinationFile.length() > 0L) {
            return destinationFile
        }
        downloadProgress[fileId] = { done, total ->
            onProgress(done, maxOf(total, expectedSizeBytes))
        }
        return try {
            val tdFile = TdClient.call(TdApi.DownloadFile(fileId, 32, 0L, 0L, true), 6L * 3600L)
            val localPath = tdFile.local?.path.orEmpty()
            if (!tdFile.local.isDownloadingCompleted || localPath.isBlank()) {
                throw IOException("Telegram TDLib preview download did not complete.")
            }
            val sourceFile = File(localPath)
            if (!sourceFile.isFile) {
                throw IOException("TDLib downloaded file missing on disk.")
            }
            val tmp = File(destinationFile.parentFile, "${destinationFile.name}.tmp")
            sourceFile.inputStream().use { input ->
                tmp.outputStream().use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            }
            if (destinationFile.exists()) destinationFile.delete()
            if (!tmp.renameTo(destinationFile)) {
                tmp.copyTo(destinationFile, overwrite = true)
                tmp.delete()
            }
            // Free TDLib's internal cache duplicate while keeping message intact on Telegram
            runCatching { TdClient.call(TdApi.DeleteFile(fileId)) }
            destinationFile
        } catch (e: InterruptedException) {
            runCatching { TdClient.send(TdApi.CancelDownloadFile(fileId, false)) }
            throw e
        } finally {
            downloadProgress.remove(fileId)
        }
    }

    fun cancelPreviewDownload(fileId: Int) {
        if (fileId != 0 && isNativeTdLibLinked() && TdClient.isReady) {
            downloadProgress.remove(fileId)
            runCatching { TdClient.send(TdApi.CancelDownloadFile(fileId, false)) }
        }
    }

    /**
     * Best-effort server-side copy of Telegram messages across chats via [TdApi.ForwardMessages]
     * (sendCopy = true) when TDLib is linked and authenticated.
     */
    fun forwardMessagesBetweenChats(
        sourceDbChatId: Long,
        targetDbChatId: Long,
        messageIds: LongArray
    ): Result<Int> = runCatching {
        if (messageIds.isEmpty()) return@runCatching 0
        ensureReady()
        val selfChatId = runCatching { resolveSavedMessagesChatId() }.getOrDefault(0L)
        val srcTdChat = if (sourceDbChatId == LocalFileDatabase.CHAT_ID_SAVED_MESSAGES) selfChatId else sourceDbChatId
        val dstTdChat = if (targetDbChatId == LocalFileDatabase.CHAT_ID_SAVED_MESSAGES) selfChatId else targetDbChatId
        require(srcTdChat != 0L && dstTdChat != 0L) { "Unable to resolve Telegram chat IDs." }
        val forwarded = TdClient.call(
            TdApi.ForwardMessages(dstTdChat, null, srcTdChat, messageIds, null, true, false),
            120
        ).messages
        forwarded.count { it != null }
    }

    /**
     * Uploads [file] to Telegram storage [dbChatId] with virtual [folderPath] and SHA-256 caption metadata.
     * Enforces Telegram's 2000 MiB per-document ceiling and splits larger files using [chunkSizeBytes]
     * with pause/resume chunk tracking stored in [PREFS_CHUNK_RESUME].
     */
    fun uploadFileToStorage(
        dbChatId: Long,
        file: File,
        displayName: String,
        folderPath: String,
        precomputedSha256: String = "",
        chunkSizeBytes: Long = DEFAULT_CHUNK_BYTES,
        resumeHook: TdResumeHook? = null,
        onProgress: (bytesDone: Long, bytesTotal: Long, chunkIndex: Int, chunkTotal: Int, chunkGroup: String) -> Unit = { _, _, _, _, _ -> }
    ): TdUploadResult {
        ensureReady()
        require(file.isFile && file.canRead()) { "Source file is missing or unreadable." }
        val totalSize = file.length()
        require(totalSize > 0L) { "Cannot upload an empty (0 byte) file to Telegram." }

        val clampedChunkBytes = chunkSizeBytes.coerceIn(MIN_CHUNK_BYTES, TELEGRAM_MAX_PART_BYTES)
        val selfChatId = runCatching { resolveSavedMessagesChatId() }.getOrDefault(0L)
        val tdChatId = if (dbChatId == LocalFileDatabase.CHAT_ID_SAVED_MESSAGES) selfChatId else dbChatId
        require(tdChatId != 0L) { "Unable to resolve Telegram storage chat ID." }

        val cleanFolder = LocalFileDatabase.normalizeFolderPath(folderPath)
        val cleanName = displayName.trim().ifBlank { file.name }
        val sha = precomputedSha256.trim().ifBlank { sha256Hex(file) }

        if (totalSize <= clampedChunkBytes && totalSize <= TELEGRAM_MAX_PART_BYTES) {
            onProgress(0L, totalSize, 1, 1, "")
            val caption = NexoraCaption(
                folder = cleanFolder,
                fileName = cleanName,
                sha256 = sha,
                trashedAt = 0L,
                chunkGroup = null,
                chunkIndex = 0,
                chunkTotal = 0,
                chunkTotalSize = 0L
            )
            val sent = sendDocument(tdChatId, file, caption.render()) { sentBytes ->
                onProgress(sentBytes.coerceAtMost(totalSize), totalSize, 1, 1, "")
            }
            val uploadedFileId = extractDocumentFileId(sent)
            onProgress(totalSize, totalSize, 1, 1, "")
            return TdUploadResult(
                headMessageId = sent.id,
                tdFileId = uploadedFileId,
                sha256 = sha,
                chunkGroup = "",
                chunkTotal = 1,
                chunkSizeBytes = clampedChunkBytes
            )
        }

        // Chunked multi-part upload
        val count = ((totalSize + clampedChunkBytes - 1L) / clampedChunkBytes).toInt().coerceAtLeast(1)
        val sentIds = ArrayList<Long>()
        var headFileId = 0
        var group = UUID.randomUUID().toString().replace("-", "").take(10)

        resumeHook?.let { hook ->
            runCatching {
                val raw = chunkPrefs.getString(hook.key, null) ?: return@runCatching
                val obj = JSONObject(raw)
                if (
                    obj.optString("sha") == sha &&
                    obj.optInt("count") == count &&
                    obj.optLong("chat") == tdChatId &&
                    obj.optString("folder") == cleanFolder &&
                    obj.optLong("chunkSize") == clampedChunkBytes
                ) {
                    val arr = obj.getJSONArray("sent")
                    for (i in 0 until arr.length()) {
                        sentIds += arr.getLong(i)
                    }
                    headFileId = obj.optInt("headFileId", 0)
                    group = obj.optString("group", group).ifBlank { group }
                }
            }
        }

        val chunkStageDir = File(File(context.cacheDir, "td_chunks"), group).apply { mkdirs() }
        var uploadedBytes = sentIds.size.toLong() * clampedChunkBytes

        fun saveResumeState() {
            val hook = resumeHook ?: return
            chunkPrefs.edit().putString(
                hook.key,
                JSONObject()
                    .put("sha", sha)
                    .put("count", count)
                    .put("chat", tdChatId)
                    .put("folder", cleanFolder)
                    .put("chunkSize", clampedChunkBytes)
                    .put("group", group)
                    .put("headFileId", headFileId)
                    .put("sent", JSONArray(sentIds))
                    .toString()
            ).apply()
        }

        try {
            file.inputStream().buffered().use { input ->
                var skip = uploadedBytes
                val skipBuf = ByteArray(256 * 1024)
                while (skip > 0L) {
                    val n = input.read(skipBuf, 0, minOf(skipBuf.size.toLong(), skip).toInt())
                    if (n < 0) throw IOException("Source file shrunk while resuming chunked upload.")
                    skip -= n
                }
                onProgress(uploadedBytes.coerceAtMost(totalSize), totalSize, sentIds.size.coerceAtLeast(1), count, group)

                for (partIndex in (sentIds.size + 1)..count) {
                    val partSize = minOf(clampedChunkBytes, totalSize - (partIndex - 1L) * clampedChunkBytes)
                    require(partSize <= TELEGRAM_MAX_PART_BYTES) {
                        "Chunk part size (${partSize / (1024 * 1024)} MiB) exceeds Telegram API 2000 MiB limit."
                    }
                    val partFile = File(chunkStageDir, "${cleanName.replace('/', '_')}.part${partIndex.toString().padStart(3, '0')}")
                    copyExactly(input, partFile, partSize)
                    try {
                        val caption = NexoraCaption(
                            folder = cleanFolder,
                            fileName = cleanName,
                            sha256 = sha,
                            trashedAt = 0L,
                            chunkGroup = group,
                            chunkIndex = partIndex,
                            chunkTotal = count,
                            chunkTotalSize = totalSize
                        )
                        val baseOffset = uploadedBytes
                        val sent = sendDocument(tdChatId, partFile, caption.render()) { sentInPart ->
                            onProgress((baseOffset + sentInPart).coerceAtMost(totalSize), totalSize, partIndex, count, group)
                        }
                        if (sentIds.isEmpty()) {
                            headFileId = extractDocumentFileId(sent)
                        }
                        sentIds += sent.id
                        saveResumeState()
                    } finally {
                        partFile.delete()
                    }
                    uploadedBytes += partSize
                }
            }
            resumeHook?.let { chunkPrefs.edit().remove(it.key).apply() }
            onProgress(totalSize, totalSize, count, count, group)
            return TdUploadResult(
                headMessageId = sentIds.first(),
                tdFileId = headFileId,
                sha256 = sha,
                chunkGroup = group,
                chunkTotal = count,
                chunkSizeBytes = clampedChunkBytes
            )
        } catch (e: Throwable) {
            if (resumeHook != null && resumeHook.isPaused()) {
                saveResumeState()
            } else {
                if (sentIds.isNotEmpty() && TdClient.isReady) {
                    runCatching { TdClient.call(TdApi.DeleteMessages(tdChatId, sentIds.toLongArray(), true), 45) }
                }
                resumeHook?.let { chunkPrefs.edit().remove(it.key).apply() }
            }
            throw e
        } finally {
            chunkStageDir.deleteRecursively()
        }
    }

    fun discardChunkResume(key: String) {
        val raw = chunkPrefs.getString(key, null) ?: return
        chunkPrefs.edit().remove(key).apply()
        runCatching {
            val obj = JSONObject(raw)
            val chat = obj.optLong("chat", 0L)
            val arr = obj.optJSONArray("sent") ?: return@runCatching
            val ids = LongArray(arr.length()) { arr.getLong(it) }
            if (chat != 0L && ids.isNotEmpty() && TdClient.isReady) {
                TdClient.call(TdApi.DeleteMessages(chat, ids, true), 45)
            }
        }
    }

    private fun sendDocument(
        tdChatId: Long,
        file: File,
        caption: String,
        onSentBytes: (Long) -> Unit
    ): TdApi.Message {
        val document = TdApi.InputDocument(TdApi.InputFileLocal(file.absolutePath), null, false)
        val content = TdApi.InputMessageDocument(
            document,
            TdApi.FormattedText(caption, emptyArray<TdApi.TextEntity>())
        )
        val pending = TdClient.call(TdApi.SendMessage(tdChatId, null, null, null, null, content), 60)
        val docFileId = extractDocumentFileId(pending).takeIf { it != 0 } ?: -1
        val waiter = SendWaiter(docFileId, onSentBytes)
        sendWaiters[pending.id] = waiter
        earlyOutcomes.remove(pending.id)?.let { waiter.finish(it) }
        try {
            waiter.await()
        } catch (e: InterruptedException) {
            runCatching { TdClient.send(TdApi.DeleteMessages(tdChatId, longArrayOf(pending.id), true)) }
            throw e
        } finally {
            sendWaiters.remove(pending.id)
        }
        val result = waiter.outcome ?: throw IOException("Unknown Telegram upload result.")
        result.error?.let { throw TdException(400, it) }
        return result.message ?: throw IOException("Telegram did not confirm uploaded message.")
    }

    private fun extractDocumentFileId(message: TdApi.Message): Int {
        return when (val content = message.content) {
            is TdApi.MessageDocument -> content.document.document.id
            is TdApi.MessageVideo -> content.video.video.id
            is TdApi.MessageAudio -> content.audio.audio.id
            is TdApi.MessagePhoto -> content.photo.sizes.maxByOrNull { it.width.toLong() * it.height }?.photo?.id ?: 0
            else -> 0
        }
    }

    /**
     * Downloads a single-part or multi-chunk Telegram document from [record] into [output]
     * while calculating SHA-256 and reporting real bytes + chunk indices.
     */
    fun downloadFileToOutputStream(
        record: IndexedFileRecord,
        output: OutputStream,
        onProgress: (bytesDone: Long, bytesTotal: Long, chunkIndex: Int, chunkTotal: Int) -> Unit = { _, _, _, _ -> }
    ): TdDownloadResult {
        ensureReady()
        val selfChatId = runCatching { resolveSavedMessagesChatId() }.getOrDefault(0L)
        val tdChatId = if (record.chatId == LocalFileDatabase.CHAT_ID_SAVED_MESSAGES) selfChatId else record.chatId
        require(tdChatId != 0L) { "Unable to resolve Telegram storage chat ID." }

        val parts: List<Pair<Int, Long>> = if (record.chunkGroup.isNotBlank() && record.chunkTotal > 1) {
            discoverChunkParts(tdChatId, record.chunkGroup, record.chunkTotal)
        } else {
            val fid = resolveFileIdForMessage(tdChatId, record.tdMessageId, record.tdFileId)
            require(fid != 0) { "Telegram TDLib fileId is unavailable for '${record.name}'." }
            listOf(fid to record.sizeBytes.coerceAtLeast(1L))
        }

        val totalExpected = maxOf(record.sizeBytes, parts.sumOf { it.second })
        val digest = MessageDigest.getInstance("SHA-256")
        var copiedSoFar = 0L
        val chunkCount = parts.size

        for ((index, pair) in parts.withIndex()) {
            val partFileId = pair.first
            val partApproxSize = pair.second
            val baseBytes = copiedSoFar
            val localPath = fetchTdFile(partFileId) { downloadedBytes ->
                onProgress(
                    (baseBytes + downloadedBytes).coerceAtMost(totalExpected),
                    totalExpected,
                    index + 1,
                    chunkCount
                )
            }
            val src = File(localPath)
            if (!src.isFile) {
                throw IOException("Downloaded TDLib file missing on disk (part ${index + 1}/$chunkCount).")
            }
            src.inputStream().buffered().use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    output.write(buf, 0, n)
                    digest.update(buf, 0, n)
                    copiedSoFar += n
                }
            }
            runCatching { TdClient.call(TdApi.DeleteFile(partFileId)) }
            onProgress(copiedSoFar.coerceAtMost(totalExpected), maxOf(totalExpected, copiedSoFar), index + 1, chunkCount)
        }
        output.flush()

        val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
        val expectedSha = record.sha256.trim().lowercase(Locale.US)
        val verified = expectedSha.length == 64
        val matches = !verified || actualSha.equals(expectedSha, ignoreCase = true)

        return TdDownloadResult(
            bytesCopied = copiedSoFar,
            actualSha256 = actualSha,
            expectedSha256 = expectedSha,
            sha256Verified = verified,
            sha256Matches = matches
        )
    }

    private fun resolveFileIdForMessage(tdChatId: Long, messageId: Long, fallbackFileId: Int): Int {
        if (fallbackFileId != 0) return fallbackFileId
        if (messageId == 0L) return 0
        val page = runCatching {
            TdClient.call(TdApi.GetChatHistory(tdChatId, messageId, -1, 5, false), 45)
        }.getOrNull() ?: return 0
        val match = page.messages.firstOrNull { it.id == messageId } ?: return 0
        return extractDocumentFileId(match)
    }

    private fun discoverChunkParts(tdChatId: Long, chunkGroup: String, expectedTotal: Int): List<Pair<Int, Long>> {
        val found = HashMap<Int, Pair<Int, Long>>()
        var from = 0L
        val seen = HashSet<Long>()
        var pages = 0
        while (pages++ < 60 && found.size < expectedTotal) {
            val page = TdClient.call(TdApi.GetChatHistory(tdChatId, from, 0, 100, false), 60)
            if (page.messages.isEmpty()) break
            var added = 0
            for (msg in page.messages) {
                if (!seen.add(msg.id)) continue
                added++
                val captionText = when (val c = msg.content) {
                    is TdApi.MessageDocument -> c.caption?.text.orEmpty()
                    is TdApi.MessageVideo -> c.caption?.text.orEmpty()
                    is TdApi.MessageAudio -> c.caption?.text.orEmpty()
                    else -> ""
                }
                if (captionText.isBlank()) continue
                val cap = NexoraCaption.parse(captionText)
                if (cap.chunkGroup == chunkGroup && cap.chunkIndex in 1..expectedTotal) {
                    val fid = extractDocumentFileId(msg)
                    val sz = when (val c = msg.content) {
                        is TdApi.MessageDocument -> maxOf(c.document.document.size, c.document.document.expectedSize)
                        else -> 0L
                    }
                    if (fid != 0) {
                        found[cap.chunkIndex] = fid to sz
                    }
                }
            }
            if (added == 0) break
            from = page.messages.minOf { it.id }
        }
        if (found.size < expectedTotal) {
            throw IOException("Incomplete chunk group '$chunkGroup': found ${found.size} of $expectedTotal parts in Telegram chat.")
        }
        return (1..expectedTotal).map { idx -> found[idx]!! }
    }

    private fun fetchTdFile(fileId: Int, onBytes: (Long) -> Unit): String {
        downloadProgress[fileId] = { done, _ -> onBytes(done) }
        return try {
            val tdFile = TdClient.call(TdApi.DownloadFile(fileId, 32, 0L, 0L, true), 6L * 3600L)
            if (!tdFile.local.isDownloadingCompleted || tdFile.local.path.isNullOrEmpty()) {
                throw IOException("Telegram TDLib download did not complete.")
            }
            tdFile.local.path
        } catch (e: InterruptedException) {
            runCatching { TdClient.send(TdApi.CancelDownloadFile(fileId, false)) }
            throw e
        } finally {
            downloadProgress.remove(fileId)
        }
    }

    /**
     * Best-effort deletion of Telegram messages via [TdApi.DeleteMessages] when TDLib is linked & ready.
     */
    fun deleteTelegramMessages(dbChatId: Long, messageIds: LongArray): Result<Unit> = runCatching {
        if (messageIds.isEmpty()) return@runCatching Unit
        ensureReady()
        val selfChatId = runCatching { resolveSavedMessagesChatId() }.getOrDefault(0L)
        val tdChat = if (dbChatId == LocalFileDatabase.CHAT_ID_SAVED_MESSAGES) selfChatId else dbChatId
        require(tdChat != 0L) { "Unable to resolve Telegram chat ID." }
        TdClient.call(TdApi.DeleteMessages(tdChat, messageIds, true), 60)
        Unit
    }

    private fun mapToDbChatId(telegramChatId: Long): Long {
        val self = runCatching { resolveSavedMessagesChatId() }.getOrDefault(0L)
        return if (self != 0L && telegramChatId == self) LocalFileDatabase.CHAT_ID_SAVED_MESSAGES else telegramChatId
    }

    fun onLoggedOut() {
        prefs.edit().clear().apply()
        chunkPrefs.edit().clear().apply()
        meId = 0L
        savedMessagesChatId = 0L
        sendWaiters.clear()
        earlyOutcomes.clear()
        downloadProgress.clear()
        synchronized(chatCacheLock) {
            cachedMainChats = emptyList()
            allMainChatsLoadedFromTelegram = false
        }
    }

    private fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buf = ByteArray(256 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun copyExactly(input: InputStream, target: File, bytes: Long) {
        target.outputStream().buffered().use { out ->
            val buf = ByteArray(256 * 1024)
            var remaining = bytes
            while (remaining > 0L) {
                val n = input.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
                if (n < 0) throw IOException("Unexpected EOF while splitting upload chunk.")
                out.write(buf, 0, n)
                remaining -= n
            }
        }
    }

    companion object {
        private const val PREFS_NAME = "nexora_tdlib_cloud"
        private const val PREFS_CHUNK_RESUME = "nexora_chunk_resume"
        private const val KEY_OWNER_USER_ID = "owner_user_id"
        const val CHANNEL_MARKER = "NEXORA CLOUD Storage"
        private const val MAX_MAIN_CHATS_FETCH = 5000
        const val MIN_CHUNK_BYTES = 50L * 1024L * 1024L
        const val DEFAULT_CHUNK_BYTES = 1900L * 1024L * 1024L
        const val TELEGRAM_MAX_PART_BYTES = 2000L * 1024L * 1024L

        @Volatile
        private var instance: TdCloud? = null

        fun get(context: Context): TdCloud = instance ?: synchronized(this) {
            instance ?: TdCloud(context.applicationContext).also { instance = it }
        }

        private fun dateFolderWib(millis: Long): String {
            val fmt = SimpleDateFormat("yyyy/MM/dd", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("Asia/Jakarta")
            }
            return runCatching { fmt.format(Date(millis)) }.getOrDefault("")
        }
    }
}
