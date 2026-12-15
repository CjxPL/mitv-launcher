package pl.fouroptima.parktube

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import pl.fouroptima.parktube.adb.AdbManager
import pl.fouroptima.parktube.adb.Installer
import pl.fouroptima.parktube.adb.Updater
import kotlin.concurrent.thread

/**
 * Aktualizacja jednym stuknięciem: pobranie, włączenie debugowania bezprzewodowego,
 * połączenie, instalacja z oznaczeniem Google Play, wyłączenie debugowania.
 * Z EXTRA_DONE pokazuje ekran „Gotowe” po ponownym uruchomieniu.
 */
class UpdateActivity : Activity() {

    companion object {
        const val EXTRA_DONE = "done"
        private const val BG_TOP = 0xFF0A1330.toInt()
        private const val BG_BOTTOM = 0xFF060B1C.toInt()
        private const val CARD = 0x8C182A58.toInt()
        private const val BORDER = 0xFF2B4178.toInt()
        private const val MINT = 0xFF5CF2C0.toInt()
        private const val INK = 0xFF04121A.toInt()
        private const val TEXT = 0xFFEAF2FF.toInt()
        private const val BODY = 0xFFC9D4EA.toInt()
        private const val MUTED = 0xFF8FA0C2.toInt()
        private const val AMBER = 0xFFFFC168.toInt()
        private const val RED = 0xFFFF7A7A.toInt()

        fun open(ctx: Context, done: Boolean = false) {
            ctx.startActivity(
                Intent(ctx, UpdateActivity::class.java).putExtra(EXTRA_DONE, done)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            )
        }
    }

    private enum class StepState { WAIT, NOW, OK, FAIL }

    private val labels = listOf(
        "Pobieram nową wersję",
        "Włączam debugowanie bezprzewodowe",
        "Łączę z telefonem",
        "Instaluję z oznaczeniem Google Play",
        "Wyłączam debugowanie",
    )

    private lateinit var label: Typeface
    private lateinit var digits: Typeface
    private lateinit var root: LinearLayout
    private val stepViews = mutableListOf<Pair<TextView, TextView>>()
    private var bar: ProgressBar? = null
    private var note: TextView? = null
    private var actions: LinearLayout? = null

    @Volatile private var cancelled = false
    @Volatile private var running = false
    @Volatile private var waitingForSettings = false
    @Volatile private var installLaunched = false
    private var release: Updater.Release? = null
    private var weEnabledDebugging = false

    private val dp get() = resources.displayMetrics.density

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        label = Typeface.createFromAsset(assets, "fonts/TitilliumWeb-SemiBold.ttf")
        digits = Typeface.createFromAsset(assets, "fonts/ZenDots-Regular.ttf")
        window.statusBarColor = BG_TOP
        window.navigationBarColor = BG_BOTTOM
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (22 * dp).toInt()
            setPadding(p, p, p, p)
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(BG_TOP, BG_BOTTOM))
            addView(root)
        }
        SystemBars.setContent(this, scroll)
        if (intent.getBooleanExtra(EXTRA_DONE, false)) showDone() else startFlow()
    }

    override fun onResume() {
        super.onResume()
        if (waitingForSettings) {
            waitingForSettings = false
            if (!running) continueAfterSettings()
        } else if (installLaunched && !isFinishing) {
            // Wróciliśmy z okna instalacji, a aplikacja wciąż działa: instalacja nie została potwierdzona.
            installLaunched = false
            setStep(3, StepState.FAIL)
            showNote("Instalacja nie została potwierdzona w oknie systemowym.", AMBER)
            showActions(primary("Spróbuj ponownie") { runInstall() }, ghost("Zamknij") { finish() })
        }
    }

    override fun onDestroy() {
        cancelled = true
        super.onDestroy()
    }

    // ---------- Przebieg ----------

    private fun startFlow() {
        header("Aktualizacja", "")
        val card = card()
        labels.forEachIndexed { i, text -> card.addView(stepRow(text)); if (i == 0) card.addView(progressBar()) }
        root.addView(card)
        note = body("", MUTED).also { it.setPadding(4, (14 * dp).toInt(), 4, 0); root.addView(it) }
        showNote("Nie zamykaj aplikacji. Telefon musi być w Wi-Fi.", MUTED)
        root.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        actions = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(actions)
        showActions(ghost("Anuluj") { cancelled = true; finish() })
        runDownloadAndConnect()
    }

    private fun runDownloadAndConnect() = work {
        setStep(0, StepState.NOW)
        val r = try {
            Updater.check(this)
        } catch (e: Exception) {
            return@work fail(0, "Nie mogę sprawdzić wersji: ${e.message}")
        }
        release = r
        ui { (root.getChildAt(0) as? LinearLayout)?.let { headerVersion(it, "→ " + r.name) } }
        try {
            Updater.download(this) { p -> ui { bar?.progress = (p * 100).toInt() } }
        } catch (e: Exception) {
            return@work fail(0, "Pobieranie nieudane: ${e.message}")
        }
        ui { bar?.visibility = View.GONE }
        setStep(0, StepState.OK)
        if (cancelled) return@work
        enableDebuggingAndConnect()
    }

    private fun enableDebuggingAndConnect() {
        setStep(1, StepState.NOW)
        if (!Updater.wirelessDebuggingOn(this)) {
            if (Updater.setWirelessDebugging(this, true)) {
                weEnabledDebugging = true
            } else {
                // Bez uprawnienia: jedna ręczna czynność.
                waitingForSettings = true
                ui {
                    showNote("Włącz „Debugowanie bezprzewodowe” w opcjach programisty i wróć tutaj.", AMBER)
                    showActions(primary("Otwórz opcje programisty") { openDeveloperSettings() }, ghost("Anuluj") { finish() })
                }
                return
            }
        }
        setStep(1, StepState.OK)
        connect()
    }

    private fun continueAfterSettings() = work {
        ui { showNote("Nie zamykaj aplikacji. Telefon musi być w Wi-Fi.", MUTED); showActions(ghost("Anuluj") { cancelled = true; finish() }) }
        val adb = AdbManager.get(this)
        if (adb.isConnected && !Updater.hasSecureSettings(this)) {
            // Powrót z ekranu Xiaomi: spróbuj jeszcze raz nadać uprawnienie.
            grantOrAsk(adb)
            return@work
        }
        if (!Updater.wirelessDebuggingOn(this)) {
            waitingForSettings = true
            ui {
                showNote("Debugowanie bezprzewodowe jest wciąż wyłączone.", AMBER)
                showActions(primary("Otwórz opcje programisty") { openDeveloperSettings() }, ghost("Anuluj") { finish() })
            }
            return@work
        }
        setStep(1, StepState.OK)
        connect()
    }

    private fun connect() {
        setStep(2, StepState.NOW)
        val adb = AdbManager.get(this)
        var ok = adb.isConnected
        var attempt = 0
        while (!ok && attempt < 4 && !cancelled) {
            ok = try { adb.autoConnect(this, 10_000) } catch (_: Exception) { false }
            attempt++
        }
        if (!ok) {
            return fail(
                2,
                "Nie udało się połączyć. Jeśli ParkTube nie był jeszcze sparowany na tym telefonie, " +
                    "przejdź raz „Konfiguracja / instalacja”.",
            )
        }
        setStep(2, StepState.OK)
        grantOrAsk(adb)
    }

    /** Za pierwszym razem: uprawnienie do samodzielnego włączania debugowania. */
    private fun grantOrAsk(adb: AdbManager) {
        ui { showNote("Sprawdzam zgodę na automatyczne aktualizacje…", MUTED) }
        if (Updater.hasSecureSettings(this) || Updater.skipGrant(this) || Updater.grantSecureSettings(this, adb)) {
            runInstall()
            return
        }
        waitingForSettings = true
        ui {
            showNote(
                "Instalacja może iść dalej. Telefon nie pozwolił tylko na to, żeby ParkTube sam włączał " +
                    "debugowanie przy następnych aktualizacjach. Jeśli chcesz to zmienić, włącz w opcjach " +
                    "programisty „Debugowanie USB (ustawienia zabezpieczeń)” i wróć tutaj.",
                AMBER,
            )
            showActions(
                primary("Instaluj dalej") {
                    Updater.setSkipGrant(this, true)
                    waitingForSettings = false
                    runInstall()
                },
                ghost("Otwórz opcje programisty") { openDeveloperSettings() },
            )
        }
    }

    private fun runInstall() = work {
        val r = release ?: return@work
        setStep(3, StepState.NOW)
        ui {
            showNote("Potwierdź okno instalacji. Po instalacji otwórz ParkTube ponownie albo stuknij powiadomienie.", MUTED)
            showActions(ghost("Anuluj") { cancelled = true; finish() })
        }
        val adb = AdbManager.get(this)
        // Wyłącz po aktualizacji, jeśli to my włączyliśmy, albo jeśli od teraz umiemy wyłączyć sami.
        val disableAfter = weEnabledDebugging || Updater.hasSecureSettings(this)
        Updater.markPending(this, r.code, disableAfter)
        try {
            if (!adb.isConnected && !adb.autoConnect(this, 10_000)) return@work fail(3, "Połączenie przerwane.")
            installLaunched = true
            try {
                Installer.installStaged(this, adb)
            } catch (_: java.util.concurrent.TimeoutException) {
                // Powłoka nie odpowiedziała: połącz od nowa i spróbuj jeszcze raz.
                try { adb.disconnect() } catch (_: Exception) {}
                if (!adb.autoConnect(this, 10_000)) return@work fail(3, "Połączenie przerwane.")
                Installer.installStaged(this, adb)
            }
        } catch (e: Exception) {
            installLaunched = false
            fail(3, "Instalacja nieudana: ${e.message}")
        }
    }

    private fun fail(step: Int, message: String) {
        setStep(step, StepState.FAIL)
        ui {
            showNote(message, RED)
            showActions(primary("Spróbuj ponownie") { recreate() }, ghost("Zamknij") { finish() })
        }
    }

    private fun openDeveloperSettings() {
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    // ---------- Ekran „Gotowe” ----------

    private fun showDone() {
        Updater.finishIfUpdated(this)
        val ring = TextView(this).apply {
            text = "✓"
            textSize = 54f
            setTextColor(MINT)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setStroke((7 * dp).toInt(), MINT)
            }
        }
        val size = (140 * dp).toInt()
        root.addView(ring, LinearLayout.LayoutParams(size, size).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = (36 * dp).toInt()
            bottomMargin = (18 * dp).toInt()
        })
        root.addView(body("Zaktualizowano do", MUTED).apply { gravity = Gravity.CENTER })
        root.addView(TextView(this).apply {
            text = BuildConfig.VERSION_NAME
            typeface = digits
            textSize = 30f
            setTextColor(MINT)
            gravity = Gravity.CENTER
            setPadding(0, (6 * dp).toInt(), 0, (8 * dp).toInt())
        })
        val play = Installer.isPlayAttributed(this, packageName)
        val adbOff = !Updater.wirelessDebuggingOn(this)
        root.addView(body(
            (if (play) "Android Auto widzi aplikację jak z Google Play." else "Uwaga: brak oznaczenia Google Play. Powtórz instalację w „Konfiguracja / instalacja”.") +
                "\n" + (if (adbOff) "Debugowanie bezprzewodowe wyłączone." else "Debugowanie bezprzewodowe jest włączone. Możesz je wyłączyć w opcjach programisty."),
            if (play) BODY else AMBER,
        ).apply { gravity = Gravity.CENTER })

        val notes = Updater.cached(this)?.takeIf { it.code == BuildConfig.VERSION_CODE }?.notes.orEmpty()
        if (notes.isNotEmpty()) {
            val card = card()
            card.addView(small("Co nowego"))
            card.addView(body(notes.joinToString("\n") { "· $it" }, BODY).apply { setPadding(0, (8 * dp).toInt(), 0, 0) })
            root.addView(card, (card.layoutParams as LinearLayout.LayoutParams).apply { topMargin = (22 * dp).toInt() })
        }
        root.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        actions = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(actions)
        showActions(primary("Gotowe") {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))
            finish()
        })
    }

    // ---------- Widoki ----------

    private fun header(title: String, version: String) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (6 * dp).toInt(), 0, (18 * dp).toInt())
        }
        row.addView(TextView(this).apply {
            text = "▶"
            textSize = 18f
            setTextColor(INK)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply { cornerRadius = 12 * dp; setColor(MINT) }
        }, LinearLayout.LayoutParams((40 * dp).toInt(), (40 * dp).toInt()))
        row.addView(TextView(this).apply {
            text = title
            typeface = Typeface.create(label, Typeface.BOLD)
            textSize = 26f
            setTextColor(TEXT)
            setPadding((12 * dp).toInt(), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(TextView(this).apply { tag = "version"; typeface = digits; textSize = 13f; setTextColor(MUTED); text = version })
        root.addView(row)
    }

    private fun headerVersion(row: LinearLayout, text: String) {
        row.findViewWithTag<TextView>("version")?.text = text
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val p = (18 * dp).toInt()
        setPadding(p, (8 * dp).toInt(), p, (8 * dp).toInt())
        background = GradientDrawable().apply {
            cornerRadius = 24 * dp
            setColor(CARD)
            setStroke((1.5f * dp).toInt(), BORDER)
        }
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    }

    private fun stepRow(text: String): View {
        val dot = TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 13f
            typeface = Typeface.create(label, Typeface.BOLD)
        }
        val name = TextView(this).apply {
            this.text = text
            typeface = label
            textSize = 16f
            setPadding((14 * dp).toInt(), 0, 0, 0)
        }
        stepViews += dot to name
        paint(dot, name, StepState.WAIT)
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (11 * dp).toInt(), 0, (11 * dp).toInt())
            addView(dot, LinearLayout.LayoutParams((28 * dp).toInt(), (28 * dp).toInt()))
            addView(name, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    private fun progressBar(): View = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
        max = 100
        progressTintList = android.content.res.ColorStateList.valueOf(MINT)
        progressBackgroundTintList = android.content.res.ColorStateList.valueOf(0xFF16224A.toInt())
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (8 * dp).toInt()).apply {
            leftMargin = (42 * dp).toInt()
        }
        bar = this
    }

    private fun setStep(i: Int, s: StepState) = ui { stepViews.getOrNull(i)?.let { (d, n) -> paint(d, n, s) } }

    private fun paint(dot: TextView, name: TextView, s: StepState) {
        val bg = GradientDrawable().apply { shape = GradientDrawable.OVAL }
        when (s) {
            StepState.WAIT -> { bg.setStroke((2 * dp).toInt(), BORDER); dot.text = ""; name.setTextColor(MUTED) }
            StepState.NOW -> { bg.setStroke((2 * dp).toInt(), MINT); dot.text = "•"; dot.setTextColor(MINT); name.setTextColor(TEXT) }
            StepState.OK -> { bg.setColor(MINT); dot.text = "✓"; dot.setTextColor(INK); name.setTextColor(BODY) }
            StepState.FAIL -> { bg.setStroke((2 * dp).toInt(), RED); dot.text = "!"; dot.setTextColor(RED); name.setTextColor(RED) }
        }
        dot.background = bg
    }

    private fun body(text: String, color: Int) = TextView(this).apply {
        this.text = text
        typeface = label
        textSize = 15f
        setTextColor(color)
        setLineSpacing(0f, 1.15f)
    }

    private fun small(text: String) = TextView(this).apply {
        this.text = text
        typeface = label
        textSize = 14f
        setTextColor(MUTED)
    }

    private fun showNote(text: String, color: Int) {
        note?.text = text
        note?.setTextColor(color)
    }

    private fun primary(text: String, onClick: () -> Unit) = button(text, filled = true, onClick)
    private fun ghost(text: String, onClick: () -> Unit) = button(text, filled = false, onClick)

    private fun button(text: String, filled: Boolean, onClick: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        typeface = Typeface.create(label, Typeface.BOLD)
        textSize = 17f
        ellipsize = TextUtils.TruncateAt.END
        stateListAnimator = null
        setTextColor(if (filled) INK else TEXT)
        background = GradientDrawable().apply {
            cornerRadius = 28 * dp
            if (filled) setColor(MINT) else { setColor(Color.TRANSPARENT); setStroke((1.5f * dp).toInt(), BORDER) }
        }
        setOnClickListener { onClick() }
    }

    private fun showActions(vararg buttons: Button) {
        val box = actions ?: return
        box.removeAllViews()
        buttons.forEach {
            box.addView(it, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (56 * dp).toInt()).apply {
                topMargin = (12 * dp).toInt()
            })
        }
    }

    private fun ui(block: () -> Unit) = runOnUiThread { if (!isDestroyed) block() }

    private fun work(block: () -> Unit) {
        running = true
        thread {
            try {
                block()
            } finally {
                running = false
            }
        }
    }
}
