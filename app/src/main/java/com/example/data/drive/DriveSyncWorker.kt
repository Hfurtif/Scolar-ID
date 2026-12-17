package com.example.data.drive

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.di.AppContainer

/**
 * Worker WorkManager exécutant la synchronisation optionnelle vers Google Drive
 * uniquement lorsqu'une connexion réseau est disponible.
 */
class DriveSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val container = AppContainer.getInstance(applicationContext)
        return when (container.driveSyncCoordinator.performSyncNow()) {
            SyncExecutionResult.Success,
            SyncExecutionResult.Skipped -> Result.success()
            is SyncExecutionResult.RetryableFailure -> Result.retry()
            is SyncExecutionResult.PermanentFailure -> Result.failure()
        }
    }
}
