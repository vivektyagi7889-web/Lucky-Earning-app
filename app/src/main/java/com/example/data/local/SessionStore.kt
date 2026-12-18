package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.i18n.AppLanguage
import com.example.data.model.AuthSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.luckyDataStore by preferencesDataStore(name = "lucky_earning_prefs")

class SessionStore(private val context: Context) {

    private object Keys {
        val ACCESS_TOKEN = stringPreferencesKey("access_token")
        val REFRESH_TOKEN = stringPreferencesKey("refresh_token")
        val EXPIRES_AT = longPreferencesKey("expires_at")
        val USER_ID = stringPreferencesKey("user_id")
        val EMAIL = stringPreferencesKey("email")
        val LANGUAGE = stringPreferencesKey("language")
    }

    val sessionFlow: Flow<AuthSession?> = context.luckyDataStore.data.map { prefs ->
        val token = prefs[Keys.ACCESS_TOKEN]
        val refresh = prefs[Keys.REFRESH_TOKEN]
        val uid = prefs[Keys.USER_ID]
        if (token.isNullOrBlank() || refresh.isNullOrBlank() || uid.isNullOrBlank()) {
            null
        } else {
            AuthSession(
                accessToken = token,
                refreshToken = refresh,
                expiresAtEpochSec = prefs[Keys.EXPIRES_AT] ?: 0L,
                userId = uid,
                email = prefs[Keys.EMAIL] ?: ""
            )
        }
    }

    val languageFlow: Flow<AppLanguage> = context.luckyDataStore.data.map { prefs ->
        if (prefs[Keys.LANGUAGE] == AppLanguage.HI.code) AppLanguage.HI else AppLanguage.EN
    }

    suspend fun saveSession(session: AuthSession) {
        context.luckyDataStore.edit { prefs ->
            prefs[Keys.ACCESS_TOKEN] = session.accessToken
            prefs[Keys.REFRESH_TOKEN] = session.refreshToken
            prefs[Keys.EXPIRES_AT] = session.expiresAtEpochSec
            prefs[Keys.USER_ID] = session.userId
            prefs[Keys.EMAIL] = session.email
        }
    }

    suspend fun clearSession() {
        context.luckyDataStore.edit { prefs ->
            prefs.remove(Keys.ACCESS_TOKEN)
            prefs.remove(Keys.REFRESH_TOKEN)
            prefs.remove(Keys.EXPIRES_AT)
            prefs.remove(Keys.USER_ID)
            prefs.remove(Keys.EMAIL)
        }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.luckyDataStore.edit { prefs ->
            prefs[Keys.LANGUAGE] = language.code
        }
    }
}
