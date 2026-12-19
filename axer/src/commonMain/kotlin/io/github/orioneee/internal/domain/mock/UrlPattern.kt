package io.github.orioneee.internal.domain.mock

/**
 * `host/path?query`, where `*` stands for any text.
 *
 * - An empty pattern matches everything; one that starts with `/` matches any host.
 * - A scheme (`https://`) is accepted and ignored.
 * - Without `?` the query doesn't matter. With it, the request must have the listed parameters,
 *   in any order and among others.
 */
class UrlPattern(pattern: String) {
    private val text = pattern.trim().substringAfter("://")
    private val address = text.substringBefore('?')
    private val query = text.substringAfter('?', "").split('&').filter { it.isNotEmpty() }

    fun matches(host: String, path: String): Boolean {
        if (text.isEmpty()) return true
        val requestPath = path.substringBefore('?').ifEmpty { "/" }
        val isAddressMatching = when {
            address.isEmpty() -> true
            address.startsWith("/") -> glob(address, requestPath)
            // A host alone stands for all of its requests.
            '/' !in address -> glob(address, host, ignoreCase = true) || glob(address, host + requestPath)
            else -> glob(address.substringBefore('/').lowercase() + "/" + address.substringAfter('/'), host.lowercase() + requestPath)
        }
        if (!isAddressMatching) return false
        if (query.isEmpty()) return true
        val parameters = path.substringAfter('?', "").split('&')
        return query.all { expected -> parameters.any { glob(expected, it) } }
    }

    private companion object {
        /** Linear in practice and safe for any pattern, unlike a regex built from user input. */
        fun glob(pattern: String, text: String, ignoreCase: Boolean = false): Boolean {
            var p = 0
            var t = 0
            var star = -1
            var resume = 0
            while (t < text.length) {
                when {
                    p < pattern.length && pattern[p] == '*' -> {
                        star = p++
                        resume = t
                    }
                    p < pattern.length && pattern[p].equals(text[t], ignoreCase) -> {
                        p++
                        t++
                    }
                    star >= 0 -> {
                        p = star + 1
                        t = ++resume
                    }
                    else -> return false
                }
            }
            while (p < pattern.length && pattern[p] == '*') p++
            return p == pattern.length
        }
    }
}
