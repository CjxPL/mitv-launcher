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
import pl.fouroptima.parktube.Services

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
        Services.ALL.take(limit).forEach { service ->
            items.addItem(
                Row.Builder()
                    .setTitle(if (service.id == current.id) service.name + "  ✓" else service.name)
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
