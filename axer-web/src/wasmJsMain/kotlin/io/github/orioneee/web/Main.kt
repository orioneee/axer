package io.github.orioneee.web

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeViewport
import io.github.orioneee.AxerUIEntryPoint
import io.github.orioneee.internal.remote.client.RemoteAxerDataProvider
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.flow.first

/** `?server=http://<ip>:<port>`: for opening the UI directly, e.g. from the dev server. */
private fun serverFromQuery(): String? =
    js("new URLSearchParams(window.location.search).get('server')")

/** Set by the page a device serves: the device itself. */
private fun serverFromDevicePage(): String? = js("window.axerServer || null")

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val serverFromQuery = serverFromQuery()
    val server = (serverFromQuery ?: serverFromDevicePage())?.trimEnd('/')
    ComposeViewport(document.body!!) {
        if (server == null) {
            NoDeviceHint()
        } else {
            val provider = remember(server) { RemoteAxerDataProvider(server) }
            if (serverFromQuery == null) {
                // The token was changed: the device's page asks for the new one.
                LaunchedEffect(provider) {
                    provider.tokenRejectedFlow.first { it }
                    window.location.reload()
                }
            }
            AxerUIEntryPoint().Screen(provider)
        }
    }
}

@Composable
private fun NoDeviceHint() {
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text(
                "This is the Axer web debugger. Open the address your app shows when its Axer " +
                        "server starts, like http://192.168.1.5:53214/",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 560.dp)
            )
        }
    }
}
