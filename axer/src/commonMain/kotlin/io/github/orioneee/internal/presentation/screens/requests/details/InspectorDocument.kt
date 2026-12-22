package io.github.orioneee.internal.presentation.screens.requests.details

import io.github.orioneee.internal.utils.pauseForUi

internal class InspectorLine(
    val text: String,
    val depth: Int = 0,
    val valueStart: Int = 0,
    val closingLine: Int = -1,
    val continuation: Boolean = false,
)

internal class InspectorDocument(
    val source: String,
    val lines: List<InspectorLine>,
    val notice: String? = null,
) {
    val formatted get() = lines is JsonRows
    fun closingLine(index: Int) = (lines as? JsonRows)?.closing(index) ?: -1
    fun lineNumber(index: Int) = (lines as? JsonRows)?.number(index) ?: index + 1
    fun depth(index: Int) = (lines as? JsonRows)?.depth(index) ?: 0
    val columns = (lines as? JsonRows)?.columns ?: (lines.maxOfOrNull { it.text.length } ?: 0)

    // Return the first matching offset for each matching line, including hidden text.
    suspend fun find(query: String): List<LineMatch> {
        val result = mutableListOf<LineMatch>()
        for (i in lines.indices) {
            if (i % 256 == 0) pauseForUi()
            val offset = if (lines is JsonRows) lines.find(i, query)
                else lines[i].text.indexOf(query, ignoreCase = true)
            if (offset >= 0) result.add(LineMatch(i, offset))
        }
        return result
    }
}

internal data class LineMatch(val row: Int, val offset: Int)

internal suspend fun inspectText(text: String, raw: Boolean, jsonHint: Boolean): InspectorDocument {
    val first = text.firstOrNull { !it.isWhitespace() && it != '\uFEFF' }
    var notice: String? = null
    if (!raw && (jsonHint || first == '{' || first == '[')) {
        val decoded = decodeUnicodeEscapes(text)
        try {
            return InspectorDocument(decoded, JsonIndex(decoded).parse())
        } catch (e: InvalidJson) {
            // Decoding keeps the JSON exactly as valid, but moves positions: report the original's.
            val position = if (decoded === text) e.position
                else runCatching { JsonIndex(text).parse() }.exceptionOrNull().let { (it as? InvalidJson)?.position ?: e.position }
            notice = "Invalid JSON at character ${position + 1} · showing original text"
        }
    }
    val lines = buildList {
        var start = 0
        while (start <= text.length) {
            var offset = start
            var isLineEnd = false
            while (!isLineEnd) {
                if (size % 16 == 0) pauseForUi()
                val limit = minOf(offset + BLOCK, text.length)
                var next = offset
                while (next < limit && text[next] != '\n' && text[next] != '\r') next++
                isLineEnd = next == text.length || text[next] == '\n' || text[next] == '\r'
                if (!isLineEnd && text[next].isLowSurrogate()) next--
                add(InspectorLine(text.substring(offset, next), continuation = offset > start))
                offset = next
            }
            start = if (text.startsWith("\r\n", offset)) offset + 2 else offset + 1
        }
    }
    return InspectorDocument(text, lines, notice)
}

/**
 * Replaces \uXXXX escapes inside JSON strings with the characters they stand for, so
 * "\u0411\u0440\u0438\u043a" reads as "Брик". Escapes that must stay escaped in JSON (quotes,
 * backslashes, control characters, lone surrogates) are kept, so the result is valid exactly
 * when [text] is. Returns [text] itself when there is nothing to decode.
 */
private suspend fun decodeUnicodeEscapes(text: String): String {
    if (!hasUnicodeEscapes(text)) return text
    val out = StringBuilder(text.length)
    var inString = false
    var i = 0
    while (i < text.length) {
        if (i % 65536 == 0) pauseForUi()
        val c = text[i]
        when {
            c == '"' -> inString = !inString
            c == '\\' && inString -> {
                val unit = escapedUnit(text, i)
                if (unit == null) {
                    // Another escape: copy it whole, so an escaped quote or backslash is skipped.
                    out.append(text, i, minOf(i + 2, text.length))
                    i += 2
                    continue
                }
                val low = if (unit.isHighSurrogate()) escapedUnit(text, i + 6) else null
                when {
                    low != null && low.isLowSurrogate() -> {
                        out.append(unit).append(low)
                        i += 12
                    }
                    unit >= ' ' && unit != '"' && unit != '\\' && !unit.isSurrogate() -> {
                        out.append(unit)
                        i += 6
                    }
                    else -> {
                        out.append(text, i, i + 6)
                        i += 6
                    }
                }
                continue
            }
        }
        out.append(c)
        i++
    }
    return out.toString()
}

private suspend fun hasUnicodeEscapes(text: String): Boolean {
    for (i in 0 until text.length - 1) {
        if (i % 65536 == 0) pauseForUi()
        if (text[i] == '\\' && text[i + 1] == 'u') return true
    }
    return false
}

/** The code unit of a \uXXXX escape starting at [at], or null if there is none. */
private fun escapedUnit(text: String, at: Int): Char? {
    if (at + 6 > text.length || text[at] != '\\' || text[at + 1] != 'u') return null
    var code = 0
    for (k in at + 2 until at + 6) {
        val digit = text[k].digitToIntOrNull(16) ?: return null
        code = code * 16 + digit
    }
    return code.toChar()
}

// Fixed-size pages avoid copying a growing index. No JSON strings or nodes are
// allocated during parsing. The sign of the end offset encodes a trailing comma.
private const val PAGE = 1024
private const val STRIDE = 7
private const val BLOCK = 2048
private const val PAUSE_CHARS = 16 * 1024

private class JsonRows(private val source: String) : AbstractList<InspectorLine>() {
    private var lineNumber = 0
    var columns = 0
        private set
    private val pages = ArrayList<IntArray>()
    override var size = 0
        private set

    private fun field(i: Int, slot: Int) = pages[i / PAGE][i % PAGE * STRIDE + slot]
    private fun set(i: Int, slot: Int, n: Int) {
        pages[i / PAGE][i % PAGE * STRIDE + slot] = n
    }

    fun addRow(start: Int, keyEnd: Int, value: Int, end: Int, depth: Int) {
        // Bound each layout pass for multi-megabyte string literals. Never split a surrogate pair.
        lineNumber++
        var from = value
        while (end - from > BLOCK) {
            var next = from + BLOCK
            if (source[next].isLowSurrogate()) next--
            append(if (from == value) start else from, if (from == value) keyEnd else -1, from, next, depth)
            from = next
        }
        append(if (from == value) start else from, if (from == value) keyEnd else -1, from, end, depth)
    }

    private fun append(start: Int, keyEnd: Int, value: Int, end: Int, depth: Int) {
        columns = maxOf(columns, end - value + (keyEnd - start).coerceAtLeast(0) + 3 + depth.coerceAtMost(16) * 4)
        if (size % PAGE == 0) pages.add(IntArray(PAGE * STRIDE))
        val i = size++
        set(i, 0, start)
        set(i, 1, keyEnd)
        set(i, 2, value)
        set(i, 3, end)
        set(i, 4, depth)
        set(i, 5, -1)
        set(i, 6, lineNumber)
    }

    fun number(i: Int) = field(i, 6)
    fun comma() = set(size - 1, 3, -field(size - 1, 3))
    fun close(open: Int) = set(open, 5, size)
    fun closing(i: Int) = field(i, 5)
    fun depth(i: Int) = field(i, 4)
    private fun end(i: Int) = kotlin.math.abs(field(i, 3))

    fun find(i: Int, query: String): Int {
        val last = end(i) - query.length
        for (p in field(i, 0)..last) {
            if (source[p].equals(query[0], ignoreCase = true) &&
                source.regionMatches(p, query, 0, query.length, ignoreCase = true)) return p
        }
        return -1
    }

    override fun get(index: Int): InspectorLine {
        val i = index
        val start = field(i, 0)
        val keyEnd = field(i, 1)
        val value = field(i, 2)
        val end = end(i)
        val key = if (keyEnd > start) source.substring(start, keyEnd) + ": " else ""
        val body = source.substring(value, end)
        val comma = if (field(i, 3) < 0) "," else ""
        return InspectorLine(key + body + comma, depth(i), key.length, closing(i), continuation = keyEnd == -1)
    }
}

private class InvalidJson(val position: Int) : Exception()

/** Where [text] stops being JSON, or null. */
internal suspend fun jsonErrorAt(text: String): Int? = try {
    JsonIndex(text).parse()
    null
} catch (e: InvalidJson) {
    e.position
}

// Iterative grammar. The stack holds the opening row of each unfinished container.
private class JsonIndex(private val text: String) {
    private var p = if (text.startsWith('\uFEFF')) 1 else 0
    private val rows = JsonRows(text)
    private val stack = ArrayDeque<Pair<Int, Char>>()
    private fun peek() = if (p < text.length) text[p] else '\u0000'
    private fun fail(): Nothing = throw InvalidJson(p)
    private fun take(c: Char): Boolean {
        if (peek() != c) return false
        p++
        return true
    }
    private fun space() {
        while (peek() == ' ' || peek() == '\n' || peek() == '\r' || peek() == '\t') p++
    }

    private fun string() {
        if (!take('"')) fail()
        while (p < text.length) {
            when (val c = text[p++]) {
                '"' -> return
                '\\' -> {
                    if (take('u')) {
                        repeat(4) {
                            val digit = peek()
                            if (digit !in '0'..'9' && digit !in 'a'..'f' && digit !in 'A'..'F') fail()
                            p++
                        }
                    } else if (peek() in "\"\\/bfnrt") p++ else fail()
                }
                else -> if (c < ' ') fail()
            }
        }
        fail()
    }

    private fun digits() {
        if (peek() !in '0'..'9') fail()
        while (peek() in '0'..'9') p++
    }

    private fun number() {
        take('-')
        if (!take('0')) digits()
        if (take('.')) digits()
        if (take('e') || take('E')) {
            if (!take('+')) take('-')
            digits()
        }
    }

    private fun literal(token: String) {
        if (!text.startsWith(token, p)) fail()
        p += token.length
    }

    suspend fun parse(): JsonRows {
        var nextPause = 0
        space()
        while (true) {
            if (p >= nextPause) {
                pauseForUi()
                nextPause = p + PAUSE_CHARS
            }
            val start = p
            var keyEnd = p
            if (stack.lastOrNull()?.second == '}') {
                string()
                keyEnd = p
                space()
                if (!take(':')) fail()
                space()
            }
            val value = p
            val c = peek()
            when (c) {
                '{', '[' -> p++
                '"' -> string()
                't' -> literal("true")
                'f' -> literal("false")
                'n' -> literal("null")
                else -> number()
            }
            rows.addRow(start, keyEnd, value, p, stack.size)
            space()
            if (c == '{' || c == '[') {
                val close = if (c == '{') '}' else ']'
                stack.addLast(rows.lastIndex to close)
                if (peek() != close) continue
            }
            while (stack.isNotEmpty() && peek() == stack.last().second) {
                val open = stack.removeLast().first
                rows.close(open)
                rows.addRow(p, p, p, p + 1, stack.size)
                p++
                space()
            }
            if (stack.isEmpty()) {
                if (p != text.length) fail()
                return rows
            }
            if (!take(',')) fail()
            rows.comma()
            space()
        }
    }
}

// Map visual positions through hidden ranges without walking every row on a fold.
internal class FoldedRows(doc: InspectorDocument, collapsed: Set<Int>) {
    private val positions = IntArray(collapsed.size)
    private val skipped = IntArray(collapsed.size)
    private var ranges = 0
    val size: Int

    init {
        var lastEnd = -1
        var hidden = 0
        for (start in collapsed.sorted()) {
            if (start <= lastEnd) continue
            lastEnd = doc.closingLine(start)
            positions[ranges] = start - hidden + 1
            hidden += lastEnd - start
            skipped[ranges++] = hidden
        }
        size = doc.lines.size - hidden
    }

    operator fun get(position: Int): Int {
        val result = searchPosition(position)
        val range = if (result >= 0) result else -result - 2
        return if (range < 0) position else position + skipped[range]
    }

    // IntArray.binarySearch is JVM-only; same contract (index, or -(insertion point) - 1).
    private fun searchPosition(position: Int): Int {
        var low = 0
        var high = ranges - 1
        while (low <= high) {
            val mid = (low + high) ushr 1
            val value = positions[mid]
            when {
                value < position -> low = mid + 1
                value > position -> high = mid - 1
                else -> return mid
            }
        }
        return -(low + 1)
    }
}
