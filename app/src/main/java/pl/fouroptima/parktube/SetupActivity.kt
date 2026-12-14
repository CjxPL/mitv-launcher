package pl.fouroptima.parktube

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import io.github.muntashirakon.adb.android.AdbMdns
import pl.fouroptima.parktube.adb.AdbManager
import pl.fouroptima.parktube.adb.Installer
import pl.fouroptima.parktube.adb.PairingService
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicInteger

/**
 * Kreator pierwszego uruchomienia: parowanie z debugowaniem bezprzewodowym,
 * połączenie i jednorazowa samoinstalacja z oznaczeniem Google Play.
 * Po tym ParkTube nie potrzebuje już Shizuku ani UnknownAuto.
 */
class SetupActivity : Activity() {

    private lateinit var log: TextView
    private lateinit var codeField: EditText
    private val pairingPort = AtomicInteger(-1)
    private var mdns: AdbMdns? = null
    private var host: InetAddress? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        layout.addView(TextView(this).apply {
            text = "Konfiguracja ParkTube"
            textSize = 22f
        })
        layout.addView(TextView(this).apply {
            text = """
                Robisz to raz na telefonie. Dzięki temu ParkTube sam instaluje się tak,
                by Android Auto go przyjął — bez dodatkowych aplikacji.

                1. Włącz opcje programisty (Ustawienia → O telefonie → 10× w „Wersja systemu”).
                2. Stuknij „Rozpocznij parowanie” niżej. Otworzy się debugowanie bezprzewodowe — włącz je (telefon w Wi-Fi).
                3. Stuknij „Sparuj urządzenie przy pomocy kodu” — pokaże się 6-cyfrowy kod.
                4. NIE wychodząc z tego okna, ściągnij belkę powiadomień i wpisz kod w powiadomieniu ParkTube.
                5. Gdy powiadomienie napisze „Połączono”, wróć tutaj i stuknij „Zainstaluj ParkTube z oznaczeniem Google Play”.

                Jeśli w powiadomieniu nie da się wpisać kodu: Ustawienia → Powiadomienia → Styl powiadomień → „Android”.
                Zapasowo: otwórz ustawienia i ParkTube na podzielonym ekranie i wpisz kod w polu niżej.
            """.trimIndent()
            setPadding(0, pad, 0, pad)
        })

        layout.addView(Button(this).apply {
            text = "Rozpocznij parowanie (kod w powiadomieniu)"
            setOnClickListener { startPairing() }
        })

        codeField = EditText(this).apply {
            hint = "6-cyfrowy kod parowania"
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        layout.addView(codeField)

        layout.addView(Button(this).apply {
            text = "Paruj i połącz"
            setOnClickListener { pairAndConnect() }
        })

        layout.addView(Button(this).apply {
            text = "Zainstaluj ParkTube z oznaczeniem Google Play"
            setOnClickListener { selfInstall() }
        })

        log = TextView(this).apply { setPadding(0, pad, 0, 0) }
        layout.addView(log)

        SystemBars.setContent(this, ScrollView(this).apply { addView(layout) })
        startPairingDiscovery()
    }

    private fun startPairing() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 9)
            append("Zezwól na powiadomienia i stuknij „Rozpocznij parowanie” jeszcze raz.")
            return
        }
        PairingService.start(this)
        append("Czekam na okno parowania… Kod wpiszesz w powiadomieniu.")
        openWirelessDebugging()
    }

    private fun openWirelessDebugging() {
        val tries = listOf(
            "android.settings.ADB_WIRELESS_SETTINGS",
            Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS,
        )
        for (action in tries) {
            try {
                startActivity(Intent(action))
                return
            } catch (_: Exception) {
            }
        }
        append("Nie udało się otworzyć ustawień — wejdź ręcznie w Opcje programisty.")
    }

    /** mDNS podaje port usługi parowania; kod wpisuje użytkownik z okna systemowego. */
    private fun startPairingDiscovery() {
        try {
            mdns = AdbMdns(this, AdbMdns.SERVICE_TYPE_TLS_PAIRING) { hostAddress, port ->
                if (port > 0) {
                    pairingPort.set(port)
                    if (hostAddress != null) host = hostAddress
                    runOnUiThread { append("Znaleziono usługę parowania (port $port). Wpisz kod i stuknij „Paruj i połącz”.") }
                }
            }.also { it.start() }
        } catch (e: Exception) {
            append("Nie udało się uruchomić wykrywania: ${e.message}")
        }
    }

    private fun pairAndConnect() {
        val code = codeField.text.toString().trim()
        if (code.length < 6) {
            append("Wpisz 6-cyfrowy kod z okna parowania.")
            return
        }
        val port = pairingPort.get()
        if (port <= 0) {
            append("Jeszcze nie wykryto portu parowania. Upewnij się, że okno „Sparuj urządzenie” jest otwarte, i chwilę poczekaj.")
            return
        }
        append("Paruję…")
        Thread {
            try {
                val adb = AdbManager.get(this)
                val h = host?.hostAddress ?: "127.0.0.1"
                val paired = adb.pair(h, port, code)
                if (!paired) {
                    append("Parowanie nieudane — sprawdź kod i spróbuj ponownie.")
                    return@Thread
                }
                append("Sparowano. Łączę…")
                val connected = adb.autoConnect(this, 10_000)
                if (connected) {
                    append("✅ Połączono z telefonem. Teraz stuknij „Zainstaluj ParkTube z oznaczeniem Google Play”.")
                } else {
                    append("Sparowano, ale nie udało się połączyć. Upewnij się, że debugowanie bezprzewodowe jest włączone, i spróbuj ponownie.")
                }
            } catch (e: Exception) {
                append("Błąd parowania: ${e.message}")
            }
        }.start()
    }

    private fun selfInstall() {
        append("Przygotowuję instalację…")
        Thread {
            try {
                val adb = AdbManager.get(this)
                if (!adb.isConnected) {
                    val reconnected = adb.autoConnect(this, 10_000)
                    if (!reconnected) {
                        append("Brak połączenia. Najpierw sparuj i połącz (debugowanie bezprzewodowe włączone).")
                        return@Thread
                    }
                }
                // Raz: zgoda na samodzielne włączanie debugowania przy przyszłych aktualizacjach.
                if (pl.fouroptima.parktube.adb.Updater.grantSecureSettings(this, adb)) {
                    append("Automatyczne aktualizacje: włączone.")
                } else {
                    append("Automatyczne aktualizacje: telefon nie pozwolił (na Xiaomi włącz „Debugowanie USB (ustawienia zabezpieczeń)”). Aktualizacja nadal zadziała, ale debugowanie trzeba będzie włączać ręcznie.")
                }
                Installer.stageOwnApk(this)
                val out = Installer.installStaged(this, adb)
                append("Polecenie wysłane. Potwierdź okno instalacji na telefonie.")
                if (out.isNotBlank()) append(out.trim())
            } catch (e: Exception) {
                append("Błąd instalacji: ${e.message}")
            }
        }.start()
    }

    override fun onResume() {
        super.onResume()
        // Po powrocie z okna instalacji sprawdź, czy się udało.
        if (Installer.isPlayAttributed(this, packageName)) {
            append("✅ Gotowe: ParkTube jest zainstalowany z oznaczeniem Google Play. Android Auto go przyjmie.\n" +
                "Możesz teraz wyłączyć debugowanie bezprzewodowe.")
        }
    }

    override fun onDestroy() {
        try {
            mdns?.stop()
        } catch (_: Exception) {
        }
        super.onDestroy()
    }

    private fun append(line: String) = runOnUiThread {
        log.text = (if (log.text.isNullOrEmpty()) "" else log.text.toString() + "\n") + line
    }
}
