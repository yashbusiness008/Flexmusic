// SPDX-License-Identifier: GPL-3.0-only
package com.flex.music

import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flex.music.upstream.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

@Composable
internal fun GraphicEqSettings() {
    val context = LocalContext.current.applicationContext
    val profile by PlaybackTools.profile.collectAsStateWithLifecycle()
    val status by PlaybackTools.eqStatus.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !busy) {
            busy = true
            error = null
            scope.launch {
                val parsed = withContext(Dispatchers.IO) {
                    runCatching {
                        val text = requireNotNull(context.contentResolver.openInputStream(uri)).use { stream ->
                            val out = ByteArrayOutputStream()
                            val buf = ByteArray(4096)
                            while (true) {
                                val n = stream.read(buf)
                                if (n < 0) break
                                require(n <= 32_768 - out.size())
                                out.write(buf, 0, n)
                            }
                            out.toByteArray().toString(Charsets.UTF_8)
                        }
                        parseGraphicEq(text)
                    }
                }
                parsed.onSuccess { PlaybackTools.setProfile(context, it) }
                    .onFailure { error = "Choose a valid GraphicEQ text profile (not a parametric EQ file)." }
                busy = false
            }
        }
    }
    Column(Modifier.fillMaxWidth().padding(18.dp)) {
        Text("Headphone EQ", style = MaterialTheme.typography.titleMedium)
        Text(status, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(6.dp))
        Text("Import an AutoEq GraphicEQ profile for your headphones. Flex maps it to the device EQ bands without boosting gain.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        profile?.let { Text("${it.points.size} frequency points", style = MaterialTheme.typography.labelMedium) }
        error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !busy) {
                Text(if (profile == null) "Import profile" else "Replace profile")
            }
            if (profile != null) TextButton(onClick = { PlaybackTools.setProfile(context, null); error = null }, enabled = !busy) { Text("Off") }
        }
    }
}

@Composable
internal fun PlayerTools(track: Track, durationMs: Long) {
    var dialog by remember(track.id) { mutableStateOf<String?>(null) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        TextButton(onClick = { dialog = "timer" }) { Text("Sleep timer") }
        TextButton(onClick = { dialog = "segments" }) { Text("Skip segments") }
    }
    when (dialog) {
        "timer" -> SleepTimerDialog { dialog = null }
        "segments" -> SkipSegmentsDialog(track, durationMs) { dialog = null }
    }
}

@Composable
private fun SleepTimerDialog(dismiss: () -> Unit) {
    val state by PlaybackTools.sleep.collectAsStateWithLifecycle()
    var remaining by remember { mutableStateOf(0L) }
    LaunchedEffect(state.deadlineMs) {
        while (state.deadlineMs >= 0) {
            remaining = (state.deadlineMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            delay(1000L)
        }
    }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Sleep timer") },
        text = {
            Column {
                Text(when {
                    state.pauseWhenSongEnd -> "Pauses when this track ends"
                    state.deadlineMs >= 0 -> "Pauses in ${formatTime(remaining)}"
                    else -> "Pause playback after a chosen time."
                }, color = MaterialTheme.colorScheme.onSurfaceVariant)
                listOf(15, 30, 45, 60).forEach { minutes ->
                    TextButton(onClick = { PlaybackTools.startTimer(minutes); dismiss() }, modifier = Modifier.fillMaxWidth()) {
                        Text("$minutes minutes")
                    }
                }
                TextButton(onClick = { PlaybackTools.startTimer(-1); dismiss() }, modifier = Modifier.fillMaxWidth()) { Text("End of track") }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text("Done") } },
        dismissButton = { if (state.isActive) TextButton(onClick = { PlaybackTools.clearTimer() }) { Text("Cancel timer") } }
    )
}

private fun parseSeconds(input: String): Long? {
    val seconds = input.trim().toDoubleOrNull() ?: return null
    if (!seconds.isFinite() || seconds < 0.0 || seconds > 86_400.0) return null
    return (seconds * 1000).toLong()
}

@Composable
private fun SkipSegmentsDialog(track: Track, durationMs: Long, dismiss: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val all by PlaybackTools.segments.collectAsStateWithLifecycle()
    val ranges = all[track.id].orEmpty()
    var start by remember { mutableStateOf("") }
    var end by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Skip segments") },
        text = {
            Column {
                Text("Set parts of this local track to skip automatically. Enter times in seconds.", style = MaterialTheme.typography.bodyMedium)
                Text("Track length: ${formatTime(durationMs)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(start, { start = it.take(12); error = null }, label = { Text("Start (seconds)") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(end, { end = it.take(12); error = null }, label = { Text("End (seconds)") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                TextButton(onClick = {
                    val a = parseSeconds(start)
                    val b = parseSeconds(end)
                    if (a == null || b == null || b - a < 250L || b > durationMs) {
                        error = "Choose a valid range within this track (at least 0.25 seconds)."
                    } else if (ranges.size >= 20) {
                        error = "Remove an existing segment first."
                    } else {
                        PlaybackTools.setSegments(context, track.id, ranges + SkipSegment(a, b))
                        start = ""; end = ""; error = null
                    }
                }) { Text("Add segment") }
                if (ranges.isNotEmpty()) {
                    Text("Total skipped: ${formatTime(totalSkippedMs(ranges))}", style = MaterialTheme.typography.labelMedium)
                    LazyColumn(Modifier.heightIn(max = 150.dp)) {
                        items(ranges, key = { it.startMs }) { range ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("${formatTime(range.startMs)} – ${formatTime(range.endMs)}", modifier = Modifier.weight(1f))
                                TextButton(onClick = { PlaybackTools.setSegments(context, track.id, ranges - range) }) { Text("Remove") }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text("Done") } }
    )
}
