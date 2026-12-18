package com.ahmadksa.music.playback

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.ahmadksa.music.data.Song

private const val SONG_PREFIX = "song:"

/** Cover art exposed by MediaStore for one audio file. Other apps such as the system UI can read it. */
val Song.artworkUri: Uri get() = uri.buildUpon().appendPath("albumart").build()

fun songMediaId(id: Long) = "$SONG_PREFIX$id"

/** The MediaStore id of the song behind this item, or null for a file opened from another app. */
val MediaItem.songId: Long?
    get() = mediaId.takeIf { it.startsWith(SONG_PREFIX) }?.removePrefix(SONG_PREFIX)?.toLongOrNull()

fun Song.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(songMediaId(id))
    .setUri(uri)
    .setMimeType(mimeType.takeIf { it.startsWith("audio/") })
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setDurationMs(durationMs)
            .setArtworkUri(artworkUri)
            .setIsPlayable(true)
            .setIsBrowsable(false)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .build(),
    )
    .build()
