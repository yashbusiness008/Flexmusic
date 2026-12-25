// SPDX-License-Identifier: GPL-3.0-only
package com.flex.music.lyrics

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flex.music.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream
import java.nio.ByteBuffer
import java.security.MessageDigest

/** Private, per-track storage. No external requests or ongoing document permission. */
internal class LocalLyricsStore(private val context: Context) {
    private fun file(trackId: String): AtomicFile {
        val digest = MessageDigest.getInstance("SHA-256").digest(trackId.toByteArray(Charsets.UTF_8))
        val name = digest.joinToString("") { "%02x".format(it.toInt() and 0xff) }
        val directory = File(context.filesDir, "lyrics").apply { mkdirs() }
        return AtomicFile(File(directory, "$name.lrc"))
    }

    private fun readBounded(input: InputStream): String {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            require(count <= LocalLrcParser.MAX_FILE_BYTES - output.size()) { "LRC exceeds 256 KB" }
            output.write(buffer, 0, count)
        }
        return Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(output.toByteArray())).toString()
    }

    fun load(trackId: String): List<LyricLine> {
        val stored = file(trackId)
        val text = try { stored.openRead().use(::readBounded) } catch (_: FileNotFoundException) { return emptyList() }
        return LocalLrcParser.parse(text)
    }

    fun importFile(trackId: String, uri: Uri): List<LyricLine> {
        val text = requireNotNull(context.contentResolver.openInputStream(uri)) { "Could not open file" }.use(::readBounded)
        val lines = LocalLrcParser.parse(text)
        val stored = file(trackId)
        val stream = stored.startWrite()
        try {
            stream.write(text.toByteArray(Charsets.UTF_8))
            stored.finishWrite(stream)
        } catch (e: Exception) {
            stored.failWrite(stream)
            throw e
        }
        return lines
    }

    fun remove(trackId: String) = file(trackId).delete()
}

@Composable
internal fun LocalLyricsPanel(track: Track, positions: StateFlow<Long>, onSeek: (Long) -> Unit) {
    val context = LocalContext.current.applicationContext
    val store = remember(context) { LocalLyricsStore(context) }
    val scope = rememberCoroutineScope()
    var lines by remember(track.id) { mutableStateOf<List<LyricLine>>(emptyList()) }
    var busy by remember(track.id) { mutableStateOf(true) }
    var error by remember(track.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(track.id) {
        val result = withContext(Dispatchers.IO) { runCatching { store.load(track.id) } }
        result.onSuccess { lines = it }.onFailure { error = "Could not read saved lyrics" }
        busy = false
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !busy) {
            busy = true
            error = null
            scope.launch {
                val result = withContext(Dispatchers.IO) { runCatching { store.importFile(track.id, uri) } }
                result.onSuccess { lines = it }.onFailure {
                    error = "Choose a valid UTF-8 LRC file (up to 256 KB) with timed lines."
                }
                busy = false
            }
        }
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(bottom = 20.dp)) {
        Text("Lyrics", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(track.artist, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !busy) {
                Text(if (lines.isEmpty()) "Import LRC" else "Replace LRC")
            }
            if (lines.isNotEmpty()) {
                TextButton(enabled = !busy, onClick = {
                    busy = true
                    scope.launch {
                        val result = withContext(Dispatchers.IO) { runCatching { store.remove(track.id) } }
                        result.onSuccess { lines = emptyList(); error = null }.onFailure { error = "Could not remove lyrics" }
                        busy = false
                    }
                }) { Text("Remove") }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
        if (lines.isEmpty()) {
            if (!busy) Text("Choose your own synchronized .lrc file. It stays on this device.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 20.dp))
        } else {
            Text("Tap a line to seek", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 6.dp))
            SyncedLyrics(lines, positions, onSeek)
        }
    }
}

@Composable
private fun SyncedLyrics(lines: List<LyricLine>, positions: StateFlow<Long>, onSeek: (Long) -> Unit) {
    // Only emit when the active line changes, not on every playback tick.
    val activeFlow = remember(lines, positions) { positions.map { activeLyricIndex(lines, it) }.distinctUntilChanged() }
    val active by activeFlow.collectAsStateWithLifecycle(initialValue = activeLyricIndex(lines, positions.value))
    val list = rememberLazyListState()
    LaunchedEffect(active, lines) {
        if (active >= 0) {
            val target = (active - 1).coerceAtLeast(0)
            if (kotlin.math.abs(target - list.firstVisibleItemIndex) > 8) list.scrollToItem(target)
            else list.animateScrollToItem(target)
        }
    }
    LazyColumn(state = list, modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
        contentPadding = PaddingValues(vertical = 12.dp)) {
        itemsIndexed(lines, key = { index, _ -> index }) { index, line ->
            val selected = index == active
            val color by animateColorAsState(
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                animationSpec = tween(180), label = "Lyric highlight"
            )
            Text(line.text.ifBlank { "…" }, color = color, style = MaterialTheme.typography.titleLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier.fillMaxWidth().clickable { onSeek(line.timeMs) }.padding(vertical = 12.dp))
        }
    }
}
