package io.github.orioneee.internal.storage.kv

import io.github.orioneee.internal.domain.storage.StorageDetail
import io.github.orioneee.internal.domain.storage.StorageEntry
import io.github.orioneee.internal.domain.storage.StorageKind
import io.github.orioneee.internal.domain.storage.StorageValueType
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFRetain
import platform.CoreFoundation.CFStringRef
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFTypeRefVar
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSISO8601DateFormatter
import platform.Foundation.NSMutableDictionary
import platform.Foundation.create
import platform.Foundation.setValue
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.SecItemUpdate
import platform.Security.errSecInteractionNotAllowed
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessGroup
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrCreationDate
import platform.Security.kSecAttrLabel
import platform.Security.kSecAttrModificationDate
import platform.Security.kSecAttrServer
import platform.Security.kSecAttrService
import platform.Security.kSecAttrSynchronizable
import platform.Security.kSecAttrSynchronizableAny
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecClassInternetPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitAll
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnAttributes
import platform.Security.kSecReturnData
import platform.Security.kSecUseAuthenticationUI
import platform.Security.kSecUseAuthenticationUIFail
import platform.Security.kSecValueData

/**
 * The app's Keychain passwords (generic and internet), with their values. Items behind Face ID
 * or a passcode are listed locked and read only when asked to, so browsing never prompts.
 */
@OptIn(ExperimentalForeignApi::class)
internal class KeychainSource : KeyValueSource {
    override val id = "keychain"
    override val name = "Passwords"
    override val kind = StorageKind.Keychain
    override val isEditable = true
    override val isSecure = true
    override val isObservable = false
    override val note = "Keychain items outlive the app: they stay after it is deleted and reinstalled."

    private class Item(val itemClass: String, val attributes: Map<String, Any?>)

    // Entry key → the item, from the last read; edits find their item here.
    private var items: Map<String, Item> = emptyMap()

    override fun entries(): Flow<List<StorageEntry>> = polling(2_000) { read() }.flowOn(Dispatchers.IO)

    override suspend fun size(): Int = withContext(Dispatchers.IO) { listItems().size }

    override suspend fun set(key: String, type: StorageValueType, value: String) = withContext(Dispatchers.IO) {
        val item = items[key] ?: throw StorageException("New Keychain items can't be added here")
        val update = NSMutableDictionary().apply { setValue(value.encodeToByteArray().toNSData(), forKey = str(kSecValueData)) }
        val status = withCF(identify(item)) { query -> withCF(update) { SecItemUpdate(query, it) } }
        check(status, "update")
    }

    override suspend fun remove(key: String) = withContext(Dispatchers.IO) {
        val item = items[key] ?: throw StorageException("No Keychain item $key")
        check(withCF(identify(item)) { SecItemDelete(it) }, "delete")
    }

    override suspend fun reveal(key: String): StorageEntry? = withContext(Dispatchers.IO) {
        val item = items[key] ?: return@withContext null
        // Without kSecUseAuthenticationUIFail: the system asks for Face ID or the passcode.
        val (status, data) = copyMatching(identify(item).apply {
            setValue(true, forKey = str(kSecReturnData))
            setValue(str(kSecMatchLimitOne), forKey = str(kSecMatchLimit))
        })
        if (status != errSecSuccess) throw StorageException("The Keychain refused to read $key (status $status)")
        entry(key, item, (data as? NSData)?.toByteArray(), locked = false)
    }

    private fun read(): List<StorageEntry> {
        val found = listItems()
        items = found
        return found.map { (key, item) ->
            val (status, data) = copyMatching(identify(item).apply {
                setValue(true, forKey = str(kSecReturnData))
                setValue(str(kSecMatchLimitOne), forKey = str(kSecMatchLimit))
                // Never prompt while listing: protected items come back as "interaction not allowed".
                @Suppress("DEPRECATION")
                setValue(str(kSecUseAuthenticationUIFail), forKey = str(kSecUseAuthenticationUI))
            })
            entry(key, item, (data as? NSData)?.toByteArray(), locked = status == errSecInteractionNotAllowed)
        }.sortedBy { it.title }
    }

    private fun listItems(): Map<String, Item> {
        val result = LinkedHashMap<String, Item>()
        for (itemClass in listOf(str(kSecClassGenericPassword), str(kSecClassInternetPassword))) {
            val (status, list) = copyMatching(NSMutableDictionary().apply {
                setValue(itemClass, forKey = str(kSecClass))
                setValue(true, forKey = str(kSecReturnAttributes))
                setValue(str(kSecMatchLimitAll), forKey = str(kSecMatchLimit))
                // Items synced through iCloud Keychain are left out otherwise.
                setValue(str(kSecAttrSynchronizableAny), forKey = str(kSecAttrSynchronizable))
            })
            if (status == errSecItemNotFound) continue
            if (status != errSecSuccess) continue
            (list as? List<*>)?.forEach { raw ->
                val attributes = (raw as? Map<*, *>)?.entries?.associate { (k, v) -> k.toString() to v } ?: return@forEach
                val item = Item(itemClass, attributes)
                result[keyOf(item)] = item
            }
        }
        return result
    }

    private fun keyOf(item: Item): String = listOf(
        item.itemClass,
        item.attributes[str(kSecAttrService)] ?: item.attributes[str(kSecAttrServer)],
        item.attributes[str(kSecAttrAccount)],
        item.attributes[str(kSecAttrAccessGroup)],
    ).joinToString("|") { it?.toString().orEmpty() }

    /** A query matching exactly [item]. */
    private fun identify(item: Item) = NSMutableDictionary().apply {
        setValue(item.itemClass, forKey = str(kSecClass))
        for (attribute in listOf(kSecAttrService, kSecAttrServer, kSecAttrAccount, kSecAttrAccessGroup)) {
            item.attributes[str(attribute)]?.let { setValue(it, forKey = str(attribute)) }
        }
        setValue(str(kSecAttrSynchronizableAny), forKey = str(kSecAttrSynchronizable))
    }

    private fun entry(key: String, item: Item, data: ByteArray?, locked: Boolean): StorageEntry {
        val a = item.attributes
        val isInternet = item.itemClass == str(kSecClassInternetPassword)
        val where = (if (isInternet) a[str(kSecAttrServer)] else a[str(kSecAttrService)])?.toString().orEmpty()
        val account = a[str(kSecAttrAccount)]?.toString().orEmpty()
        val title = listOf(account.ifEmpty { "(no account)" }, where).filter { it.isNotEmpty() }.joinToString(" @ ")
        val text = data?.let { runCatching { it.decodeToString(throwOnInvalidSequence = true) }.getOrNull() }
        val details = buildList {
            add(StorageDetail("Class", if (isInternet) "Internet password" else "Generic password"))
            add(StorageDetail(if (isInternet) "Server" else "Service", where))
            add(StorageDetail("Account", account))
            a[str(kSecAttrAccessGroup)]?.let { add(StorageDetail("Access group", it.toString())) }
            a[str(kSecAttrAccessible)]?.let { add(StorageDetail("Accessible", accessibility(it.toString()))) }
            a[str(kSecAttrSynchronizable)]?.let { add(StorageDetail("iCloud sync", if (it.toString() == "1" || it == true) "Yes" else "No")) }
            a[str(kSecAttrLabel)]?.let { add(StorageDetail("Label", it.toString())) }
            (a[str(kSecAttrCreationDate)] as? NSDate)?.let { add(StorageDetail("Created", iso(it))) }
            (a[str(kSecAttrModificationDate)] as? NSDate)?.let { add(StorageDetail("Modified", iso(it))) }
        }
        return when {
            locked -> StorageEntry(key, StorageValueType.BYTES, null, title, details, isLocked = true)
            data == null -> StorageEntry(key, StorageValueType.NULL, null, title, details)
            text != null -> StorageEntry(key, StorageValueType.STRING, text, title, details)
            else -> StorageEntry(key, StorageValueType.BYTES, kotlin.io.encoding.Base64.encode(data), title, details)
        }
    }

    private fun accessibility(code: String) = when (code) {
        "ak" -> "When unlocked"
        "aku" -> "When unlocked, this device only"
        "ck" -> "After first unlock"
        "cku" -> "After first unlock, this device only"
        "akpu" -> "When passcode set, this device only"
        "dk" -> "Always"
        "dku" -> "Always, this device only"
        else -> code
    }

    private fun iso(date: NSDate) = NSISO8601DateFormatter().stringFromDate(date)

    private fun check(status: Int, action: String) {
        if (status != errSecSuccess) throw StorageException("Keychain $action failed (status $status)")
    }
}

/** A CF constant (kSecClass…) as the string the Keychain's dictionaries use. */
@OptIn(ExperimentalForeignApi::class)
private fun str(ref: CFStringRef?): String = CFBridgingRelease(CFRetain(ref)) as String

/** [dictionary] as a CFDictionaryRef for the length of [block]. */
@OptIn(ExperimentalForeignApi::class)
private inline fun <T> withCF(dictionary: NSMutableDictionary, block: (CFDictionaryRef?) -> T): T {
    val ref = CFBridgingRetain(dictionary)
    try {
        return block(ref?.reinterpret())
    } finally {
        if (ref != null) CFRelease(ref)
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun copyMatching(query: NSMutableDictionary): Pair<Int, Any?> = memScoped {
    val result = alloc<CFTypeRefVar>()
    val status = withCF(query) { SecItemCopyMatching(it, result.ptr) }
    status to CFBridgingRelease(result.value)
}

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    if (size == 0) return ByteArray(0)
    return bytes!!.readBytes(size)
}

@OptIn(ExperimentalForeignApi::class)
private fun ByteArray.toNSData(): NSData =
    if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.convert()) }
