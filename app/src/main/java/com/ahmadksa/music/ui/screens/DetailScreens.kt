package com.ahmadksa.music.ui.screens

import com.ahmadksa.music.ui.leftToRight
import com.ahmadksa.music.ui.joinDetails
import com.ahmadksa.music.ui.isolated
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmadksa.music.R
import com.ahmadksa.music.data.Song
import com.ahmadksa.music.ui.AlbumKey
import com.ahmadksa.music.ui.LocalAppState
import com.ahmadksa.music.ui.Overlay
import com.ahmadksa.music.ui.SmartList
import com.ahmadksa.music.ui.components.EmptyState
import com.ahmadksa.music.ui.components.PlayShuffleButtons
import com.ahmadksa.music.ui.components.SectionHeader
import com.ahmadksa.music.ui.components.SongArtwork
import com.ahmadksa.music.ui.formatDuration
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
private fun songSummary(songs: List<Song>): String =
    joinDetails(
        listOf(
            pluralStringResource(R.plurals.song_count, songs.size, songs.size.toString()),
            formatDuration(songs.sumOf { it.durationMs }),
        ),
    )

/** Leaves the page when the thing it shows no longer exists, for example after its last song was deleted. */
@Composable
private fun CloseWhenGone(loaded: Boolean, exists: Boolean) {
    val navigator = LocalAppState.current.navigator
    LaunchedEffect(loaded, exists) { if (loaded && !exists) navigator.back() }
}

@Composable
fun AlbumScreen(id: Long) {
    val state = LocalAppState.current
    val library by state.app.media.library.collectAsStateWithLifecycle()
    val album = library.albums.find { it.id == id }
    CloseWhenGone(library.loaded, album != null)
    if (album == null) return
    Page(
        title = album.title,
        subtitle = joinDetails(listOfNotNull(album.artist, album.year.takeIf { it > 0 }?.toString())),
        actions = { AddAllAction(album.songs) },
    ) { padding ->
        SongList(album.songs, padding, showTrackNumbers = album.songs.any { it.track % 1000 > 0 }) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                SongArtwork(
                    album.songs.firstOrNull(),
                    Modifier.size(248.dp),
                    MaterialTheme.shapes.extraLarge,
                    stringResource(R.string.artwork),
                )
                CollectionActions(album.songs)
            }
        }
    }
}

@Composable
private fun CollectionActions(songs: List<Song>) {
    val player = LocalAppState.current.player
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Text(
            songSummary(songs),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 12.dp),
        )
        PlayShuffleButtons(
            onPlay = { player.play(songs) },
            onShuffle = { player.shuffle(songs) },
            Modifier.padding(bottom = 16.dp),
        )
    }
}

@Composable
private fun AddAllAction(songs: List<Song>) {
    val state = LocalAppState.current
    FilledTonalIconButton(
        onClick = { state.overlay = Overlay.PickPlaylist(songs) }, shapes = IconButtonDefaults.shapes(),
    ) { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(R.string.add_to_playlist)) }
}

@Composable
fun ArtistScreen(id: Long) {
    val state = LocalAppState.current
    val library by state.app.media.library.collectAsStateWithLifecycle()
    val artist = library.artists.find { it.id == id }
    CloseWhenGone(library.loaded, artist != null)
    if (artist == null) return
    val albumIds = artist.songs.mapTo(HashSet()) { it.albumId }
    val albums = library.albums.filter { it.id in albumIds }
    Page(
        title = artist.name,
        subtitle = pluralStringResource(R.plurals.album_count, albums.size, albums.size.toString()),
        actions = { AddAllAction(artist.songs) },
    ) { padding ->
        SongList(artist.songs, padding) {
            Column {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    SongArtwork(artist.songs.firstOrNull(), Modifier.size(220.dp), MaterialShapes.Cookie12Sided.toShape())
                }
                CollectionActions(artist.songs)
                if (albums.size > 1) {
                    SectionHeader(stringResource(R.string.albums))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(albums, key = { it.id }) { album ->
                            AlbumCard(album, Modifier.width(152.dp)) { state.open(AlbumKey(album.id)) }
                        }
                    }
                    SectionHeader(stringResource(R.string.songs))
                }
            }
        }
    }
}

@Composable
fun FolderScreen(path: String) {
    val state = LocalAppState.current
    val library by state.app.media.library.collectAsStateWithLifecycle()
    val folder = library.folders.find { it.path == path }
    CloseWhenGone(library.loaded, folder != null)
    if (folder == null) return
    Page(title = folder.name, subtitle = folder.path.leftToRight(), actions = { AddAllAction(folder.songs) }) { padding ->
        SongList(folder.songs, padding) { CollectionActions(folder.songs) }
    }
}

@Composable
fun SmartListScreen(kind: SmartList) {
    val state = LocalAppState.current
    val user = state.app.user
    val library by state.app.media.library.collectAsStateWithLifecycle()
    val favorites by user.favorites.collectAsStateWithLifecycle()
    val recent by user.recentlyPlayed.collectAsStateWithLifecycle()
    val most by user.mostPlayed.collectAsStateWithLifecycle()
    val added = remember(library) { library.songs.sortedByDescending { it.dateAddedSec } }
    class Spec(val title: Int, val songs: List<Song>, val icon: ImageVector, val empty: Int, val emptyBody: Int)
    val spec = when (kind) {
        SmartList.FAVORITES -> Spec(R.string.favorites, favorites, Icons.Rounded.Favorite, R.string.empty_favorites, R.string.empty_favorites_body)
        SmartList.RECENTLY_PLAYED -> Spec(R.string.recently_played, recent, Icons.Rounded.History, R.string.empty_history, R.string.empty_history_body)
        SmartList.MOST_PLAYED -> Spec(R.string.most_played, most, Icons.Rounded.Whatshot, R.string.empty_history, R.string.empty_history_body)
        SmartList.RECENTLY_ADDED -> Spec(R.string.recently_added, added, Icons.Rounded.NewReleases, R.string.empty_songs, R.string.empty_songs_body)
    }
    Page(
        title = stringResource(spec.title),
        actions = { if (spec.songs.isNotEmpty()) AddAllAction(spec.songs) },
    ) { padding ->
        if (spec.songs.isEmpty()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
                item { EmptyState(spec.icon, stringResource(spec.empty), stringResource(spec.emptyBody)) }
            }
        } else {
            SongList(spec.songs, padding) { CollectionActions(spec.songs) }
        }
    }
}

@Composable
fun PlaylistScreen(id: Long) {
    val state = LocalAppState.current
    val playlists by state.app.user.playlists.collectAsStateWithLifecycle()
    val playlist = playlists.find { it.id == id } ?: return
    var editing by remember { mutableStateOf(false) }
    Page(
        title = playlist.name,
        actions = {
            if (playlist.songs.size > 1) {
                if (editing) {
                    FilledIconButton(onClick = { editing = false }, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.Rounded.Check, stringResource(R.string.done))
                    }
                } else {
                    IconButton(onClick = { editing = true }, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.Rounded.SwapVert, stringResource(R.string.edit_order))
                    }
                }
            }
            IconButton(
                onClick = { state.overlay = Overlay.RenamePlaylist(id, playlist.name) }, shapes = IconButtonDefaults.shapes(),
            ) { Icon(Icons.Rounded.Edit, stringResource(R.string.rename)) }
            IconButton(
                onClick = { state.overlay = Overlay.DeletePlaylist(id, playlist.name) }, shapes = IconButtonDefaults.shapes(),
            ) { Icon(Icons.Rounded.DeleteOutline, stringResource(R.string.delete)) }
        },
    ) { padding ->
        when {
            playlist.songs.isEmpty() -> LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
                item {
                    EmptyState(
                        Icons.AutoMirrored.Rounded.PlaylistPlay,
                        stringResource(R.string.empty_playlist),
                        stringResource(R.string.empty_playlist_body),
                    )
                }
            }
            editing -> ReorderSongs(playlist.songs, padding) { ids ->
                state.app.scope.launch { state.app.user.reorderPlaylist(id, ids) }
            }
            else -> SongList(playlist.songs, padding, playlistId = id) { CollectionActions(playlist.songs) }
        }
    }
}

@Composable
private fun ReorderSongs(initial: List<Song>, padding: PaddingValues, onChange: (List<Long>) -> Unit) {
    val haptics = LocalHapticFeedback.current
    var songs by remember { mutableStateOf(initial) }
    val list = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(list) { from, to ->
        songs = songs.toMutableList().apply { add(to.index, removeAt(from.index)) }
        haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
    }
    LazyColumn(
        state = list,
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(songs, key = { _, s -> s.id }) { i, song ->
            ReorderableItem(reorder, key = song.id) {
                SegmentedListItem(
                    shapes = ListItemDefaults.segmentedShapes(i, songs.size),
                    verticalAlignment = Alignment.CenterVertically,
                    leadingContent = { SongArtwork(song, Modifier.size(48.dp), MaterialTheme.shapes.medium) },
                    supportingContent = { Text(song.artist.isolated(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    trailingContent = {
                        Box(
                            Modifier.size(48.dp).draggableHandle(
                                onDragStarted = { haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) },
                                onDragStopped = {
                                    haptics.performHapticFeedback(HapticFeedbackType.GestureEnd)
                                    onChange(songs.map { it.id })
                                },
                            ),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.DragHandle, stringResource(R.string.drag_to_reorder)) }
                    },
                    modifier = Modifier.padding(horizontal = 12.dp),
                ) { Text(song.title.isolated(), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}
