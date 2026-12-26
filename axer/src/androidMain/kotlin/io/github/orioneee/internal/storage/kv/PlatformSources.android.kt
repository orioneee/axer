package io.github.orioneee.internal.storage.kv

import android.content.Context
import io.github.orioneee.internal.AxerAppContext
import java.io.File

/** Axer's own settings file, not the app's. */
private const val AXER_SETTINGS = "AxerSettings"

internal actual suspend fun discoverPlatformSources(
    known: Map<String, KeyValueSource>,
): Map<String, KeyValueSource> {
    val context = AxerAppContext.get()
    val directory = File(context.applicationInfo.dataDir, "shared_prefs")
    val names = directory.listFiles { file -> file.name.endsWith(".xml") }
        .orEmpty()
        .map { it.name.removeSuffix(".xml") }
        .filter { it != AXER_SETTINGS }
    val found = LinkedHashMap<String, KeyValueSource>()
    for (name in names.sorted()) {
        val id = "sp:$name"
        found[id] = (known[id] as? SharedPreferencesSource)?.takeIf { it.isCurrent }
            ?: SharedPreferencesSource(id = id, name = name, isRegistered = false) {
                context.getSharedPreferences(name, Context.MODE_PRIVATE)
            }
    }
    found["android-keystore"] = known["android-keystore"] ?: AndroidKeystoreSource()
    return found
}
