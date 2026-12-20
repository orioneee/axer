package io.github.orioneee.internal.ingest

import io.github.orioneee.internal.domain.mock.BODY_TOO_LARGE
import io.github.orioneee.internal.domain.mock.MAX_EDITED_BODY
import io.github.orioneee.internal.domain.mock.MockAction
import io.github.orioneee.internal.domain.mock.MockError
import io.github.orioneee.internal.domain.mock.MockException
import io.github.orioneee.internal.domain.mock.MockHeader
import io.github.orioneee.internal.domain.mock.editBody
import io.github.orioneee.internal.domain.mock.headerChanges
import io.github.orioneee.internal.domain.mock.isEditableContentType
import io.github.orioneee.internal.domain.mock.notEditable
import io.github.orioneee.internal.domain.mock.withoutBodyHeaders
import io.github.orioneee.internal.mock.MockPlan
import io.ktor.http.HttpStatusCode

/** What the mock rules want done with one request, for an adapter that carries it out itself. */
class IngestedMock internal constructor(internal val plan: MockPlan) {
    private val edit = plan.action as? MockAction.Edit
    private val error = (plan.action as? MockAction.Fail)?.error

    /** How long to wait first. */
    val delayMillis: Long get() = plan.delayMs

    val isTimeout: Boolean get() = error == MockError.TIMEOUT
    val isNoInternet: Boolean get() = error == MockError.NO_INTERNET

    /** The URL to call instead of the request's own. */
    val target: String? get() = plan.target

    /** The answer, when the server is not to be called. */
    val answer: IngestedAnswer? = (plan.action as? MockAction.Respond)?.let { respond ->
        val headers = respond.headers.withoutBodyHeaders().filter { it.value.isNotEmpty() }
        IngestedAnswer(respond.status, headers.toPairs(), respond.body.encodeToByteArray(), null)
    }

    /** The server's answer goes through [edit]. */
    val editsResponse: Boolean get() = edit != null

    /** Larger bodies can't be edited. */
    val maxBodySize: Long get() = MAX_EDITED_BODY.toLong()

    /** Whether [edit] needs the complete body; [size] is the expected one, negative when unknown. */
    fun needsBody(contentType: String?, size: Long): Boolean =
        edit != null && edit.body.isNotEmpty() && isEditableContentType(contentType) && size <= MAX_EDITED_BODY

    /** Changes to the server's answer. Pass no [body] when [needsBody] says so, or it got too large. */
    fun edit(contentType: String?, body: ByteArray?): IngestedAnswer {
        val edit = edit ?: return IngestedAnswer(null, emptyList(), null, null)
        return try {
            val edited = if (edit.body.isEmpty()) null else {
                if (!isEditableContentType(contentType)) throw notEditable(contentType)
                edit.editBody(body ?: throw MockException(BODY_TOO_LARGE), contentType)
            }
            IngestedAnswer(edit.status, edit.headerChanges(edited != null).toPairs(), edited, null)
        } catch (e: MockException) {
            IngestedAnswer(null, emptyList(), null, e.message)
        }
    }

    private fun List<MockHeader>.toPairs() = map { listOf(it.name, it.value) }
}

/** A response a mock rule makes, or its changes to the server's: what is null stays as the server sent it. */
class IngestedAnswer internal constructor(
    val status: Int?,
    /** Pairs of a name and a value. They replace headers of that name; an empty value removes them. */
    val headers: List<List<String>>,
    val body: ByteArray?,
    /** Why nothing was changed. */
    val problem: String?,
) {
    val reason: String? get() = status?.let { HttpStatusCode.fromValue(it).description }
}
