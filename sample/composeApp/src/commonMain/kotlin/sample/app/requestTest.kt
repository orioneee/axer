package sample.app


import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.statement.bodyAsBytes

private const val HTTPBIN = "https://httpbin.org"

internal suspend fun spamKtorMethods(client: HttpClient) = with(client) {
    runCatching { get(HTTPBIN).bodyAsBytes() }
    runCatching { delete(HTTPBIN).bodyAsBytes() }
    runCatching { patch(HTTPBIN).bodyAsBytes() }
    runCatching { post(HTTPBIN).bodyAsBytes() }
    runCatching { put(HTTPBIN).bodyAsBytes() }
}

internal suspend fun spamKtorMedia(client: HttpClient) = with(client) {
    runCatching { get("$HTTPBIN/image").bodyAsBytes() }
    runCatching { get("$HTTPBIN/image/png").bodyAsBytes() }
    runCatching { get("$HTTPBIN/image/jpeg").bodyAsBytes() }
    runCatching { get("$HTTPBIN/image/svg").bodyAsBytes() }
    runCatching { get("$HTTPBIN/image/webp").bodyAsBytes() }
}

internal suspend fun spamKtorFormatsAndErrors(client: HttpClient) = with(client) {
    runCatching { get("$HTTPBIN/html").bodyAsBytes() }
    runCatching { get("$HTTPBIN/xml").bodyAsBytes() }
    runCatching { get("$HTTPBIN/json").bodyAsBytes() }
    runCatching { get("$HTTPBIN/robots.txt").bodyAsBytes() }
    runCatching { get("$HTTPBIN/gzip").bodyAsBytes() }
    runCatching { get("$HTTPBIN/encoding/utf8").bodyAsBytes() }
    runCatching { get("$HTTPBIN/deny").bodyAsBytes() }
    runCatching { get("$HTTPBIN/deflate").bodyAsBytes() }
    runCatching { get("$HTTPBIN/brotli").bodyAsBytes() }

    runCatching { get("https://12345678").bodyAsBytes() }
    runCatching { get("abcdefghijklmnopqrstuvwxyz").bodyAsBytes() }
}

internal suspend fun spamKtor(client: HttpClient) {
    spamKtorMethods(client)
    spamKtorMedia(client)
    spamKtorFormatsAndErrors(client)
}

expect fun isSupportOkhttp(): Boolean
expect suspend fun spamOkHttpMethods()
expect suspend fun spamOkHttpMedia()
expect suspend fun spamOkHttpFormatsAndErrors()

suspend fun spamOkHttp(client: HttpClient) {
    spamOkHttpMethods()
    spamOkHttpMedia()
    spamOkHttpFormatsAndErrors()
}

