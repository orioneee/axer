package io.github.orioneee.internal.remote.server

import io.github.orioneee.internal.utils.Sha256
import io.ktor.websocket.Frame
import kotlinx.serialization.json.Json

@PublishedApi
internal val updatesHashJson = Json { encodeDefaults = true }

/**
 * SHA-256 (lowercase hex) of the list's JSON, sorted by id. The device sends it with each
 * update and the client compares it with its own state, so both sides must compute it the
 * same way: keep this the only implementation.
 */
inline fun <reified T> List<T>.toSha256Hash(
    crossinline getID: (T) -> Long = { it.hashCode().toLong() }
): String {
    val json = updatesHashJson.encodeToString(this.sortedBy { getID(it) })
    return Sha256.hex(json.encodeToByteArray())
}

val Frame.Companion.requestReplaceAll: String
    get() = "replaceAll"
