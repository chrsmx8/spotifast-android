package io.github.chrsmx8.spotifast

import java.net.HttpURLConnection
import java.net.URL

/** Spotify answered with an error. [message] is Spotify's own wording when it gave one. */
class ApiException(
    val status: Int,
    message: String,
    val retryAfterSec: Int? = null,
) : Exception(message)

/** The refresh token is gone or was refused: the listener has to sign in again. */
class SignedOutException : Exception("Please sign in again.")

class HttpResult(val status: Int, val body: String, val retryAfterSec: Int?)

object Http {
    fun send(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        body: ByteArray? = null,
        contentType: String? = null,
    ): HttpResult {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("Accept", "application/json")
            for ((name, value) in headers) {
                conn.setRequestProperty(name, value)
            }
            if (method != "GET") {
                // Spotify answers 411 to a PUT or POST without a Content-Length,
                // so an empty body is still written, with its length of zero.
                val payload = body ?: ByteArray(0)
                conn.doOutput = true
                if (contentType != null) {
                    conn.setRequestProperty("Content-Type", contentType)
                }
                conn.setFixedLengthStreamingMode(payload.size)
                conn.outputStream.use { it.write(payload) }
            }
            val status = conn.responseCode
            val stream = if (status in 200..399) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            val retryAfter = conn.getHeaderField("Retry-After")?.trim()?.toIntOrNull()
            return HttpResult(status, text, retryAfter)
        } finally {
            conn.disconnect()
        }
    }
}
