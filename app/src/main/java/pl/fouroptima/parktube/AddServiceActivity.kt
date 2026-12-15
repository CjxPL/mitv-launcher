package pl.fouroptima.parktube

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Dodawanie własnego serwisu: adres strony, nazwa, podgląd kafelka w aucie. */
class AddServiceActivity : Activity() {

    private companion object {
        const val BG_TOP = 0xFF0A1330.toInt()
        const val BG_BOTTOM = 0xFF060B1C.toInt()
        const val FIELD = 0xFF0E1A3C.toInt()
        const val BORDER = 0xFF2B4178.toInt()
        const val MINT = 0xFF5CF2C0.toInt()
        const val INK = 0xFF04121A.toInt()
        const val TEXT = 0xFFEAF2FF.toInt()
        const val MUTED = 0xFF8FA0C2.toInt()
        const val RED = 0xFFFF7A7A.toInt()
    }

    private val dp get() = resources.displayMetrics.density
    private lateinit var label: Typeface
    private lateinit var address: EditText
    private lateinit var name: EditText
    private lateinit var previewIcon: ImageView
    private lateinit var previewLetter: TextView
    private lateinit var previewName: TextView
    private lateinit var hint: TextView
    private var nameEdited = false
    private var settingName = false
    private var lastHost: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        label = Typeface.createFromAsset(assets, "fonts/TitilliumWeb-SemiBold.ttf")
        window.statusBarColor = BG_TOP
        window.navigationBarColor = BG_BOTTOM

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (22 * dp).toInt()
            setPadding(p, p, p, p)
        }
        root.addView(text("Dodaj serwis", 28f, TEXT, bold = true).apply { setPadding(0, (6 * dp).toInt(), 0, (14 * dp).toInt()) })

        root.addView(caption("Adres strony"))
        address = field("np. pluto.tv", InputType.TYPE_TEXT_VARIATION_URI)
        root.addView(address, fieldParams())
        root.addView(caption("Nazwa w aucie"))
        name = field("", InputType.TYPE_TEXT_FLAG_CAP_WORDS)
        root.addView(name, fieldParams())

        // Podgląd kafelka z siatki w aucie.
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (16 * dp).toInt()
            setPadding(p, p, p, p)
            background = rounded(0x8C182A58.toInt(), 22f, BORDER)
        }
        card.addView(caption("Podgląd w aucie").apply { setPadding(0, 0, 0, (10 * dp).toInt()) })
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val p = (16 * dp).toInt()
            setPadding(p, p, p, p)
            background = rounded(FIELD, 24f, BORDER)
        }
        val iconBox = android.widget.FrameLayout(this).apply {
            background = rounded(TEXT, 18f, null)
            clipToOutline = true
        }
        previewLetter = text("?", 30f, 0xFF0A1330.toInt(), bold = true).apply { gravity = Gravity.CENTER }
        previewIcon = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER; visibility = View.GONE }
        iconBox.addView(previewLetter, android.widget.FrameLayout.LayoutParams(-1, -1))
        iconBox.addView(previewIcon, android.widget.FrameLayout.LayoutParams(-1, -1))
        tile.addView(iconBox, LinearLayout.LayoutParams((72 * dp).toInt(), (72 * dp).toInt()))
        previewName = text("Nazwa", 19f, TEXT).apply { gravity = Gravity.CENTER; setPadding(0, (8 * dp).toInt(), 0, 0) }
        tile.addView(previewName)
        tile.addView(text("Zaloguj w telefonie", 14f, MUTED).apply { gravity = Gravity.CENTER })
        card.addView(tile, LinearLayout.LayoutParams((200 * dp).toInt(), -2).apply { gravity = Gravity.CENTER_HORIZONTAL })
        root.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = (18 * dp).toInt() })

        hint = text("Zadziała serwis, który pozwala oglądać na swojej stronie internetowej, nie tylko w aplikacji.", 15f, MUTED)
            .apply { setPadding((4 * dp).toInt(), (14 * dp).toInt(), (4 * dp).toInt(), 0) }
        root.addView(hint)

        root.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        root.addView(button("Dodaj i zaloguj", true) { add() }, buttonParams())
        root.addView(button("Anuluj", false) { finish() }, buttonParams())

        address.addTextChangedListener(watcher { onAddressChanged() })
        name.addTextChangedListener(watcher {
            if (!settingName) nameEdited = true
            previewName.text = name.text.toString().ifBlank { "Nazwa" }
        })

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(BG_TOP, BG_BOTTOM))
            addView(root)
        }
        SystemBars.setContent(this, scroll)
    }

    private fun onAddressChanged() {
        val url = CustomServices.normalizeUrl(address.text.toString())
        if (url == null) {
            hint.setTextColor(MUTED)
            hint.text = "Zadziała serwis, który pozwala oglądać na swojej stronie internetowej, nie tylko w aplikacji."
            return
        }
        if (!nameEdited) {
            settingName = true
            name.setText(CustomServices.suggestName(url))
            settingName = false
        }
        previewLetter.text = name.text.toString().take(1).ifEmpty { "?" }
        val host = android.net.Uri.parse(url).host
        if (host == lastHost) return
        lastHost = host
        previewIcon.visibility = View.GONE
        // Ikona strony (ta sama, którą pokazuje przeglądarka), z krótkim opóźnieniem po pisaniu.
        address.removeCallbacks(iconLoader)
        address.postDelayed(iconLoader, 700)
    }

    private val iconLoader = Runnable {
        val url = CustomServices.normalizeUrl(address.text.toString()) ?: return@Runnable
        val probe = Service("preview_" + System.nanoTime(), "", url, desktop = true)
        val host = android.net.Uri.parse(url).host
        ServiceIcons.loadUncached(this, probe) { bmp ->
            if (host == lastHost && !isDestroyed) {
                previewIcon.setImageBitmap(bmp)
                previewIcon.visibility = View.VISIBLE
            }
        }
    }

    private fun add() {
        val url = CustomServices.normalizeUrl(address.text.toString())
        if (url == null) {
            hint.setTextColor(RED)
            hint.text = "Wpisz adres strony, np. pluto.tv."
            return
        }
        val service = CustomServices.add(this, name.text.toString(), url)
        startActivity(Intent(this, LoginActivity::class.java).putExtra(LoginActivity.EXTRA_SERVICE, service.id))
        finish()
    }

    // ---------- Widoki ----------

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        typeface = if (bold) Typeface.create(label, Typeface.BOLD) else label
    }

    private fun caption(value: String) = text(value, 14f, MUTED).apply { setPadding((4 * dp).toInt(), (10 * dp).toInt(), 0, (6 * dp).toInt()) }

    private fun field(hintText: String, type: Int) = EditText(this).apply {
        hint = hintText
        setHintTextColor(MUTED)
        setTextColor(TEXT)
        textSize = 18f
        typeface = label
        isSingleLine = true
        inputType = InputType.TYPE_CLASS_TEXT or type
        val p = (16 * dp).toInt()
        setPadding(p, 0, p, 0)
        background = rounded(FIELD, 16f, BORDER)
    }

    private fun fieldParams() = LinearLayout.LayoutParams(-1, (54 * dp).toInt())

    private fun button(value: String, filled: Boolean, onClick: () -> Unit) = Button(this).apply {
        text = value
        isAllCaps = false
        textSize = 17f
        typeface = Typeface.create(label, Typeface.BOLD)
        stateListAnimator = null
        setTextColor(if (filled) INK else TEXT)
        background = rounded(if (filled) MINT else Color.TRANSPARENT, 28f, if (filled) null else BORDER)
        setOnClickListener { onClick() }
    }

    private fun buttonParams() = LinearLayout.LayoutParams(-1, (56 * dp).toInt()).apply { topMargin = (12 * dp).toInt() }

    private fun rounded(color: Int, radius: Float, border: Int?) = GradientDrawable().apply {
        cornerRadius = radius * dp
        setColor(color)
        if (border != null) setStroke((1.5f * dp).toInt(), border)
    }

    private fun watcher(block: () -> Unit) = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
        override fun afterTextChanged(s: Editable?) = block()
    }
}
