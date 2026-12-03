package com.kruzenlab.nexoracloud.core

import android.content.Context
import android.os.Build
import com.kruzenlab.nexoracloud.BuildConfig
import java.security.MessageDigest
import java.util.Locale
import org.json.JSONObject

/**
 * Fully user-customizable Telegram TDLib & client configuration.
 * No hardcoded API secrets are locked in source; runtime values edited by the user
 * take priority over optional BuildConfig defaults.
 */
data class TelegramAppConfiguration(
    val appTitle: String,
    val shortName: String,
    val platform: String,
    val appUrl: String,
    val apiId: String,
    val apiHash: String,
    val deviceModel: String,
    val systemVersion: String,
    val applicationVersion: String,
    val systemLanguageCode: String,
    val useTestDc: Boolean,
    val testDc2: String,
    val productionDc2: String,
    val chunkSizeMb: Int,
    val archivePattern: String,
    val customDbKeyHexOrPhrase: String
) {
    companion object {
        const val PREFS = "nexora_telegram_app_config"
        const val PROXY_PREFS = "nexora_proxy_config"
        const val SECRET_API_HASH = "telegram_app_api_hash"
        const val SECRET_CUSTOM_DB_KEY = "telegram_custom_db_key"
        const val SECRET_PROXY_SECRET = "proxy_secret"
        const val SECRET_PROXY_PASSWORD = "proxy_password"

        fun defaults(): TelegramAppConfiguration = TelegramAppConfiguration(
            appTitle = "NEXORA CLOUD",
            shortName = "nexoracloud",
            platform = "Android",
            appUrl = "https://kruzenlab.dev",
            apiId = if (BuildConfig.TELEGRAM_API_ID > 0) BuildConfig.TELEGRAM_API_ID.toString() else "",
            apiHash = BuildConfig.TELEGRAM_API_HASH.trim(),
            deviceModel = Build.MODEL.ifBlank { "Android" },
            systemVersion = Build.VERSION.RELEASE.orEmpty().ifBlank { "14" },
            applicationVersion = BuildConfig.VERSION_NAME,
            systemLanguageCode = Locale.getDefault().language.ifBlank { "en" },
            useTestDc = false,
            testDc2 = "149.154.167.40:443",
            productionDc2 = "149.154.167.50:443",
            chunkSizeMb = 1900,
            archivePattern = "yyyy/MM/dd",
            customDbKeyHexOrPhrase = ""
        )

        fun load(context: Context): TelegramAppConfiguration {
            val base = defaults()
            val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val secret = SecretStore(context)
            return TelegramAppConfiguration(
                appTitle = p.getString("app_title", null)?.takeIf { it.isNotBlank() } ?: base.appTitle,
                shortName = p.getString("short_name", null)?.takeIf { it.isNotBlank() } ?: base.shortName,
                platform = p.getString("platform", null)?.takeIf { it.isNotBlank() } ?: base.platform,
                appUrl = p.getString("app_url", null)?.takeIf { it.isNotBlank() } ?: base.appUrl,
                apiId = p.getString("api_id", null) ?: base.apiId,
                apiHash = secret.get(SECRET_API_HASH).ifBlank { base.apiHash },
                deviceModel = p.getString("device_model", null)?.takeIf { it.isNotBlank() } ?: base.deviceModel,
                systemVersion = p.getString("system_version", null)?.takeIf { it.isNotBlank() } ?: base.systemVersion,
                applicationVersion = p.getString("application_version", null)?.takeIf { it.isNotBlank() } ?: base.applicationVersion,
                systemLanguageCode = p.getString("system_lang", null)?.takeIf { it.isNotBlank() } ?: base.systemLanguageCode,
                useTestDc = p.getBoolean("use_test_dc", base.useTestDc),
                testDc2 = p.getString("test_dc2", null)?.takeIf { it.isNotBlank() } ?: base.testDc2,
                productionDc2 = p.getString("production_dc2", null)?.takeIf { it.isNotBlank() } ?: base.productionDc2,
                chunkSizeMb = p.getInt("chunk_size_mb", base.chunkSizeMb).coerceIn(50, 1900),
                archivePattern = p.getString("archive_pattern", null)?.takeIf { it.isNotBlank() } ?: base.archivePattern,
                customDbKeyHexOrPhrase = secret.get(SECRET_CUSTOM_DB_KEY)
            )
        }

        fun save(context: Context, value: TelegramAppConfiguration) {
            val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            p.edit()
                .putString("app_title", value.appTitle.trim())
                .putString("short_name", value.shortName.trim())
                .putString("platform", value.platform.trim())
                .putString("app_url", value.appUrl.trim())
                .putString("api_id", value.apiId.trim())
                .putString("device_model", value.deviceModel.trim())
                .putString("system_version", value.systemVersion.trim())
                .putString("application_version", value.applicationVersion.trim())
                .putString("system_lang", value.systemLanguageCode.trim())
                .putBoolean("use_test_dc", value.useTestDc)
                .putString("test_dc2", value.testDc2.trim())
                .putString("production_dc2", value.productionDc2.trim())
                .putInt("chunk_size_mb", value.chunkSizeMb.coerceIn(50, 1900))
                .putString("archive_pattern", value.archivePattern.trim().ifBlank { "yyyy/MM/dd" })
                .apply()

            val secrets = SecretStore(context)
            secrets.put(SECRET_API_HASH, value.apiHash.trim())
            secrets.put(SECRET_CUSTOM_DB_KEY, value.customDbKeyHexOrPhrase.trim())
        }

        fun reset(context: Context) {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
            val secrets = SecretStore(context)
            secrets.remove(SECRET_API_HASH)
            secrets.remove(SECRET_CUSTOM_DB_KEY)
        }

        fun derive32ByteKeyFromCustom(input: String): ByteArray {
            val clean = input.trim()
            if (clean.matches(Regex("^[0-9a-fA-F]{64}$"))) {
                return ByteArray(32) { i ->
                    clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
                }
            }
            return MessageDigest.getInstance("SHA-256").digest(clean.toByteArray(Charsets.UTF_8))
        }

        fun loadProxy(context: Context): ProxyConfiguration {
            val p = context.applicationContext.getSharedPreferences(PROXY_PREFS, Context.MODE_PRIVATE)
            val secrets = SecretStore(context)
            return ProxyConfiguration(
                enabled = p.getBoolean("enabled", false),
                type = p.getString("type", "socks5") ?: "socks5",
                host = p.getString("host", "") ?: "",
                port = p.getString("port", "") ?: "",
                username = p.getString("user", "") ?: "",
                password = secrets.get(SECRET_PROXY_PASSWORD),
                secret = secrets.get(SECRET_PROXY_SECRET)
            )
        }

        fun saveProxy(context: Context, proxy: ProxyConfiguration) {
            context.applicationContext.getSharedPreferences(PROXY_PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean("enabled", proxy.enabled)
                .putString("type", proxy.type)
                .putString("host", proxy.host.trim())
                .putString("port", proxy.port.trim())
                .putString("user", proxy.username.trim())
                .apply()
            val secrets = SecretStore(context)
            secrets.put(SECRET_PROXY_PASSWORD, proxy.password)
            secrets.put(SECRET_PROXY_SECRET, proxy.secret.trim())
        }

        fun exportJson(context: Context, includeSecrets: Boolean): String {
            val cfg = load(context)
            val proxy = loadProxy(context)
            val root = JSONObject()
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
            if (includeSecrets) {
                root.put("apiHash", cfg.apiHash)
                root.put("customDbKeyHexOrPhrase", cfg.customDbKeyHexOrPhrase)
                root.getJSONObject("proxy")
                    .put("password", proxy.password)
                    .put("secret", proxy.secret)
            }
            return root.toString(2)
        }

        fun importJson(context: Context, rawJson: String): TelegramAppConfiguration {
            val obj = JSONObject(rawJson)
            val current = load(context)
            val updated = current.copy(
                appTitle = obj.optString("appTitle", current.appTitle),
                shortName = obj.optString("shortName", current.shortName),
                platform = obj.optString("platform", current.platform),
                appUrl = obj.optString("appUrl", current.appUrl),
                apiId = obj.optString("apiId", current.apiId),
                apiHash = obj.optString("apiHash", current.apiHash),
                deviceModel = obj.optString("deviceModel", current.deviceModel),
                systemVersion = obj.optString("systemVersion", current.systemVersion),
                applicationVersion = obj.optString("applicationVersion", current.applicationVersion),
                systemLanguageCode = obj.optString("systemLanguageCode", current.systemLanguageCode),
                useTestDc = obj.optBoolean("useTestDc", current.useTestDc),
                testDc2 = obj.optString("testDc2", current.testDc2),
                productionDc2 = obj.optString("productionDc2", current.productionDc2),
                chunkSizeMb = obj.optInt("chunkSizeMb", current.chunkSizeMb).coerceIn(50, 1900),
                archivePattern = obj.optString("archivePattern", current.archivePattern),
                customDbKeyHexOrPhrase = obj.optString("customDbKeyHexOrPhrase", current.customDbKeyHexOrPhrase)
            )
            save(context, updated)

            obj.optJSONObject("proxy")?.let { p ->
                val curProxy = loadProxy(context)
                saveProxy(
                    context,
                    curProxy.copy(
                        enabled = p.optBoolean("enabled", curProxy.enabled),
                        type = p.optString("type", curProxy.type),
                        host = p.optString("host", curProxy.host),
                        port = p.optString("port", curProxy.port),
                        username = p.optString("username", curProxy.username),
                        password = p.optString("password", curProxy.password),
                        secret = p.optString("secret", curProxy.secret)
                    )
                )
            }
            return updated
        }
    }
}

data class ProxyConfiguration(
    val enabled: Boolean = false,
    val type: String = "socks5",
    val host: String = "",
    val port: String = "",
    val username: String = "",
    val password: String = "",
    val secret: String = ""
)
