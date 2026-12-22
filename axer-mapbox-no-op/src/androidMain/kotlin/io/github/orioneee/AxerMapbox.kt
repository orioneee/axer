package io.github.orioneee

import com.mapbox.common.HttpServiceFactory
import com.mapbox.common.HttpServiceInterceptorInterface

object AxerMapbox {
    const val DEFAULT_MAX_BODY_SIZE: Long = 1_000_000

    fun install(
        interceptor: HttpServiceInterceptorInterface? = null,
        maxBodySize: Long = DEFAULT_MAX_BODY_SIZE,
    ) {
        if (interceptor != null) HttpServiceFactory.setHttpServiceInterceptor(interceptor)
    }
}
