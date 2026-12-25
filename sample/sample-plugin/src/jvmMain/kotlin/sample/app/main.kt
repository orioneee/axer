import androidx.compose.ui.window.application
import io.ktor.client.HttpClient
import sample.app.SampleWindow
import sample.app.configureAxer
import sample.app.sampleDefaults

fun main() {
    configureAxer()
    application {
        SampleWindow("Axer Sample Plugin") { HttpClient { sampleDefaults() } }
    }
}
