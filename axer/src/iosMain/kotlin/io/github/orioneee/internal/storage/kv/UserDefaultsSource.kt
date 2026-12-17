package io.github.orioneee.internal.storage.kv

import io.github.orioneee.internal.domain.storage.StorageEntry
import io.github.orioneee.internal.domain.storage.StorageKind
import io.github.orioneee.internal.domain.storage.StorageValueType
import io.github.orioneee.internal.domain.storage.parseStorageValue
import io.github.orioneee.internal.domain.storage.storageEntryOf
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.convert
import kotlinx.cinterop.toKString
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import platform.CoreFoundation.CFBooleanGetTypeID
import platform.CoreFoundation.CFGetTypeID
import platform.CoreFoundation.CFRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSISO8601DateFormatter
import platform.Foundation.NSJSONSerialization
import platform.Foundation.NSJSONWritingSortedKeys
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNumber
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDefaultsDidChangeNotification
import platform.Foundation.base64EncodedStringWithOptions
import platform.Foundation.create

/**
 * One UserDefaults domain: the app's standard defaults or a suite. Reads the persistent domain
 * only, without the system's global and registration defaults.
 */
internal class UserDefaultsSource(
    override val id: String,
    override val name: String,
    private val defaults: NSUserDefaults,
    private val domain: String,
) : KeyValueSource {
    override val kind = StorageKind.UserDefaults
    override val isEditable = true
    override val isObservable = true

    private fun snapshot(): List<StorageEntry> =
        defaults.persistentDomainForName(domain).orEmpty().entries
            .mapNotNull { (key, value) -> (key as? String)?.let { userDefaultsEntry(it, value) } }
            .sortedBy { it.key }

    override fun entries(): Flow<List<StorageEntry>> = callbackFlow {
        send(snapshot())
        val center = NSNotificationCenter.defaultCenter
        val observer = center.addObserverForName(NSUserDefaultsDidChangeNotification, null, null) { _ ->
            trySend(snapshot())
        }
        awaitClose { center.removeObserver(observer) }
    }.distinctUntilChanged()

    override suspend fun size(): Int = defaults.persistentDomainForName(domain)?.size ?: 0

    @OptIn(ExperimentalForeignApi::class)
    override suspend fun set(key: String, type: StorageValueType, value: String) {
        when (val parsed = parseStorageValue(type, value)) {
            is String -> defaults.setObject(parsed, key)
            is Int -> defaults.setInteger(parsed.convert(), key)
            is Long -> defaults.setInteger(parsed.convert(), key)
            is Float -> defaults.setFloat(parsed, key)
            is Double -> defaults.setDouble(parsed, key)
            is Boolean -> defaults.setBool(parsed, key)
            is Set<*> -> defaults.setObject(parsed.map { it.toString() }.sorted(), key)
            else -> throw StorageException("${type.label} values can't be stored in UserDefaults")
        }
    }

    override suspend fun remove(key: String) = defaults.removeObjectForKey(key)
}

@OptIn(ExperimentalForeignApi::class)
private fun userDefaultsEntry(key: String, value: Any?): StorageEntry = when (value) {
    is NSNumber -> numberEntry(key, value)
    is NSDate -> StorageEntry(key, StorageValueType.DATE, NSISO8601DateFormatter().stringFromDate(value))
    is NSData -> StorageEntry(key, StorageValueType.BYTES, value.base64EncodedStringWithOptions(0u))
    is List<*>, is Map<*, *> -> StorageEntry(key, StorageValueType.STRUCTURED, json(value) ?: value.toString())
    else -> storageEntryOf(key, value)
}

/** NSNumber hides whether it is a Bool, an integer or a floating point number. */
@OptIn(ExperimentalForeignApi::class)
private fun numberEntry(key: String, number: NSNumber): StorageEntry {
    val ref = CFBridgingRetain(number)
    val isBool = CFGetTypeID(ref) == CFBooleanGetTypeID()
    CFRelease(ref)
    if (isBool) return StorageEntry(key, StorageValueType.BOOLEAN, number.boolValue.toString())
    val type = number.objCType?.toKString().orEmpty()
    return if (type == "f" || type == "d") {
        StorageEntry(key, StorageValueType.DOUBLE, number.doubleValue.toString())
    } else {
        val long = number.longLongValue
        if (long in Int.MIN_VALUE..Int.MAX_VALUE) {
            StorageEntry(key, StorageValueType.INT, long.toString())
        } else {
            StorageEntry(key, StorageValueType.LONG, long.toString())
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun json(value: Any): String? {
    if (!NSJSONSerialization.isValidJSONObject(value)) return null
    val data = NSJSONSerialization.dataWithJSONObject(value, NSJSONWritingSortedKeys, null) ?: return null
    return NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString()
}
