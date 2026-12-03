package com.kruzenlab.nexoracloud.data.backup

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.kruzenlab.nexoracloud.BuildConfig
import com.kruzenlab.nexoracloud.core.AppLog
import com.kruzenlab.nexoracloud.core.TelegramAppConfiguration
import com.kruzenlab.nexoracloud.data.local.BackupRestoreCounts
import com.kruzenlab.nexoracloud.data.local.LocalFileDatabase
import java.io.ByteArrayOutputStream
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import org.json.JSONObject

class NexoraBackupException(message: String) : Exception(message)

data class NexoraBackupSummary(
    val createdAtWib: String,
    val appVersion: String,
    val sourcesCount: Int,
    val foldersCount: Int,
    val filesCount: Int,
    val favoritesCount: Int,
    val labelsCount: Int,
    val settingsCount: Int,
    val authSecretsExcluded: Boolean = true
)

data class NexoraBackupRestoreResult(
    val summary: NexoraBackupSummary,
    val counts: BackupRestoreCounts,
    val configRestored: Boolean
)

/**
 * Encrypted `.nexora` backup & restore engine using AES-256-GCM + PBKDF2-HMAC-SHA256.
 *
 * Covers app settings, virtual folders, file metadata (starred, archived, trashed),
 * favorites, labels, file-label assignments, and storage source configs.
 * Explicitly excludes TDLib authentication secrets (API hash, TDLib DB encryption keys,
 * proxy passwords/MTProto secrets, and TDLib session directories).
 */
object NexoraBackup {

    private const val MAGIC = "NEXORA_BACKUP"
    private const val ENVELOPE_FORMAT = "nexora-backup-aes256gcm"
    private const val VERSION = 2
    private const val PBKDF2_ALGO = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 210_000
    private const val MIN_PASSPHRASE_LENGTH = 6
    private const val MAX_BACKUP_BYTES = 64L * 1024 * 1024

    fun suggestedFilename(nowMs: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Asia/Jakarta")
        }
        return "nexora-cloud-backup-${fmt.format(Date(nowMs))}.nexora"
    }

    fun buildPlainPayload(context: Context): JSONObject {
        val db = LocalFileDatabase.get(context)
        val snapshot = db.exportBackupSnapshotJson()
        val cfg = TelegramAppConfiguration.load(context)
        val proxy = TelegramAppConfiguration.loadProxy(context)

        // Strictly non-secret configuration only; apiHash, db keys, proxy passwords/secrets are excluded.
        val safeConfig = JSONObject()
            .put("appTitle", cfg.appTitle)
            .put("shortName", cfg.shortName)
            .put("platform", cfg.platform)
            .put("appUrl", cfg.appUrl)
            .put("apiId", cfg.apiId)
            .put("deviceModel", cfg.deviceModel)
            .put("systemVersion", cfg.systemVersion)
            .put("applicationVersion", cfg.applicationVersion)
            .put("systemLanguageCode", cfg.systemLanguageCode)
            .put("useTestDc", cfg.useTestDc)
            .put("testDc2", cfg.testDc2)
            .put("productionDc2", cfg.productionDc2)
            .put("chunkSizeMb", cfg.chunkSizeMb)
            .put("archivePattern", cfg.archivePattern)
            .put(
                "proxy",
                JSONObject()
                    .put("enabled", proxy.enabled)
                    .put("type", proxy.type)
                    .put("host", proxy.host)
                    .put("port", proxy.port)
                    .put("username", proxy.username)
            )

        return JSONObject()
            .put("magic", MAGIC)
            .put("version", VERSION)
            .put("created_at_wib", LocalFileDatabase.formatWib())
            .put("app_version", BuildConfig.VERSION_NAME)
            .put("auth_secrets_excluded", true)
            .put("telegram_safe_config", safeConfig)
            .put("db_settings", snapshot.getJSONObject("db_settings"))
            .put("storage_sources", snapshot.getJSONArray("storage_sources"))
            .put("virtual_folders", snapshot.getJSONArray("virtual_folders"))
            .put("files", snapshot.getJSONArray("files"))
            .put("favorites", snapshot.getJSONArray("favorites"))
            .put("labels", snapshot.getJSONArray("labels"))
            .put("file_labels", snapshot.getJSONArray("file_labels"))
    }

    fun exportEncryptedBytes(context: Context, passphrase: String): ByteArray {
        val normalizedPass = Normalizer.normalize(passphrase, Normalizer.Form.NFC)
        if (normalizedPass.trim().length < MIN_PASSPHRASE_LENGTH) {
            throw NexoraBackupException("Passphrase must be at least $MIN_PASSPHRASE_LENGTH characters.")
        }

        val payload = buildPlainPayload(context)
        val plainBytes = payload.toString(2).toByteArray(Charsets.UTF_8)

        val random = SecureRandom()
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val key = deriveAes256Key(normalizedPass, salt, ITERATIONS)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD(ENVELOPE_FORMAT.toByteArray(Charsets.UTF_8))
        val cipherBytes = cipher.doFinal(plainBytes)

        val envelope = JSONObject()
            .put("format", ENVELOPE_FORMAT)
            .put("version", VERSION)
            .put("cipher", "AES-256-GCM")
            .put("kdf", PBKDF2_ALGO)
            .put("iterations", ITERATIONS)
            .put("auth_secrets_excluded", true)
            .put("salt_b64", b64(salt))
            .put("iv_b64", b64(iv))
            .put("ciphertext_b64", b64(cipherBytes))

        return envelope.toString(2).toByteArray(Charsets.UTF_8)
    }

    fun exportToUri(context: Context, destUri: Uri, passphrase: String): NexoraBackupSummary {
        val encrypted = exportEncryptedBytes(context, passphrase)
        val plainSummary = summarizePayload(buildPlainPayload(context))
        context.applicationContext.contentResolver.openOutputStream(destUri, "wt")?.use { out ->
            out.write(encrypted)
            out.flush()
        } ?: throw NexoraBackupException("Unable to open destination file for backup export.")

        val db = LocalFileDatabase.get(context)
        db.recordActivity(
            chatId = db.activeChatId(),
            action = "export_backup",
            targetName = "${plainSummary.filesCount} file(s), ${plainSummary.sourcesCount} source(s)",
            detail = JSONObject()
                .put("bytes", encrypted.size)
                .put("auth_secrets_excluded", true)
        )
        AppLog.info("Backup: Exported encrypted .nexora backup (${encrypted.size} bytes)")
        return plainSummary
    }

    fun readBytesFromUri(context: Context, sourceUri: Uri): ByteArray {
        val resolver = context.applicationContext.contentResolver
        val out = ByteArrayOutputStream()
        resolver.openInputStream(sourceUri)?.use { input ->
            val buf = ByteArray(32 * 1024)
            var total = 0L
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                total += n
                if (total > MAX_BACKUP_BYTES) {
                    throw NexoraBackupException("Backup file exceeds maximum allowed size (64 MiB).")
                }
                out.write(buf, 0, n)
            }
        } ?: throw NexoraBackupException("Unable to read selected backup file.")
        return out.toByteArray()
    }

    fun inspectAndDecrypt(bytes: ByteArray, passphrase: String): Pair<JSONObject, NexoraBackupSummary> {
        if (bytes.size > MAX_BACKUP_BYTES) {
            throw NexoraBackupException("Backup file exceeds maximum allowed size (64 MiB).")
        }
        val envelope = try {
            JSONObject(String(bytes, Charsets.UTF_8).removePrefix("\uFEFF").trim())
        } catch (_: Exception) {
            throw NexoraBackupException("Selected file is not a valid .nexora backup.")
        }

        val format = envelope.optString("format")
        if (format != ENVELOPE_FORMAT) {
            throw NexoraBackupException("Unsupported or unencrypted backup format: '$format'.")
        }
        val ver = envelope.optInt("version", 0)
        if (ver !in 1..VERSION) {
            throw NexoraBackupException("Unsupported backup version ($ver).")
        }
        if (passphrase.isEmpty()) {
            throw NexoraBackupException("Enter the backup passphrase to decrypt.")
        }

        val salt: ByteArray
        val iv: ByteArray
        val cipherBytes: ByteArray
        val iterations: Int
        try {
            salt = unb64(envelope.getString("salt_b64"))
            iv = unb64(envelope.getString("iv_b64"))
            cipherBytes = unb64(envelope.getString("ciphertext_b64"))
            iterations = envelope.optInt("iterations", ITERATIONS).coerceIn(10_000, 2_000_000)
            if (salt.size < 8 || iv.size != 12 || cipherBytes.isEmpty()) {
                error("Invalid crypto header")
            }
        } catch (_: Exception) {
            throw NexoraBackupException("Corrupted .nexora encryption header.")
        }

        val normalized = Normalizer.normalize(passphrase, Normalizer.Form.NFC)
        val candidates = listOf(passphrase, normalized, normalized.trim()).distinct().filter { it.isNotEmpty() }
        var plainBytes: ByteArray? = null
        val tried = HashSet<String>()

        for (candidate in candidates) {
            val keys = ArrayList<ByteArray>(2)
            keys += deriveAes256Key(candidate, salt, iterations)
            if (!isAscii(candidate)) {
                keys += platformKeyBytes(candidate, salt, iterations)
            }
            for (key in keys) {
                val keyTag = b64(key)
                if (!tried.add(keyTag)) continue
                plainBytes = tryGcmDecrypt(cipherBytes, iv, key)
                if (plainBytes != null) break
            }
            if (plainBytes != null) break
        }

        if (plainBytes == null) {
            throw NexoraBackupException("Incorrect passphrase or corrupted/tampered backup file.")
        }

        val payload = try {
            JSONObject(String(plainBytes, Charsets.UTF_8).removePrefix("\uFEFF"))
        } catch (_: Exception) {
            throw NexoraBackupException("Decrypted backup payload is not valid JSON.")
        }
        validatePayload(payload)
        return payload to summarizePayload(payload)
    }

    fun restoreFromPayload(context: Context, payload: JSONObject): NexoraBackupRestoreResult {
        validatePayload(payload)
        val summary = summarizePayload(payload)
        val db = LocalFileDatabase.get(context)
        val counts = db.restoreBackupSnapshot(payload)

        var configRestored = false
        payload.optJSONObject("telegram_safe_config")?.let { safe ->
            val current = TelegramAppConfiguration.load(context)
            // Keep existing local secrets (apiHash, customDbKeyHexOrPhrase) intact!
            val updated = current.copy(
                appTitle = safe.optString("appTitle", current.appTitle).ifBlank { current.appTitle },
                shortName = safe.optString("shortName", current.shortName).ifBlank { current.shortName },
                platform = safe.optString("platform", current.platform).ifBlank { current.platform },
                appUrl = safe.optString("appUrl", current.appUrl).ifBlank { current.appUrl },
                apiId = safe.optString("apiId", current.apiId),
                deviceModel = safe.optString("deviceModel", current.deviceModel).ifBlank { current.deviceModel },
                systemVersion = safe.optString("systemVersion", current.systemVersion).ifBlank { current.systemVersion },
                applicationVersion = safe.optString("applicationVersion", current.applicationVersion).ifBlank { current.applicationVersion },
                systemLanguageCode = safe.optString("systemLanguageCode", current.systemLanguageCode).ifBlank { current.systemLanguageCode },
                useTestDc = safe.optBoolean("useTestDc", current.useTestDc),
                testDc2 = safe.optString("testDc2", current.testDc2).ifBlank { current.testDc2 },
                productionDc2 = safe.optString("productionDc2", current.productionDc2).ifBlank { current.productionDc2 },
                chunkSizeMb = safe.optInt("chunkSizeMb", current.chunkSizeMb).coerceIn(50, 1900),
                archivePattern = safe.optString("archivePattern", current.archivePattern).ifBlank { current.archivePattern }
            )
            TelegramAppConfiguration.save(context, updated)

            safe.optJSONObject("proxy")?.let { p ->
                val curProxy = TelegramAppConfiguration.loadProxy(context)
                TelegramAppConfiguration.saveProxy(
                    context,
                    curProxy.copy(
                        enabled = p.optBoolean("enabled", curProxy.enabled),
                        type = p.optString("type", curProxy.type),
                        host = p.optString("host", curProxy.host),
                        port = p.optString("port", curProxy.port),
                        username = p.optString("username", curProxy.username)
                    )
                )
            }
            configRestored = true
        }

        AppLog.info(
            "Backup: Restored .nexora backup: ${counts.sourcesRestored} sources, ${counts.foldersRestored} folders, ${counts.filesRestored} files"
        )
        return NexoraBackupRestoreResult(
            summary = summary,
            counts = counts,
            configRestored = configRestored
        )
    }

    fun summarizePayload(payload: JSONObject): NexoraBackupSummary {
        validatePayload(payload)
        return NexoraBackupSummary(
            createdAtWib = payload.optString("created_at_wib").ifBlank { "-" },
            appVersion = payload.optString("app_version").ifBlank { "-" },
            sourcesCount = payload.optJSONArray("storage_sources")?.length() ?: 0,
            foldersCount = payload.optJSONArray("virtual_folders")?.length() ?: 0,
            filesCount = payload.optJSONArray("files")?.length() ?: 0,
            favoritesCount = payload.optJSONArray("favorites")?.length() ?: 0,
            labelsCount = payload.optJSONArray("labels")?.length() ?: 0,
            settingsCount = payload.optJSONObject("db_settings")?.length() ?: 0,
            authSecretsExcluded = payload.optBoolean("auth_secrets_excluded", true)
        )
    }

    private fun validatePayload(payload: JSONObject) {
        if (payload.optString("magic") != MAGIC) {
            throw NexoraBackupException("Invalid NEXORA CLOUD backup payload.")
        }
        val ver = payload.optInt("version", 0)
        if (ver > VERSION) {
            throw NexoraBackupException("Backup was created by a newer app version ($ver).")
        }
    }

    private fun tryGcmDecrypt(cipherBytes: ByteArray, iv: ByteArray, key: ByteArray): ByteArray? = try {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD(ENVELOPE_FORMAT.toByteArray(Charsets.UTF_8))
        cipher.doFinal(cipherBytes)
    } catch (_: GeneralSecurityException) {
        null
    }

    private fun isAscii(text: String): Boolean = text.all { it.code < 128 }

    private fun platformKeyBytes(passphrase: String, salt: ByteArray, iterations: Int): ByteArray =
        SecretKeyFactory.getInstance(PBKDF2_ALGO)
            .generateSecret(PBEKeySpec(passphrase.toCharArray(), salt, iterations, 256))
            .encoded

    private fun deriveAes256Key(passphrase: String, salt: ByteArray, iterations: Int): ByteArray =
        if (isAscii(passphrase)) {
            platformKeyBytes(passphrase, salt, iterations)
        } else {
            pbkdf2HmacSha256(passphrase.toByteArray(Charsets.UTF_8), salt, iterations, 32)
        }

    /** Pure RFC 8018 PBKDF2-HMAC-SHA256 over UTF-8 bytes for deterministic cross-device Unicode keys. */
    private fun pbkdf2HmacSha256(
        password: ByteArray,
        salt: ByteArray,
        iterations: Int,
        outputBytes: Int
    ): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(password, "HmacSHA256"))
        val out = ByteArray(outputBytes)
        var offset = 0
        var blockIndex = 1
        while (offset < outputBytes) {
            mac.update(salt)
            mac.update(
                byteArrayOf(
                    (blockIndex ushr 24).toByte(),
                    (blockIndex ushr 16).toByte(),
                    (blockIndex ushr 8).toByte(),
                    blockIndex.toByte()
                )
            )
            var u = mac.doFinal()
            val t = u.copyOf()
            for (i in 1 until iterations) {
                u = mac.doFinal(u)
                for (j in t.indices) {
                    t[j] = (t[j].toInt() xor u[j].toInt()).toByte()
                }
            }
            val copyLen = minOf(t.size, outputBytes - offset)
            System.arraycopy(t, 0, out, offset, copyLen)
            offset += copyLen
            blockIndex++
        }
        return out
    }

    private fun b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun unb64(text: String): ByteArray = Base64.decode(text.trim(), Base64.DEFAULT)
}
