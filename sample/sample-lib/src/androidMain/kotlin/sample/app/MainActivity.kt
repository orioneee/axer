package sample.app

import android.os.Bundle
import io.github.orioneee.Axer
import io.github.orioneee.AxerMapbox
import io.github.orioneee.installErrorHandler

class MainActivity : SampleActivity() {
    override fun createClient() = createKtorClient()

    override fun onCreate(savedInstanceState: Bundle?) {
        Axer.installErrorHandler()
        installOkHttpRecording()
        installStorageRecording()
        startServersByHand()
        installMapboxRecorder = { AxerMapbox.install() }
        super.onCreate(savedInstanceState)
    }
}
