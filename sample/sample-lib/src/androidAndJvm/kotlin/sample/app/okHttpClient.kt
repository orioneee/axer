package sample.app

import io.github.orioneee.Axer
import io.github.orioneee.AxerOkhttpInterceptor
import io.github.orioneee.okHttpWebSocketFactory

fun installOkHttpRecording() {
    SampleOkHttp.createClient = { sampleOkHttpClient { addInterceptor(AxerOkhttpInterceptor()) } }
    SampleOkHttp.createWebSockets = { Axer.okHttpWebSocketFactory(it) }
}
