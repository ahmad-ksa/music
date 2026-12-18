package com.ahmadksa.music.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

private object NoHaptics : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
}

/** Honours the in-app vibration switch everywhere below. */
@Composable
fun ProvideHaptics(enabled: Boolean, content: @Composable () -> Unit) {
    val system = LocalHapticFeedback.current
    CompositionLocalProvider(
        LocalHapticFeedback provides remember(enabled, system) { if (enabled) system else NoHaptics },
        content = content,
    )
}
