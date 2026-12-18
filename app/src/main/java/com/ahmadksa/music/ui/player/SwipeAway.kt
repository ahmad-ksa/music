package com.ahmadksa.music.ui.player

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Sideways position of the closed player. Finger movement writes it directly and every release ends in
 * exactly one animation, either off the screen or back to the middle, so it can never rest in between.
 */
@Stable
class SwipeAway(private val scope: CoroutineScope, private val back: AnimationSpec<Float>) {
    var offset by mutableFloatStateOf(0f)
        private set
    private var job: Job? = null
    private var leaving = false

    fun grab() {
        if (!leaving) job?.cancel()
    }

    fun drag(delta: Float) {
        if (!leaving) offset += delta
    }

    /** @param fling speed in pixels per second that counts as throwing it away. */
    fun release(velocity: Float, width: Float, fling: Float, onGone: () -> Unit) {
        if (leaving) return
        job?.cancel()
        val thrown = abs(velocity) > fling && velocity * offset > 0
        if (abs(offset) > width * 0.2f || thrown) {
            leaving = true
            job = scope.launch {
                animate(offset, if (offset > 0) width else -width, animationSpec = tween(160)) { value, _ -> offset = value }
                onGone()
            }
        } else {
            job = scope.launch { animate(offset, 0f, velocity, back) { value, _ -> offset = value } }
        }
    }
}
