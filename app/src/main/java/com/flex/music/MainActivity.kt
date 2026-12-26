package com.flex.music

import com.flex.music.lyrics.LocalLyricsPanel

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.graphics.graphicsLayer
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.invisibleToUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sin
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.Player

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent { FlexApp() }
    }
}

private val Background = Color(0xFF101716)
private val Surface = Color(0xFF192322)
private val SurfaceHigh = Color(0xFF243330)
private val Ink = Color(0xFFE8F0EB)
private val Muted = Color(0xFFB2C3BA)

@Composable
private fun FlexTheme(accent: Accent, content: @Composable () -> Unit) {
    // Updating three theme colors per frame invalidated the whole app.
    // A single palette change preserves fast, localized motion elsewhere.
    val scheme = remember(accent) {
        val primary = if (accent == Accent.MINT) Color(0xFFB7F3CF) else Color(0xFFD7C8FF)
        darkColorScheme(
            primary = primary,
            onPrimary = if (accent == Accent.MINT) Color(0xFF103C2B) else Color(0xFF362557),
            primaryContainer = if (accent == Accent.MINT) Color(0xFF28493C) else Color(0xFF45375E),
            onPrimaryContainer = primary, background = Background, onBackground = Ink,
            surface = Surface, onSurface = Ink, surfaceVariant = SurfaceHigh, onSurfaceVariant = Muted,
            outline = Color(0xFF61766B), secondary = Muted
        )
    }
    val typography = remember { Typography() }
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}

private enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home), SEARCH("Search", Icons.Rounded.Search),
    LIBRARY("Library", Icons.Rounded.LibraryMusic), SETTINGS("Settings", Icons.Rounded.Settings)
}
private data class Collection(val kind: String, val id: String = "")

// A stable destination is important: outgoing screens must keep their own data
// while the incoming screen animates in.
private sealed interface FlexDestination {
    data class Browse(val tab: Tab) : FlexDestination
    data class Detail(val collection: Collection) : FlexDestination
}

private fun FlexDestination.stateKey(): String = when (this) {
    is FlexDestination.Browse -> "tab:${tab.name}"
    is FlexDestination.Detail -> "collection:${collection.kind}:${collection.id}"
}

@Composable
private fun Modifier.pressFeedback(onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = tween(110, easing = FastOutSlowInEasing),
        label = "Press feedback"
    )
    return graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick)
}

@Composable
private fun PlayPauseGlyph(playing: Boolean, size: androidx.compose.ui.unit.Dp) {
    AnimatedContent(targetState = playing, transitionSpec = {
        (fadeIn(tween(150)) + scaleIn(tween(180), initialScale = .76f)) togetherWith
            (fadeOut(tween(100)) + scaleOut(tween(140), targetScale = .76f))
    }, label = "Play pause icon") { isPlaying ->
        Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            if (isPlaying) "Pause" else "Play", Modifier.size(size))
    }
}

@Composable
private fun NavGlyph(tab: Tab, selected: Boolean) {
    val scale by animateFloatAsState(if (selected) 1.06f else 1f,
        tween(150, easing = FastOutSlowInEasing),
        label = "Navigation icon")
    Icon(tab.icon, contentDescription = tab.label, modifier = Modifier.graphicsLayer {
        scaleX = scale; scaleY = scale
    })
}

@Composable
private fun PlayingIndicator(playing: Boolean, visible: Boolean) {
    val tint = MaterialTheme.colorScheme.primary
    if (playing && visible) {
        // One animated value is read in Canvas drawing only: no list allocation,
        // recomposition or layout on each animation frame.
        val transition = rememberInfiniteTransition(label = "Playback indicator")
        val phase = transition.animateFloat(0f, 6.283185f,
            animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "Bar phase")
        Canvas(Modifier.size(19.dp, 18.dp)) {
            repeat(3) { index ->
                val fraction = .55f + .36f * sin(phase.value + index * 2.09f)
                val height = size.height * fraction
                val width = size.width / 6f
                drawRoundRect(tint, Offset(index * (size.width - width) / 2f, size.height - height),
                    Size(width, height), CornerRadius(width / 2f))
            }
        }
    } else if (playing) {
        Icon(Icons.Rounded.Equalizer, null, Modifier.size(18.dp), tint = tint)
    } else {
        Icon(Icons.Rounded.Pause, "Paused", Modifier.size(18.dp), tint = tint)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FlexApp(vm: FlexViewModel = viewModel()) {
    val library by vm.library.collectAsStateWithLifecycle()
    val playback by vm.playback.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.HOME.name) }
    var musicSearchMode by rememberSaveable { mutableStateOf("popular") }
    var collectionKind by rememberSaveable { mutableStateOf<String?>(null) }
    var collectionId by rememberSaveable { mutableStateOf("") }
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    var showQueue by rememberSaveable { mutableStateOf(false) }
    var lyricsTrack by remember { mutableStateOf<Track?>(null) }
    var playlistDialog by remember { mutableStateOf(false) }
    var addTrack by remember { mutableStateOf<Track?>(null) }
    var selectedTrack by remember { mutableStateOf<Track?>(null) }
    var deletePlaylist by remember { mutableStateOf<FlexPlaylist?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val screenState = rememberSaveableStateHolder()
    val destination: FlexDestination = when {
        collectionKind != null -> FlexDestination.Detail(Collection(collectionKind.orEmpty(), collectionId))
        else -> FlexDestination.Browse(Tab.valueOf(tab))
    }

    val requestPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.refresh() }
    val importFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { vm.importFiles(it) }
    val scan: () -> Unit = { if (vm.hasPermission()) vm.refresh() else requestPermission.launch(audioPermission()) }
    val importAudio: () -> Unit = { importFiles.launch(arrayOf("audio/*")) }
    val openCollection: (Collection) -> Unit = { collectionKind = it.kind; collectionId = it.id }
    val backCollection: () -> Unit = { collectionKind = null; collectionId = "" }
    val playTrack: (List<Track>, Int) -> Unit = { tracks, index -> vm.play(tracks, index) }

    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); vm.clearMessage() }
    }
    LaunchedEffect(playback.track?.id) {
        if (lyricsTrack?.id != playback.track?.id) lyricsTrack = null
    }
    BackHandler(lyricsTrack != null || showQueue || showPlayer || collectionKind != null) {
        when {
            lyricsTrack != null -> lyricsTrack = null
            showQueue -> showQueue = false
            showPlayer -> showPlayer = false
            else -> backCollection()
        }
    }

    FlexTheme(library.accent) {
        Box(Modifier.fillMaxSize()) {
            // The browse surface retains its size and scroll position while the
            // player slides over it; the nav bar no longer changes its measured
            // height on every frame of the player expansion.
            Scaffold(
                modifier = if (showPlayer) Modifier.clearAndSetSemantics { invisibleToUser() } else Modifier,
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { if (!showPlayer) SnackbarHost(snackbar) },
                bottomBar = {
                    Column {
                        if (playback.track != null) {
                            MiniPlayer(playback, vm.position, showPlayer, vm::togglePlay, vm::next) { showPlayer = true }
                        }
                        NavigationBar(containerColor = Background, tonalElevation = 0.dp) {
                            Tab.entries.forEach { item ->
                                NavigationBarItem(selected = tab == item.name, onClick = {
                                    tab = item.name; backCollection()
                                }, icon = { NavGlyph(item, tab == item.name) },
                                    label = { Text(item.label, fontSize = 11.sp) },
                                    colors = NavigationBarItemDefaults.colors(
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        unselectedTextColor = Muted, unselectedIconColor = Muted
                                    ))
                            }
                        }
                    }
                }
            ) { padding ->
                AnimatedContent(
                    targetState = destination,
                    modifier = Modifier.padding(padding).fillMaxSize(),
                    transitionSpec = {
                        val direction = when {
                            targetState is FlexDestination.Detail -> 1
                            initialState is FlexDestination.Detail -> -1
                            else -> {
                                val from = (initialState as FlexDestination.Browse).tab.ordinal
                                val to = (targetState as FlexDestination.Browse).tab.ordinal
                                if (to >= from) 1 else -1
                            }
                        }
                        // Short, subtle translation; the outgoing list stops
                        // drawing quickly and the incoming screen eases to rest.
                        ((slideInHorizontally(tween(190, easing = FastOutSlowInEasing)) { direction * it / 20 }
                            + fadeIn(tween(160))) togetherWith fadeOut(tween(90))).using(null)
                    },
                    label = "Lightweight screen navigation"
                ) { screen ->
                    screenState.SaveableStateProvider(screen.stateKey()) {
                        Box(Modifier.fillMaxSize().background(Background)) {
                            when (screen) {
                                is FlexDestination.Detail -> {
                                    val collection = screen.collection
                                    val kind = collection.kind
                                    val resolved = remember(collection, library.catalog, library.likes, library.recents, library.playlists) {
                                        resolveCollection(collection, library)
                                    }
                                    CollectionScreen(resolved.first, resolved.second, playback.track?.id,
                                        onBack = backCollection, onPlay = { tracks, shuffle -> vm.play(tracks, shuffle = shuffle) },
                                        onTrack = playTrack, onMenu = { selectedTrack = it },
                                        onDelete = if (kind == "playlist") ({ library.playlists.find { it.id == collection.id }?.let { deletePlaylist = it } }) else null,
                                        onRemove = if (kind == "playlist") ({ vm.removeFromPlaylist(collection.id, it) }) else null)
                                }
                                is FlexDestination.Browse -> when (screen.tab) {
                                    Tab.HOME -> HomeScreen(library, playback.track?.id, importAudio, scan, openCollection, playTrack,
                                        onOnline = { musicSearchMode = "popular"; tab = Tab.SEARCH.name; backCollection() }) { selectedTrack = it }
                                    Tab.SEARCH -> SearchScreen(library, playback.track?.id, vm, musicSearchMode, { musicSearchMode = it },
                                        openCollection, playTrack) { selectedTrack = it }
                                    Tab.LIBRARY -> LibraryScreen(library, importAudio, { playlistDialog = true }, openCollection)
                                    Tab.SETTINGS -> SettingsScreen(library, scan, importAudio, vm::setAccent)
                                }
                            }
                        }
                    }
                }
            }
            AnimatedVisibility(
                visible = showPlayer,
                modifier = Modifier.fillMaxSize(),
                enter = slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it },
                exit = slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { it },
                label = "Full screen player"
            ) {
                // The opaque player has fixed bounds; pointer input stops taps
                // in blank areas from falling through to the library.
                Box(Modifier.fillMaxSize().background(Background)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }) {
                    PlayerScreen(playback, library.likes, vm,
                        onBack = { showPlayer = false }, onQueue = { showQueue = true }, onAdd = { addTrack = it },
                        onLyrics = { lyricsTrack = it })
                    if (showPlayer) SnackbarHost(snackbar,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 10.dp, vertical = 8.dp))
                }
            }
        }

        lyricsTrack?.let { track ->
            if (track.id == playback.track?.id) {
                ModalBottomSheet(onDismissRequest = { lyricsTrack = null },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
                    key(track.id) { LocalLyricsPanel(track, vm.position, vm::seek) }
                }
            }
        }
        selectedTrack?.let { track ->
            ModalBottomSheet(onDismissRequest = { selectedTrack = null }) {
                Row(Modifier.padding(horizontal = 24.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Artwork(track, Modifier.size(64.dp))
                    Spacer(Modifier.width(16.dp))
                    Column { Text(track.title, style = MaterialTheme.typography.titleLarge); Text(track.artist, color = Muted) }
                }
                MenuAction(if (track.id in library.likes) "Remove from liked songs" else "Like song",
                    if (track.id in library.likes) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder) {
                    vm.toggleLike(track); selectedTrack = null
                }
                MenuAction("Add to queue", Icons.Rounded.QueueMusic) { vm.addToQueue(track); selectedTrack = null }
                MenuAction("Add to playlist", Icons.Rounded.PlaylistAdd) { addTrack = track; selectedTrack = null }
                Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
            }
        }
        addTrack?.let { track ->
            ModalBottomSheet(onDismissRequest = { addTrack = null }) {
                Text("Add to playlist", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(24.dp))
                MenuAction("New playlist", Icons.Rounded.Add) { playlistDialog = true }
                LazyColumn(Modifier.heightIn(max = 300.dp)) {
                    items(library.playlists, key = { it.id }) { playlist ->
                        MenuAction(playlist.name, Icons.Rounded.PlaylistPlay) { vm.addToPlaylist(playlist.id, track); addTrack = null }
                    }
                }
                Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
            }
        }
        if (playlistDialog) {
            var name by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { playlistDialog = false },
                title = { Text("New playlist") },
                text = { OutlinedTextField(value = name, onValueChange = { name = it.take(80) }, singleLine = true,
                    label = { Text("Playlist name") }) },
                confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = {
                    vm.createPlaylist(name, addTrack); addTrack = null; playlistDialog = false
                }) { Text("Create") } },
                dismissButton = { TextButton(onClick = { playlistDialog = false }) { Text("Cancel") } }
            )
        }
        deletePlaylist?.let { playlist ->
            AlertDialog(onDismissRequest = { deletePlaylist = null }, title = { Text("Delete playlist?") },
                text = { Text("“${playlist.name}” will be removed. Your audio files will not be deleted.") },
                confirmButton = { TextButton(onClick = { vm.deletePlaylist(playlist.id); deletePlaylist = null; backCollection() }) { Text("Delete") } },
                dismissButton = { TextButton(onClick = { deletePlaylist = null }) { Text("Cancel") } })
        }
        if (showQueue) {
            ModalBottomSheet(onDismissRequest = { showQueue = false }) {
                Text("Play queue", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(24.dp))
                if (playback.queue.isEmpty()) Text("Your queue is empty.", Modifier.padding(24.dp), color = Muted)
                LazyColumn(Modifier.heightIn(max = 460.dp)) {
                    itemsIndexed(playback.queue) { index, track ->
                        TrackRow(track, index == playback.index, { vm.playQueueIndex(index) }, null)
                    }
                }
                Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
            }
        }
    }
}

private fun resolveCollection(collection: Collection, state: LibraryState): Pair<String, List<Track>> {
    val byId = state.byId
    return when (collection.kind) {
        "likes" -> "Liked songs" to state.tracks.filter { it.id in state.likes }
        "recent" -> "Recently played" to state.recents.mapNotNull(byId::get)
        "album" -> state.albums.find { it.key == collection.id }?.let { it.name to it.tracks } ?: ("Album" to emptyList())
        "playlist" -> state.playlists.find { it.id == collection.id }?.let { it.name to it.trackIds.mapNotNull(byId::get) } ?: ("Playlist" to emptyList())
        else -> "All songs" to state.tracks
    }
}

@Composable
private fun TopTitle(title: String, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-1.5).sp, color = Ink, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
private fun SectionTitle(title: String, action: String? = null, onClick: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 16.dp, top = 18.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (action != null && onClick != null) TextButton(onClick = onClick) { Text(action) }
    }
}

@Composable
private fun HomeScreen(state: LibraryState, current: String?, onImport: () -> Unit, onScan: () -> Unit,
    openCollection: (Collection) -> Unit, onTrack: (List<Track>, Int) -> Unit, onOnline: () -> Unit, onMenu: (Track) -> Unit) {
    val albums = state.albums
    val byId = state.byId
    val recent = state.recents.mapNotNull(byId::get)
    Column {
        TopTitle("flex.") {
            OutlinedIconButton(onClick = onImport, modifier = Modifier.size(44.dp)) { Icon(Icons.Rounded.Add, "Import music") }
        }
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(contentPadding = PaddingValues(bottom = 18.dp)) {
            item {
                Column(
                    Modifier.padding(horizontal = 22.dp, vertical = 8.dp).fillMaxWidth()
                        .clip(RoundedCornerShape(30.dp))
                        .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primaryContainer, SurfaceHigh)))
                        .padding(22.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Headphones, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("Your music", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(if (state.tracks.isEmpty()) "Browse music online or bring your audio files into Flex." else "${state.tracks.size} songs · ${albums.size} albums",
                        color = Muted, style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onImport, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                            Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Import files")
                        }
                        OutlinedButton(onClick = onScan) { Text("Scan device") }
                    }
                    TextButton(onClick = onOnline, contentPadding = PaddingValues(horizontal = 0.dp)) {
                        Icon(Icons.Rounded.Search, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp)); Text("Browse online music")
                    }
                }
            }
            if (recent.isNotEmpty()) {
                item { SectionTitle("Recently played", "See all") { openCollection(Collection("recent")) } }
                items(recent.take(4), key = { "recent:${it.id}" }) { track ->
                    TrackRow(track, current == track.id, { onTrack(recent, recent.indexOf(track)) }, { onMenu(track) })
                }
            }
            if (albums.isNotEmpty()) {
                item { SectionTitle("Your albums") }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 22.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(albums, key = { it.key }) { album ->
                            AlbumCard(album) { openCollection(Collection("album", album.key)) }
                        }
                    }
                }
                item { SectionTitle("All songs", "See all") { openCollection(Collection("all")) } }
                items(state.tracks.take(10), key = { "all:${it.id}" }) { track ->
                    TrackRow(track, current == track.id, { onTrack(state.tracks, state.tracks.indexOf(track)) }, { onMenu(track) })
                }
            } else if (!state.loading) item { EmptyPanel("No songs yet", "Browse online or import audio files to start listening.", Icons.Rounded.MusicNote) }
        }
    }
}

@Composable
private fun AlbumCard(album: Album, onClick: () -> Unit) {
    Column(Modifier.width(148.dp).clip(RoundedCornerShape(18.dp)).pressFeedback(onClick)) {
        Artwork(album.tracks.firstOrNull(), Modifier.fillMaxWidth().aspectRatio(1f), corner = 18, sizeHint = 480)
        Spacer(Modifier.height(9.dp))
        Text(album.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
        Text(album.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun SearchScreen(state: LibraryState, current: String?, vm: FlexViewModel, mode: String,
    setMode: (String) -> Unit, onCollection: (Collection) -> Unit,
    onTrack: (List<Track>, Int) -> Unit, onMenu: (Track) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        TopTitle("Search")
        Row(Modifier.padding(horizontal = 22.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilterChip(selected = mode == "popular", onClick = { setMode("popular") }, label = { Text("Songs") })
            FilterChip(selected = mode == "open", onClick = { setMode("open") }, label = { Text("Open music") })
            FilterChip(selected = mode == "library", onClick = { setMode("library") }, label = { Text("Library") })
        }
        when (mode) {
            "open" -> OnlineSearchPanel(vm, current) { onTrack(listOf(it), 0) }
            "library" -> LibrarySearchResults(state, current, onCollection, onTrack, onMenu)
            else -> PopularSearchPanel(vm)
        }
    }
}

@Composable
private fun LibrarySearchResults(state: LibraryState, current: String?, onCollection: (Collection) -> Unit,
    onTrack: (List<Track>, Int) -> Unit, onMenu: (Track) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    // Filter and group large libraries off the main thread, cancelling old
    // searches when the user types another character.
    val found by produceState(
        initialValue = if (query.isBlank()) state.catalog else MusicCatalog.EMPTY,
        key1 = state.catalog, key2 = query
    ) {
        if (query.isBlank()) value = state.catalog
        else {
            delay(80)
            value = withContext(Dispatchers.Default) { catalogOf(searchTracks(state.tracks, query)) }
        }
    }
    val results = found.tracks
    val albums = found.albums
    Column {
        SearchBox(query, { query = it }, "Saved songs, artists, albums")
        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
            if (results.isEmpty()) item { EmptyPanel(if (query.isBlank()) "Your library is empty" else "No matches",
                if (query.isBlank()) "Import music from Home first." else "Try a different name.", Icons.Rounded.Search) }
            else {
                item { SectionTitle(if (query.isBlank()) "Browse albums" else "Albums") }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 22.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(albums, key = { it.key }) { album -> AlbumCard(album) { onCollection(Collection("album", album.key)) } }
                    }
                }
                item { SectionTitle("Songs (${results.size})") }
                itemsIndexed(results, key = { _, t -> t.id }) { index, track ->
                    TrackRow(track, current == track.id, { onTrack(results, index) }, { onMenu(track) })
                }
            }
        }
    }
}

@Composable
private fun SearchBox(query: String, update: (String) -> Unit, placeholder: String) {
    OutlinedTextField(value = query, onValueChange = update,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp),
        singleLine = true, shape = RoundedCornerShape(19.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        placeholder = { Text(placeholder) }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
        trailingIcon = if (query.isNotEmpty()) ({ IconButton(onClick = { update("") }) { Icon(Icons.Rounded.Close, "Clear search") } }) else null)
}

@Composable
private fun LibraryScreen(state: LibraryState, onImport: () -> Unit, create: () -> Unit, open: (Collection) -> Unit) {
    Column {
        TopTitle("Library") { OutlinedIconButton(onClick = create) { Icon(Icons.Rounded.Add, "Create playlist") } }
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Column(Modifier.padding(horizontal = 22.dp).clip(RoundedCornerShape(24.dp)).background(Surface)) {
                    LibraryRow("Liked songs", "${state.likes.count { id -> state.byId.containsKey(id) }} songs", Icons.Rounded.Favorite) { open(Collection("likes")) }
                    LibraryRow("Recently played", "Listening history", Icons.Rounded.History) { open(Collection("recent")) }
                    LibraryRow("All songs", "${state.tracks.size} saved songs", Icons.Rounded.Folder) { open(Collection("all")) }
                }
            }
            item { SectionTitle("Your playlists", "New", create) }
            if (state.playlists.isEmpty()) item {
                EmptyPanel("Make it yours", "Create a playlist to group your favorite songs.", Icons.Rounded.PlaylistAdd)
            }
            items(state.playlists, key = { it.id }) { playlist ->
                Box(Modifier.padding(horizontal = 22.dp, vertical = 4.dp).clip(RoundedCornerShape(20.dp)).background(Surface)) {
                    LibraryRow(playlist.name, "${playlist.trackIds.count { id -> state.byId.containsKey(id) }} songs", Icons.Rounded.PlaylistPlay) {
                        open(Collection("playlist", playlist.id))
                    }
                }
            }
            item {
                TextButton(onClick = onImport, modifier = Modifier.padding(start = 20.dp, top = 8.dp)) {
                    Icon(Icons.Rounded.NoteAdd, null); Spacer(Modifier.width(8.dp)); Text("Import more music")
                }
            }
        }
    }
}

@Composable
private fun LibraryRow(title: String, subtitle: String, icon: ImageVector, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().pressFeedback(onClick).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center) { Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp)) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = Muted)
    }
}

@Composable
private fun CollectionScreen(title: String, tracks: List<Track>, current: String?, onBack: () -> Unit,
    onPlay: (List<Track>, Boolean) -> Unit, onTrack: (List<Track>, Int) -> Unit, onMenu: (Track) -> Unit,
    onDelete: (() -> Unit)?, onRemove: ((Track) -> Unit)?) {
    var query by rememberSaveable(title) { mutableStateOf("") }
    var order by rememberSaveable(title) { mutableStateOf(SortOrder.DEFAULT.name) }
    val shown by produceState(initialValue = tracks, key1 = tracks, key2 = query, key3 = order) {
        if (query.isNotBlank()) delay(80)
        value = withContext(Dispatchers.Default) { sortTracks(searchTracks(tracks, query), SortOrder.valueOf(order)) }
    }
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Back") }
            Spacer(Modifier.weight(1f))
            if (onDelete != null) IconButton(onClick = onDelete) { Icon(Icons.Rounded.DeleteOutline, "Delete playlist") }
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 18.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Artwork(tracks.firstOrNull(), Modifier.size(116.dp), 28, sizeHint = 384)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(6.dp))
                        Text("${tracks.size} songs", color = Muted)
                    }
                }
                Row(Modifier.padding(horizontal = 22.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { onPlay(shown, false) }, enabled = shown.isNotEmpty(), modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text("Play")
                    }
                    OutlinedButton(onClick = { onPlay(shown, true) }, enabled = shown.isNotEmpty(), modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Shuffle, null); Spacer(Modifier.width(6.dp)); Text("Shuffle")
                    }
                }
                SearchBox(query, { query = it }, "Search in collection")
                Row(Modifier.padding(horizontal = 22.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    SortOrder.entries.forEach { sort ->
                        FilterChip(selected = order == sort.name, onClick = { order = sort.name }, label = { Text(sort.label) })
                    }
                }
            }
            if (shown.isEmpty()) item { EmptyPanel(if (query.isBlank()) "No songs yet" else "No matches", "Songs in this collection appear here.", Icons.Rounded.MusicNote) }
            itemsIndexed(shown, key = { _, t -> t.id }) { index, track ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { TrackRow(track, current == track.id, { onTrack(shown, index) }, { onMenu(track) }) }
                    if (onRemove != null) IconButton(onClick = { onRemove(track) }, modifier = Modifier.padding(end = 6.dp)) {
                        Icon(Icons.Rounded.RemoveCircleOutline, "Remove from playlist")
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackRow(track: Track, isCurrent: Boolean, onClick: () -> Unit, onMenu: (() -> Unit)?) {
    val rowColor = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else Surface
    val titleColor = if (isCurrent) MaterialTheme.colorScheme.primary else Ink
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp)
        .clip(RoundedCornerShape(17.dp)).background(rowColor)
        .pressFeedback(onClick).padding(start = 9.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Artwork(track, Modifier.size(51.dp), 13)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(track.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = titleColor)
            Text(track.artist + if (track.online != null) " · Online" else "", color = Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (track.durationMs > 0) Text(formatTime(track.durationMs), color = Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(start = 5.dp))
        if (onMenu != null) IconButton(onClick = onMenu) { Icon(Icons.Rounded.MoreVert, "Options for ${track.title}", tint = Muted) }
        else Spacer(Modifier.width(10.dp))
    }
}

@Composable
private fun EmptyPanel(title: String, detail: String, image: ImageVector) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(62.dp).clip(CircleShape).background(SurfaceHigh), contentAlignment = Alignment.Center) {
            Icon(image, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(detail, color = Muted, style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
private fun MiniPlayer(state: PlaybackState, positions: StateFlow<Long>, hidden: Boolean, toggle: () -> Unit, next: () -> Unit, open: () -> Unit) {
    val track = state.track ?: return
    Column(Modifier.padding(horizontal = 12.dp, vertical = 5.dp).clip(RoundedCornerShape(19.dp)).background(SurfaceHigh)) {
        Row(Modifier.fillMaxWidth().clickable(onClick = open).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Artwork(track, Modifier.size(48.dp), 12)
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(track.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (state.buffering) "Buffering…" else track.artist, style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            PlayingIndicator(state.playing, visible = !hidden)
            IconButton(onClick = toggle, colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.primary)) {
                PlayPauseGlyph(state.playing || state.buffering, 24.dp)
            }
            IconButton(onClick = next) { Icon(Icons.Rounded.SkipNext, "Next") }
        }
        if (state.buffering && !hidden) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
        else if (state.duration > 0) {
            if (!hidden) MiniProgress(track.id, positions, state.duration, state.playing)
            else Spacer(Modifier.height(2.dp))
        }
    }
}

@Composable
private fun MiniProgress(trackId: String, positions: StateFlow<Long>, duration: Long, playing: Boolean) {
    val position by positions.collectAsStateWithLifecycle()
    val target = position.toFloat().coerceIn(0f, duration.toFloat())
    val smooth = remember(trackId) { Animatable(target) }
    LaunchedEffect(target, playing) {
        if (!playing || abs(target - smooth.value) > 1500f) smooth.snapTo(target)
        else smooth.animateTo(target, tween(230, easing = LinearEasing))
    }
    LinearProgressIndicator(progress = { (smooth.value / duration.toFloat()).coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().height(2.dp), color = MaterialTheme.colorScheme.primary, trackColor = SurfaceHigh)
}

@Composable
private fun PlayerSeekBar(trackId: String, duration: Long, playing: Boolean, positions: StateFlow<Long>, seek: (Long) -> Unit) {
    // Only this small subtree observes the playback clock, not the album art,
    // playlist, screen transition or navigation bar.
    val position by positions.collectAsStateWithLifecycle()
    val max = duration.coerceAtLeast(1L).toFloat()
    val target = position.toFloat().coerceIn(0f, max)
    val smooth = remember(trackId) { Animatable(target) }
    var scrub by remember(trackId) { mutableStateOf<Float?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(target, playing) {
        if (!playing || abs(target - smooth.value) > 1500f) smooth.snapTo(target)
        else smooth.animateTo(target, tween(230, easing = LinearEasing))
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 25.dp, vertical = 6.dp)) {
        Slider(value = (scrub ?: smooth.value).coerceIn(0f, max), onValueChange = { scrub = it },
            onValueChangeFinished = {
                scrub?.let { value ->
                    scope.launch {
                        smooth.snapTo(value)
                        seek(value.toLong())
                        scrub = null
                    }
                }
            }, valueRange = 0f..max, enabled = duration > 0)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val elapsed = (scrub?.toLong() ?: position) / 1000
            val elapsedText = remember(elapsed) { formatTime(elapsed * 1000) }
            val durationText = remember(duration) { formatTime(duration) }
            Text(elapsedText, color = Muted, style = MaterialTheme.typography.labelMedium)
            Text(durationText, color = Muted, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun PlayerScreen(state: PlaybackState, likes: Set<String>, vm: FlexViewModel,
    onBack: () -> Unit, onQueue: () -> Unit, onAdd: (Track) -> Unit, onLyrics: (Track) -> Unit) {
    val track = state.track
    val coverScale by animateFloatAsState(if (state.playing) 1f else .94f,
        tween(200, easing = FastOutSlowInEasing), label = "Player artwork scale")
    val playRadius by animateDpAsState(if (state.playing) 26.dp else 41.dp,
        tween(180, easing = FastOutSlowInEasing), label = "Play button shape")
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.KeyboardArrowDown, "Minimize player") }
            Text("Now playing", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), color = Muted,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            IconButton(onClick = onQueue) { Icon(Icons.Rounded.QueueMusic, "Play queue") }
        }
        if (track == null) {
            EmptyPanel("Nothing playing", "Choose any song from your library.", Icons.Rounded.Headphones)
            return@Column
        }
        LazyColumn(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Box(Modifier.fillMaxWidth().padding(horizontal = 29.dp, vertical = 14.dp), contentAlignment = Alignment.Center) {
                    Crossfade(targetState = track,
                        modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth().aspectRatio(1f).graphicsLayer {
                            scaleX = coverScale; scaleY = coverScale
                        }, animationSpec = tween(200), label = "Album artwork") { artworkTrack ->
                        Artwork(artworkTrack, Modifier.fillMaxSize(), 32, sizeHint = 960)
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        if (track.album != "Unknown album") Text(track.album, style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(4.dp))
                        Text(track.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(track.artist, color = Muted, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    val liked = track.id in likes
                    val heartScale by animateFloatAsState(if (liked) 1.18f else 1f,
                        tween(160, easing = FastOutSlowInEasing), label = "Favorite feedback")
                    IconButton(onClick = { vm.toggleLike(track) }) {
                        Crossfade(targetState = liked, animationSpec = tween(150), label = "Favorite icon") { isLiked ->
                            Icon(if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                if (isLiked) "Unlike song" else "Like song", tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.graphicsLayer { scaleX = heartScale; scaleY = heartScale })
                        }
                    }
                }
            }
            if (state.buffering) item("buffering") {
                Column(Modifier.fillMaxWidth().padding(horizontal = 26.dp)) {
                    Text("Buffering…", color = Muted, style = MaterialTheme.typography.labelSmall)
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 5.dp))
                }
            }
            item("seekbar") { PlayerSeekBar(track.id, state.duration, state.playing, vm.position, vm::seek) }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = vm::toggleShuffle) {
                        Icon(Icons.Rounded.Shuffle, if (state.shuffle) "Shuffle on" else "Shuffle off",
                            tint = if (state.shuffle) MaterialTheme.colorScheme.primary else Muted)
                    }
                    IconButton(onClick = vm::previous) { Icon(Icons.Rounded.SkipPrevious, "Previous", Modifier.size(34.dp)) }
                    FilledIconButton(onClick = vm::togglePlay, modifier = Modifier.size(82.dp), shape = RoundedCornerShape(playRadius)) {
                        PlayPauseGlyph(state.playing || state.buffering, 43.dp)
                    }
                    IconButton(onClick = vm::next) { Icon(Icons.Rounded.SkipNext, "Next", Modifier.size(34.dp)) }
                    IconButton(onClick = vm::cycleRepeat) {
                        Icon(if (state.repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            when (state.repeat) { Player.REPEAT_MODE_ONE -> "Repeat one"; Player.REPEAT_MODE_ALL -> "Repeat all"; else -> "Repeat off" },
                            tint = if (state.repeat != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary else Muted)
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 26.dp).clip(RoundedCornerShape(22.dp)).background(Surface)
                    .padding(8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    TextButton(onClick = { onAdd(track) }) {
                        Icon(Icons.Rounded.PlaylistAdd, null); Spacer(Modifier.width(6.dp)); Text("Add")
                    }
                    TextButton(onClick = onQueue) {
                        Icon(Icons.Rounded.QueueMusic, null); Spacer(Modifier.width(6.dp)); Text("Queue")
                    }
                    TextButton(onClick = { onLyrics(track) }) { Text("Lyrics") }
                }
            }
            item("playback-tools") { PlayerTools(track, state.duration) }
            track.online?.let { info ->
                item("online-attribution") {
                    Box(Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 8.dp)) { OnlineAttribution(info) }
                }
            }
        }
    }
}

@Composable
private fun MenuAction(label: String, icon: ImageVector, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 25.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(17.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun SettingsScreen(state: LibraryState, scan: () -> Unit, importFiles: () -> Unit, accent: (Accent) -> Unit) {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    Column {
        TopTitle("Settings")
        LazyColumn(contentPadding = PaddingValues(bottom = 20.dp)) {
            item { SectionTitle("Appearance") }
            item {
                Column(Modifier.padding(horizontal = 22.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Surface).padding(18.dp)) {
                    Text("Accent color", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Accent.entries.forEach { item ->
                            FilterChip(selected = item == state.accent, onClick = { accent(item) }, label = { Text(item.label) },
                                leadingIcon = {
                                    Box(Modifier.size(14.dp).clip(CircleShape).background(
                                        if (item == Accent.MINT) Color(0xFFB7F3CF) else Color(0xFFD7C8FF)))
                                })
                        }
                    }
                }
            }
            item { SectionTitle("Music library") }
            item {
                Column(Modifier.padding(horizontal = 22.dp).clip(RoundedCornerShape(22.dp)).background(Surface)) {
                    LibraryRow("Scan device", "Find local music", Icons.Rounded.FolderOpen, scan)
                    LibraryRow("Import files", "Choose audio files", Icons.Rounded.NoteAdd, importFiles)
                }
            }
            item { SectionTitle("Audio effects") }
            item {
                Column(Modifier.padding(horizontal = 22.dp).fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp)).background(Surface)) { GraphicEqSettings() }
            }
            item { SectionTitle("About") }
            item {
                Column(Modifier.padding(horizontal = 22.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Surface).padding(18.dp)) {
                    Text("Flex 2.3.0", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text("Local files work offline. Discover commercial songs through the Apple catalog, or stream open recordings from Openverse in Flex.", color = Muted)
                }
            }
            item { SectionTitle("Credits") }
            item {
                Column(Modifier.padding(horizontal = 22.dp).fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp)).background(Surface).padding(18.dp)) {
                    Text("Metrolist", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Metrolist Group and contributors", color = Muted, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(6.dp))
                    Text("LRC timestamp parsing, offset handling and line sync adapted from Metrolist · GPL-3.0",
                        color = Muted, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = {
                        runCatching { uriHandler.openUri("https://github.com/MetrolistGroup/Metrolist") }
                            .onFailure { Toast.makeText(context, "No browser available", Toast.LENGTH_SHORT).show() }
                    }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                        Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("View project on GitHub")
                    }
                    HorizontalDivider(color = SurfaceHigh)
                    Spacer(Modifier.height(12.dp))
                    Text("SimpMusic", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Based on SimpMusic by maxrave-dev - https://github.com/maxrave-dev/SimpMusic", color = Muted, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(6.dp))
                    Text("Levenshtein matching adapted for local typo-tolerant search · GPL-3.0 with additional terms", color = Muted, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = {
                        runCatching { uriHandler.openUri("https://github.com/maxrave-dev/SimpMusic") }
                            .onFailure { Toast.makeText(context, "No browser available", Toast.LENGTH_SHORT).show() }
                    }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                        Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp)); Text("View project")
                    }
                    HorizontalDivider(color = SurfaceHigh)
                    Spacer(Modifier.height(12.dp))
                    Text("InnerTune", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("z-huang and contributors", color = Muted, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(6.dp))
                    Text("Sleep timer adapted for background playback · GPL-3.0", color = Muted, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = {
                        runCatching { uriHandler.openUri("https://github.com/z-huang/InnerTune") }
                            .onFailure { Toast.makeText(context, "No browser available", Toast.LENGTH_SHORT).show() }
                    }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                        Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp)); Text("View project")
                    }
                    HorizontalDivider(color = SurfaceHigh)
                    Spacer(Modifier.height(12.dp))
                    Text("AutoEq", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Jaakko Pasanen and contributors", color = Muted, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(6.dp))
                    Text("GraphicEQ interpolation and gain normalization · MIT", color = Muted, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = {
                        runCatching { uriHandler.openUri("https://github.com/jaakkopasanen/AutoEq") }
                            .onFailure { Toast.makeText(context, "No browser available", Toast.LENGTH_SHORT).show() }
                    }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                        Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp)); Text("View project")
                    }
                    HorizontalDivider(color = SurfaceHigh)
                    Spacer(Modifier.height(12.dp))
                    Text("NewPipe Extractor", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("TeamNewPipe and contributors", color = Muted, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(6.dp))
                    Text("UTF-8 BOM cleanup for local imports · GPL-3.0", color = Muted, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = {
                        runCatching { uriHandler.openUri("https://github.com/TeamNewPipe/NewPipeExtractor") }
                            .onFailure { Toast.makeText(context, "No browser available", Toast.LENGTH_SHORT).show() }
                    }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                        Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp)); Text("View project")
                    }
                    HorizontalDivider(color = SurfaceHigh)
                    Spacer(Modifier.height(12.dp))
                    Text("LRCLIB", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("tranxuanthang and contributors", color = Muted, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(6.dp))
                    Text("Local metadata normalization adapted from LRCLIB · MIT", color = Muted, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = {
                        runCatching { uriHandler.openUri("https://lrclib.net/") }
                            .onFailure { Toast.makeText(context, "No browser available", Toast.LENGTH_SHORT).show() }
                    }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                        Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp)); Text("View project")
                    }
                    HorizontalDivider(color = SurfaceHigh)
                    Spacer(Modifier.height(12.dp))
                    Text("SponsorBlock", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("ajayyy and contributors", color = Muted, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(6.dp))
                    Text("Overlapping skip-range merging for local tracks · GPL-3.0", color = Muted, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = {
                        runCatching { uriHandler.openUri("https://sponsor.ajay.app/") }
                            .onFailure { Toast.makeText(context, "No browser available", Toast.LENGTH_SHORT).show() }
                    }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                        Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp)); Text("View project")
                    }
                    HorizontalDivider(color = SurfaceHigh)
                    Spacer(Modifier.height(12.dp))
                    Text("Openverse", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Open catalog API · public domain and CC0 metadata", color = Muted, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = {
                        runCatching { uriHandler.openUri("https://openverse.org") }
                            .onFailure { Toast.makeText(context, "No browser available", Toast.LENGTH_SHORT).show() }
                    }, contentPadding = PaddingValues(horizontal = 0.dp)) { Text("View catalog project") }
                    HorizontalDivider(color = SurfaceHigh)
                    Spacer(Modifier.height(12.dp))
                    Text("Apple music catalog", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Official iTunes Search API · metadata and links to the official player", color = Muted, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = {
                        runCatching { uriHandler.openUri("https://developer.apple.com/library/archive/documentation/AudioVideo/Conceptual/iTuneSearchAPI/") }
                            .onFailure { Toast.makeText(context, "No browser available", Toast.LENGTH_SHORT).show() }
                    }, contentPadding = PaddingValues(horizontal = 0.dp)) { Text("View API documentation") }
                    HorizontalDivider(color = SurfaceHigh)
                    Spacer(Modifier.height(12.dp))
                    Text("Flex source and license", fontWeight = FontWeight.SemiBold)
                    Text("GPL-3.0 · Copyright notices included in the source and APK", color = Muted, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = {
                        runCatching { uriHandler.openUri("https://github.com/yashbusiness008/Flexmusic") }
                            .onFailure { Toast.makeText(context, "No browser available", Toast.LENGTH_SHORT).show() }
                    }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                        Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("View Flex source")
                    }
                    HorizontalDivider(color = SurfaceHigh)
                    Spacer(Modifier.height(12.dp))
                    Text("Built with AndroidX", fontWeight = FontWeight.SemiBold)
                    Text("Jetpack Compose and Media3", color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
