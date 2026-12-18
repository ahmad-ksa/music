package com.ahmadksa.music.ui.screens

import com.ahmadksa.music.update.UpdateState
import com.ahmadksa.music.data.BackgroundPlayback
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmadksa.music.BuildConfig
import com.ahmadksa.music.R
import com.ahmadksa.music.data.AppSettings
import com.ahmadksa.music.data.ColorSource
import com.ahmadksa.music.data.ThemeMode
import com.ahmadksa.music.ui.EqualizerKey
import com.ahmadksa.music.ui.LocalAppState
import com.ahmadksa.music.ui.Overlay
import com.ahmadksa.music.ui.components.SectionHeader
import com.ahmadksa.music.ui.components.ValueSlider
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Collects rows first so each group knows its size and rounds the right corners. */
private class GroupScope {
    val rows = mutableListOf<@Composable (Int, Int) -> Unit>()
    fun row(content: @Composable (Int, Int) -> Unit) { rows += content }
}

@Composable
private fun Group(title: String, build: GroupScope.() -> Unit) {
    val scope = GroupScope().apply(build)
    SectionHeader(title)
    Column(
        Modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
    ) {
        scope.rows.forEachIndexed { i, row -> row(i, scope.rows.size) }
    }
}

@Composable
private fun SwitchRow(i: Int, n: Int, title: Int, body: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    val haptics = LocalHapticFeedback.current
    SegmentedListItem(
        checked = checked,
        onCheckedChange = {
            haptics.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
            onChange(it)
        },
        shapes = ListItemDefaults.segmentedShapes(i, n),
        colors = ListItemDefaults.segmentedColors(
            selectedContainerColor = ListItemDefaults.segmentedColors().containerColor,
            selectedContentColor = ListItemDefaults.segmentedColors().contentColor,
            selectedSupportingContentColor = ListItemDefaults.segmentedColors().supportingContentColor,
        ),
        verticalAlignment = Alignment.CenterVertically,
        supportingContent = { Text(stringResource(body)) },
        trailingContent = { Switch(checked, null) },
    ) { Text(stringResource(title)) }
}

@Composable
private fun LinkRow(i: Int, n: Int, title: String, body: String?, onClick: () -> Unit) {
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(i, n),
        verticalAlignment = Alignment.CenterVertically,
        supportingContent = body?.let { { Text(it) } },
        trailingContent = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) },
    ) { Text(title) }
}

@Composable
private fun <T> ChoiceRow(i: Int, n: Int, title: Int, options: List<Pair<T, Int>>, selected: T, note: Int? = null, onSelect: (T) -> Unit) {
    SegmentedListItem(
        shapes = ListItemDefaults.segmentedShapes(i, n),
        supportingContent = {
            Column {
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                ) {
                    options.forEachIndexed { index, (value, label) ->
                        ToggleButton(
                            checked = value == selected,
                            onCheckedChange = { onSelect(value) },
                            shapes = when (index) {
                                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                            },
                            modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
                        ) { Text(stringResource(label), maxLines = 1) }
                    }
                }
                if (note != null) Text(stringResource(note), Modifier.padding(top = 8.dp))
            }
        },
    ) { Text(stringResource(title)) }
}

@Composable
fun SettingsScreen() {
    val state = LocalAppState.current
    val context = LocalContext.current
    val settings by state.app.settings.settings.collectAsStateWithLifecycle(AppSettings())
    val update by state.app.updater.state.collectAsStateWithLifecycle()
    val latest = stringResource(R.string.update_none)
    val offline = stringResource(R.string.update_failed_network)
    var showLicense by rememberSaveable { mutableStateOf(false) }
    fun update(transform: (AppSettings) -> AppSettings) {
        state.app.scope.launch { state.app.settings.updateSettings(transform) }
    }
    Page(title = stringResource(R.string.settings)) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp)) {
                Group(stringResource(R.string.section_look)) {
                    row { i, n ->
                        ChoiceRow(
                            i, n, R.string.theme,
                            listOf(
                                ThemeMode.SYSTEM to R.string.theme_system,
                                ThemeMode.LIGHT to R.string.theme_light,
                                ThemeMode.DARK to R.string.theme_dark,
                            ),
                            settings.themeMode,
                        ) { value -> update { it.copy(themeMode = value) } }
                    }
                    row { i, n ->
                        ChoiceRow(
                            i, n, R.string.colors,
                            buildList {
                                add(ColorSource.ARTWORK to R.string.colors_artwork)
                                if (Build.VERSION.SDK_INT >= 31) add(ColorSource.WALLPAPER to R.string.colors_wallpaper)
                                add(ColorSource.BRAND to R.string.colors_brand)
                            },
                            settings.colorSource,
                        ) { value -> update { it.copy(colorSource = value) } }
                    }
                    row { i, n ->
                        SwitchRow(i, n, R.string.amoled, R.string.amoled_body, settings.amoled) { v -> update { it.copy(amoled = v) } }
                    }
                    row { i, n ->
                        SwitchRow(i, n, R.string.haptics, R.string.haptics_body, settings.haptics) { v -> update { it.copy(haptics = v) } }
                    }
                    if (Build.VERSION.SDK_INT >= 33) {
                        row { i, n ->
                            LinkRow(i, n, stringResource(R.string.language), stringResource(R.string.language_body)) {
                                try {
                                    context.startActivity(
                                        Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                                    )
                                } catch (_: ActivityNotFoundException) {
                                    context.startActivity(Intent(Settings.ACTION_LOCALE_SETTINGS))
                                }
                            }
                        }
                    }
                }
                Group(stringResource(R.string.section_sound)) {
                    row { i, n ->
                        ChoiceRow(
                            i, n, R.string.background_playback,
                            listOf(
                                BackgroundPlayback.ALWAYS to R.string.background_always,
                                BackgroundPlayback.UNTIL_CLOSED to R.string.background_until_closed,
                                BackgroundPlayback.NEVER to R.string.background_never,
                            ),
                            settings.background,
                            note = when (settings.background) {
                                BackgroundPlayback.ALWAYS -> R.string.background_always_body
                                BackgroundPlayback.UNTIL_CLOSED -> R.string.background_until_closed_body
                                BackgroundPlayback.NEVER -> R.string.background_never_body
                            },
                        ) { value -> update { it.copy(background = value) } }
                    }
                    row { i, n ->
                        LinkRow(i, n, stringResource(R.string.equalizer), stringResource(R.string.equalizer_body)) {
                            state.open(EqualizerKey)
                        }
                    }
                    row { i, n ->
                        SwitchRow(i, n, R.string.skip_silence, R.string.skip_silence_body, settings.skipSilence) { v ->
                            update { it.copy(skipSilence = v) }
                        }
                    }
                }
                Group(stringResource(R.string.section_video)) {
                    row { i, n ->
                        SwitchRow(i, n, R.string.resume_videos, R.string.resume_videos_body, settings.resumeVideos) { v ->
                            update { it.copy(resumeVideos = v) }
                        }
                    }
                    row { i, n ->
                        SwitchRow(i, n, R.string.video_pip, R.string.video_pip_body, settings.videoPip) { v ->
                            update { it.copy(videoPip = v) }
                        }
                    }
                    row { i, n ->
                        SliderRow(
                            i, n, R.string.seek_step, pluralStringResource(R.plurals.seconds_value, settings.seekStepSec, settings.seekStepSec.toString()),
                            settings.seekStepSec, 5f..30f, 5,
                        ) { v -> update { it.copy(seekStepSec = v) } }
                    }
                }
                Group(stringResource(R.string.section_library)) {
                    row { i, n ->
                        SliderRow(
                            i, n, R.string.min_duration,
                            if (settings.minDurationSec == 0) stringResource(R.string.min_duration_off)
                            else pluralStringResource(R.plurals.min_duration_value, settings.minDurationSec, settings.minDurationSec.toString()),
                            settings.minDurationSec, 0f..60f, 5,
                        ) { v -> update { it.copy(minDurationSec = v) } }
                    }
                    row { i, n -> LinkRow(i, n, stringResource(R.string.rescan), null, state.app.media::refresh) }
                    row { i, n ->
                        LinkRow(i, n, stringResource(R.string.clear_history), stringResource(R.string.clear_history_body)) {
                            state.overlay = Overlay.ClearHistory
                        }
                    }
                }
                Group(stringResource(R.string.section_about)) {
                    row { i, n ->
                        SegmentedListItem(
                            shapes = ListItemDefaults.segmentedShapes(i, n),
                            supportingContent = { Text(stringResource(R.string.version, BuildConfig.VERSION_NAME)) },
                        ) { Text(stringResource(R.string.app_name), style = MaterialTheme.typography.bodyLargeEmphasized) }
                    }
                    row { i, n ->
                        val checking = update is UpdateState.Checking
                        LinkRow(
                            i, n, stringResource(R.string.update_check),
                            if (checking) stringResource(R.string.update_checking) else null,
                        ) {
                            state.app.updater.check { upToDate -> state.message(if (upToDate) latest else offline) }
                        }
                    }
                    row { i, n ->
                        LinkRow(i, n, stringResource(R.string.licenses), stringResource(R.string.licenses_body)) { showLicense = true }
                    }
                }
            }
        }
    }
    if (showLicense) {
        val text = remember { context.assets.open("alexandria_ofl.txt").bufferedReader().use { it.readText() } }
        AlertDialog(
            onDismissRequest = { showLicense = false },
            title = { Text(stringResource(R.string.licenses)) },
            text = { Text(text, Modifier.verticalScroll(rememberScrollState()), style = MaterialTheme.typography.bodySmall) },
            confirmButton = {
                TextButton(onClick = { showLicense = false }, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.close))
                }
            },
        )
    }
}

@Composable
private fun SliderRow(
    i: Int,
    n: Int,
    title: Int,
    value: String,
    current: Int,
    range: ClosedFloatingPointRange<Float>,
    step: Int,
    onChange: (Int) -> Unit,
) {
    SegmentedListItem(
        shapes = ListItemDefaults.segmentedShapes(i, n),
        supportingContent = {
            Column {
                Text(value)
                ValueSlider(
                    current.toFloat(),
                    { raw -> (raw / step).roundToInt().times(step).let { if (it != current) onChange(it) } },
                    range,
                    steps = ((range.endInclusive - range.start) / step).toInt() - 1,
                )
            }
        },
    ) { Text(stringResource(title)) }
}
