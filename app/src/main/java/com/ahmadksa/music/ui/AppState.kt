package com.ahmadksa.music.ui

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.ahmadksa.music.AppContainer
import com.ahmadksa.music.R
import com.ahmadksa.music.data.Song
import com.ahmadksa.music.data.Video
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable data object HomeKey : NavKey
@Serializable data object LibraryKey : NavKey
@Serializable data object VideosKey : NavKey
@Serializable data object SearchKey : NavKey
@Serializable data class AlbumKey(val id: Long) : NavKey
@Serializable data class ArtistKey(val id: Long) : NavKey
@Serializable data class FolderKey(val path: String) : NavKey
@Serializable data class PlaylistKey(val id: Long) : NavKey
@Serializable data class SmartListKey(val kind: SmartList) : NavKey
@Serializable data object SettingsKey : NavKey
@Serializable data object EqualizerKey : NavKey

@Serializable
enum class SmartList { FAVORITES, RECENTLY_PLAYED, MOST_PLAYED, RECENTLY_ADDED }

/** One back stack per tab, so every tab remembers where the user was. */
@Stable
class Navigator(
    val stacks: Map<NavKey, NavBackStack<NavKey>>,
    private val currentTab: androidx.compose.runtime.MutableState<Int>,
) {
    private val tabs = stacks.keys.toList()
    val tab: NavKey get() = tabs[currentTab.value]
    val current: NavBackStack<NavKey> get() = stacks.getValue(tab)
    val tabsInUse: List<NavKey> get() = if (tab == HomeKey) listOf(HomeKey) else listOf(HomeKey, tab)

    fun selectTab(key: NavKey) {
        if (key == tab) {
            // Tapping the active tab returns to its first page.
            while (current.size > 1) current.removeAt(current.lastIndex)
        } else {
            currentTab.value = tabs.indexOf(key)
        }
    }

    fun open(key: NavKey) {
        if (current.lastOrNull() != key) current.add(key)
    }

    fun back() {
        if (current.size > 1) current.removeAt(current.lastIndex) else currentTab.value = 0
    }
}

enum class PlayerPane { ART, LYRICS, QUEUE }

/** How far the player is open: 0 is the mini player and 1 fills the screen. */
@Stable
class PlayerSheetState(private val scope: CoroutineScope, private val spec: AnimationSpec<Float>) {
    val progress = Animatable(0f)
    var pane by mutableStateOf(PlayerPane.ART)

    fun expand() { scope.launch { progress.animateTo(1f, spec) } }
    fun collapse() { scope.launch { progress.animateTo(0f, spec) } }
    fun drag(delta: Float) { scope.launch { progress.snapTo((progress.value + delta).coerceIn(0f, 1f)) } }
    fun settle(velocity: Float) {
        val open = if (velocity > 0.8f) true else if (velocity < -0.8f) false else progress.value > 0.5f
        scope.launch { progress.animateTo(if (open) 1f else 0f, spec, velocity) }
    }
}

/** A file the user wants gone, with what is needed to ask, delete and clean up. */
data class Deletion(val uri: Uri, val name: String, val sizeBytes: Long, val songId: Long? = null, val videoId: Long? = null)

fun Song.deletion() = Deletion(uri, title, sizeBytes, songId = id)
fun Video.deletion() = Deletion(uri, title, sizeBytes, videoId = id)

sealed interface Overlay {
    data class SongMenu(val song: Song, val playlistId: Long? = null) : Overlay
    data class PickPlaylist(val songs: List<Song>) : Overlay
    data class NewPlaylist(val songs: List<Song>) : Overlay
    data class RenamePlaylist(val id: Long, val name: String) : Overlay
    data class DeletePlaylist(val id: Long, val name: String) : Overlay
    data class SongDetails(val song: Song) : Overlay
    data class EditLyrics(val song: Song, val text: String) : Overlay
    data object SleepTimer : Overlay
    data object Speed : Overlay
    data object SortSongs : Overlay
    data object SortVideos : Overlay
    data class VideoMenu(val video: Video) : Overlay
    data class VideoDetails(val video: Video) : Overlay
    data class ConfirmDelete(val target: Deletion) : Overlay
    data object ClearHistory : Overlay
}

/** Everything a screen needs to act: data, player, navigation, overlays and messages. */
@Stable
class AppState(
    val context: Context,
    val app: AppContainer,
    val navigator: Navigator,
    val sheet: PlayerSheetState,
    val snackbar: SnackbarHostState,
    val scope: CoroutineScope,
    val requestDelete: (Deletion) -> Unit,
    val exitApp: () -> Unit,
) {
    var overlay by mutableStateOf<Overlay?>(null)

    val player get() = app.player

    fun open(key: NavKey) {
        overlay = null
        sheet.collapse()
        navigator.open(key)
    }

    fun message(text: String) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(text)
        }
    }

    /** Android 11 and later ask with their own dialog. Older versions may not, so the app asks first. */
    fun askToDelete(target: Deletion) {
        if (Build.VERSION.SDK_INT >= 30) requestDelete(target) else overlay = Overlay.ConfirmDelete(target)
    }

    fun toggleFavorite(songId: Long) {
        app.scope.launch { app.user.toggleFavorite(songId) }
    }

    fun playNext(songs: List<Song>) {
        player.playNext(songs)
        message(context.getString(R.string.will_play_next))
    }

    fun addToQueue(songs: List<Song>) {
        player.addToQueue(songs)
        message(context.getString(R.string.added_to_queue))
    }

    fun addToPlaylist(id: Long, name: String, songs: List<Song>) {
        app.scope.launch {
            val added = app.user.addToPlaylist(id, songs.map { it.id })
            message(context.getString(if (added > 0) R.string.added_to_playlist else R.string.already_in_playlist, name.isolated()))
        }
    }
}

val LocalAppState = staticCompositionLocalOf<AppState> { error("AppState is missing") }
