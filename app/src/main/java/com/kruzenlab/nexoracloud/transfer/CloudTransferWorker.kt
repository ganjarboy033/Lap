package com.kruzenlab.nexoracloud.transfer

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.documentfile.provider.DocumentFile
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.WorkerParameters
import com.kruzenlab.nexoracloud.core.AppLog
import com.kruzenlab.nexoracloud.data.local.IndexedFileRecord
import com.kruzenlab.nexoracloud.data.local.LocalFileDatabase
import com.kruzenlab.nexoracloud.data.local.TransferStatus
import com.kruzenlab.nexoracloud.tdlib.TdCloud
import com.kruzenlab.nexoracloud.tdlib.TdResumeHook
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.OutputStream
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import org.json.JSONObject

/**
 * WorkManager CoroutineWorker executing TDLib uploads and SAF downloads with real throughput calculation,
 * pause/resume recovery, cancellation cleanup, and SHA-256 checksum verification.
 */
class CloudTransferWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val transferId = inputData.getLong(KEY_TRANSFER_ID, -1L)
        val db = LocalFileDatabase.get(applicationContext)
        val currentStatus = if (transferId >= 0) db.transferStatus(transferId) else ""
        if (currentStatus == TransferStatus.PAUSED || currentStatus == TransferStatus.CANCELLED) {
            return Result.success()
        }

        val action = inputData.getString(KEY_ACTION).orEmpty()
        var slotAcquired = false
        return try {
            NexoraTransferControl.acquireTransferSlot(NexoraTransferEngine.concurrencyLimit(db))
            slotAcquired = true
            when (action) {
                ACTION_UPLOAD -> executeUpload(db, transferId)
                ACTION_DOWNLOAD -> executeDownload(db, transferId)
                else -> fail(db, transferId, "Unknown transfer action '$action'", "")
            }
        } catch (e: CancellationException) {
            if (NexoraTransferControl.isPauseRequested(transferId)) {
                db.updateTransferStatus(transferId, TransferStatus.PAUSED, "Paused by user")
            } else {
                db.updateTransferStatus(transferId, TransferStatus.CANCELLED, "Cancelled by user")
                runCatching { TdCloud.get(applicationContext).discardChunkResume("t$transferId") }
            }
            throw e
        } catch (e: Throwable) {
            if (NexoraTransferControl.isPauseRequested(transferId)) {
                db.updateTransferStatus(transferId, TransferStatus.PAUSED, "Paused by user")
                return Result.success()
            }
            if (NexoraTransferControl.isCancelRequested(transferId) || isStopped) {
                db.updateTransferStatus(transferId, TransferStatus.CANCELLED, "Cancelled by user")
                runCatching { TdCloud.get(applicationContext).discardChunkResume("t$transferId") }
                return Result.failure()
            }
            if (
                NexoraTransferEngine.isAutoRetryEnabled(db) &&
                e is IOException &&
                e !is FileNotFoundException &&
                runAttemptCount < MAX_ATTEMPTS
            ) {
                val diag = NexoraTransferControl.describeError(e)
                db.markTransferQueued(
                    transferId,
                    "Retrying (${runAttemptCount + 1}/$MAX_ATTEMPTS): ${diag.substringBefore('[')}"
                )
                return Result.retry()
            }
            val detail = NexoraTransferControl.describeError(e)
            val headline = detail.substringBefore(" [").ifBlank { detail }
            AppLog.err("Transfer #$transferId failed: $detail")
            db.updateTransferStatus(transferId, TransferStatus.FAILED, headline, detail)
            postNotification(db, transferId, inputData.getString(KEY_NAME) ?: "File", "Transfer failed")
            runCatching { TdCloud.get(applicationContext).discardChunkResume("t$transferId") }
            Result.failure()
        } finally {
            if (slotAcquired) NexoraTransferControl.releaseTransferSlot()
        }
    }

    private suspend fun executeUpload(db: LocalFileDatabase, transferId: Long): Result {
        val chatId = inputData.getLong(KEY_CHAT_ID, db.activeChatId())
        val fileRowId = inputData.getLong(KEY_FILE_ID, 0L)
        val sourcePath = inputData.getString(KEY_SOURCE_PATH)
            ?: return fail(db, transferId, "Missing staged upload path", "Source file path was omitted from WorkManager input.")
        val file = File(sourcePath)
        if (!file.isFile || !file.canRead()) {
            return fail(db, transferId, "Source file unavailable", "Staged upload file does not exist or cannot be read: $sourcePath")
        }
        val displayName = inputData.getString(KEY_NAME).orEmpty().ifBlank { file.name }
        val folderPath = inputData.getString(KEY_FOLDER).orEmpty()
        val preSha = inputData.getString(KEY_SHA256).orEmpty()
        val chunkSizeBytes = inputData.getLong(KEY_CHUNK_SIZE_BYTES, TdCloud.DEFAULT_CHUNK_BYTES)

        db.markTransferRunning(transferId, "Uploading to Telegram storage...")
        setProgress(Data.Builder().putInt(KEY_PROGRESS, 0).putString(KEY_MESSAGE, "Connecting TDLib").build())

        val meter = RealSpeedMeter()
        var lastSavedBytes = 0L
        var lastSavedElapsedMs = SystemClock.elapsedRealtime()
        val resumeHook = TdResumeHook("t$transferId") { NexoraTransferControl.isPauseRequested(transferId) }

        val result = runInterruptible(Dispatchers.IO) {
            TdCloud.get(applicationContext).uploadFileToStorage(
                dbChatId = chatId,
                file = file,
                displayName = displayName,
                folderPath = folderPath,
                precomputedSha256 = preSha,
                chunkSizeBytes = chunkSizeBytes,
                resumeHook = resumeHook
            ) { bytesDone, bytesTotal, chunkIdx, chunkTot, chunkGroup ->
                val speed = meter.sample(bytesDone)
                val now = SystemClock.elapsedRealtime()
                if (
                    bytesDone - lastSavedBytes >= 256L * 1024L ||
                    now - lastSavedElapsedMs >= 450L ||
                    (bytesTotal > 0L && bytesDone >= bytesTotal)
                ) {
                    val statusMsg = if (chunkTot > 1) {
                        "Uploading chunk $chunkIdx/$chunkTot"
                    } else {
                        "Uploading via Telegram TDLib"
                    }
                    db.updateTransferProgressMetrics(
                        id = transferId,
                        done = bytesDone,
                        total = bytesTotal,
                        speedBps = speed,
                        chunkIndex = chunkIdx,
                        chunkTotal = chunkTot,
                        chunkGroup = chunkGroup,
                        message = statusMsg
                    )
                    lastSavedBytes = bytesDone
                    lastSavedElapsedMs = now
                }
            }
        }

        if (fileRowId > 0L) {
            db.updateFileUploadResult(
                fileId = fileRowId,
                tdMessageId = result.headMessageId,
                tdFileId = result.tdFileId,
                sha256 = result.sha256,
                chunkGroup = result.chunkGroup,
                chunkTotal = result.chunkTotal,
                chunkSizeBytes = result.chunkSizeBytes,
                source = "tdlib"
            )
        }

        val totalSize = file.length()
        db.updateTransferProgressMetrics(
            id = transferId,
            done = totalSize,
            total = totalSize,
            speedBps = 0L,
            chunkIndex = result.chunkTotal,
            chunkTotal = result.chunkTotal,
            chunkGroup = result.chunkGroup,
            message = "Upload finished"
        )
        val doneMsg = if (result.chunkTotal > 1) {
            "Uploaded (${result.chunkTotal} chunks · SHA-256 ${result.sha256.take(10)}…)"
        } else {
            "Uploaded to Telegram · SHA-256 ${result.sha256.take(10)}…"
        }
        db.updateTransferStatus(transferId, TransferStatus.COMPLETED, doneMsg)
        db.recordActivity(
            chatId = chatId,
            action = "upload_completed",
            targetName = displayName,
            detail = JSONObject()
                .put("size_bytes", totalSize)
                .put("td_message_id", result.headMessageId)
                .put("chunks", result.chunkTotal)
        )
        if (file.parentFile?.name == "nexora_staging") {
            runCatching { file.delete() }
        }
        postNotification(db, transferId, displayName, "Upload complete")
        return Result.success()
    }

    private suspend fun executeDownload(db: LocalFileDatabase, transferId: Long): Result {
        val fileRowId = inputData.getLong(KEY_FILE_ID, 0L)
        val treeUri = inputData.getString(KEY_TREE_URI)
            ?: return fail(db, transferId, "Download folder not selected", "SAF tree URI is missing.")
        val subDir = inputData.getString(KEY_SUBDIR).orEmpty()
        val record = db.getFileById(fileRowId)
            ?: return fail(db, transferId, "File record not found", "Indexed SQLite file #$fileRowId no longer exists.")

        db.markTransferRunning(transferId, "Preparing SAF destination...")
        val (outDoc, outName) = prepareSafOutput(db, transferId, treeUri, subDir, record.name, record.mimeType)
            ?: return Result.failure()

        val meter = RealSpeedMeter()
        var lastSavedBytes = 0L
        var lastSavedElapsedMs = SystemClock.elapsedRealtime()

        try {
            val stream = applicationContext.contentResolver.openOutputStream(outDoc.uri, "w")
                ?: throw IOException("Unable to open SAF output stream for '$outName'.")

            var copiedBytes = 0L
            var actualSha = ""
            var expectedSha = record.sha256.trim()
            var shaVerified = false
            var shaMatches = true

            stream.use { output ->
                if (record.tdMessageId != 0L || record.tdFileId != 0) {
                    val tdRes = runInterruptible(Dispatchers.IO) {
                        TdCloud.get(applicationContext).downloadFileToOutputStream(record, output) { done, total, cIdx, cTot ->
                            val speed = meter.sample(done)
                            val now = SystemClock.elapsedRealtime()
                            if (
                                done - lastSavedBytes >= 256L * 1024L ||
                                now - lastSavedElapsedMs >= 450L ||
                                (total > 0L && done >= total)
                            ) {
                                val msg = if (cTot > 1) {
                                    "Downloading chunk $cIdx/$cTot"
                                } else {
                                    "Downloading via Telegram TDLib"
                                }
                                db.updateTransferProgressMetrics(
                                    id = transferId,
                                    done = done,
                                    total = total,
                                    speedBps = speed,
                                    chunkIndex = cIdx,
                                    chunkTotal = cTot,
                                    chunkGroup = record.chunkGroup,
                                    message = msg
                                )
                                lastSavedBytes = done
                                lastSavedElapsedMs = now
                            }
                        }
                    }
                    copiedBytes = tdRes.bytesCopied
                    actualSha = tdRes.actualSha256
                    expectedSha = tdRes.expectedSha256
                    shaVerified = tdRes.sha256Verified
                    shaMatches = tdRes.sha256Matches
                } else {
                    val localCopy = runInterruptible(Dispatchers.IO) {
                        copyLocalSourceWithSha(record, output) { done, total ->
                            val speed = meter.sample(done)
                            val now = SystemClock.elapsedRealtime()
                            if (
                                done - lastSavedBytes >= 256L * 1024L ||
                                now - lastSavedElapsedMs >= 450L ||
                                (total > 0L && done >= total)
                            ) {
                                db.updateTransferProgressMetrics(
                                    id = transferId,
                                    done = done,
                                    total = total,
                                    speedBps = speed,
                                    message = "Exporting local copy to SAF"
                                )
                                lastSavedBytes = done
                                lastSavedElapsedMs = now
                            }
                        }
                    }
                    copiedBytes = localCopy.first
                    actualSha = localCopy.second
                    shaVerified = expectedSha.length == 64
                    shaMatches = !shaVerified || actualSha.equals(expectedSha, ignoreCase = true)
                }
            }

            if (shaVerified && !shaMatches) {
                runCatching { outDoc.delete() }
                return fail(
                    db,
                    transferId,
                    "SHA-256 verification failed",
                    "Expected SHA-256 $expectedSha but downloaded bytes produced $actualSha."
                )
            }

            val finalTotal = maxOf(record.sizeBytes, copiedBytes)
            db.updateTransferProgressMetrics(
                id = transferId,
                done = copiedBytes,
                total = finalTotal,
                speedBps = 0L,
                chunkIndex = record.chunkTotal,
                chunkTotal = record.chunkTotal,
                chunkGroup = record.chunkGroup,
                message = "Saved to SAF"
            )
            val summary = if (shaVerified) {
                "Saved '$outName' · SHA-256 verified"
            } else {
                "Saved '$outName' (${copiedBytes} B)"
            }
            db.updateTransferStatus(transferId, TransferStatus.COMPLETED, summary)
            db.recordActivity(
                chatId = record.chatId,
                action = "download_completed",
                targetName = outName,
                detail = JSONObject()
                    .put("size_bytes", copiedBytes)
                    .put("sha256_verified", shaVerified)
                    .put("sha256", actualSha)
            )
            postNotification(db, transferId, outName, "Download complete")
            return Result.success()
        } catch (t: Throwable) {
            runCatching { outDoc.delete() }
            throw t
        }
    }

    private fun copyLocalSourceWithSha(
        record: IndexedFileRecord,
        output: OutputStream,
        onBytes: (Long, Long) -> Unit
    ): Pair<Long, String> {
        val localFile = record.localPath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.isFile && it.canRead() }
        val inputStream = when {
            localFile != null -> localFile.inputStream().buffered()
            record.contentUri.isNotBlank() -> applicationContext.contentResolver.openInputStream(Uri.parse(record.contentUri))?.buffered()
            else -> null
        } ?: throw IOException("File '${record.name}' has no TDLib ID or readable local URI.")

        val digest = MessageDigest.getInstance("SHA-256")
        var copied = 0L
        val total = maxOf(record.sizeBytes, localFile?.length() ?: 0L)
        inputStream.use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                output.write(buf, 0, n)
                digest.update(buf, 0, n)
                copied += n
                onBytes(copied, total)
            }
        }
        output.flush()
        val hex = digest.digest().joinToString("") { "%02x".format(it) }
        return copied to hex
    }

    private fun prepareSafOutput(
        db: LocalFileDatabase,
        transferId: Long,
        treeUri: String,
        subDir: String,
        name: String,
        mime: String
    ): Pair<DocumentFile, String>? {
        val root = DocumentFile.fromTreeUri(applicationContext, Uri.parse(treeUri))
        if (root == null) {
            fail(db, transferId, "Download folder unreachable", "Cannot open SAF tree URI ($treeUri). Re-select destination folder.")
            return null
        }
        if (!root.canWrite()) {
            fail(db, transferId, "Write permission denied", "Selected SAF folder (${NexoraSaf.label(treeUri)}) is read-only. Re-grant folder permission.")
            return null
        }
        val parent = if (subDir.isBlank()) root else NexoraSaf.ensureDir(root, subDir)
        if (parent == null) {
            fail(db, transferId, "Subfolder creation failed", "Failed to create virtual subfolder '$subDir' inside ${NexoraSaf.label(treeUri)}.")
            return null
        }
        val unique = NexoraSaf.uniqueName(parent, name)
        val created = parent.createFile(mime.ifBlank { "application/octet-stream" }, unique)
        if (created == null) {
            fail(db, transferId, "Output file creation failed", "DocumentFile.createFile returned null for '$unique'.")
            return null
        }
        return created to unique
    }

    private fun postNotification(db: LocalFileDatabase, id: Long, fileName: String, title: String) {
        if (db.getSetting(LocalFileDatabase.SETTING_TRANSFER_NOTIFICATIONS, "true") != "true") return
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "nexora_transfers"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "NEXORA Transfers",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifications for Telegram TDLib uploads and SAF downloads"
            }
            manager.createNotificationChannel(channel)
        }
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            android.app.Notification.Builder(applicationContext, channelId)
        } else {
            @Suppress("DEPRECATION")
            android.app.Notification.Builder(applicationContext)
        }
        val notification = builder
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(fileName)
            .setAutoCancel(true)
            .build()
        runCatching { manager.notify((id % Int.MAX_VALUE).toInt(), notification) }
    }

    private fun fail(db: LocalFileDatabase, id: Long, message: String, detail: String): Result {
        if (id >= 0) db.updateTransferStatus(id, TransferStatus.FAILED, message, detail.ifBlank { message })
        return Result.failure()
    }

    private class RealSpeedMeter {
        private var windowStartMs = SystemClock.elapsedRealtime()
        private var windowStartBytes = 0L
        private var smoothedBps = 0L

        fun sample(totalBytesSoFar: Long): Long {
            val now = SystemClock.elapsedRealtime()
            val dtMs = now - windowStartMs
            val db = (totalBytesSoFar - windowStartBytes).coerceAtLeast(0L)
            if (dtMs >= 400L && db > 0L) {
                val instantBps = (db * 1000L) / dtMs.coerceAtLeast(1L)
                smoothedBps = if (smoothedBps == 0L) {
                    instantBps
                } else {
                    ((smoothedBps * 65L) + (instantBps * 35L)) / 100L
                }
                windowStartMs = now
                windowStartBytes = totalBytesSoFar
            }
            return smoothedBps
        }
    }

    companion object {
        const val KEY_TRANSFER_ID = "transfer_id"
        const val KEY_ACTION = "action"
        const val KEY_CHAT_ID = "chat_id"
        const val KEY_FILE_ID = "file_id"
        const val KEY_SOURCE_PATH = "source_path"
        const val KEY_TREE_URI = "tree_uri"
        const val KEY_SUBDIR = "subdir"
        const val KEY_NAME = "name"
        const val KEY_MIME = "mime"
        const val KEY_FOLDER = "folder"
        const val KEY_SHA256 = "sha256"
        const val KEY_CHUNK_SIZE_BYTES = "chunk_size_bytes"
        const val KEY_PROGRESS = "progress"
        const val KEY_MESSAGE = "message"

        const val ACTION_UPLOAD = "upload"
        const val ACTION_DOWNLOAD = "download"
        const val MAX_ATTEMPTS = 4
    }
}
