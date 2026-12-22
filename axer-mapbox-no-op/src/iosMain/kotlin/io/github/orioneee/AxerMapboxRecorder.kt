package io.github.orioneee

import platform.Foundation.NSData

class AxerMapboxRecorder(maxBodySize: Long) {
    constructor() : this(DEFAULT_MAX_BODY_SIZE)

    fun onRequest(method: String, url: String, headers: Map<String, String>, body: NSData?) = Unit

    fun onResponse(method: String, url: String, status: Int, headers: Map<String, String>, body: NSData?) = Unit

    fun onError(method: String, url: String, name: String, message: String) = Unit

    companion object {
        const val DEFAULT_MAX_BODY_SIZE: Long = 1_000_000
    }
}
