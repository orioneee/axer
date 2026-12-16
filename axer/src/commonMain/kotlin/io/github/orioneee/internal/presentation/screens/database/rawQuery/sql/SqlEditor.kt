package io.github.orioneee.internal.presentation.screens.database.rawQuery.sql

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.sql_kind_function
import io.github.orioneee.axer.generated.resources.sql_kind_keyword
import io.github.orioneee.axer.generated.resources.sql_kind_snippet
import io.github.orioneee.axer.generated.resources.sql_kind_table
import io.github.orioneee.internal.domain.database.Table
import io.github.orioneee.internal.presentation.design.AxerBadge
import io.github.orioneee.internal.presentation.design.AxerCodeField
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerPalette
import io.github.orioneee.internal.presentation.design.AxerRadius
import io.github.orioneee.internal.presentation.design.AxerSpace
import io.github.orioneee.internal.presentation.design.syntax
import org.jetbrains.compose.resources.stringResource

private const val MAX_SUGGESTIONS = 6

/**
 * SQL editor with highlighting and schema-aware completion.
 * While suggestions are shown, Up/Down pick, Tab/Enter accept and Esc closes them;
 * otherwise plain Enter calls [onRun] and Shift+Enter starts a new line.
 */
@Composable
internal fun SqlEditor(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    tables: List<Table>,
    onRun: () -> Unit,
    canRun: Boolean,
    placeholder: String,
    modifier: Modifier = Modifier,
    editorModifier: Modifier = Modifier,
) {
    // Suggestions open on typing and close on accept, Esc, caret moves and focus loss.
    var active by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val suggestions = remember(value.text, value.selection, tables, active, focused) {
        if (active && focused && value.selection.collapsed) {
            SqlCompletionEngine.complete(value.text, value.selection.start, tables, MAX_SUGGESTIONS)
        } else {
            emptyList()
        }
    }
    var selectedIndex by remember(suggestions) { mutableStateOf(0) }
    val palette = AxerDesign.colors
    val highlighter = remember(palette) { SqlHighlighter(palette) }

    fun accept(completion: SqlCompletion) {
        val (text, caret) = SqlCompletionEngine.apply(value.text, completion)
        onValueChange(TextFieldValue(text, TextRange(caret)))
        // A keyword like FROM leads straight into the next suggestions.
        active = completion.kind == SqlCompletionKind.KEYWORD
    }

    var fieldWidth by remember { mutableStateOf(0) }
    val density = LocalDensity.current
    val gap = with(density) { AxerSpace.xs.roundToPx() }

    // The Box is the popup's anchor: it is exactly the size of the field.
    Box(modifier) {
        AxerCodeField(
            value = value,
            onValueChange = { new ->
                when {
                    new.text != value.text -> active = true
                    new.selection != value.selection -> active = false
                }
                onValueChange(new)
            },
            placeholder = placeholder,
            visualTransformation = highlighter,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Text,
            ),
            modifier = editorModifier
                .fillMaxWidth()
                .onSizeChanged { fieldWidth = it.width }
                .onFocusChanged {
                    focused = it.isFocused
                    if (!it.isFocused) active = false
                }
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val plain = !event.isCtrlPressed && !event.isShiftPressed &&
                            !event.isAltPressed && !event.isMetaPressed
                    if (suggestions.isNotEmpty()) {
                        when {
                            event.key == Key.DirectionDown -> {
                                selectedIndex = (selectedIndex + 1) % suggestions.size
                                true
                            }

                            event.key == Key.DirectionUp -> {
                                selectedIndex = (selectedIndex - 1 + suggestions.size) % suggestions.size
                                true
                            }

                            plain && (event.key == Key.Enter || event.key == Key.NumPadEnter || event.key == Key.Tab) -> {
                                accept(suggestions[selectedIndex.coerceIn(suggestions.indices)])
                                true
                            }

                            event.key == Key.Escape -> {
                                active = false
                                true
                            }

                            else -> false
                        }
                    } else if (plain && (event.key == Key.Enter || event.key == Key.NumPadEnter) && canRun) {
                        onRun()
                        true
                    } else {
                        false
                    }
                },
        )
        // Shown over the content, not in the layout: an inline list would push everything
        // below up and down on every keystroke as it opens, closes and changes height.
        // Not focusable, so the editor keeps focus and its key handling.
        if (suggestions.isNotEmpty() && fieldWidth > 0) {
            Popup(
                popupPositionProvider = remember(gap) { BelowAnchorPositionProvider(gap) },
                onDismissRequest = { active = false },
                properties = PopupProperties(focusable = false),
            ) {
                SuggestionList(
                    suggestions = suggestions,
                    selectedIndex = selectedIndex,
                    onAccept = ::accept,
                    modifier = Modifier.width(with(density) { fieldWidth.toDp() }),
                )
            }
        }
    }
}

/** Below the anchor, left-aligned; above it when there is no room below. */
private class BelowAnchorPositionProvider(private val gap: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val below = anchorBounds.bottom + gap
        val y = if (below + popupContentSize.height <= windowSize.height) {
            below
        } else {
            (anchorBounds.top - gap - popupContentSize.height).coerceAtLeast(0)
        }
        return IntOffset(anchorBounds.left, y)
    }
}

@Composable
private fun SuggestionList(
    suggestions: List<SqlCompletion>,
    selectedIndex: Int,
    onAccept: (SqlCompletion) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AxerDesign.colors
    val type = AxerDesign.type
    val shape = RoundedCornerShape(AxerRadius.m)
    val multipleTables = suggestions.mapNotNull { it.table }.distinct().size > 1
    Column(
        modifier
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.line, shape)
            .padding(vertical = AxerSpace.xxs)
    ) {
        suggestions.forEachIndexed { index, suggestion ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AxerSpace.s),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp)
                    .background(if (index == selectedIndex) colors.surfaceRaised else Color.Transparent)
                    // A tap, not a click: the editor must keep focus.
                    .pointerInput(suggestion) { detectTapGestures { onAccept(suggestion) } }
                    .padding(horizontal = AxerSpace.m),
            ) {
                Box(Modifier.width(20.dp), contentAlignment = Alignment.Center) {
                    AxerBadge(text = suggestion.kind.letter(), color = suggestion.kind.color(colors))
                }
                Text(
                    text = suggestion.label,
                    style = type.code,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = suggestion.detailText(multipleTables),
                    style = type.meta,
                    color = colors.inkFaint,
                    maxLines = 1,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}

@Composable
private fun SqlCompletion.detailText(withTable: Boolean): String = when (kind) {
    SqlCompletionKind.COLUMN -> listOfNotNull(detail, table?.takeIf { withTable }).joinToString(" · ")
    SqlCompletionKind.TABLE -> stringResource(Res.string.sql_kind_table)
    SqlCompletionKind.FUNCTION -> stringResource(Res.string.sql_kind_function)
    SqlCompletionKind.KEYWORD -> stringResource(Res.string.sql_kind_keyword)
    SqlCompletionKind.SNIPPET -> stringResource(Res.string.sql_kind_snippet)
}

private fun SqlCompletionKind.letter(): String = when (this) {
    SqlCompletionKind.KEYWORD -> "K"
    SqlCompletionKind.TABLE -> "T"
    SqlCompletionKind.COLUMN -> "C"
    SqlCompletionKind.FUNCTION -> "f"
    SqlCompletionKind.SNIPPET -> "S"
}

private fun SqlCompletionKind.color(palette: AxerPalette): Color = when (this) {
    SqlCompletionKind.KEYWORD -> palette.inkMuted
    SqlCompletionKind.TABLE -> palette.accent
    SqlCompletionKind.COLUMN -> palette.success
    SqlCompletionKind.FUNCTION -> palette.warning
    SqlCompletionKind.SNIPPET -> palette.redirect
}

/** Colours keywords, strings, numbers and comments; offsets are unchanged. */
private class SqlHighlighter(private val palette: AxerPalette) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val syntax = palette.syntax
        val highlighted = buildAnnotatedString {
            append(text.text)
            for (token in SqlTokenizer.tokenize(text.text)) {
                val color = when (token.type) {
                    SqlTokenType.KEYWORD -> palette.accent
                    SqlTokenType.STRING -> syntax.string
                    SqlTokenType.NUMBER -> syntax.number
                    SqlTokenType.COMMENT -> palette.inkFaint
                    else -> null
                } ?: continue
                addStyle(SpanStyle(color = color), token.start, token.end)
            }
        }
        return TransformedText(highlighted, OffsetMapping.Identity)
    }

    override fun equals(other: Any?): Boolean = other is SqlHighlighter && other.palette == palette
    override fun hashCode(): Int = palette.hashCode()
}
