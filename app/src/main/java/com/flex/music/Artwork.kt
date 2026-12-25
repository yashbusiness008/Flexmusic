package com.flex.music

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

// Separate thumbnail and full-cover entries, with bounded memory. Large
// artwork never needs to be decoded to 900 pixels for a 51 dp list row.
private val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
}
private val noArtwork = LruCache<String, Boolean>(2048)
@OptIn(ExperimentalCoroutinesApi::class)
private val artworkWorker = Dispatchers.IO.limitedParallelism(2)
private val colors = listOf(
    listOf(Color(0xFF225C51), Color(0xFF80D5AA)),
    listOf(Color(0xFF34315A), Color(0xFFC3A5E8)),
    listOf(Color(0xFF623B2A), Color(0xFFF2C28D)),
    listOf(Color(0xFF204956), Color(0xFF84BFDA))
)

@Composable
fun Artwork(track: Track?, modifier: Modifier = Modifier, corner: Int = 16, sizeHint: Int = 192) {
    val context = LocalContext.current.applicationContext
    // Do not open a network audio stream just to obtain artwork for list rows.
    val uri = track?.takeIf { it.online == null && !it.uri.startsWith("https://") }?.uri
    val target = sizeHint.coerceIn(96, 960)
    val cacheKey = uri?.let { "$target:$it" }
    val initial = remember(cacheKey) { cacheKey?.let(cache::get) }
    val bitmap by produceState<Bitmap?>(initial, cacheKey) {
        value = cacheKey?.let(cache::get)
        if (uri == null || cacheKey == null || value != null) return@produceState
        if (noArtwork.get(uri) == true) return@produceState
        value = withContext(artworkWorker) {
            cache.get(cacheKey)?.let { return@withContext it }
            if (noArtwork.get(uri) == true) return@withContext null
            val retriever = MediaMetadataRetriever()
            // Record only confirmed absence, not permission errors or decode errors.
            var confirmedAbsent = false
            val result = try {
                retriever.setDataSource(context, Uri.parse(uri))
                val bytes = retriever.embeddedPicture
                if (bytes == null) {
                    confirmedAbsent = true
                    null
                } else if (bytes.size > 20 * 1024 * 1024) {
                    null
                } else {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    val longest = maxOf(bounds.outWidth, bounds.outHeight)
                    if (longest <= 0) null
                    else {
                        var sample = 1
                        while (longest / (sample * 2) >= target) sample *= 2
                        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size,
                            BitmapFactory.Options().apply { inSampleSize = sample })
                        if (decoded == null) null
                        else {
                            val edge = maxOf(decoded.width, decoded.height)
                            if (edge <= target) decoded
                            else {
                                val ratio = target.toFloat() / edge
                                val scaled = Bitmap.createScaledBitmap(decoded,
                                    (decoded.width * ratio).roundToInt().coerceAtLeast(1),
                                    (decoded.height * ratio).roundToInt().coerceAtLeast(1), true)
                                if (scaled !== decoded) decoded.recycle()
                                scaled
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                null
            } finally {
                runCatching { retriever.release() }
            }
            if (result != null) cache.put(cacheKey, result)
            else if (confirmedAbsent) noArtwork.put(uri, true)
            result
        }
    }
    val palette = remember(track?.album) {
        colors[((track?.album?.hashCode() ?: 0) % colors.size).absoluteValue]
    }
    val brush = remember(palette) { Brush.linearGradient(palette) }
    val art = bitmap
    val image = remember(art) { art?.asImageBitmap() }
    Box(modifier.clip(RoundedCornerShape(corner.dp)).background(brush), contentAlignment = Alignment.Center) {
        if (image != null) {
            Image(image, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension
                drawCircle(Color.White.copy(alpha = .10f), r * .65f, Offset(size.width * .88f, size.height * .22f))
                drawCircle(Color.Black.copy(alpha = .17f), r * .45f, Offset(size.width * .12f, size.height * .78f))
                drawCircle(Color.White.copy(alpha = .13f), r * .30f, Offset(size.width * .85f, size.height * .80f))
            }
            Icon(Icons.Rounded.MusicNote, null, tint = Color.White.copy(alpha = .87f), modifier = Modifier.fillMaxSize(.35f))
        }
    }
}