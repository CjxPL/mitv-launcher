package pl.fouroptima.parktube.car

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import java.util.Locale
import pl.fouroptima.parktube.NavHint
import pl.fouroptima.parktube.NavHints
import pl.fouroptima.parktube.Prefs
import kotlin.math.PI
import kotlin.math.ln
import kotlin.math.tan
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Panel podróży na ekranie auta w czasie jazdy: G-metr, pierścień wyniku i horyzont wysokości,
 * na dole pasek trasy. Trzy tryby (Eco, Normal, Sport) zmieniają progi, kolory i to, co jest
 * na środku. Cienkie świetlne linie na czarnym tle; jedyny ruchomy element to kropka G-metru.
 */
class TripPanelView(context: Context, private val tracker: TripTracker) : View(context) {

    private companion object {
        const val BG = 0xFF05070A.toInt()
        const val TEXT = 0xFFEAF6FF.toInt()
        const val MUTED = 0xFF8494A6.toInt()
        const val LINE = 0xFF3D4A5C.toInt()
        const val TICK = 0xFF56667A.toInt()
        const val DIM = 0xFF1B232D.toInt()
        const val CYAN = 0xFF62D6FF.toInt()
        const val AMBER = 0xFFFFC168.toInt()
        const val RED = 0xFFFF5D5D.toInt()
        const val TRAIL = 24
        const val FRAME_MS = 100L
        const val ALT_RANGE_M = 300.0
        const val LEFT = 0
        const val CENTER = 1
        const val RIGHT = 2
    }

    private class Palette(val from: Int, val to: Int, val main: Int)

    /** Dolny podpis, np. „Wideo wróci na postoju”. Części rozdzielone „ · ” idą w osobnych liniach. */
    var caption: String = ""
        set(value) { field = value; invalidate() }

    private val thin = Typeface.create("sans-serif-thin", Typeface.NORMAL)
    private val light = Typeface.create("sans-serif-light", Typeface.NORMAL)
    private val mono = Typeface.MONOSPACE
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
    private val iconPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val clip = Path()
    private val shape = Path()
    private val box = RectF()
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

    private fun palette(mode: String) = when (mode) {
        "eco" -> Palette(0xFF5CF2C0.toInt(), 0xFFB6F36A.toInt(), 0xFFB6F36A.toInt())
        "sport" -> Palette(0xFFFF4D4D.toInt(), 0xFFFFA24D.toInt(), 0xFFFF7A4D.toInt())
        else -> Palette(0xFF62D6FF.toInt(), 0xFF5CF2C0.toInt(), 0xFF5CF2C0.toInt())
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(BG)
        val l = paddingLeft.toFloat()
        val t = paddingTop.toFloat()
        val w = (width - paddingLeft - paddingRight).toFloat()
        val h = (height - paddingTop - paddingBottom).toFloat()
        if (w <= 0 || h <= 0) return
        val s = tracker.snapshot()
        val pal = palette(s.mode)

        val fh = h * 0.13f
        val bodyH = h - fh
        val cx = l + w / 2f
        val cy = t + bodyH / 2f

        if (w / bodyH >= 2.5f) {
            // Szeroki ekran: przyrząd, liczby obok, pierścień na środku.
            val u = min(bodyH / 628f, w / 1840f)
            val gr = 210f * u
            val side = (w - 1812f * u) / 2f
            drawRing(canvas, s, pal, cx, cy, 295f * u)
            val gcx = l + side + gr
            drawGMeter(canvas, s, pal, gcx, cy, gr)
            drawGReadout(canvas, s, pal, gcx + gr + 16f * u, cy, LEFT, u)
            val hcx = l + w - side - gr
            drawRight(canvas, s, pal, hcx, cy, gr, hcx - gr - 16f * u, cy, RIGHT, u)
        } else {
            // Ekran 16:9: liczby pod przyrządami, żeby wykorzystać wysokość.
            val ringD = min(bodyH * 0.94f, w * 0.44f)
            val pad = w * 0.02f
            val sideW = (w - ringD) / 2f - pad
            val gd = min(sideW, bodyH * 0.64f)
            val u = gd / 420f
            val top = t + (bodyH - (gd + 130f * u)) / 2f
            val gcy = top + gd / 2f
            drawRing(canvas, s, pal, cx, cy, ringD / 2f)
            val gcx = l + pad + sideW / 2f
            drawGMeter(canvas, s, pal, gcx, gcy, gd / 2f)
            drawGReadout(canvas, s, pal, gcx, top + gd, CENTER, u)
            val hcx = l + w - pad - sideW / 2f
            drawRight(canvas, s, pal, hcx, gcy, gd / 2f, hcx, top + gd, CENTER, u)
        }
        drawFooter(canvas, s, pal, l + w * 0.02f, t + bodyH, w * 0.96f, fh)
    }

    // ---------- Pierścień na środku ----------

    private fun drawRing(canvas: Canvas, s: TripSnapshot, pal: Palette, cx: Float, cy: Float, r: Float) {
        val sport = s.mode == "sport"
        val score = s.smoothness
        val lit = if (sport) (s.gMagnitude * 100f).roundToInt().coerceIn(0, 100) else (score ?: 0)

        val rr = r * 0.888f
        box.set(cx - rr, cy - rr, cx + rr, cy + rr)
        stroke.strokeWidth = r * 0.08f
        stroke.pathEffect = null
        for (i in 0 until 100) {
            stroke.color = if (i < lit) mix(pal.from, pal.to, i / 99f) else DIM
            canvas.drawArc(box, -90f + i * 3.6f, 2.2f, false, stroke)
        }
        stroke.color = TEXT
        stroke.strokeWidth = max(2f, r * 0.008f)
        canvas.drawLine(cx, cy - r * 0.985f, cx, cy - r * 0.945f, stroke)
        stroke.color = LINE
        stroke.strokeWidth = max(1.5f, r * 0.004f)
        stroke.pathEffect = DashPathEffect(floatArrayOf(r * 0.004f, r * 0.036f), 0f)
        canvas.drawCircle(cx, cy, r * 0.784f, stroke)
        stroke.pathEffect = null

        label(canvas, if (sport) "Przeciążenie" else "Płynność jazdy", cx, cy - r * 0.40f, r * 0.058f, MUTED, CENTER)

        val value = if (sport) num(s.gMagnitude, 2) else (score?.toString() ?: "—")
        text.typeface = thin
        text.letterSpacing = -0.03f
        text.textAlign = Paint.Align.CENTER
        text.color = if (!sport && score == null) MUTED else pal.main
        text.textSize = r * 0.88f
        val limit = r * 1.2f
        val wide = text.measureText(value)
        if (wide > limit) text.textSize *= limit / wide
        canvas.drawText(value, cx, cy + text.textSize * 0.36f, text)
        text.letterSpacing = 0f

        val sub = when {
            sport -> "g · skala do 1,0"
            score == null -> "Wynik po 30 s jazdy"
            s.harshEvents == 0 -> "Bez ostrych manewrów"
            else -> "Ostre manewry: ${s.harshEvents}"
        }
        label(canvas, sub, cx, cy + r * 0.47f, r * 0.058f, TEXT, CENTER)
    }

    // ---------- G-metr ----------

    private fun drawGMeter(canvas: Canvas, s: TripSnapshot, pal: Palette, cx: Float, cy: Float, r: Float) {
        val scale = if (s.mode == "sport") 1.0f else 0.5f
        val ri = r * 0.852f
        ticks(canvas, cx, cy, r)

        val hair = max(1.5f, r * 0.006f)
        stroke.pathEffect = null
        stroke.strokeWidth = hair
        stroke.color = LINE
        canvas.drawCircle(cx, cy, ri, stroke)
        val z1 = s.calmG / scale * ri
        val z2 = s.harshG / scale * ri
        stroke.pathEffect = DashPathEffect(floatArrayOf(r * 0.01f, r * 0.03f), 0f)
        canvas.drawCircle(cx, cy, z2, stroke)
        stroke.pathEffect = null
        fill.shader = null
        fill.color = pal.main
        fill.alpha = 14
        canvas.drawCircle(cx, cy, z1, fill)
        stroke.color = pal.main
        stroke.alpha = 150
        canvas.drawCircle(cx, cy, z1, stroke)
        stroke.color = LINE
        stroke.alpha = 255
        val gap = z1 + r * 0.05f
        canvas.drawLine(cx - ri, cy, cx - gap, cy, stroke)
        canvas.drawLine(cx + gap, cy, cx + ri, cy, stroke)
        canvas.drawLine(cx, cy - ri, cx, cy - gap, stroke)
        canvas.drawLine(cx, cy + gap, cx, cy + ri, stroke)
        stroke.color = MUTED
        canvas.drawLine(cx - r * 0.035f, cy, cx + r * 0.035f, cy, stroke)
        canvas.drawLine(cx, cy - r * 0.035f, cx, cy + r * 0.035f, stroke)

        val tiny = r * 0.062f
        label(canvas, num(s.calmG, 2).substring(1), cx + z1 + r * 0.03f, cy + tiny * 1.3f, tiny, MUTED, LEFT, 0f)
        label(canvas, num(s.harshG, 2).substring(1), cx + z2 + r * 0.03f, cy + tiny * 1.3f, tiny, MUTED, LEFT, 0f)

        if (!s.sensorsAvailable) {
            label(canvas, "Brak czujników ruchu", cx, cy - r * 0.3f, r * 0.07f, MUTED, CENTER)
            trailCount = 0
            return
        }
        val zone = zoneColor(s, pal)
        if (s.calibrated) {
            // Kropka: odczuwane przeciążenie. Hamowanie w górę, skręt w lewo w prawo.
            val k = ri / scale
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
            fill.shader = null
            for (i in 1 until trailCount) {
                val idx = (trailHead - 1 - i + TRAIL) % TRAIL
                fill.color = zone
                fill.alpha = (110 * (1f - i / TRAIL.toFloat())).toInt()
                canvas.drawCircle(trailX[idx], trailY[idx], r * 0.016f, fill)
            }
            val glow = r * 0.12f
            fill.color = zone
            fill.alpha = 255
            fill.shader = RadialGradient(
                px, py, glow,
                intArrayOf(zone, zone and 0x00FFFFFF), floatArrayOf(0.25f, 1f), Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(px, py, glow, fill)
            fill.shader = null
            fill.color = 0xFFFFFFFF.toInt()
            canvas.drawCircle(px, py, r * 0.03f, fill)
        } else {
            // Przed ustaleniem przodu auta: sama siła jako pierścień.
            trailCount = 0
            stroke.color = zone
            stroke.strokeWidth = r * 0.02f
            canvas.drawCircle(cx, cy, (s.gMagnitude / scale * ri).coerceIn(r * 0.02f, ri), stroke)
        }
    }

    private fun drawGReadout(canvas: Canvas, s: TripSnapshot, pal: Palette, x: Float, y: Float, align: Int, u: Float) {
        if (s.mode == "sport") {
            readout(
                canvas, x, y, align, u, "Maks. hamowanie",
                s.maxBrakeG?.let { num(it, 2) } ?: "—", "g", pal.main,
                "Zakręt " + (s.maxLateralG?.let { num(it, 2) + " g" } ?: "—"), MUTED,
                if (s.calibrated) "Start " + num(s.maxAccelG ?: 0f, 2) + " g" else "Ustalam kierunek…", MUTED,
            )
        } else {
            readout(
                canvas, x, y, align, u, "Przeciążenie",
                num(s.gMagnitude, 2), "g", zoneColor(s, pal),
                if (s.calibrated) "Hamowanie ↑" else "Ustalam kierunek…", MUTED,
                "Maks. " + num(s.peakG, 2) + " g", MUTED,
            )
        }
    }

    // ---------- Prawy przyrząd: okno mapy albo horyzont ----------

    private fun drawRight(
        canvas: Canvas, s: TripSnapshot, pal: Palette, cx: Float, cy: Float, r: Float,
        rx: Float, ry: Float, align: Int, u: Float,
    ) {
        val lat = s.lat
        val lon = s.lon
        if (Prefs.mapWindow(context) && lat != null && lon != null) {
            val nav = NavHints.current
            drawMap(canvas, s, pal, cx, cy, r, lat, lon, nav)
            if (nav != null) {
                val eta = nav.eta.split("·").firstOrNull()?.trim().orEmpty()
                readout(
                    canvas, rx, ry, align, u, "Następny skręt",
                    nav.title, "", pal.main,
                    shorten(nav.text), TEXT, if (eta.isEmpty()) "" else "Przyjazd $eta", MUTED,
                )
            } else {
                drawAltReadout(canvas, s, rx, ry, align, u)
            }
        } else {
            drawHorizon(canvas, s, pal, cx, cy, r)
            drawAltReadout(canvas, s, rx, ry, align, u)
        }
    }

    private fun shorten(value: String) = if (value.length > 16) value.take(15) + "…" else value

    /**
     * Okno mapy: okolica z OpenStreetMap obrócona w kierunku jazdy, pozycja auta poniżej środka,
     * okrąg 250 m. Kafelki są jasne, więc filtr kolorów robi z nich ciemną mapę.
     */
    private fun drawMap(
        canvas: Canvas, s: TripSnapshot, pal: Palette, cx: Float, cy: Float, r: Float,
        lat: Double, lon: Double, nav: NavHint?,
    ) {
        val ri = r * 0.852f
        val bearing = s.bearingDeg ?: 0f
        ticks(canvas, cx, cy, r)

        // Znacznik północy na obwodzie.
        canvas.save()
        canvas.rotate(-bearing, cx, cy)
        shape.reset()
        shape.moveTo(cx, cy - r * 0.90f)
        shape.lineTo(cx - r * 0.035f, cy - r * 0.985f)
        shape.lineTo(cx + r * 0.035f, cy - r * 0.985f)
        shape.close()
        fill.shader = null
        fill.color = TEXT
        canvas.drawPath(shape, fill)
        canvas.restore()

        canvas.save()
        clip.reset()
        clip.addCircle(cx, cy, ri, Path.Direction.CW)
        canvas.clipPath(clip)
        fill.color = 0xFF0A1018.toInt()
        canvas.drawRect(cx - ri, cy - ri, cx + ri, cy + ri, fill)

        val zoom = 16
        val count = (1 shl zoom).toDouble()
        val latRad = Math.toRadians(lat)
        val xt = (lon + 180.0) / 360.0 * count
        val yt = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * count
        val metersPerPixel = 156543.03392 * cos(latRad) / count
        val scale = (ri / (300.0 / metersPerPixel)).toFloat()
        val my = cy + ri * 0.2f

        canvas.save()
        canvas.translate(cx, my)
        canvas.rotate(-bearing)
        canvas.scale(scale, scale)
        val reach = ri * 1.25f / scale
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
        fill.color = BG
        fill.shader = RadialGradient(
            cx, cy, ri,
            intArrayOf(0x0005070A, 0x0005070A, 0xD905070A.toInt()), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, ri, fill)
        fill.shader = null

        val hair = max(1.5f, r * 0.006f)
        val ring = (250.0 / metersPerPixel).toFloat() * scale
        stroke.color = TICK
        stroke.alpha = 255
        stroke.strokeWidth = hair
        stroke.pathEffect = DashPathEffect(floatArrayOf(r * 0.01f, r * 0.03f), 0f)
        canvas.drawCircle(cx, my, ring, stroke)
        stroke.pathEffect = null
        label(canvas, "250 m", cx + ring * 0.72f, my - ring * 0.72f, r * 0.058f, MUTED, LEFT, 0f)

        // Pozycja auta.
        val glow = r * 0.16f
        fill.color = pal.main
        fill.shader = RadialGradient(
            cx, my, glow, intArrayOf((pal.main and 0x00FFFFFF) or (0x8C shl 24), pal.main and 0x00FFFFFF),
            null, Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, my, glow, fill)
        fill.shader = null
        fill.color = pal.main
        shape.reset()
        shape.moveTo(cx, my - r * 0.10f)
        shape.lineTo(cx + r * 0.065f, my + r * 0.07f)
        shape.lineTo(cx, my + r * 0.03f)
        shape.lineTo(cx - r * 0.065f, my + r * 0.07f)
        shape.close()
        canvas.drawPath(shape, fill)

        // Strzałka manewru z powiadomienia Map Google.
        val icon = nav?.icon
        if (icon != null) {
            val size = ri * 0.34f
            box.set(cx - size / 2f, cy - ri * 0.80f, cx + size / 2f, cy - ri * 0.80f + size)
            canvas.drawBitmap(icon, null, box, iconPaint)
        }
        label(canvas, "© OpenStreetMap", cx, cy + ri * 0.90f, r * 0.045f, MUTED, CENTER, 0f)
        canvas.restore()

        stroke.color = LINE
        stroke.strokeWidth = hair
        canvas.drawCircle(cx, cy, ri, stroke)
    }

    // ---------- Horyzont wysokości ----------

    /**
     * Horyzont jak w samolocie, tylko pokazuje wysokość: linia to poziom morza.
     * Im wyżej jedziesz, tym niżej pod symbolem auta jest „morze”. Symbol pochyla się
     * razem z drogą (nachylenie z GPS, wyolbrzymione 3×, żeby było widać).
     */
    private fun drawHorizon(canvas: Canvas, s: TripSnapshot, pal: Palette, cx: Float, cy: Float, r: Float) {
        val ri = r * 0.852f
        val alt = s.altitudeM
        ticks(canvas, cx, cy, r)

        // Znacznik kierunku jazdy na obwodzie (góra = północ).
        val bearing = s.bearingDeg
        if (bearing != null) {
            canvas.save()
            canvas.rotate(bearing, cx, cy)
            shape.reset()
            shape.moveTo(cx, cy - r * 0.90f)
            shape.lineTo(cx - r * 0.035f, cy - r * 0.985f)
            shape.lineTo(cx + r * 0.035f, cy - r * 0.985f)
            shape.close()
            fill.shader = null
            fill.color = TEXT
            canvas.drawPath(shape, fill)
            canvas.restore()
        }

        canvas.save()
        clip.reset()
        clip.addCircle(cx, cy, ri, Path.Direction.CW)
        canvas.clipPath(clip)

        fill.color = BG
        fill.alpha = 255
        fill.shader = LinearGradient(
            0f, cy - ri, 0f, cy + ri, 0xFF070B14.toInt(), 0xFF0E1B30.toInt(), Shader.TileMode.CLAMP,
        )
        canvas.drawRect(cx - ri, cy - ri, cx + ri, cy + ri, fill)
        fill.shader = null

        val hair = max(1.5f, r * 0.006f)
        if (alt != null) {
            val seaY = cy + (alt / ALT_RANGE_M * ri).toFloat()
            if (seaY < cy + ri) {
                val top = max(seaY, cy - ri)
                fill.shader = LinearGradient(
                    0f, top, 0f, cy + ri, 0xFF0F4C57.toInt(), 0xFF06181D.toInt(), Shader.TileMode.CLAMP,
                )
                canvas.drawRect(cx - ri, top, cx + ri, cy + ri, fill)
                fill.shader = null
                // Fala: łagodna sinusoida zamiast prostej kreski.
                shape.reset()
                var x = cx - ri
                shape.moveTo(x, seaY)
                while (x <= cx + ri) {
                    shape.lineTo(x, seaY + sin((x - cx) / ri * 9.0).toFloat() * r * 0.012f)
                    x += r * 0.04f
                }
                stroke.pathEffect = null
                stroke.color = CYAN
                stroke.alpha = 50
                stroke.strokeWidth = r * 0.045f
                canvas.drawPath(shape, stroke)
                stroke.alpha = 255
                stroke.strokeWidth = max(2f, r * 0.011f)
                canvas.drawPath(shape, stroke)
                if (seaY - r * 0.05f > cy - ri * 0.7f) {
                    label(canvas, "0 m · morze", cx - ri * 0.62f, seaY - r * 0.04f, r * 0.056f, CYAN, LEFT)
                }
            }
            // Podziałka co 100 m (jak drabinka w samolocie).
            var v = (floor((alt - ALT_RANGE_M) / 100.0) * 100).toInt()
            while (v <= alt + ALT_RANGE_M) {
                val ty = cy + ((alt - v) / ALT_RANGE_M * ri).toFloat()
                // Bez kresek przy samym symbolu auta i przy krawędzi okręgu, żeby się nie nakładały.
                if (v != 0 && abs(ty - cy) > r * 0.13f && abs(ty - cy) < ri * 0.84f) {
                    stroke.color = TEXT
                    stroke.alpha = 115
                    stroke.strokeWidth = hair
                    canvas.drawLine(cx - r * 0.12f, ty, cx + r * 0.12f, ty, stroke)
                    label(canvas, v.toString(), cx + r * 0.16f, ty + r * 0.024f, r * 0.066f, 0xFFB9C6D4.toInt(), LEFT, 0f)
                }
                v += 100
            }
            stroke.alpha = 255
        }

        // Symbol auta: skrzydła pochylone jak droga.
        val grade = s.gradientPct ?: 0f
        val angle = Math.toDegrees(atan(grade / 100.0 * 3.0)).toFloat()
        val symbol = if (s.mode == "sport") pal.main else AMBER
        canvas.save()
        canvas.rotate(-angle, cx, cy)
        stroke.color = symbol
        stroke.alpha = 255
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
        fill.alpha = 255
        canvas.drawPath(shape, fill)
        canvas.restore()

        stroke.color = LINE
        stroke.strokeWidth = hair
        canvas.drawCircle(cx, cy, ri, stroke)
    }

    private fun drawAltReadout(canvas: Canvas, s: TripSnapshot, x: Float, y: Float, align: Int, u: Float) {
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
            canvas, x, y, align, u, "Wysokość",
            if (alt != null) approx + abs(alt).roundToInt() else "—", "m", TEXT,
            if (alt != null && alt < 0) "p.p.m." else "n.p.m.", MUTED,
            slope, CYAN,
        )
    }

    // ---------- Pasek trasy ----------

    private fun drawFooter(canvas: Canvas, s: TripSnapshot, pal: Palette, x: Float, y: Float, w: Float, h: Float) {
        stroke.pathEffect = null
        stroke.color = DIM
        stroke.alpha = 255
        stroke.strokeWidth = max(1.5f, h * 0.012f)
        canvas.drawLine(x, y, x + w, y, stroke)
        val cw = w / 6f
        val small = h * 0.15f
        val inset = cw * 0.10f

        // Tryb: aktywny podkreślony kolorem.
        var mx = x
        for (m in listOf("eco", "normal", "sport")) {
            val active = m == s.mode
            val width = label(canvas, m, mx, y + h * 0.58f, small, if (active) pal.main else MUTED, LEFT)
            if (active) {
                stroke.color = pal.main
                stroke.strokeWidth = max(2f, h * 0.022f)
                canvas.drawLine(mx, y + h * 0.70f, mx + width, y + h * 0.70f, stroke)
            }
            mx += width + small * 1.2f
        }

        val km = (s.distanceM / 1000.0).toFloat()
        val avg = if (s.movingMs > 0) s.distanceM / (s.movingMs / 1000.0) * 3.6 else null
        cell(canvas, x + cw + inset, y, h, "Czas", duration(s.tripMs), "")
        cell(canvas, x + cw * 2 + inset, y, h, "Dystans", num(km, if (km < 100f) 1 else 0), "km")
        cell(canvas, x + cw * 3 + inset, y, h, "Średnia", if (avg != null) avg.roundToInt().toString() else "—", "km/h")
        when (s.mode) {
            "eco" -> cell(canvas, x + cw * 4 + inset, y, h, "Płynnie", s.calmPct?.toString() ?: "—", "% czasu")
            "sport" -> cell(canvas, x + cw * 4 + inset, y, h, "Płynność", s.smoothness?.toString() ?: "—", "/100")
            else -> if (NavHints.current != null && Prefs.mapWindow(context)) {
                val parts = NavHints.current?.eta.orEmpty().split("·").map { it.trim() }
                cell(canvas, x + cw * 4 + inset, y, h, "Przyjazd", parts.getOrNull(0).orEmpty().ifEmpty { "—" }, parts.getOrNull(2) ?: parts.getOrNull(1).orEmpty())
            } else {
                val b = s.bearingDeg
                val degrees = if (b != null) String.format(pl, "%03d°", ((b.roundToInt() % 360) + 360) % 360) else ""
                cell(canvas, x + cw * 4 + inset, y, h, "Kierunek", if (b != null) compass(b) else "—", degrees)
            }
        }
        stroke.color = DIM
        stroke.strokeWidth = max(1.5f, h * 0.012f)
        for (i in 1..5) canvas.drawLine(x + cw * i, y + h * 0.22f, x + cw * i, y + h * 0.82f, stroke)

        // Podpis po prawej, każda część w swojej linii.
        val lines = caption.split(" · ").filter { it.isNotBlank() }.take(3)
        val lineH = small * 1.45f
        var ly = y + h * 0.54f - (lines.size - 1) * lineH / 2f + small * 0.35f
        for ((i, line) in lines.withIndex()) {
            label(canvas, line, x + w, ly, small * 0.92f, if (i == 0) TEXT else MUTED, RIGHT, 0.08f, cw * 0.92f)
            ly += lineH
        }
    }

    private fun cell(canvas: Canvas, x: Float, y: Float, h: Float, name: String, value: String, unit: String) {
        label(canvas, name, x, y + h * 0.36f, h * 0.15f, MUTED, LEFT)
        text.typeface = light
        text.letterSpacing = 0f
        text.textAlign = Paint.Align.LEFT
        text.color = TEXT
        text.textSize = h * 0.40f
        canvas.drawText(value, x, y + h * 0.82f, text)
        if (unit.isNotEmpty()) {
            val vw = text.measureText(value)
            text.color = MUTED
            text.textSize = h * 0.21f
            canvas.drawText(unit, x + vw + h * 0.07f, y + h * 0.82f, text)
        }
    }

    // ---------- Wspólne ----------

    /** 72 kreski na obwodzie przyrządu, górna jaśniejsza. */
    private fun ticks(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        stroke.pathEffect = null
        stroke.color = TICK
        stroke.alpha = 255
        stroke.strokeWidth = max(1.5f, r * 0.006f)
        for (i in 0 until 72) {
            val a = Math.toRadians(i * 5.0)
            val c = cos(a).toFloat()
            val sn = sin(a).toFloat()
            canvas.drawLine(cx + c * r * 0.908f, cy + sn * r * 0.908f, cx + c * r * 0.952f, cy + sn * r * 0.952f, stroke)
        }
        stroke.color = TEXT
        stroke.strokeWidth = max(2f, r * 0.009f)
        canvas.drawLine(cx, cy - r * 0.985f, cx, cy - r * 0.90f, stroke)
    }

    /** Blok: opis, duża wartość z jednostką i dwie linie pod spodem. */
    private fun readout(
        canvas: Canvas, x: Float, y: Float, align: Int, u: Float,
        name: String, value: String, unit: String, valueColor: Int,
        line1: String, line1Color: Int, line2: String, line2Color: Int,
    ) {
        val below = align == CENTER
        val small = 15f * u
        val big = (if (below) 46f else 54f) * u
        val nameY = if (below) y + 30f * u else y - 44f * u
        val valueY = if (below) y + 82f * u else y + 12f * u
        val l1Y = if (below) y + 108f * u else y + 46f * u
        val l2Y = if (below) y + 130f * u else y + 70f * u
        label(canvas, name, x, nameY, small, MUTED, align)

        text.typeface = light
        text.letterSpacing = 0f
        text.textAlign = Paint.Align.LEFT
        text.textSize = big
        var valueSize = big
        var vw = text.measureText(value)
        val room = (if (below) 300f else 150f) * u
        if (vw > room) {
            valueSize = big * room / vw
            vw = room
        }
        val unitSize = 24f * u
        text.textSize = unitSize
        val uw = text.measureText(unit)
        val gap = 6f * u
        val start = when (align) {
            LEFT -> x
            RIGHT -> x - vw - gap - uw
            else -> x - (vw + gap + uw) / 2f
        }
        text.textSize = valueSize
        text.color = valueColor
        canvas.drawText(value, start, valueY, text)
        text.textSize = unitSize
        text.color = MUTED
        canvas.drawText(unit, start + vw + gap, valueY, text)

        label(canvas, line1, x, l1Y, small, line1Color, align)
        label(canvas, line2, x, l2Y, small, line2Color, align)
    }

    /** Mały opis wersalikami, czcionką o stałej szerokości. Zwraca szerokość tekstu. */
    private fun label(
        canvas: Canvas, value: String, x: Float, y: Float, size: Float, color: Int, align: Int,
        spacing: Float = 0.14f, maxWidth: Float = 0f,
    ): Float {
        val shown = value.uppercase(pl)
        text.typeface = mono
        text.letterSpacing = spacing
        text.color = color
        text.textSize = max(size, 9f * resources.displayMetrics.density)
        var width = text.measureText(shown)
        if (maxWidth > 0f && width > maxWidth) {
            text.textSize = text.textSize * maxWidth / width
            width = maxWidth
        }
        text.textAlign = when (align) {
            LEFT -> Paint.Align.LEFT
            RIGHT -> Paint.Align.RIGHT
            else -> Paint.Align.CENTER
        }
        canvas.drawText(shown, x, y, text)
        text.letterSpacing = 0f
        return width
    }

    private fun zoneColor(s: TripSnapshot, pal: Palette) = when {
        s.gMagnitude > s.harshG -> RED
        s.gMagnitude > s.calmG -> AMBER
        else -> pal.main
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
