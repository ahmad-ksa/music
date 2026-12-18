package com.ahmadksa.music.data

import androidx.compose.runtime.Immutable

@Immutable
data class LyricLine(val timeMs: Long, val text: String)

@Immutable
data class Lyrics(val lines: List<LyricLine>, val synced: Boolean) {
    /** Index of the line being sung at [positionMs], or -1 before the first line. */
    fun lineAt(positionMs: Long): Int {
        if (!synced) return -1
        var low = 0
        var high = lines.lastIndex
        var found = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timeMs <= positionMs) {
                found = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return found
    }
}

object LrcParser {
    private val timeTag = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val wordTag = Regex("""<\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?>""")
    private val metaTag = Regex("""^\[([a-zA-Z#]+):(.*)]$""")

    fun parse(raw: String): Lyrics? {
        val text = raw.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')
        if (text.isBlank()) return null
        var offset = 0L
        val synced = mutableListOf<LyricLine>()
        val plain = mutableListOf<String>()
        for (rawLine in text.split('\n')) {
            val line = rawLine.trim()
            val meta = metaTag.matchEntire(line)
            if (meta != null) {
                if (meta.groupValues[1].equals("offset", ignoreCase = true)) {
                    offset = meta.groupValues[2].trim().toLongOrNull() ?: 0L
                }
                continue
            }
            val tags = mutableListOf<MatchResult>()
            var cursor = 0
            while (true) {
                val match = timeTag.matchAt(line, cursor) ?: break
                tags += match
                cursor = match.range.last + 1
            }
            val content = line.substring(cursor).replace(wordTag, "").trim()
            if (tags.isEmpty()) {
                plain += content
            } else {
                tags.forEach { synced += LyricLine(it.toMillis(), content) }
            }
        }
        if (synced.isNotEmpty()) {
            return Lyrics(
                synced.map { it.copy(timeMs = (it.timeMs - offset).coerceAtLeast(0)) }
                    .sortedBy { it.timeMs },
                synced = true,
            )
        }
        val lines = plain.dropWhile { it.isBlank() }.dropLastWhile { it.isBlank() }
        if (lines.isEmpty()) return null
        return Lyrics(lines.map { LyricLine(0, it) }, synced = false)
    }

    private fun MatchResult.toMillis(): Long {
        val (min, sec, frac) = destructured
        val fraction = if (frac.isEmpty()) 0L else frac.padEnd(3, '0').take(3).toLong()
        return min.toLong() * 60_000 + sec.toLong() * 1000 + fraction
    }
}
