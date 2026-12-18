package com.ahmadksa.music.ui

import com.ahmadksa.music.video.VideoPlayerActivity
import com.ahmadksa.music.ui.components.VideoThumbnail
import com.ahmadksa.music.data.VideoSort
import com.ahmadksa.music.data.Video
import androidx.compose.material.icons.rounded.PlayArrow
import android.net.Uri
import android.content.Context
import com.ahmadksa.music.ui.isolated
import com.ahmadksa.music.ui.formatMultiplier
import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmadksa.music.R
import com.ahmadksa.music.data.AppSettings
import com.ahmadksa.music.data.Song
import com.ahmadksa.music.data.SongSort
import com.ahmadksa.music.playback.SleepState
import com.ahmadksa.music.ui.components.SongArtwork
import com.ahmadksa.music.ui.components.ValueSlider
import com.ahmadksa.music.ui.components.fullSheetState
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun OverlayHost() {
    val state = LocalAppState.current
    val close = { state.overlay = null }
    when (val overlay = state.overlay) {
        null -> Unit
        is Overlay.SongMenu -> Sheet(close) { SongMenu(overlay.song, overlay.playlistId) }
        is Overlay.PickPlaylist -> Sheet(close) { PickPlaylist(overlay.songs) }
        Overlay.SleepTimer -> Sheet(close, scrolls = true) { SleepTimerSheet(close) }
        Overlay.Speed -> Sheet(close, scrolls = true) { SpeedSheet() }
        Overlay.SortSongs -> Sheet(close, scrolls = true) { SortSheet() }
        is Overlay.NewPlaylist -> NameDialog(R.string.new_playlist, R.string.create, "", close) { name ->
            state.app.scope.launch {
                state.app.user.createPlaylist(name, overlay.songs.map { it.id })
                state.message(
                    if (overlay.songs.isEmpty()) state.context.getString(R.string.playlist_created)
                    else state.context.getString(R.string.added_to_playlist, name.isolated()),
                )
            }
        }
        is Overlay.RenamePlaylist -> NameDialog(R.string.rename, R.string.save, overlay.name, close) { name ->
            state.app.scope.launch { state.app.user.renamePlaylist(overlay.id, name) }
        }
        is Overlay.DeletePlaylist -> ConfirmDialog(
            stringResource(R.string.delete_playlist_title),
            stringResource(R.string.delete_playlist_body, overlay.name.isolated()),
            stringResource(R.string.delete),
            close,
        ) {
            if (state.navigator.current.lastOrNull() == PlaylistKey(overlay.id)) state.navigator.back()
            state.app.scope.launch { state.app.user.deletePlaylist(overlay.id) }
        }
        Overlay.SortVideos -> Sheet(close, scrolls = true) { SortVideosSheet() }
        is Overlay.VideoMenu -> Sheet(close) { VideoMenu(overlay.video) }
        is Overlay.VideoDetails -> VideoDetailsDialog(overlay.video, close)
        is Overlay.ConfirmDelete -> ConfirmDialog(
            stringResource(R.string.delete_question),
            stringResource(R.string.delete_body, overlay.target.name.isolated(), formatSize(overlay.target.sizeBytes)),
            stringResource(R.string.delete),
            close,
        ) { state.requestDelete(overlay.target) }
        Overlay.ClearHistory -> {
            val done = stringResource(R.string.history_cleared)
            ConfirmDialog(
                stringResource(R.string.clear_history_question),
                stringResource(R.string.clear_history_body),
                stringResource(R.string.clear),
                close,
            ) {
                state.app.scope.launch {
                    state.app.user.clearHistory()
                    state.message(done)
                }
            }
        }
        is Overlay.SongDetails -> DetailsDialog(overlay.song, close)
        is Overlay.EditLyrics -> LyricsDialog(overlay.song, overlay.text, close)
    }
}

/** @param scrolls for plain columns, which would be cut off in landscape; lists scroll by themselves. */
@Composable
private fun Sheet(onClose: () -> Unit, scrolls: Boolean = false, content: @Composable () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, sheetState = fullSheetState(), containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(
            Modifier
                .then(if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
        ) { content() }
    }
}

private class MenuAction(val icon: ImageVector, val label: Int, val run: () -> Unit)

@Composable
private fun SongMenu(song: Song, playlistId: Long?) {
    val state = LocalAppState.current
    val context = LocalContext.current
    val favorites by state.app.user.favoriteIds.collectAsStateWithLifecycle()
    val favorite = song.id in favorites
    val noApp = stringResource(R.string.no_sharing_app)
    fun closing(block: () -> Unit): () -> Unit = {
        state.overlay = null
        block()
    }
    val actions = buildList {
        add(MenuAction(Icons.AutoMirrored.Rounded.PlaylistPlay, R.string.play_next, closing { state.playNext(listOf(song)) }))
        add(MenuAction(Icons.AutoMirrored.Rounded.QueueMusic, R.string.add_to_queue, closing { state.addToQueue(listOf(song)) }))
        add(MenuAction(
            if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            if (favorite) R.string.remove_favorite else R.string.add_favorite,
        ) { state.toggleFavorite(song.id) })
        add(MenuAction(Icons.AutoMirrored.Rounded.PlaylistAdd, R.string.add_to_playlist) {
            state.overlay = Overlay.PickPlaylist(listOf(song))
        })
        if (playlistId != null) {
            add(MenuAction(Icons.Rounded.RemoveCircleOutline, R.string.remove_from_playlist, closing {
                state.app.scope.launch { state.app.user.removeFromPlaylist(playlistId, song.id) }
            }))
        }
        add(MenuAction(Icons.Rounded.Album, R.string.go_to_album) { state.open(AlbumKey(song.albumId)) })
        add(MenuAction(Icons.Rounded.Person, R.string.go_to_artist) { state.open(ArtistKey(song.artistId)) })
        add(MenuAction(Icons.Rounded.Share, R.string.share, closing {
            if (!context.shareFile(song.uri, song.mimeType.ifBlank { "audio/*" })) state.message(noApp)
        }))
        add(MenuAction(Icons.Rounded.Info, R.string.details) { state.overlay = Overlay.SongDetails(song) })
        add(MenuAction(Icons.Rounded.DeleteOutline, R.string.delete_from_device, closing { state.askToDelete(song.deletion()) }))
    }
    Row(Modifier.padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        SongArtwork(song, Modifier.size(64.dp), MaterialTheme.shapes.large)
        Spacer(Modifier.width(16.dp))
        Column {
            Text(song.title.isolated(), style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(song.artist.isolated(), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    ActionList(actions)
}

@Composable
private fun ActionList(actions: List<MenuAction>) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        itemsIndexed(actions) { i, action ->
            SegmentedListItem(
                onClick = action.run,
                shapes = ListItemDefaults.segmentedShapes(i, actions.size),
                leadingContent = { Icon(action.icon, null) },
            ) { Text(stringResource(action.label)) }
        }
    }
}

private fun Context.shareFile(uri: Uri, mimeType: String): Boolean {
    val send = Intent(Intent.ACTION_SEND)
        .setType(mimeType)
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return try {
        startActivity(Intent.createChooser(send, null))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

@Composable
private fun VideoMenu(video: Video) {
    val state = LocalAppState.current
    val context = LocalContext.current
    val noApp = stringResource(R.string.no_sharing_app)
    fun closing(block: () -> Unit): () -> Unit = {
        state.overlay = null
        block()
    }
    Row(Modifier.padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        VideoThumbnail(video, Modifier.width(112.dp).height(64.dp), MaterialTheme.shapes.large)
        Spacer(Modifier.width(16.dp))
        Column {
            Text(video.title.isolated(), style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                joinDetails(listOf(formatDuration(video.durationMs), formatSize(video.sizeBytes))),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    ActionList(
        listOf(
            MenuAction(Icons.Rounded.PlayArrow, R.string.play, closing { VideoPlayerActivity.start(context, video) }),
            MenuAction(Icons.Rounded.Share, R.string.share, closing {
                if (!context.shareFile(video.uri, video.mimeType.ifBlank { "video/*" })) state.message(noApp)
            }),
            MenuAction(Icons.Rounded.Info, R.string.details) { state.overlay = Overlay.VideoDetails(video) },
            MenuAction(Icons.Rounded.DeleteOutline, R.string.delete_from_device, closing { state.askToDelete(video.deletion()) }),
        ),
    )
}

@Composable
private fun PickPlaylist(songs: List<Song>) {
    val state = LocalAppState.current
    val playlists by state.app.user.playlists.collectAsStateWithLifecycle()
    SheetTitle(stringResource(R.string.add_to_playlist))
    LazyColumn(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        item {
            SegmentedListItem(
                onClick = { state.overlay = Overlay.NewPlaylist(songs) },
                shapes = ListItemDefaults.segmentedShapes(0, playlists.size + 1),
                leadingContent = { Icon(Icons.Rounded.Add, null) },
            ) { Text(stringResource(R.string.new_playlist), style = MaterialTheme.typography.bodyLargeEmphasized) }
        }
        itemsIndexed(playlists, key = { _, p -> p.id }) { i, playlist ->
            SegmentedListItem(
                onClick = {
                    state.overlay = null
                    state.addToPlaylist(playlist.id, playlist.name, songs)
                },
                shapes = ListItemDefaults.segmentedShapes(i + 1, playlists.size + 1),
                leadingContent = { SongArtwork(playlist.songs.firstOrNull(), Modifier.size(44.dp), MaterialTheme.shapes.medium) },
                supportingContent = {
                    Text(pluralStringResource(R.plurals.song_count, playlist.songs.size, playlist.songs.size.toString()))
                },
            ) { Text(playlist.name.isolated(), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

@Composable
private fun SheetTitle(text: String) {
    Text(text, style = MaterialTheme.typography.headlineSmallEmphasized, modifier = Modifier.padding(bottom = 16.dp))
}

@Composable
private fun SleepTimerSheet(onClose: () -> Unit) {
    val timer = LocalAppState.current.app.sleepTimer
    val haptics = LocalHapticFeedback.current
    val current by timer.state.collectAsStateWithLifecycle()
    var minutes by rememberSaveable { mutableStateOf(30) }
    SheetTitle(stringResource(R.string.sleep_timer))
    when (val running = current) {
        SleepState.Off -> {
            Text(
                pluralStringResource(R.plurals.minutes, minutes, minutes.toString()),
                style = MaterialTheme.typography.displaySmallEmphasized,
                color = MaterialTheme.colorScheme.primary,
            )
            ValueSlider(
                value = minutes.toFloat(),
                onValueChange = {
                    val next = (it / 5).roundToInt() * 5
                    if (next != minutes) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    minutes = next
                },
                range = remember { 5f..120f },
                steps = 22,
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { timer.start(minutes); onClose() },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                ) { Text(stringResource(R.string.start)) }
                FilledTonalButton(
                    onClick = { timer.stopAtEndOfTrack(); onClose() },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                ) { Text(stringResource(R.string.sleep_end_of_track)) }
            }
        }
        else -> {
            Text(
                if (running is SleepState.Running) stringResource(R.string.sleep_remaining, formatDuration(running.remainingMs + 999).leftToRight())
                else stringResource(R.string.sleep_end_active),
                style = MaterialTheme.typography.titleLargeEmphasized.copy(fontFeatureSettings = "tnum"),
            )
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = { timer.cancel(); onClose() },
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.turn_off)) }
        }
    }
}

@Composable
private fun SpeedSheet() {
    val player = LocalAppState.current.player
    val state by player.state.collectAsStateWithLifecycle()
    val range = remember { 0.5f..2f }
    fun snap(value: Float) = (value * 20).roundToInt() / 20f
    SheetTitle(stringResource(R.string.playback_speed))
    LabeledValue(stringResource(R.string.speed), formatMultiplier(state.speed))
    ValueSlider(state.speed, { player.setSpeed(snap(it), state.pitch) }, range)
    Spacer(Modifier.height(8.dp))
    LabeledValue(stringResource(R.string.pitch), formatMultiplier(state.pitch))
    ValueSlider(state.pitch, { player.setSpeed(state.speed, snap(it)) }, range)
    Spacer(Modifier.height(16.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { speed ->
            FilterChip(
                selected = state.speed == speed,
                onClick = { player.setSpeed(speed, state.pitch) },
                label = { Text(formatMultiplier(speed)) },
                shapes = FilterChipDefaults.shapes(),
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    FilledTonalButton(
        onClick = { player.setSpeed(1f, 1f) },
        enabled = state.speed != 1f || state.pitch != 1f,
        shapes = ButtonDefaults.shapes(),
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) { Text(stringResource(R.string.reset)) }
}

@Composable
private fun LabeledValue(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.titleMedium)
        Text(value, style = MaterialTheme.typography.titleMediumEmphasized, color = MaterialTheme.colorScheme.primary)
    }
}

val SongSort.label: Int
    get() = when (this) {
        SongSort.TITLE -> R.string.sort_title
        SongSort.ARTIST -> R.string.sort_artist
        SongSort.ALBUM -> R.string.sort_album
        SongSort.DATE_ADDED -> R.string.sort_date
        SongSort.DURATION -> R.string.sort_duration
        SongSort.SIZE -> R.string.sort_size
    }

val VideoSort.label: Int
    get() = when (this) {
        VideoSort.DATE_ADDED -> R.string.sort_date
        VideoSort.TITLE -> R.string.sort_title
        VideoSort.DURATION -> R.string.sort_duration
        VideoSort.SIZE -> R.string.sort_size
    }

@Composable
private fun SortSheet() {
    val state = LocalAppState.current
    val settings by state.app.settings.settings.collectAsStateWithLifecycle(AppSettings())
    fun update(transform: (AppSettings) -> AppSettings) {
        state.app.scope.launch { state.app.settings.updateSettings(transform) }
    }
    SortOptions(
        SongSort.entries.map { it to it.label }, settings.songSort, settings.songSortDescending,
        // Names start at A; dates, lengths and sizes start with the newest and biggest.
        onSort = { sort ->
            val names = sort == SongSort.TITLE || sort == SongSort.ARTIST || sort == SongSort.ALBUM
            update { it.copy(songSort = sort, songSortDescending = !names) }
        },
        onReverse = { value -> update { it.copy(songSortDescending = value) } },
    )
}

@Composable
private fun SortVideosSheet() {
    val state = LocalAppState.current
    val settings by state.app.settings.settings.collectAsStateWithLifecycle(AppSettings())
    fun update(transform: (AppSettings) -> AppSettings) {
        state.app.scope.launch { state.app.settings.updateSettings(transform) }
    }
    SortOptions(
        VideoSort.entries.map { it to it.label }, settings.videoSort, settings.videoSortDescending,
        onSort = { sort -> update { it.copy(videoSort = sort, videoSortDescending = sort != VideoSort.TITLE) } },
        onReverse = { value -> update { it.copy(videoSortDescending = value) } },
    )
}

@Composable
private fun <T> SortOptions(
    options: List<Pair<T, Int>>,
    selected: T,
    descending: Boolean,
    onSort: (T) -> Unit,
    onReverse: (Boolean) -> Unit,
) {
    SheetTitle(stringResource(R.string.sort_by))
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        options.forEachIndexed { i, (option, label) ->
            SegmentedListItem(
                selected = option == selected,
                onClick = { onSort(option) },
                shapes = ListItemDefaults.segmentedShapes(i, options.size),
            ) { Text(stringResource(label)) }
        }
        Spacer(Modifier.height(8.dp))
        SegmentedListItem(
            checked = descending,
            onCheckedChange = onReverse,
            shapes = ListItemDefaults.segmentedShapes(0, 1),
            trailingContent = { Switch(descending, null) },
        ) { Text(stringResource(R.string.sort_descending)) }
    }
}

@Composable
private fun NameDialog(title: Int, confirm: Int, initial: String, onClose: () -> Unit, onConfirm: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun submit() {
        if (name.isBlank()) return
        onClose()
        onConfirm(name.trim())
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(80) },
                label = { Text(stringResource(R.string.playlist_name)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = {
            Button(onClick = ::submit, enabled = name.isNotBlank(), shapes = ButtonDefaults.shapes()) {
                Text(stringResource(confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onClose, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun ConfirmDialog(title: String, body: String, confirm: String, onClose: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            Button(
                onClick = { onClose(); onConfirm() },
                shapes = ButtonDefaults.shapes(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) { Text(confirm) }
        },
        dismissButton = {
            TextButton(onClick = onClose, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun DetailsDialog(song: Song, onClose: () -> Unit) {
    val rows = listOfNotNull(
        R.string.artist to song.artist.isolated(),
        R.string.album to song.album.isolated(),
        (R.string.year to song.year.toString()).takeIf { song.year > 0 },
        R.string.duration to formatDuration(song.durationMs),
        R.string.size to formatSize(song.sizeBytes),
        R.string.format to song.mimeType.leftToRight(),
        R.string.file_name to song.fileName.leftToRight(),
        R.string.folder to song.folder.leftToRight(),
    )
    FactsDialog(song.title, rows, onClose)
}

@Composable
private fun VideoDetailsDialog(video: Video, onClose: () -> Unit) {
    val rows = listOfNotNull(
        R.string.duration to formatDuration(video.durationMs),
        R.string.size to formatSize(video.sizeBytes),
        (R.string.resolution to "${video.width} × ${video.height}".leftToRight()).takeIf { video.width > 0 },
        R.string.format to video.mimeType.leftToRight(),
        R.string.file_name to video.fileName.leftToRight(),
        R.string.folder to video.folder.leftToRight(),
    )
    FactsDialog(video.title, rows, onClose)
}

@Composable
private fun FactsDialog(title: String, rows: List<Pair<Int, String>>, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title.isolated()) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                rows.forEach { (label, value) ->
                    Column {
                        Text(stringResource(label), style = MaterialTheme.typography.labelMedium)
                        Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onClose, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.close)) }
        },
    )
}

@Composable
private fun LyricsDialog(song: Song, initial: String, onClose: () -> Unit) {
    val state = LocalAppState.current
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.edit_lyrics)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(stringResource(R.string.lyrics_hint)) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 360.dp),
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    onClose()
                    state.app.scope.launch {
                        // Clearing the text goes back to the lyrics embedded in the file.
                        if (text.isBlank()) state.app.user.deleteLyrics(song.id)
                        else state.app.user.saveLyrics(song.id, text)
                    }
                },
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onClose, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.cancel)) }
        },
        modifier = Modifier.imePadding(),
    )
}
