package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "asim_secret_session_prefs")

class SessionPreferences(private val context: Context) {
    private val activeUserIdKey = stringPreferencesKey("active_user_id")
    private val activeSessionIdKey = stringPreferencesKey("active_session_id")
    private val vaultUnlockedUntilKey = longPreferencesKey("vault_unlocked_until_ms")

    val activeUserId: Flow<String?> = context.dataStore.data.map { it[activeUserIdKey] }
    val activeSessionId: Flow<String?> = context.dataStore.data.map { it[activeSessionIdKey] }
    val vaultUnlockedUntilMs: Flow<Long> = context.dataStore.data.map { it[vaultUnlockedUntilKey] ?: 0L }

    suspend fun saveSession(userId: String, sessionId: String) {
        context.dataStore.edit { prefs ->
            prefs[activeUserIdKey] = userId
            prefs[activeSessionIdKey] = sessionId
        }
    }

    suspend fun setVaultUnlockedUntil(timestampMs: Long) {
        context.dataStore.edit { prefs ->
            prefs[vaultUnlockedUntilKey] = timestampMs
        }
    }

    suspend fun clearSession() {
        context.dataStore.edit { prefs ->
            prefs.remove(activeUserIdKey)
            prefs.remove(activeSessionIdKey)
            prefs[vaultUnlockedUntilKey] = 0L
        }
    }
}
