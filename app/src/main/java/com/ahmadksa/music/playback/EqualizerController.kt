package com.ahmadksa.music.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.util.Log
import com.ahmadksa.music.data.EqualizerSettings
import com.ahmadksa.music.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** What the equalizer built into this device offers. */
data class EqualizerInfo(
    /** Centre frequency of each band in hertz. */
    val frequencies: List<Int>,
    val minLevel: Int,
    val maxLevel: Int,
    val presets: List<EqualizerPreset>,
)

data class EqualizerPreset(val name: String, val levels: List<Int>)

class EqualizerController(private val store: SettingsStore, private val scope: CoroutineScope) {
    private val _settings = MutableStateFlow(EqualizerSettings())
    val settings: StateFlow<EqualizerSettings> = _settings.asStateFlow()

    private val _info = MutableStateFlow<EqualizerInfo?>(null)
    /** Null until the player exists, or when the device has no equalizer. */
    val info: StateFlow<EqualizerInfo?> = _info.asStateFlow()

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var loudness: LoudnessEnhancer? = null

    init {
        scope.launch {
            _settings.value = store.equalizer.first()
            apply()
            @OptIn(FlowPreview::class)
            _settings.drop(1).debounce(400).collect { store.saveEqualizer(it) }
        }
    }

    fun attach(audioSessionId: Int) {
        release()
        equalizer = effect("equalizer") { Equalizer(0, audioSessionId) }
        bassBoost = effect("bass boost") { BassBoost(0, audioSessionId) }
        loudness = effect("loudness") { LoudnessEnhancer(audioSessionId) }
        equalizer?.let { eq -> _info.value = effect("equalizer info") { eq.readInfo() } }
        apply()
    }

    fun release() {
        listOfNotNull(equalizer, bassBoost, loudness).forEach { it.release() }
        equalizer = null
        bassBoost = null
        loudness = null
    }

    fun update(transform: (EqualizerSettings) -> EqualizerSettings) {
        _settings.value = transform(_settings.value)
        apply()
    }

    fun selectPreset(index: Int) {
        val preset = info.value?.presets?.getOrNull(index) ?: return
        update { it.copy(enabled = true, preset = index, bands = preset.levels) }
    }

    fun setBand(band: Int, level: Int) {
        val info = info.value ?: return
        update { current ->
            val bands = List(info.frequencies.size) { current.bands.getOrElse(it) { 0 } }.toMutableList()
            bands[band] = level.coerceIn(info.minLevel, info.maxLevel)
            current.copy(bands = bands, preset = -1)
        }
    }

    fun reset() = update { EqualizerSettings(enabled = it.enabled) }

    private fun apply() {
        val value = _settings.value
        equalizer?.let { eq ->
            effect("apply equalizer") {
                repeat(eq.numberOfBands.toInt()) { band ->
                    eq.setBandLevel(band.toShort(), value.bands.getOrElse(band) { 0 }.toShort())
                }
                eq.enabled = value.enabled
            }
        }
        bassBoost?.let { effect("apply bass") { if (it.strengthSupported) it.setStrength(value.bass.toShort()); it.enabled = value.enabled && value.bass > 0 } }
        loudness?.let { effect("apply loudness") { it.setTargetGain(value.loudness); it.enabled = value.enabled && value.loudness > 0 } }
    }

    private fun Equalizer.readInfo(): EqualizerInfo {
        val bandCount = numberOfBands.toInt()
        val presets = List(numberOfPresets.toInt()) { index ->
            usePreset(index.toShort())
            EqualizerPreset(
                name = getPresetName(index.toShort()),
                levels = List(bandCount) { getBandLevel(it.toShort()).toInt() },
            )
        }
        return EqualizerInfo(
            frequencies = List(bandCount) { getCenterFreq(it.toShort()) / 1000 },
            minLevel = bandLevelRange[0].toInt(),
            maxLevel = bandLevelRange[1].toInt(),
            presets = presets,
        )
    }

    /** Audio effects are optional on Android and throw when the device lacks or loses them. */
    private fun <T> effect(name: String, block: () -> T): T? = try {
        block()
    } catch (e: RuntimeException) {
        Log.w("Equalizer", "$name is unavailable", e)
        null
    }
}
