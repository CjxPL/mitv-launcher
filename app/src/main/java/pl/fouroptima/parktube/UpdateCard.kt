package pl.fouroptima.parktube

import android.app.Activity
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import pl.fouroptima.parktube.adb.Updater
import kotlin.concurrent.thread

/** Karta na ekranie głównym: „Dostępna nowa wersja” z przyciskiem albo krótka informacja o aktualnej wersji. */
class UpdateCard(private val activity: Activity) {

    private val dp = activity.resources.displayMetrics.density
    private val label = Typeface.createFromAsset(activity.assets, "fonts/TitilliumWeb-SemiBold.ttf")
    private val digits = Typeface.createFromAsset(activity.assets, "fonts/ZenDots-Regular.ttf")
    private var lastCheck = 0L

    private val caption = TextView(activity).apply {
        typeface = label; textSize = 14f; setTextColor(0xFF8FA0C2.toInt())
    }
    private val version = TextView(activity).apply {
        typeface = digits; textSize = 26f; setTextColor(0xFF5CF2C0.toInt())
        setPadding(0, (4 * dp).toInt(), 0, (2 * dp).toInt())
    }
    private val notes = TextView(activity).apply {
        typeface = label; textSize = 15f; setTextColor(0xFFC9D4EA.toInt())
    }
    private val button = Button(activity).apply {
        text = "Aktualizuj"
        isAllCaps = false
        typeface = Typeface.create(label, Typeface.BOLD)
        textSize = 17f
        stateListAnimator = null
        setTextColor(0xFF04121A.toInt())
        background = GradientDrawable().apply { cornerRadius = 26 * dp; setColor(0xFF5CF2C0.toInt()) }
        setOnClickListener { UpdateActivity.open(activity) }
    }

    val view: LinearLayout = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        val p = (18 * dp).toInt()
        setPadding(p, (14 * dp).toInt(), p, p)
        background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFF12303A.toInt(), 0xFF0B1A2A.toInt()),
        ).apply { cornerRadius = 22 * dp; setStroke((1.5f * dp).toInt(), 0x8C5CF2C0.toInt()) }
        addView(caption)
        addView(version)
        addView(notes)
        addView(button, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (52 * dp).toInt()).apply {
            topMargin = (14 * dp).toInt()
        })
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = (12 * dp).toInt()
        }
        visibility = View.GONE
    }

    /** Pokazuje ostatni znany wynik i co najwyżej raz na 10 minut sprawdza w sieci. */
    fun refresh() {
        show(Updater.cached(activity))
        val now = System.currentTimeMillis()
        if (now - lastCheck < 10 * 60_000L) return
        lastCheck = now
        thread {
            val r = try { Updater.check(activity) } catch (_: Exception) { null }
            if (r != null) activity.runOnUiThread { if (!activity.isDestroyed) show(r) }
        }
    }

    private fun show(r: Updater.Release?) {
        if (r == null || !r.newer) {
            view.visibility = View.GONE
            return
        }
        caption.text = "Dostępna nowa wersja · masz " + BuildConfig.VERSION_NAME
        version.text = r.name
        notes.text = r.notes.take(3).joinToString("\n") { "· $it" }
        notes.visibility = if (r.notes.isEmpty()) View.GONE else View.VISIBLE
        view.visibility = View.VISIBLE
    }
}
