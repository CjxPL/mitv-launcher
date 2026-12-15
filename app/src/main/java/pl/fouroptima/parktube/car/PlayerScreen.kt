package pl.fouroptima.parktube.car

import android.Manifest
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarIcon
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import pl.fouroptima.parktube.Prefs
import pl.fouroptima.parktube.R

/**
 * Główny ekran w aucie. Szablon nawigacyjny daje nam powierzchnię (Surface),
 * na której rysujemy WebView z wybranym serwisem. Przyciski: wstecz,
 * serwisy, szukaj / wpisz tekst, odśwież.
 */
class PlayerScreen(carContext: CarContext) : Screen(carContext), DefaultLifecycleObserver {

    private val renderer = WebSurfaceRenderer(carContext)

    private val guard = DrivingGuard(carContext) { blocked, reason ->
        renderer.setBlocked(blocked, reason, Prefs.audioWhileDriving(carContext))
    }

    private val sound = SoundEngine(carContext, renderer.trip)

    init {
        lifecycle.addObserver(this)
        renderer.onNotice = { CarToast.makeText(carContext, it, CarToast.LENGTH_SHORT).show() }
        renderer.onMenu = { item ->
            when (item) {
                CarMenuView.Item.BACK -> renderer.goBack()
                CarMenuView.Item.SERVICES -> openServices()
                CarMenuView.Item.SEARCH -> openSearch()
                CarMenuView.Item.RELOAD -> renderer.reload()
                CarMenuView.Item.PANEL -> renderer.showPanel()
                CarMenuView.Item.VIDEO -> renderer.showVideo()
                CarMenuView.Item.MODE -> Prefs.nextDriveMode(carContext)
                CarMenuView.Item.CAR_DATA -> screenManager.push(CarDataScreen(carContext))
                CarMenuView.Item.CLOSE -> Unit
            }
        }
    }

    override fun onCreate(owner: LifecycleOwner) {
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(renderer)
        guard.start()
        renderer.trip.start()
        sound.start()
        requestMissingPermissions()
    }

    override fun onDestroy(owner: LifecycleOwner) {
        guard.stop()
        sound.stop()
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(null)
        renderer.release()
    }

    override fun onGetTemplate(): Template = fullScreenTemplate()

    /** Pełny ekran (kategoria nawigacji). */
    private fun fullScreenTemplate(): Template {
        // Android Auto wymaga co najmniej jednego przycisku: logo ParkTube otwiera i zamyka menu ParkTube.
        val actions = ActionStrip.Builder()
            .addAction(iconAction(R.drawable.ic_notification) { renderer.toggleMenu() })
            .build()

        // PAN włącza przewijanie gestem (onScroll / onFling) na ekranie auta.
        val mapActions = ActionStrip.Builder()
            .addAction(Action.PAN)
            .build()

        return NavigationTemplate.Builder()
            .setActionStrip(actions)
            .setMapActionStrip(mapActions)
            .setPanModeListener { }
            .build()
    }

    private fun openSearch() {
        if (guard.blocked) {
            CarToast.makeText(carContext, "Wyszukiwanie działa tylko na postoju", CarToast.LENGTH_LONG).show()
            return
        }
        screenManager.push(SearchScreen(carContext) { query -> renderer.submitText(query) })
    }

    private fun openServices() {
        screenManager.push(ServicesScreen(carContext) { service -> renderer.openService(service) })
    }

    private fun requestMissingPermissions() {
        val needed = listOf(
            "com.google.android.gms.permission.CAR_SPEED",
            Manifest.permission.ACCESS_FINE_LOCATION,
        ).filter { carContext.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (needed.isEmpty()) return
        try {
            // Okno z prośbą o zgodę pokazuje się na telefonie.
            carContext.requestPermissions(needed) { _, _ ->
                guard.restart()
                renderer.trip.stop()
                renderer.trip.start()
            }
        } catch (_: Exception) {
            // Starszy host: zgody nadaje się w aplikacji na telefonie.
        }
    }

    private fun iconAction(@DrawableRes res: Int, onClick: () -> Unit): Action =
        Action.Builder()
            .setIcon(CarIcon.Builder(IconCompat.createWithResource(carContext, res)).build())
            .setOnClickListener { onClick() }
            .build()
}
