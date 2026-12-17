package io.github.orioneee.internal.koin

import org.koin.core.KoinApplication
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual fun KoinApplication.configurePlatform() = Unit

internal actual fun getPlatformModules(): Module = module { }

internal actual val storageModule: Module = module { }
