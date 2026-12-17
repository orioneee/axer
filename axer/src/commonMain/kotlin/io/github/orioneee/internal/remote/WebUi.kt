package io.github.orioneee.internal.remote

/*
 * The browser debugger. The device serves a small page at its server's root; the page loads
 * the UI (the :axer-web build) from GitHub Pages, the newest published one, so unpublished
 * and local builds work too. The page and the API share one origin: no CORS, and no mixed
 * content although the UI's files come over https.
 */

internal const val AXER_WEB_UI_ROOT = "https://orioneee.github.io/axer/web/"

/** Where the newest published web UI's files are. */
internal const val axerWebUiAssetsUrl: String = "${AXER_WEB_UI_ROOT}latest/"

/** The address to open in a browser for the server at [ip]:[port]. */
internal fun axerWebUiUrl(ip: String, port: Int): String = "http://$ip:$port/"
