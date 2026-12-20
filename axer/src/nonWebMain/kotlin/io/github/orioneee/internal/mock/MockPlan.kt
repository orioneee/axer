package io.github.orioneee.internal.mock

import io.github.orioneee.internal.domain.mock.MockAction
import io.github.orioneee.internal.domain.mock.MockEffect
import io.github.orioneee.internal.domain.mock.MockMark
import io.github.orioneee.internal.domain.mock.MockRule
import io.github.orioneee.internal.domain.mock.UrlPattern
import io.github.orioneee.internal.extentions.hostAndPort
import io.github.orioneee.internal.storage.AxerSettings
import io.ktor.http.Url
import kotlin.random.Random

/** What to do with one request: wait [delayMs], then follow [action] (null: only the wait). */
class MockPlan internal constructor(rule: MockRule?, val delayMs: Long, scheme: String, host: String, path: String) {
    val action: MockAction? = rule?.action?.takeUnless { it is MockAction.Edit && it.isEmpty }

    /** The address to call instead of the request's own. */
    val target: String? = (action as? MockAction.Redirect)?.let { UrlPattern(rule?.url.orEmpty()).redirect(it.url, scheme, host, path) }

    val mark = MockMark(
        rule = rule?.title,
        ruleId = rule?.id,
        effect = when (action) {
            null -> MockEffect.DELAYED
            is MockAction.Edit -> MockEffect.EDITED
            is MockAction.Respond -> MockEffect.REPLACED
            is MockAction.Fail -> MockEffect.FAILED
            is MockAction.Redirect -> MockEffect.REDIRECTED
        },
        delayMs = delayMs,
        target = target,
    )
}

/**
 * Decides which requests are changed. Off together with the request monitor: without its tab
 * nobody could see that a rule is at work.
 */
object Mocks {
    private val isOn: Boolean
        get() = AxerSettings.enableRequestMonitor.get() && MockStore.config.value.isActive

    /** Whether a request to this address may have a plan; [plan] also looks at the body. Never throws. */
    fun mayApply(method: String, url: Url): Boolean = guarded {
        isOn && MockStore.config.value.let { config ->
            config.settings.delay != null ||
                config.enabledRules.any { it.copy(bodyContains = "").matches(method, url.hostAndPort(), url.encodedPathAndQuery) { null } }
        }
    } ?: false

    /**
     * Null when the request is to be left alone. [host] has its port unless it is the default one,
     * [path] its query. Never throws.
     */
    fun plan(method: String, scheme: String, host: String, path: String, body: () -> ByteArray?): MockPlan? = guarded {
        if (!isOn) return@guarded null
        val config = MockStore.config.value
        val text by lazy { body()?.decodeToString() }
        val rule = config.enabledRules.firstOrNull { rule -> rule.matches(method, host, path) { text } }
        // A rule's own delay wins, so a rule with 0 ms spares its requests from the common one.
        val delay = rule?.delay ?: config.settings.delay
        val plan = MockPlan(rule, delay?.let { Random.nextLong(it.minMs, it.maxMs + 1) } ?: 0, scheme, host, path)
        plan.takeUnless { it.action == null && it.delayMs == 0L }
    }

    fun plan(method: String, url: Url, body: () -> ByteArray?): MockPlan? =
        plan(method, url.protocol.name, url.hostAndPort(), url.encodedPathAndQuery, body)

    private inline fun <T> guarded(block: () -> T): T? = try {
        block()
    } catch (e: Throwable) {
        println("Axer: failed to look up mock rules: $e")
        null
    }
}

/** What a client throws when the device is offline. */
internal expect fun noInternetException(host: String): Exception
