package io.legado.app.ui.main.discovery

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.legado.app.data.appDb
import io.legado.app.data.entities.RssArticle
import io.legado.app.data.entities.RssSource
import io.legado.app.help.source.sortUrls
import io.legado.app.help.config.AppConfig
import io.legado.app.help.http.CookieStore
import io.legado.app.help.webView.WebJsExtensions.Companion.JS_URL
import io.legado.app.help.webView.WebJsExtensions.Companion.ensureStartHtmlModalCompat
import io.legado.app.help.webView.WebJsExtensions.Companion.nameUrl
import io.legado.app.model.rss.Rss
import io.legado.app.model.analyzeRule.AnalyzeUrl
import io.legado.app.utils.stackTraceStr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext
import com.script.rhino.runScriptWithContext

class DiscoverRssViewModel : ViewModel() {
    var categories by mutableStateOf<List<Pair<String, String>>>(emptyList())
        private set
    var selectedCategory by mutableStateOf<Pair<String, String>?>(null)
        private set
    var articles by mutableStateOf<List<RssArticle>>(emptyList())
        private set
    var isLoading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var startHtml by mutableStateOf<String?>(null)
        private set
    /** 单URL订阅源解析出的目标网页地址（非空时由发现页内嵌 WebView 直接加载） */
    var singleUrlPageUrl by mutableStateOf<String?>(null)
        private set
    var startHtmlSource by mutableStateOf<RssSource?>(null)
        private set
    var startHtmlUserAgent by mutableStateOf<String?>(null)
        private set
    var startHtmlCookie by mutableStateOf<String?>(null)
        private set
    /** 源请求头（含 UA / Referer / 动态 JS 头），供内嵌 WebView 加载目标页时使用 */
    var startHtmlHeaders by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    /** 内嵌 WebView 重载版本：每次选中/刷新 startHtml 或 singleUrl 源时递增，避免用大段 HTML 作 key */
    var startHtmlRevision by mutableIntStateOf(0)
        private set
    var page by mutableStateOf(1)
        private set
    var nextPageUrl by mutableStateOf<String?>(null)
        private set
    var isLoadingMore by mutableStateOf(false)
        private set

    private var source: RssSource? = null
    private var sourceUrl = ""
    private var requestVersion = 0
    private var sourceJob: Job? = null
    private var articlesJob: Job? = null
    private var articlesFlowJob: Job? = null
    private var nextPageJob: Job? = null
    private var order = System.currentTimeMillis()

    fun selectStartHtml(url: String, force: Boolean = false) {
        if (!force && sourceUrl == url && startHtml != null) return
        sourceJob?.cancel()
        articlesJob?.cancel()
        articlesFlowJob?.cancel()
        nextPageJob?.cancel()
        sourceUrl = url
        startHtmlRevision++
        source = null
        startHtmlSource = null
        startHtml = null
        singleUrlPageUrl = null
        startHtmlUserAgent = null
        startHtmlCookie = null
        startHtmlHeaders = emptyMap()
        categories = emptyList()
        selectedCategory = null
        articles = emptyList()
        page = 1
        nextPageUrl = null
        isLoadingMore = false
        error = null
        isLoading = true
        val version = ++requestVersion
        sourceJob = viewModelScope.launch {
            try {
                val loaded = withContext(IO) { appDb.rssSourceDao.getByKey(url) }
                    ?: throw IllegalStateException("订阅源不存在")
                val (processed, headers, cookie) = withContext(IO) {
                    val headerMap = runScriptWithContext { loaded.getHeaderMap() }
                    Triple(
                        loaded.processStartHtml(),
                        headerMap,
                        CookieStore.getCookie(url),
                    )
                }
                if (version != requestVersion) return@launch
                source = loaded
                startHtmlSource = loaded
                startHtml = processed
                startHtmlHeaders = headers
                startHtmlUserAgent = headers["User-Agent"] ?: AppConfig.userAgent
                startHtmlCookie = cookie
                isLoading = false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (version == requestVersion) {
                    error = e.message ?: "订阅源首页加载失败"
                    isLoading = false
                }
            }
        }
    }

    fun selectSource(url: String, force: Boolean = false) {
        if (sourceUrl == url && source != null && !force) return
        sourceJob?.cancel()
        articlesJob?.cancel()
        articlesFlowJob?.cancel()
        nextPageJob?.cancel()
        sourceUrl = url
        startHtmlRevision++
        source = null
        startHtmlSource = null
        startHtml = null
        singleUrlPageUrl = null
        startHtmlUserAgent = null
        startHtmlCookie = null
        startHtmlHeaders = emptyMap()
        categories = emptyList()
        selectedCategory = null
        articles = emptyList()
        page = 1
        nextPageUrl = null
        isLoadingMore = false
        error = null
        isLoading = true
        val version = ++requestVersion
        sourceJob = viewModelScope.launch {
            try {
                val loaded = withContext(IO) { appDb.rssSourceDao.getByKey(url) }
                    ?: throw IllegalStateException("订阅源不存在")
                if (loaded.singleUrl) {
                    val (targetUrl, headers, cookie) = withContext(IO) {
                        Triple(
                            resolveSingleTargetUrl(loaded),
                            runScriptWithContext { loaded.getHeaderMap() },
                            CookieStore.getCookie(loaded.sourceUrl),
                        )
                    }
                    if (version != requestVersion) return@launch
                    source = loaded
                    startHtmlSource = loaded
                    singleUrlPageUrl = targetUrl
                    startHtmlHeaders = headers
                    startHtmlUserAgent = headers["User-Agent"] ?: AppConfig.userAgent
                    startHtmlCookie = cookie
                    isLoading = false
                    return@launch
                }
                val sorts = withContext(IO) { loaded.sortUrls() }
                if (version != requestVersion) return@launch
                source = loaded
                categories = sorts
                isLoading = false
                selectCategory(sorts.firstOrNull(), force = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (version == requestVersion) {
                    error = e.message ?: "订阅源加载失败"
                    isLoading = false
                }
            }
        }
    }

    fun selectCategory(category: Pair<String, String>?, force: Boolean = false) {
        val currentSource = source ?: return
        if (!force && selectedCategory == category && (articles.isNotEmpty() || isLoading)) return
        selectedCategory = category
        articles = emptyList()
        page = 1
        nextPageUrl = null
        isLoadingMore = false
        order = System.currentTimeMillis()
        error = null
        isLoading = true
        val version = ++requestVersion
        articlesJob?.cancel()
        articlesFlowJob?.cancel()
        nextPageJob?.cancel()
        val sortName = category?.first.orEmpty()
        val sortUrl = category?.second ?: currentSource.sourceUrl
        articlesFlowJob = viewModelScope.launch {
            appDb.rssArticleDao.flowListByOriginSort(currentSource.sourceUrl, sortName)
                .collect { if (version == requestVersion) articles = it }
        }
        articlesJob = viewModelScope.launch {
            try {
                val (loadedArticles, followingUrl) = withContext(IO) {
                    Rss.getArticlesAwait(sortName, sortUrl, currentSource, 1)
                }
                if (version != requestVersion) return@launch
                nextPageUrl = followingUrl
                loadedArticles.forEach { it.order = order-- }
                withContext(IO) {
                    appDb.rssArticleDao.insert(*loadedArticles.toTypedArray())
                    // 按最新一轮 order 修剪历史缓存页，
                    // 否则翻页回来的文章命中已存在去重，表现为无法翻页
                    if (!currentSource.ruleNextPage.isNullOrEmpty()) {
                        appDb.rssArticleDao.clearOld(currentSource.sourceUrl, sortName, order)
                    }
                }
                if (version != requestVersion) return@launch
                isLoading = false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (version == requestVersion) {
                    error = e.stackTraceStr
                    isLoading = false
                }
            }
        }
    }


    fun skipToPage(target: Int) {
        if (target < 1) return
        if (target == 1) {
            selectCategory(selectedCategory, force = true)
            return
        }
        val currentSource = source ?: return
        val sortName = selectedCategory?.first.orEmpty()
        val sortUrl = selectedCategory?.second ?: currentSource.sourceUrl
        articles = emptyList()
        page = 1
        nextPageUrl = null
        isLoadingMore = false
        order = System.currentTimeMillis()
        error = null
        isLoading = true
        val version = ++requestVersion
        articlesJob?.cancel()
        articlesFlowJob?.cancel()
        nextPageJob?.cancel()
        articlesFlowJob = viewModelScope.launch {
            appDb.rssArticleDao.flowListByOriginSort(currentSource.sourceUrl, sortName)
                .collect { if (version == requestVersion) articles = it }
        }
        articlesJob = viewModelScope.launch {
            try {
                val all = ArrayList<RssArticle>()
                var currentUrl: String? = sortUrl
                var following: String? = null
                var currentPageNo = 1
                var lastLoaded = 0
                while (currentUrl != null && currentPageNo <= target) {
                    val (loadedArticles, followingUrl) = withContext(IO) {
                        Rss.getArticlesAwait(sortName, currentUrl!!, currentSource, currentPageNo)
                    }
                    if (version != requestVersion) return@launch
                    if (loadedArticles.isEmpty()) break
                    all.addAll(loadedArticles)
                    following = followingUrl
                    lastLoaded = currentPageNo
                    if (currentPageNo >= target) break
                    currentUrl = followingUrl
                    currentPageNo++
                }
                if (version != requestVersion) return@launch
                all.forEach { it.order = order-- }
                withContext(IO) {
                    appDb.rssArticleDao.insert(*all.toTypedArray())
                    if (!currentSource.ruleNextPage.isNullOrEmpty()) {
                        appDb.rssArticleDao.clearOld(currentSource.sourceUrl, sortName, order)
                    }
                }
                if (version != requestVersion) return@launch
                page = lastLoaded.coerceAtLeast(1)
                nextPageUrl = if (lastLoaded >= target) following else null
                isLoading = false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (version == requestVersion) {
                    error = e.stackTraceStr
                    isLoading = false
                }
            }
        }
    }

    fun retry() {
        if (source == null || singleUrlPageUrl != null) selectSource(sourceUrl, force = true)
        else selectCategory(selectedCategory, force = true)
    }

    fun loadNextPage() {
        val currentSource = source ?: return
        val pageUrl = nextPageUrl ?: return
        if (isLoading || isLoadingMore) return
        val version = requestVersion
        val nextPage = page + 1
        val sortName = selectedCategory?.first.orEmpty()
        isLoadingMore = true
        error = null
        nextPageJob?.cancel()
        nextPageJob = viewModelScope.launch {
            try {
                val (loaded, followingUrl) = withContext(IO) {
                    Rss.getArticlesAwait(sortName, pageUrl, currentSource, nextPage)
                }
                if (version != requestVersion) return@launch
                val existing = articles.asSequence().map { "${it.origin}:${it.sort}:${it.link}" }.toHashSet()
                val additions = loaded.filter { existing.add("${it.origin}:${it.sort}:${it.link}") }
                additions.forEach { it.order = order-- }
                withContext(IO) { appDb.rssArticleDao.append(*additions.toTypedArray()) }
                if (version != requestVersion) return@launch
                articles = (articles + additions).distinctBy { "${it.origin}:${it.sort}:${it.link}" }
                nextPageUrl = if (additions.isEmpty()) null else followingUrl
                if (additions.isNotEmpty()) page = nextPage
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (version == requestVersion) error = e.stackTraceStr
            } finally {
                if (version == requestVersion) isLoadingMore = false
            }
        }
    }

}

/** 解析单URL订阅源的真实目标地址：优先 sortUrl，为空取 sourceUrl，执行内嵌 JS 并处理 :: 分隔 */
private suspend fun resolveSingleTargetUrl(source: RssSource): String = withContext(IO) {
    val raw = source.sortUrl?.takeIf { it.isNotBlank() } ?: source.sourceUrl
    var resolved = runCatching { AnalyzeUrl(raw, source = source).url.trim() }
        .getOrDefault(raw.trim())
    if (resolved.contains("::")) {
        resolved = resolved.split("::")[1].trim()
    }
    require(resolved.startsWith("http", ignoreCase = true)) {
        "单URL地址解析结果无效: $resolved"
    }
    resolved
}

private suspend fun RssSource.processStartHtml(): String {
    val rawHtml = startHtml.orEmpty().let { value ->
        when {
            value.startsWith("@js:", ignoreCase = true) -> runScriptWithContext { evalJS(value.substring(4)).toString() }
            value.startsWith("<js>", ignoreCase = true) -> runScriptWithContext {
                evalJS(value.substring(4, value.lastIndexOf("<"))).toString()
            }
            else -> value
        }
    }
    require(rawHtml.isNotBlank()) { "订阅源首页为空" }

    // 与经典订阅 ReadRssViewModel.loadStartHtml 一致：纯字符串拼接，不经过 Jsoup 重排 DOM，
    // 避免破坏 startHtml 内联脚本、模板字面量、条件注释和大小写敏感属性。
    val htmlWithStartJs = startJs.orEmpty().takeIf { it.isNotBlank() }?.let { script ->
        val bodyEnd = rawHtml.lastIndexOf("</body>", ignoreCase = true)
        if (bodyEnd >= 0) rawHtml.substring(0, bodyEnd) + "<script>$script</script>" + rawHtml.substring(bodyEnd)
        else "$rawHtml<script>$script</script>"
    } ?: rawHtml

    // 与经典订阅 clHtml(injectBridge = true) 一致：通过 JS_URL 外链脚本注入桥，
    // 由 WebViewClient.shouldInterceptRequest 返回 (() => {JS_INJECTION + preloadJs})();
    // basicJs 在 onPageStarted 中全局注入，保证每个新页面都能拿到完整桥能力。
    val htmlWithBridge = if (htmlWithStartJs.contains(nameUrl)) {
        htmlWithStartJs
    } else {
        val headStart = htmlWithStartJs.indexOf("<head", ignoreCase = true)
        if (headStart >= 0) {
            val headEnd = htmlWithStartJs.indexOf('>', startIndex = headStart)
            if (headEnd >= 0) {
                htmlWithStartJs.substring(0, headEnd + 1) + JS_URL + htmlWithStartJs.substring(headEnd + 1)
            } else {
                JS_URL + htmlWithStartJs
            }
        } else {
            "<head>$JS_URL</head>" + htmlWithStartJs
        }
    }

    val style = startStyle?.takeIf { it.isNotBlank() } ?: this.style
    val finalStyle = if (style.isNullOrBlank()) {
        "img{max-width:100% !important; width:auto; height:auto;}video{object-fit:fill; max-width:100% !important; width:auto; height:auto;}body{word-wrap:break-word; height:auto;max-width: 100%; width:auto;}"
    } else style
    val result = if (htmlWithBridge.contains("</style>", ignoreCase = true)) {
        val styleEnd = htmlWithBridge.indexOf("</style>", ignoreCase = true)
        val insertAt = styleEnd + "</style>".length
        htmlWithBridge.substring(0, insertAt) + "<style>$finalStyle</style>" + htmlWithBridge.substring(insertAt)
    } else {
        val headEnd = htmlWithBridge.indexOf("</head>", ignoreCase = true)
        if (headEnd >= 0) {
            htmlWithBridge.substring(0, headEnd) + "<style>$finalStyle</style>" + htmlWithBridge.substring(headEnd)
        } else {
            "<style>$finalStyle</style>" + htmlWithBridge
        }
    }
    return ensureStartHtmlModalCompat(result)
}
