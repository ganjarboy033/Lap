package com.kruzenlab.nexoracloud.transfer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.kruzenlab.nexoracloud.core.AppLog
import com.kruzenlab.nexoracloud.core.TelegramAppConfiguration
import com.kruzenlab.nexoracloud.data.local.IndexedFileRecord
import com.kruzenlab.nexoracloud.data.local.LocalFileDatabase
import com.kruzenlab.nexoracloud.data.local.TransferRecord
import com.kruzenlab.nexoracloud.data.local.TransferStatus
import com.kruzenlab.nexoracloud.tdlib.TdCloud
import java.io.File
import java.util.concurrent.TimeUnit
import org.json.JSONObject

data class UploadReviewItem(
    val id: String,
    val uri: Uri,
    val name: String,
    val extension: String,
    val mimeType: String,
    val sizeBytes: Long,
    val relativeDir: String,
    val sha256: String,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val duplicateFile: IndexedFileRecord?,
    val chunkSizeBytes: Long,
    val estimatedChunks: Int,
    val validationError: String?,
    val selected: Boolean = validationError == null
) {
    val isChunked: Boolean get() = estimatedChunks > 1
    val hasDuplicate: Boolean get() = duplicateFile != null
}

data class BatchStartResult(
    val queuedCount: Int,
    val failedStagingCount: Int,
    val skippedInvalidCount: Int
)

/**
 * Inspects SAF file URIs and folder trees before upload so the mandatory Batch Upload Review Screen
 * displays exact size, extension, MIME, SHA-256 duplicates, and chunk estimates with zero fake values.
 */
object NexoraUploadStaging {
    const val MAX_TREE_SCAN_FILES = 5000

    fun joinFolder(vararg parts: String): String =
        parts.flatMap { it.replace('\\', '/').split('/') }
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != "." && it != ".." }
            .joinToString("/")

    fun configuredChunkSizeBytes(context: Context): Long {
        val mb = TelegramAppConfiguration.load(context).chunkSizeMb.coerceIn(50, 1900)
        return mb.toLong() * 1024L * 1024L
    }

    fun prepareFromUris(
        context: Context,
        db: LocalFileDatabase,
        targetChatId: Long,
        uris: List<Uri>
    ): List<UploadReviewItem> {
        val chunkBytes = configuredChunkSizeBytes(context)
        return uris.mapIndexedNotNull { idx, uri ->
            buildReviewItem(
                context = context,
                db = db,
                targetChatId = targetChatId,
                uri = uri,
                relativeDir = "",
                chunkBytes = chunkBytes,
                indexSeed = idx
            )
        }
    }

    fun prepareFromFolderTree(
        context: Context,
        db: LocalFileDatabase,
        targetChatId: Long,
        treeUri: Uri
    ): List<UploadReviewItem> {
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return emptyList()
        val chunkBytes = configuredChunkSizeBytes(context)
        val collected = ArrayList<Pair<Uri, String>>()

        fun walk(dir: DocumentFile, rel: String) {
            for (child in dir.listFiles()) {
                if (collected.size >= MAX_TREE_SCAN_FILES) return
                val childName = child.name?.trim().orEmpty()
                if (childName.isBlank()) continue
                if (child.isDirectory) {
                    val nextRel = if (rel.isEmpty()) childName else "$rel/$childName"
                    walk(child, nextRel)
                } else if (child.isFile) {
                    collected += child.uri to rel
                }
            }
        }
        val rootFolderName = root.name?.trim()?.ifBlank { "Folder" } ?: "Folder"
        walk(root, rootFolderName)

        return collected.mapIndexedNotNull { idx, pair ->
            buildReviewItem(
                context = context,
                db = db,
                targetChatId = targetChatId,
                uri = pair.first,
                relativeDir = pair.second,
                chunkBytes = chunkBytes,
                indexSeed = idx
            )
        }
    }

    fun refreshDuplicatesForTarget(
        db: LocalFileDatabase,
        targetChatId: Long,
        items: List<UploadReviewItem>
    ): List<UploadReviewItem> = items.map { item ->
        item.copy(duplicateFile = db.findDuplicateBySha256(targetChatId, item.sha256))
    }

    private fun buildReviewItem(
        context: Context,
        db: LocalFileDatabase,
        targetChatId: Long,
        uri: Uri,
        relativeDir: String,
        chunkBytes: Long,
        indexSeed: Int
    ): UploadReviewItem? {
        val resolver = context.contentResolver
        var displayName = "file_${System.currentTimeMillis()}_$indexSeed"
        var sizeBytes = 0L

        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) c.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                    if (sizeIdx >= 0 && !c.isNull(sizeIdx)) sizeBytes = c.getLong(sizeIdx)
                }
            }
        }
        if (sizeBytes <= 0L) {
            sizeBytes = runCatching {
                resolver.openAssetFileDescriptor(uri, "r")?.use { it.length.coerceAtLeast(0L) } ?: 0L
            }.getOrDefault(0L)
        }

        val mime = resolver.getType(uri)?.takeIf { it.isNotBlank() } ?: LocalFileDatabase.mimeForName(displayName)
        val ext = displayName.substringAfterLast('.', "").lowercase()
        val sha = db.computeUriSha256(uri)
        val dim = db.extractUriMediaMetadata(uri, mime)
        val dup = db.findDuplicateBySha256(targetChatId, sha)

        val clampedChunk = chunkBytes.coerceIn(TdCloud.MIN_CHUNK_BYTES, TdCloud.TELEGRAM_MAX_PART_BYTES)
        val chunks = if (sizeBytes <= 0L) 0 else ((sizeBytes + clampedChunk - 1L) / clampedChunk).toInt().coerceAtLeast(1)

        val validationError = when {
            sizeBytes <= 0L -> "Empty (0 B) file cannot be sent via Telegram document API."
            sha.isBlank() -> "Unable to read file stream (permission or unreadable source)."
            else -> null
        }

        return UploadReviewItem(
            id = "${uri}_$indexSeed",
            uri = uri,
            name = displayName,
            extension = ext,
            mimeType = mime,
            sizeBytes = sizeBytes,
            relativeDir = relativeDir,
            sha256 = sha,
            width = dim.width,
            height = dim.height,
            durationMs = dim.durationMs,
            duplicateFile = dup,
            chunkSizeBytes = clampedChunk,
            estimatedChunks = chunks,
            validationError = validationError,
            selected = validationError == null
        )
    }

    fun decodePreviewBitmap(context: Context, uri: Uri, mimeType: String, maxDimPx: Int = 180): Bitmap? {
        return if (mimeType.startsWith("image/", ignoreCase = true)) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (bounds.outWidth / sample > maxDimPx || bounds.outHeight / sample > maxDimPx) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sample.coerceAtLeast(1) }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            }.getOrNull()
        } else if (mimeType.startsWith("video/", ignoreCase = true)) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val frame = retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.frameAtTime
                frame?.let { bmp ->
                    val ratio = minOf(maxDimPx.toFloat() / bmp.width.coerceAtLeast(1), maxDimPx.toFloat() / bmp.height.coerceAtLeast(1))
                    if (ratio < 1f) {
                        Bitmap.createScaledBitmap(bmp, (bmp.width * ratio).toInt().coerceAtLeast(1), (bmp.height * ratio).toInt().coerceAtLeast(1), true)
                    } else bmp
                }
            } catch (_: Throwable) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        } else {
            null
        }
    }

    fun stageUriToLocalFile(context: Context, uri: Uri, displayName: String): File? = runCatching {
        val dir = File(context.filesDir, "nexora_staging").apply { mkdirs() }
        val clean = displayName.replace(Regex("[^A-Za-z0-9._ -]"), "_").ifBlank { "upload_item" }
        var target = File(dir, "${System.currentTimeMillis()}_$clean")
        var counter = 1
        while (target.exists()) {
            target = File(dir, "${System.currentTimeMillis()}_${counter}_$clean")
            counter++
        }
        context.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().buffered().use { output ->
                val buf = ByteArray(128 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    output.write(buf, 0, n)
                }
            }
        } ?: return@runCatching null
        if (target.length() <= 0L) {
            target.delete()
            return@runCatching null
        }
        target
    }.getOrNull()
}

/**
 * WorkManager-backed upload/download transfer scheduler with isolated chatId storage & retry persistence.
 */
object NexoraTransferEngine {
    private const val PREFS_RETRY = "nexora_transfer_retry_specs"

    private fun retryPrefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_RETRY, Context.MODE_PRIVATE)

    fun isWifiOnly(db: LocalFileDatabase): Boolean =
        db.getSetting(LocalFileDatabase.SETTING_WIFI_ONLY_TRANSFERS, "false") == "true"

    fun setWifiOnly(db: LocalFileDatabase, enabled: Boolean) {
        db.putSetting(LocalFileDatabase.SETTING_WIFI_ONLY_TRANSFERS, enabled.toString())
    }

    fun concurrencyLimit(db: LocalFileDatabase): Int =
        db.getSetting(LocalFileDatabase.SETTING_TRANSFER_CONCURRENCY, "2")
            .toIntOrNull()?.coerceIn(1, 4) ?: 2

    fun setConcurrencyLimit(db: LocalFileDatabase, limit: Int) {
        db.putSetting(LocalFileDatabase.SETTING_TRANSFER_CONCURRENCY, limit.coerceIn(1, 4).toString())
    }

    fun isAutoRetryEnabled(db: LocalFileDatabase): Boolean =
        db.getSetting(LocalFileDatabase.SETTING_AUTO_RETRY_ENABLED, "true") == "true"

    fun setAutoRetryEnabled(db: LocalFileDatabase, enabled: Boolean) {
        db.putSetting(LocalFileDatabase.SETTING_AUTO_RETRY_ENABLED, enabled.toString())
    }

    fun retryIntervalSeconds(db: LocalFileDatabase): Long =
        db.getSetting(LocalFileDatabase.SETTING_RETRY_INTERVAL_SEC, "30")
            .toLongOrNull()?.coerceIn(15L, 300L) ?: 30L

    fun setRetryIntervalSeconds(db: LocalFileDatabase, seconds: Long) {
        db.putSetting(LocalFileDatabase.SETTING_RETRY_INTERVAL_SEC, seconds.coerceIn(15L, 300L).toString())
    }

    fun isRequireCharging(db: LocalFileDatabase): Boolean =
        db.getSetting(LocalFileDatabase.SETTING_REQUIRE_CHARGING, "false") == "true"

    fun setRequireCharging(db: LocalFileDatabase, enabled: Boolean) {
        db.putSetting(LocalFileDatabase.SETTING_REQUIRE_CHARGING, enabled.toString())
    }

    fun isRequireBatteryNotLow(db: LocalFileDatabase): Boolean =
        db.getSetting(LocalFileDatabase.SETTING_REQUIRE_BATTERY_NOT_LOW, "false") == "true"

    fun setRequireBatteryNotLow(db: LocalFileDatabase, enabled: Boolean) {
        db.putSetting(LocalFileDatabase.SETTING_REQUIRE_BATTERY_NOT_LOW, enabled.toString())
    }

    private fun networkConstraints(db: LocalFileDatabase): Constraints =
        Constraints.Builder()
            .setRequiredNetworkType(if (isWifiOnly(db)) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .setRequiresCharging(isRequireCharging(db))
            .setRequiresBatteryNotLow(isRequireBatteryNotLow(db))
            .build()

    private fun saveSpec(context: Context, transferId: Long, json: JSONObject) {
        retryPrefs(context).edit().putString("t$transferId", json.toString()).apply()
    }

    fun spec(context: Context, transferId: Long): JSONObject? =
        retryPrefs(context).getString("t$transferId", null)?.let { raw ->
            runCatching { JSONObject(raw) }.getOrNull()
        }

    fun canRetryOrResume(context: Context, record: TransferRecord): Boolean =
        retryPrefs(context).contains("t${record.id}")

    fun removeSpec(context: Context, transferId: Long) {
        retryPrefs(context).edit().remove("t$transferId").apply()
    }

    fun startBatchUpload(
        context: Context,
        db: LocalFileDatabase,
        targetChatId: Long,
        baseFolder: String,
        selectedItems: List<UploadReviewItem>
    ): BatchStartResult {
        var queued = 0
        var failed = 0
        var skippedInvalid = 0

        for (item in selectedItems) {
            if (!item.selected) continue
            if (item.validationError != null || item.sizeBytes <= 0L) {
                skippedInvalid++
                continue
            }
            val staged = NexoraUploadStaging.stageUriToLocalFile(context, item.uri, item.name)
            if (staged == null) {
                failed++
                continue
            }
            val effectiveFolder = NexoraUploadStaging.joinFolder(baseFolder, item.relativeDir)
            val now = System.currentTimeMillis()
            val fileRowId = db.upsertFileRecord(
                chatId = targetChatId,
                uniqueKey = "upload:${targetChatId}:${item.sha256}:${now}:${queued}",
                folderPath = effectiveFolder,
                name = item.name,
                mimeType = item.mimeType,
                sizeBytes = item.sizeBytes,
                sha256 = item.sha256,
                width = item.width,
                height = item.height,
                durationMs = item.durationMs,
                localPath = staged.absolutePath,
                contentUri = item.uri.toString(),
                source = "local_staged",
                createdAtMs = now,
                modifiedAtMs = now,
                importedAtMs = now
            )

            enqueueUpload(
                context = context,
                db = db,
                chatId = targetChatId,
                fileRowId = fileRowId,
                stagedPath = staged.absolutePath,
                displayName = item.name,
                mimeType = item.mimeType,
                sizeBytes = item.sizeBytes,
                sha256 = item.sha256,
                folderPath = effectiveFolder,
                chunkTotal = item.estimatedChunks,
                chunkSizeBytes = item.chunkSizeBytes,
                existingId = null
            )

            db.recordActivity(
                chatId = targetChatId,
                action = "upload_queued",
                targetName = item.name,
                detail = JSONObject()
                    .put("size_bytes", item.sizeBytes)
                    .put("folder", effectiveFolder)
                    .put("chunks", item.estimatedChunks)
            )
            queued++
        }
        AppLog.info("Batch upload queued: $queued file(s), failed staging: $failed, skipped invalid: $skippedInvalid")
        return BatchStartResult(queued, failed, skippedInvalid)
    }

    fun enqueueUpload(
        context: Context,
        db: LocalFileDatabase,
        chatId: Long,
        fileRowId: Long,
        stagedPath: String,
        displayName: String,
        mimeType: String,
        sizeBytes: Long,
        sha256: String,
        folderPath: String,
        chunkTotal: Int,
        chunkSizeBytes: Long,
        existingId: Long? = null
    ): Long {
        val transferId = existingId ?: db.addTransfer(
            chatId = chatId,
            fileName = displayName,
            direction = "UPLOAD",
            status = TransferStatus.QUEUED,
            bytesTotal = sizeBytes,
            folderPath = folderPath,
            localUri = stagedPath,
            message = "Queued for Telegram upload",
            fileId = fileRowId,
            mimeType = mimeType,
            sha256 = sha256,
            chunkIndex = if (chunkTotal > 1) 1 else 0,
            chunkTotal = chunkTotal,
            chunkSizeBytes = chunkSizeBytes
        )
        val input = Data.Builder()
            .putLong(CloudTransferWorker.KEY_TRANSFER_ID, transferId)
            .putString(CloudTransferWorker.KEY_ACTION, CloudTransferWorker.ACTION_UPLOAD)
            .putLong(CloudTransferWorker.KEY_CHAT_ID, chatId)
            .putLong(CloudTransferWorker.KEY_FILE_ID, fileRowId)
            .putString(CloudTransferWorker.KEY_SOURCE_PATH, stagedPath)
            .putString(CloudTransferWorker.KEY_NAME, displayName)
            .putString(CloudTransferWorker.KEY_MIME, mimeType)
            .putString(CloudTransferWorker.KEY_FOLDER, folderPath)
            .putString(CloudTransferWorker.KEY_SHA256, sha256)
            .putLong(CloudTransferWorker.KEY_CHUNK_SIZE_BYTES, chunkSizeBytes)
            .build()

        val request = OneTimeWorkRequestBuilder<CloudTransferWorker>()
            .setConstraints(networkConstraints(db))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, retryIntervalSeconds(db), TimeUnit.SECONDS)
            .setInputData(input)
            .addTag("nexora-transfer-$transferId")
            .build()

        db.attachWorkId(transferId, request.id.toString())
        WorkManager.getInstance(context).enqueue(request)

        saveSpec(
            context = context,
            transferId = transferId,
            json = JSONObject()
                .put("type", CloudTransferWorker.ACTION_UPLOAD)
                .put("chatId", chatId)
                .put("fileId", fileRowId)
                .put("path", stagedPath)
                .put("name", displayName)
                .put("mime", mimeType)
                .put("size", sizeBytes)
                .put("sha256", sha256)
                .put("folder", folderPath)
                .put("chunkTotal", chunkTotal)
                .put("chunkSizeBytes", chunkSizeBytes)
        )
        return transferId
    }

    fun enqueueFileDownload(
        context: Context,
        db: LocalFileDatabase,
        file: IndexedFileRecord,
        treeUri: String,
        relativeSubDir: String = "",
        existingId: Long? = null
    ): Long {
        val transferId = existingId ?: db.addTransfer(
            chatId = file.chatId,
            fileName = file.name,
            direction = "DOWNLOAD",
            status = TransferStatus.QUEUED,
            bytesTotal = file.sizeBytes,
            folderPath = file.folderPath,
            localUri = file.contentUri.ifBlank { file.localPath },
            message = "Queued for SAF download",
            fileId = file.id,
            mimeType = file.mimeType,
            sha256 = file.sha256,
            chunkGroup = file.chunkGroup,
            chunkIndex = if (file.chunkTotal > 1) 1 else 0,
            chunkTotal = file.chunkTotal,
            chunkSizeBytes = file.chunkSizeBytes,
            treeUri = treeUri
        )

        val input = Data.Builder()
            .putLong(CloudTransferWorker.KEY_TRANSFER_ID, transferId)
            .putString(CloudTransferWorker.KEY_ACTION, CloudTransferWorker.ACTION_DOWNLOAD)
            .putLong(CloudTransferWorker.KEY_CHAT_ID, file.chatId)
            .putLong(CloudTransferWorker.KEY_FILE_ID, file.id)
            .putString(CloudTransferWorker.KEY_TREE_URI, treeUri)
            .putString(CloudTransferWorker.KEY_SUBDIR, relativeSubDir)
            .putString(CloudTransferWorker.KEY_NAME, file.name)
            .putString(CloudTransferWorker.KEY_MIME, file.mimeType)
            .putString(CloudTransferWorker.KEY_SHA256, file.sha256)
            .build()

        val request = OneTimeWorkRequestBuilder<CloudTransferWorker>()
            .setConstraints(networkConstraints(db))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, retryIntervalSeconds(db), TimeUnit.SECONDS)
            .setInputData(input)
            .addTag("nexora-transfer-$transferId")
            .build()

        db.attachWorkId(transferId, request.id.toString())
        WorkManager.getInstance(context).enqueue(request)

        saveSpec(
            context = context,
            transferId = transferId,
            json = JSONObject()
                .put("type", CloudTransferWorker.ACTION_DOWNLOAD)
                .put("chatId", file.chatId)
                .put("fileId", file.id)
                .put("treeUri", treeUri)
                .put("subDir", relativeSubDir)
                .put("name", file.name)
                .put("mime", file.mimeType)
                .put("sha256", file.sha256)
        )
        return transferId
    }

    fun enqueueBatchDownloads(
        context: Context,
        db: LocalFileDatabase,
        files: List<IndexedFileRecord>,
        treeUri: String
    ): Int {
        var count = 0
        for (file in files) {
            enqueueFileDownload(
                context = context,
                db = db,
                file = file,
                treeUri = treeUri,
                relativeSubDir = file.folderPath
            )
            count++
        }
        if (count > 0) {
            db.recordActivity(
                chatId = files.first().chatId,
                action = "download_queued",
                targetName = "$count file(s)",
                detail = JSONObject().put("tree_uri", treeUri)
            )
        }
        return count
    }

    fun retryTransfer(context: Context, db: LocalFileDatabase, record: TransferRecord): Boolean {
        val saved = spec(context, record.id) ?: return false
        NexoraTransferControl.clearFlags(record.id)
        db.markTransferQueued(record.id, "Retrying transfer...")
        return dispatchFromSpec(context, db, saved, existingId = record.id)
    }

    internal fun dispatchFromSpec(
        context: Context,
        db: LocalFileDatabase,
        json: JSONObject,
        existingId: Long?
    ): Boolean {
        return when (json.optString("type")) {
            CloudTransferWorker.ACTION_UPLOAD -> {
                val path = json.optString("path")
                val f = File(path)
                if (!f.isFile || !f.canRead()) return false
                enqueueUpload(
                    context = context,
                    db = db,
                    chatId = json.optLong("chatId", db.activeChatId()),
                    fileRowId = json.optLong("fileId", 0L),
                    stagedPath = path,
                    displayName = json.optString("name", f.name),
                    mimeType = json.optString("mime", LocalFileDatabase.mimeForName(f.name)),
                    sizeBytes = json.optLong("size", f.length()),
                    sha256 = json.optString("sha256", ""),
                    folderPath = json.optString("folder", ""),
                    chunkTotal = json.optInt("chunkTotal", 1),
                    chunkSizeBytes = json.optLong("chunkSizeBytes", TdCloud.DEFAULT_CHUNK_BYTES),
                    existingId = existingId
                )
                true
            }
            CloudTransferWorker.ACTION_DOWNLOAD -> {
                val fileId = json.optLong("fileId", 0L)
                val record = db.getFileById(fileId) ?: return false
                val tree = json.optString("treeUri", "")
                if (tree.isBlank()) return false
                enqueueFileDownload(
                    context = context,
                    db = db,
                    file = record,
                    treeUri = tree,
                    relativeSubDir = json.optString("subDir", ""),
                    existingId = existingId
                )
                true
            }
            else -> false
        }
    }
}
