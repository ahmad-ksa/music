package com.ahmadksa.music.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.util.Log
import com.ahmadksa.music.R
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
import kotlin.math.ln
import kotlin.math.roundToInt

/** What the equalizer built into this device offers. */
data class EqualizerInfo(
    /** Centre frequency of each band in hertz. */
    val frequencies: List<Int>,
    val minLevel: Int,
    val maxLevel: Int,
)

/** Curves in decibels at 60 Hz, 230 Hz, 910 Hz, 3.6 kHz and 14 kHz, fitted to whatever bands a device has. */
enum class EqualizerPreset(val label: Int, private val curve: List<Float>) {
    FLAT(R.string.preset_flat, listOf(0f, 0f, 0f, 0f, 0f)),
    BASS(R.string.preset_bass, listOf(6f, 4f, 0f, 0f, 1f)),
    VOCAL(R.string.preset_vocal, listOf(-2f, 0f, 4f, 3f, 0f)),
    POP(R.string.preset_pop, listOf(-1f, 2f, 4f, 2f, -1f)),
    ROCK(R.string.preset_rock, listOf(5f, 2f, -1f, 3f, 5f)),
    ELECTRONIC(R.string.preset_electronic, listOf(5f, 3f, -1f, 2f, 5f)),
    ORIENTAL(R.string.preset_oriental, listOf(3f, 1f, 2f, 4f, 2f)),
    CLASSICAL(R.string.preset_classical, listOf(4f, 2f, -1f, 3f, 4f)),
    TREBLE(R.string.preset_treble, listOf(0f, 0f, 1f, 4f, 6f)),
    ;

    fun levels(frequencies: List<Int>, min: Int, max: Int): List<Int> = frequencies.map { hz ->
        val x = ln(hz.coerceAtLeast(1).toFloat())
        val next = ANCHORS.indexOfFirst { it >= x }
        val db = when {
            next == 0 -> curve.first()
            next < 0 -> curve.last()
            else -> {
                val t = (x - ANCHORS[next - 1]) / (ANCHORS[next] - ANCHORS[next - 1])
                curve[next - 1] + (curve[next] - curve[next - 1]) * t
            }
        }
        (db * 100).roundToInt().coerceIn(min, max)
    }

    private companion object {
        val ANCHORS = listOf(60f, 230f, 910f, 3600f, 14000f).map { ln(it) }
    }
}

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
        val device = info.value ?: return
        val levels = EqualizerPreset.entries[index].levels(device.frequencies, device.minLevel, device.maxLevel)
        update { it.copy(enabled = true, preset = index, bands = levels) }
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
        return EqualizerInfo(
            frequencies = List(bandCount) { getCenterFreq(it.toShort()) / 1000 },
            minLevel = bandLevelRange[0].toInt(),
            maxLevel = bandLevelRange[1].toInt(),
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
