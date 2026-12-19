package io.github.orioneee.internal.mock

import io.github.orioneee.internal.room.databaseDirectory

internal actual fun mockDirectory(): String = databaseDirectory().absolutePath
