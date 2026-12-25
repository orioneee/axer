package sample.app

import io.github.orioneee.Axer
import io.ktor.client.HttpClient

fun createKtorClient() = HttpClient {
    sampleDefaults()
    install(Axer.ktorPlugin) {
        maxBodySize = Long.MAX_VALUE
        requestImportantSelector = {
            listOfNotNull(it.headers["Authorization"])
        }
    }
}
