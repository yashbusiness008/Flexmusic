package com.lastwave.app.ui.feed

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lastwave.app.R

@Composable
internal fun PinkOrbit(
    canPlay: Boolean,
    onLaunch: () -> Unit,
    onReleases: () -> Unit,
    onDownloads: () -> Unit,
    onExplore: () -> Unit,
) {
    val forest = com.lastwave.app.ui.theme.LocalForestGlass.current
    val shape = RoundedCornerShape(if (forest) 24.dp else 30.dp)
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Box(
            Modifier.fillMaxWidth().clip(shape).background(Color(0xFF30152F))
                .border(1.dp, Color.White.copy(alpha = .32f), shape)
                .clickable(onClick = onLaunch),
        ) {
            Image(
                painterResource(R.drawable.orbit_dusk), null, Modifier.matchParentSize(),
                contentScale = ContentScale.FillBounds,
            )
            if (forest) {
                Box(Modifier.matchParentSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(
                    0f to Color.Transparent, .38f to Color(0x33152F29), 1f to Color(0xEA081612),
                )))
            }
            Column(
                Modifier.fillMaxWidth(.66f).padding(start = 20.dp, top = if (forest) 64.dp else 21.dp, bottom = 20.dp),
            ) {
                Text("F L E X   /   0 1", color = Color(0xFFFFCAE0), fontSize = 11.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1)
                Text("Pink Orbit", color = Color.White, style = MaterialTheme.typography.headlineLarge,
                    letterSpacing = (-1).sp, fontWeight = FontWeight.ExtraBold, maxLines = 2)
                Spacer(Modifier.height(22.dp))
                Row(
                    Modifier.background(Color.White.copy(alpha = .18f), CircleShape)
                        .border(1.dp, Color.White.copy(alpha = .48f), CircleShape)
                        .padding(horizontal = 15.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(if (canPlay) Icons.Rounded.PlayArrow else Icons.Rounded.Search, null,
                        modifier = Modifier.size(20.dp), tint = Color.White)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(if (canPlay) R.string.orbit_mix else R.string.orbit_find),
                        color = Color.White, style = MaterialTheme.typography.labelLarge,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(R.string.orbit_fresh to onReleases, R.string.orbit_explore to onExplore,
                R.string.orbit_saved to onDownloads).forEachIndexed { index, (label, action) ->
                Box(
                    Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape)
                        .background(if (index == 0) colors.primaryContainer else colors.surfaceContainerHigh)
                        .then(if (forest) Modifier.border(1.dp, Color.White.copy(alpha = .17f), CircleShape) else Modifier)
                        .clickable(onClick = action).padding(6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(label), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (index == 0) colors.onPrimaryContainer else colors.onSurface)
                }
            }
        }
    }
}
