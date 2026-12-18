package io.github.orioneee.internal.room

import io.github.orioneee.AxerBundledSQLiteDriver
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.launch
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.NSFileSize

/**
 * Databases the host app opens itself. Axer does not see their writes, so while somebody looks at
 * the inspector the files are checked for changes every [CHECK_INTERVAL_MS].
 */
internal object RegisteredDatabases {
    private const val CHECK_INTERVAL_MS = 1_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val registered = MutableStateFlow<Set<String>>(emptySet())

    fun register(path: String) {
        if (path in registered.getAndUpdate { it + path }) return
        val driver = AxerBundledSQLiteDriver.instance
        driver.register(path, SystemSQLite::open)
        scope.launch {
            var last = stamp(path)
            driver._changeDataFlow.subscriptionCount.collectLatest { watchers ->
                while (watchers > 0) {
                    val current = stamp(path)
                    if (current != last) {
                        last = current
                        driver._changeDataFlow.tryEmit(path)
                    }
                    delay(CHECK_INTERVAL_MS)
                }
            }
        }
    }

    /** In WAL mode writes land in the -wal file first. */
    @OptIn(ExperimentalForeignApi::class)
    private fun stamp(path: String): List<Any?> = listOf(path, "$path-wal").flatMap { file ->
        val attributes = NSFileManager.defaultManager.attributesOfItemAtPath(file, error = null)
        listOf(attributes?.get(NSFileModificationDate), attributes?.get(NSFileSize))
    }
}
