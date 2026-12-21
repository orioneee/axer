package io.github.orioneee.internal.presentation.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import io.github.orioneee.internal.presentation.design.AxerIconButton
import io.github.orioneee.internal.presentation.design.AxerSpace
import io.github.orioneee.internal.storage.AxerSettings
import org.jetbrains.compose.resources.stringResource
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** 48 random bits: short enough to type on a computer. [Uuid.random] uses the platform's secure generator. */
@OptIn(ExperimentalUuidApi::class)
internal fun generateAccessToken(): String = Uuid.random().toHexString().take(12)

/** What a Bearer token may consist of. It also needs no quoting in a shell. */
internal fun isAccessTokenChar(char: Char): Boolean =
    char in 'a'..'z' || char in 'A'..'Z' || char in '0'..'9' || char in "-._~+/="

/** The token the remote debugger, browsers and AI agents must send, empty when anyone may connect. */
@Composable
internal fun accessTokenState(): String {
    val token by remember { AxerSettings.accessToken.asFlow() }
        .collectAsStateWithLifecycle(remember { AxerSettings.accessToken.get() })
    return token
}
