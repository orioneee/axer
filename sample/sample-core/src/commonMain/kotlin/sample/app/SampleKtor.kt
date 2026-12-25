package sample.app

import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.DefaultRequest
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.request.header

fun HttpClientConfig<*>.sampleDefaults() {
    install(WebSockets)
    install(DefaultRequest) {
        if (!headers.contains("Authorization")) {
            header("Authorization", "Bearer your_token_here")
        }
    }
}
