package pl.fouroptima.parktube.adb

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import pl.fouroptima.parktube.BuildConfig
import java.io.File

/**
 * Udostępnia systemowemu instalatorowi plik APK do zainstalowania,
 * jako content://<applicationId>.apk/install.apk. Własny provider (zamiast
 * androidx FileProvider) nie wymaga dodatkowych plików konfiguracyjnych.
 */
class ApkProvider : ContentProvider() {

    companion object {
        val AUTHORITY = BuildConfig.APPLICATION_ID + ".apk"
        const val NAME = "install.apk"
        fun uri(): Uri = Uri.Builder().scheme("content").authority(AUTHORITY).path(NAME).build()
        fun file(ctx: android.content.Context): File = File(ctx.cacheDir, NAME)
    }

    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor =
        ParcelFileDescriptor.open(file(context!!), ParcelFileDescriptor.MODE_READ_ONLY)

    override fun getType(uri: Uri): String = "application/vnd.android.package-archive"

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        val f = file(context!!)
        val cols = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val cursor = MatrixCursor(cols)
        val row = cursor.newRow()
        for (c in cols) when (c) {
            OpenableColumns.DISPLAY_NAME -> row.add(NAME)
            OpenableColumns.SIZE -> row.add(f.length())
        }
        return cursor
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
