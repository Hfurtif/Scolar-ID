package com.example.di

import android.content.Context
import com.example.data.backup.LocalBackupManager
import com.example.data.drive.DriveSyncCoordinator
import com.example.data.local.MediaStorageManager
import com.example.data.local.ScolarIdDatabase
import com.example.data.local.SessionManager
import com.example.data.repository.SchoolRepository
import com.example.domain.card.CardBitmapRenderer
import com.example.domain.card.CardExportManager
import com.example.domain.importer.StudentImportParser
import com.example.security.TrialManager

/**
 * Conteneur léger d'injection de dépendances partagé dans toute l'application
 * (y compris par DriveSyncWorker en arrière-plan).
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val database = ScolarIdDatabase.getInstance(appContext)
    val sessionManager = SessionManager(appContext)
    val trialManager = TrialManager(appContext, sessionManager)
    val mediaStorage = MediaStorageManager(appContext)
    private val localBackupManager = LocalBackupManager(appContext)

    val cardRenderer = CardBitmapRenderer(appContext)
    val cardExportManager = CardExportManager(appContext, cardRenderer)
    val studentImportParser = StudentImportParser(appContext)

    val driveSyncCoordinator = DriveSyncCoordinator(
        context = appContext,
        dao = database.scolarIdDao(),
        sessionManager = sessionManager,
        localBackupManager = localBackupManager,
        cardExportManager = cardExportManager
    )

    val repository = SchoolRepository(
        dao = database.scolarIdDao(),
        sessionManager = sessionManager,
        mediaStorage = mediaStorage,
        localBackupManager = localBackupManager,
        onLocalDataMutated = { driveSyncCoordinator.scheduleAutoSyncDebounced() }
    )

    companion object {
        @Volatile
        private var INSTANCE: AppContainer? = null

        fun getInstance(context: Context): AppContainer {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AppContainer(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
