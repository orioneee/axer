package io.github.orioneee.internal.presentation.screens.requests.mock

import io.github.orioneee.internal.domain.mock.BodyEdit
import io.github.orioneee.internal.domain.mock.INVALID_DELAY
import io.github.orioneee.internal.domain.mock.INVALID_STATUS
import io.github.orioneee.internal.domain.mock.MockAction
import io.github.orioneee.internal.domain.mock.MockDelay
import io.github.orioneee.internal.domain.mock.MockError
import io.github.orioneee.internal.domain.mock.MockException
import io.github.orioneee.internal.domain.mock.MockHeader
import io.github.orioneee.internal.domain.mock.MockRule
import io.github.orioneee.internal.domain.mock.problem
import io.github.orioneee.internal.domain.requests.data.TransactionFull
import io.github.orioneee.internal.domain.requests.formatters.BODY_TOO_LARGE_PREFIX
import io.github.orioneee.internal.domain.requests.formatters.BodyType
import io.github.orioneee.internal.presentation.components.json.prettyJson
import kotlin.random.Random

internal enum class MockKind { RESPOND, EDIT, REDIRECT, FAIL }

internal enum class EditKind { JSON_SET, JSON_REMOVE, REGEX }

/** [target] is the path or the pattern, [value] what goes there. */
internal data class BodyEditDraft(val kind: EditKind = EditKind.JSON_SET, val target: String = "", val value: String = "")

/** A rule as it is being typed. Switching between kinds keeps what was typed for the others. */
internal data class MockRuleDraft(
    val id: String = Random.nextLong().toULong().toString(16),
    val isNew: Boolean = true,
    val isEnabled: Boolean = true,
    val name: String = "",
    val method: String? = null,
    val url: String = "",
    val bodyContains: String = "",
    val minDelay: String = "",
    val maxDelay: String = "",
    val kind: MockKind = MockKind.RESPOND,
    val status: String = "200",
    val headers: String = "Content-Type: application/json",
    val body: String = "",
    val newStatus: String = "",
    val newHeaders: String = "",
    val edits: List<BodyEditDraft> = listOf(BodyEditDraft()),
    val error: MockError = MockError.TIMEOUT,
    val target: String = "",
) {
    /** Throws [MockException] for what can't be saved. */
    fun toRule(): MockRule {
        val rule = MockRule(
            id = id,
            name = name.trim(),
            isEnabled = isEnabled,
            method = method,
            url = url.trim(),
            bodyContains = bodyContains,
            delay = parseDelay(minDelay, maxDelay),
            action = when (kind) {
                MockKind.RESPOND -> MockAction.Respond(parseStatus(status) ?: throw MockException(INVALID_STATUS), parseHeaders(headers), body)
                MockKind.EDIT -> MockAction.Edit(
                    status = parseStatus(newStatus),
                    headers = parseHeaders(newHeaders),
                    // A row nobody filled in is not an edit.
                    body = edits.filter { it.target.isNotBlank() || it.value.isNotEmpty() }.map {
                        when (it.kind) {
                            EditKind.JSON_SET -> BodyEdit.JsonSet(it.target.trim(), it.value)
                            EditKind.JSON_REMOVE -> BodyEdit.JsonRemove(it.target.trim())
                            EditKind.REGEX -> BodyEdit.Regex(it.target, it.value)
                        }
                    },
                )
                MockKind.REDIRECT -> MockAction.Redirect(target.trim())
                MockKind.FAIL -> MockAction.Fail(error)
            },
        )
        rule.problem()?.let { throw MockException(it) }
        return rule
    }

    companion object {
        fun of(rule: MockRule): MockRuleDraft {
            val draft = MockRuleDraft(
                id = rule.id,
                isNew = false,
                isEnabled = rule.isEnabled,
                name = rule.name,
                method = rule.method,
                url = rule.url,
                bodyContains = rule.bodyContains,
                minDelay = rule.delay?.minMs?.toString().orEmpty(),
                maxDelay = rule.delay?.takeIf { it.maxMs != it.minMs }?.maxMs?.toString().orEmpty(),
            )
            return when (val action = rule.action) {
                is MockAction.Respond -> draft.copy(
                    kind = MockKind.RESPOND,
                    status = action.status.toString(),
                    headers = action.headers.asText(),
                    body = action.body,
                )
                is MockAction.Edit -> draft.copy(
                    kind = MockKind.EDIT,
                    newStatus = action.status?.toString().orEmpty(),
                    newHeaders = action.headers.asText(),
                    edits = action.body.map {
                        when (it) {
                            is BodyEdit.JsonSet -> BodyEditDraft(EditKind.JSON_SET, it.path, it.value)
                            is BodyEdit.JsonRemove -> BodyEditDraft(EditKind.JSON_REMOVE, it.path)
                            is BodyEdit.Regex -> BodyEditDraft(EditKind.REGEX, it.pattern, it.replacement)
                        }
                    }.ifEmpty { listOf(BodyEditDraft()) },
                )
                is MockAction.Redirect -> draft.copy(kind = MockKind.REDIRECT, target = action.url)
                is MockAction.Fail -> draft.copy(kind = MockKind.FAIL, error = action.error)
            }
        }

        /** A rule for requests like this one, answering as the server did. */
        fun of(request: TransactionFull): MockRuleDraft {
            val draft = MockRuleDraft(method = request.method, url = request.host + request.path.substringBefore('?'))
            val status = request.responseStatus ?: return draft
            val body = request.responseText()
            val contentType = request.responseHeaders.entries.firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }?.value
            return draft.copy(
                // An image or a body that was not kept can't be answered from here, only edited on its way.
                kind = if (body == null) MockKind.EDIT else MockKind.RESPOND,
                status = status.toString(),
                headers = contentType?.let { "Content-Type: $it" }.orEmpty(),
                body = body?.let(::prettyJson).orEmpty(),
            )
        }
    }
}

/** Null when Axer has no text of the body: an image, or one over the size limit. */
internal fun TransactionFull.responseText(): String? {
    if (responseDefaultType == BodyType.IMAGE) return null
    val text = try {
        responseBody?.decodeToString(throwOnInvalidSequence = true).orEmpty()
    } catch (_: Exception) {
        return null
    }
    return text.takeUnless { it.startsWith(BODY_TOO_LARGE_PREFIX) }
}

/** Null when both are blank; a blank [max] means a fixed delay. */
internal fun parseDelay(min: String, max: String): MockDelay? {
    if (min.isBlank() && max.isBlank()) return null
    fun parse(text: String) = text.trim().toLongOrNull() ?: throw MockException(INVALID_DELAY)
    val from = if (min.isBlank()) 0 else parse(min)
    val delay = MockDelay(from, if (max.isBlank()) from else parse(max))
    if (delay.minMs !in 0..delay.maxMs) throw MockException(INVALID_DELAY)
    return delay
}

private fun parseStatus(text: String): Int? =
    if (text.isBlank()) null else text.trim().toIntOrNull() ?: throw MockException(INVALID_STATUS)

private fun parseHeaders(text: String): List<MockHeader> = text.lines().filter { it.isNotBlank() }.map { line ->
    if (':' !in line) throw MockException("Invalid header \"$line\"")
    MockHeader(line.substringBefore(':').trim(), line.substringAfter(':').trim())
}

private fun List<MockHeader>.asText() = joinToString("\n") { "${it.name}: ${it.value}" }
