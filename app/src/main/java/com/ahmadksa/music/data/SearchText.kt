package com.ahmadksa.music.data

import java.text.Normalizer

/**
 * Folds text for search: case, Latin accents, Arabic diacritics and the letter variants people
 * type interchangeably (أ إ آ ا, ى ي, ة ه).
 */
fun String.foldForSearch(): String {
    val decomposed = Normalizer.normalize(this, Normalizer.Form.NFD)
    val out = StringBuilder(decomposed.length)
    for (c in decomposed) {
        when {
            Character.getType(c) == Character.NON_SPACING_MARK.toInt() -> Unit
            c == '\u0640' -> Unit
            c == 'ٱ' -> out.append('ا')
            c == 'ى' -> out.append('ي')
            c == 'ة' -> out.append('ه')
            else -> out.append(c.lowercaseChar())
        }
    }
    return out.toString().trim()
}

data class SearchResults(
    val songs: List<Song> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val videos: List<Video> = emptyList(),
) {
    val isEmpty get() = songs.isEmpty() && albums.isEmpty() && artists.isEmpty() && videos.isEmpty()
}

fun Library.search(query: String): SearchResults {
    val words = query.foldForSearch().split(' ').filter { it.isNotBlank() }
    if (words.isEmpty()) return SearchResults()
    fun matches(vararg fields: String): Boolean {
        val text = fields.joinToString(" ") { it.foldForSearch() }
        return words.all { it in text }
    }
    return SearchResults(
        songs = songs.filter { matches(it.title, it.artist, it.album) },
        albums = albums.filter { matches(it.title, it.artist) },
        artists = artists.filter { matches(it.name) },
        videos = videos.filter { matches(it.title) },
    )
}
