package com.kruzenlab.nexoracloud.transfer

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import androidx.work.WorkManager
import com.kruzenlab.nexoracloud.data.local.LocalFileDatabase
import com.kruzenlab.nexoracloud.data.local.TransferRecord
import com.kruzenlab.nexoracloud.data.local.TransferStatus
import com.kruzenlab.nexoracloud.tdlib.TdClient
import com.kruzenlab.nexoracloud.tdlib.TdCloud
import com.kruzenlab.nexoracloud.tdlib.TdException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URLDecoder
import java.net.UnknownHostException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.SSLException
import kotlinx.coroutines.delay

/**
 * Storage Access Framework (SAF) helpers supporting Internal Storage, SD Card, and USB OTG trees.
 */
object NexoraSaf {
    private val illegalChars = Regex("[\\\\/:*?\"<>|]")

    fun safeSegment(name: String): String =
        name.replace(illegalChars, "_").trim().ifBlank { "folder" }

    fun ensureDir(root: DocumentFile, relative: String): DocumentFile? {
        var current = root
        for (raw in relative.replace('\\', '/').split('/')) {
            val segment = raw.trim()
            if (segment.isEmpty() || segment == "." || segment == "..") continue
            val safe = safeSegment(segment)
            val existing = current.findFile(safe)
            current = if (existing != null && existing.isDirectory) {
                existing
            } else {
                current.createDirectory(safe) ?: return null
            }
        }
        return current
    }

    fun uniqueName(folder: DocumentFile, original: String): String {
        if (folder.findFile(original) == null) return original
        val base = original.substringBeforeLast('.', original)
        val ext = original.substringAfterLast('.', "")
        var n = 1
        while (true) {
            val candidate = if (ext.isBlank()) "$base ($n)" else "$base ($n).$ext"
            if (folder.findFile(candidate) == null) return candidate
            n++
        }
    }

    fun label(uri: String?): String {
        if (uri.isNullOrBlank()) return "Not selected"
        val decoded = runCatching {
            URLDecoder.decode(Uri.parse(uri).lastPathSegment.orEmpty(), "UTF-8")
        }.getOrNull().orEmpty()
        return decoded.ifBlank { uri }
    }

    fun canWrite(context: Context, uri: String?): Boolean {
        if (uri.isNullOrBlank()) return false
        return runCatching {
            DocumentFile.fromTreeUri(context, Uri.parse(uri))?.canWrite() == true
        }.getOrDefault(false)
    }

    fun removableVolumeLabel(context: Context): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            val sm = context.getSystemService(Context.STORAGE_SERVICE) as StorageManager
            val volume = sm.storageVolumes.firstOrNull {
                it.isRemovable && !it.isPrimary && it.state == Environment.MEDIA_MOUNTED
            }
            volume?.getDescription(context)?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    fun removableVolumeInitialUri(context: Context): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            val sm = context.getSystemService(Context.STORAGE_SERVICE) as StorageManager
            val volume = sm.storageVolumes.firstOrNull {
                it.isRemovable && !it.isPrimary && it.state == Environment.MEDIA_MOUNTED
            } ?: return null
            @Suppress("DEPRECATION")
            volume.createOpenDocumentTreeIntent()
                .getParcelableExtra<Uri>(DocumentsContract.EXTRA_INITIAL_URI)
        }.getOrNull()
    }

    fun persistTreePermission(context: Context, treeUri: Uri, writeAccess: Boolean) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
            if (writeAccess) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0
        runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        }
    }

    fun savedDownloadTreeUri(db: LocalFileDatabase): String? =
        db.getSetting(LocalFileDatabase.SETTING_DOWNLOAD_TREE_URI, "").takeIf { it.isNotBlank() }

    fun saveDownloadTreeUri(db: LocalFileDatabase, treeUri: String) {
        db.putSetting(LocalFileDatabase.SETTING_DOWNLOAD_TREE_URI, treeUri)
    }
}

/**
 * Pause, resume, cancel, retry, and error diagnostic controller for NEXORA transfers.
 */
object NexoraTransferControl {
    private val pauseRequested: MutableSet<Long> = ConcurrentHashMap.newKeySet()
    private val cancelRequested: MutableSet<Long> = ConcurrentHashMap.newKeySet()
    private val slotLock = Any()
    @Volatile
    private var activeSlots: Int = 0

    suspend fun acquireTransferSlot(maxConcurrent: Int) {
        val cap = maxConcurrent.coerceIn(1, 4)
        while (true) {
            val acquired = synchronized(slotLock) {
                if (activeSlots < cap) {
                    activeSlots++
                    true
                } else {
                    false
                }
            }
            if (acquired) return
            delay(150L)
        }
    }

    fun releaseTransferSlot() {
        synchronized(slotLock) {
            if (activeSlots > 0) activeSlots--
        }
    }

    fun isPauseRequested(id: Long): Boolean = id in pauseRequested
    fun isCancelRequested(id: Long): Boolean = id in cancelRequested

    fun clearFlags(id: Long) {
        pauseRequested.remove(id)
        cancelRequested.remove(id)
    }

    fun isActive(r: TransferRecord): Boolean =
        r.status == TransferStatus.QUEUED || r.status == TransferStatus.RUNNING

    fun isPaused(r: TransferRecord): Boolean = r.status == TransferStatus.PAUSED

    fun isRetryable(r: TransferRecord): Boolean =
        r.status == TransferStatus.FAILED || r.status == TransferStatus.CANCELLED

    fun pause(context: Context, db: LocalFileDatabase, record: TransferRecord): Boolean {
        if (!isActive(record)) return false
        if (!NexoraTransferEngine.canRetryOrResume(context, record)) return false
        cancelRequested.remove(record.id)
        pauseRequested.add(record.id)

        val isChunkedUpload = record.direction == "UPLOAD" && record.chunkTotal > 1
        val note = when {
            isChunkedUpload -> "Paused at chunk ${record.chunkIndex.coerceAtLeast(1)}/${record.chunkTotal} (${record.progress}%)"
            record.direction == "UPLOAD" -> "Paused (${record.progress}% · resumes cleanly)"
            else -> "Paused at ${record.progress}%"
        }
        db.updateTransferStatus(record.id, TransferStatus.PAUSED, note)
        cancelWork(context, record.workId)
        return true
    }

    fun resume(context: Context, db: LocalFileDatabase, record: TransferRecord): Boolean {
        if (!isPaused(record)) return false
        val spec = NexoraTransferEngine.spec(context, record.id)
        if (spec == null) {
            db.updateTransferStatus(
                record.id,
                TransferStatus.FAILED,
                "Cannot resume: source staging spec missing",
                "Missing stored transfer specification for transfer #${record.id}. Re-queue from source."
            )
            return false
        }
        clearFlags(record.id)
        db.markTransferQueued(record.id, "Resuming transfer...")
        val dispatched = NexoraTransferEngine.dispatchFromSpec(context, db, spec, existingId = record.id)
        if (!dispatched) {
            db.updateTransferStatus(
                record.id,
                TransferStatus.FAILED,
                "Resume unavailable: source file missing",
                "Staged upload file or SAF target is no longer accessible."
            )
        }
        return dispatched
    }

    fun cancel(context: Context, db: LocalFileDatabase, record: TransferRecord): Boolean {
        if (!isActive(record) && !isPaused(record)) return false
        pauseRequested.remove(record.id)
        cancelRequested.add(record.id)
        db.updateTransferStatus(record.id, TransferStatus.CANCELLED, "Cancelled by user")
        cancelWork(context, record.workId)
        runCatching {
            TdCloud.get(context).discardChunkResume("t${record.id}")
        }
        db.recordActivity(
            chatId = record.chatId,
            action = "transfer_cancelled",
            targetName = record.fileName
        )
        return true
    }

    fun retry(context: Context, db: LocalFileDatabase, record: TransferRecord): Boolean {
        if (!isRetryable(record)) return false
        return NexoraTransferEngine.retryTransfer(context, db, record)
    }

    fun pauseAll(context: Context, db: LocalFileDatabase, records: List<TransferRecord>): Int =
        records.count { pause(context, db, it) }

    fun resumeAll(context: Context, db: LocalFileDatabase, records: List<TransferRecord>): Int =
        records.count { resume(context, db, it) }

    fun cancelAll(context: Context, db: LocalFileDatabase, records: List<TransferRecord>): Int =
        records.count { cancel(context, db, it) }

    fun retryFailed(context: Context, db: LocalFileDatabase, records: List<TransferRecord>): Int =
        records.filter { it.status == TransferStatus.FAILED }.count { retry(context, db, it) }

    private fun cancelWork(context: Context, workId: String) {
        if (workId.isBlank()) return
        runCatching {
            WorkManager.getInstance(context).cancelWorkById(UUID.fromString(workId))
        }
    }

    fun describeError(e: Throwable): String {
        val raw = (e.localizedMessage ?: e.javaClass.simpleName).replace('\n', ' ').trim()
        val lower = raw.lowercase()
        val cause = when {
            !TdClient.isNativeLibraryLinked() && "tdlib" in lower ->
                "Native TDLib library is not linked in this build."
            e is TdException && (e.code == 401 || "unauthorized" in lower) ->
                "Telegram authorization expired or missing (401). Sign in again."
            e is TdException && (e.code == 403 || "chat_write_forbidden" in lower || "rights" in lower) ->
                "Telegram chat is read-only or lacks posting rights (403)."
            e is TdException && (e.code == 420 || "flood" in lower) ->
                "Telegram rate limit triggered (FLOOD_WAIT). Retry shortly."
            e is UnknownHostException ->
                "No network connection or Telegram host unreachable."
            e is SocketTimeoutException || "timeout" in lower || "timed out" in lower ->
                "Connection timed out. Check internet stability."
            e is SSLException ->
                "TLS/SSL connection interrupted."
            e is SecurityException || "permission denied" in lower || "eacces" in lower ->
                "Storage permission denied. Re-select SAF folder and grant write access."
            "enospc" in lower || "no space left" in lower ->
                "Insufficient free storage space on target device."
            "sha-256" in lower || "checksum" in lower ->
                "Downloaded file failed SHA-256 integrity verification."
            e is IOException ->
                "Network or disk I/O failure."
            else ->
                "Transfer failed unexpectedly."
        }
        return "$cause [$raw]".take(360)
    }
}
