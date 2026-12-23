package io.legado.app.ui.main.homepage

import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.legado.app.constant.PreferKey
import io.legado.app.data.video.VideoSource
import io.legado.app.data.video.VideoSourceRegistry
import io.legado.app.help.config.AppConfig
import io.legado.app.help.python.PyLoader
import io.legado.app.ui.video.VideoPlayerActivity
import io.legado.app.utils.getPrefString
import io.legado.app.utils.putPrefString
import io.legado.app.utils.startActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import splitties.init.appCtx

/**
 * 影视首页 ViewModel。
 *
 * 职责：
 * - 统一管理首页源（py 插件源）
 * - 顶栏搜索（py 源）
 * - 搜索历史 / 收藏（SharedPreferences JSON 持久化）
 * - 导入 py 源（SAF 回调后在此执行文件 IO）
 * - 分类浏览滚动翻页
 */
class PyHomepageViewModel : ViewModel() {

    /** 收藏条目 */
    data class PyFavorite(
        val pluginId: String,
        val id: String,
        val title: String,
        val url: String,
        val time: Long,
    )

    /** 首页分类 */
    data class Category(
        val id: String,
        val name: String,
        val filters: List<io.legado.app.data.video.VideoFilter> = emptyList(),
    )

    /** 视频条目 */
    data class VideoItem(
        val id: String,
        val title: String,
        val pic: String,
        val remarks: String,
    )

    /** 首页数据 */
    data class HomeData(
        val categories: List<Category>,
        val videos: List<VideoItem>,
    )

    /** 分类浏览数据 */
    data class CategoryData(
        val page: Int,
        val pagecount: Int,
        val videos: List<VideoItem>,
    )

    /** 首页源（py 插件） */
    data class HomeSource(
        val id: String,
        val name: String,
        val type: String,     // "py"
        val loaded: Boolean,  // py 源加载状态
    )

    private val _sources = MutableStateFlow<List<HomeSource>>(emptyList())
    val sources = _sources.asStateFlow()

    var selectedSourceId by mutableStateOf("")
        private set

    var searchKeyword by mutableStateOf("")
        private set

    var searchResults by mutableStateOf("")
        private set

    var isSearching by mutableStateOf(false)
        private set

    /** 顶栏搜索模式（点击搜索按钮展开输入行） */
    var searchMode by mutableStateOf(false)
        private set

    var searchHistory by mutableStateOf<List<String>>(emptyList())
        private set

    var favorites by mutableStateOf<List<PyFavorite>>(emptyList())
        private set

    /** 首页数据（分类 + 推荐视频） */
    var homeData by mutableStateOf<HomeData?>(null)
        private set

    /** 当前分类页码（首页推荐时为 0） */
    var currentPage by mutableStateOf(1)
        private set

    /** 分类总页数 */
    var totalPages by mutableStateOf(1)
        private set

    /** 是否正在加载更多（滚动翻页防重复触发） */
    var isLoadingMore by mutableStateOf(false)
        private set

    /** 下拉刷新中 */
    var isRefreshing by mutableStateOf(false)
        private set

    /** 首页/分类加载错误信息（非空时 UI 显示） */
    var homeError by mutableStateOf<String?>(null)
        private set

    /** 分类浏览数据 */
    var categoryData by mutableStateOf<CategoryData?>(null)
        private set

    /** 首页结果缓存（key=pluginId），切换源时清空 */
    private val homeCache = mutableMapOf<String, HomeData>()

    /** 分类结果缓存（key=pluginId|tid|pg），切换源时清空 */
    private val categoryCache = mutableMapOf<String, CategoryData>()

    /** 生成分类缓存键 */
    private fun categoryCacheKey(pluginId: String, tid: String, pg: Int): String =
        "$pluginId|$tid|$pg|${JSONObject(selectedFilters.toSortedMap())}"

    var selectedFilters by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    private var categoryRequestVersion = 0
    private var homeRequestVersion = 0

    /** 当前选中分类 ID（空 = 首页推荐） */
    var selectedCategoryId by mutableStateOf("")
        private set

    // ---- 导入流程状态 ----

    /** 已选择的待导入文件 Uri */
    var importUri by mutableStateOf<Uri?>(null)
        private set

    /** 待导入文件的默认名称（文件名） */
    var importDefaultName by mutableStateOf("")
        private set

    /** 导入命名弹窗 */
    var showImportDialog by mutableStateOf(false)
        private set

    /** 源管理弹窗 */
    var showManageDialog by mutableStateOf(false)
        private set

    /** LogVar 弹幕服务器地址 */
    var danmakuApiUrl by mutableStateOf("")
        private set

    /** 弹幕 API 输入弹窗 */
    var showDanmakuApiDialog by mutableStateOf(false)

    init {
        // 恢复上次选中的首页源（避免每次进入都回到第一个源）
        selectedSourceId = AppConfig.pyHomePluginId
        refreshSources()
        searchHistory = loadHistory()
        favorites = loadFavorites()
        danmakuApiUrl = appCtx.getPrefString(io.legado.app.constant.PreferKey.danmakuServerUrl, "") ?: ""
        // 旧协议迁移：pyDanmakuApiUrl 为 {id} 模板弹幕 API；LogVar 服务器地址无 {id} 占位符时自动迁移
        if (danmakuApiUrl.isBlank()) {
            val legacy = appCtx.getPrefString(io.legado.app.constant.PreferKey.pyDanmakuApiUrl, "")?.trim().orEmpty()
            if (legacy.isNotBlank() && !legacy.contains("{id}")) {
                appCtx.putPrefString(io.legado.app.constant.PreferKey.danmakuServerUrl, legacy)
                danmakuApiUrl = legacy
            }
        }
        // 首启自动安装内置源为异步完成，延迟后再刷一次兜底
        viewModelScope.launch(Dispatchers.IO) {
            delay(8000)
            withContext(Dispatchers.Main) {
                if (_sources.value.isEmpty()) {
                    refreshSources()
                }
            }
        }
    }

    /** 当前选中源类型（"py" | null） */
    fun currentSourceType(): String? {
        return _sources.value.find { it.id == selectedSourceId }?.type
    }

    /** 当前选中源显示名（标题用） */
    fun currentSourceName(): String? {
        return _sources.value.find { it.id == selectedSourceId }?.name
    }

    /** 当前源类型是否支持列表式浏览 */
    fun isListSource(type: String?): Boolean = type == "py"

    /** 获取指定 py 源的加载错误信息 */
    fun loadErrorFor(id: String): String? {
        return if (_sources.value.any { it.id == id && it.type == "py" }) {
            PyLoader.getLoadError(id)
        } else null
    }

    /** 从磁盘重载源列表（导入/删除后调用） */
    fun refreshSources() {
        viewModelScope.launch(Dispatchers.IO) {
            val pyList = PyLoader.listInstalled().filter {
                HomeSourceManagementStore.isEnabled("PY:${it.meta.id}")
            }.map {
                HomeSource(it.meta.id, it.meta.name, "py", it.loaded)
            }
            withContext(Dispatchers.Main) {
                _sources.value = pyList
                if (_sources.value.none { it.id == selectedSourceId }) {
                    selectedSourceId = _sources.value.firstOrNull()?.id ?: ""
                    if (selectedSourceId.isNotEmpty()) {
                        AppConfig.pyHomePluginId = selectedSourceId
                    }
                }
                if (currentSourceType() == "py") {
                    loadHome(selectedSourceId)
                }
            }
            // 后台预加载所有列表源的首页数据
            preloadSources()
        }
    }

    /** 后台预加载所有列表源的首页数据（切换源时直接命中缓存） */
    private fun preloadSources() {
        val sources = _sources.value
        viewModelScope.launch(Dispatchers.IO) {
            sources.filter { isListSource(it.type) }.forEach { source ->
                if (homeCache.containsKey(source.id)) return@forEach
                try {
                    val info = VideoSourceRegistry.getSourceInfo(source.id) ?: return@forEach
                    val src = VideoSourceRegistry.createSource(info) ?: return@forEach
                    val (cats, vids) = src.home()
                    // 只缓存非空结果（避免把"源未加载"缓存为空数据）
                    if (cats.isNotEmpty() || vids.isNotEmpty()) {
                        homeCache[source.id] = HomeData(
                            categories = cats.map { Category(it.id, it.name, it.filters) },
                            videos = vids.map { VideoItem(it.id, it.title, it.pic, it.remarks) },
                        )
                    }
                } catch (e: Exception) {
                    // 忽略预热错误
                }
            }
        }
    }

    /** 下拉刷新当前首页/分类，绕过本地缓存重新请求 */
    fun refreshCurrent() {
        val pluginId = selectedSourceId.ifBlank { _sources.value.firstOrNull()?.id.orEmpty() }
        if (pluginId.isBlank()) return
        isRefreshing = true
        homeCache.remove(pluginId)
        categoryCache.clear()
        if (selectedCategoryId.isNotEmpty()) {
            loadCategory(pluginId, selectedCategoryId, 1)
        } else {
            loadHome(pluginId)
        }
    }

    /** 切换当前源（不清空缓存，切换回来直接命中） */
    fun selectSource(sourceId: String) {
        homeRequestVersion++
        categoryRequestVersion++
        isRefreshing = false
        selectedSourceId = sourceId
        AppConfig.pyHomePluginId = sourceId
        searchResults = ""
        homeData = null
        categoryData = null
        selectedCategoryId = ""
        selectedFilters = emptyMap()
        currentPage = 1
        totalPages = 1
        isLoadingMore = false
        when (currentSourceType()) {
            "py" -> loadHome(sourceId)
        }
    }

    /** 顶栏搜索按钮：切换搜索模式 */
    fun toggleSearchMode() {
        searchMode = !searchMode
        if (!searchMode) {
            searchKeyword = ""
            searchResults = ""
        }
    }

    fun onSearchKeywordChange(keyword: String) {
        searchKeyword = keyword
    }

    /** 执行搜索（记录历史，统一走 VideoSource 接口） */
    fun search(keyword: String) {
        val kw = keyword.trim()
        if (kw.isBlank() || isSearching) return
        val pluginId = selectedSourceId.ifBlank { _sources.value.firstOrNull()?.id ?: "" }
        if (pluginId.isBlank() || !isListSource(currentSourceType())) return
        selectedSourceId = pluginId

        searchKeyword = kw
        addHistory(kw)
        isSearching = true
        searchResults = ""
        viewModelScope.launch {
            val source = sourceFor(pluginId)
            val items = source?.search(kw, 1) ?: emptyList()
            searchResults = serializeSearchItems(items)
            isSearching = false
        }
    }

    /** 壳源点击直进播放页：立即启动 VideoPlayerActivity，URL 在 Activity 后台解析，避免跳转延迟 */
    fun playVideoDirectly(pluginId: String, id: String, title: String) {
        appCtx.startActivity<VideoPlayerActivity> {
            putExtra("videoTitle", title)
            putExtra("pyPluginId", pluginId)
            putExtra("pyVideoItemId", id)
            putExtra(PreferKey.layoutModeOverride, 1)
        }
    }

    /** 播放：统一走 VideoSource 接口解析播放地址，启动 VideoPlayerActivity，传完整集数列表 */
    fun playVideo(pluginId: String, playUrls: List<Pair<String, String>>, title: String, initialIndex: Int = 0) {
        viewModelScope.launch {
            val initialPair = playUrls.getOrNull(initialIndex)
            val initialUrl = initialPair?.second ?: ""
            val source = sourceFor(pluginId)
            val result = source?.play(initialUrl)
            val resolvedUrl = result?.url ?: initialUrl
            if (resolvedUrl.isNotEmpty()) {
                // 构建集数列表 JSON（传完整列表给播放器，支持集数切换）
                val episodesJson = JSONArray().apply {
                    playUrls.forEach { (name, url) ->
                        put(JSONObject().apply {
                            put("title", name)
                            put("url", url)
                        })
                    }
                }.toString()
                appCtx.startActivity<VideoPlayerActivity> {
                    putExtra("videoUrl", resolvedUrl)
                    putExtra("videoTitle", title)
                    putExtra("episodesJson", episodesJson)
                    putExtra("pyPluginId", pluginId)
                    putExtra("initialEpisodeIndex", initialIndex)
                    // video-merged-detail-play：影视壳源统一合并布局（详情+播放同页）
                    putExtra(PreferKey.layoutModeOverride, 1)
                }
            }
        }
    }

    // ---- 首页数据 ----

    /** 加载首页数据（分类 + 推荐视频，统一走 VideoSource 接口） */
    fun loadHome(pluginId: String) {
        val requestVersion = ++homeRequestVersion
        categoryRequestVersion++
        selectedFilters = emptyMap()
        homeData = null
        homeError = null
        categoryData = null
        selectedCategoryId = ""
        currentPage = 1
        totalPages = 1
        isLoadingMore = false
        // 缓存命中直接返回
        homeCache[pluginId]?.let { cached ->
            homeData = cached
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val source = sourceFor(pluginId)
            if (source == null) {
                withContext(Dispatchers.Main) {
                    if (requestVersion == homeRequestVersion) {
                        homeError = "源不存在"
                        isRefreshing = false
                    }
                }
                return@launch
            }
            try {
                val (cats, vids) = source.home()
                withContext(Dispatchers.Main) {
                    if (requestVersion != homeRequestVersion) return@withContext
                    isRefreshing = false
                    if (cats.isEmpty() && vids.isEmpty()) {
                        homeError = "该源暂无数据，请检查网络或切换其他源"
                    } else {
                        val data = HomeData(
                            categories = cats.map { Category(it.id, it.name, it.filters) },
                            videos = vids.map { VideoItem(it.id, it.title, it.pic, it.remarks) },
                        )
                        homeData = data
                        homeCache[pluginId] = data
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    if (requestVersion == homeRequestVersion) {
                        homeError = "${e.javaClass.simpleName}: ${e.message}"
                        isRefreshing = false
                    }
                }
            }
        }
    }

    /** 加载分类视频列表（统一走 VideoSource 接口） */
    fun loadCategory(pluginId: String, tid: String, pg: Int) {
        val requestVersion = ++categoryRequestVersion
        selectedCategoryId = tid
        homeError = null
        currentPage = pg
        totalPages = 1
        categoryData = CategoryData(pg, 1, emptyList())
        isLoadingMore = false
        // 缓存命中直接返回
        val cacheKey = categoryCacheKey(pluginId, tid, pg)
        val filters = selectedFilters
        categoryCache[cacheKey]?.let { cached ->
            categoryData = cached
            currentPage = cached.page
            totalPages = cached.pagecount
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val source = sourceFor(pluginId)
            if (source == null) {
                withContext(Dispatchers.Main) {
                    if (requestVersion == categoryRequestVersion) {
                        homeError = "源不存在"
                        isRefreshing = false
                    }
                }
                return@launch
            }
            try {
                val result = source.category(tid, pg, filters)
                withContext(Dispatchers.Main) {
                    if (requestVersion != categoryRequestVersion) return@withContext
                    isRefreshing = false
                    val data = CategoryData(
                        result.page,
                        result.pageCount,
                        result.videos.map { v -> VideoItem(v.id, v.title, v.pic, v.remarks) },
                    )
                    categoryData = data
                    currentPage = data.page
                    totalPages = data.pagecount
                    categoryCache[cacheKey] = data
                    if (data.videos.isEmpty()) {
                        homeError = "该分类暂无数据"
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    if (requestVersion == categoryRequestVersion) {
                        homeError = e.message ?: "分类加载失败"
                        isRefreshing = false
                    }
                }
            }
        }
    }

    /** 加载下一页 */
    fun loadNextPage() {
        if (currentPage < totalPages) {
            loadCategory(selectedSourceId, selectedCategoryId, currentPage + 1)
        }
    }

    /** 加载上一页 */
    fun loadPrevPage() {
        if (currentPage > 1) {
            loadCategory(selectedSourceId, selectedCategoryId, currentPage - 1)
        }
    }

    /** 滚动翻页：加载下一页并追加到现有列表（统一走 VideoSource 接口） */
    fun loadMorePage() {
        if (isLoadingMore || currentPage >= totalPages || selectedCategoryId.isEmpty()) return
        isLoadingMore = true
        val pluginId = selectedSourceId
        val tid = selectedCategoryId
        val filters = selectedFilters
        val requestVersion = categoryRequestVersion
        viewModelScope.launch {
            try {
                val nextPg = currentPage + 1
                val cacheKey = categoryCacheKey(selectedSourceId, selectedCategoryId, nextPg)
                val result = withContext(Dispatchers.IO) {
                    try {
                        sourceFor(pluginId)?.category(tid, nextPg, filters)
                    } catch (e: Exception) {
                        null
                    }
                }
                if (requestVersion != categoryRequestVersion) return@launch
                if (result != null && result.videos.isNotEmpty()) {
                    val existing = categoryData
                    if (existing != null) {
                        categoryData = CategoryData(
                            result.page,
                            result.pageCount,
                            existing.videos + result.videos.map { v ->
                                VideoItem(v.id, v.title, v.pic, v.remarks)
                            }
                        )
                    }
                    currentPage = result.page
                    totalPages = result.pageCount
                    categoryCache[cacheKey] = CategoryData(
                        result.page,
                        result.pageCount,
                        result.videos.map { v -> VideoItem(v.id, v.title, v.pic, v.remarks) },
                    )
                }
            } finally {
                if (requestVersion == categoryRequestVersion) isLoadingMore = false
            }
        }
    }

    /** 选择分类标签 */
    fun selectCategory(tid: String) {
        if (tid == selectedCategoryId) return
        selectedFilters = homeData?.categories?.find { it.id == tid }?.filters.orEmpty()
            .associate { it.key to it.values.first().value }
        if (tid.isEmpty()) {
            categoryRequestVersion++
            selectedCategoryId = ""
            categoryData = null
            currentPage = 1
            totalPages = 1
            isLoadingMore = false
        } else {
            loadCategory(selectedSourceId, tid, 1)
        }
    }

    fun selectFilter(key: String, value: String) {
        if (selectedFilters[key] == value) return
        selectedFilters = selectedFilters + (key to value)
        loadCategory(selectedSourceId, selectedCategoryId, 1)
    }

    // ---- 导入 ----

    /** SAF 文件选择回调：记录 Uri 并弹出命名弹窗 */
    fun onFilePicked(uri: Uri, defaultName: String) {
        importUri = uri
        importDefaultName = defaultName
        showImportDialog = true
    }

    /** SAF 多选文件回调：批量导入，使用文件名作为默认名称 */
    fun onFilesPicked(uris: List<Pair<Uri, String>>) {
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            var successCount = 0
            var failCount = 0
            uris.forEach { (uri, defaultName) ->
                val displayName = defaultName.ifBlank { "imported_${System.currentTimeMillis()}" }
                val content = appCtx.contentResolver.openInputStream(uri)?.use {
                    it.readBytes().toString(Charsets.UTF_8)
                } ?: ""
                val ok = if (isPySource(defaultName.lowercase(), content)) {
                    PyLoader.installFromUri(uri, displayName)
                } else {
                    false
                }
                if (ok) successCount++ else failCount++
            }
            val msg = if (successCount > 0 && failCount == 0) {
                "成功导入 $successCount 个源"
            } else if (successCount > 0 && failCount > 0) {
                "成功 $successCount 个，失败 $failCount 个（仅支持 Python 源）"
            } else {
                "导入失败（仅支持 Python 源）"
            }
            withContext(Dispatchers.Main) {
                Toast.makeText(appCtx, msg, Toast.LENGTH_LONG).show()
                refreshSources()
            }
        }
    }

    /** 命名确认后执行导入（仅支持 py 源） */
    fun confirmImportName(name: String) {
        val uri = importUri
        if (uri == null) return
        showImportDialog = false
        val displayName = name.trim().ifBlank { importDefaultName }
        val pluginId = displayName.substringBeforeLast('.')
        viewModelScope.launch(Dispatchers.IO) {
            // 读取文件内容以检测类型（SAF content:// URI 的 lastPathSegment 不可靠）
            val content = appCtx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            val isPy = isPySource(importDefaultName.lowercase(), content)
            val ok = if (isPy) PyLoader.installFromUri(uri, displayName) else false
            val msg = if (!isPy) {
                "仅支持导入 Python 源"
            } else if (!ok) {
                "导入失败"
            } else PyLoader.getLoadError(pluginId)?.let {
                "py 源已导入，但未能加载：$it"
            } ?: "py 源导入成功"
            withContext(Dispatchers.Main) {
                Toast.makeText(appCtx, msg, Toast.LENGTH_LONG).show()
                importUri = null
                refreshSources()
            }
        }
    }

    /** 判断是否为 Python 源文件 */
    private fun isPySource(fileName: String, content: String): Boolean {
        if (fileName.endsWith(".py")) return true
        if (content.isBlank()) return false
        return content.contains("def ") || content.contains("import ") || content.contains("class ") ||
            content.contains("@app") || content.contains("#!/usr/bin/env python") || content.startsWith("#!")
    }

    fun cancelImport() {
        importUri = null
        importDefaultName = ""
        showImportDialog = false
    }

    // ---- 自定义弹幕 API ----

    /** 保存 LogVar 弹幕服务器地址（兼容弹弹play API，见 LogVarDanmaku） */
    fun saveDanmakuApiUrl(url: String) {
        val trimmed = url.trim()
        danmakuApiUrl = trimmed
        appCtx.putPrefString(io.legado.app.constant.PreferKey.danmakuServerUrl, trimmed)
    }

    // ---- 管理 ----

    fun openManageDialog() {
        showManageDialog = true
    }

    fun dismissManageDialog() {
        showManageDialog = false
    }

    /** 删除源（卸载 Python 插件） */
    fun deleteSource(source: HomeSource) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { PyLoader.uninstall(source.id) }
            withContext(Dispatchers.Main) {
                refreshSources()
            }
        }
    }

    // ---- 收藏 ----

    fun isFavorite(pluginId: String, id: String): Boolean {
        return favorites.any { it.pluginId == pluginId && it.id == id }
    }

    fun toggleFavorite(pluginId: String, id: String, title: String, url: String) {
        val item = PyFavorite(pluginId, id, title, url, System.currentTimeMillis())
        val updated = if (favorites.any { it.pluginId == pluginId && it.id == id }) {
            favorites.filterNot { it.pluginId == pluginId && it.id == id }
        } else {
            listOf(item) + favorites
        }
        favorites = updated
        saveFavorites(updated)
    }

    // ---- 历史 ----

    fun clearHistory() {
        searchHistory = emptyList()
        saveHistory(emptyList())
    }

    private fun addHistory(word: String) {
        val updated = (listOf(word) + searchHistory.filter { it != word }).take(20)
        searchHistory = updated
        saveHistory(updated)
    }

    // ---- 统一视频源辅助 ----

    // ---- 当前源诊断 ----

    var diagnosisRunning by mutableStateOf(false)
        private set

    var diagnosisReport by mutableStateOf("")
        private set

    /**
     * 只读探测当前源：home → 第一条 → detail → play → search。
     * 逐段计时并捕获异常，生成可复制的文本报告；不写任何源状态/缓存。
     */
    fun diagnoseCurrentSource() {
        if (diagnosisRunning) return
        val sourceId = selectedSourceId.ifBlank { _sources.value.firstOrNull()?.id ?: "" }
        if (sourceId.isBlank()) {
            diagnosisReport = "当前没有可诊断的源"
            return
        }
        diagnosisRunning = true
        diagnosisReport = ""
        viewModelScope.launch(Dispatchers.IO) {
            val startedAt = System.currentTimeMillis()
            val lines = mutableListOf<String>()
            try {
                val info = runCatching { VideoSourceRegistry.getSourceInfo(sourceId) }.getOrNull()
                lines.add("id: $sourceId")
                lines.add("name: ${info?.name ?: currentSourceName() ?: "-"}")
                lines.add("type: ${info?.type?.name ?: currentSourceType()?.uppercase() ?: "-"}")
                val source = info?.let { runCatching { VideoSourceRegistry.createSource(it) }.getOrNull() }
                if (source == null) {
                    lines.add("✗ 源实例创建失败（配置缺失、父源已删除或插件未安装）")
                } else {
                    lines.add("sourceType: ${source.sourceType.name}")
                    lines.add("extend: ${info.extend.ifBlank { "-" }}")

                    suspend fun mark(title: String, block: suspend () -> String) {
                        val started = System.currentTimeMillis()
                        val text = try {
                            block()
                        } catch (e: Exception) {
                            "✗ 失败: ${e.javaClass.simpleName}: ${e.message}"
                        }
                        lines.add("\n【$title】${System.currentTimeMillis() - started}ms\n$text")
                    }

                    var firstId = ""
                    var firstTitle = ""
                    var categories = emptyList<io.legado.app.data.video.VideoCategory>()
                    mark("home") {
                        val (cats, videos) = source.home()
                        categories = cats
                        firstId = videos.firstOrNull()?.id.orEmpty()
                        firstTitle = videos.firstOrNull()?.title.orEmpty()
                        if (cats.isEmpty() && videos.isEmpty()) {
                            "✗ 分类与推荐均为空"
                        } else {
                            val catText = cats.take(5).joinToString("、") { it.name }
                            val vidText = videos.take(3).joinToString("、") { it.title }
                            buildString {
                                append("分类 ${cats.size} 个")
                                if (catText.isNotEmpty()) append("（$catText）")
                                append("；推荐 ${videos.size} 个")
                                if (vidText.isNotEmpty()) append("（$vidText）")
                            }
                        }
                    }

                    if (firstId.isBlank()) {
                        categories.firstOrNull()?.let { firstCat ->
                            mark("category") {
                                val page = source.category(firstCat.id, 1)
                                firstId = page.videos.firstOrNull()?.id.orEmpty()
                                firstTitle = page.videos.firstOrNull()?.title.orEmpty()
                                if (page.videos.isEmpty()) {
                                    "✗ 分类「${firstCat.name}」第 1 页为空"
                                } else {
                                    "分类「${firstCat.name}」第 1 页 ${page.videos.size} 个" +
                                        "（${page.videos.take(3).joinToString("、") { it.title }}）"
                                }
                            }
                        }
                    }

                    if (firstId.isBlank()) {
                        lines.add("\n【detail】跳过：home/category 未返回任何条目")
                        lines.add("\n【play】跳过：无可用条目")
                    } else {
                        var playUrl = ""
                        var playFlag = ""
                        mark("detail") {
                            val detail = source.detail(firstId)
                            detail.playLines.firstOrNull()?.let {
                                playUrl = it.url
                                playFlag = it.flag
                            }
                            if (detail.playLines.isEmpty()) {
                                "✗ 详情无播放线路（将导致 videoUrl=null 空转）" +
                                    "\n  标题: ${detail.title}"
                            } else {
                                val lineNames = detail.playLines.take(5).joinToString("、") {
                                    it.name.ifBlank { it.flag }
                                }
                                "标题: ${detail.title}；线路 ${detail.playLines.size} 条（$lineNames）" +
                                    "；首集 ${detail.playLines.first().url.take(80)}"
                            }
                        }
                        if (playUrl.isBlank()) {
                            lines.add("\n【play】跳过：详情未返回可播放地址")
                        } else {
                            mark("play") {
                                val result = source.play(playUrl, playFlag)
                                if (result.url.isBlank()) {
                                    "✗ 播放地址为空（flag=${playFlag.ifBlank { "-" }}）"
                                } else {
                                    val headerKeys = result.headers.keys.joinToString("、").ifBlank { "-" }
                                    "直链: ${result.url.take(120)}；headers: $headerKeys；parse=${result.parse}"
                                }
                            }
                        }
                    }

                    mark("search") {
                        val keyword = firstTitle.ifBlank { info.name }.take(6)
                        val items = source.search(keyword, 1)
                        if (items.isEmpty()) {
                            "关键词「$keyword」无结果"
                        } else {
                            "关键词「$keyword」命中 ${items.size} 个" +
                                "（${items.take(3).joinToString("、") { it.title }}）"
                        }
                    }
                }
                lines.add("\n总耗时: ${System.currentTimeMillis() - startedAt} ms")
            } catch (e: Exception) {
                lines.add("\n✗ 诊断中断: ${e.javaClass.simpleName}: ${e.message}")
            } finally {
                withContext(Dispatchers.Main) {
                    diagnosisReport = lines.joinToString("\n")
                    diagnosisRunning = false
                }
            }
        }
    }

    /** 创建统一源实例（py，利用 VideoSourceRegistry 实例缓存） */
    private suspend fun sourceFor(sourceId: String): VideoSource? {
        return withContext(Dispatchers.IO) {
            val info = VideoSourceRegistry.getSourceInfo(sourceId) ?: return@withContext null
            VideoSourceRegistry.createSource(info)
        }
    }

    /** 搜索结果列表 → JSON 字符串（UI parseSearchResults 兼容格式） */
    private fun serializeSearchItems(items: List<io.legado.app.data.video.VideoItem>): String {
        val arr = JSONArray()
        items.forEach {
            arr.put(
                JSONObject().apply {
                    put("id", it.id)
                    put("title", it.title)
                    put("url", it.url)
                }
            )
        }
        return arr.toString()
    }

    // ---- 持久化 ----

    private fun loadHistory(): List<String> {
        return try {
            val json = appCtx.getPrefString(PreferKey.pySearchHistory, "") ?: ""
            if (json.isBlank()) emptyList()
            else {
                val arr = JSONArray(json)
                (0 until arr.length()).map { arr.getString(it) }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun saveHistory(list: List<String>) {
        try {
            val arr = JSONArray()
            list.forEach { arr.put(it) }
            appCtx.putPrefString(PreferKey.pySearchHistory, arr.toString())
        } catch (e: Exception) {
            // ignore
        }
    }

    private fun loadFavorites(): List<PyFavorite> {
        return try {
            val json = appCtx.getPrefString(PreferKey.pyFavorites, "") ?: ""
            if (json.isBlank()) emptyList()
            else {
                val arr = JSONArray(json)
                (0 until arr.length()).mapNotNull { i ->
                    val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                    PyFavorite(
                        pluginId = obj.optString("pluginId"),
                        id = obj.optString("id"),
                        title = obj.optString("title"),
                        url = obj.optString("url"),
                        time = obj.optLong("time"),
                    )
                }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun saveFavorites(list: List<PyFavorite>) {
        try {
            val arr = JSONArray()
            list.forEach {
                arr.put(
                    JSONObject().apply {
                        put("pluginId", it.pluginId)
                        put("id", it.id)
                        put("title", it.title)
                        put("url", it.url)
                        put("time", it.time)
                    }
                )
            }
            appCtx.putPrefString(PreferKey.pyFavorites, arr.toString())
        } catch (e: Exception) {
            // ignore
        }
    }
}
