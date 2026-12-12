package pl.fouroptima.parktube.car

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Panel podróży na ekranie auta w czasie jazdy: G-metr, wynik płynności i dane trasy.
 * Statyczny i czytelny w sekundę: duże liczby, jedyny ruchomy element to kropka G-metru.
 */
class TripPanelView(context: Context, private val tracker: TripTracker) : View(context) {

    private companion object {
        const val BG = 0xFF0B0E13.toInt()
        const val TEXT = 0xFFF2F4F7.toInt()
        const val MUTED = 0xFF8A94A6.toInt()
        const val LINE = 0xFF232A35.toInt()
        const val GOOD = 0xFF3DDC97.toInt()
        const val MID = 0xFFFFB547.toInt()
        const val BAD = 0xFFFF5D5D.toInt()
        const val SCALE_G = 0.5f   // zewnętrzny okrąg
        const val TRAIL = 24       // ok. 2,4 s śladu przy 10 klatkach/s
        const val FRAME_MS = 100L
    }

    /** Dolny podpis, np. „Wideo wróci na postoju”. */
    var caption: String = ""
        set(value) { field = value; invalidate() }

    private val light = Typeface.create("sans-serif-light", Typeface.NORMAL)
    private val regular = Typeface.create("sans-serif", Typeface.NORMAL)
    private val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG)
    private val trailX = FloatArray(TRAIL)
    private val trailY = FloatArray(TRAIL)
    private var trailCount = 0
    private var trailHead = 0

    private val frame = object : Runnable {
        override fun run() {
            invalidate()
            if (isAttachedToWindow && visibility == VISIBLE) postDelayed(this, FRAME_MS)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        post(frame)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(frame)
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        removeCallbacks(frame)
        if (visibility == VISIBLE && isAttachedToWindow) post(frame)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(BG)
        val l = paddingLeft.toFloat()
        val t = paddingTop.toFloat()
        val w = (width - paddingLeft - paddingRight).toFloat()
        val h = (height - paddingTop - paddingBottom).toFloat()
        if (w <= 0 || h <= 0) return
        val s = tracker.snapshot()

        val captionH = h * 0.11f
        val bodyH = h - captionH
        val gap = min(w, bodyH) * 0.06f

        // ---- G-metr po lewej ----
        val d = min(bodyH * 0.78f, w * 0.38f)
        val r = d / 2f
        val cx = l + gap + r
        val cy = t + bodyH / 2f
        drawGMeter(canvas, s, cx, cy, r)

        // ---- Prawa kolumna ----
        val x0 = cx + r + gap * 1.6f
        val colW = min(l + w - gap - x0, bodyH * 1.6f) // na szerokich ekranach liczby nie rozjeżdżają się
        drawStats(canvas, s, x0, t + bodyH * 0.10f, colW, bodyH * 0.80f)

        // ---- Podpis ----
        if (caption.isNotEmpty()) {
            text.typeface = regular
            text.color = MUTED
            text.textAlign = Paint.Align.CENTER
            text.textSize = captionH * 0.38f
            canvas.drawText(caption, l + w / 2f, t + h - captionH * 0.4f, text)
        }
    }

    private fun drawGMeter(canvas: Canvas, s: TripSnapshot, cx: Float, cy: Float, r: Float) {
        // Strefy: płynnie (do 0,15 g), wyraźnie (do 0,30 g), ostro (do 0,5 g)
        fill.color = 0xFF10151C.toInt()
        canvas.drawCircle(cx, cy, r, fill)
        ring.strokeWidth = r * 0.012f
        ring.color = LINE
        canvas.drawCircle(cx, cy, r, ring)
        canvas.drawCircle(cx, cy, r * 0.30f / SCALE_G, ring)
        ring.color = 0x553DDC97
        canvas.drawCircle(cx, cy, r * 0.15f / SCALE_G, ring)
        ring.color = LINE
        canvas.drawLine(cx - r, cy, cx + r, cy, ring)
        canvas.drawLine(cx, cy - r, cx, cy + r, ring)

        text.typeface = regular
        text.color = MUTED
        text.textAlign = Paint.Align.CENTER
        text.textSize = r * 0.085f
        canvas.drawText("HAMOWANIE", cx, cy - r - r * 0.06f, text)

        val zone = zoneColor(s.gMagnitude)
        if (s.sensorsAvailable) {
            // Pod okręgiem: bieżąca wartość (biała) i maksimum albo stan kalibracji (szare).
            val size = r * 0.10f
            val baseY = cy + r + r * 0.17f
            val value = gText(s.gMagnitude)
            val note = if (s.calibrated) "  ·  maks. " + gText(s.peakG) else "  ·  ustalam kierunek jazdy…"
            text.textAlign = Paint.Align.LEFT
            text.textSize = size
            text.typeface = medium
            val vw = text.measureText(value)
            text.typeface = regular
            val nw = text.measureText(note)
            val x = cx - (vw + nw) / 2f
            text.typeface = medium
            text.color = TEXT
            canvas.drawText(value, x, baseY, text)
            text.typeface = regular
            text.color = MUTED
            canvas.drawText(note, x + vw, baseY, text)
            text.textAlign = Paint.Align.CENTER
        }
        if (!s.sensorsAvailable) {
            text.textSize = r * 0.10f
            canvas.drawText("Brak czujników ruchu", cx, cy + r * 0.04f, text)
            trailCount = 0
            return
        }
        if (s.calibrated) {
            // Kropka: odczuwane przeciążenie. Hamowanie w górę, skręt w lewo w prawo.
            val k = r / SCALE_G
            val px = cx + (s.gX * k).coerceIn(-r, r)
            val py = cy + (s.gY * k).coerceIn(-r, r)
            trailX[trailHead] = px
            trailY[trailHead] = py
            trailHead = (trailHead + 1) % TRAIL
            if (trailCount < TRAIL) trailCount++
            for (i in 0 until trailCount) {
                val idx = (trailHead - 1 - i + TRAIL) % TRAIL
                fill.color = zone
                fill.alpha = (90 * (1f - i / TRAIL.toFloat())).toInt()
                canvas.drawCircle(trailX[idx], trailY[idx], r * 0.03f, fill)
            }
            fill.color = zone
            fill.alpha = 255
            canvas.drawCircle(px, py, r * 0.065f, fill)
        } else {
            // Przed ustaleniem przodu auta: sama siła jako pierścień.
            trailCount = 0
            ring.color = zone
            ring.strokeWidth = r * 0.03f
            val rr = (s.gMagnitude / SCALE_G * r).coerceIn(r * 0.02f, r)
            canvas.drawCircle(cx, cy, rr, ring)
        }
    }

    private fun drawStats(canvas: Canvas, s: TripSnapshot, x: Float, y: Float, w: Float, h: Float) {
        text.textAlign = Paint.Align.LEFT

        // Wynik płynności
        val label = h * 0.07f
        text.typeface = regular
        text.color = MUTED
        text.textSize = label
        canvas.drawText("PŁYNNOŚĆ JAZDY", x, y + label, text)

        val score = s.smoothness
        val scoreSize = h * 0.34f
        text.typeface = light
        text.textSize = scoreSize
        text.color = when {
            score == null -> MUTED
            score >= 85 -> GOOD
            score >= 60 -> MID
            else -> BAD
        }
        val scoreText = score?.toString() ?: "—"
        val scoreBase = y + label * 1.4f + scoreSize * 0.82f
        canvas.drawText(scoreText, x, scoreBase, text)
        val scoreW = text.measureText(scoreText)

        text.typeface = regular
        text.color = MUTED
        text.textSize = label
        val sub = when {
            score == null -> "wynik po 30 s jazdy"
            s.harshEvents == 0 -> "bez ostrych manewrów"
            else -> "ostre manewry: ${s.harshEvents}"
        }
        canvas.drawText("/100", x + scoreW + label * 0.4f, scoreBase, text)
        canvas.drawText(sub, x, scoreBase + label * 1.5f, text)

        // Siatka 2×2
        val gridTop = scoreBase + label * 2.6f
        val cellW = w / 2f
        val cellH = (y + h - gridTop) / 2f
        val km = s.distanceM / 1000.0
        val avg = if (s.movingMs > 0) s.distanceM / (s.movingMs / 1000.0) * 3.6 else null
        cell(canvas, x, gridTop, cellH, "CZAS", duration(s.tripMs))
        cell(canvas, x + cellW, gridTop, cellH, "DYSTANS", num(km, if (km < 100) 1 else 0) + " km")
        cell(canvas, x, gridTop + cellH, cellH, "ŚREDNIA W RUCHU", avg?.let { "${it.roundToInt()} km/h" } ?: "—")
        val alt = s.altitudeM?.let { (if (s.altitudeIsMsl) "" else "≈") + "${it.roundToInt()} m" } ?: "—"
        val dir = s.bearingDeg?.let { " · " + compass(it) } ?: ""
        cell(canvas, x + cellW, gridTop + cellH, cellH, "WYSOKOŚĆ · KIERUNEK", alt + dir)
    }

    private fun cell(canvas: Canvas, x: Float, y: Float, h: Float, label: String, value: String) {
        text.textAlign = Paint.Align.LEFT
        text.typeface = regular
        text.color = MUTED
        text.textSize = h * 0.20f
        canvas.drawText(label, x, y + h * 0.28f, text)
        text.typeface = light
        text.color = TEXT
        text.textSize = h * 0.42f
        canvas.drawText(value, x, y + h * 0.75f, text)
    }

    private fun zoneColor(g: Float) = when {
        g > 0.30f -> BAD
        g > 0.15f -> MID
        else -> GOOD
    }

    private fun gText(g: Float) = String.format(Locale("pl", "PL"), "%.2f g", g)

    private fun num(v: Double, decimals: Int) = String.format(Locale("pl", "PL"), "%.${decimals}f", v)

    private fun duration(ms: Long): String {
        val min = ms / 60_000
        return "%d:%02d".format(min / 60, min % 60)
    }

    private fun compass(deg: Float): String {
        val names = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        return names[(((deg % 360f) + 360f) % 360f / 45f + 0.5f).toInt() % 8]
    }
}
