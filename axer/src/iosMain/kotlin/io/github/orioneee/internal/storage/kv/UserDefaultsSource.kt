package io.github.orioneee.internal.storage.kv

import io.github.orioneee.internal.domain.storage.StorageEntry
import io.github.orioneee.internal.domain.storage.StorageKind
import io.github.orioneee.internal.domain.storage.StorageValueType
import io.github.orioneee.internal.domain.storage.parseStorageValue
import io.github.orioneee.internal.domain.storage.storageEntryOf
import io.github.orioneee.internal.utils.AxerLock
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.convert
import kotlinx.cinterop.toKString
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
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

private const val OTHER_PROCESSES_MS = 2_000L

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
        // Writes come from any thread: the lock keeps the snapshots in the order they were taken.
        val lock = AxerLock()
        fun sendSnapshot() {
            lock.lock()
            try {
                trySend(snapshot())
            } finally {
                lock.unlock()
            }
        }

        val center = NSNotificationCenter.defaultCenter
        val observer = center.addObserverForName(NSUserDefaultsDidChangeNotification, null, null) { _ -> sendSnapshot() }
        // The notification is only about this process: a widget or an extension may write to the suite too.
        launch {
            while (true) {
                sendSnapshot()
                delay(OTHER_PROCESSES_MS)
            }
        }
        awaitClose { center.removeObserver(observer) }
    }.buffer(64, BufferOverflow.DROP_OLDEST).distinctUntilChanged()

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
            is Set<*> -> defaults.setObject(parsed.toList(), key)
            else -> throw StorageException("${type.label} values can't be stored in UserDefaults")
        }
    }

    override suspend fun remove(key: String) = defaults.removeObjectForKey(key)
}

@OptIn(ExperimentalForeignApi::class)
private fun userDefaultsEntry(key: String, value: Any?): StorageEntry = when (value) {
    // Kotlin types, so before NSNumber, which these are as well.
    is Boolean, is Float -> storageEntryOf(key, value)
    is NSNumber -> numberEntry(key, value)
    is NSDate -> StorageEntry(key, StorageValueType.DATE, NSISO8601DateFormatter().stringFromDate(value))
    is NSData -> StorageEntry(key, StorageValueType.BYTES, value.base64EncodedStringWithOptions(0u))
    is List<*>, is Map<*, *> -> StorageEntry(
        key = key,
        // UserDefaults has no sets: one is stored as an array of different strings, in the order given.
        type = if (value is List<*> && value.all { it is String } && value.toSet().size == value.size) {
            StorageValueType.STRING_SET
        } else {
            StorageValueType.STRUCTURED
        },
        value = json(value) ?: value.toString(),
    )
    else -> storageEntryOf(key, value)
}

/** UserDefaults has one integer type: shown as Int when it fits. */
@OptIn(ExperimentalForeignApi::class)
private fun numberEntry(key: String, number: NSNumber): StorageEntry {
    if (number.objCType?.toKString() == "d") return StorageEntry(key, StorageValueType.DOUBLE, number.doubleValue.toString())
    val long = number.longLongValue
    val type = if (long in Int.MIN_VALUE..Int.MAX_VALUE) StorageValueType.INT else StorageValueType.LONG
    return StorageEntry(key, type, long.toString())
}

@OptIn(ExperimentalForeignApi::class)
private fun json(value: Any): String? {
    if (!NSJSONSerialization.isValidJSONObject(value)) return null
    val data = NSJSONSerialization.dataWithJSONObject(value, NSJSONWritingSortedKeys, null) ?: return null
    return NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString()
}
