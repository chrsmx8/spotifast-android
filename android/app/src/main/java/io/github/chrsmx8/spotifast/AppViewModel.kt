package io.github.chrsmx8.spotifast

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class Section { Library, Search }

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

/** One opened playlist, album or the liked songs, loaded a page at a time. */
class Detail(
    val source: Source,
    val title: String,
    val subtitle: String,
    val imageUrl: String?,
) {
    var tracks by mutableStateOf<List<Track>>(emptyList())
    var total by mutableIntStateOf(0)
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var offset = 0
    var exhausted = false
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val api = SpotifyApi(store)

    var signedIn by mutableStateOf(store.refreshToken.isNotEmpty())
        private set
    var clientId by mutableStateOf(store.clientId)
    var busy by mutableStateOf(false)
        private set

    /** Shown once as a snackbar, then cleared. */
    var message by mutableStateOf<String?>(null)

    var tab by mutableStateOf(Section.Library)
    val stack = mutableStateListOf<Detail>()

    // Library
    var playlists by mutableStateOf<List<Playlist>>(emptyList())
        private set
    var libraryLoading by mutableStateOf(false)
        private set
    private var playlistsOffset = 0
    private var playlistsTotal = Int.MAX_VALUE

    // Search
    var query by mutableStateOf("")
    var results by mutableStateOf<SearchResults?>(null)
        private set
    var searching by mutableStateOf(false)
        private set

    // Playback
    var player by mutableStateOf<Player?>(null)
        private set
    var devices by mutableStateOf<List<Device>>(emptyList())
        private set
    var showDevices by mutableStateOf(false)
    var showNowPlaying by mutableStateOf(false)
    private var selectedDeviceId: String? = null
    private var searchJob: Job? = null

    init {
        if (signedIn) loadMorePlaylists()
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
                signedIn = true
                loadMorePlaylists(reset = true)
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
        results = null
        stack.clear()
        showNowPlaying = false
        showDevices = false
        if (note != null) message = note
    }

    // ---- library -----------------------------------------------------------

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

    private fun open(detail: Detail) {
        stack.add(detail)
        loadMoreDetail(detail)
    }

    fun openPlaylist(p: Playlist) =
        open(Detail(PlaylistSource(p.id, p.uri), p.name, p.owner, p.imageUrl))

    fun openAlbum(a: Album) =
        open(Detail(AlbumSource(a.id, a.uri, a.name, a.imageUrl), a.name, a.artists, a.imageUrl))

    fun openLiked() = open(Detail(LikedSource, "Liked Songs", "Your saved songs", null))

    fun back() {
        if (showNowPlaying) {
            showNowPlaying = false
        } else if (stack.isNotEmpty()) {
            stack.removeAt(stack.lastIndex)
        }
    }

    fun selectTab(newTab: Section) {
        tab = newTab
        stack.clear()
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

    // ---- search ------------------------------------------------------------

    fun search() {
        val q = query.trim()
        if (q.isEmpty()) return
        searchJob?.cancel()
        searching = true
        searchJob = launchSafe {
            try {
                results = api.search(q)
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
            is LikedSource -> {
                val uris = d.tracks.filter { it.playable }.take(50).map { it.uri }
                if (uris.isNotEmpty()) startPlayback(null, uris, null, d.tracks.firstOrNull { it.playable })
            }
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
            is LikedSource -> {
                val uris = d.tracks.drop(index).filter { it.playable }.take(50).map { it.uri }
                startPlayback(null, uris, null, track)
            }
            else -> startPlayback(s.contextUri, null, track.uri, track)
        }
    }

    fun playTrack(track: Track) {
        if (!track.playable) {
            message = "That song can't be played from here."
            return
        }
        startPlayback(null, listOf(track.uri), null, track)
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
