package io.github.orioneee.internal.domain.mock

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Everything that makes Axer change the app's traffic. Kept on the device between launches. */
@Serializable
data class MockConfig(
    val settings: MockSettings = MockSettings(),
    /** Newest first; the first enabled rule that matches a request applies. */
    val rules: List<MockRule> = emptyList(),
) {
    val enabledRules: List<MockRule> get() = rules.filter { it.isEnabled }

    /** Whether any request can be affected at all. */
    val isActive: Boolean
        get() = settings.isEnabled && (settings.delay != null || rules.any { it.isEnabled })
}

@Serializable
data class MockSettings(
    /** Turns everything off at once, without losing the rules. */
    val isEnabled: Boolean = true,
    /** Added to every request, unless its rule has a delay of its own. */
    val delay: MockDelay? = null,
) {
    /** Asking for a delay also turns mocking back on: one that silently does nothing looks broken. */
    fun withDelay(delay: MockDelay?) = copy(isEnabled = isEnabled || delay != null, delay = delay)
}

/** A fixed delay when both ends are equal, otherwise a random one for every request. */
@Serializable
data class MockDelay(val minMs: Long, val maxMs: Long = minMs) {
    override fun toString(): String = if (minMs == maxMs) "$minMs ms" else "$minMs–$maxMs ms"
}

@Serializable
data class MockRule(
    val id: String,
    val name: String = "",
    val isEnabled: Boolean = true,
    /** Null for any method. */
    val method: String? = null,
    /** See [UrlPattern]. */
    val url: String = "",
    /** Text the request body must contain: GraphQL sends everything to one URL. */
    val bodyContains: String = "",
    val delay: MockDelay? = null,
    val action: MockAction = MockAction.Edit(),
) {
    val title: String get() = name.ifBlank { listOfNotNull(method, url.ifBlank { "*" }).joinToString(" ") }

    /** Null for a request body that can't be read (a stream): it never contains [bodyContains]. */
    fun matches(method: String, host: String, path: String, body: () -> String?): Boolean =
        (this.method == null || this.method.equals(method, ignoreCase = true)) &&
            UrlPattern(url).matches(host, path) &&
            (bodyContains.isEmpty() || body()?.contains(bodyContains) == true)
}

@Serializable
sealed interface MockAction {
    /** Answers without calling the server. */
    @Serializable
    @SerialName("respond")
    data class Respond(
        val status: Int = 200,
        val headers: List<MockHeader> = emptyList(),
        val body: String = "",
    ) : MockAction

    /** Calls the server and changes what it answered. With nothing to change, the rule only delays. */
    @Serializable
    @SerialName("edit")
    data class Edit(
        val status: Int? = null,
        /** Replace headers of the same name; an empty value removes the header. */
        val headers: List<MockHeader> = emptyList(),
        val body: List<BodyEdit> = emptyList(),
    ) : MockAction {
        val isEmpty: Boolean get() = status == null && headers.isEmpty() && body.isEmpty()
    }

    @Serializable
    @SerialName("fail")
    data class Fail(val error: MockError = MockError.TIMEOUT) : MockAction

    /** Calls another address instead; see [UrlPattern.redirect]. */
    @Serializable
    @SerialName("redirect")
    data class Redirect(val url: String) : MockAction
}

@Serializable
data class MockHeader(val name: String, val value: String)

@Serializable
enum class MockError { TIMEOUT, NO_INTERNET }

/** One change of a response body; changes run in order, each on the result of the one before. */
@Serializable
sealed interface BodyEdit {
    /** Sets the value at [path] (see [JsonPath]); [value] is JSON, or plain text for a string. */
    @Serializable
    @SerialName("json_set")
    data class JsonSet(val path: String, val value: String) : BodyEdit

    @Serializable
    @SerialName("json_remove")
    data class JsonRemove(val path: String) : BodyEdit

    /** [replacement] can refer to groups as `$1`. */
    @Serializable
    @SerialName("regex")
    data class Regex(val pattern: String, val replacement: String) : BodyEdit
}

/** What Axer did to a recorded request. */
@Serializable
data class MockMark(
    /** Title of the rule, or null for the delay of all requests. */
    val rule: String?,
    val ruleId: String?,
    val effect: MockEffect,
    val delayMs: Long,
    /** Why the response was left as the server sent it. */
    val problem: String? = null,
    /** Where the request went instead. */
    val target: String? = null,
)

@Serializable
enum class MockEffect { DELAYED, EDITED, REPLACED, FAILED, REDIRECTED }

/** For readers outside the UI: HAR files and AI agents. */
fun MockMark.describe(): String = buildList {
    if (problem != null) {
        add("Mock not applied: $problem")
    } else when (effect) {
        MockEffect.DELAYED -> Unit
        MockEffect.EDITED -> add("Edited by Axer")
        MockEffect.REPLACED -> add("Mocked by Axer, server not called")
        MockEffect.FAILED -> add("Failed by Axer, server not called")
        MockEffect.REDIRECTED -> add("Redirected by Axer to $target")
    }
    if (delayMs > 0) add("delayed by $delayMs ms")
    if (rule != null) add("rule \"$rule\" ($ruleId)")
}.joinToString(", ")
