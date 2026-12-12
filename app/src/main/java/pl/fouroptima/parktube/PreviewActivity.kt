package pl.fouroptima.parktube

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import pl.fouroptima.parktube.car.SoundEngine
import pl.fouroptima.parktube.car.TripPanelView
import pl.fouroptima.parktube.car.TripTracker

/**
 * Podgląd panelu podróży na telefonie, bez auta: udawana jazda w pętli 24 s
 * (ruszenie, jazda, zakręt, hamowanie, postój), przełączanie trybów i dźwięk.
 * Sprawdza wygląd, tryby i dźwięk; nie sprawdza, jak to działa w Android Auto.
 */
class PreviewActivity : Activity() {

    private lateinit var tracker: TripTracker
    private lateinit var sound: SoundEngine

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        tracker = TripTracker(this).apply { startDemo() }
        sound = SoundEngine(this, tracker)
        val dp = resources.displayMetrics.density

        val panel = TripPanelView(this, tracker).apply {
            caption = "Podgląd · jazda udawana"
            setPadding((28 * dp).toInt(), (8 * dp).toInt(), (28 * dp).toInt(), (4 * dp).toInt())
        }

        fun button(label: String, onClick: (Button) -> Unit) = Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 12f
            setTextColor(Color.WHITE)
            setBackgroundColor(0x33FFFFFF)
            setPadding((14 * dp).toInt(), 0, (14 * dp).toInt(), 0)
            minHeight = (44 * dp).toInt()
            setOnClickListener { onClick(this) }
        }

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            val gap = (8 * dp).toInt()
            fun add(v: View) = addView(v, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = gap })
            add(button(modeLabel()) { b -> Prefs.nextDriveMode(this@PreviewActivity); b.text = modeLabel() })
            add(button(soundLabel()) { b ->
                Prefs.nextSound(this@PreviewActivity)
                b.text = soundLabel()
                if (Prefs.sound(this@PreviewActivity) != "off" && Prefs.driveMode(this@PreviewActivity) != "sport") {
                    Toast.makeText(this@PreviewActivity, "Dźwięk gra tylko w trybie Sport", Toast.LENGTH_SHORT).show()
                }
            })
            add(button("Zamknij") { finish() })
        }

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        root.addView(panel, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        root.addView(bar, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.CENTER_HORIZONTAL,
        ).apply { topMargin = (6 * dp).toInt() })
        setContentView(root)
        hideSystemBars()
    }

    private fun modeLabel() = "Tryb: " + Prefs.driveModeName(Prefs.driveMode(this))
    private fun soundLabel() = "Dźwięk: " + Prefs.soundName(Prefs.sound(this))

    @Suppress("DEPRECATION")
    private fun hideSystemBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            window.insetsController?.let {
                it.hide(WindowInsets.Type.systemBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        }
    }

    override fun onResume() {
        super.onResume()
        sound.start()
    }

    override fun onPause() {
        sound.stop()
        super.onPause()
    }
}
