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
import kotlinx.coroutines.withContext
import kotlin.math.absoluteValue

private val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
}
private val noArtwork = mutableSetOf<String>()
private val colors = listOf(
    listOf(Color(0xFF225C51), Color(0xFF80D5AA)),
    listOf(Color(0xFF34315A), Color(0xFFC3A5E8)),
    listOf(Color(0xFF623B2A), Color(0xFFF2C28D)),
    listOf(Color(0xFF204956), Color(0xFF84BFDA))
)

@Composable
fun Artwork(track: Track?, modifier: Modifier = Modifier, corner: Int = 16) {
    val context = LocalContext.current
    val uri = track?.uri
    val bitmap by produceState<Bitmap?>(null, uri) {
        value = null
        if (uri == null) return@produceState
        value = withContext(Dispatchers.IO) {
            cache.get(uri)?.let { return@withContext it }
            if (synchronized(noArtwork) { uri in noArtwork }) return@withContext null
            val retriever = MediaMetadataRetriever()
            val result = runCatching {
                retriever.setDataSource(context, Uri.parse(uri))
                val bytes = retriever.embeddedPicture ?: return@runCatching null
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                var sample = 1
                while (maxOf(opts.outWidth, opts.outHeight) / sample > 900) sample *= 2
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            }.getOrNull()
            runCatching { retriever.release() }
            if (result != null) cache.put(uri, result)
            else synchronized(noArtwork) { noArtwork.add(uri) }
            result
        }
    }
    val palette = colors[((track?.album?.hashCode() ?: 0) % colors.size).absoluteValue]
    Box(modifier.clip(RoundedCornerShape(corner.dp)).background(Brush.linearGradient(palette)), contentAlignment = Alignment.Center) {
        val art = bitmap
        if (art != null) {
            Image(art.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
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
