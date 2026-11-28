package pl.fouroptima.parktube.car

import android.app.WallpaperManager
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Environment
import java.io.File

/**
 * Tło pokazywane na ekranie auta w czasie jazdy.
 * Kolejność: własny obraz wybrany w aplikacji → tapeta telefonu → brak (czarny ekran).
 */
object DriveBackground {

    const val CUSTOM_FILE = "drive_background.img"

    fun customFile(context: Context): File = File(context.filesDir, CUSTOM_FILE)

    fun load(context: Context, width: Int, height: Int): Drawable? =
        loadCustom(context, width, height) ?: loadWallpaper(context)

    private fun loadCustom(context: Context, width: Int, height: Int): Drawable? {
        val file = customFile(context)
        if (!file.exists()) return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            var sample = 1
            val targetW = if (width > 0) width else 1920
            val targetH = if (height > 0) height else 1080
            while (bounds.outWidth / (sample * 2) >= targetW && bounds.outHeight / (sample * 2) >= targetH) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(file.path, opts)?.let { BitmapDrawable(context.resources, it) }
        } catch (_: Throwable) {
            null
        }
    }

    /** Tapetę telefonu system udostępnia tylko aplikacjom z dostępem do wszystkich plików. */
    private fun loadWallpaper(context: Context): Drawable? {
        if (!canReadWallpaper()) return null
        return try {
            WallpaperManager.getInstance(context).drawable
        } catch (_: Throwable) {
            null
        }
    }

    fun canReadWallpaper(): Boolean =
        Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager()
}
