package com.ahmadksa.music.ui.screens

import androidx.compose.foundation.combinedClickable
import com.ahmadksa.music.ui.formatSize
import androidx.compose.foundation.layout.Row
import com.ahmadksa.music.data.AppSettings
import com.ahmadksa.music.data.sortedBy
import com.ahmadksa.music.ui.Overlay
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.automirrored.rounded.Sort
import com.ahmadksa.music.ui.components.WithScrollToTop
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import com.ahmadksa.music.ui.components.WatchedBar
import com.ahmadksa.music.ui.joinDetails
import com.ahmadksa.music.ui.isolated
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmadksa.music.R
import com.ahmadksa.music.data.Video
import com.ahmadksa.music.ui.LocalAppState
import com.ahmadksa.music.ui.components.EmptyState
import com.ahmadksa.music.ui.components.VideoThumbnail
import com.ahmadksa.music.ui.formatDuration
import com.ahmadksa.music.ui.openAppSettings
import com.ahmadksa.music.ui.videoPermissions
import com.ahmadksa.music.video.VideoPlayerActivity

@Composable
fun VideosScreen() {
    val state = LocalAppState.current
    val context = LocalContext.current
    val library by state.app.media.library.collectAsStateWithLifecycle()
    val inProgress by state.app.user.videosInProgress.collectAsStateWithLifecycle()
    val progress = remember(inProgress) { inProgress.associate { it.video.id to it.fraction } }
    val folders = remember(library.videos) { library.videos.map { it.folder }.distinct().sorted() }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val folder = selected?.takeIf { it in folders }
    val settings by state.app.settings.settings.collectAsStateWithLifecycle(AppSettings())
    val videos = remember(library.videos, folder, settings.videoSort, settings.videoSortDescending) {
        library.videos.filter { folder == null || it.folder == folder }
            .sortedBy(settings.videoSort, settings.videoSortDescending)
    }
    var asked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        state.app.media.refresh()
        asked = true
    }

    Page(
        title = stringResource(R.string.videos),
        subtitle = if (videos.isEmpty()) null else pluralStringResource(R.plurals.video_count, videos.size, videos.size.toString()),
        showBack = false,
        actions = {
            if (videos.size > 1) {
                FilledTonalIconButton(onClick = { state.overlay = Overlay.SortVideos }, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.AutoMirrored.Rounded.Sort, stringResource(R.string.sort_by))
                }
            }
        },
    ) { padding ->
        if (library.loaded && library.videos.isEmpty()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
                item {
                    if (state.app.media.canReadVideo()) {
                        EmptyState(
                            Icons.Rounded.VideoLibrary,
                            stringResource(R.string.empty_videos),
                            stringResource(R.string.empty_videos_body),
                        ) {
                            Button(onClick = state.app.media::refresh, shapes = ButtonDefaults.shapes()) {
                                Text(stringResource(R.string.rescan))
                            }
                        }
                    } else {
                        EmptyState(
                            Icons.Rounded.VideoLibrary,
                            stringResource(R.string.video_permission_title),
                            stringResource(R.string.video_permission_body),
                        ) {
                            Button(
                                onClick = { if (asked) context.openAppSettings() else launcher.launch(videoPermissions) },
                                shapes = ButtonDefaults.shapes(),
                            ) { Text(stringResource(if (asked) R.string.permission_settings else R.string.permission_allow)) }
                        }
                    }
                }
            }
            return@Page
        }
        val scroll = rememberLazyGridState()
        WithScrollToTop(scroll) {
            LazyVerticalGrid(
                state = scroll,
                columns = GridCells.Adaptive(280.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = padding.calculateBottomPadding()),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (folders.size > 1) {
                    item(key = "folders", span = { GridItemSpan(maxLineSpan) }) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = folder == null,
                                    onClick = { selected = null },
                                    label = { Text(stringResource(R.string.all_folders)) },
                                    shapes = FilterChipDefaults.shapes(),
                                )
                            }
                            items(folders) { path ->
                                FilterChip(
                                    selected = folder == path,
                                    onClick = { selected = path },
                                    label = { Text(path.trimEnd('/').substringAfterLast('/').ifEmpty { "/" }.isolated()) },
                                    shapes = FilterChipDefaults.shapes(),
                                )
                            }
                        }
                    }
                }
                items(videos, key = { it.id }) { video ->
                    VideoCard(video, progress[video.id], Modifier.animateItem()) { VideoPlayerActivity.start(context, video) }
                }
            }
        }
    }
}

@Composable
fun VideoCard(video: Video, progress: Float?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val state = LocalAppState.current
    val openMenu = { state.overlay = Overlay.VideoMenu(video) }
    Column(
        modifier.clip(MaterialTheme.shapes.extraLarge).combinedClickable(
            onLongClick = openMenu,
            onLongClickLabel = stringResource(R.string.video_options),
            onClick = onClick,
        ),
    ) {
        Box {
            VideoThumbnail(video, Modifier.fillMaxWidth().aspectRatio(16 / 9f), MaterialTheme.shapes.extraLarge)
            Text(
                formatDuration(video.durationMs),
                style = MaterialTheme.typography.labelMediumEmphasized,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
                    .background(Color.Black.copy(alpha = 0.65f), MaterialTheme.shapes.small)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
            if (progress != null) {
                WatchedBar(progress, Modifier.align(Alignment.BottomCenter).padding(16.dp))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    video.title.isolated(),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp),
                )
                Text(
                    joinDetails(
                        listOfNotNull(
                            video.folder.trimEnd('/').substringAfterLast('/').ifEmpty { null },
                            // Quality is named by the short side, so portrait clips read the same way.
                            minOf(video.width, video.height).takeIf { it > 0 }?.let { "${it}p" },
                            formatSize(video.sizeBytes),
                        ),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                )
            }
            IconButton(onClick = openMenu, shapes = IconButtonDefaults.shapes()) {
                Icon(Icons.Rounded.MoreVert, stringResource(R.string.video_options))
            }
        }
    }
}
