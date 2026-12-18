package com.ahmadksa.music

import com.ahmadksa.music.update.Updater
import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.crossfade
import com.ahmadksa.music.data.MediaRepository
import com.ahmadksa.music.data.MusicDatabase
import com.ahmadksa.music.data.SettingsStore
import com.ahmadksa.music.data.UserLibrary
import com.ahmadksa.music.playback.EqualizerController
import com.ahmadksa.music.playback.LyricsRepository
import com.ahmadksa.music.playback.PlayerConnection
import com.ahmadksa.music.playback.SleepTimer
import com.ahmadksa.music.ui.components.ThumbnailFetcher
import com.ahmadksa.music.ui.components.ThumbnailKeyer
import androidx.room.Room
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Objects shared by the UI, the playback service and the widget, which all live in one process. */
class AppContainer(context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val settings = SettingsStore(context)
    private val database =
        Room.databaseBuilder(context, MusicDatabase::class.java, "music.db").build()
    val media = MediaRepository(context, settings, scope)
    val user = UserLibrary(database.dao(), media, scope)
    val equalizer = EqualizerController(settings, scope)
    val sleepTimer = SleepTimer(scope)
    val lyrics = LyricsRepository(context, user)
    val player = PlayerConnection(context, this)
    val updater = Updater(context, this)
}

class MusicApp : Application(), SingletonImageLoader.Factory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(ThumbnailKeyer())
                add(ThumbnailFetcher.Factory())
            }
            .crossfade(true)
            .build()
}

val Context.container: AppContainer get() = (applicationContext as MusicApp).container
