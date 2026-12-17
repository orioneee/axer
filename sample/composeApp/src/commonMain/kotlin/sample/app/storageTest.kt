package sample.app

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import io.github.orioneee.Axer
import io.github.orioneee.AxerKeyValueStore
import io.github.orioneee.registerDataStore
import io.github.orioneee.registerKeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import okio.Path.Companion.toPath
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** A button of the sample's storage cards. */
internal class StorageAction(val title: String, val run: suspend () -> Unit)

/** Where the sample keeps its DataStore file on this platform. */
internal expect fun dataStorePath(fileName: String): String

/** SharedPreferences + Keystore on Android, UserDefaults + Keychain on iOS, java.util.prefs on desktop. */
internal expect val platformStorageTitle: String
internal expect fun platformStorageActions(): List<StorageAction>

/** Registers the stores Axer can't find by itself on this platform. */
internal expect fun registerPlatformStores()

private val names = listOf("Alice", "Bob", "Charlie", "Dana", "Eve", "Frank")
private val tagPool = listOf("beta", "premium", "tester", "ads-free", "eu", "night-owl")

internal fun randomName() = names.random() + Random.nextInt(100)
internal fun randomTags() = tagPool.shuffled().take(Random.nextInt(1, 4)).toSet()

@OptIn(ExperimentalTime::class)
internal fun nowMs() = Clock.System.now().toEpochMilliseconds()

/** Stores of every kind the sample has, registered once. */
internal object SampleStores {
    private var registered = false

    fun register() {
        if (registered) return
        registered = true
        Axer.registerDataStore("Sample settings", SampleDataStore.store)
        Axer.registerKeyValueStore(SessionCache)
        registerPlatformStores()
    }
}

/** Preferences DataStore, shown through axer-datastore. */
internal object SampleDataStore {
    val store: DataStore<Preferences> by lazy {
        PreferenceDataStoreFactory.createWithPath(
            produceFile = { dataStorePath("sample_settings.preferences_pb").toPath() }
        )
    }

    private val userName = stringPreferencesKey("user_name")
    private val launches = intPreferencesKey("launch_count")
    private val lastSync = longPreferencesKey("last_sync")
    private val volume = floatPreferencesKey("volume")
    private val ratio = doublePreferencesKey("ratio")
    private val darkMode = booleanPreferencesKey("dark_mode")
    private val tags = stringSetPreferencesKey("tags")
    private val counter = intPreferencesKey("counter")

    val actions = listOf(
        StorageAction("Write all types") {
            store.edit {
                it[userName] = randomName()
                it[launches] = (it[launches] ?: 0) + 1
                it[lastSync] = nowMs()
                it[volume] = Random.nextFloat()
                it[ratio] = Random.nextDouble()
                it[darkMode] = Random.nextBoolean()
                it[tags] = randomTags()
            }
        },
        StorageAction("Toggle dark mode") {
            store.edit { it[darkMode] = !(it[darkMode] ?: false) }
        },
        StorageAction("Burst 30") {
            repeat(30) { store.edit { it[counter] = (it[counter] ?: 0) + 1 } }
        },
        StorageAction("Remove name") {
            store.edit { it.remove(userName) }
        },
        StorageAction("Clear") {
            store.edit { it.clear() }
        },
    )
}

/** An in-memory store, to show Axer.registerKeyValueStore for anything else (MMKV, a cache…). */
internal object SessionCache : AxerKeyValueStore {
    override val name = "Session cache"
    override val group = "In memory"

    private val state = MutableStateFlow<Map<String, Any?>>(
        mapOf("session_started" to nowMs(), "screen" to "home", "feature_flags" to setOf("new_checkout"))
    )
    override val entries: StateFlow<Map<String, Any?>> = state

    override suspend fun set(key: String, value: Any) = state.update { it + (key to value) }

    override suspend fun remove(key: String) = state.update { it - key }

    val actions = listOf(
        StorageAction("Navigate") {
            set("screen", listOf("home", "cart", "profile", "settings", "search").random())
        },
        StorageAction("Add item") {
            set("item_${Random.nextInt(1000)}", Random.nextInt(1, 10))
        },
        StorageAction("Null value") {
            state.update { it + ("pending_order" to null) }
        },
    )
}
