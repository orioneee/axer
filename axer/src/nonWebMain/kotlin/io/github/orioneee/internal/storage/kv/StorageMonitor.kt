package io.github.orioneee.internal.storage.kv

import io.github.orioneee.internal.domain.storage.KeyValueStoreInfo
import io.github.orioneee.internal.domain.storage.StorageChange
import io.github.orioneee.internal.domain.storage.StorageEntry
import io.github.orioneee.internal.domain.storage.StorageValueType
import io.github.orioneee.internal.domain.storage.diffStorage
import io.github.orioneee.internal.storage.AxerSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * Finds the app's key-value stores, watches the observable ones from app start and keeps the
 * session's change history (the last [MAX_HISTORY] changes, in memory).
 */
internal object StorageMonitor {
    private const val MAX_HISTORY = 2_000
    private const val RESCAN_MS = 5_000L

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO +
                CoroutineExceptionHandler { _, e -> println("Axer: storage monitor: $e") }
    )

    private val registered = MutableStateFlow<Map<String, KeyValueSource>>(emptyMap())
    private val discovered = MutableStateFlow<Map<String, KeyValueSource>>(emptyMap())
    private val includeSecure = MutableStateFlow(false)
    private val enabled = MutableStateFlow(false)

    /** Latest content of each watched store. */
    private val snapshots = MutableStateFlow<Map<String, List<StorageEntry>>>(emptyMap())
    private val trackers = MutableStateFlow<Map<String, Job>>(emptyMap())
    private val trackLock = Mutex()
    private val scanLock = Mutex()
    private val historyLock = Mutex()

    private val _history = MutableStateFlow<List<StorageChange>>(emptyList())
    val history: StateFlow<List<StorageChange>> = _history.asStateFlow()
    private var nextChangeId = 1L

    private val started = MutableStateFlow(false)

    private val sources: Flow<List<KeyValueSource>> =
        combine(registered, discovered, includeSecure) { reg, found, secure ->
            // A registered store replaces one found under the same id.
            (found + reg).values.filter { secure || !it.isSecure }
                .sortedWith(compareBy({ it.isSecure }, { it.group }, { it.name.lowercase() }))
        }

    /** Starts watching once Axer is used; does nothing after the first call. */
    fun start() {
        if (!started.compareAndSet(expect = false, update = true)) return
        scope.launch {
            combine(
                AxerSettings.enableStorageMonitor.asFlow(),
                AxerSettings.enableSecureStorageMonitor.asFlow(),
            ) { storage, secure -> storage to secure }
                .distinctUntilChanged()
                .collect { (storage, secure) ->
                    enabled.value = storage
                    includeSecure.value = secure
                    if (storage) rescan() else stopTracking()
                    retrack()
                }
        }
        scope.launch { registered.collect { retrack() } }
        scope.launch { includeSecure.collect { retrack() } }
    }

    fun register(source: KeyValueSource) {
        registered.update { it + (source.id to source) }
        start()
    }

    fun stores(): Flow<List<KeyValueStoreInfo>> = flow {
        start()
        // Also counts again: stores that are not watched don't report their changes.
        val rescans = flow {
            while (true) {
                if (enabled.value) rescan()
                emit(Unit)
                delay(RESCAN_MS)
            }
        }
        emitAll(combine(sources, snapshots, rescans) { list, snaps, _ ->
            list.map { source ->
                val count = snaps[source.id]?.size ?: runCatching { source.size() }.getOrNull()
                source.info(count)
            }
        })
    }.distinctUntilChanged()

    fun entries(storeId: String): Flow<List<StorageEntry>> = flow {
        start()
        val source = find(storeId)
        if (trackers.value[storeId]?.isActive == true) {
            emitAll(snapshots.map { it[storeId] }.filterNotNull().distinctUntilChanged())
        } else {
            emitAll(source.entries())
        }
    }

    suspend fun set(storeId: String, key: String, type: StorageValueType, value: String) {
        val source = find(storeId)
        if (!source.isEditable) throw StorageException("${source.name} is read-only")
        source.set(key, type, value)
    }

    suspend fun remove(storeId: String, key: String) {
        val source = find(storeId)
        if (!source.isDeletable) throw StorageException("${source.name} is read-only")
        source.remove(key)
    }

    suspend fun reveal(storeId: String, key: String): StorageEntry =
        find(storeId).reveal(key) ?: throw StorageException("No value for $key")

    fun clearHistory(storeId: String?) {
        _history.update { all -> if (storeId == null) emptyList() else all.filter { it.storeId != storeId } }
    }

    private suspend fun find(storeId: String): KeyValueSource {
        (registered.value[storeId] ?: discovered.value[storeId])?.let { return it }
        rescan()
        return discovered.value[storeId] ?: throw StorageException("No store $storeId")
    }

    private suspend fun rescan() = scanLock.withLock {
        val known = discovered.value
        val found = try {
            discoverPlatformSources(known)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            println("Axer: failed to look for key-value stores: $e")
            return@withLock
        }
        if (found != known) {
            discovered.value = found
            retrack()
        }
    }

    /** Watches every observable store while the monitor is on. */
    private suspend fun retrack() = trackLock.withLock {
        val wanted = if (enabled.value) {
            (discovered.value + registered.value).values
                .filter { it.isObservable && (includeSecure.value || !it.isSecure) }
                .associateBy { it.id }
        } else {
            emptyMap()
        }
        val running = trackers.value.toMutableMap()
        (running.keys - wanted.keys).forEach { id ->
            running.remove(id)?.cancel()
            snapshots.update { it - id }
        }
        for ((id, source) in wanted) {
            // A store registered again under the same id is a new instance: watch that one.
            if (running[id]?.isActive == true && tracked[id] === source) continue
            running[id]?.cancel()
            snapshots.update { it - id }
            tracked[id] = source
            running[id] = scope.launch { track(source) }
        }
        trackers.value = running
    }

    // The instance each tracker watches; only touched under trackLock.
    private val tracked = HashMap<String, KeyValueSource>()

    private suspend fun stopTracking() = trackLock.withLock {
        trackers.value.values.forEach { it.cancel() }
        trackers.value = emptyMap()
        tracked.clear()
        snapshots.value = emptyMap()
    }

    @OptIn(ExperimentalTime::class)
    private suspend fun track(source: KeyValueSource) {
        var previous: List<StorageEntry>? = null
        try {
            source.entries().collect { new ->
                val old = previous
                previous = new
                snapshots.update { it + (source.id to new) }
                // The first snapshot is the starting point, not a change.
                if (old != null) record(source, old, new, Clock.System.now().toEpochMilliseconds())
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            println("Axer: stopped watching ${source.name}: $e")
        }
    }

    private suspend fun record(source: KeyValueSource, old: List<StorageEntry>, new: List<StorageEntry>, time: Long) =
        historyLock.withLock {
            val changes = diffStorage(source.id, source.name, old, new, time, nextId = { nextChangeId++ })
            if (changes.isNotEmpty()) _history.update { (it + changes).takeLast(MAX_HISTORY) }
        }
}

/**
 * The platform's own stores (SharedPreferences files, UserDefaults suites, the Keychain…).
 * Returns the instances in [known] for stores that are still there, so watching continues.
 */
internal expect suspend fun discoverPlatformSources(known: Map<String, KeyValueSource>): Map<String, KeyValueSource>
