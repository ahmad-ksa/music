package com.ahmadksa.music.playback

import com.ahmadksa.music.data.BackgroundPlayback
import android.app.PendingIntent
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.util.Size
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaConstants
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.ahmadksa.music.AppContainer
import com.ahmadksa.music.MainActivity
import com.ahmadksa.music.R
import com.ahmadksa.music.container
import com.ahmadksa.music.data.Library
import com.ahmadksa.music.data.PlaybackSnapshot
import com.ahmadksa.music.data.Song
import com.ahmadksa.music.data.search
import com.ahmadksa.music.widget.updateWidgets
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch
import kotlin.random.Random

@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var app: AppContainer
    private lateinit var player: ExoPlayer
    private lateinit var session: MediaLibrarySession
    private var saveQueueJob: Job? = null
    private var countPlayJob: Job? = null
    private var shuffleWhenLoaded = false
    private var background = BackgroundPlayback.UNTIL_CLOSED

    override fun onCreate() {
        super.onCreate()
        app = container
        // Lets go of the notification as soon as playback pauses, so it can be swiped away.
        setForegroundServiceTimeoutMs(0)
        player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus= */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()

        // A fixed session id keeps the equalizer attached across tracks.
        val audioSessionId = getSystemService(AudioManager::class.java).generateAudioSessionId()
        player.audioSessionId = audioSessionId
        app.equalizer.attach(audioSessionId)
        player.addListener(PlayerListener())

        session = MediaLibrarySession.Builder(this, player, LibraryCallback())
            .setSessionActivity(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java)
                        .setAction(MainActivity.ACTION_OPEN_PLAYER)
                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .setBitmapLoader(CacheBitmapLoader(ThumbnailBitmapLoader()))
            .setMediaButtonPreferences(buttons(false))
            .build()

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply {
                setSmallIcon(R.drawable.ic_notification)
            },
        )

        app.player.stopService = ::shutDown
        app.sleepTimer.onVolume = { player.volume = it }
        app.sleepTimer.onFinished = { player.pause() }

        scope.launch {
            app.settings.settings.map { it.skipSilence }.distinctUntilChanged()
                .collect { player.skipSilenceEnabled = it }
        }
        scope.launch { app.settings.settings.collect { background = it.background } }
        scope.launch { app.user.favoriteIds.collect { refreshButtons() } }
        scope.launch {
            app.sleepTimer.state.collect { player.pauseAtEndOfMediaItems = it == SleepState.EndOfTrack }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        saveState()
        if (background != BackgroundPlayback.ALWAYS || !player.playWhenReady || player.mediaItemCount == 0) {
            shutDown(keepQueue = true)
        }
    }

    /**
     * Ends playback for real. The player is emptied here, inside the service: a paused player that still
     * holds songs makes Media3 keep the notification and the foreground service alive for minutes.
     */
    private fun shutDown(keepQueue: Boolean) {
        saveQueueJob?.cancel()
        val ids = if (keepQueue) List(player.mediaItemCount) { player.getMediaItemAt(it).songId } else emptyList()
        saveState()
        if (!keepQueue || (ids.isNotEmpty() && ids.all { it != null })) {
            app.scope.launch { app.user.saveQueue(ids.filterNotNull()) }
        }
        player.stop()
        player.clearMediaItems()
        pauseAllPlayersAndStopSelf()
    }

    override fun onDestroy() {
        app.player.stopService = null
        app.sleepTimer.cancel()
        app.sleepTimer.onVolume = {}
        app.sleepTimer.onFinished = {}
        app.equalizer.release()
        saveState()
        session.release()
        player.release()
        scope.cancel()
        super.onDestroy()
    }

    private fun refreshButtons() {
        val id = player.currentMediaItem?.songId
        session.setMediaButtonPreferences(buttons(id != null && id in app.user.favoriteIds.value))
    }

    private fun buttons(favorite: Boolean): ImmutableList<CommandButton> = ImmutableList.of(
        CommandButton.Builder(if (favorite) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED)
            .setDisplayName(getString(if (favorite) R.string.remove_favorite else R.string.add_favorite))
            .setSessionCommand(FAVORITE_COMMAND)
            .build(),
        CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setCustomIconResId(R.drawable.ic_close)
            .setDisplayName(getString(R.string.close_player))
            .setSessionCommand(CLOSE_COMMAND)
            .build(),
    )

    /**
     * Puts the current song first in the shuffled order. ExoPlayer leaves it at a random place, and the
     * songs before it would never be played.
     */
    private fun shuffleFromCurrent() {
        val count = player.mediaItemCount
        val current = player.currentMediaItemIndex
        if (count < 2 || current !in 0 until count) return
        val order = intArrayOf(current) + (0 until count).filter { it != current }.shuffled()
        player.setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(order, Random.nextLong()))
    }

    /** Stores the position now; the queue itself is written by [scheduleQueueSave]. */
    private fun saveState() {
        if (player.mediaItemCount == 0) return
        val snapshot = PlaybackSnapshot(
            index = player.currentMediaItemIndex,
            positionMs = player.currentPosition,
            shuffle = player.shuffleModeEnabled,
            repeatMode = player.repeatMode,
            speed = player.playbackParameters.speed,
            pitch = player.playbackParameters.pitch,
        )
        // Outlives this service on purpose, so the write is not cancelled in onDestroy.
        app.scope.launch { app.settings.saveSnapshot(snapshot) }
    }

    private fun scheduleQueueSave() {
        saveQueueJob?.cancel()
        saveQueueJob = scope.launch {
            delay(500)
            val ids = List(player.mediaItemCount) { player.getMediaItemAt(it).songId }
            // Files opened from other apps have no stable id, so such queues are not restored.
            if (ids.isEmpty() || ids.any { it == null }) return@launch
            app.user.saveQueue(ids.filterNotNull())
            saveState()
        }
    }

    private suspend fun restoredQueue(): MediaSession.MediaItemsWithStartPosition? {
        val library = app.media.awaitLibrary()
        val saved = app.user.savedQueue()
        val snapshot = app.settings.snapshot()
        val current = saved.getOrNull(snapshot.index)
        val songs = saved.mapNotNull { library.songsById[it] }
        if (songs.isEmpty()) return null
        player.shuffleModeEnabled = false
        shuffleWhenLoaded = snapshot.shuffle
        player.repeatMode = snapshot.repeatMode
        player.playbackParameters = PlaybackParameters(snapshot.speed, snapshot.pitch)
        val index = songs.indexOfFirst { it.id == current }
        return MediaSession.MediaItemsWithStartPosition(
            songs.map { it.toMediaItem() },
            index.coerceAtLeast(0),
            if (index >= 0) snapshot.positionMs else 0L,
        )
    }

    private inner class PlayerListener : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            refreshButtons()
            updateWidgets(this@PlaybackService)
            saveState()
            countPlay(mediaItem)
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) app.sleepTimer.finish()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            updateWidgets(this@PlaybackService)
            if (!isPlaying) saveState()
            if (isPlaying && countPlayJob == null) countPlay(player.currentMediaItem)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED && app.sleepTimer.state.value == SleepState.EndOfTrack) {
                app.sleepTimer.finish()
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            if (shuffleModeEnabled) shuffleFromCurrent()
            refreshButtons()
            saveState()
        }

        override fun onRepeatModeChanged(repeatMode: Int) = saveState()

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) = saveState()

        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            if (reason != Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) return
            scheduleQueueSave()
            if (shuffleWhenLoaded && !timeline.isEmpty) {
                shuffleWhenLoaded = false
                scope.launch { player.shuffleModeEnabled = true }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            // One broken or deleted file must not stop the whole queue.
            if (player.hasNextMediaItem()) {
                player.seekToNextMediaItem()
                player.prepare()
            }
        }
    }

    /** A song counts as played after 20 seconds of listening, so skipping does not affect the statistics. */
    private fun countPlay(item: MediaItem?) {
        countPlayJob?.cancel()
        val id = item?.songId ?: run { countPlayJob = null; return }
        countPlayJob = scope.launch {
            var listened = 0
            val needed = minOf(20, (player.duration.takeIf { it > 0 } ?: 40_000L).toInt() / 2000)
            while (listened < needed) {
                delay(1000)
                if (player.isPlaying) listened++
            }
            app.user.recordPlay(id)
        }
    }

    private inner class ThumbnailBitmapLoader : BitmapLoader {
        private val fallback = DataSourceBitmapLoader.Builder(this@PlaybackService).build()

        override fun supportsMimeType(mimeType: String) = fallback.supportsMimeType(mimeType)
        override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = fallback.decodeBitmap(data)
        override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
            if (uri.lastPathSegment != "albumart") return fallback.loadBitmap(uri)
            val audioUri = uri.toString().removeSuffix("/albumart").toUri()
            return scope.future(Dispatchers.IO) {
                contentResolver.loadThumbnail(audioUri, Size(512, 512), null)
            }
        }
    }

    private inner class LibraryCallback : MediaLibrarySession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult = MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
            .setAvailableSessionCommands(
                MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
                    .add(FAVORITE_COMMAND)
                    .add(SHUFFLE_COMMAND)
                    .add(CLOSE_COMMAND)
                    .build(),
            )
            .build()

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                FAVORITE_COMMAND.customAction ->
                    player.currentMediaItem?.songId?.let { id -> scope.launch { app.user.toggleFavorite(id) } }
                // Posted, so the reply still reaches the system before the session ends.
                CLOSE_COMMAND.customAction -> scope.launch { delay(50); app.player.dismiss() }
                SHUFFLE_COMMAND.customAction -> player.shuffleModeEnabled = !player.shuffleModeEnabled
                else -> return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            isForPlayback: Boolean,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
            restoredQueue() ?: throw UnsupportedOperationException("No saved queue")
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
        ): ListenableFuture<List<MediaItem>> = scope.future { resolve(mediaItems) }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
            val single = mediaItems.singleOrNull()
            val parent = single?.mediaId?.substringAfter(IN_PARENT, "").orEmpty()
            if (parent.isNotEmpty()) {
                // A song tapped in a car list plays the whole list, starting from that song.
                val songs = songsOf(parent, app.media.awaitLibrary())
                val id = single!!.mediaId.substringBefore(IN_PARENT)
                MediaSession.MediaItemsWithStartPosition(
                    songs.map { it.toMediaItem() },
                    songs.indexOfFirst { songMediaId(it.id) == id }.coerceAtLeast(0),
                    startPositionMs,
                )
            } else {
                MediaSession.MediaItemsWithStartPosition(resolve(mediaItems), startIndex, startPositionMs)
            }
        }

        private suspend fun resolve(items: List<MediaItem>): List<MediaItem> {
            // Items sent by our own UI already carry their file, so the library is not needed.
            if (items.all { it.localConfiguration != null }) return items
            val library = app.media.awaitLibrary()
            return items.flatMap { item ->
                val voiceQuery = item.requestMetadata.searchQuery
                when {
                    item.localConfiguration != null -> listOf(item)
                    voiceQuery != null -> {
                        val found = if (voiceQuery.isBlank()) library.songs.shuffled() else library.searchSongs(voiceQuery)
                        found.map { it.toMediaItem() }
                    }
                    else -> {
                        val id = item.mediaId.substringBefore(IN_PARENT).removePrefix("song:").toLongOrNull()
                        listOfNotNull(library.songsById[id]?.toMediaItem())
                    }
                }
            }
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            if (params?.isRecent == true) {
                // The system asks this to keep a "resume" card after the app is closed. People who want
                // closing to mean closed do not get one.
                return scope.future {
                    if (app.settings.settings.first().background == BackgroundPlayback.ALWAYS) {
                        LibraryResult.ofItem(folder(LAST_PLAYED, getString(R.string.app_name)), params)
                    } else {
                        LibraryResult.ofError(SessionError.ERROR_NOT_SUPPORTED)
                    }
                }
            }
            val extras = Bundle().apply {
                putInt(
                    MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE,
                    MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM,
                )
            }
            return Futures.immediateFuture(
                LibraryResult.ofItem(
                    folder(ROOT, getString(R.string.app_name)),
                    LibraryParams.Builder().setExtras(extras).build(),
                ),
            )
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> = scope.future {
            val id = mediaId.substringBefore(IN_PARENT).removePrefix("song:").toLongOrNull()
            val song = app.media.awaitLibrary().songsById[id]
            when {
                song != null -> LibraryResult.ofItem(song.toMediaItem(), null)
                mediaId == ROOT || ':' in mediaId || mediaId in TOP_LEVEL ->
                    LibraryResult.ofItem(folder(mediaId, mediaId), null)
                else -> LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
            }
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
            val library = app.media.awaitLibrary()
            val children = when (parentId) {
                LAST_PLAYED -> listOfNotNull(
                    library.songsById[app.user.savedQueue().getOrNull(app.settings.snapshot().index)]?.toMediaItem(),
                )
                ROOT -> listOf(
                    folder(RECENT, getString(R.string.recently_played)),
                    folder(PLAYLISTS, getString(R.string.playlists)),
                    folder(ALBUMS, getString(R.string.albums)),
                    folder(ARTISTS, getString(R.string.artists)),
                )
                PLAYLISTS -> listOf(folder(FAVORITES, getString(R.string.favorites))) +
                    app.user.playlists.value.map { folder("playlist:${it.id}", it.name, it.songs.firstOrNull()) }
                ALBUMS -> library.albums.map { folder("album:${it.id}", it.title, it.songs.first()) }
                ARTISTS -> library.artists.map { folder("artist:${it.id}", it.name, it.songs.first()) }
                else -> songsOf(parentId, library).map { song ->
                    song.toMediaItem().buildUpon().setMediaId(songMediaId(song.id) + IN_PARENT + parentId).build()
                }
            }
            LibraryResult.ofItemList(
                children.drop(page * pageSize).take(pageSize).let { ImmutableList.copyOf(it) },
                params,
            )
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> {
            scope.launch {
                session.notifySearchResultChanged(
                    browser, query, app.media.awaitLibrary().searchSongs(query).size, params,
                )
            }
            return Futures.immediateFuture(LibraryResult.ofVoid())
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
            val found = app.media.awaitLibrary().searchSongs(query)
            LibraryResult.ofItemList(
                ImmutableList.copyOf(found.drop(page * pageSize).take(pageSize).map { it.toMediaItem() }),
                params,
            )
        }

        private fun Library.searchSongs(query: String): List<Song> = search(query).songs

        private fun songsOf(parentId: String, library: Library): List<Song> {
            val id = parentId.substringAfter(':').toLongOrNull()
            return when {
                parentId == RECENT -> app.user.recentlyPlayed.value.ifEmpty { library.songs.sortedByDescending { it.dateAddedSec } }
                parentId == FAVORITES -> app.user.favorites.value
                parentId.startsWith("playlist:") -> app.user.playlists.value.find { it.id == id }?.songs
                parentId.startsWith("album:") -> library.albums.find { it.id == id }?.songs
                parentId.startsWith("artist:") -> library.artists.find { it.id == id }?.songs
                else -> null
            }.orEmpty()
        }

        private fun folder(id: String, title: String, cover: Song? = null): MediaItem = MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtworkUri(cover?.artworkUri)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                    .build(),
            )
            .build()
    }

    companion object {
        private val FAVORITE_COMMAND = SessionCommand("com.ahmadksa.music.FAVORITE", Bundle.EMPTY)
        private val SHUFFLE_COMMAND = SessionCommand("com.ahmadksa.music.SHUFFLE", Bundle.EMPTY)
        private val CLOSE_COMMAND = SessionCommand("com.ahmadksa.music.CLOSE", Bundle.EMPTY)
        private const val ROOT = "root"
        private const val LAST_PLAYED = "last_played"
        private const val RECENT = "recent"
        private const val PLAYLISTS = "playlists"
        private const val FAVORITES = "favorites"
        private const val ALBUMS = "albums"
        private const val ARTISTS = "artists"
        private val TOP_LEVEL = setOf(RECENT, PLAYLISTS, FAVORITES, ALBUMS, ARTISTS)
        private const val IN_PARENT = "@in@"
    }
}
