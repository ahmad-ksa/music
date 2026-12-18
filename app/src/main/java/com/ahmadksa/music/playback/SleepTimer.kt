package com.ahmadksa.music.playback

import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface SleepState {
    data object Off : SleepState
    data class Running(val remainingMs: Long, val totalMs: Long) : SleepState
    data object EndOfTrack : SleepState
}

/** Counts down and fades the music out over the last seconds. The service reacts to the callbacks. */
class SleepTimer(private val scope: CoroutineScope) {
    private val _state = MutableStateFlow<SleepState>(SleepState.Off)
    val state: StateFlow<SleepState> = _state.asStateFlow()

    var onVolume: (Float) -> Unit = {}
    var onFinished: () -> Unit = {}

    private var job: Job? = null

    fun start(minutes: Int) {
        cancel()
        val total = minutes * 60_000L
        val end = SystemClock.elapsedRealtime() + total
        job = scope.launch {
            while (true) {
                val remaining = end - SystemClock.elapsedRealtime()
                if (remaining <= 0) break
                _state.value = SleepState.Running(remaining, total)
                if (remaining < FADE_MS) {
                    onVolume(remaining.toFloat() / FADE_MS)
                    delay(50)
                } else {
                    delay(minOf(1000, remaining - FADE_MS + 1))
                }
            }
            finish()
        }
    }

    fun stopAtEndOfTrack() {
        cancel()
        _state.value = SleepState.EndOfTrack
    }

    fun finish() {
        onFinished()
        onVolume(1f)
        _state.value = SleepState.Off
        job = null
    }

    fun cancel() {
        job?.cancel()
        job = null
        onVolume(1f)
        _state.value = SleepState.Off
    }

    private companion object {
        const val FADE_MS = 8_000L
    }
}
