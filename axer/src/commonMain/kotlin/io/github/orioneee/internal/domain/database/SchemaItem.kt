package io.github.orioneee.internal.domain.database

import kotlinx.serialization.Serializable

@Serializable
data class SchemaItem(
    val name: String,
    val isPrimary: Boolean,
    val isNullable: Boolean,
    val type: SQLiteColumnType,
    /** The type as written in CREATE TABLE (e.g. REAL, VARCHAR(20)); empty for query results and older servers. */
    val declaredType: String = "",
) {
    /** What to show the user: the declared type when known, otherwise the storage class. */
    val displayType: String get() = declaredType.ifBlank { type.textName }
}