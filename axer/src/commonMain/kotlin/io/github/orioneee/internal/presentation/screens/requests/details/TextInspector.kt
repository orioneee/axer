package io.github.orioneee.internal.presentation.screens.requests.details

import androidx.compose.foundation.layout.height
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerHairline
import io.github.orioneee.internal.presentation.design.AxerIconButton
import io.github.orioneee.internal.presentation.design.AxerLoading
import io.github.orioneee.internal.presentation.design.AxerSegmented
import io.github.orioneee.internal.presentation.design.AxerSpace
import io.github.orioneee.internal.presentation.design.syntax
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
    val palette = AxerDesign.colors
    val codeStyle = AxerDesign.type.code.copy(letterSpacing = 0.sp)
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
        AxerLoading()
        return
    }

    var collapsed by remember(doc) { mutableStateOf(emptySet<Int>()) }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var wrap by rememberSaveable { mutableStateOf(true) }
    val horizontal = rememberScrollState()
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val charWidth = remember(measurer, density, codeStyle) {
        measurer.measure("0".repeat(100), codeStyle, softWrap = false).size.width / 100f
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
        Row(
            Modifier.fillMaxWidth().height(44.dp).padding(start = AxerSpace.m, end = AxerSpace.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (searching) {
                FindBar(
                    query = query,
                    onQueryChange = { query = it },
                    hit = hit,
                    count = matches.size,
                    onShow = { hit = it },
                    onClose = { query = ""; searching = false },
                )
            } else {
                if (doc.formatted || raw) {
                    AxerSegmented(
                        options = listOf("JSON", "Raw"),
                        selectedIndex = if (raw) 1 else 0,
                        onSelect = { raw = it == 1 },
                    )
                    Spacer(Modifier.weight(1f))
                } else {
                    Text(mime.ifBlank { "Text" }, Modifier.weight(1f), maxLines = 1,
                        overflow = TextOverflow.Ellipsis, style = AxerDesign.type.label, color = palette.inkMuted)
                }
                AxerIconButton(
                    Icons.AutoMirrored.Outlined.WrapText, if (wrap) "Don’t wrap lines" else "Wrap lines",
                    onClick = { wrap = !wrap }, tint = if (wrap) palette.accent else palette.inkMuted
                )
                if (doc.formatted && doc.closingLine(0) > 0) {
                    AxerIconButton(
                        if (collapsed.isEmpty()) Icons.Outlined.UnfoldLess else Icons.Outlined.UnfoldMore,
                        if (collapsed.isEmpty()) "Fold" else "Expand",
                        onClick = {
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
                    })
                }
                AxerIconButton(Icons.Outlined.Search, "Find", onClick = { searching = true })
                AxerIconButton(Icons.Outlined.ContentCopy, "Copy original", onClick = {
                    clipboard.setText(AnnotatedString(doc.source))
                })
            }
        }
        doc.notice?.let {
            Text(it, Modifier.padding(horizontal = AxerSpace.l, vertical = AxerSpace.xs),
                style = AxerDesign.type.meta, color = palette.inkMuted)
        }
        AxerHairline()
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val gutterWidth = if (doc.formatted) 62.dp else 46.dp
            val indent = with(density) { (charWidth * 4).toDp() }
            val dark = colors.surface.luminance() < .5f
            val paper = colors.surface
            val rule = palette.line
            val syntax = palette.syntax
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
                                        Modifier.weight(1f), color = palette.inkFaint,
                                        style = codeStyle, textAlign = TextAlign.End, maxLines = 1
                                    )
                                    Text(
                                        when { !foldable -> ""; folded -> "▸"; else -> "▾" },
                                        Modifier.width(20.dp), color = palette.inkMuted,
                                        style = codeStyle, textAlign = TextAlign.Center
                                    )
                                }
                            }
                            val depth = line.depth.coerceAtMost(maxDepth)
                            val separateValue = doc.formatted && wrap && line.valueStart > 0 &&
                                line.text.length + depth * 4 > columns && line.closingLine < 0
                            val styled = remember(line, suffix, query, syntax, palette, separateValue) {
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
                                            SpanStyle(color = syntax.key),
                                            0, start - 2
                                        )
                                        val tint = when (if (line.continuation) '"' else line.text.getOrNull(start)) {
                                            '"' -> syntax.string
                                            in '0'..'9', '-' -> syntax.number
                                            't', 'f', 'n' -> syntax.literal
                                            else -> palette.inkMuted
                                        }
                                        addStyle(SpanStyle(color = tint), start, if (line.text.endsWith(',')) length - 1 else length)
                                    }
                                    if (query.isNotEmpty()) {
                                        var at = line.text.indexOf(query, ignoreCase = true)
                                        while (at >= 0) {
                                            addStyle(SpanStyle(background = syntax.match, color = syntax.onMatch),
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
                                style = codeStyle.copy(color = palette.ink)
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

@Composable
internal fun RowScope.FindBar(
    query: String,
    onQueryChange: (String) -> Unit,
    hit: Int,
    count: Int,
    onShow: (hit: Int) -> Unit,
    onClose: () -> Unit,
) {
    val palette = AxerDesign.colors
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Icon(Icons.Outlined.Search, null, Modifier.size(16.dp), tint = palette.inkFaint)
    BasicTextField(
        value = query, onValueChange = onQueryChange, singleLine = true,
        modifier = Modifier.weight(1f).padding(horizontal = AxerSpace.s).focusRequester(focus),
        textStyle = AxerDesign.type.body.copy(color = palette.ink),
        cursorBrush = SolidColor(palette.accent),
        decorationBox = { inner ->
            if (query.isEmpty()) Text("Find", style = AxerDesign.type.body, color = palette.inkFaint)
            inner()
        }
    )
    Text(if (count == 0) "0/0" else "${hit + 1}/$count",
        style = AxerDesign.type.numeric, color = palette.inkMuted)
    AxerIconButton(Icons.Default.KeyboardArrowUp, "Previous match", enabled = count > 0, onClick = {
        onShow((hit + count - 1) % count)
    })
    AxerIconButton(Icons.Default.KeyboardArrowDown, "Next match", enabled = count > 0, onClick = {
        onShow((hit + 1) % count)
    })
    AxerIconButton(Icons.Default.Close, "Close search", onClick = onClose)
}
