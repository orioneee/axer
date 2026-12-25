package io.github.orioneee

import android.content.SharedPreferences
import io.github.orioneee.internal.capture.AxerEncryptedPreferencesCapture
import io.github.orioneee.internal.storage.kv.SharedPreferencesSource
import io.github.orioneee.internal.storage.kv.StorageMonitor

/**
 * Shows [preferences] in the Storage tab under [name]. Plain SharedPreferences files are found
 * without this; use it for EncryptedSharedPreferences, whose file only holds ciphertext.
 * Pass the file name as [name] to show this instance in place of the encrypted file.
 */
fun Axer.registerSharedPreferences(name: String, preferences: SharedPreferences) {
    AxerEncryptedPreferencesCapture.onManual(preferences)
    StorageMonitor.register(
        SharedPreferencesSource(id = "sp:$name", name = name, preferences = preferences, isRegistered = true)
    )
}
