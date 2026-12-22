package io.github.orioneee.internal.utils

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal actual suspend fun pauseForUi() = currentCoroutineContext().ensureActive()

internal actual suspend fun ByteArray.decodeText(): String = decodeToString()
