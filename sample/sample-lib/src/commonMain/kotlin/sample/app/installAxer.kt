package sample.app

import io.github.orioneee.AxerBundledSQLiteDriver

fun installStorageRecording() {
    SampleSetup.databaseDriver = { AxerBundledSQLiteDriver.getInstance() }
    SampleSetup.registerStores = ::registerSampleStores
}
