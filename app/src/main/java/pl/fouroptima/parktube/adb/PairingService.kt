package pl.fouroptima.parktube.adb

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import io.github.muntashirakon.adb.android.AdbMdns
import pl.fouroptima.parktube.R
import pl.fouroptima.parktube.SetupActivity
import java.net.InetAddress

/**
 * Parowanie z debugowaniem bezprzewodowym bez wychodzenia z ustawień.
 *
 * Okno „Sparuj urządzenie przy pomocy kodu” zamyka się, gdy przełączysz aplikację,
 * więc kod wpisuje się w powiadomieniu (jak w Shizuku). Usługa działa na pierwszym
 * planie, żeby system nie zatrzymał wykrywania w tle.
 */
class PairingService : Service() {

    companion object {
        private const val CHANNEL = "pairing"
        private const val NOTIF_ID = 42
        private const val ACTION_START = "start"
        private const val ACTION_CODE = "code"
        private const val ACTION_STOP = "stop"
        private const val KEY_CODE = "pairing_code"

        fun start(ctx: Context) {
            val i = Intent(ctx, PairingService::class.java).setAction(ACTION_START)
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
        }
    }

    private var mdns: AdbMdns? = null
    @Volatile private var port = -1
    @Volatile private var host: InetAddress? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                ensureChannel()
                goForeground(searching())
                startDiscovery()
            }
            ACTION_CODE -> {
                val code = RemoteInput.getResultsFromIntent(intent)
                    ?.getCharSequence(KEY_CODE)?.toString()?.trim().orEmpty()
                pair(code)
            }
            ACTION_STOP -> stopAll()
        }
        return START_NOT_STICKY
    }

    private fun startDiscovery() {
        if (mdns != null) return
        mdns = AdbMdns(this, AdbMdns.SERVICE_TYPE_TLS_PAIRING) { h, p ->
            if (p > 0) {
                port = p
                if (h != null) host = h
                notify(askForCode())
            }
        }.also { it.start() }
    }

    private fun pair(code: String) {
        if (code.length < 6) {
            notify(askForCode("Kod ma 6 cyfr — wpisz ponownie."))
            return
        }
        val p = port
        if (p <= 0) {
            notify(searching("Nie widać okna parowania. Otwórz „Sparuj urządzenie przy pomocy kodu”."))
            return
        }
        notify(simple("Paruję…", ongoing = true))
        Thread {
            try {
                val adb = AdbManager.get(this)
                val ok = adb.pair(host?.hostAddress ?: "127.0.0.1", p, code)
                if (!ok) {
                    notify(askForCode("Parowanie nieudane — sprawdź kod."))
                    return@Thread
                }
                val connected = adb.autoConnect(this, 15_000)
                if (connected) {
                    finish("✅ Połączono. Wróć do ParkTube i stuknij „Zainstaluj”.")
                } else {
                    finish("Sparowano, ale bez połączenia. Wróć do ParkTube i spróbuj „Zainstaluj” — połączy się ponownie.")
                }
            } catch (e: Exception) {
                notify(askForCode("Błąd: ${e.message}"))
            }
        }.start()
    }

    private fun finish(text: String) {
        try { mdns?.stop() } catch (_: Exception) {}
        mdns = null
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_DETACH) else @Suppress("DEPRECATION") stopForeground(false)
        notify(simple(text, ongoing = false))
        stopSelf()
    }

    private fun stopAll() {
        try { mdns?.stop() } catch (_: Exception) {}
        mdns = null
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true)
        stopSelf()
    }

    override fun onDestroy() {
        try { mdns?.stop() } catch (_: Exception) {}
        super.onDestroy()
    }

    // ---------- powiadomienia ----------

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "Parowanie ParkTube", NotificationManager.IMPORTANCE_HIGH)
            )
        }
    }

    private fun builder(): Notification.Builder =
        (if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL) else @Suppress("DEPRECATION") Notification.Builder(this))
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("ParkTube — parowanie")
            .setContentIntent(openSetup())

    private fun searching(extra: String? = null): Notification =
        builder()
            .setContentText(extra ?: "Otwórz „Sparuj urządzenie przy pomocy kodu” w debugowaniu bezprzewodowym.")
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Anuluj", stopIntent()).build())
            .build()

    private fun askForCode(extra: String? = null): Notification {
        val input = RemoteInput.Builder(KEY_CODE).setLabel("Kod parowania (6 cyfr)").build()
        val reply = PendingIntent.getService(
            this, 1,
            Intent(this, PairingService::class.java).setAction(ACTION_CODE),
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0),
        )
        val action = Notification.Action.Builder(null, "Wpisz kod", reply).addRemoteInput(input).build()
        return builder()
            .setContentText(extra ?: "Znaleziono okno parowania. Rozwiń powiadomienie i wpisz kod.")
            .setOngoing(true)
            .addAction(action)
            .addAction(Notification.Action.Builder(null, "Anuluj", stopIntent()).build())
            .build()
    }

    private fun simple(text: String, ongoing: Boolean): Notification =
        builder().setContentText(text).setStyle(Notification.BigTextStyle().bigText(text)).setOngoing(ongoing).setAutoCancel(!ongoing).build()

    private fun goForeground(n: Notification) {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    private fun notify(n: Notification) {
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, n)
    }

    private fun openSetup(): PendingIntent = PendingIntent.getActivity(
        this, 2, Intent(this, SetupActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun stopIntent(): PendingIntent = PendingIntent.getService(
        this, 3, Intent(this, PairingService::class.java).setAction(ACTION_STOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
