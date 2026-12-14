package io.github.chrsmx8.spotifast

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class Section { Home, Search, Library }

enum class LibraryFilter { Playlists, Albums, Artists }

/** Where a song list comes from. */
sealed interface Source {
    /** The Spotify context to play the list as, when it has one. */
    val contextUri: String?
}

class PlaylistSource(val id: String, override val contextUri: String) : Source

class AlbumSource(
    val id: String,
    override val contextUri: String,
    val albumName: String,
    val imageUrl: String?,
) : Source

object LikedSource : Source {
    override val contextUri: String? = null
}

/** A page on the navigation stack. */
sealed interface Screen

/** One opened playlist, album or the liked songs, loaded a page at a time. */
class Detail(
    val source: Source,
    val title: String,
    val subtitle: String,
    val imageUrl: String?,
) : Screen {
    var tracks by mutableStateOf<List<Track>>(emptyList())
    var total by mutableIntStateOf(0)
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var offset = 0
    var exhausted = false
}

/** An artist's page: popular songs, then albums and singles. */
class ArtistScreen(val artist: Artist) : Screen {
    var image by mutableStateOf(artist.imageUrl)
    var topTracks by mutableStateOf<List<Track>>(emptyList())
    var albums by mutableStateOf<List<Album>>(emptyList())
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var albumOffset = 0
    var albumsDone = false
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val api = SpotifyApi(store)

    var signedIn by mutableStateOf(
        store.refreshToken.isNotEmpty() && store.scopeVersion >= Auth.SCOPE_VERSION,
    )
        private set
    var clientId by mutableStateOf(store.clientId)
    var busy by mutableStateOf(false)
        private set

    /** Shown once as a snackbar, then cleared. */
    var message by mutableStateOf<String?>(null)

    var tab by mutableStateOf(Section.Home)
    val stack = mutableStateListOf<Screen>()

    // Home
    var recent by mutableStateOf<List<Track>>(emptyList())
        private set

    // Library
    var filter by mutableStateOf(LibraryFilter.Playlists)
        private set
    var playlists by mutableStateOf<List<Playlist>>(emptyList())
        private set
    var libraryLoading by mutableStateOf(false)
        private set
    private var playlistsOffset = 0
    private var playlistsTotal = Int.MAX_VALUE

    var savedAlbums by mutableStateOf<List<Album>>(emptyList())
        private set
    var albumsLoading by mutableStateOf(false)
        private set
    private var albumsOffset = 0
    private var albumsTotal = Int.MAX_VALUE

    var followed by mutableStateOf<List<Artist>>(emptyList())
        private set
    var followedLoading by mutableStateOf(false)
        private set
    private var followedAfter: String? = null
    private var followedDone = false

    // Search
    var query by mutableStateOf("")
    var results by mutableStateOf<SearchResults?>(null)
        private set
    var searching by mutableStateOf(false)
        private set

    // Liked songs: uri to saved or not, filled in as songs come on screen.
    val liked = mutableStateMapOf<String, Boolean>()
    var myId by mutableStateOf("")
        private set
    var addToPlaylistTrack by mutableStateOf<Track?>(null)

    // Playback
    var player by mutableStateOf<Player?>(null)
        private set
    var devices by mutableStateOf<List<Device>>(emptyList())
        private set
    var showDevices by mutableStateOf(false)
    var showNowPlaying by mutableStateOf(false)
    var showQueue by mutableStateOf(false)
    var queue by mutableStateOf<QueueState?>(null)
        private set
    private var selectedDeviceId: String? = null
    private var searchJob: Job? = null

    init {
        if (!signedIn && store.refreshToken.isNotEmpty()) {
            // This version asks Spotify for more permissions than the one before it.
            store.clearTokens()
            message = "Spotifast needs a few more permissions. Please sign in again."
        }
        if (signedIn) loadSignedInData()
    }

    private fun loadSignedInData() {
        loadMorePlaylists()
        loadRecent()
        launchQuiet { myId = api.myId() }
    }

    // ---- errors ------------------------------------------------------------

    private fun errorText(e: Throwable): String = when {
        e is ApiException && e.status == 429 ->
            "Spotify is rate limiting requests. Try again in ${e.retryAfterSec ?: 30}s."
        e is ApiException && e.status == 404 && (e.message ?: "").contains("device", ignoreCase = true) ->
            "No active Spotify device. Open Spotify on a device, then pick it under Devices."
        e is ApiException -> e.message ?: "Spotify answered ${e.status}."
        e is IOException -> "Network problem. Check your connection."
        else -> e.message ?: "Something went wrong."
    }

    private fun fail(e: Throwable) {
        if (e is SignedOutException) {
            signOutInternal("Please sign in again.")
        } else {
            message = errorText(e)
        }
    }

    private fun launchSafe(block: suspend () -> Unit): Job = viewModelScope.launch {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            fail(e)
        }
    }

    /** For extras whose failure should not interrupt the listener. */
    private fun launchQuiet(block: suspend () -> Unit): Job = viewModelScope.launch {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: SignedOutException) {
            fail(e)
        } catch (e: Exception) {
            // Nothing to show: the screen simply has less on it.
        }
    }

    // ---- sign-in -----------------------------------------------------------

    fun beginSignIn(context: Context) {
        val id = clientId.trim()
        if (id.isEmpty()) {
            message = "Paste the Client ID from your Spotify app first."
            return
        }
        store.clientId = id
        val verifier = Auth.newVerifier()
        val state = Auth.newState()
        store.pendingVerifier = verifier
        store.pendingState = state
        val uri = Auth.authorizeUri(id, Auth.challenge(verifier), state)
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    }

    /** Called with what Spotify's redirect carried. */
    fun completeSignIn(code: String?, state: String?, error: String?) {
        val verifier = store.pendingVerifier
        // Already used, or never started here: the redirect is stale.
        if (verifier.isEmpty()) return
        if (error != null) {
            store.pendingVerifier = ""
            message = "Spotify said: $error"
            return
        }
        if (code == null || state != store.pendingState) {
            store.pendingVerifier = ""
            message = "Sign-in could not be verified. Please try again."
            return
        }
        store.pendingVerifier = ""
        store.pendingState = ""
        busy = true
        launchSafe {
            try {
                api.exchangeCode(code, verifier)
                store.scopeVersion = Auth.SCOPE_VERSION
                signedIn = true
                playlistsOffset = 0
                playlistsTotal = Int.MAX_VALUE
                loadSignedInData()
                refreshPlayer()
            } finally {
                busy = false
            }
        }
    }

    fun signOut() = signOutInternal(null)

    private fun signOutInternal(note: String?) {
        store.clearTokens()
        signedIn = false
        player = null
        playlists = emptyList()
        playlistsOffset = 0
        playlistsTotal = Int.MAX_VALUE
        savedAlbums = emptyList()
        albumsOffset = 0
        albumsTotal = Int.MAX_VALUE
        followed = emptyList()
        followedAfter = null
        followedDone = false
        recent = emptyList()
        liked.clear()
        results = null
        queue = null
        stack.clear()
        showNowPlaying = false
        showQueue = false
        showDevices = false
        addToPlaylistTrack = null
        if (note != null) message = note
    }

    // ---- liked songs -------------------------------------------------------

    /** Finds out which of these songs are saved, so their hearts are right. */
    private fun checkLiked(tracks: List<Track>) {
        val uris = tracks.map { it.uri }
            .filter { it.startsWith("spotify:track:") && !liked.containsKey(it) }
            .distinct()
        if (uris.isEmpty()) return
        launchQuiet {
            for (chunk in uris.chunked(40)) {
                val saved = api.contains(chunk)
                chunk.forEachIndexed { i, uri ->
                    if (!liked.containsKey(uri)) liked[uri] = saved.getOrElse(i) { false }
                }
            }
        }
    }

    fun toggleLike(track: Track) {
        val uri = track.uri
        if (!uri.startsWith("spotify:track:")) return
        val want = !(liked[uri] ?: false)
        liked[uri] = want
        viewModelScope.launch {
            try {
                if (want) api.save(uri) else api.unsave(uri)
                message = if (want) "Added to Liked Songs" else "Removed from Liked Songs"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                liked[uri] = !want
                fail(e)
            }
        }
    }

    // ---- home --------------------------------------------------------------

    fun loadRecent() {
        launchQuiet {
            recent = api.recentlyPlayed()
            checkLiked(recent.take(20))
        }
    }

    // ---- library -----------------------------------------------------------

    fun selectFilter(newFilter: LibraryFilter) {
        filter = newFilter
        when (newFilter) {
            LibraryFilter.Playlists -> Unit
            LibraryFilter.Albums -> loadMoreAlbums()
            LibraryFilter.Artists -> loadMoreFollowed()
        }
    }

    fun loadMorePlaylists(reset: Boolean = false) {
        if (reset) {
            playlistsOffset = 0
            playlistsTotal = Int.MAX_VALUE
            playlists = emptyList()
        }
        if (libraryLoading || playlistsOffset >= playlistsTotal) return
        libraryLoading = true
        launchSafe {
            try {
                val page = api.playlists(playlistsOffset)
                playlistsTotal = if (page.rawCount == 0) playlistsOffset else page.total
                playlistsOffset += page.rawCount
                playlists = playlists + page.items
            } finally {
                libraryLoading = false
            }
        }
    }

    fun loadMoreAlbums() {
        if (albumsLoading || albumsOffset >= albumsTotal) return
        albumsLoading = true
        launchSafe {
            try {
                val page = api.savedAlbums(albumsOffset)
                albumsTotal = if (page.rawCount == 0) albumsOffset else page.total
                albumsOffset += page.rawCount
                savedAlbums = savedAlbums + page.items
            } finally {
                albumsLoading = false
            }
        }
    }

    fun loadMoreFollowed() {
        if (followedLoading || followedDone) return
        followedLoading = true
        launchSafe {
            try {
                val page = api.followedArtists(followedAfter)
                followed = followed + page.items
                followedAfter = page.after
                if (page.after == null) followedDone = true
            } finally {
                followedLoading = false
            }
        }
    }

    // ---- navigation --------------------------------------------------------

    private fun open(screen: Screen) {
        stack.add(screen)
        when (screen) {
            is Detail -> loadMoreDetail(screen)
            is ArtistScreen -> loadArtist(screen)
        }
    }

    fun openPlaylist(p: Playlist) =
        open(Detail(PlaylistSource(p.id, p.uri), p.name, p.owner, p.imageUrl))

    fun openAlbum(a: Album) =
        open(Detail(AlbumSource(a.id, a.uri, a.name, a.imageUrl), a.name, a.artists, a.imageUrl))

    fun openLiked() = open(Detail(LikedSource, "Liked Songs", "Your saved songs", null))

    fun openArtist(a: Artist) = open(ArtistScreen(a))

    fun openArtistOf(track: Track) {
        val id = track.artistId ?: return
        showNowPlaying = false
        showQueue = false
        open(ArtistScreen(Artist(id, track.artists.substringBefore(", "), null)))
    }

    fun openAlbumOf(track: Track) {
        val id = track.albumId ?: return
        showNowPlaying = false
        showQueue = false
        open(
            Detail(
                AlbumSource(id, "spotify:album:$id", track.album, track.imageUrl),
                track.album,
                track.artists,
                track.imageUrl,
            ),
        )
    }

    fun back() {
        if (showQueue) {
            showQueue = false
        } else if (showNowPlaying) {
            showNowPlaying = false
        } else if (stack.isNotEmpty()) {
            stack.removeAt(stack.lastIndex)
        }
    }

    fun selectTab(newTab: Section) {
        tab = newTab
        stack.clear()
        if (newTab == Section.Home) loadRecent()
    }

    fun loadMoreDetail(d: Detail) {
        if (d.loading || d.exhausted) return
        d.loading = true
        launchSafe {
            try {
                val page = when (val s = d.source) {
                    is PlaylistSource -> api.playlistItems(s.id, d.offset)
                    is AlbumSource -> api.albumTracks(s.id, d.offset, s.albumName, s.imageUrl)
                    is LikedSource -> api.likedTracks(d.offset)
                }
                d.tracks = d.tracks + page.items
                d.total = page.total
                d.offset += page.rawCount
                if (page.rawCount == 0 || d.offset >= page.total) d.exhausted = true
                d.error = null
                if (d.source is LikedSource) {
                    page.items.forEach { liked[it.uri] = true }
                } else {
                    checkLiked(page.items)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                d.error = errorText(e)
                d.exhausted = true
                if (e is SignedOutException) fail(e)
            } finally {
                d.loading = false
            }
        }
    }

    private fun loadArtist(s: ArtistScreen) {
        s.loading = true
        launchSafe {
            var firstError: Throwable? = null
            try {
                if (s.image == null) {
                    try {
                        api.artist(s.artist.id)?.let { s.image = it.imageUrl }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: SignedOutException) {
                        throw e
                    } catch (e: Exception) {
                        // The picture is a nicety.
                    }
                }
                try {
                    s.topTracks = api.artistTopTracks(s.artist.id).take(10)
                    checkLiked(s.topTracks)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: SignedOutException) {
                    throw e
                } catch (e: Exception) {
                    firstError = e
                }
                try {
                    val page = api.artistAlbums(s.artist.id, 0)
                    s.albums = page.items
                    s.albumOffset = page.rawCount
                    if (page.rawCount == 0 || s.albumOffset >= page.total) s.albumsDone = true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: SignedOutException) {
                    throw e
                } catch (e: Exception) {
                    s.albumsDone = true
                    if (firstError == null) firstError = e
                }
                if (s.topTracks.isEmpty() && s.albums.isEmpty() && firstError != null) {
                    s.error = errorText(firstError)
                }
            } finally {
                s.loading = false
            }
        }
    }

    fun loadMoreArtistAlbums(s: ArtistScreen) {
        if (s.loading || s.albumsDone) return
        s.loading = true
        launchSafe {
            try {
                val page = api.artistAlbums(s.artist.id, s.albumOffset)
                s.albums = s.albums + page.items
                s.albumOffset += page.rawCount
                if (page.rawCount == 0 || s.albumOffset >= page.total) s.albumsDone = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                s.albumsDone = true
                if (e is SignedOutException) fail(e)
            } finally {
                s.loading = false
            }
        }
    }

    // ---- search ------------------------------------------------------------

    fun search() {
        val q = query.trim()
        if (q.isEmpty()) return
        searchJob?.cancel()
        searching = true
        searchJob = launchSafe {
            try {
                val found = api.search(q)
                results = found
                checkLiked(found.tracks)
            } finally {
                searching = false
            }
        }
    }

    // ---- playback ----------------------------------------------------------

    private fun targetDevice(): String? = player?.device?.id ?: selectedDeviceId

    private suspend fun refreshPlayer() {
        val fresh = api.player()
        // Nothing active: keep the last song on screen, paused.
        player = fresh ?: player?.copy(isPlaying = false)
        fresh?.track?.let { checkLiked(listOf(it)) }
    }

    /** Asks Spotify for the player's state on a timer while the app is on screen. */
    suspend fun pollLoop() {
        while (true) {
            var wait = if (player?.isPlaying == true) 4_000L else 8_000L
            if (signedIn) {
                try {
                    refreshPlayer()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: SignedOutException) {
                    fail(e)
                } catch (e: ApiException) {
                    if (e.status == 429) wait = (e.retryAfterSec ?: 30) * 1000L
                } catch (e: Exception) {
                    // A dropped connection: the next round asks again.
                }
            }
            delay(wait)
        }
    }

    private fun startPlayback(
        contextUri: String?,
        uris: List<String>?,
        offsetUri: String?,
        shown: Track?,
    ) {
        // The song appears as playing at once; Spotify's answer catches up.
        if (shown != null) {
            val now = System.currentTimeMillis()
            val base = player ?: Player(true, shown, 0L, false, null, now)
            player = base.copy(isPlaying = true, track = shown, progressMs = 0L, fetchedAtMs = now)
            checkLiked(listOf(shown))
        }
        launchSafe {
            try {
                api.play(targetDevice(), contextUri, uris, offsetUri)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(e)
            }
            delay(700)
            refreshPlayer()
        }
    }

    fun playDetail(d: Detail) {
        when (val s = d.source) {
            is LikedSource -> playFromList(d.tracks, 0)
            else -> startPlayback(s.contextUri, null, null, d.tracks.firstOrNull { it.playable })
        }
    }

    fun playFromDetail(d: Detail, index: Int) {
        val track = d.tracks.getOrNull(index) ?: return
        if (!track.playable) {
            message = "That song can't be played from here."
            return
        }
        when (val s = d.source) {
            is LikedSource -> playFromList(d.tracks, index)
            else -> startPlayback(s.contextUri, null, track.uri, track)
        }
    }

    /** Plays this song and the ones after it in a list that has no Spotify context. */
    fun playFromList(tracks: List<Track>, index: Int) {
        val uris = tracks.drop(index).filter { it.playable }.take(50).map { it.uri }
        if (uris.isEmpty()) {
            message = "That song can't be played from here."
            return
        }
        startPlayback(null, uris, null, tracks.drop(index).firstOrNull { it.playable })
    }

    fun playArtist(s: ArtistScreen) {
        startPlayback("spotify:artist:${s.artist.id}", null, null, s.topTracks.firstOrNull { it.playable })
    }

    fun playTrack(track: Track) {
        if (!track.playable) {
            message = "That song can't be played from here."
            return
        }
        startPlayback(null, listOf(track.uri), null, track)
    }

    /** A playlist or album played from the start, from a tile on Home or a search result. */
    fun playContext(uri: String) {
        startPlayback(uri, null, null, null)
    }

    fun togglePlay() {
        val p = player ?: return
        val now = System.currentTimeMillis()
        val playing = !p.isPlaying
        player = p.copy(isPlaying = playing, progressMs = p.progressNow(now), fetchedAtMs = now)
        launchSafe {
            try {
                if (playing) api.play(targetDevice(), null, null, null) else api.pause(targetDevice())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(e)
            }
            delay(600)
            refreshPlayer()
        }
    }

    fun next() = skip(forward = true)

    fun previous() = skip(forward = false)

    private fun skip(forward: Boolean) {
        launchSafe {
            if (forward) api.next(targetDevice()) else api.previous(targetDevice())
            delay(600)
            refreshPlayer()
            if (showQueue) queue = api.queue()
        }
    }

    fun seek(positionMs: Long) {
        val p = player ?: return
        player = p.copy(progressMs = positionMs, fetchedAtMs = System.currentTimeMillis())
        launchSafe { api.seek(positionMs, targetDevice()) }
    }

    fun toggleShuffle() {
        val p = player ?: return
        val on = !p.shuffle
        player = p.copy(shuffle = on)
        launchSafe { api.shuffle(on, targetDevice()) }
    }

    /** Off, then the whole playlist or album, then the one song. */
    fun cycleRepeat() {
        val p = player ?: return
        val next = when (p.repeat) {
            "off" -> "context"
            "context" -> "track"
            else -> "off"
        }
        player = p.copy(repeat = next)
        launchSafe { api.repeat(next, targetDevice()) }
    }

    fun setVolume(percent: Int) {
        val p = player ?: return
        val device = p.device ?: return
        player = p.copy(device = device.copy(volume = percent))
        launchSafe { api.volume(percent, targetDevice()) }
    }

    // ---- queue -------------------------------------------------------------

    fun openQueue() {
        showQueue = true
        launchSafe { queue = api.queue() }
    }

    fun addToQueue(track: Track) {
        if (!track.playable) {
            message = "That song can't be played from here."
            return
        }
        launchSafe {
            api.addToQueue(track.uri, targetDevice())
            message = "Added to queue"
            if (showQueue) queue = api.queue()
        }
    }

    // ---- playlists ---------------------------------------------------------

    fun addToPlaylist(playlist: Playlist, track: Track) {
        addToPlaylistTrack = null
        launchSafe {
            api.addToPlaylist(playlist.id, track.uri)
            message = "Added to ${playlist.name}"
        }
    }

    // ---- devices -----------------------------------------------------------

    fun openDevices() {
        showDevices = true
        refreshDevices()
    }

    fun refreshDevices() {
        launchSafe { devices = api.devices() }
    }

    fun transferTo(device: Device) {
        val id = device.id ?: return
        selectedDeviceId = id
        showDevices = false
        launchSafe {
            api.transfer(id)
            delay(900)
            refreshPlayer()
        }
    }
}
