package com.ahmadksa.music.data

import android.net.Uri
import androidx.compose.runtime.Immutable

@Immutable
data class Song(
    val id: Long,
    val uri: Uri,
    val title: String,
    val artist: String,
    val artistId: Long,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val track: Int,
    val year: Int,
    val dateAddedSec: Long,
    val sizeBytes: Long,
    val folder: String,
    val fileName: String,
    val mimeType: String,
)

@Immutable
data class Album(
    val id: Long,
    val title: String,
    val artist: String,
    val year: Int,
    val songs: List<Song>,
)

@Immutable
data class Artist(
    val id: Long,
    val name: String,
    val songs: List<Song>,
    val albumCount: Int,
)

@Immutable
data class Folder(
    val path: String,
    val songs: List<Song>,
) {
    val name: String get() = path.trimEnd('/').substringAfterLast('/').ifEmpty { "/" }
}

@Immutable
data class Video(
    val id: Long,
    val uri: Uri,
    val title: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val dateAddedSec: Long,
    val folder: String,
    val fileName: String,
    val mimeType: String,
)

@Immutable
data class Library(
    val songs: List<Song> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val folders: List<Folder> = emptyList(),
    val videos: List<Video> = emptyList(),
    val loaded: Boolean = false,
) {
    val songsById: Map<Long, Song> by lazy { songs.associateBy { it.id } }

    companion object {
        /** Groups a flat song list into albums, artists and folders. */
        fun from(songs: List<Song>, videos: List<Video>): Library = Library(
            songs = songs,
            albums = songs.groupBy { it.albumId }.map { (id, list) ->
                val sorted = list.sortedWith(compareBy({ it.track }, { it.title.lowercase() }))
                val artistNames = list.map { it.artist }.distinct()
                Album(
                    id = id,
                    title = list.first().album,
                    artist = artistNames.singleOrNull()
                        ?: list.groupingBy { it.artist }.eachCount().maxBy { it.value }.key,
                    year = list.maxOf { it.year },
                    songs = sorted,
                )
            }.sortedBy { it.title.lowercase() },
            artists = songs.groupBy { it.artistId }.map { (id, list) ->
                Artist(
                    id = id,
                    name = list.first().artist,
                    songs = list.sortedWith(compareBy({ it.album.lowercase() }, { it.track })),
                    albumCount = list.distinctBy { it.albumId }.size,
                )
            }.sortedBy { it.name.lowercase() },
            folders = songs.groupBy { it.folder }
                .map { (path, list) -> Folder(path, list) }
                .sortedBy { it.name.lowercase() },
            videos = videos,
            loaded = true,
        )
    }
}

enum class SongSort { TITLE, ARTIST, ALBUM, DATE_ADDED, DURATION, SIZE }

fun List<Song>.sortedBy(sort: SongSort, descending: Boolean): List<Song> {
    val comparator: Comparator<Song> = when (sort) {
        SongSort.TITLE -> compareBy { it.title.lowercase() }
        SongSort.ARTIST -> compareBy({ it.artist.lowercase() }, { it.title.lowercase() })
        SongSort.ALBUM -> compareBy({ it.album.lowercase() }, { it.track })
        SongSort.DATE_ADDED -> compareBy { it.dateAddedSec }
        SongSort.DURATION -> compareBy { it.durationMs }
        SongSort.SIZE -> compareBy { it.sizeBytes }
    }
    return sortedWith(if (descending) comparator.reversed() else comparator)
}

enum class VideoSort { DATE_ADDED, TITLE, DURATION, SIZE }

fun List<Video>.sortedBy(sort: VideoSort, descending: Boolean): List<Video> {
    val comparator: Comparator<Video> = when (sort) {
        VideoSort.DATE_ADDED -> compareBy { it.dateAddedSec }
        VideoSort.TITLE -> compareBy { it.title.lowercase() }
        VideoSort.DURATION -> compareBy { it.durationMs }
        VideoSort.SIZE -> compareBy { it.sizeBytes }
    }
    return sortedWith(if (descending) comparator.reversed() else comparator)
}
