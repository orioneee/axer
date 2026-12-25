package io.github.orioneee.internal.capture

import io.github.orioneee.internal.domain.requests.data.RequestOrigin
import io.ktor.util.AttributeKey

internal class ClientOrigin(resolve: () -> RequestOrigin) {
    val value: RequestOrigin by lazy(resolve)
}

internal val ClientOriginKey = AttributeKey<ClientOrigin>("AxerClientOrigin")
