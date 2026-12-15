package io.github.orioneee

import kotlinx.coroutines.CoroutineScope
import kotlin.Boolean

/**
 * @suppress
 */
const val AXER_SERVER_PORT = 53214

fun Axer.runServerIfNotRunning(
    scope: CoroutineScope,
    port: Int = AXER_SERVER_PORT,
    readOnly: Boolean = false,
    sendInfoMessages: Boolean = true
) {

}

fun Axer.stopServerIfRunning(
    sendInfoMessages: Boolean = true
) {

}

