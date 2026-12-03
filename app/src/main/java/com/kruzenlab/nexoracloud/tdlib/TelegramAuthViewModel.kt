package com.kruzenlab.nexoracloud.tdlib

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kruzenlab.nexoracloud.core.TelegramAppConfiguration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LoginUiState(
    val busy: Boolean = false,
    val error: String = "",
    val notice: String = "",
    val storageTarget: TdStorageTarget? = null,
    val nativeLinked: Boolean = TdClient.isNativeLibraryLinked()
)

class TelegramAuthViewModel(application: Application) : AndroidViewModel(application) {
    val authState: StateFlow<TdAuthState> = TdClient.state

    private val mutableUi = MutableStateFlow(LoginUiState())
    val ui: StateFlow<LoginUiState> = mutableUi.asStateFlow()

    private val cloud: TdCloud get() = TdCloud.get(getApplication())

    init {
        mutableUi.update { it.copy(nativeLinked = TdClient.isNativeLibraryLinked()) }
        if (TdClient.isNativeLibraryLinked() && TdClient.hasValidCredentials(application)) {
            TdClient.start(application)
        }
    }

    fun currentConfig(): TelegramAppConfiguration = TelegramAppConfiguration.load(getApplication())

    fun saveCustomCredentials(
        apiId: String,
        apiHash: String,
        customDbKeyOrPhrase: String,
        useTestDc: Boolean
    ) {
        val cleanId = apiId.trim()
        val cleanHash = apiHash.trim()
        if ((cleanId.toIntOrNull() ?: 0) <= 0 || !cleanHash.matches(Regex("^[0-9a-fA-F]{32}$"))) {
            mutableUi.update {
                it.copy(error = "API ID must be a positive integer and API Hash must be 32 hexadecimal characters.")
            }
            return
        }
        val app = getApplication<Application>()
        val updated = TelegramAppConfiguration.load(app).copy(
            apiId = cleanId,
            apiHash = cleanHash,
            customDbKeyHexOrPhrase = customDbKeyOrPhrase.trim(),
            useTestDc = useTestDc
        )
        TelegramAppConfiguration.save(app, updated)
        mutableUi.update {
            it.copy(
                error = "",
                notice = "Custom API credentials saved. Reinitializing TDLib session…",
                nativeLinked = TdClient.isNativeLibraryLinked()
            )
        }
        if (TdClient.isNativeLibraryLinked()) {
            TdClient.resetLocalSession()
        } else {
            TdClient.start(app)
        }
    }

    fun startOrRetry() {
        mutableUi.update {
            it.copy(error = "", nativeLinked = TdClient.isNativeLibraryLinked())
        }
        TdClient.start(getApplication())
        if (TdClient.state.value is TdAuthState.Failed) {
            TdClient.restart()
        }
    }

    fun clearError() = mutableUi.update { it.copy(error = "") }
    fun clearNotice() = mutableUi.update { it.copy(notice = "") }

    private fun launchOp(block: suspend () -> Unit) {
        viewModelScope.launch {
            mutableUi.update { it.copy(busy = true, error = "") }
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutableUi.update { it.copy(error = describeError(e)) }
            } finally {
                mutableUi.update { it.copy(busy = false) }
            }
        }
    }

    fun submitPhone(countryCode: String, nationalNumber: String) = launchOp {
        val cleanCc = countryCode.filter(Char::isDigit)
        val cleanNational = nationalNumber.filter(Char::isDigit).trimStart('0')
        require(cleanCc.isNotEmpty() && cleanNational.length >= 4) {
            "Enter a valid country code and phone number."
        }
        TdClient.submitPhone("+$cleanCc$cleanNational")
    }

    fun requestQr() = launchOp { TdClient.requestQr() }

    fun submitCode(code: String) = launchOp {
        val clean = code.trim()
        require(clean.isNotEmpty()) { "Enter the verification code sent by Telegram." }
        TdClient.submitCode(clean)
    }

    fun resendCode() = launchOp {
        TdClient.resendCode()
        mutableUi.update { it.copy(notice = "Requested a new verification code.") }
    }

    fun submitPassword(password: String) = launchOp {
        require(password.isNotEmpty()) { "Enter your 2FA cloud password." }
        TdClient.submitPassword(password)
    }

    fun submitRegistration(firstName: String, lastName: String) = launchOp {
        require(firstName.trim().isNotEmpty()) { "First name is required." }
        TdClient.submitRegistration(firstName.trim(), lastName.trim())
    }

    fun submitEmail(email: String) = launchOp {
        require(email.trim().contains("@")) { "Enter a valid email address." }
        TdClient.submitEmail(email.trim())
    }

    fun submitEmailCode(code: String) = launchOp {
        require(code.trim().isNotEmpty()) { "Enter the email verification code." }
        TdClient.submitEmailCode(code.trim())
    }

    fun leaveQrOrChangePhone() {
        mutableUi.update { it.copy(error = "", notice = "Restarting authentication flow…") }
        TdClient.resetLocalSession()
    }

    fun logOut() = launchOp {
        TdClient.logOut()
        mutableUi.update { it.copy(storageTarget = null, notice = "Logged out from Telegram session.") }
    }

    fun loadStorageTarget() = launchOp {
        val target = withContext(Dispatchers.IO) { cloud.currentTarget() }
        mutableUi.update { it.copy(storageTarget = target) }
    }

    private fun describeError(e: Throwable): String {
        val raw = e.message.orEmpty()
        return when {
            raw.contains("PHONE_NUMBER_INVALID") -> "Invalid phone number. Check country code and digits."
            raw.contains("PHONE_NUMBER_BANNED") -> "This phone number is restricted by Telegram."
            raw.contains("PHONE_CODE_INVALID") || raw.contains("PHONE_CODE_EMPTY") -> "Incorrect verification code."
            raw.contains("PHONE_CODE_EXPIRED") -> "Verification code expired. Request a new code."
            raw.contains("PASSWORD_HASH_INVALID") -> "Incorrect 2FA password."
            raw.contains("EMAIL_ADDRESS_INVALID") -> "Invalid email address."
            raw.contains("FLOOD_WAIT") || raw.contains("Too Many Requests") -> "Rate-limited by Telegram. Wait briefly and retry. ($raw)"
            raw.isBlank() -> "Unexpected Telegram authentication error."
            else -> raw
        }
    }
}
