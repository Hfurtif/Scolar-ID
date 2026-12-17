package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.localPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "scolarid_local_prefs")

/**
 * Gère l'identifiant local de l'établissement et la date de dernière sauvegarde ZIP manuelle.
 */
class SessionManager(private val context: Context) {
    private val activeSchoolIdKey = stringPreferencesKey("active_local_school_id")
    private val lastBackupAtKey = longPreferencesKey("last_backup_at")

    val currentSchoolId: Flow<String?> = context.localPrefsDataStore.data.map { prefs ->
        prefs[activeSchoolIdKey]
    }

    val lastBackupAt: Flow<Long> = context.localPrefsDataStore.data.map { prefs ->
        prefs[lastBackupAtKey] ?: 0L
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
}
