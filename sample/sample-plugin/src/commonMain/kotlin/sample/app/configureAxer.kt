package sample.app

import io.github.orioneee.Axer

fun configureAxer() = Axer.configure {
    network {
        maxBodySize = Long.MAX_VALUE
        requestImportantSelector = { listOfNotNull(it.headers["Authorization"]) }
    }
}
