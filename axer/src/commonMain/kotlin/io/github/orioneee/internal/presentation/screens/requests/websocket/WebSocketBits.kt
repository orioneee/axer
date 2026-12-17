package io.github.orioneee.internal.presentation.screens.requests.websocket

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.orioneee.internal.domain.requests.data.WebSocketConnection
import io.github.orioneee.internal.domain.requests.data.WebSocketStatus
import io.github.orioneee.internal.presentation.design.AxerPalette
import kotlinx.coroutines.delay
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalTime::class)
internal fun currentTimeMs(): Long = Clock.System.now().toEpochMilliseconds()

/** The current time, ticking every [periodMs] while [ticking]; frozen otherwise. */
@Composable
internal fun rememberNow(ticking: Boolean, periodMs: Long = 1_000): Long {
    val now by produceState(currentTimeMs(), ticking) {
        value = currentTimeMs()
        while (ticking) {
            delay(periodMs)
            value = currentTimeMs()
        }
    }
    return now
}

/** A dot with a slow ring pulsing out of it: the connection is live. */
@Composable
internal fun LiveDot(color: Color, modifier: Modifier = Modifier, size: Dp = 6.dp) {
    val transition = rememberInfiniteTransition(label = "live")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "livePulse",
    )
    Canvas(modifier.size(size * 2.4f)) {
        val core = size.toPx() / 2
        val ring = core + (this.size.minDimension / 2 - core) * pulse
        drawCircle(color.copy(alpha = 0.35f * (1f - pulse)), radius = ring)
        drawCircle(color, radius = core)
    }
}

/** A close the app or server asked for, as opposed to a dropped or failed connection. */
internal fun WebSocketConnection.closedCleanly(): Boolean =
    failure == null && (closeCode == null || closeCode == 1000 || closeCode == 1001)

internal fun AxerPalette.webSocketColor(status: WebSocketStatus, connection: WebSocketConnection?): Color =
    when (status) {
        WebSocketStatus.Connecting -> inkFaint
        WebSocketStatus.Open -> success
        WebSocketStatus.Closed -> if (connection?.closedCleanly() != false) inkMuted else warning
        WebSocketStatus.Failed -> danger
    }

/** "12 B", "3.4 KB", "1.2 MB". */
internal fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${oneDecimal(bytes / 1024.0)} KB"
    else -> "${oneDecimal(bytes / (1024.0 * 1024.0))} MB"
}

private fun oneDecimal(value: Double): String {
    val tenths = kotlin.math.round(value * 10).toLong()
    return if (tenths % 10 == 0L || tenths >= 1000) "${tenths / 10}" else "${tenths / 10}.${tenths % 10}"
}
