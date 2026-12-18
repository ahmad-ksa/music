package com.ahmadksa.music.ui.screens

import com.ahmadksa.music.ui.isolated
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ahmadksa.music.ui.LocalAppState
import com.ahmadksa.music.ui.components.BackButton

/** Space that the mini player and the navigation bar take at the bottom of every page. */
val LocalBottomSpace = compositionLocalOf { 0.dp }

@Composable
fun Page(
    title: String,
    subtitle: String? = null,
    showBack: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val navigator = LocalAppState.current.navigator
    val behavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(title.isolated(), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                subtitle = subtitle?.let { { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
                navigationIcon = { if (showBack) BackButton(navigator::back) },
                actions = actions,
                expandedHeight = if (subtitle == null) 136.dp else 164.dp,
                scrollBehavior = behavior,
                windowInsets = TopAppBarDefaults.windowInsets,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.nestedScroll(behavior.nestedScrollConnection),
    ) { padding ->
        // The bottom inset is part of LocalBottomSpace, which lists add to their content padding.
        androidx.compose.foundation.layout.Box(Modifier.padding(padding)) {
            content(PaddingValues(bottom = LocalBottomSpace.current + 16.dp))
        }
    }
}

fun PaddingValues.plusTop(top: Dp) = PaddingValues(top = top, bottom = calculateBottomPadding())
