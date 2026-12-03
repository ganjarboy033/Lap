package com.kruzenlab.nexoracloud.ui.tools

import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kruzenlab.nexoracloud.data.backup.NexoraBackup
import com.kruzenlab.nexoracloud.data.cache.CacheBucketStats
import com.kruzenlab.nexoracloud.data.cache.IntegrityStatus
import com.kruzenlab.nexoracloud.data.local.IndexedFileRecord
import com.kruzenlab.nexoracloud.ui.components.NexoraBadge
import com.kruzenlab.nexoracloud.ui.components.NexoraCard
import com.kruzenlab.nexoracloud.ui.components.NexoraEmptyState
import com.kruzenlab.nexoracloud.ui.components.NexoraSectionHeader

@Composable
fun BackupManagerPanel(
    state: ToolsUiState,
    viewModel: ToolsViewModel,
    onLaunchBackupExport: (suggestedFilename: String) -> Unit,
    onLaunchBackupImport: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var showExportDialog by remember { mutableStateOf(false) }
    var exportPass by remember { mutableStateOf("") }
    var exportConfirm by remember { mutableStateOf("") }
    var exportValidationError by remember { mutableStateOf<String?>(null) }

    var importPass by remember(state.pendingImport?.uri) { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.backupBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        NexoraCard(elevated = true) {
            NexoraSectionHeader(
                title = "Encrypted Backup Manager (.nexora)",
                subtitle = "AES-256-GCM + PBKDF2-HMAC-SHA256 (210,000 iterations)"
            )
            Text(
                text = "Includes: App settings, storage source configurations, virtual folders, indexed file metadata (starred, archived, trashed flags), favorites, and labels.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Security boundary: TDLib authentication secrets (API Hash, TDLib DB encryption keys, proxy passwords/secrets, and TDLib session files) are strictly excluded.",
                style = MaterialTheme.typography.labelSmall,
                color = cs.primary,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        exportPass = ""
                        exportConfirm = ""
                        exportValidationError = null
                        showExportDialog = true
                    },
                    enabled = !state.backupBusy,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export .nexora")
                }
                FilledTonalButton(
                    onClick = onLaunchBackupImport,
                    enabled = !state.backupBusy,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import .nexora")
                }
            }
        }

        state.lastBackupSummary?.let { summary ->
            NexoraCard {
                NexoraSectionHeader(
                    title = "Last Backup Operation",
                    subtitle = summary.createdAtWib
                )
                Text(
                    text = "App v${summary.appVersion} · ${summary.sourcesCount} source(s) · ${summary.foldersCount} folder(s) · ${summary.filesCount} file(s)",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "${summary.favoritesCount} favorite(s) · ${summary.labelsCount} label(s) · ${summary.settingsCount} setting(s) · Auth secrets excluded: ${summary.authSecretsExcluded}",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant
                )
            }
        }
    }

    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("Encrypt .nexora Backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Choose a strong passphrase (minimum 6 characters). Lost passphrases cannot be recovered.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = exportPass,
                        onValueChange = {
                            exportPass = it
                            exportValidationError = null
                        },
                        label = { Text("Backup Passphrase") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = exportConfirm,
                        onValueChange = {
                            exportConfirm = it
                            exportValidationError = null
                        },
                        label = { Text("Confirm Passphrase") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    exportValidationError?.let { err ->
                        Text(err, style = MaterialTheme.typography.labelSmall, color = cs.error)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val trimmed = exportPass.trim()
                    when {
                        trimmed.length < 6 -> exportValidationError = "Passphrase must be at least 6 characters."
                        exportPass != exportConfirm -> exportValidationError = "Passphrases do not match."
                        else -> {
                            showExportDialog = false
                            viewModel.prepareExportPassphrase(exportPass)
                            onLaunchBackupExport(NexoraBackup.suggestedFilename())
                        }
                    }
                }) {
                    Icon(Icons.Rounded.EnhancedEncryption, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Choose Save Location")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExportDialog = false }) { Text("Cancel") }
            }
        )
    }

    state.pendingImport?.let { pending ->
        AlertDialog(
            onDismissRequest = viewModel::dismissPendingImport,
            title = {
                Text(if (pending.summary == null) "Decrypt .nexora Backup" else "Confirm Backup Restore")
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (pending.summary == null) {
                        Text(
                            "Loaded ${pending.bytes.size} bytes. Enter the backup passphrase to inspect and decrypt.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        OutlinedTextField(
                            value = importPass,
                            onValueChange = { importPass = it },
                            label = { Text("Passphrase") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        pending.decryptError?.let { err ->
                            Text(err, style = MaterialTheme.typography.labelSmall, color = cs.error)
                        }
                    } else {
                        val s = pending.summary
                        Text("Decrypted successfully (created ${s.createdAtWib}, v${s.appVersion}):", style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = "• Storage Sources: ${s.sourcesCount}\n" +
                                "• Virtual Folders: ${s.foldersCount}\n" +
                                "• File Index Records: ${s.filesCount}\n" +
                                "• Favorites: ${s.favoritesCount} · Labels: ${s.labelsCount}\n" +
                                "• App Settings: ${s.settingsCount}\n" +
                                "• Auth Secrets Excluded: ${s.authSecretsExcluded}",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            "Existing matching keys will be merged/updated. TDLib login remains separate.",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.primary
                        )
                    }
                }
            },
            confirmButton = {
                if (pending.summary == null) {
                    Button(
                        enabled = !state.backupBusy && importPass.isNotEmpty(),
                        onClick = { viewModel.decryptPendingBackup(importPass) }
                    ) {
                        Text("Decrypt")
                    }
                } else {
                    Button(
                        enabled = !state.backupBusy,
                        onClick = viewModel::confirmRestorePendingBackup
                    ) {
                        Text("Restore Now")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissPendingImport) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun IntegrityAndCachePanel(
    state: ToolsUiState,
    viewModel: ToolsViewModel,
    onOpenViewer: (IndexedFileRecord, List<IndexedFileRecord>) -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val report = state.integrityReport
    val cacheStats = state.cacheStats

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.integrityBusy || state.cacheBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        // Cache Manager
        NexoraCard(elevated = true) {
            NexoraSectionHeader(
                title = "Cache Manager",
                subtitle = if (cacheStats != null) {
                    "${cacheStats.totalFiles} cached file(s) · ${Formatter.formatShortFileSize(context, cacheStats.totalBytes)} total"
                } else {
                    "Inspecting local caches..."
                },
                trailing = {
                    IconButton(onClick = viewModel::refreshCachesOnly) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh Cache Sizes")
                    }
                }
            )
            if (cacheStats != null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CacheBucketRow(
                        bucket = cacheStats.thumbnails,
                        sizeText = Formatter.formatShortFileSize(context, cacheStats.thumbnails.totalBytes),
                        busy = state.cacheBusy,
                        onClear = { viewModel.clearCacheBucket("thumbnails") }
                    )
                    CacheBucketRow(
                        bucket = cacheStats.previews,
                        sizeText = Formatter.formatShortFileSize(context, cacheStats.previews.totalBytes),
                        busy = state.cacheBusy,
                        onClear = { viewModel.clearCacheBucket("previews") }
                    )
                    CacheBucketRow(
                        bucket = cacheStats.tempTransfers,
                        sizeText = Formatter.formatShortFileSize(context, cacheStats.tempTransfers.totalBytes),
                        busy = state.cacheBusy,
                        onClear = { viewModel.clearCacheBucket("transfers") }
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { viewModel.clearCacheBucket("all") },
                    enabled = !state.cacheBusy && cacheStats.totalBytes > 0L,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Clear All Caches (${Formatter.formatShortFileSize(context, cacheStats.totalBytes)})")
                }
            }
        }

        // SHA-256 Integrity Checker
        NexoraCard(elevated = true) {
            NexoraSectionHeader(
                title = "SHA-256 Integrity Checker",
                subtitle = "Compares readable local file bytes against indexed SQLite SHA-256 hashes"
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !state.integrityAllSources,
                    onClick = { viewModel.toggleIntegrityAllSources(false) },
                    label = { Text("Active Storage") }
                )
                FilterChip(
                    selected = state.integrityAllSources,
                    onClick = { viewModel.toggleIntegrityAllSources(true) },
                    label = { Text("All Sources") }
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = viewModel::runIntegrityScan,
                enabled = !state.integrityBusy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (state.integrityBusy) "Hashing Local Files..." else "Run SHA-256 Integrity Scan")
            }

            if (report != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Scanned ${report.totalChecked} record(s) at ${report.scannedAtWib}",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    NexoraBadge("Verified ${report.verifiedCount}")
                    NexoraBadge(
                        text = "Mismatch ${report.mismatchCount}",
                        containerColor = if (report.mismatchCount > 0) cs.errorContainer else cs.secondaryContainer,
                        contentColor = if (report.mismatchCount > 0) cs.onErrorContainer else cs.onSecondaryContainer
                    )
                    NexoraBadge("Missing Hash ${report.missingHashCount}")
                }
                Text(
                    text = "Cloud-only (no local copy on device): ${report.noLocalCopyCount}",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant
                )
            }
        }

        if (report != null) {
            NexoraCard {
                NexoraSectionHeader(
                    title = "Integrity Scan Results",
                    subtitle = "${report.items.size} indexed item(s)"
                )
                if (report.items.isEmpty()) {
                    NexoraEmptyState(
                        icon = Icons.Rounded.Security,
                        title = "Nothing to Verify",
                        description = "No indexed files found in the selected storage scope."
                    )
                } else {
                    val viewerList = report.items.map { it.file }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        report.items.take(100).forEach { item ->
                            val badgeColors = when (item.status) {
                                IntegrityStatus.VERIFIED -> cs.primaryContainer to cs.onPrimaryContainer
                                IntegrityStatus.MISMATCH -> cs.errorContainer to cs.onErrorContainer
                                IntegrityStatus.MISSING_HASH -> cs.tertiaryContainer to cs.onTertiaryContainer
                                IntegrityStatus.NO_LOCAL_COPY -> cs.surfaceVariant to cs.onSurfaceVariant
                            }
                            NexoraCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenViewer(item.file, viewerList) }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.file.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = item.detail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = cs.onSurfaceVariant
                                        )
                                        if (item.computedSha256.isNotBlank()) {
                                            Text(
                                                text = "Local: ${item.computedSha256.take(20)}...",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = FontFamily.Monospace,
                                                color = cs.primary
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    NexoraBadge(
                                        text = item.status.label,
                                        containerColor = badgeColors.first,
                                        contentColor = badgeColors.second
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CacheBucketRow(
    bucket: CacheBucketStats,
    sizeText: String,
    busy: Boolean,
    onClear: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    NexoraCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(bucket.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(bucket.description, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                Text(
                    text = "${bucket.fileCount} file(s) · $sizeText",
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.primary,
                    fontWeight = FontWeight.Medium
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedButton(
                onClick = onClear,
                enabled = !busy && (bucket.fileCount > 0 || bucket.totalBytes > 0L),
                colors = ButtonDefaults.outlinedButtonColors()
            ) {
                Text("Clear")
            }
        }
    }
}
