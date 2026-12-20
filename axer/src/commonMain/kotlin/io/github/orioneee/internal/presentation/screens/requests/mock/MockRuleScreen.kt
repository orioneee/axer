package io.github.orioneee.internal.presentation.screens.requests.mock

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.orioneee.LocalAxerDataProvider
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.mock_add_change
import io.github.orioneee.axer.generated.resources.mock_any_method
import io.github.orioneee.axer.generated.resources.mock_body
import io.github.orioneee.axer.generated.resources.mock_body_contains
import io.github.orioneee.axer.generated.resources.mock_changes
import io.github.orioneee.axer.generated.resources.mock_delay
import io.github.orioneee.axer.generated.resources.mock_delete
import io.github.orioneee.axer.generated.resources.mock_edit_json_remove
import io.github.orioneee.axer.generated.resources.mock_edit_json_set
import io.github.orioneee.axer.generated.resources.mock_edit_regex
import io.github.orioneee.axer.generated.resources.mock_edit_rule
import io.github.orioneee.axer.generated.resources.mock_edit_value
import io.github.orioneee.axer.generated.resources.mock_edit_with
import io.github.orioneee.axer.generated.resources.mock_error_offline
import io.github.orioneee.axer.generated.resources.mock_error_timeout
import io.github.orioneee.axer.generated.resources.mock_headers
import io.github.orioneee.axer.generated.resources.mock_headers_hint
import io.github.orioneee.axer.generated.resources.mock_kind_edit
import io.github.orioneee.axer.generated.resources.mock_kind_fail
import io.github.orioneee.axer.generated.resources.mock_kind_redirect
import io.github.orioneee.axer.generated.resources.mock_kind_respond
import io.github.orioneee.axer.generated.resources.mock_method
import io.github.orioneee.axer.generated.resources.mock_name
import io.github.orioneee.axer.generated.resources.mock_no_changes
import io.github.orioneee.axer.generated.resources.mock_new_rule
import io.github.orioneee.axer.generated.resources.mock_optional
import io.github.orioneee.axer.generated.resources.mock_path_hint
import io.github.orioneee.axer.generated.resources.mock_preview
import io.github.orioneee.axer.generated.resources.mock_preview_none
import io.github.orioneee.axer.generated.resources.mock_redirect_hint
import io.github.orioneee.axer.generated.resources.mock_redirect_to
import io.github.orioneee.axer.generated.resources.mock_remove_change
import io.github.orioneee.axer.generated.resources.mock_status
import io.github.orioneee.axer.generated.resources.mock_status_hint
import io.github.orioneee.axer.generated.resources.mock_url
import io.github.orioneee.axer.generated.resources.mock_url_hint
import io.github.orioneee.axer.generated.resources.save
import io.github.orioneee.internal.domain.mock.MockError
import io.github.orioneee.internal.presentation.components.ScreenLayout
import io.github.orioneee.internal.presentation.components.json.JsonEditor
import io.github.orioneee.internal.presentation.components.json.JsonEditorState
import io.github.orioneee.internal.presentation.design.AxerBackButton
import io.github.orioneee.internal.presentation.design.AxerButton
import io.github.orioneee.internal.presentation.design.AxerButtonKind
import io.github.orioneee.internal.presentation.design.AxerCodeField
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerFilterToken
import io.github.orioneee.internal.presentation.design.AxerIconButton
import io.github.orioneee.internal.presentation.design.AxerRadius
import io.github.orioneee.internal.presentation.design.AxerSegmented
import io.github.orioneee.internal.presentation.design.AxerSpace
import io.github.orioneee.internal.presentation.design.AxerTextButton
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private val methods = listOf("GET", "POST", "PUT", "PATCH", "DELETE")

@Composable
internal fun MockRuleScreen(ruleId: String?, requestId: Long?, onClose: () -> Unit) {
    val provider = LocalAxerDataProvider.current
    val viewModel: MockRuleViewModel = koinViewModel { parametersOf(provider, ruleId, requestId) }
    val current by viewModel.draft.collectAsStateWithLifecycle()
    val problem by viewModel.problem.collectAsStateWithLifecycle(null)
    val preview by viewModel.preview.collectAsStateWithLifecycle(null)
    val edit = viewModel::edit

    ScreenLayout(
        isLoading = current == null,
        isEmpty = false,
        topAppBarTitle = stringResource(if (current?.isNew != false) Res.string.mock_new_rule else Res.string.mock_edit_rule),
        navigationIcon = { AxerBackButton(onClose) },
        actions = {
            if (current?.isNew == false) {
                AxerIconButton(Icons.Outlined.DeleteOutline, stringResource(Res.string.mock_delete), onClick = { viewModel.delete(onClose) })
            }
            AxerButton(
                text = stringResource(Res.string.save),
                onClick = { viewModel.save(onClose) },
                modifier = Modifier.padding(start = AxerSpace.xs, end = AxerSpace.m),
                kind = AxerButtonKind.Primary,
                enabled = current != null && problem == null,
            )
        },
        emptyContent = {},
    ) {
        val draft = current ?: return@ScreenLayout
        val body = remember { JsonEditorState(draft.body) { text -> edit { it.copy(body = text) } } }
        Column(
            modifier = Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(AxerSpace.l),
            verticalArrangement = Arrangement.spacedBy(AxerSpace.l),
        ) {
            problem?.let { Text(it, style = AxerDesign.type.body, color = AxerDesign.colors.danger) }

            Field(stringResource(Res.string.mock_name)) {
                AxerCodeField(draft.name, { text -> edit { it.copy(name = text) } }, singleLine = true, placeholder = stringResource(Res.string.mock_optional))
            }
            Field(stringResource(Res.string.mock_method)) {
                Tokens(
                    options = listOf(stringResource(Res.string.mock_any_method)) + (methods + listOfNotNull(draft.method)).distinct(),
                    selected = draft.method?.let { method -> (methods + method).distinct().indexOf(method) + 1 } ?: 0,
                    onSelect = { index -> edit { it.copy(method = (methods + listOfNotNull(draft.method)).distinct().getOrNull(index - 1)) } },
                )
            }
            Field(stringResource(Res.string.mock_url), stringResource(Res.string.mock_url_hint)) {
                AxerCodeField(draft.url, { text -> edit { it.copy(url = text) } }, singleLine = true, placeholder = "*")
            }
            Field(stringResource(Res.string.mock_body_contains)) {
                AxerCodeField(draft.bodyContains, { text -> edit { it.copy(bodyContains = text) } }, singleLine = true, placeholder = stringResource(Res.string.mock_optional))
            }
            Field(stringResource(Res.string.mock_delay)) {
                DelayFields(draft.minDelay, draft.maxDelay, enabled = true) { min, max -> edit { it.copy(minDelay = min, maxDelay = max) } }
            }

            AxerSegmented(
                options = listOf(
                    stringResource(Res.string.mock_kind_respond),
                    stringResource(Res.string.mock_kind_edit),
                    stringResource(Res.string.mock_kind_redirect),
                    stringResource(Res.string.mock_kind_fail),
                ),
                selectedIndex = draft.kind.ordinal,
                onSelect = { index -> edit { it.copy(kind = MockKind.entries[index]) } },
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            )
            when (draft.kind) {
                MockKind.RESPOND -> FixedResponse(draft, body, edit)
                MockKind.EDIT -> EditedResponse(draft, edit, preview)
                MockKind.REDIRECT -> Field(stringResource(Res.string.mock_redirect_to), stringResource(Res.string.mock_redirect_hint)) {
                    AxerCodeField(draft.target, { text -> edit { it.copy(target = text) } }, singleLine = true, placeholder = "https://staging.example.com")
                }
                MockKind.FAIL -> Tokens(
                    options = listOf(stringResource(Res.string.mock_error_timeout), stringResource(Res.string.mock_error_offline)),
                    selected = draft.error.ordinal,
                    onSelect = { index -> edit { it.copy(error = MockError.entries[index]) } },
                )
            }
        }
    }
}

@Composable
private fun FixedResponse(draft: MockRuleDraft, body: JsonEditorState, edit: ((MockRuleDraft) -> MockRuleDraft) -> Unit) {
    Field(stringResource(Res.string.mock_status)) {
        AxerCodeField(draft.status, { text -> edit { it.copy(status = text) } }, singleLine = true, placeholder = "200")
    }
    Field(stringResource(Res.string.mock_headers)) {
        AxerCodeField(draft.headers, { text -> edit { it.copy(headers = text) } }, placeholder = "Name: value")
    }
    Field(stringResource(Res.string.mock_body)) {
        JsonEditor(body)
    }
}

@Composable
private fun EditedResponse(draft: MockRuleDraft, edit: ((MockRuleDraft) -> MockRuleDraft) -> Unit, preview: MockPreview?) {
    Field(stringResource(Res.string.mock_status)) {
        AxerCodeField(draft.newStatus, { text -> edit { it.copy(newStatus = text) } }, singleLine = true, placeholder = stringResource(Res.string.mock_status_hint))
    }
    Field(stringResource(Res.string.mock_headers), stringResource(Res.string.mock_headers_hint)) {
        AxerCodeField(draft.newHeaders, { text -> edit { it.copy(newHeaders = text) } }, placeholder = "Name: value")
    }
    Field(stringResource(Res.string.mock_changes), stringResource(Res.string.mock_path_hint)) {
        draft.edits.forEachIndexed { index, change ->
            BodyChange(
                change = change,
                onChange = { new -> edit { it.copy(edits = it.edits.toMutableList().apply { set(index, new) }) } },
                onRemove = { edit { it.copy(edits = it.edits.filterIndexed { i, _ -> i != index }) } },
            )
        }
        AxerTextButton(stringResource(Res.string.mock_add_change), onClick = { edit { it.copy(edits = it.edits + BodyEditDraft()) } })
    }
    if (preview != null) Field(stringResource(Res.string.mock_preview)) { Preview(preview) }
}

@Composable
private fun BodyChange(change: BodyEditDraft, onChange: (BodyEditDraft) -> Unit, onRemove: () -> Unit) {
    val colors = AxerDesign.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.line, RoundedCornerShape(AxerRadius.m))
            .padding(AxerSpace.s),
        verticalArrangement = Arrangement.spacedBy(AxerSpace.s),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Tokens(
                    options = listOf(
                        stringResource(Res.string.mock_edit_json_set),
                        stringResource(Res.string.mock_edit_json_remove),
                        stringResource(Res.string.mock_edit_regex),
                    ),
                    selected = change.kind.ordinal,
                    onSelect = { onChange(change.copy(kind = EditKind.entries[it])) },
                )
            }
            AxerIconButton(Icons.Outlined.Close, stringResource(Res.string.mock_remove_change), onClick = onRemove)
        }
        AxerCodeField(
            value = change.target,
            onValueChange = { onChange(change.copy(target = it)) },
            singleLine = true,
            placeholder = if (change.kind == EditKind.REGEX) "\"price\":\\s*\\d+" else "user.name",
        )
        if (change.kind != EditKind.JSON_REMOVE) {
            AxerCodeField(
                value = change.value,
                onValueChange = { onChange(change.copy(value = it)) },
                modifier = Modifier.heightIn(max = 240.dp),
                placeholder = stringResource(if (change.kind == EditKind.REGEX) Res.string.mock_edit_with else Res.string.mock_edit_value),
            )
        }
    }
}

@Composable
private fun Preview(preview: MockPreview) {
    val colors = AxerDesign.colors
    when (preview) {
        MockPreview.NoSample -> Text(stringResource(Res.string.mock_preview_none), style = AxerDesign.type.body, color = colors.inkFaint)
        is MockPreview.Problem -> Text(preview.message, style = AxerDesign.type.body, color = colors.danger)
        is MockPreview.Change -> if (preview.lines.isEmpty()) {
            Text(stringResource(Res.string.mock_no_changes), style = AxerDesign.type.body, color = colors.inkFaint)
        } else {
            val shape = RoundedCornerShape(AxerRadius.m)
            SelectionContainer {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(colors.surfaceRaised, shape)
                        .border(1.dp, colors.line, shape)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = AxerSpace.m, vertical = 10.dp)
                ) {
                    preview.lines.forEach { line ->
                        val (sign, color) = when (line.kind) {
                            DiffLine.Kind.SAME -> " " to colors.inkMuted
                            DiffLine.Kind.REMOVED -> "-" to colors.danger
                            DiffLine.Kind.ADDED -> "+" to colors.success
                        }
                        Text("$sign ${line.text}", style = AxerDesign.type.code, color = color, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun Tokens(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEachIndexed { index, option ->
            AxerFilterToken(text = option, selected = index == selected, onToggle = { onSelect(index) })
        }
    }
}

@Composable
private fun Field(label: String, hint: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = AxerDesign.type.label, color = AxerDesign.colors.inkMuted)
        content()
        hint?.let { Text(it, style = AxerDesign.type.meta, color = AxerDesign.colors.inkFaint) }
    }
}
