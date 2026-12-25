package io.legado.app.ui.book.read

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.util.Log
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.webkit.JavascriptInterface
import android.webkit.MimeTypeMap
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File
import java.net.URLConnection

class CustomContentBridge(
    private val handler: Handler,
    private val contextProvider: () -> String,
    private val onNext: () -> Unit,
    private val onPrev: () -> Unit,
    private val onToggleMenu: () -> Unit,
    private val onToast: (String) -> Unit,
    private val onOpenLink: (String) -> Unit,
    private val onError: (String) -> Unit,
) {
    @Volatile
    private var destroyed = false

    fun destroy() {
        destroyed = true
    }

    private fun post(action: () -> Unit) {
        if (destroyed) return
        handler.post { if (!destroyed) action() }
    }

    @JavascriptInterface
    fun getContext(): String = if (destroyed) "{}" else contextProvider()

    @JavascriptInterface
    fun next() {
        post(onNext)
    }

    @JavascriptInterface
    fun prev() {
        post(onPrev)
    }

    @JavascriptInterface
    fun toggleMenu() {
        post(onToggleMenu)
    }

    @JavascriptInterface
    fun toast(message: String?) {
        if (destroyed || message.isNullOrBlank()) return
        val text = message.take(300)
        post { onToast(text) }
    }

    @JavascriptInterface
    fun openLink(url: String?) {
        if (destroyed || url.isNullOrBlank() || url.length > 2048) return
        val uri = runCatching { Uri.parse(url.trim()) }.getOrNull() ?: return
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return
        post { onOpenLink(uri.toString()) }
    }

    @JavascriptInterface
    fun log(level: String?, message: String?) {
        if (destroyed) return
        val safeLevel = level?.takeIf { it in setOf("debug", "info", "warn", "error") } ?: "info"
        val text = message.orEmpty().take(1000)
        val priority = when (safeLevel) {
            "error" -> Log.ERROR
            "warn" -> Log.WARN
            "debug" -> Log.DEBUG
            else -> Log.INFO
        }
        Log.println(priority, TAG, text)
        if (safeLevel == "error" && text.isNotBlank()) {
            post { onError(text) }
        }
    }

    companion object {
        private const val TAG = "CustomContentView"
    }
}

@SuppressLint("SetJavaScriptEnabled")
class CustomContentView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : FrameLayout(context, attrs, defStyleAttr) {

    interface Callback {
        fun onNextChapter()
        fun onPrevChapter()
        fun onToggleMenu()
        fun onToast(message: String)
        fun onOpenLink(url: String)
        fun onError(message: String)
    }

    var callback: Callback? = null

    @Volatile
    private var contextJson: String = "{}"
    private var currentCode: String? = null
    private var galleryMode = false
    private var pageReady = false
    private var webViewDead = false
    private var pendingContextJson: String? = null
    private var loadedContextJson: String? = null
    private var lastAppliedContextJson: String? = null
    private var destroyed = false
    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L

    private val mainHandler = Handler(Looper.getMainLooper())
    private val bridge = CustomContentBridge(
        handler = mainHandler,
        contextProvider = { contextJson },
        onNext = { callback?.onNextChapter() },
        onPrev = { callback?.onPrevChapter() },
        onToggleMenu = { callback?.onToggleMenu() },
        onToast = { callback?.onToast(it) },
        onOpenLink = { callback?.onOpenLink(it) },
        onError = { callback?.onError(it) },
    )
    private val gson = Gson()
    private val webView = WebView(context).apply {
        setBackgroundColor(Color.TRANSPARENT)
        settings.javaScriptEnabled = true
        settings.cacheMode = WebSettings.LOAD_NO_CACHE
        settings.domStorageEnabled = false
        settings.allowFileAccess = true
        settings.allowContentAccess = true
        @Suppress("DEPRECATION")
        settings.allowFileAccessFromFileURLs = false
        @Suppress("DEPRECATION")
        settings.allowUniversalAccessFromFileURLs = false
        settings.setSupportMultipleWindows(false)
        settings.setGeolocationEnabled(false)
        settings.javaScriptCanOpenWindowsAutomatically = false
        addJavascriptInterface(bridge, "Android")
        webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message?,
            ): Boolean = false
        }
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?,
            ): Boolean = true

            @Deprecated("Deprecated in Java")
            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean = true

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?,
            ): WebResourceResponse? {
                val uri = request?.url ?: return null
                return when (uri.scheme?.lowercase()) {
                    "content", "file" -> openLocalResource(uri)
                    else -> null
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                pageReady = true
                val pending = pendingContextJson
                if (pending != null && pending != loadedContextJson) {
                    loadedContextJson = pending
                    lastAppliedContextJson = pending
                    evaluateUpdate(pending)
                }
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?,
            ): Boolean {
                webViewDead = true
                hide()
                callback?.onError("渲染进程已退出")
                return true
            }
        }
    }

    init {
        visibility = GONE
        addView(
            webView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )
    }

    fun isShowing(): Boolean = !destroyed && !webViewDead && visibility == VISIBLE

    fun render(code: String, nextContextJson: String) {
        if (destroyed) return
        if (code.isBlank() || webViewDead) {
            hide()
            return
        }
        if (visibility != VISIBLE) visibility = VISIBLE
        contextJson = nextContextJson
        if (currentCode != code || galleryMode) {
            loadPage(code, nextContextJson)
            return
        }
        if (pageReady && nextContextJson == lastAppliedContextJson) return
        lastAppliedContextJson = nextContextJson
        pendingContextJson = nextContextJson
        if (pageReady) {
            loadedContextJson = nextContextJson
            evaluateUpdate(nextContextJson)
        }
    }

    fun renderGallery(nextContextJson: String) {
        if (destroyed) return
        if (webViewDead) {
            hide()
            return
        }
        if (visibility != VISIBLE) visibility = VISIBLE
        contextJson = nextContextJson
        if (!galleryMode || !pageReady) {
            if (galleryMode) {
                pendingContextJson = nextContextJson
            } else {
                loadGalleryPage(nextContextJson)
            }
            return
        }
        if (nextContextJson == lastAppliedContextJson) return
        lastAppliedContextJson = nextContextJson
        pendingContextJson = nextContextJson
        loadedContextJson = nextContextJson
        evaluateUpdate(nextContextJson)
    }

    fun onPageKey(next: Boolean) {
        if (!isShowing()) return
        val direction = if (next) "next" else "prev"
        webView.evaluateJavascript(
            "(function(){try{return typeof window.__RD_PAGE_KEY__==='function'&&window.__RD_PAGE_KEY__('$direction')===true;}catch(e){return false;}})()"
        ) { result ->
            if (!isShowing()) return@evaluateJavascript
            if (result != "true") {
                if (next) callback?.onNextChapter() else callback?.onPrevChapter()
            }
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val handled = super.dispatchTouchEvent(ev)
        if (isShowing()) {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.x
                    downY = ev.y
                    downTime = ev.eventTime
                }
                MotionEvent.ACTION_UP -> {
                    handleGestureUp(ev.x, ev.y, ev.eventTime - downTime)
                }
            }
        }
        return handled
    }

    private fun handleGestureUp(upX: Float, upY: Float, duration: Long) {
        val viewWidth = width
        if (viewWidth <= 0) return
        val dx = upX - downX
        val dy = upY - downY
        val absX = kotlin.math.abs(dx)
        val absY = kotlin.math.abs(dy)
        val action = when {
            absX < touchSlop && absY < touchSlop && duration < 350L -> {
                val ratio = downX / viewWidth
                when {
                    ratio < 0.25f -> ACTION_PREV
                    ratio > 0.75f -> ACTION_NEXT
                    else -> ACTION_MENU
                }
            }
            absX > SWIPE_DP * density && absX > absY * 1.5f && duration < 700L -> {
                if (dx < 0) ACTION_NEXT else ACTION_PREV
            }
            else -> ACTION_NONE
        }
        if (action == ACTION_NONE) return
        val cssX = downX / density
        val cssY = downY / density
        val js = "(function(){var el=document.elementFromPoint($cssX,$cssY);" +
            "while(el){if(el.hasAttribute&&el.hasAttribute('data-rd-no-gesture'))return 'no';" +
            "var t=el.tagName;if(t==='BUTTON'||t==='A'||t==='INPUT'||t==='TEXTAREA'||t==='SELECT'||t==='LABEL'||t==='OPTION'||t==='SUMMARY')return 'no';" +
            "if(el.isContentEditable)return 'no';" +
            "if(typeof el.onclick==='function')return 'no';" +
            "if(el.hasAttribute&&el.hasAttribute('onclick'))return 'no';" +
            "if(el.getAttribute&&el.getAttribute('role')==='button')return 'no';" +
            "var cs=window.getComputedStyle?getComputedStyle(el):null;" +
            "if(cs&&(cs.overflowX==='auto'||cs.overflowX==='scroll')&&el.scrollWidth>el.clientWidth+4)return 'no';" +
            "el=el.parentElement;}return 'yes';})()"
        webView.evaluateJavascript(js) { result ->
            if (!isShowing() || result?.trim('"') != "yes") return@evaluateJavascript
            when (action) {
                ACTION_PREV -> callback?.onPrevChapter()
                ACTION_NEXT -> callback?.onNextChapter()
                ACTION_MENU -> callback?.onToggleMenu()
            }
        }
    }

    fun hide() {
        if (destroyed) return
        visibility = GONE
        currentCode = null
        galleryMode = false
        pageReady = false
        pendingContextJson = null
        loadedContextJson = null
        lastAppliedContextJson = null
        runCatching { webView.stopLoading() }
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        bridge.destroy()
        callback = null
        runCatching {
            webView.stopLoading()
            webView.removeJavascriptInterface("Android")
            webView.destroy()
        }
    }

    private fun openLocalResource(uri: Uri): WebResourceResponse? {
        return runCatching {
            val mime = when (uri.scheme?.lowercase()) {
                "content" -> context.contentResolver.getType(uri)
                else -> null
            } ?: guessMime(uri)
            val stream = when (uri.scheme?.lowercase()) {
                "content" -> context.contentResolver.openInputStream(uri)
                else -> uri.path?.let { File(it).inputStream() }
            } ?: return null
            WebResourceResponse(mime, null, stream)
        }.getOrNull()
    }

    private fun guessMime(uri: Uri): String {
        val name = uri.lastPathSegment.orEmpty()
        val extension = name.substringAfterLast('.', "").lowercase()
        if (extension.isNotEmpty()) {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)?.let { return it }
        }
        return URLConnection.guessContentTypeFromName(name) ?: "application/octet-stream"
    }

    private fun loadPage(code: String, nextContextJson: String) {
        val runtime = loadAsset(RUNTIME_ASSET)
        if (runtime == null) {
            hide()
            callback?.onError("缺少内置正文运行时资源")
            return
        }
        currentCode = code
        galleryMode = false
        pageReady = false
        pendingContextJson = nextContextJson
        loadedContextJson = nextContextJson
        lastAppliedContextJson = nextContextJson
        webView.loadDataWithBaseURL(
            BASE_URL,
            buildHtml(runtime, code, nextContextJson),
            "text/html",
            "UTF-8",
            null,
        )
    }

    private fun loadGalleryPage(nextContextJson: String) {
        val runtime = loadAsset(GALLERY_ASSET)
        if (runtime == null) {
            hide()
            callback?.onError("缺少内置图集样式资源")
            return
        }
        currentCode = null
        galleryMode = true
        pageReady = false
        pendingContextJson = nextContextJson
        loadedContextJson = nextContextJson
        lastAppliedContextJson = nextContextJson
        webView.loadDataWithBaseURL(
            BASE_URL,
            buildHtml(runtime, null, nextContextJson),
            "text/html",
            "UTF-8",
            null,
        )
    }

    private fun loadAsset(path: String): String? = runCatching {
        context.applicationContext.assets.open(path)
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
    }.getOrNull()

    private fun buildHtml(runtime: String, code: String?, nextContextJson: String): String {
        val boot = JsonObject().apply {
            if (code != null) addProperty("code", code)
            val parsed = runCatching { JsonParser.parseString(nextContextJson) }.getOrNull()
            if (parsed != null && parsed.isJsonObject) {
                add("context", parsed)
            } else {
                add("context", JsonObject())
            }
        }
        val bootJson = escapeForInlineScript(gson.toJson(boot))
        return runtime.replace("__RD_BOOT_SCRIPT__", "window.__RD_BOOT__ = $bootJson;")
    }

    private fun evaluateUpdate(nextContextJson: String) {
        val js = "window.__RD_update(${escapeForScript(nextContextJson)});"
        webView.evaluateJavascript(js, null)
    }

    private fun escapeForInlineScript(json: String): String = json
        .replace("</", "<\\/")
        .replace("\u2028", "\\u2028")
        .replace("\u2029", "\\u2029")

    private fun escapeForScript(json: String): String = json
        .replace("\u2028", "\\u2028")
        .replace("\u2029", "\\u2029")

    companion object {
        private const val RUNTIME_ASSET = "web/book-content/runtime.html"
        private const val GALLERY_ASSET = "web/book-content/gallery.html"
        private const val BASE_URL = "file:///android_asset/"
        private const val SWIPE_DP = 72f
        private const val ACTION_NONE = 0
        private const val ACTION_PREV = 1
        private const val ACTION_NEXT = 2
        private const val ACTION_MENU = 3
    }
}
