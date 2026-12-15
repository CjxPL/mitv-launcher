package pl.fouroptima.parktube

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** Serwisy dodane przez użytkownika: nazwa i adres strony, zapisane w telefonie. */
object CustomServices {

    private const val FILE = "parktube_custom_services"
    private const val KEY = "list"
    const val PREFIX = "c_"

    fun isCustom(id: String): Boolean = id.startsWith(PREFIX)

    fun list(ctx: Context): List<Service> {
        val raw = prefs(ctx).getString(KEY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Service(o.getString("id"), o.getString("name"), o.getString("url"), desktop = o.optBoolean("desktop", true))
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Zamienia wpisany adres („pluto.tv”) na pełny adres strony albo null, gdy to nie adres. */
    fun normalizeUrl(input: String): String? {
        var t = input.trim()
        if (t.isEmpty() || t.contains(' ')) return null
        if (!t.startsWith("http://") && !t.startsWith("https://")) t = "https://$t"
        val host = Uri.parse(t).host ?: return null
        if (!host.contains('.') || host.endsWith('.')) return null
        return t
    }

    /** Podpowiedź nazwy z adresu: „pluto.tv” → „Pluto”, „www.arte.tv” → „Arte”. */
    fun suggestName(url: String): String {
        val host = Uri.parse(url).host ?: return ""
        val parts = host.removePrefix("www.").removePrefix("m.").split('.')
        val core = if (parts.size >= 2) parts[parts.size - 2] else parts.first()
        return core.replaceFirstChar { it.titlecase(Locale("pl", "PL")) }
    }

    fun add(ctx: Context, name: String, url: String): Service {
        val host = Uri.parse(url).host.orEmpty().lowercase(Locale.ROOT)
        var id = PREFIX + host.replace(Regex("[^a-z0-9]"), "_")
        val existing = list(ctx)
        var n = 2
        while (existing.any { it.id == id }) id = PREFIX + host.replace(Regex("[^a-z0-9]"), "_") + "_" + n++
        val service = Service(id, name.trim().ifEmpty { suggestName(url) }, url, desktop = true)
        save(ctx, existing + service)
        return service
    }

    fun rename(ctx: Context, id: String, name: String) {
        if (name.isBlank()) return
        save(ctx, list(ctx).map { if (it.id == id) it.copy(name = name.trim()) else it })
    }

    fun remove(ctx: Context, id: String) {
        save(ctx, list(ctx).filterNot { it.id == id })
        setPinned(ctx, id, false)
        if (Prefs.serviceId(ctx) == id) Prefs.setServiceId(ctx, Services.ALL.first().id)
    }

    /** „Na początek siatki”: przypięte serwisy stoją przed wbudowanymi. */
    fun isPinned(ctx: Context, id: String): Boolean = prefs(ctx).getBoolean("pin_$id", false)

    fun setPinned(ctx: Context, id: String, pinned: Boolean) {
        prefs(ctx).edit().putBoolean("pin_$id", pinned).apply()
    }

    private fun save(ctx: Context, items: List<Service>) {
        val arr = JSONArray()
        items.forEach {
            arr.put(JSONObject().put("id", it.id).put("name", it.name).put("url", it.url).put("desktop", it.desktop))
        }
        prefs(ctx).edit().putString(KEY, arr.toString()).apply()
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}
