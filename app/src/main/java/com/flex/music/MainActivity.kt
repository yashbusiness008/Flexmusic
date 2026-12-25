package com.flex.music

import android.os.Bundle
import androidx.activity.ComponentActivity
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
        enableEdgeToEdge()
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
    val primary = if (accent == Accent.MINT) Color(0xFFB7F3CF) else Color(0xFFD7C8FF)
    val onPrimary = if (accent == Accent.MINT) Color(0xFF103C2B) else Color(0xFF362557)
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = primary, onPrimary = onPrimary,
            primaryContainer = if (accent == Accent.MINT) Color(0xFF28493C) else Color(0xFF45375E),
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
                if (!showPlayer) Column {
                    if (playback.track != null) MiniPlayer(playback, vm::togglePlay, vm::next) { showPlayer = true }
                    NavigationBar(containerColor = Background, tonalElevation = 0.dp) {
                        Tab.entries.forEach { item ->
                            NavigationBarItem(selected = tab == item.name, onClick = {
                                tab = item.name; backCollection()
                            }, icon = { Icon(item.icon, contentDescription = item.label) },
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
            Box(Modifier.padding(padding).fillMaxSize()) {
                if (showPlayer) {
                    PlayerScreen(playback, library.likes, vm, onBack = { showPlayer = false },
                        onQueue = { showQueue = true }, onAdd = { addTrack = it })
                } else {
                    val kind = collectionKind
                    if (kind != null) {
                        val collection = Collection(kind, collectionId)
                        val resolved = resolveCollection(collection, library)
                        CollectionScreen(resolved.first, resolved.second, playback.track?.id,
                            onBack = backCollection, onPlay = { tracks, shuffle -> vm.play(tracks, shuffle = shuffle) },
                            onTrack = playTrack, onMenu = { selectedTrack = it },
                            onDelete = if (kind == "playlist") ({ library.playlists.find { it.id == collectionId }?.let { deletePlaylist = it } }) else null,
                            onRemove = if (kind == "playlist") ({ vm.removeFromPlaylist(collectionId, it) }) else null)
                    } else when (Tab.valueOf(tab)) {
                        Tab.HOME -> HomeScreen(library, playback.track?.id, importAudio, scan, openCollection, playTrack) { selectedTrack = it }
                        Tab.SEARCH -> SearchScreen(library, playback.track?.id, openCollection, playTrack) { selectedTrack = it }
                        Tab.LIBRARY -> LibraryScreen(library, importAudio, { playlistDialog = true }, openCollection)
                        Tab.SETTINGS -> SettingsScreen(library, scan, importAudio, vm::setAccent)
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
    Column(Modifier.width(148.dp).clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick)) {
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
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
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
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp)
        .clip(RoundedCornerShape(17.dp)).background(if (isCurrent) MaterialTheme.colorScheme.primaryContainer else Surface)
        .clickable(onClick = onClick).padding(start = 9.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Artwork(track, Modifier.size(51.dp), 13)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(track.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else Ink)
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
    Column(Modifier.padding(horizontal = 12.dp, vertical = 5.dp).clip(RoundedCornerShape(19.dp)).background(SurfaceHigh)) {
        Row(Modifier.fillMaxWidth().clickable(onClick = open).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Artwork(track, Modifier.size(48.dp), 12)
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(track.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track.artist, style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = toggle) { Icon(if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (state.playing) "Pause" else "Play", tint = MaterialTheme.colorScheme.primary) }
            IconButton(onClick = next) { Icon(Icons.Rounded.SkipNext, "Next") }
        }
        if (state.duration > 0) LinearProgressIndicator(
            progress = { (state.position.toFloat() / state.duration).coerceIn(0f, 1f) },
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
                    Artwork(track, Modifier.widthIn(max = 440.dp).fillMaxWidth().aspectRatio(1f), 32)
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
                    IconButton(onClick = { vm.toggleLike(track) }) {
                        Icon(if (track.id in likes) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            if (track.id in likes) "Unlike song" else "Like song", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 25.dp, vertical = 6.dp)) {
                    Slider(value = position.toFloat().coerceIn(0f, max.toFloat()), onValueChange = { scrub = it },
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
                    FilledIconButton(onClick = vm::togglePlay, modifier = Modifier.size(82.dp), shape = RoundedCornerShape(29.dp)) {
                        Icon(if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            if (state.playing) "Pause" else "Play", Modifier.size(43.dp))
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
                    Text("Flex 1.0", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text("A local-first music player. No account, streaming service, or network connection required.", color = Muted)
                }
            }
        }
    }
}
