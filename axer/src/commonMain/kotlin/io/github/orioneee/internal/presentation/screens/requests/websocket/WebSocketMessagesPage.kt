package io.github.orioneee.internal.presentation.screens.requests.websocket

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WebAssetOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.ws_all
import io.github.orioneee.axer.generated.resources.ws_binary
import io.github.orioneee.axer.generated.resources.ws_closed
import io.github.orioneee.axer.generated.resources.ws_closed_by_app
import io.github.orioneee.axer.generated.resources.ws_closed_by_server
import io.github.orioneee.axer.generated.resources.ws_connected_at
import io.github.orioneee.axer.generated.resources.ws_connecting
import io.github.orioneee.axer.generated.resources.ws_connection_lost
import io.github.orioneee.axer.generated.resources.ws_copy
import io.github.orioneee.axer.generated.resources.ws_copy_all
import io.github.orioneee.axer.generated.resources.ws_dropped
import io.github.orioneee.axer.generated.resources.ws_failed
import io.github.orioneee.axer.generated.resources.ws_never_opened
import io.github.orioneee.axer.generated.resources.ws_never_opened_hint
import io.github.orioneee.axer.generated.resources.ws_no_matches
import io.github.orioneee.axer.generated.resources.ws_no_matches_hint
import io.github.orioneee.axer.generated.resources.ws_no_messages
import io.github.orioneee.axer.generated.resources.ws_no_messages_hint
import io.github.orioneee.axer.generated.resources.ws_open
import io.github.orioneee.axer.generated.resources.ws_received
import io.github.orioneee.axer.generated.resources.ws_search
import io.github.orioneee.axer.generated.resources.ws_sent
import io.github.orioneee.axer.generated.resources.ws_show_less
import io.github.orioneee.axer.generated.resources.ws_show_more
import io.github.orioneee.axer.generated.resources.ws_truncated
import io.github.orioneee.internal.domain.other.DataState
import io.github.orioneee.internal.domain.requests.data.Transaction
import io.github.orioneee.internal.domain.requests.data.WebSocketConnection
import io.github.orioneee.internal.domain.requests.data.WebSocketMessage
import io.github.orioneee.internal.domain.requests.data.WebSocketStatus
import io.github.orioneee.internal.domain.requests.data.closeCodeName
import io.github.orioneee.internal.domain.requests.data.lifetimeMs
import io.github.orioneee.internal.domain.requests.data.webSocketStatus
import io.github.orioneee.internal.logger.formateAsPreciseTime
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerEmptyState
import io.github.orioneee.internal.presentation.design.AxerHairline
import io.github.orioneee.internal.presentation.design.AxerIconButton
import io.github.orioneee.internal.presentation.design.AxerLoading
import io.github.orioneee.internal.presentation.design.AxerRadius
import io.github.orioneee.internal.presentation.design.AxerSearchField
import io.github.orioneee.internal.presentation.screens.requests.details.TextInspector
import io.github.orioneee.internal.presentation.design.AxerSegmented
import io.github.orioneee.internal.presentation.design.AxerSpace
import io.github.orioneee.internal.presentation.screens.requests.list.formatDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import org.jetbrains.compose.resources.stringResource
import kotlin.io.encoding.Base64
import io.github.orioneee.internal.utils.copyText

private const val COLLAPSED_LINES = 12
private const val COLLAPSED_CHARS = 2_000
private const val INSPECTED_CHARS = 20_000
private const val HEX_ROW = 16
private const val HEX_COLLAPSED_BYTES = HEX_ROW * 8
private const val HEX_EXPANDED_BYTES = HEX_ROW * 256

private enum class Direction { All, Sent, Received }

/**
 * A WebSocket's messages as a conversation: what the app sent on the right, what it received
 * on the left, opening and closing as dividers. The newest message stays in view while the
 * list is scrolled to the bottom, the way a chat does.
 */
@Composable
internal fun WebSocketMessagesPage(
    handshake: Transaction,
    connectionState: DataState<WebSocketConnection?>,
    messagesState: DataState<List<WebSocketMessage>>,
) {
    val connection = (connectionState as? DataState.Success)?.data
    val messages = (messagesState as? DataState.Success)?.data
    val status = webSocketStatus(handshake, connection)

    var direction by rememberSaveable { mutableStateOf(Direction.All) }
    var query by rememberSaveable { mutableStateOf("") }

    Column(Modifier.fillMaxSize()) {
        ConnectionHeader(status, connection, messages)
        if (connection != null) {
            FilterBar(
                direction = direction,
                onDirection = { direction = it },
                query = query,
                onQuery = { query = it },
                messages = messages.orEmpty(),
                openedTime = connection.openedTime,
            )
        }
        AxerHairline()
        when {
            connectionState is DataState.Loading || (connection != null && messages == null) ->
                AxerLoading(Modifier.fillMaxSize())

            connection == null && status != WebSocketStatus.Connecting -> AxerEmptyState(
                icon = Icons.Outlined.WebAssetOff,
                title = stringResource(Res.string.ws_never_opened),
                message = stringResource(Res.string.ws_never_opened_hint),
                tint = AxerDesign.colors.danger,
                modifier = Modifier.fillMaxSize(),
            )

            connection == null -> AxerLoading(Modifier.fillMaxSize())

            else -> Timeline(
                connection = connection,
                status = status,
                messages = messages.orEmpty(),
                direction = direction,
                query = query,
            )
        }
    }
}

@Composable
private fun ConnectionHeader(
    status: WebSocketStatus,
    connection: WebSocketConnection?,
    messages: List<WebSocketMessage>?,
) {
    val colors = AxerDesign.colors
    val type = AxerDesign.type
    val color = colors.webSocketColor(status, connection)
    val now = rememberNow(ticking = status == WebSocketStatus.Open)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AxerSpace.l, vertical = AxerSpace.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Status pill: the one thing to read first.
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(color.copy(alpha = 0.12f))
                .padding(start = 6.dp, end = 10.dp)
                .height(24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (status == WebSocketStatus.Open) {
                LiveDot(color)
            } else {
                Box(Modifier.padding(horizontal = 4.dp).size(6.dp).clip(CircleShape).background(color))
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = stringResource(
                    when (status) {
                        WebSocketStatus.Connecting -> Res.string.ws_connecting
                        WebSocketStatus.Open -> Res.string.ws_open
                        WebSocketStatus.Closed -> Res.string.ws_closed
                        WebSocketStatus.Failed -> Res.string.ws_failed
                    }
                ),
                style = type.label,
                color = color,
            )
            connection?.lifetimeMs(now)?.let {
                Text(
                    text = "  " + formatDuration(it),
                    style = type.numeric,
                    color = color.copy(alpha = 0.8f),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        if (connection != null) {
            val sentBytes = remember(messages) { messages?.filter { it.isOutgoing }?.sumOf { it.size } ?: 0L }
            val receivedBytes = remember(messages) { messages?.filterNot { it.isOutgoing }?.sumOf { it.size } ?: 0L }
            Counter(Icons.Outlined.ArrowUpward, connection.sentCount, sentBytes, colors.accent)
            Spacer(Modifier.width(AxerSpace.m))
            Counter(Icons.Outlined.ArrowDownward, connection.receivedCount, receivedBytes, colors.success)
        }
    }
}

@Composable
private fun Counter(icon: androidx.compose.ui.graphics.vector.ImageVector, count: Int, bytes: Long, tint: Color) {
    val colors = AxerDesign.colors
    val type = AxerDesign.type
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(2.dp))
        Text(count.toString(), style = type.numeric, color = colors.ink)
        if (bytes > 0) {
            Text("  " + formatBytes(bytes), style = type.numeric, color = colors.inkFaint)
        }
    }
}

@Composable
private fun FilterBar(
    direction: Direction,
    onDirection: (Direction) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    messages: List<WebSocketMessage>,
    openedTime: Long?,
) {
    val scope = rememberCoroutineScope()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = AxerSpace.m, end = AxerSpace.s, bottom = AxerSpace.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AxerSegmented(
            options = listOf(
                stringResource(Res.string.ws_all),
                stringResource(Res.string.ws_sent),
                stringResource(Res.string.ws_received),
            ),
            selectedIndex = direction.ordinal,
            onSelect = { onDirection(Direction.entries[it]) },
        )
        Spacer(Modifier.width(AxerSpace.s))
        AxerSearchField(
            value = query,
            onValueChange = onQuery,
            placeholder = stringResource(Res.string.ws_search),
            modifier = Modifier.weight(1f),
        )
        AxerIconButton(
            icon = Icons.Outlined.ContentCopy,
            label = stringResource(Res.string.ws_copy_all),
            onClick = {
                scope.launch {
                    val text = withContext(Dispatchers.Default) {
                        messages.joinToString("\n\n") { it.shareText(openedTime ?: it.time) }
                    }
                    copyText(text)
                }
            },
        )
    }
}

/** One row of the timeline, newest first (the list is laid out bottom-up). */
@Immutable
private sealed interface TimelineItem {
    val key: Any

    class Message(val message: WebSocketMessage) : TimelineItem {
        override val key: Any get() = message.id
    }

    class Divider(override val key: String, val text: String, val color: Color) : TimelineItem
}

@Composable
private fun Timeline(
    connection: WebSocketConnection,
    status: WebSocketStatus,
    messages: List<WebSocketMessage>,
    direction: Direction,
    query: String,
) {
    val colors = AxerDesign.colors
    val openedTime = connection.openedTime ?: messages.firstOrNull()?.time ?: 0L
    val filtered by produceState(messages.takeIf { direction == Direction.All && query.isBlank() }, messages, direction, query) {
        value = withContext(Dispatchers.Default) {
            val needle = query.trim()
            messages.filter { m ->
                (direction == Direction.All || (direction == Direction.Sent) == m.isOutgoing) &&
                    (needle.isEmpty() || m.payload.contains(needle, ignoreCase = true))
            }
        }
    }
    val shown = filtered ?: return AxerLoading(Modifier.fillMaxSize())
    val filtering = direction != Direction.All || query.isNotBlank()

    if (shown.isEmpty()) {
        AxerEmptyState(
            icon = if (filtering) Icons.Outlined.Search else Icons.Outlined.NetworkCheck,
            title = stringResource(if (filtering) Res.string.ws_no_matches else Res.string.ws_no_messages),
            message = stringResource(if (filtering) Res.string.ws_no_matches_hint else Res.string.ws_no_messages_hint),
            modifier = Modifier.fillMaxSize(),
        )
        return
    }

    val connectedText = stringResource(Res.string.ws_connected_at, openedTime.formateAsPreciseTime())
    val dropped = connection.sentCount + connection.receivedCount - messages.size
    val droppedText = stringResource(Res.string.ws_dropped, dropped)
    val closedText = closeText(connection)
    val closedColor = colors.webSocketColor(status, connection)
    val items = remember(shown, filtering, closedText, connectedText, droppedText) {
        buildList {
            if (closedText != null && !filtering) add(TimelineItem.Divider("closed", closedText, closedColor))
            for (i in shown.indices.reversed()) add(TimelineItem.Message(shown[i]))
            if (!filtering) {
                if (dropped > 0) add(TimelineItem.Divider("dropped", droppedText, colors.warning))
                else add(TimelineItem.Divider("connected", connectedText, colors.inkFaint))
            }
        }
    }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val expanded = remember { mutableStateMapOf<Long, Boolean>() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val bubbleMax = (maxWidth * 0.86f).coerceAtMost(720.dp)
        LazyColumn(
            state = listState,
            reverseLayout = true,
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            item(key = "bottom-space") { Spacer(Modifier.height(AxerSpace.m)) }
            items(items, key = { it.key }) { item ->
                when (item) {
                    is TimelineItem.Divider -> TimelineDivider(item.text, item.color)
                    is TimelineItem.Message -> MessageBubble(
                        message = item.message,
                        openedTime = openedTime,
                        maxWidth = bubbleMax,
                        expanded = expanded[item.message.id] == true,
                        onToggle = { expanded[item.message.id] = expanded[item.message.id] != true },
                    )
                }
            }
            item(key = "top-space") { Spacer(Modifier.height(AxerSpace.s)) }
        }

        // Back to the newest message once scrolled away from it.
        val away by remember { androidx.compose.runtime.derivedStateOf { listState.firstVisibleItemIndex > 2 } }
        AnimatedVisibility(
            visible = away,
            enter = fadeIn() + scaleIn(initialScale = 0.8f),
            exit = fadeOut() + scaleOut(targetScale = 0.8f),
            modifier = Modifier.align(Alignment.BottomEnd).padding(AxerSpace.l),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceRaised)
                    .border(1.dp, colors.lineStrong, CircleShape)
                    .clickable { scope.launch { listState.animateScrollToItem(0) } },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = null, tint = colors.ink, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun closeText(connection: WebSocketConnection): String? {
    if (connection.closedTime == null) return null
    val who = when {
        connection.failure != null -> stringResource(Res.string.ws_connection_lost)
        connection.closedByClient == true -> stringResource(Res.string.ws_closed_by_app)
        connection.closedByClient == false -> stringResource(Res.string.ws_closed_by_server)
        else -> stringResource(Res.string.ws_closed)
    }
    val detail = connection.failure ?: connection.closeCode?.let { code ->
        listOfNotNull("$code", closeCodeName(code)).joinToString(" ") +
            (connection.closeReason?.let { " · “$it”" } ?: "")
    } ?: connection.closeReason
    return listOfNotNull(who, detail).joinToString(" · ")
}

@Composable
private fun TimelineDivider(text: String, color: Color) {
    val colors = AxerDesign.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AxerSpace.xl, vertical = AxerSpace.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AxerHairline(Modifier.weight(1f))
        Text(
            text = text,
            style = AxerDesign.type.caption,
            color = if (color == colors.inkFaint) colors.inkMuted else color,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = AxerSpace.s).widthIn(max = 420.dp),
        )
        AxerHairline(Modifier.weight(1f))
    }
}

@Composable
private fun MessageBubble(
    message: WebSocketMessage,
    openedTime: Long,
    maxWidth: androidx.compose.ui.unit.Dp,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val colors = AxerDesign.colors
    val type = AxerDesign.type
    val outgoing = message.isOutgoing
    val small = AxerRadius.s / 2
    val large = AxerRadius.l
    val shape = if (outgoing) {
        RoundedCornerShape(topStart = large, topEnd = small, bottomEnd = large, bottomStart = large)
    } else {
        RoundedCornerShape(topStart = small, topEnd = large, bottomEnd = large, bottomStart = large)
    }
    val body by produceState<MessageText?>(null, message.id, expanded) {
        value = withContext(Dispatchers.Default) { message.messageText(expanded) }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AxerSpace.m, vertical = 3.dp),
        horizontalAlignment = if (outgoing) Alignment.End else Alignment.Start,
    ) {
        // Meta line: direction, time since the connection opened, size.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        ) {
            Icon(
                imageVector = if (outgoing) Icons.Outlined.ArrowUpward else Icons.Outlined.ArrowDownward,
                contentDescription = null,
                tint = if (outgoing) colors.accent else colors.success,
                modifier = Modifier.size(12.dp),
            )
            Spacer(Modifier.width(4.dp))
            val meta = buildList {
                add(formatOffset(message.time - openedTime))
                add(formatBytes(message.size))
                if (message.isBinary) add(stringResource(Res.string.ws_binary))
                if (message.isTruncated) add(stringResource(Res.string.ws_truncated))
            }.joinToString("  ·  ")
            Text(meta, style = type.numeric, color = colors.inkFaint, maxLines = 1)
            Spacer(Modifier.width(2.dp))
            AxerIconButton(
                icon = Icons.Outlined.ContentCopy,
                label = stringResource(Res.string.ws_copy),
                onClick = {
                    copyText(message.payload)
                },
            )
        }
        Column(
            modifier = Modifier
                .widthIn(max = maxWidth)
                .clip(shape)
                .background(if (outgoing) colors.accentSoft else colors.surfaceRaised)
                .border(
                    1.dp,
                    if (outgoing) colors.accent.copy(alpha = 0.22f) else colors.line,
                    shape,
                )
                .padding(horizontal = AxerSpace.m, vertical = AxerSpace.s),
        ) {
            var overflows by remember(message.id) { mutableStateOf(false) }
            val inspected = body?.inspected
            if (expanded && inspected != null) {
                Box(Modifier.fillMaxWidth().height(480.dp).clip(RoundedCornerShape(AxerRadius.s))) {
                    TextInspector(inspected, null, if (body?.isJson == true) "JSON" else "Text", jsonHint = body?.isJson == true)
                }
            } else {
                SelectionContainer {
                    Text(
                        text = body?.text ?: message.payload.take(400),
                        style = type.code,
                        color = if (message.isBinary) colors.inkMuted else colors.ink,
                        maxLines = if (expanded) Int.MAX_VALUE else COLLAPSED_LINES,
                        overflow = TextOverflow.Ellipsis,
                        onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow },
                    )
                }
            }
            if (overflows || expanded || body?.isCut == true) {
                val lines = body?.lines ?: 0
                Text(
                    text = if (expanded) {
                        stringResource(Res.string.ws_show_less)
                    } else {
                        stringResource(Res.string.ws_show_more, lines)
                    },
                    style = type.label,
                    color = colors.accent,
                    modifier = Modifier
                        .padding(top = AxerSpace.xs)
                        .clip(RoundedCornerShape(AxerRadius.s))
                        .clickable(onClick = onToggle)
                        .padding(vertical = 2.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalSerializationApi::class)
private val prettyJson = Json {
    prettyPrint = true
    prettyPrintIndent = "  "
}

private class MessageText(
    val text: String,
    val lines: Int,
    val isCut: Boolean,
    val isJson: Boolean,
    val inspected: ByteArray?,
)

private fun WebSocketMessage.messageText(expanded: Boolean): MessageText {
    val full = displayText(expanded)
    val lines = full.count { it == '\n' } + 1
    val isJson = !isBinary && payload.trimStart().firstOrNull() in listOf('{', '[')
    if (expanded) {
        val isLarge = !isBinary && full.length > INSPECTED_CHARS
        return MessageText(if (isLarge) "" else full, lines, isCut = false, isJson, if (isLarge) payload.encodeToByteArray() else null)
    }
    val shown = full.take(COLLAPSED_CHARS)
    return MessageText(shown, lines, isCut = shown.length < full.length, isJson, inspected = null)
}

/** JSON re-indented, binary as a hex dump; anything else as it came. */
private fun WebSocketMessage.displayText(expanded: Boolean): String {
    if (isBinary) {
        val bytes = runCatching { Base64.decode(payload) }.getOrNull() ?: return payload
        return hexDump(bytes, if (expanded) HEX_EXPANDED_BYTES else HEX_COLLAPSED_BYTES)
    }
    val trimmed = payload.trimStart()
    if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
        runCatching {
            return prettyJson.encodeToString(JsonElement.serializer(), prettyJson.parseToJsonElement(payload))
        }
    }
    return payload
}

private fun hexDump(bytes: ByteArray, limit: Int): String = buildString {
    val shown = minOf(bytes.size, limit)
    for (row in 0 until shown step HEX_ROW) {
        if (row > 0) append('\n')
        append(row.toString(16).padStart(4, '0')).append("  ")
        val end = minOf(row + HEX_ROW, shown)
        for (i in row until row + HEX_ROW) {
            if (i < end) {
                val b = bytes[i].toInt() and 0xFF
                append(HEX[b shr 4]).append(HEX[b and 0xF]).append(' ')
            } else {
                append("   ")
            }
            if (i == row + 7) append(' ')
        }
        append(' ')
        for (i in row until end) {
            val c = bytes[i].toInt() and 0xFF
            append(if (c in 0x20..0x7E) c.toChar() else '·')
        }
    }
    if (bytes.size > shown) append("\n… ${bytes.size - shown} more bytes")
}

private const val HEX = "0123456789abcdef"

/** "+0.120s", "+1:05.300", "+1:02:03": time since the connection opened. */
internal fun formatOffset(ms: Long): String {
    val v = ms.coerceAtLeast(0)
    val millis = (v % 1000).toString().padStart(3, '0')
    val seconds = v / 1000
    return when {
        seconds < 60 -> "+$seconds.${millis}s"
        seconds < 3600 -> "+${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}.$millis"
        else -> "+${seconds / 3600}:${((seconds / 60) % 60).toString().padStart(2, '0')}:" +
            (seconds % 60).toString().padStart(2, '0')
    }
}

internal fun WebSocketMessage.shareText(openedTime: Long): String =
    "[${formatOffset(time - openedTime)}] ${if (isOutgoing) "↑ sent" else "↓ received"}" +
        (if (isBinary) " (binary, base64)" else "") + "\n" + payload
