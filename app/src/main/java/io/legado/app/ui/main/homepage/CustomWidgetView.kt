package io.legado.app.ui.main.homepage

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.legado.app.data.entities.SearchBook

private const val TAG = "HomepageWidgetBridge"

class HomepageWidgetBridge(
    private val handler: Handler,
    private val onHeight: (Int) -> Unit,
    private val onBook: (SearchBook) -> Unit,
    private val onSource: (String, String) -> Unit,
    private val onShelf: () -> Unit,
    private val onHistory: () -> Unit,
    private val onRefresh: () -> Unit,
    private val onToast: (String) -> Unit,
    private val onLink: (String) -> Unit,
    private val onLog: (String, String) -> Unit,
    private val onBackInterceptorChange: (Boolean) -> Unit,
) {
    @Volatile
    private var destroyed = false
    @Volatile
    private var backInterceptor = false
    private var lastRefreshAt = 0L

    fun destroy() {
        destroyed = true
        backInterceptor = false
    }

    fun isDestroyed(): Boolean = destroyed

    fun consumeBack(): Boolean {
        synchronized(this) {
            if (destroyed || !backInterceptor) return false
            backInterceptor = false
        }
        handler.post { if (!destroyed) onBackInterceptorChange(false) }
        return true
    }

    @JavascriptInterface
    fun setBackInterceptor(enabled: Boolean) {
        if (destroyed) return
        if (backInterceptor == enabled) return
        backInterceptor = enabled
        handler.post {
            if (!destroyed && backInterceptor == enabled) {
                onBackInterceptorChange(enabled)
            }
        }
    }

    @JavascriptInterface
    fun updateHeight(value: String?) {
        if (destroyed) return
        val height = value?.toFloatOrNull() ?: return
        if (height <= 0f) return
        val dp = height.toInt().coerceIn(0, 20000)
        handler.post {
            if (!destroyed && dp > 0) onHeight(dp.coerceIn(80, 4000))
        }
    }

    @JavascriptInterface
    fun openBook(json: String?) {
        if (destroyed || json.isNullOrBlank() || json.length > 4096) return
        val book = runCatching {
            val obj = JsonParser.parseString(json).asJsonObject
            fun str(name: String, max: Int): String =
                obj.get(name)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty().take(max)
            val name = str("name", 200)
            val bookUrl = str("bookUrl", 2048)
            if (name.isBlank() && bookUrl.isBlank()) {
                null
            } else {
                SearchBook(
                    bookUrl = bookUrl,
                    origin = str("origin", 2048),
                    name = name,
                    author = str("author", 100),
                    coverUrl = HomepageWidgetResourceRegistry.restore(
                        str("coverUrl", 2048).ifBlank { null },
                    ),
                )
            }
        }.getOrNull() ?: return
        handler.post { if (!destroyed) onBook(book) }
    }

    @JavascriptInterface
    fun openSource(type: String?, key: String?) {
        if (destroyed || type !in setOf("book", "rss", "py")) return
        if (key.isNullOrBlank() || key.length > 2048) return
        val safeType = type!!
        handler.post { if (!destroyed) onSource(safeType, key) }
    }

    @JavascriptInterface
    fun openShelf() {
        if (destroyed) return
        handler.post { if (!destroyed) onShelf() }
    }

    @JavascriptInterface
    fun openHistory() {
        if (destroyed) return
        handler.post { if (!destroyed) onHistory() }
    }

    @JavascriptInterface
    fun refresh() {
        if (destroyed) return
        val now = SystemClock.uptimeMillis()
        synchronized(this) {
            if (now - lastRefreshAt < 1500L) return
            lastRefreshAt = now
        }
        handler.post { if (!destroyed) onRefresh() }
    }

    @JavascriptInterface
    fun toast(message: String?) {
        if (destroyed || message.isNullOrBlank()) return
        val text = message.take(200)
        handler.post { if (!destroyed) onToast(text) }
    }

    @JavascriptInterface
    fun openLink(url: String?) {
        if (destroyed || url.isNullOrBlank() || url.length > 2048) return
        val uri = runCatching { Uri.parse(url.trim()) }.getOrNull() ?: return
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return
        handler.post { if (!destroyed) onLink(uri.toString()) }
    }

    @JavascriptInterface
    fun log(level: String?, message: String?) {
        if (destroyed) return
        val safeLevel = level?.takeIf { it in setOf("debug", "info", "warn", "error") } ?: "info"
        val text = message.orEmpty().take(500)
        handler.post { if (!destroyed) onLog(safeLevel, text) }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CustomWidgetView(
    widgetId: String,
    files: HomepageWidgetFiles,
    revision: Int,
    contextJson: String,
    hotCodeJson: String? = null,
    fallbackOnError: Boolean = false,
    onOpenBook: (SearchBook) -> Unit,
    onOpenSource: (String, String) -> Unit,
    onOpenShelf: () -> Unit,
    onOpenHistory: () -> Unit,
    onRefresh: () -> Unit,
    onToast: (String) -> Unit,
    onError: (String) -> Unit,
    onRenderFailed: () -> Unit = {},
    onBackInterceptorChange: (Boolean) -> Unit = {},
    onRegisterBackConsumer: (() -> Boolean) -> Unit = {},
    onUnregisterBackConsumer: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val currentOpenBook by rememberUpdatedState(onOpenBook)
    val currentOpenSource by rememberUpdatedState(onOpenSource)
    val currentOpenShelf by rememberUpdatedState(onOpenShelf)
    val currentOpenHistory by rememberUpdatedState(onOpenHistory)
    val currentRefresh by rememberUpdatedState(onRefresh)
    val currentToast by rememberUpdatedState(onToast)
    val currentOnError by rememberUpdatedState(onError)
    val currentRenderFailed by rememberUpdatedState(onRenderFailed)
    val currentOnBackInterceptorChange by rememberUpdatedState(onBackInterceptorChange)
    val currentOnRegisterBackConsumer by rememberUpdatedState(onRegisterBackConsumer)
    val currentOnUnregisterBackConsumer by rememberUpdatedState(onUnregisterBackConsumer)

    var heightDp by remember(widgetId, revision) { mutableStateOf(0) }
    var pageReady by remember(widgetId, revision) { mutableStateOf(false) }

    val handler = remember { Handler(Looper.getMainLooper()) }
    val bridge = remember(widgetId, revision) {
        HomepageWidgetBridge(
            handler = handler,
            onHeight = { heightDp = it },
            onBook = { currentOpenBook(it) },
            onSource = { type, key -> currentOpenSource(type, key) },
            onShelf = { currentOpenShelf() },
            onHistory = { currentOpenHistory() },
            onRefresh = { currentRefresh() },
            onToast = { currentToast(it) },
            onLink = { url ->
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                }.onFailure { currentToast("无法打开链接") }
            },
            onLog = { level, message ->
                Log.println(
                    when (level) {
                        "error" -> Log.ERROR
                        "warn" -> Log.WARN
                        "debug" -> Log.DEBUG
                        else -> Log.INFO
                    },
                    TAG,
                    "[$widgetId] $message",
                )
                if (level == "error" && message.isNotBlank()) {
                    currentOnError(message)
                    if (fallbackOnError) currentRenderFailed()
                }
            },
            onBackInterceptorChange = { enabled ->
                currentOnBackInterceptorChange(enabled)
            },
        )
    }

    val html = remember(widgetId, revision) {
        HomepageWidgetHtmlBuilder.build(context, files, contextJson)
    }

    val webView = remember(widgetId, revision) {
        WebView(context).apply {
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            settings.javaScriptEnabled = true
            settings.cacheMode = android.webkit.WebSettings.LOAD_NO_CACHE
            settings.domStorageEnabled = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            @Suppress("DEPRECATION")
            settings.allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            settings.allowUniversalAccessFromFileURLs = false
            settings.setSupportMultipleWindows(false)
            settings.setGeolocationEnabled(false)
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
                ) = HomepageWidgetResourceRegistry.intercept(context, request?.url)

                override fun onPageFinished(view: WebView?, url: String?) {
                    pageReady = true
                    view?.evaluateJavascript(
                        "window.__HP_scheduleMeasure && window.__HP_scheduleMeasure();",
                        null,
                    )
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: RenderProcessGoneDetail?,
                ): Boolean {
                    currentOnBackInterceptorChange(false)
                    currentOnUnregisterBackConsumer()
                    currentOnError("渲染进程已退出")
                    currentRenderFailed()
                    return true
                }
            }
        }
    }

    LaunchedEffect(widgetId, revision) {
        webView.loadDataWithBaseURL(
            HomepageWidgetHtmlBuilder.BASE_URL,
            html,
            "text/html",
            "UTF-8",
            null,
        )
    }

    LaunchedEffect(contextJson, pageReady) {
        if (pageReady) {
            val escaped = HomepageWidgetHtmlBuilder.escapeScriptJson(contextJson)
            webView.evaluateJavascript("window.__HP_update($escaped);", null)
        }
    }

    LaunchedEffect(hotCodeJson, pageReady) {
        if (pageReady && !hotCodeJson.isNullOrBlank()) {
            val escaped = HomepageWidgetHtmlBuilder.escapeScriptJson(hotCodeJson)
            webView.evaluateJavascript("window.__HP_reload($escaped);", null)
        }
    }

    val consumeWidgetBack: () -> Boolean = remember(widgetId, revision) {
        {
            val consumed = bridge.consumeBack()
            if (consumed) {
                handler.post {
                    if (!bridge.isDestroyed()) {
                        runCatching {
                            webView.evaluateJavascript(
                                "window.__HP_dispatchBack && window.__HP_dispatchBack();",
                                null,
                            )
                        }.onFailure { currentOnError(it.message ?: "返回键回调失败") }
                    }
                }
            }
            consumed
        }
    }

    DisposableEffect(widgetId, revision, consumeWidgetBack) {
        currentOnRegisterBackConsumer(consumeWidgetBack)
        onDispose {
            currentOnUnregisterBackConsumer()
            currentOnBackInterceptorChange(false)
            bridge.destroy()
            pageReady = false
            runCatching {
                webView.stopLoading()
                webView.removeJavascriptInterface("Android")
                webView.destroy()
            }
        }
    }

    Box(
        modifier
            .fillMaxWidth()
            .height((if (heightDp == 0) 120 else heightDp).coerceIn(80, 4000).dp),
    ) {
        AndroidView(
            factory = { webView },
            modifier = Modifier.fillMaxSize(),
        )
    }
}
