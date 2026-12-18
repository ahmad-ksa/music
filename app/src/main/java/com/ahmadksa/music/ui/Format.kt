package com.ahmadksa.music.ui

import java.util.Locale

/** Formats with Latin digits in every language, as clocks and players do in both. */
fun formatDuration(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val hours = total / 3600
    val minutes = total % 3600 / 60
    val seconds = total % 60
    return if (hours > 0) String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    else String.format(Locale.US, "%d:%02d", minutes, seconds)
}

fun formatSpeed(value: Float): String =
    String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')

fun formatMultiplier(value: Float): String = "${formatSpeed(value)}×".leftToRight()

/**
 * Keeps a name in its own reading direction inside a line of the other language, so that "Hello!" does
 * not become "!Hello" in Arabic and an Arabic artist does not swap places with the length in English.
 */
fun String.isolated(): String = "\u2068$this\u2069"

/** For paths, sizes and multipliers such as 1.5×, which always read left to right. */
fun String.leftToRight(): String = "\u2066$this\u2069"

fun joinDetails(parts: List<String>): String = parts.joinToString(" · ") { it.isolated() }

fun formatSize(bytes: Long): String {
    val units = listOf("B", "KB", "MB", "GB")
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1000 && unit < units.lastIndex) {
        value /= 1000
        unit++
    }
    val number = if (unit == 0 || value >= 100) String.format(Locale.US, "%.0f", value) else String.format(Locale.US, "%.1f", value)
    return "$number ${units[unit]}".leftToRight()
}

/** True when the text starts in a right-to-left script. */
fun String.isRightToLeft(): Boolean {
    for (c in this) {
        when (Character.getDirectionality(c)) {
            Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> return true
            Character.DIRECTIONALITY_LEFT_TO_RIGHT -> return false
        }
    }
    return false
}
