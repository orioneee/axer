package io.github.orioneee

import io.github.orioneee.internal.storage.kv.StorageMonitor
import io.github.orioneee.internal.storage.kv.UserDefaultsSource
import platform.Foundation.NSUserDefaults

/**
 * Shows a UserDefaults suite in the Storage tab. Suites the app has already written to are found
 * without this; register one to see it before its first write, or one shared through an app group.
 */
fun Axer.registerUserDefaults(suiteName: String) {
    StorageMonitor.register(
        UserDefaultsSource("ud:$suiteName", suiteName, NSUserDefaults(suiteName = suiteName), suiteName)
    )
}
