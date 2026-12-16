package io.github.orioneee.internal.domain.database

import kotlinx.serialization.Serializable

@Serializable
data class Table(
    val name: String,
    val rowCount: Int,
    val columnCount: Int,
    /** Column definitions, for SQL completion. Empty when sent by an older Axer version. */
    val columns: List<SchemaItem> = emptyList(),
)