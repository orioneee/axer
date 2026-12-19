package io.github.orioneee.internal.remote.server

import io.github.orioneee.internal.domain.mock.MockConfig
import io.github.orioneee.internal.domain.mock.MockRule
import io.github.orioneee.internal.domain.mock.MockSettings
import io.github.orioneee.internal.domain.other.BaseResponse
import io.github.orioneee.internal.mock.MockStore
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.RoutingContext
import io.ktor.server.routing.delete
import io.ktor.server.routing.post
import io.ktor.server.websocket.webSocket

internal fun Route.mocksModule(
    readOnly: Boolean,
    onAddClient: (ApplicationCall) -> Unit,
    onRemoveClient: (ApplicationCall) -> Unit,
) {
    webSocket("/ws/mocks") {
        stream<MockConfig>(onAddClient, onRemoveClient) { MockStore.config }
    }

    suspend fun RoutingContext.write(block: suspend () -> Unit) {
        if (readOnly) {
            call.respond(
                HttpStatusCode.MethodNotAllowed,
                BaseResponse<String>(
                    status = HttpStatusCode.MethodNotAllowed.description,
                    error = "Read-only mode",
                )
            )
            return
        }
        respondResult { block(); "OK" }
    }

    post("/mocks/rule") {
        write { MockStore.save(call.receive<MockRule>()) }
    }

    delete("/mocks/rule") {
        write { MockStore.delete(requireNotNull(call.request.queryParameters["id"]) { "Missing rule id" }) }
    }

    post("/mocks/settings") {
        write { MockStore.save(call.receive<MockSettings>()) }
    }
}
