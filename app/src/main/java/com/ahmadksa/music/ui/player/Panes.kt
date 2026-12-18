package com.ahmadksa.music.ui.player

import com.ahmadksa.music.ui.isRightToLeft
import com.ahmadksa.music.ui.isolated
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmadksa.music.R
import com.ahmadksa.music.data.Lyrics
import com.ahmadksa.music.data.Song
import com.ahmadksa.music.playback.PlayerState
import com.ahmadksa.music.ui.LocalAppState
import com.ahmadksa.music.ui.Overlay
import com.ahmadksa.music.ui.components.PlayingBars
import com.ahmadksa.music.ui.components.SongArtwork
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** Leaves room for the small cover that sits in the corner of the pane. */
@Composable
private fun PaneHeader(title: String, actions: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(56.dp).padding(start = 80.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleLargeEmphasized,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        actions()
    }
}

private sealed interface LyricsUi {
    data object Loading : LyricsUi
    data object None : LyricsUi
    data class Ready(val lyrics: Lyrics) : LyricsUi
}

@Composable
fun LyricsPane(song: Song?, state: PlayerState) {
    val appState = LocalAppState.current
    val ui by remember(song) {
        song?.let { s ->
            appState.app.lyrics.lyrics(s).map { if (it == null) LyricsUi.None else LyricsUi.Ready(it) }
        } ?: flowOf(LyricsUi.None)
    }.collectAsStateWithLifecycle(LyricsUi.Loading)

    val importFailed = stringResource(R.string.lyrics_import_failed)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && song != null) {
            appState.scope.launch {
                val text = try {
                    appState.app.lyrics.readFile(uri)
                } catch (_: java.io.IOException) {
                    null
                }
                if (text.isNullOrBlank()) appState.message(importFailed)
                else appState.app.user.saveLyrics(song.id, text)
            }
        }
    }
    fun edit() {
        val target = song ?: return
        appState.scope.launch {
            val text = appState.app.user.savedLyrics(target.id).first()
                ?: appState.app.lyrics.rawText(target)
            appState.overlay = Overlay.EditLyrics(target, text.orEmpty())
        }
    }

    Column(Modifier.fillMaxSize()) {
        PaneHeader(stringResource(R.string.lyrics)) {
            if (ui is LyricsUi.Ready) {
                IconButton(onClick = ::edit, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.Rounded.Edit, stringResource(R.string.edit_lyrics))
                }
            }
        }
        when (val current = ui) {
            LyricsUi.Loading -> Unit
            LyricsUi.None -> Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(stringResource(R.string.no_lyrics), style = MaterialTheme.typography.headlineSmallEmphasized)
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.no_lyrics_body),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(20.dp))
                if (song != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { picker.launch(arrayOf("*/*")) },
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Icon(Icons.Rounded.FileOpen, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.import_lrc))
                        }
                        FilledTonalButton(onClick = ::edit, shapes = ButtonDefaults.shapes()) {
                            Icon(Icons.Rounded.Edit, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.edit_lyrics))
                        }
                    }
                }
            }
            is LyricsUi.Ready -> LyricsList(current.lyrics, state)
        }
    }
}

@Composable
private fun LyricsList(lyrics: Lyrics, state: PlayerState) {
    val player = LocalAppState.current.player
    val songRtl = remember(lyrics) { lyrics.lines.count { it.text.isRightToLeft() } * 2 > lyrics.lines.count { it.text.isNotBlank() } }
    val listState = rememberLazyListState()
    val dragged by listState.interactionSource.collectIsDraggedAsState()
    var current by remember(lyrics) { mutableIntStateOf(lyrics.lineAt(player.positionMs)) }
    var follow by remember(lyrics) { mutableStateOf(true) }

    LaunchedEffect(lyrics, state.isPlaying) {
        while (lyrics.synced) {
            current = lyrics.lineAt(player.positionMs)
            delay(100)
        }
    }
    LaunchedEffect(dragged) {
        if (dragged) {
            follow = false
        } else if (!follow) {
            // Give the reader time to look around before following the song again.
            delay(3000)
            follow = true
        }
    }
    val offset = with(LocalDensity.current) { 96.dp.roundToPx() }
    LaunchedEffect(current, follow) {
        if (follow && current >= 0) listState.animateScrollToItem(current, -offset)
    }
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 140.dp),
        modifier = Modifier.fillMaxSize().fadingEdges(),
    ) {
        itemsIndexed(lyrics.lines) { i, line ->
            val active = !lyrics.synced || i == current
            val color by animateColorAsState(
                if (active) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                label = "line",
            )
            val scale by animateFloatAsState(
                if (active && lyrics.synced) 1f else 0.92f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "scale",
            )
            // Lines follow the language of the song, not the language of the app.
            val rtl = songRtl
            Text(
                line.text.ifEmpty { "♪" }.isolated(),
                style = if (lyrics.synced) MaterialTheme.typography.headlineSmallEmphasized
                else MaterialTheme.typography.titleMedium,
                color = color,
                textAlign = if (rtl) TextAlign.Right else TextAlign.Left,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(enabled = lyrics.synced) {
                        follow = true
                        player.seekTo(line.timeMs)
                    }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 0.5f)
                    }
                    .padding(vertical = if (lyrics.synced) 10.dp else 4.dp, horizontal = 4.dp),
            )
        }
    }
}

private fun Modifier.fadingEdges(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val edge = 28.dp.toPx() / size.height
        drawRect(
            Brush.verticalGradient(
                0f to Color.Transparent,
                edge to Color.Black,
                1f - edge to Color.Black,
                1f to Color.Transparent,
            ),
            blendMode = BlendMode.DstIn,
        )
    }

@Composable
fun QueuePane(state: PlayerState) {
    val appState = LocalAppState.current
    val player = appState.player
    val haptics = LocalHapticFeedback.current
    val library by appState.app.media.library.collectAsStateWithLifecycle()
    // Local copy so rows follow the finger before the player confirms the move.
    var items by remember(state.queue) { mutableStateOf(state.queue) }
    var dragStart by remember { mutableStateOf<Int?>(null) }
    val currentRow = items.indexOfFirst { it.index == state.index }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = currentRow.coerceAtLeast(0))
    val reorder = rememberReorderableLazyListState(listState) { from, to ->
        items = items.toMutableList().apply { add(to.index, removeAt(from.index)) }
        haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
    }
    fun commitMove(key: String) {
        val from = dragStart
        val to = items.indexOfFirst { it.key == key }
        dragStart = null
        if (from != null && to >= 0 && from != to) player.moveQueueItem(from, to)
    }

    Column(Modifier.fillMaxSize()) {
        PaneHeader(stringResource(R.string.queue)) {
            IconButton(
                onClick = player::clearUpcoming,
                enabled = state.queue.size > 1,
                shapes = IconButtonDefaults.shapes(),
            ) { Icon(Icons.Rounded.ClearAll, stringResource(R.string.clear_queue)) }
        }
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxSize().fadingEdges(),
        ) {
            itemsIndexed(items, key = { _, item -> item.key }) { row, item ->
                ReorderableItem(reorder, key = item.key) { dragging ->
                    val isCurrent = item.index == state.index
                    val dismiss = rememberSwipeToDismissBoxState()
                    val removeLabel = stringResource(R.string.remove)
                    val upLabel = stringResource(R.string.move_up)
                    val downLabel = stringResource(R.string.move_down)
                    SwipeToDismissBox(
                        state = dismiss,
                        gesturesEnabled = !dragging && !isCurrent,
                        onDismiss = { value ->
                            if (value != SwipeToDismissBoxValue.Settled) {
                                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                                player.removeQueueItem(item.index)
                            }
                        },
                        backgroundContent = {
                            Box(
                                Modifier.fillMaxSize().padding(horizontal = 20.dp),
                                contentAlignment = if (dismiss.dismissDirection == SwipeToDismissBoxValue.StartToEnd)
                                    Alignment.CenterStart else Alignment.CenterEnd,
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, null, tint = MaterialTheme.colorScheme.error)
                            }
                        },
                    ) {
                        Surface(
                            onClick = { player.jumpTo(item.index) },
                            shape = if (dragging || isCurrent) MaterialTheme.shapes.extraLarge else MaterialTheme.shapes.large,
                            color = when {
                                isCurrent -> MaterialTheme.colorScheme.secondaryContainer
                                dragging -> MaterialTheme.colorScheme.surfaceContainerHighest
                                else -> MaterialTheme.colorScheme.surfaceContainer
                            },
                            shadowElevation = if (dragging) 8.dp else 0.dp,
                            modifier = Modifier.semantics {
                                customActions = buildList {
                                    if (!isCurrent) add(CustomAccessibilityAction(removeLabel) { player.removeQueueItem(item.index); true })
                                    if (!state.shuffle && row > 0) add(CustomAccessibilityAction(upLabel) { player.moveQueueItem(row, row - 1); true })
                                    if (!state.shuffle && row < items.lastIndex) add(CustomAccessibilityAction(downLabel) { player.moveQueueItem(row, row + 1); true })
                                }
                            },
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                SongArtwork(library.songsById[item.songId], Modifier.size(44.dp), MaterialTheme.shapes.medium)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        item.title.isolated(),
                                        style = if (isCurrent) MaterialTheme.typography.bodyLargeEmphasized
                                        else MaterialTheme.typography.bodyLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        item.artist.isolated(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (isCurrent) {
                                    PlayingBars(state.isPlaying, MaterialTheme.colorScheme.primary, Modifier.padding(horizontal = 8.dp))
                                }
                                // Shuffled queues play in an order the player owns, so there is nothing to drag.
                                if (!state.shuffle) {
                                    Box(
                                        Modifier
                                            .size(48.dp)
                                            .draggableHandle(
                                                onDragStarted = {
                                                    dragStart = row
                                                    haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                                                },
                                                onDragStopped = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.GestureEnd)
                                                    commitMove(item.key)
                                                },
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) { Icon(Icons.Rounded.DragHandle, stringResource(R.string.drag_to_reorder)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
