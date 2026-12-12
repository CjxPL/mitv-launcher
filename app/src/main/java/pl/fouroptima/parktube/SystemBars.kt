package pl.fouroptima.parktube

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

/**
 * Od Androida 15 aplikacje rysują się pod paskiem stanu i nawigacji. Bez tego górna część
 * ekranu (np. przycisk „Gotowe” i nagłówek strony przy logowaniu) chowała się pod paskami.
 * Tu ten sam układ na każdym Androidzie: bez paska tytułu, z marginesem na paski systemowe
 * i na klawiaturę, żeby pole hasła nie znikało pod nią.
 */
object SystemBars {
    fun setContent(activity: Activity, content: View) {
        activity.actionBar?.hide()
        WindowCompat.setDecorFitsSystemWindows(activity.window, false)
        val root = FrameLayout(activity)
        root.addView(content, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.displayCutout() or
                    WindowInsetsCompat.Type.ime()
            )
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }
        activity.setContentView(root)
    }
}
