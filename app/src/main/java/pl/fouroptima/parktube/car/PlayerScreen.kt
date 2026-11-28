package pl.fouroptima.parktube.car

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarIcon
import androidx.car.app.model.Header
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.MapController
import androidx.car.app.navigation.model.MapWithContentTemplate
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import pl.fouroptima.parktube.Prefs
import pl.fouroptima.parktube.R

/**
 * Główny ekran w aucie. Szablon nawigacyjny daje nam powierzchnię (Surface),
 * na której rysujemy WebView z m.youtube.com. Przyciski po prawej: wstecz,
 * strona główna, szukaj, odśwież.
 */
class PlayerScreen(carContext: CarContext) : Screen(carContext), DefaultLifecycleObserver {

    private val renderer = WebSurfaceRenderer(carContext)

    private val guard = DrivingGuard(carContext) { blocked, reason ->
        renderer.setBlocked(blocked, reason, Prefs.audioWhileDriving(carContext))
    }

    init {
        lifecycle.addObserver(this)
    }

    override fun onCreate(owner: LifecycleOwner) {
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(renderer)
        guard.start()
        requestMissingPermissions()
    }

    override fun onDestroy(owner: LifecycleOwner) {
        guard.stop()
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(null)
        renderer.release()
    }

    override fun onGetTemplate(): Template =
        if (carContext.resources.getBoolean(R.bool.side_panel)) sidePanelTemplate() else fullScreenTemplate()

    /** Zwykła aplikacja (kategoria POI): obraz obok panelu z przyciskami. */
    private fun sidePanelTemplate(): Template {
        val items = ItemList.Builder()
            .addItem(row("Wstecz", R.drawable.ic_back) { renderer.goBack() })
            .addItem(row("Strona główna", R.drawable.ic_home) { renderer.loadUrl(WebSurfaceRenderer.HOME_URL) })
            .addItem(row("Szukaj", R.drawable.ic_search) { openSearch() })
            .addItem(row("Odśwież", R.drawable.ic_refresh) { renderer.reload() })
            .build()

        val content = ListTemplate.Builder()
            .setHeader(Header.Builder().setTitle("ParkTube").build())
            .setSingleList(items)
            .build()

        val mapController = MapController.Builder()
            .setMapActionStrip(ActionStrip.Builder().addAction(Action.PAN).build())
            .setPanModeListener { }
            .build()

        return MapWithContentTemplate.Builder()
            .setContentTemplate(content)
            .setMapController(mapController)
            .build()
    }

    private fun row(title: String, @DrawableRes icon: Int, onClick: () -> Unit): Row =
        Row.Builder()
            .setTitle(title)
            .setImage(CarIcon.Builder(IconCompat.createWithResource(carContext, icon)).build())
            .setOnClickListener { onClick() }
            .build()

    /** Pełny ekran (kategoria nawigacji). */
    private fun fullScreenTemplate(): Template {
        val actions = ActionStrip.Builder()
            .addAction(iconAction(R.drawable.ic_back) { renderer.goBack() })
            .addAction(iconAction(R.drawable.ic_home) { renderer.loadUrl(WebSurfaceRenderer.HOME_URL) })
            .addAction(iconAction(R.drawable.ic_search) { openSearch() })
            .addAction(iconAction(R.drawable.ic_refresh) { renderer.reload() })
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
        screenManager.push(SearchScreen(carContext) { query ->
            renderer.loadUrl("https://m.youtube.com/results?search_query=" + Uri.encode(query))
        })
    }

    private fun requestMissingPermissions() {
        val needed = listOf(
            "com.google.android.gms.permission.CAR_SPEED",
            Manifest.permission.ACCESS_FINE_LOCATION,
        ).filter { carContext.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (needed.isEmpty()) return
        try {
            // Okno z prośbą o zgodę pokazuje się na telefonie.
            carContext.requestPermissions(needed) { _, _ -> guard.restart() }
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
