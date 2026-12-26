package io.github.orioneee.internal.domain.mock

import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSMakeRange
import platform.Foundation.NSMatchingInternalError
import platform.Foundation.NSMatchingReportCompletion
import platform.Foundation.NSRegularExpression
import platform.Foundation.enumerateMatchesInString
import platform.Foundation.stringByReplacingMatchesInString

@OptIn(ExperimentalForeignApi::class)
internal actual fun Regex.replaceIn(body: String, replacement: String): String? {
    val regex = checkNotNull(NSRegularExpression.regularExpressionWithPattern(pattern, options = 0u, error = null))
    val range = NSMakeRange(0u, body.length.toULong())
    var isFound = false
    var isTooComplex = false
    regex.enumerateMatchesInString(body, NSMatchingReportCompletion, range) { match, flags, _ ->
        if (match != null) isFound = true
        if (flags and NSMatchingInternalError != 0uL) isTooComplex = true
    }
    if (isTooComplex) throw Error()
    return if (isFound) regex.stringByReplacingMatchesInString(body, 0u, range, replacement) else null
}
