package io.github.chrsmx8.spotifast

import android.content.Context

/**
 * What the app remembers: the listener's Client ID and the sign-in grant.
 * It lives in the app's private storage, which other apps cannot read.
 */
class Store(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("spotifast", Context.MODE_PRIVATE)

    private fun read(key: String): String = prefs.getString(key, "") ?: ""

    private fun write(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    var clientId: String
        get() = read("client_id")
        set(value) {
            write("client_id", value)
        }

    var accessToken: String
        get() = read("access_token")
        set(value) {
            write("access_token", value)
        }

    var refreshToken: String
        get() = read("refresh_token")
        set(value) {
            write("refresh_token", value)
        }

    /** Set while the browser is open on Spotify's sign-in page. */
    var pendingVerifier: String
        get() = read("pending_verifier")
        set(value) {
            write("pending_verifier", value)
        }

    var pendingState: String
        get() = read("pending_state")
        set(value) {
            write("pending_state", value)
        }

    var scopeVersion: Int
        get() = prefs.getInt("scope_version", 0)
        set(value) {
            prefs.edit().putInt("scope_version", value).apply()
        }

    var expiresAtMs: Long
        get() = prefs.getLong("expires_at", 0L)
        set(value) {
            prefs.edit().putLong("expires_at", value).apply()
        }

    /** Signing out keeps the Client ID, so signing in again is one tap. */
    fun clearTokens() {
        prefs.edit()
            .remove("access_token")
            .remove("refresh_token")
            .remove("expires_at")
            .apply()
    }
}
