package pl.fouroptima.parktube

import android.content.Context

/** Serwis wideo otwierany w oknie przeglądarki. */
data class Service(
    val id: String,
    val name: String,
    val url: String,
    /** Niektóre serwisy na telefonach odsyłają do własnej aplikacji — im przedstawiamy się jak komputer. */
    val desktop: Boolean,
)

object Services {
    val ALL = listOf(
        Service("youtube", "YouTube", "https://m.youtube.com/", desktop = false),
        Service("netflix", "Netflix", "https://www.netflix.com/browse", desktop = true),
        Service("prime", "Prime Video", "https://www.primevideo.com/", desktop = true),
        Service("disney", "Disney+", "https://www.disneyplus.com/", desktop = true),
        Service("hbomax", "HBO Max", "https://www.hbomax.com/", desktop = true),
        Service("canalplus", "Canal+", "https://www.canalplus.com/pl/", desktop = true),
        Service("skyshowtime", "SkyShowtime", "https://www.skyshowtime.com/pl", desktop = true),
        Service("player", "Player", "https://player.pl/", desktop = false),
        Service("tvp", "TVP VOD", "https://vod.tvp.pl/", desktop = false),
        Service("cda", "CDA", "https://www.cda.pl/", desktop = false),
    )

    /** Wbudowane i dodane przez użytkownika, w kolejności do pokazania. */
    fun all(ctx: Context): List<Service> {
        val custom = CustomServices.list(ctx)
        val pinned = custom.filter { CustomServices.isPinned(ctx, it.id) }
        return pinned + ALL + (custom - pinned.toSet())
    }

    fun byId(ctx: Context, id: String?): Service = all(ctx).firstOrNull { it.id == id } ?: ALL.first()

    fun current(ctx: Context): Service = byId(ctx, Prefs.serviceId(ctx))

    /** Identyfikator przeglądarki: bez znacznika WebView, a dla trybu „komputer" jak Chrome na Linuksie. */
    fun userAgent(defaultUa: String, desktop: Boolean): String {
        if (!desktop) return defaultUa.replace("; wv", "")
        val chrome = Regex("Chrome/[0-9.]+").find(defaultUa)?.value ?: "Chrome/130.0.0.0"
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) $chrome Safari/537.36"
    }
}
