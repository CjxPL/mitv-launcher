package pl.fouroptima.parktube.adb

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import org.json.JSONObject
import pl.fouroptima.parktube.BuildConfig
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Aktualizacja jednym stuknięciem: sprawdza wersję w wydaniu na GitHubie, pobiera APK,
 * sam włącza i wyłącza debugowanie bezprzewodowe (gdy ma uprawnienie WRITE_SECURE_SETTINGS
 * nadane raz przez ADB) i instaluje z oznaczeniem Google Play.
 */
object Updater {

    private const val BASE = "https://github.com/CjxPL/mitv-launcher/releases/download/parktube-latest/"
    private const val PREFS = "parktube_update"
    private const val KEY_PENDING = "pending_code"
    private const val KEY_DISABLE_AFTER = "disable_after"
    private const val KEY_SKIP_GRANT = "skip_grant"
    private const val KEY_LAST = "last_check_json"
    private const val ADB_WIFI = "adb_wifi_enabled"

    data class Release(val code: Int, val name: String, val notes: List<String>) {
        val newer: Boolean get() = code > BuildConfig.VERSION_CODE
    }

    // ---------- Sprawdzanie i pobieranie ----------

    /** Pobiera opis najnowszej wersji. Rzuca wyjątek, gdy brak sieci. */
    fun check(ctx: Context): Release {
        val body = get(BASE + "version.json").bufferedReader().use { it.readText() }
        prefs(ctx).edit().putString(KEY_LAST, body).apply()
        return parse(body)
    }

    /** Ostatni znany wynik sprawdzenia (bez sieci). */
    fun cached(ctx: Context): Release? =
        prefs(ctx).getString(KEY_LAST, null)?.let { runCatching { parse(it) }.getOrNull() }

    private fun parse(body: String): Release {
        val j = JSONObject(body)
        val arr = j.optJSONArray("notes")
        val notes = (0 until (arr?.length() ?: 0)).map { arr!!.getString(it) }.filter { it.isNotBlank() }
        return Release(j.getInt("versionCode"), j.getString("versionName"), notes)
    }

    /** Pobiera APK do pliku, który udostępnia ApkProvider. progress: 0..1. */
    fun download(ctx: Context, progress: (Float) -> Unit): File {
        val target = Installer.stagedFile(ctx)
        val tmp = File(target.path + ".part")
        val conn = open(BASE + "ParkTube.apk")
        try {
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) progress(done.toFloat() / total)
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
        if (tmp.length() < 100_000) throw IllegalStateException("Pobrany plik jest za mały")
        tmp.renameTo(target)
        return target
    }

    private fun get(url: String) = open(url).inputStream

    private fun open(url: String): HttpURLConnection {
        var u = URL(url)
        repeat(5) {
            val c = u.openConnection() as HttpURLConnection
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", "ParkTube/" + BuildConfig.VERSION_NAME)
            val code = c.responseCode
            if (code in 300..399) {
                u = URL(u, c.getHeaderField("Location"))
                c.disconnect()
            } else if (code == 200) {
                return c
            } else {
                c.disconnect()
                throw IllegalStateException("Serwer odpowiedział kodem $code")
            }
        }
        throw IllegalStateException("Za dużo przekierowań")
    }

    // ---------- Debugowanie bezprzewodowe ----------

    fun hasSecureSettings(ctx: Context): Boolean =
        ctx.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    fun wirelessDebuggingOn(ctx: Context): Boolean =
        Settings.Global.getInt(ctx.contentResolver, ADB_WIFI, 0) == 1

    /** Włącza albo wyłącza debugowanie bezprzewodowe. Zwraca false bez uprawnienia. */
    fun setWirelessDebugging(ctx: Context, on: Boolean): Boolean = try {
        if (!hasSecureSettings(ctx)) false
        else Settings.Global.putInt(ctx.contentResolver, ADB_WIFI, if (on) 1 else 0)
    } catch (_: Exception) {
        false
    }

    /**
     * Prosi powłokę ADB o nadanie uprawnienia do włączania debugowania.
     * Na Xiaomi bez „Debugowanie USB (ustawienia zabezpieczeń)” system odmawia.
     */
    fun grantSecureSettings(ctx: Context, adb: AdbManager): Boolean {
        if (hasSecureSettings(ctx)) return true
        try {
            adb.runCommand("pm grant ${ctx.packageName} android.permission.WRITE_SECURE_SETTINGS", 8_000)
        } catch (_: Exception) {
        }
        return hasSecureSettings(ctx)
    }

    // ---------- Stan między instalacją a ponownym uruchomieniem ----------

    fun markPending(ctx: Context, code: Int, disableAfter: Boolean) =
        prefs(ctx).edit().putInt(KEY_PENDING, code).putBoolean(KEY_DISABLE_AFTER, disableAfter).apply()

    fun pendingCode(ctx: Context): Int = prefs(ctx).getInt(KEY_PENDING, 0)

    /** Wołane po aktualizacji: wyłącza debugowanie, jeśli to my je włączyliśmy. Zwraca true, gdy zakończono aktualizację. */
    fun finishIfUpdated(ctx: Context): Boolean {
        val pending = pendingCode(ctx)
        if (pending == 0 || BuildConfig.VERSION_CODE < pending) return false
        if (prefs(ctx).getBoolean(KEY_DISABLE_AFTER, false)) setWirelessDebugging(ctx, false)
        prefs(ctx).edit().remove(KEY_PENDING).remove(KEY_DISABLE_AFTER).apply()
        return true
    }

    fun skipGrant(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_SKIP_GRANT, false)
    fun setSkipGrant(ctx: Context, skip: Boolean) = prefs(ctx).edit().putBoolean(KEY_SKIP_GRANT, skip).apply()

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
