package pl.fouroptima.parktube.car

import android.annotation.SuppressLint
import android.app.Presentation
import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.SystemClock
import android.view.Display
import android.view.Gravity
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import org.json.JSONObject
import pl.fouroptima.parktube.Prefs
import pl.fouroptima.parktube.Service
import pl.fouroptima.parktube.Services

/**
 * Rysuje WebView z wybranym serwisem wideo na powierzchni ekranu auta.
 *
 * Jak to działa: powierzchnię od Android Auto podpinamy pod prywatny
 * wirtualny wyświetlacz (VirtualDisplay), a na nim pokazujemy okno
 * (Presentation) z WebView. Stuknięcia i przewijanie z ekranu auta
 * przekazujemy do WebView.
 */
class WebSurfaceRenderer(private val context: Context) : SurfaceCallback {

    companion object {
        private const val TYPE_JS = """function(t){
            var e=document.activeElement;
            if(!e||!(e.tagName==='INPUT'||e.tagName==='TEXTAREA')){
              e=document.querySelector('input[type=search],input[type=text],input[type=email],input:not([type])');
            }
            if(!e)return;
            e.focus();
            var p=e.tagName==='TEXTAREA'?HTMLTextAreaElement.prototype:HTMLInputElement.prototype;
            Object.getOwnPropertyDescriptor(p,'value').set.call(e,t);
            e.dispatchEvent(new Event('input',{bubbles:true}));
            e.dispatchEvent(new Event('change',{bubbles:true}));
            ['keydown','keypress','keyup'].forEach(function(k){
              e.dispatchEvent(new KeyboardEvent(k,{key:'Enter',code:'Enter',keyCode:13,which:13,bubbles:true}));
            });
            if(e.form&&e.form.requestSubmit){try{e.form.requestSubmit();}catch(x){}}
        }"""
        private const val PAUSE_JS =
            "document.querySelectorAll('video').forEach(function(v){v.pause();});"
    }

    private var virtualDisplay: VirtualDisplay? = null
    private var presentation: Presentation? = null
    private var root: FrameLayout? = null
    private var content: FrameLayout? = null
    private var webView: WebView? = null
    private var overlay: FrameLayout? = null
    private var overlayText: TextView? = null
    private var overlayImage: ImageView? = null
    private var tripPanel: TripPanelView? = null
    private var menu: CarMenuView? = null
    private var grid: ServicesGridView? = null

    /** Wybór z menu ParkTube (obsługuje PlayerScreen). */
    var onMenu: ((CarMenuView.Item) -> Unit)? = null

    /** Krótki komunikat na ekranie auta. */
    var onNotice: ((String) -> Unit)? = null

    // Na postoju panel zostaje, dopóki kierowca nie stuknie „Wideo”.
    private var videoChosen = false
    private var parkedSince = 0L

    /** Dane do panelu podróży: zbierane przez cały czas sesji w aucie, nie tylko gdy panel widać. */
    val trip = TripTracker(context)
    private var fullscreenView: View? = null
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null

    private var service: Service = Services.current(context)
    private var currentUrl = service.url
    private var defaultUserAgent: String? = null
    private var surfaceWidth = 0
    private var surfaceHeight = 0
    private var density = 1f
    private var visibleArea: Rect? = null

    // Start zablokowany, dopóki strażnik nie potwierdzi postoju.
    private var blocked = true
    private var blockReason = "Sprawdzam, czy auto stoi…"
    private var audioWhileDriving = false

    // ---------- SurfaceCallback ----------

    override fun onSurfaceAvailable(container: SurfaceContainer) {
        val surface = container.surface ?: return
        surfaceWidth = container.width
        surfaceHeight = container.height
        density = container.dpi / 160f

        val existing = virtualDisplay
        if (existing != null) {
            existing.surface = surface
            existing.resize(container.width, container.height, container.dpi)
            applyVisibleArea()
            return
        }

        val dm = context.getSystemService(DisplayManager::class.java)
        val vd = dm.createVirtualDisplay(
            "ParkTube",
            container.width,
            container.height,
            container.dpi,
            surface,
            0, // prywatny wyświetlacz: widzi go tylko ta aplikacja
        )
        virtualDisplay = vd
        createPresentation(vd.display)
    }

    override fun onSurfaceDestroyed(container: SurfaceContainer) {
        tearDown()
    }

    override fun onVisibleAreaChanged(visibleArea: Rect) {
        this.visibleArea = Rect(visibleArea)
        applyVisibleArea()
    }

    override fun onStableAreaChanged(stableArea: Rect) = Unit

    override fun onClick(x: Float, y: Float) {
        // 0. Siatka serwisów zasłania wszystko poza menu.
        val g = grid
        if (g != null && g.visibility == View.VISIBLE) {
            when (val tap = g.tap(x, y)) {
                is ServicesGridView.Tap.Close -> g.close()
                is ServicesGridView.Tap.Blocked -> onNotice?.invoke("Wybór serwisu tylko na postoju")
                is ServicesGridView.Tap.Pick -> {
                    g.close()
                    openService(tap.service)
                    // Wybór serwisu na postoju oznacza chęć oglądania.
                    if (!blocked) showVideo()
                }
                else -> Unit
            }
            return
        }
        val m = menu
        // 1. Pasek menu ParkTube.
        if (m != null && m.covers(x, y)) {
            m.bump()
            val item = m.hitTest(x, y) ?: return
            when {
                !m.isEnabled(item) -> onNotice?.invoke("Dostępne tylko na postoju")
                item == CarMenuView.Item.CLOSE -> m.hideNow()
                else -> {
                    onMenu?.invoke(item)
                    syncMenu()
                }
            }
            return
        }
        // 2. Panel podróży: suwak trybu, przycisk „Wideo”, a poza nimi menu.
        val panel = tripPanel
        val o = overlay
        if (o != null && o.visibility == View.VISIBLE) {
            if (panel != null && panel.visibility == View.VISIBLE) {
                when (panel.handleTap(x, y)) {
                    TripPanelView.TAP_VIDEO -> { showVideo(); return }
                    TripPanelView.TAP_MODE -> { syncMenu(); return }
                }
            }
            toggleMenu()
            return
        }
        // 3. Wideo: pierwsze stuknięcie pokazuje menu, przy otwartym menu stuknięcie klika w stronę.
        if (m != null && m.visibility != View.VISIBLE) {
            toggleMenu()
            return
        }
        m?.bump()
        val target = root ?: return
        val t = SystemClock.uptimeMillis()
        dispatchTouch(target, MotionEvent.ACTION_DOWN, x, y, t, t)
        dispatchTouch(target, MotionEvent.ACTION_UP, x, y, t, t + 60)
    }

    override fun onScroll(distanceX: Float, distanceY: Float) {
        grid?.takeIf { it.visibility == View.VISIBLE }?.let { it.scrollBy(distanceY); return }
        if (blocked || fullscreenView != null || overlay?.visibility == View.VISIBLE) return
        val dx = (distanceX / density).toInt()
        val dy = (distanceY / density).toInt()
        webView?.evaluateJavascript("window.scrollBy($dx,$dy);", null)
    }

    override fun onFling(velocityX: Float, velocityY: Float) {
        if (blocked || fullscreenView != null || overlay?.visibility == View.VISIBLE) return
        val dy = (-velocityY * 0.3f / density).toInt()
        webView?.evaluateJavascript("window.scrollBy({top:$dy,behavior:'smooth'});", null)
    }

    override fun onScale(focusX: Float, focusY: Float, scaleFactor: Float) = Unit

    // ---------- Sterowanie z przycisków ----------

    fun goBack() {
        if (blocked) return
        val cb = fullscreenCallback
        if (cb != null) {
            cb.onCustomViewHidden()
            return
        }
        webView?.let { if (it.canGoBack()) it.goBack() }
    }

    fun reload() {
        webView?.reload()
    }

    /** Przełącza serwis (YouTube, Netflix…) i otwiera jego stronę startową. */
    fun openService(newService: Service) {
        service = newService
        Prefs.setServiceId(context, newService.id)
        applyUserAgent()
        loadUrl(newService.url)
    }

    /**
     * Tekst z klawiatury Android Auto. Na YouTube otwiera wyniki wyszukiwania,
     * w innych serwisach wpisuje tekst w aktywne pole (albo pierwsze pole tekstowe) i zatwierdza.
     */
    fun submitText(text: String) {
        if (service.id == "youtube") {
            loadUrl("https://m.youtube.com/results?search_query=" + Uri.encode(text))
            return
        }
        webView?.evaluateJavascript("(" + TYPE_JS + ")(" + JSONObject.quote(text) + ");", null)
    }

    private fun applyUserAgent() {
        val web = webView ?: return
        val base = defaultUserAgent ?: web.settings.userAgentString.also { defaultUserAgent = it }
        web.settings.userAgentString = Services.userAgent(base, service.desktop)
    }

    fun loadUrl(url: String) {
        currentUrl = url
        webView?.loadUrl(url)
    }

    /** Pokazuje siatkę serwisów na ekranie auta. */
    fun openServicesGrid() {
        menu?.hideNow()
        grid?.let {
            it.pickable = !blocked
            it.open()
        }
    }

    fun toggleMenu() {
        menu?.toggle()
        syncMenu()
    }

    /** Na postoju: zamiast panelu pokaż wideo. */
    fun showVideo() {
        if (blocked) {
            onNotice?.invoke("Wideo tylko na postoju")
            return
        }
        videoChosen = true
        applyBlockedState()
    }

    /** Wróć do panelu podróży. */
    fun showPanel() {
        videoChosen = false
        applyBlockedState()
    }

    private fun syncMenu() {
        val m = menu ?: return
        m.driving = blocked
        m.panelShown = overlay?.visibility == View.VISIBLE
        m.modeName = Prefs.driveModeName(Prefs.driveMode(context))
        m.invalidate()
    }

    fun setBlocked(blocked: Boolean, reason: String, audioWhileDriving: Boolean) {
        if (blocked) {
            videoChosen = false
            parkedSince = 0L
        } else if (this.blocked || parkedSince == 0L) {
            parkedSince = SystemClock.elapsedRealtime()
        }
        this.blocked = blocked
        grid?.pickable = !blocked
        this.blockReason = reason
        this.audioWhileDriving = audioWhileDriving
        applyBlockedState()
    }

    fun release() {
        tearDown()
        trip.release()
    }

    // ---------- Wnętrze ----------

    @SuppressLint("SetJavaScriptEnabled")
    private fun createPresentation(display: Display) {
        val p = Presentation(context, display, android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen)
        val ctx = p.context

        val rootLayout = FrameLayout(ctx).apply { setBackgroundColor(Color.BLACK) }
        val contentLayout = FrameLayout(ctx)
        rootLayout.addView(contentLayout, matchParent())

        val web = WebView(ctx).apply {
            setBackgroundColor(Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    // Blokujemy intent:// i linki do aplikacji YouTube — zostajemy w WebView.
                    val scheme = request.url.scheme ?: return true
                    return scheme != "http" && scheme != "https"
                }

                override fun onPageFinished(view: WebView, url: String) {
                    pageFinished(view, url)
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onShowCustomView(view: View, callback: WebChromeClient.CustomViewCallback) {
                    showFullscreen(view, callback)
                }

                override fun onHideCustomView() {
                    hideFullscreen()
                }

                // Serwisy z zabezpieczonym wideo (Netflix, Prime…) proszą o dostęp do modułu DRM.
                override fun onPermissionRequest(request: PermissionRequest) {
                    grantDrmOnly(request)
                }
            }
        }
        contentLayout.addView(web, matchParent())

        // Nakładka na czas jazdy: tapeta (jeśli dostępna) i krótki podpis na dole.
        val overlayView = FrameLayout(ctx).apply { setBackgroundColor(Color.BLACK) }
        val image = ImageView(ctx).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        overlayView.addView(image, matchParent())
        val panel = TripPanelView(ctx, trip)
        overlayView.addView(panel, matchParent())
        val caption = TextView(ctx).apply {
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        overlayView.addView(caption, matchParent())
        rootLayout.addView(overlayView, matchParent())
        val gridView = ServicesGridView(ctx).apply { visibility = View.GONE }
        rootLayout.addView(gridView, matchParent())
        val menuView = CarMenuView(ctx)
        rootLayout.addView(menuView, matchParent())

        p.setContentView(rootLayout)
        p.show()

        presentation = p
        root = rootLayout
        content = contentLayout
        webView = web
        overlay = overlayView
        overlayText = caption
        overlayImage = image
        tripPanel = panel
        menu = menuView
        grid = gridView

        applyUserAgent()
        web.loadUrl(currentUrl)
        applyVisibleArea()
        applyBlockedState()
    }

    // Osobne metody, bo wewnątrz bloku WebView nazwa „overlay" oznaczałaby View.getOverlay().
    private fun showFullscreen(view: View, callback: WebChromeClient.CustomViewCallback) {
        val r = this.root ?: return
        val blocker = this.overlay ?: return
        fullscreenView = view
        fullscreenCallback = callback
        // Pełny ekran wideo wstawiamy pod nakładkę blokady.
        r.addView(view, r.indexOfChild(blocker), matchParent())
        this.webView?.visibility = View.INVISIBLE
    }

    private fun grantDrmOnly(request: PermissionRequest) {
        val drm = PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID
        if (request.resources.contains(drm)) request.grant(arrayOf(drm)) else request.deny()
    }

    private fun pageFinished(view: WebView, url: String) {
        currentUrl = url
        if (blocked && !audioWhileDriving) view.evaluateJavascript(PAUSE_JS, null)
    }

    private fun hideFullscreen() {
        fullscreenView?.let { this.root?.removeView(it) }
        fullscreenView = null
        fullscreenCallback = null
        this.webView?.visibility = View.VISIBLE
    }

    private fun applyBlockedState() {
        val o = overlay ?: return
        val caption = overlayText ?: return
        val image = overlayImage ?: return
        val panel = tripPanel
        val panelMode = panel != null && Prefs.tripPanel(context) && (blocked || !videoChosen)
        if (panelMode && panel != null) {
            // Panel podróży: w czasie jazdy zawsze, na postoju dopóki kierowca nie wybierze wideo.
            panel.parkedSince = if (blocked) 0L else parkedSince
            val notes = mutableListOf("Wideo dostępne na postoju")
            if (blockReason.isNotEmpty() && blockReason != "Auto jest w ruchu") {
                notes += blockReason.replace("\n", " ")
            }
            if (audioWhileDriving) notes += "dźwięk gra dalej"
            panel.caption = notes.joinToString(" · ")
            panel.visibility = View.VISIBLE
            image.setImageDrawable(null)
            caption.visibility = View.GONE
            o.visibility = View.VISIBLE
            if (!audioWhileDriving) webView?.evaluateJavascript(PAUSE_JS, null)
            syncMenu()
            return
        }
        panel?.visibility = View.GONE
        caption.visibility = View.VISIBLE
        if (blocked) {
            val sound = if (audioWhileDriving) "\n\nDźwięk gra dalej." else ""
            val background = DriveBackground.load(context, surfaceWidth, surfaceHeight)
            image.setImageDrawable(background)
            val lp = caption.layoutParams as FrameLayout.LayoutParams
            if (background != null) {
                // Jest tapeta: tylko mały podpis na dole.
                caption.text = "Wideo tylko na postoju"
                caption.textSize = 16f
                caption.setBackgroundColor(0x99000000.toInt())
                caption.setPadding(24, 12, 24, 12)
                lp.width = ViewGroup.LayoutParams.WRAP_CONTENT
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
                lp.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                lp.bottomMargin = 32
            } else {
                caption.text = "Wideo tylko na postoju\n\n$blockReason$sound"
                caption.textSize = 26f
                caption.setBackgroundColor(Color.TRANSPARENT)
                caption.setPadding(48, 48, 48, 48)
                lp.width = ViewGroup.LayoutParams.MATCH_PARENT
                lp.height = ViewGroup.LayoutParams.MATCH_PARENT
                lp.gravity = Gravity.CENTER
                lp.bottomMargin = 0
            }
            caption.layoutParams = lp
            o.visibility = View.VISIBLE
            if (!audioWhileDriving) webView?.evaluateJavascript(PAUSE_JS, null)
        } else {
            o.visibility = View.GONE
            image.setImageDrawable(null)
        }
        syncMenu()
    }

    private fun applyVisibleArea() {
        val c = content ?: return
        val a = visibleArea ?: return
        if (surfaceWidth == 0 || surfaceHeight == 0) return
        // Treść tylko w obszarze niezasłoniętym przez przyciski Android Auto.
        val left = a.left.coerceAtLeast(0)
        val top = a.top.coerceAtLeast(0)
        val right = (surfaceWidth - a.right).coerceAtLeast(0)
        val bottom = (surfaceHeight - a.bottom).coerceAtLeast(0)
        c.setPadding(left, top, right, bottom)
        tripPanel?.setPadding(left, top, right, bottom)
        menu?.setPadding(left, top, right, bottom)
        grid?.setPadding(left, top, right, bottom)
    }

    private fun tearDown() {
        fullscreenCallback?.onCustomViewHidden()
        fullscreenView = null
        fullscreenCallback = null
        webView?.let { w ->
            w.url?.let { currentUrl = it }
            w.stopLoading()
            (w.parent as? ViewGroup)?.removeView(w)
            w.destroy()
        }
        webView = null
        presentation?.dismiss()
        presentation = null
        root = null
        content = null
        overlay = null
        overlayText = null
        overlayImage = null
        tripPanel = null
        menu = null
        grid = null
        virtualDisplay?.release()
        virtualDisplay = null
    }

    private fun dispatchTouch(target: View, action: Int, x: Float, y: Float, downTime: Long, eventTime: Long) {
        val ev = MotionEvent.obtain(downTime, eventTime, action, x, y, 0)
        ev.source = InputDevice.SOURCE_TOUCHSCREEN
        target.dispatchTouchEvent(ev)
        ev.recycle()
    }

    private fun matchParent() = FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT,
    )
}
