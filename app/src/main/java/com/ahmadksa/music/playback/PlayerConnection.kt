package com.ahmadksa.music.playback

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.ahmadksa.music.AppContainer
import com.ahmadksa.music.data.Song
import com.ahmadksa.music.widget.WidgetAction
import com.ahmadksa.music.widget.updateWidgets
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import kotlin.random.Random

/** One row of the queue. [key] stays the same while the row is moved around. */
@Immutable
data class QueueItem(val key: String, val index: Int, val songId: Long?, val title: String, val artist: String)

@Immutable
data class NowPlaying(
    val songId: Long?,
    val title: String,
    val artist: String,
    val album: String,
    val artwork: Uri?,
)

@Immutable
data class PlayerState(
    val nowPlaying: NowPlaying? = null,
    val isPlaying: Boolean = false,
    val durationMs: Long = 0,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val speed: Float = 1f,
    val pitch: Float = 1f,
    val index: Int = 0,
    val queue: List<QueueItem> = emptyList(),
)

/** The UI's handle on the playback service. All calls must come from the main thread. */
class PlayerConnection(private val context: Context, private val app: AppContainer) {
    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    private var controller: MediaController? = null
    private var connecting: CompletableDeferred<MediaController>? = null
    private var lastWidget: Pair<Long?, Boolean>? = null

    val positionMs: Long get() = controller?.currentPosition?.coerceAtLeast(0) ?: 0

    /** Connects when the app opens and brings back the last queue, paused. */
    fun connect() {
        app.scope.launch {
            val player = awaitController() ?: return@launch
            if (player.mediaItemCount == 0) restoreQueue(player)
        }
    }

    fun disconnect() {
        // Keep the controller while music plays: the widget and the next launch reuse it.
        val current = controller ?: return
        if (current.isPlaying) return
        controller = null
        current.release()
    }

    /** Stops the music, removes the notification and ends the service. The queue is kept for next time. */
    fun shutDown() {
        controller?.let {
            it.pause()
            it.release()
        }
        controller = null
        context.stopService(Intent(context, PlaybackService::class.java))
        _state.value = PlayerState()
        updateWidgets(context)
    }

    /** Closes the player for good: nothing comes back until the user picks a song again. */
    fun dismiss() {
        // Emptied through the player first, so the service does not store the old position on its way out.
        controller?.clearMediaItems()
        app.scope.launch { app.user.saveQueue(emptyList()) }
        shutDown()
    }

    fun pause() {
        controller?.pause()
    }

    private suspend fun awaitController(): MediaController? {
        controller?.takeIf { it.isConnected }?.let { return it }
        connecting?.let { return runCatching { it.await() }.getOrNull() }
        val pending = CompletableDeferred<MediaController>()
        connecting = pending
        return try {
            val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
            val created = MediaController.Builder(context, token)
                .setListener(object : MediaController.Listener {
                    override fun onDisconnected(controller: MediaController) {
                        if (this@PlayerConnection.controller === controller) this@PlayerConnection.controller = null
                        _state.value = _state.value.copy(isPlaying = false)
                    }
                })
                .buildAsync().await()
            created.addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) = publish(player, events)
            })
            controller = created
            publish(created, null)
            pending.complete(created)
            created
        } catch (e: Exception) {
            pending.completeExceptionally(e)
            null
        } finally {
            connecting = null
        }
    }

    private suspend fun restoreQueue(player: MediaController) {
        val library = app.media.awaitLibrary()
        val saved = app.user.savedQueue()
        val snapshot = app.settings.snapshot()
        val songs = saved.mapNotNull { library.songsById[it] }
        if (songs.isEmpty() || player.mediaItemCount > 0) return
        val index = songs.indexOfFirst { it.id == saved.getOrNull(snapshot.index) }
        player.shuffleModeEnabled = false
        player.repeatMode = snapshot.repeatMode
        player.playbackParameters = PlaybackParameters(snapshot.speed, snapshot.pitch)
        player.setMediaItems(
            songs.map { it.toMediaItem() },
            index.coerceAtLeast(0),
            if (index >= 0) snapshot.positionMs else 0,
        )
        player.shuffleModeEnabled = snapshot.shuffle
        player.prepare()
    }

    private fun publish(player: Player, events: Player.Events?) {
        val item = player.currentMediaItem
        val queueChanged = events == null || events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED)
        _state.value = PlayerState(
            nowPlaying = item?.let {
                // The session fills in tags for files opened from other apps.
                val meta = player.mediaMetadata
                NowPlaying(
                    songId = it.songId,
                    title = (meta.title ?: it.mediaMetadata.title)?.toString().orEmpty(),
                    artist = (meta.artist ?: it.mediaMetadata.artist)?.toString().orEmpty(),
                    album = (meta.albumTitle ?: it.mediaMetadata.albumTitle)?.toString().orEmpty(),
                    artwork = it.mediaMetadata.artworkUri,
                )
            },
            isPlaying = player.isPlaying || (player.playWhenReady && player.playbackState == Player.STATE_BUFFERING),
            durationMs = player.duration.takeIf { it != C.TIME_UNSET }
                ?: item?.mediaMetadata?.durationMs ?: 0,
            shuffle = player.shuffleModeEnabled,
            repeatMode = player.repeatMode,
            speed = player.playbackParameters.speed,
            pitch = player.playbackParameters.pitch,
            index = player.currentMediaItemIndex,
            queue = if (queueChanged) player.readQueue() else _state.value.queue,
        )
        val shown = widgetState()
        if (shown != lastWidget) {
            lastWidget = shown
            updateWidgets(context)
        }
    }

    /** Rows in the order they will play, which differs from the stored order while shuffling. */
    private fun Player.readQueue(): List<QueueItem> {
        val seen = HashMap<String, Int>()
        val timeline = currentTimeline
        val order = if (shuffleModeEnabled && !timeline.isEmpty) {
            generateSequence(timeline.getFirstWindowIndex(true)) { i ->
                timeline.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, true).takeIf { it != C.INDEX_UNSET }
            }.take(mediaItemCount).toList()
        } else {
            List(mediaItemCount) { it }
        }
        return order.map { i ->
            val item = getMediaItemAt(i)
            val copy = seen.merge(item.mediaId, 1, Int::plus)
            QueueItem(
                key = "${item.mediaId}#$copy",
                index = i,
                songId = item.songId,
                title = item.mediaMetadata.title?.toString().orEmpty(),
                artist = item.mediaMetadata.artist?.toString().orEmpty(),
            )
        }
    }

    private fun withPlayer(block: (MediaController) -> Unit) {
        app.scope.launch { awaitController()?.let(block) }
    }

    fun play(songs: List<Song>, startIndex: Int = 0) {
        if (songs.isEmpty()) return
        withPlayer {
            it.shuffleModeEnabled = false
            it.setMediaItems(songs.map(Song::toMediaItem), startIndex, 0)
            it.prepare()
            it.play()
        }
    }

    fun shuffle(songs: List<Song>) {
        if (songs.isEmpty()) return
        withPlayer {
            // Switching the mode on after loading makes the service start the order at the chosen song.
            it.shuffleModeEnabled = false
            it.setMediaItems(songs.map(Song::toMediaItem), Random.nextInt(songs.size), 0)
            it.shuffleModeEnabled = true
            it.prepare()
            it.play()
        }
    }

    /** Plays a file handed over by another app. */
    fun playUri(uri: Uri, fallbackTitle: String) = withPlayer {
        it.setMediaItem(
            MediaItem.Builder()
                .setMediaId(uri.toString())
                .setUri(uri)
                .setMediaMetadata(MediaMetadata.Builder().setTitle(fallbackTitle).build())
                .build(),
        )
        it.prepare()
        it.play()
    }

    fun playNext(songs: List<Song>) = withPlayer {
        if (it.mediaItemCount == 0) {
            play(songs)
        } else {
            it.addMediaItems(it.currentMediaItemIndex + 1, songs.map(Song::toMediaItem))
        }
    }

    fun addToQueue(songs: List<Song>) = withPlayer {
        if (it.mediaItemCount == 0) play(songs) else it.addMediaItems(songs.map(Song::toMediaItem))
    }

    fun togglePlay() = withPlayer {
        when {
            it.isPlaying -> it.pause()
            it.playbackState == Player.STATE_ENDED -> {
                it.seekToDefaultPosition()
                it.play()
            }
            else -> {
                if (it.playbackState == Player.STATE_IDLE) it.prepare()
                it.play()
            }
        }
    }

    fun next() = withPlayer { it.seekToNext() }
    fun previous() = withPlayer { it.seekToPrevious() }
    fun seekTo(positionMs: Long) = withPlayer { it.seekTo(positionMs) }
    fun jumpTo(index: Int) = withPlayer {
        if (index in 0 until it.mediaItemCount) {
            it.seekToDefaultPosition(index)
            it.play()
        }
    }

    fun moveQueueItem(from: Int, to: Int) = withPlayer { it.moveMediaItem(from, to) }
    fun removeQueueItem(index: Int) = withPlayer { if (index in 0 until it.mediaItemCount) it.removeMediaItem(index) }
    fun clearUpcoming() = withPlayer {
        // Keeps the song that is playing.
        val current = it.currentMediaItemIndex
        if (current + 1 < it.mediaItemCount) it.removeMediaItems(current + 1, it.mediaItemCount)
        if (current > 0) it.removeMediaItems(0, current)
    }

    fun removeSong(songId: Long) = withPlayer { player ->
        for (i in player.mediaItemCount - 1 downTo 0) {
            if (player.getMediaItemAt(i).songId == songId) player.removeMediaItem(i)
        }
    }

    fun toggleShuffle() = withPlayer { it.shuffleModeEnabled = !it.shuffleModeEnabled }
    fun cycleRepeat() = withPlayer {
        it.repeatMode = when (it.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun setSpeed(speed: Float, pitch: Float) = withPlayer { it.playbackParameters = PlaybackParameters(speed, pitch) }

    /** Song and play state for the widget, or null when nothing is loaded in this process. */
    fun widgetState(): Pair<Long?, Boolean>? = _state.value.let { s ->
        s.nowPlaying?.let { it.songId to s.isPlaying }
    }

    /** Runs a widget button, bringing back the last queue first when the app was not running. */
    suspend fun widgetCommand(command: String) {
        val player = awaitController() ?: return
        if (player.mediaItemCount == 0) restoreQueue(player)
        if (player.mediaItemCount == 0) {
            shuffle(app.media.awaitLibrary().songs)
            return
        }
        when (command) {
            WidgetAction.NEXT -> { player.seekToNext(); player.play() }
            WidgetAction.PREVIOUS -> { player.seekToPrevious(); player.play() }
            else -> togglePlay()
        }
    }
}
