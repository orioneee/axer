package io.github.orioneee.internal.domain.requests.formatters

/** How the note starts that is recorded in place of a body over the size limit. */
internal const val BODY_TOO_LARGE_PREFIX = "Body is too large, current max size is "

internal const val BODY_SKIPPED = "Body is not stored: too many large bodies at once"

internal val String.isBodyPlaceholder: Boolean
    get() = startsWith(BODY_TOO_LARGE_PREFIX) || this == BODY_SKIPPED
