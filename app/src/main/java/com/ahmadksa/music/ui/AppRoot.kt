package com.ahmadksa.music.ui

import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableLongStateOf
import androidx.activity.compose.BackHandler
import android.os.SystemClock
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.ahmadksa.music.AppContainer
import com.ahmadksa.music.R
import com.ahmadksa.music.ui.player.MiniPlayerHeight
import com.ahmadksa.music.ui.player.PlayerSheet
import com.ahmadksa.music.ui.screens.AlbumScreen
import com.ahmadksa.music.ui.screens.ArtistScreen
import com.ahmadksa.music.ui.screens.EqualizerScreen
import com.ahmadksa.music.ui.screens.FolderScreen
import com.ahmadksa.music.ui.screens.HomeScreen
import com.ahmadksa.music.ui.screens.LibraryScreen
import com.ahmadksa.music.ui.screens.LocalBottomSpace
import com.ahmadksa.music.ui.screens.PlaylistScreen
import com.ahmadksa.music.ui.screens.SearchScreen
import com.ahmadksa.music.ui.screens.SettingsScreen
import com.ahmadksa.music.ui.screens.SmartListScreen
import com.ahmadksa.music.ui.screens.VideosScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow

private class Tab(val key: NavKey, val label: Int, val icon: ImageVector, val selectedIcon: ImageVector)

private val tabs = listOf(
    Tab(HomeKey, R.string.home, Icons.Outlined.Home, Icons.Rounded.Home),
    Tab(LibraryKey, R.string.library, Icons.Outlined.LibraryMusic, Icons.Rounded.LibraryMusic),
    Tab(VideosKey, R.string.videos, Icons.Outlined.VideoLibrary, Icons.Rounded.VideoLibrary),
    Tab(SearchKey, R.string.search, Icons.Rounded.Search, Icons.Rounded.Search),
)

private val NavBarHeight = 64.dp

@Composable
fun AppRoot(app: AppContainer, openPlayer: Flow<Unit>, requestDelete: (Deletion) -> Unit, exitApp: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val stacks = mapOf(
        HomeKey to rememberNavBackStack(HomeKey),
        LibraryKey to rememberNavBackStack(LibraryKey),
        VideosKey to rememberNavBackStack(VideosKey),
        SearchKey to rememberNavBackStack(SearchKey),
    )
    val currentTab = rememberSaveable { mutableIntStateOf(0) }
    val navigator = remember { Navigator(stacks, currentTab) }
    val sheet = remember { PlayerSheetState(scope, spec) }
    val snackbar = remember { SnackbarHostState() }
    val delete by rememberUpdatedState(requestDelete)
    val exit by rememberUpdatedState(exitApp)
    val state = remember(context) {
        AppState(context, app, navigator, sheet, snackbar, scope, { delete(it) }, { exit() })
    }
    LaunchedEffect(Unit) { openPlayer.collect { sheet.expand() } }

    CompositionLocalProvider(LocalAppState provides state) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxSize().semantics { testTagsAsResourceId = true },
        ) {
            ExitHandler(state)
            Shell(state)
        }
        OverlayHost()
    }
}

/** On the first page, one back press warns and a second one closes the app. */
@Composable
private fun ExitHandler(state: AppState) {
    val text = stringResource(R.string.press_back_to_exit)
    var lastPress by remember { mutableLongStateOf(0L) }
    BackHandler {
        val now = SystemClock.elapsedRealtime()
        if (now - lastPress < 2500) {
            state.exitApp()
        } else {
            lastPress = now
            state.message(text)
        }
    }
}

@Composable
private fun Shell(state: AppState) {
    val player by state.player.state.collectAsStateWithLifecycle()
    val library by state.app.media.library.collectAsStateWithLifecycle()
    val navigator = state.navigator
    val sheet = state.sheet
    val hasPlayer = player.nowPlaying != null
    val song = player.nowPlaying?.songId?.let { library.songsById[it] }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp
        val docked = maxWidth >= 1000.dp && maxHeight >= 560.dp
        val systemBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val barSpace = if (useRail) systemBottom else systemBottom + NavBarHeight
        val miniSpace = if (hasPlayer && !docked) MiniPlayerHeight + 8.dp else 0.dp

        Row(Modifier.fillMaxSize()) {
            if (useRail) Rail(navigator)
            Box(Modifier.weight(1f)) {
                CompositionLocalProvider(LocalBottomSpace provides barSpace + miniSpace) { Screens(navigator) }
                if (!useRail) {
                    BottomBar(
                        navigator,
                        Modifier.align(Alignment.BottomCenter).graphicsLayer {
                            // The bar slides away as the player opens over it.
                            translationY = size.height * sheet.progress.value.coerceIn(0f, 1f)
                        },
                    )
                }
            }
            AnimatedVisibility(docked && hasPlayer, enter = expandHorizontally(), exit = shrinkHorizontally()) {
                Box(Modifier.width(400.dp)) { PlayerSheet(player, song, 0.dp, 0.dp, docked = true) }
            }
        }
        if (!docked) {
            val visible = remember { MutableTransitionState(false) }
            visible.targetState = hasPlayer
            AnimatedVisibility(
                visible,
                enter = slideInVertically { it / 3 } + fadeIn(),
                exit = slideOutVertically { it / 3 } + fadeOut(),
            ) {
                PlayerSheet(player, song, barSpace, if (useRail) RailWidth else 0.dp, docked = false)
            }
            PlayerBackHandler(sheet)
        }
        SnackbarHost(
            state.snackbar,
            Modifier.align(Alignment.BottomCenter).padding(bottom = barSpace + miniSpace + 8.dp),
        )
    }
}

private val RailWidth = 96.dp

/** The player shrinks under the back gesture, then closes or springs back. */
@Composable
private fun PlayerBackHandler(sheet: PlayerSheetState) {
    val open = sheet.progress.targetValue > 0.5f
    PredictiveBackHandler(open) { events ->
        try {
            events.collect { sheet.progress.snapTo(1f - it.progress * 0.25f) }
            if (sheet.pane != PlayerPane.ART) {
                sheet.pane = PlayerPane.ART
                sheet.expand()
            } else {
                sheet.collapse()
            }
        } catch (e: CancellationException) {
            sheet.expand()
            throw e
        }
    }
}

@Composable
private fun BottomBar(navigator: Navigator, modifier: Modifier) {
    val haptics = LocalHapticFeedback.current
    ShortNavigationBar(modifier, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
        tabs.forEach { tab ->
            val selected = navigator.tab == tab.key
            ShortNavigationBarItem(
                selected = selected,
                onClick = {
                    if (!selected) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    navigator.selectTab(tab.key)
                },
                icon = { Icon(if (selected) tab.selectedIcon else tab.icon, null) },
                label = { Text(stringResource(tab.label), maxLines = 1) },
            )
        }
    }
}

@Composable
private fun Rail(navigator: Navigator) {
    WideNavigationRail {
        tabs.forEach { tab ->
            val selected = navigator.tab == tab.key
            WideNavigationRailItem(
                selected = selected,
                onClick = { navigator.selectTab(tab.key) },
                icon = { Icon(if (selected) tab.selectedIcon else tab.icon, null) },
                label = { Text(stringResource(tab.label), maxLines = 1) },
                railExpanded = false,
            )
        }
    }
}

@Composable
private fun Screens(navigator: Navigator) {
    val provider: (NavKey) -> NavEntry<NavKey> = entryProvider {
        entry<HomeKey> { HomeScreen() }
        entry<LibraryKey> { LibraryScreen() }
        entry<VideosKey> { VideosScreen() }
        entry<SearchKey> { SearchScreen() }
        entry<AlbumKey> { AlbumScreen(it.id) }
        entry<ArtistKey> { ArtistScreen(it.id) }
        entry<FolderKey> { FolderScreen(it.path) }
        entry<PlaylistKey> { PlaylistScreen(it.id) }
        entry<SmartListKey> { SmartListScreen(it.kind) }
        entry<SettingsKey> { SettingsScreen() }
        entry<EqualizerKey> { EqualizerScreen() }
    }
    val entries = navigator.stacks.mapValues { (_, stack) ->
        rememberDecoratedNavEntries(
            backStack = stack,
            entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator()),
            entryProvider = provider,
        )
    }
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<androidx.compose.ui.unit.IntOffset>()
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    // In right-to-left layouts new pages come from the left.
    val direction = if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) -1 else 1
    fun slide(sign: Int) = ContentTransform(
        slideInHorizontally(spatial) { it / 5 * sign * direction } + fadeIn(effects),
        slideOutHorizontally(spatial) { -it / 5 * sign * direction } + fadeOut(effects),
    )
    NavDisplay(
        entries = navigator.tabsInUse.flatMap { entries.getValue(it) },
        onBack = navigator::back,
        transitionSpec = { slide(1) },
        popTransitionSpec = { slide(-1) },
        predictivePopTransitionSpec = { slide(-1) },
        modifier = Modifier.fillMaxSize(),
    )
}
