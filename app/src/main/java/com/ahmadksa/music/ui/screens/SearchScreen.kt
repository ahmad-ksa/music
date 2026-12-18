package com.ahmadksa.music.ui.screens

import com.ahmadksa.music.ui.isolated
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmadksa.music.R
import com.ahmadksa.music.data.SearchResults
import com.ahmadksa.music.data.search
import com.ahmadksa.music.ui.AlbumKey
import com.ahmadksa.music.ui.ArtistKey
import com.ahmadksa.music.ui.LocalAppState
import com.ahmadksa.music.ui.Overlay
import com.ahmadksa.music.ui.components.EmptyState
import com.ahmadksa.music.ui.components.SectionHeader
import com.ahmadksa.music.ui.components.SongArtwork
import com.ahmadksa.music.ui.components.SongRow
import com.ahmadksa.music.video.VideoPlayerActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.size

@Composable
fun SearchScreen() {
    val state = LocalAppState.current
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val library by state.app.media.library.collectAsStateWithLifecycle()
    val playing by state.player.state.collectAsStateWithLifecycle()
    val recents by state.app.user.recentSearches.collectAsStateWithLifecycle(emptyList())
    var query by rememberSaveable { mutableStateOf("") }
    val results by produceState<Pair<String, SearchResults>?>(null, query, library) {
        if (query.isBlank()) {
            value = null
        } else {
            delay(80)
            value = query to withContext(Dispatchers.Default) { library.search(query) }
        }
    }
    fun keepQuery() {
        state.app.scope.launch { state.app.user.saveSearch(query) }
        keyboard?.hide()
    }
    val bottom = max(LocalBottomSpace.current, WindowInsets.ime.asPaddingValues().calculateBottomPadding()) + 16.dp

    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        Text(
            stringResource(R.string.search),
            style = MaterialTheme.typography.displaySmallEmphasized,
            modifier = Modifier.padding(start = 20.dp, top = 28.dp, bottom = 16.dp).semantics { heading() },
        )
        TextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(stringResource(R.string.search_hint), maxLines = 1) },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.clear))
                    }
                }
            },
            singleLine = true,
            shape = CircleShape,
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keepQuery() }),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 60.dp).testTag("search_field"),
        )
        val found = results
        LazyColumn(
            contentPadding = PaddingValues(top = 12.dp, bottom = bottom),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (found == null) {
                if (recents.isNotEmpty()) {
                    item(key = "recent_header") {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(R.string.recent_searches),
                                style = MaterialTheme.typography.titleMediumEmphasized,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = { state.app.scope.launch { state.app.user.clearSearches() } },
                                shapes = ButtonDefaults.shapes(),
                            ) { Text(stringResource(R.string.clear)) }
                        }
                    }
                    itemsIndexed(recents, key = { _, q -> "q$q" }) { i, text ->
                        SegmentedListItem(
                            onClick = { query = text; keyboard?.hide() },
                            shapes = ListItemDefaults.segmentedShapes(i, recents.size),
                            leadingContent = { Icon(Icons.Rounded.History, null) },
                            trailingContent = {
                                IconButton(
                                    onClick = { state.app.scope.launch { state.app.user.deleteSearch(text) } },
                                    shapes = IconButtonDefaults.shapes(),
                                ) { Icon(Icons.Rounded.Close, stringResource(R.string.remove)) }
                            },
                            modifier = Modifier.padding(horizontal = 12.dp).animateItem(),
                        ) { Text(text.isolated(), maxLines = 1) }
                    }
                }
                return@LazyColumn
            }
            val (searched, hits) = found
            if (hits.isEmpty) {
                item(key = "none") {
                    EmptyState(
                        Icons.Rounded.SearchOff,
                        stringResource(R.string.no_results, searched.trim().isolated()),
                        stringResource(R.string.no_results_body),
                    )
                }
            }
            if (hits.songs.isNotEmpty()) {
                item(key = "songs") { SectionHeader(stringResource(R.string.songs)) }
                itemsIndexed(hits.songs, key = { _, s -> "s${s.id}" }) { i, song ->
                    SongRow(
                        song, i, hits.songs.size,
                        isCurrent = playing.nowPlaying?.songId == song.id,
                        isPlaying = playing.isPlaying,
                        onClick = { keepQuery(); state.player.play(hits.songs, i) },
                        onMenu = { keyboard?.hide(); state.overlay = Overlay.SongMenu(song) },
                    )
                }
            }
            if (hits.artists.isNotEmpty()) {
                item(key = "artists") { SectionHeader(stringResource(R.string.artists)) }
                itemsIndexed(hits.artists, key = { _, a -> "a${a.id}" }) { i, artist ->
                    SegmentedListItem(
                        onClick = { keepQuery(); state.open(ArtistKey(artist.id)) },
                        shapes = ListItemDefaults.segmentedShapes(i, hits.artists.size),
                        leadingContent = { SongArtwork(artist.songs.firstOrNull(), Modifier.size(52.dp), CircleShape) },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    ) { Text(artist.name.isolated()) }
                }
            }
            if (hits.albums.isNotEmpty()) {
                item(key = "albums") { SectionHeader(stringResource(R.string.albums)) }
                item(key = "album_row") {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(hits.albums, key = { it.id }) { album ->
                            AlbumCard(album, Modifier.width(152.dp)) { keepQuery(); state.open(AlbumKey(album.id)) }
                        }
                    }
                }
            }
            if (hits.videos.isNotEmpty()) {
                item(key = "videos") { SectionHeader(stringResource(R.string.videos)) }
                items(hits.videos, key = { "v${it.id}" }) { video ->
                    VideoCard(video, null, Modifier.padding(horizontal = 16.dp)) {
                        keepQuery()
                        VideoPlayerActivity.start(context, video)
                    }
                }
            }
        }
    }
}
