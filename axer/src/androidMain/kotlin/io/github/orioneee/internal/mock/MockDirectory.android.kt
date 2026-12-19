package io.github.orioneee.internal.mock

import io.github.orioneee.internal.AxerAppContext

internal actual fun mockDirectory(): String = AxerAppContext.get().noBackupFilesDir.absolutePath
