package io.github.orioneee.internal.capture

import io.github.orioneee.internal.AxerAppContext
import io.github.orioneee.internal.domain.requests.data.RequestOrigin

internal actual object ClientModules {
    private const val ASSET = "axer_clients.txt"

    private val modules: Map<String, String> by lazy {
        runCatching {
            AxerAppContext.get().assets.open(ASSET).bufferedReader().useLines { lines ->
                lines.associate { it.substringBefore('\t') to it.substringAfter('\t') }
            }
        }.getOrDefault(emptyMap())
    }

    actual fun describe(site: String): RequestOrigin {
        val name = site.substringBefore('\t')
        val library = modules[name]
        return RequestOrigin(
            module = library ?: modules["*"],
            isApp = library == null,
            site = site.substringAfter('\t'),
        )
    }
}
