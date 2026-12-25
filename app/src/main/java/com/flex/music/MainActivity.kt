package com.flex.music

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
    val primary by animateColorAsState(
        if (accent == Accent.MINT) Color(0xFFB7F3CF) else Color(0xFFD7C8FF),
        tween(320), label = "Accent color"
    )
    val onPrimary by animateColorAsState(
        if (accent == Accent.MINT) Color(0xFF103C2B) else Color(0xFF362557),
        tween(320), label = "On accent"
    )
    val primaryContainer by animateColorAsState(
        if (accent == Accent.MINT) Color(0xFF28493C) else Color(0xFF45375E),
        tween(320), label = "Accent surface"
    )
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = primary, onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = primary, background = Background, onBackground = Ink,
            surface = Surface, onSurface = Ink, surfaceVariant = SurfaceHigh, onSurfaceVariant = Muted,
            outline = Color(0xFF61766B), secondary = Muted
        ),
        typography = Typography(), content = content
    )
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
    data object NowPlaying : FlexDestination
}

private fun FlexDestination.stateKey(): String = when (this) {
    is FlexDestination.Browse -> "tab:${tab.name}"
    is FlexDestination.Detail -> "collection:${collection.kind}:${collection.id}"
    FlexDestination.NowPlaying -> "player"
}

@Composable
private fun Modifier.pressFeedback(onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.975f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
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
    val scale by animateFloatAsState(if (selected) 1.12f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "Navigation icon")
    Icon(tab.icon, contentDescription = tab.label, modifier = Modifier.graphicsLayer {
        scaleX = scale; scaleY = scale
    })
}

@Composable
private fun PlayingIndicator(playing: Boolean) {
    val tint = MaterialTheme.colorScheme.primary
    if (playing) {
        val transition = rememberInfiniteTransition(label = "Playback indicator")
        val a by transition.animateFloat(initialValue = .28f, targetValue = .94f,
            animationSpec = infiniteRepeatable(tween(390, easing = LinearEasing), RepeatMode.Reverse), label = "Bar 1")
        val b by transition.animateFloat(initialValue = .88f, targetValue = .34f,
            animationSpec = infiniteRepeatable(tween(515, easing = LinearEasing), RepeatMode.Reverse), label = "Bar 2")
        val c by transition.animateFloat(initialValue = .42f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(460, easing = LinearEasing), RepeatMode.Reverse), label = "Bar 3")
        // A visual playback indicator, not real audio or waveform analysis.
        Row(Modifier.size(19.dp, 18.dp), horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.Bottom) {
            listOf(a, b, c).forEach { fraction ->
                Box(Modifier.width(3.dp).height(16.dp * fraction).clip(CircleShape).background(tint))
            }
        }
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
    var collectionKind by rememberSaveable { mutableStateOf<String?>(null) }
    var collectionId by rememberSaveable { mutableStateOf("") }
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    var showQueue by rememberSaveable { mutableStateOf(false) }
    var playlistDialog by remember { mutableStateOf(false) }
    var addTrack by remember { mutableStateOf<Track?>(null) }
    var selectedTrack by remember { mutableStateOf<Track?>(null) }
    var deletePlaylist by remember { mutableStateOf<FlexPlaylist?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val screenState = rememberSaveableStateHolder()
    val destination: FlexDestination = when {
        showPlayer -> FlexDestination.NowPlaying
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
    BackHandler(showQueue || showPlayer || collectionKind != null) {
        when {
            showQueue -> showQueue = false
            showPlayer -> showPlayer = false
            else -> backCollection()
        }
    }

    FlexTheme(library.accent) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                AnimatedVisibility(
                    visible = !showPlayer,
                    enter = slideInVertically(tween(260)) { it } + fadeIn(tween(200)),
                    exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(150))
                ) {
                    Column {
                        AnimatedVisibility(
                            visible = playback.track != null,
                            enter = slideInVertically(tween(240)) { it / 2 } + expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            MiniPlayer(playback, vm::togglePlay, vm::next) { showPlayer = true }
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
            }
        ) { padding ->
            AnimatedContent(
                targetState = destination,
                modifier = Modifier.padding(padding).fillMaxSize(),
                transitionSpec = {
                    when {
                        targetState == FlexDestination.NowPlaying ->
                            (slideInVertically(tween(320, easing = FastOutSlowInEasing)) { it / 2 } + fadeIn(tween(220))) togetherWith fadeOut(tween(150))
                        initialState == FlexDestination.NowPlaying ->
                            fadeIn(tween(240)) togetherWith (slideOutVertically(tween(300)) { it / 2 } + fadeOut(tween(180)))
                        targetState is FlexDestination.Detail ->
                            (slideInHorizontally(tween(270)) { it / 5 } + fadeIn(tween(210))) togetherWith
                                (slideOutHorizontally(tween(230)) { -it / 12 } + fadeOut(tween(150)))
                        initialState is FlexDestination.Detail ->
                            (slideInHorizontally(tween(270)) { -it / 5 } + fadeIn(tween(210))) togetherWith
                                (slideOutHorizontally(tween(230)) { it / 12 } + fadeOut(tween(150)))
                        else -> {
                            val from = (initialState as FlexDestination.Browse).tab.ordinal
                            val to = (targetState as FlexDestination.Browse).tab.ordinal
                            val direction = if (to >= from) 1 else -1
                            (slideInHorizontally(tween(250)) { direction * it / 12 } + fadeIn(tween(200))) togetherWith
                                (slideOutHorizontally(tween(210)) { -direction * it / 12 } + fadeOut(tween(150)))
                        }
                    }
                },
                label = "Screen navigation"
            ) { screen ->
                screenState.SaveableStateProvider(screen.stateKey()) {
                    Box(Modifier.fillMaxSize()) {
                        when (screen) {
                            FlexDestination.NowPlaying -> PlayerScreen(playback, library.likes, vm,
                                onBack = { showPlayer = false }, onQueue = { showQueue = true }, onAdd = { addTrack = it })
                            is FlexDestination.Detail -> {
                                val collection = screen.collection
                                val kind = collection.kind
                                val resolved = resolveCollection(collection, library)
                                CollectionScreen(resolved.first, resolved.second, playback.track?.id,
                                    onBack = backCollection, onPlay = { tracks, shuffle -> vm.play(tracks, shuffle = shuffle) },
                                    onTrack = playTrack, onMenu = { selectedTrack = it },
                                    onDelete = if (kind == "playlist") ({ library.playlists.find { it.id == collection.id }?.let { deletePlaylist = it } }) else null,
                                    onRemove = if (kind == "playlist") ({ vm.removeFromPlaylist(collection.id, it) }) else null)
                            }
                            is FlexDestination.Browse -> when (screen.tab) {
                                Tab.HOME -> HomeScreen(library, playback.track?.id, importAudio, scan, openCollection, playTrack) { selectedTrack = it }
                                Tab.SEARCH -> SearchScreen(library, playback.track?.id, openCollection, playTrack) { selectedTrack = it }
                                Tab.LIBRARY -> LibraryScreen(library, importAudio, { playlistDialog = true }, openCollection)
                                Tab.SETTINGS -> SettingsScreen(library, scan, importAudio, vm::setAccent)
                            }
                        }
                    }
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
    val byId = state.tracks.associateBy { it.id }
    return when (collection.kind) {
        "likes" -> "Liked songs" to state.tracks.filter { it.id in state.likes }
        "recent" -> "Recently played" to state.recents.mapNotNull(byId::get)
        "album" -> albumsOf(state.tracks).find { it.key == collection.id }?.let { it.name to it.tracks } ?: ("Album" to emptyList())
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
    openCollection: (Collection) -> Unit, onTrack: (List<Track>, Int) -> Unit, onMenu: (Track) -> Unit) {
    val albums = remember(state.tracks) { albumsOf(state.tracks) }
    val byId = remember(state.tracks) { state.tracks.associateBy { it.id } }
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
                    Text(if (state.tracks.isEmpty()) "Bring your audio files into Flex." else "${state.tracks.size} songs · ${albums.size} albums",
                        color = Muted, style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onImport, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                            Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Import files")
                        }
                        OutlinedButton(onClick = onScan) { Text("Scan device") }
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
            } else if (!state.loading) item { EmptyPanel("No songs yet", "Import audio files or scan device music to start listening.", Icons.Rounded.MusicNote) }
        }
    }
}

@Composable
private fun AlbumCard(album: Album, onClick: () -> Unit) {
    Column(Modifier.width(148.dp).clip(RoundedCornerShape(18.dp)).pressFeedback(onClick)) {
        Artwork(album.tracks.firstOrNull(), Modifier.fillMaxWidth().aspectRatio(1f), corner = 18)
        Spacer(Modifier.height(9.dp))
        Text(album.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
        Text(album.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun SearchScreen(state: LibraryState, current: String?, onCollection: (Collection) -> Unit,
    onTrack: (List<Track>, Int) -> Unit, onMenu: (Track) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val results = remember(state.tracks, query) { searchTracks(state.tracks, query) }
    val albums = remember(results) { albumsOf(results) }
    Column {
        TopTitle("Search")
        SearchBox(query, { query = it }, "Songs, artists, albums")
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
                    LibraryRow("Liked songs", "${state.likes.count { id -> state.tracks.any { it.id == id } }} songs", Icons.Rounded.Favorite) { open(Collection("likes")) }
                    LibraryRow("Recently played", "Listening history", Icons.Rounded.History) { open(Collection("recent")) }
                    LibraryRow("All songs", "${state.tracks.size} local tracks", Icons.Rounded.Folder) { open(Collection("all")) }
                }
            }
            item { SectionTitle("Your playlists", "New", create) }
            if (state.playlists.isEmpty()) item {
                EmptyPanel("Make it yours", "Create a playlist to group your favorite songs.", Icons.Rounded.PlaylistAdd)
            }
            items(state.playlists, key = { it.id }) { playlist ->
                Box(Modifier.padding(horizontal = 22.dp, vertical = 4.dp).clip(RoundedCornerShape(20.dp)).background(Surface)) {
                    LibraryRow(playlist.name, "${playlist.trackIds.count { id -> state.tracks.any { it.id == id } }} songs", Icons.Rounded.PlaylistPlay) {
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
    val shown = remember(tracks, query, order) { sortTracks(searchTracks(tracks, query), SortOrder.valueOf(order)) }
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Back") }
            Spacer(Modifier.weight(1f))
            if (onDelete != null) IconButton(onClick = onDelete) { Icon(Icons.Rounded.DeleteOutline, "Delete playlist") }
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 18.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Artwork(tracks.firstOrNull(), Modifier.size(116.dp), 28)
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
    val rowColor by animateColorAsState(if (isCurrent) MaterialTheme.colorScheme.primaryContainer else Surface,
        tween(250), label = "Current track background")
    val titleColor by animateColorAsState(if (isCurrent) MaterialTheme.colorScheme.primary else Ink,
        tween(250), label = "Current track title")
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp)
        .clip(RoundedCornerShape(17.dp)).background(rowColor)
        .pressFeedback(onClick).padding(start = 9.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Artwork(track, Modifier.size(51.dp), 13)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(track.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = titleColor)
            Text(track.artist, color = Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
private fun MiniPlayer(state: PlaybackState, toggle: () -> Unit, next: () -> Unit, open: () -> Unit) {
    val track = state.track ?: return
    val progress by animateFloatAsState(
        if (state.duration > 0) (state.position.toFloat() / state.duration).coerceIn(0f, 1f) else 0f,
        tween(if (state.playing) 380 else 130), label = "Mini-player progress"
    )
    Column(Modifier.padding(horizontal = 12.dp, vertical = 5.dp).clip(RoundedCornerShape(19.dp)).background(SurfaceHigh)) {
        Row(Modifier.fillMaxWidth().clickable(onClick = open).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Crossfade(targetState = track, modifier = Modifier.size(48.dp), animationSpec = tween(230), label = "Mini-player artwork") {
                Artwork(it, Modifier.fillMaxSize(), 12)
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(track.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track.artist, style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            PlayingIndicator(state.playing)
            IconButton(onClick = toggle, colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.primary)) {
                PlayPauseGlyph(state.playing, 24.dp)
            }
            IconButton(onClick = next) { Icon(Icons.Rounded.SkipNext, "Next") }
        }
        if (state.duration > 0) LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(2.dp), color = MaterialTheme.colorScheme.primary,
            trackColor = SurfaceHigh
        )
    }
}

@Composable
private fun PlayerScreen(state: PlaybackState, likes: Set<String>, vm: FlexViewModel,
    onBack: () -> Unit, onQueue: () -> Unit, onAdd: (Track) -> Unit) {
    val track = state.track
    var scrub by remember(track?.id) { mutableStateOf<Float?>(null) }
    val position = scrub?.toLong() ?: state.position
    val max = state.duration.coerceAtLeast(1L)
    val smoothPosition by animateFloatAsState(state.position.toFloat().coerceIn(0f, max.toFloat()),
        tween(if (state.playing) 380 else 120), label = "Player seek progress")
    val coverScale by animateFloatAsState(if (state.playing) 1f else .94f,
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow), label = "Player artwork scale")
    val playRadius by animateDpAsState(if (state.playing) 26.dp else 41.dp,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium), label = "Play button shape")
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
                        }, animationSpec = tween(320), label = "Album artwork") { artworkTrack ->
                        Artwork(artworkTrack, Modifier.fillMaxSize(), 32)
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
                        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium), label = "Favorite feedback")
                    IconButton(onClick = { vm.toggleLike(track) }) {
                        Crossfade(targetState = liked, animationSpec = tween(150), label = "Favorite icon") { isLiked ->
                            Icon(if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                if (isLiked) "Unlike song" else "Like song", tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.graphicsLayer { scaleX = heartScale; scaleY = heartScale })
                        }
                    }
                }
            }
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 25.dp, vertical = 6.dp)) {
                    Slider(value = (scrub ?: smoothPosition).coerceIn(0f, max.toFloat()), onValueChange = { scrub = it },
                        onValueChangeFinished = { scrub?.let { vm.seek(it.toLong()) }; scrub = null },
                        valueRange = 0f..max.toFloat(), enabled = state.duration > 0)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(formatTime(position), color = Muted, style = MaterialTheme.typography.labelMedium)
                        Text(formatTime(state.duration), color = Muted, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = vm::toggleShuffle) {
                        Icon(Icons.Rounded.Shuffle, if (state.shuffle) "Shuffle on" else "Shuffle off",
                            tint = if (state.shuffle) MaterialTheme.colorScheme.primary else Muted)
                    }
                    IconButton(onClick = vm::previous) { Icon(Icons.Rounded.SkipPrevious, "Previous", Modifier.size(34.dp)) }
                    FilledIconButton(onClick = vm::togglePlay, modifier = Modifier.size(82.dp), shape = RoundedCornerShape(playRadius)) {
                        PlayPauseGlyph(state.playing, 43.dp)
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
            item { SectionTitle("About") }
            item {
                Column(Modifier.padding(horizontal = 22.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Surface).padding(18.dp)) {
                    Text("Flex 1.1", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text("A local-first music player. No account, streaming service, or network connection required.", color = Muted)
                }
            }
        }
    }
}
