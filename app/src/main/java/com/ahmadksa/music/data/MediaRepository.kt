package com.ahmadksa.music.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.ahmadksa.music.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Reads the songs and videos stored on the device and keeps them up to date. */
class MediaRepository(
    private val context: Context,
    settings: SettingsStore,
    scope: CoroutineScope,
) {
    private val raw = MutableStateFlow<Library?>(null)
    private val _library = MutableStateFlow(Library())
    val library: StateFlow<Library> = _library.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val requests = Channel<Unit>(Channel.CONFLATED)

    init {
        scope.launch {
            for (request in requests) {
                _refreshing.value = true
                raw.value = withContext(Dispatchers.IO) { Library.from(querySongs(), queryVideos()) }
                _refreshing.value = false
                // MediaStore sends bursts of change events while a scan is running.
                delay(500)
            }
        }
        scope.launch(Dispatchers.Default) {
            combine(
                raw,
                settings.settings.map { it.minDurationSec }.distinctUntilChanged(),
            ) { library, minSeconds ->
                library?.let { source ->
                    Library.from(source.songs.filter { it.durationMs >= minSeconds * 1000L }, source.videos)
                }
            }.collect { if (it != null) _library.value = it }
        }
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = refresh()
        }
        context.contentResolver.registerContentObserver(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, observer)
        context.contentResolver.registerContentObserver(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, observer)
        refresh()
    }

    fun refresh() {
        requests.trySend(Unit)
    }

    /** Waits until the first scan finished. */
    suspend fun awaitLibrary(): Library = library.first { it.loaded }

    fun canReadAudio() = granted(
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE,
    )

    fun canReadVideo() = when {
        Build.VERSION.SDK_INT >= 34 ->
            granted(Manifest.permission.READ_MEDIA_VIDEO) ||
                granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        Build.VERSION.SDK_INT >= 33 -> granted(Manifest.permission.READ_MEDIA_VIDEO)
        else -> granted(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun querySongs(): List<Song> {
        if (!canReadAudio()) return emptyList()
        val unknownArtist = context.getString(R.string.unknown_artist)
        val unknownAlbum = context.getString(R.string.unknown_album)
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ARTIST_ID,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.RELATIVE_PATH,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.MIME_TYPE,
        )
        val selection = "${MediaStore.Audio.Media.IS_RINGTONE} = 0 AND " +
            "${MediaStore.Audio.Media.IS_NOTIFICATION} = 0 AND ${MediaStore.Audio.Media.IS_ALARM} = 0"
        return query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, projection, selection) { c ->
            val id = c.getLong(0)
            val fileName = c.text(12)
            Song(
                id = id,
                uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id),
                title = c.text(1).ifBlank { fileName.substringBeforeLast('.') },
                artist = c.text(2).known() ?: unknownArtist,
                artistId = c.getLong(3),
                album = c.text(4).known() ?: unknownAlbum,
                albumId = c.getLong(5),
                durationMs = c.getLong(6),
                // MediaStore packs the disc number in the thousands.
                track = c.getInt(7),
                year = c.getInt(8),
                dateAddedSec = c.getLong(9),
                sizeBytes = c.getLong(10),
                folder = c.text(11),
                fileName = fileName,
                mimeType = c.text(13),
            )
        }.sortedBy { it.title.lowercase() }
    }

    private fun queryVideos(): List<Video> {
        if (!canReadVideo()) return emptyList()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.RELATIVE_PATH,
            MediaStore.Video.Media.MIME_TYPE,
        )
        return query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, projection, null) { c ->
            val id = c.getLong(0)
            Video(
                id = id,
                uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id),
                title = c.text(1).substringBeforeLast('.'),
                durationMs = c.getLong(2),
                width = c.getInt(3),
                height = c.getInt(4),
                sizeBytes = c.getLong(5),
                dateAddedSec = c.getLong(6),
                folder = c.text(7),
                fileName = c.text(1),
                mimeType = c.text(8),
            )
        }.sortedByDescending { it.dateAddedSec }
    }

    private fun <T> query(uri: Uri, projection: Array<String>, selection: String?, map: (Cursor) -> T): List<T> =
        try {
            context.contentResolver.query(uri, projection, selection, null, null)?.use { cursor ->
                buildList(cursor.count) { while (cursor.moveToNext()) add(map(cursor)) }
            }.orEmpty()
        } catch (_: SecurityException) {
            // The permission was revoked between the check and the query.
            emptyList()
        }

    private fun Cursor.text(index: Int): String = getString(index).orEmpty()

    private fun String.known(): String? = takeUnless { it.isBlank() || it == MediaStore.UNKNOWN_STRING }
}
