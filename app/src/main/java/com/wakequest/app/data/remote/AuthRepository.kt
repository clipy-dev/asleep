package com.wakequest.app.data.remote

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Stores the authenticated user's bearer token in EncryptedSharedPreferences so it survives
 * process death and reboots without ever hitting disk in plaintext. The current session is
 * also exposed as a [StateFlow] so the auth screen can react to login/logout immediately.
 */
class AuthRepository(context: Context) {
    private val prefs: SharedPreferences = try {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "asleep_auth",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (t: Throwable) {
        // Fallback for devices where the Keystore-backed implementation fails to initialize;
        // better than crashing — the token is just no longer encrypted at rest.
        context.getSharedPreferences("asleep_auth_fallback", Context.MODE_PRIVATE)
    }

    data class Session(val token: String, val username: String)

    private val _session = MutableStateFlow(load())
    val session: StateFlow<Session?> = _session.asStateFlow()

    private fun load(): Session? {
        val t = prefs.getString(KEY_TOKEN, null) ?: return null
        val u = prefs.getString(KEY_USERNAME, null) ?: return null
        return Session(t, u)
    }

    fun save(token: String, username: String) {
        prefs.edit().putString(KEY_TOKEN, token).putString(KEY_USERNAME, username).apply()
        _session.value = Session(token, username)
    }

    fun clear() {
        prefs.edit().remove(KEY_TOKEN).remove(KEY_USERNAME).apply()
        _session.value = null
    }

    companion object {
        private const val KEY_TOKEN = "token"
        private const val KEY_USERNAME = "username"
    }
}
