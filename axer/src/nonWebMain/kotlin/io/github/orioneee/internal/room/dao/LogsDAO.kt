package io.github.orioneee.internal.room.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import io.github.aakira.napier.LogLevel
import io.github.orioneee.internal.domain.logs.LogLine
import io.github.orioneee.internal.room.emptyJournal
import kotlinx.coroutines.flow.Flow
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@Dao
internal interface LogsDAO {

    // Live view is capped: re-emitting the whole table on every new line does not scale.
    // Export uses getAllSync(), which is not capped.
    @Query("SELECT * FROM LogLine ORDER BY id DESC LIMIT 5000")
    fun getAll(): Flow<List<LogLine>>

    @Query("SELECT * FROM LogLine ORDER BY id DESC")
    suspend fun getAllSync(): List<LogLine>

    @Query("SELECT MAX(id) FROM LogLine")
    suspend fun getMaxId(): Long?

    @Query("SELECT DISTINCT tag FROM LogLine")
    fun getUniqueTags(): Flow<List<String>>

    @Query("SELECT DISTINCT level FROM LogLine")
    fun getUniqueLevels(): Flow<List<LogLevel>>

    @Upsert
    suspend fun upsert(line: LogLine): Long

    @Insert
    suspend fun insertAll(lines: List<LogLine>)

    @Query("DELETE FROM LogLine WHERE id <= (SELECT id FROM LogLine ORDER BY id DESC LIMIT 1 OFFSET :maxRows)")
    suspend fun keepLast(maxRows: Int): Int

    @Query("DELETE FROM LogLine")
    suspend fun deleteAll()

    suspend fun clear() {
        deleteAll()
        emptyJournal()
    }

    @Query("DELETE FROM LogLine WHERE time < :thresholdTime")
    suspend fun deleteOlderThan(thresholdTime: Long): Int

    @OptIn(ExperimentalTime::class)
    suspend fun deleteAllWhichOlderThan(timestampInSeconds: Long = 60 * 60 * 6): Int {
        val miliseconds = timestampInSeconds * 1000
        val currentTime = Clock.System.now().toEpochMilliseconds()
        val thresholdTime = currentTime - miliseconds
        return deleteOlderThan(thresholdTime)
    }
}