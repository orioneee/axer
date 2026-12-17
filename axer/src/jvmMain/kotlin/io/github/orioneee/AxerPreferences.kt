package io.github.orioneee

import io.github.orioneee.internal.storage.kv.JavaPreferencesSource
import io.github.orioneee.internal.storage.kv.StorageMonitor
import java.util.prefs.Preferences

/**
 * Shows a java.util.prefs node in the Storage tab, e.g.
 * `Axer.registerPreferences("Settings", Preferences.userRoot().node("com/example/app"))`.
 */
fun Axer.registerPreferences(name: String, node: Preferences) {
    StorageMonitor.register(JavaPreferencesSource(name, node))
}
