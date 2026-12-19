package com.example.security

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * Assistant d'authentification biométrique / code d'appareil via AndroidX BiometricPrompt.
 * Utilise BIOMETRIC_WEAK ou DEVICE_CREDENTIAL et ignore sans erreur les appareils sans verrouillage.
 */
object BiometricLockHelper {
    const val BACKGROUND_LOCK_TIMEOUT_MILLIS = 2L * 60L * 1000L // 2 minutes

    private const val ALLOWED_AUTHENTICATORS =
        BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL

    fun canAuthenticate(context: Context): Boolean {
        val manager = BiometricManager.from(context)
        return manager.canAuthenticate(ALLOWED_AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun showPrompt(
        activity: FragmentActivity,
        onSuccess: () -> Unit,
        onError: (String?) -> Unit
    ) {
        if (!canAuthenticate(activity)) {
            onSuccess()
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                onError(errString.toString().takeIf { it.isNotBlank() })
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
                onError("Authentification non reconnue. Veuillez réessayer.")
            }
        }

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Déverrouiller ScolarID")
            .setSubtitle("Confirmez votre identité pour accéder à l'application.")
            .setAllowedAuthenticators(ALLOWED_AUTHENTICATORS)
            .build()

        BiometricPrompt(activity, executor, callback).authenticate(promptInfo)
    }
}
