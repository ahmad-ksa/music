package com.ahmadksa.music

import android.app.LocaleManager
import android.content.Context
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.res.Configuration
import androidx.media3.common.Player
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.ahmadksa.music.data.BackgroundPlayback
import com.ahmadksa.music.data.Song
import com.ahmadksa.music.data.VideoSort
import com.ahmadksa.music.playback.SleepState
import com.ahmadksa.music.widget.PlayerWidgetReceiver
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.File

/**
 * Drives the real app on a device with the files from ci/make_media.py and keeps a screenshot of every
 * step. Labels come from resources, so the same run works in every language and window size.
 */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class WalkthroughTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val context: Context = instrumentation.targetContext
    private val app get() = context.container
    private val run = InstrumentationRegistry.getArguments().getString("run", "default")
    private val shots = File(context.getExternalFilesDir(null), "shots/$run").apply { mkdirs() }

    @Before
    fun setUp() {
        // Music keeps the screen moving, so waiting for idle would time out on every step.
        Configurator.getInstance().waitForIdleTimeout = 0
        device.wakeUp()
    }

    /** The per-app language is set by the script; the test context does not pick it up by itself. */
    private val localized: Context by lazy {
        val locales = context.getSystemService(LocaleManager::class.java).applicationLocales
        if (locales.isEmpty) context
        else context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocales(locales) })
    }

    private fun text(id: Int) = localized.getString(id)
    private fun shot(name: String, settle: Long = 900) {
        Thread.sleep(settle)
        device.takeScreenshot(File(shots, "$name.png"))
    }

    private fun find(selector: BySelector, timeout: Long = 10_000): UiObject2 {
        val found = device.wait(Until.findObject(selector), timeout)
        if (found == null) shot("FAILED_${System.currentTimeMillis()}", 0)
        assertNotNull("Not on screen: $selector", found)
        return found!!
    }

    private fun tap(id: Int) = find(By.text(text(id))).click()
    private fun tapIcon(id: Int) = find(By.desc(text(id))).click()
    private fun eventually(what: String, timeout: Long = 10_000, check: () -> Boolean) {
        val end = System.currentTimeMillis() + timeout
        while (!onMain(check)) {
            if (System.currentTimeMillis() > end) {
                shot("FAILED_${System.currentTimeMillis()}", 0)
                throw AssertionError("Timed out: $what; state=${onMain { app.player.state.value.copy(queue = emptyList()) }}")
            }
            Thread.sleep(100)
        }
    }

    private fun <T> onMain(block: () -> T): T {
        var result: Result<T>? = null
        instrumentation.runOnMainSync { result = runCatching(block) }
        return result!!.getOrThrow()
    }

    private val player get() = app.player.state.value
    private fun songs(): List<Song> = runBlocking { app.media.awaitLibrary() }.songs
    private fun play(list: List<Song>, index: Int = 0) = onMain { app.player.play(list, index) }

    private fun launch() {
        context.startActivity(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        find(By.text(text(R.string.home)))
    }

    private fun openPlayer() {
        if (device.findObject(By.desc(text(R.string.lyrics))) == null) {
            find(By.res("mini_player")).click()
        }
        find(By.desc(text(R.string.queue)))
        Thread.sleep(700)
    }

    private fun closePlayer() {
        device.findObject(By.desc(text(R.string.collapse_player)))?.click()
        Thread.sleep(700)
    }

    @Test
    fun a_homeAndPlayback() {
        launch()
        assertEquals(14, songs().size)
        shot("01_home")
        tap(R.string.shuffle_all)
        eventually("music plays") { player.isPlaying }
        val before = onMain { app.player.positionMs }
        eventually("position moves") { app.player.positionMs > before + 800 }
        assertTrue(player.shuffle)
        // Every song is still ahead when shuffling starts.
        eventually("shuffle starts at the current song") { player.queue.size == 14 && player.queue.first().index == player.index }
        shot("02_home_playing")
        openPlayer()
        shot("03_player")
        val first = player.nowPlaying?.songId
        tapIcon(R.string.next)
        eventually("next song") { player.nowPlaying?.songId != first }
        tapIcon(R.string.pause)
        eventually("paused") { !player.isPlaying }
        shot("04_player_paused", 1500)
        closePlayer()
    }

    @Test
    fun b_lyricsQueueAndModes() {
        launch()
        val all = songs()
        val withLyrics = all.first { it.title == "ضوء المدينة" }
        play(listOf(withLyrics) + (all - withLyrics))
        eventually("song with lyrics") { player.nowPlaying?.songId == withLyrics.id && player.isPlaying }
        openPlayer()
        tapIcon(R.string.lyrics)
        find(By.textContains("والضوء يمشي"))
        onMain { app.player.seekTo(9_500) }
        shot("05_lyrics", 1800)
        tapIcon(R.string.queue)
        shot("06_queue", 1200)
        onMain { app.player.moveQueueItem(1, 3) }
        eventually("queue moved") { player.queue[3].songId == (all - withLyrics)[0].id }
        onMain { app.player.removeQueueItem(1) }
        eventually("queue row removed") { player.queue.size == all.size - 1 }
        tapIcon(R.string.repeat_off)
        eventually("repeat all") { player.repeatMode == Player.REPEAT_MODE_ALL }
        tapIcon(R.string.playback_speed)
        find(By.textContains("1.5×")).click()
        eventually("speed") { player.speed == 1.5f }
        shot("07_speed")
        tap(R.string.reset)
        eventually("speed reset") { player.speed == 1f }
        device.pressBack()
        Thread.sleep(600)
        tapIcon(R.string.sleep_timer)
        shot("08_sleep")
        tap(R.string.sleep_end_of_track)
        eventually("timer set") { app.sleepTimer.state.value == SleepState.EndOfTrack }
        onMain { app.player.seekTo(player.durationMs - 1500) }
        eventually("stops at the end of the song", 8000) { !player.isPlaying }
        assertEquals(SleepState.Off, app.sleepTimer.state.value)
        onMain { repeat(2) { app.player.cycleRepeat() } }
    }

    @Test
    fun c_libraryAndPlaylists() {
        launch()
        tap(R.string.library)
        find(By.text(text(R.string.songs)))
        shot("09_songs")
        tap(R.string.albums)
        shot("10_albums")
        find(By.textContains("Glass Horizon")).click()
        find(By.textContains("Paper Lanterns"))
        shot("11_album")
        tapIcon(R.string.back)
        find(By.text(text(R.string.artists))).click()
        shot("12_artists")
        val name = "Mix $run"
        find(By.text(text(R.string.playlists))).click()
        tapIcon(R.string.new_playlist)
        find(By.clazz("android.widget.EditText")).text = name
        tap(R.string.create)
        eventually("playlist created") { app.user.playlists.value.any { it.name == name } }
        val id = app.user.playlists.value.first { it.name == name }.id
        val ids = songs().take(4).map { it.id }
        runBlocking { app.user.addToPlaylist(id, ids); app.user.reorderPlaylist(id, ids.reversed()) }
        eventually("playlist order") { app.user.playlists.value.first { it.id == id }.songs.map { it.id } == ids.reversed() }
        shot("13_playlists", 1500)
        find(By.textContains(name)).click()
        find(By.text(text(R.string.shuffle)))
        shot("14_playlist")
        find(By.desc(text(R.string.more_options))).click()
        find(By.text(text(R.string.play_next)))
        shot("15_song_menu")
        device.pressBack()
        Thread.sleep(500)
        runBlocking { app.user.deletePlaylist(id) }
    }

    @Test
    fun d_search() {
        launch()
        tap(R.string.search)
        val field = find(By.clazz("android.widget.EditText"))
        field.click()
        // Typed without hamza or taa marbuta on purpose.
        field.text = "رساله"
        find(By.textContains("رسالة في زجاجة"))
        shot("16_search")
        field.text = "zzzz"
        find(By.textContains("zzzz"))
        shot("17_search_empty", 1200)
    }

    @Test
    fun e_settingsAndEqualizer() {
        launch()
        play(songs())
        eventually("playing") { player.isPlaying }
        tapIcon(R.string.settings)
        find(By.text(text(R.string.theme)))
        shot("18_settings")
        device.swipe(device.displayWidth / 2, device.displayHeight * 6 / 10, device.displayWidth / 2, device.displayHeight * 2 / 10, 30)
        Thread.sleep(600)
        tap(R.string.equalizer)
        eventually("equalizer ready") { app.equalizer.info.value != null }
        tap(R.string.preset_bass)
        eventually("preset chosen") { app.equalizer.settings.value.let { it.enabled && it.bands.first() > 300 } }
        shot("19_equalizer", 1500)
        onMain { app.equalizer.update { it.copy(enabled = false, preset = -1, bands = emptyList()) } }
    }

    @Test
    fun f_keepsPlayingInBackground() {
        launch()
        play(songs())
        eventually("playing") { player.isPlaying }
        device.pressHome()
        Thread.sleep(3000)
        assertTrue("stopped in the background", onMain { player.isPlaying })
        device.openNotification()
        shot("20_notification", 2000)
        device.pressBack()
        launch()
        eventually("still playing") { player.isPlaying }
    }

    @Test
    fun g_video() {
        launch()
        runBlocking { app.settings.updateSettings { it.copy(videoSort = VideoSort.TITLE, videoSortDescending = false) } }
        runBlocking { app.media.awaitLibrary().videos.forEach { app.user.saveVideoPosition(it.id, 0, 1) } }
        tap(R.string.videos)
        shot("21_videos", 2500)
        val videos = runBlocking { app.media.awaitLibrary() }.videos
        assertTrue(videos.size >= 3)
        find(By.textContains("Aurora")).click()
        // Music hands over to the video.
        eventually("music paused") { !player.isPlaying }
        Thread.sleep(2500)
        showVideoControls()
        shot("22_video", 600)
        tapVideo(R.string.subtitles)
        shot("23_video_subtitles")
        device.pressBack()
        Thread.sleep(600)
        // Double tap on the right side skips ahead.
        val x = device.displayWidth * 9 / 10
        val y = device.displayHeight / 3
        device.executeShellCommand("input tap $x $y & input tap $x $y")
        // Paused controls stay on screen, which keeps this step independent of timing.
        device.executeShellCommand("input keyevent KEYCODE_MEDIA_PAUSE")
        tapVideo(R.string.rotate)
        Thread.sleep(2500)
        if (device.displayWidth < device.displayHeight) {
            val dump = device.executeShellCommand("dumpsys window displays") + device.executeShellCommand("dumpsys activity activities")
            File(shots, "rotation.txt").writeText(dump.lines().filter { "rientation" in it || "otation" in it || "ResumedActivity" in it }.joinToString("\n"))
            tapVideo(R.string.rotate)
        }
        eventually("screen turns") { device.displayWidth > device.displayHeight }
        showVideoControls()
        shot("24_video_rotated", 900)
        device.executeShellCommand("input keyevent KEYCODE_MEDIA_PLAY")
        Thread.sleep(3000)
        device.pressHome()
        shot("25_pip", 2000)
        device.executeShellCommand("am force-stop com.android.settings")
        launch()
        eventually("progress saved", 5000) { app.user.videosInProgress.value.isNotEmpty() }
        shot("26_home_continue", 1500)
    }

    private fun swipeUp(times: Int) = repeat(times) {
        device.swipe(device.displayWidth / 2, device.displayHeight * 6 / 10, device.displayWidth / 2, device.displayHeight * 2 / 10, 12)
        Thread.sleep(500)
    }

    @Test
    fun i_scrollToTopAndSwipeAway() {
        launch()
        tap(R.string.library)
        find(By.text(text(R.string.songs)))
        swipeUp(3)
        find(By.desc(text(R.string.scroll_to_top)))
        shot("28_scrolled")
        tapIcon(R.string.scroll_to_top)
        assertTrue("arrow hides at the top", device.wait(Until.gone(By.desc(text(R.string.scroll_to_top))), 5000))
        play(songs())
        eventually("playing") { player.isPlaying }
        val bar = find(By.res("mini_player")).visibleBounds
        device.swipe(bar.centerX(), bar.centerY(), device.displayWidth - 10, bar.centerY(), 12)
        eventually("player closed") { player.nowPlaying == null && !player.isPlaying }
        assertTrue(device.wait(Until.gone(By.res("mini_player")), 5000))
        shot("29_dismissed")
        eventually("service ended") { !serviceRunning() }
        launch()
        Thread.sleep(1500)
        assertEquals("a closed player must stay closed", null, player.nowPlaying)
    }

    private fun serviceRunning() = "PlaybackService" in
        device.executeShellCommand("dumpsys activity services ${context.packageName}").lines()
            .filter { "ServiceRecord" in it }.joinToString()

    @Test
    fun j_backGoesHomeThenExits() {
        launch()
        play(songs())
        eventually("playing") { player.isPlaying }
        tap(R.string.videos)
        find(By.text(text(R.string.all_folders)))
        device.pressBack()
        find(By.text(text(R.string.shuffle_all)))
        device.pressBack()
        find(By.text(text(R.string.press_back_to_exit)))
        shot("30_exit_hint", 100)
        device.pressBack()
        assertTrue("left the app", device.wait(Until.gone(By.text(text(R.string.shuffle_all))), 5000))
        eventually("music stopped") { !player.isPlaying }
        val end = System.currentTimeMillis() + 30_000
        while (serviceRunning() && System.currentTimeMillis() < end) Thread.sleep(500)
        if (serviceRunning()) {
            File(shots, "service.txt").writeText(device.executeShellCommand("dumpsys activity services ${context.packageName}"))
        }
        assertTrue("service still running", !serviceRunning())
        device.pressHome()
        shot("34_widget_closed", 1500)
        device.openNotification()
        shot("33_closed_notifications", 1500)
        device.pressBack()
        launch()
        eventually("queue is back, paused") { player.nowPlaying != null && !player.isPlaying }
    }

    @Test
    fun k_pausesWhenLeaving() {
        launch()
        runBlocking { app.settings.updateSettings { it.copy(background = BackgroundPlayback.NEVER) } }
        play(songs())
        eventually("playing") { player.isPlaying }
        device.pressHome()
        eventually("paused after leaving") { !player.isPlaying }
        runBlocking { app.settings.updateSettings { it.copy(background = BackgroundPlayback.UNTIL_CLOSED) } }
    }

    @Test
    fun l_sortVideosAndDelete() {
        launch()
        tap(R.string.videos)
        tapIcon(R.string.sort_by)
        tap(R.string.sort_title)
        shot("31_sort_videos")
        device.pressBack()
        Thread.sleep(600)
        // Reads the files behind the library, so this proves the bytes are gone and not just the row.
        val video = runBlocking { app.media.awaitLibrary() }.videos.first { "copy" in it.title }
        val path = "/sdcard/${video.folder}${video.fileName}"
        assertTrue(video.fileName in device.executeShellCommand("ls /sdcard/${video.folder}"))
        find(By.textContains(video.title)).longClick()
        tap(R.string.delete_from_device)
        find(By.res("android:id/button1"), 8000).click()
        eventually("library updated", 15_000) { app.media.library.value.videos.none { it.id == video.id } }
        assertTrue("$path still exists", video.fileName !in device.executeShellCommand("ls -a /sdcard/${video.folder}"))
        assertTrue("moved to trash", ".trashed" !in device.executeShellCommand("ls -a /sdcard/${video.folder}"))
        shot("32_deleted", 400)
    }

    @Test
    fun h_widget() {
        launch()
        play(songs())
        eventually("playing") { player.isPlaying }
        val manager = AppWidgetManager.getInstance(context)
        onMain { manager.requestPinAppWidget(ComponentName(context, PlayerWidgetReceiver::class.java), null, null) }
        device.wait(Until.findObject(By.textStartsWith("Add")), 6000)?.click()
        Thread.sleep(2500)
        device.pressHome()
        shot("27_widget", 2500)
        // Only assert when this launcher placed the widget.
        device.findObject(By.desc(context.getString(R.string.pause)))?.let {
            it.click()
            eventually("widget pauses") { !player.isPlaying }
        }
    }

    /** The controls hide on their own, so a button can vanish between finding and tapping it. */
    private fun tapVideo(id: Int) {
        repeat(6) {
            showVideoControls()
            try {
                device.findObject(By.desc(text(id)))?.let { button -> button.click(); return }
            } catch (_: StaleObjectException) {
                Thread.sleep(200)
            }
        }
        throw AssertionError("Could not tap ${text(id)}")
    }

    private fun showVideoControls() {
        repeat(5) {
            if (device.findObject(By.desc(text(R.string.lock_controls))) != null) return
            device.click(device.displayWidth / 2, device.displayHeight / 4)
            Thread.sleep(500)
        }
        find(By.desc(text(R.string.lock_controls)))
    }
}
