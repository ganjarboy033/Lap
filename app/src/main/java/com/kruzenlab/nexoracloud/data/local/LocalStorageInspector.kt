package com.kruzenlab.nexoracloud.data.local

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.system.Os
import androidx.documentfile.provider.DocumentFile
import com.kruzenlab.nexoracloud.transfer.NexoraSaf

data class PhysicalStorageVolume(
    val id: String,
    val label: String,
    val kindLabel: String, // Internal | SD Card | USB OTG
    val path: String,
    val isRemovable: Boolean,
    val isMounted: Boolean,
    val totalBytes: Long,
    val availableBytes: Long,
    val usedBytes: Long
) {
    val usageFraction: Float
        get() = if (totalBytes <= 0L) 0f else (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
}

data class PersistedSafDirectory(
    val uri: String,
    val label: String,
    val canRead: Boolean,
    val canWrite: Boolean,
    val isDownloadTarget: Boolean,
    val persistedAtMs: Long,
    val totalBytes: Long,
    val availableBytes: Long
)

data class LocalStorageSnapshot(
    val internalVolume: PhysicalStorageVolume,
    val removableVolumes: List<PhysicalStorageVolume>,
    val persistedSafTrees: List<PersistedSafDirectory>,
    val activeDownloadTreeUri: String?
) {
    val totalPhysicalBytes: Long
        get() = internalVolume.totalBytes + removableVolumes.sumOf { it.totalBytes }
    val availablePhysicalBytes: Long
        get() = internalVolume.availableBytes + removableVolumes.sumOf { it.availableBytes }
}

/**
 * Inspects real device physical storage capacities (Internal, SD Card, USB OTG) via [StatFs] and
 * [StorageManager], alongside persisted SAF directory permissions. Strictly separated from Telegram cloud stats.
 */
object LocalStorageInspector {

    fun inspect(context: Context, db: LocalFileDatabase): LocalStorageSnapshot {
        val appContext = context.applicationContext
        val internal = readStatFsVolume(
            id = "internal",
            label = "Internal Shared Storage",
            kindLabel = "Internal",
            path = Environment.getDataDirectory().absolutePath,
            isRemovable = false,
            isMounted = true
        )

        val removables = inspectRemovableVolumes(appContext)
        val activeDownloadUri = NexoraSaf.savedDownloadTreeUri(db)
        val safTrees = inspectPersistedSafTrees(appContext, activeDownloadUri)

        return LocalStorageSnapshot(
            internalVolume = internal,
            removableVolumes = removables,
            persistedSafTrees = safTrees,
            activeDownloadTreeUri = activeDownloadUri
        )
    }

    fun releaseSafPermission(context: Context, db: LocalFileDatabase, uriString: String): Boolean {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return false
        val flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
            android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.contentResolver.releasePersistableUriPermission(uri, flags)
        }
        val active = NexoraSaf.savedDownloadTreeUri(db)
        if (active == uriString) {
            db.putSetting(LocalFileDatabase.SETTING_DOWNLOAD_TREE_URI, "")
        }
        return true
    }

    fun setAsDownloadTarget(db: LocalFileDatabase, uriString: String) {
        NexoraSaf.saveDownloadTreeUri(db, uriString)
    }

    private fun readStatFsVolume(
        id: String,
        label: String,
        kindLabel: String,
        path: String,
        isRemovable: Boolean,
        isMounted: Boolean
    ): PhysicalStorageVolume {
        if (!isMounted || path.isBlank()) {
            return PhysicalStorageVolume(
                id = id,
                label = label,
                kindLabel = kindLabel,
                path = path,
                isRemovable = isRemovable,
                isMounted = isMounted,
                totalBytes = 0L,
                availableBytes = 0L,
                usedBytes = 0L
            )
        }
        return runCatching {
            val stat = StatFs(path)
            val total = stat.totalBytes.coerceAtLeast(0L)
            val avail = stat.availableBytes.coerceAtLeast(0L)
            val used = (total - avail).coerceAtLeast(0L)
            PhysicalStorageVolume(
                id = id,
                label = label,
                kindLabel = kindLabel,
                path = path,
                isRemovable = isRemovable,
                isMounted = true,
                totalBytes = total,
                availableBytes = avail,
                usedBytes = used
            )
        }.getOrElse {
            PhysicalStorageVolume(
                id = id,
                label = label,
                kindLabel = kindLabel,
                path = path,
                isRemovable = isRemovable,
                isMounted = isMounted,
                totalBytes = 0L,
                availableBytes = 0L,
                usedBytes = 0L
            )
        }
    }

    private fun inspectRemovableVolumes(context: Context): List<PhysicalStorageVolume> {
        val sm = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager ?: return emptyList()
        val out = mutableListOf<PhysicalStorageVolume>()
        val volumes = runCatching { sm.storageVolumes }.getOrDefault(emptyList())

        volumes.forEachIndexed { idx, vol ->
            if (!vol.isRemovable || vol.isPrimary) return@forEachIndexed
            val desc = runCatching { vol.getDescription(context) }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: "Removable Storage"
            val lower = desc.lowercase()
            val uuid = vol.uuid.orEmpty()
            val dirPath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                vol.directory?.absolutePath.orEmpty()
            } else {
                if (uuid.isNotBlank()) "/storage/$uuid" else ""
            }
            val kind = when {
                "usb" in lower || "otg" in lower || "flash" in lower || "mass" in lower || "drive" in lower -> "USB OTG"
                else -> "SD Card"
            }
            val mounted = vol.state == Environment.MEDIA_MOUNTED || vol.state == Environment.MEDIA_MOUNTED_READ_ONLY
            out += readStatFsVolume(
                id = uuid.ifBlank { "rem_$idx" },
                label = desc,
                kindLabel = kind,
                path = dirPath,
                isRemovable = true,
                isMounted = mounted
            )
        }
        return out
    }

    private fun inspectPersistedSafTrees(
        context: Context,
        activeDownloadUri: String?
    ): List<PersistedSafDirectory> {
        val resolver = context.contentResolver
        val permissions = runCatching { resolver.persistedUriPermissions }.getOrDefault(emptyList())
        return permissions.map { perm ->
            val uriStr = perm.uri.toString()
            val doc = runCatching { DocumentFile.fromTreeUri(context, perm.uri) }.getOrNull()
            val canRead = perm.isReadPermission && (doc?.canRead() ?: false)
            val canWrite = perm.isWritePermission && (doc?.canWrite() ?: false)

            var totalBytes = 0L
            var availBytes = 0L
            runCatching {
                resolver.openFileDescriptor(perm.uri, "r")?.use { pfd ->
                    val vfs = Os.fstatvfs(pfd.fileDescriptor)
                    totalBytes = (vfs.f_blocks * vfs.f_frsize).coerceAtLeast(0L)
                    availBytes = (vfs.f_bavail * vfs.f_frsize).coerceAtLeast(0L)
                }
            }

            PersistedSafDirectory(
                uri = uriStr,
                label = NexoraSaf.label(uriStr),
                canRead = canRead,
                canWrite = canWrite,
                isDownloadTarget = uriStr == activeDownloadUri,
                persistedAtMs = perm.persistedTime,
                totalBytes = totalBytes,
                availableBytes = availBytes
            )
        }
    }
}
