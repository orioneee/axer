package io.github.orioneee.internal.domain.storage

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64

@Serializable
enum class StorageKind(val title: String) {
    SharedPreferences("SharedPreferences"),
    UserDefaults("UserDefaults"),
    JavaPreferences("Preferences"),
    DataStore("DataStore"),
    Custom("Custom"),
    Keychain("Keychain"),
    AndroidKeystore("Android Keystore"),
}

@Serializable
enum class StorageValueType(val label: String, val isEditable: Boolean) {
    STRING("String", true),
    INT("Int", true),
    LONG("Long", true),
    FLOAT("Float", true),
    DOUBLE("Double", true),
    BOOLEAN("Boolean", true),
    STRING_SET("Set", true),
    BYTES("Bytes", false),
    DATE("Date", false),
    STRUCTURED("Object", false),
    KEY("Key", false),
    NULL("Null", false),
}

/** One store in the Storage tab. */
@Serializable
data class KeyValueStoreInfo(
    val id: String,
    val name: String,
    val kind: StorageKind,
    /** Section it is listed under: the kind's title, or what a registered store calls itself. */
    val group: String = kind.title,
    /** Null when unknown until the store is opened. */
    val entryCount: Int? = null,
    val isEditable: Boolean = true,
    val isDeletable: Boolean = isEditable,
    /** Secrets: Keychain items, Keystore keys. */
    val isSecure: Boolean = false,
    /** Why it looks the way it does, e.g. encrypted values. */
    val note: String? = null,
    /** False for stores read on demand (Keychain, Keystore): their changes are not recorded. */
    val hasHistory: Boolean = true,
)

@Serializable
data class StorageDetail(val name: String, val value: String)

@Serializable
data class StorageEntry(
    val key: String,
    val type: StorageValueType,
    /** As text: numbers and booleans as written, sets as a JSON array, bytes as Base64. Null when locked. */
    val value: String?,
    /** Shown instead of [key] when the key is not readable by itself (Keychain items). */
    val title: String? = null,
    val details: List<StorageDetail> = emptyList(),
    /** The value exists but needs a user action (Face ID) to be read. */
    val isLocked: Boolean = false,
)

@Serializable
data class StorageChange(
    val id: Long,
    val storeId: String,
    val storeName: String,
    val key: String,
    val oldType: StorageValueType? = null,
    val oldValue: String? = null,
    val newType: StorageValueType? = null,
    val newValue: String? = null,
    val time: Long,
) {
    val isAdded: Boolean get() = oldType == null
    val isRemoved: Boolean get() = newType == null
}

/** What the remote debugger sends to change a value. */
@Serializable
data class StorageEdit(
    val storeId: String,
    val key: String,
    val type: StorageValueType = StorageValueType.STRING,
    val value: String = "",
)

private val setJson = Json { ignoreUnknownKeys = true }

/** A platform value (String, numbers, Boolean, Set<String>, ByteArray, null) as an entry. */
internal fun storageEntryOf(key: String, value: Any?): StorageEntry = when (value) {
    null -> StorageEntry(key, StorageValueType.NULL, null)
    is String -> StorageEntry(key, StorageValueType.STRING, value)
    is Boolean -> StorageEntry(key, StorageValueType.BOOLEAN, value.toString())
    is Int -> StorageEntry(key, StorageValueType.INT, value.toString())
    is Long -> StorageEntry(key, StorageValueType.LONG, value.toString())
    is Float -> StorageEntry(key, StorageValueType.FLOAT, value.toString())
    is Double -> StorageEntry(key, StorageValueType.DOUBLE, value.toString())
    is ByteArray -> StorageEntry(key, StorageValueType.BYTES, Base64.encode(value))
    is Set<*> -> StorageEntry(
        key, StorageValueType.STRING_SET,
        setJson.encodeToString(ListSerializer(String.serializer()), value.map { it.toString() }.sorted())
    )
    else -> StorageEntry(key, StorageValueType.STRUCTURED, value.toString())
}

/**
 * Parses what the user typed into a value of [type].
 * @throws IllegalArgumentException with a message fit to show.
 */
internal fun parseStorageValue(type: StorageValueType, text: String): Any = when (type) {
    StorageValueType.STRING -> text
    StorageValueType.INT -> text.trim().toIntOrNull() ?: invalid("a whole number", text)
    StorageValueType.LONG -> text.trim().toLongOrNull() ?: invalid("a whole number", text)
    StorageValueType.FLOAT -> text.trim().toFloatOrNull() ?: invalid("a number", text)
    StorageValueType.DOUBLE -> text.trim().toDoubleOrNull() ?: invalid("a number", text)
    StorageValueType.BOOLEAN -> text.trim().lowercase().toBooleanStrictOrNull() ?: invalid("true or false", text)
    StorageValueType.STRING_SET -> parseStringSet(text)
    else -> throw IllegalArgumentException("${type.label} values can't be edited")
}

/** A JSON array of strings, or one item per line. */
private fun parseStringSet(text: String): Set<String> {
    val trimmed = text.trim()
    if (trimmed.startsWith("[")) {
        return try {
            setJson.decodeFromString(ListSerializer(String.serializer()), trimmed).toSet()
        } catch (e: Exception) {
            throw IllegalArgumentException("Not a JSON array of strings: ${e.message}")
        }
    }
    return trimmed.lines().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
}

private fun invalid(expected: String, text: String): Nothing =
    throw IllegalArgumentException("\"$text\" is not $expected")

/** The changes that turn [old] into [new], one per key. */
internal fun diffStorage(
    storeId: String,
    storeName: String,
    old: List<StorageEntry>,
    new: List<StorageEntry>,
    time: Long,
    nextId: () -> Long,
): List<StorageChange> {
    val before = old.associateBy { it.key }
    val after = new.associateBy { it.key }
    return (before.keys + after.keys).sorted().mapNotNull { key ->
        val o = before[key]
        val n = after[key]
        if (o?.type == n?.type && o?.value == n?.value) return@mapNotNull null
        StorageChange(
            id = nextId(),
            storeId = storeId,
            storeName = storeName,
            key = n?.title ?: o?.title ?: key,
            oldType = o?.type,
            oldValue = o?.value,
            newType = n?.type,
            newValue = n?.value,
            time = time,
        )
    }
}
