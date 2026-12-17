package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.drive.DriveConnectionStatus
import com.example.data.drive.DriveSyncStatusInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.localPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "scolarid_local_prefs")

/**
 * Gère l'identifiant local de l'établissement, la dernière sauvegarde ZIP manuelle
 * ainsi que l'état de la synchronisation optionnelle Google Drive.
 */
class SessionManager(private val context: Context) {
    private val activeSchoolIdKey = stringPreferencesKey("active_local_school_id")
    private val lastBackupAtKey = longPreferencesKey("last_backup_at")

    // État Google Drive optionnel
    private val driveConnectedKey = booleanPreferencesKey("drive_connected")
    private val driveAccountEmailKey = stringPreferencesKey("drive_account_email")
    private val driveAccountNameKey = stringPreferencesKey("drive_account_name")
    private val driveStatusKey = stringPreferencesKey("drive_status")
    private val driveLastSyncedAtKey = longPreferencesKey("drive_last_synced_at")
    private val driveErrorRawKey = stringPreferencesKey("drive_error_raw")
    private val driveErrorFrenchKey = stringPreferencesKey("drive_error_french")
    private val driveRootFolderIdKey = stringPreferencesKey("drive_root_folder_id")

    val currentSchoolId: Flow<String?> = context.localPrefsDataStore.data.map { prefs ->
        prefs[activeSchoolIdKey]
    }

    val lastBackupAt: Flow<Long> = context.localPrefsDataStore.data.map { prefs ->
        prefs[lastBackupAtKey] ?: 0L
    }

    val driveSyncState: Flow<DriveSyncStatusInfo> = context.localPrefsDataStore.data.map { prefs ->
        mapDrivePrefs(prefs)
    }

    suspend fun getDriveSyncSnapshot(): DriveSyncStatusInfo {
        return mapDrivePrefs(context.localPrefsDataStore.data.first())
    }

    suspend fun setActiveSchoolId(schoolId: String) {
        context.localPrefsDataStore.edit { prefs ->
            prefs[activeSchoolIdKey] = schoolId
        }
    }

    suspend fun setLastBackupAt(timestampMillis: Long) {
        context.localPrefsDataStore.edit { prefs ->
            prefs[lastBackupAtKey] = timestampMillis
        }
    }

    suspend fun setDriveAuthorized(email: String?, displayName: String?) {
        context.localPrefsDataStore.edit { prefs ->
            prefs[driveConnectedKey] = true
            if (!email.isNullOrBlank()) {
                prefs[driveAccountEmailKey] = email
            } else {
                prefs.remove(driveAccountEmailKey)
            }
            if (!displayName.isNullOrBlank()) {
                prefs[driveAccountNameKey] = displayName
            } else {
                prefs.remove(driveAccountNameKey)
            }
            prefs[driveStatusKey] = DriveConnectionStatus.CONNECTED.name
            prefs.remove(driveErrorRawKey)
            prefs.remove(driveErrorFrenchKey)
        }
    }

    suspend fun updateDriveAccountProfile(email: String?, displayName: String?) {
        context.localPrefsDataStore.edit { prefs ->
            if (!email.isNullOrBlank()) prefs[driveAccountEmailKey] = email
            if (!displayName.isNullOrBlank()) prefs[driveAccountNameKey] = displayName
        }
    }

    suspend fun setDriveSyncing() {
        context.localPrefsDataStore.edit { prefs ->
            if (prefs[driveConnectedKey] == true) {
                prefs[driveStatusKey] = DriveConnectionStatus.SYNCING.name
                prefs.remove(driveErrorRawKey)
                prefs.remove(driveErrorFrenchKey)
            }
        }
    }

    suspend fun setDriveSyncSuccess(rootFolderId: String, syncedAtMillis: Long) {
        context.localPrefsDataStore.edit { prefs ->
            prefs[driveConnectedKey] = true
            prefs[driveStatusKey] = DriveConnectionStatus.CONNECTED.name
            prefs[driveRootFolderIdKey] = rootFolderId
            prefs[driveLastSyncedAtKey] = syncedAtMillis
            prefs.remove(driveErrorRawKey)
            prefs.remove(driveErrorFrenchKey)
        }
    }

    suspend fun setDriveError(rawError: String, frenchExplanation: String) {
        context.localPrefsDataStore.edit { prefs ->
            prefs[driveStatusKey] = DriveConnectionStatus.ERROR.name
            prefs[driveErrorRawKey] = rawError
            prefs[driveErrorFrenchKey] = frenchExplanation
        }
    }

    suspend fun clearDriveConnection() {
        context.localPrefsDataStore.edit { prefs ->
            prefs[driveConnectedKey] = false
            prefs[driveStatusKey] = DriveConnectionStatus.DISCONNECTED.name
            prefs.remove(driveAccountEmailKey)
            prefs.remove(driveAccountNameKey)
            prefs.remove(driveErrorRawKey)
            prefs.remove(driveErrorFrenchKey)
            prefs.remove(driveRootFolderIdKey)
            prefs.remove(driveLastSyncedAtKey)
        }
    }

    private fun mapDrivePrefs(prefs: Preferences): DriveSyncStatusInfo {
        val connected = prefs[driveConnectedKey] == true
        val status = DriveConnectionStatus.fromString(prefs[driveStatusKey])
        return DriveSyncStatusInfo(
            isConnected = connected,
            accountEmail = prefs[driveAccountEmailKey],
            accountDisplayName = prefs[driveAccountNameKey],
            status = if (!connected && status == DriveConnectionStatus.SYNCING) {
                DriveConnectionStatus.DISCONNECTED
            } else {
                status
            },
            lastSyncedAt = prefs[driveLastSyncedAtKey] ?: 0L,
            errorRawMessage = prefs[driveErrorRawKey],
            errorFrenchExplanation = prefs[driveErrorFrenchKey],
            rootFolderId = prefs[driveRootFolderIdKey]
        )
    }
}
