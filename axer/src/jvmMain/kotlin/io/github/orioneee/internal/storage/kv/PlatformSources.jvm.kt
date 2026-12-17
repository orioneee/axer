package io.github.orioneee.internal.storage.kv

/**
 * Nothing to find on the desktop: java.util.prefs is shared by every Java app of the user, so only
 * nodes registered with Axer.registerPreferences are shown.
 */
internal actual suspend fun discoverPlatformSources(
    known: Map<String, KeyValueSource>,
): Map<String, KeyValueSource> = emptyMap()
