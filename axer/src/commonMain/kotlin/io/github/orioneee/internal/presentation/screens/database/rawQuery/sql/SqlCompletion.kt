package io.github.orioneee.internal.presentation.screens.database.rawQuery.sql

import io.github.orioneee.internal.domain.database.Table

internal enum class SqlTokenType {
    KEYWORD, IDENTIFIER, QUOTED_IDENTIFIER, STRING, NUMBER, COMMENT, OPERATOR, PUNCTUATION, WHITESPACE
}

/** [terminated] is false for a string, quoted identifier or comment that runs to the end of the text. */
internal data class SqlToken(
    val type: SqlTokenType,
    val start: Int,
    val end: Int,
    val text: String,
    val terminated: Boolean = true,
)

internal object SqlTokenizer {

    fun tokenize(sql: String): List<SqlToken> {
        val tokens = ArrayList<SqlToken>()
        var i = 0
        val n = sql.length
        fun add(type: SqlTokenType, start: Int, end: Int, terminated: Boolean = true) {
            tokens += SqlToken(type, start, end, sql.substring(start, end), terminated)
        }
        while (i < n) {
            val c = sql[i]
            val start = i
            when {
                c.isWhitespace() -> {
                    while (i < n && sql[i].isWhitespace()) i++
                    add(SqlTokenType.WHITESPACE, start, i)
                }

                c == '-' && sql.getOrNull(i + 1) == '-' -> {
                    while (i < n && sql[i] != '\n') i++
                    // A line comment only ends at a newline.
                    add(SqlTokenType.COMMENT, start, i, terminated = i < n)
                }

                c == '/' && sql.getOrNull(i + 1) == '*' -> {
                    val close = sql.indexOf("*/", i + 2)
                    i = if (close < 0) n else close + 2
                    add(SqlTokenType.COMMENT, start, i, terminated = close >= 0)
                }

                c == '\'' -> {
                    val end = quotedEnd(sql, i, '\'')
                    i = end ?: n
                    add(SqlTokenType.STRING, start, i, terminated = end != null)
                }

                c == '"' || c == '`' || c == '[' -> {
                    val close = if (c == '[') ']' else c
                    val end = quotedEnd(sql, i, close)
                    i = end ?: n
                    add(SqlTokenType.QUOTED_IDENTIFIER, start, i, terminated = end != null)
                }

                c.isDigit() || (c == '.' && sql.getOrNull(i + 1)?.isDigit() == true) -> {
                    i++
                    while (i < n) {
                        val d = sql[i]
                        val exponentSign = (d == '+' || d == '-') && sql[i - 1].let { it == 'e' || it == 'E' } &&
                                !sql.substring(start, i).startsWith("0x", ignoreCase = true)
                        if (d.isLetterOrDigit() || d == '.' || exponentSign) i++ else break
                    }
                    add(SqlTokenType.NUMBER, start, i)
                }

                c.isLetter() || c == '_' -> {
                    while (i < n && (sql[i].isLetterOrDigit() || sql[i] == '_' || sql[i] == '$')) i++
                    val word = sql.substring(start, i)
                    add(if (word.uppercase() in SqlVocabulary.keywordSet) SqlTokenType.KEYWORD else SqlTokenType.IDENTIFIER, start, i)
                }

                c in ".,();" -> {
                    i++
                    add(SqlTokenType.PUNCTUATION, start, i)
                }

                else -> {
                    val pair = sql.substring(i, minOf(i + 2, n))
                    i += if (pair in twoCharOperators) 2 else 1
                    add(SqlTokenType.OPERATOR, start, i)
                }
            }
        }
        return tokens
    }

    /** Index just past the closing quote, honouring doubled quotes; null when unterminated. */
    private fun quotedEnd(sql: String, open: Int, close: Char): Int? {
        var i = open + 1
        while (i < sql.length) {
            if (sql[i] == close) {
                if (close != ']' && sql.getOrNull(i + 1) == close) {
                    i += 2
                    continue
                }
                return i + 1
            }
            i++
        }
        return null
    }

    private val twoCharOperators = setOf("||", "<=", ">=", "<>", "!=", "==", "<<", ">>")
}

internal enum class SqlCompletionKind { KEYWORD, TABLE, COLUMN, FUNCTION, SNIPPET }

/**
 * One suggestion. Accepting it replaces [replaceStart] until [replaceEnd] with
 * [insertText] and puts the caret at [replaceStart] + [caretOffset].
 * [detail] is the column type for columns; [table] names the column's table.
 */
internal data class SqlCompletion(
    val label: String,
    val insertText: String,
    val kind: SqlCompletionKind,
    val detail: String?,
    val replaceStart: Int,
    val replaceEnd: Int,
    val caretOffset: Int = insertText.length,
    val table: String? = null,
)

internal object SqlCompletionEngine {

    private const val DEFAULT_LIMIT = 8

    private enum class Context { TABLES, COLUMNS, GENERAL }

    private val tableKeywords = setOf("FROM", "JOIN", "INTO", "UPDATE", "TABLE")
    private val columnKeywords = setOf(
        "SELECT", "WHERE", "AND", "OR", "ON", "BY", "SET", "HAVING", "DISTINCT",
        "WHEN", "THEN", "ELSE", "CASE", "NOT", "IN", "LIKE", "GLOB", "BETWEEN", "IS", "RETURNING",
    )
    private val generalKeywords = setOf(
        "ORDER", "GROUP", "LIMIT", "OFFSET", "VALUES", "UNION", "INTERSECT", "EXCEPT", "CREATE", "DROP",
        "ALTER", "DELETE", "INSERT", "PRAGMA", "WITH", "LEFT", "RIGHT", "INNER", "CROSS", "NATURAL",
        "OUTER", "FULL", "USING", "INDEX", "VIEW", "TRIGGER", "EXPLAIN",
    )
    private val referenceKeywords = setOf("FROM", "JOIN", "UPDATE", "INTO")
    private val tablePragmas = setOf("table_info", "table_xinfo", "index_list", "foreign_key_list")
    private val plainIdentifier = Regex("[A-Za-z_][A-Za-z0-9_]*")

    fun complete(sql: String, caret: Int, tables: List<Table>, limit: Int = DEFAULT_LIMIT): List<SqlCompletion> {
        if (caret < 0 || caret > sql.length) return emptyList()
        val tokens = SqlTokenizer.tokenize(sql)

        // Nothing inside strings, comments or quoted identifiers.
        tokens.firstOrNull { it.start < caret && caret <= it.end }?.let { token ->
            val quoted = token.type == SqlTokenType.STRING || token.type == SqlTokenType.COMMENT ||
                    token.type == SqlTokenType.QUOTED_IDENTIFIER
            if (quoted && (caret < token.end || !token.terminated)) return emptyList()
        }

        val word = tokens.firstOrNull {
            (it.type == SqlTokenType.IDENTIFIER || it.type == SqlTokenType.KEYWORD) && it.start < caret && caret <= it.end
        }
        val prefix = word?.let { sql.substring(it.start, caret) }.orEmpty()
        val replaceStart = word?.start ?: caret
        val replaceEnd = word?.end ?: caret

        // Only the statement around the caret.
        val statementStart = tokens.lastOrNull { it.text == ";" && it.type == SqlTokenType.PUNCTUATION && it.end <= replaceStart }?.end ?: 0
        val statementEnd = tokens.firstOrNull { it.text == ";" && it.type == SqlTokenType.PUNCTUATION && it.start >= replaceEnd }?.start ?: sql.length
        val statement = tokens.filter {
            it.start >= statementStart && it.end <= statementEnd &&
                    it.type != SqlTokenType.WHITESPACE && it.type != SqlTokenType.COMMENT
        }
        val before = statement.filter { it.end <= replaceStart }
        val last = before.lastOrNull()

        val schema = tables.associateBy { it.name.lowercase() }
        val references = references(statement, schema)

        // `alias.` or `table.`: only that table's columns.
        if (last != null && last.type == SqlTokenType.PUNCTUATION && last.text == "." && last.end == replaceStart) {
            val owner = before.getOrNull(before.size - 2) ?: return emptyList()
            if (owner.type != SqlTokenType.IDENTIFIER && owner.type != SqlTokenType.QUOTED_IDENTIFIER &&
                owner.type != SqlTokenType.KEYWORD
            ) return emptyList()
            val name = unquote(owner.text).lowercase()
            val table = references[name] ?: schema[name] ?: return emptyList()
            return rank(columnCandidates(listOf(table)), prefix, limit, replaceStart, replaceEnd, sql)
        }

        val context = context(before, last)
        if (prefix.isEmpty()) {
            val afterSpace = caret > 0 && sql[caret - 1].isWhitespace()
            val triggered = when {
                last == null -> false
                last.type == SqlTokenType.KEYWORD && afterSpace -> {
                    val keyword = last.text.uppercase()
                    keyword in tableKeywords || keyword in columnKeywords
                }

                last.type == SqlTokenType.PUNCTUATION && (last.text == "," || last.text == "(") ->
                    context != Context.GENERAL

                else -> false
            }
            if (!triggered) return emptyList()
        }

        val referenced = references.values.distinct()
        val candidates = when (context) {
            Context.TABLES -> tableCandidates(tables)
            Context.COLUMNS -> columnCandidates(referenced.ifEmpty { tables }) + functionCandidates() + keywordCandidates()
            Context.GENERAL -> keywordCandidates() + snippetCandidates()
        }
        val result = rank(candidates, prefix, limit, replaceStart, replaceEnd, sql)
        // A finished word needs no list: plain Enter must keep running the query.
        return if (prefix.isNotEmpty() && result.all { it.label.equals(prefix, ignoreCase = true) }) emptyList() else result
    }

    /** Text and caret after accepting [completion]. */
    fun apply(sql: String, completion: SqlCompletion): Pair<String, Int> {
        val text = sql.substring(0, completion.replaceStart) + completion.insertText + sql.substring(completion.replaceEnd)
        return text to completion.replaceStart + completion.caretOffset
    }

    fun quoteIdentifier(name: String): String =
        if (plainIdentifier.matches(name) && name.uppercase() !in SqlVocabulary.keywordSet) name
        else "\"" + name.replace("\"", "\"\"") + "\""

    private fun unquote(text: String): String = when {
        text.length >= 2 && (text.first() == '"' || text.first() == '`') -> text.substring(1, text.length - 1)
            .replace("${text.first()}${text.first()}", "${text.first()}")

        text.length >= 2 && text.first() == '[' -> text.substring(1, text.length - 1)
        else -> text
    }

    private fun context(before: List<SqlToken>, last: SqlToken?): Context {
        if (last == null) return Context.GENERAL
        if (last.type == SqlTokenType.PUNCTUATION && last.text == "(") {
            val owner = before.getOrNull(before.size - 2)?.text?.lowercase()
            return when (owner) {
                "from", "join" -> Context.GENERAL
                in tablePragmas -> Context.TABLES
                else -> Context.COLUMNS
            }
        }
        if (last.type == SqlTokenType.OPERATOR) return Context.COLUMNS
        val keywordIndex = before.indexOfLast { token ->
            token.type == SqlTokenType.KEYWORD && token.text.uppercase().let {
                it in tableKeywords || it in columnKeywords || it in generalKeywords
            }
        }
        if (keywordIndex < 0) return Context.GENERAL
        val keyword = before[keywordIndex].text.uppercase()
        return when (keyword) {
            in tableKeywords -> {
                val sinceKeyword = before.subList(keywordIndex + 1, before.size)
                // Right after the keyword, or after a comma in a FROM list.
                if (sinceKeyword.isEmpty() || (keyword == "FROM" && last.text == ",")) Context.TABLES
                else if (keyword == "INTO" && sinceKeyword.any { it.text == "(" } && sinceKeyword.none { it.text == ")" }) Context.COLUMNS
                else Context.GENERAL
            }

            in columnKeywords -> Context.COLUMNS
            else -> Context.GENERAL
        }
    }

    /** Tables named after FROM/JOIN/UPDATE/INTO, keyed by lowercased table name and alias. */
    private fun references(statement: List<SqlToken>, schema: Map<String, Table>): Map<String, Table> {
        val result = LinkedHashMap<String, Table>()
        fun isName(token: SqlToken?) = token != null &&
                (token.type == SqlTokenType.IDENTIFIER || token.type == SqlTokenType.QUOTED_IDENTIFIER)

        var i = 0
        while (i < statement.size) {
            val keyword = statement[i].takeIf { it.type == SqlTokenType.KEYWORD }?.text?.uppercase()
            if (keyword !in referenceKeywords) {
                i++
                continue
            }
            var j = i + 1
            while (true) {
                var nameToken = statement.getOrNull(j)
                if (!isName(nameToken)) break
                // schema.table: the table is the part after the dot.
                if (statement.getOrNull(j + 1)?.text == "." && isName(statement.getOrNull(j + 2))) {
                    j += 2
                    nameToken = statement[j]
                }
                val table = schema[unquote(nameToken!!.text).lowercase()]
                j++
                var alias: String? = null
                val next = statement.getOrNull(j)
                if (next?.type == SqlTokenType.KEYWORD && next.text.equals("AS", ignoreCase = true) && isName(statement.getOrNull(j + 1))) {
                    alias = unquote(statement[j + 1].text)
                    j += 2
                } else if (isName(next)) {
                    alias = unquote(next!!.text)
                    j++
                }
                if (table != null) {
                    result[table.name.lowercase()] = table
                    if (alias != null) result[alias.lowercase()] = table
                }
                if (keyword == "FROM" && statement.getOrNull(j)?.text == ",") j++ else break
            }
            i = j
        }
        return result
    }

    private fun tableCandidates(tables: List<Table>) = tables.map {
        Candidate(it.name, quoteIdentifier(it.name), SqlCompletionKind.TABLE, null)
    }

    private fun columnCandidates(tables: List<Table>) = tables.flatMap { table ->
        table.columns.map {
            Candidate(it.name, quoteIdentifier(it.name), SqlCompletionKind.COLUMN, it.displayType, table = table.name)
        }
    }

    private fun functionCandidates() = SqlVocabulary.functions.map {
        Candidate(it, "$it()", SqlCompletionKind.FUNCTION, null, caretOffset = it.length + 1)
    }

    private fun keywordCandidates() = SqlVocabulary.keywords.map {
        Candidate(it, it, SqlCompletionKind.KEYWORD, null, trailingSpace = true)
    }

    private fun snippetCandidates() = SqlVocabulary.snippets.map { (label, text, caret) ->
        Candidate(label, text, SqlCompletionKind.SNIPPET, null, caretOffset = caret)
    }

    private class Candidate(
        val label: String,
        val insertText: String,
        val kind: SqlCompletionKind,
        val detail: String?,
        val caretOffset: Int = insertText.length,
        val table: String? = null,
        val trailingSpace: Boolean = false,
    )

    private fun rank(
        candidates: List<Candidate>,
        prefix: String,
        limit: Int,
        replaceStart: Int,
        replaceEnd: Int,
        sql: String,
    ): List<SqlCompletion> {
        val matched = candidates.mapIndexedNotNull { index, candidate ->
            val match = when {
                prefix.isEmpty() -> 1
                candidate.label.equals(prefix, ignoreCase = true) -> 0
                candidate.label.startsWith(prefix, ignoreCase = true) -> 1
                prefix.length >= 2 && candidate.label.contains(prefix, ignoreCase = true) -> 2
                else -> return@mapIndexedNotNull null
            }
            Triple(match, index, candidate)
        }
        val nextIsSpace = sql.getOrNull(replaceEnd)?.isWhitespace() == true
        // Candidates arrive grouped in context order, so the index carries the kind priority.
        return matched
            .sortedWith(compareBy({ it.first }, { it.second }))
            .map { it.third }
            .distinctBy { it.kind to it.label.lowercase() }
            .take(limit)
            .map {
                val text = if (it.trailingSpace && !nextIsSpace) it.insertText + " " else it.insertText
                SqlCompletion(
                    label = it.label,
                    insertText = text,
                    kind = it.kind,
                    detail = it.detail,
                    replaceStart = replaceStart,
                    replaceEnd = replaceEnd,
                    caretOffset = if (it.trailingSpace) text.length else it.caretOffset,
                    table = it.table,
                )
            }
    }
}

internal object SqlVocabulary {
    val keywords = listOf(
        "SELECT", "FROM", "WHERE", "AND", "OR", "NOT", "NULL", "IS", "IN", "LIKE", "GLOB", "BETWEEN",
        "EXISTS", "AS", "DISTINCT", "ALL", "ORDER", "BY", "GROUP", "HAVING", "LIMIT", "OFFSET", "ASC",
        "DESC", "JOIN", "INNER", "LEFT", "RIGHT", "FULL", "OUTER", "CROSS", "NATURAL", "ON", "USING",
        "UNION", "INTERSECT", "EXCEPT", "INSERT", "INTO", "VALUES", "DEFAULT", "UPDATE", "SET", "DELETE",
        "REPLACE", "CREATE", "TABLE", "VIEW", "INDEX", "UNIQUE", "TRIGGER", "DROP", "ALTER", "ADD",
        "COLUMN", "RENAME", "TO", "IF", "PRIMARY", "KEY", "FOREIGN", "REFERENCES", "AUTOINCREMENT",
        "CASE", "WHEN", "THEN", "ELSE", "END", "CAST", "COLLATE", "NOCASE", "ESCAPE", "WITH",
        "RECURSIVE", "RETURNING", "PRAGMA", "EXPLAIN", "QUERY", "PLAN", "BEGIN", "COMMIT", "ROLLBACK",
        "TRANSACTION", "VACUUM", "ANALYZE", "CONFLICT", "ABORT", "FAIL", "IGNORE", "TRUE", "FALSE",
        "CURRENT_TIMESTAMP", "CURRENT_DATE", "CURRENT_TIME",
    )
    val keywordSet = keywords.toHashSet()

    val functions = listOf(
        "count", "sum", "total", "avg", "min", "max", "length", "lower", "upper", "substr", "replace",
        "trim", "ltrim", "rtrim", "instr", "coalesce", "ifnull", "nullif", "iif", "datetime", "date",
        "time", "julianday", "unixepoch", "strftime", "json_extract", "json_array_length", "json_object",
        "json_array", "typeof", "abs", "round", "random", "group_concat", "printf", "hex", "quote",
        "char", "unicode", "last_insert_rowid", "changes",
    )

    /** Label, inserted text, caret offset. */
    val snippets = listOf(
        Triple("SELECT * FROM …", "SELECT * FROM ", 14),
        Triple("SELECT COUNT(*) FROM …", "SELECT COUNT(*) FROM ", 21),
        Triple("SELECT name FROM sqlite_master", "SELECT name FROM sqlite_master WHERE type = 'table'", 51),
        Triple("PRAGMA table_info(…)", "PRAGMA table_info()", 18),
    )
}
