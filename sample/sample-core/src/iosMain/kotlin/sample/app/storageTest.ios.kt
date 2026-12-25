package sample.app

import io.github.orioneee.Axer
import io.github.orioneee.registerUserDefaults
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFRetain
import platform.CoreFoundation.CFStringRef
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSMutableDictionary
import platform.Foundation.NSURL
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.setValue
import platform.Security.SecItemAdd
import platform.Security.SecItemDelete
import platform.Security.SecItemUpdate
import platform.Security.errSecDuplicateItem
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrServer
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecClassInternetPassword
import platform.Security.kSecValueData
import kotlin.random.Random

private const val SUITE = "group.sample.shared"
private val defaults get() = NSUserDefaults.standardUserDefaults
private val suite by lazy { NSUserDefaults(suiteName = SUITE) }

@OptIn(ExperimentalForeignApi::class)
internal actual fun dataStorePath(fileName: String): String {
    val directory: NSURL? = NSFileManager.defaultManager.URLForDirectory(
        directory = NSDocumentDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = true,
        error = null,
    )
    return requireNotNull(directory?.path) + "/" + fileName
}

internal actual val platformStorageTitle = "UserDefaults & Keychain"

// The standard defaults and suites with a plist are found without this; registering shows the
// suite before its first write.
internal actual fun registerPlatformStores() = Axer.registerUserDefaults(SUITE)

@OptIn(ExperimentalForeignApi::class)
internal actual fun platformStorageActions(): List<StorageAction> = listOf(
    StorageAction("Defaults: all types") {
        defaults.setObject(randomName(), "user_name")
        defaults.setInteger(defaults.integerForKey("launch_count") + 1, "launch_count")
        defaults.setDouble(Random.nextDouble(), "volume")
        defaults.setBool(Random.nextBoolean(), "notifications")
        defaults.setObject(randomTags().toList(), "tags")
        defaults.setObject(mapOf("theme" to "dark", "fontSize" to 14), "appearance")
        defaults.setObject(NSDate(), "last_opened")
    },
    StorageAction("Defaults: toggle") {
        defaults.setBool(!defaults.boolForKey("notifications"), "notifications")
    },
    StorageAction("Defaults: burst 50") {
        repeat(50) { defaults.setInteger(defaults.integerForKey("counter") + 1, "counter") }
    },
    StorageAction("Defaults: remove") {
        defaults.removeObjectForKey("user_name")
    },
    StorageAction("Suite: write") {
        suite.setObject(listOf("A", "B", "C").random(), "variant")
        suite.setBool(Random.nextBoolean(), "new_checkout")
    },
    StorageAction("Keychain: token") {
        saveKeychainItem(kSecClassGenericPassword, kSecAttrService, "sample.app.auth", "user@example.com", "token-${Random.nextInt(100000)}")
    },
    StorageAction("Keychain: password") {
        saveKeychainItem(kSecClassInternetPassword, kSecAttrServer, "api.example.com", "alice", "pa55-${Random.nextInt(1000)}")
    },
    StorageAction("Keychain: delete") {
        deleteKeychainItem(kSecClassGenericPassword, kSecAttrService, "sample.app.auth")
        deleteKeychainItem(kSecClassInternetPassword, kSecAttrServer, "api.example.com")
    },
)

@OptIn(ExperimentalForeignApi::class)
private fun key(ref: CFStringRef?): String = CFBridgingRelease(CFRetain(ref)) as String

@OptIn(ExperimentalForeignApi::class)
private fun query(itemClass: CFStringRef?, whereAttribute: CFStringRef?, where: String, account: String? = null) =
    NSMutableDictionary().apply {
        setValue(key(itemClass), forKey = key(kSecClass))
        setValue(where, forKey = key(whereAttribute))
        if (account != null) setValue(account, forKey = key(kSecAttrAccount))
    }

@OptIn(ExperimentalForeignApi::class)
private fun saveKeychainItem(itemClass: CFStringRef?, whereAttribute: CFStringRef?, where: String, account: String, secret: String) {
    val data = secret.encodeToByteArray().usePinned { NSData.create(bytes = it.addressOf(0), length = it.get().size.convert()) }
    val add = query(itemClass, whereAttribute, where, account).apply { setValue(data, forKey = key(kSecValueData)) }
    val status = withCF(add) { SecItemAdd(it, null) }
    if (status == errSecDuplicateItem) {
        val update = NSMutableDictionary().apply { setValue(data, forKey = key(kSecValueData)) }
        withCF(query(itemClass, whereAttribute, where, account)) { q -> withCF(update) { SecItemUpdate(q, it) } }
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun deleteKeychainItem(itemClass: CFStringRef?, whereAttribute: CFStringRef?, where: String) {
    withCF(query(itemClass, whereAttribute, where)) { SecItemDelete(it) }
}

@OptIn(ExperimentalForeignApi::class)
private inline fun <T> withCF(dictionary: NSMutableDictionary, block: (CFDictionaryRef?) -> T): T {
    val ref = CFBridgingRetain(dictionary)
    try {
        return block(ref?.reinterpret())
    } finally {
        if (ref != null) CFRelease(ref)
    }
}
