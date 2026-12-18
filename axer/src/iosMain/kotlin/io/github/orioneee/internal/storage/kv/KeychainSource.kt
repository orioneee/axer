package io.github.orioneee.internal.storage.kv

import io.github.orioneee.internal.domain.storage.StorageDetail
import io.github.orioneee.internal.domain.storage.StorageEntry
import io.github.orioneee.internal.domain.storage.StorageKind
import io.github.orioneee.internal.domain.storage.StorageValueType
import io.github.orioneee.internal.domain.storage.parseStorageValue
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFDictionarySetValue
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFRetain
import platform.CoreFoundation.CFStringRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSISO8601DateFormatter
import platform.Foundation.NSMutableDictionary
import platform.Foundation.create
import platform.Foundation.setValue
import platform.Security.SecCopyErrorMessageString
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.SecItemUpdate
import platform.Security.errSecInteractionNotAllowed
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessGroup
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrAuthenticationType
import platform.Security.kSecAttrCreationDate
import platform.Security.kSecAttrLabel
import platform.Security.kSecAttrModificationDate
import platform.Security.kSecAttrPath
import platform.Security.kSecAttrPort
import platform.Security.kSecAttrProtocol
import platform.Security.kSecAttrSecurityDomain
import platform.Security.kSecAttrServer
import platform.Security.kSecAttrService
import platform.Security.kSecAttrSynchronizable
import platform.Security.kSecAttrSynchronizableAny
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecClassInternetPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitAll
import platform.Security.kSecReturnAttributes
import platform.Security.kSecReturnData
import platform.Security.kSecUseAuthenticationUI
import platform.Security.kSecUseAuthenticationUIFail
import platform.Security.kSecValueData
import kotlin.io.encoding.Base64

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

    private class Item(val isInternet: Boolean, val attributes: Map<String, Any?>) {
        operator fun get(attribute: CFStringRef?): Any? = attributes[str(attribute)]
        val itemClass get() = if (isInternet) kSecClassInternetPassword else kSecClassGenericPassword

        /** What tells the items of a class apart: the Keychain never holds two with the same ones. */
        val identity
            get() = if (isInternet) {
                listOf(
                    kSecAttrServer, kSecAttrAccount, kSecAttrAccessGroup, kSecAttrSynchronizable, kSecAttrPort,
                    kSecAttrProtocol, kSecAttrPath, kSecAttrSecurityDomain, kSecAttrAuthenticationType,
                )
            } else {
                listOf(kSecAttrService, kSecAttrAccount, kSecAttrAccessGroup, kSecAttrSynchronizable)
            }
    }

    private val edits = MutableStateFlow(0)

    // Starts over after an edit, to show it at once.
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun entries(): Flow<List<StorageEntry>> =
        edits.flatMapLatest { polling(2_000) { read() } }.distinctUntilChanged().flowOn(Dispatchers.IO)

    override suspend fun size(): Int = withContext(Dispatchers.IO) { listItems().size }

    override suspend fun set(key: String, type: StorageValueType, value: String) = withContext(Dispatchers.IO) {
        parseStorageValue(type, value) // the Keychain holds bytes: what is typed is stored as text
        val item = listItems()[key] ?: throw StorageException("No Keychain item $key. New items can't be added here")
        val update = NSMutableDictionary().apply { put(kSecValueData, value.encodeToByteArray().toNSData()) }
        check(withCF(identify(item)) { query -> withCF(update) { SecItemUpdate(query, it) } }, "update")
        edits.update { it + 1 }
    }

    override suspend fun remove(key: String) = withContext(Dispatchers.IO) {
        val item = listItems()[key] ?: throw StorageException("No Keychain item $key")
        check(withCF(identify(item)) { SecItemDelete(it) }, "delete")
        edits.update { it + 1 }
    }

    override suspend fun reveal(key: String): StorageEntry? = withContext(Dispatchers.IO) {
        val item = listItems()[key] ?: return@withContext null
        // Without kSecUseAuthenticationUIFail: the system asks for Face ID or the passcode.
        val (status, data) = copyMatching(identify(item).apply { putTrue(kSecReturnData) })
        check(status, "read")
        entry(key, item, status, data as? NSData)
    }

    private fun read(): List<StorageEntry> = listItems().map { (key, item) ->
        val (status, data) = copyMatching(identify(item).apply {
            putTrue(kSecReturnData)
            // Never prompt while listing: protected items come back as "interaction not allowed".
            @Suppress("DEPRECATION")
            put(kSecUseAuthenticationUI, str(kSecUseAuthenticationUIFail))
        })
        entry(key, item, status, data as? NSData)
    }.sortedBy { it.title }

    private fun listItems(): Map<String, Item> {
        val result = LinkedHashMap<String, Item>()
        for (isInternet in listOf(false, true)) {
            val (status, list) = copyMatching(NSMutableDictionary().apply {
                put(kSecClass, str(if (isInternet) kSecClassInternetPassword else kSecClassGenericPassword))
                putTrue(kSecReturnAttributes)
                put(kSecMatchLimit, str(kSecMatchLimitAll))
                // Items synced through iCloud Keychain are left out otherwise.
                put(kSecAttrSynchronizable, str(kSecAttrSynchronizableAny))
            })
            if (status == errSecItemNotFound) continue
            check(status, "read")
            (list as? List<*>)?.forEach { raw ->
                val attributes = (raw as? Map<*, *>)?.entries?.associate { (k, v) -> k.toString() to v } ?: return@forEach
                val item = Item(isInternet, attributes)
                result[keyOf(item)] = item
            }
        }
        return result
    }

    /** Class, service or server, account and access group; then whatever else is set. */
    private fun keyOf(item: Item): String {
        val values = item.identity.map { text(item[it]) }
        return (listOf(str(item.itemClass)) + values.take(3) + values.drop(3).filter { it.isNotEmpty() && it != "0" })
            .joinToString("|")
    }

    /** A query matching exactly [item]. */
    private fun identify(item: Item) = NSMutableDictionary().apply {
        put(kSecClass, str(item.itemClass))
        for (attribute in item.identity) item[attribute]?.let { put(attribute, it) }
    }

    private fun entry(key: String, item: Item, status: Int, data: NSData?): StorageEntry {
        val where = text(if (item.isInternet) item[kSecAttrServer] else item[kSecAttrService])
        val account = text(item[kSecAttrAccount])
        val title = listOf(account.ifEmpty { "(no account)" }, where).filter { it.isNotEmpty() }.joinToString(" @ ")
        val details = buildList {
            fun add(name: String, attribute: CFStringRef?, show: (Any) -> String = ::text) {
                item[attribute]?.let(show)?.takeIf { it.isNotEmpty() && it != "0" }?.let { add(StorageDetail(name, it)) }
            }
            add(StorageDetail("Class", if (item.isInternet) "Internet password" else "Generic password"))
            add(StorageDetail(if (item.isInternet) "Server" else "Service", where))
            add(StorageDetail("Account", account))
            add("Port", kSecAttrPort)
            add("Protocol", kSecAttrProtocol)
            add("Path", kSecAttrPath)
            add("Access group", kSecAttrAccessGroup)
            add("Accessible", kSecAttrAccessible) { accessibility(text(it)) }
            add("iCloud sync", kSecAttrSynchronizable) { if (it == true || text(it) == "1") "Yes" else "No" }
            add("Label", kSecAttrLabel)
            add("Created", kSecAttrCreationDate) { (it as? NSDate)?.let(::iso).orEmpty() }
            add("Modified", kSecAttrModificationDate) { (it as? NSDate)?.let(::iso).orEmpty() }
            if (status != errSecSuccess && status != errSecInteractionNotAllowed) add(StorageDetail("Not readable", message(status)))
        }
        val bytes = data?.toByteArray()
        val string = bytes?.let { runCatching { it.decodeToString(throwOnInvalidSequence = true) }.getOrNull() }
        return when {
            status == errSecInteractionNotAllowed -> StorageEntry(key, StorageValueType.BYTES, null, title, details, isLocked = true)
            bytes == null -> StorageEntry(key, StorageValueType.NULL, null, title, details)
            string != null -> StorageEntry(key, StorageValueType.STRING, string, title, details)
            else -> StorageEntry(key, StorageValueType.BYTES, Base64.encode(bytes), title, details)
        }
    }

    /** Most attributes are strings or numbers, but apps may also use data for an account. */
    private fun text(value: Any?): String = when (value) {
        null -> ""
        is NSData -> value.toByteArray().let { bytes ->
            runCatching { bytes.decodeToString(throwOnInvalidSequence = true) }.getOrElse { Base64.encode(bytes) }
        }
        else -> value.toString()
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
        if (status != errSecSuccess) throw StorageException("Keychain $action failed: ${message(status)}")
    }

    private fun message(status: Int): String =
        "${(CFBridgingRelease(SecCopyErrorMessageString(status, null)) as? String).orEmpty()} (status $status)".trim()
}

/** A CF constant (kSecClass…) as the string the Keychain's dictionaries use. */
@OptIn(ExperimentalForeignApi::class)
private fun str(ref: CFStringRef?): String = CFBridgingRelease(CFRetain(ref)) as String

@OptIn(ExperimentalForeignApi::class)
private fun NSMutableDictionary.put(key: CFStringRef?, value: Any) = setValue(value, forKey = str(key))

/** A Kotlin `true` becomes an NSNumber, not a CFBoolean, and the Keychain refuses it (errSecParam). */
@OptIn(ExperimentalForeignApi::class)
private fun NSMutableDictionary.putTrue(key: CFStringRef?) =
    withCF(this) { CFDictionarySetValue(it, key, kCFBooleanTrue) }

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
