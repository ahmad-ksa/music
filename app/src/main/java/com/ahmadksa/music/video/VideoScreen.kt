package com.ahmadksa.music.video

import com.ahmadksa.music.ui.leftToRight
import com.ahmadksa.music.ui.isolated
import com.ahmadksa.music.ui.formatMultiplier
import android.media.AudioManager
import android.graphics.Rect
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.graphics.shapes.Morph
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.SubtitleView
import androidx.media3.ui.compose.ContentFrame
import com.ahmadksa.music.R
import com.ahmadksa.music.ui.components.BackButton
import com.ahmadksa.music.ui.components.MorphShape
import com.ahmadksa.music.ui.components.ValueSlider
import com.ahmadksa.music.ui.components.fullSheetState
import com.ahmadksa.music.ui.components.WavySeekBar
import com.ahmadksa.music.ui.formatDuration
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class Fit(val label: Int, val scale: ContentScale) {
    FIT(R.string.fit_screen, ContentScale.Fit),
    FILL(R.string.fill_screen, ContentScale.Crop),
    STRETCH(R.string.stretch_screen, ContentScale.FillBounds),
}

private enum class Panel { SPEED, SUBTITLES, AUDIO }

/** What the finger is doing on the picture right now. */
private sealed interface Hint {
    data class Seek(val targetMs: Long, val deltaMs: Long) : Hint
    data class Volume(val level: Float) : Hint
    data class Brightness(val level: Float) : Hint
    data object Boost : Hint
    data class Skip(val forward: Boolean, val totalSec: Int) : Hint
    data class FitMode(val fit: Int) : Hint
}

@OptIn(UnstableApi::class)
@Composable
fun VideoScreen(
    model: VideoViewModel,
    inPip: Boolean,
    seekStepMs: Long,
    onBack: () -> Unit,
    onPip: (() -> Unit)?,
    onRotate: () -> Unit,
    onControlsVisible: (Boolean) -> Unit,
    onVideoBounds: (Rect) -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    var controls by rememberSaveable { mutableStateOf(true) }
    var locked by rememberSaveable { mutableStateOf(false) }
    var fit by rememberSaveable { mutableStateOf(Fit.FIT) }
    var panel by remember { mutableStateOf<Panel?>(null) }
    var hint by remember { mutableStateOf<Hint?>(null) }
    var interaction by remember { mutableIntStateOf(0) }

    val showControls = controls && !inPip
    LaunchedEffect(showControls, locked) { onControlsVisible(showControls && !locked) }
    LaunchedEffect(showControls, state.isPlaying, interaction, panel) {
        if (showControls && state.isPlaying && panel == null) {
            delay(3500)
            controls = false
        }
    }
    LaunchedEffect(hint) {
        val current = hint
        if (current is Hint.Skip || current is Hint.FitMode) {
            delay(700)
            hint = null
        }
    }
    LaunchedEffect(state.resumedAtMs) {
        if (state.resumedAtMs > 0) {
            delay(6000)
            model.dismissResume()
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(10_000)
            if (model.player.isPlaying) model.saveProgress()
        }
    }
    BackHandler(locked) { controls = true }

    Box(Modifier.fillMaxSize().background(Color.Black).testTag("video_screen")) {
        ContentFrame(
            player = model.player,
            contentScale = fit.scale,
            modifier = Modifier.align(Alignment.Center).onGloballyPositioned {
                val b = it.boundsInWindow()
                onVideoBounds(Rect(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt()))
            },
        )
        AndroidView(
            factory = { SubtitleView(it).apply { setUserDefaultStyle(); setUserDefaultTextSize() } },
            update = { it.setCues(state.cues) },
            modifier = Modifier.fillMaxSize().padding(bottom = if (showControls && !locked) 96.dp else 0.dp),
        )
        if (inPip) return@Box

        GestureLayer(
            model = model,
            enabled = !locked,
            seekStepMs = seekStepMs,
            onTap = { controls = !controls },
            onHint = { hint = it },
            onZoom = { zoomIn ->
                fit = if (zoomIn) Fit.FILL else Fit.FIT
                hint = Hint.FitMode(fit.label)
            },
        )

        AnimatedVisibility(showControls && !locked, enter = fadeIn(), exit = fadeOut()) {
            Controls(
                model, state, fit,
                onBack = onBack,
                onPip = onPip,
                onRotate = onRotate,
                onLock = { locked = true },
                onFit = { fit = Fit.entries[(fit.ordinal + 1) % Fit.entries.size]; hint = Hint.FitMode(fit.label) },
                onPanel = { panel = it },
                onInteract = { interaction++ },
                seekStepMs = seekStepMs,
            )
        }
        AnimatedVisibility(
            showControls && locked, enter = fadeIn() + scaleIn(), exit = fadeOut() + scaleOut(),
            modifier = Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(32.dp),
        ) {
            Button(
                onClick = { locked = false },
                shapes = ButtonDefaults.shapesFor(56.dp),
                modifier = Modifier.height(56.dp),
            ) {
                Icon(Icons.Rounded.LockOpen, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.unlock_controls))
            }
        }
        HintBubble(hint)
        AnimatedVisibility(
            state.resumedAtMs > 0 && !locked,
            enter = fadeIn() + scaleIn(), exit = fadeOut() + scaleOut(),
            modifier = Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top = 72.dp),
        ) {
            val from = remember { state.resumedAtMs }
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.inverseSurface) {
                Row(Modifier.padding(start = 20.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.resumed_at, formatDuration(from).leftToRight()), style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = model::restart, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.restart_video)) }
                }
            }
        }
        if (state.buffering && !state.failed) {
            LoadingIndicator(Modifier.align(Alignment.Center).size(72.dp))
        }
        if (state.failed) {
            Column(
                Modifier.align(Alignment.Center).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.ErrorOutline, null, Modifier.size(48.dp), tint = Color.White)
                Text(stringResource(R.string.video_error), style = MaterialTheme.typography.titleLargeEmphasized, color = Color.White)
                Text(stringResource(R.string.video_error_body), color = Color.White.copy(alpha = 0.8f))
                Spacer(Modifier.height(8.dp))
                Button(onClick = model::retry, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.try_again)) }
            }
        }
    }
    panel?.let { PanelSheet(it, model, state) { panel = null } }
}

@Composable
private fun GestureLayer(
    model: VideoViewModel,
    enabled: Boolean,
    seekStepMs: Long,
    onTap: () -> Unit,
    onHint: (Hint?) -> Unit,
    onZoom: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val window = LocalActivity.current?.window
    val haptics = LocalHapticFeedback.current
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val tap by rememberUpdatedState(onTap)
    val showHint by rememberUpdatedState(onHint)
    val zoomTo by rememberUpdatedState(onZoom)
    val step by rememberUpdatedState(seekStepMs)
    var skipTotal by remember { mutableIntStateOf(0) }
    var lastSkip by remember { mutableStateOf(0L to false) }

    Box(
        Modifier
            .fillMaxSize()
            .systemGestureExclusion()
            .pointerInput(enabled) {
                detectTapGestures(
                    onTap = { tap() },
                    onDoubleTap = if (!enabled) null else { offset ->
                        val third = size.width / 3
                        if (offset.x > third && offset.x < third * 2) {
                            model.togglePlay()
                        } else {
                            val forward = offset.x >= third * 2
                            val now = System.currentTimeMillis()
                            // Repeated double taps add up: 10, 20, 30...
                            skipTotal = if (now - lastSkip.first < 900 && lastSkip.second == forward) skipTotal + 1 else 1
                            lastSkip = now to forward
                            model.seekBy(if (forward) step else -step)
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            showHint(Hint.Skip(forward, skipTotal * (step / 1000).toInt()))
                        }
                    },
                    onLongPress = if (!enabled) null else { _ ->
                        if (model.player.isPlaying) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            showHint(Hint.Boost)
                        }
                    },
                    onPress = {
                        val before = model.player.playbackParameters.speed
                        val released = kotlinx.coroutines.withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { tryAwaitRelease() }
                        if (released == null && enabled && model.player.isPlaying) {
                            model.setSpeed(2f)
                            tryAwaitRelease()
                            model.setSpeed(before)
                            showHint(null)
                        }
                    },
                )
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var zoom = 1f
                    var horizontal: Boolean? = null
                    val first = awaitTouchSlopOrCancellation(down.id) { change, over ->
                        horizontal = abs(over.x) > abs(over.y)
                        change.consume()
                    }
                    if (currentEvent.changes.count { it.pressed } >= 2) {
                        // Two fingers: pinch to fill or fit.
                        do {
                            val event = awaitPointerEvent()
                            zoom *= event.calculateZoom()
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                        if (zoom > 1.1f) zoomTo(true) else if (zoom < 0.9f) zoomTo(false)
                        return@awaitEachGesture
                    }
                    if (first == null) return@awaitEachGesture
                    if (horizontal == true) {
                        val start = model.player.currentPosition
                        val duration = model.player.duration
                        if (duration <= 0) return@awaitEachGesture
                        // A full swipe covers 90 seconds, or the whole clip when it is shorter.
                        val span = minOf(duration, 90_000L)
                        var target = start
                        val done = drag(first.id) { change ->
                            val delta = ((change.position.x - down.position.x) / size.width * span).toLong()
                            target = (start + delta).coerceIn(0, duration)
                            showHint(Hint.Seek(target, target - start))
                            model.scrubTo(target)
                            change.consume()
                        }
                        model.finishScrub(if (done) target else start)
                    } else if (down.position.x < size.width / 2) {
                        val attributes = window?.attributes ?: return@awaitEachGesture
                        val start = attributes.screenBrightness.takeIf { it >= 0 } ?: 0.5f
                        drag(first.id) { change ->
                            val level = (start - (change.position.y - down.position.y) / (size.height * 0.8f)).coerceIn(0.01f, 1f)
                            window.attributes = window.attributes.apply { screenBrightness = level }
                            showHint(Hint.Brightness(level))
                            change.consume()
                        }
                    } else {
                        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                        val start = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
                        drag(first.id) { change ->
                            val level = (start - (change.position.y - down.position.y) / (size.height * 0.8f)).coerceIn(0f, 1f)
                            val index = (level * max).roundToInt()
                            if (index != audio.getStreamVolume(AudioManager.STREAM_MUSIC)) {
                                audio.setStreamVolume(AudioManager.STREAM_MUSIC, index, 0)
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                            }
                            showHint(Hint.Volume(level))
                            change.consume()
                        }
                    }
                    showHint(null)
                }
            },
    )
}

@Composable
private fun BoxScope.HintBubble(hint: Hint?) {
    // Keeps the last content while the bubble fades out.
    var shown by remember { mutableStateOf(hint) }
    if (hint != null) shown = hint
    AnimatedVisibility(
        hint != null, enter = fadeIn() + scaleIn(), exit = fadeOut() + scaleOut(),
        modifier = Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top = 72.dp),
    ) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = Color.Black.copy(alpha = 0.7f), contentColor = Color.White) {
            Row(
                Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val style = MaterialTheme.typography.titleLargeEmphasized.copy(fontFeatureSettings = "tnum")
                when (val h = shown) {
                    null -> Unit
                    is Hint.Seek -> Text(
                        "${formatDuration(h.targetMs)}  (${if (h.deltaMs >= 0) "+" else "−"}${formatDuration(abs(h.deltaMs))})".leftToRight(),
                        style = style,
                    )
                    is Hint.Volume -> {
                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, stringResource(R.string.volume))
                        Text("${(h.level * 100).roundToInt()}%".leftToRight(), style = style)
                    }
                    is Hint.Brightness -> {
                        Icon(Icons.Rounded.BrightnessMedium, stringResource(R.string.brightness))
                        Text("${(h.level * 100).roundToInt()}%".leftToRight(), style = style)
                    }
                    Hint.Boost -> {
                        Icon(Icons.Rounded.FastForward, null)
                        Text(stringResource(R.string.speed_boost, "2"), style = style)
                    }
                    is Hint.Skip -> {
                        Icon(if (h.forward) Icons.Rounded.FastForward else Icons.Rounded.FastRewind, null)
                        Text(pluralStringResource(R.plurals.seconds_value, h.totalSec, h.totalSec.toString()), style = style)
                    }
                    is Hint.FitMode -> Text(stringResource(h.fit), style = style)
                }
            }
        }
    }
}

@Composable
private fun Controls(
    model: VideoViewModel,
    state: VideoUiState,
    fit: Fit,
    onBack: () -> Unit,
    onPip: (() -> Unit)?,
    onRotate: () -> Unit,
    onLock: () -> Unit,
    onFit: () -> Unit,
    onPanel: (Panel) -> Unit,
    onInteract: () -> Unit,
    seekStepMs: Long,
) {
    val seconds = (seekStepMs / 1000).toInt()
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxWidth().height(140.dp)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent))),
        )
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(220.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f)))),
        )
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
                Text(
                    state.title.isolated(),
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                )
                Tool(Icons.Rounded.Lock, R.string.lock_controls, onLock)
            }
            Spacer(Modifier.weight(1f))
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                WavySeekBar(
                    position = { model.player.currentPosition },
                    durationMs = state.durationMs,
                    isPlaying = state.isPlaying,
                    active = true,
                    onSeek = { model.finishScrub(it); onInteract() },
                    trackColor = Color.White.copy(alpha = 0.3f),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Tool(Icons.Rounded.Subtitles, R.string.subtitles) { onPanel(Panel.SUBTITLES) }
                if (state.audioTracks.size > 1) Tool(Icons.Rounded.Audiotrack, R.string.audio_track) { onPanel(Panel.AUDIO) }
                Tool(Icons.Rounded.Speed, R.string.speed) { onPanel(Panel.SPEED) }
                Tool(Icons.Rounded.AspectRatio, R.string.change_fit) { onInteract(); onFit() }
                Tool(Icons.Rounded.ScreenRotation, R.string.rotate, onRotate)
                if (onPip != null) Tool(Icons.Rounded.PictureInPictureAlt, R.string.enter_pip, onPip)
            }
        }
        if (!state.buffering && !state.failed) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BigTool(Icons.Rounded.FastRewind, pluralStringResource(R.plurals.rewind_seconds, seconds, seconds.toString())) {
                        onInteract(); model.seekBy(-seekStepMs)
                    }
                    VideoPlayButton(state) { onInteract(); model.togglePlay() }
                    BigTool(Icons.Rounded.FastForward, pluralStringResource(R.plurals.forward_seconds, seconds, seconds.toString())) {
                        onInteract(); model.seekBy(seekStepMs)
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoPlayButton(state: VideoUiState, onClick: () -> Unit) {
    val morph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided) }
    val progress by animateFloatAsState(
        if (state.isPlaying) 1f else 0f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "play",
    )
    val label = stringResource(
        when {
            state.ended -> R.string.restart_video
            state.isPlaying -> R.string.pause
            else -> R.string.play
        },
    )
    Box(
        Modifier
            .size(88.dp)
            .clip(MorphShape(morph, progress, progress * 40f))
            .background(MaterialTheme.colorScheme.primary)
            .clickable(onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label }
            .testTag("video_play"),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            when {
                state.ended -> Icons.Rounded.Replay
                state.isPlaying -> Icons.Rounded.Pause
                else -> Icons.Rounded.PlayArrow
            },
            null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.onPrimary,
        )
    }
}

@Composable
private fun BigTool(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        shapes = IconButtonDefaults.shapes(),
        colors = IconButtonDefaults.iconButtonColors(containerColor = Color.Black.copy(alpha = 0.45f), contentColor = Color.White),
        modifier = Modifier.size(60.dp),
    ) { Icon(icon, label, Modifier.size(32.dp)) }
}

@Composable
private fun Tool(icon: ImageVector, label: Int, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        shapes = IconButtonDefaults.shapes(),
        colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White),
    ) { Icon(icon, stringResource(label)) }
}

@Composable
private fun PanelSheet(panel: Panel, model: VideoViewModel, state: VideoUiState, onClose: () -> Unit) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = context.contentResolver.query(
                uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null,
            )?.use { if (it.moveToFirst()) it.getString(0) else null } ?: uri.lastPathSegment.orEmpty()
            model.addSubtitle(uri, name)
        }
        onClose()
    }
    ModalBottomSheet(onDismissRequest = onClose, sheetState = fullSheetState(), containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            Text(
                stringResource(
                    when (panel) {
                        Panel.SPEED -> R.string.speed
                        Panel.SUBTITLES -> R.string.subtitles
                        Panel.AUDIO -> R.string.audio_track
                    },
                ),
                style = MaterialTheme.typography.headlineSmallEmphasized,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            when (panel) {
                Panel.SPEED -> {
                    Text(
                        formatMultiplier(state.speed),
                        style = MaterialTheme.typography.displaySmallEmphasized,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    ValueSlider(
                        state.speed, { model.setSpeed((it * 20).roundToInt() / 20f) }, remember { 0.25f..3f },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0.5f, 1f, 1.5f, 2f).forEach { speed ->
                            FilterChip(
                                selected = state.speed == speed,
                                onClick = { model.setSpeed(speed) },
                                label = { Text(formatMultiplier(speed)) },
                                shapes = FilterChipDefaults.shapes(),
                            )
                        }
                    }
                }
                Panel.SUBTITLES -> {
                    TrackList(state.textTracks, allowOff = true) { model.select(C.TRACK_TYPE_TEXT, it); onClose() }
                    Spacer(Modifier.height(12.dp))
                    FilledTonalButton(
                        onClick = { picker.launch(arrayOf("*/*")) },
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                    ) {
                        Icon(Icons.Rounded.Add, null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.add_subtitle_file))
                    }
                }
                Panel.AUDIO -> TrackList(state.audioTracks, allowOff = false) { model.select(C.TRACK_TYPE_AUDIO, it); onClose() }
            }
        }
    }
}

@Composable
private fun TrackList(tracks: List<TrackOption>, allowOff: Boolean, onSelect: (TrackOption?) -> Unit) {
    val options: List<TrackOption?> = if (allowOff) listOf<TrackOption?>(null) + tracks else tracks
    LazyColumn(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        itemsIndexed(options) { i, option ->
            SegmentedListItem(
                selected = option?.selected ?: tracks.none { it.selected },
                onClick = { onSelect(option) },
                shapes = ListItemDefaults.segmentedShapes(i, options.size),
            ) {
                Text(
                    if (option == null) stringResource(R.string.off)
                    else option.label?.isolated() ?: stringResource(R.string.track_number, i + if (allowOff) 0 else 1),
                )
            }
        }
    }
}
