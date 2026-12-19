package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.drive.DriveConnectionStatus
import com.example.data.drive.DriveSyncStatusInfo
import com.example.security.KeystoreCryptoHelper
import com.example.security.PersistedTrialState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

data class Card3dPreferences(
    val effectsEnabled: Boolean = true,
    val sensorTiltEnabled: Boolean = true,
    val glossSheenEnabled: Boolean = true,
    val sensitivity: Float = 1.0f
)

data class AppSecurityPreferences(
    val appLockEnabled: Boolean = false,
    val flagSecureEnabled: Boolean = true,
    val hasDriveBackupPassword: Boolean = false
)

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

    // État période d'essai (synchronisé avec le fichier dans noBackupFilesDir)
    private val trialFirstUseAtKey = longPreferencesKey("trial_first_use_at")
    private val trialMaxSeenAtKey = longPreferencesKey("trial_max_seen_at")
    private val trialActivatedKey = booleanPreferencesKey("trial_activated")
    private val trialFailedAttemptsKey = intPreferencesKey("trial_failed_attempts")
    private val trialLockoutLevelKey = intPreferencesKey("trial_lockout_level")
    private val trialLockoutUntilKey = longPreferencesKey("trial_lockout_until")

    // Préférences de sécurité
    private val appLockEnabledKey = booleanPreferencesKey("security_app_lock_enabled")
    private val flagSecureEnabledKey = booleanPreferencesKey("security_flag_secure_enabled")
    private val driveBackupPasswordEncryptedKey = stringPreferencesKey("security_drive_backup_pwd_enc")

    // Préférences des effets 3D
    private val effects3dEnabledKey = booleanPreferencesKey("effects_3d_enabled")
    private val sensorTiltEnabledKey = booleanPreferencesKey("effects_3d_sensor_tilt")
    private val glossSheenEnabledKey = booleanPreferencesKey("effects_3d_gloss_sheen")
    private val effects3dSensitivityKey = floatPreferencesKey("effects_3d_sensitivity")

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

    // --- Période d'essai ---

    suspend fun readTrialState(): PersistedTrialState {
        val prefs = context.localPrefsDataStore.data.first()
        return PersistedTrialState(
            firstUseAtMillis = prefs[trialFirstUseAtKey] ?: 0L,
            maxSeenAtMillis = prefs[trialMaxSeenAtKey] ?: 0L,
            activated = prefs[trialActivatedKey] ?: false,
            failedAttempts = prefs[trialFailedAttemptsKey] ?: 0,
            lockoutLevel = prefs[trialLockoutLevelKey] ?: 0,
            lockoutUntilMillis = prefs[trialLockoutUntilKey] ?: 0L
        )
    }

    suspend fun writeTrialState(state: PersistedTrialState) {
        context.localPrefsDataStore.edit { prefs ->
            prefs[trialFirstUseAtKey] = state.firstUseAtMillis
            prefs[trialMaxSeenAtKey] = state.maxSeenAtMillis
            prefs[trialActivatedKey] = state.activated
            prefs[trialFailedAttemptsKey] = state.failedAttempts
            prefs[trialLockoutLevelKey] = state.lockoutLevel
            prefs[trialLockoutUntilKey] = state.lockoutUntilMillis
        }
    }

    // --- Préférences de sécurité ---

    val securityPreferences: Flow<AppSecurityPreferences> = context.localPrefsDataStore.data.map { prefs ->
        AppSecurityPreferences(
            appLockEnabled = prefs[appLockEnabledKey] ?: false,
            flagSecureEnabled = prefs[flagSecureEnabledKey] ?: true,
            hasDriveBackupPassword = !prefs[driveBackupPasswordEncryptedKey].isNullOrBlank()
        )
    }

    suspend fun getSecurityPreferencesSnapshot(): AppSecurityPreferences {
        val prefs = context.localPrefsDataStore.data.first()
        return AppSecurityPreferences(
            appLockEnabled = prefs[appLockEnabledKey] ?: false,
            flagSecureEnabled = prefs[flagSecureEnabledKey] ?: true,
            hasDriveBackupPassword = !prefs[driveBackupPasswordEncryptedKey].isNullOrBlank()
        )
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.localPrefsDataStore.edit { prefs ->
            prefs[appLockEnabledKey] = enabled
        }
    }

    suspend fun setFlagSecureEnabled(enabled: Boolean) {
        context.localPrefsDataStore.edit { prefs ->
            prefs[flagSecureEnabledKey] = enabled
        }
    }

    suspend fun setDriveBackupPassword(plainPassword: String?) {
        val encrypted = plainPassword?.takeIf { it.isNotEmpty() }?.let { KeystoreCryptoHelper.encrypt(it) }
        context.localPrefsDataStore.edit { prefs ->
            if (!encrypted.isNullOrBlank()) {
                prefs[driveBackupPasswordEncryptedKey] = encrypted
            } else {
                prefs.remove(driveBackupPasswordEncryptedKey)
            }
        }
    }

    suspend fun getDriveBackupPasswordDecrypted(): String? {
        val encrypted = context.localPrefsDataStore.data.first()[driveBackupPasswordEncryptedKey]
        return KeystoreCryptoHelper.decrypt(encrypted)
    }

    // --- Préférences effets 3D ---

    val card3dPreferences: Flow<Card3dPreferences> = context.localPrefsDataStore.data.map { prefs ->
        Card3dPreferences(
            effectsEnabled = prefs[effects3dEnabledKey] ?: true,
            sensorTiltEnabled = prefs[sensorTiltEnabledKey] ?: true,
            glossSheenEnabled = prefs[glossSheenEnabledKey] ?: true,
            sensitivity = (prefs[effects3dSensitivityKey] ?: 1.0f).coerceIn(0.4f, 1.6f)
        )
    }

    suspend fun setEffects3dEnabled(enabled: Boolean) {
        context.localPrefsDataStore.edit { prefs ->
            prefs[effects3dEnabledKey] = enabled
        }
    }

    suspend fun setSensorTiltEnabled(enabled: Boolean) {
        context.localPrefsDataStore.edit { prefs ->
            prefs[sensorTiltEnabledKey] = enabled
        }
    }

    suspend fun setGlossSheenEnabled(enabled: Boolean) {
        context.localPrefsDataStore.edit { prefs ->
            prefs[glossSheenEnabledKey] = enabled
        }
    }

    suspend fun setEffects3dSensitivity(value: Float) {
        context.localPrefsDataStore.edit { prefs ->
            prefs[effects3dSensitivityKey] = value.coerceIn(0.4f, 1.6f)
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
