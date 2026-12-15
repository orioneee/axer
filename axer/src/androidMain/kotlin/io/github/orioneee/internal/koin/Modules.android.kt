package io.github.orioneee.internal.koin

import io.github.orioneee.internal.AxerAppContext
import io.github.orioneee.internal.room.AxerDatabase
import io.github.orioneee.internal.room.getDatabaseBuilder
import io.github.orioneee.internal.room.getAxerDatabase
import org.koin.android.ext.koin.androidContext
import org.koin.core.KoinApplication
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual fun KoinApplication.configurePlatform() {
    androidContext(AxerAppContext.get())
}

actual fun getPlatformModules(): Module {
    return module {
        single<AxerDatabase> {
            val builder = getDatabaseBuilder(get())
            getAxerDatabase(builder)
        }
    }
}