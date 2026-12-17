import io.github.orioneee.Axer
import io.github.orioneee.internal.koin.IsolatedContext
import io.github.orioneee.internal.room.AxerDatabase
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.routing.routing
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import io.ktor.websocket.send
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import io.ktor.server.websocket.WebSockets as ServerWebSockets

/** A Ktor WebSocket through Axer's plugin, against a local echo server, into a throwaway database. */
class WebSocketRecordingTest {
    @Test
    fun ktorWebSocketMessagesAreRecorded() = runBlocking {
        System.setProperty("axer.database.dir", Files.createTempDirectory("axer-ws").toString())
        val server = embeddedServer(CIO, port = 0) {
            install(ServerWebSockets)
            routing {
                webSocket("/echo") {
                    send("hello")
                    for (frame in incoming) {
                        if (frame is Frame.Text) send(frame.readText())
                    }
                }
            }
        }.start()
        val port = server.engine.resolvedConnectors().first().port
        val client = HttpClient(OkHttp) {
            install(WebSockets)
            // "No limit" once broke every message (Long.MAX_VALUE.toInt() == -1).
            install(Axer.ktorPlugin) { maxBodySize = Long.MAX_VALUE }
        }
        client.webSocket("ws://127.0.0.1:$port/echo") {
            send("""{"a":1}""")
            repeat(2) { incoming.receive() }
            close(CloseReason(CloseReason.Codes.NORMAL, "Done"))
        }
        delay(2_000) // writes are batched
        server.stop()

        val db = IsolatedContext.koin.get<AxerDatabase>()
        val socket = db.getRequestDao().getAllShortSync().single { it.isWebSocket }
        val connection = assertNotNull(socket.webSocket)
        assertEquals(1, connection.sentCount)
        assertEquals(2, connection.receivedCount)
        assertEquals(1000, connection.closeCode)
        assertEquals(true, connection.closedByClient)
        val messages = db.getWebSocketDao().getMessagesSync(socket.id)
        assertEquals(listOf("{\"a\":1}", "hello", "{\"a\":1}"), messages.map { it.payload })
        assertEquals(listOf(true, false, false), messages.map { it.isOutgoing })
    }
}
