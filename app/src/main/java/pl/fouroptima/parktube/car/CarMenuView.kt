package pl.fouroptima.parktube.car

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.view.View
import pl.fouroptima.parktube.R

/**
 * Pasek menu ParkTube rysowany na górze obrazu, z dala od szyny Android Auto.
 * Pokazuje się po stuknięciu w obraz albo w przycisk z logo ParkTube, chowa po 5 s bez dotyku.
 */
class CarMenuView(context: Context) : View(context) {

    enum class Item { BACK, SERVICES, SEARCH, RELOAD, PANEL, VIDEO, MODE, CAR_DATA, CLOSE }

    private class Entry(val item: Item, val icon: Int, val label: String, val enabled: Boolean) {
        val hit = RectF()
    }

    private companion object {
        const val HIDE_MS = 5_000L
        const val BG = 0xFF080F24.toInt()
        const val BORDER = 0xFF2B4178.toInt()
        const val TEXT = 0xFFEAF2FF.toInt()
        const val DIM = 0x66EAF2FF
    }

    /** Stan potrzebny do opisów: czy auto jedzie, czy widać panel, nazwa trybu. */
    var driving = true
    var panelShown = true
    var modeName = "Normal"

    private val font = Typeface.createFromAsset(context.assets, "fonts/TitilliumWeb-SemiBold.ttf")
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = font; color = TEXT }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val bar = RectF()
    private val icons = HashMap<Int, Drawable?>()
    private var entries: List<Entry> = emptyList()

    private val hide = Runnable { visibility = GONE }

    init {
        visibility = GONE
    }

    fun show() {
        visibility = VISIBLE
        invalidate()
        bump()
    }

    fun hideNow() {
        removeCallbacks(hide)
        visibility = GONE
    }

    fun toggle() = if (visibility == VISIBLE) hideNow() else show()

    /** Przedłuża czas widoczności po każdym dotyku. */
    fun bump() {
        removeCallbacks(hide)
        postDelayed(hide, HIDE_MS)
    }

    /** Pozycja menu pod punktem (także wyszarzona) albo null, gdy dotyk jest poza pozycjami. */
    fun hitTest(x: Float, y: Float): Item? {
        if (visibility != VISIBLE) return null
        return entries.firstOrNull { it.hit.contains(x, y) }?.item
    }

    fun isEnabled(item: Item): Boolean = entries.firstOrNull { it.item == item }?.enabled ?: false

    /** Czy punkt leży na pasku (także na wyszarzonej pozycji). */
    fun covers(x: Float, y: Float): Boolean = visibility == VISIBLE && bar.contains(x, y)

    override fun onDetachedFromWindow() {
        removeCallbacks(hide)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val left = paddingLeft.toFloat()
        val top = paddingTop.toFloat()
        val right = (width - paddingRight).toFloat()
        val usableH = (height - paddingTop - paddingBottom).toFloat()
        if (right - left <= 0f || usableH <= 0f) return
        val u = usableH / 720f // ta sama skala co panel podróży

        val parked = !driving
        val list = mutableListOf(
            Entry(Item.BACK, R.drawable.ic_back, "Wstecz", parked && !panelShown),
            Entry(Item.SERVICES, R.drawable.ic_home, "Serwisy", true),
            Entry(Item.SEARCH, R.drawable.ic_search, "Szukaj", parked),
            Entry(Item.RELOAD, R.drawable.ic_refresh, "Odśwież", parked && !panelShown),
        )
        list += if (panelShown) {
            Entry(Item.VIDEO, R.drawable.ic_play, "Wideo", parked)
        } else {
            Entry(Item.PANEL, R.drawable.ic_panel, "Panel", true)
        }
        list += Entry(Item.MODE, R.drawable.ic_mode, "Tryb: $modeName", true)
        list += Entry(Item.CAR_DATA, R.drawable.ic_info, "Dane z auta", true)
        val close = Entry(Item.CLOSE, R.drawable.ic_close, "", true)

        val margin = 18f * u
        bar.set(left + margin, top + margin, right - margin, top + margin + 104f * u)
        fill.color = BG
        canvas.drawRoundRect(bar, 30f * u, 30f * u, fill)
        stroke.color = BORDER
        stroke.strokeWidth = 1.5f * u
        canvas.drawRoundRect(bar, 30f * u, 30f * u, stroke)

        val iconSize = 32f * u
        val gap = 12f * u
        val padX = 20f * u
        text.textSize = 24f * u
        val btnH = 80f * u
        val cy = bar.centerY()
        val closeW = btnH
        val avail = bar.width() - 28f * u - closeW - 17f * u
        fun widthOf(e: Entry, labels: Boolean) =
            padX * 2 + iconSize + if (labels && e.label.isNotEmpty()) gap + text.measureText(e.label) else 0f
        // Podpisy, jeśli się mieszczą; inaczej same ikony.
        val labels = list.sumOf { widthOf(it, true).toDouble() } <= avail
        var x = bar.left + 14f * u
        for ((i, e) in list.withIndex()) {
            if (i == 4) {
                stroke.color = BORDER
                canvas.drawLine(x + 8f * u, cy - 27f * u, x + 8f * u, cy + 27f * u, stroke)
                x += 17f * u
            }
            val w = widthOf(e, labels)
            e.hit.set(x, cy - btnH / 2, x + w, cy + btnH / 2)
            drawEntry(canvas, e, labels, iconSize, gap, padX, u)
            x += w
        }
        close.hit.set(bar.right - 14f * u - closeW, cy - btnH / 2, bar.right - 14f * u, cy + btnH / 2)
        drawEntry(canvas, close, false, iconSize, gap, (closeW - iconSize) / 2, u)
        entries = list + close
    }

    private fun drawEntry(canvas: Canvas, e: Entry, labels: Boolean, iconSize: Float, gap: Float, padX: Float, u: Float) {
        val color = if (e.enabled) TEXT else DIM
        val d = icons.getOrPut(e.icon) { context.getDrawable(e.icon)?.mutate() }
        val ix = e.hit.left + padX
        val iy = e.hit.centerY() - iconSize / 2
        d?.setTint(color)
        d?.setBounds(ix.toInt(), iy.toInt(), (ix + iconSize).toInt(), (iy + iconSize).toInt())
        d?.draw(canvas)
        if (labels && e.label.isNotEmpty()) {
            text.color = color
            val fm = text.fontMetrics
            canvas.drawText(e.label, ix + iconSize + gap, e.hit.centerY() - (fm.ascent + fm.descent) / 2, text)
        }
    }
}
