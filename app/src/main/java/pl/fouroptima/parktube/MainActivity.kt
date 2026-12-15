package pl.fouroptima.parktube

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import pl.fouroptima.parktube.car.DriveBackground
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Button
import android.widget.ImageView
import android.graphics.Outline
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

/** Ekran na telefonie: zgody, ustawienie dźwięku i instrukcja włączenia w Android Auto. */
class MainActivity : Activity() {

    private lateinit var status: TextView
    private lateinit var updateCard: UpdateCard

    private companion object {
        const val REQ_PICK_IMAGE = 7
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        layout.addView(TextView(this).apply {
            text = "ParkTube"
            textSize = 26f
        })

        updateCard = UpdateCard(this)
        layout.addView(updateCard.view)

        status = TextView(this).apply { setPadding(0, pad, 0, pad) }
        layout.addView(status)

        layout.addView(Button(this).apply {
            text = "Konfiguracja / instalacja (jedna aplikacja)"
            setOnClickListener { startActivity(Intent(this@MainActivity, SetupActivity::class.java)) }
        })

        layout.addView(Button(this).apply {
            text = "Nadaj zgody (lokalizacja i prędkość auta)"
            setOnClickListener {
                requestPermissions(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                        "com.google.android.gms.permission.CAR_SPEED",
                    ),
                    1,
                )
            }
        })

        layout.addView(Button(this).apply {
            text = "Podgląd panelu podróży (bez auta)"
            setOnClickListener { startActivity(Intent(this@MainActivity, PreviewActivity::class.java)) }
        })

        layout.addView(TextView(this).apply {
            text = "Logowanie do serwisów (na telefonie)"
            textSize = 18f
            setPadding(0, pad, 0, 0)
        })
        servicesBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        layout.addView(servicesBox)
        servicesPad = pad

        layout.addView(TextView(this).apply {
            text = "Ustawienia"
            textSize = 18f
            setPadding(0, pad, 0, 0)
        })

        layout.addView(Switch(this).apply {
            text = "Podczas jazdy pokazuj panel podróży (G-metr, płynność, trasa) zamiast tła. Telefon połóż nieruchomo, np. na ładowarce."
            isChecked = Prefs.tripPanel(this@MainActivity)
            setPadding(0, pad, 0, pad)
            setOnCheckedChangeListener { _, checked -> Prefs.setTripPanel(this@MainActivity, checked) }
        })

        layout.addView(Button(this).apply {
            text = "Tryb panelu podróży: " + Prefs.driveModeName(Prefs.driveMode(this@MainActivity))
            setOnClickListener {
                text = "Tryb panelu podróży: " + Prefs.driveModeName(Prefs.nextDriveMode(this@MainActivity))
            }
        })

        layout.addView(Switch(this).apply {
            text = "Okno mapy w panelu (wyłączone = horyzont wysokości)"
            isChecked = Prefs.mapWindow(this@MainActivity)
            setPadding(0, pad, 0, pad)
            setOnCheckedChangeListener { _, checked -> Prefs.setMapWindow(this@MainActivity, checked) }
        })
        layout.addView(Button(this).apply {
            text = "Dźwięk przyspieszenia w trybie Sport: " + Prefs.soundName(Prefs.sound(this@MainActivity))
            setOnClickListener {
                text = "Dźwięk przyspieszenia w trybie Sport: " + Prefs.soundName(Prefs.nextSound(this@MainActivity))
            }
        })
        val volumeLabel = TextView(this).apply {
            text = "Głośność dźwięku: " + Prefs.soundVolume(this@MainActivity) + "%"
        }
        layout.addView(volumeLabel)
        layout.addView(SeekBar(this).apply {
            max = 100
            progress = Prefs.soundVolume(this@MainActivity)
            setPadding(pad, pad / 2, pad, pad)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                    Prefs.setSoundVolume(this@MainActivity, value)
                    volumeLabel.text = "Głośność dźwięku: $value%"
                }
                override fun onStartTrackingTouch(bar: SeekBar) = Unit
                override fun onStopTrackingTouch(bar: SeekBar) = Unit
            })
        })

        layout.addView(Button(this).apply {
            text = "Tło podczas jazdy: tapeta telefonu (nadaj dostęp)"
            setOnClickListener { openAllFilesAccess() }
        })

        layout.addView(Button(this).apply {
            text = "Tło podczas jazdy: wybierz własny obraz"
            setOnClickListener {
                startActivityForResult(
                    Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "image/*"
                    },
                    REQ_PICK_IMAGE,
                )
            }
        })

        layout.addView(Button(this).apply {
            text = "Tło podczas jazdy: usuń własny obraz"
            setOnClickListener {
                DriveBackground.customFile(this@MainActivity).delete()
                refreshStatus()
            }
        })

        layout.addView(Switch(this).apply {
            text = "Podczas jazdy zostaw dźwięk (obraz zawsze zasłonięty)"
            isChecked = Prefs.audioWhileDriving(this@MainActivity)
            setPadding(0, pad, 0, pad)
            setOnCheckedChangeListener { _, checked -> Prefs.setAudioWhileDriving(this@MainActivity, checked) }
        })

        layout.addView(TextView(this).apply {
            textSize = 15f
            text = """
                Jak włączyć w aucie:

                1. Nadaj zgody przyciskiem wyżej. Lokalizacja jest potrzebna do blokady wideo w czasie jazdy.

                2. Stuknij „Konfiguracja / instalacja” i przejdź kreator (raz na telefonie). ParkTube zainstaluje się sam tak, by Android Auto go przyjął.

                3. Ustawienia Android Auto → „Dostosuj program uruchamiający” → zaznacz ParkTube.

                4. W aucie uruchom ParkTube. Na postoju panel podróży zostaje; wideo włączasz przyciskiem „Wideo” na panelu.

                Logowanie: zaloguj się do serwisu przyciskiem wyżej, a potem w aucie stuknij „odśwież".

                Serwisy: w aucie przycisk z domkiem otwiera listę serwisów. Nie każdy serwis musi działać — część wymaga własnej aplikacji.

                Sterowanie w aucie: przycisk z logo ParkTube albo stuknięcie w obraz otwiera menu ParkTube (Wstecz, Serwisy, Szukaj, Odśwież, Panel lub Wideo, Tryb, Dane z auta). Przy otwartym menu stuknięcie klika w stronę.
            """.trimIndent()
        })

        SystemBars.setContent(this, ScrollView(this).apply { addView(layout) })
    }

    override fun onResume() {
        super.onResume()
        // Jeśli aktualizacja właśnie się zakończyła, a powiadomienie nie zostało stuknięte.
        if (pl.fouroptima.parktube.adb.Updater.finishIfUpdated(this)) UpdateActivity.open(this, done = true)
        updateCard.refresh()
        refreshStatus()
        rebuildServices()
        refreshServices()
    }

    private val serviceViews = mutableMapOf<String, Pair<TextView, Button>>()
    private lateinit var servicesBox: LinearLayout
    private var servicesPad = 0

    /** Lista serwisów od nowa: wbudowane, własne i przycisk „Dodaj serwis”. */
    private fun rebuildServices() {
        servicesBox.removeAllViews()
        serviceViews.clear()
        Services.all(this).forEach { servicesBox.addView(serviceRow(it, servicesPad)) }
        servicesBox.addView(Button(this).apply {
            text = "+ Dodaj serwis"
            isAllCaps = false
            setOnClickListener { startActivity(Intent(this@MainActivity, AddServiceActivity::class.java)) }
        })
    }

    /** Szczegóły własnego serwisu: zaloguj, zmień nazwę, na początek siatki, usuń. */
    private fun customServiceMenu(service: Service) {
        val pinned = CustomServices.isPinned(this, service.id)
        val items = arrayOf("Zaloguj", "Zmień nazwę", if (pinned) "Zdejmij z początku siatki" else "Na początek siatki", "Usuń serwis")
        android.app.AlertDialog.Builder(this)
            .setTitle(service.name + " · " + (Uri.parse(service.url).host ?: service.url))
            .setItems(items) { _, which ->
                when (which) {
                    0 -> startActivity(Intent(this, LoginActivity::class.java).putExtra(LoginActivity.EXTRA_SERVICE, service.id))
                    1 -> {
                        val input = android.widget.EditText(this).apply { setText(service.name); setSelection(text.length) }
                        android.app.AlertDialog.Builder(this)
                            .setTitle("Nazwa w aucie")
                            .setView(input)
                            .setPositiveButton("Zapisz") { _, _ -> CustomServices.rename(this, service.id, input.text.toString()); rebuildServices(); refreshServices() }
                            .setNegativeButton("Anuluj", null)
                            .show()
                    }
                    2 -> { CustomServices.setPinned(this, service.id, !pinned); rebuildServices(); refreshServices() }
                    3 -> android.app.AlertDialog.Builder(this)
                        .setTitle("Usunąć ${service.name}?")
                        .setMessage("Serwis zniknie z listy i z siatki w aucie.")
                        .setPositiveButton("Usuń") { _, _ -> CustomServices.remove(this, service.id); rebuildServices(); refreshServices() }
                        .setNegativeButton("Anuluj", null)
                        .show()
                }
            }
            .show()
    }

    /** Wiersz serwisu: ikona, nazwa, status logowania i przycisk. */
    private fun serviceRow(service: Service, pad: Int): LinearLayout {
        val dp = resources.displayMetrics.density
        val icon = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, 8 * dp)
                }
            }
        }
        ServiceIcons.load(this, service) { icon.setImageBitmap(it) }
        val custom = CustomServices.isCustom(service.id)
        val name = TextView(this).apply {
            text = if (custom) service.name + "  · Twój" else service.name
            textSize = 17f
        }
        val state = TextView(this).apply { textSize = 13f }
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, 0, pad / 2, 0)
            addView(name)
            addView(state)
        }
        val button = Button(this).apply {
            setOnClickListener {
                startActivity(
                    Intent(this@MainActivity, LoginActivity::class.java)
                        .putExtra(LoginActivity.EXTRA_SERVICE, service.id)
                )
            }
        }
        serviceViews[service.id] = state to button
        return LinearLayout(this).apply {
            if (custom) setOnClickListener { customServiceMenu(service) }
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, pad / 2, 0, pad / 2)
            addView(icon, LinearLayout.LayoutParams((40 * dp).toInt(), (40 * dp).toInt()))
            addView(texts, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(button)
        }
    }

    private fun refreshServices() {
        Services.all(this).forEach { service ->
            val (state, button) = serviceViews[service.id] ?: return@forEach
            val (label, color) = ServiceStatus.label(this, service)
            state.text = label
            state.setTextColor(color)
            button.text = if (ServiceStatus.state(this, service) == ServiceStatus.State.LOGGED_IN) "Otwórz" else "Zaloguj"
        }
    }

    /** Tapetę telefonu Android udostępnia tylko aplikacjom z dostępem do wszystkich plików. */
    private fun openAllFilesAccess() {
        try {
            startActivity(
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
            )
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode != REQ_PICK_IMAGE || resultCode != RESULT_OK || uri == null) return
        try {
            contentResolver.openInputStream(uri)?.use { input ->
                DriveBackground.customFile(this).outputStream().use { input.copyTo(it) }
            }
            Toast.makeText(this, "Obraz zapisany", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(this, "Nie udało się wczytać obrazu", Toast.LENGTH_LONG).show()
        }
        refreshStatus()
    }

    private fun refreshStatus() {
        val gps = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val background = when {
            DriveBackground.customFile(this).exists() -> "własny obraz"
            DriveBackground.canReadWallpaper() -> "tapeta telefonu"
            else -> "czarny ekran (brak dostępu do tapety i brak własnego obrazu)"
        }
        val location = if (gps) "✅ Lokalizacja: zgoda nadana" else "⚠️ Brak zgody na lokalizację — bez niej wideo może być stale zablokowane"
        val carData = getSharedPreferences("parktube", MODE_PRIVATE).getString("car_data_report", null)
        val carText = if (carData == null) {
            "\n\nDane z auta: test jeszcze nie był uruchomiony (w aucie menu ParkTube → „Dane z auta”)."
        } else "\n\nDane z auta (ostatni test):\n$carData"
        status.text = "$location\nTło podczas jazdy: $background$carText"
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshStatus()
    }
}
