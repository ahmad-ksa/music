package com.ahmadksa.music.data

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

enum class ThemeMode { SYSTEM, LIGHT, DARK }
/** What happens to the music when the user leaves the app. */
enum class BackgroundPlayback { ALWAYS, UNTIL_CLOSED, NEVER }
enum class ColorSource { ARTWORK, WALLPAPER, BRAND }

@Immutable
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val colorSource: ColorSource = ColorSource.ARTWORK,
    val amoled: Boolean = false,
    val haptics: Boolean = true,
    val skipSilence: Boolean = false,
    val minDurationSec: Int = 15,
    val songSort: SongSort = SongSort.TITLE,
    val songSortDescending: Boolean = false,
    val videoSort: VideoSort = VideoSort.DATE_ADDED,
    val videoSortDescending: Boolean = true,
    val background: BackgroundPlayback = BackgroundPlayback.UNTIL_CLOSED,
    val resumeVideos: Boolean = true,
    val videoPip: Boolean = true,
    val seekStepSec: Int = 10,
)

@Immutable
data class EqualizerSettings(
    val enabled: Boolean = false,
    /** Band gains in millibels, one per hardware band. Empty means flat. */
    val bands: List<Int> = emptyList(),
    /** Index of the preset in use, or -1 for custom. */
    val preset: Int = -1,
    val bass: Int = 0,
    val loudness: Int = 0,
)

data class PlaybackSnapshot(
    val index: Int = 0,
    val positionMs: Long = 0,
    val shuffle: Boolean = false,
    val repeatMode: Int = 0,
    val speed: Float = 1f,
    val pitch: Float = 1f,
)

private val Context.dataStore by preferencesDataStore("settings")

class SettingsStore(context: Context) {
    private val store = context.applicationContext.dataStore

    private val data: Flow<Preferences> = store.data.catch { error ->
        if (error is IOException) emit(emptyPreferences()) else throw error
    }

    val settings: Flow<AppSettings> = data.map { p ->
        val defaults = AppSettings()
        AppSettings(
            themeMode = p[Keys.theme].toEnum(defaults.themeMode),
            colorSource = p[Keys.colors].toEnum(defaults.colorSource),
            amoled = p[Keys.amoled] ?: defaults.amoled,
            haptics = p[Keys.haptics] ?: defaults.haptics,
            skipSilence = p[Keys.skipSilence] ?: defaults.skipSilence,
            minDurationSec = p[Keys.minDuration] ?: defaults.minDurationSec,
            songSort = p[Keys.sort].toEnum(defaults.songSort),
            songSortDescending = p[Keys.sortDescending] ?: defaults.songSortDescending,
            videoSort = p[Keys.videoSort].toEnum(defaults.videoSort),
            videoSortDescending = p[Keys.videoSortDescending] ?: defaults.videoSortDescending,
            background = p[Keys.background].toEnum(defaults.background),
            resumeVideos = p[Keys.resumeVideos] ?: defaults.resumeVideos,
            videoPip = p[Keys.videoPip] ?: defaults.videoPip,
            seekStepSec = p[Keys.seekStep] ?: defaults.seekStepSec,
        )
    }.distinctUntilChanged()

    val equalizer: Flow<EqualizerSettings> = data.map { p ->
        EqualizerSettings(
            enabled = p[Keys.eqEnabled] ?: false,
            bands = p[Keys.eqBands].orEmpty().split(',').mapNotNull { it.toIntOrNull() },
            preset = p[Keys.eqPreset] ?: -1,
            bass = p[Keys.eqBass] ?: 0,
            loudness = p[Keys.eqLoudness] ?: 0,
        )
    }.distinctUntilChanged()

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val next = transform(settings.first())
        edit {
            it[Keys.theme] = next.themeMode.name
            it[Keys.colors] = next.colorSource.name
            it[Keys.amoled] = next.amoled
            it[Keys.haptics] = next.haptics
            it[Keys.skipSilence] = next.skipSilence
            it[Keys.minDuration] = next.minDurationSec
            it[Keys.sort] = next.songSort.name
            it[Keys.sortDescending] = next.songSortDescending
            it[Keys.videoSort] = next.videoSort.name
            it[Keys.videoSortDescending] = next.videoSortDescending
            it[Keys.background] = next.background.name
            it[Keys.resumeVideos] = next.resumeVideos
            it[Keys.videoPip] = next.videoPip
            it[Keys.seekStep] = next.seekStepSec
        }
    }

    suspend fun saveEqualizer(value: EqualizerSettings) = edit {
        it[Keys.eqEnabled] = value.enabled
        it[Keys.eqBands] = value.bands.joinToString(",")
        it[Keys.eqPreset] = value.preset
        it[Keys.eqBass] = value.bass
        it[Keys.eqLoudness] = value.loudness
    }

    suspend fun snapshot(): PlaybackSnapshot = data.first().let { p ->
        PlaybackSnapshot(
            index = p[Keys.queueIndex] ?: 0,
            positionMs = p[Keys.queuePosition] ?: 0,
            shuffle = p[Keys.shuffle] ?: false,
            repeatMode = p[Keys.repeat] ?: 0,
            speed = p[Keys.speed] ?: 1f,
            pitch = p[Keys.pitch] ?: 1f,
        )
    }

    suspend fun saveSnapshot(value: PlaybackSnapshot) = edit {
        it[Keys.queueIndex] = value.index
        it[Keys.queuePosition] = value.positionMs
        it[Keys.shuffle] = value.shuffle
        it[Keys.repeat] = value.repeatMode
        it[Keys.speed] = value.speed
        it[Keys.pitch] = value.pitch
    }

    private suspend fun edit(block: (MutablePreferences) -> Unit) {
        store.edit { block(it) }
    }

    private inline fun <reified T : Enum<T>> String?.toEnum(default: T): T =
        enumValues<T>().firstOrNull { it.name == this } ?: default

    private object Keys {
        val theme = stringPreferencesKey("theme")
        val colors = stringPreferencesKey("colors")
        val amoled = booleanPreferencesKey("amoled")
        val haptics = booleanPreferencesKey("haptics")
        val skipSilence = booleanPreferencesKey("skip_silence")
        val minDuration = intPreferencesKey("min_duration")
        val sort = stringPreferencesKey("sort")
        val sortDescending = booleanPreferencesKey("sort_descending")
        val videoSort = stringPreferencesKey("video_sort")
        val videoSortDescending = booleanPreferencesKey("video_sort_descending")
        val background = stringPreferencesKey("background")
        val resumeVideos = booleanPreferencesKey("resume_videos")
        val videoPip = booleanPreferencesKey("video_pip")
        val seekStep = intPreferencesKey("seek_step")
        val eqEnabled = booleanPreferencesKey("eq_enabled")
        val eqBands = stringPreferencesKey("eq_bands")
        val eqPreset = intPreferencesKey("eq_preset")
        val eqBass = intPreferencesKey("eq_bass")
        val eqLoudness = intPreferencesKey("eq_loudness")
        val queueIndex = intPreferencesKey("queue_index")
        val queuePosition = longPreferencesKey("queue_position")
        val shuffle = booleanPreferencesKey("shuffle")
        val repeat = intPreferencesKey("repeat")
        val speed = floatPreferencesKey("speed")
        val pitch = floatPreferencesKey("pitch")
    }
}
