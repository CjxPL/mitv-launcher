package pl.fouroptima.parktube

import android.content.Context

object Prefs {
    private const val FILE = "parktube"
    private const val KEY_AUDIO = "audio_while_driving"

    fun audioWhileDriving(ctx: Context): Boolean =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_AUDIO, false)

    private const val KEY_SERVICE = "service_id"

    fun serviceId(ctx: Context): String? =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY_SERVICE, null)

    fun setServiceId(ctx: Context, id: String) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY_SERVICE, id).apply()
    }

    fun setAudioWhileDriving(ctx: Context, value: Boolean) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY_AUDIO, value).apply()
    }

    private const val KEY_TRIP_PANEL = "trip_panel"

    /** W czasie jazdy: panel podróży (domyślnie) albo tapeta. */
    fun tripPanel(ctx: Context): Boolean =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_TRIP_PANEL, true)

    fun setTripPanel(ctx: Context, value: Boolean) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY_TRIP_PANEL, value).apply()
    }

    private const val KEY_DRIVE_MODE = "drive_mode"
    val DRIVE_MODES = listOf("eco", "normal", "sport")

    fun driveMode(ctx: Context): String =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY_DRIVE_MODE, "normal") ?: "normal"

    /** Przełącza Eco → Normal → Sport → Eco i zwraca nowy tryb. */
    fun nextDriveMode(ctx: Context): String {
        val next = DRIVE_MODES[(DRIVE_MODES.indexOf(driveMode(ctx)) + 1) % DRIVE_MODES.size]
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY_DRIVE_MODE, next).apply()
        return next
    }

    fun setDriveMode(ctx: Context, mode: String) {
        if (mode in DRIVE_MODES) ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY_DRIVE_MODE, mode).apply()
    }

    fun driveModeName(mode: String): String = when (mode) { "eco" -> "Eco"; "sport" -> "Sport"; else -> "Normal" }

    private const val KEY_SOUND = "sound"
    private const val KEY_SOUND_VOLUME = "sound_volume"
    private val SOUNDS = listOf("off", "fighter")

    /** Dźwięk przyspieszenia w trybie Sport: off albo fighter. */
    fun sound(ctx: Context): String =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY_SOUND, "off") ?: "off"

    fun nextSound(ctx: Context): String {
        val next = SOUNDS[(SOUNDS.indexOf(sound(ctx)) + 1) % SOUNDS.size]
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY_SOUND, next).apply()
        return next
    }

    fun soundName(sound: String): String = if (sound == "fighter") "Myśliwiec" else "Wyłączony"

    fun soundVolume(ctx: Context): Int =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getInt(KEY_SOUND_VOLUME, 40)

    fun setSoundVolume(ctx: Context, value: Int) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putInt(KEY_SOUND_VOLUME, value).apply()
    }

    private const val KEY_MAP_WINDOW = "map_window"

    /** Prawy przyrząd panelu: okno mapy (domyślnie) albo horyzont wysokości. */
    fun mapWindow(ctx: Context): Boolean =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_MAP_WINDOW, true)

    fun setMapWindow(ctx: Context, value: Boolean) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY_MAP_WINDOW, value).apply()
    }
}
