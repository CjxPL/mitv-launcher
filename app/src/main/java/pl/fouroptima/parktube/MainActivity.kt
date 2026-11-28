package pl.fouroptima.parktube

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

/** Ekran na telefonie: zgody, ustawienie dźwięku i instrukcja włączenia w Android Auto. */
class MainActivity : Activity() {

    private lateinit var status: TextView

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

        status = TextView(this).apply { setPadding(0, pad, 0, pad) }
        layout.addView(status)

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
            text = "Zaloguj się do YouTube (na telefonie)"
            setOnClickListener {
                startActivity(android.content.Intent(this@MainActivity, LoginActivity::class.java))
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

                2. Otwórz ustawienia Android Auto na telefonie, przewiń na sam dół i stuknij 10 razy w „Wersja". Włączy się tryb programisty.

                3. Menu (trzy kropki) → Ustawienia programisty → zaznacz „Nieznane źródła".

                4. Ustawienia Android Auto → „Dostosuj program uruchamiający" → zaznacz ParkTube.

                5. W aucie uruchom ParkTube. Obraz pojawi się dopiero, gdy auto stoi co najmniej 3 sekundy.

                Logowanie: użyj przycisku „Zaloguj się do YouTube" wyżej, a potem w aucie stuknij „odśwież".

                Sterowanie w aucie: stuknięcie = kliknięcie, przeciągnięcie = przewijanie (po włączeniu trybu przesuwania), przyciski: wstecz, start, szukaj, odśwież.
            """.trimIndent()
        })

        setContentView(ScrollView(this).apply { addView(layout) })
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    private fun refreshStatus() {
        val gps = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        status.text = if (gps) "✅ Lokalizacja: zgoda nadana" else "⚠️ Brak zgody na lokalizację — bez niej wideo może być stale zablokowane"
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshStatus()
    }
}
