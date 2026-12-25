package io.github.orioneee.internal.presentation.screens.requests.details

import io.github.orioneee.internal.presentation.design.AxerRadius
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import io.github.orioneee.internal.presentation.design.AxerBadge
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerHairline
import io.github.orioneee.internal.presentation.design.AxerIconButton
import io.github.orioneee.internal.presentation.design.AxerSpace
import io.github.orioneee.internal.presentation.screens.requests.list.statusColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.orioneee.internal.domain.requests.data.TransactionFull
import io.github.orioneee.internal.domain.requests.formatters.BodyType
import io.github.orioneee.internal.logger.formateAsDate
import io.github.orioneee.internal.utils.copyImageToClipboard
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.launch
import io.github.orioneee.internal.utils.copyText
import io.github.orioneee.internal.utils.isVectorTile
import io.github.orioneee.internal.utils.jwtTokens
import kotlin.time.Clock

@Composable
internal fun InspectorPage(
    request: TransactionFull,
    response: Boolean,
    importantSection: @Composable (List<String>) -> Unit,
) = key(request.id, response) {
    val headers = if (response) request.responseHeaders else request.requestHeaders
    val fields = remember(headers) { headerFields(headers) }
    val cookies = remember(fields) {
        fields.filter { it.first.equals("Set-Cookie", true) }
            .map { (_, value) -> value.substringBefore('=') to value.substringAfter('=').substringBefore(';') }
    }
    val important = if (response) request.importantInResponse else request.importantInRequest
    val body = if (response) request.responseBody else request.requestBody
    // Every re-read of the request (marking it viewed, a server push) brings new arrays with the
    // same body. Keep the first one, so the viewers below, keyed on it, keep folds and selection.
    val bytes = remember(BodyKey(body)) { body }
    val error = request.error.takeIf { response }
    val contentType = headers.entries.firstOrNull { it.key.equals("Content-Type", true) }?.value
    val mime = contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
    val isTile = remember(bytes, mime) { response && bytes != null && isVectorTile(bytes, mime) } && error == null
    val status = request.responseStatus
    val statusText = when {
        request.error != null -> "Failed"
        status == null -> "Pending"
        else -> "$status ${HttpStatusCode.fromValue(status).description}"
    }
    val palette = AxerDesign.colors
    val type = AxerDesign.type
    var section by rememberSaveable { mutableIntStateOf(if (response) 0 else 2) }
    val tabs = listOf("Body", "Headers", "Details", "Cookies", "Geometry")
    Column(Modifier.fillMaxSize().background(palette.surface)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val inline = maxWidth >= 540.dp + (if (cookies.isEmpty()) 0.dp else 100.dp) + (if (isTile) 100.dp else 0.dp)
            val metrics: @Composable () -> Unit = {
                Row(Modifier.padding(horizontal = AxerSpace.m, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(AxerSpace.m),
                    verticalAlignment = Alignment.CenterVertically) {
                    val tint = when {
                        error != null -> palette.danger
                        status != null -> palette.statusColor(status)
                        else -> palette.inkMuted
                    }
                    AxerBadge(statusText, tint, style = type.protocol.copy(fontSize = 11.sp, lineHeight = 14.sp))
                    if (request.responseTime != null) {
                        val ms = request.totalTime
                        Metric(if (ms < 1000) "$ms ms" else "${ms / 1000}.${((ms % 1000) / 10).toString().padStart(2, '0')} s")
                    }
                    Metric(displaySize(bytes?.size ?: 0))
                }
            }
            Column {
                if (response && !inline) metrics()
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val order = when {
                        !response -> listOf(2, 1, 0)
                        else -> listOfNotNull(0, 4.takeIf { isTile }, 3.takeIf { cookies.isNotEmpty() }, 1, 2)
                    }
                    order.forEach { index ->
                        val selected = section == index
                        val count = when (index) {
                            1 -> fields.size
                            3 -> cookies.size
                            else -> null
                        }
                        val tab = if (inline) Modifier.padding(horizontal = 4.dp) else Modifier.weight(1f)
                        Column(tab.width(IntrinsicSize.Max),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            // Ripple and hover stay inside a rounded pill around the label,
                            // clear of the bar's edges and of the selection indicator.
                            Row(
                                Modifier
                                    .padding(vertical = 4.dp)
                                    .clip(RoundedCornerShape(AxerRadius.s))
                                    .selectable(selected = selected, role = Role.Tab) { section = index }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(tabs[index], maxLines = 1, style = type.label,
                                    color = if (selected) palette.ink else palette.inkMuted)
                                if (count != null) Text("$count", style = type.numeric, color = palette.inkFaint)
                            }
                            Spacer(Modifier.fillMaxWidth().height(2.dp)
                                .background(if (selected) palette.accent else Color.Transparent))
                        }
                    }
                    if (inline && response) {
                        Spacer(Modifier.weight(1f))
                        metrics()
                    }
                }
            }
        }
        AxerHairline()
        rememberSaveableStateHolder().SaveableStateProvider(section) {
            when (section) {
                1 -> HeaderTable(fields)
                3 -> HeaderTable(cookies, cookies = true)
                2 -> Details(request, response, contentType, statusText) {
                    if (important.isNotEmpty()) importantSection(important)
                }
                4 -> if (isTile && bytes != null) TileInspector(bytes) else EmptyPanel("No geometry")
                else -> when {
                    error != null -> TextInspector(null, error.stackTrace, "Stack trace")
                    response && !request.isFinished() -> EmptyPanel("Waiting for response…")
                    bytes == null || bytes.isEmpty() -> {
                        val location = headers.entries.firstOrNull { it.key.equals("Location", true) }
                        if (location != null) {
                            KeyValueTable("Property", listOf("Redirect to" to location.value), location.value)
                        } else EmptyPanel(if (response) "No response body" else "No request body")
                    }
                    (response && request.responseDefaultType == BodyType.IMAGE) ||
                        (!response && mime.startsWith("image/")) -> ImageInspector(bytes, mime)
                    else -> TextInspector(bytes, null, mime, response && request.responseDefaultType == BodyType.JSON)
                }
            }
        }
    }
}

@Composable
private fun Metric(text: String) {
    Text(text, style = AxerDesign.type.numeric, color = AxerDesign.colors.inkMuted)
}

@Composable
private fun Details(
    request: TransactionFull,
    response: Boolean,
    contentType: String?,
    statusText: String,
    importantSection: @Composable () -> Unit,
) {
    val properties = remember(request, response) {
        buildList {
            add("URL" to request.fullUrl)
            add("Method" to request.method)
            if (response) {
                add("Status" to statusText)
                request.responseTime?.let {
                    add("Received" to it.formateAsDate())
                    add("Duration" to "${request.totalTime} ms")
                }
            } else {
                add("Scheme" to request.scheme)
                add("Host" to request.host)
                add("Path" to request.path.substringBefore('?'))
                add("Sent" to request.sendTime.formateAsDate())
                request.origin?.let { add("Client" to it.toString()) }
            }
            if (!contentType.isNullOrBlank()) add("Content-Type" to contentType)
            if (!response) {
                add("Request size" to "${request.requestBody?.size ?: 0} bytes")
            } else if (request.isFinished()) {
                add("Response size" to "${request.responseBody?.size ?: 0} bytes")
            }
        }
    }
    val query = if (response) "" else request.path.substringAfter('?', "")
    val params = remember(query) {
        query.split('&').filter { it.isNotEmpty() }.map {
            it.substringBefore('=') to it.substringAfter('=', "")
        }
    }
    val tokens = remember(request, response) { request.jwtTokens(response) }
    val scroll = rememberScrollState()
    SelectionContainer(Modifier.fillMaxSize().scrollOnSelection(scroll).verticalScroll(scroll)) {
        Column {
            DisableSelection { importantSection() }
            KeyValueTable("Property", properties, url = request.fullUrl)
            if (params.isNotEmpty()) KeyValueTable("Query parameters", params, query)
            tokens.forEach { token ->
                val claims = remember(token) { token.fields(Clock.System.now().toEpochMilliseconds()) }
                KeyValueTable(token.title, claims, token.json)
            }
        }
    }
}

@Composable
internal fun EmptyPanel(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, style = AxerDesign.type.body, color = AxerDesign.colors.inkFaint)
    }
}

/** A body compared by content, for keys that must survive re-reads of the request. */
private class BodyKey(val bytes: ByteArray?) {
    override fun equals(other: Any?) = other is BodyKey && bytes.contentEquals(other.bytes)
    override fun hashCode() = bytes.contentHashCode()
}

@Composable
private fun ImageInspector(bytes: ByteArray, mime: String) {
    val scope = rememberCoroutineScope()
    var failed by remember(bytes) { mutableStateOf(false) }
    var dimensions by remember(bytes) { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.height(44.dp).padding(start = AxerSpace.l, end = AxerSpace.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AxerSpace.s)
        ) {
            Text(mime.ifBlank { "Image" }, Modifier.weight(1f), style = AxerDesign.type.label,
                color = AxerDesign.colors.inkMuted)
            Metric(dimensions)
            AxerIconButton(Icons.Outlined.ContentCopy, "Copy image", enabled = !failed,
                onClick = { scope.launch { copyImageToClipboard(bytes) } })
        }
        AxerHairline()
        if (failed) EmptyPanel("Image preview unavailable")
        else AsyncImage(
            bytes, "Captured image", Modifier.fillMaxSize().padding(12.dp),
            onSuccess = { dimensions = "${it.result.image.width} × ${it.result.image.height}" },
            onError = { failed = true }
        )
    }
}

private fun displaySize(bytes: Int): String {
    if (bytes < 1024) return "$bytes B"
    val unit = if (bytes < 1024 * 1024) 1024 else 1024 * 1024
    val tenths = (bytes * 10L + unit / 2) / unit
    return "${tenths / 10}.${tenths % 10} " + if (unit == 1024) "KiB" else "MiB"
}

// The capture format combines repeated headers. A comma in Expires is part
// of the date, so split only before the next cookie name and equals sign.
private val cookieBoundary = Regex(",\\s*(?=[^\\s,;=]+=)")

private fun headerFields(headers: Map<String, String>): List<Pair<String, String>> =
    headers.flatMap { (name, value) ->
        if (name.equals("Set-Cookie", true)) value.split(cookieBoundary).map { name to it }
        else listOf(name to value)
    }

@Composable
private fun HeaderTable(fields: List<Pair<String, String>>, cookies: Boolean = false) {
    if (fields.isEmpty()) return EmptyPanel("No headers")
    val text = remember(fields, cookies) {
        fields.joinToString("\r\n") { (key, value) -> if (cookies) "$key=$value" else "$key: $value" }
    }
    KeyValueTable(if (cookies) "Name" else "Key", fields, text, allowRaw = true)
}

@Composable
private fun KeyValueTable(
    keyLabel: String,
    fields: List<Pair<String, String>>,
    text: String = fields.joinToString("\r\n") { (key, value) -> "$key: $value" },
    allowRaw: Boolean = false,
    url: String? = null,
) {
    val palette = AxerDesign.colors
    var raw by rememberSaveable { mutableStateOf(false) }
    val divider = palette.line
    val label = AxerDesign.type.label.copy(color = palette.inkMuted)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(8.dp)) {
        // Details shares scrolling and selection across both tables.
        val standalone = constraints.hasBoundedHeight
        val nameWidth = if (standalone) {
            (maxWidth * .35f).coerceIn(96.dp, 300.dp)
        } else {
            (maxWidth * .35f).coerceIn(128.dp, 164.dp)
        }
        Column(Modifier.fillMaxWidth()) {
            DisableSelection {
                Row(
                    Modifier.fillMaxWidth().height(36.dp).background(palette.surfaceRaised).border(1.dp, divider),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!raw) {
                        Text(keyLabel, Modifier.width(nameWidth).padding(start = 10.dp), style = label)
                        VerticalDivider(color = divider)
                    }
                    Text(if (raw) "Raw" else "Value", Modifier.weight(1f).padding(start = 10.dp), style = label)
                    if (url != null) {
                        AxerIconButton(Icons.Outlined.Link, "Copy URL", onClick = { copyText(url) })
                    }
                    if (allowRaw) {
                        AxerIconButton(
                            if (raw) Icons.Outlined.TableChart else Icons.Outlined.Code,
                            if (raw) "Show as table" else "Show raw",
                            onClick = { raw = !raw }
                        )
                    }
                    AxerIconButton(Icons.Outlined.ContentCopy, "Copy all", onClick = { copyText(text) })
                }
            }
            if (raw) {
                BasicTextField(
                    value = text, onValueChange = {}, readOnly = true,
                    textStyle = AxerDesign.type.code.copy(color = palette.ink),
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp)
                )
            } else if (standalone) {
                val scroll = rememberScrollState()
                SelectionContainer(Modifier.fillMaxWidth().scrollOnSelection(scroll).verticalScroll(scroll)) {
                    TableRows(fields, nameWidth, divider)
                }
            } else TableRows(fields, nameWidth, divider)
        }
    }
}

@Composable
private fun TableRows(fields: List<Pair<String, String>>, nameWidth: Dp, divider: Color) {
    Column {
        fields.forEach { (name, value) ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                VerticalDivider(color = divider)
                TableCell(name, Modifier.width(nameWidth - 1.dp))
                VerticalDivider(color = divider)
                TableCell(value, Modifier.weight(1f))
                VerticalDivider(color = divider)
            }
            HorizontalDivider(color = divider)
        }
    }
}

@Composable
private fun TableCell(value: String, modifier: Modifier) {
    Text(
        text = value,
        modifier = modifier.padding(9.dp),
        style = AxerDesign.type.body,
        color = AxerDesign.colors.ink
    )
}
