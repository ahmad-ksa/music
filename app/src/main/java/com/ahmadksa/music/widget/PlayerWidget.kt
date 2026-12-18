package com.ahmadksa.music.widget

import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import android.text.TextUtils
import android.os.Build
import android.app.LocaleManager
import android.view.View
import android.content.res.Resources
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.util.Size
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.ahmadksa.music.MainActivity
import com.ahmadksa.music.R
import com.ahmadksa.music.container
import com.ahmadksa.music.data.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

private fun launcherIsRightToLeft(context: Context): Boolean {
    val locale = if (Build.VERSION.SDK_INT >= 33) context.getSystemService(LocaleManager::class.java).systemLocales[0]
    else Resources.getSystem().configuration.locales[0]
    return TextUtils.getLayoutDirectionFromLocale(locale) == View.LAYOUT_DIRECTION_RTL
}

class PlayerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PlayerWidget()
}

/** Redraws every widget. Cheap when none is placed. */
fun updateWidgets(context: Context) {
    context.container.scope.launch { PlayerWidget().updateAll(context.applicationContext) }
}

private data class WidgetState(val song: Song?, val playing: Boolean, val cover: Bitmap?)

class PlayerWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(Small, Wide, Large))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = loadState(context)
        val player = context.container.player
        provideContent {
            // While a widget session is open, updates only redraw this block, so it has to watch the player.
            val live by player.state.collectAsState()
            var state by remember { mutableStateOf(initial) }
            LaunchedEffect(live.nowPlaying?.songId, live.isPlaying) { state = loadState(context) }
            GlanceTheme { Content(state) }
        }
    }

    private suspend fun loadState(context: Context): WidgetState {
        val app = context.container
        val live = app.player.widgetState()
        val library = app.media.awaitLibrary()
        val songId = live?.first ?: app.user.savedQueue().getOrNull(app.settings.snapshot().index)
        val song = library.songsById[songId]
        val cover = song?.let {
            withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.loadThumbnail(it.uri, Size(320, 320), null)
                } catch (_: IOException) {
                    null // The file has no cover.
                }
            }
        }
        return WidgetState(song, live?.second == true, cover)
    }

    @Composable
    private fun Content(state: WidgetState) {
        val size = LocalSize.current
        val context = LocalContext.current
        val open = actionStartActivity(
            Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_OPEN_PLAYER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
        val root = GlanceModifier.fillMaxSize().appWidgetBackground().cornerRadius(28.dp)
            .background(GlanceTheme.colors.primaryContainer).clickable(open)
        if (size.height >= Large.height) {
            Column(root.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Cover(state, GlanceModifier.fillMaxWidth().defaultWeight())
                Spacer(GlanceModifier.height(10.dp))
                Titles(state, GlanceModifier.fillMaxWidth())
                Spacer(GlanceModifier.height(10.dp))
                Buttons(state, all = true)
            }
        } else {
            Row(root.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(state, GlanceModifier.size(if (size.height >= 90.dp) 72.dp else 52.dp))
                Spacer(GlanceModifier.width(12.dp))
                Titles(state, GlanceModifier.defaultWeight())
                Spacer(GlanceModifier.width(8.dp))
                Buttons(state, all = size.width >= Wide.width)
            }
        }
    }

    @Composable
    private fun Cover(state: WidgetState, modifier: GlanceModifier) {
        Box(
            modifier.cornerRadius(20.dp).background(GlanceTheme.colors.primary),
            contentAlignment = Alignment.Center,
        ) {
            if (state.cover != null) {
                Image(ImageProvider(state.cover), null, GlanceModifier.fillMaxSize(), ContentScale.Crop)
            } else {
                Image(
                    ImageProvider(R.drawable.ic_notification), null, GlanceModifier.size(28.dp),
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.onPrimary),
                )
            }
        }
    }

    @Composable
    private fun Titles(state: WidgetState, modifier: GlanceModifier) {
        val context = LocalContext.current
        val color = GlanceTheme.colors.onPrimaryContainer
        Column(modifier) {
            Text(
                state.song?.title ?: context.getString(R.string.app_name),
                style = TextStyle(color, 16.sp, FontWeight.Bold), maxLines = 1,
            )
            Text(
                state.song?.artist ?: context.getString(R.string.widget_idle),
                style = TextStyle(color, 13.sp), maxLines = 1,
            )
        }
    }

    @Composable
    private fun Buttons(state: WidgetState, all: Boolean) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // The launcher mirrors rows in Arabic. Swapping the ends keeps "next" on the right, where it points.
            val mirrored = launcherIsRightToLeft(LocalContext.current)
            if (all) {
                if (mirrored) Next() else Previous()
                Spacer(GlanceModifier.width(6.dp))
            }
            Control(
                if (state.playing) R.drawable.ic_pause else R.drawable.ic_play,
                if (state.playing) R.string.pause else R.string.play,
                WidgetAction.TOGGLE, true,
            )
            if (all) {
                Spacer(GlanceModifier.width(6.dp))
                if (mirrored) Previous() else Next()
            }
        }
    }

    @Composable
    private fun Previous() = Control(R.drawable.ic_previous, R.string.previous, WidgetAction.PREVIOUS, false)

    @Composable
    private fun Next() = Control(R.drawable.ic_next, R.string.next, WidgetAction.NEXT, false)

    @Composable
    private fun Control(icon: Int, label: Int, action: String, main: Boolean) {
        val text = LocalContext.current.getString(label)
        Box(
            GlanceModifier.size(48.dp).cornerRadius(if (main) 16.dp else 24.dp)
                .background(if (main) GlanceTheme.colors.primary else GlanceTheme.colors.secondaryContainer)
                .clickable(actionRunCallback<WidgetAction>(actionParametersOf(WidgetAction.key to action)))
                .semantics { contentDescription = text },
            contentAlignment = Alignment.Center,
        ) {
            Image(
                ImageProvider(icon), null, GlanceModifier.size(24.dp),
                colorFilter = ColorFilter.tint(
                    if (main) GlanceTheme.colors.onPrimary else GlanceTheme.colors.onSecondaryContainer,
                ),
            )
        }
    }

    private companion object {
        val Small = DpSize(180.dp, 56.dp)
        val Wide = DpSize(300.dp, 56.dp)
        val Large = DpSize(180.dp, 220.dp)
    }
}

class WidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val command = parameters[key] ?: return
        withContext(Dispatchers.Main) {
            context.container.player.widgetCommand(command)
        }
    }

    companion object {
        val key = ActionParameters.Key<String>("command")
        const val TOGGLE = "toggle"
        const val NEXT = "next"
        const val PREVIOUS = "previous"
    }
}
