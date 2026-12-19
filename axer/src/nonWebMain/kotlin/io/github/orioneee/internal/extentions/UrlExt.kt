package io.github.orioneee.internal.extentions

import io.ktor.http.Url

/** The host as Axer records it: with the port, unless it is the scheme's own. */
internal fun Url.hostAndPort(): String = if (port != protocol.defaultPort) "$host:$port" else host
