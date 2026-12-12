package pl.fouroptima.parktube

import android.content.Context
import android.graphics.Bitmap
import android.provider.Settings

/** Wskazówka nawigacji odczytana z powiadomienia Map Google. */
class NavHint(val title: String, val text: String, val eta: String, val icon: Bitmap?)

object NavHints {
    const val MAPS = "com.google.android.apps.maps"

    @Volatile var current: NavHint? = null
    /** Surowa treść ostatniego powiadomienia, pokazywana na telefonie do sprawdzenia, co przychodzi. */
    @Volatile var lastRaw: String = ""

    fun accessGranted(ctx: Context): Boolean =
        Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners")
            ?.contains(ctx.packageName) == true
}

