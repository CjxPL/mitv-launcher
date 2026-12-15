package pl.fouroptima.parktube

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Logowanie do wybranego serwisu na telefonie. WebView tutaj i WebView na ekranie auta
 * działają w tej samej aplikacji, więc mają wspólne ciasteczka — po zalogowaniu
 * tutaj auto też jest zalogowane (po odświeżeniu strony).
 */
class LoginActivity : Activity() {

    companion object {
        const val EXTRA_SERVICE = "service"
    }

    private lateinit var web: WebView
    private lateinit var service: Service

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        service = Services.byId(this, intent.getStringExtra(EXTRA_SERVICE))
        ServiceStatus.markLoginVisit(this, service.id)
        title = "Logowanie: " + service.name

        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            // Ten sam identyfikator przeglądarki co w aucie.
            settings.userAgentString = Services.userAgent(settings.userAgentString, service.desktop)
            if (service.desktop) {
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.setSupportZoom(true)
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
            }
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            // Serwisy z zabezpieczonym wideo (HBO Max, Netflix…) sprawdzają moduł DRM już przy logowaniu.
            webChromeClient = object : WebChromeClient() {
                override fun onPermissionRequest(request: PermissionRequest) {
                    val drm = PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID
                    if (request.resources.contains(drm)) request.grant(arrayOf(drm)) else request.deny()
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val scheme = request.url.scheme ?: return true
                    return scheme != "http" && scheme != "https"
                }

                override fun onPageFinished(view: WebView, url: String) {
                    CookieManager.getInstance().flush()
                }
            }
        }

        val pad = (8 * resources.displayMetrics.density).toInt()
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(pad * 2, pad, pad, pad)
            addView(TextView(context).apply {
                text = title
                textSize = 18f
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(Button(context).apply {
                text = "Gotowe"
                setOnClickListener { done() }
            })
        }

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(header, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(web, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        SystemBars.setContent(this, layout)

        web.loadUrl(
            if (service.id == "youtube") {
                "https://accounts.google.com/ServiceLogin?service=youtube" +
                    "&continue=https%3A%2F%2Fm.youtube.com%2F"
            } else {
                service.url
            }
        )
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack() else done()
    }

    /** Tam, gdzie nie umiemy sprawdzić logowania sami, pytamy przy wyjściu. */
    private fun done() {
        if (ServiceStatus.hasMarker(service)) {
            finish()
            return
        }
        AlertDialog.Builder(this)
            .setMessage("Czy jesteś teraz zalogowany do " + service.name + "?")
            .setPositiveButton("Tak") { _, _ -> ServiceStatus.setConfirmed(this, service.id, true); finish() }
            .setNegativeButton("Nie") { _, _ -> ServiceStatus.setConfirmed(this, service.id, false); finish() }
            .show()
    }

    override fun onPause() {
        super.onPause()
        CookieManager.getInstance().flush()
    }

    override fun onDestroy() {
        CookieManager.getInstance().flush()
        (web.parent as? ViewGroup)?.removeView(web)
        web.destroy()
        super.onDestroy()
    }
}
