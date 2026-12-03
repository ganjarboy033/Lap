package com.kruzenlab.nexoracloud.data.cache

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.kruzenlab.nexoracloud.data.local.FileCategory
import com.kruzenlab.nexoracloud.data.local.IndexedFileRecord
import com.kruzenlab.nexoracloud.data.local.LocalFileDatabase
import java.io.File
import java.io.FileOutputStream

data class ThumbnailCacheStats(
    val fileCount: Int,
    val totalBytes: Long,
    val maxLimitMb: Int
)

/**
 * Disk-backed thumbnail cache under [Context.getCacheDir]/nexora_thumbs with
 * LRU eviction controlled by user-configurable size limit in [LocalFileDatabase].
 */
object ThumbnailCacheManager {
    private const val CACHE_DIR_NAME = "nexora_thumbs"
    const val DEFAULT_MAX_MB = 128
    const val MIN_MAX_MB = 16
    const val MAX_LIMIT_MB = 2048

    private fun cacheDir(context: Context): File =
        File(context.applicationContext.cacheDir, CACHE_DIR_NAME).apply { mkdirs() }

    fun getMaxLimitMb(db: LocalFileDatabase): Int =
        db.getSetting(LocalFileDatabase.SETTING_THUMB_CACHE_MAX_MB, DEFAULT_MAX_MB.toString())
            .toIntOrNull()
            ?.coerceIn(MIN_MAX_MB, MAX_LIMIT_MB)
            ?: DEFAULT_MAX_MB

    fun setMaxLimitMb(context: Context, db: LocalFileDatabase, limitMb: Int) {
        val safe = limitMb.coerceIn(MIN_MAX_MB, MAX_LIMIT_MB)
        db.setSetting(LocalFileDatabase.SETTING_THUMB_CACHE_MAX_MB, safe.toString())
        enforceLimit(context, safe)
    }

    fun stats(context: Context): ThumbnailCacheStats =
        stats(context, LocalFileDatabase.get(context))

    fun stats(context: Context, db: LocalFileDatabase): ThumbnailCacheStats {
        val dir = cacheDir(context)
        val files = dir.listFiles()?.filter { it.isFile } ?: emptyList()
        return ThumbnailCacheStats(
            fileCount = files.size,
            totalBytes = files.sumOf { it.length() },
            maxLimitMb = getMaxLimitMb(db)
        )
    }

    fun clearAll(context: Context): Int {
        val dir = cacheDir(context)
        val files = dir.listFiles()?.filter { it.isFile } ?: emptyList()
        var deleted = 0
        for (f in files) {
            if (f.delete()) deleted++
        }
        return deleted
    }

    /**
     * Resolves a cached thumbnail bitmap for [record] or decodes & stores one if a local file / SAF URI exists.
     * Enforces configured cache size limit via oldest-lastModified LRU eviction.
     */
    fun loadOrGenerateThumbnail(
        context: Context,
        db: LocalFileDatabase,
        record: IndexedFileRecord,
        maxDimPx: Int = 360
    ): Bitmap? {
        if (record.category != FileCategory.IMAGE && record.category != FileCategory.VIDEO) return null
        val dir = cacheDir(context)
        val cacheFile = File(dir, "thumb_${record.id}_${record.modifiedAtMs}_${maxDimPx}.jpg")

        if (cacheFile.isFile && cacheFile.length() > 0L) {
            cacheFile.setLastModified(System.currentTimeMillis())
            return runCatching { BitmapFactory.decodeFile(cacheFile.absolutePath) }.getOrNull()
        }

        val generated: Bitmap? = when (record.category) {
            FileCategory.IMAGE -> decodeSampledImage(context, record, maxDimPx)
            FileCategory.VIDEO -> decodeVideoFrame(context, record, maxDimPx)
            else -> null
        }

        if (generated != null) {
            runCatching {
                FileOutputStream(cacheFile).use { out ->
                    generated.compress(Bitmap.CompressFormat.JPEG, 84, out)
                }
            }
            enforceLimit(context, getMaxLimitMb(db))
        }
        return generated
    }

    fun loadFullImage(context: Context, record: IndexedFileRecord, maxDimPx: Int = 1800): Bitmap? =
        decodeSampledImage(context, record, maxDimPx)

    private fun decodeSampledImage(context: Context, record: IndexedFileRecord, maxDimPx: Int): Bitmap? {
        val localFile = record.localPath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.isFile }
        val uri = record.contentUri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        if (localFile != null) {
            BitmapFactory.decodeFile(localFile.absolutePath, bounds)
        } else if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            }
        } else {
            return null
        }

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > maxDimPx || bounds.outHeight / sample > maxDimPx) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample.coerceAtLeast(1) }
        return if (localFile != null) {
            runCatching { BitmapFactory.decodeFile(localFile.absolutePath, decodeOpts) }.getOrNull()
        } else if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
            }.getOrNull()
        } else null
    }

    private fun decodeVideoFrame(context: Context, record: IndexedFileRecord, maxDimPx: Int): Bitmap? {
        val localFile = record.localPath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.isFile }
        val uri = record.contentUri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
        if (localFile == null && uri == null) return null

        val retriever = MediaMetadataRetriever()
        return try {
            if (localFile != null) retriever.setDataSource(localFile.absolutePath)
            else retriever.setDataSource(context, uri)
            val raw = retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
                ?: return null
            val longest = maxOf(raw.width, raw.height)
            if (longest <= maxDimPx) {
                raw
            } else {
                val scale = maxDimPx.toFloat() / longest.toFloat()
                Bitmap.createScaledBitmap(
                    raw,
                    (raw.width * scale).toInt().coerceAtLeast(1),
                    (raw.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun enforceLimit(context: Context, maxLimitMb: Int) {
        val limitBytes = maxLimitMb.coerceIn(MIN_MAX_MB, MAX_LIMIT_MB).toLong() * 1024L * 1024L
        val files = cacheDir(context).listFiles()?.filter { it.isFile }?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        if (total <= limitBytes) return
        for (f in files) {
            if (total <= limitBytes) break
            val len = f.length()
            if (f.delete()) total -= len
        }
    }
}
