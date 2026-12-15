package io.github.orioneee

import android.content.Context
import androidx.startup.Initializer
import io.github.orioneee.internal.koin.KoinInitializer

/**
 * Public [Initializer] entry point for Axer's `androidx.startup` setup.
 *
 * Declaring a dependency on it is **not required**: Axer captures the
 * application context before any `androidx.startup` initializer runs and
 * creates its internal state lazily, so [Axer.configure],
 * [AxerBundledSQLiteDriver], [AxerOkhttpInterceptor] etc. are safe to use from
 * any client [Initializer] regardless of order.
 *
 * It is kept public (and mirrored in `axer-no-op`) for apps that already
 * declare `override fun dependencies() = listOf(AxerInitializer::class.java)`.
 */
class AxerInitializer : Initializer<Unit> {
    override fun create(context: Context) = Unit

    override fun dependencies(): List<Class<out Initializer<*>?>?> {
        return listOf(KoinInitializer::class.java)
    }
}
