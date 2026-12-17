package io.github.orioneee.internal.koin

import io.github.orioneee.internal.room.AxerDatabase
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual val storageModule: Module = module {
    single {
        val database: AxerDatabase = get()
        database.getRequestDao()
    }
    single {
        val database: AxerDatabase = get()
        database.getAxerExceptionDao()
    }
    single {
        val database: AxerDatabase = get()
        database.getLogsDao()
    }
    single {
        val database: AxerDatabase = get()
        database.getWebSocketDao()
    }
}
