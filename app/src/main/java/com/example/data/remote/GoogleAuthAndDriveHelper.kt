package com.example.data.remote

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.util.Base64
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.BuildConfig
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class GoogleSignInAccountInfo(
    val schoolId: String,
    val email: String,
    val displayName: String
)

sealed interface DriveAuthorizationOutcome {
    data class Authorized(val accessToken: String) : DriveAuthorizationOutcome
    data class NeedsResolution(val pendingIntent: PendingIntent) : DriveAuthorizationOutcome
    data class Error(val message: String) : DriveAuthorizationOutcome
}

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Gère l'authentification Google via Jetpack Credential Manager
 * et l'autorisation OAuth Google Drive limitée strictement au scope `drive.file`.
 */
class GoogleAuthAndDriveHelper(private val appContext: Context) {

    companion object {
        const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
        private const val PLACEHOLDER_CLIENT_ID = "YOUR_GOOGLE_WEB_CLIENT_ID"
    }

    fun isWebClientConfigured(): Boolean {
        val id = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        return id.isNotBlank() && id != PLACEHOLDER_CLIENT_ID && id.contains(".apps.googleusercontent.com")
    }

    suspend fun signInWithGoogle(uiContext: Context): Result<GoogleSignInAccountInfo> {
        val webClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        if (!isWebClientConfigured()) {
            return Result.failure(
                IllegalStateException(
                    "L'identifiant client Web OAuth (GOOGLE_WEB_CLIENT_ID) n'est pas encore configuré dans le panneau Secrets d'AI Studio."
                )
            )
        }
        val activity = uiContext.findActivity()
            ?: return Result.failure(IllegalStateException("Impossible d'ouvrir la fenêtre de connexion Google."))

        return try {
            val credentialManager = CredentialManager.create(activity)
            val signInOption = GetSignInWithGoogleOption.Builder(webClientId).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()

            val result = credentialManager.getCredential(context = activity, request = request)
            val cred = result.credential
            if (cred is CustomCredential &&
                cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                val parsed = parseIdTokenClaims(
                    idToken = googleCred.idToken,
                    fallbackEmail = googleCred.id,
                    fallbackName = googleCred.displayName
                )
                Result.success(parsed)
            } else {
                Result.failure(IllegalStateException("Type d'identifiant Google non reconnu."))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: GetCredentialCancellationException) {
            Result.failure(IllegalStateException("Connexion Google annulée."))
        } catch (_: NoCredentialException) {
            Result.failure(
                IllegalStateException(
                    "Aucun compte Google disponible sur cet appareil ou configuration OAuth incomplète."
                )
            )
        } catch (e: GoogleIdTokenParsingException) {
            Result.failure(IllegalStateException("Jeton Google invalide : ${e.message}"))
        } catch (e: GetCredentialException) {
            Result.failure(IllegalStateException(e.errorMessage?.toString() ?: "Échec de la connexion Google."))
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.message ?: "Erreur inattendue lors de la connexion Google."))
        }
    }

    /**
     * Demande un jeton d'accès OAuth avec UNIQUEMENT le scope `https://www.googleapis.com/auth/drive.file`.
     */
    suspend fun requestDriveAccess(uiContext: Context? = null): DriveAuthorizationOutcome {
        val targetContext = uiContext?.findActivity() ?: appContext
        return try {
            val authRequest = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(DRIVE_FILE_SCOPE)))
                .build()
            val result: AuthorizationResult = Identity.getAuthorizationClient(targetContext)
                .authorize(authRequest)
                .awaitResult()

            if (result.hasResolution()) {
                val pendingIntent = result.pendingIntent
                if (pendingIntent != null) {
                    DriveAuthorizationOutcome.NeedsResolution(pendingIntent)
                } else {
                    DriveAuthorizationOutcome.Error("Consentement Google Drive requis.")
                }
            } else {
                val token = result.accessToken
                if (!token.isNullOrBlank()) {
                    DriveAuthorizationOutcome.Authorized(token)
                } else {
                    DriveAuthorizationOutcome.Error("Jeton Google Drive introuvable.")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DriveAuthorizationOutcome.Error(
                e.message ?: "Impossible d'obtenir l'autorisation Google Drive."
            )
        }
    }

    fun parseAuthorizationResultFromIntent(data: Intent?): Result<String> {
        return try {
            if (data == null) {
                return Result.failure(IllegalStateException("Autorisation Google Drive annulée."))
            }
            val result = Identity.getAuthorizationClient(appContext).getAuthorizationResultFromIntent(data)
            val token = result.accessToken
            if (token.isNullOrBlank()) {
                Result.failure(IllegalStateException("L'autorisation Google Drive n'a pas fourni de jeton d'accès."))
            } else {
                Result.success(token)
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.message ?: "Autorisation Google Drive refusée."))
        }
    }

    suspend fun signOut() {
        withContext(NonCancellable) {
            runCatching {
                CredentialManager.create(appContext)
                    .clearCredentialState(ClearCredentialStateRequest())
            }
        }
    }

    private fun parseIdTokenClaims(
        idToken: String,
        fallbackEmail: String,
        fallbackName: String?
    ): GoogleSignInAccountInfo {
        val parts = idToken.split(".")
        var sub = ""
        var email = fallbackEmail
        var name = fallbackName.orEmpty()

        if (parts.size >= 2) {
            runCatching {
                val payloadBytes = Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
                val json = JSONObject(String(payloadBytes, Charsets.UTF_8))
                sub = json.optString("sub", "")
                val jwtEmail = json.optString("email", "")
                if (jwtEmail.isNotBlank()) email = jwtEmail
                val jwtName = json.optString("name", "")
                if (jwtName.isNotBlank()) name = jwtName
            }
        }

        val normalizedEmail = email.trim().lowercase(Locale.ROOT)
        val stableId = sub.ifBlank { normalizedEmail }
        return GoogleSignInAccountInfo(
            schoolId = stableId,
            email = normalizedEmail,
            displayName = name.ifBlank { normalizedEmail }
        )
    }

    private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { res ->
            if (cont.isActive) cont.resume(res)
        }
        addOnFailureListener { err ->
            if (cont.isActive) cont.resumeWithException(err)
        }
        addOnCanceledListener {
            if (cont.isActive) cont.cancel()
        }
    }
}
