package pl.fouroptima.parktube.car

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import java.util.Calendar
import java.util.Locale
import pl.fouroptima.parktube.Prefs
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/**
 * Panel podróży na ekranie auta w czasie jazdy.
 *
 * Rysowany w układzie 720 px wysokości (szerokość zależy od ekranu) i skalowany do widoku.
 * Tło to droga w perspektywie, która przesuwa się z prędkością auta. Trzy półprzezroczyste
 * panele: G-metr, wynik na środku (wysunięty do przodu i pochylony) i mapa albo horyzont.
 * Na górze pogoda, na dole suwak trybu i dane trasy. Kolory całego ekranu zależą od trybu.
 */
class TripPanelView(context: Context, private val tracker: TripTracker) : View(context) {

    companion object {
        const val TAP_NONE = 0
        const val TAP_MODE = 1
        const val TAP_VIDEO = 2
        private const val VH = 720f
        private const val HORIZON = 292f
        private const val TEXT = 0xFFEAF2FF.toInt()
        private const val AMBER = 0xFFFFC168.toInt()
        private const val RED = 0xFFFF5D5D.toInt()
        private const val WHITE = 0xFFFFFFFF.toInt()
        private const val TRAIL = 24
        private const val FRAME_MS = 80L
        private const val ALT_RANGE_M = 300.0
        private const val LEFT = 0
        private const val CENTER = 1
        private const val RIGHT = 2
        private val MODES = listOf("eco", "normal", "sport")
    }

    /** Kolory jednego trybu: tło, droga, panele, akcenty. */
    private class Theme(
        val bgTop: Int, val bgBottom: Int, val glow: Int, val grid: Int, val edge: Int, val road: Int,
        val accent: Int, val ringFrom: Int, val number: Int, val muted: Int, val line: Int, val tick: Int, val dim: Int,
        val side: IntArray, val sideBorder: Int, val center: IntArray, val centerBorder: Int, val diagonal: Boolean,
        val footer: Int, val footerBorder: Int, val hint: Int,
        val sliderFill: Int, val sliderText: Int, val sliderOutline: Boolean, val instrument: Int,
    )

    private val themes = mapOf(
        // Eco: turkus i srebro na prawie czarnym tle.
        "eco" to Theme(
            bgTop = 0xFF08100F.toInt(), bgBottom = 0xFF050B0A.toInt(), glow = 0xFF6AD4C6.toInt(),
            grid = 0xFF5DB3A7.toInt(), edge = 0xFFC8D0D4.toInt(), road = 0xFF0D1C1A.toInt(),
            accent = 0xFF00F5D0.toInt(), ringFrom = 0xFF00F5D0.toInt(), number = 0xFF00F5D0.toInt(),
            muted = 0xFF9AB7B3.toInt(), line = 0xFF2A3533.toInt(), tick = 0xFF5E726F.toInt(), dim = 0xFF172624.toInt(),
            side = intArrayOf(0x9410211E.toInt(), 0xB80C1817.toInt()), sideBorder = 0xFF25403C.toInt(),
            center = intArrayOf(0xE6182E2B.toInt(), 0xF00C1817.toInt()), centerBorder = 0xFF25403C.toInt(), diagonal = false,
            footer = 0xD9060E0D.toInt(), footerBorder = 0xFF1D322F.toInt(), hint = 0xFFC8D0D4.toInt(),
            sliderFill = 0xFF00F5D0.toInt(), sliderText = 0xFF000000.toInt(), sliderOutline = false,
            instrument = 0xFF0A1513.toInt(),
        ),
        // Normal: granat, miętowy wynik, błękitne krawędzie drogi.
        "normal" to Theme(
            bgTop = 0xFF070D20.toInt(), bgBottom = 0xFF050916.toInt(), glow = 0xFF3F7BFF.toInt(),
            grid = 0xFF3A6BD6.toInt(), edge = 0xFF62D6FF.toInt(), road = 0xFF0A1838.toInt(),
            accent = 0xFF5CF2C0.toInt(), ringFrom = 0xFF62D6FF.toInt(), number = 0xFF5CF2C0.toInt(),
            muted = 0xFF8FA0C2.toInt(), line = 0xFF3D4A5C.toInt(), tick = 0xFF56667A.toInt(), dim = 0xFF1A2748.toInt(),
            side = intArrayOf(0x94101D3F.toInt(), 0xB80A1330.toInt()), sideBorder = 0xFF2B4178.toInt(),
            center = intArrayOf(0xE6182A58.toInt(), 0xF00A1330.toInt()), centerBorder = 0xFF2B4178.toInt(), diagonal = false,
            footer = 0xD9080F24.toInt(), footerBorder = 0xFF22335E.toInt(), hint = 0xFF62D6FF.toInt(),
            sliderFill = 0x2E5CF2C0, sliderText = 0xFF5CF2C0.toInt(), sliderOutline = true,
            instrument = 0xFF0A1228.toInt(),
        ),
        // Sport: czerwień z ukośnymi przejściami, białe liczby, żółte akcenty.
        "sport" to Theme(
            bgTop = 0xFF150709.toInt(), bgBottom = 0xFF0E0507.toInt(), glow = 0xFFEC5271.toInt(),
            grid = 0xFFC64A63.toInt(), edge = 0xFFFFF200.toInt(), road = 0xFF240A0F.toInt(),
            accent = 0xFFE8002D.toInt(), ringFrom = WHITE, number = WHITE,
            muted = 0xFFBD949C.toInt(), line = 0xFF3E2D30.toInt(), tick = 0xFF765A5F.toInt(), dim = 0x59000000,
            side = intArrayOf(0x80E8002D.toInt(), 0x9E6E0016.toInt(), 0xCC140206.toInt()), sideBorder = 0x24FFFFFF,
            center = intArrayOf(0xFFE8002D.toInt(), 0xFFA80020.toInt(), 0xFF3D000C.toInt()), centerBorder = 0x38FFFFFF,
            diagonal = true,
            footer = 0xD9120507.toInt(), footerBorder = 0xFF3E1C23.toInt(), hint = 0xFFFFF200.toInt(),
            sliderFill = 0xFFE8002D.toInt(), sliderText = WHITE, sliderOutline = false,
            instrument = 0xFF1A090C.toInt(),
        ),
    )

    /** Podpis w prawym górnym rogu, np. „Wideo wróci na postoju”. */
    var caption: String = ""
        set(value) { field = value; invalidate() }

    private val label = Typeface.createFromAsset(context.assets, "fonts/TitilliumWeb-SemiBold.ttf")
    private val digits = Typeface.createFromAsset(context.assets, "fonts/ZenDots-Regular.ttf")
    private val pl = Locale("pl", "PL")

    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tiles = MapTiles(context)
    private val tilePaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        // Jasne kafelki → ciemna mapa: mało koloru, odwrócona jasność, lekko niebieski odcień.
        val matrix = ColorMatrix().apply { setSaturation(0.2f) }
        matrix.postConcat(
            ColorMatrix(
                floatArrayOf(
                    -0.8f, 0f, 0f, 0f, 215f,
                    0f, -0.8f, 0f, 0f, 225f,
                    0f, 0f, -0.8f, 0f, 240f,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
        )
        colorFilter = ColorMatrixColorFilter(matrix)
    }
    private val clip = Path()
    private val shape = Path()
    private val box = RectF()
    private val warp = Matrix()
    private val src = FloatArray(8)
    private val dst = FloatArray(8)
    private val trailX = FloatArray(TRAIL)
    private val trailY = FloatArray(TRAIL)
    private var trailCount = 0
    private var trailHead = 0

    // Przesunięcie drogi (0..1) i czas poprzedniej klatki.
    private var roadPhase = 0f
    private var lastFrameMs = 0L

    // Skala i położenie układu 720 px w widoku, do obsługi dotyku.
    private var scale = 1f
    private var originX = 0f
    private var originY = 0f
    private val modeHit = Array(3) { RectF() }
    private val videoHit = RectF()

    /** Czas (elapsedRealtime) początku postoju, gdy panel jest pokazany na postoju; 0 w czasie jazdy. */
    var parkedSince: Long = 0L
        set(value) { field = value; invalidate() }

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

    // ---------- Dotyk: suwak trybu ----------

    /**
     * Dotknięcie w punkcie widoku. Zwraca TAP_MODE (suwak trybu), TAP_VIDEO (przycisk „Wideo”
     * na postoju) albo TAP_NONE.
     */
    fun handleTap(x: Float, y: Float): Int {
        val vx = (x - originX) / scale
        val vy = (y - originY) / scale
        for (i in 0 until 3) {
            val r = modeHit[i]
            if (!r.isEmpty && vx >= r.left - 6f && vx <= r.right + 6f && vy >= r.top - 16f && vy <= r.bottom + 16f) {
                Prefs.setDriveMode(context, MODES[i])
                invalidate()
                return TAP_MODE
            }
        }
        val v = videoHit
        if (parkedSince > 0L && !v.isEmpty && vx >= v.left - 10f && vx <= v.right + 10f && vy >= v.top - 14f && vy <= v.bottom + 14f) {
            return TAP_VIDEO
        }
        return TAP_NONE
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> return true
            MotionEvent.ACTION_UP -> {
                if (handleTap(event.x, event.y) != TAP_NONE) performClick()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean = super.performClick()

    // ---------- Rysowanie ----------

    override fun onDraw(canvas: Canvas) {
        val l = paddingLeft.toFloat()
        val t = paddingTop.toFloat()
        val w = (width - paddingLeft - paddingRight).toFloat()
        val h = (height - paddingTop - paddingBottom).toFloat()
        if (w <= 0 || h <= 0) return
        val s = tracker.snapshot()
        val th = themes[s.mode] ?: themes.getValue("normal")
        val weather = if (tracker.demo) Weather.demo else Weather.current
        if (!tracker.demo) Weather.update(s.lat, s.lon)
        val night = weather?.isDay == false

        // Tło na cały widok, także pod przyciskami Android Auto.
        fill.shader = LinearGradient(0f, 0f, 0f, height.toFloat(), th.bgTop, th.bgBottom, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fill)
        fill.shader = null

        // Układ 720 px wysokości; na wąskim ekranie minimum 1100 px szerokości.
        var vw = w / h * VH
        if (vw < 1100f) {
            vw = 1100f
            scale = w / vw
        } else {
            scale = h / VH
        }
        originX = l
        originY = t + (h - VH * scale) / 2f
        canvas.save()
        canvas.translate(originX, originY)
        canvas.scale(scale, scale)

        advanceRoad()
        drawGround(canvas, th, vw)

        val narrow = vw < 1700f
        val pad = 40f
        val cW = if (narrow) 470f else 584f
        val overlap = 24f
        val sideW = min(if (narrow) 560f else 660f, (vw - 2 * pad - cW + 2 * overlap) / 2f)
        val x0 = (vw - (2 * sideW + cW - 2 * overlap)) / 2f
        val leftR = RectF(x0, 96f, x0 + sideW, 566f)
        val centerR = RectF(leftR.right - overlap, 76f, leftR.right - overlap + cW, 592f)
        val rightR = RectF(centerR.right - overlap, 96f, centerR.right - overlap + sideW, 566f)

        drawSidePanel(canvas, leftR, LEFT, th)
        warped(canvas, leftR, LEFT) { drawLeftContent(canvas, s, th, leftR, narrow) }
        drawSidePanel(canvas, rightR, RIGHT, th)
        warped(canvas, rightR, RIGHT) { drawRightContent(canvas, s, th, rightR, narrow) }
        warped(canvas, centerR, CENTER) {
            drawCenterPanel(canvas, centerR, th, night)
            drawRing(canvas, s, th, centerR, narrow)
        }

        drawTopBar(canvas, th, weather, vw, pad)
        drawFooter(canvas, s, th, vw, pad, narrow)
        drawLaneDash(canvas, th, vw)
        canvas.restore()
    }

    private fun advanceRoad() {
        val now = SystemClock.elapsedRealtime()
        val dt = if (lastFrameMs == 0L) 0f else ((now - lastFrameMs) / 1000f).coerceIn(0f, 0.3f)
        lastFrameMs = now
        // Pas co ok. 6 m: przy 50 km/h linie przesuwają się ok. 2,3 razy na sekundę.
        roadPhase = (roadPhase + tracker.liveSpeed * dt / 6f) % 1f
    }

    // ---------- Tło: droga w perspektywie ----------

    private fun drawGround(canvas: Canvas, th: Theme, vw: Float) {
        val cx = vw / 2f
        // Poświata nad horyzontem.
        canvas.save()
        canvas.scale(1f, 0.38f, cx, HORIZON)
        fill.shader = RadialGradient(
            cx, HORIZON, 620f, intArrayOf(alpha(th.glow, 0.55f), alpha(th.glow, 0f)), null, Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, HORIZON, 620f, fill)
        fill.shader = null
        canvas.restore()

        stroke.pathEffect = null
        stroke.shader = null
        stroke.color = alpha(th.edge, 0.35f)
        stroke.strokeWidth = 1f
        canvas.drawLine(0f, HORIZON, vw, HORIZON, stroke)

        // Siatka: linie zbiegające się w punkcie na horyzoncie i poprzeczne, które płyną z prędkością auta.
        stroke.shader = LinearGradient(
            0f, HORIZON, 0f, VH,
            intArrayOf(alpha(th.grid, 0f), alpha(th.grid, 0.22f), alpha(th.grid, 0.5f)),
            floatArrayOf(0f, 0.25f, 1f), Shader.TileMode.CLAMP,
        )
        stroke.strokeWidth = 1.2f
        for (i in -15..15) canvas.drawLine(cx, HORIZON, cx + i * 240f, VH, stroke)
        for (i in 0..14) {
            val y = HORIZON + (VH - HORIZON) * 0.766f.pow(i - roadPhase)
            if (y <= VH) canvas.drawLine(0f, y, vw, y, stroke)
        }
        stroke.shader = null

        shape.reset()
        shape.moveTo(cx, HORIZON)
        shape.lineTo(cx - 540f, VH)
        shape.lineTo(cx + 540f, VH)
        shape.close()
        fill.color = alpha(th.road, 0.55f)
        canvas.drawPath(shape, fill)

        stroke.shader = LinearGradient(
            0f, HORIZON, 0f, VH, alpha(th.edge, 0f), alpha(th.edge, 0.85f), Shader.TileMode.CLAMP,
        )
        stroke.strokeWidth = 3f
        canvas.drawLine(cx, HORIZON, cx - 540f, VH, stroke)
        canvas.drawLine(cx, HORIZON, cx + 540f, VH, stroke)
        stroke.shader = null
    }

    /** Przerywana linia środkowa, widoczna tylko pod dolnym paskiem. */
    private fun drawLaneDash(canvas: Canvas, th: Theme, vw: Float) {
        val cx = vw / 2f
        canvas.save()
        canvas.clipRect(0f, 676f, vw, VH)
        fill.color = alpha(TEXT, 0.7f)
        var d = -roadPhase * 2f
        while (d < 3f) {
            val y1 = HORIZON + (VH - HORIZON) * 0.766f.pow(d)
            val y2 = HORIZON + (VH - HORIZON) * 0.766f.pow(d + 0.5f)
            val w1 = 9f * (y1 - HORIZON) / (VH - HORIZON)
            val w2 = 9f * (y2 - HORIZON) / (VH - HORIZON)
            shape.reset()
            shape.moveTo(cx - w1, y1)
            shape.lineTo(cx + w1, y1)
            shape.lineTo(cx + w2, y2)
            shape.lineTo(cx - w2, y2)
            shape.close()
            canvas.drawPath(shape, fill)
            d += 1f
        }
        canvas.restore()
    }

    // ---------- Panele z głębią ----------

    /** Rysuje blok w perspektywie: boczne panele odchylone na zewnątrz, środkowy pochylony górą do tyłu. */
    private inline fun warped(canvas: Canvas, r: RectF, kind: Int, block: () -> Unit) {
        val dy = r.height() * 0.05f
        val ix = r.width() * 0.025f
        src[0] = r.left; src[1] = r.top; src[2] = r.right; src[3] = r.top
        src[4] = r.right; src[5] = r.bottom; src[6] = r.left; src[7] = r.bottom
        src.copyInto(dst)
        when (kind) {
            LEFT -> { dst[3] = r.top + dy; dst[5] = r.bottom - dy }
            RIGHT -> { dst[1] = r.top + dy; dst[7] = r.bottom - dy }
            else -> { dst[0] = r.left + ix; dst[2] = r.right - ix }
        }
        warp.setPolyToPoly(src, 0, dst, 0, 4)
        canvas.save()
        canvas.concat(warp)
        block()
        canvas.restore()
    }

    private fun panelShape(r: RectF, kind: Int) {
        val radii = when (kind) {
            LEFT -> floatArrayOf(40f, 40f, 40f, 40f, 40f, 40f, 120f, 120f)
            RIGHT -> floatArrayOf(40f, 40f, 40f, 40f, 120f, 120f, 40f, 40f)
            else -> floatArrayOf(40f, 40f, 40f, 40f, 150f, 150f, 150f, 150f)
        }
        shape.reset()
        shape.addRoundRect(r, radii, Path.Direction.CW)
    }

    private fun drawSidePanel(canvas: Canvas, r: RectF, kind: Int, th: Theme) {
        warped(canvas, r, kind) {
            panelShape(r, kind)
            fill.shader = gradient(r, th.side, th.diagonal)
            canvas.drawPath(shape, fill)
            fill.shader = null
            stroke.color = th.sideBorder
            stroke.strokeWidth = 1.5f
            canvas.drawPath(shape, stroke)
        }
    }

    private fun drawCenterPanel(canvas: Canvas, r: RectF, th: Theme, night: Boolean) {
        panelShape(r, CENTER)
        // Cień pod wysuniętym panelem.
        canvas.save()
        canvas.translate(0f, 14f)
        fill.color = 0x59000000
        canvas.drawPath(shape, fill)
        canvas.restore()
        // Nocą czerwień w trybie Sport jest przygaszona, żeby nie oślepiała.
        val colors = if (night && th.diagonal) IntArray(th.center.size) { darken(th.center[it], 0.55f) } else th.center
        fill.shader = gradient(r, colors, th.diagonal)
        canvas.drawPath(shape, fill)
        fill.shader = null
        stroke.color = th.centerBorder
        stroke.strokeWidth = 1.5f
        canvas.drawPath(shape, stroke)
    }

    private fun gradient(r: RectF, colors: IntArray, diagonal: Boolean): Shader =
        if (diagonal) {
            LinearGradient(r.left, r.top, r.right, r.bottom, colors, null, Shader.TileMode.CLAMP)
        } else {
            LinearGradient(0f, r.top, 0f, r.bottom, colors, null, Shader.TileMode.CLAMP)
        }

    // ---------- Lewy panel: G-metr ----------

    private fun drawLeftContent(canvas: Canvas, s: TripSnapshot, th: Theme, r: RectF, narrow: Boolean) {
        if (narrow) {
            val gr = min((r.width() - 60f) / 2f, 125f)
            val cy = r.top + 40f + gr
            drawGMeter(canvas, s, th, r.centerX(), cy, gr)
            drawGReadout(canvas, s, th, r.centerX(), cy + gr + 20f, CENTER)
        } else {
            val gr = min(160f, (r.height() - 70f) / 2f)
            val cx = r.left + 36f + gr
            drawGMeter(canvas, s, th, cx, r.centerY(), gr)
            drawGReadout(canvas, s, th, cx + gr + 30f, r.centerY(), LEFT)
        }
    }

    private fun drawGMeter(canvas: Canvas, s: TripSnapshot, th: Theme, cx: Float, cy: Float, r: Float) {
        val range = if (s.mode == "sport") 1.0f else 0.5f
        val ri = r * 0.852f
        ticks(canvas, th, cx, cy, r)

        stroke.pathEffect = null
        stroke.strokeWidth = 1.5f
        stroke.color = th.line
        canvas.drawCircle(cx, cy, ri, stroke)
        val z1 = s.calmG / range * ri
        val z2 = s.harshG / range * ri
        stroke.pathEffect = DashPathEffect(floatArrayOf(r * 0.01f, r * 0.03f), 0f)
        canvas.drawCircle(cx, cy, z2, stroke)
        stroke.pathEffect = null
        val calm = if (s.mode == "sport") WHITE else th.accent
        fill.color = alpha(calm, 0.07f)
        canvas.drawCircle(cx, cy, z1, fill)
        stroke.color = alpha(calm, 0.6f)
        canvas.drawCircle(cx, cy, z1, stroke)
        stroke.color = th.line
        val gap = z1 + r * 0.05f
        canvas.drawLine(cx - ri, cy, cx - gap, cy, stroke)
        canvas.drawLine(cx + gap, cy, cx + ri, cy, stroke)
        canvas.drawLine(cx, cy - ri, cx, cy - gap, stroke)
        canvas.drawLine(cx, cy + gap, cx, cy + ri, stroke)
        stroke.color = th.muted
        canvas.drawLine(cx - r * 0.035f, cy, cx + r * 0.035f, cy, stroke)
        canvas.drawLine(cx, cy - r * 0.035f, cx, cy + r * 0.035f, stroke)

        val tiny = 14f
        write(canvas, num(s.calmG, 2).substring(1), cx + z1 + 4f, cy + tiny * 1.3f, tiny, th.muted, LEFT)
        write(canvas, num(s.harshG, 2).substring(1), cx + z2 + 4f, cy + tiny * 1.3f, tiny, th.muted, LEFT)

        if (!s.sensorsAvailable) {
            write(canvas, "Brak czujników ruchu", cx, cy - r * 0.3f, 18f, th.muted, CENTER)
            trailCount = 0
            return
        }
        val zone = zoneColor(s, th)
        if (s.calibrated) {
            // Kropka: odczuwane przeciążenie. Hamowanie w górę, skręt w lewo w prawo.
            val k = ri / range
            var dx = s.gX * k
            var dy = s.gY * k
            val len = hypot(dx, dy)
            if (len > ri) {
                dx *= ri / len
                dy *= ri / len
            }
            val px = cx + dx
            val py = cy + dy
            trailX[trailHead] = px
            trailY[trailHead] = py
            trailHead = (trailHead + 1) % TRAIL
            if (trailCount < TRAIL) trailCount++
            for (i in 1 until trailCount) {
                val idx = (trailHead - 1 - i + TRAIL) % TRAIL
                fill.color = alpha(zone, 0.43f * (1f - i / TRAIL.toFloat()))
                canvas.drawCircle(trailX[idx], trailY[idx], r * 0.016f, fill)
            }
            val glow = r * 0.12f
            fill.shader = RadialGradient(
                px, py, glow, intArrayOf(zone, alpha(zone, 0f)), floatArrayOf(0.25f, 1f), Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(px, py, glow, fill)
            fill.shader = null
            fill.color = WHITE
            canvas.drawCircle(px, py, r * 0.03f, fill)
        } else {
            // Przed ustaleniem przodu auta: sama siła jako pierścień.
            trailCount = 0
            stroke.color = zone
            stroke.strokeWidth = r * 0.02f
            canvas.drawCircle(cx, cy, (s.gMagnitude / range * ri).coerceIn(r * 0.02f, ri), stroke)
        }
    }

    private fun drawGReadout(canvas: Canvas, s: TripSnapshot, th: Theme, x: Float, y: Float, align: Int) {
        if (s.mode == "sport") {
            readout(
                canvas, th, x, y, align, "Maks. hamowanie",
                s.maxBrakeG?.let { num(it, 2) } ?: "—", "g", WHITE,
                "Zakręt " + (s.maxLateralG?.let { num(it, 2) + " g" } ?: "—"), th.muted,
                if (s.calibrated) "Start " + num(s.maxAccelG ?: 0f, 2) + " g" else "Ustalam kierunek…", th.muted,
            )
        } else {
            readout(
                canvas, th, x, y, align, "Przeciążenie",
                num(s.gMagnitude, 2), "g", zoneColor(s, th),
                if (s.calibrated) "Hamowanie ↑" else "Ustalam kierunek…", th.muted,
                "Maks. " + num(s.peakG, 2) + " g", th.muted,
            )
        }
    }

    // ---------- Środek: wynik ----------

    private fun drawRing(canvas: Canvas, s: TripSnapshot, th: Theme, panel: RectF, narrow: Boolean) {
        val sport = s.mode == "sport"
        val score = s.smoothness
        val lit = if (sport) (s.gMagnitude * 100f).roundToInt().coerceIn(0, 100) else (score ?: 0)
        val r = if (narrow) 185f else 215f
        val cx = panel.centerX()
        val cy = panel.top + (if (narrow) 230f else 250f)
        val u = r / 215f

        box.set(cx - r, cy - r, cx + r, cy + r)
        stroke.pathEffect = null
        stroke.strokeWidth = r * 0.075f
        for (i in 0 until 100) {
            stroke.color = if (i < lit) mix(th.ringFrom, th.number, i / 99f) else th.dim
            canvas.drawArc(box, -90f + i * 3.6f, 2.2f, false, stroke)
        }
        stroke.color = TEXT
        stroke.strokeWidth = 2.5f
        canvas.drawLine(cx, cy - r - 28f * u, cx, cy - r - 16f * u, stroke)

        write(canvas, if (sport) "Przeciążenie" else "Płynność jazdy", cx, cy - r * 0.42f, 23f * u, if (sport) WHITE else th.muted, CENTER)

        val value = if (sport) num(s.gMagnitude, 2) else (score?.toString() ?: "—")
        text.typeface = digits
        text.letterSpacing = -0.02f
        text.textAlign = Paint.Align.CENTER
        text.color = if (!sport && score == null) th.muted else th.number
        text.textSize = (if (sport) 100f else 150f) * u
        val limit = r * 1.45f
        val wide = text.measureText(value)
        if (wide > limit) text.textSize *= limit / wide
        canvas.drawText(value, cx, cy + text.textSize * 0.36f, text)
        text.letterSpacing = 0f

        val sub = when {
            sport -> "g · skala do 1,0"
            score == null -> "Wynik po 30 s jazdy"
            s.harshEvents == 0 -> "Bez ostrych manewrów"
            s.harshEvents == 1 -> "1 ostry manewr"
            s.harshEvents in 2..4 -> "${s.harshEvents} ostre manewry"
            else -> "${s.harshEvents} ostrych manewrów"
        }
        write(canvas, sub, cx, cy + r * 0.52f, 22f * u, TEXT, CENTER)
    }

    // ---------- Prawy panel: mapa albo horyzont ----------

    private fun drawRightContent(canvas: Canvas, s: TripSnapshot, th: Theme, r: RectF, narrow: Boolean) {
        val gr: Float
        val cx: Float
        val cy: Float
        if (narrow) {
            gr = min((r.width() - 60f) / 2f, 125f)
            cx = r.centerX()
            cy = r.top + 40f + gr
        } else {
            gr = min(160f, (r.height() - 70f) / 2f)
            cx = r.right - 36f - gr
            cy = r.centerY()
        }
        val lat = s.lat
        val lon = s.lon
        if (Prefs.mapWindow(context) && lat != null && lon != null) {
            drawMap(canvas, s, th, cx, cy, gr, lat, lon)
        } else {
            drawHorizon(canvas, s, th, cx, cy, gr)
        }
        if (narrow) drawAltReadout(canvas, s, th, cx, cy + gr + 20f, CENTER)
        else drawAltReadout(canvas, s, th, cx - gr - 30f, cy, RIGHT)
    }

    /**
     * Okno mapy: okolica z OpenStreetMap obrócona w kierunku jazdy, pozycja auta poniżej środka,
     * okrąg 250 m. Kafelki są jasne, więc filtr kolorów robi z nich ciemną mapę.
     */
    private fun drawMap(
        canvas: Canvas, s: TripSnapshot, th: Theme, cx: Float, cy: Float, r: Float, lat: Double, lon: Double,
    ) {
        val ri = r * 0.852f
        val bearing = s.bearingDeg ?: 0f
        ticks(canvas, th, cx, cy, r)

        // Znacznik północy na obwodzie.
        canvas.save()
        canvas.rotate(-bearing, cx, cy)
        shape.reset()
        shape.moveTo(cx, cy - r * 0.90f)
        shape.lineTo(cx - r * 0.035f, cy - r * 0.985f)
        shape.lineTo(cx + r * 0.035f, cy - r * 0.985f)
        shape.close()
        fill.color = TEXT
        canvas.drawPath(shape, fill)
        canvas.restore()

        canvas.save()
        clip.reset()
        clip.addCircle(cx, cy, ri, Path.Direction.CW)
        canvas.clipPath(clip)
        fill.color = th.instrument
        canvas.drawRect(cx - ri, cy - ri, cx + ri, cy + ri, fill)

        val zoom = 16
        val count = (1 shl zoom).toDouble()
        val latRad = Math.toRadians(lat)
        val xt = (lon + 180.0) / 360.0 * count
        val yt = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * count
        val metersPerPixel = 156543.03392 * cos(latRad) / count
        val k = (ri / (300.0 / metersPerPixel)).toFloat()
        val my = cy + ri * 0.2f

        canvas.save()
        canvas.translate(cx, my)
        canvas.rotate(-bearing)
        canvas.scale(k, k)
        val reach = ri * 1.25f / k
        val x0 = floor((xt * 256.0 - reach) / 256.0).toInt()
        val x1 = floor((xt * 256.0 + reach) / 256.0).toInt()
        val y0 = floor((yt * 256.0 - reach) / 256.0).toInt()
        val y1 = floor((yt * 256.0 + reach) / 256.0).toInt()
        for (tx in x0..x1) {
            for (ty in y0..y1) {
                val tile = tiles.get(zoom, tx, ty) ?: continue
                canvas.drawBitmap(tile, ((tx - xt) * 256.0).toFloat(), ((ty - yt) * 256.0).toFloat(), tilePaint)
            }
        }
        canvas.restore()

        // Przyciemnienie przy krawędzi, żeby mapa wtapiała się w panel.
        fill.shader = RadialGradient(
            cx, cy, ri, intArrayOf(alpha(th.instrument, 0f), alpha(th.instrument, 0f), alpha(th.instrument, 0.85f)),
            floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, ri, fill)
        fill.shader = null

        val ring = (250.0 / metersPerPixel).toFloat() * k
        stroke.color = th.tick
        stroke.strokeWidth = 1.5f
        stroke.pathEffect = DashPathEffect(floatArrayOf(r * 0.01f, r * 0.03f), 0f)
        canvas.drawCircle(cx, my, ring, stroke)
        stroke.pathEffect = null
        write(canvas, "250 m", cx + ring * 0.72f, my - ring * 0.72f, 14f, th.muted, LEFT)

        // Pozycja auta; w trybie Sport biała, bo czerwień ginie na czerwonym tle.
        val me = if (s.mode == "sport") WHITE else th.accent
        val glow = r * 0.16f
        fill.shader = RadialGradient(cx, my, glow, intArrayOf(alpha(me, 0.55f), alpha(me, 0f)), null, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, my, glow, fill)
        fill.shader = null
        fill.color = me
        shape.reset()
        shape.moveTo(cx, my - r * 0.10f)
        shape.lineTo(cx + r * 0.065f, my + r * 0.07f)
        shape.lineTo(cx, my + r * 0.03f)
        shape.lineTo(cx - r * 0.065f, my + r * 0.07f)
        shape.close()
        canvas.drawPath(shape, fill)
        write(canvas, "© OpenStreetMap", cx, cy + ri * 0.90f, 12f, th.muted, CENTER)
        canvas.restore()

        stroke.color = th.line
        stroke.strokeWidth = 1.5f
        canvas.drawCircle(cx, cy, ri, stroke)
    }

    /**
     * Horyzont jak w samolocie, tylko pokazuje wysokość: linia to poziom morza.
     * Symbol auta pochyla się razem z drogą (nachylenie z GPS, wyolbrzymione 3×).
     */
    private fun drawHorizon(canvas: Canvas, s: TripSnapshot, th: Theme, cx: Float, cy: Float, r: Float) {
        val ri = r * 0.852f
        val alt = s.altitudeM
        ticks(canvas, th, cx, cy, r)

        val bearing = s.bearingDeg
        if (bearing != null) {
            canvas.save()
            canvas.rotate(bearing, cx, cy)
            shape.reset()
            shape.moveTo(cx, cy - r * 0.90f)
            shape.lineTo(cx - r * 0.035f, cy - r * 0.985f)
            shape.lineTo(cx + r * 0.035f, cy - r * 0.985f)
            shape.close()
            fill.color = TEXT
            canvas.drawPath(shape, fill)
            canvas.restore()
        }

        canvas.save()
        clip.reset()
        clip.addCircle(cx, cy, ri, Path.Direction.CW)
        canvas.clipPath(clip)
        fill.color = th.instrument
        canvas.drawRect(cx - ri, cy - ri, cx + ri, cy + ri, fill)

        if (alt != null) {
            val seaY = cy + (alt / ALT_RANGE_M * ri).toFloat()
            if (seaY < cy + ri) {
                val top = max(seaY, cy - ri)
                fill.shader = LinearGradient(
                    0f, top, 0f, cy + ri, 0xFF0F4C57.toInt(), 0xFF06181D.toInt(), Shader.TileMode.CLAMP,
                )
                canvas.drawRect(cx - ri, top, cx + ri, cy + ri, fill)
                fill.shader = null
                shape.reset()
                var x = cx - ri
                shape.moveTo(x, seaY)
                while (x <= cx + ri) {
                    shape.lineTo(x, seaY + sin((x - cx) / ri * 9.0).toFloat() * r * 0.012f)
                    x += r * 0.04f
                }
                stroke.color = alpha(0xFF62D6FF.toInt(), 0.2f)
                stroke.strokeWidth = r * 0.045f
                canvas.drawPath(shape, stroke)
                stroke.color = 0xFF62D6FF.toInt()
                stroke.strokeWidth = 2.5f
                canvas.drawPath(shape, stroke)
                if (seaY - r * 0.05f > cy - ri * 0.7f) {
                    write(canvas, "0 m · morze", cx - ri * 0.62f, seaY - r * 0.04f, 15f, 0xFF62D6FF.toInt(), LEFT)
                }
            }
            var v = (floor((alt - ALT_RANGE_M) / 100.0) * 100).toInt()
            while (v <= alt + ALT_RANGE_M) {
                val ty = cy + ((alt - v) / ALT_RANGE_M * ri).toFloat()
                if (v != 0 && abs(ty - cy) > r * 0.13f && abs(ty - cy) < ri * 0.84f) {
                    stroke.color = alpha(TEXT, 0.45f)
                    stroke.strokeWidth = 1.5f
                    canvas.drawLine(cx - r * 0.12f, ty, cx + r * 0.12f, ty, stroke)
                    write(canvas, v.toString(), cx + r * 0.16f, ty + 5f, 15f, 0xFFB9C6D4.toInt(), LEFT)
                }
                v += 100
            }
        }

        val grade = s.gradientPct ?: 0f
        val angle = Math.toDegrees(atan(grade / 100.0 * 3.0)).toFloat()
        val symbol = if (s.mode == "sport") WHITE else AMBER
        canvas.save()
        canvas.rotate(-angle, cx, cy)
        stroke.color = symbol
        stroke.strokeWidth = r * 0.024f
        stroke.strokeCap = Paint.Cap.ROUND
        stroke.strokeJoin = Paint.Join.ROUND
        shape.reset()
        shape.moveTo(cx - r * 0.42f, cy)
        shape.lineTo(cx - r * 0.14f, cy)
        shape.lineTo(cx - r * 0.065f, cy + r * 0.055f)
        shape.moveTo(cx + r * 0.42f, cy)
        shape.lineTo(cx + r * 0.14f, cy)
        shape.lineTo(cx + r * 0.065f, cy + r * 0.055f)
        canvas.drawPath(shape, stroke)
        stroke.strokeCap = Paint.Cap.BUTT
        canvas.restore()
        shape.reset()
        val d = r * 0.042f
        shape.moveTo(cx, cy - d)
        shape.lineTo(cx + d, cy)
        shape.lineTo(cx, cy + d)
        shape.lineTo(cx - d, cy)
        shape.close()
        fill.color = symbol
        canvas.drawPath(shape, fill)
        canvas.restore()

        stroke.color = th.line
        stroke.strokeWidth = 1.5f
        canvas.drawCircle(cx, cy, ri, stroke)
    }

    private fun drawAltReadout(canvas: Canvas, s: TripSnapshot, th: Theme, x: Float, y: Float, align: Int) {
        val alt = s.altitudeM
        val approx = if (alt != null && !s.altitudeIsMsl) "≈" else ""
        val grade = s.gradientPct
        val slope = when {
            grade == null -> "Nachylenie —"
            grade >= 1.5f -> "Pod górę ${abs(grade).roundToInt()}%"
            grade <= -1.5f -> "Z górki ${abs(grade).roundToInt()}%"
            else -> "Płasko"
        }
        readout(
            canvas, th, x, y, align, "Wysokość",
            if (alt != null) approx + abs(alt).roundToInt() else "—", "m", TEXT,
            if (alt != null && alt < 0) "p.p.m." else "n.p.m.", th.muted,
            slope, th.hint,
        )
    }

    // ---------- Górny pasek: pogoda i zegar ----------

    private fun drawTopBar(canvas: Canvas, th: Theme, weather: WeatherInfo?, vw: Float, pad: Float) {
        val base = 50f
        // Prawa strona: podpis i zegar.
        val now = Calendar.getInstance()
        val clock = String.format(pl, "%d:%02d", now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE))
        text.typeface = digits
        text.textSize = 26f
        val clockW = text.measureText(clock)
        draw(canvas, clock, vw - pad, base, 26f, TEXT, RIGHT, digits)
        var limit = vw - pad - clockW - 22f
        videoHit.setEmpty()
        if (parkedSince > 0L) {
            // Na postoju: czas postoju i przycisk „Wideo”.
            val chipW = measure("Wideo", 23f) + 76f
            val chipX = limit - chipW
            box.set(chipX, 16f, chipX + chipW, 62f)
            fill.color = th.accent
            canvas.drawRoundRect(box, 23f, 23f, fill)
            videoHit.set(box)
            val ink = if (th.diagonal) WHITE else 0xFF04121A.toInt()
            shape.reset()
            shape.moveTo(chipX + 24f, 29f)
            shape.lineTo(chipX + 24f, 49f)
            shape.lineTo(chipX + 40f, 39f)
            shape.close()
            fill.color = ink
            canvas.drawPath(shape, fill)
            write(canvas, "Wideo", chipX + 50f, base - 1f, 23f, ink, LEFT)
            limit = chipX - 18f
            val secs = ((SystemClock.elapsedRealtime() - parkedSince) / 1000).coerceAtLeast(0)
            val parkedW = write(canvas, "Postój %d:%02d".format(secs / 60, secs % 60), limit, base - 1f, 23f, th.muted, RIGHT)
            limit -= parkedW + 30f
        }
        val note = if (parkedSince > 0L) "" else caption.split(" · ").filter { it.isNotBlank() }.joinToString(" · ")
        if (note.isNotEmpty()) {
            val noteW = write(canvas, note, limit, base - 1f, 23f, th.muted, RIGHT, maxWidth = vw * 0.3f)
            limit -= noteW + 30f
        }
        if (weather == null) return

        var x = pad
        weatherIcon(canvas, th, weather, x + 16f, 38f)
        x += 46f
        val temp = (if (weather.tempC < 0) "−" else "") + abs(weather.tempC) + "°"
        x += draw(canvas, temp, x, base, 28f, TEXT, LEFT, digits) + 18f
        val desc = weather.description
        if (desc.isNotEmpty() && x + measure(desc, 23f) < limit) {
            x += write(canvas, desc, x, base - 1f, 23f, TEXT, LEFT) + 18f
        }
        val feels = (if (weather.feelsC < 0) "−" else "") + abs(weather.feelsC)
        val detail = "Odczuwalna $feels° · wiatr ${weather.windKmh} km/h"
        if (x + measure(detail, 23f) < limit) {
            x += write(canvas, detail, x, base - 1f, 23f, th.muted, LEFT) + 22f
        }
        weather.warning?.let { warning ->
            val w = measure(warning, 23f) + 76f
            if (x + w < limit) {
                chip(canvas, x, w, alpha(AMBER, 0.12f), alpha(AMBER, 0.5f))
                warningIcon(canvas, x + 30f, 38f)
                write(canvas, warning, x + 50f, base - 1f, 23f, AMBER, LEFT)
                x += w + 16f
            }
        }
        weather.hint?.let { hint ->
            val w = measure(hint, 23f) + 40f
            if (x + w < limit) {
                chip(canvas, x, w, alpha(th.hint, 0.06f), alpha(th.hint, 0.28f))
                write(canvas, hint, x + 20f, base - 1f, 23f, th.hint, LEFT)
            }
        }
    }

    private fun chip(canvas: Canvas, x: Float, w: Float, fillColor: Int, border: Int) {
        box.set(x, 16f, x + w, 62f)
        fill.color = fillColor
        canvas.drawRoundRect(box, 23f, 23f, fill)
        stroke.color = border
        stroke.strokeWidth = 1.5f
        canvas.drawRoundRect(box, 23f, 23f, stroke)
    }

    private fun warningIcon(canvas: Canvas, cx: Float, cy: Float) {
        shape.reset()
        shape.moveTo(cx, cy - 10f)
        shape.lineTo(cx + 11f, cy + 9f)
        shape.lineTo(cx - 11f, cy + 9f)
        shape.close()
        stroke.color = AMBER
        stroke.strokeWidth = 2f
        stroke.strokeJoin = Paint.Join.ROUND
        canvas.drawPath(shape, stroke)
        canvas.drawLine(cx, cy - 3f, cx, cy + 2.5f, stroke)
        fill.color = AMBER
        canvas.drawCircle(cx, cy + 6f, 1.4f, fill)
    }

    /** Prosta ikona: słońce, chmura, chmura z deszczem albo ze śniegiem. */
    private fun weatherIcon(canvas: Canvas, th: Theme, wi: WeatherInfo, cx: Float, cy: Float) {
        stroke.color = th.hint
        stroke.strokeWidth = 2f
        stroke.strokeCap = Paint.Cap.ROUND
        if (wi.code <= 1) {
            if (wi.isDay) {
                canvas.drawCircle(cx, cy, 7f, stroke)
                for (i in 0 until 8) {
                    val a = i * PI / 4
                    canvas.drawLine(
                        cx + cos(a).toFloat() * 11f, cy + sin(a).toFloat() * 11f,
                        cx + cos(a).toFloat() * 15f, cy + sin(a).toFloat() * 15f, stroke,
                    )
                }
            } else {
                canvas.drawArc(RectF(cx - 10f, cy - 10f, cx + 10f, cy + 10f), 60f, 240f, false, stroke)
            }
            stroke.strokeCap = Paint.Cap.BUTT
            return
        }
        shape.reset()
        shape.moveTo(cx - 12f, cy + 2f)
        shape.arcTo(RectF(cx - 17f, cy - 8f, cx - 5f, cy + 4f), 90f, 180f)
        shape.arcTo(RectF(cx - 9f, cy - 15f, cx + 7f, cy + 1f), 200f, 160f)
        shape.arcTo(RectF(cx + 3f, cy - 8f, cx + 15f, cy + 4f), 270f, 180f)
        shape.close()
        canvas.drawPath(shape, stroke)
        fill.color = th.hint
        when {
            wi.snow -> for (i in -1..1) canvas.drawCircle(cx + i * 7f, cy + 11f + (i and 1) * 3f, 1.8f, fill)
            wi.rain -> for (i in -1..1) canvas.drawLine(cx + i * 7f, cy + 8f, cx + i * 7f - 2f, cy + 14f, stroke)
        }
        stroke.strokeCap = Paint.Cap.BUTT
    }

    // ---------- Dolny pasek: suwak trybu i trasa ----------

    private fun drawFooter(canvas: Canvas, s: TripSnapshot, th: Theme, vw: Float, pad: Float, narrow: Boolean) {
        box.set(pad, 606f, vw - pad, 670f)
        fill.color = th.footer
        canvas.drawRoundRect(box, 32f, 32f, fill)
        stroke.color = th.footerBorder
        stroke.strokeWidth = 1.5f
        canvas.drawRoundRect(box, 32f, 32f, stroke)

        // Suwak Eco / Normal / Sport: dotknij nazwy trybu, żeby go włączyć.
        val segW = if (narrow) 108f else 124f
        val tx = pad + 8f
        box.set(tx, 613f, tx + segW * 3, 663f)
        fill.color = 0x40000000
        canvas.drawRoundRect(box, 25f, 25f, fill)
        for ((i, m) in MODES.withIndex()) {
            val seg = modeHit[i]
            seg.set(tx + segW * i + 5f, 618f, tx + segW * (i + 1) - 5f, 658f)
            val active = m == s.mode
            if (active) {
                fill.color = th.sliderFill
                canvas.drawRoundRect(seg, 20f, 20f, fill)
                if (th.sliderOutline) {
                    stroke.color = th.accent
                    stroke.strokeWidth = 1.5f
                    canvas.drawRoundRect(seg, 20f, 20f, stroke)
                }
            }
            write(
                canvas, Prefs.driveModeName(m), seg.centerX(), 646f, 23f,
                if (active) th.sliderText else th.muted, CENTER,
            )
        }

        val base = 650f
        // Kierunek po prawej.
        val b = s.bearingDeg
        val dirValue = if (b != null) compass(b) else "—"
        val dirUnit = if (b != null) String.format(pl, "%03d°", ((b.roundToInt() % 360) + 360) % 360) else ""
        val dirW = cellWidth("Kierunek", dirValue, dirUnit)
        val dirX = vw - pad - 30f - dirW
        cell(canvas, th, dirX, base, "Kierunek", dirValue, dirUnit)

        val km = (s.distanceM / 1000.0).toFloat()
        val avg = if (s.movingMs > 0) s.distanceM / (s.movingMs / 1000.0) * 3.6 else null
        val cells = listOf(
            Triple("Czas", duration(s.tripMs), ""),
            Triple("Dystans", num(km, if (km < 100f) 1 else 0), "km"),
            Triple("Średnia", avg?.roundToInt()?.toString() ?: "—", "km/h"),
        )
        var x = tx + segW * 3 + 40f
        for ((name, value, unit) in cells) {
            val cw = cellWidth(name, value, unit)
            if (x + cw > dirX - 30f) break
            cell(canvas, th, x, base, name, value, unit)
            x += cw + 36f
        }
    }

    private fun cellWidth(name: String, value: String, unit: String): Float {
        var w = measure(name, 23f) + 14f + measure(value, 32f, digits)
        if (unit.isNotEmpty()) w += 10f + measure(unit, 24f)
        return w
    }

    private fun cell(canvas: Canvas, th: Theme, x: Float, base: Float, name: String, value: String, unit: String) {
        var cx = x
        cx += write(canvas, name, cx, base - 1f, 23f, th.muted, LEFT) + 14f
        cx += draw(canvas, value, cx, base, 32f, TEXT, LEFT, digits)
        if (unit.isNotEmpty()) write(canvas, unit, cx + 10f, base - 1f, 24f, th.muted, LEFT)
    }

    // ---------- Wspólne ----------

    /** 72 kreski na obwodzie przyrządu, górna jaśniejsza. */
    private fun ticks(canvas: Canvas, th: Theme, cx: Float, cy: Float, r: Float) {
        stroke.pathEffect = null
        stroke.color = th.tick
        stroke.strokeWidth = 1.5f
        for (i in 0 until 72) {
            val a = Math.toRadians(i * 5.0)
            val c = cos(a).toFloat()
            val sn = sin(a).toFloat()
            canvas.drawLine(cx + c * r * 0.908f, cy + sn * r * 0.908f, cx + c * r * 0.952f, cy + sn * r * 0.952f, stroke)
        }
        stroke.color = TEXT
        stroke.strokeWidth = 2.5f
        canvas.drawLine(cx, cy - r * 0.985f, cx, cy - r * 0.90f, stroke)
    }

    /** Blok: opis, duża wartość z jednostką i dwie linie pod spodem. Obok przyrządu albo pod nim. */
    private fun readout(
        canvas: Canvas, th: Theme, x: Float, y: Float, align: Int,
        name: String, value: String, unit: String, valueColor: Int,
        line1: String, line1Color: Int, line2: String, line2Color: Int,
    ) {
        val below = align == CENTER
        val nameY = if (below) y + 22f else y - 62f
        val valueY = if (below) y + 68f else y - 8f
        val l1Y = if (below) y + 98f else y + 40f
        val l2Y = if (below) y + 124f else y + 74f
        write(canvas, name, x, nameY, 23f, th.muted, align)

        val room = if (below) 300f else 200f
        var valueSize = 42f
        var vw = measure(value, valueSize, digits)
        if (vw > room) {
            valueSize *= room / vw
            vw = room
        }
        val uw = if (unit.isEmpty()) 0f else measure(unit, 26f) + 8f
        val start = when (align) {
            LEFT -> x
            RIGHT -> x - vw - uw
            else -> x - (vw + uw) / 2f
        }
        draw(canvas, value, start, valueY, valueSize, valueColor, LEFT, digits)
        if (unit.isNotEmpty()) write(canvas, unit, start + vw + 8f, valueY - 1f, 26f, th.muted, LEFT)

        write(canvas, line1, x, l1Y, 20f, line1Color, align)
        write(canvas, line2, x, l2Y, 20f, line2Color, align)
    }

    /** Opis zwykłą czcionką (Titillium). Zwraca szerokość tekstu. */
    private fun write(
        canvas: Canvas, value: String, x: Float, y: Float, size: Float, color: Int, align: Int, maxWidth: Float = 0f,
    ): Float = draw(canvas, value, x, y, size, color, align, label, maxWidth)

    private fun draw(
        canvas: Canvas, value: String, x: Float, y: Float, size: Float, color: Int, align: Int,
        face: Typeface, maxWidth: Float = 0f,
    ): Float {
        if (value.isEmpty()) return 0f
        text.typeface = face
        text.letterSpacing = 0f
        text.color = color
        text.textSize = size
        var width = text.measureText(value)
        if (maxWidth > 0f && width > maxWidth) {
            text.textSize = size * maxWidth / width
            width = maxWidth
        }
        text.textAlign = when (align) {
            LEFT -> Paint.Align.LEFT
            RIGHT -> Paint.Align.RIGHT
            else -> Paint.Align.CENTER
        }
        canvas.drawText(value, x, y, text)
        return width
    }

    private fun measure(value: String, size: Float, face: Typeface = label): Float {
        text.typeface = face
        text.letterSpacing = 0f
        text.textSize = size
        return text.measureText(value)
    }

    private fun zoneColor(s: TripSnapshot, th: Theme): Int {
        val sport = s.mode == "sport"
        return when {
            s.gMagnitude > s.harshG -> if (sport) AMBER else RED
            s.gMagnitude > s.calmG -> if (sport) 0xFFFFF200.toInt() else AMBER
            else -> if (sport) WHITE else th.accent
        }
    }

    private fun alpha(color: Int, a: Float): Int =
        (color and 0x00FFFFFF) or ((a.coerceIn(0f, 1f) * 255f).roundToInt() shl 24)

    private fun darken(color: Int, k: Float): Int {
        val a = color ushr 24
        val r = ((color shr 16 and 255) * k).toInt()
        val g = ((color shr 8 and 255) * k).toInt()
        val b = ((color and 255) * k).toInt()
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun mix(a: Int, b: Int, k: Float): Int {
        val r = ((a shr 16 and 255) + ((b shr 16 and 255) - (a shr 16 and 255)) * k).toInt()
        val g = ((a shr 8 and 255) + ((b shr 8 and 255) - (a shr 8 and 255)) * k).toInt()
        val bl = ((a and 255) + ((b and 255) - (a and 255)) * k).toInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
    }

    private fun num(v: Float, decimals: Int): String = String.format(pl, "%." + decimals + "f", v)

    private fun duration(ms: Long): String {
        val min = ms / 60_000
        return "%d:%02d".format(min / 60, min % 60)
    }

    private fun compass(deg: Float): String {
        val names = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        return names[(((deg % 360f) + 360f) % 360f / 45f + 0.5f).toInt() % 8]
    }
}
