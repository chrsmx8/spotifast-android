package io.github.chrsmx8.spotifast

import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Spotify's Web API, with the same paths the desktop app uses
 * (`/playlists/{id}/items`, `/me/player/...`). Every call runs off the main
 * thread and renews the access token when it is about to expire.
 */
class SpotifyApi(private val store: Store) {
    private val refreshLock = Mutex()

    // ---- sign-in -----------------------------------------------------------

    suspend fun exchangeCode(code: String, verifier: String) = withContext(Dispatchers.IO) {
        val form = Auth.form(
            "grant_type" to "authorization_code",
            "code" to code,
            "redirect_uri" to Auth.REDIRECT_URI,
            "client_id" to store.clientId,
            "code_verifier" to verifier,
        )
        saveToken(tokenRequest(form))
    }

    private fun tokenRequest(form: String): JSONObject {
        val res = Http.send(
            method = "POST",
            url = "https://accounts.spotify.com/api/token",
            body = form.toByteArray(Charsets.UTF_8),
            contentType = "application/x-www-form-urlencoded",
        )
        if (res.status !in 200..299) {
            throw ApiException(res.status, tokenError(res.body, res.status), res.retryAfterSec)
        }
        return JSONObject(res.body)
    }

    private fun tokenError(body: String, status: Int): String =
        try {
            val o = JSONObject(body)
            o.str("error_description") ?: o.str("error") ?: "Sign-in failed ($status)"
        } catch (e: Exception) {
            "Sign-in failed ($status)"
        }

    private fun saveToken(o: JSONObject) {
        store.accessToken = o.getString("access_token")
        o.str("refresh_token")?.let { store.refreshToken = it }
        store.expiresAtMs = System.currentTimeMillis() + o.optLong("expires_in", 3600L) * 1000L
    }

    private suspend fun token(forceRefresh: Boolean = false): String = refreshLock.withLock {
        val current = store.accessToken
        val fresh = System.currentTimeMillis() < store.expiresAtMs - 60_000L
        if (!forceRefresh && current.isNotEmpty() && fresh) {
            return current
        }
        val refresh = store.refreshToken
        if (refresh.isEmpty()) throw SignedOutException()
        withContext(Dispatchers.IO) {
            try {
                saveToken(
                    tokenRequest(
                        Auth.form(
                            "grant_type" to "refresh_token",
                            "refresh_token" to refresh,
                            "client_id" to store.clientId,
                        ),
                    ),
                )
            } catch (e: ApiException) {
                if (e.status == 400 || e.status == 401) {
                    store.clearTokens()
                    throw SignedOutException()
                }
                throw e
            }
        }
        store.accessToken
    }

    // ---- requests ----------------------------------------------------------

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun buildUrl(path: String, query: List<Pair<String, String>>): String {
        val base = "https://api.spotify.com/v1$path"
        if (query.isEmpty()) return base
        return base + "?" + query.joinToString("&") { (k, v) -> enc(k) + "=" + enc(v) }
    }

    private fun apiError(body: String, status: Int): String {
        val fallback = "Spotify answered $status."
        return try {
            val error = JSONObject(body).opt("error")
            val message = when (error) {
                is JSONObject -> error.str("message")
                is String -> error
                else -> null
            }
            if (message.isNullOrBlank()) fallback else message
        } catch (e: Exception) {
            fallback
        }
    }

    private fun send(method: String, url: String, token: String, json: JSONObject?): HttpResult =
        Http.send(
            method = method,
            url = url,
            headers = mapOf("Authorization" to "Bearer $token"),
            body = json?.toString()?.toByteArray(Charsets.UTF_8),
            contentType = if (json != null) "application/json" else null,
        )

    private suspend fun call(
        method: String,
        path: String,
        query: List<Pair<String, String>> = emptyList(),
        json: JSONObject? = null,
    ): HttpResult = withContext(Dispatchers.IO) {
        val url = buildUrl(path, query)
        var res = send(method, url, token(), json)
        if (res.status == 401) {
            res = send(method, url, token(forceRefresh = true), json)
        }
        if (res.status !in 200..299) {
            throw ApiException(res.status, apiError(res.body, res.status), res.retryAfterSec)
        }
        res
    }

    private suspend fun getJson(path: String, query: List<Pair<String, String>> = emptyList()): JSONObject =
        JSONObject(call("GET", path, query).body)

    private fun <T> page(o: JSONObject, parse: (JSONObject) -> T?): Page<T> {
        val items = o.arr("items")
        val parsed = items?.objects().orEmpty().mapNotNull(parse)
        return Page(parsed, o.optInt("total", parsed.size), items?.length() ?: 0)
    }

    // ---- library -----------------------------------------------------------

    suspend fun playlists(offset: Int): Page<Playlist> =
        page(getJson("/me/playlists", listOf("limit" to "50", "offset" to offset.toString()))) {
            parsePlaylist(it)
        }

    suspend fun playlistItems(id: String, offset: Int): Page<Track> =
        page(
            getJson(
                "/playlists/$id/items",
                listOf(
                    "limit" to "50",
                    "offset" to offset.toString(),
                    "additional_types" to "track,episode",
                ),
            ),
        ) { entry ->
            // A playlist entry names its song `item` now and `track` before.
            val song = entry.obj("item") ?: entry.obj("track")
            song?.let { parseTrack(it) }
        }

    suspend fun albumTracks(id: String, offset: Int, albumName: String, imageUrl: String?): Page<Track> =
        page(getJson("/albums/$id/tracks", listOf("limit" to "50", "offset" to offset.toString()))) {
            parseTrack(it, albumName, imageUrl)
        }

    suspend fun likedTracks(offset: Int): Page<Track> =
        page(getJson("/me/tracks", listOf("limit" to "50", "offset" to offset.toString()))) { entry ->
            entry.obj("track")?.let { parseTrack(it) }
        }

    suspend fun search(query: String): SearchResults {
        // A personal Spotify app gets at most ten results of each kind.
        val o = getJson(
            "/search",
            listOf("q" to query, "type" to "track,album,playlist,artist", "limit" to "10"),
        )
        return SearchResults(
            tracks = o.obj("tracks")?.arr("items")?.objects().orEmpty().mapNotNull { parseTrack(it) },
            albums = o.obj("albums")?.arr("items")?.objects().orEmpty().mapNotNull { parseAlbum(it) },
            playlists = o.obj("playlists")?.arr("items")?.objects().orEmpty().mapNotNull { parsePlaylist(it) },
            artists = o.obj("artists")?.arr("items")?.objects().orEmpty().mapNotNull { parseArtist(it) },
        )
    }

    // ---- playback ----------------------------------------------------------

    suspend fun devices(): List<Device> =
        getJson("/me/player/devices").arr("devices")?.objects().orEmpty().map { parseDevice(it) }

    /** Null when no device is playing or paused with a session. */
    suspend fun player(): Player? {
        val res = call("GET", "/me/player", listOf("additional_types" to "track,episode"))
        if (res.status == 204 || res.body.isBlank()) return null
        return parsePlayer(JSONObject(res.body), System.currentTimeMillis())
    }

    private fun deviceQuery(deviceId: String?): List<Pair<String, String>> =
        if (deviceId == null) emptyList() else listOf("device_id" to deviceId)

    /** With nothing to start, this resumes what the device was playing. */
    suspend fun play(deviceId: String?, contextUri: String?, uris: List<String>?, offsetUri: String?) {
        val body = JSONObject()
        if (contextUri != null) body.put("context_uri", contextUri)
        if (uris != null) body.put("uris", JSONArray(uris))
        if (contextUri != null && offsetUri != null) {
            body.put("offset", JSONObject().put("uri", offsetUri))
        }
        call("PUT", "/me/player/play", deviceQuery(deviceId), if (body.length() == 0) null else body)
    }

    suspend fun pause(deviceId: String?) {
        call("PUT", "/me/player/pause", deviceQuery(deviceId))
    }

    suspend fun next(deviceId: String?) {
        call("POST", "/me/player/next", deviceQuery(deviceId))
    }

    suspend fun previous(deviceId: String?) {
        call("POST", "/me/player/previous", deviceQuery(deviceId))
    }

    suspend fun seek(positionMs: Long, deviceId: String?) {
        call("PUT", "/me/player/seek", deviceQuery(deviceId) + ("position_ms" to positionMs.toString()))
    }

    suspend fun shuffle(on: Boolean, deviceId: String?) {
        call("PUT", "/me/player/shuffle", deviceQuery(deviceId) + ("state" to on.toString()))
    }

    suspend fun transfer(deviceId: String) {
        val body = JSONObject()
            .put("device_ids", JSONArray(listOf(deviceId)))
            .put("play", true)
        call("PUT", "/me/player", json = body)
    }

    // ---- more of the library ---------------------------------------------------

    /** The signed-in account's id, used to tell which playlists can be edited. */
    suspend fun myId(): String = getJson("/me").str("id") ?: ""

    /** The last songs played, newest first, with repeats left out. */
    suspend fun recentlyPlayed(): List<Track> {
        val o = getJson("/me/player/recently-played", listOf("limit" to "50"))
        val seen = HashSet<String>()
        return o.arr("items")?.objects().orEmpty()
            .mapNotNull { entry -> entry.obj("track")?.let { parseTrack(it) } }
            .filter { seen.add(it.uri) }
    }

    suspend fun savedAlbums(offset: Int): Page<Album> =
        page(getJson("/me/albums", listOf("limit" to "50", "offset" to offset.toString()))) { entry ->
            entry.obj("album")?.let { parseAlbum(it) }
        }

    suspend fun followedArtists(after: String?): CursorPage<Artist> {
        val query = mutableListOf("type" to "artist", "limit" to "50")
        if (after != null) query.add("after" to after)
        val artists = getJson("/me/following", query).obj("artists")
        val items = artists?.arr("items")?.objects().orEmpty().mapNotNull { parseArtist(it) }
        val next = artists?.obj("cursors")?.str("after")
        return CursorPage(items, if (items.isEmpty()) null else next)
    }

    suspend fun artist(id: String): Artist? = parseArtist(getJson("/artists/$id"))

    suspend fun artistTopTracks(id: String): List<Track> =
        getJson("/artists/$id/top-tracks").arr("tracks")?.objects().orEmpty().mapNotNull { parseTrack(it) }

    /** Albums and singles. Spotify allows ten per page to a personal app. */
    suspend fun artistAlbums(id: String, offset: Int): Page<Album> =
        page(
            getJson(
                "/artists/$id/albums",
                listOf("include_groups" to "album,single", "limit" to "10", "offset" to offset.toString()),
            ),
        ) { parseAlbum(it) }

    /** Which of these songs are in Liked Songs, in the same order. */
    suspend fun contains(uris: List<String>): List<Boolean> {
        if (uris.isEmpty()) return emptyList()
        val array = JSONArray(call("GET", "/me/library/contains", listOf("uris" to uris.joinToString(","))).body)
        return (0 until array.length()).map { array.optBoolean(it, false) }
    }

    suspend fun save(uri: String) {
        call("PUT", "/me/library", listOf("uris" to uri))
    }

    suspend fun unsave(uri: String) {
        call("DELETE", "/me/library", listOf("uris" to uri))
    }

    suspend fun addToPlaylist(playlistId: String, uri: String) {
        call("POST", "/playlists/$playlistId/items", json = JSONObject().put("uris", JSONArray(listOf(uri))))
    }

    // ---- more of the player ----------------------------------------------------

    suspend fun queue(): QueueState = parseQueue(getJson("/me/player/queue"))

    suspend fun addToQueue(uri: String, deviceId: String?) {
        call("POST", "/me/player/queue", deviceQuery(deviceId) + ("uri" to uri))
    }

    /** [state] is off, context or track. */
    suspend fun repeat(state: String, deviceId: String?) {
        call("PUT", "/me/player/repeat", deviceQuery(deviceId) + ("state" to state))
    }

    suspend fun volume(percent: Int, deviceId: String?) {
        call("PUT", "/me/player/volume", deviceQuery(deviceId) + ("volume_percent" to percent.coerceIn(0, 100).toString()))
    }
}
