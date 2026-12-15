package io.github.orioneee

import android.content.Context
import io.github.orioneee.internal.AxerAppContext
import io.github.orioneee.internal.koin.IsolatedContext


@Deprecated("No need to call this function anymore, Axer is initialized automatically")
fun Axer.initialize(applicationContext: Context) {
    AxerAppContext.init(applicationContext)
    IsolatedContext.koinApp
}
