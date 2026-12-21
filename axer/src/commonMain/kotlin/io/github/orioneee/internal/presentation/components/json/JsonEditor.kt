package io.github.orioneee.internal.presentation.components.json

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.outlined.WrapText
import androidx.compose.material.icons.outlined.CloseFullscreen
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.UnfoldLess
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.orioneee.internal.presentation.components.PlatformHorizontalScrollBar
import io.github.orioneee.internal.presentation.components.PlatformVerticalScrollBar
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerHairline
import io.github.orioneee.internal.presentation.design.AxerIconButton
import io.github.orioneee.internal.presentation.design.AxerPalette
import io.github.orioneee.internal.presentation.design.AxerRadius
import io.github.orioneee.internal.presentation.design.AxerSpace
import io.github.orioneee.internal.presentation.design.syntax
import io.github.orioneee.internal.presentation.screens.requests.details.FindBar
import io.github.orioneee.internal.presentation.screens.requests.details.jsonErrorAt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import io.github.orioneee.internal.utils.copyText

/** A text field lays out all of its text on every key, so larger containers open with their children folded. */
private const val LARGE = 30_000

/** Colors are most of what the layout costs: with more text than this on screen, every key would wait for them. */
private const val MAX_COLORED = 60_000

private const val MAX_UNFOLDED = 300_000

/** The text being edited and how it is shown. It owns the text: [onTextChange] only reports it. */
@Stable
internal class JsonEditorState(initial: String, private val onTextChange: (String) -> Unit) {
    var value by mutableStateOf(TextFieldValue(initial))
        private set
    var json by mutableStateOf(JsonText(initial))
        private set
    var folds by mutableStateOf(foldsFor(json))
        private set
    val shown by derivedStateOf { FoldedText(json, folds) }

    /** Wrapped lines start at the left edge, which breaks the look of JSON, unless all of it is one line. */
    var wrap by mutableStateOf(!json.isJson || json.text.length / json.lineCount > 1000)
    val vertical = ScrollState(0)
    val horizontal = ScrollState(0)
    var layout by mutableStateOf<TextLayoutResult?>(null)

    var matches by mutableStateOf(emptyList<Int>())
        private set
    var hit by mutableIntStateOf(0)
        private set
    var query = ""
        private set

    /** The match to scroll to. */
    var target by mutableStateOf<TextRange?>(null)

    private fun foldsFor(json: JsonText) = if (json.text.length > LARGE) json.children(json.root).toSet() else emptySet()

    fun edit(new: TextFieldValue) {
        val old = value
        if (new.text == old.text) {
            val end = shown.skipFold(old.selection.end, new.selection.end)
            val start = if (new.selection.collapsed) end else new.selection.start
            value = new.copy(selection = TextRange(start, end))
            return
        }
        val next = indented(old, new)
        folds = json.moveFolds(folds, next.text)
        json = JsonText(next.text)
        value = next
        onTextChange(next.text)
    }

    fun format() {
        val text = prettyJson(json.text)
        if (text == json.text) return
        json = JsonText(text)
        folds = foldsFor(json)
        value = TextFieldValue(text)
        onTextChange(text)
    }

    fun toggleFold(open: Int) {
        if (open in folds) unfold(open) else folds = folds + open
    }

    private fun unfold(open: Int) {
        val isLarge = json.closing(open) - open > LARGE
        folds = if (isLarge) folds - open + json.children(open) else folds - open
    }

    fun foldAll() {
        folds = json.children(json.root).ifEmpty { listOf(json.root) }.toSet()
    }

    val canUnfoldAll get() = json.text.length <= MAX_UNFOLDED

    fun unfoldAll() {
        folds = emptySet()
    }

    suspend fun find(query: String) {
        val isNew = query != this.query
        val text = json.text
        val found = if (query.isEmpty()) emptyList() else {
            delay(120)
            withContext(Dispatchers.Default) {
                generateSequence(text.indexOf(query, ignoreCase = true)) { text.indexOf(query, it + query.length, ignoreCase = true) }
                    .takeWhile { it >= 0 }.toList()
            }
        }
        this.query = query
        matches = found
        hit = if (isNew) 0 else hit.coerceIn(0, maxOf(0, found.lastIndex))
        // Not while typing in the text: that would take the caret away.
        if (isNew) showMatch(0)
    }

    fun showMatch(index: Int) {
        val start = matches.getOrNull(index) ?: return
        hit = index
        while (true) unfold(folds.firstOrNull { it < start && start < json.closing(it) } ?: break)
        target = TextRange(start, start + query.length)
    }
}

private val pretty = Json { prettyPrint = true }

/** [text] itself when it is not JSON. */
internal fun prettyJson(text: String): String = runCatching {
    if (text.trimStart().firstOrNull() !in listOf('{', '[')) return text
    pretty.encodeToString(JsonElement.serializer(), pretty.parseToJsonElement(text))
}.getOrDefault(text)

/** The body viewer of a request, for text that can be changed. */
@Composable
internal fun JsonEditor(state: JsonEditorState, maxHeight: Int = 480) {
    var isFull by rememberSaveable { mutableStateOf(false) }
    var height by remember { mutableIntStateOf(0) }
    val colors = AxerDesign.colors
    if (isFull) {
        // Holds the place, so the page under the dialog does not move.
        Spacer(Modifier.height(with(LocalDensity.current) { height.toDp() }))
        Dialog(onDismissRequest = { isFull = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Editor(state, isFull = true, onFull = { isFull = false }, Modifier.fillMaxSize().background(colors.surface).imePadding())
        }
    } else {
        val shape = RoundedCornerShape(AxerRadius.m)
        Editor(
            state, isFull = false, onFull = { isFull = true },
            Modifier.fillMaxWidth().heightIn(max = maxHeight.dp).onSizeChanged { height = it.height }
                .clip(shape).background(colors.surface).border(1.dp, colors.line, shape),
        )
    }
}

@Composable
private fun Editor(state: JsonEditorState, isFull: Boolean, onFull: () -> Unit, modifier: Modifier) {
    val error by produceState(-1, state.json) {
        delay(300)
        value = withContext(Dispatchers.Default) { if (state.json.isJson) jsonErrorAt(state.json.text) ?: -1 else -1 }
    }
    val errorLine = if (error in 0..state.json.text.length) state.json.lineAt(error) else -1
    Column(modifier) {
        Toolbar(state, errorLine, isFull, onFull)
        AxerHairline()
        TextArea(state, errorLine, Modifier.weight(1f, fill = isFull))
    }
}

@Composable
private fun Toolbar(state: JsonEditorState, errorLine: Int, isFull: Boolean, onFull: () -> Unit) {
    val colors = AxerDesign.colors
    var isSearching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(query, state.json) { state.find(query) }
    Row(
        Modifier.fillMaxWidth().height(44.dp).padding(start = AxerSpace.m, end = AxerSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isSearching) {
            FindBar(
                query = query,
                onQueryChange = { query = it },
                hit = state.hit,
                count = state.matches.size,
                onShow = state::showMatch,
                onClose = { query = ""; isSearching = false },
            )
        } else {
            Text(
                text = when {
                    errorLine >= 0 -> "Invalid JSON: line ${errorLine + 1}"
                    state.json.isJson -> "JSON"
                    else -> "Text"
                },
                modifier = Modifier.weight(1f),
                style = AxerDesign.type.label,
                color = if (errorLine >= 0) colors.danger else colors.inkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (state.json.isJson) {
                AxerIconButton(Icons.AutoMirrored.Outlined.FormatIndentIncrease, "Format", enabled = errorLine < 0, onClick = state::format)
            }
            AxerIconButton(
                Icons.AutoMirrored.Outlined.WrapText, if (state.wrap) "Don’t wrap lines" else "Wrap lines",
                onClick = { state.wrap = !state.wrap }, tint = if (state.wrap) colors.accent else colors.inkMuted,
            )
            if (state.json.root >= 0) {
                val isFolded = state.folds.isNotEmpty()
                AxerIconButton(
                    if (isFolded) Icons.Outlined.UnfoldMore else Icons.Outlined.UnfoldLess, if (isFolded) "Expand" else "Fold",
                    onClick = if (isFolded) state::unfoldAll else state::foldAll,
                    enabled = !isFolded || state.canUnfoldAll,
                )
            }
            AxerIconButton(Icons.Outlined.Search, "Find", onClick = { isSearching = true })
            AxerIconButton(Icons.Outlined.ContentCopy, "Copy", onClick = { copyText(state.json.text) })
        }
        AxerIconButton(
            if (isFull) Icons.Outlined.CloseFullscreen else Icons.Outlined.OpenInFull, if (isFull) "Exit full screen" else "Full screen",
            onClick = onFull,
        )
    }
}

@Composable
private fun TextArea(state: JsonEditorState, errorLine: Int, modifier: Modifier) {
    val colors = AxerDesign.colors
    val style = AxerDesign.type.code.copy(letterSpacing = 0.sp)
    val measurer = rememberTextMeasurer(cacheSize = 128)
    val density = LocalDensity.current
    val gutter = if (state.json.isJson) 62.dp else 46.dp
    val foldWidth = if (state.json.isJson) 20.dp else 8.dp
    val padding = with(density) { 6.dp.roundToPx() }

    BoxWithConstraints(
        modifier.fillMaxWidth().clipToBounds().pointerInput(state, gutter) {
            detectTapGestures { tap ->
                if (tap.x > gutter.toPx()) return@detectTapGestures
                state.forEachLine(tap.y, tap.y, padding) { line, _ ->
                    state.json.foldAt(line).takeIf { it >= 0 }?.let(state::toggleFold)
                }
            }
        }
    ) {
        val viewport = constraints.maxHeight
        // All of the empty space takes the focus.
        val minHeight = if (constraints.hasFixedHeight) maxHeight else 96.dp
        LaunchedEffect(state.target) {
            val target = state.target ?: return@LaunchedEffect
            // The folds may have just opened: wait for the text to be laid out without them.
            val layout = snapshotFlow { state.currentLayout() }.first { it != null } ?: return@LaunchedEffect
            val caret = layout.getCursorRect(state.shown.originalToTransformed(target.start))
            state.vertical.scrollTo((caret.top - viewport / 3).toInt())
            state.horizontal.scrollTo((caret.left - with(density) { 80.dp.toPx() }).toInt())
            state.target = null
        }
        Row(Modifier.fillMaxWidth().verticalScroll(state.vertical)) {
            Spacer(Modifier.width(gutter))
            Box(Modifier.weight(1f).then(if (state.wrap) Modifier else Modifier.horizontalScroll(state.horizontal))) {
                val transformation = remember(state.shown, colors) { JsonTransformation(state.shown, colors) }
                BasicTextField(
                    value = state.value,
                    onValueChange = state::edit,
                    textStyle = style.copy(color = if (state.json.isJson) colors.inkMuted else colors.ink),
                    cursorBrush = SolidColor(colors.accent),
                    visualTransformation = transformation,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
                    onTextLayout = { state.layout = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = minHeight)
                        .padding(start = AxerSpace.s, end = 12.dp, top = 6.dp, bottom = 6.dp)
                        .drawBehind {
                            state.forEachMatch(viewport) { path, isCurrent ->
                                drawPath(path, if (isCurrent) colors.accent.copy(alpha = .55f) else colors.syntax.match.copy(alpha = .3f))
                            }
                        },
                )
            }
        }
        // As high as the viewport, not the text: only the lines on screen are drawn.
        Canvas(Modifier.matchParentSize()) {
            val right = gutter.toPx()
            val numbersEnd = right - foldWidth.toPx()
            fun draw(text: String, color: Color, baseline: Float, x: (width: Int) -> Float) {
                val measured = measurer.measure(text, style.copy(color = color), softWrap = false)
                drawText(measured, topLeft = Offset(x(measured.size.width), baseline - measured.firstBaseline))
            }
            state.forEachLine(0f, size.height, padding) { line, baseline ->
                draw("${line + 1}", if (line == errorLine) colors.danger else colors.inkFaint, baseline) { numbersEnd - it }
                val fold = state.json.foldAt(line)
                if (fold >= 0) drawFoldArrow(
                    Offset(numbersEnd + foldWidth.toPx() / 2, baseline - style.fontSize.toPx() * .35f),
                    fold in state.folds, colors.inkMuted,
                )
            }
            drawLine(colors.line, Offset(right, 0f), Offset(right, size.height), 1.dp.toPx())
        }
        PlatformVerticalScrollBar(state.vertical)
        if (!state.wrap) Box(Modifier.align(Alignment.BottomCenter).padding(start = gutter)) {
            PlatformHorizontalScrollBar(state.horizontal)
        }
    }
}

internal fun DrawScope.drawFoldArrow(center: Offset, isFolded: Boolean, color: Color) {
    val half = 3.dp.toPx()
    val depth = 2.dp.toPx()
    drawPath(Path().apply {
        if (isFolded) {
            moveTo(center.x - depth, center.y - half)
            lineTo(center.x + depth, center.y)
            lineTo(center.x - depth, center.y + half)
        } else {
            moveTo(center.x - half, center.y - depth)
            lineTo(center.x + half, center.y - depth)
            lineTo(center.x, center.y + depth)
        }
        close()
    }, color)
}

/** Null while the text on screen is still the previous one. */
private fun JsonEditorState.currentLayout(): TextLayoutResult? =
    layout?.takeIf { it.layoutInput.text.length == shown.text.length }

/** Calls [block] with each line of the source that starts between two heights of the viewport, and its baseline there. */
private inline fun JsonEditorState.forEachLine(from: Float, to: Float, padding: Int, block: (line: Int, baseline: Float) -> Unit) {
    val layout = currentLayout() ?: return
    val top = padding - vertical.value
    var row = layout.getLineForVerticalPosition((from - top).coerceAtLeast(0f))
    while (row < layout.lineCount) {
        if (layout.getLineTop(row) + top > to) return
        val start = layout.getLineStart(row)
        if (start == 0 || shown.text[start - 1] == '\n') block(json.lineAt(shown.transformedToOriginal(start)), layout.getLineBaseline(row) + top)
        row++
    }
}

private inline fun JsonEditorState.forEachMatch(viewport: Int, block: (path: Path, isCurrent: Boolean) -> Unit) {
    if (matches.isEmpty()) return
    val layout = currentLayout() ?: return
    val first = layout.getLineStart(layout.getLineForVerticalPosition(vertical.value.toFloat()))
    val last = layout.getLineEnd(layout.getLineForVerticalPosition(vertical.value.toFloat() + viewport))
    var i = matches.binarySearch(shown.transformedToOriginal(first)).let { if (it < 0) -it - 1 else it }
    while (i < matches.size) {
        val start = shown.originalToTransformed(matches[i])
        if (start > last) return
        val end = shown.originalToTransformed(matches[i] + query.length)
        if (end > start && end <= shown.text.length) block(layout.getPathForRange(start, end), i == hit)
        i++
    }
}

private class JsonTransformation(private val shown: FoldedText, palette: AxerPalette) : VisualTransformation {
    private val result = TransformedText(
        text = buildAnnotatedString {
            append(shown.text)
            val syntax = palette.syntax
            val styles = JsonToken.entries.map {
                SpanStyle(
                    color = when (it) {
                        JsonToken.KEY -> syntax.key
                        JsonToken.STRING -> syntax.string
                        JsonToken.NUMBER -> syntax.number
                        JsonToken.LITERAL -> syntax.literal
                        JsonToken.OTHER -> palette.ink
                    }
                )
            }
            if (shown.text.length <= MAX_COLORED) {
                shown.forEachToken { token, start, end -> addStyle(styles[token.ordinal], start, end) }
            }
        },
        offsetMapping = shown,
    )

    override fun filter(text: AnnotatedString): TransformedText =
        if (text.text == shown.json.text) result else TransformedText(text, OffsetMapping.Identity)
}
