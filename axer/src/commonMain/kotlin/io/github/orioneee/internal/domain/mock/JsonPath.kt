package io.github.orioneee.internal.domain.mock

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/**
 * A place in a JSON document: `user.name`, `items[0].price`, `items[*].price`, `["a key"].b`.
 * A leading `$` is accepted.
 */
class JsonPath(path: String) {
    private sealed interface Step {
        data class Key(val name: String) : Step
        data class Index(val index: Int) : Step
        data object All : Step
    }

    private val steps: List<Step> = parse(path.trim())

    /** [root] with [value] at this path, or null when there is no such place. Missing keys are added. */
    fun set(root: JsonElement, value: JsonElement): JsonElement? = edit(root, 0) { value }

    /** [root] without the value at this path, or null when there is none. */
    fun remove(root: JsonElement): JsonElement? {
        if (steps.isEmpty()) throw MockException("Path is empty")
        return edit(root, 0) { null }
    }

    /** Null means nothing matched. [change] returns null to remove the value. */
    private fun edit(element: JsonElement, depth: Int, change: () -> JsonElement?): JsonElement? {
        if (depth == steps.size) return change()
        val isLast = depth == steps.lastIndex
        return when (val step = steps[depth]) {
            is Step.Key -> {
                val fields = element as? JsonObject ?: return null
                if (isLast) {
                    val value = change()
                    when {
                        value != null -> JsonObject(fields + (step.name to value))
                        step.name in fields -> JsonObject(fields - step.name)
                        else -> null
                    }
                } else {
                    // A missing (or null) object is created only if the rest of the path can live in it.
                    val child = fields[step.name].takeUnless { it is JsonNull } ?: JsonObject(emptyMap())
                    edit(child, depth + 1, change)?.let { JsonObject(fields + (step.name to it)) }
                }
            }

            is Step.Index -> {
                val items = element as? JsonArray ?: return null
                if (step.index !in items.indices) return null
                if (isLast) {
                    val value = change()
                    JsonArray(items.flatMapIndexed { i, item -> if (i == step.index) listOfNotNull(value) else listOf(item) })
                } else {
                    val edited = edit(items[step.index], depth + 1, change) ?: return null
                    JsonArray(items.mapIndexed { i, item -> if (i == step.index) edited else item })
                }
            }

            Step.All -> {
                val items = element as? JsonArray ?: return null
                if (isLast) {
                    if (items.isEmpty()) return null
                    return JsonArray(items.mapNotNull { change() })
                }
                val edited = items.map { edit(it, depth + 1, change) }
                if (edited.all { it == null }) return null
                JsonArray(items.mapIndexed { i, item -> edited[i] ?: item })
            }
        }
    }

    private companion object {
        fun parse(path: String): List<Step> = buildList {
            fun fail(reason: String): Nothing = throw MockException("Path \"$path\": $reason")
            var i = if (path.startsWith("$")) 1 else 0
            while (i < path.length) {
                if (path[i] == '[') {
                    val quote = path.getOrNull(i + 1)?.takeIf { it == '"' || it == '\'' }
                    val end = if (quote != null) path.indexOf("$quote]", i + 2) else path.indexOf(']', i)
                    if (end < 0) fail("a bracket is not closed")
                    val inside = path.substring(if (quote != null) i + 2 else i + 1, end)
                    add(
                        when {
                            quote != null -> Step.Key(inside)
                            inside == "*" -> Step.All
                            else -> Step.Index(inside.toIntOrNull()?.takeIf { it >= 0 } ?: fail("[$inside] is not an index"))
                        }
                    )
                    i = end + if (quote != null) 2 else 1
                } else {
                    if (path[i] == '.') i++ else if (isNotEmpty() || path.startsWith("$")) fail("expected . or [ at ${i + 1}")
                    val end = path.indexOfAny(charArrayOf('.', '['), i).let { if (it < 0) path.length else it }
                    if (end == i) fail("a key is missing")
                    add(Step.Key(path.substring(i, end)))
                    i = end
                }
            }
        }
    }
}
