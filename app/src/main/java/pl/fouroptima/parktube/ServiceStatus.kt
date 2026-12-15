package pl.fouroptima.parktube

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Czy jesteś zalogowany do serwisu.
 *
 * Pewnie da się to sprawdzić tylko tam, gdzie znamy ciasteczko logowania (YouTube, Netflix).
 * Dla pozostałych pokazujemy datę, kiedy ostatnio logowałeś się w ParkTube.
 */
object ServiceStatus {

    enum class State { LOGGED_IN, LOGGED_OUT, UNKNOWN }

    /** Adres strony i nazwy ciasteczek, które istnieją tylko po zalogowaniu. */
    private val markers = mapOf(
        "youtube" to ("https://www.youtube.com" to listOf("SAPISID", "__Secure-3PAPISID")),
        "netflix" to ("https://www.netflix.com" to listOf("NetflixId")),
    )

    private const val FILE = "parktube"

    fun hasMarker(service: Service): Boolean = service.id in markers

    /** Dla serwisów bez znanego ciasteczka: odpowiedź użytkownika po wyjściu z okna logowania. */
    fun setConfirmed(ctx: Context, id: String, loggedIn: Boolean) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putBoolean("confirmed_$id", loggedIn).apply()
    }

    fun state(ctx: Context, service: Service): State {
        val known = markers[service.id]
        if (known == null) {
            val prefs = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            val key = "confirmed_" + service.id
            return when {
                !prefs.contains(key) -> State.UNKNOWN
                prefs.getBoolean(key, false) -> State.LOGGED_IN
                else -> State.LOGGED_OUT
            }
        }
        val (url, names) = known
        val cookies = try { CookieManager.getInstance().getCookie(url) } catch (_: Exception) { null }
            ?: return State.LOGGED_OUT
        val present = cookies.split(";").map { it.trim().substringBefore("=") }.toSet()
        return if (names.any { it in present }) State.LOGGED_IN else State.LOGGED_OUT
    }

    fun markLoginVisit(ctx: Context, id: String) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putLong("login_at_$id", System.currentTimeMillis()).apply()
    }

    fun lastLoginVisit(ctx: Context, id: String): Long =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getLong("login_at_$id", 0L)

    /** Tekst i kolor statusu do listy na telefonie. */
    fun label(ctx: Context, service: Service): Pair<String, Int> {
        val last = lastLoginVisit(ctx, service.id)
        return when (state(ctx, service)) {
            State.LOGGED_IN -> (if (hasMarker(service)) "Zalogowano" else "Zalogowano (potwierdzone przez Ciebie)") to 0xFF3DDC97.toInt()
            State.LOGGED_OUT -> "Nie zalogowano" to 0xFFFFB547.toInt()
            State.UNKNOWN -> if (last > 0) {
                "Logowano " + SimpleDateFormat("dd.MM.yyyy", Locale("pl", "PL")).format(Date(last)) to 0xFF8A94A6.toInt()
            } else {
                "Jeszcze nie logowano" to 0xFF8A94A6.toInt()
            }
        }
    }

    /** Kolejność w aucie: najpierw zalogowane, potem te, do których się logowałeś, potem reszta. */
    fun sortedForCar(ctx: Context): List<Service> =
        Services.all(ctx).sortedBy { s ->
            when {
                CustomServices.isPinned(ctx, s.id) -> -1
                state(ctx, s) == State.LOGGED_IN -> 0
                state(ctx, s) == State.UNKNOWN && lastLoginVisit(ctx, s.id) > 0 -> 1
                else -> 2
            }
        }
}

/**
 * Ikony serwisów: oficjalna ikona strony (favicon), pobierana raz i trzymana w pamięci telefonu.
 * ParkTube jej nie rysuje ani nie dołącza do aplikacji — pokazuje to, co udostępnia sam serwis,
 * tak jak zakładki w przeglądarce.
 */
object ServiceIcons {
    private val executor = Executors.newFixedThreadPool(3)
    private val main = Handler(Looper.getMainLooper())

    private fun file(ctx: Context, id: String) = File(File(ctx.filesDir, "icons").apply { mkdirs() }, "$id.png")

    fun cached(ctx: Context, service: Service): Bitmap? {
        val f = file(ctx, service.id)
        return if (f.exists()) BitmapFactory.decodeFile(f.path) else null
    }

    /** Pobiera ikonę strony bez zapisywania (podgląd przy dodawaniu serwisu). */
    fun loadUncached(ctx: Context, service: Service, onReady: (Bitmap) -> Unit) {
        executor.execute {
            val host = Uri.parse(service.url).host ?: return@execute
            val bmp = try {
                val conn = URL("https://www.google.com/s2/favicons?sz=128&domain=" + host)
                    .openConnection() as HttpURLConnection
                conn.connectTimeout = 8_000
                conn.readTimeout = 8_000
                val bytes = conn.inputStream.use { it.readBytes() }
                conn.disconnect()
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } catch (_: Exception) {
                null
            }
            if (bmp != null) main.post { onReady(bmp) }
        }
    }

    /** Zwraca ikonę z pamięci albo pobiera ją w tle i oddaje przez [onReady] na głównym wątku. */
    fun load(ctx: Context, service: Service, onReady: (Bitmap) -> Unit) {
        cached(ctx, service)?.let { onReady(it); return }
        val app = ctx.applicationContext
        executor.execute {
            val host = Uri.parse(service.url).host ?: return@execute
            val bmp = try {
                val conn = URL("https://www.google.com/s2/favicons?sz=128&domain=" + host)
                    .openConnection() as HttpURLConnection
                conn.connectTimeout = 8_000
                conn.readTimeout = 8_000
                val bytes = conn.inputStream.use { it.readBytes() }
                conn.disconnect()
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.also {
                    file(app, service.id).writeBytes(bytes)
                }
            } catch (_: Exception) {
                null
            }
            if (bmp != null) main.post { onReady(bmp) }
        }
    }
}
