package io.github.orioneee.internal.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.access_token
import io.github.orioneee.axer.generated.resources.access_token_generate
import io.github.orioneee.axer.generated.resources.access_token_off
import io.github.orioneee.axer.generated.resources.access_token_on
import io.github.orioneee.axer.generated.resources.access_token_placeholder
import io.github.orioneee.axer.generated.resources.access_token_save
import io.github.orioneee.axer.generated.resources.access_token_turn_off
import io.github.orioneee.axer.generated.resources.copy
import io.github.orioneee.internal.presentation.design.AxerButton
import io.github.orioneee.internal.presentation.design.AxerButtonKind
import io.github.orioneee.internal.presentation.design.AxerCodeField
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerHairline
import io.github.orioneee.internal.presentation.design.AxerIconButton
import io.github.orioneee.internal.presentation.design.AxerSpace
import io.github.orioneee.internal.storage.AxerSettings
import org.jetbrains.compose.resources.stringResource
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** 48 random bits: short enough to type on a computer. [Uuid.random] uses the platform's secure generator. */
@OptIn(ExperimentalUuidApi::class)
private fun generateAccessToken(): String = Uuid.random().toHexString().take(12)

/** What a Bearer token may consist of. It also needs no quoting in a shell. */
private fun isAccessTokenChar(char: Char): Boolean =
    char in 'a'..'z' || char in 'A'..'Z' || char in '0'..'9' || char in "-._~+/="

/** The token the remote debugger, browsers and AI agents must send, empty when anyone may connect. */
@Composable
internal fun accessTokenState(): String {
    val token by remember { AxerSettings.accessToken.asFlow() }
        .collectAsStateWithLifecycle(remember { AxerSettings.accessToken.get() })
    return token
}

/** Sets the token of both servers of this process. */
@Composable
internal fun AccessTokenSection(modifier: Modifier = Modifier) {
    val saved = accessTokenState()
    var draft by remember(saved) { mutableStateOf(saved) }
    val clipboard = LocalClipboardManager.current
    val colors = AxerDesign.colors
    val type = AxerDesign.type

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AxerSpace.m),
    ) {
        AxerHairline()
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AxerSpace.m),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AxerSpace.xxs)) {
                Text(stringResource(Res.string.access_token), style = type.bodyStrong, color = colors.ink)
                Text(
                    text = stringResource(
                        if (saved.isEmpty()) Res.string.access_token_off else Res.string.access_token_on
                    ),
                    style = type.meta,
                    color = if (saved.isEmpty()) colors.inkMuted else colors.success,
                )
            }
            if (saved.isEmpty()) {
                AxerButton(
                    text = stringResource(Res.string.access_token_generate),
                    onClick = { AxerSettings.accessToken.set(generateAccessToken()) },
                )
            } else {
                AxerButton(
                    text = stringResource(Res.string.access_token_turn_off),
                    onClick = { AxerSettings.accessToken.set("") },
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AxerSpace.s),
        ) {
            AxerCodeField(
                value = draft,
                onValueChange = { text -> draft = text.filter(::isAccessTokenChar) },
                placeholder = stringResource(Res.string.access_token_placeholder),
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            if (draft != saved) {
                AxerButton(
                    text = stringResource(Res.string.access_token_save),
                    onClick = { AxerSettings.accessToken.set(draft) },
                    kind = AxerButtonKind.Primary,
                )
            } else if (saved.isNotEmpty()) {
                AxerIconButton(
                    icon = Icons.Outlined.ContentCopy,
                    label = stringResource(Res.string.copy),
                    onClick = { clipboard.setText(AnnotatedString(saved)) },
                )
            }
        }
    }
}
