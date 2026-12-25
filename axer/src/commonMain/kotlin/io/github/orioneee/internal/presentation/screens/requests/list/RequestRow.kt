package io.github.orioneee.internal.presentation.screens.requests.list

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.orioneee.internal.domain.requests.data.Transaction
import io.github.orioneee.internal.domain.requests.data.TransactionShort
import io.github.orioneee.internal.domain.requests.data.WebSocketConnection
import io.github.orioneee.internal.domain.requests.data.WebSocketStatus
import io.github.orioneee.internal.domain.requests.data.lifetimeMs
import io.github.orioneee.internal.domain.requests.data.webSocketStatus
import io.github.orioneee.internal.presentation.screens.requests.mock.MockBadge
import io.github.orioneee.internal.presentation.screens.requests.websocket.LiveDot
import io.github.orioneee.internal.presentation.screens.requests.websocket.closedCleanly
import io.github.orioneee.internal.presentation.screens.requests.websocket.rememberNow
import io.github.orioneee.internal.presentation.screens.requests.websocket.webSocketColor
import io.github.orioneee.internal.logger.formateAsTime
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerPalette
import io.github.orioneee.internal.presentation.design.AxerSpace
import kotlin.math.log10

/** Width of the method column; the path and host lines align to it. */
private val MethodColumn = 64.dp

/** Left gutter holding the selection marker and the unread dot. */
private val Gutter = 16.dp

private val MeterWidth = 36.dp
private val DurationWidth = 50.dp

/**
 * One request in the traffic list.
 *
 * ```
 * ● GET     /v1/users/42/orders?page=2                       200
 *           api.shop.dev                     14:02:11  ▬▬▬──  84 ms
 * ```
 * The latency meter is log-scaled (10 ms → empty, 10 s → full) and turns
 * amber from 1 s and red from 3 s, so slow calls stand out while scrolling.
 */
@Composable
internal fun RequestRow(
    request: Transaction,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AxerDesign.colors
    val type = AxerDesign.type
    // WebSockets show their connection instead of a response.
    val socket = (request as? TransactionShort)?.takeIf { it.isWebSocket }
    val socketStatus = socket?.let { webSocketStatus(it, it.webSocket) }
    val failed = if (socketStatus != null) {
        socketStatus == WebSocketStatus.Failed
    } else {
        request.error != null || request.isErrorByStatusCode()
    }
    val background by animateColorAsState(
        colors.accentSoft.copy(alpha = if (isSelected) 1f else 0f),
        label = "rowBackground",
    )
    val marker by animateColorAsState(
        colors.accent.copy(alpha = if (isSelected) 1f else 0f),
        label = "rowMarker",
    )
    val separator = colors.line

    Row(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                drawRect(background)
                drawRect(marker, size = Size(2.dp.toPx(), size.height))
                val y = size.height - 0.5.dp.toPx()
                drawLine(
                    color = separator,
                    start = Offset(Gutter.toPx(), y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .width(Gutter)
                .padding(top = 15.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            if (!request.isViewed) {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(colors.accent)
                )
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(top = 9.dp, bottom = 10.dp, end = AxerSpace.m),
        ) {
            Row {
                // The path leads; the method is context.
                Text(
                    text = if (socket != null) "WS" else request.method,
                    style = type.protocol.copy(fontWeight = FontWeight.Medium),
                    color = if (socket != null) colors.accent else colors.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.width(MethodColumn),
                )
                Text(
                    text = request.path.ifBlank { "/" },
                    style = if (request.isViewed) type.body else type.bodyStrong,
                    color = if (failed) colors.danger else colors.ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(AxerSpace.s))
                (request as? TransactionShort)?.mock?.let {
                    MockBadge(it)
                    Spacer(Modifier.width(6.dp))
                }
                if (socket != null && socketStatus != null) {
                    SocketStatus(socket, socketStatus)
                } else {
                    StatusCode(request)
                }
            }
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(MethodColumn))
                Text(
                    text = listOfNotNull(request.host, (request as? TransactionShort)?.libraryName()).joinToString(" · "),
                    style = type.meta,
                    color = colors.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(AxerSpace.s))
                socket?.webSocket?.let { MessageCounts(it) }
                Text(
                    text = request.sendTime.formateAsTime(),
                    style = type.numeric,
                    color = colors.inkFaint,
                    maxLines = 1,
                )
                Spacer(Modifier.width(10.dp))
                if (socket != null && socketStatus != null) {
                    SocketLifetime(socket, socketStatus)
                } else {
                    Timing(request)
                }
            }
        }
    }
}

private fun TransactionShort.libraryName(): String? =
    origin?.takeIf { !it.isApp }?.module?.let { if (it.startsWith(':')) it else it.substringAfterLast(':') }

@Composable
private fun StatusCode(request: Transaction) {
    val colors = AxerDesign.colors
    val type = AxerDesign.type
    val status = request.responseStatus
    Box(
        modifier = Modifier
            .height(18.dp)
            .widthIn(min = 28.dp),
        contentAlignment = Alignment.CenterEnd,
    ) {
        when {
            status != null -> Text(
                text = status.toString(),
                style = type.protocol,
                color = colors.statusColor(status),
                maxLines = 1,
            )

            request.error != null -> Text(
                text = "ERR",
                style = type.protocol,
                color = colors.danger,
                maxLines = 1,
            )

            else -> CircularProgressIndicator(
                modifier = Modifier.size(11.dp),
                color = colors.inkFaint,
                trackColor = Color.Transparent,
                strokeWidth = 1.5.dp,
            )
        }
    }
}

@Composable
private fun SocketStatus(socket: TransactionShort, status: WebSocketStatus) {
    val colors = AxerDesign.colors
    val type = AxerDesign.type
    val connection = socket.webSocket
    val color = colors.webSocketColor(status, connection)
    Row(
        modifier = Modifier.height(18.dp).widthIn(min = 28.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (status) {
            WebSocketStatus.Connecting -> CircularProgressIndicator(
                modifier = Modifier.size(11.dp),
                color = colors.inkFaint,
                trackColor = Color.Transparent,
                strokeWidth = 1.5.dp,
            )

            WebSocketStatus.Open -> {
                LiveDot(color)
                Spacer(Modifier.width(2.dp))
                Text(text = "open", style = type.protocol, color = color, maxLines = 1)
            }

            WebSocketStatus.Closed -> Text(
                // A clean close needs no code; anything else shows it.
                text = if (connection?.closedCleanly() != false) "closed" else "${connection.closeCode}",
                style = type.protocol,
                color = color,
                maxLines = 1,
            )

            WebSocketStatus.Failed -> Text(
                text = socket.responseStatus?.takeIf { it != 101 }?.toString() ?: "ERR",
                style = type.protocol,
                color = color,
                maxLines = 1,
            )
        }
    }
}

/** ↑ sent and ↓ received, before the time column. */
@Composable
private fun MessageCounts(connection: WebSocketConnection) {
    val colors = AxerDesign.colors
    val type = AxerDesign.type
    Text(
        text = "↑${connection.sentCount}  ↓${connection.receivedCount}",
        style = type.numeric,
        color = colors.inkMuted,
        maxLines = 1,
    )
    Spacer(Modifier.width(10.dp))
}

/** How long the socket has been open, in the duration column; ticks while it is. */
@Composable
private fun SocketLifetime(socket: TransactionShort, status: WebSocketStatus) {
    val colors = AxerDesign.colors
    val type = AxerDesign.type
    val connection = socket.webSocket
    val now = rememberNow(ticking = status == WebSocketStatus.Open)
    val lifetime = connection?.lifetimeMs(now)
    val error = socket.error
    when {
        lifetime != null -> {
            Spacer(Modifier.width(MeterWidth))
            Text(
                text = formatDuration(lifetime),
                style = type.numeric,
                color = colors.inkMuted,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.width(DurationWidth),
            )
        }

        error != null -> Text(
            text = error.name.substringAfterLast('.'),
            style = type.meta,
            color = colors.danger,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(MeterWidth + DurationWidth),
        )

        status == WebSocketStatus.Connecting -> {
            PendingMeter()
            Spacer(Modifier.width(DurationWidth))
        }

        else -> Spacer(Modifier.width(MeterWidth + DurationWidth))
    }
}

@Composable
private fun Timing(request: Transaction) {
    val colors = AxerDesign.colors
    val type = AxerDesign.type
    val error = request.error
    when {
        request.isFinished() -> {
            val ms = request.totalTime
            LatencyMeter(ms)
            Text(
                text = formatDuration(ms),
                style = type.numeric,
                color = if (ms >= SLOW_MS) colors.latencyColor(ms) else colors.inkMuted,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.width(DurationWidth),
            )
        }

        // Same width as meter + duration, so the time column stays aligned.
        error != null -> Text(
            text = error.name.substringAfterLast('.'),
            style = type.meta,
            color = colors.danger,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(MeterWidth + DurationWidth),
        )

        else -> {
            PendingMeter()
            Spacer(Modifier.width(DurationWidth))
        }
    }
}

@Composable
private fun LatencyMeter(ms: Long) {
    val colors = AxerDesign.colors
    val track = colors.line
    val fill = colors.latencyColor(ms)
    val fraction = latencyFraction(ms)
    Canvas(Modifier.size(MeterWidth, 3.dp)) {
        val radius = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = radius)
        drawRoundRect(fill, size = Size(size.width * fraction, size.height), cornerRadius = radius)
    }
}

/** Indeterminate meter for requests still waiting for a response. */
@Composable
private fun PendingMeter() {
    val colors = AxerDesign.colors
    val track = colors.line
    val fill = colors.inkFaint
    val transition = rememberInfiniteTransition(label = "pending")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
        label = "pendingProgress",
    )
    Canvas(Modifier.size(MeterWidth, 3.dp)) {
        val radius = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = radius)
        val segment = size.width * 0.35f
        val x = (size.width + segment) * progress - segment
        val start = x.coerceAtLeast(0f)
        val end = (x + segment).coerceAtMost(size.width)
        if (end > start) {
            drawRoundRect(
                fill,
                topLeft = Offset(start, 0f),
                size = Size(end - start, size.height),
                cornerRadius = radius,
            )
        }
    }
}

private const val SLOW_MS = 1_000L
private const val VERY_SLOW_MS = 3_000L

internal fun AxerPalette.statusColor(status: Int): Color = when (status) {
    in 200..299 -> success
    in 300..399 -> redirect
    in 400..599 -> danger
    else -> inkMuted
}

private fun AxerPalette.latencyColor(ms: Long): Color = when {
    ms >= VERY_SLOW_MS -> danger
    ms >= SLOW_MS -> warning
    else -> inkFaint
}

/** 10 ms → 0, 100 ms → ⅓, 1 s → ⅔, 10 s → 1. */
private fun latencyFraction(ms: Long): Float {
    if (ms <= 10) return 0.04f
    return ((log10(ms.toDouble()) - 1.0) / 3.0).toFloat().coerceIn(0.04f, 1f)
}

internal fun formatDuration(ms: Long): String = when {
    ms < 1_000 -> "$ms ms"
    ms < 10_000 -> "${ms / 1_000}.${((ms % 1_000) / 10).toString().padStart(2, '0')} s"
    ms < 60_000 -> "${ms / 1_000}.${(ms % 1_000) / 100} s"
    else -> "${ms / 60_000}m ${(ms % 60_000) / 1_000}s"
}
