package io.github.orioneee.internal.remote.server

import io.github.orioneee.internal.storage.AxerSettings
import io.ktor.http.ContentType
import io.ktor.http.Cookie
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.call
import io.ktor.server.request.header
import io.ktor.server.request.path
import io.ktor.server.request.port
import io.ktor.server.request.receiveParameters
import io.ktor.server.response.header
import io.ktor.server.response.respondRedirect
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post

/*
 * Who may use the remote-debugger and MCP servers. Programs send `Authorization: Bearer <token>`.
 * Browsers can't add headers to a WebSocket, so they get a login page and then a cookie.
 */

internal const val LOGIN_PATH = "/auth/login"

/** Read on every request: the token can be changed while a server runs. */
internal fun requiredAccessToken(): String? = AxerSettings.accessToken.get().ifEmpty { null }

/** Every path except [openPaths] answers 401 without the token. Without a token set, all are open. */
internal fun Application.requireAccessToken(openPaths: Set<String>, acceptCookie: Boolean) {
    intercept(ApplicationCallPipeline.Plugins) {
        val token = requiredAccessToken() ?: return@intercept
        if (call.request.path() in openPaths || call.hasAccessToken(token, acceptCookie)) return@intercept
        call.response.header(HttpHeaders.WWWAuthenticate, "Bearer")
        // Reads as a BaseResponse, so clients that know nothing of tokens show why.
        call.respondText(
            """{"status":"error","error":"Access token required"}""",
            ContentType.Application.Json,
            HttpStatusCode.Unauthorized,
        )
        finish()
    }
}

/** Whether a browser may see the web UI or has to log in first. */
internal fun ApplicationCall.isLoggedIn(): Boolean =
    requiredAccessToken()?.let { hasAccessToken(it, acceptCookie = true) } ?: true

internal fun Route.accessTokenModule() {
    // Lets a client tell a wrong token from a lost connection: WebSocket clients don't report the status.
    get("/auth/check") { call.respondText("OK", ContentType.Text.Plain) }

    post(LOGIN_PATH) {
        val token = requiredAccessToken()
        val sent = call.receiveParameters()["token"].orEmpty().trim()
        if (token != null && !isSameToken(sent, token)) {
            call.respondLoginPage(isWrongToken = true)
            return@post
        }
        if (token != null) {
            call.response.cookies.append(
                Cookie(
                    name = call.cookieName(),
                    value = token,
                    path = "/",
                    httpOnly = true,
                    // Pages of other sites can't use the login.
                    extensions = mapOf("SameSite" to "Strict"),
                )
            )
        }
        call.respondRedirect("/")
    }
}

internal suspend fun ApplicationCall.respondLoginPage(isWrongToken: Boolean = false) {
    // DefaultHeaders would otherwise label the page application/json.
    response.header(HttpHeaders.ContentType, "text/html; charset=UTF-8")
    respondText(
        loginPage(isWrongToken),
        ContentType.Text.Html,
        if (isWrongToken) HttpStatusCode.Unauthorized else HttpStatusCode.OK,
    )
}

private fun ApplicationCall.hasAccessToken(token: String, acceptCookie: Boolean): Boolean {
    val header = request.header(HttpHeaders.Authorization)
    if (header != null && header.startsWith("Bearer ", ignoreCase = true)) {
        return isSameToken(header.substring("Bearer ".length).trim(), token)
    }
    return acceptCookie && request.cookies[cookieName()]?.let { isSameToken(it, token) } == true
}

/** Cookies don't tell ports apart: several apps forwarded to localhost would share one name. */
private fun ApplicationCall.cookieName(): String = "axer_token_${request.port()}"

/** Takes the same time wherever the difference is. */
private fun isSameToken(sent: String, expected: String): Boolean {
    val a = sent.encodeToByteArray()
    val b = expected.encodeToByteArray()
    var difference = a.size xor b.size
    for (i in a.indices) difference = difference or (a[i].toInt() xor b[i % b.size].toInt())
    return difference == 0
}

private fun loginPage(isWrongToken: Boolean): String = """
    <!DOCTYPE html>
    <html lang="en">
    <head>
        <meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <title>Axer</title>
        $FAVICON_LINK
        <style>
            :root { color-scheme: light dark; }
            body { margin: 0; min-height: 100vh; display: grid; place-items: center; font: 15px/1.5 system-ui, sans-serif; }
            form { display: grid; gap: 12px; width: min(320px, 90vw); }
            h1 { font-size: 20px; margin: 0; }
            input, button { font: inherit; padding: 10px 12px; border-radius: 8px; border: 1px solid #8888; }
            button { cursor: pointer; }
            p { margin: 0; color: #d33; }
        </style>
    </head>
    <body>
        <form method="post" action="$LOGIN_PATH">
            <h1>Axer</h1>
            <input type="password" name="token" placeholder="Access token" aria-label="Access token" autofocus required>
            ${if (isWrongToken) "<p>Wrong token</p>" else ""}
            <button>Connect</button>
        </form>
    </body>
    </html>
""".trimIndent()
