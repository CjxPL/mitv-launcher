package pl.fouroptima.parktube.car

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.SystemClock
import android.util.LruCache
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Kafelki mapy OpenStreetMap do okna mapy w panelu podróży.
 * Pobierane w tle, trzymane w pamięci i w pamięci podręcznej aplikacji na telefonie.
 */
class MapTiles(context: Context) {

    private val dir = File(context.cacheDir, "tiles").apply { mkdirs() }
    private val memory = LruCache<String, Bitmap>(40)
    private val pending = Collections.synchronizedSet(HashSet<String>())
    private val failed = ConcurrentHashMap<String, Long>()
    private val pool = Executors.newFixedThreadPool(2)

    /** Zwraca kafelek, jeśli jest gotowy; inaczej zleca pobranie i zwraca null. */
    fun get(z: Int, x: Int, y: Int): Bitmap? {
        val size = 1 shl z
        if (y < 0 || y >= size) return null
        val wx = ((x % size) + size) % size
        val key = "${z}_${wx}_$y"
        memory.get(key)?.let { return it }
        val failedAt = failed[key]
        if (failedAt != null && SystemClock.elapsedRealtime() - failedAt < 30_000L) return null
        if (pending.add(key)) {
            pool.execute {
                try {
                    val bitmap = load(key, z, wx, y)
                    if (bitmap != null) {
                        memory.put(key, bitmap)
                        failed.remove(key)
                    } else {
                        failed[key] = SystemClock.elapsedRealtime()
                    }
                } finally {
                    pending.remove(key)
                }
            }
        }
        return null
    }

    private fun load(key: String, z: Int, x: Int, y: Int): Bitmap? {
        val file = File(dir, "$key.png")
        val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
        if (file.exists()) {
            BitmapFactory.decodeFile(file.path, options)?.let { return it }
        }
        return try {
            val conn = URL("https://tile.openstreetmap.org/$z/$x/$y.png").openConnection() as HttpURLConnection
            conn.connectTimeout = 8_000
            conn.readTimeout = 8_000
            // Zasady OpenStreetMap wymagają, żeby aplikacja się przedstawiła.
            conn.setRequestProperty("User-Agent", "ParkTube (github.com/CjxPL/mitv-launcher)")
            val bytes = conn.inputStream.use { it.readBytes() }
            conn.disconnect()
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            if (bitmap != null) file.writeBytes(bytes)
            bitmap
        } catch (_: Exception) {
            null
        }
    }
}
