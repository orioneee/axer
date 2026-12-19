package io.github.orioneee.internal.presentation.screens.requests.mock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.orioneee.internal.AxerDataProvider
import io.github.orioneee.internal.domain.mock.MockAction
import io.github.orioneee.internal.domain.mock.MockEffect
import io.github.orioneee.internal.domain.mock.MockException
import io.github.orioneee.internal.domain.mock.MockMark
import io.github.orioneee.internal.domain.mock.MockRule
import io.github.orioneee.internal.domain.mock.editBody
import io.github.orioneee.internal.domain.other.DataState
import io.github.orioneee.internal.domain.requests.data.TransactionFull
import io.github.orioneee.internal.presentation.components.json.prettyJson
import io.github.orioneee.internal.snackbarProcessor.SnackBarController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What a rule that edits responses would have done to a response Axer has seen. */
internal sealed interface MockPreview {
    /** No response of the server itself to try the rule on. */
    data object NoSample : MockPreview
    data class Problem(val message: String) : MockPreview
    data class Change(val lines: List<DiffLine>) : MockPreview
}

/** The editor of one rule: an existing one, a new one for [requestId], or an empty one. */
internal class MockRuleViewModel(
    private val provider: AxerDataProvider,
    ruleId: String?,
    private val requestId: Long?,
) : ViewModel() {
    private val _draft = MutableStateFlow<MockRuleDraft?>(null)
    val draft = _draft.asStateFlow()

    init {
        viewModelScope.launch {
            _draft.value = when {
                ruleId != null -> provider.mocking().filterNotNull().first()
                    .config.rules.firstOrNull { it.id == ruleId }?.let(MockRuleDraft::of)
                requestId != null -> request(requestId)?.let(MockRuleDraft::of)
                else -> null
            } ?: MockRuleDraft()
        }
    }

    fun edit(change: (MockRuleDraft) -> MockRuleDraft) = _draft.update { it?.let(change) }

    /** Why the draft can't be saved, or null. */
    val problem: Flow<String?> = draft.filterNotNull().map { draft ->
        try {
            draft.toRule()
            null
        } catch (e: MockException) {
            e.message
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    private val sample: Flow<TransactionFull?> = draft.filterNotNull()
        .map { MockRule(id = "", method = it.method, url = it.url) }
        .distinctUntilChanged()
        .debounce(300)
        .mapLatest(::findSample)

    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    val preview: Flow<MockPreview?> = combine(
        draft.filterNotNull().map { runCatching { it.toRule().action as? MockAction.Edit }.getOrNull() }.distinctUntilChanged().debounce(200),
        sample,
    ) { action, sample -> action to sample }
        .mapLatest { (action, sample) ->
            when {
                action == null || action.body.isEmpty() -> null
                sample == null -> MockPreview.NoSample
                else -> preview(action, sample)
            }
        }
        .flowOn(Dispatchers.Default)

    private fun preview(action: MockAction.Edit, sample: TransactionFull): MockPreview {
        val before = sample.responseText() ?: return MockPreview.NoSample
        val contentType = sample.responseHeaders.entries.firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }?.value
        return try {
            val after = action.editBody(before.encodeToByteArray(), contentType).decodeToString()
            MockPreview.Change(changedLines(prettyJson(before), prettyJson(after)))
        } catch (e: MockException) {
            MockPreview.Problem(e.message.orEmpty())
        }
    }

    /** The request the editor was opened on, or the newest one like it, as long as the server itself answered. */
    private suspend fun findSample(matcher: MockRule): TransactionFull? {
        requestId?.let { request(it) }
            ?.takeIf { it.responseStatus != null && it.mock.isServerResponse() && matcher.matches(it.method, it.host, it.path) { null } }
            ?.let { return it }
        val requests = provider.getAllRequests().first { it !is DataState.Loading } as? DataState.Success ?: return null
        val newest = requests.data.firstOrNull {
            !it.isWebSocket && it.responseStatus != null && it.mock.isServerResponse() && matcher.matches(it.method, it.host, it.path) { null }
        }
        return newest?.let { request(it.id) }
    }

    private fun MockMark?.isServerResponse() = this == null || effect == MockEffect.DELAYED || problem != null

    private suspend fun request(id: Long): TransactionFull? =
        (provider.getRequestById(id).first { it !is DataState.Loading } as? DataState.Success)?.data

    fun save(onSaved: () -> Unit) {
        val rule = try {
            draft.value?.toRule() ?: return
        } catch (e: MockException) {
            SnackBarController.showSnackBar(e.message.orEmpty())
            return
        }
        run(onSaved) { provider.saveMockRule(rule) }
    }

    fun delete(onDeleted: () -> Unit) {
        val id = draft.value?.id ?: return
        run(onDeleted) { provider.deleteMockRule(id) }
    }

    private fun run(onDone: () -> Unit, action: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            action()
                .onSuccess { onDone() }
                .onFailure { SnackBarController.showSnackBar(it.message ?: it.toString()) }
        }
    }
}

internal data class DiffLine(val text: String, val kind: Kind) {
    enum class Kind { SAME, REMOVED, ADDED }
}

/** The lines that differ, each with a little of what surrounds it. */
internal fun changedLines(before: String, after: String, context: Int = 2, limit: Int = 80): List<DiffLine> {
    val all = diff(before.lines(), after.lines())
    val shown = all.indices.filter { all[it].kind != DiffLine.Kind.SAME }
        .flatMapTo(LinkedHashSet()) { it - context..it + context }
        .filter { it in all.indices }
    val lines = shown.flatMapIndexed { n, i ->
        if (n > 0 && shown[n - 1] != i - 1) listOf(DiffLine("…", DiffLine.Kind.SAME), all[i]) else listOf(all[i])
    }
    return if (lines.size > limit) lines.take(limit) + DiffLine("… ${lines.size - limit} more lines", DiffLine.Kind.SAME) else lines
}

private fun diff(old: List<String>, new: List<String>): List<DiffLine> {
    val prefix = old.zip(new).takeWhile { (a, b) -> a == b }.size
    val rest = minOf(old.size, new.size) - prefix
    var suffix = 0
    while (suffix < rest && old[old.lastIndex - suffix] == new[new.lastIndex - suffix]) suffix++
    val a = old.subList(prefix, old.size - suffix)
    val b = new.subList(prefix, new.size - suffix)
    // How many lines a[i..] and b[j..] have in common. Null when there are too many to compare: then all of a gives way to b.
    val common = if (a.size.toLong() * b.size <= 1_000_000) Array(a.size + 1) { IntArray(b.size + 1) } else null
    if (common != null) for (i in a.indices.reversed()) for (j in b.indices.reversed()) {
        common[i][j] = if (a[i] == b[j]) common[i + 1][j + 1] + 1 else maxOf(common[i + 1][j], common[i][j + 1])
    }
    return buildList {
        old.subList(0, prefix).mapTo(this) { DiffLine(it, DiffLine.Kind.SAME) }
        var i = 0
        var j = 0
        while (i < a.size || j < b.size) {
            if (common != null && i < a.size && j < b.size && a[i] == b[j]) {
                add(DiffLine(a[i++], DiffLine.Kind.SAME))
                j++
            } else if (j == b.size || i < a.size && (common == null || common[i + 1][j] >= common[i][j + 1])) {
                add(DiffLine(a[i++], DiffLine.Kind.REMOVED))
            } else {
                add(DiffLine(b[j++], DiffLine.Kind.ADDED))
            }
        }
        old.subList(old.size - suffix, old.size).mapTo(this) { DiffLine(it, DiffLine.Kind.SAME) }
    }
}
