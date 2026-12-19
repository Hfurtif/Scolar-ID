package com.example

import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.data.local.AppSecurityPreferences
import com.example.di.AppContainer
import com.example.security.BiometricLockHelper
import com.example.security.TempFileCleaner
import com.example.ui.navigation.ScolarIdRoot
import com.example.ui.screens.security.AppLockScreen
import com.example.ui.screens.security.TrialLockScreen
import com.example.ui.theme.ScolarIdTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    private var lastBackgroundElapsedMs: Long = 0L
    private var isBiometricLocked by mutableStateOf(false)
    private var biometricErrorMessage by mutableStateOf<String?>(null)
    private var isPromptInFlight = false
    private lateinit var appContainer: AppContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appContainer = AppContainer.getInstance(applicationContext)

        // Bloque les captures et l'aperçu récents par défaut dès le premier rendu
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)

        lifecycleScope.launch(Dispatchers.IO) {
            TempFileCleaner.cleanTemporaryFiles(applicationContext)
        }

        lifecycleScope.launch {
            appContainer.sessionManager.securityPreferences.collect { prefs ->
                applyFlagSecure(prefs.flagSecureEnabled)
            }
        }

        enableEdgeToEdge()
        setContent {
            val container = remember { appContainer }
            val trialStatus by container.trialManager.status.collectAsStateWithLifecycle()
            var isTrialChecked by remember { mutableStateOf(false) }

            LaunchedEffect(Unit) {
                container.trialManager.refresh()
                isTrialChecked = true
            }

            ScolarIdTheme {
                when {
                    !isTrialChecked -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    trialStatus.isLocked -> {
                        TrialLockScreen(
                            trialManager = container.trialManager,
                            status = trialStatus
                        )
                    }
                    isBiometricLocked -> {
                        AppLockScreen(
                            errorMessage = biometricErrorMessage,
                            onUnlockClick = { triggerBiometricPrompt() }
                        )
                    }
                    else -> {
                        ScolarIdRoot(container = container)
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val nowElapsed = SystemClock.elapsedRealtime()
        val backgroundDuration = if (lastBackgroundElapsedMs > 0L) {
            nowElapsed - lastBackgroundElapsedMs
        } else {
            0L
        }
        lifecycleScope.launch {
            appContainer.trialManager.refresh()
            val prefs: AppSecurityPreferences = appContainer.sessionManager.getSecurityPreferencesSnapshot()
            applyFlagSecure(prefs.flagSecureEnabled)

            val shouldPromptBiometric = prefs.appLockEnabled &&
                backgroundDuration >= BiometricLockHelper.BACKGROUND_LOCK_TIMEOUT_MILLIS &&
                BiometricLockHelper.canAuthenticate(this@MainActivity)

            if (shouldPromptBiometric) {
                isBiometricLocked = true
                biometricErrorMessage = null
                triggerBiometricPrompt()
            } else if (!prefs.appLockEnabled || !BiometricLockHelper.canAuthenticate(this@MainActivity)) {
                isBiometricLocked = false
                biometricErrorMessage = null
            }
        }
    }

    override fun onStop() {
        super.onStop()
        lastBackgroundElapsedMs = SystemClock.elapsedRealtime()
    }

    private fun applyFlagSecure(enabled: Boolean) {
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    private fun triggerBiometricPrompt() {
        if (isPromptInFlight || !isBiometricLocked) return
        isPromptInFlight = true
        biometricErrorMessage = null
        BiometricLockHelper.showPrompt(
            activity = this,
            onSuccess = {
                isPromptInFlight = false
                isBiometricLocked = false
                biometricErrorMessage = null
                lastBackgroundElapsedMs = 0L
            },
            onError = { message ->
                isPromptInFlight = false
                biometricErrorMessage = message
            }
        )
    }
}
