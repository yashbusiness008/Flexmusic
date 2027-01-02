package com.lastwave.app.ui.feed

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import com.lastwave.app.ui.wrapped.components.Xp
import androidx.compose.material3.IconButton
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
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
    onMenu: (YouTubeMusicTrack) -> Unit,
    onLaunch: () -> Unit,
    onReleases: () -> Unit,
    onDownloads: () -> Unit,
    onExplore: () -> Unit,
) {
    val releases = stringResource(R.string.orbit_fresh)
    val explore = stringResource(R.string.orbit_explore)
    val downloads = stringResource(R.string.orbit_saved)
    val mix = stringResource(if (tracks.isEmpty()) R.string.orbit_find else R.string.orbit_mix)
    val colors = MaterialTheme.colorScheme
    val grid = rememberSaveable { mutableStateOf(true) }
    val featured = albums.take(5)
    val pager = rememberPagerState { featured.size + 2 }
    Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp)) {
        HorizontalPager(
            state = pager,
            contentPadding = PaddingValues(horizontal = 18.dp),
            pageSpacing = 12.dp,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            val album = featured.getOrNull(page - 1)
            when {
                page == 0 -> OrbitMix(tracks, mix, onLaunch)
                album != null -> CoverCard(album.title,
                    album.author?.let(ArtistHelper::primaryArtist) ?: releases,
                    null, album.artworkUrl, Icons.Rounded.ArrowForward) { onAlbum(album) }
                else -> CoverCard(releases, explore, R.drawable.flex_woods, null,
                    Icons.Rounded.ArrowForward, onReleases)
            }
        }
        Row(Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(pager.pageCount) { index ->
                val active = pager.currentPage == index
                Box(Modifier.height(5.dp).width(if (active) 19.dp else 5.dp)
                    .background(if (active) colors.primary else colors.onSurface.copy(alpha = .22f), CircleShape))
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 14.dp).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).background(colors.primaryContainer, Xp.cookie12()),
                contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.GraphicEq, null, Modifier.size(19.dp), tint = colors.onPrimaryContainer)
            }
            Spacer(Modifier.width(10.dp))
            Text(stringResource(if (tracks.isEmpty()) R.string.feed_discover else R.string.feed_quick_picks),
                modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold)
            if (tracks.isNotEmpty()) {
                IconButton(onClick = { grid.value = !grid.value }) {
                    Icon(if (grid.value) Icons.Rounded.FormatListBulleted else Icons.Rounded.Apps,
                        stringResource(if (grid.value) R.string.local_view_list_cd else R.string.local_view_grid_cd),
                        tint = colors.onSurface)
                }
                IconButton(onClick = onLaunch) {
                    Icon(Icons.Rounded.Shuffle, stringResource(R.string.feed_shuffle), tint = colors.primary)
                }
            }
        }
        if (tracks.isEmpty()) {
            LazyRow(contentPadding = PaddingValues(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                item { Shortcut(explore, R.drawable.flex_bloom, onExplore) }
                item { Shortcut(downloads, R.drawable.flex_woods, onDownloads) }
                item { Shortcut(releases, R.drawable.orbit_dusk, onReleases) }
            }
        } else {
            val pageSize = if (grid.value) 9 else 3
            val picks = tracks.take(27).chunked(pageSize)
            val songs = rememberPagerState { picks.size }
            HorizontalPager(state = songs, pageSpacing = 12.dp,
                contentPadding = PaddingValues(horizontal = 18.dp), modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top) { page ->
                if (grid.value) {
                    OrbitGrid(picks.getOrNull(page).orEmpty(), page * pageSize, onTrack, onMenu)
                } else Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    picks.getOrNull(page)?.forEachIndexed { position, song ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .clickable { onTrack(page * pageSize + position) }.padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            ArtworkImage(song.title, song.artist, song.artworkUrl, Icons.Rounded.Album,
                                Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)))
                            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                Text(song.title, style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(song.artist, style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { onMenu(song) }) {
                                Icon(Icons.Rounded.MoreHoriz, stringResource(R.string.feed_more_cd, song.title),
                                    tint = colors.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            Row(Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (picks.size > 1) repeat(picks.size) { index ->
                    Box(Modifier.size(5.dp).background(if (songs.currentPage == index) colors.primary
                        else colors.onSurface.copy(alpha = .22f), CircleShape))
                }
            }
        }
    }
}

@Composable
private fun OrbitMix(tracks: List<YouTubeMusicTrack>, action: String, onLaunch: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(26.dp)
    val artists = tracks.filter { it.artist.isNotBlank() }.distinctBy { it.artist }.take(3)
    Box(Modifier.fillMaxWidth().heightIn(min = 204.dp).clip(shape)
        .border(1.dp, Color.White.copy(alpha = .22f), shape).clickable(onClick = onLaunch)) {
        Image(painterResource(R.drawable.flex_orbit), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            .22f to Color.Transparent, .69f to Color.Black.copy(alpha = .5f), 1f to Color.Black.copy(alpha = .92f))))
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text("Pink Orbit", color = Color.White, style = MaterialTheme.typography.headlineLarge.copy(
                    fontFamily = FontFamily(Font(R.font.playfair_display_600_italic)),
                    fontSize = 36.sp, lineHeight = 44.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (artists.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy((-9).dp)) {
                            artists.forEach { song ->
                                ArtworkImage(song.title, song.artist, song.artworkUrl, Icons.Rounded.Album,
                                    Modifier.size(28.dp).clip(CircleShape).border(1.dp, Color.White, CircleShape))
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(artists.joinToString(" · ") { ArtistHelper.primaryArtist(it.artist) }.ifBlank { action },
                        color = Color.White, style = MaterialTheme.typography.labelMedium,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Box(Modifier.size(58.dp).background(colors.primaryContainer, Xp.cookie12()),
                contentAlignment = Alignment.Center) {
                Icon(if (tracks.isEmpty()) Icons.Rounded.Search else Icons.Rounded.PlayArrow,
                    action, Modifier.size(28.dp), tint = colors.onPrimaryContainer)
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun OrbitGrid(
    tracks: List<YouTubeMusicTrack>, offset: Int, onTrack: (Int) -> Unit, onMenu: (YouTubeMusicTrack) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(top = 5.dp).clip(RoundedCornerShape(23.dp)),
        verticalArrangement = Arrangement.spacedBy(5.dp)) {
        tracks.chunked(3).forEachIndexed { rowIndex, songs ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                songs.forEachIndexed { column, song ->
                    val shape = RoundedCornerShape(10.dp)
                    Box(Modifier.weight(1f).aspectRatio(1.08f).clip(shape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .combinedClickable(
                            onClickLabel = stringResource(R.string.feed_play_title_cd, song.title),
                            onLongClickLabel = stringResource(R.string.feed_more_cd, song.title),
                            onLongClick = { onMenu(song) },
                            onClick = { onTrack(offset + rowIndex * 3 + column) },
                        )) {
                        ArtworkImage(song.title, song.artist, song.artworkUrl, Icons.Rounded.Album, Modifier.matchParentSize())
                        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                            .25f to Color.Transparent, 1f to Color.Black.copy(alpha = .9f))))
                        Text(song.title, Modifier.align(Alignment.BottomStart).padding(9.dp),
                            color = Color.White, style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                repeat(3 - songs.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun CoverCard(
    title: String, subtitle: String, image: Int?, url: String?, icon: ImageVector, onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(26.dp)
    Box(Modifier.fillMaxWidth().heightIn(min = 204.dp).clip(shape)
        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        .border(1.dp, Color.White.copy(alpha = .23f), shape).clickable(onClick = onClick)) {
        if (image != null) {
            Image(painterResource(image), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        } else {
            ArtworkImage(title, subtitle, url, Icons.Rounded.Album, Modifier.matchParentSize())
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            .2f to Color.Transparent, 1f to Color.Black.copy(alpha = .8f))))
        Column(Modifier.align(Alignment.BottomStart).padding(20.dp)) {
            Text(title, color = Color.White,
                style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.background(Color.White.copy(alpha = .94f), CircleShape)
                .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = Color.Black, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text(subtitle, color = Color.Black, style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
