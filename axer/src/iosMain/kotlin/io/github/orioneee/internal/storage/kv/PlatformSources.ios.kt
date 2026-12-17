package io.github.orioneee.internal.storage.kv

import io.github.orioneee.internal.storage.AxerSettings
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.flow.first
import platform.Foundation.NSBundle
import platform.Foundation.NSFileManager
import platform.Foundation.NSHomeDirectory
import platform.Foundation.NSUserDefaults

/** Axer's own settings suite, not the app's. */
private const val AXER_SETTINGS = "AxerSettings"

@OptIn(ExperimentalForeignApi::class)
internal actual suspend fun discoverPlatformSources(
    known: Map<String, KeyValueSource>,
): Map<String, KeyValueSource> {
    val found = LinkedHashMap<String, KeyValueSource>()
    val bundleId = NSBundle.mainBundle.bundleIdentifier

    // The app's standard defaults; NSUserDefaults.standardUserDefaults writes to the bundle id's domain.
    if (bundleId != null) {
        val id = "ud:standard"
        found[id] = known[id] ?: UserDefaultsSource(id, "Standard", NSUserDefaults.standardUserDefaults, bundleId)
    }

    // Suites are plists next to the standard one, in Library/Preferences.
    val directory = NSHomeDirectory() + "/Library/Preferences"
    val files = NSFileManager.defaultManager.contentsOfDirectoryAtPath(directory, null).orEmpty()
    val suites = files.mapNotNull { (it as? String)?.takeIf { name -> name.endsWith(".plist") }?.removeSuffix(".plist") }
        .filter { it != bundleId && it != AXER_SETTINGS && !it.startsWith("com.apple.") }
    for (suite in suites.sorted()) {
        val id = "ud:$suite"
        val defaults = NSUserDefaults(suiteName = suite)
        found[id] = known[id] ?: UserDefaultsSource(id, suite, defaults, suite)
    }

    if (AxerSettings.enableSecureStorageMonitor.asFlow().first()) {
        found["keychain"] = known["keychain"] ?: KeychainSource()
    }
    return found
}
