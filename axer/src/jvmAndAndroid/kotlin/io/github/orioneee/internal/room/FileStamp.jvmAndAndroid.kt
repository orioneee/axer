package io.github.orioneee.internal.room

import java.io.File

internal actual fun fileStamp(path: String): Any? = File(path).let { it.lastModified() to it.length() }
