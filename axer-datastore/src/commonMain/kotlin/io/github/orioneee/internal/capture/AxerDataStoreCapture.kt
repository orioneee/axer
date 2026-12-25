package io.github.orioneee.internal.capture

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import io.github.orioneee.Axer
import io.github.orioneee.AxerKeyValueStore
import io.github.orioneee.internal.ingest.AxerIngest
import io.github.orioneee.preferencesStore
import io.github.orioneee.registerKeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlin.jvm.JvmStatic

object AxerDataStoreCapture {
    private val stores = MutableStateFlow<Map<DataStore<Preferences>, AxerKeyValueStore?>>(emptyMap())

    @JvmStatic
    fun wrap(produceFile: () -> Any): () -> Any = NamingProducer(produceFile)

    @JvmStatic
    fun attach(store: DataStore<Preferences>, produceFile: () -> Any): DataStore<Preferences> {
        (produceFile as? NamingProducer)?.store = store
        return store
    }

    internal fun onManual(store: DataStore<Preferences>) {
        stores.getAndUpdate { it + (store to null) }[store]?.let(AxerIngest::removeStore)
    }

    internal fun onFile(store: DataStore<Preferences>, path: String) {
        val name = path.substringAfterLast('/').substringAfterLast('\\').removeSuffix(".preferences_pb")
        val shown = preferencesStore(name, store)
        val previous = stores.getAndUpdate { if (store in it) it else it + (store to shown) }
        if (store !in previous) Axer.registerKeyValueStore(shown)
    }
}

private class NamingProducer(private val produceFile: () -> Any) : () -> Any {
    var store: DataStore<Preferences>? = null

    override fun invoke(): Any {
        val file = produceFile()
        try {
            store?.let { AxerDataStoreCapture.onFile(it, file.toString()) }
        } catch (e: Throwable) {
            println("Axer: failed to attach to a DataStore: $e")
        }
        return file
    }
}
