package pl.fouroptima.parktube.car

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import pl.fouroptima.parktube.Prefs
import java.util.Random
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Dźwięk przyspieszenia w trybie Sport: silnik myśliwca, w całości syntetyzowany w telefonie
 * (szum przez filtry + gwizd turbiny), bez żadnych nagrań. Głośność i „dopalacz” zależą od
 * przyspieszenia do przodu i prędkości. Na postoju jest cisza, żeby nie zagłuszać wideo.
 *
 * Nie prosimy o fokus audio: dźwięk miesza się z muzyką zamiast ją przerywać.
 */
class SoundEngine(private val context: Context, private val tracker: TripTracker) {

    private companion object {
        const val RATE = 22_050
        const val CHUNK = 1024
    }

    @Volatile private var running = false
    private var thread: Thread? = null

    fun start() {
        if (running) return
        running = true
        thread = Thread({ loop() }, "ParkTubeSound").also { it.start() }
    }

    fun stop() {
        running = false
        try { thread?.join(500) } catch (_: InterruptedException) { }
        thread = null
    }

    private fun loop() {
        val track = try {
            val minBuf = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(max(minBuf, CHUNK * 4))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (_: Exception) {
            return
        }

        val buf = ShortArray(CHUNK)
        val rnd = Random()
        var playing = false
        var level = 0f      // 0 = cisza, 1 = pełny ciąg
        var lpRoar = 0f
        var lpSub = 0f
        var lpHiss = 0f
        var crackle = 0.5f
        var phase = 0.0
        val attack = 1f / (0.15f * RATE)
        val release = 1f / (0.6f * RATE)

        try {
            while (running) {
                val enabled = Prefs.driveMode(context) == "sport" && Prefs.sound(context) == "fighter"
                val target = if (enabled && tracker.liveMoving) {
                    (0.10f + 0.15f * min(tracker.liveSpeed / 30f, 1f) + tracker.liveAccelG / 0.35f).coerceIn(0f, 1f)
                } else 0f

                if (target == 0f && level < 0.002f) {
                    if (playing) {
                        track.pause()
                        track.flush()
                        playing = false
                    }
                    level = 0f
                    Thread.sleep(100)
                    continue
                }
                if (!playing) {
                    track.play()
                    playing = true
                }
                val volume = Prefs.soundVolume(context) / 100f

                for (i in 0 until CHUNK) {
                    level += (target - level) * (if (target > level) attack else release)
                    val white = rnd.nextFloat() * 2f - 1f
                    lpRoar += (white - lpRoar) * 0.12f     // ok. 450 Hz
                    lpSub += (white - lpSub) * 0.012f      // ok. 40 Hz
                    lpHiss += (white - lpHiss) * 0.35f     // ok. 1,5 kHz
                    val roar = lpRoar - lpSub
                    val hiss = white - lpHiss
                    // Dopalacz włącza się przy mocnym przyspieszeniu: głośniej i z trzaskiem.
                    val burner = ((level - 0.7f) / 0.15f).coerceIn(0f, 1f)
                    crackle += (abs(rnd.nextFloat() * 2f - 1f) - crackle) * 0.004f
                    val rattle = 1f + burner * (crackle - 0.5f) * 6f
                    phase += 2.0 * Math.PI * (1500.0 + 3500.0 * level) / RATE
                    if (phase > 2.0 * Math.PI) phase -= 2.0 * Math.PI
                    val whine = sin(phase).toFloat() * 0.10f * (1f - 0.6f * burner)
                    val mixed = roar * 5.5f * level * rattle +
                        hiss * 0.35f * level * level * (1f + burner) +
                        whine * level
                    val out = tanh(1.6f * mixed) * volume * 30_000f
                    buf[i] = out.toInt().coerceIn(-32_768, 32_767).toShort()
                }
                track.write(buf, 0, CHUNK)
            }
        } catch (_: Exception) {
        } finally {
            try { track.release() } catch (_: Exception) { }
        }
    }
}
