package pl.fouroptima.parktube.car

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import pl.fouroptima.parktube.Service
import pl.fouroptima.parktube.ServiceIcons
import pl.fouroptima.parktube.ServiceStatus
import pl.fouroptima.parktube.Services
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Wybór serwisu w siatce, rysowany na ekranie auta. Zalogowane serwisy na początku,
 * oglądany serwis w zielonej ramce, pod nazwą stan logowania. Oryginalne ikony serwisów.
 */
class ServicesGridView(context: Context) : View(context) {

    private companion object {
        const val BG_TOP = 0xFF070D20.toInt()
        const val BG_BOTTOM = 0xFF050916.toInt()
        const val TILE = 0x8C182A58.toInt()
        const val BORDER = 0xFF2B4178.toInt()
        const val MINT = 0xFF5CF2C0.toInt()
        const val TEXT = 0xFFEAF2FF.toInt()
        const val MUTED = 0xFF8FA0C2.toInt()
        const val COLS = 4
    }

    private val font = Typeface.createFromAsset(context.assets, "fonts/TitilliumWeb-SemiBold.ttf")
    private val bold = Typeface.create(font, Typeface.BOLD)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bmp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val clip = Path()
    private val box = RectF()
    private val src = Rect()

    private var services: List<Service> = emptyList()
    private val icons = HashMap<String, Bitmap>()
    private val hits = mutableListOf<Pair<RectF, Service>>()
    private val closeHit = RectF()
    private var scroll = 0f
    private var maxScroll = 0f

    /** Czy wybór jest teraz dozwolony (tylko na postoju). */
    var pickable = true
        set(value) { field = value; invalidate() }

    fun open() {
        services = ServiceStatus.sortedForCar(context)
        scroll = 0f
        // Brakujące ikony pobieramy w tle i odświeżamy siatkę.
        services.forEach { s ->
            if (s.id !in icons) {
                ServiceIcons.load(context, s) { bitmap -> icons[s.id] = bitmap; invalidate() }
            }
        }
        visibility = VISIBLE
        invalidate()
    }

    fun close() {
        visibility = GONE
    }

    sealed class Tap {
        object None : Tap()
        object Close : Tap()
        object Blocked : Tap()
        class Pick(val service: Service) : Tap()
    }

    fun tap(x: Float, y: Float): Tap {
        if (closeHit.contains(x, y)) return Tap.Close
        val hit = hits.firstOrNull { it.first.contains(x, y) } ?: return Tap.None
        return if (pickable) Tap.Pick(hit.second) else Tap.Blocked
    }

    /** Przewijanie, gdy kafelki nie mieszczą się na niskim ekranie. */
    fun scrollBy(dy: Float) {
        scroll = (scroll + dy).coerceIn(0f, maxScroll)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        fill.shader = LinearGradient(0f, 0f, 0f, height.toFloat(), BG_TOP, BG_BOTTOM, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fill)
        fill.shader = null

        val l = paddingLeft.toFloat()
        val t = paddingTop.toFloat()
        val w = (width - paddingLeft - paddingRight).toFloat()
        val h = (height - paddingTop - paddingBottom).toFloat()
        if (w <= 0 || h <= 0) return
        val u = min(w / 1450f, h / 1200f).coerceAtLeast(0.45f)
        val pad = 40f * u

        // Nagłówek.
        val headH = 96f * u
        text.typeface = bold
        text.textSize = 44f * u
        text.color = TEXT
        text.textAlign = Paint.Align.LEFT
        val fm = text.fontMetrics
        val headMid = t + pad + headH / 2
        canvas.drawText("Serwisy", l + pad, headMid - (fm.ascent + fm.descent) / 2, text)
        if (!pickable) {
            val titleW = text.measureText("Serwisy")
            text.typeface = font
            text.textSize = 24f * u
            text.color = 0xFFFFC168.toInt()
            canvas.drawText("Wybór tylko na postoju", l + pad + titleW + 22f * u, headMid + 8f * u, text)
        }
        closeHit.set(l + w - pad - headH, headMid - headH / 2, l + w - pad, headMid + headH / 2)
        stroke.color = BORDER
        stroke.strokeWidth = 1.5f * u
        canvas.drawRoundRect(closeHit, 28f * u, 28f * u, stroke)
        stroke.color = TEXT
        stroke.strokeWidth = 4f * u
        stroke.strokeCap = Paint.Cap.ROUND
        val c = 18f * u
        canvas.drawLine(closeHit.centerX() - c, closeHit.centerY() - c, closeHit.centerX() + c, closeHit.centerY() + c, stroke)
        canvas.drawLine(closeHit.centerX() + c, closeHit.centerY() - c, closeHit.centerX() - c, closeHit.centerY() + c, stroke)
        stroke.strokeCap = Paint.Cap.BUTT

        // Siatka.
        val gridTop = t + pad + headH + 22f * u
        val gridH = t + h - pad - gridTop
        val gap = 24f * u
        val tileW = (w - 2 * pad - gap * (COLS - 1)) / COLS
        val rows = ceil(services.size / COLS.toFloat()).toInt().coerceAtLeast(1)
        // Kafelki kwadratowe-ish: nie wyższe niż szerokie, nie niższe niż 0,7 szerokości.
        val fitH = (gridH - gap * (rows - 1)) / rows
        val tileH = fitH.coerceIn(tileW * 0.7f, tileW)
        maxScroll = max(0f, rows * tileH + (rows - 1) * gap - gridH)
        scroll = scroll.coerceIn(0f, maxScroll)

        val current = Services.current(context).id
        hits.clear()
        canvas.save()
        canvas.clipRect(l, gridTop, l + w, t + h)
        for ((i, s) in services.withIndex()) {
            val col = i % COLS
            val row = i / COLS
            val x = l + pad + col * (tileW + gap)
            val y = gridTop + row * (tileH + gap) - scroll
            box.set(x, y, x + tileW, y + tileH)
            if (box.bottom >= gridTop && box.top <= t + h) hits += RectF(box) to s
            val active = s.id == current
            val r = 34f * u
            fill.color = if (active) 0x1A5CF2C0 else TILE
            canvas.drawRoundRect(box, r, r, fill)
            stroke.color = if (active) MINT else BORDER
            stroke.strokeWidth = (if (active) 3f else 1.5f) * u
            canvas.drawRoundRect(box, r, r, stroke)

            val alpha = if (pickable) 255 else 110
            val icon = min(112f * u, tileH * 0.42f)
            val cx = box.centerX()
            val content = icon + 10f * u + 32f * u + 8f * u + 22f * u
            val top = box.centerY() - content / 2
            drawIcon(canvas, icons[s.id], s, cx - icon / 2, top, icon, alpha)

            text.textAlign = Paint.Align.CENTER
            text.typeface = font
            text.textSize = 32f * u
            text.color = TEXT
            text.alpha = alpha
            val nameY = top + icon + 10f * u + 30f * u
            canvas.drawText(fitText(s.name, tileW - 24f * u), cx, nameY, text)
            val logged = ServiceStatus.state(context, s) == ServiceStatus.State.LOGGED_IN
            text.textSize = 22f * u
            text.color = if (logged) MINT else MUTED
            text.alpha = alpha
            canvas.drawText(
                fitText(if (logged) "Zalogowano" else "Zaloguj w telefonie", tileW - 24f * u),
                cx, nameY + 34f * u, text,
            )
            text.alpha = 255
        }
        canvas.restore()
    }

    private fun drawIcon(canvas: Canvas, icon: Bitmap?, s: Service, x: Float, y: Float, size: Float, alpha: Int) {
        box.set(x, y, x + size, y + size)
        val r = size * 0.25f
        canvas.save()
        clip.reset()
        clip.addRoundRect(box, r, r, Path.Direction.CW)
        canvas.clipPath(clip)
        fill.color = TEXT
        fill.alpha = alpha
        canvas.drawRect(box, fill)
        fill.alpha = 255
        if (icon != null) {
            src.set(0, 0, icon.width, icon.height)
            bmp.alpha = alpha
            canvas.drawBitmap(icon, src, box, bmp)
        } else {
            // Ikona jeszcze się nie pobrała: pierwsza litera nazwy.
            text.typeface = bold
            text.textAlign = Paint.Align.CENTER
            text.textSize = size * 0.48f
            text.color = 0xFF0A1330.toInt()
            text.alpha = alpha
            canvas.drawText(s.name.take(1), box.centerX(), box.centerY() + size * 0.17f, text)
            text.alpha = 255
        }
        canvas.restore()
    }

    private fun fitText(value: String, maxWidth: Float): String {
        if (text.measureText(value) <= maxWidth) return value
        var s = value
        while (s.length > 1 && text.measureText("$s…") > maxWidth) s = s.dropLast(1)
        return "$s…"
    }
}
