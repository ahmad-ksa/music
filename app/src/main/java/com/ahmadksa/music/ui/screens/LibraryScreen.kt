package com.ahmadksa.music.ui.screens

import com.ahmadksa.music.ui.components.WithScrollToTop
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import com.ahmadksa.music.ui.leftToRight
import com.ahmadksa.music.ui.joinDetails
import com.ahmadksa.music.ui.isolated
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmadksa.music.R
import com.ahmadksa.music.data.Album
import com.ahmadksa.music.data.AppSettings
import com.ahmadksa.music.data.Artist
import com.ahmadksa.music.data.Folder
import com.ahmadksa.music.data.Song
import com.ahmadksa.music.data.sortedBy
import com.ahmadksa.music.ui.AlbumKey
import com.ahmadksa.music.ui.ArtistKey
import com.ahmadksa.music.ui.FolderKey
import com.ahmadksa.music.ui.LocalAppState
import com.ahmadksa.music.ui.Overlay
import com.ahmadksa.music.ui.PlaylistKey
import com.ahmadksa.music.ui.SmartList
import com.ahmadksa.music.ui.SmartListKey
import com.ahmadksa.music.ui.components.EmptyState
import com.ahmadksa.music.ui.components.PlayShuffleButtons
import com.ahmadksa.music.ui.components.SongArtwork
import com.ahmadksa.music.ui.components.SongRow

private enum class LibraryTab(val label: Int) {
    SONGS(R.string.songs),
    PLAYLISTS(R.string.playlists),
    ALBUMS(R.string.albums),
    ARTISTS(R.string.artists),
    FOLDERS(R.string.folders),
}

@Composable
fun LibraryScreen() {
    val state = LocalAppState.current
    val library by state.app.media.library.collectAsStateWithLifecycle()
    val refreshing by state.app.media.refreshing.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(LibraryTab.SONGS) }
    var pulled by remember { mutableStateOf(false) }
    if (!refreshing && pulled) pulled = false

    Page(
        title = stringResource(R.string.library),
        showBack = false,
        actions = {
            when (tab) {
                LibraryTab.SONGS -> FilledTonalIconButton(
                    onClick = { state.overlay = Overlay.SortSongs }, shapes = IconButtonDefaults.shapes(),
                ) { Icon(Icons.AutoMirrored.Rounded.Sort, stringResource(R.string.sort_by)) }
                LibraryTab.PLAYLISTS -> FilledTonalIconButton(
                    onClick = { state.overlay = Overlay.NewPlaylist(emptyList()) }, shapes = IconButtonDefaults.shapes(),
                ) { Icon(Icons.Rounded.Add, stringResource(R.string.new_playlist)) }
                else -> Unit
            }
        },
    ) { padding ->
        Column {
            TabButtons(tab) { tab = it }
            val pull = rememberPullToRefreshState()
            PullToRefreshBox(
                isRefreshing = pulled,
                onRefresh = { pulled = true; state.app.media.refresh() },
                state = pull,
                indicator = {
                    PullToRefreshDefaults.LoadingIndicator(pull, pulled, Modifier.align(Alignment.TopCenter))
                },
                modifier = Modifier.fillMaxSize(),
            ) {
                AnimatedContent(tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "tab") { current ->
                    if (library.loaded && library.songs.isEmpty() && current != LibraryTab.PLAYLISTS) {
                        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) { item { EmptyMusic() } }
                    } else {
                        when (current) {
                            LibraryTab.SONGS -> Songs(library.songs, padding)
                            LibraryTab.PLAYLISTS -> Playlists(padding)
                            LibraryTab.ALBUMS -> Albums(library.albums, padding)
                            LibraryTab.ARTISTS -> Artists(library.artists, padding)
                            LibraryTab.FOLDERS -> Folders(library.folders, padding)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabButtons(selected: LibraryTab, onSelect: (LibraryTab) -> Unit) {
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        LibraryTab.entries.forEachIndexed { i, tab ->
            ToggleButton(
                checked = tab == selected,
                onCheckedChange = {
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onSelect(tab)
                },
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    LibraryTab.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                modifier = Modifier.semantics { role = Role.Tab },
            ) { Text(stringResource(tab.label), maxLines = 1) }
        }
    }
}

@Composable
private fun Songs(all: List<Song>, padding: PaddingValues) {
    val state = LocalAppState.current
    val settings by state.app.settings.settings.collectAsStateWithLifecycle(AppSettings())
    val songs = remember(all, settings.songSort, settings.songSortDescending) {
        all.sortedBy(settings.songSort, settings.songSortDescending)
    }
    SongList(songs, padding.plusTop(8.dp)) {
        PlayShuffleButtons(
            onPlay = { state.player.play(songs) },
            onShuffle = { state.player.shuffle(songs) },
            Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp),
        )
    }
}

@Composable
fun SongList(
    songs: List<Song>,
    padding: PaddingValues,
    playlistId: Long? = null,
    showTrackNumbers: Boolean = false,
    header: @Composable () -> Unit = {},
) {
    val state = LocalAppState.current
    val playing by state.player.state.collectAsStateWithLifecycle()
    val scroll = rememberLazyListState()
    WithScrollToTop(scroll) {
        LazyColumn(
            state = scroll,
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            item(key = "header") { header() }
            itemsIndexed(songs, key = { _, s -> s.id }) { i, song ->
                SongRow(
                    song, i, songs.size,
                    isCurrent = playing.nowPlaying?.songId == song.id,
                    isPlaying = playing.isPlaying,
                    onClick = { state.player.play(songs, i) },
                    onMenu = { state.overlay = Overlay.SongMenu(song, playlistId) },
                    showTrackNumber = showTrackNumbers,
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

@Composable
private fun Playlists(padding: PaddingValues) {
    val state = LocalAppState.current
    val playlists by state.app.user.playlists.collectAsStateWithLifecycle()
    val favorites by state.app.user.favorites.collectAsStateWithLifecycle()
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = padding.plusTop(8.dp),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
    ) {
        item(key = "favorites") {
            SegmentedListItem(
                onClick = { state.open(SmartListKey(SmartList.FAVORITES)) },
                shapes = ListItemDefaults.segmentedShapes(0, playlists.size + 1),
                verticalAlignment = Alignment.CenterVertically,
                leadingContent = {
                    androidx.compose.material3.Surface(
                        Modifier.size(56.dp), MaterialShapes.Cookie9Sided.toShape(), MaterialTheme.colorScheme.tertiaryContainer,
                    ) { Icon(Icons.Rounded.Favorite, null, Modifier.padding(16.dp)) }
                },
                supportingContent = { Text(pluralStringResource(R.plurals.song_count, favorites.size, favorites.size.toString())) },
                modifier = Modifier.padding(horizontal = 12.dp),
            ) { Text(stringResource(R.string.favorites), style = MaterialTheme.typography.bodyLargeEmphasized) }
        }
        itemsIndexed(playlists, key = { _, p -> p.id }) { i, playlist ->
            SegmentedListItem(
                onClick = { state.open(PlaylistKey(playlist.id)) },
                shapes = ListItemDefaults.segmentedShapes(i + 1, playlists.size + 1),
                verticalAlignment = Alignment.CenterVertically,
                leadingContent = { SongArtwork(playlist.songs.firstOrNull(), Modifier.size(56.dp), MaterialTheme.shapes.large) },
                supportingContent = {
                    Text(pluralStringResource(R.plurals.song_count, playlist.songs.size, playlist.songs.size.toString()))
                },
                modifier = Modifier.padding(horizontal = 12.dp).animateItem(),
            ) { Text(playlist.name.isolated(), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        if (playlists.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    Icons.AutoMirrored.Rounded.PlaylistPlay,
                    stringResource(R.string.new_playlist),
                    stringResource(R.string.empty_playlists_body),
                ) {
                    Button(onClick = { state.overlay = Overlay.NewPlaylist(emptyList()) }, shapes = ButtonDefaults.shapes()) {
                        Text(stringResource(R.string.create))
                    }
                }
            }
        }
    }
}

@Composable
private fun Albums(albums: List<Album>, padding: PaddingValues) {
    val state = LocalAppState.current
    val scroll = rememberLazyGridState()
    WithScrollToTop(scroll) {
        LazyVerticalGrid(
            state = scroll,
            columns = GridCells.Adaptive(152.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = padding.calculateBottomPadding()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(albums, key = { it.id }) { album -> AlbumCard(album) { state.open(AlbumKey(album.id)) } }
        }
    }
}

@Composable
fun AlbumCard(album: Album, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.clip(MaterialTheme.shapes.extraLarge).clickable(onClick = onClick)) {
        SongArtwork(album.songs.firstOrNull(), Modifier.fillMaxWidth().aspectRatio(1f), MaterialTheme.shapes.extraLarge)
        Text(
            album.title.isolated(),
            style = MaterialTheme.typography.titleMediumEmphasized,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp),
        )
        Text(
            album.artist.isolated(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
        )
    }
}

@Composable
private fun Artists(artists: List<Artist>, padding: PaddingValues) {
    val state = LocalAppState.current
    val shapes = listOf(
        MaterialShapes.Cookie9Sided.toShape(), MaterialShapes.Clover8Leaf.toShape(),
        MaterialShapes.Cookie12Sided.toShape(), MaterialShapes.Sunny.toShape(), MaterialShapes.Cookie6Sided.toShape(),
    )
    val scroll = rememberLazyGridState()
    WithScrollToTop(scroll) {
        LazyVerticalGrid(
            state = scroll,
            columns = GridCells.Adaptive(112.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = padding.calculateBottomPadding()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(artists, key = { it.id }) { artist ->
                Column(
                    Modifier.clip(MaterialTheme.shapes.extraLarge).clickable { state.open(ArtistKey(artist.id)) }.padding(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    SongArtwork(
                        artist.songs.firstOrNull(),
                        Modifier.fillMaxWidth().aspectRatio(1f),
                        shapes[Math.floorMod(artist.id, shapes.size.toLong()).toInt()],
                    )
                    Text(
                        artist.name.isolated(),
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Text(
                        pluralStringResource(R.plurals.song_count, artist.songs.size, artist.songs.size.toString()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun Folders(folders: List<Folder>, padding: PaddingValues) {
    val state = LocalAppState.current
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = padding.plusTop(8.dp),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
    ) {
        itemsIndexed(folders, key = { _, f -> f.path }) { i, folder ->
            SegmentedListItem(
                onClick = { state.open(FolderKey(folder.path)) },
                shapes = ListItemDefaults.segmentedShapes(i, folders.size),
                leadingContent = { Icon(Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.primary) },
                supportingContent = {
                    Text(joinDetails(listOf(pluralStringResource(R.plurals.song_count, folder.songs.size, folder.songs.size.toString()), folder.path.leftToRight())), maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                modifier = Modifier.padding(horizontal = 12.dp),
            ) { Text(folder.name.isolated(), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}
