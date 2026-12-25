package sample.app

import android.os.Bundle
import io.ktor.client.HttpClient

class MainActivity : SampleActivity() {
    override fun createClient() = HttpClient { sampleDefaults() }

    override fun onCreate(savedInstanceState: Bundle?) {
        configureAxer()
        super.onCreate(savedInstanceState)
    }
}
