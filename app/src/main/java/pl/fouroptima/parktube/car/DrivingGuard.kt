package pl.fouroptima.parktube.car

import android.Manifest
import android.content.pm.PackageManager
import android.location.LocationListener
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.car.app.CarContext
import androidx.car.app.hardware.CarHardwareManager
import androidx.car.app.hardware.common.CarValue
import androidx.car.app.hardware.common.OnCarDataAvailableListener
import androidx.car.app.hardware.info.Speed
import androidx.core.content.ContextCompat
import kotlin.math.abs

/**
 * Strażnik postoju. Wideo jest odblokowane tylko wtedy, gdy auto stoi.
 *
 * Źródła prędkości: najpierw czujnik auta (Android Auto), zapasowo GPS telefonu.
 * Zasada „w razie wątpliwości blokuj": brak danych przez 10 s = blokada.
 */
class DrivingGuard(
    private val carContext: CarContext,
    private val onStateChanged: (blocked: Boolean, reason: String) -> Unit,
) {
    private companion object {
        const val MOVING_MPS = 1.4f        // ok. 5 km/h → blokada od razu
        const val STOPPED_MPS = 0.5f       // poniżej ok. 2 km/h → liczymy postój
        const val STOP_CONFIRM_MS = 3_000L // tyle musi trwać postój, żeby odblokować
        const val NO_DATA_MS = 10_000L
        const val CAR_PRIORITY_MS = 3_000L // świeże dane z auta mają pierwszeństwo przed GPS
    }

    private val handler = Handler(Looper.getMainLooper())
    private var lastSampleAt = 0L
    private var lastCarSampleAt = 0L
    private var stoppedSince: Long? = null
    private var carListener: OnCarDataAvailableListener<Speed>? = null
    private var gpsListener: LocationListener? = null

    var blocked = true
        private set
    private var reason = "Czekam na dane o prędkości…"

    fun start() {
        blocked = true
        reason = "Czekam na dane o prędkości…"
        lastSampleAt = 0L
        lastCarSampleAt = 0L
        stoppedSince = null
        onStateChanged(blocked, reason)
        subscribeCarSpeed()
        subscribeGps()
        handler.post(tick)
    }

    fun stop() {
        handler.removeCallbacks(tick)
        carListener?.let { l ->
            try {
                carContext.getCarService(CarHardwareManager::class.java).carInfo.removeSpeedListener(l)
            } catch (_: Exception) { }
        }
        carListener = null
        gpsListener?.let { l ->
            try {
                carContext.getSystemService(LocationManager::class.java).removeUpdates(l)
            } catch (_: Exception) { }
        }
        gpsListener = null
    }

    fun restart() {
        stop()
        start()
    }

    private fun onSpeed(mps: Float) {
        val now = SystemClock.elapsedRealtime()
        lastSampleAt = now
        when {
            mps > MOVING_MPS -> {
                stoppedSince = null
                update(true, "Auto jest w ruchu")
            }
            mps < STOPPED_MPS -> if (stoppedSince == null) stoppedSince = now
            else -> stoppedSince = null // toczy się powoli — nie potwierdzamy postoju
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            val now = SystemClock.elapsedRealtime()
            if (lastSampleAt == 0L || now - lastSampleAt > NO_DATA_MS) {
                stoppedSince = null
                update(true, "Brak danych o prędkości.\nWłącz lokalizację w telefonie.")
            } else {
                val since = stoppedSince
                if (since != null && now - since >= STOP_CONFIRM_MS) update(false, "")
            }
            handler.postDelayed(this, 1_000L)
        }
    }

    private fun update(newBlocked: Boolean, newReason: String) {
        if (newBlocked == blocked && newReason == reason) return
        blocked = newBlocked
        reason = newReason
        onStateChanged(blocked, reason)
    }

    private fun subscribeCarSpeed() {
        try {
            val carInfo = carContext.getCarService(CarHardwareManager::class.java).carInfo
            val listener = OnCarDataAvailableListener<Speed> { speed ->
                val raw = speed.rawSpeedMetersPerSecond
                val shown = speed.displaySpeedMetersPerSecond
                val value: Float? = when {
                    raw.status == CarValue.STATUS_SUCCESS -> raw.value
                    shown.status == CarValue.STATUS_SUCCESS -> shown.value
                    else -> null
                }
                if (value != null) {
                    lastCarSampleAt = SystemClock.elapsedRealtime()
                    onSpeed(abs(value))
                }
            }
            carInfo.addSpeedListener(ContextCompat.getMainExecutor(carContext), listener)
            carListener = listener
        } catch (_: Exception) {
            // Brak zgody CAR_SPEED albo auto nie podaje prędkości — zostaje GPS.
        }
    }

    private fun subscribeGps() {
        if (carContext.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) return
        try {
            val lm = carContext.getSystemService(LocationManager::class.java)
            val listener = LocationListener { loc ->
                val carIsFresh = SystemClock.elapsedRealtime() - lastCarSampleAt < CAR_PRIORITY_MS
                if (loc.hasSpeed() && !carIsFresh) onSpeed(loc.speed)
            }
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1_000L, 0f, listener, Looper.getMainLooper())
            gpsListener = listener
        } catch (_: SecurityException) {
        } catch (_: IllegalArgumentException) {
        }
    }
}
