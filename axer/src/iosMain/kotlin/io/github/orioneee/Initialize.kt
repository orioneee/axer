package io.github.orioneee

import io.github.orioneee.internal.koin.IsolatedContext


@Deprecated("No longer needed initialization on ios")
fun Axer.initialize() {
    IsolatedContext.koinApp
}
