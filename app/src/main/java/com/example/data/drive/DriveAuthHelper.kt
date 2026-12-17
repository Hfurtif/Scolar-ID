package com.example.data.drive

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.coroutines.resume

sealed class DriveAuthOutcome {
    data class Authorized(
        val accessToken: String,
        val emailHint: String? = null,
        val displayNameHint: String? = null
    ) : DriveAuthOutcome()

    data class NeedsResolution(val pendingIntent: PendingIntent) : DriveAuthOutcome()

    data class Failure(
        val rawErrorMessage: String,
        val frenchExplanation: String
    ) : DriveAuthOutcome()

    data object Cancelled : DriveAuthOutcome()
}

class DriveHttpException(
    val statusCode: Int,
    val rawGoogleMessage: String,
    val frenchExplanation: String
) : IOException(rawGoogleMessage)

/**
 * Gère l'autorisation Google Drive via Identity.getAuthorizationClient / AuthorizationRequest
 * avec uniquement le scope drive.file (sans jeton d'identité ni GOOGLE_WEB_CLIENT_ID).
 */
object DriveAuthHelper {

    const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
    private const val PACKAGE_NAME = "com.aistudio.scolarid.mkrtxv"

    private fun buildAuthorizationRequest(): AuthorizationRequest {
        return AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DRIVE_FILE_SCOPE)))
            .build()
    }

    suspend fun requestInteractiveAuthorization(activity: Activity): DriveAuthOutcome {
        return try {
            val result = Identity.getAuthorizationClient(activity)
                .authorize(buildAuthorizationRequest())
                .awaitResult()
            mapAuthorizationResult(result)
        } catch (err: Exception) {
            if (err is ApiException && err.statusCode == CommonStatusCodes.CANCELED) {
                DriveAuthOutcome.Cancelled
            } else {
                val (raw, fr) = mapThrowableToGoogleError(err)
                DriveAuthOutcome.Failure(raw, fr)
            }
        }
    }

    fun handleAuthorizationIntentResult(context: Context, intentData: Intent?): DriveAuthOutcome {
        return try {
            val result = Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(intentData)
            mapAuthorizationResult(result)
        } catch (err: Exception) {
            if (err is ApiException && err.statusCode == CommonStatusCodes.CANCELED) {
                DriveAuthOutcome.Cancelled
            } else {
                val (raw, fr) = mapThrowableToGoogleError(err)
                DriveAuthOutcome.Failure(raw, fr)
            }
        }
    }

    suspend fun getSilentAccessToken(context: Context): DriveAuthOutcome {
        return try {
            val result = Identity.getAuthorizationClient(context.applicationContext)
                .authorize(buildAuthorizationRequest())
                .awaitResult()
            if (result.hasResolution()) {
                DriveAuthOutcome.Failure(
                    rawErrorMessage = "Authorization resolution required",
                    frenchExplanation = "L'autorisation Google Drive doit être renouvelée. Ouvrez les Paramètres et appuyez sur « Connecter Google Drive »."
                )
            } else {
                mapAuthorizationResult(result)
            }
        } catch (err: Exception) {
            val (raw, fr) = mapThrowableToGoogleError(err)
            DriveAuthOutcome.Failure(raw, fr)
        }
    }

    suspend fun revokeAccessBestEffort(context: Context) {
        val tokenResult = getSilentAccessToken(context)
        if (tokenResult is DriveAuthOutcome.Authorized) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val encoded = URLEncoder.encode(tokenResult.accessToken, "UTF-8")
                    val conn = (URL("https://oauth2.googleapis.com/revoke?token=$encoded")
                        .openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 8000
                        readTimeout = 8000
                        setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                        doOutput = true
                    }
                    conn.outputStream.use { /* body vide : token passé en paramètre */ }
                    conn.responseCode
                    conn.disconnect()
                }
            }
        }
    }

    private fun mapAuthorizationResult(result: AuthorizationResult): DriveAuthOutcome {
        val pendingIntent = result.pendingIntent
        if (result.hasResolution() && pendingIntent != null) {
            return DriveAuthOutcome.NeedsResolution(pendingIntent)
        }
        val token = result.accessToken
        if (token.isNullOrBlank()) {
            return DriveAuthOutcome.Failure(
                rawErrorMessage = "Empty access token returned by Google Play Services",
                frenchExplanation = "Google n'a pas renvoyé de jeton d'accès Drive valide. Vérifiez votre compte Google sur le téléphone et réessayez."
            )
        }
        val account = runCatching { result.toGoogleSignInAccount() }.getOrNull()
        return DriveAuthOutcome.Authorized(
            accessToken = token,
            emailHint = account?.email,
            displayNameHint = account?.displayName
        )
    }

    fun mapThrowableToGoogleError(err: Throwable): Pair<String, String> {
        if (err is DriveHttpException) {
            return err.rawGoogleMessage to err.frenchExplanation
        }
        if (err is ApiException) {
            val statusCode = err.statusCode
            val statusText = CommonStatusCodes.getStatusCodeString(statusCode)
            val raw = "ApiException ($statusCode - $statusText): ${err.statusMessage ?: err.localizedMessage ?: "Erreur Google"}"
            val explanation = when (statusCode) {
                CommonStatusCodes.DEVELOPER_ERROR ->
                    "Identifiant OAuth Android non reconnu par Google. Vérifiez dans Google Cloud Console que le client OAuth de type Android utilise le paquet « $PACKAGE_NAME » et la bonne empreinte SHA-1 de debug.keystore."
                CommonStatusCodes.NETWORK_ERROR ->
                    "Pas de connexion Internet ou réseau instable. Vos données locales restent intactes ; réessayez avec du réseau."
                CommonStatusCodes.SIGN_IN_REQUIRED, 4 ->
                    "Aucun compte Google autorisé ou autorisation expirée. Appuyez sur « Connecter Google Drive »."
                CommonStatusCodes.CANCELED, 16, 12501 ->
                    "La sélection du compte ou l'autorisation Google Drive a été annulée."
                1,
                CommonStatusCodes.SERVICE_DISABLED,
                CommonStatusCodes.SERVICE_VERSION_UPDATE_REQUIRED ->
                    "Les services Google Play sont absents, désactivés ou nécessitent une mise à jour sur ce téléphone."
                CommonStatusCodes.INVALID_ACCOUNT ->
                    "Compte Google invalide ou non disponible sur cet appareil."
                CommonStatusCodes.RESOLUTION_REQUIRED ->
                    "Confirmation utilisateur requise pour accéder à Google Drive."
                CommonStatusCodes.API_NOT_CONNECTED ->
                    "Service d'autorisation Google Play indisponible sur cet appareil."
                CommonStatusCodes.INTERNAL_ERROR ->
                    "Erreur temporaire des services Google. Réessayez dans quelques instants."
                12500 ->
                    "Échec de configuration OAuth (code 12500) : vérifiez l'écran de consentement OAuth, l'ajout de votre adresse e-mail aux utilisateurs tests et le client OAuth Android dans Google Cloud Console."
                12502 ->
                    "Une demande de connexion Google est déjà en cours."
                else ->
                    "Erreur Google Play Services (code $statusCode). Vérifiez votre connexion Internet et la configuration OAuth Android ($PACKAGE_NAME + SHA-1)."
            }
            return raw to explanation
        }
        if (err is IOException) {
            val raw = err.message?.takeIf { it.isNotBlank() } ?: err::class.java.simpleName
            return raw to "Impossible de joindre Google Drive (connexion Internet absente ou instable). Vos données locales sont intactes et la synchronisation réessayera plus tard."
        }
        val raw = err.message?.takeIf { it.isNotBlank() } ?: err::class.java.simpleName
        return raw to "Une erreur s'est produite lors de l'accès à Google Drive."
    }

    fun mapDriveHttpError(httpCode: Int, errorBody: String): DriveHttpException {
        val parsed = runCatching {
            val errObj = JSONObject(errorBody).optJSONObject("error")
            val msg = errObj?.optString("message").orEmpty()
            val reason = errObj?.optJSONArray("errors")
                ?.optJSONObject(0)
                ?.optString("reason")
                .orEmpty()
            msg to reason
        }.getOrDefault("" to "")

        val googleMsg = parsed.first.ifBlank {
            errorBody.trim().take(240).ifBlank { "HTTP $httpCode" }
        }
        val reason = parsed.second
        val rawMessage = "HTTP $httpCode${if (reason.isNotBlank()) " ($reason)" else ""}: $googleMsg"

        val french = when (httpCode) {
            401 -> "Le jeton d'accès Google Drive a expiré ou été révoqué. Reconnectez Google Drive dans les paramètres."
            403 -> when {
                reason.contains("accessNotConfigured", ignoreCase = true) ||
                    googleMsg.contains("has not been used in project", ignoreCase = true) ||
                    googleMsg.contains("disabled", ignoreCase = true) ->
                    "L'API Google Drive n'est pas encore activée dans votre projet Google Cloud Console. Activez « Google Drive API » puis réessayez."
                reason.contains("storageQuotaExceeded", ignoreCase = true) ->
                    "Espace de stockage Google Drive insuffisant sur votre compte."
                reason.contains("insufficientPermissions", ignoreCase = true) ->
                    "Autorisation Drive insuffisante. Déconnectez puis reconnectez Google Drive en cochant l'accès aux fichiers."
                else ->
                    "Accès refusé par Google Drive. Vérifiez que l'API Drive est activée et que votre adresse Google est bien déclarée comme utilisateur test sur l'écran de consentement."
            }
            404 -> "Dossier ou fichier Google Drive introuvable ; il sera recréé à la prochaine synchronisation."
            429 -> "Trop de requêtes envoyées à Google Drive. Une nouvelle tentative automatique aura lieu."
            in 500..599 -> "Les serveurs Google Drive rencontrent une erreur temporaire ($httpCode). L'application réessayera automatiquement."
            else -> "Réponse inattendue de Google Drive (HTTP $httpCode)."
        }

        return DriveHttpException(
            statusCode = httpCode,
            rawGoogleMessage = rawMessage,
            frenchExplanation = french
        )
    }

    private suspend fun <T> com.google.android.gms.tasks.Task<T>.awaitResult(): T =
        suspendCancellableCoroutine { cont ->
            addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result)
            }
            addOnFailureListener { exc ->
                if (cont.isActive) cont.resumeWith(Result.failure(exc))
            }
            addOnCanceledListener {
                if (cont.isActive) {
                    cont.resumeWith(Result.failure(ApiException(com.google.android.gms.common.api.Status(CommonStatusCodes.CANCELED))))
                }
            }
        }
}
