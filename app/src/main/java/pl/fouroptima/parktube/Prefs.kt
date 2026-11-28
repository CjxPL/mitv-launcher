package pl.fouroptima.parktube

import android.content.Context

object Prefs {
    private const val FILE = "parktube"
    private const val KEY_AUDIO = "audio_while_driving"

    fun audioWhileDriving(ctx: Context): Boolean =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_AUDIO, false)

    fun setAudioWhileDriving(ctx: Context, value: Boolean) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY_AUDIO, value).apply()
    }
}
