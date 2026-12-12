package pl.fouroptima.parktube.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.Header
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import pl.fouroptima.parktube.Service
import pl.fouroptima.parktube.ServiceIcons
import pl.fouroptima.parktube.Services
import pl.fouroptima.parktube.ServiceStatus
import androidx.car.app.model.CarIcon
import androidx.core.graphics.drawable.IconCompat

/** Lista serwisów wideo do wyboru na ekranie auta. */
class ServicesScreen(
    carContext: CarContext,
    private val onPick: (Service) -> Unit,
) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        // Android Auto ogranicza długość list — bierzemy tyle pozycji, ile pozwala.
        val limit = try {
            carContext.getCarService(ConstraintManager::class.java)
                .getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
        } catch (_: Exception) {
            6
        }
        val current = Services.current(carContext)
        val items = ItemList.Builder()
        ServiceStatus.sortedForCar(carContext).take(limit).forEach { service ->
            val row = Row.Builder()
                .setTitle(if (service.id == current.id) service.name + "  ✓" else service.name)
            ServiceIcons.cached(carContext, service)?.let {
                row.setImage(CarIcon.Builder(IconCompat.createWithBitmap(it)).build(), Row.IMAGE_TYPE_ICON)
            }
            if (ServiceStatus.state(carContext, service) == ServiceStatus.State.LOGGED_IN) row.addText("Zalogowano")
            items.addItem(
                row
                    .setOnClickListener {
                        screenManager.pop()
                        onPick(service)
                    }
                    .build()
            )
        }
        return ListTemplate.Builder()
            .setHeader(
                Header.Builder()
                    .setTitle("Wybierz serwis")
                    .setStartHeaderAction(Action.BACK)
                    .build()
            )
            .setSingleList(items.build())
            .build()
    }
}
