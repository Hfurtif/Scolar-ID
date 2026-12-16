package com.example.ui.screens.auth

import android.content.Context
import android.content.Intent
import android.content.IntentSender
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.remote.DriveAuthorizationOutcome
import com.example.data.remote.GoogleAuthAndDriveHelper
import com.example.data.remote.GoogleSignInAccountInfo
import com.example.data.repository.SchoolRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthUiState(
    val isLoading: Boolean = false,
    val loadingStepText: String = "",
    val isOAuthConfigured: Boolean = true,
    val pendingDriveConsentSender: IntentSender? = null,
    val errorMessage: String? = null
)

class AuthViewModel(
    private val repository: SchoolRepository,
    private val authHelper: GoogleAuthAndDriveHelper
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AuthUiState(isOAuthConfigured = authHelper.isWebClientConfigured())
    )
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private var pendingAccount: GoogleSignInAccountInfo? = null

    fun startGoogleSignIn(uiContext: Context) {
        if (_uiState.value.isLoading) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    loadingStepText = "Connexion au compte Google...",
                    errorMessage = null
                )
            }

            authHelper.signInWithGoogle(uiContext)
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            loadingStepText = "",
                            errorMessage = err.message ?: "Échec de la connexion Google."
                        )
                    }
                }
                .onSuccess { account ->
                    pendingAccount = account
                    _uiState.update {
                        it.copy(loadingStepText = "Autorisation d'accès à Google Drive (drive.file)...")
                    }
                    when (val driveAuth = authHelper.requestDriveAccess(uiContext)) {
                        is DriveAuthorizationOutcome.Authorized -> {
                            finalizeLoginAndSync(account, driveAuth.accessToken)
                        }
                        is DriveAuthorizationOutcome.NeedsResolution -> {
                            _uiState.update {
                                it.copy(
                                    pendingDriveConsentSender = driveAuth.pendingIntent.intentSender
                                )
                            }
                        }
                        is DriveAuthorizationOutcome.Error -> {
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    loadingStepText = "",
                                    errorMessage = driveAuth.message
                                )
                            }
                        }
                    }
                }
        }
    }

    fun consumeConsentLauncher() {
        _uiState.update { it.copy(pendingDriveConsentSender = null) }
    }

    fun onDriveConsentResult(data: Intent?) {
        val account = pendingAccount
        if (account == null) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    loadingStepText = "",
                    errorMessage = "Session Google interrompue. Veuillez réessayer."
                )
            }
            return
        }

        viewModelScope.launch {
            authHelper.parseAuthorizationResultFromIntent(data)
                .onSuccess { token ->
                    finalizeLoginAndSync(account, token)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            loadingStepText = "",
                            errorMessage = err.message ?: "L'autorisation Google Drive est requise pour sauvegarder vos cartes."
                        )
                    }
                }
        }
    }

    private suspend fun finalizeLoginAndSync(account: GoogleSignInAccountInfo, accessToken: String) {
        _uiState.update {
            it.copy(loadingStepText = "Préparation du dossier « Cartes scolaires » sur Drive...")
        }
        repository.completeGoogleLogin(account, accessToken)
            .onSuccess {
                pendingAccount = null
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        loadingStepText = "",
                        errorMessage = null
                    )
                }
            }
            .onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        loadingStepText = "",
                        errorMessage = err.message ?: "Impossible d'initialiser l'espace Drive."
                    )
                }
            }
    }
}
