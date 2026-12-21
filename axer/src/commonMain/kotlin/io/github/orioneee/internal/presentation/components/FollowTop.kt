package io.github.orioneee.internal.presentation.components

import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

@Composable
internal fun LazyListState.FollowTop(newestKey: Any?, isEnabled: () -> Boolean = { true }) {
    val tolerance = with(LocalDensity.current) { 24.dp.roundToPx() }
    val isDragged by interactionSource.collectIsDraggedAsState()
    val shownKey = remember(this) { mutableStateOf(newestKey) }
    SideEffect {
        Snapshot.withoutReadObservation {
            if (shownKey.value == newestKey) return@withoutReadObservation
            shownKey.value = newestKey
            val isAtTop = firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset <= tolerance
            if (isAtTop && !isDragged && isEnabled()) requestScrollToItem(0)
        }
    }
}
