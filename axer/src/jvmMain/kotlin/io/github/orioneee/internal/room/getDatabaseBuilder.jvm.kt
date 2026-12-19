package io.github.orioneee.internal.room

import androidx.room.Room
import androidx.room.RoomDatabase
import java.io.File

internal fun getDatabaseBuilder(): RoomDatabase.Builder<AxerDatabase> {
    val dbFile = File(databaseDirectory(), "AxerDatabase.db")
    return Room.databaseBuilder<AxerDatabase>(
        name = dbFile.absolutePath,
    )
}

/**
 * Per-user data directory (not `./build`, which depends on the working directory,
 * is wiped by `clean` and does not exist for a packaged app). One sub-folder per
 * working directory keeps different apps/projects apart, as before.
 * Override with `-Daxer.database.dir=/path`.
 */
internal fun databaseDirectory(): File {
    System.getProperty("axer.database.dir")?.let { return File(it).apply { mkdirs() } }
    val home = System.getProperty("user.home")
    val os = System.getProperty("os.name").orEmpty().lowercase()
    val base = when {
        "mac" in os -> File(home, "Library/Application Support/Axer")
        "win" in os -> File(System.getenv("LOCALAPPDATA") ?: File(home, "AppData/Local").path, "Axer")
        else -> File(System.getenv("XDG_DATA_HOME") ?: File(home, ".local/share").path, "axer")
    }
    val cwd = File("").absoluteFile
    val app = cwd.name.replace(Regex("[^A-Za-z0-9._-]"), "_") + "-" +
            cwd.path.hashCode().toUInt().toString(16)
    return File(base, app).apply { mkdirs() }
}
