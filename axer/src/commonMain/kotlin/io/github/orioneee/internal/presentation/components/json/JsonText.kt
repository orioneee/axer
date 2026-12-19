package io.github.orioneee.internal.presentation.components.json

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue

internal enum class JsonToken { KEY, STRING, NUMBER, LITERAL, OTHER }

/**
 * Where the tokens, lines and foldable containers of a text are. Made for text that is being
 * typed: whatever breaks the grammar is skipped, and the rest keeps its colors and folds.
 */
internal class JsonText(val text: String) {
    /** Anything else is plain text: no colors, no folds. */
    val isJson = text.firstOrNull { !it.isWhitespace() && it != '\uFEFF' }.let { it == '{' || it == '[' }

    private val tokens = IntArrayList()
    private val lineStarts = IntArrayList().apply { add(0) }

    /** Containers that span lines, by the offset of the opening bracket. */
    private val opens: IntArray
    private val closes: IntArray

    val lineCount get() = lineStarts.size
    val tokenCount get() = tokens.size / 3
    fun tokenStart(i: Int) = tokens[i * 3]
    fun tokenEnd(i: Int) = tokens[i * 3 + 1]
    fun token(i: Int) = JsonToken.entries[tokens[i * 3 + 2]]

    init {
        val containers = mutableListOf<Pair<Int, Int>>()
        val unclosed = ArrayDeque<Int>()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            val start = i
            i++
            when {
                c == '\n' -> lineStarts.add(i)
                !isJson -> Unit
                c == '"' -> {
                    i = stringEnd(i)
                    var next = i
                    while (next < text.length && text[next].isWhitespace()) next++
                    add(start, i, if (text.getOrNull(next) == ':') JsonToken.KEY else JsonToken.STRING)
                }
                c == '{' || c == '[' -> unclosed.addLast(start)
                c == '}' || c == ']' -> {
                    val open = unclosed.lastOrNull()
                    if (open != null && (text[open] == '{') == (c == '}')) {
                        unclosed.removeLast()
                        if (open < lineStarts[lineStarts.size - 1]) containers.add(open to start)
                    }
                }
                c == '-' || c in '0'..'9' -> {
                    while (i < text.length && (text[i] in '0'..'9' || text[i] in "+-.eE")) i++
                    add(start, i, JsonToken.NUMBER)
                }
                c.isLetter() -> {
                    while (i < text.length && text[i].isLetterOrDigit()) i++
                    val isLiteral = i - start in 4..5 && text.substring(start, i) in literals
                    add(start, i, if (isLiteral) JsonToken.LITERAL else JsonToken.OTHER)
                }
            }
        }
        containers.sortBy { it.first }
        opens = IntArray(containers.size) { containers[it].first }
        closes = IntArray(containers.size) { containers[it].second }
    }

    private fun add(start: Int, end: Int, token: JsonToken) {
        tokens.add(start)
        tokens.add(end)
        tokens.add(token.ordinal)
    }

    /** An unfinished string ends with its line, so that it does not recolor everything after it. */
    private fun stringEnd(from: Int): Int {
        var i = from
        while (i < text.length) {
            when (text[i]) {
                '"' -> return i + 1
                '\n' -> return i
                '\\' -> if (text.getOrNull(i + 1) != '\n') i++
            }
            i++
        }
        return text.length
    }

    fun lineAt(offset: Int): Int = lastIndexUpTo(lineStarts.size, offset) { lineStarts[it] }

    /** The container that opens on this line and closes on a later one, or -1. */
    fun foldAt(line: Int): Int {
        val index = lastIndexUpTo(opens.size, lineStarts[line] - 1) { opens[it] } + 1
        val open = opens.getOrNull(index) ?: return -1
        return if (line + 1 == lineCount || open < lineStarts[line + 1]) open else -1
    }

    /** The closing bracket of the container, or -1 when it can't be folded. */
    fun closing(open: Int): Int {
        val index = lastIndexUpTo(opens.size, open) { opens[it] }
        return if (index >= 0 && opens[index] == open) closes[index] else -1
    }

    val root get() = opens.firstOrNull() ?: -1

    /** Foldable containers right inside of [open]. */
    fun children(open: Int): List<Int> = buildList {
        val close = closing(open)
        var index = lastIndexUpTo(opens.size, open) { opens[it] } + 1
        while (index < opens.size && opens[index] < close) {
            add(opens[index])
            index = lastIndexUpTo(opens.size, closes[index]) { opens[it] } + 1
        }
    }

    /** [folds] after the text became [new]: they move along with it, and open when their insides changed. */
    fun moveFolds(folds: Set<Int>, new: String): Set<Int> {
        if (folds.isEmpty()) return folds
        val shortest = minOf(text.length, new.length)
        var prefix = 0
        while (prefix < shortest && text[prefix] == new[prefix]) prefix++
        var suffix = 0
        while (suffix < shortest - prefix && text[text.lastIndex - suffix] == new[new.lastIndex - suffix]) suffix++
        return folds.mapNotNullTo(LinkedHashSet()) { open ->
            when {
                closing(open) in 0..<prefix -> open
                open >= text.length - suffix -> open + new.length - text.length
                else -> null
            }
        }
    }

    private companion object {
        val literals = setOf("true", "false", "null")
    }
}

/** What is left of [json] on screen: the insides of [folds] give way to an ellipsis. */
internal class FoldedText(val json: JsonText, folds: Set<Int>) : OffsetMapping {
    private val starts = IntArrayList()
    private val ends = IntArrayList()

    /** How many characters are gone before each fold, and after the last one. */
    private val removed = IntArrayList().apply { add(0) }

    val text: String

    init {
        for (open in folds.sorted()) {
            val close = json.closing(open)
            // Inside of another fold, or no longer a container.
            if (close < 0 || ends.size > 0 && open < ends[ends.size - 1]) continue
            starts.add(open + 1)
            ends.add(close)
            removed.add(removed[removed.size - 1] + close - open - 1 - ELLIPSIS.length)
        }
        text = if (starts.size == 0) json.text else buildString {
            var from = 0
            for (i in 0 until starts.size) {
                append(json.text, from, starts[i])
                append(ELLIPSIS)
                from = ends[i]
            }
            append(json.text, from, json.text.length)
        }
    }

    override fun originalToTransformed(offset: Int): Int {
        val fold = lastIndexUpTo(starts.size, offset - 1) { starts[it] }
        return when {
            fold < 0 -> offset
            offset < ends[fold] -> starts[fold] - removed[fold]
            else -> offset - removed[fold + 1]
        }
    }

    override fun transformedToOriginal(offset: Int): Int {
        val fold = lastIndexUpTo(starts.size, offset - 1) { starts[it] - removed[it] }
        if (fold < 0) return offset
        val inside = offset - (starts[fold] - removed[fold])
        return when {
            inside >= ELLIPSIS.length -> offset + removed[fold + 1]
            inside * 2 < ELLIPSIS.length -> starts[fold]
            else -> ends[fold]
        }
    }

    /** Calls [block] with the source and the shown offsets of every token on screen. */
    inline fun forEachToken(block: (token: JsonToken, start: Int, end: Int) -> Unit) {
        var fold = 0
        for (i in 0 until json.tokenCount) {
            val start = json.tokenStart(i)
            while (fold < starts.size && ends[fold] <= start) fold++
            if (fold < starts.size && start >= starts[fold]) continue
            block(json.token(i), start - removed[fold], json.tokenEnd(i) - removed[fold])
        }
    }

    /** A caret that moved from [from] into a fold goes on to its other side. */
    fun skipFold(from: Int, to: Int): Int {
        val fold = lastIndexUpTo(starts.size, to - 1) { starts[it] }
        return if (fold < 0 || to >= ends[fold]) to else if (to > from) ends[fold] else starts[fold]
    }

    private companion object {
        const val ELLIPSIS = " … "
    }
}

private const val INDENT = "    "

/** [new] with the indentation a new line needs, and spaces instead of a tab. */
internal fun indented(old: TextFieldValue, new: TextFieldValue): TextFieldValue {
    val at = new.selection.start
    val isOneCharacter = new.selection.collapsed && at == old.selection.min + 1 &&
        new.text.length == old.text.length - old.selection.length + 1
    if (!isOneCharacter) return new
    fun insert(text: String, caret: Int, replaced: Int = 0) = new.copy(
        text = new.text.replaceRange(at - replaced, at, text),
        selection = TextRange(at - replaced + caret),
    )
    return when (new.text[at - 1]) {
        '\t' -> insert(INDENT, INDENT.length, replaced = 1)
        '\n' -> {
            val line = new.text.substring(new.text.lastIndexOf('\n', at - 2) + 1, at - 1)
            val indent = line.takeWhile { it == ' ' || it == '\t' }
            val opened = line.trimEnd().lastOrNull()
            when {
                opened != '{' && opened != '[' -> insert(indent, indent.length)
                // The closing bracket goes to a line of its own.
                new.text.getOrNull(at) == (if (opened == '{') '}' else ']') ->
                    insert("$indent$INDENT\n$indent", indent.length + INDENT.length)
                else -> insert(indent + INDENT, indent.length + INDENT.length)
            }
        }
        else -> new
    }
}

/** The index of the last of [size] ascending values that is not over [value], or -1. */
private inline fun lastIndexUpTo(size: Int, value: Int, at: (Int) -> Int): Int {
    var low = 0
    var high = size - 1
    while (low <= high) {
        val mid = (low + high) ushr 1
        if (at(mid) <= value) low = mid + 1 else high = mid - 1
    }
    return high
}

internal class IntArrayList {
    private var values = IntArray(16)
    var size = 0
        private set

    operator fun get(index: Int) = values[index]

    fun add(value: Int) {
        if (size == values.size) values = values.copyOf(size * 2)
        values[size++] = value
    }
}
