@file:OptIn(ExperimentalMaterial3Api::class)

package io.github.chrsmx8.spotifast

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import java.util.Calendar
import kotlinx.coroutines.delay

// A dark, green-accented look in the spirit of Spotify's apps. The name, icon
// and wording are Spotifast's own.
private val Green = Color(0xFF1ED760)
private val Bg = Color(0xFF121212)
private val Card = Color(0xFF282828)
private val Muted = Color(0xFFB3B3B3)
private val TrackGrey = Color(0xFF535353)
private val HeaderGradient = Brush.verticalGradient(
    colors = listOf(Color(0xFF1D4A33), Bg),
    startY = 0f,
    endY = 1100f,
)

private val Scheme = darkColorScheme(
    primary = Green,
    onPrimary = Color.Black,
    background = Bg,
    onBackground = Color.White,
    surface = Bg,
    onSurface = Color.White,
    surfaceVariant = Card,
    onSurfaceVariant = Muted,
    surfaceContainer = Card,
    surfaceContainerHigh = Card,
)

@Composable
fun SpotifastApp(vm: AppViewModel) {
    MaterialTheme(colorScheme = Scheme) {
        Surface(Modifier.fillMaxSize(), color = Bg) {
            if (vm.signedIn) MainScreen(vm) else LoginScreen(vm)
        }
    }
}

@Composable
private fun MessageEffect(vm: AppViewModel, host: SnackbarHostState) {
    val text = vm.message
    LaunchedEffect(text) {
        if (text != null) {
            host.showSnackbar(text)
            vm.message = null
        }
    }
}

// ---- sign-in ---------------------------------------------------------------

@Composable
private fun LoginScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val snackbar = remember { SnackbarHostState() }
    MessageEffect(vm, snackbar)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = Bg,
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                "Spotifast",
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = Green,
            )
            Text(
                "Browse your Spotify library and control playback on your devices.",
                style = MaterialTheme.typography.bodyLarge,
            )
            Text("Set up once, about two minutes:", style = MaterialTheme.typography.titleMedium)
            Text("1. Open the Spotify developer dashboard and create an app. Any name works.")
            TextButton(
                onClick = {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse("https://developer.spotify.com/dashboard")),
                    )
                },
            ) { Text("Open the developer dashboard") }
            Text("2. Add this redirect URI to the app:")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Auth.REDIRECT_URI, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(Auth.REDIRECT_URI))
                        vm.message = "Copied"
                    },
                ) { Text("Copy") }
            }
            Text("3. Tick Web API, save, then copy the app's Client ID and paste it here.")
            OutlinedTextField(
                value = vm.clientId,
                onValueChange = { vm.clientId = it },
                label = { Text("Client ID") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { vm.beginSignIn(context) },
                enabled = !vm.busy,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = CircleShape,
            ) { Text(if (vm.busy) "Signing in…" else "Sign in with Spotify", fontWeight = FontWeight.Bold) }
            Text(
                "This app doesn't play audio itself. It controls Spotify on a device that is " +
                    "open and signed in, such as the Spotify app on this phone. Controlling " +
                    "playback needs Spotify Premium.",
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
            )
        }
    }
}

// ---- main frame --------------------------------------------------------------

@Composable
private fun MainScreen(vm: AppViewModel) {
    val snackbar = remember { SnackbarHostState() }
    MessageEffect(vm, snackbar)
    BackHandler(enabled = vm.stack.isNotEmpty() || vm.showNowPlaying || vm.showQueue) { vm.back() }
    val top = vm.stack.lastOrNull()

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            bottomBar = {
                Column {
                    MiniPlayer(vm)
                    BottomTabs(vm)
                }
            },
            snackbarHost = { SnackbarHost(snackbar) },
            containerColor = Bg,
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize()) {
                when (top) {
                    is Detail -> DetailScreen(vm, top)
                    is ArtistScreen -> ArtistPage(vm, top)
                    null -> when (vm.tab) {
                        Section.Home -> HomeScreen(vm)
                        Section.Search -> SearchScreen(vm)
                        Section.Library -> LibraryScreen(vm)
                    }
                }
            }
        }
        if (vm.showNowPlaying) NowPlayingScreen(vm)
        if (vm.showQueue) QueueScreen(vm)
    }
    if (vm.showDevices) DevicesDialog(vm)
    val adding = vm.addToPlaylistTrack
    if (adding != null) AddToPlaylistDialog(vm, adding)
}

@Composable
private fun BottomTabs(vm: AppViewModel) {
    val colors = NavigationBarItemDefaults.colors(
        selectedIconColor = Color.White,
        selectedTextColor = Color.White,
        unselectedIconColor = Muted,
        unselectedTextColor = Muted,
        indicatorColor = Color.Transparent,
    )
    NavigationBar(containerColor = Color(0xF2000000)) {
        NavigationBarItem(
            selected = vm.tab == Section.Home,
            onClick = { vm.selectTab(Section.Home) },
            icon = { Icon(Icons.Filled.Home, contentDescription = null) },
            label = { Text("Home") },
            colors = colors,
        )
        NavigationBarItem(
            selected = vm.tab == Section.Search,
            onClick = { vm.selectTab(Section.Search) },
            icon = { Icon(Icons.Filled.Search, contentDescription = null) },
            label = { Text("Search") },
            colors = colors,
        )
        NavigationBarItem(
            selected = vm.tab == Section.Library,
            onClick = { vm.selectTab(Section.Library) },
            icon = { LibraryIcon() },
            label = { Text("Your Library") },
            colors = colors,
        )
    }
}

/** The bar at the top of a page: a back arrow, an optional title, and the device picker. */
@Composable
private fun PageHeader(vm: AppViewModel, title: String, back: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(start = if (back) 4.dp else 16.dp, end = 4.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (back) {
            IconButton(onClick = { vm.back() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { vm.openDevices() }) { Text("Devices", color = Green) }
    }
}

// ---- home --------------------------------------------------------------------

private class Shortcut(
    val title: String,
    val imageUrl: String?,
    val isLiked: Boolean,
    val onClick: () -> Unit,
)

@Composable
private fun HomeScreen(vm: AppViewModel) {
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val greeting = if (hour < 12) "Good morning" else if (hour < 18) "Good afternoon" else "Good evening"
    val shortcuts = buildList<Shortcut> {
        add(Shortcut("Liked Songs", null, true) { vm.openLiked() })
        vm.playlists.take(7).forEach { p ->
            add(Shortcut(p.name, p.imageUrl, false) { vm.openPlaylist(p) })
        }
    }

    LazyColumn(Modifier.fillMaxSize().background(HeaderGradient)) {
        item { PageHeader(vm, greeting, back = false) }
        items(shortcuts.chunked(2)) { pair ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (shortcut in pair) {
                    ShortcutTile(shortcut, Modifier.weight(1f))
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        if (vm.recent.isNotEmpty()) {
            item { SectionTitle("Recently played") }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(vm.recent.take(20)) { track ->
                        CoverTile(track.imageUrl, track.name, track.artists, circle = false) {
                            vm.playTrack(track)
                        }
                    }
                }
            }
        }
        if (vm.playlists.isNotEmpty()) {
            item { SectionTitle("Your playlists") }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(vm.playlists.take(20)) { playlist ->
                        CoverTile(playlist.imageUrl, playlist.name, playlist.owner, circle = false) {
                            vm.openPlaylist(playlist)
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun ShortcutTile(shortcut: Shortcut, modifier: Modifier) {
    Row(
        modifier
            .height(56.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Card)
            .clickable(onClick = shortcut.onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (shortcut.isLiked) {
            Box(
                Modifier
                    .size(56.dp)
                    .background(Brush.linearGradient(listOf(Color(0xFF4F2FD6), Color(0xFF9B8CF2)))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Favorite, contentDescription = null, tint = Color.White)
            }
        } else {
            Cover(shortcut.imageUrl, 56.dp, corner = 0.dp)
        }
        Text(
            shortcut.title,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
    }
}

@Composable
private fun CoverTile(imageUrl: String?, title: String, subtitle: String, circle: Boolean, onClick: () -> Unit) {
    Column(Modifier.width(144.dp).clickable(onClick = onClick)) {
        Cover(imageUrl, 144.dp, circle = circle)
        Spacer(Modifier.height(6.dp))
        Text(
            title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            subtitle,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall,
            color = Muted,
        )
    }
}

// ---- library -----------------------------------------------------------------

@Composable
private fun LibraryScreen(vm: AppViewModel) {
    Column(Modifier.fillMaxSize()) {
        PageHeader(vm, "Your Library", back = false)
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip("Playlists", vm.filter == LibraryFilter.Playlists) {
                vm.selectFilter(LibraryFilter.Playlists)
            }
            FilterChip("Albums", vm.filter == LibraryFilter.Albums) {
                vm.selectFilter(LibraryFilter.Albums)
            }
            FilterChip("Artists", vm.filter == LibraryFilter.Artists) {
                vm.selectFilter(LibraryFilter.Artists)
            }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            when (vm.filter) {
                LibraryFilter.Playlists -> {
                    item {
                        LikedSongsRow { vm.openLiked() }
                    }
                    itemsIndexed(vm.playlists) { index, playlist ->
                        PlaylistRow(playlist) { vm.openPlaylist(playlist) }
                        if (index >= vm.playlists.size - 5) {
                            LaunchedEffect(vm.playlists.size) { vm.loadMorePlaylists() }
                        }
                    }
                }
                LibraryFilter.Albums -> {
                    itemsIndexed(vm.savedAlbums) { index, album ->
                        AlbumRow(album) { vm.openAlbum(album) }
                        if (index >= vm.savedAlbums.size - 5) {
                            LaunchedEffect(vm.savedAlbums.size) { vm.loadMoreAlbums() }
                        }
                    }
                }
                LibraryFilter.Artists -> {
                    itemsIndexed(vm.followed) { index, artist ->
                        ArtistRow(artist) { vm.openArtist(artist) }
                        if (index >= vm.followed.size - 5) {
                            LaunchedEffect(vm.followed.size) { vm.loadMoreFollowed() }
                        }
                    }
                }
            }
            item {
                Column(
                    Modifier.fillMaxWidth().padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val loading = when (vm.filter) {
                        LibraryFilter.Playlists -> vm.libraryLoading
                        LibraryFilter.Albums -> vm.albumsLoading
                        LibraryFilter.Artists -> vm.followedLoading
                    }
                    if (loading) CircularProgressIndicator(color = Green)
                    val empty = when (vm.filter) {
                        LibraryFilter.Playlists -> false
                        LibraryFilter.Albums -> vm.savedAlbums.isEmpty() && !vm.albumsLoading
                        LibraryFilter.Artists -> vm.followed.isEmpty() && !vm.followedLoading
                    }
                    if (empty) Text("Nothing saved here yet.", color = Muted)
                    TextButton(onClick = { vm.signOut() }) { Text("Sign out", color = Muted) }
                }
            }
        }
    }
}

@Composable
private fun FilterChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(CircleShape)
            .background(if (selected) Green else Card)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            text,
            color = if (selected) Color.Black else Color.White,
            fontWeight = FontWeight.Medium,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun LikedSongsRow(onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF4F2FD6), Color(0xFF9B8CF2)))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Favorite, contentDescription = null, tint = Color.White)
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text("Liked Songs", fontWeight = FontWeight.Medium)
            Text("Playlist", style = MaterialTheme.typography.bodySmall, color = Muted)
        }
    }
}

@Composable
private fun PlaylistRow(playlist: Playlist, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(playlist.imageUrl, 56.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(playlist.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
            val detail = listOf("Playlist", playlist.owner).filter { it.isNotEmpty() }.joinToString(" · ")
            Text(
                detail,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
            )
        }
    }
}

@Composable
private fun AlbumRow(album: Album, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(album.imageUrl, 56.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(album.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
            Text(
                "Album · ${album.artists}",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
            )
        }
    }
}

@Composable
private fun ArtistRow(artist: Artist, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(artist.imageUrl, 56.dp, circle = true)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(artist.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
            Text("Artist", style = MaterialTheme.typography.bodySmall, color = Muted)
        }
    }
}

// ---- song lists --------------------------------------------------------------

@Composable
private fun DetailScreen(vm: AppViewModel, detail: Detail) {
    val playingUri = vm.player?.track?.uri
    val isAlbum = detail.source is AlbumSource
    LazyColumn(Modifier.fillMaxSize().background(HeaderGradient)) {
        item { PageHeader(vm, "", back = true) }
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (detail.source is LikedSource) {
                        Box(
                            Modifier
                                .size(200.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Brush.linearGradient(listOf(Color(0xFF4F2FD6), Color(0xFF9B8CF2)))),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.Favorite, null, tint = Color.White, modifier = Modifier.size(80.dp))
                        }
                    } else {
                        Cover(detail.imageUrl, 200.dp, corner = 4.dp)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    detail.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (detail.subtitle.isNotEmpty()) {
                    Text(detail.subtitle, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PlayButton(enabled = detail.tracks.isNotEmpty()) { vm.playDetail(detail) }
                }
            }
        }
        itemsIndexed(detail.tracks) { index, track ->
            TrackRow(vm, track, current = track.uri == playingUri, showCover = !isAlbum) {
                vm.playFromDetail(detail, index)
            }
            if (index >= detail.tracks.size - 5) {
                LaunchedEffect(detail.tracks.size) { vm.loadMoreDetail(detail) }
            }
        }
        item {
            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (detail.loading) CircularProgressIndicator(color = Green)
                val error = detail.error
                if (error != null) {
                    Text(error, color = MaterialTheme.colorScheme.error)
                } else if (!detail.loading && detail.tracks.isEmpty()) {
                    Text("No songs here.", color = Muted)
                }
            }
        }
    }
}

@Composable
private fun ArtistPage(vm: AppViewModel, screen: ArtistScreen) {
    val playingUri = vm.player?.track?.uri
    LazyColumn(Modifier.fillMaxSize().background(HeaderGradient)) {
        item { PageHeader(vm, "", back = true) }
        item {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Cover(screen.image, 160.dp, circle = true)
                Text(
                    screen.artist.name,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                PlayButton(enabled = true) { vm.playArtist(screen) }
            }
        }
        if (screen.topTracks.isNotEmpty()) {
            item { SectionTitle("Popular") }
            itemsIndexed(screen.topTracks) { index, track ->
                TrackRow(vm, track, current = track.uri == playingUri) {
                    vm.playFromList(screen.topTracks, index)
                }
            }
        }
        if (screen.albums.isNotEmpty()) {
            item { SectionTitle("Albums and singles") }
            itemsIndexed(screen.albums) { index, album ->
                AlbumRow(album) { vm.openAlbum(album) }
                if (index >= screen.albums.size - 3) {
                    LaunchedEffect(screen.albums.size) { vm.loadMoreArtistAlbums(screen) }
                }
            }
        }
        item {
            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (screen.loading) CircularProgressIndicator(color = Green)
                val error = screen.error
                if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun TrackMenu(vm: AppViewModel, track: Track, expanded: Boolean, onDismiss: () -> Unit) {
    val isLiked = vm.liked[track.uri] == true
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        if (track.uri.startsWith("spotify:track:")) {
            DropdownMenuItem(
                text = { Text(if (isLiked) "Remove from Liked Songs" else "Save to Liked Songs") },
                onClick = {
                    onDismiss()
                    vm.toggleLike(track)
                },
            )
        }
        DropdownMenuItem(
            text = { Text("Add to queue") },
            onClick = {
                onDismiss()
                vm.addToQueue(track)
            },
        )
        if (track.uri.startsWith("spotify:track:")) {
            DropdownMenuItem(
                text = { Text("Add to playlist") },
                onClick = {
                    onDismiss()
                    vm.addToPlaylistTrack = track
                },
            )
        }
        if (track.artistId != null) {
            DropdownMenuItem(
                text = { Text("Go to artist") },
                onClick = {
                    onDismiss()
                    vm.openArtistOf(track)
                },
            )
        }
        if (track.albumId != null) {
            DropdownMenuItem(
                text = { Text("Go to album") },
                onClick = {
                    onDismiss()
                    vm.openAlbumOf(track)
                },
            )
        }
    }
}

@Composable
private fun TrackRow(
    vm: AppViewModel,
    track: Track,
    current: Boolean,
    showCover: Boolean = true,
    onClick: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val isLiked = vm.liked[track.uri] == true
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .alpha(if (track.playable) 1f else 0.5f)
            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showCover) {
            Cover(track.imageUrl, 48.dp)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                track.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.Medium,
                color = if (current) Green else Color.White,
            )
            Text(
                track.artists,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
            )
        }
        if (isLiked) {
            Icon(Icons.Filled.Favorite, contentDescription = "Liked", tint = Green, modifier = Modifier.size(16.dp))
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Filled.MoreVert, contentDescription = "More", tint = Muted)
            }
            TrackMenu(vm, track, menu) { menu = false }
        }
    }
}

// ---- search ------------------------------------------------------------------

@Composable
private fun SearchScreen(vm: AppViewModel) {
    val results = vm.results
    val playingUri = vm.player?.track?.uri
    Column(Modifier.fillMaxSize()) {
        Text(
            "Search",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 16.dp, top = 12.dp),
        )
        TextField(
            value = vm.query,
            onValueChange = { vm.query = it },
            placeholder = { Text("What do you want to play?") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = Color.Black) },
            singleLine = true,
            shape = RoundedCornerShape(8.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White,
                focusedTextColor = Color.Black,
                unfocusedTextColor = Color.Black,
                cursorColor = Color.Black,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                focusedPlaceholderColor = Color(0xFF535353),
                unfocusedPlaceholderColor = Color(0xFF535353),
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { vm.search() }),
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        )
        if (vm.searching) {
            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Green)
            }
        }
        if (results != null) {
            if (results.isEmpty && !vm.searching) {
                Text("Nothing found.", modifier = Modifier.padding(16.dp), color = Muted)
            }
            LazyColumn(Modifier.fillMaxSize()) {
                if (results.tracks.isNotEmpty()) {
                    item { SectionTitle("Songs") }
                    itemsIndexed(results.tracks) { _, track ->
                        TrackRow(vm, track, current = track.uri == playingUri) { vm.playTrack(track) }
                    }
                }
                if (results.artists.isNotEmpty()) {
                    item { SectionTitle("Artists") }
                    itemsIndexed(results.artists) { _, artist ->
                        ArtistRow(artist) { vm.openArtist(artist) }
                    }
                }
                if (results.albums.isNotEmpty()) {
                    item { SectionTitle("Albums") }
                    itemsIndexed(results.albums) { _, album ->
                        AlbumRow(album) { vm.openAlbum(album) }
                    }
                }
                if (results.playlists.isNotEmpty()) {
                    item { SectionTitle("Playlists") }
                    itemsIndexed(results.playlists) { _, playlist ->
                        PlaylistRow(playlist) { vm.openPlaylist(playlist) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 8.dp),
    )
}

// ---- player ------------------------------------------------------------------

@Composable
private fun rememberNow(active: Boolean): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(active) {
        now = System.currentTimeMillis()
        while (active) {
            delay(500)
            now = System.currentTimeMillis()
        }
    }
    return now
}

@Composable
private fun MiniPlayer(vm: AppViewModel) {
    val player = vm.player ?: return
    val track = player.track ?: return
    val now = rememberNow(player.isPlaying)
    val duration = track.durationMs.coerceAtLeast(1L)
    val fraction = (player.progressNow(now).toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    val isLiked = vm.liked[track.uri] == true

    Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
        Surface(
            color = Card,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth().clickable { vm.showNowPlaying = true },
        ) {
            Column {
                Row(
                    Modifier.padding(start = 8.dp, end = 4.dp, top = 8.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Cover(track.imageUrl, 40.dp, corner = 4.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(track.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                        val where = player.device?.name
                        Text(
                            if (where != null) "${track.artists} · $where" else track.artists,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall,
                            color = Muted,
                        )
                    }
                    if (track.uri.startsWith("spotify:track:")) {
                        IconButton(onClick = { vm.toggleLike(track) }) {
                            Icon(
                                if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = "Like",
                                tint = if (isLiked) Green else Color.White,
                            )
                        }
                    }
                    IconButton(onClick = { vm.togglePlay() }) {
                        if (player.isPlaying) PauseIcon(Color.White) else PlayIcon(Color.White)
                    }
                }
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(2.dp),
                    color = Color.White,
                    trackColor = TrackGrey,
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                )
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun NowPlayingScreen(vm: AppViewModel) {
    val player = vm.player
    val track = player?.track
    Surface(Modifier.fillMaxSize(), color = Bg) {
        if (player == null || track == null) {
            Box(Modifier.fillMaxSize().systemBarsPadding(), contentAlignment = Alignment.Center) {
                TextButton(onClick = { vm.showNowPlaying = false }) { Text("Nothing is playing. Close") }
            }
            return@Surface
        }
        val now = rememberNow(player.isPlaying)
        val duration = track.durationMs.coerceAtLeast(1L)
        val progress = player.progressNow(now)
        var dragging by remember { mutableStateOf<Float?>(null) }
        var menu by remember { mutableStateOf(false) }
        val isLiked = vm.liked[track.uri] == true
        val volume = player.device?.volume

        Column(
            Modifier
                .fillMaxSize()
                .background(HeaderGradient)
                .systemBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.showNowPlaying = false }) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Close", modifier = Modifier.size(32.dp))
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("PLAYING ON", style = MaterialTheme.typography.labelSmall, color = Muted)
                    Text(
                        player.device?.name ?: "No device",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "More")
                    }
                    TrackMenu(vm, track, menu) { menu = false }
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Card),
            ) {
                if (track.imageUrl != null) {
                    AsyncImage(
                        model = track.imageUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        track.name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        track.artists,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(enabled = track.artistId != null) { vm.openArtistOf(track) },
                    )
                }
                if (track.uri.startsWith("spotify:track:")) {
                    IconButton(onClick = { vm.toggleLike(track) }) {
                        Icon(
                            if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = "Like",
                            tint = if (isLiked) Green else Color.White,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            }
            Column {
                Slider(
                    value = dragging ?: progress.toFloat(),
                    onValueChange = { dragging = it },
                    onValueChangeFinished = {
                        val target = dragging
                        if (target != null) vm.seek(target.toLong())
                        dragging = null
                    },
                    valueRange = 0f..duration.toFloat(),
                    colors = playerSliderColors(),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        formatTime((dragging ?: progress.toFloat()).toLong()),
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                    )
                    Text(formatTime(track.durationMs), style = MaterialTheme.typography.bodySmall, color = Muted)
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { vm.toggleShuffle() }) {
                    ShuffleIcon(if (player.shuffle) Green else Color.White, 26.dp)
                }
                IconButton(onClick = { vm.previous() }, modifier = Modifier.size(56.dp)) {
                    PreviousIcon(Color.White, 34.dp)
                }
                Box(
                    Modifier.size(68.dp).clip(CircleShape).background(Color.White).clickable { vm.togglePlay() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (player.isPlaying) PauseIcon(Color.Black, 34.dp) else PlayIcon(Color.Black, 34.dp)
                }
                IconButton(onClick = { vm.next() }, modifier = Modifier.size(56.dp)) {
                    NextIcon(Color.White, 34.dp)
                }
                IconButton(onClick = { vm.cycleRepeat() }) {
                    RepeatIcon(if (player.repeat == "off") Color.White else Green, 26.dp, one = player.repeat == "track")
                }
            }
            if (volume != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Volume", style = MaterialTheme.typography.bodySmall, color = Muted)
                    var level by remember(volume) { mutableStateOf(volume.toFloat()) }
                    Slider(
                        value = level,
                        onValueChange = { level = it },
                        onValueChangeFinished = { vm.setVolume(level.toInt()) },
                        valueRange = 0f..100f,
                        colors = playerSliderColors(),
                        modifier = Modifier.weight(1f).padding(start = 12.dp),
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { vm.openDevices() }) { Text("Devices", color = Green) }
                IconButton(onClick = { vm.openQueue() }) { QueueIcon(Color.White, 26.dp) }
            }
        }
    }
}

@Composable
private fun playerSliderColors() = SliderDefaults.colors(
    thumbColor = Color.White,
    activeTrackColor = Color.White,
    inactiveTrackColor = TrackGrey,
)

@Composable
private fun QueueScreen(vm: AppViewModel) {
    val queue = vm.queue
    Surface(Modifier.fillMaxSize(), color = Bg) {
        LazyColumn(Modifier.fillMaxSize().systemBarsPadding()) {
            item {
                Row(Modifier.fillMaxWidth().padding(end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { vm.showQueue = false }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        "Queue",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (queue == null) {
                item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Green)
                    }
                }
            } else {
                val current = queue.current
                if (current != null) {
                    item { SectionTitle("Now playing") }
                    item { TrackRow(vm, current, current = true) {} }
                }
                item { SectionTitle("Next in queue") }
                if (queue.upcoming.isEmpty()) {
                    item { Text("The queue is empty.", color = Muted, modifier = Modifier.padding(16.dp)) }
                }
                itemsIndexed(queue.upcoming) { _, track ->
                    TrackRow(vm, track, current = false) {}
                }
            }
        }
    }
}

@Composable
private fun DevicesDialog(vm: AppViewModel) {
    AlertDialog(
        onDismissRequest = { vm.showDevices = false },
        containerColor = Card,
        title = { Text("Devices") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (vm.devices.isEmpty()) {
                    Text(
                        "No devices found. Open Spotify on a phone, computer or speaker, then refresh.",
                        color = Muted,
                    )
                }
                for (device in vm.devices) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable(enabled = device.id != null) { vm.transferTo(device) }
                            .padding(vertical = 10.dp),
                    ) {
                        Text(
                            device.name,
                            fontWeight = FontWeight.Medium,
                            color = if (device.isActive) Green else Color.White,
                        )
                        Text(
                            if (device.isActive) "${device.type} · playing here" else device.type,
                            style = MaterialTheme.typography.bodySmall,
                            color = Muted,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { vm.showDevices = false }) { Text("Close", color = Green) } },
        dismissButton = { TextButton(onClick = { vm.refreshDevices() }) { Text("Refresh", color = Green) } },
    )
}

@Composable
private fun AddToPlaylistDialog(vm: AppViewModel, track: Track) {
    // Only playlists the listener owns or may edit can take a song.
    val editable = vm.playlists.filter { it.ownerId == vm.myId || it.collaborative }
    AlertDialog(
        onDismissRequest = { vm.addToPlaylistTrack = null },
        containerColor = Card,
        title = { Text("Add to playlist") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (editable.isEmpty()) {
                    Text("No playlists of yours were found.", color = Muted)
                }
                for (playlist in editable) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { vm.addToPlaylist(playlist, track) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Cover(playlist.imageUrl, 40.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(playlist.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { vm.addToPlaylistTrack = null }) { Text("Cancel", color = Green) } },
    )
}

// ---- small pieces ------------------------------------------------------------

@Composable
private fun PlayButton(enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(if (enabled) Green else TrackGrey)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        PlayIcon(Color.Black, 30.dp)
    }
}

@Composable
private fun Cover(url: String?, size: Dp, circle: Boolean = false, corner: Dp = 6.dp) {
    val shape = if (circle) CircleShape else RoundedCornerShape(corner)
    Box(Modifier.size(size).clip(shape).background(Card)) {
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private fun formatTime(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    return "%d:%02d".format(total / 60L, total % 60L)
}

// Transport and tab icons are drawn by hand, so the app needs no icon library.

@Composable
private fun PlayIcon(tint: Color = Color.White, iconSize: Dp = 24.dp) {
    Canvas(Modifier.size(iconSize)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.28f, h * 0.15f)
            lineTo(w * 0.85f, h * 0.5f)
            lineTo(w * 0.28f, h * 0.85f)
            close()
        }
        drawPath(path, tint)
    }
}

@Composable
private fun PauseIcon(tint: Color = Color.White, iconSize: Dp = 24.dp) {
    Canvas(Modifier.size(iconSize)) {
        val w = this.size.width
        val h = this.size.height
        val bar = Size(w * 0.2f, h * 0.7f)
        drawRect(tint, topLeft = Offset(w * 0.2f, h * 0.15f), size = bar)
        drawRect(tint, topLeft = Offset(w * 0.6f, h * 0.15f), size = bar)
    }
}

@Composable
private fun NextIcon(tint: Color = Color.White, iconSize: Dp = 24.dp) {
    Canvas(Modifier.size(iconSize)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.15f, h * 0.2f)
            lineTo(w * 0.65f, h * 0.5f)
            lineTo(w * 0.15f, h * 0.8f)
            close()
        }
        drawPath(path, tint)
        drawRect(tint, topLeft = Offset(w * 0.72f, h * 0.2f), size = Size(w * 0.13f, h * 0.6f))
    }
}

@Composable
private fun PreviousIcon(tint: Color = Color.White, iconSize: Dp = 24.dp) {
    Canvas(Modifier.size(iconSize)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.85f, h * 0.2f)
            lineTo(w * 0.35f, h * 0.5f)
            lineTo(w * 0.85f, h * 0.8f)
            close()
        }
        drawPath(path, tint)
        drawRect(tint, topLeft = Offset(w * 0.15f, h * 0.2f), size = Size(w * 0.13f, h * 0.6f))
    }
}

@Composable
private fun ShuffleIcon(tint: Color, iconSize: Dp) {
    Canvas(Modifier.size(iconSize)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val a = Path().apply {
            moveTo(w * 0.12f, h * 0.30f)
            lineTo(w * 0.34f, h * 0.30f)
            cubicTo(w * 0.56f, h * 0.30f, w * 0.48f, h * 0.70f, w * 0.70f, h * 0.70f)
            lineTo(w * 0.80f, h * 0.70f)
        }
        val b = Path().apply {
            moveTo(w * 0.12f, h * 0.70f)
            lineTo(w * 0.34f, h * 0.70f)
            cubicTo(w * 0.56f, h * 0.70f, w * 0.48f, h * 0.30f, w * 0.70f, h * 0.30f)
            lineTo(w * 0.80f, h * 0.30f)
        }
        drawPath(a, tint, style = stroke)
        drawPath(b, tint, style = stroke)
        val headLow = Path().apply {
            moveTo(w * 0.78f, h * 0.58f)
            lineTo(w * 0.92f, h * 0.70f)
            lineTo(w * 0.78f, h * 0.82f)
            close()
        }
        val headHigh = Path().apply {
            moveTo(w * 0.78f, h * 0.18f)
            lineTo(w * 0.92f, h * 0.30f)
            lineTo(w * 0.78f, h * 0.42f)
            close()
        }
        drawPath(headLow, tint)
        drawPath(headHigh, tint)
    }
}

@Composable
private fun RepeatIcon(tint: Color, iconSize: Dp, one: Boolean) {
    Box(Modifier.size(iconSize), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val top = Path().apply {
                moveTo(w * 0.18f, h * 0.46f)
                lineTo(w * 0.18f, h * 0.38f)
                quadraticBezierTo(w * 0.18f, h * 0.28f, w * 0.28f, h * 0.28f)
                lineTo(w * 0.74f, h * 0.28f)
            }
            val bottom = Path().apply {
                moveTo(w * 0.82f, h * 0.54f)
                lineTo(w * 0.82f, h * 0.62f)
                quadraticBezierTo(w * 0.82f, h * 0.72f, w * 0.72f, h * 0.72f)
                lineTo(w * 0.26f, h * 0.72f)
            }
            drawPath(top, tint, style = stroke)
            drawPath(bottom, tint, style = stroke)
            val headRight = Path().apply {
                moveTo(w * 0.72f, h * 0.16f)
                lineTo(w * 0.88f, h * 0.28f)
                lineTo(w * 0.72f, h * 0.40f)
                close()
            }
            val headLeft = Path().apply {
                moveTo(w * 0.28f, h * 0.60f)
                lineTo(w * 0.12f, h * 0.72f)
                lineTo(w * 0.28f, h * 0.84f)
                close()
            }
            drawPath(headRight, tint)
            drawPath(headLeft, tint)
        }
        if (one) {
            Text("1", color = tint, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun QueueIcon(tint: Color, iconSize: Dp) {
    Canvas(Modifier.size(iconSize)) {
        val w = this.size.width
        val h = this.size.height
        val width = w * 0.09f
        for (y in listOf(0.28f, 0.50f, 0.72f)) {
            drawLine(tint, Offset(w * 0.12f, h * y), Offset(w * 0.58f, h * y), strokeWidth = width, cap = StrokeCap.Round)
        }
        val play = Path().apply {
            moveTo(w * 0.68f, h * 0.44f)
            lineTo(w * 0.90f, h * 0.60f)
            lineTo(w * 0.68f, h * 0.76f)
            close()
        }
        drawPath(play, tint)
    }
}

@Composable
private fun LibraryIcon(tint: Color = LocalContentColor.current) {
    Canvas(Modifier.size(24.dp)) {
        val w = this.size.width
        val h = this.size.height
        drawRect(tint, topLeft = Offset(w * 0.16f, h * 0.18f), size = Size(w * 0.14f, h * 0.64f))
        drawRect(tint, topLeft = Offset(w * 0.38f, h * 0.18f), size = Size(w * 0.14f, h * 0.64f))
        val slanted = Path().apply {
            moveTo(w * 0.60f, h * 0.24f)
            lineTo(w * 0.72f, h * 0.20f)
            lineTo(w * 0.88f, h * 0.76f)
            lineTo(w * 0.76f, h * 0.80f)
            close()
        }
        drawPath(slanted, tint)
    }
}
