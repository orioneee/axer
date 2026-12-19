package io.github.orioneee.internal.room

import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask

private const val DB_NAME = "axer_database.db"

internal fun getDatabaseBuilder(): RoomDatabase.Builder<AxerDatabase> {
    removeLegacyDatabase()
    return Room.databaseBuilder<AxerDatabase>(
        name = databaseDirectory() + "/" + DB_NAME,
    )
}

/**
 * Application Support/Axer, excluded from backup. Documents is user-visible
 * (Files app / iTunes sharing) and backed up to iCloud, which a debug log is not for.
 */
@OptIn(ExperimentalForeignApi::class)
internal fun databaseDirectory(): String {
    val fileManager = NSFileManager.defaultManager
    val support = fileManager.URLForDirectory(
        directory = NSApplicationSupportDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = true,
        error = null,
    )
    val directory: NSURL = requireNotNull(support?.URLByAppendingPathComponent("Axer"))
    fileManager.createDirectoryAtURL(directory, withIntermediateDirectories = true, attributes = null, error = null)
    directory.setResourceValue(true, forKey = NSURLIsExcludedFromBackupKey, error = null)
    return requireNotNull(directory.path)
}

/** Older versions kept the database in Documents; it is not migrated (debug data). */
@OptIn(ExperimentalForeignApi::class)
private fun removeLegacyDatabase() {
    val fileManager = NSFileManager.defaultManager
    val documents = fileManager.URLForDirectory(
        directory = NSDocumentDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = false,
        error = null,
    )?.path ?: return
    for (suffix in listOf("", "-wal", "-shm")) {
        val path = "$documents/$DB_NAME$suffix"
        if (fileManager.fileExistsAtPath(path)) fileManager.removeItemAtPath(path, error = null)
    }
}
