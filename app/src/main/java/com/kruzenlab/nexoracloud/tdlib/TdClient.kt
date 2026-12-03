package com.kruzenlab.nexoracloud.tdlib

import android.content.Context
import android.os.Build
import android.util.Base64
import com.kruzenlab.nexoracloud.BuildConfig
import com.kruzenlab.nexoracloud.core.AppLog
import com.kruzenlab.nexoracloud.core.SecretStore
import com.kruzenlab.nexoracloud.core.TelegramAppConfiguration
import java.io.File
import java.io.IOException
import java.security.SecureRandom
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi

/**
 * TDLib error wrapper where [code] reflects Telegram error codes (e.g. 400, 401, 420).
 */
class TdException(val code: Int, message: String) : Exception(message)

/**
 * Telegram authentication state mapped from TdApi.AuthorizationState.
 */
sealed interface TdAuthState {
    data object Idle : TdAuthState
    data object Starting : TdAuthState
    data class NativeUnavailable(val reason: String) : TdAuthState
    data object MissingCredentials : TdAuthState
    data object WaitPhone : TdAuthState
    data class WaitCode(val phone: String, val delivery: String, val timeoutSeconds: Int) : TdAuthState
    data class WaitPassword(val hint: String) : TdAuthState
    data class WaitRegistration(val terms: String) : TdAuthState
    data class WaitQr(val link: String) : TdAuthState
    data object WaitEmailAddress : TdAuthState
    data object WaitEmailCode : TdAuthState
    data class Ready(val displayName: String) : TdAuthState
    data object LoggingOut : TdAuthState
    data class Failed(val message: String) : TdAuthState
}

/**
 * Resolved Telegram API credentials (my.telegram.org/apps).
 * Runtime user-customized credentials take highest priority over optional BuildConfig defaults.
 */
internal data class TdCredentials(val apiId: Int, val apiHash: String) {
    val valid: Boolean get() = apiId > 0 && apiHash.matches(Regex("^[0-9a-fA-F]{32}$"))

    companion object {
        fun resolve(context: Context): TdCredentials {
            val config = TelegramAppConfiguration.load(context)
            val runtimeId = config.apiId.trim().toIntOrNull() ?: 0
            val runtimeHash = config.apiHash.trim()
            if (runtimeId > 0 && runtimeHash.matches(Regex("^[0-9a-fA-F]{32}$"))) {
                return TdCredentials(runtimeId, runtimeHash)
            }
            if (BuildConfig.TELEGRAM_API_ID > 0 && BuildConfig.TELEGRAM_API_HASH.matches(Regex("^[0-9a-fA-F]{32}$"))) {
                return TdCredentials(BuildConfig.TELEGRAM_API_ID, BuildConfig.TELEGRAM_API_HASH)
            }
            return TdCredentials(runtimeId, runtimeHash)
        }
    }
}

/**
 * Process-wide singleton wrapper around org.drinkless.tdlib.Client.
 * Uses exact TDLib API signatures and respects all user-customized parameters.
 */
object TdClient {
    private val mutableState = MutableStateFlow<TdAuthState>(TdAuthState.Idle)
    val state: StateFlow<TdAuthState> = mutableState

    private val lock = Any()
    @Volatile private var client: Client? = null
    @Volatile private var appContext: Context? = null
    @Volatile private var needParameters = false
    @Volatile private var wipeOnClose = false
    @Volatile private var restartOnClose = true
    private val parametersSent = AtomicBoolean(false)
    private val listeners = CopyOnWriteArrayList<(TdApi.Object) -> Unit>()

    var onLoggedOutHook: ((Context) -> Unit)? = null

    val isReady: Boolean get() = mutableState.value is TdAuthState.Ready

    fun isNativeLibraryLinked(): Boolean {
        val loader = TdClient::class.java.classLoader
        val hasClasses = runCatching {
            Class.forName("org.drinkless.tdlib.Client", false, loader)
            Class.forName("org.drinkless.tdlib.TdApi", false, loader)
            true
        }.getOrDefault(false)
        if (!hasClasses) return false
        return try {
            System.loadLibrary("tdjni")
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        } catch (_: Throwable) {
            false
        }
    }

    fun addUpdateListener(listener: (TdApi.Object) -> Unit) {
        listeners.add(listener)
    }

    fun removeUpdateListener(listener: (TdApi.Object) -> Unit) {
        listeners.remove(listener)
    }

    fun hasSavedSession(context: Context): Boolean {
        val cfg = TelegramAppConfiguration.load(context)
        val suffix = if (cfg.useTestDc) "_test" else ""
        val db = File(File(context.filesDir, "tdlib"), "db$suffix")
        return db.isDirectory && (db.list()?.isNotEmpty() == true)
    }

    fun hasValidCredentials(context: Context): Boolean = TdCredentials.resolve(context).valid

    fun start(context: Context) {
        synchronized(lock) {
            appContext = context.applicationContext
            if (client != null) return
            mutableState.value = TdAuthState.Starting
            needParameters = false
            parametersSent.set(false)
            restartOnClose = true
            if (!isNativeLibraryLinked()) {
                val deviceAbis = Build.SUPPORTED_ABIS.joinToString().ifBlank { "unknown" }
                val reason = "Native TDLib library (libtdjni.so) unavailable for device ABI [$deviceAbis]. Bundled binary supports arm64-v8a."
                AppLog.err(reason)
                mutableState.value = TdAuthState.NativeUnavailable(reason)
                return
            }
            try {
                client = Client.create(Client.ResultHandler { onUpdate(it) }, null, null)
                client?.send(
                    TdApi.SetLogVerbosityLevel().apply { newVerbosityLevel = 1 },
                    Client.ResultHandler { }
                )
            } catch (err: LinkageError) {
                val reason = "Native TDLib linkage failed: ${err.message ?: err.javaClass.simpleName}"
                AppLog.err(reason)
                client = null
                mutableState.value = TdAuthState.NativeUnavailable(reason)
                return
            } catch (t: Throwable) {
                AppLog.err("TDLib init error: ${t.message ?: t.javaClass.simpleName}")
                client = null
                mutableState.value = TdAuthState.Failed(
                    t.message ?: "TDLib initialization failed."
                )
                return
            }
        }
        trySendParameters()
    }

    private fun onUpdate(update: TdApi.Object) {
        if (update is TdApi.UpdateAuthorizationState) {
            handleAuthorization(update.authorizationState)
            return
        }
        for (listener in listeners) runCatching { listener(update) }
    }

    private fun handleAuthorization(authState: TdApi.AuthorizationState) {
        AppLog.info("TDLib auth: ${authState.javaClass.simpleName}")
        when (authState) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> {
                needParameters = true
                trySendParameters()
            }
            is TdApi.AuthorizationStateWaitPhoneNumber -> mutableState.value = TdAuthState.WaitPhone
            is TdApi.AuthorizationStateWaitCode -> {
                val info = authState.codeInfo
                mutableState.value = TdAuthState.WaitCode(
                    phone = info?.phoneNumber.orEmpty(),
                    delivery = describeCodeType(info?.type?.javaClass?.simpleName.orEmpty()),
                    timeoutSeconds = info?.timeout ?: 0
                )
            }
            is TdApi.AuthorizationStateWaitOtherDeviceConfirmation -> {
                mutableState.value = TdAuthState.WaitQr(authState.link)
            }
            is TdApi.AuthorizationStateWaitPassword -> {
                mutableState.value = TdAuthState.WaitPassword(authState.passwordHint.orEmpty())
            }
            is TdApi.AuthorizationStateWaitRegistration -> {
                mutableState.value = TdAuthState.WaitRegistration(
                    authState.termsOfService?.text?.text.orEmpty()
                )
            }
            is TdApi.AuthorizationStateWaitEmailAddress -> mutableState.value = TdAuthState.WaitEmailAddress
            is TdApi.AuthorizationStateWaitEmailCode -> mutableState.value = TdAuthState.WaitEmailCode
            is TdApi.AuthorizationStateReady -> {
                mutableState.value = TdAuthState.Ready("")
                send(TdApi.GetMe()) { result ->
                    if (result is TdApi.User && mutableState.value is TdAuthState.Ready) {
                        val name = listOf(result.firstName, result.lastName)
                            .filter { !it.isNullOrBlank() }
                            .joinToString(" ")
                        mutableState.value = TdAuthState.Ready(name.ifBlank { "Telegram User" })
                    }
                }
            }
            is TdApi.AuthorizationStateLoggingOut -> mutableState.value = TdAuthState.LoggingOut
            is TdApi.AuthorizationStateClosing -> Unit
            is TdApi.AuthorizationStateClosed -> onClosed()
            else -> mutableState.value = TdAuthState.Failed(
                "Unsupported authorization step (${authState.javaClass.simpleName})."
            )
        }
    }

    private fun describeCodeType(typeName: String): String = when {
        typeName.contains("TelegramMessage") -> "Telegram app on another device"
        typeName.contains("Sms") -> "SMS"
        typeName.contains("MissedCall") -> "Missed call"
        typeName.contains("FlashCall") -> "Flash call"
        typeName.contains("Call") -> "Phone call"
        typeName.contains("Fragment") -> "Fragment"
        typeName.contains("Firebase") -> "Device verification"
        else -> "Telegram"
    }

    private fun onClosed() {
        val ctx = appContext
        synchronized(lock) {
            client = null
            needParameters = false
            parametersSent.set(false)
        }
        if (wipeOnClose && ctx != null) {
            wipeOnClose = false
            File(ctx.filesDir, "tdlib").deleteRecursively()
        }
        if (restartOnClose && ctx != null) start(ctx)
    }

    private fun trySendParameters() {
        val activeClient = client ?: return
        val ctx = appContext ?: return
        if (!needParameters || !parametersSent.compareAndSet(false, true)) return
        val credentials = TdCredentials.resolve(ctx)
        if (!credentials.valid) {
            mutableState.value = TdAuthState.MissingCredentials
            return
        }
        val cfg = TelegramAppConfiguration.load(ctx)
        val root = File(ctx.filesDir, "tdlib")
        val suffix = if (cfg.useTestDc) "_test" else ""
        val params = TdApi.SetTdlibParameters().apply {
            useTestDc = cfg.useTestDc
            databaseDirectory = File(root, "db$suffix").apply { mkdirs() }.absolutePath
            filesDirectory = File(root, "files$suffix").apply { mkdirs() }.absolutePath
            databaseEncryptionKey = databaseKey(ctx, cfg.customDbKeyHexOrPhrase)
            useFileDatabase = true
            useChatInfoDatabase = true
            useMessageDatabase = true
            useSecretChats = false
            apiId = credentials.apiId
            apiHash = credentials.apiHash
            systemLanguageCode = cfg.systemLanguageCode
            deviceModel = cfg.deviceModel
            systemVersion = cfg.systemVersion
            applicationVersion = cfg.applicationVersion
        }
        activeClient.send(params, Client.ResultHandler { result ->
            if (result is TdApi.Error) onParametersRejected(result)
        })
    }

    private fun onParametersRejected(error: TdApi.Error) {
        val wrongKey = error.code == 401 || error.message.contains("encryption", ignoreCase = true)
        if (wrongKey) {
            wipeOnClose = true
            client?.send(TdApi.Close(), Client.ResultHandler { })
        } else {
            mutableState.value = TdAuthState.Failed(error.message)
        }
    }

    private fun databaseKey(context: Context, customKeyOrPhrase: String): ByteArray {
        if (customKeyOrPhrase.isNotBlank()) {
            return TelegramAppConfiguration.derive32ByteKeyFromCustom(customKeyOrPhrase)
        }
        val secrets = SecretStore(context)
        val saved = secrets.get("tdlib_db_key")
        if (saved.isNotBlank()) return Base64.decode(saved, Base64.NO_WRAP)
        val key = ByteArray(32).also { SecureRandom().nextBytes(it) }
        secrets.put("tdlib_db_key", Base64.encodeToString(key, Base64.NO_WRAP))
        return key
    }

    fun send(function: TdApi.Function<*>, onResult: (TdApi.Object) -> Unit = {}) {
        val active = client
        if (active == null) {
            onResult(TdApi.Error().apply { code = -1; message = "TDLib is not started." })
            return
        }
        active.send(function, Client.ResultHandler { onResult(it) })
    }

    @Suppress("UNCHECKED_CAST")
    suspend fun <T : TdApi.Object> request(function: TdApi.Function<T>): T =
        suspendCancellableCoroutine { cont ->
            val active = client
            if (active == null) {
                cont.resumeWithException(TdException(-1, "TDLib is not started."))
                return@suspendCancellableCoroutine
            }
            active.send(function, Client.ResultHandler { result ->
                if (result is TdApi.Error) cont.resumeWithException(TdException(result.code, result.message))
                else cont.resume(result as T)
            })
        }

    @Suppress("UNCHECKED_CAST")
    fun <T : TdApi.Object> call(function: TdApi.Function<T>, timeoutSeconds: Long = 60): T {
        val active = client ?: throw TdException(-1, "TDLib is not started.")
        val latch = CountDownLatch(1)
        val box = arrayOfNulls<TdApi.Object>(1)
        active.send(function, Client.ResultHandler { result ->
            box[0] = result
            latch.countDown()
        })
        if (!latch.await(timeoutSeconds, TimeUnit.SECONDS)) {
            throw IOException("TDLib request timed out after ${timeoutSeconds}s.")
        }
        val result = box[0] ?: throw IOException("TDLib returned null response.")
        if (result is TdApi.Error) throw TdException(result.code, result.message)
        return result as T
    }

    suspend fun submitPhone(phone: String) {
        request(TdApi.SetAuthenticationPhoneNumber(phone, null))
    }

    suspend fun requestQr() {
        request(TdApi.RequestQrCodeAuthentication(LongArray(0)))
    }

    suspend fun submitCode(code: String) {
        request(TdApi.CheckAuthenticationCode(code))
    }

    suspend fun resendCode() {
        request(TdApi.ResendAuthenticationCode(null))
    }

    suspend fun submitPassword(password: String) {
        request(TdApi.CheckAuthenticationPassword(password))
    }

    suspend fun submitRegistration(firstName: String, lastName: String) {
        request(TdApi.RegisterUser(firstName, lastName, false))
    }

    suspend fun submitEmail(email: String) {
        request(TdApi.SetAuthenticationEmailAddress(email))
    }

    suspend fun submitEmailCode(code: String) {
        request(TdApi.CheckAuthenticationEmailCode(TdApi.EmailAddressAuthenticationCode(code)))
    }

    suspend fun applyProxy(
        host: String,
        port: Int,
        type: TdApi.ProxyType
    ) {
        request(TdApi.AddProxy(TdApi.Proxy(host, port, type), true, "Nexora"))
    }

    suspend fun applySocks5Proxy(host: String, port: Int, username: String, password: String) {
        applyProxy(host, port, TdApi.ProxyTypeSocks5(username, password))
    }

    suspend fun applyMtprotoProxy(host: String, port: Int, secret: String) {
        applyProxy(host, port, TdApi.ProxyTypeMtproto(secret))
    }

    suspend fun disableProxy() {
        request(TdApi.DisableProxy())
    }

    suspend fun pingNetwork(): TdApi.Ok = request(TdApi.TestNetwork())

    suspend fun logOut() {
        request(TdApi.LogOut())
        appContext?.let { onLoggedOutHook?.invoke(it) }
    }

    fun restart() {
        mutableState.value = TdAuthState.Starting
        val active = client
        if (active == null) {
            appContext?.let { start(it) }
        } else {
            active.send(TdApi.Close(), Client.ResultHandler { })
        }
    }

    fun resetLocalSession() {
        wipeOnClose = true
        mutableState.value = TdAuthState.Starting
        val active = client
        if (active == null) {
            appContext?.let { start(it) }
        } else {
            active.send(TdApi.Close(), Client.ResultHandler { })
        }
    }
}
