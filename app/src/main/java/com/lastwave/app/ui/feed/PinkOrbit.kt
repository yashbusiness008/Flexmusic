package com.lastwave.app.ui.feed

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lastwave.app.R
import com.lastwave.app.data.music.YouTubeMusicTrack
import com.lastwave.app.data.music.YouTubePlaylistSummary
import com.lastwave.app.ui.common.ArtworkImage
import com.lastwave.app.util.ArtistHelper

@Composable
internal fun PinkOrbit(
    tracks: List<YouTubeMusicTrack>,
    albums: List<YouTubePlaylistSummary>,
    onAlbum: (YouTubePlaylistSummary) -> Unit,
    onTrack: (Int) -> Unit,
    onLaunch: () -> Unit,
    onReleases: () -> Unit,
    onDownloads: () -> Unit,
    onExplore: () -> Unit,
) {
    val releases = stringResource(R.string.orbit_fresh)
    val explore = stringResource(R.string.orbit_explore)
    val downloads = stringResource(R.string.orbit_saved)
    val mix = stringResource(if (tracks.isEmpty()) R.string.orbit_find else R.string.orbit_mix)
    val inset = PaddingValues(horizontal = 18.dp)
    Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 16.dp)) {
        LazyRow(contentPadding = inset, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            item("orbit") {
                CoverCard("Pink Orbit", mix, R.drawable.flex_orbit, null,
                    if (tracks.isEmpty()) Icons.Rounded.Search else Icons.Rounded.PlayArrow,
                    Modifier.widthIn(max = 336.dp).fillParentMaxWidth(.73f), onLaunch)
            }
            items(albums.take(7)) { album ->
                CoverCard(album.title, album.author?.let(ArtistHelper::primaryArtist) ?: releases,
                    null, album.artworkUrl, Icons.Rounded.ArrowForward,
                    Modifier.widthIn(max = 336.dp).fillParentMaxWidth(.73f)) { onAlbum(album) }
            }
            item("releases") {
                CoverCard(releases, explore, R.drawable.flex_woods, null, Icons.Rounded.ArrowForward,
                    Modifier.widthIn(max = 336.dp).fillParentMaxWidth(.73f), onReleases)
            }
        }
        Text(
            stringResource(if (tracks.isEmpty()) R.string.feed_discover else R.string.feed_quick_picks),
            modifier = Modifier.padding(start = 18.dp, top = 17.dp, bottom = 10.dp, end = 18.dp),
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
        )
        LazyRow(contentPadding = inset, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (tracks.isEmpty()) {
                item { Shortcut(explore, R.drawable.flex_bloom, onExplore) }
                item { Shortcut(downloads, R.drawable.flex_woods, onDownloads) }
                item { Shortcut(releases, R.drawable.orbit_dusk, onReleases) }
            } else {
                items(minOf(tracks.size, 10)) { i ->
                    val song = tracks[i]
                    Column(Modifier.width(142.dp).clip(RoundedCornerShape(16.dp)).clickable { onTrack(i) }) {
                        ArtworkImage(song.title, song.artist, song.artworkUrl, Icons.Rounded.Album,
                            Modifier.size(142.dp).clip(RoundedCornerShape(18.dp)))
                        Text(song.title, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleSmall,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(song.artist, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                item { Shortcut(downloads, R.drawable.flex_woods, onDownloads) }
                item { Shortcut(explore, R.drawable.flex_bloom, onExplore) }
            }
        }
    }
}

@Composable
private fun CoverCard(
    title: String, subtitle: String, image: Int?, url: String?, icon: ImageVector,
    modifier: Modifier, onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(28.dp)
    Box(modifier.heightIn(min = 246.dp).aspectRatio(1.02f).clip(shape)
        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        .border(1.dp, Color.White.copy(alpha = .26f), shape).clickable(onClick = onClick)) {
        if (image != null) {
            Image(painterResource(image), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        } else {
            ArtworkImage(title, subtitle, url, Icons.Rounded.Album, Modifier.matchParentSize())
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to Color.Transparent, .35f to Color.Transparent, 1f to Color.Black.copy(alpha = .88f))))
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(title, color = Color.White, style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(subtitle, color = Color.White.copy(alpha = .9f), style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.size(46.dp).background(Color.White.copy(alpha = .19f), CircleShape)
                .border(1.dp, Color.White.copy(alpha = .5f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Color.White)
            }
        }
    }
}

@Composable
private fun Shortcut(title: String, image: Int, action: () -> Unit) {
    Box(Modifier.size(144.dp).clip(RoundedCornerShape(20.dp)).clickable(onClick = action)) {
        Image(painterResource(image), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            .2f to Color.Transparent, 1f to Color.Black.copy(alpha = .85f))))
        Text(title, modifier = Modifier.align(Alignment.BottomStart).padding(12.dp),
            color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
