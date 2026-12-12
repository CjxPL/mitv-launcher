package pl.fouroptima.parktube.car

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import pl.fouroptima.parktube.Prefs
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sqrt

/** Stan trasy do narysowania na panelu. Przyspieszenia w g. */
data class TripSnapshot(
    /** Przyspieszenie „odczuwane” w płaszczyźnie poziomej: x w prawo, y w przód (hamowanie = y < 0). */
    val gX: Float,
    val gY: Float,
    /** Wartość bez kierunku, gdy kierunek jazdy nie jest jeszcze ustalony. */
    val gMagnitude: Float,
    val calibrated: Boolean,
    val peakG: Float,
    /** 0–100 albo null, dopóki nie ma dość danych. */
    val smoothness: Int?,
    val harshEvents: Int,
    val tripMs: Long,
    val distanceM: Double,
    val movingMs: Long,
    val altitudeM: Double?,
    val altitudeIsMsl: Boolean,
    val bearingDeg: Float?,
    /** Nachylenie drogi w % z wysokości GPS na ostatnich ~300 m (przybliżone). */
    val gradientPct: Float?,
    /** Ostatnia pozycja z GPS, do okna mapy. */
    val lat: Double?,
    val lon: Double?,
    /** Tryb panelu: eco, normal albo sport. Od niego zależą progi i to, co jest na środku. */
    val mode: String,
    val calmG: Float,
    val harshG: Float,
    /** Udział czasu jazdy poniżej progu „płynnie”, w %. */
    val calmPct: Int?,
    /** Maksima z trasy w g; null, dopóki kierunek jazdy nie jest ustalony. */
    val maxBrakeG: Float?,
    val maxAccelG: Float?,
    val maxLateralG: Float?,
    val sensorsAvailable: Boolean,
)

/**
 * Liczy dane do panelu podróży z czujników telefonu i GPS.
 *
 * Telefon musi leżeć nieruchomo (np. na ładowarce indukcyjnej). Kierunek „przód auta”
 * ustalamy sami: porównujemy przyspieszenie z akcelerometru ze zmianą prędkości z GPS
 * przy kilku przyspieszeniach i hamowaniach na prostej. Do tego czasu G-metr pokazuje
 * tylko siłę, bez kierunku. Wynik płynności kierunku nie potrzebuje.
 */
class TripTracker(private val context: Context) : SensorEventListener {

    private companion object {
        const val G = 9.81f
        const val MOVING_MPS = 1.4f      // ok. 5 km/h
        const val SPEED_FRESH_MS = 3_000L
        const val TAU_S = 0.5f           // wygładzanie: usuwa drgania, zostawia manewry
        const val CALM_G = 0.15f         // poniżej: jazda płynna
        const val HARSH_G = 0.30f        // powyżej: ostry manewr
        const val MIN_SCORED_S = 30      // wynik pokazujemy po 30 s jazdy
        const val CAL_MIN_DVDT = 1.0f    // m/s², wyraźne przyspieszenie lub hamowanie
        const val CAL_DONE_WEIGHT = 8f
        const val CAL_MAX_TURN_DEG = 10f
        const val MOVED_COS = 0.94f      // ok. 20°: telefon się przesunął → kalibracja od nowa
        const val MAX_ACCURACY_M = 30f
        const val GRADE_WINDOW_M = 300.0 // odcinek do liczenia nachylenia
        const val ALT_TAU_M = 60.0       // wygładzanie wysokości po przejechanym dystansie
    }

    private val sensorManager = context.getSystemService(SensorManager::class.java)
    private val locationManager = context.getSystemService(LocationManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val altitudeExecutor = Executors.newSingleThreadExecutor()
    private var gpsListener: LocationListener? = null
    private var running = false

    // Czujniki
    private val gravity = FloatArray(3)
    private var hasGravity = false
    private var gravityFromSensor = false
    private var hasLinearSensor = false
    private var lastSensorNs = 0L
    private var fu = 0f // wygładzone przyspieszenie poziome w układzie telefonu (m/s²)
    private var fv = 0f
    private var tickPeakG = 0f
    private var harshActive = false

    // Kalibracja kierunku jazdy
    private var calU = 0f
    private var calV = 0f
    private var calWeight = 0f
    private val calGravity = FloatArray(3)
    private var calGravitySet = false

    // GPS i trasa
    private var lastLocation: Location? = null
    private var lastSpeed = 0f
    private var lastSpeedAt = 0L
    private var lastFixSpeed: Float? = null
    private var lastFixAt = 0L
    private var lastFixBearing: Float? = null
    private var tripStartedAt = 0L
    private var distanceM = 0.0
    private var movingMs = 0L
    private var penalty = 0f
    private var scoredSeconds = 0
    private var harshEvents = 0
    private var peakG = 0f
    private var altitudeM: Double? = null
    private var altitudeIsMsl = false
    private var bearingDeg: Float? = null
    private var smoothAlt: Double? = null
    private var smoothAltAtM = 0.0
    private val altTrack = ArrayDeque<Pair<Double, Double>>() // (dystans, wygładzona wysokość)
    private var gradientPct: Float? = null
    private var calmSeconds = 0

    // Bieżące wartości dla dźwięku (czytane z wątku audio).
    @Volatile var liveMoving = false
        private set
    @Volatile var liveSpeed = 0f
        private set
    /** Przyspieszenie do przodu w g; przed ustaleniem kierunku przybliżone siłą przeciążenia. */
    @Volatile var liveAccelG = 0f
        private set
    private var maxBrake = 0f
    private var maxAccel = 0f
    private var maxLateral = 0f

    // ---------- Podgląd na telefonie: udawana jazda ----------

    var demo = false
        private set
    private var demoStart = 0L
    private var demoLast = 0L
    private var demoLat = 52.2495
    private var demoLon = 21.0700
    private var demoDist = 0.0
    private var demoPeak = 0f
    private var demoBrake = 0f
    private var demoAccel = 0f
    private var demoLateral = 0f

    /** Włącza udawaną jazdę (pętla 24 s): ruszenie, jazda, zakręt, hamowanie, postój. Bez czujników i GPS. */
    fun startDemo() {
        demo = true
        demoStart = SystemClock.elapsedRealtime()
        demoLast = demoStart
    }

    private fun demoSnapshot(): TripSnapshot {
        val now = SystemClock.elapsedRealtime()
        val el = (now - demoStart) / 1000f
        val dt = ((now - demoLast) / 1000f).coerceIn(0f, 0.5f)
        demoLast = now
        val c = el % 24f
        fun wave(from: Float, len: Float) = kotlin.math.sin((c - from) / len * Math.PI).toFloat()
        val forward: Float
        val lateral: Float
        val speed: Float
        when {
            c < 6f -> { forward = 0.06f + 0.30f * wave(0f, 6f); lateral = 0f; speed = 20f * c / 6f }
            c < 10f -> { forward = 0.02f * kotlin.math.sin(c * 7f); lateral = 0.03f * kotlin.math.sin(c * 5f); speed = 20f }
            c < 14f -> { forward = 0.02f; lateral = 0.32f * wave(10f, 4f); speed = 20f }
            c < 18f -> { forward = -0.50f * wave(14f, 4f); lateral = 0f; speed = 20f * (18f - c) / 4f }
            c < 20f -> { forward = 0f; lateral = 0f; speed = 0f }
            else -> { forward = 0.12f * wave(20f, 4f); lateral = -0.12f * wave(20f, 4f); speed = 10f * (c - 20f) / 4f }
        }
        val mag = hypot(forward, lateral)
        demoPeak = max(demoPeak, mag)
        demoBrake = max(demoBrake, -forward)
        demoAccel = max(demoAccel, forward)
        demoLateral = max(demoLateral, abs(lateral))
        val bearing = (45f + el * 3f) % 360f
        val step = speed * dt
        demoDist += step
        val rad = Math.toRadians(bearing.toDouble())
        demoLat += step * kotlin.math.cos(rad) / 111_320.0
        demoLon += step * kotlin.math.sin(rad) / (111_320.0 * kotlin.math.cos(Math.toRadians(demoLat)))
        liveMoving = speed > MOVING_MPS
        liveSpeed = speed
        liveAccelG = max(0f, forward)
        return TripSnapshot(
            gX = lateral,
            gY = forward,
            gMagnitude = mag,
            calibrated = true,
            peakG = demoPeak,
            smoothness = if (el < 5f) null else 87,
            harshEvents = if (el < 16f) 0 else ((el - 16f) / 24f).toInt() + 1,
            tripMs = 42 * 60_000L + (el * 1000).toLong(),
            distanceM = 31_400.0 + demoDist,
            movingMs = 39 * 60_000L + (el * 1000).toLong(),
            altitudeM = 182.0 + 20.0 * kotlin.math.sin(el / 30.0),
            altitudeIsMsl = true,
            bearingDeg = bearing,
            gradientPct = (4.0 * kotlin.math.cos(el / 30.0)).toFloat(),
            lat = demoLat,
            lon = demoLon,
            mode = mode,
            calmG = calmG,
            harshG = harshG,
            calmPct = 78,
            maxBrakeG = demoBrake,
            maxAccelG = demoAccel,
            maxLateralG = demoLateral,
            sensorsAvailable = true,
        )
    }

    fun start() {
        if (demo) return
        if (running) return
        running = true
        subscribeSensors()
        subscribeGps()
        handler.postDelayed(tick, 1_000L)
    }

    fun stop() {
        running = false
        handler.removeCallbacks(tick)
        try { sensorManager.unregisterListener(this) } catch (_: Exception) { }
        gpsListener?.let { l -> try { locationManager.removeUpdates(l) } catch (_: Exception) { } }
        gpsListener = null
    }

    fun release() {
        stop()
        altitudeExecutor.shutdownNow()
    }

    private val mode: String get() = Prefs.driveMode(context)
    private val calmG: Float get() = when (mode) { "eco" -> 0.10f; "sport" -> 0.30f; else -> CALM_G }
    private val harshG: Float get() = when (mode) { "eco" -> 0.20f; "sport" -> 0.60f; else -> HARSH_G }

    fun snapshot(): TripSnapshot {
        if (demo) return demoSnapshot()
        val (u, v) = fu to fv
        val mag = hypot(u, v) / G
        val calibrated = calWeight >= CAL_DONE_WEIGHT
        var gx = 0f
        var gy = 0f
        if (calibrated) {
            val n = hypot(calU, calV)
            val fx = calU / n
            val fy = calV / n
            // Odczuwane przeciążenie: w prawo przy skręcie w lewo, do przodu przy hamowaniu.
            gx = (u * -fy + v * fx) / G   // a · lewo
            gy = (u * fx + v * fy) / G    // a · przód
        }
        val now = SystemClock.elapsedRealtime()
        return TripSnapshot(
            gX = gx,
            gY = gy,
            gMagnitude = mag,
            calibrated = calibrated,
            peakG = peakG,
            smoothness = if (scoredSeconds >= MIN_SCORED_S) {
                (100f * (1f - penalty / scoredSeconds)).toInt().coerceIn(0, 100)
            } else null,
            harshEvents = harshEvents,
            tripMs = if (tripStartedAt == 0L) 0L else now - tripStartedAt,
            distanceM = distanceM,
            movingMs = movingMs,
            altitudeM = altitudeM,
            altitudeIsMsl = altitudeIsMsl,
            bearingDeg = bearingDeg,
            gradientPct = gradientPct,
            lat = lastLocation?.latitude,
            lon = lastLocation?.longitude,
            mode = mode,
            calmG = calmG,
            harshG = harshG,
            calmPct = if (scoredSeconds >= MIN_SCORED_S) calmSeconds * 100 / scoredSeconds else null,
            maxBrakeG = if (calibrated) maxBrake else null,
            maxAccelG = if (calibrated) maxAccel else null,
            maxLateralG = if (calibrated) maxLateral else null,
            sensorsAvailable = hasGravity,
        )
    }

    // ---------- Czujniki ----------

    private fun subscribeSensors() {
        val grav = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
        val linear = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
        val accel = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        gravityFromSensor = grav != null
        hasLinearSensor = linear != null
        if (grav != null) sensorManager.registerListener(this, grav, SensorManager.SENSOR_DELAY_GAME)
        if (linear != null) {
            sensorManager.registerListener(this, linear, SensorManager.SENSOR_DELAY_GAME)
        }
        // Bez czujnika przyspieszenia liniowego liczymy je sami z surowego akcelerometru.
        if ((linear == null || grav == null) && accel != null) {
            sensorManager.registerListener(this, accel, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_GRAVITY -> {
                System.arraycopy(event.values, 0, gravity, 0, 3)
                hasGravity = true
                checkPhoneMoved()
            }
            Sensor.TYPE_LINEAR_ACCELERATION -> onLinear(event.values, event.timestamp)
            Sensor.TYPE_ACCELEROMETER -> {
                if (!gravityFromSensor) {
                    // Grawitacja jako bardzo wolna średnia akcelerometru.
                    val a = 0.98f
                    if (!hasGravity) {
                        System.arraycopy(event.values, 0, gravity, 0, 3)
                        hasGravity = true
                    } else {
                        for (i in 0..2) gravity[i] = a * gravity[i] + (1 - a) * event.values[i]
                    }
                    checkPhoneMoved()
                }
                if (!hasLinearSensor) {
                    val lin = FloatArray(3) { event.values[it] - gravity[it] }
                    onLinear(lin, event.timestamp)
                }
            }
        }
    }

    /** Rzut przyspieszenia na płaszczyznę poziomą i wygładzenie. */
    private fun onLinear(a: FloatArray, timestampNs: Long) {
        if (!hasGravity) return
        val gn = sqrt(gravity[0] * gravity[0] + gravity[1] * gravity[1] + gravity[2] * gravity[2])
        if (gn < 1f) return
        val zx = gravity[0] / gn
        val zy = gravity[1] / gn
        val zz = gravity[2] / gn
        // e1: oś X telefonu rzutowana na poziom (albo oś Y, gdy X jest prawie pionowa).
        var e1x = 1f - zx * zx
        var e1y = -zx * zy
        var e1z = -zx * zz
        var n = sqrt(e1x * e1x + e1y * e1y + e1z * e1z)
        if (n < 0.3f) {
            e1x = -zy * zx; e1y = 1f - zy * zy; e1z = -zy * zz
            n = sqrt(e1x * e1x + e1y * e1y + e1z * e1z)
        }
        e1x /= n; e1y /= n; e1z /= n
        // e2 = góra × e1 (obrót o 90° w lewo, patrząc z góry)
        val e2x = zy * e1z - zz * e1y
        val e2y = zz * e1x - zx * e1z
        val e2z = zx * e1y - zy * e1x

        val u = a[0] * e1x + a[1] * e1y + a[2] * e1z
        val v = a[0] * e2x + a[1] * e2y + a[2] * e2z

        val dt = if (lastSensorNs == 0L) 0.02f else ((timestampNs - lastSensorNs) / 1e9f).coerceIn(0.001f, 0.2f)
        lastSensorNs = timestampNs
        val alpha = dt / (TAU_S + dt)
        fu += alpha * (u - fu)
        fv += alpha * (v - fv)

        val g = hypot(fu, fv) / G
        liveMoving = isMoving()
        liveSpeed = lastSpeed
        liveAccelG = if (calWeight >= CAL_DONE_WEIGHT) {
            max(0f, (fu * calU + fv * calV) / hypot(calU, calV) / G)
        } else g * 0.6f
        if (isMoving()) {
            tickPeakG = max(tickPeakG, g)
            peakG = max(peakG, g)
            val harsh = harshG
            if (!harshActive && g > harsh) {
                harshActive = true
                harshEvents++
            } else if (harshActive && g < harsh * 0.67f) {
                harshActive = false
            }
            if (calWeight >= CAL_DONE_WEIGHT) {
                val n = hypot(calU, calV)
                val forward = (fu * calU + fv * calV) / n / G
                val lateral = (fu * -calV + fv * calU) / n / G
                maxBrake = max(maxBrake, -forward)
                maxAccel = max(maxAccel, forward)
                maxLateral = max(maxLateral, abs(lateral))
            }
        }
    }

    /** Telefon obrócony o ponad ~20° od chwili kalibracji = kierunek trzeba ustalić od nowa. */
    private fun checkPhoneMoved() {
        if (!calGravitySet) return
        val a = gravity
        val b = calGravity
        val na = sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2])
        val nb = sqrt(b[0] * b[0] + b[1] * b[1] + b[2] * b[2])
        if (na < 1f || nb < 1f) return
        val cos = (a[0] * b[0] + a[1] * b[1] + a[2] * b[2]) / (na * nb)
        if (cos < MOVED_COS) {
            calU = 0f; calV = 0f; calWeight = 0f
            calGravitySet = false
        }
    }

    // ---------- GPS ----------

    private fun subscribeGps() {
        if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) return
        try {
            val listener = LocationListener { onLocation(it) }
            locationManager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER, 1_000L, 0f, listener, Looper.getMainLooper()
            )
            gpsListener = listener
        } catch (_: SecurityException) {
        } catch (_: IllegalArgumentException) {
        }
    }

    private fun onLocation(loc: Location) {
        val now = SystemClock.elapsedRealtime()
        if (loc.hasSpeed()) {
            lastSpeed = loc.speed
            lastSpeedAt = now
            if (loc.speed > MOVING_MPS && tripStartedAt == 0L) tripStartedAt = now
        }
        if (loc.hasBearing() && loc.hasSpeed() && loc.speed > 2f) bearingDeg = loc.bearing

        if (!loc.hasAccuracy() || loc.accuracy <= MAX_ACCURACY_M) {
            val prev = lastLocation
            if (prev != null && isMoving()) {
                val d = prev.distanceTo(loc)
                val dtS = max((loc.elapsedRealtimeNanos - prev.elapsedRealtimeNanos) / 1e9, 0.5)
                if (d / dtS < 70.0) distanceM += d // odrzucamy skoki GPS (> 250 km/h)
            }
            lastLocation = loc
            if (loc.hasAltitude()) updateAltitude(loc)
        }
        calibrate(loc, now)
    }

    /** Zmiana prędkości z GPS mówi, czy auto przyspiesza czy hamuje — stąd wiemy, gdzie jest przód. */
    private fun calibrate(loc: Location, now: Long) {
        if (!loc.hasSpeed()) return
        val prevSpeed = lastFixSpeed
        val prevBearing = lastFixBearing
        val dtS = (now - lastFixAt) / 1000f
        lastFixSpeed = loc.speed
        lastFixAt = now
        lastFixBearing = if (loc.hasBearing()) loc.bearing else null
        if (prevSpeed == null || dtS < 0.5f || dtS > 2.5f) return
        if (loc.speed < 3f && prevSpeed < 3f) return
        val bearing = lastFixBearing
        if (prevBearing != null && bearing != null) {
            var turn = abs(bearing - prevBearing)
            if (turn > 180f) turn = 360f - turn
            if (turn > CAL_MAX_TURN_DEG) return // w zakręcie przyspieszenie nie wskazuje przodu
        }
        val dvdt = (loc.speed - prevSpeed) / dtS
        if (abs(dvdt) < CAL_MIN_DVDT) return
        val sign = if (dvdt > 0) 1f else -1f
        calU += sign * fu
        calV += sign * fv
        calWeight += abs(dvdt)
        if (!calGravitySet && hasGravity) {
            System.arraycopy(gravity, 0, calGravity, 0, 3)
            calGravitySet = true
        }
    }

    private fun updateAltitude(loc: Location) {
        if (Build.VERSION.SDK_INT >= 34) {
            val copy = Location(loc)
            try {
                altitudeExecutor.execute {
                    val msl = try {
                        android.location.altitude.AltitudeConverter()
                            .addMslAltitudeToLocation(context, copy)
                        if (copy.hasMslAltitude()) copy.mslAltitudeMeters else null
                    } catch (_: Throwable) {
                        null
                    }
                    handler.post {
                        if (msl != null) {
                            altitudeM = msl
                            altitudeIsMsl = true
                        } else {
                            altitudeM = loc.altitude
                            altitudeIsMsl = false
                        }
                        trackGradient(altitudeM!!)
                    }
                }
            } catch (_: Exception) {
            }
        } else {
            altitudeM = loc.altitude
            altitudeIsMsl = false
            trackGradient(loc.altitude)
        }
    }

    /**
     * Nachylenie: różnica wygładzonej wysokości na ostatnich 300 m drogi.
     * GPS mierzy wysokość z błędem kilku–kilkunastu metrów, więc wynik jest orientacyjny.
     */
    private fun trackGradient(alt: Double) {
        val prev = smoothAlt
        val dist = distanceM
        smoothAlt = if (prev == null) alt else {
            val k = ((dist - smoothAltAtM) / ALT_TAU_M).coerceIn(0.0, 1.0)
            prev + k * (alt - prev)
        }
        smoothAltAtM = dist
        if (!isMoving()) return
        val a = smoothAlt ?: return
        val last = altTrack.lastOrNull()
        if (last == null || dist - last.first >= 20.0) altTrack.addLast(dist to a)
        while (altTrack.size > 2 && dist - altTrack[1].first >= GRADE_WINDOW_M) altTrack.removeFirst()
        val first = altTrack.firstOrNull() ?: return
        val span = dist - first.first
        gradientPct = if (span >= GRADE_WINDOW_M * 0.8) {
            ((a - first.second) / span * 100.0).toFloat().coerceIn(-20f, 20f)
        } else null
    }

    // ---------- Co sekundę ----------

    private fun isMoving(): Boolean =
        SystemClock.elapsedRealtime() - lastSpeedAt < SPEED_FRESH_MS && lastSpeed > MOVING_MPS

    private val tick = object : Runnable {
        override fun run() {
            if (isMoving()) {
                movingMs += 1_000L
                scoredSeconds++
                penalty += when {
                    tickPeakG > harshG -> 3f
                    tickPeakG > calmG -> 1f
                    else -> 0f
                }
                if (tickPeakG <= calmG) calmSeconds++
            }
            tickPeakG = 0f
            if (running) handler.postDelayed(this, 1_000L)
        }
    }
}
