package com.ahmadksa.music.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.room.Insert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "favorites")
data class FavoriteEntity(@PrimaryKey val songId: Long, val addedAt: Long)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
)

@Entity(tableName = "playlist_songs", indices = [Index("playlistId", "position")])
data class PlaylistSongEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val playlistId: Long,
    val songId: Long,
    val position: Int,
)

@Entity(tableName = "play_stats")
data class PlayStatEntity(@PrimaryKey val songId: Long, val playCount: Int, val lastPlayedAt: Long)

@Entity(tableName = "video_progress")
data class VideoProgressEntity(
    @PrimaryKey val videoId: Long,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
)

@Entity(tableName = "lyrics")
data class LyricsEntity(@PrimaryKey val songId: Long, val text: String)

@Entity(tableName = "queue")
data class QueueEntity(@PrimaryKey val position: Int, val songId: Long)

@Entity(tableName = "recent_searches")
data class RecentSearchEntity(@PrimaryKey val query: String, val searchedAt: Long)

@Dao
abstract class MusicDao {
    @Query("SELECT * FROM favorites ORDER BY addedAt DESC")
    abstract fun favorites(): Flow<List<FavoriteEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE songId = :songId)")
    abstract suspend fun isFavorite(songId: Long): Boolean

    @Upsert
    abstract suspend fun addFavorite(entity: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE songId = :songId")
    abstract suspend fun removeFavorite(songId: Long)

    @Transaction
    open suspend fun toggleFavorite(songId: Long, now: Long): Boolean {
        val wasFavorite = isFavorite(songId)
        if (wasFavorite) removeFavorite(songId) else addFavorite(FavoriteEntity(songId, now))
        return !wasFavorite
    }

    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    abstract fun playlists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlist_songs ORDER BY playlistId, position")
    abstract fun playlistSongs(): Flow<List<PlaylistSongEntity>>

    @Insert
    abstract suspend fun insertPlaylist(entity: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name WHERE id = :id")
    abstract suspend fun renamePlaylist(id: Long, name: String)

    @Query("DELETE FROM playlists WHERE id = :id")
    abstract suspend fun deletePlaylistRow(id: Long)

    @Query("DELETE FROM playlist_songs WHERE playlistId = :id")
    abstract suspend fun clearPlaylist(id: Long)

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_songs WHERE playlistId = :id")
    abstract suspend fun lastPosition(id: Long): Int

    @Query("SELECT songId FROM playlist_songs WHERE playlistId = :id ORDER BY position")
    abstract suspend fun songIdsIn(id: Long): List<Long>

    @Insert
    abstract suspend fun insertPlaylistSongs(rows: List<PlaylistSongEntity>)

    @Transaction
    open suspend fun deletePlaylist(id: Long) {
        clearPlaylist(id)
        deletePlaylistRow(id)
    }

    /** Appends songs that are not in the playlist yet and returns how many were added. */
    @Transaction
    open suspend fun addToPlaylist(id: Long, songIds: List<Long>): Int {
        val existing = songIdsIn(id).toSet()
        val fresh = songIds.distinct().filter { it !in existing }
        val start = lastPosition(id) + 1
        insertPlaylistSongs(fresh.mapIndexed { i, s -> PlaylistSongEntity(playlistId = id, songId = s, position = start + i) })
        return fresh.size
    }

    @Query("DELETE FROM playlist_songs WHERE playlistId = :id AND songId = :songId")
    abstract suspend fun removeFromPlaylist(id: Long, songId: Long)

    /** Songs that are not in [songIds], such as files on a removed card, keep their place at the end. */
    @Transaction
    open suspend fun reorderPlaylist(id: Long, songIds: List<Long>) {
        val ordered = songIds + (songIdsIn(id) - songIds.toSet())
        clearPlaylist(id)
        insertPlaylistSongs(ordered.mapIndexed { i, s -> PlaylistSongEntity(playlistId = id, songId = s, position = i) })
    }

    @Query("SELECT * FROM play_stats")
    abstract fun playStats(): Flow<List<PlayStatEntity>>

    @Query("SELECT * FROM play_stats WHERE songId = :songId")
    abstract suspend fun playStat(songId: Long): PlayStatEntity?

    @Upsert
    abstract suspend fun upsertPlayStat(entity: PlayStatEntity)

    @Transaction
    open suspend fun recordPlay(songId: Long, now: Long) {
        val current = playStat(songId)
        upsertPlayStat(PlayStatEntity(songId, (current?.playCount ?: 0) + 1, now))
    }

    @Query("DELETE FROM play_stats")
    abstract suspend fun clearPlayStats()

    @Query("SELECT * FROM video_progress ORDER BY updatedAt DESC")
    abstract fun videoProgress(): Flow<List<VideoProgressEntity>>

    @Query("SELECT * FROM video_progress WHERE videoId = :videoId")
    abstract suspend fun videoProgressFor(videoId: Long): VideoProgressEntity?

    @Upsert
    abstract suspend fun saveVideoProgress(entity: VideoProgressEntity)

    @Query("DELETE FROM video_progress WHERE videoId = :videoId")
    abstract suspend fun clearVideoProgress(videoId: Long)

    @Query("SELECT * FROM lyrics WHERE songId = :songId")
    abstract fun lyrics(songId: Long): Flow<LyricsEntity?>

    @Upsert
    abstract suspend fun saveLyrics(entity: LyricsEntity)

    @Query("DELETE FROM lyrics WHERE songId = :songId")
    abstract suspend fun deleteLyrics(songId: Long)

    @Query("DELETE FROM playlist_songs WHERE songId = :songId")
    abstract suspend fun removeFromAllPlaylists(songId: Long)

    @Query("DELETE FROM play_stats WHERE songId = :songId")
    abstract suspend fun removePlayStat(songId: Long)

    /** Clears every trace of a song whose file was deleted. */
    @Transaction
    open suspend fun forgetSong(songId: Long) {
        removeFavorite(songId)
        removeFromAllPlaylists(songId)
        removePlayStat(songId)
        deleteLyrics(songId)
    }

    @Query("SELECT songId FROM queue ORDER BY position")
    abstract suspend fun queue(): List<Long>

    @Query("DELETE FROM queue")
    abstract suspend fun clearQueue()

    @Insert
    abstract suspend fun insertQueue(rows: List<QueueEntity>)

    @Transaction
    open suspend fun saveQueue(songIds: List<Long>) {
        clearQueue()
        insertQueue(songIds.mapIndexed(::QueueEntity))
    }

    @Query("SELECT * FROM recent_searches ORDER BY searchedAt DESC LIMIT 12")
    abstract fun recentSearches(): Flow<List<RecentSearchEntity>>

    @Upsert
    abstract suspend fun saveSearch(entity: RecentSearchEntity)

    @Query("DELETE FROM recent_searches WHERE `query` = :query")
    abstract suspend fun deleteSearch(query: String)

    @Query("DELETE FROM recent_searches")
    abstract suspend fun clearSearches()
}

@Database(
    entities = [
        FavoriteEntity::class, PlaylistEntity::class, PlaylistSongEntity::class, PlayStatEntity::class,
        VideoProgressEntity::class, LyricsEntity::class, QueueEntity::class, RecentSearchEntity::class,
    ],
    version = 1,
)
abstract class MusicDatabase : RoomDatabase() {
    abstract fun dao(): MusicDao
}
