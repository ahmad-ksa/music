package com.ahmadksa.music.ui.player

import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.material.icons.rounded.Close
import com.ahmadksa.music.ui.isolated
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import androidx.graphics.shapes.Morph
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.ahmadksa.music.R
import com.ahmadksa.music.data.Song
import com.ahmadksa.music.playback.PlayerState
import com.ahmadksa.music.playback.SleepState
import com.ahmadksa.music.ui.AlbumKey
import com.ahmadksa.music.ui.ArtistKey
import com.ahmadksa.music.ui.LocalAppState
import com.ahmadksa.music.ui.Overlay
import com.ahmadksa.music.ui.PlayerPane
import com.ahmadksa.music.ui.components.MorphShape
import com.ahmadksa.music.ui.components.SongArtwork
import com.ahmadksa.music.ui.components.WavySeekBar
import kotlinx.coroutines.launch
import kotlin.math.abs

val MiniPlayerHeight = 72.dp
private val MiniArtSize = 52.dp

private data class ArtRect(val offset: DpOffset, val size: Dp)

private fun lerp(a: ArtRect, b: ArtRect, t: Float) = ArtRect(
    DpOffset(lerp(a.offset.x, b.offset.x, t), lerp(a.offset.y, b.offset.y, t)),
    lerp(a.size, b.size, t),
)

/**
 * The mini player and the full player are one surface: it grows from the bar to the whole screen while
 * the cover travels from its corner to the centre.
 *
 * @param docked true when the player is a permanent side pane on a large screen.
 */
@Composable
fun PlayerSheet(
    state: PlayerState,
    song: Song?,
    bottomOffset: Dp,
    startOffset: Dp,
    docked: Boolean,
    modifier: Modifier = Modifier,
) {
    val appState = LocalAppState.current
    val sheet = appState.sheet
    BoxWithConstraints(modifier.fillMaxSize()) {
        val screen = DpSize(maxWidth, maxHeight)
        val density = LocalDensity.current
        val travel = with(density) { (maxHeight - MiniPlayerHeight - bottomOffset).toPx() }.coerceAtLeast(1f)
        val progress = if (docked) 1f else sheet.progress.value.coerceIn(0f, 1.05f)
        val t = progress.coerceIn(0f, 1f)

        val miniWidth = minOf(screen.width - startOffset - 24.dp, 640.dp)
        val miniStart = startOffset + (screen.width - startOffset - miniWidth) / 2
        val width = lerp(miniWidth, screen.width, t)
        val height = lerp(MiniPlayerHeight, screen.height, t)
        val start = lerp(miniStart, 0.dp, t)
        val top = lerp(screen.height - bottomOffset - MiniPlayerHeight - 8.dp, 0.dp, t)
        val corner = if (docked) 0.dp else lerp(28.dp, 0.dp, ((t - 0.7f) / 0.3f).coerceIn(0f, 1f))
        val container = if (docked) {
            MaterialTheme.colorScheme.surfaceContainerLow
        } else {
            lerp(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.surfaceContainerLow, t)
        }

        val dragState = rememberDraggableState { delta -> sheet.drag(-delta / travel) }
        val drag = if (docked) {
            Modifier
        } else {
            Modifier.draggable(
                dragState,
                Orientation.Vertical,
                onDragStopped = { velocity -> sheet.settle(-velocity / travel) },
            )
        }
        // Pushing the closed bar sideways throws it away and ends playback.
        val dismiss = remember { Animatable(0f) }
        val dismissScope = rememberCoroutineScope()
        val haptics = LocalHapticFeedback.current
        val barSpring = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
        val barWidth = with(density) { screen.width.toPx() }
        val closeLabel = stringResource(R.string.close_player)
        val closed = !docked && t < 0.02f
        val throwAway = if (!closed) {
            Modifier
        } else {
            Modifier
                .draggable(
                    rememberDraggableState { delta -> dismissScope.launch { dismiss.snapTo(dismiss.value + delta) } },
                    Orientation.Horizontal,
                    onDragStopped = { velocity ->
                        val far = abs(dismiss.value) > barWidth * 0.3f
                        val flung = abs(velocity) > barWidth * 1.5f && velocity * dismiss.value > 0
                        if (far || flung) {
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            dismiss.animateTo(if (dismiss.value > 0) barWidth else -barWidth, tween(180))
                            appState.player.dismiss()
                        } else {
                            dismiss.animateTo(0f, barSpring, velocity)
                        }
                    },
                )
                .semantics {
                    customActions = listOf(CustomAccessibilityAction(closeLabel) { appState.player.dismiss(); true })
                }
        }
        Surface(
            color = container,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(corner),
            shadowElevation = if (docked || t > 0.98f) 0.dp else 6.dp,
            modifier = Modifier
                .offset { IntOffset(start.roundToPx(), top.roundToPx()) }
                .graphicsLayer {
                    translationX = dismiss.value
                    alpha = 1f - (abs(dismiss.value) / barWidth).coerceIn(0f, 1f) * 0.8f
                }
                .size(width, height)
                .then(drag)
                .then(throwAway)
                .testTag("player"),
        ) {
            Box {
                val geometry = rememberGeometry(screen)
                val paneProgress by animateFloatAsState(
                    if (sheet.pane == PlayerPane.ART) 0f else 1f,
                    MaterialTheme.motionScheme.defaultSpatialSpec(),
                    label = "pane",
                )
                if (t > 0.02f) {
                    Box(
                        Modifier
                            .wrapContentSize(Alignment.TopStart, unbounded = true)
                            .requiredSize(screen)
                            .graphicsLayer { alpha = ((t - 0.25f) / 0.6f).coerceIn(0f, 1f) }
                            .then(if (t < 0.5f) Modifier.clearAndSetSemantics { } else Modifier),
                    ) {
                        FullPlayer(state, song, geometry, docked)
                    }
                }
                if (t < 0.6f) {
                    MiniPlayer(
                        state,
                        Modifier
                            .width(miniWidth)
                            .graphicsLayer { alpha = (1f - t * 2.5f).coerceIn(0f, 1f) },
                        onOpen = sheet::expand,
                    )
                }
                val mini = ArtRect(DpOffset(10.dp, 10.dp), MiniArtSize)
                val rect = lerp(mini, lerp(geometry.largeArt, geometry.smallArt, paneProgress), progress)
                MovingArtwork(
                    song = song,
                    isPlaying = state.isPlaying,
                    expanded = t * (1f - paneProgress),
                    interactive = t > 0.95f && sheet.pane == PlayerPane.ART,
                    onClick = { if (t < 0.5f) sheet.expand() else sheet.pane = PlayerPane.LYRICS },
                    modifier = Modifier
                        .offset { IntOffset(rect.offset.x.roundToPx(), rect.offset.y.roundToPx()) }
                        .size(rect.size),
                )
            }
        }
    }
}

/** Where things go for this window: stacked when tall, side by side when the window is short and wide. */
private class Geometry(
    val sideBySide: Boolean,
    val region: DpSize,
    val regionOffset: DpOffset,
    val controls: DpSize,
    val controlsOffset: DpOffset,
    val topBarOffset: DpOffset,
    val topBarWidth: Dp,
    val largeArt: ArtRect,
    val smallArt: ArtRect,
)

@Composable
private fun rememberGeometry(screen: DpSize): Geometry {
    val insets = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
    val direction = LocalLayoutDirection.current
    val top = insets.calculateTopPadding()
    val bottom = insets.calculateBottomPadding()
    val start = insets.calculateStartPadding(direction)
    val end = insets.calculateEndPadding(direction)
    val fontScale = LocalDensity.current.fontScale
    return remember(screen, top, bottom, start, end, fontScale) {
        val topBar = 64.dp
        val width = screen.width - start - end
        val sideBySide = screen.height < 560.dp && screen.width > screen.height
        if (sideBySide) {
            val half = width / 2
            val region = DpSize(half, screen.height - top - bottom)
            val art = minOf(region.width - 48.dp, region.height - 32.dp).coerceAtLeast(96.dp)
            Geometry(
                sideBySide = true,
                region = region,
                regionOffset = DpOffset(start, top),
                controls = DpSize(half, screen.height - top - bottom - topBar),
                controlsOffset = DpOffset(start + half, top + topBar),
                topBarOffset = DpOffset(start + half, top),
                topBarWidth = half,
                largeArt = ArtRect(
                    DpOffset(start + (half - art) / 2, top + (region.height - art) / 2), art,
                ),
                smallArt = ArtRect(DpOffset(start + 16.dp, top + 12.dp), 48.dp),
            )
        } else {
            // The title block grows with the user's font size; the cover gives up the space.
            val controls = (332.dp + 72.dp * (fontScale - 1f).coerceIn(0f, 1f)).coerceAtMost(screen.height * 0.6f)
            val region = DpSize(width, screen.height - top - bottom - topBar - controls)
            val art = minOf(region.width - 48.dp, region.height - 16.dp, 520.dp).coerceAtLeast(96.dp)
            Geometry(
                sideBySide = false,
                region = region,
                regionOffset = DpOffset(start, top + topBar),
                controls = DpSize(width, controls),
                controlsOffset = DpOffset(start, top + topBar + region.height),
                topBarOffset = DpOffset(start, top),
                topBarWidth = width,
                largeArt = ArtRect(
                    DpOffset(start + (width - art) / 2, top + topBar + (region.height - art) / 2), art,
                ),
                smallArt = ArtRect(DpOffset(start + 20.dp, top + topBar + 4.dp), 48.dp),
            )
        }
    }
}

@Composable
private fun MovingArtwork(
    song: Song?,
    isPlaying: Boolean,
    expanded: Float,
    interactive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val appState = LocalAppState.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val morph = remember { Morph(MaterialShapes.Square, MaterialShapes.Cookie12Sided) }
    // The cover opens into a scalloped disc while music plays and rests as a square when paused.
    val playing by animateFloatAsState(
        if (isPlaying) 1f else 0f, MaterialTheme.motionScheme.slowSpatialSpec(), label = "cover",
    )
    // The twelve scallops repeat every 30 degrees, so wrapping there is invisible and pausing turns back little.
    var angle by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying, interactive) {
        if (isPlaying && interactive) {
            var last = 0L
            while (true) {
                withFrameMillis { now ->
                    if (last != 0L) angle = (angle + (now - last) * 0.006f) % 30f
                    last = now
                }
            }
        }
    }
    val dragX = remember { Animatable(0f) }
    val spring = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val isInteractive by rememberUpdatedState(interactive)
    val shapeProgress = lerp(1f, playing, expanded.coerceIn(0f, 1f))
    val openLabel = stringResource(if (expanded < 0.5f) R.string.open_player else R.string.lyrics)
    val swipe = if (!interactive) {
        Modifier
    } else {
        Modifier.pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragEnd = {
                    val threshold = size.width * 0.22f
                    val value = dragX.value
                    scope.launch {
                        if (abs(value) > threshold && isInteractive) {
                            haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                            // Same side as the buttons: the next song waits on the right in every language.
                            val forward = value < 0
                            dragX.animateTo(if (value < 0) -size.width * 1.3f else size.width * 1.3f, tween(140))
                            if (forward) appState.player.next() else appState.player.previous()
                            dragX.snapTo(-dragX.value)
                        }
                        dragX.animateTo(0f, spring)
                    }
                },
                onDragCancel = { scope.launch { dragX.animateTo(0f, spring) } },
            ) { change, amount ->
                change.consume()
                scope.launch { dragX.snapTo(dragX.value + amount) }
            }
        }
    }
    Box(
        modifier
            .graphicsLayer {
                translationX = dragX.value
                rotationZ = dragX.value / size.width * 10f
            }
            .then(swipe)
            .clip(MorphShape(morph, shapeProgress, angle * shapeProgress))
            .clickable(onClickLabel = openLabel, onClick = onClick),
    ) {
        SongArtwork(
            song,
            Modifier.fillMaxSize(),
            contentDescription = stringResource(R.string.artwork),
            // Loaded once at full size; otherwise the mini player's small copy would be stretched.
            pixels = 1024,
        )
    }
}

@Composable
private fun MiniPlayer(state: PlayerState, modifier: Modifier, onOpen: () -> Unit) {
    val player = LocalAppState.current.player
    val color = MaterialTheme.colorScheme.onPrimaryContainer
    val openLabel = stringResource(R.string.open_player)
    Row(
        modifier
            .height(MiniPlayerHeight)
            .clickable(onClickLabel = openLabel, onClick = onOpen)
            .padding(start = 10.dp + MiniArtSize + 12.dp, end = 8.dp)
            .testTag("mini_player"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                state.nowPlaying?.title.orEmpty().isolated(),
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                state.nowPlaying?.artist.orEmpty().isolated(),
                style = MaterialTheme.typography.bodyMedium,
                color = color.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            PlayButton(state.isPlaying, Modifier.size(52.dp), iconSize = 28.dp, onClick = player::togglePlay)
            IconButton(
                onClick = player::next,
                shapes = IconButtonDefaults.shapes(),
                colors = IconButtonDefaults.iconButtonColors(contentColor = color),
            ) { Icon(Icons.Rounded.SkipNext, stringResource(R.string.next)) }
        }
    }
}

/** Circle while paused, soft square while playing, squashed while pressed. */
@Composable
private fun PlayButton(
    isPlaying: Boolean,
    modifier: Modifier,
    iconSize: Dp,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    onClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val pressed by interactionSource.collectIsPressedAsState()
    val corner by animateFloatAsState(
        when {
            pressed -> 0.18f
            isPlaying -> 0.32f
            else -> 0.5f
        },
        MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "corner",
    )
    val label = stringResource(if (isPlaying) R.string.pause else R.string.play)
    Box(
        modifier
            .clip(RoundedCornerShape((corner.coerceIn(0f, 0.5f) * 100).toInt()))
            .background(MaterialTheme.colorScheme.primary)
            .clickable(interactionSource, androidx.compose.material3.ripple(), onClickLabel = label) {
                haptics.performHapticFeedback(if (isPlaying) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                onClick()
            }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            isPlaying,
            transitionSpec = { (fadeIn() + androidx.compose.animation.scaleIn()) togetherWith (fadeOut() + androidx.compose.animation.scaleOut()) },
            label = "icon",
        ) { playing ->
            Icon(
                if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                null,
                Modifier.size(iconSize),
                tint = MaterialTheme.colorScheme.onPrimary,
            )
        }
    }
}

@Composable
private fun FullPlayer(state: PlayerState, song: Song?, geometry: Geometry, docked: Boolean) {
    val appState = LocalAppState.current
    val sheet = appState.sheet
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .offset(geometry.regionOffset.x, geometry.regionOffset.y)
                .size(geometry.region),
        ) {
            AnimatedContent(
                sheet.pane,
                transitionSpec = { fadeIn(tween(220, 90)) togetherWith fadeOut(tween(90)) },
                label = "pane",
            ) { pane ->
                when (pane) {
                    PlayerPane.ART -> Box(Modifier.fillMaxSize())
                    PlayerPane.LYRICS -> LyricsPane(song, state)
                    PlayerPane.QUEUE -> QueuePane(state)
                }
            }
        }
        Row(
            Modifier
                .offset(geometry.topBarOffset.x, geometry.topBarOffset.y)
                .width(geometry.topBarWidth)
                .height(64.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!docked) {
                FilledTonalIconButton(onClick = sheet::collapse, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.collapse_player))
                }
            } else {
                FilledTonalIconButton(onClick = appState.player::dismiss, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.close_player))
                }
            }
            Text(
                state.nowPlaying?.album.orEmpty().isolated(),
                style = MaterialTheme.typography.labelLargeEmphasized,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
                    .clip(CircleShape)
                    .clickable(enabled = song != null) { song?.let { appState.open(AlbumKey(it.albumId)) } }
                    .padding(vertical = 14.dp, horizontal = 8.dp),
            )
            FilledTonalIconButton(
                onClick = { song?.let { appState.overlay = Overlay.SongMenu(it) } },
                enabled = song != null,
                shapes = IconButtonDefaults.shapes(),
            ) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.more_options)) }
        }
        Controls(
            state,
            song,
            compact = geometry.sideBySide,
            Modifier
                .offset(geometry.controlsOffset.x, geometry.controlsOffset.y)
                .size(geometry.controls),
        )
    }
}

@Composable
private fun Controls(state: PlayerState, song: Song?, compact: Boolean, modifier: Modifier) {
    val appState = LocalAppState.current
    val player = appState.player
    val favorites by appState.app.user.favoriteIds.collectAsStateWithLifecycle()
    Column(
        modifier.padding(horizontal = 24.dp),
        verticalArrangement = if (compact) Arrangement.SpaceEvenly else Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AnimatedContent(
                state.nowPlaying,
                contentKey = { it?.songId to it?.title },
                transitionSpec = {
                    (slideInHorizontally { it / 4 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 4 } + fadeOut())
                },
                modifier = Modifier.weight(1f),
                label = "title",
            ) { now ->
                Column {
                    Text(
                        now?.title.orEmpty().isolated(),
                        style = if (compact) MaterialTheme.typography.titleLargeEmphasized
                        else MaterialTheme.typography.headlineMediumEmphasized,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                    )
                    Text(
                        now?.artist.orEmpty().isolated(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.small)
                            .clickable(enabled = song != null) { song?.let { appState.open(ArtistKey(it.artistId)) } }
                            .padding(vertical = 4.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            FavoriteButton(song != null && song.id in favorites, enabled = song != null) {
                song?.let { appState.toggleFavorite(it.id) }
            }
        }
        WavySeekBar(
            position = { player.positionMs },
            durationMs = state.durationMs,
            isPlaying = state.isPlaying,
            active = true,
            onSeek = player::seekTo,
        )
        Transport(state, compact)
        ModeBar(state)
    }
}

@Composable
private fun FavoriteButton(favorite: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val morph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided) }
    val progress by animateFloatAsState(
        if (favorite) 1f else 0f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "favorite",
    )
    val label = stringResource(if (favorite) R.string.remove_favorite else R.string.add_favorite)
    val container = lerp(
        MaterialTheme.colorScheme.surfaceContainerHighest,
        MaterialTheme.colorScheme.tertiaryContainer,
        progress.coerceIn(0f, 1f),
    )
    Box(
        Modifier
            .size(52.dp)
            .graphicsLayer { rotationZ = progress * 40f }
            .clip(MorphShape(morph, progress))
            .background(container)
            .clickable(enabled = enabled, onClickLabel = label) {
                haptics.performHapticFeedback(if (favorite) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                onClick()
            }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            null,
            Modifier.graphicsLayer { rotationZ = -progress * 40f },
            tint = if (favorite) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** Three buttons that trade width: the pressed one grows and its neighbours give way. */
@Composable
private fun Transport(state: PlayerState, compact: Boolean) {
    val player = LocalAppState.current.player
    val sources = remember { List(3) { MutableInteractionSource() } }
    val pressed = sources.map { it.collectIsPressedAsState().value }
    val base = listOf(1f, 1.5f, 1f)
    val height = if (compact) 64.dp else 88.dp
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            Modifier.fillMaxWidth().height(height),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val weights = base.mapIndexed { i, weight ->
                val target = weight + when {
                    pressed[i] -> 0.35f
                    pressed.any { it } -> -0.12f
                    else -> 0f
                }
                animateFloatAsState(target, MaterialTheme.motionScheme.fastSpatialSpec(), label = "weight").value
            }
            SkipButton(
                Icons.Rounded.SkipPrevious, stringResource(R.string.previous), pressed[0], sources[0],
                Modifier.weight(weights[0].coerceAtLeast(0.1f)), player::previous,
            )
            PlayButton(
                state.isPlaying,
                Modifier.weight(weights[1].coerceAtLeast(0.1f)).fillMaxSize().testTag("play_pause"),
                iconSize = if (compact) 36.dp else 48.dp,
                interactionSource = sources[1],
                onClick = player::togglePlay,
            )
            SkipButton(
                Icons.Rounded.SkipNext, stringResource(R.string.next), pressed[2], sources[2],
                Modifier.weight(weights[2].coerceAtLeast(0.1f)), player::next,
            )
        }
    }
}

@Composable
private fun SkipButton(
    icon: ImageVector,
    label: String,
    pressed: Boolean,
    source: MutableInteractionSource,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val corner by animateFloatAsState(
        if (pressed) 22f else 50f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "corner",
    )
    Box(
        modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(corner.toInt().coerceIn(0, 50)))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .clickable(source, androidx.compose.material3.ripple(), onClickLabel = label) {
                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                onClick()
            }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(34.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}

/** Floating toolbar with the modes and panels. */
@Composable
private fun ModeBar(state: PlayerState) {
    val appState = LocalAppState.current
    val player = appState.player
    val sheet = appState.sheet
    val sleep by appState.app.sleepTimer.state.collectAsStateWithLifecycle()
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.Center) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
            Row(
                Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Mode(Icons.Rounded.Shuffle, R.string.shuffle, state.shuffle, player::toggleShuffle)
                Mode(
                    if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    when (state.repeatMode) {
                        Player.REPEAT_MODE_ONE -> R.string.repeat_one
                        Player.REPEAT_MODE_ALL -> R.string.repeat_all
                        else -> R.string.repeat_off
                    },
                    state.repeatMode != Player.REPEAT_MODE_OFF,
                    player::cycleRepeat,
                )
                Mode(Icons.Rounded.Lyrics, R.string.lyrics, sheet.pane == PlayerPane.LYRICS) {
                    sheet.pane = if (sheet.pane == PlayerPane.LYRICS) PlayerPane.ART else PlayerPane.LYRICS
                }
                Mode(Icons.AutoMirrored.Rounded.QueueMusic, R.string.queue, sheet.pane == PlayerPane.QUEUE) {
                    sheet.pane = if (sheet.pane == PlayerPane.QUEUE) PlayerPane.ART else PlayerPane.QUEUE
                }
                Mode(Icons.Rounded.Bedtime, R.string.sleep_timer, sleep != SleepState.Off) {
                    appState.overlay = Overlay.SleepTimer
                }
                Mode(Icons.Rounded.Speed, R.string.playback_speed, state.speed != 1f || state.pitch != 1f) {
                    appState.overlay = Overlay.Speed
                }
            }
        }
    }
}

@Composable
private fun Mode(icon: ImageVector, label: Int, checked: Boolean, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    IconToggleButton(
        checked = checked,
        onCheckedChange = {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            onClick()
        },
        shapes = IconButtonDefaults.toggleableShapes(),
        colors = IconButtonDefaults.iconToggleButtonColors(
            checkedContainerColor = MaterialTheme.colorScheme.primary,
            checkedContentColor = MaterialTheme.colorScheme.onPrimary,
        ),
    ) { Icon(icon, stringResource(label)) }
}
