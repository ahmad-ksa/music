package com.ahmadksa.music.data

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@Immutable
data class Playlist(val id: Long, val name: String, val songs: List<Song>)

@Immutable
data class VideoInProgress(val video: Video, val positionMs: Long, val durationMs: Long) {
    val fraction: Float get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

/** Everything the user adds on top of the files: favourites, playlists, history and lyrics. */
class UserLibrary(
    private val dao: MusicDao,
    media: MediaRepository,
    scope: CoroutineScope,
) {
    val favoriteIds: StateFlow<Set<Long>> = dao.favorites()
        .map { list -> list.mapTo(LinkedHashSet()) { it.songId } as Set<Long> }
        .stateIn(scope, SharingStarted.Eagerly, emptySet())

    val favorites: StateFlow<List<Song>> = combine(favoriteIds, media.library) { ids, library ->
        ids.mapNotNull { library.songsById[it] }
    }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.Eagerly, emptyList())

    val playlists: StateFlow<List<Playlist>> =
        combine(dao.playlists(), dao.playlistSongs(), media.library) { playlists, rows, library ->
            val byPlaylist = rows.groupBy { it.playlistId }
            playlists.map { entity ->
                Playlist(
                    id = entity.id,
                    name = entity.name,
                    songs = byPlaylist[entity.id].orEmpty().mapNotNull { library.songsById[it.songId] },
                )
            }
        }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.Eagerly, emptyList())

    val recentlyPlayed: StateFlow<List<Song>> = combine(dao.playStats(), media.library) { stats, library ->
        stats.sortedByDescending { it.lastPlayedAt }.mapNotNull { library.songsById[it.songId] }.take(100)
    }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.Eagerly, emptyList())

    val mostPlayed: StateFlow<List<Song>> = combine(dao.playStats(), media.library) { stats, library ->
        stats.sortedWith(compareByDescending<PlayStatEntity> { it.playCount }.thenByDescending { it.lastPlayedAt })
            .mapNotNull { library.songsById[it.songId] }.take(100)
    }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.Eagerly, emptyList())

    val videosInProgress: StateFlow<List<VideoInProgress>> =
        combine(dao.videoProgress(), media.library) { rows, library ->
            val videos = library.videos.associateBy { it.id }
            rows.mapNotNull { row -> videos[row.videoId]?.let { VideoInProgress(it, row.positionMs, row.durationMs) } }
        }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.Eagerly, emptyList())

    val recentSearches: Flow<List<String>> = dao.recentSearches().map { list -> list.map { it.query } }

    suspend fun toggleFavorite(songId: Long) = dao.toggleFavorite(songId, now())
    suspend fun createPlaylist(name: String, songIds: List<Long> = emptyList()): Long {
        val id = dao.insertPlaylist(PlaylistEntity(name = name.trim(), createdAt = now()))
        if (songIds.isNotEmpty()) dao.addToPlaylist(id, songIds)
        return id
    }

    suspend fun renamePlaylist(id: Long, name: String) = dao.renamePlaylist(id, name.trim())
    suspend fun deletePlaylist(id: Long) = dao.deletePlaylist(id)
    suspend fun addToPlaylist(id: Long, songIds: List<Long>) = dao.addToPlaylist(id, songIds)
    suspend fun removeFromPlaylist(id: Long, songId: Long) = dao.removeFromPlaylist(id, songId)
    suspend fun reorderPlaylist(id: Long, songIds: List<Long>) = dao.reorderPlaylist(id, songIds)

    suspend fun recordPlay(songId: Long) = dao.recordPlay(songId, now())
    suspend fun clearHistory() = dao.clearPlayStats()

    suspend fun videoPosition(videoId: Long): Long = dao.videoProgressFor(videoId)?.positionMs ?: 0
    suspend fun saveVideoPosition(videoId: Long, positionMs: Long, durationMs: Long) {
        // A video that barely started or is nearly over is not "in progress".
        if (durationMs <= 0 || positionMs < 5_000 || positionMs > durationMs * 95 / 100) {
            dao.clearVideoProgress(videoId)
        } else {
            dao.saveVideoProgress(VideoProgressEntity(videoId, positionMs, durationMs, now()))
        }
    }

    suspend fun forgetSong(songId: Long) = dao.forgetSong(songId)
    suspend fun forgetVideo(videoId: Long) = dao.clearVideoProgress(videoId)

    fun savedLyrics(songId: Long): Flow<String?> = dao.lyrics(songId).map { it?.text }
    suspend fun saveLyrics(songId: Long, text: String) = dao.saveLyrics(LyricsEntity(songId, text))
    suspend fun deleteLyrics(songId: Long) = dao.deleteLyrics(songId)

    suspend fun saveQueue(songIds: List<Long>) = dao.saveQueue(songIds)
    suspend fun savedQueue(): List<Long> = dao.queue()

    suspend fun saveSearch(query: String) {
        if (query.isNotBlank()) dao.saveSearch(RecentSearchEntity(query.trim(), now()))
    }

    suspend fun deleteSearch(query: String) = dao.deleteSearch(query)
    suspend fun clearSearches() = dao.clearSearches()

    private fun now() = System.currentTimeMillis()
}
