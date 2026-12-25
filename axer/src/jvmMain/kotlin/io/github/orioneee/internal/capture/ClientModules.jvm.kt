package io.github.orioneee.internal.capture

import io.github.orioneee.internal.domain.requests.data.RequestOrigin

internal actual object ClientModules {
    actual fun describe(site: String): RequestOrigin {
        val module = site.substringBefore('\t')
        return RequestOrigin(
            module = module,
            isApp = module == System.getProperty("axer.app.module"),
            site = site.substringAfter('\t'),
        )
    }
}
