package io.github.orioneee.internal.room

import io.github.orioneee.internal.domain.database.SqlTransaction
import io.github.orioneee.internal.domain.database.SqlTransactionEnd
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

internal class SqlTransactionTracker(private val commitNeedsSuccess: Boolean = false) {
    private class Level(val savepoint: String?) {
        var isSuccessful = false
    }

    private var id: String? = null

    private val levels = ArrayList<Level>()
    private var hasFailedLevel = false

    fun track(sql: String): SqlTransaction? {
        val start = sql.indexOfFirst { !it.isWhitespace() }
        if (start < 0) return current()
        fun startsWith(word: String) = sql.regionMatches(start, word, 0, word.length, ignoreCase = true)
        return when {
            startsWith("BEGIN") -> push(savepoint = null)
            startsWith("SAVEPOINT") -> push(savepoint = savepointName(sql))
            startsWith("RELEASE") -> release(savepointName(sql))
            startsWith("ROLLBACK") && Regex("\\sTO\\s", RegexOption.IGNORE_CASE).containsMatchIn(sql) ->
                current()

            startsWith("ROLLBACK") -> finish(SqlTransactionEnd.ROLLBACK)
            startsWith("COMMIT") -> finish(SqlTransactionEnd.COMMIT)
            startsWith("END") -> end()
            commitNeedsSuccess && startsWith("TRANSACTION SUCCESSFUL") -> {
                levels.lastOrNull()?.isSuccessful = true
                current()
            }

            else -> current()
        }
    }

    private fun current(): SqlTransaction? = id?.let { SqlTransaction(it, depth = levels.size - 1) }

    @OptIn(ExperimentalUuidApi::class)
    private fun push(savepoint: String?): SqlTransaction? {
        if (id == null) {
            id = Uuid.random().toString()
            levels.clear()
            hasFailedLevel = false
        }
        levels += Level(savepoint)
        return current()
    }

    private fun release(name: String?): SqlTransaction? {
        val index = levels.indexOfLast { it.savepoint != null && it.savepoint == name }
        if (index < 0) return current()
        if (index == 0) return finish(SqlTransactionEnd.COMMIT)
        val info = current()
        while (levels.size > index) levels.removeAt(levels.lastIndex)
        return info
    }

    private fun end(): SqlTransaction? {
        if (!commitNeedsSuccess || levels.size <= 1) {
            val outcome = if (!commitNeedsSuccess || levels.firstOrNull()?.isSuccessful == true && !hasFailedLevel) {
                SqlTransactionEnd.COMMIT
            } else {
                SqlTransactionEnd.ROLLBACK
            }
            return finish(outcome)
        }
        val info = current()
        if (!levels.removeAt(levels.lastIndex).isSuccessful) hasFailedLevel = true
        return info
    }

    private fun finish(outcome: SqlTransactionEnd): SqlTransaction? {
        val info = current()?.copy(depth = 0, end = outcome)
        id = null
        levels.clear()
        hasFailedLevel = false
        return info
    }

    private fun savepointName(sql: String): String? {
        val last = sql.trim().trimEnd(';').substringAfterLast(' ', missingDelimiterValue = "")
        if (last.isEmpty()) return null
        return when (last.uppercase()) {
            "SAVEPOINT", "TO", "RELEASE", "ROLLBACK", "TRANSACTION" -> null
            else -> last.trim('\'', '"', '`', '[', ']')
        }
    }
}
