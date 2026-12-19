package com.example.data.drive

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.backup.LocalBackupManager
import com.example.data.local.ScolarIdDao
import com.example.data.local.SessionManager
import com.example.domain.card.CardExportManager
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException
import com.example.security.TempFileCleaner
import java.text.Normalizer
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

sealed class SyncExecutionResult {
    data object Success : SyncExecutionResult()
    data object Skipped : SyncExecutionResult()
    data class RetryableFailure(val rawMessage: String, val frenchExplanation: String) : SyncExecutionResult()
    data class PermanentFailure(val rawMessage: String, val frenchExplanation: String) : SyncExecutionResult()
}

/**
 * Orchestre la synchronisation optionnelle vers Google Drive :
 * - Crée « Cartes scolaires – NomEcole » avec sous-dossiers Sauvegarde, Cartes, Enseignants
 * - Envoie la sauvegarde ZIP (écrasée), les PDF de cartes par classe et les cartes pro enseignants
 * - Regroupe les modifications locales via WorkManager (ExistingWorkPolicy.REPLACE + délai 8 s)
 */
class DriveSyncCoordinator(
    private val context: Context,
    private val dao: ScolarIdDao,
    private val sessionManager: SessionManager,
    private val localBackupManager: LocalBackupManager,
    private val cardExportManager: CardExportManager,
    private val driveClient: GoogleDriveClient = GoogleDriveClient()
) {
    companion object {
        const val UNIQUE_AUTO_SYNC_WORK = "scolarid_drive_auto_sync"
        private const val AUTO_SYNC_DEBOUNCE_SECONDS = 8L
    }

    private val syncMutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val driveSyncState: Flow<DriveSyncStatusInfo> = sessionManager.driveSyncState

    /**
     * Planifie un envoi en arrière-plan regroupé (délai de 8 s, réseau requis)
     * uniquement si l'utilisateur a activé Google Drive.
     */
    fun scheduleAutoSyncDebounced() {
        scope.launch {
            val snapshot = sessionManager.getDriveSyncSnapshot()
            if (!snapshot.isConnected) return@launch
            enqueueWork(delaySeconds = AUTO_SYNC_DEBOUNCE_SECONDS)
        }
    }

    fun enqueueBackgroundRetryIfConnected() {
        scope.launch {
            val snapshot = sessionManager.getDriveSyncSnapshot()
            if (!snapshot.isConnected) return@launch
            enqueueWork(delaySeconds = 0L)
        }
    }

    private fun enqueueWork(delaySeconds: Long) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<DriveSyncWorker>()
            .setConstraints(constraints)
            .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_AUTO_SYNC_WORK,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    suspend fun onAuthorizationGranted(
        authorized: DriveAuthOutcome.Authorized
    ): SyncExecutionResult {
        val accountInfo = driveClient.fetchAccountInfo(authorized.accessToken).getOrNull()
        val email = accountInfo?.email ?: authorized.emailHint
        val displayName = accountInfo?.displayName ?: authorized.displayNameHint
        sessionManager.setDriveAuthorized(email = email, displayName = displayName)
        return performSyncNow(preobtainedAccessToken = authorized.accessToken)
    }

    suspend fun recordAuthFailure(rawError: String, frenchExplanation: String) {
        sessionManager.setDriveError(rawError, frenchExplanation)
    }

    suspend fun disconnectDrive() {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_AUTO_SYNC_WORK)
        DriveAuthHelper.revokeAccessBestEffort(context)
        sessionManager.clearDriveConnection()
    }

    suspend fun syncNowFromUser(): SyncExecutionResult {
        val snapshot = sessionManager.getDriveSyncSnapshot()
        if (!snapshot.isConnected) {
            return SyncExecutionResult.Skipped
        }
        val result = performSyncNow()
        if (result is SyncExecutionResult.RetryableFailure) {
            enqueueWork(delaySeconds = 0L)
        }
        return result
    }

    suspend fun performSyncNow(preobtainedAccessToken: String? = null): SyncExecutionResult =
        syncMutex.withLock {
            val snapshot = sessionManager.getDriveSyncSnapshot()
            if (!snapshot.isConnected) {
                return@withLock SyncExecutionResult.Skipped
            }

            val schoolId = sessionManager.currentSchoolId.firstOrNull()
                ?: dao.getAnySchoolProfile()?.schoolId
                ?: return@withLock SyncExecutionResult.Skipped

            val profile = dao.getSchoolProfile(schoolId)
                ?: return@withLock SyncExecutionResult.Skipped

            if (!profile.isSetupComplete && profile.name.isBlank()) {
                return@withLock SyncExecutionResult.Skipped
            }

            sessionManager.setDriveSyncing()

            val tempFilesToDelete = mutableListOf<File>()
            try {
                val accessToken = preobtainedAccessToken ?: when (val tokenRes = DriveAuthHelper.getSilentAccessToken(context)) {
                    is DriveAuthOutcome.Authorized -> {
                        if (snapshot.accountEmail.isNullOrBlank() && !tokenRes.emailHint.isNullOrBlank()) {
                            sessionManager.updateDriveAccountProfile(tokenRes.emailHint, tokenRes.displayNameHint)
                        }
                        tokenRes.accessToken
                    }
                    is DriveAuthOutcome.NeedsResolution -> {
                        val raw = "Authorization resolution required"
                        val fr = "L'autorisation Google Drive doit être confirmée à nouveau dans les Paramètres."
                        sessionManager.setDriveError(raw, fr)
                        return@withLock SyncExecutionResult.PermanentFailure(raw, fr)
                    }
                    is DriveAuthOutcome.Failure -> {
                        sessionManager.setDriveError(tokenRes.rawErrorMessage, tokenRes.frenchExplanation)
                        val isNetwork = tokenRes.rawErrorMessage.contains("NETWORK_ERROR", ignoreCase = true)
                        return@withLock if (isNetwork) {
                            SyncExecutionResult.RetryableFailure(tokenRes.rawErrorMessage, tokenRes.frenchExplanation)
                        } else {
                            SyncExecutionResult.PermanentFailure(tokenRes.rawErrorMessage, tokenRes.frenchExplanation)
                        }
                    }
                    DriveAuthOutcome.Cancelled -> {
                        val raw = "Authorization cancelled"
                        val fr = "Autorisation annulée."
                        sessionManager.setDriveError(raw, fr)
                        return@withLock SyncExecutionResult.PermanentFailure(raw, fr)
                    }
                }

                // Compléter l'e-mail / nom du compte connecté si absent
                if (snapshot.accountEmail.isNullOrBlank()) {
                    driveClient.fetchAccountInfo(accessToken).onSuccess { info ->
                        sessionManager.updateDriveAccountProfile(info.email, info.displayName)
                    }
                }

                val classrooms = dao.getClassrooms(schoolId)
                val students = dao.getStudentsBySchool(schoolId)
                val teachers = dao.getTeachersBySchool(schoolId)

                val folders = driveClient.ensureSchoolFolderHierarchy(
                    accessToken = accessToken,
                    schoolId = schoolId,
                    schoolName = profile.name,
                    cachedRootFolderId = snapshot.rootFolderId
                ).getOrThrow()

                // 1. Dossier « Sauvegarde » : ZIP complet (données + logo + signature + photos), écrasé à chaque mise à jour
                val safeSchool = sanitizeFileSegment(profile.name).ifBlank { "Ecole" }
                val zipFileName = "ScolarID_Sauvegarde_${safeSchool}.zip"
                val tempZip = File(context.cacheDir, "drive_sync_${UUID.randomUUID()}.zip")
                tempFilesToDelete.add(tempZip)
                val backupPassword = sessionManager.getDriveBackupPasswordDecrypted()

                localBackupManager.exportBackupToFile(
                    targetFile = tempZip,
                    profile = profile,
                    classrooms = classrooms,
                    students = students,
                    teachers = teachers,
                    password = backupPassword
                ).getOrThrow()

                val existingBackupFiles = driveClient.listChildren(accessToken, folders.backupFolderId).getOrThrow()
                val existingBackup = existingBackupFiles.firstOrNull {
                    it.appProperties["scolaridRole"] == "backup_zip"
                } ?: existingBackupFiles.firstOrNull {
                    it.name.endsWith(".zip", ignoreCase = true)
                }

                driveClient.upsertStreamingFile(
                    accessToken = accessToken,
                    parentFolderId = folders.backupFolderId,
                    existingFileId = existingBackup?.id,
                    fileName = zipFileName,
                    mimeType = "application/zip",
                    localFile = tempZip,
                    appProperties = mapOf("scolaridRole" to "backup_zip")
                ).getOrThrow()

                // 2. Dossier « Cartes » : PDF par classe (écrasé par classe, obsolètes envoyés à la corbeille)
                val existingCardFiles = driveClient.listChildren(accessToken, folders.cardsFolderId).getOrThrow()
                val existingCardsByClassId = existingCardFiles
                    .mapNotNull { file ->
                        val cid = file.appProperties["classroomId"]
                        if (!cid.isNullOrBlank()) cid to file else null
                    }
                    .toMap()

                val activeNonEmptyClassIds = mutableSetOf<String>()
                val studentsByClass = students.groupBy { it.classroomId }

                for (classroom in classrooms) {
                    val classStudents = studentsByClass[classroom.id].orEmpty()
                    if (classStudents.isEmpty()) continue
                    activeNonEmptyClassIds.add(classroom.id)

                    val pdfFile = cardExportManager.generateClassroomPdf(
                        school = profile,
                        classroomName = classroom.name,
                        students = classStudents
                    )
                    tempFilesToDelete.add(pdfFile)

                    val safeClass = sanitizeFileSegment(classroom.name).ifBlank { "classe" }
                    val existingFile = existingCardsByClassId[classroom.id]
                    driveClient.upsertStreamingFile(
                        accessToken = accessToken,
                        parentFolderId = folders.cardsFolderId,
                        existingFileId = existingFile?.id,
                        fileName = "cartes_${safeClass}.pdf",
                        mimeType = "application/pdf",
                        localFile = pdfFile,
                        appProperties = mapOf(
                            "scolaridRole" to "class_cards_pdf",
                            "classroomId" to classroom.id
                        )
                    ).getOrThrow()
                }

                existingCardFiles
                    .filter { it.appProperties["scolaridRole"] == "class_cards_pdf" }
                    .forEach { file ->
                        val cid = file.appProperties["classroomId"]
                        if (cid.isNullOrBlank() || !activeNonEmptyClassIds.contains(cid)) {
                            driveClient.trashFile(accessToken, file.id)
                        }
                    }

                // 3. Dossier « Enseignants » : cartes professionnelles PDF
                val existingTeacherFiles = driveClient.listChildren(accessToken, folders.teachersFolderId).getOrThrow()
                val existingTeachersPdf = existingTeacherFiles.firstOrNull {
                    it.appProperties["scolaridRole"] == "teachers_cards_pdf"
                }

                if (teachers.isNotEmpty()) {
                    val teachersPdf = cardExportManager.generateAllTeachersPdf(profile, teachers)
                    tempFilesToDelete.add(teachersPdf)

                    driveClient.upsertStreamingFile(
                        accessToken = accessToken,
                        parentFolderId = folders.teachersFolderId,
                        existingFileId = existingTeachersPdf?.id,
                        fileName = "cartes_professionnelles_enseignants.pdf",
                        mimeType = "application/pdf",
                        localFile = teachersPdf,
                        appProperties = mapOf("scolaridRole" to "teachers_cards_pdf")
                    ).getOrThrow()
                } else if (existingTeachersPdf != null) {
                    driveClient.trashFile(accessToken, existingTeachersPdf.id)
                }

                val syncedAt = System.currentTimeMillis()
                sessionManager.setDriveSyncSuccess(
                    rootFolderId = folders.rootFolderId,
                    syncedAtMillis = syncedAt
                )
                SyncExecutionResult.Success
            } catch (err: Exception) {
                val (raw, fr) = DriveAuthHelper.mapThrowableToGoogleError(err)
                sessionManager.setDriveError(raw, fr)

                val isRetryable = when (err) {
                    is DriveHttpException -> err.statusCode == 429 || err.statusCode >= 500
                    is IOException -> true
                    is ApiException -> err.statusCode == CommonStatusCodes.NETWORK_ERROR ||
                        err.statusCode == CommonStatusCodes.INTERNAL_ERROR ||
                        err.statusCode == CommonStatusCodes.TIMEOUT
                    else -> false
                }
                if (isRetryable) {
                    SyncExecutionResult.RetryableFailure(raw, fr)
                } else {
                    SyncExecutionResult.PermanentFailure(raw, fr)
                }
            } finally {
                tempFilesToDelete.forEach { file ->
                    TempFileCleaner.deleteQuietly(file)
                }
            }
        }

    private fun sanitizeFileSegment(raw: String): String {
        val normalized = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return normalized
            .replace(Regex("[^a-zA-Z0-9_-]+"), "_")
            .trim('_')
            .take(40)
    }
}
