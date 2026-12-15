package io.github.orioneee.internal.domain.exceptions

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import io.github.orioneee.internal.domain.requests.data.SavableErrorFull
import kotlinx.serialization.Serializable

@Entity(indices = [Index("time"), Index("sessionIdentifier")])
@Serializable
data class AxerException(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val time: Long,
    @Embedded
    val error: SavableErrorFull,
    val isFatal: Boolean,

    val sessionIdentifier: String
)