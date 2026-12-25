package io.github.orioneee.internal.capture

import io.github.orioneee.internal.presentation.components.applicationScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

internal actual fun afterAppStart(block: () -> Unit) {
    applicationScope.launch {
        delay(1.seconds)
        block()
    }
}
