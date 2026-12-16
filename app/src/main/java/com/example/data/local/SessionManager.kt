package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.GoogleUserSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.sessionDataStore: DataStore<Preferences> by preferencesDataStore(name = "scolarid_google_session")

/**
 * Gère la session Google actuellement connectée dans DataStore.
 */
class SessionManager(private val context: Context) {
    private val activeSchoolIdKey = stringPreferencesKey("active_google_school_id")
    private val activeEmailKey = stringPreferencesKey("active_google_email")
    private val activeNameKey = stringPreferencesKey("active_google_display_name")

    val currentSession: Flow<GoogleUserSession?> = context.sessionDataStore.data.map { prefs ->
        val schoolId = prefs[activeSchoolIdKey] ?: return@map null
        val email = prefs[activeEmailKey].orEmpty()
        val displayName = prefs[activeNameKey].orEmpty()
        GoogleUserSession(schoolId = schoolId, email = email, displayName = displayName)
    }

    val currentSchoolId: Flow<String?> = currentSession.map { it?.schoolId }

    suspend fun setSession(session: GoogleUserSession) {
        context.sessionDataStore.edit { prefs ->
            prefs[activeSchoolIdKey] = session.schoolId
            prefs[activeEmailKey] = session.email
            prefs[activeNameKey] = session.displayName
        }
    }

    suspend fun clearSession() {
        context.sessionDataStore.edit { prefs ->
            prefs.remove(activeSchoolIdKey)
            prefs.remove(activeEmailKey)
            prefs.remove(activeNameKey)
        }
    }
}
