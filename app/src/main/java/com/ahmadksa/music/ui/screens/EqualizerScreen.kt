package com.ahmadksa.music.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.StrokeCap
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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmadksa.music.R
import com.ahmadksa.music.playback.EqualizerPreset
import com.ahmadksa.music.ui.LocalAppState
import com.ahmadksa.music.ui.components.EmptyState
import com.ahmadksa.music.ui.components.ValueSlider
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun EqualizerScreen() {
    val state = LocalAppState.current
    val controller = state.app.equalizer
    val settings by controller.settings.collectAsStateWithLifecycle()
    val info by controller.info.collectAsStateWithLifecycle()
    val player by state.player.state.collectAsStateWithLifecycle()
    Page(
        title = stringResource(R.string.equalizer),
        actions = {
            if (info != null) {
                TextButton(onClick = controller::reset, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.reset)) }
                Switch(settings.enabled, { on -> controller.update { it.copy(enabled = on) } }, Modifier.padding(horizontal = 8.dp))
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val device = info
            if (device == null) {
                EmptyState(
                    Icons.Rounded.GraphicEq,
                    stringResource(R.string.equalizer),
                    stringResource(if (player.nowPlaying == null) R.string.equalizer_start_player else R.string.equalizer_unavailable),
                )
                return@Column
            }
            Column(Modifier.widthIn(max = 720.dp)) {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = settings.preset < 0,
                            onClick = { controller.update { it.copy(preset = -1, enabled = true) } },
                            label = { Text(stringResource(R.string.custom)) },
                            shapes = FilterChipDefaults.shapes(),
                        )
                    }
                    itemsIndexed(EqualizerPreset.entries) { i, preset ->
                        FilterChip(
                            selected = settings.preset == i,
                            onClick = { controller.selectPreset(i) },
                            label = { Text(stringResource(preset.label)) },
                            shapes = FilterChipDefaults.shapes(),
                        )
                    }
                }
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.padding(16.dp).fillMaxWidth(),
                ) {
                    // Frequencies read from low to high, left to right, in every language.
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(Modifier.padding(horizontal = 8.dp, vertical = 20.dp)) {
                            device.frequencies.forEachIndexed { band, hz ->
                                Band(
                                    hz,
                                    settings.bands.getOrElse(band) { 0 },
                                    device.minLevel, device.maxLevel, settings.enabled,
                                    Modifier.weight(1f),
                                ) { controller.setBand(band, it) }
                            }
                        }
                    }
                }
                EffectSlider(R.string.bass_boost, settings.bass, 1000, settings.enabled) { v -> controller.update { it.copy(bass = v) } }
                EffectSlider(R.string.loudness, settings.loudness, 1500, settings.enabled) { v -> controller.update { it.copy(loudness = v) } }
            }
        }
    }
}

@Composable
private fun EffectSlider(label: Int, value: Int, max: Int, enabled: Boolean, onChange: (Int) -> Unit) {
    Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(label), style = MaterialTheme.typography.titleMediumEmphasized)
            Text("${value * 100 / max}%", color = MaterialTheme.colorScheme.primary)
        }
        ValueSlider(value.toFloat(), { onChange(it.roundToInt()) }, remember(max) { 0f..max.toFloat() }, enabled = enabled)
    }
}

@Composable
private fun Band(hz: Int, level: Int, min: Int, max: Int, enabled: Boolean, modifier: Modifier, onChange: (Int) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val change by rememberUpdatedState(onChange)
    val current by rememberUpdatedState(level)
    val shown by animateFloatAsState(level.toFloat(), MaterialTheme.motionScheme.fastSpatialSpec(), label = "band")
    val name = if (hz >= 1000) String.format(Locale.US, "%.1f", hz / 1000f).removeSuffix(".0") + "k" else "$hz"
    val db = String.format(Locale.US, "%+d", (level / 100f).roundToInt())
    val active = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    val track = MaterialTheme.colorScheme.secondaryContainer
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (level == 0) "0" else db, style = MaterialTheme.typography.labelLargeEmphasized.copy(fontFeatureSettings = "tnum"))
        Spacer(Modifier.height(8.dp))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(220.dp)
                .semantics {
                    contentDescription = "$name Hz"
                    stateDescription = "$db dB"
                    progressBarRangeInfo = ProgressBarRangeInfo(level.toFloat(), min.toFloat()..max.toFloat())
                    setProgress { change(it.roundToInt()); true }
                }
                .focusable()
                .pointerInput(min, max) {
                    fun set(y: Float) {
                        val raw = max - (y / size.height).coerceIn(0f, 1f) * (max - min)
                        // Settles on zero so a flat band is easy to find again.
                        val next = if (abs(raw) < 60) 0 else (raw / 50).roundToInt() * 50
                        if (next != current) {
                            haptics.performHapticFeedback(
                                if (next == 0) HapticFeedbackType.SegmentTick else HapticFeedbackType.SegmentFrequentTick,
                            )
                            change(next)
                        }
                    }
                    detectVerticalDragGestures { pointer, _ ->
                        pointer.consume()
                        set(pointer.position.y)
                    }
                }
                .pointerInput(Unit) { detectTapGestures(onDoubleTap = { change(0) }) },
        ) {
            val width = 14.dp.toPx()
            val x = size.width / 2
            val top = width / 2
            val bottom = size.height - width / 2
            val y = top + (max - shown) / (max - min) * (bottom - top)
            val zero = top + max.toFloat() / (max - min) * (bottom - top)
            drawLine(track, Offset(x, top), Offset(x, bottom), width, StrokeCap.Round)
            drawLine(active, Offset(x, zero), Offset(x, y), width, StrokeCap.Round)
            val thumb = Size(36.dp.toPx().coerceAtMost(size.width * 0.8f), 12.dp.toPx())
            drawRoundRect(active, Offset(x - thumb.width / 2, y - thumb.height / 2), thumb, CornerRadius(thumb.height / 2))
        }
        Spacer(Modifier.height(8.dp))
        Text(name, style = MaterialTheme.typography.labelMedium)
    }
}
