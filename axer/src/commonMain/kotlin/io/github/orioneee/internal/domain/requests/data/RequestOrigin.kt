package io.github.orioneee.internal.domain.requests.data

import kotlinx.serialization.Serializable

@Serializable
data class RequestOrigin(
    val module: String?,
    val isApp: Boolean,
    val site: String,
) {
    override fun toString(): String = listOfNotNull(module, site).joinToString(" · ")
}
