package io.github.orioneee.internal.presentation.screens.requests.details

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.WrapText
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.UnfoldLess
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import io.github.orioneee.internal.presentation.components.PlatformHorizontalScrollBar
import io.github.orioneee.internal.presentation.components.PlatformVerticalScrollBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun TextInspector(bytes: ByteArray?, error: String?, mime: String, jsonHint: Boolean = false) {
    var raw by rememberSaveable { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    val colors = MaterialTheme.colorScheme
    val document by key(bytes, error, raw, mime, jsonHint) {
        produceState<InspectorDocument?>(null) {
            value = withContext(Dispatchers.Default) {
                val text = error ?: requireNotNull(bytes).decodeToString()
                inspectText(text, raw || error != null, jsonHint || mime.contains("json"))
            }
        }
    }
    val doc = document
    if (doc == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }

    var collapsed by remember(doc) { mutableStateOf(emptySet<Int>()) }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var wrap by rememberSaveable { mutableStateOf(true) }
    val horizontal = rememberScrollState()
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val charWidth = remember(measurer, density) {
        measurer.measure("0".repeat(100), TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp,
            letterSpacing = 0.sp), softWrap = false).size.width / 100f
    }
    val matches by produceState(emptyList<LineMatch>(), doc, query) {
        value = emptyList()
        val needle = query
        if (needle.isNotEmpty()) {
            delay(120)
            value = withContext(Dispatchers.Default) {
                doc.find(needle)
            }
        }
    }
    var hit by remember(matches) { mutableIntStateOf(0) }
    val active = matches.getOrNull(hit)?.row
    val visible = remember(doc, collapsed, query.isEmpty()) {
        if (collapsed.isEmpty() || query.isNotEmpty()) null else FoldedRows(doc, collapsed)
    }
    LaunchedEffect(active, query, wrap) {
        if (active == null) {
            if (query.isEmpty()) horizontal.scrollTo(0)
            return@LaunchedEffect
        }
        list.scrollToItem(active)
        if (!wrap) {
            val line = doc.lines[active]
            val at = line.text.indexOf(query, ignoreCase = true).coerceAtLeast(0)
            horizontal.scrollTo(((at - 12).coerceAtLeast(0) * charWidth).toInt())
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (searching) {
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { focus.requestFocus() }
                BasicTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp).focusRequester(focus),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
                    cursorBrush = SolidColor(colors.primary),
                    decorationBox = { inner ->
                        if (query.isEmpty()) Text("Find", color = colors.onSurfaceVariant)
                        inner()
                    }
                )
                Text(if (active == null) "0/0" else "${hit + 1}/${matches.size}",
                    style = MaterialTheme.typography.labelSmall)
                IconButton(enabled = matches.isNotEmpty(), onClick = {
                    hit = (hit + matches.size - 1) % matches.size
                }) { Icon(Icons.Default.KeyboardArrowUp, "Previous matching line") }
                IconButton(enabled = matches.isNotEmpty(), onClick = {
                    hit = (hit + 1) % matches.size
                }) { Icon(Icons.Default.KeyboardArrowDown, "Next matching line") }
                IconButton(onClick = { query = ""; searching = false }) {
                    Icon(Icons.Default.Close, "Close search")
                }
            } else {
                if (doc.formatted || raw) {
                    var open by remember { mutableStateOf(false) }
                    Box {
                        Row(
                            Modifier.background(colors.onSurface.copy(alpha = .055f), MaterialTheme.shapes.extraSmall)
                                .clickable { open = true }.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (raw) "Raw" else "{ }  JSON", style = MaterialTheme.typography.bodySmall)
                            Icon(Icons.Outlined.KeyboardArrowDown, "Format", Modifier.size(16.dp))
                        }
                        DropdownMenu(open, onDismissRequest = { open = false }) {
                            DropdownMenuItem(text = { Text("JSON") }, onClick = { raw = false; open = false })
                            DropdownMenuItem(text = { Text("Raw") }, onClick = { raw = true; open = false })
                        }
                    }
                    Spacer(Modifier.weight(1f))
                } else {
                    Text(mime.ifBlank { "Text" }, Modifier.weight(1f), maxLines = 1,
                        overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                }
                IconToggleButton(checked = wrap, onCheckedChange = { wrap = it }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.AutoMirrored.Outlined.WrapText, "Wrap lines", Modifier.size(18.dp))
                }
                if (doc.formatted && doc.closingLine(0) > 0) {
                    IconButton(modifier = Modifier.size(36.dp), onClick = {
                        if (collapsed.isNotEmpty()) {
                            collapsed = emptySet()
                        } else {
                            scope.launch {
                                collapsed = withContext(Dispatchers.Default) {
                                    doc.lines.indices.filterTo(mutableSetOf()) {
                                        doc.depth(it) == 1 && doc.closingLine(it) > it
                                    }.ifEmpty { setOf(0) }
                                }
                                list.scrollToItem(0)
                            }
                        }
                    }) {
                        if (collapsed.isEmpty()) Icon(Icons.Outlined.UnfoldLess, "Fold", Modifier.size(18.dp))
                        else Icon(Icons.Outlined.UnfoldMore, "Expand", Modifier.size(18.dp))
                    }
                }
                IconButton(modifier = Modifier.size(36.dp), onClick = { searching = true }) {
                    Icon(Icons.Outlined.Search, "Search", Modifier.size(18.dp))
                }
                IconButton(modifier = Modifier.size(36.dp), onClick = { clipboard.setText(AnnotatedString(doc.source)) }) {
                    Icon(Icons.Outlined.ContentCopy, "Copy original", Modifier.size(19.dp))
                }
            }
        }
        doc.notice?.let {
            Text(it, Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        }
        HorizontalDivider(color = colors.outline.copy(alpha = .2f))
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val gutterWidth = if (doc.formatted) 62.dp else 46.dp
            val indent = with(density) { (charWidth * 4).toDp() }
            val dark = colors.surface.luminance() < .5f
            val paper = colors.surface
            val rule = colors.onSurface.copy(alpha = .15f)
            val columns = with(density) { ((maxWidth - gutterWidth - 16.dp).toPx() / charWidth).toInt() }
            val maxDepth = (columns / 8).coerceIn(1, 16)
            val pins = remember(doc, visible) { SelectionPins() }
            val codeWidth = with(density) { (doc.columns * charWidth).toDp() }
            val width = if (wrap) maxWidth else maxOf(maxWidth, gutterWidth + codeWidth + 18.dp)
            val scroll = if (wrap) Modifier else Modifier.horizontalScroll(horizontal)
            SelectionContainer(Modifier.fillMaxSize().background(paper).scrollOnSelection(list, pins).then(scroll)) {
                LazyColumn(Modifier.width(width).fillMaxHeight(), state = list, contentPadding = PaddingValues(vertical = 6.dp)) {
                    items(visible?.size ?: doc.lines.size, key = { visible?.get(it) ?: it }) { position ->
                        pins.Track(position)
                        val index = visible?.get(position) ?: position
                        val line = remember(doc, index) { doc.lines[index] }
                        val folded = query.isEmpty() && index in collapsed
                        val suffix = if (folded) " … " + doc.lines[line.closingLine].text else ""
                        Row(
                            Modifier.fillMaxWidth().background(
                                if (index == active) colors.primary.copy(alpha = .13f) else Color.Transparent
                            ).padding(end = 12.dp)
                        ) {
                            androidx.compose.foundation.text.selection.DisableSelection {
                                val foldable = line.closingLine > index && query.isEmpty()
                                val gutter = if (foldable) Modifier.clickable {
                                    collapsed = if (folded) collapsed - index else collapsed + index
                                } else Modifier
                                Row(
                                    gutter.width(gutterWidth).zIndex(1f)
                                        .offset { IntOffset(if (wrap) 0 else horizontal.value, 0) }
                                        .background(paper),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        if (line.continuation) "" else "${doc.lineNumber(index)}",
                                        Modifier.weight(1f), color = if (dark) colors.onSurfaceVariant else Color(0xFF217DA1),
                                        fontFamily = FontFamily.Monospace, fontSize = 12.sp,
                                        lineHeight = 18.sp, textAlign = TextAlign.End, maxLines = 1
                                    )
                                    Text(
                                        when { !foldable -> ""; folded -> "▸"; else -> "▾" },
                                        Modifier.width(20.dp), color = colors.primary,
                                        fontSize = 12.sp, lineHeight = 18.sp, textAlign = TextAlign.Center
                                    )
                                }
                            }
                            val depth = line.depth.coerceAtMost(maxDepth)
                            val separateValue = doc.formatted && wrap && line.valueStart > 0 &&
                                line.text.length + depth * 4 > columns && line.closingLine < 0
                            val styled = remember(line, suffix, query, dark, colors, separateValue) {
                                buildAnnotatedString {
                                    append(line.text)
                                    if (separateValue) {
                                        // Wrap under the key without inserting a newline into the clipboard.
                                        addStyle(ParagraphStyle(textIndent = TextIndent(29.sp, 29.sp)),
                                            line.valueStart, line.text.length)
                                    }
                                    append(suffix)
                                    if (doc.formatted) {
                                        val start = line.valueStart
                                        if (start > 0) addStyle(
                                            SpanStyle(color = if (dark) Color(0xFFFFA09C) else Color(0xFFB52020)),
                                            0, start - 2
                                        )
                                        val tint = when (if (line.continuation) '"' else line.text.getOrNull(start)) {
                                            '"' -> if (dark) Color(0xFF9DC5FF) else Color(0xFF064CB7)
                                            in '0'..'9', '-' -> if (dark) Color(0xFF9DE0AE) else Color(0xFF11703A)
                                            't', 'f', 'n' -> if (dark) Color(0xFFDAB2FF) else Color(0xFF7836A5)
                                            else -> colors.onSurfaceVariant
                                        }
                                        addStyle(SpanStyle(color = tint), start, if (line.text.endsWith(',')) length - 1 else length)
                                    }
                                    if (query.isNotEmpty()) {
                                        var at = line.text.indexOf(query, ignoreCase = true)
                                        while (at >= 0) {
                                            addStyle(SpanStyle(background = Color(0xFFFFD469), color = Color.Black),
                                                at, at + query.length)
                                            at = line.text.indexOf(query, at + query.length, ignoreCase = true)
                                        }
                                    }
                                }
                            }
                            val extra = if (line.continuation && doc.formatted && wrap) 1 else 0
                            Text(
                                styled,
                                modifier = Modifier.weight(1f).drawBehind {
                                    if (depth > 0) drawLine(rule, Offset.Zero, Offset(0f, size.height), 1.dp.toPx())
                                }.padding(start = indent * (depth + extra)),
                                style = TextStyle(
                                    color = colors.onSurface, fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp, lineHeight = 18.sp, letterSpacing = 0.sp,
                                )
                            )
                        }
                    }
                }
            }
            PlatformVerticalScrollBar(list)
            if (!wrap) Box(Modifier.align(Alignment.BottomCenter)) {
                PlatformHorizontalScrollBar(horizontal)
            }
        }
    }
}
