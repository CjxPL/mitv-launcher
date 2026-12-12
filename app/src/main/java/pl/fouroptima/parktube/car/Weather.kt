package pl.fouroptima.parktube.car

import android.os.SystemClock
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.roundToInt

/** Pogoda do górnego paska panelu. */
data class WeatherInfo(
    val tempC: Int,
    val feelsC: Int,
    val windKmh: Int,
    val code: Int,
    val isDay: Boolean,
    /** Ostrzeżenie (bursztynowe), np. „Możliwa gołoledź”; null, gdy nic groźnego. */
    val warning: String?,
    /** Krótka zapowiedź na najbliższe 2 h, np. „Opady za 25 min”; null, gdy bez zmian. */
    val hint: String?,
) {
    val description: String get() = Weather.describe(code)
    val snow: Boolean get() = code in 71..77 || code in 85..86
    val rain: Boolean get() = code in 51..67 || code in 80..82 || code in 95..99
}

/**
 * Pogoda z Open-Meteo (bez klucza). Wysyłamy tylko pozycję zaokrągloną do ok. 1 km,
 * nie częściej niż co 15 minut albo po przejechaniu ok. 10 km.
 */
object Weather {

    private const val REFRESH_MS = 15 * 60_000L
    private const val RETRY_MS = 2 * 60_000L

    @Volatile var current: WeatherInfo? = null
        private set

    private val executor = Executors.newSingleThreadExecutor()
    @Volatile private var busy = false
    private var lastAttempt = 0L
    private var lastSuccess = 0L
    private var lastLat = 0.0
    private var lastLon = 0.0

    /** Przykład do podglądu bez auta. */
    val demo = WeatherInfo(-1, -5, 18, 71, true, "Możliwa gołoledź", "Śnieg mocniejszy za 25 min")

    /** Wołane przy każdym rysowaniu; pobiera dane tylko wtedy, gdy trzeba. */
    fun update(lat: Double?, lon: Double?) {
        if (lat == null || lon == null || busy) return
        val now = SystemClock.elapsedRealtime()
        val moved = abs(lat - lastLat) > 0.09 || abs(lon - lastLon) > 0.14
        val due = lastSuccess == 0L || now - lastSuccess > REFRESH_MS || moved
        if (!due || (lastAttempt != 0L && now - lastAttempt < RETRY_MS)) return
        busy = true
        lastAttempt = now
        executor.execute {
            try {
                current = fetch(lat, lon)
                lastSuccess = SystemClock.elapsedRealtime()
                lastLat = lat
                lastLon = lon
            } catch (_: Exception) {
                // Brak sieci: zostaje poprzednia pogoda albo pasek bez pogody.
            } finally {
                busy = false
            }
        }
    }

    private fun fetch(lat: Double, lon: Double): WeatherInfo {
        val url = String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f" +
                "&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m,precipitation,is_day" +
                "&minutely_15=precipitation,snowfall&forecast_minutely_15=9&timezone=auto",
            lat, lon,
        )
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 8_000
        conn.readTimeout = 8_000
        conn.setRequestProperty("User-Agent", "ParkTube (github.com/CjxPL/mitv-launcher)")
        val body = try {
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
        val json = JSONObject(body)
        val cur = json.getJSONObject("current")
        val temp = cur.getDouble("temperature_2m")
        val feels = cur.optDouble("apparent_temperature", temp)
        val wind = cur.optDouble("wind_speed_10m", 0.0)
        val code = cur.optInt("weather_code", 0)
        val precipNow = cur.optDouble("precipitation", 0.0)
        val isDay = cur.optInt("is_day", 1) == 1

        val m15 = json.optJSONObject("minutely_15")
        val precip = m15?.optJSONArray("precipitation")
        val snowfall = m15?.optJSONArray("snowfall")
        val slots = precip?.length() ?: 0
        val p = DoubleArray(slots) { precip!!.optDouble(it, 0.0) }
        val s = DoubleArray(slots) { snowfall?.optDouble(it, 0.0) ?: 0.0 }

        return WeatherInfo(
            tempC = temp.roundToInt(),
            feelsC = feels.roundToInt(),
            windKmh = wind.roundToInt(),
            code = code,
            isDay = isDay,
            warning = warning(temp, code, precipNow, wind, p),
            hint = hint(p, s),
        )
    }

    private fun warning(temp: Double, code: Int, precipNow: Double, wind: Double, p: DoubleArray): String? {
        val wet = precipNow > 0.0 || p.take(2).any { it > 0.0 } || code in 51..99
        return when {
            code in 95..99 -> "Burza"
            code in 56..57 || code in 66..67 -> "Marznący deszcz"
            temp in -4.0..2.0 && (wet || code == 45 || code == 48) -> "Możliwa gołoledź"
            code == 45 || code == 48 -> "Mgła"
            wind >= 50.0 -> "Silny wiatr"
            else -> null
        }
    }

    /** Zapowiedź z prognozy co 15 min na 2 h: początek, koniec albo nasilenie opadów. */
    private fun hint(p: DoubleArray, s: DoubleArray): String? {
        if (p.size < 2) return null
        fun minutes(i: Int) = i * 15
        val wetNow = p[0] > 0.05
        val snowAhead = s.any { it > 0.0 }
        val what = if (snowAhead) "Śnieg" else "Deszcz"
        if (!wetNow) {
            val start = (1 until p.size).firstOrNull { p[it] > 0.1 } ?: return null
            return if (snowAhead) "Śnieg za ${minutes(start)} min" else "Opady za ${minutes(start)} min"
        }
        val stronger = (1 until p.size).firstOrNull { p[it] >= p[0] * 2 && p[it] >= 0.3 }
        if (stronger != null) return "$what mocniejszy za ${minutes(stronger)} min"
        val stop = (1 until p.size).firstOrNull { p[it] <= 0.0 }
        if (stop != null) return "Koniec opadów za ${minutes(stop)} min"
        return null
    }

    fun describe(code: Int): String = when (code) {
        0 -> "Bezchmurnie"
        1 -> "Prawie bezchmurnie"
        2 -> "Częściowe zachmurzenie"
        3 -> "Pochmurno"
        45, 48 -> "Mgła"
        51, 53, 55 -> "Mżawka"
        56, 57 -> "Marznąca mżawka"
        61 -> "Lekki deszcz"
        63 -> "Deszcz"
        65 -> "Ulewa"
        66, 67 -> "Marznący deszcz"
        71 -> "Lekki śnieg"
        73 -> "Śnieg"
        75 -> "Intensywny śnieg"
        77 -> "Krupa śnieżna"
        80, 81 -> "Przelotny deszcz"
        82 -> "Ulewa"
        85, 86 -> "Przelotny śnieg"
        95 -> "Burza"
        96, 99 -> "Burza z gradem"
        else -> ""
    }
}
