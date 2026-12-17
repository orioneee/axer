package io.github.orioneee.internal

import io.github.orioneee.internal.storage.kv.StorageMonitor

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri

/**
 * Captures the application context before any `androidx.startup` initializer
 * runs (it is declared with a high `android:initOrder`; providers with a higher
 * order are created first). Does no other work, so it adds no startup cost.
 */
internal class AxerContextProvider : ContentProvider() {
    override fun onCreate(): Boolean {
        context?.let(AxerAppContext::init)
        // Watch SharedPreferences from the start, so the Storage tab's history has the app's
        // first writes too. Only launches a background coroutine.
        StorageMonitor.start()
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0
}
