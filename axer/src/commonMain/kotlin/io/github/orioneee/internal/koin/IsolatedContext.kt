package io.github.orioneee.internal.koin

import org.koin.core.Koin
import org.koin.core.KoinApplication
import org.koin.dsl.koinApplication

/**
 * Axer's private Koin container.
 *
 * Created lazily on first use, so any public Axer API can be touched at any
 * time (e.g. from a host app's own `androidx.startup.Initializer`) without
 * depending on initializer order. `lazy` is synchronized, so concurrent first
 * access from several threads creates a single instance, and a failed attempt
 * is retried on the next access instead of poisoning the class.
 */
internal object IsolatedContext {
    val koinApp: KoinApplication by lazy {
        koinApplication {
            configurePlatform()
            modules(Modules.getModules())
        }
    }

    val koin: Koin
        get() = koinApp.koin
}

/** Platform-specific setup of the Koin application (e.g. Android context). */
internal expect fun KoinApplication.configurePlatform()
