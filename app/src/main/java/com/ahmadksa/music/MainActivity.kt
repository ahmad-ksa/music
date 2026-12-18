package com.ahmadksa.music

import com.ahmadksa.music.video.VideoPlayerActivity
import com.ahmadksa.music.ui.UpdateDialog
import android.app.SearchManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.compose.setContent
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.ahmadksa.music.data.AppSettings
import com.ahmadksa.music.data.BackgroundPlayback
import com.ahmadksa.music.data.search
import com.ahmadksa.music.ui.AppRoot
import com.ahmadksa.music.ui.rememberDeleter
import com.ahmadksa.music.ui.components.ArtworkColors
import com.ahmadksa.music.ui.components.ProvideHaptics
import com.ahmadksa.music.ui.screens.WelcomeScreen
import com.ahmadksa.music.ui.theme.NaghamTheme
import com.ahmadksa.music.ui.theme.isDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val openPlayer = Channel<Unit>(Channel.CONFLATED)
    private var settings by mutableStateOf<AppSettings?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        // Holds the splash until the theme is known, so the first frame has the right colours.
        installSplashScreen().setKeepOnScreenCondition { settings == null }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = container
        lifecycleScope.launch { app.settings.settings.collect { settings = it } }
        if (savedInstanceState == null) {
            handle(intent)
            app.updater.check()
        }

        setContent {
            val current = settings ?: return@setContent
            val player by app.player.state.collectAsStateWithLifecycle()
            val library by app.media.library.collectAsStateWithLifecycle()
            val song = player.nowPlaying?.songId?.let { library.songsById[it] }
            val seed by produceState<Color?>(null, song?.albumId) {
                value = song?.let { ArtworkColors.seedFor(this@MainActivity, it) }
            }
            val dark = current.isDark()
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(style, style)
            }
            var allowed by remember { mutableStateOf(app.media.canReadAudio()) }
            LifecycleResumeEffect(Unit) {
                app.updater.onResume()
                // The user may have changed the permission in the system settings.
                val now = app.media.canReadAudio()
                if (now != allowed) {
                    allowed = now
                    app.media.refresh()
                }
                onPauseOrDispose { }
            }
            val deleter = rememberDeleter(app)
            NaghamTheme(current, seed) {
                ProvideHaptics(current.haptics) {
                    UpdateDialog(app.updater)
                    if (allowed) {
                        LaunchedEffect(Unit) { app.player.connect() }
                        AppRoot(
                            app,
                            remember { openPlayer.receiveAsFlow() },
                            requestDelete = deleter,
                            exitApp = {
                                if (current.background != BackgroundPlayback.ALWAYS) app.player.shutDown()
                                finish()
                            },
                        )
                    } else {
                        WelcomeScreen {
                            allowed = app.media.canReadAudio()
                            app.media.refresh()
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    override fun onStop() {
        super.onStop()
        // The screen going dark also stops the activity, but that is not leaving the app.
        val screenOn = getSystemService(PowerManager::class.java).isInteractive
        if (settings?.background == BackgroundPlayback.NEVER && screenOn && !isChangingConfigurations) {
            container.player.pause()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) {
            // Closing the app, from the back button or the recent apps screen, closes everything in it.
            if (settings?.background != BackgroundPlayback.ALWAYS) {
                VideoPlayerActivity.closeOpen()
                container.player.shutDown()
            }
            container.player.disconnect()
        }
    }

    private fun handle(intent: Intent) {
        when (intent.action) {
            ACTION_OPEN_PLAYER -> openPlayer.trySend(Unit)
            ACTION_SHUFFLE -> lifecycleScope.launch {
                container.player.shuffle(container.media.awaitLibrary().songs)
            }
            // "Play … on Nagham" from the voice assistant. An empty query means anything will do.
            MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH -> lifecycleScope.launch {
                val library = container.media.awaitLibrary()
                val query = intent.getStringExtra(SearchManager.QUERY).orEmpty()
                if (query.isBlank()) container.player.shuffle(library.songs)
                else container.player.play(library.search(query).songs)
            }
            Intent.ACTION_VIEW -> intent.data?.let { uri ->
                lifecycleScope.launch {
                    container.player.playUri(uri, displayName(uri))
                    openPlayer.send(Unit)
                }
            }
        }
    }

    private suspend fun displayName(uri: Uri): String = withContext(Dispatchers.IO) {
        val name = try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        } catch (_: RuntimeException) {
            null // Some providers do not answer queries; the path still has a readable name.
        }
        (name ?: uri.lastPathSegment.orEmpty()).substringAfterLast('/').substringBeforeLast('.')
    }

    companion object {
        const val ACTION_OPEN_PLAYER = "com.ahmadksa.music.OPEN_PLAYER"
        const val ACTION_SHUFFLE = "com.ahmadksa.music.SHUFFLE_ALL"
    }
}
