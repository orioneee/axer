package io.github.orioneee.models.release

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Only the field the update check needs: any change in the rest of GitHub's payload can't break decoding. */
@Serializable
data class GitResponse(
    @SerialName("tag_name")
    val tagName: String,
)

/** True when [latest] is a newer semantic version than [current] ("v1.2.10" > "1.2.9"). */
internal fun isNewerVersion(latest: String, current: String): Boolean {
    fun parts(version: String) = version.trim()
        .removePrefix("v").removePrefix("V")
        .substringBefore('-').substringBefore('+')
        .split('.')
        .map { it.toIntOrNull() ?: 0 }

    val a = parts(latest)
    val b = parts(current)
    for (i in 0 until maxOf(a.size, b.size)) {
        val x = a.getOrElse(i) { 0 }
        val y = b.getOrElse(i) { 0 }
        if (x != y) return x > y
    }
    return false
}
