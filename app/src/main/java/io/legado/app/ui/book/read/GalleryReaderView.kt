package io.legado.app.ui.book.read

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.util.Size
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
import androidx.webkit.WebViewAssetLoader
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.model.ImageProvider
import io.legado.app.model.localBook.GalleryTemplate
import io.legado.app.model.localBook.LocalMediaDirectory
import io.legado.app.ui.book.read.page.entities.PageDirection
import io.legado.app.utils.GSON
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream

data class GalleryTheme(
    val background: String,
    val text: String,
    val accent: String,
    val night: Boolean,
)

data class GalleryDemoImage(
    val src: String,
    val width: Int,
    val height: Int,
    val name: String = "",
)

private class GalleryBridge(
    private val handler: Handler,
    private val imageChanged: (Int) -> Unit,
    private val onNext: () -> Unit,
    private val onPrev: () -> Unit,
    private val onToggleMenu: () -> Unit,
    private val onToast: (String) -> Unit,
    private val onOpenLink: (String) -> Unit,
    private val onError: (String) -> Unit,
) {
    @Volatile
    private var destroyed = false

    fun destroy() { destroyed = true }

    private fun post(action: () -> Unit) {
        if (destroyed) return
        handler.post { if (!destroyed) action() }
    }

    @JavascriptInterface
    fun onImageChanged(index: Int) = post { imageChanged(index) }

    @JavascriptInterface
    fun next() = post(onNext)

    @JavascriptInterface
    fun prev() = post(onPrev)

    @JavascriptInterface
    fun toggleMenu() = post(onToggleMenu)

    @JavascriptInterface
    fun toast(message: String?) {
        if (destroyed || message.isNullOrBlank()) return
        post { onToast(message.take(300)) }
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
        if (destroyed || message.isNullOrBlank()) return
        if (level?.lowercase() != "error") return
        post { onError(message.take(1000)) }
    }
}

/**
 * 独立图集阅读器视图：与文本书正文样式 CustomContentView 完全并列，互不污染。
 * 图片全部通过原生 ImageProvider.cacheImage 落盘，再以虚拟域名 https://<DEFAULT_DOMAIN>/gallery/img/<n>
 * 由 shouldInterceptRequest 返回本地文件流；WebView 永不直接访问 content:// SAF URI。
 * 手势与点击由模板 JS 自由实现并调用 __GALLERY，原生只负责物理键兜底、上下章、菜单与返回键层级。
 */
@SuppressLint("SetJavaScriptEnabled")
class GalleryReaderView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : FrameLayout(context, attrs, defStyleAttr) {

    var callback: CustomContentView.Callback? = null

    private data class ResolvedImage(
        val src: String,
        val file: File?,
        val width: Int,
        val height: Int,
        val name: String,
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val gson = Gson()
    private var renderJob: Job? = null
    private var renderGeneration = 0
    private var pageKeyBusy = false
    private var pageReady = false
    private var webViewDead = false
    private var destroyed = false
    private var currentCode: String? = null
    private var pendingContextJson: String? = null
    private var lastAppliedContextJson: String? = null
    private var viewerIndex = -1
    private var images: List<ResolvedImage> = emptyList()

    private val bridge = GalleryBridge(
        handler = mainHandler,
        imageChanged = { index -> viewerIndex = index },
        onNext = { callback?.onNextChapter() },
        onPrev = { callback?.onPrevChapter() },
        onToggleMenu = { callback?.onToggleMenu() },
        onToast = { callback?.onToast(it) },
        onOpenLink = { callback?.onOpenLink(it) },
        onError = { callback?.onError(it) },
    )

    private var webViewRef: WebView? = null

    private fun createWebView(): WebView = WebView(context).apply {
        setBackgroundColor(Color.TRANSPARENT)
        settings.javaScriptEnabled = true
        settings.cacheMode = WebSettings.LOAD_NO_CACHE
        settings.domStorageEnabled = false
        settings.allowFileAccess = false
        settings.allowContentAccess = false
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
                view: WebView?, isDialog: Boolean, isUserGesture: Boolean,
                resultMsg: android.os.Message?,
            ): Boolean = false
        }
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?, request: WebResourceRequest?,
            ): Boolean = true

            @Deprecated("Deprecated in Java")
            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean = true

            override fun shouldInterceptRequest(
                view: WebView?, request: WebResourceRequest?,
            ): WebResourceResponse? = interceptImage(request?.url)

            override fun onPageFinished(view: WebView?, url: String?) {
                pageReady = true
                val pending = pendingContextJson
                if (pending != null && pending != lastAppliedContextJson) {
                    lastAppliedContextJson = pending
                    evaluateUpdate(pending)
                }
            }

            override fun onRenderProcessGone(
                view: WebView?, detail: RenderProcessGoneDetail?,
            ): Boolean {
                webViewDead = true
                hide()
                callback?.onError("图集渲染进程已退出")
                return true
            }
        }
    }

    private val webView: WebView
        get() = webViewRef ?: createWebView().also {
            webViewRef = it
            addView(it, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        }

    init {
        visibility = GONE
    }

    fun isShowing(): Boolean = !destroyed && !webViewDead && visibility == VISIBLE

    /** 正式阅读：从原生 SAF 目录/章节图片源预取缓存，再渲染模板 */
    fun render(
        book: Book,
        chapter: BookChapter?,
        fallbackImages: List<String>,
        chapterIndex: Int,
        chapterTotal: Int,
        template: String,
        theme: GalleryTheme,
    ) {
        if (destroyed) return
        val code = template.ifBlank { GalleryTemplate.presetCode(context, GalleryTemplate.DEFAULT_PRESET_ID) }
        val gen = ++renderGeneration
        renderJob?.cancel()
        if (visibility != VISIBLE) visibility = VISIBLE
        viewerIndex = -1
        renderJob = scope.launch {
            val uris = withContext(Dispatchers.IO) {
                chapter?.let { c ->
                    runCatching { LocalMediaDirectory.contentSrc(book, c) }.getOrNull()
                }.orEmpty().ifEmpty { fallbackImages }
            }
            val resolved = withContext(Dispatchers.IO) {
                uris.mapIndexedNotNull { index, src ->
                    runCatching {
                        val file = ImageProvider.cacheImage(book, src, null)
                        val size: Size? = runCatching {
                            ImageProvider.getImageSize(book, src, null)
                        }.getOrNull()
                        ResolvedImage(
                            src = "https://${WebViewAssetLoader.DEFAULT_DOMAIN}/gallery/img/$gen/$index",
                            file = file,
                            width = size?.width ?: 0,
                            height = size?.height ?: 0,
                            name = src.substringAfterLast('/').substringBefore('?'),
                        )
                    }.getOrNull()
                }
            }
            if (destroyed || gen != renderGeneration) return@launch
            images = resolved
            show(
                code = code,
                book = book.name,
                author = book.author,
                chapter = chapter?.title ?: book.durChapterTitle.orEmpty(),
                chapterIndex = chapterIndex,
                chapterTotal = chapterTotal,
                theme = theme,
                imageBase = "https://${WebViewAssetLoader.DEFAULT_DOMAIN}/gallery/img/$gen/",
            )
        }
    }

    /** 编辑器预览：直接接收演示图 data URI，不依赖 SAF 与书籍对象 */
    fun renderDemo(
        template: String,
        demoImages: List<GalleryDemoImage>,
        theme: GalleryTheme,
    ) {
        if (destroyed) return
        renderGeneration++
        renderJob?.cancel()
        if (visibility != VISIBLE) visibility = VISIBLE
        viewerIndex = -1
        images = demoImages.map {
            ResolvedImage(it.src, null, it.width, it.height, it.name)
        }
        show(
            code = template.ifBlank { GalleryTemplate.presetCode(context, GalleryTemplate.DEFAULT_PRESET_ID) },
            book = "图集模板预览",
            author = "示例",
            chapter = "第 01 话 · 星海夜航",
            chapterIndex = 1,
            chapterTotal = 3,
            theme = theme,
            imageBase = "",
        )
    }

    private fun show(
        code: String,
        book: String,
        author: String,
        chapter: String,
        chapterIndex: Int,
        chapterTotal: Int,
        theme: GalleryTheme,
        imageBase: String,
    ) {
        val json = JsonObject().apply {
            addProperty("book", book)
            addProperty("author", author)
            addProperty("chapter", chapter)
            addProperty("title", chapter)
            addProperty("index", chapterIndex + 1)
            addProperty("total", chapterTotal)
            addProperty("imageBook", true)
            addProperty("imageBase", imageBase)
            add("images", JsonArray().apply {
                images.forEachIndexed { index, im ->
                    add(JsonObject().apply {
                        addProperty("index", index)
                        addProperty("src", im.src)
                        addProperty("name", im.name)
                        addProperty("width", im.width)
                        addProperty("height", im.height)
                    })
                }
            })
            add("theme", JsonObject().apply {
                addProperty("background", theme.background)
                addProperty("text", theme.text)
                addProperty("accent", theme.accent)
                addProperty("night", theme.night)
            })
        }
        val contextJson = GSON.toJson(json)
        pendingContextJson = contextJson
        if (currentCode != code || !pageReady || webViewDead) {
            loadPage(code, contextJson)
        } else if (contextJson != lastAppliedContextJson) {
            lastAppliedContextJson = contextJson
            evaluateUpdate(contextJson)
        }
    }

    /** 物理键/鼠标滚轮兜底：一次异步判定 + 串行化 + 代次校验，杜绝重复切章 */
    fun onPageKey(direction: PageDirection) {
        if (!isShowing() || pageKeyBusy) return
        pageKeyBusy = true
        val gen = renderGeneration
        val dir = if (direction == PageDirection.NEXT) "next" else "prev"
        webView.evaluateJavascript(
            "(function(){try{return typeof window.__GALLERY_PAGE_KEY__==='function'" +
                "&&window.__GALLERY_PAGE_KEY__('$dir')===true;}catch(e){return false;}})()"
        ) { result ->
            pageKeyBusy = false
            if (!isShowing() || gen != renderGeneration) return@evaluateJavascript
            if (result != "true") {
                if (direction == PageDirection.NEXT) callback?.onNextChapter()
                else callback?.onPrevChapter()
            }
        }
    }

    /** 返回键：仅当模板处于「看图浮层」态（viewerIndex >= 0）时消费一次 */
    fun consumeBack(): Boolean {
        if (!isShowing() || viewerIndex < 0) return false
        viewerIndex = -1
        webView.evaluateJavascript(
            "(function(){try{if(typeof window.__GALLERY_ON_BACK__==='function')" +
                "window.__GALLERY_ON_BACK__();}catch(e){}})()",
            null,
        )
        return true
    }

    fun hide() {
        if (destroyed) return
        visibility = GONE
        renderJob?.cancel()
        renderGeneration++
        viewerIndex = -1
        images = emptyList()
        currentCode = null
        pageReady = false
        pendingContextJson = null
        lastAppliedContextJson = null
        webViewRef?.let { runCatching { it.stopLoading() } }
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        scope.cancel()
        bridge.destroy()
        callback = null
        webViewRef?.let { view ->
            webViewRef = null
            runCatching {
                view.stopLoading()
                view.removeJavascriptInterface("Android")
                view.destroy()
            }
        }
    }

    private fun interceptImage(uri: android.net.Uri?): WebResourceResponse? {
        if (uri == null || uri.host != WebViewAssetLoader.DEFAULT_DOMAIN) return null
        val segments = uri.pathSegments ?: return null
        if (segments.size < 3 || segments[0] != "gallery" || segments[1] != "img") return null
        val index = segments.last().toIntOrNull() ?: return notFound()
        if (segments.size == 4 && segments[2].toIntOrNull() == null) return notFound()
        val file = images.getOrNull(index)?.file ?: return notFound()
        val ext = file.extension.lowercase()
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "image/jpeg"
        return runCatching {
            WebResourceResponse(mime, null, FileInputStream(file)).apply {
                setStatusCodeAndReasonPhrase(200, "OK")
                setResponseHeaders(mapOf("Cache-Control" to "no-store"))
            }
        }.getOrElse { notFound() }
    }

    private fun notFound(): WebResourceResponse =
        WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
            .apply { setStatusCodeAndReasonPhrase(404, "Not Found") }

    private fun loadPage(code: String, contextJson: String) {
        val runtime = runCatching {
            context.applicationContext.assets.open(GalleryTemplate.RUNTIME_ASSET)
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull()
        if (runtime == null) {
            hide()
            callback?.onError("缺少图集运行时资源")
            return
        }
        val boot = JsonObject().apply {
            addProperty("code", code)
            val parsed = runCatching { JsonParser.parseString(contextJson) }.getOrNull()
            add("context", if (parsed != null && parsed.isJsonObject) parsed else JsonObject())
        }
        currentCode = code
        pageReady = false
        val bootScript = "window.__RD_BOOT__ = ${escapeForInlineScript(gson.toJson(boot))};"
        webView.loadDataWithBaseURL(
            "https://${WebViewAssetLoader.DEFAULT_DOMAIN}/",
            runtime.replace("__RD_BOOT_SCRIPT__", bootScript),
            "text/html", "UTF-8", null,
        )
    }

    private fun evaluateUpdate(contextJson: String) {
        webView.evaluateJavascript(
            "window.__GALLERY_update(${escapeForScript(contextJson)});", null,
        )
    }

    private fun escapeForInlineScript(json: String): String = json
        .replace("</", "<\\/")
        .replace("\u2028", "\\u2028")
        .replace("\u2029", "\\u2029")

    private fun escapeForScript(json: String): String = json
        .replace("\u2028", "\\u2028")
        .replace("\u2029", "\\u2029")
}
