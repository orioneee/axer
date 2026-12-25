package io.github.orioneee.internal.capture

import io.github.orioneee.internal.domain.requests.data.RequestOrigin

internal expect object ClientModules {
    fun describe(site: String): RequestOrigin
}
