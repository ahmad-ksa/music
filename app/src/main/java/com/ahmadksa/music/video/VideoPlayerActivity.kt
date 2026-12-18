package com.ahmadksa.music.video

import java.lang.ref.WeakReference
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.Player
import com.ahmadksa.music.R
import com.ahmadksa.music.container
import com.ahmadksa.music.data.AppSettings
import com.ahmadksa.music.data.ThemeMode
import com.ahmadksa.music.data.Video
import com.ahmadksa.music.ui.components.ProvideHaptics
import com.ahmadksa.music.ui.theme.NaghamTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class VideoPlayerActivity : ComponentActivity() {
    private val model: VideoViewModel by viewModels()
    private var inPip by mutableStateOf(false)
    private var pipEnabled = true
    private val supportsPip by lazy { packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) }

    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            model.togglePlay()
        }
    }
    private val pipListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (events.containsAny(Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_VIDEO_SIZE_CHANGED)) updatePip()
            if (events.contains(Player.EVENT_IS_PLAYING_CHANGED)) {
                if (player.isPlaying) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A new video replaces one that still plays in a floating window.
        if (current?.get() !== this) closeOpen()
        current = WeakReference(this)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        ContextCompat.registerReceiver(
            this, pipReceiver, IntentFilter(ACTION_PIP_TOGGLE), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        model.player.addListener(pipListener)
        open(intent)
        lifecycleScope.launch {
            container.settings.settings.collect {
                pipEnabled = it.videoPip
                updatePip()
            }
        }
        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle(AppSettings())
            NaghamTheme(settings.copy(themeMode = ThemeMode.DARK), null) {
                ProvideHaptics(settings.haptics) {
                    VideoScreen(
                        model = model,
                        inPip = inPip,
                        seekStepMs = settings.seekStepSec * 1000L,
                        onBack = ::finish,
                        onPip = if (supportsPip) ::enterPip else null,
                        onRotate = ::rotate,
                        onControlsVisible = ::showSystemBars,
                        onVideoBounds = { bounds = it; updatePip() },
                    )
                }
            }
        }
    }

    private var bounds: Rect? = null

    private fun open(intent: Intent) {
        val uri = intent.data ?: return finish()
        val id = intent.getLongExtra(EXTRA_ID, -1)
        lifecycleScope.launch {
            val title = intent.getStringExtra(EXTRA_TITLE) ?: displayName(uri)
            val resume = container.settings.settings.first().resumeVideos
            model.open(uri, title, id.takeIf { it >= 0 }, resume)
        }
    }

    private suspend fun displayName(uri: Uri): String = withContext(Dispatchers.IO) {
        val name = try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        } catch (_: RuntimeException) {
            null
        }
        (name ?: uri.lastPathSegment.orEmpty()).substringAfterLast('/').substringBeforeLast('.')
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        open(intent)
    }

    override fun onStop() {
        super.onStop()
        // Also reached when the floating window is closed.
        if (!isChangingConfigurations) model.player.pause()
        model.saveProgress()
    }

    override fun onDestroy() {
        unregisterReceiver(pipReceiver)
        model.player.removeListener(pipListener)
        if (current?.get() === this) current = null
        super.onDestroy()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Android 12 and later enter on their own through setAutoEnterEnabled.
        if (Build.VERSION.SDK_INT < 31 && pipEnabled && supportsPip && model.player.isPlaying) enterPip()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip = isInPictureInPictureMode
    }

    private fun enterPip() {
        enterPictureInPictureMode(pipParams())
    }

    private fun updatePip() {
        if (supportsPip) setPictureInPictureParams(pipParams())
    }

    private fun pipParams(): PictureInPictureParams {
        val playing = model.player.isPlaying
        val size = model.player.videoSize
        val action = RemoteAction(
            Icon.createWithResource(this, if (playing) R.drawable.ic_pause else R.drawable.ic_play),
            getString(if (playing) R.string.pause else R.string.play),
            getString(if (playing) R.string.pause else R.string.play),
            PendingIntent.getBroadcast(
                this, 0, Intent(ACTION_PIP_TOGGLE).setPackage(packageName),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ),
        )
        return PictureInPictureParams.Builder()
            .setActions(listOf(action))
            .apply {
                if (size.width > 0 && size.height > 0) {
                    // Android rejects windows narrower or wider than 1:2.39.
                    val ratio = (size.width.toFloat() / size.height).coerceIn(1 / 2.39f + 0.001f, 2.39f - 0.001f)
                    setAspectRatio(Rational((ratio * 1000).toInt(), 1000))
                }
                bounds?.let { setSourceRectHint(it) }
                if (Build.VERSION.SDK_INT >= 31) {
                    setAutoEnterEnabled(pipEnabled && playing)
                    setSeamlessResizeEnabled(true)
                }
            }
            .build()
    }

    private fun rotate() {
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        requestedOrientation =
            if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    private fun showSystemBars(visible: Boolean) {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            val types = androidx.core.view.WindowInsetsCompat.Type.systemBars()
            if (visible) show(types) else hide(types)
        }
    }

    companion object {
        private var current: WeakReference<VideoPlayerActivity>? = null

        /** Ends the open video, its floating window included. */
        fun closeOpen() {
            current?.get()?.takeIf { !it.isFinishing }?.finish()
            current = null
        }

        private const val EXTRA_ID = "id"
        private const val EXTRA_TITLE = "title"
        private const val ACTION_PIP_TOGGLE = "com.ahmadksa.music.PIP_TOGGLE"

        fun start(context: Context, video: Video) {
            context.startActivity(
                Intent(context, VideoPlayerActivity::class.java)
                    .setData(video.uri)
                    .putExtra(EXTRA_ID, video.id)
                    .putExtra(EXTRA_TITLE, video.title),
            )
        }
    }
}
