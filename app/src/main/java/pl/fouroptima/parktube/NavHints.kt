package pl.fouroptima.parktube

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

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

/**
 * Czyta wyłącznie trwające powiadomienie nawigacji Map Google (następny skręt, odległość, przyjazd).
 * Innych powiadomień nie dotyka i niczego nie wysyła poza telefon.
 */
class NavListener : NotificationListenerService() {

    override fun onListenerConnected() {
        try {
            activeNotifications?.forEach { read(it) }
        } catch (_: Exception) {
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        read(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (sbn.packageName == NavHints.MAPS && sbn.isOngoing) NavHints.current = null
    }

    private fun read(sbn: StatusBarNotification) {
        if (sbn.packageName != NavHints.MAPS || !sbn.isOngoing) return
        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val sub = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()
        NavHints.lastRaw = "$title | $text | $sub"
        if (title.isEmpty() && text.isEmpty()) return
        val icon = try {
            sbn.notification.getLargeIcon()?.loadDrawable(this)?.let { drawable ->
                val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
                drawable.setBounds(0, 0, 96, 96)
                drawable.draw(Canvas(bitmap))
                bitmap
            }
        } catch (_: Exception) {
            null
        }
        NavHints.current = NavHint(title, text, sub, icon)
    }
}
