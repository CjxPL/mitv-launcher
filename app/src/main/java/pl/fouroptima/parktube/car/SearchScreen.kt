package pl.fouroptima.parktube.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.SearchTemplate
import androidx.car.app.model.Template

/** Klawiatura Android Auto (host pokazuje ją tylko na postoju). */
class SearchScreen(
    carContext: CarContext,
    private val onQuery: (String) -> Unit,
) : Screen(carContext) {

    override fun onGetTemplate(): Template =
        SearchTemplate.Builder(object : SearchTemplate.SearchCallback {
            override fun onSearchSubmitted(searchText: String) {
                val q = searchText.trim()
                screenManager.pop()
                if (q.isNotEmpty()) onQuery(q)
            }
        })
            .setHeaderAction(Action.BACK)
            .setSearchHint("Szukaj lub wpisz tekst")
            .setShowKeyboardByDefault(true)
            .setItemList(
                ItemList.Builder()
                    .setNoItemsMessage("Wpisz, czego szukasz, i zatwierdź")
                    .build()
            )
            .build()
}
