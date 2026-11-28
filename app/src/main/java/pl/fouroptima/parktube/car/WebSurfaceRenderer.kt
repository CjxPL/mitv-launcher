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
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer

/**
 * Rysuje WebView z YouTube na powierzchni ekranu auta.
 *
 * Jak to działa: powierzchnię od Android Auto podpinamy pod prywatny
 * wirtualny wyświetlacz (VirtualDisplay), a na nim pokazujemy okno
 * (Presentation) z WebView. Stuknięcia i przewijanie z ekranu auta
 * przekazujemy do WebView.
 */
class WebSurfaceRenderer(private val context: Context) : SurfaceCallback {

    companion object {
        const val HOME_URL = "https://m.youtube.com/"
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
    private var fullscreenView: View? = null
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null

    private var currentUrl = HOME_URL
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
        if (blocked) return
        val target = root ?: return
        val t = SystemClock.uptimeMillis()
        dispatchTouch(target, MotionEvent.ACTION_DOWN, x, y, t, t)
        dispatchTouch(target, MotionEvent.ACTION_UP, x, y, t, t + 60)
    }

    override fun onScroll(distanceX: Float, distanceY: Float) {
        if (blocked || fullscreenView != null) return
        val dx = (distanceX / density).toInt()
        val dy = (distanceY / density).toInt()
        webView?.evaluateJavascript("window.scrollBy($dx,$dy);", null)
    }

    override fun onFling(velocityX: Float, velocityY: Float) {
        if (blocked || fullscreenView != null) return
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

    fun loadUrl(url: String) {
        currentUrl = url
        webView?.loadUrl(url)
    }

    fun setBlocked(blocked: Boolean, reason: String, audioWhileDriving: Boolean) {
        this.blocked = blocked
        this.blockReason = reason
        this.audioWhileDriving = audioWhileDriving
        applyBlockedState()
    }

    fun release() {
        tearDown()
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
            // Bez znacznika "wv" YouTube traktuje nas jak zwykłą przeglądarkę mobilną.
            settings.userAgentString = settings.userAgentString.replace("; wv", "")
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
            }
        }
        contentLayout.addView(web, matchParent())

        // Nakładka na czas jazdy: tapeta (jeśli dostępna) i krótki podpis na dole.
        val overlayView = FrameLayout(ctx).apply { setBackgroundColor(Color.BLACK) }
        val image = ImageView(ctx).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        overlayView.addView(image, matchParent())
        val caption = TextView(ctx).apply {
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        overlayView.addView(caption, matchParent())
        rootLayout.addView(overlayView, matchParent())

        p.setContentView(rootLayout)
        p.show()

        presentation = p
        root = rootLayout
        content = contentLayout
        webView = web
        overlay = overlayView
        overlayText = caption
        overlayImage = image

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
    }

    private fun applyVisibleArea() {
        val c = content ?: return
        val a = visibleArea ?: return
        if (surfaceWidth == 0 || surfaceHeight == 0) return
        // Treść tylko w obszarze niezasłoniętym przez przyciski Android Auto.
        c.setPadding(
            a.left.coerceAtLeast(0),
            a.top.coerceAtLeast(0),
            (surfaceWidth - a.right).coerceAtLeast(0),
            (surfaceHeight - a.bottom).coerceAtLeast(0),
        )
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
