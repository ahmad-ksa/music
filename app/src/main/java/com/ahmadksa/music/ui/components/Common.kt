package com.ahmadksa.music.ui.components

import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import com.ahmadksa.music.ui.joinDetails
import com.ahmadksa.music.ui.isolated
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import com.ahmadksa.music.R
import com.ahmadksa.music.data.Song
import com.ahmadksa.music.ui.formatDuration

@Composable
fun BackButton(onClick: () -> Unit) {
    FilledTonalIconButton(onClick = onClick, shapes = IconButtonDefaults.shapes()) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back))
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, onSeeAll: (() -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 28.dp, bottom = 8.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleLargeEmphasized,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (onSeeAll != null) {
            TextButton(onClick = onSeeAll, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.see_all)) }
        }
    }
}

/** Little bars that dance next to the playing song. */
@Composable
fun PlayingBars(isPlaying: Boolean, color: Color, modifier: Modifier = Modifier) {
    val level by animateFloatAsState(if (isPlaying) 1f else 0.25f, label = "bars")
    val phases = if (isPlaying) {
        val transition = rememberInfiniteTransition(label = "bars")
        listOf(420, 560, 360).map { duration ->
            transition.animateFloat(
                0.25f, 1f,
                infiniteRepeatable(tween(duration, easing = LinearEasing), androidx.compose.animation.core.RepeatMode.Reverse),
                label = "bar",
            )
        }
    } else {
        null
    }
    Canvas(modifier.size(20.dp)) {
        val width = size.width / 5
        repeat(3) { i ->
            val height = size.height * (phases?.get(i)?.value ?: (0.6f + 0.2f * i)) * level
            drawRoundRect(
                color,
                Offset(i * width * 2, size.height - height),
                Size(width, height),
                CornerRadius(width / 2),
            )
        }
    }
}

@Composable
fun SongRow(
    song: Song,
    index: Int,
    count: Int,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
    showTrackNumber: Boolean = false,
) {
    SegmentedListItem(
        selected = isCurrent,
        onClick = onClick,
        onLongClick = onMenu,
        onLongClickLabel = stringResource(R.string.more_options),
        shapes = ListItemDefaults.segmentedShapes(index, count),
        verticalAlignment = Alignment.CenterVertically,
        leadingContent = {
            Box(contentAlignment = Alignment.Center) {
                if (showTrackNumber) {
                    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                        if (!isCurrent) {
                            Text(
                                (song.track % 1000).takeIf { it > 0 }?.toString() ?: "–",
                                style = MaterialTheme.typography.titleMediumEmphasized,
                            )
                        }
                    }
                } else {
                    SongArtwork(song, Modifier.size(52.dp), MaterialTheme.shapes.medium)
                }
                if (isCurrent) {
                    if (!showTrackNumber) {
                        Box(
                            Modifier.size(52.dp).clip(MaterialTheme.shapes.medium)
                                .background(Color.Black.copy(alpha = 0.5f)),
                        )
                    }
                    PlayingBars(
                        isPlaying,
                        if (showTrackNumber) MaterialTheme.colorScheme.primary else Color.White,
                    )
                }
            }
        },
        supportingContent = {
            Text(
                joinDetails(listOf(song.artist, formatDuration(song.durationMs))),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingContent = {
            IconButton(onClick = onMenu, shapes = IconButtonDefaults.shapes()) {
                Icon(Icons.Rounded.MoreVert, stringResource(R.string.more_options))
            }
        },
        modifier = modifier.padding(horizontal = 12.dp),
    ) {
        Text(
            song.title.isolated(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = if (isCurrent) MaterialTheme.typography.bodyLargeEmphasized else MaterialTheme.typography.bodyLarge,
        )
    }
}

/** The two main actions of every song collection. */
@Composable
fun PlayShuffleButtons(onPlay: () -> Unit, onShuffle: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val height = 56.dp
        Button(
            onClick = onPlay,
            shapes = ButtonDefaults.shapesFor(height),
            contentPadding = ButtonDefaults.contentPaddingFor(height),
            modifier = Modifier.weight(1f).heightIn(min = height),
        ) {
            Icon(Icons.Rounded.PlayArrow, null, Modifier.size(24.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.play), style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1)
        }
        FilledTonalButton(
            onClick = onShuffle,
            shapes = ButtonDefaults.shapesFor(height),
            contentPadding = ButtonDefaults.contentPaddingFor(height),
            modifier = Modifier.weight(1f).heightIn(min = height),
        ) {
            Icon(Icons.Rounded.Shuffle, null, Modifier.size(24.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.shuffle), style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1)
        }
    }
}

/** Friendly full-page state: a slowly changing shape, one sentence, and an optional action. */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BreathingShape(icon, 136.dp)
        Spacer(Modifier.height(28.dp))
        Text(title, style = MaterialTheme.typography.headlineSmallEmphasized, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 420.dp),
        )
        Spacer(Modifier.height(24.dp))
        content()
    }
}

@Composable
fun BreathingShape(
    icon: ImageVector,
    size: Dp,
    container: Color = MaterialTheme.colorScheme.primaryContainer,
    tint: Color = MaterialTheme.colorScheme.onPrimaryContainer,
) {
    val steps = remember {
        val shapes = listOf(
            MaterialShapes.Cookie9Sided, MaterialShapes.Flower, MaterialShapes.SoftBurst, MaterialShapes.Clover4Leaf,
        )
        shapes.indices.map { Morph(shapes[it], shapes[(it + 1) % shapes.size]) }
    }
    val progress = remember { Animatable(0f) }
    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(1400)
            progress.animateTo(progress.targetValue + 1f, spec)
        }
    }
    val value = progress.value
    val step = value.toInt()
    Box(contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(size)
                .graphicsLayer { rotationZ = progress.value * 45f }
                .clip(MorphShape(steps[step % steps.size], value - step))
                .background(container),
        )
        Icon(icon, null, Modifier.size(size * 0.38f), tint = tint)
    }
}

/** Opens at full height and closes with one back press, instead of stopping half way. */
@Composable
fun fullSheetState(): SheetState = rememberBottomSheetState(
    initialValue = SheetValue.Hidden,
    enabledValues = remember { setOf(SheetValue.Hidden, SheetValue.Expanded) },
)

/** Slider driven by a plain value. */
@Composable
fun ValueSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    steps: Int = 0,
    enabled: Boolean = true,
) {
    val state = remember(range, steps) { SliderState(value = value, steps = steps, trackRange = range) }
    LaunchedEffect(value) { if (state.value != value) state.value = value }
    val change by rememberUpdatedState(onValueChange)
    Slider(state = state, onValueChange = { change(it) }, modifier = modifier, enabled = enabled)
}

/** Watched part of a video. Runs left to right like the seek bar, so both agree in Arabic. */
@Composable
fun WatchedBar(fraction: Float, modifier: Modifier = Modifier) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        LinearWavyProgressIndicator(
            progress = { fraction },
            color = Color.White,
            trackColor = Color.White.copy(alpha = 0.35f),
            modifier = modifier.fillMaxWidth(),
        )
    }
}
