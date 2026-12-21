package io.github.orioneee.internal.domain.logs

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import io.github.aakira.napier.LogLevel
import io.github.orioneee.internal.logger.formateAsDay
import io.github.orioneee.internal.logger.formateAsPreciseTime
import io.github.orioneee.internal.presentation.design.letter
import kotlinx.serialization.Serializable

@Serializable
@Entity(indices = [Index("time"), Index("sessionIdentifier")])
data class LogLine(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val tag: String?,
    val message: String,
    val level: LogLevel,
    val time: Long,

    val sessionIdentifier: String
) {
    override fun toString(): String {
        val source = if (tag.isNullOrBlank()) "" else " $tag"
        return "${time.formateAsDay()} ${time.formateAsPreciseTime()} ${level.letter()}$source: $message"
    }
}
