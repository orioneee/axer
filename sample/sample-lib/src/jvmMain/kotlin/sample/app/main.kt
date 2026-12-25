import androidx.compose.ui.window.application
import io.github.orioneee.Axer
import io.github.orioneee.AxerOkhttpInterceptor
import io.github.orioneee.installErrorHandler
import okhttp3.OkHttpClient
import sample.app.SampleWindow
import sample.app.createKtorClient
import sample.app.installOkHttpRecording
import sample.app.installStorageRecording
import sample.app.startServersByHand

val url = "https://pastebin.com/raw/Q315ARJ8?apiKey=test_api_key"


fun main() = application {
    Axer.installErrorHandler()
    installOkHttpRecording()
    installStorageRecording()
    startServersByHand()
    val client = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val original = chain.request()
            val requestBuilder = original.newBuilder()

            if (original.header("Authorization") == null) {
                requestBuilder.header("Authorization", "Bearer your_token_here")
            }

            chain.proceed(requestBuilder.build())
        }
        .addInterceptor(
            AxerOkhttpInterceptor.Builder()
                .setRequestImportantSelector { request ->
                    listOf("request-url: ${request.method} path: ${request.path}")
                }
                .setResponseImportantSelector { response ->
                    listOf("status: ${response.status}")
                }
                .setRequestFilter { request ->
                    true
                }
                .setResponseFilter { response ->
                    true
                }
                .setRequestReducer { request ->
                    request.copy(path = "${request.path}?reduced=true")
                }
                .setRetentionTime(60 * 60 * 1)
                .build()
        )
        .build()

    SampleWindow("Axer Sample Lib") { createKtorClient() }
}
