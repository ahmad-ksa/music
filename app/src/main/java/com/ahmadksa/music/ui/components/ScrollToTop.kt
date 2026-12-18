package com.ahmadksa.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ahmadksa.music.R
import com.ahmadksa.music.ui.screens.LocalBottomSpace
import kotlinx.coroutines.launch

/** Adds an arrow that returns to the start once a list has scrolled past its first screen. */
@Composable
fun WithScrollToTop(state: LazyListState, content: @Composable () -> Unit) {
    val far by remember(state) { derivedStateOf { state.firstVisibleItemIndex > 4 } }
    WithArrow(far, {
        // Long lists jump close first, so the trip back always takes the same moment.
        if (state.firstVisibleItemIndex > 20) state.scrollToItem(20)
        state.animateScrollToItem(0)
    }, content)
}

@Composable
fun WithScrollToTop(state: LazyGridState, content: @Composable () -> Unit) {
    val far by remember(state) { derivedStateOf { state.firstVisibleItemIndex > 2 } }
    WithArrow(far, {
        if (state.firstVisibleItemIndex > 12) state.scrollToItem(12)
        state.animateScrollToItem(0)
    }, content)
}

@Composable
private fun WithArrow(visible: Boolean, toTop: suspend () -> Unit, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxSize()) {
        content()
        Arrow(visible) { scope.launch { toTop() } }
    }
}

@Composable
private fun BoxScope.Arrow(visible: Boolean, onClick: () -> Unit) {
    AnimatedVisibility(
        visible,
        enter = fadeIn() + scaleIn(MaterialTheme.motionScheme.defaultSpatialSpec()),
        exit = fadeOut() + scaleOut(),
        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = LocalBottomSpace.current + 24.dp),
    ) {
        FloatingActionButton(
            onClick = onClick,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ) { Icon(Icons.Rounded.KeyboardArrowUp, stringResource(R.string.scroll_to_top)) }
    }
}
