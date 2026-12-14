package io.github.chrsmx8.spotifast

import android.net.Uri
import android.util.Base64
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Spotify's authorization code flow with PKCE, the same sign-in the desktop
 * app uses: the listener registers their own Spotify app, pastes its Client
 * ID, and Spotify's page hands a code back to [REDIRECT_URI]. No client
 * secret and no password ever reach this app.
 */
object Auth {
    const val REDIRECT_URI = "spotifast://login"

    /** Raise this when SCOPES changes: older sign-ins lack the new scopes and must sign in again. */
    const val SCOPE_VERSION = 2

    // Only what browsing and remote control need.
    private val SCOPES = listOf(
        "playlist-read-private",
        "playlist-read-collaborative",
        "user-library-read",
        "user-library-modify",
        "user-follow-read",
        "user-read-recently-played",
        "playlist-modify-private",
        "playlist-modify-public",
        "user-read-private",
        "user-read-playback-state",
        "user-modify-playback-state",
    )

    private fun base64Url(bytes: ByteArray): String =
        Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)

    private fun randomToken(byteCount: Int): String {
        val bytes = ByteArray(byteCount)
        SecureRandom().nextBytes(bytes)
        return base64Url(bytes)
    }

    fun newVerifier(): String = randomToken(64)

    fun newState(): String = randomToken(16)

    fun challenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(verifier.toByteArray(Charsets.US_ASCII))
        return base64Url(digest)
    }

    fun authorizeUri(clientId: String, challenge: String, state: String): Uri =
        Uri.parse("https://accounts.spotify.com/authorize").buildUpon()
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("state", state)
            .appendQueryParameter("scope", SCOPES.joinToString(" "))
            .build()

    fun form(vararg pairs: Pair<String, String>): String =
        pairs.joinToString("&") { (name, value) ->
            URLEncoder.encode(name, "UTF-8") + "=" + URLEncoder.encode(value, "UTF-8")
        }
}
