package pl.fouroptima.parktube.adb

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import pl.fouroptima.parktube.BuildConfig
import pl.fouroptima.parktube.R
import pl.fouroptima.parktube.UpdateActivity

/**
 * Po podmianie aplikacji (aktualizacja) system budzi ten odbiornik. Wyłączamy wtedy
 * debugowanie bezprzewodowe, jeśli to my je włączyliśmy, i pokazujemy powiadomienie,
 * które otwiera ekran „Gotowe”.
 */
class UpdateReceiver : BroadcastReceiver() {

    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (!Updater.finishIfUpdated(ctx)) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel("updates", "Aktualizacje ParkTube", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val open = PendingIntent.getActivity(
            ctx, 0,
            Intent(ctx, UpdateActivity::class.java).putExtra(UpdateActivity.EXTRA_DONE, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = (if (Build.VERSION.SDK_INT >= 26) Notification.Builder(ctx, "updates") else @Suppress("DEPRECATION") Notification.Builder(ctx))
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("ParkTube zaktualizowany do " + BuildConfig.VERSION_NAME)
            .setContentText("Stuknij, żeby zobaczyć, co nowego.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            nm.notify(77, n)
        } catch (_: SecurityException) {
        }
    }
}
