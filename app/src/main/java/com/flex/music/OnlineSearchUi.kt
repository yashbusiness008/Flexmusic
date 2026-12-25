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
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun OnlineSearchPanel(vm: FlexViewModel, currentId: String?, onPlay: (Track) -> Unit) {
    val result by vm.onlineSearch.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf(result.query) }
    var selected by remember { mutableStateOf<Track?>(null) }
    val keyboard = LocalSoftwareKeyboardController.current
    val submit: () -> Unit = { if (query.isNotBlank() && !result.loading) { keyboard?.hide(); vm.searchOnline(query) } }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = query, onValueChange = { query = it.take(120) },
                modifier = Modifier.weight(1f), singleLine = true,
                shape = RoundedCornerShape(18.dp), placeholder = { Text("Songs or artists") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = if (query.isNotBlank()) ({ IconButton(onClick = { query = "" }) {
                    Icon(Icons.Rounded.Close, "Clear search")
                } }) else null,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submit() })
            )
            FilledIconButton(onClick = submit, enabled = query.isNotBlank() && !result.loading) {
                Icon(Icons.Rounded.Search, "Search online")
            }
        }
        if (result.loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 4.dp))
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Text("Openverse · public domain / CC0 recordings", color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp))
            }
            when {
                result.loading -> item {
                    Text("Searching online…", modifier = Modifier.padding(22.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                result.error != null -> item {
                    Column(Modifier.padding(22.dp)) {
                        Text(result.error.orEmpty(), color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = { vm.searchOnline(result.query) }) { Text("Retry") }
                    }
                }
                result.query.isBlank() -> item {
                    Column(Modifier.padding(22.dp)) {
                        Text("Find music to stream", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("Search for a title, creator, or genre. No account needed.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp, bottom = 12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Piano", "Ambient", "Classical").forEach { suggestion ->
                                AssistChip(onClick = { query = suggestion; vm.searchOnline(suggestion) }, label = { Text(suggestion) })
                            }
                        }
                    }
                }
                result.tracks.isEmpty() -> item {
                    Column(Modifier.padding(22.dp)) {
                        Text("No matching open recordings", style = MaterialTheme.typography.titleMedium)
                        Text("Try a different title or genre. This catalog does not include every commercial song.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                    }
                }
                else -> {
                    item { Text("Results for \"${result.query}\"", style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp)) }
                    items(result.tracks, key = { it.id }) { track ->
                        OnlineResultRow(track, currentId == track.id) { selected = track }
                    }
                }
            }
        }
    }

    selected?.let { track ->
        val info = track.online
        if (info != null) {
            AlertDialog(
                onDismissRequest = { selected = null },
                title = { Text(track.title, maxLines = 3, overflow = TextOverflow.Ellipsis) },
                text = {
                    Column {
                        Text(track.artist, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        OnlineAttribution(info)
                        Text("The catalog reports this license. Check the original source if its rights are unclear. Streaming uses internet data.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = { Button(onClick = { selected = null; onPlay(track) }) {
                    Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(4.dp)); Text("Play")
                } },
                dismissButton = { TextButton(onClick = { selected = null }) { Text("Cancel") } }
            )
        }
    }
}

@Composable
private fun OnlineResultRow(track: Track, current: Boolean, onSelect: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
        .clip(RoundedCornerShape(16.dp))
        .background(if (current) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
        .clickable(onClick = onSelect).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Artwork(track, Modifier.size(52.dp), 12)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(track.title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(track.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${track.online?.licenseLabel ?: ""} · ${track.online?.source ?: "Openverse"}" +
                if (track.durationMs > 0) " · ${formatTime(track.durationMs)}" else "",
                color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onSelect) { Icon(Icons.Rounded.PlayArrow, "Play ${track.title}") }
    }
}

@Composable
internal fun OnlineAttribution(info: OnlineMedia) {
    val uriHandler = LocalUriHandler.current
    Column {
        Text("${info.licenseLabel} · ${info.source}", style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { runCatching { uriHandler.openUri(info.landingUrl) } }) { Text("Source") }
            TextButton(onClick = { runCatching { uriHandler.openUri(info.licenseUrl) } }) { Text("License") }
        }
    }
}
