package com.kruzenlab.nexoracloud.data.cache

import android.content.Context
import android.net.Uri
import com.kruzenlab.nexoracloud.data.local.IndexedFileRecord
import com.kruzenlab.nexoracloud.data.local.LocalFileDatabase
import java.io.File
import java.security.MessageDigest

data class CacheBucketStats(
    val id: String,
    val title: String,
    val description: String,
    val fileCount: Int,
    val totalBytes: Long
)

data class CacheOverviewStats(
    val thumbnails: CacheBucketStats,
    val previews: CacheBucketStats,
    val tempTransfers: CacheBucketStats
) {
    val totalFiles: Int get() = thumbnails.fileCount + previews.fileCount + tempTransfers.fileCount
    val totalBytes: Long get() = thumbnails.totalBytes + previews.totalBytes + tempTransfers.totalBytes
}

enum class IntegrityStatus(val label: String) {
    VERIFIED("Verified"),
    MISMATCH("Hash Mismatch"),
    NO_LOCAL_COPY("Cloud Only / No Local Copy"),
    MISSING_HASH("Missing Indexed Hash")
}

data class IntegrityCheckItem(
    val file: IndexedFileRecord,
    val status: IntegrityStatus,
    val computedSha256: String,
    val detail: String
)

data class IntegrityScanReport(
    val scannedAtWib: String,
    val totalChecked: Int,
    val verifiedCount: Int,
    val mismatchCount: Int,
    val noLocalCopyCount: Int,
    val missingHashCount: Int,
    val items: List<IntegrityCheckItem>
)

/**
 * Coordinates Cache Management (thumbnails, viewer previews, temp transfer chunks/staging)
 * and real SHA-256 local-vs-index Integrity Checking.
 */
object NexoraCacheManager {

    private const val PREVIEW_CACHE_DIR = "nexora_preview"
    private const val TRANSFER_STAGING_DIR = "nexora_staging"
    private const val TD_CHUNKS_DIR = "td_chunks"

    fun previewDir(context: Context): File = File(context.applicationContext.cacheDir, PREVIEW_CACHE_DIR)
    fun stagingDir(context: Context): File = File(context.applicationContext.filesDir, TRANSFER_STAGING_DIR)
    fun chunkTempDir(context: Context): File = File(context.applicationContext.cacheDir, TD_CHUNKS_DIR)

    fun inspectCaches(context: Context): CacheOverviewStats {
        val thumbStats = ThumbnailCacheManager.stats(context)
        val previewWalk = dirWalkStats(previewDir(context))
        val stagingWalk = dirWalkStats(stagingDir(context))
        val chunksWalk = dirWalkStats(chunkTempDir(context))

        return CacheOverviewStats(
            thumbnails = CacheBucketStats(
                id = "thumbnails",
                title = "Thumbnail Cache",
                description = "Cached image/video thumbnails in cache/nexora_thumbs",
                fileCount = thumbStats.fileCount,
                totalBytes = thumbStats.totalBytes
            ),
            previews = CacheBucketStats(
                id = "previews",
                title = "Viewer Preview Cache",
                description = "Streamed previews & temp player files in cache/nexora_preview",
                fileCount = previewWalk.first,
                totalBytes = previewWalk.second
            ),
            tempTransfers = CacheBucketStats(
                id = "transfers",
                title = "Temp Transfer & Chunk Cache",
                description = "SAF upload staging & split chunks in files/nexora_staging + cache/td_chunks",
                fileCount = stagingWalk.first + chunksWalk.first,
                totalBytes = stagingWalk.second + chunksWalk.second
            )
        )
    }

    fun clearThumbnailCache(context: Context): Long {
        val before = ThumbnailCacheManager.stats(context).totalBytes
        ThumbnailCacheManager.clearAll(context)
        return before
    }

    fun clearPreviewCache(context: Context): Long {
        val dir = previewDir(context)
        val before = dirWalkStats(dir).second
        if (dir.exists()) dir.deleteRecursively()
        dir.mkdirs()
        return before
    }

    fun clearTempTransferCache(context: Context): Long {
        val sDir = stagingDir(context)
        val cDir = chunkTempDir(context)
        val before = dirWalkStats(sDir).second + dirWalkStats(cDir).second
        if (sDir.exists()) sDir.deleteRecursively()
        if (cDir.exists()) cDir.deleteRecursively()
        sDir.mkdirs()
        cDir.mkdirs()
        return before
    }

    fun clearAllCaches(context: Context): Long {
        return clearThumbnailCache(context) + clearPreviewCache(context) + clearTempTransferCache(context)
    }

    /**
     * Compares actual SHA-256 bytes of readable local files ([IndexedFileRecord.localPath]
     * or [IndexedFileRecord.contentUri]) against the indexed [IndexedFileRecord.sha256].
     */
    fun runIntegrityScan(
        context: Context,
        db: LocalFileDatabase,
        chatIdFilter: Long?
    ): IntegrityScanReport {
        val appContext = context.applicationContext
        val records = db.listFilesForIntegrityCheck(chatIdFilter = chatIdFilter, limit = 1000)

        var verified = 0
        var mismatch = 0
        var noLocal = 0
        var missingHash = 0
        val results = ArrayList<IntegrityCheckItem>(records.size)

        for (file in records) {
            val localHandle = file.localPath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.isFile && it.canRead() }
            val computed = when {
                localHandle != null -> sha256File(localHandle)
                file.contentUri.isNotBlank() -> sha256ContentUri(appContext, file.contentUri)
                else -> null
            }

            when {
                computed == null -> {
                    noLocal++
                    results += IntegrityCheckItem(
                        file = file,
                        status = IntegrityStatus.NO_LOCAL_COPY,
                        computedSha256 = "",
                        detail = "Indexed metadata only (no readable local file or SAF copy)."
                    )
                }
                file.sha256.isBlank() -> {
                    missingHash++
                    results += IntegrityCheckItem(
                        file = file,
                        status = IntegrityStatus.MISSING_HASH,
                        computedSha256 = computed,
                        detail = "Local copy readable; indexed SHA-256 is empty."
                    )
                }
                computed.equals(file.sha256.trim(), ignoreCase = true) -> {
                    verified++
                    results += IntegrityCheckItem(
                        file = file,
                        status = IntegrityStatus.VERIFIED,
                        computedSha256 = computed,
                        detail = "SHA-256 matches indexed checksum."
                    )
                }
                else -> {
                    mismatch++
                    results += IntegrityCheckItem(
                        file = file,
                        status = IntegrityStatus.MISMATCH,
                        computedSha256 = computed,
                        detail = "Expected ${file.sha256.take(12)}..., got ${computed.take(12)}..."
                    )
                }
            }
        }

        // Prioritize surfacing mismatches, missing hashes, and verified items before cloud-only files
        val ordered = results.sortedBy {
            when (it.status) {
                IntegrityStatus.MISMATCH -> 0
                IntegrityStatus.MISSING_HASH -> 1
                IntegrityStatus.VERIFIED -> 2
                IntegrityStatus.NO_LOCAL_COPY -> 3
            }
        }

        return IntegrityScanReport(
            scannedAtWib = LocalFileDatabase.formatWib(),
            totalChecked = records.size,
            verifiedCount = verified,
            mismatchCount = mismatch,
            noLocalCopyCount = noLocal,
            missingHashCount = missingHash,
            items = ordered
        )
    }

    private fun dirWalkStats(root: File): Pair<Int, Long> {
        if (!root.exists()) return 0 to 0L
        var count = 0
        var bytes = 0L
        root.walkTopDown().forEach { f ->
            if (f.isFile) {
                count++
                bytes += f.length().coerceAtLeast(0L)
            }
        }
        return count to bytes
    }

    private fun sha256File(file: File): String? = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buf = ByteArray(128 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    private fun sha256ContentUri(context: Context, uriString: String): String? = runCatching {
        val uri = Uri.parse(uriString)
        val digest = MessageDigest.getInstance("SHA-256")
        context.contentResolver.openInputStream(uri)?.buffered()?.use { input ->
            val buf = ByteArray(128 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        } ?: return null
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()
}
