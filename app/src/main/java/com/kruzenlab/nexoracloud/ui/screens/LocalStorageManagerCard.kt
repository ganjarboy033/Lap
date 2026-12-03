package com.kruzenlab.nexoracloud.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kruzenlab.nexoracloud.data.local.LocalStorageSnapshot
import com.kruzenlab.nexoracloud.data.local.PersistedSafDirectory
import com.kruzenlab.nexoracloud.data.local.PhysicalStorageVolume
import com.kruzenlab.nexoracloud.ui.components.NexoraBadge
import com.kruzenlab.nexoracloud.ui.components.NexoraCard
import com.kruzenlab.nexoracloud.ui.components.NexoraSectionHeader
import com.kruzenlab.nexoracloud.ui.components.formatBytes
import com.kruzenlab.nexoracloud.ui.theme.LocalNexoraColors

/**
 * Physical device storage capacity viewer (Internal, SD Card, USB OTG) and SAF directory manager.
 * Intentionally separated from Telegram cloud storage statistics.
 */
@Composable
fun LocalStorageManagerCard(
    snapshot: LocalStorageSnapshot,
    onRefresh: () -> Unit,
    onPickSafDirectory: (preferRemovable: Boolean) -> Unit,
    onSetDownloadTarget: (PersistedSafDirectory) -> Unit,
    onReleaseSafDirectory: (PersistedSafDirectory) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val ext = LocalNexoraColors.current

    NexoraCard(elevated = true) {
        NexoraSectionHeader(
            title = "Local Storage Manager",
            subtitle = "Physical device capacity (Internal · SD Card · USB OTG) & SAF folders — separate from Telegram cloud",
            trailing = {
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh local storage", tint = cs.primary)
                }
            }
        )

        VolumeCapacityRow(volume = snapshot.internalVolume)

        if (snapshot.removableVolumes.isEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ext.cardSurfaceElevated,
                border = BorderStroke(1.dp, ext.hairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "No mounted SD Card or USB OTG volume currently reported by Android StorageManager.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(10.dp)
                )
            }
        } else {
            snapshot.removableVolumes.forEach { vol ->
                Spacer(modifier = Modifier.height(8.dp))
                VolumeCapacityRow(volume = vol)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = ext.hairlineBorder)
        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Persisted SAF Directory Permissions (${snapshot.persistedSafTrees.size})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = cs.onSurface
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "SAF trees granted for reading/writing local files, folder uploads, and downloads.",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { onPickSafDirectory(false) },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Pick SAF Folder")
            }
            OutlinedButton(
                onClick = { onPickSafDirectory(true) },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.SdStorage, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("SD / USB OTG")
            }
        }

        if (snapshot.persistedSafTrees.isEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "No persisted SAF directories yet. Pick a folder to set a local download or upload tree.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant
            )
        } else {
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                snapshot.persistedSafTrees.forEach { entry ->
                    SafDirectoryItemRow(
                        entry = entry,
                        onSetTarget = { onSetDownloadTarget(entry) },
                        onRelease = { onReleaseSafDirectory(entry) }
                    )
                }
            }
        }
    }
}

@Composable
private fun VolumeCapacityRow(volume: PhysicalStorageVolume) {
    val cs = MaterialTheme.colorScheme
    val ext = LocalNexoraColors.current
    val icon = when (volume.kindLabel) {
        "USB OTG" -> Icons.Rounded.Usb
        "SD Card" -> Icons.Rounded.SdStorage
        else -> Icons.Rounded.Smartphone
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ext.cardSurfaceElevated,
        border = BorderStroke(1.dp, ext.hairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(icon, contentDescription = null, tint = cs.primary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = volume.label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (volume.path.isNotBlank()) {
                            Text(
                                text = volume.path,
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                NexoraBadge(
                    text = if (volume.isMounted) volume.kindLabel else "${volume.kindLabel} (Unmounted)",
                    containerColor = cs.primaryContainer,
                    contentColor = cs.onPrimaryContainer
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            if (volume.totalBytes > 0L) {
                LinearProgressIndicator(
                    progress = { volume.usageFraction },
                    modifier = Modifier.fillMaxWidth().height(6.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Used ${formatBytes(volume.usedBytes)} / ${formatBytes(volume.totalBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                    Text(
                        text = "${formatBytes(volume.availableBytes)} free",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.primary
                    )
                }
            } else {
                Text(
                    text = "Direct filesystem size unavailable (accessible via SAF document tree)",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SafDirectoryItemRow(
    entry: PersistedSafDirectory,
    onSetTarget: () -> Unit,
    onRelease: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val ext = LocalNexoraColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (entry.isDownloadTarget) cs.primaryContainer.copy(alpha = 0.35f) else ext.cardSurfaceElevated,
        border = BorderStroke(1.dp, if (entry.isDownloadTarget) cs.primary else ext.hairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = cs.primary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = entry.label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (entry.isDownloadTarget) {
                    NexoraBadge(
                        text = "Download Target",
                        containerColor = cs.primary,
                        contentColor = cs.onPrimary
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val permLabel = buildString {
                    append(if (entry.canRead) "Read" else "No Read")
                    append(" · ")
                    append(if (entry.canWrite) "Write" else "Read-Only")
                    if (entry.availableBytes > 0L) {
                        append(" · ${formatBytes(entry.availableBytes)} free")
                    }
                }
                Text(
                    text = permLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Row {
                    if (!entry.isDownloadTarget && entry.canWrite) {
                        TextButton(onClick = onSetTarget) {
                            Text("Use Target")
                        }
                    }
                    IconButton(onClick = onRelease) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Release SAF permission",
                            tint = cs.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
