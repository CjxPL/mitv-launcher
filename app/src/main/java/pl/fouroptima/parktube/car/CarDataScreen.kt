package pl.fouroptima.parktube.car

import android.os.Handler
import android.os.Looper
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.hardware.CarHardwareManager
import androidx.car.app.hardware.common.CarValue
import androidx.car.app.hardware.common.OnCarDataAvailableListener
import androidx.car.app.hardware.info.Accelerometer
import androidx.car.app.hardware.info.CarHardwareLocation
import androidx.car.app.hardware.info.CarSensors
import androidx.car.app.hardware.info.Compass
import androidx.car.app.hardware.info.EnergyLevel
import androidx.car.app.hardware.info.Gyroscope
import androidx.car.app.hardware.info.Mileage
import androidx.car.app.hardware.info.Model
import androidx.car.app.hardware.info.Speed
import androidx.car.app.model.Action
import androidx.car.app.model.Header
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Test: które dane podaje samochód przez Android Auto. Każdy wiersz pokazuje wartość albo powód,
 * dla którego jej nie ma. Wynik zapisujemy, żeby był widoczny też w aplikacji na telefonie.
 */
class CarDataScreen(carContext: CarContext) : Screen(carContext), DefaultLifecycleObserver {

    private val results = linkedMapOf(
        "model" to "czekam…",
        "fuel" to "czekam…",
        "mileage" to "czekam…",
        "speed" to "czekam…",
        "sensors" to "czekam…",
        "location" to "czekam…",
    )
    private var accel = "czekam"
    private var gyro = "czekam"
    private var compass = "czekam"

    private val handler = Handler(Looper.getMainLooper())
    private var refreshQueued = false
    private val executor get() = ContextCompat.getMainExecutor(carContext)
    private val hardware get() = carContext.getCarService(CarHardwareManager::class.java)

    private val energyListener = OnCarDataAvailableListener<EnergyLevel> { e ->
        val parts = mutableListOf<String>()
        e.fuelPercent.takeIf { it.status == CarValue.STATUS_SUCCESS }?.value?.let { parts += "paliwo ${it.roundToInt()}%" }
        e.batteryPercent.takeIf { it.status == CarValue.STATUS_SUCCESS }?.value?.let { parts += "bateria ${it.roundToInt()}%" }
        e.rangeRemainingMeters.takeIf { it.status == CarValue.STATUS_SUCCESS }?.value?.let { parts += "zasięg ${(it / 1000f).roundToInt()} km" }
        e.energyIsLow.takeIf { it.status == CarValue.STATUS_SUCCESS }?.value?.let { if (it) parts += "niski poziom" }
        set("fuel", if (parts.isEmpty()) "auto nie podaje (" + why(e.fuelPercent) + ")" else parts.joinToString(", "))
    }
    private val mileageListener = OnCarDataAvailableListener<Mileage> { m ->
        val v = m.odometerMeters
        set("mileage", if (v.status == CarValue.STATUS_SUCCESS && v.value != null) {
            String.format(Locale("pl", "PL"), "%,d km", (v.value!! / 1000f).roundToInt())
        } else "auto nie podaje (" + why(v) + ")")
    }
    private val speedListener = OnCarDataAvailableListener<Speed> { s ->
        val v = s.rawSpeedMetersPerSecond.takeIf { it.status == CarValue.STATUS_SUCCESS } ?: s.displaySpeedMetersPerSecond
        set("speed", if (v.status == CarValue.STATUS_SUCCESS && v.value != null) {
            "działa: ${(v.value!! * 3.6f).roundToInt()} km/h"
        } else "auto nie podaje (" + why(v) + ")")
    }
    private val accelListener = OnCarDataAvailableListener<Accelerometer> { a -> accel = mark(a.forces); sensors() }
    private val gyroListener = OnCarDataAvailableListener<Gyroscope> { g -> gyro = mark(g.rotations); sensors() }
    private val compassListener = OnCarDataAvailableListener<Compass> { c -> compass = mark(c.orientations); sensors() }
    private val locationListener = OnCarDataAvailableListener<CarHardwareLocation> { l ->
        set("location", if (l.location.status == CarValue.STATUS_SUCCESS) "działa" else "auto nie podaje (" + why(l.location) + ")")
    }

    init {
        lifecycle.addObserver(this)
    }

    override fun onCreate(owner: LifecycleOwner) {
        val needed = listOf(
            "com.google.android.gms.permission.CAR_FUEL",
            "com.google.android.gms.permission.CAR_MILEAGE",
            "com.google.android.gms.permission.CAR_SPEED",
        ).filter { carContext.checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
        if (needed.isEmpty()) {
            subscribe()
        } else {
            try {
                carContext.requestPermissions(needed) { _, _ -> subscribe() }
            } catch (_: Exception) {
                subscribe()
            }
        }
    }

    override fun onDestroy(owner: LifecycleOwner) {
        val info = try { hardware.carInfo } catch (_: Exception) { null }
        val sensors = try { hardware.carSensors } catch (_: Exception) { null }
        safe { info?.removeEnergyLevelListener(energyListener) }
        safe { info?.removeMileageListener(mileageListener) }
        safe { info?.removeSpeedListener(speedListener) }
        safe { sensors?.removeAccelerometerListener(accelListener) }
        safe { sensors?.removeGyroscopeListener(gyroListener) }
        safe { sensors?.removeCompassListener(compassListener) }
        safe { sensors?.removeCarHardwareLocationListener(locationListener) }
        handler.removeCallbacksAndMessages(null)
    }

    private fun subscribe() {
        val info = try { hardware.carInfo } catch (e: Exception) {
            results.keys.forEach { results[it] = "brak dostępu: " + (e.message ?: "błąd") }
            invalidate()
            return
        }
        guard("model") {
            info.fetchModel(executor) { m ->
                val parts = listOfNotNull(value(m.manufacturer), value(m.name), value(m.year)?.toString())
                set("model", if (parts.isEmpty()) "auto nie podaje (" + why(m.name) + ")" else parts.joinToString(" "))
            }
        }
        guard("fuel") { info.addEnergyLevelListener(executor, energyListener) }
        guard("mileage") { info.addMileageListener(executor, mileageListener) }
        guard("speed") { info.addSpeedListener(executor, speedListener) }
        val sensors = try { hardware.carSensors } catch (_: Exception) { null }
        if (sensors == null) {
            set("sensors", "brak dostępu")
            set("location", "brak dostępu")
        } else {
            guard("sensors") { sensors.addAccelerometerListener(CarSensors.UPDATE_RATE_NORMAL, executor, accelListener) }
            guard("sensors") { sensors.addGyroscopeListener(CarSensors.UPDATE_RATE_NORMAL, executor, gyroListener) }
            guard("sensors") { sensors.addCompassListener(CarSensors.UPDATE_RATE_NORMAL, executor, compassListener) }
            guard("location") { sensors.addCarHardwareLocationListener(CarSensors.UPDATE_RATE_NORMAL, executor, locationListener) }
        }
        // Po 10 s to, co nadal „czeka”, oznaczamy jako brak odpowiedzi auta.
        handler.postDelayed({
            results.keys.toList().forEach { if (results[it] == "czekam…") results[it] = "brak odpowiedzi auta" }
            if (accel == "czekam") accel = "✗"
            if (gyro == "czekam") gyro = "✗"
            if (compass == "czekam") compass = "✗"
            sensors()
            save()
            invalidate()
        }, 10_000L)
    }

    private fun sensors() {
        set("sensors", "przyspieszenie $accel · żyroskop $gyro · kompas $compass")
    }

    private fun mark(v: CarValue<*>) = if (v.status == CarValue.STATUS_SUCCESS) "✓" else "✗"

    private fun <T> value(v: CarValue<T>): T? = if (v.status == CarValue.STATUS_SUCCESS) v.value else null

    private fun why(v: CarValue<*>) = when (v.status) {
        CarValue.STATUS_UNIMPLEMENTED -> "nieobsługiwane"
        CarValue.STATUS_UNAVAILABLE -> "niedostępne teraz"
        else -> "nieznane"
    }

    private fun guard(key: String, block: () -> Unit) {
        try {
            block()
        } catch (_: SecurityException) {
            set(key, "brak zgody (nadaj ją na telefonie)")
        } catch (e: Exception) {
            set(key, "błąd: " + (e.message ?: e.javaClass.simpleName))
        }
    }

    private fun safe(block: () -> Unit) {
        try { block() } catch (_: Exception) { }
    }

    private fun set(key: String, value: String) {
        if (results[key] == value) return
        results[key] = value
        save()
        if (!refreshQueued) {
            refreshQueued = true
            handler.postDelayed({
                refreshQueued = false
                invalidate()
            }, 1_000L)
        }
    }

    private fun save() {
        val text = results.entries.joinToString("\n") { "${label(it.key)}: ${it.value}" }
        carContext.getSharedPreferences("parktube", android.content.Context.MODE_PRIVATE)
            .edit().putString("car_data_report", text).apply()
    }

    private fun label(key: String) = when (key) {
        "model" -> "Samochód"
        "fuel" -> "Paliwo i zasięg"
        "mileage" -> "Przebieg"
        "speed" -> "Prędkość z auta"
        "sensors" -> "Czujniki auta"
        else -> "Lokalizacja z auta"
    }

    override fun onGetTemplate(): Template {
        val list = ItemList.Builder()
        results.forEach { (key, value) ->
            list.addItem(Row.Builder().setTitle(label(key)).addText(value).build())
        }
        return ListTemplate.Builder()
            .setHeader(
                Header.Builder()
                    .setTitle("Dane z auta (test)")
                    .setStartHeaderAction(Action.BACK)
                    .build()
            )
            .setSingleList(list.build())
            .build()
    }
}
