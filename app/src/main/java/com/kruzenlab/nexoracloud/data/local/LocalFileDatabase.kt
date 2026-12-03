package com.kruzenlab.nexoracloud.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.documentfile.provider.DocumentFile
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

object FileCategory {
    const val IMAGE = "image"
    const val VIDEO = "video"
    const val AUDIO = "audio"
    const val DOCUMENT = "document"
    const val ARCHIVE = "archive"
    const val OTHER = "other"
}

object TransferStatus {
    const val QUEUED = "QUEUED"
    const val RUNNING = "RUNNING"
    const val PAUSED = "PAUSED"
    const val COMPLETED = "COMPLETED"
    const val FAILED = "FAILED"
    const val CANCELLED = "CANCELLED"
}

data class StorageSourceRecord(
    val chatId: Long,
    val title: String,
    val kind: String,
    val isActive: Boolean,
    val addedAtMs: Long,
    val addedAtWib: String,
    val lastSyncedAt: Long
)

data class VirtualFolderRecord(
    val id: Long,
    val chatId: Long,
    val path: String,
    val parentPath: String,
    val name: String,
    val createdAtMs: Long,
    val createdAtWib: String
)

data class IndexedFileRecord(
    val id: Long,
    val chatId: Long,
    val uniqueKey: String,
    val tdMessageId: Long,
    val tdFileId: Int,
    val folderPath: String,
    val name: String,
    val mimeType: String,
    val category: String,
    val sizeBytes: Long,
    val sha256: String,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val localPath: String,
    val contentUri: String,
    val source: String,
    val createdAtMs: Long,
    val modifiedAtMs: Long,
    val importedAtMs: Long,
    val timestampWib: String,
    val isTrashed: Boolean,
    val trashedAtMs: Long,
    val isFavorite: Boolean = false,
    val isStarred: Boolean = false,
    val isArchived: Boolean = false,
    val chunkGroup: String = "",
    val chunkTotal: Int = 0,
    val chunkSizeBytes: Long = 0L
)

enum class DriveCategoryFilter(val label: String) {
    ALL("All Files"),
    RECENT("Recent"),
    FAVORITES("Favorites"),
    STARRED("Starred"),
    ARCHIVED("Archived"),
    LABELS("Labels"),
    IMAGES("Images"),
    VIDEOS("Videos"),
    AUDIO("Audio"),
    DOCUMENTS("Documents"),
    ARCHIVES("Archives"),
    OTHER("Other Files"),
    TRASH("Trash")
}

enum class DriveSortField(val label: String) {
    DATE("Date"),
    NAME("Name"),
    SIZE("Size"),
    TYPE("Type")
}

data class CategoryMetric(
    val category: String,
    val label: String,
    val count: Long,
    val bytes: Long
)

data class StorageOverviewStats(
    val chatId: Long,
    val totalFiles: Long,
    val totalBytes: Long,
    val totalFolders: Long,
    val favoriteCount: Long,
    val trashCount: Long,
    val images: CategoryMetric,
    val videos: CategoryMetric,
    val audio: CategoryMetric,
    val documents: CategoryMetric,
    val archives: CategoryMetric
) {
    val breakdownList: List<CategoryMetric>
        get() = listOf(images, videos, audio, documents, archives)
}

data class TransferRecord(
    val id: Long,
    val chatId: Long,
    val fileName: String,
    val direction: String,
    val status: String,
    val progress: Int,
    val bytesDone: Long,
    val bytesTotal: Long,
    val folderPath: String,
    val localUri: String,
    val workId: String,
    val message: String,
    val createdAtMs: Long,
    val finishedAtMs: Long?,
    val timestampWib: String,
    val fileId: Long = 0L,
    val mimeType: String = "application/octet-stream",
    val sha256: String = "",
    val startedAtMs: Long = 0L,
    val speedBps: Long = 0L,
    val chunkGroup: String = "",
    val chunkIndex: Int = 0,
    val chunkTotal: Int = 0,
    val chunkSizeBytes: Long = 0L,
    val treeUri: String = "",
    val errorDetail: String = ""
) {
    fun elapsedMs(nowMs: Long = System.currentTimeMillis()): Long {
        val start = if (startedAtMs > 0L) startedAtMs else createdAtMs
        val end = finishedAtMs ?: nowMs
        return (end - start).coerceAtLeast(0L)
    }

    val etaSeconds: Long
        get() {
            if (status != TransferStatus.RUNNING || speedBps <= 0L || bytesTotal <= bytesDone) return -1L
            return ((bytesTotal - bytesDone) / speedBps).coerceAtLeast(0L)
        }
}

data class TransferSummary(
    val activeCount: Int,
    val queuedCount: Int,
    val runningCount: Int,
    val pausedCount: Int,
    val completedCount: Int,
    val failedCount: Int,
    val activeItems: List<TransferRecord>
)

data class ActivityRecord(
    val id: Long,
    val chatId: Long,
    val action: String,
    val targetName: String,
    val detailJson: String,
    val createdAtMs: Long,
    val timestampWib: String
)

data class LabelRecord(
    val id: Long,
    val chatId: Long,
    val name: String,
    val colorHex: String,
    val createdAtMs: Long
)

data class LocalSearchCriteria(
    val query: String = "",
    val extension: String = "",
    val mimeFilter: String = "",
    val minSizeBytes: Long? = null,
    val maxSizeBytes: Long? = null,
    val dateFromMs: Long? = null,
    val dateToMs: Long? = null,
    val chatIdFilter: Long? = null,
    val folderPathFilter: String = "",
    val favoritesOnly: Boolean = false,
    val labelId: Long? = null,
    val labelName: String = "",
    val duplicatesOnly: Boolean = false,
    val includeTrashed: Boolean = false,
    val sortBy: DriveSortField = DriveSortField.DATE,
    val ascending: Boolean = false,
    val limit: Int = 500
)

data class SourceStorageAnalysis(
    val source: StorageSourceRecord,
    val overview: StorageOverviewStats,
    val otherMetric: CategoryMetric,
    val starredCount: Long,
    val archivedCount: Long,
    val duplicateFileCount: Long,
    val duplicateReclaimableBytes: Long
)

data class GlobalStorageAnalysis(
    val totalSources: Int,
    val totalFiles: Long,
    val totalBytes: Long,
    val totalFolders: Long,
    val totalFavorites: Long,
    val totalTrashed: Long,
    val categoryTotals: List<CategoryMetric>,
    val perSource: List<SourceStorageAnalysis>,
    val largestFiles: List<IndexedFileRecord>
)

data class DuplicateGroup(
    val sha256: String,
    val fileSizeBytes: Long,
    val totalGroupBytes: Long,
    val reclaimableBytes: Long,
    val files: List<IndexedFileRecord>
)

data class BackupRestoreCounts(
    val sourcesRestored: Int,
    val foldersRestored: Int,
    val filesRestored: Int,
    val favoritesRestored: Int,
    val labelsRestored: Int,
    val labelLinksRestored: Int,
    val settingsRestored: Int
)

data class DatabaseMaintenanceStats(
    val dbSizeBytes: Long,
    val sourcesCount: Long,
    val foldersCount: Long,
    val filesCount: Long,
    val favoritesCount: Long,
    val labelsCount: Long,
    val transfersCount: Long,
    val activitiesCount: Long,
    val settingsCount: Long
)

/**
 * Isolated local SQLite catalog for NEXORA CLOUD.
 * Scopes files, virtual folders, favorites, labels, trash, transfers, and activity logs
 * strictly by Telegram [chatId] with Asia/Jakarta (WIB) timestamps.
 */
class LocalFileDatabase private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    private val appContext = context.applicationContext
    private val mutationState = MutableStateFlow(0L)
    val mutationTick: StateFlow<Long> = mutationState.asStateFlow()

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE storage_sources (
                chat_id INTEGER PRIMARY KEY,
                title TEXT NOT NULL,
                kind TEXT NOT NULL,
                is_active INTEGER NOT NULL DEFAULT 0,
                added_at_ms INTEGER NOT NULL,
                added_at_wib TEXT NOT NULL,
                last_synced_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE virtual_folders (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                chat_id INTEGER NOT NULL DEFAULT 0,
                path TEXT NOT NULL,
                parent_path TEXT NOT NULL,
                name TEXT NOT NULL,
                created_at_ms INTEGER NOT NULL,
                created_at_wib TEXT NOT NULL,
                UNIQUE(chat_id, path)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE files (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                chat_id INTEGER NOT NULL DEFAULT 0,
                unique_key TEXT NOT NULL UNIQUE,
                td_message_id INTEGER NOT NULL DEFAULT 0,
                td_file_id INTEGER NOT NULL DEFAULT 0,
                folder_path TEXT NOT NULL DEFAULT '',
                name TEXT NOT NULL,
                mime_type TEXT NOT NULL,
                category TEXT NOT NULL,
                size_bytes INTEGER NOT NULL,
                sha256 TEXT NOT NULL DEFAULT '',
                width INTEGER NOT NULL DEFAULT 0,
                height INTEGER NOT NULL DEFAULT 0,
                duration_ms INTEGER NOT NULL DEFAULT 0,
                local_path TEXT NOT NULL DEFAULT '',
                content_uri TEXT NOT NULL DEFAULT '',
                source TEXT NOT NULL DEFAULT 'tdlib',
                created_at_ms INTEGER NOT NULL,
                modified_at_ms INTEGER NOT NULL,
                imported_at_ms INTEGER NOT NULL,
                timestamp_wib TEXT NOT NULL,
                is_trashed INTEGER NOT NULL DEFAULT 0,
                trashed_at_ms INTEGER NOT NULL DEFAULT 0,
                is_starred INTEGER NOT NULL DEFAULT 0,
                is_archived INTEGER NOT NULL DEFAULT 0,
                chunk_group TEXT NOT NULL DEFAULT '',
                chunk_total INTEGER NOT NULL DEFAULT 0,
                chunk_size_bytes INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE favorites (
                file_id INTEGER PRIMARY KEY,
                chat_id INTEGER NOT NULL,
                created_at_ms INTEGER NOT NULL,
                FOREIGN KEY(file_id) REFERENCES files(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE labels (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                chat_id INTEGER NOT NULL,
                name TEXT NOT NULL,
                color_hex TEXT NOT NULL DEFAULT '#505B92',
                created_at_ms INTEGER NOT NULL,
                UNIQUE(chat_id, name)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE file_labels (
                file_id INTEGER NOT NULL,
                label_id INTEGER NOT NULL,
                PRIMARY KEY(file_id, label_id),
                FOREIGN KEY(file_id) REFERENCES files(id) ON DELETE CASCADE,
                FOREIGN KEY(label_id) REFERENCES labels(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE transfers (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                chat_id INTEGER NOT NULL DEFAULT 0,
                file_name TEXT NOT NULL,
                direction TEXT NOT NULL,
                status TEXT NOT NULL,
                progress INTEGER NOT NULL DEFAULT 0,
                bytes_done INTEGER NOT NULL DEFAULT 0,
                bytes_total INTEGER NOT NULL DEFAULT 0,
                folder_path TEXT NOT NULL DEFAULT '',
                local_uri TEXT NOT NULL DEFAULT '',
                work_id TEXT NOT NULL DEFAULT '',
                message TEXT NOT NULL DEFAULT '',
                created_at_ms INTEGER NOT NULL,
                finished_at_ms INTEGER,
                timestamp_wib TEXT NOT NULL,
                file_id INTEGER NOT NULL DEFAULT 0,
                mime_type TEXT NOT NULL DEFAULT 'application/octet-stream',
                sha256 TEXT NOT NULL DEFAULT '',
                started_at_ms INTEGER NOT NULL DEFAULT 0,
                speed_bps INTEGER NOT NULL DEFAULT 0,
                chunk_group TEXT NOT NULL DEFAULT '',
                chunk_index INTEGER NOT NULL DEFAULT 0,
                chunk_total INTEGER NOT NULL DEFAULT 0,
                chunk_size_bytes INTEGER NOT NULL DEFAULT 0,
                tree_uri TEXT NOT NULL DEFAULT '',
                error_detail TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE activity_log (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                chat_id INTEGER NOT NULL DEFAULT 0,
                action TEXT NOT NULL,
                target_name TEXT NOT NULL,
                detail_json TEXT NOT NULL DEFAULT '{}',
                created_at_ms INTEGER NOT NULL,
                timestamp_wib TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE app_settings (
                key TEXT PRIMARY KEY,
                value TEXT NOT NULL,
                updated_at_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL("CREATE INDEX idx_files_chat_active ON files(chat_id, is_trashed, imported_at_ms DESC)")
        db.execSQL("CREATE INDEX idx_files_chat_folder ON files(chat_id, folder_path, is_trashed)")
        db.execSQL("CREATE INDEX idx_files_chat_cat ON files(chat_id, category, is_trashed)")
        db.execSQL("CREATE INDEX idx_files_sha ON files(chat_id, sha256)")
        db.execSQL("CREATE INDEX idx_folders_chat_parent ON virtual_folders(chat_id, parent_path)")
        db.execSQL("CREATE INDEX idx_transfers_chat_status ON transfers(chat_id, status, id DESC)")
        db.execSQL("CREATE INDEX idx_activity_chat_time ON activity_log(chat_id, id DESC)")

        seedDefaultStorageSources(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            runCatching { db.execSQL("ALTER TABLE files ADD COLUMN is_starred INTEGER NOT NULL DEFAULT 0") }
            runCatching { db.execSQL("ALTER TABLE files ADD COLUMN is_archived INTEGER NOT NULL DEFAULT 0") }
        }
        if (oldVersion < 3) {
            runCatching { db.execSQL("ALTER TABLE files ADD COLUMN chunk_group TEXT NOT NULL DEFAULT ''") }
            runCatching { db.execSQL("ALTER TABLE files ADD COLUMN chunk_total INTEGER NOT NULL DEFAULT 0") }
            runCatching { db.execSQL("ALTER TABLE files ADD COLUMN chunk_size_bytes INTEGER NOT NULL DEFAULT 0") }
            runCatching { db.execSQL("ALTER TABLE transfers ADD COLUMN file_id INTEGER NOT NULL DEFAULT 0") }
            runCatching { db.execSQL("ALTER TABLE transfers ADD COLUMN mime_type TEXT NOT NULL DEFAULT 'application/octet-stream'") }
            runCatching { db.execSQL("ALTER TABLE transfers ADD COLUMN sha256 TEXT NOT NULL DEFAULT ''") }
            runCatching { db.execSQL("ALTER TABLE transfers ADD COLUMN started_at_ms INTEGER NOT NULL DEFAULT 0") }
            runCatching { db.execSQL("ALTER TABLE transfers ADD COLUMN speed_bps INTEGER NOT NULL DEFAULT 0") }
            runCatching { db.execSQL("ALTER TABLE transfers ADD COLUMN chunk_group TEXT NOT NULL DEFAULT ''") }
            runCatching { db.execSQL("ALTER TABLE transfers ADD COLUMN chunk_index INTEGER NOT NULL DEFAULT 0") }
            runCatching { db.execSQL("ALTER TABLE transfers ADD COLUMN chunk_total INTEGER NOT NULL DEFAULT 0") }
            runCatching { db.execSQL("ALTER TABLE transfers ADD COLUMN chunk_size_bytes INTEGER NOT NULL DEFAULT 0") }
            runCatching { db.execSQL("ALTER TABLE transfers ADD COLUMN tree_uri TEXT NOT NULL DEFAULT ''") }
            runCatching { db.execSQL("ALTER TABLE transfers ADD COLUMN error_detail TEXT NOT NULL DEFAULT ''") }
        }
    }

    private fun seedDefaultStorageSources(db: SQLiteDatabase) {
        val now = System.currentTimeMillis()
        val wib = formatWib(now)
        val savedMessages = ContentValues().apply {
            put("chat_id", CHAT_ID_SAVED_MESSAGES)
            put("title", "Saved Messages (TDLib)")
            put("kind", SOURCE_SAVED_MESSAGES)
            put("is_active", 1)
            put("added_at_ms", now)
            put("added_at_wib", wib)
            put("last_synced_at", 0L)
        }
        db.insertWithOnConflict("storage_sources", null, savedMessages, SQLiteDatabase.CONFLICT_IGNORE)

        val activeSetting = ContentValues().apply {
            put("key", SETTING_ACTIVE_CHAT_ID)
            put("value", CHAT_ID_SAVED_MESSAGES.toString())
            put("updated_at_ms", now)
        }
        db.insertWithOnConflict("app_settings", null, activeSetting, SQLiteDatabase.CONFLICT_IGNORE)
    }

    private fun notifyChanged() {
        mutationState.value = mutationState.value + 1L
    }

    // ------------------------------------------------------------------ Settings

    @Synchronized
    fun getSetting(key: String, defaultValue: String = ""): String =
        readableDatabase.rawQuery("SELECT value FROM app_settings WHERE key=?", arrayOf(key)).use { c ->
            if (c.moveToFirst()) c.getString(0) else defaultValue
        }

    @Synchronized
    fun setSetting(key: String, value: String) {
        val cv = ContentValues().apply {
            put("key", key)
            put("value", value)
            put("updated_at_ms", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("app_settings", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        notifyChanged()
    }

    fun putSetting(key: String, value: String) = setSetting(key, value)

    @Synchronized
    fun allSettings(): Map<String, String> {
        val out = linkedMapOf<String, String>()
        readableDatabase.rawQuery("SELECT key, value FROM app_settings ORDER BY key", null).use { c ->
            while (c.moveToNext()) out[c.getString(0)] = c.getString(1)
        }
        return out
    }

    // ------------------------------------------------------------------ Storage Sources (chatId Isolation)

    @Synchronized
    fun activeChatId(): Long {
        val stored = getSetting(SETTING_ACTIVE_CHAT_ID, "").toLongOrNull()
        if (stored != null) return stored
        return readableDatabase.rawQuery(
            "SELECT chat_id FROM storage_sources WHERE is_active=1 LIMIT 1",
            null
        ).use { c -> if (c.moveToFirst()) c.getLong(0) else CHAT_ID_SAVED_MESSAGES }
    }

    @Synchronized
    fun listStorageSources(): List<StorageSourceRecord> {
        val out = mutableListOf<StorageSourceRecord>()
        readableDatabase.rawQuery(
            "SELECT chat_id, title, kind, is_active, added_at_ms, added_at_wib, last_synced_at FROM storage_sources ORDER BY is_active DESC, added_at_ms ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out += StorageSourceRecord(
                    chatId = c.getLong(0),
                    title = c.getString(1),
                    kind = c.getString(2),
                    isActive = c.getInt(3) == 1,
                    addedAtMs = c.getLong(4),
                    addedAtWib = c.getString(5),
                    lastSyncedAt = c.getLong(6)
                )
            }
        }
        return out
    }

    @Synchronized
    fun upsertStorageSource(chatId: Long, title: String, kind: String, activate: Boolean = false) {
        val cleanTitle = title.trim().ifBlank { "Telegram Storage ($chatId)" }
        val now = System.currentTimeMillis()
        val db = writableDatabase
        db.beginTransaction()
        try {
            if (activate) {
                db.execSQL("UPDATE storage_sources SET is_active=0")
            }
            val cv = ContentValues().apply {
                put("chat_id", chatId)
                put("title", cleanTitle)
                put("kind", kind)
                put("is_active", if (activate) 1 else 0)
                put("added_at_ms", now)
                put("added_at_wib", formatWib(now))
                put("last_synced_at", 0L)
            }
            db.insertWithOnConflict("storage_sources", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            if (activate) {
                val scv = ContentValues().apply {
                    put("key", SETTING_ACTIVE_CHAT_ID)
                    put("value", chatId.toString())
                    put("updated_at_ms", now)
                }
                db.insertWithOnConflict("app_settings", null, scv, SQLiteDatabase.CONFLICT_REPLACE)
                recordActivityInternal(db, chatId, "switch_storage", cleanTitle, JSONObject().put("chat_id", chatId))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        notifyChanged()
    }

    @Synchronized
    fun setActiveStorageSource(chatId: Long): Boolean {
        val db = writableDatabase
        val title = db.rawQuery(
            "SELECT title FROM storage_sources WHERE chat_id=?",
            arrayOf(chatId.toString())
        ).use { if (it.moveToFirst()) it.getString(0) else null } ?: return false

        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            db.execSQL("UPDATE storage_sources SET is_active=0")
            db.execSQL("UPDATE storage_sources SET is_active=1 WHERE chat_id=?", arrayOf(chatId.toString()))
            val cv = ContentValues().apply {
                put("key", SETTING_ACTIVE_CHAT_ID)
                put("value", chatId.toString())
                put("updated_at_ms", now)
            }
            db.insertWithOnConflict("app_settings", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            recordActivityInternal(db, chatId, "switch_storage", title, JSONObject().put("chat_id", chatId))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        notifyChanged()
        return true
    }

    /**
     * Removes a Telegram chat/channel from NEXORA CLOUD's local storage source catalog
     * (never deletes messages on Telegram servers). If the removed source was active,
     * switches back to Saved Messages (0L).
     */
    @Synchronized
    fun removeStorageSource(chatId: Long, clearLocalCache: Boolean = true): Boolean {
        if (chatId == CHAT_ID_SAVED_MESSAGES) return false
        val db = writableDatabase
        val existing = db.rawQuery(
            "SELECT title, is_active FROM storage_sources WHERE chat_id=?",
            arrayOf(chatId.toString())
        ).use { if (it.moveToFirst()) it.getString(0) to (it.getInt(1) == 1) else null } ?: return false

        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            db.delete("storage_sources", "chat_id=?", arrayOf(chatId.toString()))
            if (clearLocalCache) {
                db.delete("files", "chat_id=?", arrayOf(chatId.toString()))
                db.delete("virtual_folders", "chat_id=?", arrayOf(chatId.toString()))
                db.delete("labels", "chat_id=?", arrayOf(chatId.toString()))
                db.delete("transfers", "chat_id=?", arrayOf(chatId.toString()))
                db.delete("activity_log", "chat_id=?", arrayOf(chatId.toString()))
            }
            if (existing.second) {
                db.execSQL("UPDATE storage_sources SET is_active=1 WHERE chat_id=?", arrayOf(CHAT_ID_SAVED_MESSAGES.toString()))
                val cv = ContentValues().apply {
                    put("key", SETTING_ACTIVE_CHAT_ID)
                    put("value", CHAT_ID_SAVED_MESSAGES.toString())
                    put("updated_at_ms", now)
                }
                db.insertWithOnConflict("app_settings", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            recordActivityInternal(
                db,
                CHAT_ID_SAVED_MESSAGES,
                "remove_storage_source",
                existing.first,
                JSONObject().put("removed_chat_id", chatId).put("telegram_untouched", true)
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        notifyChanged()
        return true
    }

    @Synchronized
    fun getIndexedChatIds(): Set<Long> {
        val out = HashSet<Long>()
        readableDatabase.rawQuery("SELECT DISTINCT chat_id FROM files WHERE is_trashed=0", null).use { c ->
            while (c.moveToNext()) out.add(c.getLong(0))
        }
        readableDatabase.rawQuery("SELECT chat_id FROM storage_sources WHERE last_synced_at > 0", null).use { c ->
            while (c.moveToNext()) out.add(c.getLong(0))
        }
        return out
    }

    @Synchronized
    fun isStorageSourceIndexed(chatId: Long): Boolean {
        val hasFiles = readableDatabase.rawQuery(
            "SELECT 1 FROM files WHERE chat_id=? LIMIT 1",
            arrayOf(chatId.toString())
        ).use { it.moveToFirst() }
        if (hasFiles) return true
        return readableDatabase.rawQuery(
            "SELECT 1 FROM storage_sources WHERE chat_id=? AND last_synced_at > 0 LIMIT 1",
            arrayOf(chatId.toString())
        ).use { it.moveToFirst() }
    }

    @Synchronized
    fun markStorageSourceSynced(chatId: Long) {
        val cv = ContentValues().apply { put("last_synced_at", System.currentTimeMillis()) }
        writableDatabase.update("storage_sources", cv, "chat_id=?", arrayOf(chatId.toString()))
        notifyChanged()
    }

    // ------------------------------------------------------------------ Virtual Folders

    @Synchronized
    fun createVirtualFolder(chatId: Long, rawPath: String): String {
        val clean = normalizeFolderPath(rawPath)
        require(clean.isNotEmpty()) { "Folder path cannot be empty." }
        val db = writableDatabase
        val now = System.currentTimeMillis()
        val wib = formatWib(now)
        val segments = clean.split('/')
        var current = ""
        db.beginTransaction()
        try {
            for (seg in segments) {
                val parent = current
                current = if (current.isEmpty()) seg else "$current/$seg"
                val cv = ContentValues().apply {
                    put("chat_id", chatId)
                    put("path", current)
                    put("parent_path", parent)
                    put("name", seg)
                    put("created_at_ms", now)
                    put("created_at_wib", wib)
                }
                db.insertWithOnConflict("virtual_folders", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            }
            recordActivityInternal(db, chatId, "create_folder", clean, JSONObject().put("path", clean))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        notifyChanged()
        return clean
    }

    @Synchronized
    fun listVirtualFolders(chatId: Long, parentPath: String? = null): List<VirtualFolderRecord> {
        val out = mutableListOf<VirtualFolderRecord>()
        val sql: String
        val args: Array<String>
        if (parentPath == null) {
            sql = "SELECT id, chat_id, path, parent_path, name, created_at_ms, created_at_wib FROM virtual_folders WHERE chat_id=? ORDER BY path COLLATE NOCASE ASC"
            args = arrayOf(chatId.toString())
        } else {
            val cleanParent = normalizeFolderPath(parentPath)
            sql = "SELECT id, chat_id, path, parent_path, name, created_at_ms, created_at_wib FROM virtual_folders WHERE chat_id=? AND parent_path=? ORDER BY name COLLATE NOCASE ASC"
            args = arrayOf(chatId.toString(), cleanParent)
        }
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                out += VirtualFolderRecord(
                    id = c.getLong(0),
                    chatId = c.getLong(1),
                    path = c.getString(2),
                    parentPath = c.getString(3),
                    name = c.getString(4),
                    createdAtMs = c.getLong(5),
                    createdAtWib = c.getString(6)
                )
            }
        }
        return out
    }

    // ------------------------------------------------------------------ Files & Metadata Indexing

    @Synchronized
    fun upsertFileRecord(
        chatId: Long,
        uniqueKey: String,
        tdMessageId: Long = 0L,
        tdFileId: Int = 0,
        folderPath: String = "",
        name: String,
        mimeType: String,
        sizeBytes: Long,
        sha256: String = "",
        width: Int = 0,
        height: Int = 0,
        durationMs: Long = 0L,
        localPath: String = "",
        contentUri: String = "",
        source: String = "tdlib",
        createdAtMs: Long = System.currentTimeMillis(),
        modifiedAtMs: Long = System.currentTimeMillis(),
        importedAtMs: Long = System.currentTimeMillis()
    ): Long {
        val cleanFolder = normalizeFolderPath(folderPath)
        if (cleanFolder.isNotEmpty()) {
            ensureFolderChainSilent(writableDatabase, chatId, cleanFolder, importedAtMs)
        }
        val cleanMime = mimeType.ifBlank { mimeForName(name) }
        val category = classifyCategory(cleanMime, name)
        val cv = ContentValues().apply {
            put("chat_id", chatId)
            put("unique_key", uniqueKey)
            put("td_message_id", tdMessageId)
            put("td_file_id", tdFileId)
            put("folder_path", cleanFolder)
            put("name", name)
            put("mime_type", cleanMime)
            put("category", category)
            put("size_bytes", sizeBytes.coerceAtLeast(0L))
            put("sha256", sha256)
            put("width", width.coerceAtLeast(0))
            put("height", height.coerceAtLeast(0))
            put("duration_ms", durationMs.coerceAtLeast(0L))
            put("local_path", localPath)
            put("content_uri", contentUri)
            put("source", source)
            put("created_at_ms", createdAtMs)
            put("modified_at_ms", modifiedAtMs)
            put("imported_at_ms", importedAtMs)
            put("timestamp_wib", formatWib(importedAtMs))
            put("is_trashed", 0)
            put("trashed_at_ms", 0L)
        }
        val rowId = writableDatabase.insertWithOnConflict("files", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        notifyChanged()
        return rowId
    }

    /**
     * Extracts real metadata (size, MIME, SHA-256, dimensions, duration, Asia/Jakarta timestamp)
     * from a user-picked SAF document URI, indexes it into [files] for [chatId],
     * queues a transfer entry, and logs an activity record.
     */
    fun indexAndQueueSafUri(chatId: Long, uri: Uri, folderPath: String = ""): IndexedFileRecord? {
        val resolver = appContext.contentResolver
        var displayName = "file_${System.currentTimeMillis()}"
        var sizeBytes = 0L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) c.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                if (sizeIdx >= 0 && !c.isNull(sizeIdx)) sizeBytes = c.getLong(sizeIdx)
            }
        }
        val mime = resolver.getType(uri)?.takeIf { it.isNotBlank() } ?: mimeForName(displayName)
        val sha = computeUriSha256(uri)
        if (sizeBytes <= 0L) {
            sizeBytes = runCatching { resolver.openAssetFileDescriptor(uri, "r")?.use { it.length.coerceAtLeast(0L) } ?: 0L }.getOrDefault(0L)
        }
        val mediaMeta = extractUriMediaMetadata(uri, mime)
        val now = System.currentTimeMillis()
        val key = "saf:${chatId}:${uri}:${now}"

        val fileId = upsertFileRecord(
            chatId = chatId,
            uniqueKey = key,
            folderPath = folderPath,
            name = displayName,
            mimeType = mime,
            sizeBytes = sizeBytes,
            sha256 = sha,
            width = mediaMeta.width,
            height = mediaMeta.height,
            durationMs = mediaMeta.durationMs,
            contentUri = uri.toString(),
            source = "local_staged",
            createdAtMs = now,
            modifiedAtMs = now,
            importedAtMs = now
        )
        addTransfer(
            chatId = chatId,
            fileName = displayName,
            direction = "UPLOAD",
            status = TransferStatus.QUEUED,
            bytesTotal = sizeBytes,
            folderPath = folderPath,
            localUri = uri.toString(),
            message = "Queued for TDLib upload"
        )
        recordActivity(
            chatId = chatId,
            action = "upload_queued",
            targetName = displayName,
            detail = JSONObject().put("size_bytes", sizeBytes).put("folder", folderPath)
        )
        return getFileById(fileId)
    }

    /**
     * Traverses a user-selected SAF folder tree via DocumentFile, creates matching virtual folders,
     * and indexes/queues child files under [chatId].
     */
    fun indexAndQueueSafFolder(chatId: Long, treeUri: Uri, baseFolder: String = ""): Int {
        val rootDoc = DocumentFile.fromTreeUri(appContext, treeUri) ?: return 0
        val rootName = rootDoc.name?.trim()?.ifBlank { "Folder" } ?: "Folder"
        val startFolder = listOf(normalizeFolderPath(baseFolder), rootName)
            .filter { it.isNotEmpty() }
            .joinToString("/")
        createVirtualFolder(chatId, startFolder)

        var importedCount = 0
        fun walk(dir: DocumentFile, currentFolder: String) {
            for (child in dir.listFiles()) {
                val childName = child.name?.trim().orEmpty()
                if (childName.isBlank()) continue
                if (child.isDirectory) {
                    val sub = "$currentFolder/$childName"
                    createVirtualFolder(chatId, sub)
                    walk(child, sub)
                } else if (child.isFile) {
                    if (indexAndQueueSafUri(chatId, child.uri, currentFolder) != null) {
                        importedCount++
                    }
                }
            }
        }
        walk(rootDoc, startFolder)
        recordActivity(
            chatId = chatId,
            action = "folder_import",
            targetName = rootName,
            detail = JSONObject().put("files_queued", importedCount).put("folder", startFolder)
        )
        return importedCount
    }

    private fun ensureFolderChainSilent(db: SQLiteDatabase, chatId: Long, cleanPath: String, now: Long) {
        val wib = formatWib(now)
        var current = ""
        for (seg in cleanPath.split('/')) {
            val parent = current
            current = if (current.isEmpty()) seg else "$current/$seg"
            val cv = ContentValues().apply {
                put("chat_id", chatId)
                put("path", current)
                put("parent_path", parent)
                put("name", seg)
                put("created_at_ms", now)
                put("created_at_wib", wib)
            }
            db.insertWithOnConflict("virtual_folders", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        }
    }

    @Synchronized
    fun getFileById(id: Long): IndexedFileRecord? =
        readableDatabase.rawQuery(
            """
            SELECT f.*, CASE WHEN fav.file_id IS NOT NULL THEN 1 ELSE 0 END AS is_fav
            FROM files f
            LEFT JOIN favorites fav ON fav.file_id = f.id
            WHERE f.id=?
            """.trimIndent(),
            arrayOf(id.toString())
        ).use { c -> if (c.moveToFirst()) readFileCursor(c) else null }

    @Synchronized
    fun findDuplicateBySha256(chatId: Long, sha256: String): IndexedFileRecord? {
        val clean = sha256.trim()
        if (clean.isEmpty()) return null
        return readableDatabase.rawQuery(
            """
            SELECT f.*, CASE WHEN fav.file_id IS NOT NULL THEN 1 ELSE 0 END AS is_fav
            FROM files f
            LEFT JOIN favorites fav ON fav.file_id = f.id
            WHERE f.chat_id=? AND f.sha256=? AND f.is_trashed=0
            ORDER BY f.id DESC
            LIMIT 1
            """.trimIndent(),
            arrayOf(chatId.toString(), clean)
        ).use { c -> if (c.moveToFirst()) readFileCursor(c) else null }
    }

    @Synchronized
    fun updateFileUploadResult(
        fileId: Long,
        tdMessageId: Long,
        tdFileId: Int,
        sha256: String,
        chunkGroup: String = "",
        chunkTotal: Int = 0,
        chunkSizeBytes: Long = 0L,
        source: String = "tdlib"
    ): Boolean {
        val cv = ContentValues().apply {
            put("td_message_id", tdMessageId)
            put("td_file_id", tdFileId)
            if (sha256.isNotBlank()) put("sha256", sha256)
            put("chunk_group", chunkGroup)
            put("chunk_total", chunkTotal)
            put("chunk_size_bytes", chunkSizeBytes)
            put("source", source)
            put("modified_at_ms", System.currentTimeMillis())
        }
        val rows = writableDatabase.update("files", cv, "id=?", arrayOf(fileId.toString()))
        if (rows > 0) notifyChanged()
        return rows > 0
    }

    @Synchronized
    fun listRecentFiles(chatId: Long, limit: Int = 8): List<IndexedFileRecord> {
        val out = mutableListOf<IndexedFileRecord>()
        readableDatabase.rawQuery(
            """
            SELECT f.*, CASE WHEN fav.file_id IS NOT NULL THEN 1 ELSE 0 END AS is_fav
            FROM files f
            LEFT JOIN favorites fav ON fav.file_id = f.id
            WHERE f.chat_id=? AND f.is_trashed=0
            ORDER BY f.imported_at_ms DESC, f.id DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(chatId.toString(), limit.coerceIn(1, 100).toString())
        ).use { c ->
            while (c.moveToNext()) out += readFileCursor(c)
        }
        return out
    }

    @Synchronized
    fun listFilesInFolder(chatId: Long, folderPath: String, limit: Int = 200): List<IndexedFileRecord> {
        val out = mutableListOf<IndexedFileRecord>()
        val clean = normalizeFolderPath(folderPath)
        readableDatabase.rawQuery(
            """
            SELECT f.*, CASE WHEN fav.file_id IS NOT NULL THEN 1 ELSE 0 END AS is_fav
            FROM files f
            LEFT JOIN favorites fav ON fav.file_id = f.id
            WHERE f.chat_id=? AND f.folder_path=? AND f.is_trashed=0
            ORDER BY f.modified_at_ms DESC, f.id DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(chatId.toString(), clean, limit.coerceIn(1, 500).toString())
        ).use { c ->
            while (c.moveToNext()) out += readFileCursor(c)
        }
        return out
    }

    @Synchronized
    fun listMediaFiles(chatId: Long, limit: Int = 200): List<IndexedFileRecord> {
        val out = mutableListOf<IndexedFileRecord>()
        readableDatabase.rawQuery(
            """
            SELECT f.*, CASE WHEN fav.file_id IS NOT NULL THEN 1 ELSE 0 END AS is_fav
            FROM files f
            LEFT JOIN favorites fav ON fav.file_id = f.id
            WHERE f.chat_id=? AND f.is_trashed=0 AND f.category IN ('image', 'video')
            ORDER BY f.modified_at_ms DESC, f.id DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(chatId.toString(), limit.coerceIn(1, 500).toString())
        ).use { c ->
            while (c.moveToNext()) out += readFileCursor(c)
        }
        return out
    }

    @Synchronized
    fun listFilesByDriveQuery(
        chatId: Long,
        categoryFilter: DriveCategoryFilter,
        folderPath: String,
        searchQuery: String = "",
        labelId: Long? = null,
        sortBy: DriveSortField = DriveSortField.DATE,
        ascending: Boolean = false,
        limit: Int = 500
    ): List<IndexedFileRecord> {
        val where = mutableListOf("f.chat_id=?")
        val args = mutableListOf(chatId.toString())

        when (categoryFilter) {
            DriveCategoryFilter.TRASH -> {
                where += "f.is_trashed=1"
            }
            DriveCategoryFilter.ARCHIVED -> {
                where += "f.is_trashed=0 AND f.is_archived=1"
            }
            DriveCategoryFilter.ALL -> {
                where += "f.is_trashed=0 AND f.is_archived=0"
                if (searchQuery.isBlank()) {
                    where += "f.folder_path=?"
                    args += normalizeFolderPath(folderPath)
                }
            }
            DriveCategoryFilter.RECENT -> {
                where += "f.is_trashed=0 AND f.is_archived=0"
            }
            DriveCategoryFilter.FAVORITES -> {
                where += "f.is_trashed=0 AND fav.file_id IS NOT NULL"
            }
            DriveCategoryFilter.STARRED -> {
                where += "f.is_trashed=0 AND f.is_starred=1"
            }
            DriveCategoryFilter.LABELS -> {
                where += "f.is_trashed=0"
                if (labelId != null) {
                    where += "EXISTS (SELECT 1 FROM file_labels fl WHERE fl.file_id=f.id AND fl.label_id=?)"
                    args += labelId.toString()
                } else {
                    where += "EXISTS (SELECT 1 FROM file_labels fl WHERE fl.file_id=f.id)"
                }
            }
            DriveCategoryFilter.IMAGES -> {
                where += "f.is_trashed=0 AND f.category=?"
                args += FileCategory.IMAGE
            }
            DriveCategoryFilter.VIDEOS -> {
                where += "f.is_trashed=0 AND f.category=?"
                args += FileCategory.VIDEO
            }
            DriveCategoryFilter.AUDIO -> {
                where += "f.is_trashed=0 AND f.category=?"
                args += FileCategory.AUDIO
            }
            DriveCategoryFilter.DOCUMENTS -> {
                where += "f.is_trashed=0 AND f.category=?"
                args += FileCategory.DOCUMENT
            }
            DriveCategoryFilter.ARCHIVES -> {
                where += "f.is_trashed=0 AND f.category=?"
                args += FileCategory.ARCHIVE
            }
            DriveCategoryFilter.OTHER -> {
                where += "f.is_trashed=0 AND f.category=?"
                args += FileCategory.OTHER
            }
        }

        val cleanQuery = searchQuery.trim()
        if (cleanQuery.isNotEmpty()) {
            where += "(f.name LIKE ? OR f.mime_type LIKE ? OR f.folder_path LIKE ?)"
            val like = "%$cleanQuery%"
            args += like
            args += like
            args += like
        }

        val dir = if (ascending) "ASC" else "DESC"
        val orderSql = when (sortBy) {
            DriveSortField.NAME -> "f.name COLLATE NOCASE $dir, f.id $dir"
            DriveSortField.SIZE -> "f.size_bytes $dir, f.id $dir"
            DriveSortField.TYPE -> "f.category $dir, f.name COLLATE NOCASE ASC"
            DriveSortField.DATE -> "f.modified_at_ms $dir, f.id $dir"
        }

        val effectiveLimit = if (categoryFilter == DriveCategoryFilter.RECENT) minOf(limit, 40) else limit.coerceIn(1, 2000)
        args += effectiveLimit.toString()

        val sql = """
            SELECT f.*, CASE WHEN fav.file_id IS NOT NULL THEN 1 ELSE 0 END AS is_fav
            FROM files f
            LEFT JOIN favorites fav ON fav.file_id = f.id
            WHERE ${where.joinToString(" AND ")}
            ORDER BY $orderSql
            LIMIT ?
        """.trimIndent()

        val out = mutableListOf<IndexedFileRecord>()
        readableDatabase.rawQuery(sql, args.toTypedArray()).use { c ->
            while (c.moveToNext()) out += readFileCursor(c)
        }
        return out
    }

    @Synchronized
    fun listFilesForSmartGallery(
        chatId: Long,
        categoryFilter: String? = null,
        searchQuery: String = "",
        limit: Int = 1000
    ): List<IndexedFileRecord> {
        val where = mutableListOf("f.chat_id=?", "f.is_trashed=0", "f.is_archived=0")
        val args = mutableListOf(chatId.toString())
        if (!categoryFilter.isNullOrBlank()) {
            where += "f.category=?"
            args += categoryFilter
        }
        val clean = searchQuery.trim()
        if (clean.isNotEmpty()) {
            where += "(f.name LIKE ? OR f.mime_type LIKE ?)"
            args += "%$clean%"
            args += "%$clean%"
        }
        args += limit.coerceIn(1, 3000).toString()
        val out = mutableListOf<IndexedFileRecord>()
        readableDatabase.rawQuery(
            """
            SELECT f.*, CASE WHEN fav.file_id IS NOT NULL THEN 1 ELSE 0 END AS is_fav
            FROM files f
            LEFT JOIN favorites fav ON fav.file_id = f.id
            WHERE ${where.joinToString(" AND ")}
            ORDER BY f.modified_at_ms DESC, f.id DESC
            LIMIT ?
            """.trimIndent(),
            args.toTypedArray()
        ).use { c ->
            while (c.moveToNext()) out += readFileCursor(c)
        }
        return out
    }

    // ------------------------------------------------------------------ Overview Analytics (Real SQLite Queries)

    @Synchronized
    fun getStorageOverview(chatId: Long): StorageOverviewStats {
        var totalFiles = 0L
        var totalBytes = 0L
        val counts = hashMapOf<String, Long>()
        val bytes = hashMapOf<String, Long>()

        readableDatabase.rawQuery(
            """
            SELECT category, COUNT(*), COALESCE(SUM(size_bytes), 0)
            FROM files
            WHERE chat_id=? AND is_trashed=0
            GROUP BY category
            """.trimIndent(),
            arrayOf(chatId.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val cat = c.getString(0)
                val cnt = c.getLong(1)
                val sz = c.getLong(2)
                counts[cat] = cnt
                bytes[cat] = sz
                totalFiles += cnt
                totalBytes += sz
            }
        }

        val totalFolders = readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM virtual_folders WHERE chat_id=?",
            arrayOf(chatId.toString())
        ).use { if (it.moveToFirst()) it.getLong(0) else 0L }

        val favCount = readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM favorites fav INNER JOIN files f ON f.id = fav.file_id WHERE fav.chat_id=? AND f.is_trashed=0",
            arrayOf(chatId.toString())
        ).use { if (it.moveToFirst()) it.getLong(0) else 0L }

        val trashCount = readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM files WHERE chat_id=? AND is_trashed=1",
            arrayOf(chatId.toString())
        ).use { if (it.moveToFirst()) it.getLong(0) else 0L }

        fun metric(cat: String, label: String) = CategoryMetric(
            category = cat,
            label = label,
            count = counts[cat] ?: 0L,
            bytes = bytes[cat] ?: 0L
        )

        return StorageOverviewStats(
            chatId = chatId,
            totalFiles = totalFiles,
            totalBytes = totalBytes,
            totalFolders = totalFolders,
            favoriteCount = favCount,
            trashCount = trashCount,
            images = metric(FileCategory.IMAGE, "Images"),
            videos = metric(FileCategory.VIDEO, "Videos"),
            audio = metric(FileCategory.AUDIO, "Audio"),
            documents = metric(FileCategory.DOCUMENT, "Documents"),
            archives = metric(FileCategory.ARCHIVE, "Archives")
        )
    }

    // ------------------------------------------------------------------ Favorites, Labels & Trash

    @Synchronized
    fun toggleFavorite(fileId: Long, chatId: Long): Boolean {
        val db = writableDatabase
        val exists = db.rawQuery("SELECT 1 FROM favorites WHERE file_id=?", arrayOf(fileId.toString())).use { it.moveToFirst() }
        if (exists) {
            db.delete("favorites", "file_id=?", arrayOf(fileId.toString()))
        } else {
            val cv = ContentValues().apply {
                put("file_id", fileId)
                put("chat_id", chatId)
                put("created_at_ms", System.currentTimeMillis())
            }
            db.insertWithOnConflict("favorites", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        }
        notifyChanged()
        return !exists
    }

    @Synchronized
    fun toggleStarred(fileId: Long): Boolean {
        val db = writableDatabase
        val current = db.rawQuery("SELECT is_starred, chat_id, name FROM files WHERE id=?", arrayOf(fileId.toString()))
            .use { if (it.moveToFirst()) Triple(it.getInt(0) == 1, it.getLong(1), it.getString(2)) else return false }
        val next = !current.first
        val cv = ContentValues().apply { put("is_starred", if (next) 1 else 0) }
        db.update("files", cv, "id=?", arrayOf(fileId.toString()))
        recordActivityInternal(db, current.second, if (next) "star_file" else "unstar_file", current.third, JSONObject().put("file_id", fileId))
        notifyChanged()
        return next
    }

    @Synchronized
    fun toggleArchived(fileId: Long): Boolean {
        val db = writableDatabase
        val current = db.rawQuery("SELECT is_archived, chat_id, name FROM files WHERE id=?", arrayOf(fileId.toString()))
            .use { if (it.moveToFirst()) Triple(it.getInt(0) == 1, it.getLong(1), it.getString(2)) else return false }
        val next = !current.first
        val cv = ContentValues().apply { put("is_archived", if (next) 1 else 0) }
        db.update("files", cv, "id=?", arrayOf(fileId.toString()))
        recordActivityInternal(db, current.second, if (next) "archive_file" else "unarchive_file", current.third, JSONObject().put("file_id", fileId))
        notifyChanged()
        return next
    }

    @Synchronized
    fun createLabel(chatId: Long, name: String, colorHex: String = "#505B92"): Long {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "Label name cannot be empty." }
        val existing = readableDatabase.rawQuery(
            "SELECT id FROM labels WHERE chat_id=? AND name=?",
            arrayOf(chatId.toString(), clean)
        ).use { if (it.moveToFirst()) it.getLong(0) else -1L }
        if (existing > 0L) return existing
        val cv = ContentValues().apply {
            put("chat_id", chatId)
            put("name", clean)
            put("color_hex", colorHex)
            put("created_at_ms", System.currentTimeMillis())
        }
        val id = writableDatabase.insertWithOnConflict("labels", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        notifyChanged()
        return id
    }

    @Synchronized
    fun listLabels(chatId: Long): List<LabelRecord> {
        val out = mutableListOf<LabelRecord>()
        readableDatabase.rawQuery(
            "SELECT id, chat_id, name, color_hex, created_at_ms FROM labels WHERE chat_id=? ORDER BY name COLLATE NOCASE ASC",
            arrayOf(chatId.toString())
        ).use { c ->
            while (c.moveToNext()) {
                out += LabelRecord(c.getLong(0), c.getLong(1), c.getString(2), c.getString(3), c.getLong(4))
            }
        }
        return out
    }

    @Synchronized
    fun assignLabel(fileId: Long, labelId: Long) {
        val cv = ContentValues().apply {
            put("file_id", fileId)
            put("label_id", labelId)
        }
        writableDatabase.insertWithOnConflict("file_labels", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        notifyChanged()
    }

    @Synchronized
    fun removeLabelFromFile(fileId: Long, labelId: Long) {
        writableDatabase.delete("file_labels", "file_id=? AND label_id=?", arrayOf(fileId.toString(), labelId.toString()))
        notifyChanged()
    }

    @Synchronized
    fun getLabelsForFile(fileId: Long): List<LabelRecord> {
        val out = mutableListOf<LabelRecord>()
        readableDatabase.rawQuery(
            """
            SELECT l.id, l.chat_id, l.name, l.color_hex, l.created_at_ms
            FROM labels l
            INNER JOIN file_labels fl ON fl.label_id = l.id
            WHERE fl.file_id=?
            ORDER BY l.name COLLATE NOCASE ASC
            """.trimIndent(),
            arrayOf(fileId.toString())
        ).use { c ->
            while (c.moveToNext()) {
                out += LabelRecord(c.getLong(0), c.getLong(1), c.getString(2), c.getString(3), c.getLong(4))
            }
        }
        return out
    }

    @Synchronized
    fun getFileLabelsMap(chatId: Long): Map<Long, List<LabelRecord>> {
        val map = linkedMapOf<Long, MutableList<LabelRecord>>()
        readableDatabase.rawQuery(
            """
            SELECT fl.file_id, l.id, l.chat_id, l.name, l.color_hex, l.created_at_ms
            FROM file_labels fl
            INNER JOIN labels l ON l.id = fl.label_id
            WHERE l.chat_id=?
            ORDER BY l.name COLLATE NOCASE ASC
            """.trimIndent(),
            arrayOf(chatId.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val fid = c.getLong(0)
                val lbl = LabelRecord(c.getLong(1), c.getLong(2), c.getString(3), c.getString(4), c.getLong(5))
                map.getOrPut(fid) { mutableListOf() }.add(lbl)
            }
        }
        return map
    }

    @Synchronized
    fun renameFileRecord(fileId: Long, newName: String): Boolean {
        val clean = newName.trim().replace('/', '_').replace('\\', '_')
        require(clean.isNotEmpty() && clean.length <= 200) { "File name must be 1–200 characters." }
        val file = getFileById(fileId) ?: return false
        val newMime = mimeForName(clean)
        val cv = ContentValues().apply {
            put("name", clean)
            put("mime_type", if (file.mimeType == "application/octet-stream" || clean.contains('.')) newMime else file.mimeType)
            put("modified_at_ms", System.currentTimeMillis())
        }
        val rows = writableDatabase.update("files", cv, "id=?", arrayOf(fileId.toString()))
        if (rows > 0) {
            recordActivity(file.chatId, "rename_file", clean, JSONObject().put("old_name", file.name))
        }
        return rows > 0
    }

    @Synchronized
    fun moveFilesToFolder(chatId: Long, fileIds: List<Long>, targetFolderPath: String): Int {
        if (fileIds.isEmpty()) return 0
        val cleanTarget = normalizeFolderPath(targetFolderPath)
        val db = writableDatabase
        val now = System.currentTimeMillis()
        var moved = 0
        db.beginTransaction()
        try {
            if (cleanTarget.isNotEmpty()) {
                ensureFolderChainSilent(db, chatId, cleanTarget, now)
            }
            for (fid in fileIds) {
                val cv = ContentValues().apply {
                    put("folder_path", cleanTarget)
                    put("modified_at_ms", now)
                }
                moved += db.update("files", cv, "id=? AND chat_id=?", arrayOf(fid.toString(), chatId.toString()))
            }
            if (moved > 0) {
                recordActivityInternal(db, chatId, "move_files", "$moved file(s)", JSONObject().put("folder", cleanTarget))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (moved > 0) notifyChanged()
        return moved
    }

    @Synchronized
    fun copyFilesBetweenSources(fileIds: List<Long>, targetChatId: Long, targetFolderPath: String): Int {
        if (fileIds.isEmpty()) return 0
        val cleanTarget = normalizeFolderPath(targetFolderPath)
        val db = writableDatabase
        val now = System.currentTimeMillis()
        val wib = formatWib(now)
        var copied = 0
        db.beginTransaction()
        try {
            if (cleanTarget.isNotEmpty()) {
                ensureFolderChainSilent(db, targetChatId, cleanTarget, now)
            }
            for (fid in fileIds) {
                val src = getFileById(fid) ?: continue
                val key = "copy:${targetChatId}:${src.id}:${now}:${copied}"
                val cv = ContentValues().apply {
                    put("chat_id", targetChatId)
                    put("unique_key", key)
                    put("td_message_id", src.tdMessageId)
                    put("td_file_id", src.tdFileId)
                    put("folder_path", cleanTarget)
                    put("name", src.name)
                    put("mime_type", src.mimeType)
                    put("category", src.category)
                    put("size_bytes", src.sizeBytes)
                    put("sha256", src.sha256)
                    put("width", src.width)
                    put("height", src.height)
                    put("duration_ms", src.durationMs)
                    put("local_path", src.localPath)
                    put("content_uri", src.contentUri)
                    put("source", src.source)
                    put("created_at_ms", src.createdAtMs)
                    put("modified_at_ms", now)
                    put("imported_at_ms", now)
                    put("timestamp_wib", wib)
                    put("is_trashed", 0)
                    put("trashed_at_ms", 0L)
                    put("is_starred", if (src.isStarred) 1 else 0)
                    put("is_archived", 0)
                }
                if (db.insert("files", null, cv) > 0L) copied++
            }
            if (copied > 0) {
                recordActivityInternal(db, targetChatId, "copy_between_sources", "$copied file(s)", JSONObject().put("folder", cleanTarget))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (copied > 0) notifyChanged()
        return copied
    }

    @Synchronized
    fun renameVirtualFolder(chatId: Long, oldPathRaw: String, newNameOrPathRaw: String): Int {
        val oldPath = normalizeFolderPath(oldPathRaw)
        require(oldPath.isNotEmpty()) { "Source folder path cannot be empty." }
        val cleanInput = normalizeFolderPath(newNameOrPathRaw)
        require(cleanInput.isNotEmpty()) { "New folder name cannot be empty." }
        val parent = oldPath.substringBeforeLast('/', "")
        val newPath = if ('/' in cleanInput) cleanInput else if (parent.isEmpty()) cleanInput else "$parent/$cleanInput"
        if (newPath == oldPath) return 0
        require(!newPath.startsWith("$oldPath/")) { "Cannot move/rename a folder inside itself." }

        val db = writableDatabase
        val now = System.currentTimeMillis()
        var updatedFiles = 0
        db.beginTransaction()
        try {
            val folderPaths = mutableListOf<String>()
            db.rawQuery(
                "SELECT path FROM virtual_folders WHERE chat_id=? AND (path=? OR path LIKE ?)",
                arrayOf(chatId.toString(), oldPath, "$oldPath/%")
            ).use { c -> while (c.moveToNext()) folderPaths += c.getString(0) }

            for (fp in folderPaths) {
                val suffix = fp.removePrefix(oldPath)
                val targetFp = newPath + suffix
                val targetParent = targetFp.substringBeforeLast('/', "")
                val targetName = targetFp.substringAfterLast('/')
                db.execSQL(
                    "UPDATE virtual_folders SET path=?, parent_path=?, name=? WHERE chat_id=? AND path=?",
                    arrayOf(targetFp, targetParent, targetName, chatId.toString(), fp)
                )
            }

            val fileRows = mutableListOf<Pair<Long, String>>()
            db.rawQuery(
                "SELECT id, folder_path FROM files WHERE chat_id=? AND (folder_path=? OR folder_path LIKE ?)",
                arrayOf(chatId.toString(), oldPath, "$oldPath/%")
            ).use { c -> while (c.moveToNext()) fileRows += c.getLong(0) to c.getString(1) }

            for ((fid, fp) in fileRows) {
                val targetFp = newPath + fp.removePrefix(oldPath)
                val cv = ContentValues().apply {
                    put("folder_path", targetFp)
                    put("modified_at_ms", now)
                }
                updatedFiles += db.update("files", cv, "id=?", arrayOf(fid.toString()))
            }

            ensureFolderChainSilent(db, chatId, newPath, now)
            recordActivityInternal(db, chatId, "rename_folder", newPath, JSONObject().put("old_path", oldPath))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        notifyChanged()
        return updatedFiles
    }

    @Synchronized
    fun moveVirtualFolder(chatId: Long, oldPathRaw: String, targetParentRaw: String): Int {
        val oldPath = normalizeFolderPath(oldPathRaw)
        require(oldPath.isNotEmpty()) { "Folder path cannot be empty." }
        val targetParent = normalizeFolderPath(targetParentRaw)
        val folderName = oldPath.substringAfterLast('/')
        val newPath = if (targetParent.isEmpty()) folderName else "$targetParent/$folderName"
        return renameVirtualFolder(chatId, oldPath, newPath)
    }

    @Synchronized
    fun copyVirtualFolderToSource(
        sourceChatId: Long,
        folderPathRaw: String,
        targetChatId: Long,
        targetParentRaw: String
    ): Int {
        val oldPath = normalizeFolderPath(folderPathRaw)
        require(oldPath.isNotEmpty()) { "Folder path cannot be empty." }
        val targetParent = normalizeFolderPath(targetParentRaw)
        val folderName = oldPath.substringAfterLast('/')
        val baseDest = if (targetParent.isEmpty()) folderName else "$targetParent/$folderName"

        val db = writableDatabase
        val now = System.currentTimeMillis()
        val wib = formatWib(now)
        var copied = 0
        db.beginTransaction()
        try {
            ensureFolderChainSilent(db, targetChatId, baseDest, now)
            val subFolders = mutableListOf<String>()
            db.rawQuery(
                "SELECT path FROM virtual_folders WHERE chat_id=? AND path LIKE ?",
                arrayOf(sourceChatId.toString(), "$oldPath/%")
            ).use { c -> while (c.moveToNext()) subFolders += c.getString(0) }
            for (sub in subFolders) {
                val destSub = baseDest + sub.removePrefix(oldPath)
                ensureFolderChainSilent(db, targetChatId, destSub, now)
            }

            val filesToCopy = mutableListOf<IndexedFileRecord>()
            db.rawQuery(
                """
                SELECT f.*, CASE WHEN fav.file_id IS NOT NULL THEN 1 ELSE 0 END AS is_fav
                FROM files f
                LEFT JOIN favorites fav ON fav.file_id = f.id
                WHERE f.chat_id=? AND f.is_trashed=0 AND (f.folder_path=? OR f.folder_path LIKE ?)
                """.trimIndent(),
                arrayOf(sourceChatId.toString(), oldPath, "$oldPath/%")
            ).use { c -> while (c.moveToNext()) filesToCopy += readFileCursor(c) }

            for (src in filesToCopy) {
                val destFolder = baseDest + src.folderPath.removePrefix(oldPath)
                val cv = ContentValues().apply {
                    put("chat_id", targetChatId)
                    put("unique_key", "copyfold:${targetChatId}:${src.id}:${now}:${copied}")
                    put("td_message_id", src.tdMessageId)
                    put("td_file_id", src.tdFileId)
                    put("folder_path", destFolder)
                    put("name", src.name)
                    put("mime_type", src.mimeType)
                    put("category", src.category)
                    put("size_bytes", src.sizeBytes)
                    put("sha256", src.sha256)
                    put("width", src.width)
                    put("height", src.height)
                    put("duration_ms", src.durationMs)
                    put("local_path", src.localPath)
                    put("content_uri", src.contentUri)
                    put("source", src.source)
                    put("created_at_ms", src.createdAtMs)
                    put("modified_at_ms", now)
                    put("imported_at_ms", now)
                    put("timestamp_wib", wib)
                    put("is_trashed", 0)
                    put("trashed_at_ms", 0L)
                    put("is_starred", if (src.isStarred) 1 else 0)
                    put("is_archived", 0)
                }
                if (db.insert("files", null, cv) > 0L) copied++
            }
            recordActivityInternal(db, targetChatId, "copy_folder", baseDest, JSONObject().put("files_copied", copied))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        notifyChanged()
        return copied
    }

    @Synchronized
    fun moveFolderToTrash(chatId: Long, folderPathRaw: String): Int {
        val clean = normalizeFolderPath(folderPathRaw)
        if (clean.isEmpty()) return 0
        val db = writableDatabase
        val now = System.currentTimeMillis()
        var trashed = 0
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("is_trashed", 1)
                put("trashed_at_ms", now)
            }
            trashed = db.update(
                "files",
                cv,
                "chat_id=? AND is_trashed=0 AND (folder_path=? OR folder_path LIKE ?)",
                arrayOf(chatId.toString(), clean, "$clean/%")
            )
            db.delete("virtual_folders", "chat_id=? AND (path=? OR path LIKE ?)", arrayOf(chatId.toString(), clean, "$clean/%"))
            recordActivityInternal(db, chatId, "trash_folder", clean, JSONObject().put("files_trashed", trashed))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        notifyChanged()
        return trashed
    }

    @Synchronized
    fun moveToTrash(fileId: Long): Boolean {
        val now = System.currentTimeMillis()
        val cv = ContentValues().apply {
            put("is_trashed", 1)
            put("trashed_at_ms", now)
        }
        val rows = writableDatabase.update("files", cv, "id=?", arrayOf(fileId.toString()))
        if (rows > 0) notifyChanged()
        return rows > 0
    }

    @Synchronized
    fun moveFilesToTrash(fileIds: List<Long>): Int {
        if (fileIds.isEmpty()) return 0
        val db = writableDatabase
        val now = System.currentTimeMillis()
        var count = 0
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("is_trashed", 1)
                put("trashed_at_ms", now)
            }
            for (id in fileIds) {
                count += db.update("files", cv, "id=?", arrayOf(id.toString()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (count > 0) notifyChanged()
        return count
    }

    @Synchronized
    fun restoreFromTrash(fileId: Long): Boolean {
        val file = getFileById(fileId)
        val cv = ContentValues().apply {
            put("is_trashed", 0)
            put("trashed_at_ms", 0L)
        }
        val rows = writableDatabase.update("files", cv, "id=?", arrayOf(fileId.toString()))
        if (rows > 0 && file != null && file.folderPath.isNotEmpty()) {
            ensureFolderChainSilent(writableDatabase, file.chatId, file.folderPath, System.currentTimeMillis())
        }
        if (rows > 0) notifyChanged()
        return rows > 0
    }

    @Synchronized
    fun restoreFilesFromTrash(fileIds: List<Long>): Int {
        if (fileIds.isEmpty()) return 0
        var count = 0
        for (id in fileIds) {
            if (restoreFromTrash(id)) count++
        }
        return count
    }

    @Synchronized
    fun deleteFilePermanently(fileId: Long): Boolean {
        val rows = writableDatabase.delete("files", "id=?", arrayOf(fileId.toString()))
        if (rows > 0) notifyChanged()
        return rows > 0
    }

    @Synchronized
    fun deleteFilesPermanently(fileIds: List<Long>): Int {
        if (fileIds.isEmpty()) return 0
        val db = writableDatabase
        var count = 0
        db.beginTransaction()
        try {
            for (id in fileIds) {
                count += db.delete("files", "id=?", arrayOf(id.toString()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (count > 0) notifyChanged()
        return count
    }

    @Synchronized
    fun purgeTrash(chatId: Long): Int {
        val deleted = writableDatabase.delete("files", "chat_id=? AND is_trashed=1", arrayOf(chatId.toString()))
        if (deleted > 0) {
            recordActivity(chatId, "empty_trash", "$deleted file(s)", JSONObject().put("count", deleted))
        }
        return deleted
    }

    @Synchronized
    fun listTrash(chatId: Long): List<IndexedFileRecord> {
        val out = mutableListOf<IndexedFileRecord>()
        readableDatabase.rawQuery(
            """
            SELECT f.*, CASE WHEN fav.file_id IS NOT NULL THEN 1 ELSE 0 END AS is_fav
            FROM files f
            LEFT JOIN favorites fav ON fav.file_id = f.id
            WHERE f.chat_id=? AND f.is_trashed=1
            ORDER BY f.trashed_at_ms DESC
            """.trimIndent(),
            arrayOf(chatId.toString())
        ).use { c ->
            while (c.moveToNext()) out += readFileCursor(c)
        }
        return out
    }

    // ------------------------------------------------------------------ Transfers

    @Synchronized
    fun addTransfer(
        chatId: Long,
        fileName: String,
        direction: String,
        status: String = TransferStatus.QUEUED,
        bytesTotal: Long = 0L,
        folderPath: String = "",
        localUri: String = "",
        workId: String = "",
        message: String = "Queued",
        fileId: Long = 0L,
        mimeType: String = "application/octet-stream",
        sha256: String = "",
        chunkGroup: String = "",
        chunkIndex: Int = 0,
        chunkTotal: Int = 0,
        chunkSizeBytes: Long = 0L,
        treeUri: String = ""
    ): Long {
        val now = System.currentTimeMillis()
        val cv = ContentValues().apply {
            put("chat_id", chatId)
            put("file_name", fileName)
            put("direction", direction)
            put("status", status)
            put("progress", 0)
            put("bytes_done", 0L)
            put("bytes_total", bytesTotal.coerceAtLeast(0L))
            put("folder_path", normalizeFolderPath(folderPath))
            put("local_uri", localUri)
            put("work_id", workId)
            put("message", message)
            put("created_at_ms", now)
            put("timestamp_wib", formatWib(now))
            put("file_id", fileId)
            put("mime_type", mimeType.ifBlank { "application/octet-stream" })
            put("sha256", sha256)
            put("started_at_ms", 0L)
            put("speed_bps", 0L)
            put("chunk_group", chunkGroup)
            put("chunk_index", chunkIndex)
            put("chunk_total", chunkTotal)
            put("chunk_size_bytes", chunkSizeBytes)
            put("tree_uri", treeUri)
            put("error_detail", "")
        }
        val id = writableDatabase.insert("transfers", null, cv)
        notifyChanged()
        return id
    }

    @Synchronized
    fun attachWorkId(id: Long, workId: String) {
        val cv = ContentValues().apply { put("work_id", workId) }
        writableDatabase.update("transfers", cv, "id=?", arrayOf(id.toString()))
        notifyChanged()
    }

    @Synchronized
    fun transferStatus(id: Long): String =
        readableDatabase.rawQuery("SELECT status FROM transfers WHERE id=?", arrayOf(id.toString())).use { c ->
            if (c.moveToFirst()) c.getString(0) else ""
        }

    @Synchronized
    fun markTransferRunning(id: Long, message: String) {
        val existingStart = readableDatabase.rawQuery(
            "SELECT started_at_ms FROM transfers WHERE id=?",
            arrayOf(id.toString())
        ).use { if (it.moveToFirst()) it.getLong(0) else 0L }
        val cv = ContentValues().apply {
            put("status", TransferStatus.RUNNING)
            put("message", message)
            put("error_detail", "")
            if (existingStart <= 0L) put("started_at_ms", System.currentTimeMillis())
        }
        writableDatabase.update("transfers", cv, "id=? AND status != ?", arrayOf(id.toString(), TransferStatus.PAUSED))
        notifyChanged()
    }

    @Synchronized
    fun markTransferQueued(id: Long, message: String = "Queued") {
        val cv = ContentValues().apply {
            put("status", TransferStatus.QUEUED)
            put("message", message)
            put("speed_bps", 0L)
            put("error_detail", "")
        }
        writableDatabase.update("transfers", cv, "id=?", arrayOf(id.toString()))
        notifyChanged()
    }

    @Synchronized
    fun updateTransferProgress(id: Long, done: Long, total: Long) {
        updateTransferProgressMetrics(id, done, total, speedBps = 0L, chunkIndex = 0, chunkTotal = 0, chunkGroup = "", message = null)
    }

    @Synchronized
    fun updateTransferProgressMetrics(
        id: Long,
        done: Long,
        total: Long,
        speedBps: Long = 0L,
        chunkIndex: Int = 0,
        chunkTotal: Int = 0,
        chunkGroup: String = "",
        message: String? = null
    ) {
        val safeTotal = total.coerceAtLeast(0L)
        val safeDone = done.coerceAtLeast(0L)
        val pct = if (safeTotal == 0L) 0 else ((safeDone * 100L) / safeTotal).toInt().coerceIn(0, 100)
        val msg = message ?: "$pct% · $safeDone / $safeTotal B"
        val cv = ContentValues().apply {
            put("status", TransferStatus.RUNNING)
            put("progress", pct)
            put("bytes_done", safeDone)
            put("bytes_total", safeTotal)
            put("speed_bps", speedBps.coerceAtLeast(0L))
            if (chunkTotal > 0) {
                put("chunk_index", chunkIndex)
                put("chunk_total", chunkTotal)
            }
            if (chunkGroup.isNotBlank()) put("chunk_group", chunkGroup)
            put("message", msg)
        }
        writableDatabase.update("transfers", cv, "id=? AND status != ?", arrayOf(id.toString(), TransferStatus.PAUSED))
        notifyChanged()
    }

    @Synchronized
    fun updateTransferStatus(
        id: Long,
        status: String,
        message: String,
        errorDetail: String = ""
    ) {
        val cv = ContentValues().apply {
            put("status", status)
            put("message", message)
            put("speed_bps", 0L)
            if (errorDetail.isNotBlank()) put("error_detail", errorDetail)
            if (status == TransferStatus.COMPLETED) {
                put("progress", 100)
                put("finished_at_ms", System.currentTimeMillis())
                put("error_detail", "")
            } else if (status == TransferStatus.FAILED || status == TransferStatus.CANCELLED) {
                put("finished_at_ms", System.currentTimeMillis())
            }
        }
        writableDatabase.update("transfers", cv, "id=?", arrayOf(id.toString()))
        notifyChanged()
    }

    @Synchronized
    fun deleteTransfer(id: Long): Boolean {
        val rows = writableDatabase.delete("transfers", "id=?", arrayOf(id.toString()))
        if (rows > 0) notifyChanged()
        return rows > 0
    }

    @Synchronized
    fun getTransferById(id: Long): TransferRecord? =
        readableDatabase.rawQuery("SELECT * FROM transfers WHERE id=?", arrayOf(id.toString()))
            .use { c -> if (c.moveToFirst()) readTransferCursor(c) else null }

    @Synchronized
    fun listTransfers(chatId: Long, limit: Int = 300): List<TransferRecord> {
        val out = mutableListOf<TransferRecord>()
        readableDatabase.rawQuery(
            """
            SELECT * FROM transfers
            WHERE chat_id=?
            ORDER BY id DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(chatId.toString(), limit.coerceIn(1, 500).toString())
        ).use { c ->
            while (c.moveToNext()) out += readTransferCursor(c)
        }
        return out
    }

    private fun readTransferCursor(c: android.database.Cursor): TransferRecord {
        fun optStr(col: String, fallback: String = ""): String {
            val idx = c.getColumnIndex(col)
            return if (idx >= 0 && !c.isNull(idx)) c.getString(idx) else fallback
        }
        fun optLong(col: String, fallback: Long = 0L): Long {
            val idx = c.getColumnIndex(col)
            return if (idx >= 0 && !c.isNull(idx)) c.getLong(idx) else fallback
        }
        fun optInt(col: String, fallback: Int = 0): Int {
            val idx = c.getColumnIndex(col)
            return if (idx >= 0 && !c.isNull(idx)) c.getInt(idx) else fallback
        }
        val finIdx = c.getColumnIndex("finished_at_ms")
        return TransferRecord(
            id = c.getLong(c.getColumnIndexOrThrow("id")),
            chatId = c.getLong(c.getColumnIndexOrThrow("chat_id")),
            fileName = c.getString(c.getColumnIndexOrThrow("file_name")),
            direction = c.getString(c.getColumnIndexOrThrow("direction")),
            status = c.getString(c.getColumnIndexOrThrow("status")),
            progress = c.getInt(c.getColumnIndexOrThrow("progress")),
            bytesDone = c.getLong(c.getColumnIndexOrThrow("bytes_done")),
            bytesTotal = c.getLong(c.getColumnIndexOrThrow("bytes_total")),
            folderPath = optStr("folder_path"),
            localUri = optStr("local_uri"),
            workId = optStr("work_id"),
            message = optStr("message"),
            createdAtMs = optLong("created_at_ms"),
            finishedAtMs = if (finIdx >= 0 && !c.isNull(finIdx)) c.getLong(finIdx) else null,
            timestampWib = optStr("timestamp_wib"),
            fileId = optLong("file_id"),
            mimeType = optStr("mime_type", "application/octet-stream"),
            sha256 = optStr("sha256"),
            startedAtMs = optLong("started_at_ms"),
            speedBps = optLong("speed_bps"),
            chunkGroup = optStr("chunk_group"),
            chunkIndex = optInt("chunk_index"),
            chunkTotal = optInt("chunk_total"),
            chunkSizeBytes = optLong("chunk_size_bytes"),
            treeUri = optStr("tree_uri"),
            errorDetail = optStr("error_detail")
        )
    }

    @Synchronized
    fun getTransferSummary(chatId: Long): TransferSummary {
        val all = listTransfers(chatId, 200)
        var queued = 0
        var running = 0
        var paused = 0
        var completed = 0
        var failed = 0
        val active = mutableListOf<TransferRecord>()
        for (item in all) {
            when (item.status) {
                TransferStatus.QUEUED -> {
                    queued++; active += item
                }
                TransferStatus.RUNNING -> {
                    running++; active += item
                }
                TransferStatus.PAUSED -> {
                    paused++; active += item
                }
                TransferStatus.COMPLETED -> completed++
                TransferStatus.FAILED -> failed++
            }
        }
        return TransferSummary(
            activeCount = active.size,
            queuedCount = queued,
            runningCount = running,
            pausedCount = paused,
            completedCount = completed,
            failedCount = failed,
            activeItems = active.take(5)
        )
    }

    @Synchronized
    fun clearFinishedTransfers(chatId: Long): Int {
        val deleted = writableDatabase.delete(
            "transfers",
            "chat_id=? AND status IN (?, ?, ?)",
            arrayOf(chatId.toString(), TransferStatus.COMPLETED, TransferStatus.FAILED, TransferStatus.CANCELLED)
        )
        if (deleted > 0) notifyChanged()
        return deleted
    }

    // ------------------------------------------------------------------ Activity Log (Asia/Jakarta)

    @Synchronized
    fun recordActivity(chatId: Long, action: String, targetName: String, detail: JSONObject = JSONObject()) {
        recordActivityInternal(writableDatabase, chatId, action, targetName, detail)
        notifyChanged()
    }

    private fun recordActivityInternal(
        db: SQLiteDatabase,
        chatId: Long,
        action: String,
        targetName: String,
        detail: JSONObject
    ) {
        val now = System.currentTimeMillis()
        val cv = ContentValues().apply {
            put("chat_id", chatId)
            put("action", action)
            put("target_name", targetName)
            put("detail_json", detail.toString())
            put("created_at_ms", now)
            put("timestamp_wib", formatWib(now))
        }
        db.insert("activity_log", null, cv)
    }

    @Synchronized
    fun listRecentActivities(chatId: Long, limit: Int = 8): List<ActivityRecord> {
        val out = mutableListOf<ActivityRecord>()
        readableDatabase.rawQuery(
            """
            SELECT id, chat_id, action, target_name, detail_json, created_at_ms, timestamp_wib
            FROM activity_log
            WHERE chat_id=?
            ORDER BY id DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(chatId.toString(), limit.coerceIn(1, 200).toString())
        ).use { c ->
            while (c.moveToNext()) {
                out += ActivityRecord(
                    id = c.getLong(0),
                    chatId = c.getLong(1),
                    action = c.getString(2),
                    targetName = c.getString(3),
                    detailJson = c.getString(4),
                    createdAtMs = c.getLong(5),
                    timestampWib = c.getString(6)
                )
            }
        }
        return out
    }

    // ------------------------------------------------------------------ Helpers

    private fun readFileCursor(c: android.database.Cursor): IndexedFileRecord {
        val starIdx = c.getColumnIndex("is_starred")
        val archIdx = c.getColumnIndex("is_archived")
        val cgIdx = c.getColumnIndex("chunk_group")
        val ctIdx = c.getColumnIndex("chunk_total")
        val csIdx = c.getColumnIndex("chunk_size_bytes")
        return IndexedFileRecord(
            id = c.getLong(c.getColumnIndexOrThrow("id")),
            chatId = c.getLong(c.getColumnIndexOrThrow("chat_id")),
            uniqueKey = c.getString(c.getColumnIndexOrThrow("unique_key")),
            tdMessageId = c.getLong(c.getColumnIndexOrThrow("td_message_id")),
            tdFileId = c.getInt(c.getColumnIndexOrThrow("td_file_id")),
            folderPath = c.getString(c.getColumnIndexOrThrow("folder_path")),
            name = c.getString(c.getColumnIndexOrThrow("name")),
            mimeType = c.getString(c.getColumnIndexOrThrow("mime_type")),
            category = c.getString(c.getColumnIndexOrThrow("category")),
            sizeBytes = c.getLong(c.getColumnIndexOrThrow("size_bytes")),
            sha256 = c.getString(c.getColumnIndexOrThrow("sha256")),
            width = c.getInt(c.getColumnIndexOrThrow("width")),
            height = c.getInt(c.getColumnIndexOrThrow("height")),
            durationMs = c.getLong(c.getColumnIndexOrThrow("duration_ms")),
            localPath = c.getString(c.getColumnIndexOrThrow("local_path")),
            contentUri = c.getString(c.getColumnIndexOrThrow("content_uri")),
            source = c.getString(c.getColumnIndexOrThrow("source")),
            createdAtMs = c.getLong(c.getColumnIndexOrThrow("created_at_ms")),
            modifiedAtMs = c.getLong(c.getColumnIndexOrThrow("modified_at_ms")),
            importedAtMs = c.getLong(c.getColumnIndexOrThrow("imported_at_ms")),
            timestampWib = c.getString(c.getColumnIndexOrThrow("timestamp_wib")),
            isTrashed = c.getInt(c.getColumnIndexOrThrow("is_trashed")) == 1,
            trashedAtMs = c.getLong(c.getColumnIndexOrThrow("trashed_at_ms")),
            isFavorite = c.getInt(c.getColumnIndexOrThrow("is_fav")) == 1,
            isStarred = if (starIdx >= 0) c.getInt(starIdx) == 1 else false,
            isArchived = if (archIdx >= 0) c.getInt(archIdx) == 1 else false,
            chunkGroup = if (cgIdx >= 0 && !c.isNull(cgIdx)) c.getString(cgIdx) else "",
            chunkTotal = if (ctIdx >= 0 && !c.isNull(ctIdx)) c.getInt(ctIdx) else 0,
            chunkSizeBytes = if (csIdx >= 0 && !c.isNull(csIdx)) c.getLong(csIdx) else 0L
        )
    }

    fun computeUriSha256(uri: Uri): String = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        appContext.contentResolver.openInputStream(uri)?.buffered()?.use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        } ?: return ""
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrDefault("")

    data class UriMediaDim(val width: Int = 0, val height: Int = 0, val durationMs: Long = 0L)

    fun extractUriMediaMetadata(uri: Uri, mime: String): UriMediaDim {
        if (mime.startsWith("image/", ignoreCase = true)) {
            runCatching {
                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    val exif = ExifInterface(input)
                    val w = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0)
                    val h = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0)
                    if (w > 0 && h > 0) return UriMediaDim(w, h, 0L)
                }
            }
            runCatching {
                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeStream(input, null, opts)
                    if (opts.outWidth > 0 && opts.outHeight > 0) {
                        return UriMediaDim(opts.outWidth, opts.outHeight, 0L)
                    }
                }
            }
        } else if (mime.startsWith("video/", ignoreCase = true) || mime.startsWith("audio/", ignoreCase = true)) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(appContext, uri)
                val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                return UriMediaDim(w, h, dur)
            } catch (_: Throwable) {
            } finally {
                runCatching { retriever.release() }
            }
        }
        return UriMediaDim()
    }

    // ------------------------------------------------------------------ Phase 5: Global Indexed Search

    @Synchronized
    fun searchIndexedFiles(criteria: LocalSearchCriteria): List<IndexedFileRecord> {
        val where = mutableListOf<String>()
        val args = mutableListOf<String>()

        if (!criteria.includeTrashed) {
            where += "f.is_trashed=0"
        }

        criteria.chatIdFilter?.let { cid ->
            where += "f.chat_id=?"
            args += cid.toString()
        }

        val cleanQuery = criteria.query.trim()
        if (cleanQuery.isNotEmpty()) {
            where += "(f.name LIKE ? OR f.folder_path LIKE ? OR f.mime_type LIKE ? OR f.sha256 LIKE ?)"
            val like = "%$cleanQuery%"
            args += like
            args += like
            args += like
            args += like
        }

        val cleanExt = criteria.extension.trim().trimStart('.').lowercase(Locale.US)
        if (cleanExt.isNotEmpty()) {
            where += "LOWER(f.name) LIKE ?"
            args += "%.$cleanExt"
        }

        val cleanMime = criteria.mimeFilter.trim().lowercase(Locale.US)
        if (cleanMime.isNotEmpty()) {
            where += "(LOWER(f.mime_type) LIKE ? OR LOWER(f.category)=?)"
            args += "%$cleanMime%"
            args += cleanMime.removeSuffix("/")
        }

        criteria.minSizeBytes?.let { minSz ->
            where += "f.size_bytes >= ?"
            args += minSz.coerceAtLeast(0L).toString()
        }

        criteria.maxSizeBytes?.let { maxSz ->
            where += "f.size_bytes <= ?"
            args += maxSz.coerceAtLeast(0L).toString()
        }

        criteria.dateFromMs?.let { fromMs ->
            where += "f.modified_at_ms >= ?"
            args += fromMs.toString()
        }

        criteria.dateToMs?.let { toMs ->
            where += "f.modified_at_ms <= ?"
            args += toMs.toString()
        }

        val cleanFolder = normalizeFolderPath(criteria.folderPathFilter)
        if (cleanFolder.isNotEmpty()) {
            where += "(f.folder_path=? OR f.folder_path LIKE ?)"
            args += cleanFolder
            args += "$cleanFolder/%"
        }

        if (criteria.favoritesOnly) {
            where += "fav.file_id IS NOT NULL"
        }

        if (criteria.labelId != null) {
            where += "EXISTS (SELECT 1 FROM file_labels fl WHERE fl.file_id=f.id AND fl.label_id=?)"
            args += criteria.labelId.toString()
        } else if (criteria.labelName.isNotBlank()) {
            where += "EXISTS (SELECT 1 FROM file_labels fl INNER JOIN labels l ON l.id=fl.label_id WHERE fl.file_id=f.id AND LOWER(l.name)=LOWER(?))"
            args += criteria.labelName.trim()
        }

        if (criteria.duplicatesOnly) {
            if (criteria.chatIdFilter != null) {
                where += "f.sha256 != '' AND f.sha256 IN (SELECT sha256 FROM files WHERE chat_id=? AND is_trashed=0 AND sha256 != '' GROUP BY sha256 HAVING COUNT(*) > 1)"
                args += criteria.chatIdFilter.toString()
            } else {
                where += "f.sha256 != '' AND f.sha256 IN (SELECT sha256 FROM files WHERE is_trashed=0 AND sha256 != '' GROUP BY sha256 HAVING COUNT(*) > 1)"
            }
        }

        val whereSql = if (where.isEmpty()) "1=1" else where.joinToString(" AND ")
        val dir = if (criteria.ascending) "ASC" else "DESC"
        val orderSql = when (criteria.sortBy) {
            DriveSortField.NAME -> "f.name COLLATE NOCASE $dir, f.id $dir"
            DriveSortField.SIZE -> "f.size_bytes $dir, f.id $dir"
            DriveSortField.TYPE -> "f.category $dir, f.name COLLATE NOCASE ASC"
            DriveSortField.DATE -> "f.modified_at_ms $dir, f.id $dir"
        }
        args += criteria.limit.coerceIn(1, 2000).toString()

        val sql = """
            SELECT f.*, CASE WHEN fav.file_id IS NOT NULL THEN 1 ELSE 0 END AS is_fav
            FROM files f
            LEFT JOIN favorites fav ON fav.file_id = f.id
            WHERE $whereSql
            ORDER BY $orderSql
            LIMIT ?
        """.trimIndent()

        val out = mutableListOf<IndexedFileRecord>()
        readableDatabase.rawQuery(sql, args.toTypedArray()).use { c ->
            while (c.moveToNext()) out += readFileCursor(c)
        }
        return out
    }

    @Synchronized
    fun listAllLabels(): List<LabelRecord> {
        val out = mutableListOf<LabelRecord>()
        readableDatabase.rawQuery(
            "SELECT id, chat_id, name, color_hex, created_at_ms FROM labels ORDER BY name COLLATE NOCASE ASC, chat_id ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out += LabelRecord(c.getLong(0), c.getLong(1), c.getString(2), c.getString(3), c.getLong(4))
            }
        }
        return out
    }

    // ------------------------------------------------------------------ Phase 5: Storage Analyzer

    @Synchronized
    fun listLargestFiles(chatIdFilter: Long? = null, limit: Int = 25): List<IndexedFileRecord> {
        val where = if (chatIdFilter != null) "f.chat_id=? AND f.is_trashed=0" else "f.is_trashed=0"
        val args = if (chatIdFilter != null) {
            arrayOf(chatIdFilter.toString(), limit.coerceIn(1, 200).toString())
        } else {
            arrayOf(limit.coerceIn(1, 200).toString())
        }
        val out = mutableListOf<IndexedFileRecord>()
        readableDatabase.rawQuery(
            """
            SELECT f.*, CASE WHEN fav.file_id IS NOT NULL THEN 1 ELSE 0 END AS is_fav
            FROM files f
            LEFT JOIN favorites fav ON fav.file_id = f.id
            WHERE $where
            ORDER BY f.size_bytes DESC, f.id DESC
            LIMIT ?
            """.trimIndent(),
            args
        ).use { c ->
            while (c.moveToNext()) out += readFileCursor(c)
        }
        return out
    }

    @Synchronized
    fun getGlobalStorageAnalysis(largestLimit: Int = 20): GlobalStorageAnalysis {
        val db = readableDatabase
        val sources = listStorageSources()
        val countsByCat = hashMapOf<String, Long>()
        val bytesByCat = hashMapOf<String, Long>()
        var grandFiles = 0L
        var grandBytes = 0L

        db.rawQuery(
            "SELECT category, COUNT(*), COALESCE(SUM(size_bytes), 0) FROM files WHERE is_trashed=0 GROUP BY category",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val cat = c.getString(0)
                val cnt = c.getLong(1)
                val sz = c.getLong(2)
                countsByCat[cat] = cnt
                bytesByCat[cat] = sz
                grandFiles += cnt
                grandBytes += sz
            }
        }

        val totalFolders = db.rawQuery("SELECT COUNT(*) FROM virtual_folders", null)
            .use { if (it.moveToFirst()) it.getLong(0) else 0L }
        val totalFavorites = db.rawQuery(
            "SELECT COUNT(*) FROM favorites fav INNER JOIN files f ON f.id = fav.file_id WHERE f.is_trashed=0",
            null
        ).use { if (it.moveToFirst()) it.getLong(0) else 0L }
        val totalTrashed = db.rawQuery("SELECT COUNT(*) FROM files WHERE is_trashed=1", null)
            .use { if (it.moveToFirst()) it.getLong(0) else 0L }

        val categoryTotals = listOf(
            CategoryMetric(FileCategory.IMAGE, "Images", countsByCat[FileCategory.IMAGE] ?: 0L, bytesByCat[FileCategory.IMAGE] ?: 0L),
            CategoryMetric(FileCategory.VIDEO, "Videos", countsByCat[FileCategory.VIDEO] ?: 0L, bytesByCat[FileCategory.VIDEO] ?: 0L),
            CategoryMetric(FileCategory.AUDIO, "Audio", countsByCat[FileCategory.AUDIO] ?: 0L, bytesByCat[FileCategory.AUDIO] ?: 0L),
            CategoryMetric(FileCategory.DOCUMENT, "Documents", countsByCat[FileCategory.DOCUMENT] ?: 0L, bytesByCat[FileCategory.DOCUMENT] ?: 0L),
            CategoryMetric(FileCategory.ARCHIVE, "Archives", countsByCat[FileCategory.ARCHIVE] ?: 0L, bytesByCat[FileCategory.ARCHIVE] ?: 0L),
            CategoryMetric(FileCategory.OTHER, "Other Files", countsByCat[FileCategory.OTHER] ?: 0L, bytesByCat[FileCategory.OTHER] ?: 0L)
        )

        val perSource = sources.map { src ->
            val ov = getStorageOverview(src.chatId)
            val otherPair = db.rawQuery(
                "SELECT COUNT(*), COALESCE(SUM(size_bytes), 0) FROM files WHERE chat_id=? AND is_trashed=0 AND category=?",
                arrayOf(src.chatId.toString(), FileCategory.OTHER)
            ).use { if (it.moveToFirst()) it.getLong(0) to it.getLong(1) else 0L to 0L }
            val starredCnt = db.rawQuery(
                "SELECT COUNT(*) FROM files WHERE chat_id=? AND is_trashed=0 AND is_starred=1",
                arrayOf(src.chatId.toString())
            ).use { if (it.moveToFirst()) it.getLong(0) else 0L }
            val archivedCnt = db.rawQuery(
                "SELECT COUNT(*) FROM files WHERE chat_id=? AND is_trashed=0 AND is_archived=1",
                arrayOf(src.chatId.toString())
            ).use { if (it.moveToFirst()) it.getLong(0) else 0L }
            var dupCount = 0L
            var dupExtra = 0L
            db.rawQuery(
                """
                SELECT COUNT(*), COALESCE(SUM(size_bytes), 0), COALESCE(MAX(size_bytes), 0)
                FROM files
                WHERE chat_id=? AND is_trashed=0 AND sha256 != ''
                GROUP BY sha256
                HAVING COUNT(*) > 1
                """.trimIndent(),
                arrayOf(src.chatId.toString())
            ).use { c ->
                while (c.moveToNext()) {
                    val groupCnt = c.getLong(0)
                    val groupTotal = c.getLong(1)
                    val singleSize = c.getLong(2)
                    dupCount += groupCnt
                    dupExtra += (groupTotal - singleSize).coerceAtLeast(0L)
                }
            }
            SourceStorageAnalysis(
                source = src,
                overview = ov,
                otherMetric = CategoryMetric(FileCategory.OTHER, "Other Files", otherPair.first, otherPair.second),
                starredCount = starredCnt,
                archivedCount = archivedCnt,
                duplicateFileCount = dupCount,
                duplicateReclaimableBytes = dupExtra
            )
        }

        return GlobalStorageAnalysis(
            totalSources = sources.size,
            totalFiles = grandFiles,
            totalBytes = grandBytes,
            totalFolders = totalFolders,
            totalFavorites = totalFavorites,
            totalTrashed = totalTrashed,
            categoryTotals = categoryTotals,
            perSource = perSource,
            largestFiles = listLargestFiles(chatIdFilter = null, limit = largestLimit)
        )
    }

    // ------------------------------------------------------------------ Phase 5: Duplicate Manager

    @Synchronized
    fun listDuplicateGroups(chatIdFilter: Long? = null, includeTrashed: Boolean = false): List<DuplicateGroup> {
        val db = readableDatabase
        val whereParts = mutableListOf("sha256 != ''")
        val args = mutableListOf<String>()
        if (!includeTrashed) whereParts += "is_trashed=0"
        if (chatIdFilter != null) {
            whereParts += "chat_id=?"
            args += chatIdFilter.toString()
        }
        val baseWhere = whereParts.joinToString(" AND ")

        val hashes = mutableListOf<String>()
        db.rawQuery(
            """
            SELECT sha256
            FROM files
            WHERE $baseWhere
            GROUP BY sha256
            HAVING COUNT(*) > 1
            ORDER BY COALESCE(SUM(size_bytes), 0) DESC, COUNT(*) DESC
            LIMIT 250
            """.trimIndent(),
            args.toTypedArray()
        ).use { c ->
            while (c.moveToNext()) hashes += c.getString(0)
        }

        if (hashes.isEmpty()) return emptyList()

        val groups = mutableListOf<DuplicateGroup>()
        for (hash in hashes) {
            val fileWhere = mutableListOf("f.sha256=?")
            val fileArgs = mutableListOf(hash)
            if (!includeTrashed) fileWhere += "f.is_trashed=0"
            if (chatIdFilter != null) {
                fileWhere += "f.chat_id=?"
                fileArgs += chatIdFilter.toString()
            }
            val items = mutableListOf<IndexedFileRecord>()
            db.rawQuery(
                """
                SELECT f.*, CASE WHEN fav.file_id IS NOT NULL THEN 1 ELSE 0 END AS is_fav
                FROM files f
                LEFT JOIN favorites fav ON fav.file_id = f.id
                WHERE ${fileWhere.joinToString(" AND ")}
                ORDER BY f.imported_at_ms ASC, f.id ASC
                """.trimIndent(),
                fileArgs.toTypedArray()
            ).use { c ->
                while (c.moveToNext()) items += readFileCursor(c)
            }
            if (items.size > 1) {
                val unitSize = items.first().sizeBytes
                val total = items.sumOf { it.sizeBytes }
                val reclaimable = (total - unitSize).coerceAtLeast(0L)
                groups += DuplicateGroup(
                    sha256 = hash,
                    fileSizeBytes = unitSize,
                    totalGroupBytes = total,
                    reclaimableBytes = reclaimable,
                    files = items
                )
            }
        }
        return groups
    }

    @Synchronized
    fun removeDuplicateIndexReferences(fileIds: List<Long>, activityChatId: Long): Int {
        if (fileIds.isEmpty()) return 0
        val deleted = deleteFilesPermanently(fileIds)
        if (deleted > 0) {
            recordActivity(
                chatId = activityChatId,
                action = "remove_duplicate_index",
                targetName = "$deleted duplicate index entry(s)",
                detail = JSONObject().put("deleted", deleted).put("telegram_untouched", true)
            )
        }
        return deleted
    }

    // ------------------------------------------------------------------ Phase 5: Integrity Check Scope

    @Synchronized
    fun listFilesForIntegrityCheck(chatIdFilter: Long? = null, limit: Int = 1000): List<IndexedFileRecord> {
        val where = if (chatIdFilter != null) "f.chat_id=? AND f.is_trashed=0" else "f.is_trashed=0"
        val args = if (chatIdFilter != null) {
            arrayOf(chatIdFilter.toString(), limit.coerceIn(1, 3000).toString())
        } else {
            arrayOf(limit.coerceIn(1, 3000).toString())
        }
        val out = mutableListOf<IndexedFileRecord>()
        readableDatabase.rawQuery(
            """
            SELECT f.*, CASE WHEN fav.file_id IS NOT NULL THEN 1 ELSE 0 END AS is_fav
            FROM files f
            LEFT JOIN favorites fav ON fav.file_id = f.id
            WHERE $where
            ORDER BY f.modified_at_ms DESC, f.id DESC
            LIMIT ?
            """.trimIndent(),
            args
        ).use { c ->
            while (c.moveToNext()) out += readFileCursor(c)
        }
        return out
    }

    // ------------------------------------------------------------------ Phase 5: Encrypted Backup Snapshot Helpers

    @Synchronized
    fun exportBackupSnapshotJson(excludedSettingKeys: Set<String> = emptySet()): JSONObject {
        val db = readableDatabase

        val settingsObj = JSONObject()
        db.rawQuery("SELECT key, value FROM app_settings ORDER BY key ASC", null).use { c ->
            while (c.moveToNext()) {
                val key = c.getString(0)
                if (key !in excludedSettingKeys && !isSensitiveSettingKey(key)) {
                    settingsObj.put(key, c.getString(1))
                }
            }
        }

        val sourcesArr = JSONArray()
        listStorageSources().forEach { s ->
            sourcesArr.put(
                JSONObject()
                    .put("chat_id", s.chatId)
                    .put("title", s.title)
                    .put("kind", s.kind)
                    .put("is_active", s.isActive)
                    .put("added_at_ms", s.addedAtMs)
                    .put("added_at_wib", s.addedAtWib)
                    .put("last_synced_at", s.lastSyncedAt)
            )
        }

        val foldersArr = JSONArray()
        db.rawQuery(
            "SELECT chat_id, path, parent_path, name, created_at_ms, created_at_wib FROM virtual_folders ORDER BY chat_id ASC, path ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                foldersArr.put(
                    JSONObject()
                        .put("chat_id", c.getLong(0))
                        .put("path", c.getString(1))
                        .put("parent_path", c.getString(2))
                        .put("name", c.getString(3))
                        .put("created_at_ms", c.getLong(4))
                        .put("created_at_wib", c.getString(5))
                )
            }
        }

        val fileIdToKey = hashMapOf<Long, Pair<Long, String>>()
        val filesArr = JSONArray()
        db.rawQuery(
            """
            SELECT id, chat_id, unique_key, td_message_id, td_file_id, folder_path, name, mime_type,
                   category, size_bytes, sha256, width, height, duration_ms, source, created_at_ms,
                   modified_at_ms, imported_at_ms, timestamp_wib, is_trashed, trashed_at_ms,
                   is_starred, is_archived, chunk_group, chunk_total, chunk_size_bytes
            FROM files
            ORDER BY chat_id ASC, id ASC
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                val fid = c.getLong(0)
                val cid = c.getLong(1)
                val ukey = c.getString(2)
                fileIdToKey[fid] = cid to ukey
                filesArr.put(
                    JSONObject()
                        .put("chat_id", cid)
                        .put("unique_key", ukey)
                        .put("td_message_id", c.getLong(3))
                        .put("td_file_id", c.getInt(4))
                        .put("folder_path", c.getString(5))
                        .put("name", c.getString(6))
                        .put("mime_type", c.getString(7))
                        .put("category", c.getString(8))
                        .put("size_bytes", c.getLong(9))
                        .put("sha256", c.getString(10))
                        .put("width", c.getInt(11))
                        .put("height", c.getInt(12))
                        .put("duration_ms", c.getLong(13))
                        .put("source", c.getString(14))
                        .put("created_at_ms", c.getLong(15))
                        .put("modified_at_ms", c.getLong(16))
                        .put("imported_at_ms", c.getLong(17))
                        .put("timestamp_wib", c.getString(18))
                        .put("is_trashed", c.getInt(19) == 1)
                        .put("trashed_at_ms", c.getLong(20))
                        .put("is_starred", c.getInt(21) == 1)
                        .put("is_archived", c.getInt(22) == 1)
                        .put("chunk_group", c.getString(23))
                        .put("chunk_total", c.getInt(24))
                        .put("chunk_size_bytes", c.getLong(25))
                )
            }
        }

        val favoritesArr = JSONArray()
        db.rawQuery("SELECT file_id, chat_id, created_at_ms FROM favorites", null).use { c ->
            while (c.moveToNext()) {
                val ref = fileIdToKey[c.getLong(0)] ?: continue
                favoritesArr.put(
                    JSONObject()
                        .put("chat_id", ref.first)
                        .put("unique_key", ref.second)
                        .put("created_at_ms", c.getLong(2))
                )
            }
        }

        val labelIdToRef = hashMapOf<Long, Pair<Long, String>>()
        val labelsArr = JSONArray()
        db.rawQuery("SELECT id, chat_id, name, color_hex, created_at_ms FROM labels ORDER BY chat_id ASC, id ASC", null).use { c ->
            while (c.moveToNext()) {
                val lid = c.getLong(0)
                val cid = c.getLong(1)
                val name = c.getString(2)
                labelIdToRef[lid] = cid to name
                labelsArr.put(
                    JSONObject()
                        .put("chat_id", cid)
                        .put("name", name)
                        .put("color_hex", c.getString(3))
                        .put("created_at_ms", c.getLong(4))
                )
            }
        }

        val fileLabelsArr = JSONArray()
        db.rawQuery("SELECT file_id, label_id FROM file_labels", null).use { c ->
            while (c.moveToNext()) {
                val fRef = fileIdToKey[c.getLong(0)] ?: continue
                val lRef = labelIdToRef[c.getLong(1)] ?: continue
                fileLabelsArr.put(
                    JSONObject()
                        .put("chat_id", fRef.first)
                        .put("unique_key", fRef.second)
                        .put("label_chat_id", lRef.first)
                        .put("label_name", lRef.second)
                )
            }
        }

        return JSONObject()
            .put("db_settings", settingsObj)
            .put("storage_sources", sourcesArr)
            .put("virtual_folders", foldersArr)
            .put("files", filesArr)
            .put("favorites", favoritesArr)
            .put("labels", labelsArr)
            .put("file_labels", fileLabelsArr)
    }

    @Synchronized
    fun restoreBackupSnapshot(payload: JSONObject, excludedSettingKeys: Set<String> = emptySet()): BackupRestoreCounts {
        val db = writableDatabase
        val now = System.currentTimeMillis()
        var sourcesRestored = 0
        var foldersRestored = 0
        var filesRestored = 0
        var favoritesRestored = 0
        var labelsRestored = 0
        var labelLinksRestored = 0
        var settingsRestored = 0

        db.beginTransaction()
        try {
            val sourcesArr = payload.optJSONArray("storage_sources") ?: JSONArray()
            var anyActiveSource = false
            for (i in 0 until sourcesArr.length()) {
                val o = sourcesArr.optJSONObject(i) ?: continue
                val chatId = o.optLong("chat_id", 0L)
                val isActive = o.optBoolean("is_active", false)
                if (isActive) anyActiveSource = true
                val cv = ContentValues().apply {
                    put("chat_id", chatId)
                    put("title", o.optString("title").ifBlank { if (chatId == 0L) "Saved Messages (TDLib)" else "Telegram Storage ($chatId)" })
                    put("kind", o.optString("kind").ifBlank { SOURCE_CHANNEL })
                    put("is_active", if (isActive) 1 else 0)
                    put("added_at_ms", o.optLong("added_at_ms", now))
                    put("added_at_wib", o.optString("added_at_wib").ifBlank { formatWib(now) })
                    put("last_synced_at", o.optLong("last_synced_at", 0L))
                }
                db.insertWithOnConflict("storage_sources", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                sourcesRestored++
            }
            if (!anyActiveSource) {
                seedDefaultStorageSources(db)
            }

            val foldersArr = payload.optJSONArray("virtual_folders") ?: JSONArray()
            for (i in 0 until foldersArr.length()) {
                val o = foldersArr.optJSONObject(i) ?: continue
                val path = normalizeFolderPath(o.optString("path"))
                if (path.isEmpty()) continue
                val chatId = o.optLong("chat_id", 0L)
                val createdMs = o.optLong("created_at_ms", now)
                ensureFolderChainSilent(db, chatId, path, createdMs)
                foldersRestored++
            }

            val filesArr = payload.optJSONArray("files") ?: JSONArray()
            for (i in 0 until filesArr.length()) {
                val o = filesArr.optJSONObject(i) ?: continue
                val uniqueKey = o.optString("unique_key").trim()
                val name = o.optString("name").trim()
                if (uniqueKey.isEmpty() || name.isEmpty()) continue
                val chatId = o.optLong("chat_id", 0L)
                val folderPath = normalizeFolderPath(o.optString("folder_path"))
                val importedMs = o.optLong("imported_at_ms", now)
                if (folderPath.isNotEmpty()) {
                    ensureFolderChainSilent(db, chatId, folderPath, importedMs)
                }
                val cv = ContentValues().apply {
                    put("chat_id", chatId)
                    put("unique_key", uniqueKey)
                    put("td_message_id", o.optLong("td_message_id", 0L))
                    put("td_file_id", o.optInt("td_file_id", 0))
                    put("folder_path", folderPath)
                    put("name", name)
                    put("mime_type", o.optString("mime_type").ifBlank { mimeForName(name) })
                    put("category", o.optString("category").ifBlank { classifyCategory(mimeForName(name), name) })
                    put("size_bytes", o.optLong("size_bytes", 0L).coerceAtLeast(0L))
                    put("sha256", o.optString("sha256"))
                    put("width", o.optInt("width", 0).coerceAtLeast(0))
                    put("height", o.optInt("height", 0).coerceAtLeast(0))
                    put("duration_ms", o.optLong("duration_ms", 0L).coerceAtLeast(0L))
                    put("local_path", "")
                    put("content_uri", "")
                    put("source", o.optString("source").ifBlank { "tdlib" })
                    put("created_at_ms", o.optLong("created_at_ms", importedMs))
                    put("modified_at_ms", o.optLong("modified_at_ms", importedMs))
                    put("imported_at_ms", importedMs)
                    put("timestamp_wib", o.optString("timestamp_wib").ifBlank { formatWib(importedMs) })
                    put("is_trashed", if (o.optBoolean("is_trashed", false)) 1 else 0)
                    put("trashed_at_ms", o.optLong("trashed_at_ms", 0L))
                    put("is_starred", if (o.optBoolean("is_starred", false)) 1 else 0)
                    put("is_archived", if (o.optBoolean("is_archived", false)) 1 else 0)
                    put("chunk_group", o.optString("chunk_group"))
                    put("chunk_total", o.optInt("chunk_total", 0))
                    put("chunk_size_bytes", o.optLong("chunk_size_bytes", 0L))
                }
                db.insertWithOnConflict("files", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                filesRestored++
            }

            // Build key -> fileId map after restore
            val keyToFileId = hashMapOf<String, Long>()
            db.rawQuery("SELECT id, unique_key FROM files", null).use { c ->
                while (c.moveToNext()) keyToFileId[c.getString(1)] = c.getLong(0)
            }

            val favoritesArr = payload.optJSONArray("favorites") ?: JSONArray()
            for (i in 0 until favoritesArr.length()) {
                val o = favoritesArr.optJSONObject(i) ?: continue
                val ukey = o.optString("unique_key")
                val fid = keyToFileId[ukey] ?: continue
                val cv = ContentValues().apply {
                    put("file_id", fid)
                    put("chat_id", o.optLong("chat_id", 0L))
                    put("created_at_ms", o.optLong("created_at_ms", now))
                }
                db.insertWithOnConflict("favorites", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                favoritesRestored++
            }

            val labelsArr = payload.optJSONArray("labels") ?: JSONArray()
            for (i in 0 until labelsArr.length()) {
                val o = labelsArr.optJSONObject(i) ?: continue
                val name = o.optString("name").trim()
                if (name.isEmpty()) continue
                val cv = ContentValues().apply {
                    put("chat_id", o.optLong("chat_id", 0L))
                    put("name", name)
                    put("color_hex", o.optString("color_hex").ifBlank { "#505B92" })
                    put("created_at_ms", o.optLong("created_at_ms", now))
                }
                db.insertWithOnConflict("labels", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                labelsRestored++
            }

            val labelRefToId = hashMapOf<Pair<Long, String>, Long>()
            db.rawQuery("SELECT id, chat_id, name FROM labels", null).use { c ->
                while (c.moveToNext()) labelRefToId[c.getLong(1) to c.getString(2)] = c.getLong(0)
            }

            val fileLabelsArr = payload.optJSONArray("file_labels") ?: JSONArray()
            for (i in 0 until fileLabelsArr.length()) {
                val o = fileLabelsArr.optJSONObject(i) ?: continue
                val fid = keyToFileId[o.optString("unique_key")] ?: continue
                val lid = labelRefToId[o.optLong("label_chat_id", o.optLong("chat_id", 0L)) to o.optString("label_name")] ?: continue
                val cv = ContentValues().apply {
                    put("file_id", fid)
                    put("label_id", lid)
                }
                db.insertWithOnConflict("file_labels", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                labelLinksRestored++
            }

            val settingsObj = payload.optJSONObject("db_settings")
            if (settingsObj != null) {
                for (key in settingsObj.keys()) {
                    if (key in excludedSettingKeys || isSensitiveSettingKey(key)) continue
                    val cv = ContentValues().apply {
                        put("key", key)
                        put("value", settingsObj.optString(key))
                        put("updated_at_ms", now)
                    }
                    db.insertWithOnConflict("app_settings", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                    settingsRestored++
                }
            }

            val activeCid = db.rawQuery("SELECT chat_id FROM storage_sources WHERE is_active=1 LIMIT 1", null)
                .use { if (it.moveToFirst()) it.getLong(0) else CHAT_ID_SAVED_MESSAGES }
            recordActivityInternal(
                db,
                activeCid,
                "restore_backup",
                "$filesRestored file(s), $foldersRestored folder(s)",
                JSONObject()
                    .put("sources", sourcesRestored)
                    .put("folders", foldersRestored)
                    .put("files", filesRestored)
                    .put("labels", labelsRestored)
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        notifyChanged()
        return BackupRestoreCounts(
            sourcesRestored = sourcesRestored,
            foldersRestored = foldersRestored,
            filesRestored = filesRestored,
            favoritesRestored = favoritesRestored,
            labelsRestored = labelsRestored,
            labelLinksRestored = labelLinksRestored,
            settingsRestored = settingsRestored
        )
    }

    private fun isSensitiveSettingKey(key: String): Boolean {
        val lower = key.lowercase(Locale.US)
        return lower.contains("secret") ||
            lower.contains("api_hash") ||
            lower.contains("password") ||
            lower.contains("db_key") ||
            lower.contains("token") ||
            lower.contains("session")
    }

    // ------------------------------------------------------------------ Phase 6: Maintenance & Formatting

    @Synchronized
    fun getMaintenanceStats(): DatabaseMaintenanceStats {
        val db = readableDatabase
        fun count(table: String): Long =
            db.rawQuery("SELECT COUNT(*) FROM $table", null).use { if (it.moveToFirst()) it.getLong(0) else 0L }
        val dbFile = appContext.getDatabasePath(DB_NAME)
        val walFile = File("${dbFile.absolutePath}-wal")
        val size = (if (dbFile.exists()) dbFile.length() else 0L) + (if (walFile.exists()) walFile.length() else 0L)
        return DatabaseMaintenanceStats(
            dbSizeBytes = size,
            sourcesCount = count("storage_sources"),
            foldersCount = count("virtual_folders"),
            filesCount = count("files"),
            favoritesCount = count("favorites"),
            labelsCount = count("labels"),
            transfersCount = count("transfers"),
            activitiesCount = count("activity_log"),
            settingsCount = count("app_settings")
        )
    }

    @Synchronized
    fun rebuildLocalIndex(): Int {
        val db = writableDatabase
        val now = System.currentTimeMillis()
        var normalizedCount = 0
        db.beginTransaction()
        try {
            val rows = mutableListOf<Array<String>>()
            val ids = mutableListOf<Long>()
            val chatIds = mutableListOf<Long>()
            db.rawQuery("SELECT id, chat_id, folder_path, mime_type, name FROM files", null).use { c ->
                while (c.moveToNext()) {
                    ids += c.getLong(0)
                    chatIds += c.getLong(1)
                    rows += arrayOf(c.getString(2).orEmpty(), c.getString(3).orEmpty(), c.getString(4).orEmpty())
                }
            }
            for (idx in rows.indices) {
                val id = ids[idx]
                val chatId = chatIds[idx]
                val folderPath = rows[idx][0]
                val mime = rows[idx][1]
                val name = rows[idx][2]
                val cleanFolder = normalizeFolderPath(folderPath)
                if (cleanFolder.isNotEmpty()) {
                    ensureFolderChainSilent(db, chatId, cleanFolder, now)
                }
                val newCat = classifyCategory(mime, name)
                val cv = ContentValues().apply {
                    put("folder_path", cleanFolder)
                    put("category", newCat)
                }
                db.update("files", cv, "id=?", arrayOf(id.toString()))
                normalizedCount++
            }
            recordActivityInternal(
                db,
                activeChatId(),
                "rebuild_index",
                "$normalizedCount file(s) re-indexed",
                JSONObject().put("reindexed", normalizedCount)
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        runCatching {
            db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).close()
            db.execSQL("ANALYZE")
        }
        notifyChanged()
        return normalizedCount
    }

    @Synchronized
    fun resetAppSettingsToDefaults() {
        val active = activeChatId()
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("app_settings", null, null)
            val cv = ContentValues().apply {
                put("key", SETTING_ACTIVE_CHAT_ID)
                put("value", active.toString())
                put("updated_at_ms", System.currentTimeMillis())
            }
            db.insertWithOnConflict("app_settings", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            recordActivityInternal(db, active, "reset_settings", "App preferences restored to defaults", JSONObject())
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        notifyChanged()
    }

    fun formatConfiguredTimestamp(millis: Long): String {
        val pattern = getSetting(SETTING_DATE_FORMAT, "yyyy-MM-dd HH:mm").ifBlank { "yyyy-MM-dd HH:mm" }
        val tzId = getSetting(SETTING_TIMEZONE_ID, "Asia/Jakarta").ifBlank { "Asia/Jakarta" }
        val tz = if (tzId == "DEVICE_LOCAL") TimeZone.getDefault() else TimeZone.getTimeZone(tzId)
        val fmt = SimpleDateFormat(pattern, Locale.US).apply { timeZone = tz }
        return fmt.format(Date(millis))
    }

    companion object {
        private const val DB_NAME = "nexora_cloud.db"
        private const val DB_VERSION = 3

        const val CHAT_ID_SAVED_MESSAGES = 0L
        const val SOURCE_SAVED_MESSAGES = "saved_messages"
        const val SOURCE_CHANNEL = "channel"
        const val SOURCE_SUPERGROUP = "supergroup"
        const val SOURCE_LOCAL = "local"

        const val SETTING_ACTIVE_CHAT_ID = "active_chat_id"
        const val SETTING_THEME_NAME = "theme_name"
        const val SETTING_APP_STYLE = "app_style"
        const val SETTING_SURFACE_ALPHA = "theme_surface_alpha"
        const val SETTING_BACKDROP_BLUR_DP = "theme_backdrop_blur_dp"
        const val SETTING_BACKDROP_DIM_ALPHA = "theme_backdrop_dim_alpha"
        const val SETTING_WALLPAPER_PATH = "theme_wallpaper_path"
        const val SETTING_WALLPAPER_SCALE = "theme_wallpaper_scale"
        const val SETTING_CONTRAST_MODE = "theme_contrast_mode"
        const val SETTING_THUMB_CACHE_MAX_MB = "thumb_cache_max_mb"
        const val SETTING_PREVIEW_CACHE_MAX_MB = "preview_cache_max_mb"
        const val SETTING_DEFAULT_FOLDER = "default_upload_folder"
        const val SETTING_AUTO_ORGANIZE_BY_DATE = "auto_organize_by_date"
        const val SETTING_WIFI_ONLY_TRANSFERS = "wifi_only_transfers"
        const val SETTING_DOWNLOAD_TREE_URI = "saf_download_tree_uri"
        const val SETTING_TRANSFER_NOTIFICATIONS = "transfer_notifications"
        const val SETTING_TRANSFER_CONCURRENCY = "transfer_concurrency"
        const val SETTING_AUTO_RETRY_ENABLED = "transfer_auto_retry"
        const val SETTING_RETRY_INTERVAL_SEC = "transfer_retry_interval_sec"
        const val SETTING_REQUIRE_CHARGING = "transfer_require_charging"
        const val SETTING_REQUIRE_BATTERY_NOT_LOW = "transfer_require_battery_not_low"
        const val SETTING_BIOMETRIC_LOCK = "security_biometric_lock"
        const val SETTING_MASK_SENSITIVE_INPUTS = "security_mask_sensitive"
        const val SETTING_SQLITE_ENCRYPTION_MODE = "security_sqlite_encryption_mode"
        const val SETTING_GRID_DENSITY = "ui_grid_density"
        const val SETTING_DEFAULT_SORT_FIELD = "ui_default_sort_field"
        const val SETTING_DEFAULT_SORT_ASC = "ui_default_sort_asc"
        const val SETTING_DATE_FORMAT = "ui_date_format"
        const val SETTING_TIMEZONE_ID = "ui_timezone_id"

        private val ARCHIVE_EXTS = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz", "zst")
        private val DOC_EXTS = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "csv", "json", "xml", "rtf", "odt", "ods")
        private val IMAGE_EXTS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif", "dng", "svg")
        private val VIDEO_EXTS = setOf("mp4", "mkv", "mov", "webm", "avi", "m4v", "3gp")
        private val AUDIO_EXTS = setOf("mp3", "m4a", "flac", "wav", "ogg", "opus", "aac", "alac")

        @Volatile
        private var instance: LocalFileDatabase? = null

        fun get(context: Context): LocalFileDatabase = instance ?: synchronized(this) {
            instance ?: LocalFileDatabase(context.applicationContext).also { instance = it }
        }

        fun formatWib(millis: Long = System.currentTimeMillis()): String {
            val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'WIB'", Locale.US)
            fmt.timeZone = TimeZone.getTimeZone("Asia/Jakarta")
            return fmt.format(Date(millis))
        }

        fun normalizeFolderPath(raw: String): String =
            raw.trim()
                .replace('\\', '/')
                .split('/')
                .map { it.trim() }
                .filter { it.isNotEmpty() && it != "." && it != ".." }
                .joinToString("/")

        fun mimeForName(name: String): String {
            val ext = name.substringAfterLast('.', "").lowercase()
            return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        }

        fun classifyCategory(mime: String, fileName: String): String {
            val m = mime.lowercase()
            val ext = fileName.substringAfterLast('.', "").lowercase()
            return when {
                m.startsWith("image/") || ext in IMAGE_EXTS -> FileCategory.IMAGE
                m.startsWith("video/") || ext in VIDEO_EXTS -> FileCategory.VIDEO
                m.startsWith("audio/") || ext in AUDIO_EXTS -> FileCategory.AUDIO
                ext in ARCHIVE_EXTS || m.contains("zip") || m.contains("compressed") || m.contains("tar") || m.contains("7z") -> FileCategory.ARCHIVE
                m.startsWith("text/") || m == "application/pdf" || m.contains("word") || m.contains("excel") || m.contains("powerpoint") || m.contains("officedocument") || ext in DOC_EXTS -> FileCategory.DOCUMENT
                else -> FileCategory.OTHER
            }
        }
    }
}
