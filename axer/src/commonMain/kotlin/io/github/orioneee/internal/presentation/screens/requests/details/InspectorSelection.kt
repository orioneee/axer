package io.github.orioneee.internal.presentation.screens.requests.details

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.PinnableContainer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

// Observe the drag without consuming it. Compose still owns text selection,
// the context menu, keyboard shortcuts and the clipboard.
internal fun Modifier.scrollOnSelection(
    scroll: ScrollableState,
    pins: SelectionPins? = null
) = pointerInput(scroll, pins) {
    coroutineScope {
        awaitEachGesture {
            val down = awaitFirstDown(false, PointerEventPass.Initial)
            if (down.type != PointerType.Mouse || !currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
            pins?.clear()
            val edge = 22.dp.toPx()
            var speed = 0f
            val job = launch {
                var last = withFrameNanos { it }
                while (true) {
                    val frame = withFrameNanos { it }
                    if (speed != 0f) scroll.scrollBy(speed * (frame - last).coerceAtMost(50000000) / 16000000f)
                    last = frame
                }
            }
            try {
                while (true) {
                    val move = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    if (!move.pressed) break
                    if (move.position != down.position) {
                        pins?.begin()
                        val y = move.position.y
                        speed = (y - y.coerceIn(edge, (size.height - edge).coerceAtLeast(edge))).coerceIn(-2 * edge, 2 * edge)
                    }
                }
            } finally {
                pins?.end()
                job.cancel()
            }
        }
    }
}

// SelectionContainer only sees composed items. Keep rows traversed by the
// current drag until the next press, without pinning later, unrelated scrolls.
internal class SelectionPins {
    private val rows = mutableMapOf<Long, PinnableContainer>()
    private val pinned = mutableMapOf<Long, PinnableContainer.PinnedHandle>()
    private var dragging = false
    var isHeld = false
        private set

    fun begin() {
        if (dragging) return
        dragging = true
        isHeld = true
        rows.keys.sorted().forEach { pin(it) }
    }

    fun end() { dragging = false }

    fun resume() {
        if (!dragging) isHeld = false
    }

    fun clear() {
        dragging = false
        isHeld = false
        pinned.values.forEach { it.release() }
        pinned.clear()
    }

    // LazyColumn places offscreen items in pin order, including on reverse drags.
    private fun pin(order: Long) {
        val following = if (order > (pinned.keys.lastOrNull() ?: Long.MIN_VALUE)) emptyList()
            else pinned.keys.filter { it > order }
        following.forEach { pinned.remove(it)?.release() }
        pinned[order] = rows.getValue(order).pin()
        following.forEach { pinned[it] = rows.getValue(it).pin() }
    }

    @Composable
    fun Track(order: Long) {
        val item = LocalPinnableContainer.current ?: return
        DisposableEffect(this, item, order) {
            rows[order] = item
            if (dragging) pin(order)
            onDispose {
                pinned.remove(order)?.release()
                rows.remove(order)
            }
        }
    }
}
