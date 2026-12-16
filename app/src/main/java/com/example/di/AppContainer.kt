package com.example.di

import android.content.Context
import com.example.data.local.MediaStorageManager
import com.example.data.local.ScolarIdDatabase
import com.example.data.local.SessionManager
import com.example.data.remote.DriveSyncManager
import com.example.data.remote.GoogleAuthAndDriveHelper
import com.example.data.remote.GoogleDriveClient
import com.example.data.repository.SchoolRepository
import com.example.domain.card.CardBitmapRenderer
import com.example.domain.card.CardExportManager
import com.example.domain.importer.StudentImportParser

/**
 * Conteneur léger d'injection de dépendances partagé dans toute l'application.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val database = ScolarIdDatabase.getInstance(appContext)
    private val sessionManager = SessionManager(appContext)
    val mediaStorage = MediaStorageManager(appContext)

    val googleAuthHelper = GoogleAuthAndDriveHelper(appContext)
    private val googleDriveClient = GoogleDriveClient()

    val driveSyncManager = DriveSyncManager(
        appContext = appContext,
        dao = database.scolarIdDao(),
        sessionManager = sessionManager,
        mediaStorage = mediaStorage,
        authHelper = googleAuthHelper,
        driveClient = googleDriveClient
    )

    val repository = SchoolRepository(
        dao = database.scolarIdDao(),
        sessionManager = sessionManager,
        mediaStorage = mediaStorage,
        driveSyncManager = driveSyncManager
    )

    val cardRenderer = CardBitmapRenderer(appContext)
    val cardExportManager = CardExportManager(appContext, cardRenderer)
    val studentImportParser = StudentImportParser(appContext)
}
