package io.github.orioneee.internal.mapbox

import com.mapbox.common.HttpServiceInterceptorInterface
import io.github.orioneee.AxerMapbox

object MapboxCapture {
    @JvmStatic
    fun install() {
        try {
            AxerMapbox.install()
        } catch (e: Throwable) {
            println("Axer: failed to attach to Mapbox: $e")
        }
    }

    @JvmStatic
    fun setHttpServiceInterceptor(interceptor: HttpServiceInterceptorInterface?) =
        AxerMapbox.install(interceptor)
}
