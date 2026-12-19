package io.github.orioneee.internal.mock

import io.github.orioneee.internal.room.databaseDirectory
import io.ktor.client.engine.darwin.DarwinHttpRequestException
import platform.Foundation.NSError
import platform.Foundation.NSLocalizedDescriptionKey
import platform.Foundation.NSURLErrorDomain
import platform.Foundation.NSURLErrorNotConnectedToInternet

internal actual fun mockDirectory(): String = databaseDirectory()

internal actual fun noInternetException(host: String): Exception = DarwinHttpRequestException(
    NSError.errorWithDomain(
        NSURLErrorDomain,
        NSURLErrorNotConnectedToInternet,
        mapOf<Any?, Any?>(NSLocalizedDescriptionKey to "The Internet connection appears to be offline."),
    )
)
