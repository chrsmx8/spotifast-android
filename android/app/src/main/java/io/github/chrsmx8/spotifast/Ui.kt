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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.delay

private val Green = Color(0xFF1ED760)

private val Scheme = darkColorScheme(
    primary = Green,
    onPrimary = Color.Black,
    background = Color(0xFF0E1013),
    onBackground = Color(0xFFEAEAEA),
    surface = Color(0xFF16191D),
    onSurface = Color(0xFFEAEAEA),
    surfaceVariant = Color(0xFF22262B),
    onSurfaceVariant = Color(0xFFA7ADB4),
    surfaceContainer = Color(0xFF16191D),
)

@Composable
fun SpotifastApp(vm: AppViewModel) {
    MaterialTheme(colorScheme = Scheme) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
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
        containerColor = MaterialTheme.colorScheme.background,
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
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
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
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (vm.busy) "Signing in…" else "Sign in with Spotify") }
            Text(
                "This app doesn't play audio itself. It controls Spotify on a device that is " +
                    "open and signed in, such as the Spotify app on this phone. Controlling " +
                    "playback needs Spotify Premium.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ---- main frame --------------------------------------------------------------

@Composable
private fun MainScreen(vm: AppViewModel) {
    val snackbar = remember { SnackbarHostState() }
    MessageEffect(vm, snackbar)
    BackHandler(enabled = vm.stack.isNotEmpty() || vm.showNowPlaying) { vm.back() }
    val detail = vm.stack.lastOrNull()

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            topBar = { TopBar(vm, detail) },
            bottomBar = {
                Column {
                    MiniPlayer(vm)
                    BottomTabs(vm)
                }
            },
            snackbarHost = { SnackbarHost(snackbar) },
            containerColor = MaterialTheme.colorScheme.background,
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize()) {
                if (detail != null) {
                    DetailScreen(vm, detail)
                } else if (vm.tab == Section.Library) {
                    LibraryScreen(vm)
                } else {
                    SearchScreen(vm)
                }
            }
        }
        if (vm.showNowPlaying) NowPlayingScreen(vm)
    }
    if (vm.showDevices) DevicesDialog(vm)
}

@Composable
private fun TopBar(vm: AppViewModel, detail: Detail?) {
    val title = detail?.title ?: if (vm.tab == Section.Library) "Library" else "Search"
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            if (detail != null) {
                TextButton(onClick = { vm.back() }) { Text("Back") }
            }
        },
        actions = {
            TextButton(onClick = { vm.openDevices() }) { Text("Devices") }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            titleContentColor = MaterialTheme.colorScheme.onBackground,
            actionIconContentColor = MaterialTheme.colorScheme.primary,
            navigationIconContentColor = MaterialTheme.colorScheme.primary,
        ),
    )
}

@Composable
private fun BottomTabs(vm: AppViewModel) {
    NavigationBar {
        NavigationBarItem(
            selected = vm.tab == Section.Library,
            onClick = { vm.selectTab(Section.Library) },
            icon = { Icon(Icons.Filled.Home, contentDescription = null) },
            label = { Text("Library") },
        )
        NavigationBarItem(
            selected = vm.tab == Section.Search,
            onClick = { vm.selectTab(Section.Search) },
            icon = { Icon(Icons.Filled.Search, contentDescription = null) },
            label = { Text("Search") },
        )
    }
}

// ---- library -----------------------------------------------------------------

@Composable
private fun LibraryScreen(vm: AppViewModel) {
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { vm.openLiked() }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Favorite, contentDescription = null, tint = Green)
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Liked Songs", fontWeight = FontWeight.Medium)
                    Text(
                        "Your saved songs",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        itemsIndexed(vm.playlists) { index, playlist ->
            PlaylistRow(playlist) { vm.openPlaylist(playlist) }
            if (index >= vm.playlists.size - 5) {
                LaunchedEffect(vm.playlists.size) { vm.loadMorePlaylists() }
            }
        }
        item {
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (vm.libraryLoading) CircularProgressIndicator()
                TextButton(onClick = { vm.signOut() }) { Text("Sign out") }
            }
        }
    }
}

@Composable
private fun PlaylistRow(playlist: Playlist, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(playlist.imageUrl, 56.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(playlist.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
            val detail = listOf(playlist.owner, "${playlist.total} songs")
                .filter { it.isNotEmpty() }
                .joinToString(" · ")
            Text(
                detail,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AlbumRow(album: Album, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ---- song lists --------------------------------------------------------------

@Composable
private fun DetailScreen(vm: AppViewModel, detail: Detail) {
    val playingUri = vm.player?.track?.uri
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(detail.imageUrl, 112.dp)
                Spacer(Modifier.width(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        detail.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (detail.subtitle.isNotEmpty()) {
                        Text(
                            detail.subtitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Button(onClick = { vm.playDetail(detail) }, enabled = detail.tracks.isNotEmpty()) {
                        Text("Play")
                    }
                }
            }
        }
        itemsIndexed(detail.tracks) { index, track ->
            TrackRow(track, current = track.uri == playingUri) { vm.playFromDetail(detail, index) }
            if (index >= detail.tracks.size - 5) {
                LaunchedEffect(detail.tracks.size) { vm.loadMoreDetail(detail) }
            }
        }
        item {
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (detail.loading) CircularProgressIndicator()
                val error = detail.error
                if (error != null) {
                    Text(error, color = MaterialTheme.colorScheme.error)
                } else if (!detail.loading && detail.tracks.isEmpty()) {
                    Text("No songs here.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun TrackRow(track: Track, current: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .alpha(if (track.playable) 1f else 0.5f)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(track.imageUrl, 48.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                track.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.Medium,
                color = if (current) Green else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                track.artists,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            formatTime(track.durationMs),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---- search ------------------------------------------------------------------

@Composable
private fun SearchScreen(vm: AppViewModel) {
    val results = vm.results
    val playingUri = vm.player?.track?.uri
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = vm.query,
            onValueChange = { vm.query = it },
            label = { Text("Songs, albums, playlists") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { vm.search() }),
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        )
        if (vm.searching) {
            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        if (results != null) {
            if (results.isEmpty && !vm.searching) {
                Text(
                    "Nothing found.",
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LazyColumn(Modifier.fillMaxSize()) {
                if (results.tracks.isNotEmpty()) {
                    item { SectionTitle("Songs") }
                    itemsIndexed(results.tracks) { _, track ->
                        TrackRow(track, current = track.uri == playingUri) { vm.playTrack(track) }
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
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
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

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth().clickable { vm.showNowPlaying = true },
    ) {
        Column {
            Row(
                Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(track.imageUrl, 44.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(track.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                    val where = player.device?.name
                    Text(
                        if (where != null) "${track.artists} · $where" else track.artists,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { vm.previous() }) { PreviousIcon() }
                IconButton(onClick = { vm.togglePlay() }) {
                    if (player.isPlaying) PauseIcon() else PlayIcon()
                }
                IconButton(onClick = { vm.next() }) { NextIcon() }
            }
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = Green,
                trackColor = MaterialTheme.colorScheme.surface,
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
        }
    }
}

@Composable
private fun NowPlayingScreen(vm: AppViewModel) {
    val player = vm.player
    val track = player?.track
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        if (player == null || track == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                TextButton(onClick = { vm.showNowPlaying = false }) { Text("Nothing is playing. Close") }
            }
            return@Surface
        }
        val now = rememberNow(player.isPlaying)
        val duration = track.durationMs.coerceAtLeast(1L)
        val progress = player.progressNow(now)
        var dragging by remember { mutableStateOf<Float?>(null) }

        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { vm.showNowPlaying = false }) { Text("Close") }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { vm.openDevices() }) {
                    Text(player.device?.name ?: "Devices", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        formatTime((dragging ?: progress.toFloat()).toLong()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        formatTime(track.durationMs),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { vm.toggleShuffle() }) {
                    Text(
                        "Shuffle",
                        color = if (player.shuffle) Green else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (player.shuffle) FontWeight.Bold else FontWeight.Normal,
                    )
                }
                IconButton(onClick = { vm.previous() }, modifier = Modifier.size(56.dp)) {
                    PreviousIcon(iconSize = 32.dp)
                }
                Box(
                    Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(Green)
                        .clickable { vm.togglePlay() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (player.isPlaying) {
                        PauseIcon(tint = Color.Black, iconSize = 34.dp)
                    } else {
                        PlayIcon(tint = Color.Black, iconSize = 34.dp)
                    }
                }
                IconButton(onClick = { vm.next() }, modifier = Modifier.size(56.dp)) {
                    NextIcon(iconSize = 32.dp)
                }
                Spacer(Modifier.width(64.dp))
            }
        }
    }
}

@Composable
private fun DevicesDialog(vm: AppViewModel) {
    AlertDialog(
        onDismissRequest = { vm.showDevices = false },
        title = { Text("Devices") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (vm.devices.isEmpty()) {
                    Text(
                        "No devices found. Open Spotify on a phone, computer or speaker, " +
                            "then refresh.",
                    )
                }
                for (device in vm.devices) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(enabled = device.id != null) { vm.transferTo(device) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                device.name,
                                fontWeight = FontWeight.Medium,
                                color = if (device.isActive) Green else MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                if (device.isActive) "${device.type} · playing here" else device.type,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { vm.showDevices = false }) { Text("Close") } },
        dismissButton = { TextButton(onClick = { vm.refreshDevices() }) { Text("Refresh") } },
    )
}

// ---- small pieces ------------------------------------------------------------

@Composable
private fun Cover(url: String?, size: Dp) {
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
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

// Transport icons are drawn by hand, so the app needs no icon library.

@Composable
private fun PlayIcon(tint: Color = MaterialTheme.colorScheme.onSurface, iconSize: Dp = 24.dp) {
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
private fun PauseIcon(tint: Color = MaterialTheme.colorScheme.onSurface, iconSize: Dp = 24.dp) {
    Canvas(Modifier.size(iconSize)) {
        val w = this.size.width
        val h = this.size.height
        val bar = Size(w * 0.2f, h * 0.7f)
        drawRect(tint, topLeft = Offset(w * 0.2f, h * 0.15f), size = bar)
        drawRect(tint, topLeft = Offset(w * 0.6f, h * 0.15f), size = bar)
    }
}

@Composable
private fun NextIcon(tint: Color = MaterialTheme.colorScheme.onSurface, iconSize: Dp = 24.dp) {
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
private fun PreviousIcon(tint: Color = MaterialTheme.colorScheme.onSurface, iconSize: Dp = 24.dp) {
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
