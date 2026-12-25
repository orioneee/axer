package sample.app

import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.github.orioneee.Axer
import io.github.orioneee.registerDataStore
import kotlinx.coroutines.CoroutineScope

object SampleSetup {
    var databaseDriver: () -> SQLiteDriver = { BundledSQLiteDriver() }
    var startServers: (CoroutineScope) -> Unit = {}
    var registerStores: () -> Unit = {}
}

fun registerSampleStores() {
    Axer.registerDataStore("Sample settings", SampleDataStore.store)
    registerPlatformStores()
}
