// SPDX-License-Identifier: GPL-3.0-only
package com.flex.music

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun PopularSearchPanel(vm: FlexViewModel) {
    val state by vm.popularSearch.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf(state.query) }
    val keyboard = LocalSoftwareKeyboardController.current
    val uriHandler = LocalUriHandler.current
    var openError by remember { mutableStateOf(false) }
    val submit: () -> Unit = {
        if (query.isNotBlank() && !state.loading) {
            keyboard?.hide()
            openError = false
            vm.searchPopular(query)
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(query, { query = it.take(120) }, modifier = Modifier.weight(1f),
                singleLine = true, shape = RoundedCornerShape(18.dp),
                placeholder = { Text("Songs or artists") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = if (query.isNotBlank()) ({
                    IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, "Clear search") }
                }) else null,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submit() }))
            FilledIconButton(onClick = submit, enabled = query.isNotBlank() && !state.loading) {
                Icon(Icons.Rounded.Search, "Find songs")
            }
        }
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 22.dp))
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Text("Apple music catalog · non-explicit results", color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp))
                Text("Commercial songs open in their official player. Open music can stream inside Flex.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 4.dp))
            }
            if (openError) item { Text("Couldn't open the official listing.", color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(22.dp)) }
            when {
                state.loading -> item { Text("Searching…", modifier = Modifier.padding(22.dp)) }
                state.error != null -> item {
                    Column(Modifier.padding(22.dp)) {
                        Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = { vm.searchPopular(state.query) }) { Text("Retry") }
                    }
                }
                state.query.isBlank() -> item {
                    Column(Modifier.padding(22.dp)) {
                        Text("Find a song or artist", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("Search the official music catalog for your region.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                state.songs.isEmpty() -> item {
                    Column(Modifier.padding(22.dp)) {
                        Text("No matching non-explicit songs", style = MaterialTheme.typography.titleMedium)
                        Text("Try another title or artist.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                else -> {
                    item { Text("Results for \"${state.query}\"", style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp)) }
                    items(state.songs, key = { it.id }) { song ->
                        CatalogSongRow(song) {
                            openError = runCatching {
                                if (PopularMusicCatalog.officialLink(song.officialUrl)) uriHandler.openUri(song.officialUrl)
                                else error("Invalid source")
                            }.isFailure
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogSongRow(song: CatalogSong, open: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
        .clip(RoundedCornerShape(17.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
        .clickable(onClick = open).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(54.dp).clip(RoundedCornerShape(13.dp)).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(song.artist, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Open official player" + if (song.durationMs > 0) " · ${formatTime(song.durationMs)}" else "",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
        }
        IconButton(onClick = open) { Icon(Icons.Rounded.OpenInNew, "Open ${song.title} in official player") }
    }
}
