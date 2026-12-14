package io.github.chrsmx8.spotifast

import org.json.JSONArray
import org.json.JSONObject

data class Playlist(
    val id: String,
    val name: String,
    val uri: String,
    val imageUrl: String?,
    val owner: String,
    val total: Int,
    val ownerId: String = "",
    val collaborative: Boolean = false,
)

data class Artist(
    val id: String,
    val name: String,
    val imageUrl: String?,
)

data class Album(
    val id: String,
    val name: String,
    val uri: String,
    val artists: String,
    val imageUrl: String?,
)

data class Track(
    val uri: String,
    val name: String,
    val artists: String,
    val album: String,
    val imageUrl: String?,
    val durationMs: Long,
    val playable: Boolean,
    val artistId: String? = null,
    val albumId: String? = null,
)

data class Device(
    val id: String?,
    val name: String,
    val type: String,
    val isActive: Boolean,
    val volume: Int?,
)

data class Player(
    val isPlaying: Boolean,
    val track: Track?,
    val progressMs: Long,
    val shuffle: Boolean,
    val device: Device?,
    val fetchedAtMs: Long,
    val repeat: String = "off",
) {
    /** Where the song is now: Spotify's last answer plus the time since. */
    fun progressNow(now: Long): Long {
        val elapsed = if (isPlaying) (now - fetchedAtMs).coerceAtLeast(0L) else 0L
        val base = progressMs + elapsed
        val max = track?.durationMs ?: 0L
        return if (max > 0L) base.coerceIn(0L, max) else base.coerceAtLeast(0L)
    }
}

/** One page of a Spotify list. [rawCount] counts the entries Spotify sent, null ones included. */
data class Page<T>(val items: List<T>, val total: Int, val rawCount: Int)

data class SearchResults(
    val tracks: List<Track>,
    val albums: List<Album>,
    val playlists: List<Playlist>,
    val artists: List<Artist> = emptyList(),
) {
    val isEmpty: Boolean
        get() = tracks.isEmpty() && albums.isEmpty() && playlists.isEmpty() && artists.isEmpty()
}

/** What plays now and what comes next, as Spotify reports its queue. */
data class QueueState(val current: Track?, val upcoming: List<Track>)

/** A page of a list that Spotify walks with a cursor instead of an offset. */
data class CursorPage<T>(val items: List<T>, val after: String?)

// ---- JSON helpers ----------------------------------------------------------
// org.json turns a JSON null into the text "null" with optString, so nulls
// are checked first.

internal fun JSONObject.str(key: String): String? = if (isNull(key)) null else optString(key)

internal fun JSONObject.obj(key: String): JSONObject? = optJSONObject(key)

internal fun JSONObject.arr(key: String): JSONArray? = optJSONArray(key)

internal fun JSONArray.objects(): List<JSONObject> =
    (0 until length()).mapNotNull { optJSONObject(it) }

/** A cover big enough to look sharp in a list row, but not the largest one Spotify has. */
internal fun pickImage(images: JSONArray?): String? {
    val sized = images?.objects().orEmpty().mapNotNull { image ->
        image.str("url")?.let { url -> url to image.optInt("width", 0) }
    }
    if (sized.isEmpty()) return null
    val fitting = sized.filter { it.second >= 200 }.minByOrNull { it.second }
    return (fitting ?: sized.first()).first
}

// ---- Parsers ---------------------------------------------------------------

internal fun parsePlaylist(o: JSONObject): Playlist? {
    val id = o.str("id") ?: return null
    val owner = o.obj("owner")
    // The Web API names the song count `items` now and `tracks` before.
    val total = (o.obj("items") ?: o.obj("tracks"))?.optInt("total", 0) ?: 0
    return Playlist(
        id = id,
        name = o.str("name") ?: "Untitled",
        uri = o.str("uri") ?: "spotify:playlist:$id",
        imageUrl = pickImage(o.arr("images")),
        owner = owner?.str("display_name") ?: owner?.str("id") ?: "",
        total = total,
        ownerId = owner?.str("id") ?: "",
        collaborative = o.optBoolean("collaborative", false),
    )
}

internal fun parseArtist(o: JSONObject): Artist? {
    val id = o.str("id") ?: return null
    return Artist(id = id, name = o.str("name") ?: "Unknown", imageUrl = pickImage(o.arr("images")))
}

internal fun parseAlbum(o: JSONObject): Album? {
    val id = o.str("id") ?: return null
    return Album(
        id = id,
        name = o.str("name") ?: "Untitled",
        uri = o.str("uri") ?: "spotify:album:$id",
        artists = o.arr("artists")?.objects().orEmpty()
            .mapNotNull { it.str("name") }.joinToString(", "),
        imageUrl = pickImage(o.arr("images")),
    )
}

/**
 * A song or an episode. An album's own track list has no album object, so the
 * caller passes the album's name and cover to fall back on.
 */
internal fun parseTrack(
    o: JSONObject,
    fallbackAlbum: String = "",
    fallbackImage: String? = null,
): Track? {
    val uri = o.str("uri") ?: return null
    val album = o.obj("album")
    val artists = o.arr("artists")?.objects().orEmpty()
        .mapNotNull { it.str("name") }.joinToString(", ")
        .ifEmpty { o.obj("show")?.str("name").orEmpty() }
    val isLocal = o.optBoolean("is_local", false)
    return Track(
        uri = uri,
        name = o.str("name") ?: "Unknown",
        artists = artists,
        album = album?.str("name") ?: fallbackAlbum,
        imageUrl = pickImage(album?.arr("images") ?: o.arr("images")) ?: fallbackImage,
        durationMs = o.optLong("duration_ms", 0L),
        playable = !isLocal && o.optBoolean("is_playable", true),
        artistId = o.arr("artists")?.objects()?.firstOrNull()?.str("id"),
        albumId = album?.str("id"),
    )
}

internal fun parseDevice(o: JSONObject): Device =
    Device(
        id = o.str("id"),
        name = o.str("name") ?: "Unknown device",
        type = o.str("type") ?: "",
        isActive = o.optBoolean("is_active", false),
        volume = if (o.isNull("volume_percent")) null else o.optInt("volume_percent"),
    )

internal fun parsePlayer(o: JSONObject, now: Long): Player =
    Player(
        isPlaying = o.optBoolean("is_playing", false),
        track = o.obj("item")?.let { parseTrack(it) },
        progressMs = o.optLong("progress_ms", 0L),
        shuffle = o.optBoolean("shuffle_state", false),
        device = o.obj("device")?.let { parseDevice(it) },
        fetchedAtMs = now,
        repeat = o.str("repeat_state") ?: "off",
    )

internal fun parseQueue(o: JSONObject): QueueState =
    QueueState(
        current = o.obj("currently_playing")?.let { parseTrack(it) },
        upcoming = o.arr("queue")?.objects().orEmpty().mapNotNull { parseTrack(it) },
    )
