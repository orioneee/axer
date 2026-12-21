package io.github.orioneee.internal.domain.database

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SqlQuery(
    val sql: String,
    val transaction: SqlTransaction? = null,
)

@Serializable
data class SqlTransaction(
    val id: String,
    val depth: Int = 0,
    val end: SqlTransactionEnd? = null,
)

@Serializable
enum class SqlTransactionEnd {
    @SerialName("commit")
    COMMIT,

    @SerialName("rollback")
    ROLLBACK,
}
