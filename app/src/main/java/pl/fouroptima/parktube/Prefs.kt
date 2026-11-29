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
}
