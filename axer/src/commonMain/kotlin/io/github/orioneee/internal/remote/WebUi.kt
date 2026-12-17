package io.github.orioneee.internal.remote

import io.github.orioneee.axer.generated.configs.BuildKonfig

/*
 * The browser debugger. The device serves a small page at its server's root; the page loads
 * the UI (the :axer-web build) from GitHub Pages, in the folder of this library's version, so
 * the UI always speaks the device's protocol. The page and the API share one origin: no CORS,
 * and no mixed content although the UI's files come over https.
 */

internal const val AXER_WEB_UI_ROOT = "https://orioneee.github.io/axer/web/"

/** Where this version's web UI files are published. */
internal val axerWebUiAssetsUrl: String
    get() = "$AXER_WEB_UI_ROOT${BuildKonfig.VERSION_NAME}/"

/** The address to open in a browser for the server at [ip]:[port]. */
internal fun axerWebUiUrl(ip: String, port: Int): String = "http://$ip:$port/"
