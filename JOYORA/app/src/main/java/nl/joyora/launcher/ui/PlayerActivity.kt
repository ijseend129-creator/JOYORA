package nl.joyora.launcher.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.content.pm.ActivityInfo
import android.net.Uri
import android.net.http.SslError
import android.os.Bundle
import android.os.Message
import android.os.SystemClock
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.webkit.*
import android.widget.*
import nl.joyora.launcher.data.Game
import nl.joyora.launcher.data.Library
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.util.zip.GZIPInputStream

/** Speelt een game binnen JOYORA; er wordt nooit een externe browser geopend. */
class PlayerActivity : Activity() {
    private lateinit var game: Game
    private lateinit var web: WebView
    private lateinit var root: FrameLayout
    private lateinit var progress: ProgressBar
    private var errorView: View? = null
    private var fullscreenView: View? = null
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null
    private var menu: Dialog? = null
    private var resumedAt = 0L
    private var selectHeld = false

    private val host get() = "${game.id}.joyora.invalid"
    private val startUrl: String
        get() = if (game.local) Uri.Builder().scheme("https").authority(host)
            .apply { game.source.split('/').forEach { appendPath(it) } }.build().toString()
        else game.source

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Library.init(this)
        game = Library.game(intent.getStringExtra("id")) ?: run { finish(); return }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        applyOrientation()

        root = FrameLayout(this)
        root.setBackgroundColor(0xFF000000.toInt())
        web = WebView(this)
        setupWeb()
        root.addView(web, FrameLayout.LayoutParams(MATCH, MATCH))
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        root.addView(progress, FrameLayout.LayoutParams(MATCH, dp(4), Gravity.TOP))
        val handle = iconButton(Icon.MENU, "Spelmenu", 34, 0x80000000.toInt()) { showMenu() }
        handle.alpha = 0.55f
        handle.isFocusable = false
        root.addView(handle, FrameLayout.LayoutParams(dp(34), dp(34), Gravity.TOP or Gravity.START)
            .apply { setMargins(dp(6), dp(6), 0, 0) })
        setContentView(root)

        if (savedInstanceState == null) {
            game.playCount++
            game.lastPlayed = System.currentTimeMillis()
            Library.save()
        }
        web.loadUrl(startUrl)
        web.requestFocus()
    }

    private fun applyOrientation() {
        requestedOrientation = when (game.orientation) {
            "landscape" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            "portrait" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            else -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWeb() {
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            useWideViewPort = true
            loadWithOverviewMode = true
            allowFileAccess = false
            allowContentAccess = false
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = false
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)

        web.setWebViewClient(object : WebViewClient() {
            @Deprecated("Deprecated in Java")
            override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
                val scheme = Uri.parse(url).scheme?.lowercase()
                if (scheme in listOf("http", "https", "about", "data", "blob", "javascript")) return false
                // market://, intent:// enz. zouden de speler uit de launcher halen.
                Toast.makeText(this@PlayerActivity, "Externe apps worden niet geopend", Toast.LENGTH_SHORT).show()
                return true
            }

            // api26-begin
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                Toast.makeText(this@PlayerActivity, "De game is gestopt (mogelijk te weinig geheugen)",
                    Toast.LENGTH_LONG).show()
                finish()
                return true
            }
            // api26-end

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                if (!game.local || request.url.host != host) return null
                return serve(request.url.path.orEmpty())
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) showError(error.description.toString())
            }

            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                handler.cancel()
                if (error.url == view.url || error.url == startUrl) showError("De beveiliging van deze website klopt niet")
            }
        })

        web.setWebChromeClient(object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, value: Int) {
                progress.progress = value
                progress.visibility = if (value >= 100) View.GONE else View.VISIBLE
            }

            /** Nieuwe vensters (target=_blank) openen gewoon in dezelfde speler. */
            override fun onCreateWindow(view: WebView, isDialog: Boolean, userGesture: Boolean, result: Message): Boolean {
                if (!userGesture) return false
                val popup = WebView(this@PlayerActivity)
                popup.setWebViewClient(object : WebViewClient() {
                    @Deprecated("Deprecated in Java")
                    override fun shouldOverrideUrlLoading(v: WebView, url: String): Boolean {
                        val scheme = Uri.parse(url).scheme?.lowercase()
                        if (scheme == "http" || scheme == "https") web.loadUrl(url)
                        popup.post { popup.destroy() }
                        return true
                    }

                    // api26-begin
                    override fun onRenderProcessGone(v: WebView, detail: RenderProcessGoneDetail): Boolean {
                        popup.post { popup.destroy() }
                        return true
                    }
                    // api26-end
                })
                (result.obj as WebView.WebViewTransport).webView = popup
                result.sendToTarget()
                return true
            }

            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                if (fullscreenView != null) { callback.onCustomViewHidden(); return }
                fullscreenView = view
                fullscreenCallback = callback
                root.addView(view, FrameLayout.LayoutParams(MATCH, MATCH))
                immersive()
            }

            override fun onHideCustomView() = leaveFullscreen()

            override fun onPermissionRequest(request: PermissionRequest) = request.deny()
        })
    }

    private fun leaveFullscreen() {
        val view = fullscreenView ?: return
        root.removeView(view)
        fullscreenView = null
        fullscreenCallback?.onCustomViewHidden()
        fullscreenCallback = null
    }

    /** Levert bestanden van een geüploade game via een eigen https-adres (nodig voor modules, fetch en WASM). */
    private fun serve(path: String): WebResourceResponse {
        val base = Library.contentDir(game.id)
        var file = File(base, path.trimStart('/'))
        if (file.isDirectory) file = File(file, "index.html")
        val inside = file.canonicalPath.startsWith(base.canonicalPath + File.separator)
        if (!inside || !file.isFile) return WebResourceResponse("text/plain", "utf-8", 404, "Not Found",
            emptyMap(), ByteArrayInputStream(ByteArray(0)))
        var name = file.name.lowercase()
        var stream: InputStream = file.inputStream()
        if (name.endsWith(".gz") || name.endsWith(".unityweb")) {
            val gzip = file.inputStream().use { it.read() == 0x1f && it.read() == 0x8b }
            if (gzip) stream = GZIPInputStream(stream)
            name = name.removeSuffix(".gz").removeSuffix(".unityweb")
        }
        val type = when (name.substringAfterLast('.')) {
            "html", "htm" -> "text/html"
            "js", "mjs" -> "text/javascript"
            "css" -> "text/css"
            "json" -> "application/json"
            "wasm" -> "application/wasm"
            "svg" -> "image/svg+xml"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "mp3" -> "audio/mpeg"
            "ogg" -> "audio/ogg"
            "wav" -> "audio/wav"
            "m4a" -> "audio/mp4"
            "mp4" -> "video/mp4"
            "webm" -> "video/webm"
            "woff" -> "font/woff"
            "woff2" -> "font/woff2"
            "ttf" -> "font/ttf"
            "xml" -> "application/xml"
            "txt" -> "text/plain"
            else -> "application/octet-stream"
        }
        val encoding = if (type.startsWith("text/") || type == "application/json") "utf-8" else null
        return WebResourceResponse(type, encoding, 200, "OK", mapOf("Cache-Control" to "no-cache"), stream)
    }

    private fun showError(reason: String) {
        errorView?.let { root.removeView(it) }
        val retry = pill("Opnieuw proberen", true) {
            errorView?.let { root.removeView(it) }
            errorView = null
            web.loadUrl(startUrl)
            web.requestFocus()
        }
        val box = column(
            label("Deze game kan niet laden", 18f, WHITE, true),
            label(reason, 13f, DIM, lines = 4).margins(t = 8),
            retry.margins(t = 16),
            pill("Terug naar JOYORA") { finish() }.margins(t = 8),
        )
        box.setGravity(Gravity.CENTER)
        box.setPadding(dp(32), dp(32), dp(32), dp(32))
        box.setBackgroundColor(INK)
        root.addView(box, FrameLayout.LayoutParams(MATCH, MATCH))
        errorView = box
        retry.requestFocus()
    }

    private fun showMenu() {
        if (menu?.isShowing == true) return
        web.onPause()
        val dialog = panel(game.title) { d ->
            button("Verder spelen", true) { d.dismiss() }
            button("Opnieuw laden") {
                d.dismiss()
                errorView?.let { root.removeView(it) }
                errorView = null
                web.loadUrl(startUrl)
            }
            if (web.canGoBack()) button("Vorige pagina") { d.dismiss(); web.goBack() }
            val names = mapOf("auto" to "Automatisch", "landscape" to "Liggend", "portrait" to "Staand")
            button("Schermstand: ${names[game.orientation]}") {
                val keys = names.keys.toList()
                game.orientation = keys[(keys.indexOf(game.orientation) + 1) % keys.size]
                Library.save()
                applyOrientation()
                d.dismiss()
            }
            button("Afsluiten") { d.dismiss(); finish() }
        }
        dialog.setOnDismissListener { web.onResume(); immersive(); web.requestFocus() }
        menu = dialog
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (fullscreenView != null) leaveFullscreen() else showMenu()
    }

    /** Controllerknoppen gaan naar de game, zodat B niet als 'terug' werkt. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // Select + Start opent het spelmenu, ook op controllers zonder terugknop.
        if (event.keyCode == KeyEvent.KEYCODE_BUTTON_SELECT) selectHeld = event.action == KeyEvent.ACTION_DOWN
        if (event.keyCode == KeyEvent.KEYCODE_BUTTON_START && selectHeld) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) { selectHeld = false; showMenu() }
            return true
        }
        if (errorView == null && KeyEvent.isGamepadButton(event.keyCode) && event.keyCode != KeyEvent.KEYCODE_BUTTON_MODE) {
            web.dispatchKeyEvent(event)
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onResume() {
        super.onResume()
        if (!::web.isInitialized) return
        immersive()
        web.resumeTimers()
        if (menu?.isShowing != true) web.onResume()
        resumedAt = SystemClock.elapsedRealtime()
    }

    override fun onPause() {
        super.onPause()
        if (!::web.isInitialized) return
        web.onPause()
        web.pauseTimers()
        if (resumedAt > 0) {
            game.playSeconds += (SystemClock.elapsedRealtime() - resumedAt) / 1000
            game.lastPlayed = System.currentTimeMillis()
            resumedAt = 0
            Library.save()
        }
        CookieManager.getInstance().flush()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) immersive()
    }

    override fun onDestroy() {
        menu?.setOnDismissListener(null)
        menu?.dismiss()
        if (::web.isInitialized) {
            root.removeView(web)
            web.destroy()
        }
        super.onDestroy()
    }
}
