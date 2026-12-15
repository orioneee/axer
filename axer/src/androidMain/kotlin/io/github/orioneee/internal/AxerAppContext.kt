package io.github.orioneee.internal

import android.annotation.SuppressLint
import android.content.Context

/**
 * Holds the application [Context] for Axer independently of Koin and of
 * `androidx.startup` initializer order.
 *
 * It is filled as early as possible by [AxerContextProvider] (a ContentProvider
 * with a high `initOrder`, so it is created before `androidx.startup`'s
 * `InitializationProvider`), and also by `KoinInitializer` and the deprecated
 * `Axer.initialize(context)`. As a last resort (e.g. a secondary process, or the
 * provider removed from the merged manifest) it asks the framework for the
 * current [android.app.Application].
 */
internal object AxerAppContext {
    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext ?: context
        }
    }

    fun get(): Context {
        appContext?.let { return it }
        currentApplicationOrNull()?.let {
            init(it)
            return it
        }
        throw IllegalStateException(
            "Axer could not obtain the application Context. Make sure " +
                "io.github.orioneee.internal.AxerContextProvider is not removed from the " +
                "merged AndroidManifest, or call Axer from code that runs after " +
                "Application.attachBaseContext()."
        )
    }

    @SuppressLint("PrivateApi", "DiscouragedPrivateApi")
    private fun currentApplicationOrNull(): Context? = try {
        Class.forName("android.app.ActivityThread")
            .getMethod("currentApplication")
            .invoke(null) as? Context
    } catch (_: Throwable) {
        null
    }
}
