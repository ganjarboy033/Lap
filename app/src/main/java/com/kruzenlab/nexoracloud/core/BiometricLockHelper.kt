package com.kruzenlab.nexoracloud.core

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.ComponentActivity
import androidx.biometric.BiometricManager
import androidx.core.content.ContextCompat

data class BiometricCapability(
    val isAvailable: Boolean,
    val statusText: String
)

/**
 * Helper autentikasi biometrik yang mendukung pure androidx.activity.ComponentActivity.
 *
 * Menggunakan platform framework BiometricPrompt (API 28+) sehingga MainActivity tidak perlu
 * mewarisi FragmentActivity (mencegah bug warisan FragmentActivity.checkForValidRequestCode 16-bit).
 * Untuk API 26-27, fallback memakai KeyguardManager via ActivityResultLauncher Compose.
 */
object BiometricLockHelper {

    private fun allowedAuthenticators(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        }

    fun checkCapability(context: Context): BiometricCapability {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            return if (km != null && km.isDeviceSecure) {
                BiometricCapability(
                    isAvailable = true,
                    statusText = "Device screen lock (PIN/pattern/password) ready"
                )
            } else {
                BiometricCapability(
                    isAvailable = false,
                    statusText = "No fingerprint, face, or screen lock enrolled on this device"
                )
            }
        }

        val mgr = BiometricManager.from(context.applicationContext)
        return when (mgr.canAuthenticate(allowedAuthenticators())) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricCapability(
                isAvailable = true,
                statusText = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    "Biometric sensor & device credential ready"
                } else {
                    "Biometric authentication hardware ready"
                }
            )
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricCapability(
                isAvailable = false,
                statusText = "No fingerprint, face, or screen lock enrolled on this device"
            )
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> BiometricCapability(
                isAvailable = false,
                statusText = "No biometric hardware detected on this device"
            )
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> BiometricCapability(
                isAvailable = false,
                statusText = "Biometric hardware currently unavailable"
            )
            else -> BiometricCapability(
                isAvailable = false,
                statusText = "Biometric authentication unsupported in current device state"
            )
        }
    }

    /**
     * Menjalankan verifikasi biometrik/kredensial langsung dari ComponentActivity tanpa FragmentActivity.
     * Parameter [onLaunchLegacyCredential] memakai rememberLauncherForActivityResult untuk API 26-27
     * agar tidak pernah memanggil startActivityForResult manual dengan requestCode.
     */
    @Suppress("DEPRECATION")
    fun authenticate(
        activity: ComponentActivity,
        title: String = "Unlock NEXORA CLOUD",
        subtitle: String = "Verify identity to access your Telegram cloud workspace",
        onLaunchLegacyCredential: ((Intent) -> Unit)? = null,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val executor = ContextCompat.getMainExecutor(activity)
            val builder = BiometricPrompt.Builder(activity)
                .setTitle(title)
                .setSubtitle(subtitle)

            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                    builder.setAllowedAuthenticators(
                        android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG or
                            android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK or
                            android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
                    )
                }
                Build.VERSION.SDK_INT == Build.VERSION_CODES.Q -> {
                    builder.setDeviceCredentialAllowed(true)
                }
                else -> {
                    builder.setNegativeButton("Cancel", executor) { _, _ ->
                        onFailure("Authentication cancelled.")
                    }
                }
            }

            runCatching {
                builder.build().authenticate(
                    CancellationSignal(),
                    executor,
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                            super.onAuthenticationSucceeded(result)
                            onSuccess()
                        }

                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                            super.onAuthenticationError(errorCode, errString)
                            onFailure(errString.toString().ifBlank { "Authentication cancelled." })
                        }

                        override fun onAuthenticationFailed() {
                            super.onAuthenticationFailed()
                            onFailure("Biometric sample not recognized. Try again.")
                        }
                    }
                )
            }.onFailure { err ->
                onFailure(err.message ?: "Biometric prompt failed to start.")
            }
        } else {
            // Fallback Android 8.0 - 8.1 (API 26-27): gunakan KeyguardManager via ActivityResultLauncher Compose
            val km = activity.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            val intent = km?.createConfirmDeviceCredentialIntent(title, subtitle)
            if (intent != null && onLaunchLegacyCredential != null) {
                onLaunchLegacyCredential(intent)
            } else {
                onFailure("Device credential confirmation is unavailable on this Android version.")
            }
        }
    }
}
