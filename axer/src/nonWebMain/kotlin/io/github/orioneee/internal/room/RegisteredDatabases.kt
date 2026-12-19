package io.github.orioneee.internal.room

import io.github.orioneee.AxerBundledSQLiteDriver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.launch

/**
 * Databases the host app opens itself. Axer does not see their writes, so while somebody looks at
 * the inspector the files are checked for changes every [CHECK_INTERVAL_MS].
 */
internal object RegisteredDatabases {
    private const val CHECK_INTERVAL_MS = 1_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val registered = MutableStateFlow<Set<String>>(emptySet())

    /** [opener] must use the same copy of SQLite as the host. */
    fun register(path: String, opener: InspectorOpener) {
        if (path in registered.getAndUpdate { it + path }) return
        val driver = AxerBundledSQLiteDriver.instance
        driver.register(path, opener)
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
    private fun stamp(path: String): List<Any?> = listOf(path, "$path-wal").map(::fileStamp)
}

/** Changes whenever the file is written to: its modification time and size. */
internal expect fun fileStamp(path: String): Any?
