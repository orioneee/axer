package io.github.orioneee.internal.remote.server

import io.github.orioneee.axer.generated.configs.BuildKonfig
import io.github.orioneee.internal.remote.axerWebUiAssetsUrl
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.call
import io.ktor.server.request.httpMethod
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get

/**
 * The browser debugger's entry page. Its <base> points at this version's UI on GitHub Pages,
 * so the scripts, wasm and resources come from there while the page (and so the API, at
 * location.origin) stays this server: same origin, no CORS, no mixed content.
 */
internal fun Route.webUiModule() {
    get("/") {
        // DefaultHeaders would otherwise label the page application/json.
        call.response.header(HttpHeaders.ContentType, "text/html; charset=UTF-8")
        call.respondText(webUiPage(), ContentType.Text.Html)
    }
}

private fun webUiPage(): String {
    val assets = axerWebUiAssetsUrl
    val version = BuildKonfig.VERSION_NAME
    return """
        <!DOCTYPE html>
        <html lang="en">
        <head>
            <meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <title>Axer</title>
            <base href="$assets">
            <style>
                html, body { margin: 0; width: 100%; height: 100%; overflow: hidden; }
                #axer-load-error { font: 15px/1.5 system-ui, sans-serif; padding: 32px; max-width: 640px; }
            </style>
        </head>
        <body>
            <script>window.axerServer = location.origin;</script>
            <script src="axer-web.js" onerror="document.body.innerHTML =
                '<div id=&quot;axer-load-error&quot;><h3>Could not load the Axer web UI</h3>' +
                '<p>It is loaded from <code>$assets</code>. Check that this computer can reach ' +
                'github.io, and that Axer $version has a published web UI.</p></div>'"></script>
        </body>
        </html>
    """.trimIndent()
}

private fun isLocalDevOrigin(origin: String): Boolean {
    val host = runCatching { Url(origin).host }.getOrNull() ?: return false
    return host == "localhost" || host == "127.0.0.1"
}

/**
 * Lets the web UI run from a local dev server (`:axer-web:wasmJsBrowserDevelopmentRun`, on
 * localhost) call this server. Only adds headers for localhost origins; never rejects a call.
 */
internal fun Application.allowLocalDevOrigins() {
    intercept(ApplicationCallPipeline.Plugins) {
        val origin = call.request.headers[HttpHeaders.Origin] ?: return@intercept
        if (!isLocalDevOrigin(origin)) return@intercept
        call.response.header(HttpHeaders.AccessControlAllowOrigin, origin)
        call.response.header(HttpHeaders.Vary, HttpHeaders.Origin)
        if (call.request.httpMethod == HttpMethod.Options) {
            call.response.header(
                HttpHeaders.AccessControlAllowMethods,
                "GET, POST, PUT, PATCH, DELETE, OPTIONS"
            )
            call.response.header(
                HttpHeaders.AccessControlAllowHeaders,
                call.request.headers[HttpHeaders.AccessControlRequestHeaders] ?: HttpHeaders.ContentType
            )
            call.respond(HttpStatusCode.NoContent)
            finish()
        }
    }
}
