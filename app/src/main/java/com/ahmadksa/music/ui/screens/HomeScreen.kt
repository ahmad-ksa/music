package com.ahmadksa.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmadksa.music.R
import com.ahmadksa.music.data.Song
import com.ahmadksa.music.data.VideoInProgress
import com.ahmadksa.music.ui.LocalAppState
import com.ahmadksa.music.ui.Overlay
import com.ahmadksa.music.ui.SettingsKey
import com.ahmadksa.music.ui.SmartList
import com.ahmadksa.music.ui.SmartListKey
import com.ahmadksa.music.ui.components.EmptyState
import com.ahmadksa.music.ui.components.SectionHeader
import com.ahmadksa.music.ui.components.SongArtwork
import com.ahmadksa.music.ui.components.SongRow
import com.ahmadksa.music.ui.components.VideoThumbnail
import com.ahmadksa.music.video.VideoPlayerActivity
import java.time.LocalTime

@Composable
fun HomeScreen() {
    val state = LocalAppState.current
    val library by state.app.media.library.collectAsStateWithLifecycle()
    val recent by state.app.user.recentlyPlayed.collectAsStateWithLifecycle()
    val videos by state.app.user.videosInProgress.collectAsStateWithLifecycle()
    val playing by state.player.state.collectAsStateWithLifecycle()
    val newest = remember(library) { library.songs.sortedByDescending { it.dateAddedSec } }
    val greeting = when (LocalTime.now().hour) {
        in 4..11 -> R.string.good_morning
        in 12..16 -> R.string.good_afternoon
        else -> R.string.good_evening
    }
    Page(
        title = stringResource(greeting),
        subtitle = if (library.songs.isEmpty()) null
        else pluralStringResource(R.plurals.song_count, library.songs.size, library.songs.size),
        showBack = false,
        actions = {
            FilledTonalIconButton(onClick = { state.open(SettingsKey) }, shapes = IconButtonDefaults.shapes()) {
                Icon(Icons.Rounded.Settings, stringResource(R.string.settings))
            }
        },
    ) { padding ->
        if (library.loaded && library.songs.isEmpty()) {
            LazyColumn(contentPadding = padding) {
                item { EmptyMusic() }
                if (videos.isNotEmpty()) item { ContinueWatching(videos) }
            }
            return@Page
        }
        LazyColumn(contentPadding = padding, verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            item(key = "hero") {
                val hero = remember(recent.isEmpty(), newest) {
                    (recent.distinctBy { it.albumId } + newest.distinctBy { it.albumId }).distinctBy { it.albumId }.take(10)
                }
                if (hero.isNotEmpty()) HeroCarousel(hero)
            }
            item(key = "shuffle") {
                Button(
                    onClick = { state.player.shuffle(library.songs) },
                    shapes = ButtonDefaults.shapesFor(72.dp),
                    contentPadding = ButtonDefaults.contentPaddingFor(72.dp),
                    modifier = Modifier.padding(horizontal = 16.dp).padding(top = 16.dp).fillMaxWidth().heightIn(min = 72.dp),
                ) {
                    Icon(Icons.Rounded.Shuffle, null, Modifier.size(28.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.shuffle_all), style = MaterialTheme.typography.titleLargeEmphasized)
                }
            }
            item(key = "smart") { SmartTiles() }
            if (videos.isNotEmpty()) item(key = "videos") { ContinueWatching(videos) }
            if (recent.isNotEmpty()) {
                item(key = "recent_header") {
                    SectionHeader(stringResource(R.string.recently_played)) {
                        state.open(SmartListKey(SmartList.RECENTLY_PLAYED))
                    }
                }
                val shown = recent.take(4)
                itemsIndexed(shown, key = { _, s -> "r${s.id}" }) { i, song ->
                    SongRow(
                        song, i, shown.size,
                        isCurrent = playing.nowPlaying?.songId == song.id,
                        isPlaying = playing.isPlaying,
                        onClick = { state.player.play(recent, i) },
                        onMenu = { state.overlay = Overlay.SongMenu(song) },
                    )
                }
            }
            item(key = "new_header") {
                SectionHeader(stringResource(R.string.recently_added)) {
                    state.open(SmartListKey(SmartList.RECENTLY_ADDED))
                }
            }
            val shown = newest.take(6)
            itemsIndexed(shown, key = { _, s -> "n${s.id}" }) { i, song ->
                SongRow(
                    song, i, shown.size,
                    isCurrent = playing.nowPlaying?.songId == song.id,
                    isPlaying = playing.isPlaying,
                    onClick = { state.player.play(newest, i) },
                    onMenu = { state.overlay = Overlay.SongMenu(song) },
                )
            }
        }
    }
}

@Composable
fun EmptyMusic() {
    val state = LocalAppState.current
    EmptyState(
        Icons.Rounded.LibraryMusic,
        stringResource(R.string.empty_songs),
        stringResource(R.string.empty_songs_body),
    ) {
        Button(onClick = state.app.media::refresh, shapes = ButtonDefaults.shapes()) {
            Text(stringResource(R.string.rescan))
        }
    }
}

@Composable
private fun HeroCarousel(songs: List<Song>) {
    val player = LocalAppState.current.player
    val carousel = rememberCarouselState { songs.size }
    HorizontalMultiBrowseCarousel(
        state = carousel,
        preferredItemWidth = 220.dp,
        itemSpacing = 8.dp,
        contentPadding = PaddingValues(horizontal = 16.dp),
        modifier = Modifier.fillMaxWidth().height(236.dp),
    ) { index ->
        val song = songs[index]
        Box(
            Modifier
                .fillMaxSize()
                .maskClip(MaterialTheme.shapes.extraLarge)
                .clickable(onClickLabel = stringResource(R.string.play)) { player.play(songs, index) },
        ) {
            SongArtwork(song, Modifier.fillMaxSize())
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    // Labels only fit once the item is wide enough to read them.
                    .graphicsLayer {
                        val info = carouselItemDrawInfo
                        val range = info.maxSize - info.minSize
                        alpha = if (range <= 0f) 1f else (((info.size - info.minSize) / range - 0.8f) * 5f).coerceIn(0f, 1f)
                    }
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))))
                    .padding(start = 20.dp, end = 20.dp, top = 48.dp, bottom = 18.dp),
            ) {
                Text(
                    song.title,
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    song.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SmartTiles() {
    val state = LocalAppState.current
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.padding(horizontal = 16.dp).padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SmartTile(
            Icons.Rounded.Favorite, R.string.favorites, MaterialShapes.Cookie9Sided.toShape(),
            scheme.tertiaryContainer, scheme.onTertiaryContainer, scheme.tertiary, scheme.onTertiary, Modifier.weight(1f),
        ) { state.open(SmartListKey(SmartList.FAVORITES)) }
        SmartTile(
            Icons.AutoMirrored.Rounded.TrendingUp, R.string.most_played, MaterialShapes.Clover4Leaf.toShape(),
            scheme.secondaryContainer, scheme.onSecondaryContainer, scheme.secondary, scheme.onSecondary, Modifier.weight(1f),
        ) { state.open(SmartListKey(SmartList.MOST_PLAYED)) }
        SmartTile(
            Icons.Rounded.History, R.string.recently_played, MaterialShapes.Sunny.toShape(),
            scheme.primaryContainer, scheme.onPrimaryContainer, scheme.primary, scheme.onPrimary, Modifier.weight(1f),
        ) { state.open(SmartListKey(SmartList.RECENTLY_PLAYED)) }
    }
}

@Composable
private fun SmartTile(
    icon: ImageVector,
    label: Int,
    shape: androidx.compose.ui.graphics.Shape,
    container: Color,
    content: Color,
    badge: Color,
    onBadge: Color,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Surface(onClick = onClick, color = container, contentColor = content, shape = MaterialTheme.shapes.extraLarge, modifier = modifier) {
        Column(Modifier.heightIn(min = 124.dp).padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.size(48.dp).clip(shape).background(badge), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(22.dp), tint = onBadge)
            }
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(label),
                style = MaterialTheme.typography.titleSmallEmphasized,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ContinueWatching(videos: List<VideoInProgress>) {
    val context = androidx.compose.ui.platform.LocalContext.current
    Column {
        SectionHeader(stringResource(R.string.continue_watching))
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(videos.take(10), key = { it.video.id }) { item ->
                Column(
                    Modifier.width(220.dp).clip(MaterialTheme.shapes.large)
                        .clickable { VideoPlayerActivity.start(context, item.video) },
                ) {
                    Box {
                        VideoThumbnail(item.video, Modifier.fillMaxWidth().aspectRatio(16 / 9f), MaterialTheme.shapes.large)
                        LinearWavyProgressIndicator(
                            progress = { item.fraction },
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.35f),
                            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp),
                        )
                    }
                    Text(
                        item.video.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(8.dp),
                    )
                }
            }
        }
    }
}
