package com.ahmadksa.music.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ahmadksa.music.R
import com.ahmadksa.music.ui.formatDuration
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

/**
 * Position bar whose played part ripples while music plays and settles into a line when paused.
 * Always runs left to right, as media controls do in Arabic interfaces as well.
 */
@Composable
fun WavySeekBar(
    position: () -> Long,
    durationMs: Long,
    isPlaying: Boolean,
    active: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.secondaryContainer,
) {
    val haptics = LocalHapticFeedback.current
    var positionMs by remember { mutableLongStateOf(position()) }
    var phase by remember { mutableFloatStateOf(0f) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val seek by rememberUpdatedState(onSeek)
    val duration by rememberUpdatedState(durationMs)

    LaunchedEffect(isPlaying, active) {
        if (isPlaying && active) {
            var last = 0L
            while (true) {
                withFrameMillis { now ->
                    if (last != 0L) phase = (phase + (now - last) / 1000f * 3.2f) % (2 * PI.toFloat())
                    last = now
                    positionMs = position()
                }
            }
        } else {
            while (true) {
                positionMs = position()
                delay(250)
            }
        }
    }

    val dragging = dragFraction != null
    val amplitude by animateFloatAsState(
        if (isPlaying && !dragging) 1f else 0f,
        MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "amplitude",
    )
    val thumbScale by animateFloatAsState(
        if (dragging) 1f else 0f,
        MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "thumb",
    )
    val shownMs by remember {
        derivedStateOf {
            val ms = dragFraction?.let { (it * duration).toLong() } ?: positionMs
            ms / 1000 * 1000
        }
    }
    val label = stringResource(R.string.seek_bar)

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(modifier) {
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .semantics {
                        contentDescription = label
                        stateDescription = "${formatDuration(shownMs)} / ${formatDuration(durationMs)}"
                        progressBarRangeInfo = ProgressBarRangeInfo(
                            if (durationMs > 0) shownMs.toFloat() / durationMs else 0f, 0f..1f,
                        )
                        setProgress { value ->
                            seek((value.coerceIn(0f, 1f) * duration).toLong())
                            true
                        }
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            if (duration <= 0) return@awaitEachGesture
                            fun fraction(x: Float) = (x / size.width).coerceIn(0f, 1f)
                            fun finish(value: Float) {
                                positionMs = (value * duration).toLong()
                                seek(positionMs)
                                dragFraction = null
                            }
                            val slop = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                            if (slop == null) {
                                // No horizontal movement: a tap if the finger was lifted in place.
                                val up = currentEvent.changes.firstOrNull { it.id == down.id }
                                if (up != null && !up.pressed && !up.isConsumed) {
                                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    finish(fraction(up.position.x))
                                }
                                return@awaitEachGesture
                            }
                            haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                            dragFraction = fraction(slop.position.x)
                            val completed = horizontalDrag(slop.id) { change ->
                                val next = fraction(change.position.x)
                                // A tick at every tenth gives a sense of distance without looking.
                                if ((next * 10).toInt() != ((dragFraction ?: next) * 10).toInt()) {
                                    haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                                }
                                dragFraction = next
                                change.consume()
                            }
                            if (completed) {
                                haptics.performHapticFeedback(HapticFeedbackType.GestureEnd)
                                finish(dragFraction ?: 0f)
                            } else {
                                dragFraction = null
                            }
                        }
                    },
            ) {
                val stroke = 6.dp.toPx()
                val centerY = size.height / 2
                val fraction = dragFraction
                    ?: if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
                val start = stroke / 2
                val end = size.width - stroke / 2
                val x = start + (end - start) * fraction
                val thumbHeight = 22.dp.toPx() + 14.dp.toPx() * thumbScale
                val thumbWidth = 6.dp.toPx()
                val gap = 6.dp.toPx() + thumbWidth / 2

                if (x + gap < end) {
                    drawLine(trackColor, Offset(x + gap, centerY), Offset(end, centerY), stroke, StrokeCap.Round)
                }
                if (x - gap > start) {
                    val wavelength = 36.dp.toPx()
                    val height = 4.5.dp.toPx() * amplitude
                    val path = Path()
                    val step = 2.dp.toPx()
                    var px = start
                    path.moveTo(px, centerY + wave(px, wavelength, height, phase, start, x - gap))
                    while (px < x - gap) {
                        px = minOf(px + step, x - gap)
                        path.lineTo(px, centerY + wave(px, wavelength, height, phase, start, x - gap))
                    }
                    drawPath(path, color, style = Stroke(stroke, cap = StrokeCap.Round))
                }
                drawRoundRect(
                    color,
                    topLeft = Offset(x - thumbWidth / 2, centerY - thumbHeight / 2),
                    size = Size(thumbWidth, thumbHeight),
                    cornerRadius = CornerRadius(thumbWidth / 2),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                val style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
                Text(formatDuration(shownMs), style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    formatDuration(durationMs),
                    style = style,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}

/** Sine offset that fades out at both ends so the line meets the thumb at its centre. */
private fun wave(x: Float, length: Float, height: Float, phase: Float, start: Float, end: Float): Float {
    val edge = minOf((x - start) / (length / 2), (end - x) / (length / 2), 1f).coerceAtLeast(0f)
    return sin(x / length * 2 * PI.toFloat() - phase) * height * edge
}
