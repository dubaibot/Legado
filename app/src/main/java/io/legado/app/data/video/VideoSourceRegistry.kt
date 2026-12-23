package io.legado.app.data.video

import io.legado.app.help.python.HomeBridge
import io.legado.app.help.python.PyLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import java.util.concurrent.ConcurrentHashMap

/**
 * 统一视频源注册表：仅管理 py 插件源。
 */
object VideoSourceRegistry {

    /** 源摘要信息（列表展示用） */
    data class SourceInfo(
        val id: String,
        val name: String,
        val type: SourceType,
        val pluginId: String = "",
        val extend: String = "",
    )

    /** 已创建的源实例缓存（避免重复读盘+创建） */
    private val instanceCache = ConcurrentHashMap<String, VideoSource>()

    /** 清空所有缓存的源实例 */
    fun invalidateAll() {
        instanceCache.clear()
    }

    /** 清除指定源的实例缓存（删除/更新源时调用） */
    fun invalidateSource(id: String) {
        instanceCache.remove(id)
    }

    /** 列出全部可用视频源 */
    fun listSources(): List<SourceInfo> {
        val sources = mutableListOf<SourceInfo>()
        try {
            PyLoader.listInstalled().forEach { installed ->
                sources.add(
                    SourceInfo(
                        id = installed.meta.id,
                        name = installed.meta.name.ifBlank { installed.meta.id },
                        type = SourceType.PY,
                        pluginId = installed.meta.id,
                        extend = installed.meta.extend,
                    )
                )
            }
        } catch (e: Exception) {
            // py loader 不可用时跳过
        }
        return sources
    }

    /** 按类型获取源信息 */
    fun getSourceInfo(id: String): SourceInfo? = listSources().find { it.id == id }

    /** 源对应的 Python 插件模块 ID */
    fun pyModuleId(sourceId: String): String =
        getSourceInfo(sourceId)?.pluginId?.ifBlank { sourceId } ?: sourceId

    /** 源对应的扩展参数（来自插件 meta.json 的 extend） */
    fun pyExtend(sourceId: String): String = getSourceInfo(sourceId)?.extend.orEmpty()

    /** 创建 VideoSource 实例（py），已缓存则直接返回 */
    fun createSource(info: SourceInfo): VideoSource? {
        instanceCache[info.id]?.let { return it }
        val source = PyVideoSource(
            sourceId = info.id,
            sourceName = info.name,
            moduleId = info.pluginId.ifBlank { info.id },
            extend = info.extend,
        )
        instanceCache[info.id] = source
        return source
    }

    /** 删除指定源 */
    fun deleteSource(id: String): Boolean {
        val info = getSourceInfo(id) ?: return false
        return deleteSource(info)
    }

    /** 带摘要删除时核对源身份 */
    @Synchronized
    fun deleteSource(info: SourceInfo): Boolean {
        val current = getSourceInfo(info.id) ?: return false
        if (current.type != info.type) return false
        return try {
            PyLoader.uninstall(info.id).also { if (it) invalidateSource(info.id) }
        } catch (e: Exception) {
            false
        }
    }
}

/**
 * py 源适配器：把 HomeBridge 异步回调桥接为 suspend 调用。
 * 返回 JSON 字符串后统一解析为数据模型。
 *
 * 性能优化：
 * - home/category/search 结果缓存 TTL 5 分钟（Python 解释器执行慢，缓存收益大）
 * - detail/play 不缓存（每次点播不同视频，缓存无意义）
 */
class PyVideoSource(
    override val sourceId: String,
    override val sourceName: String,
    /** Python 插件模块 ID；TVBox 展开的 py 站点与 sourceId 不同 */
    private val moduleId: String = "",
    /** 站点扩展参数，传给 Spider.init */
    private val extend: String = "",
) : VideoSource {

    override val sourceType = SourceType.PY

    private val cacheTtlMs = 5 * 60 * 1000L

    private data class CacheEntry<T>(val timestamp: Long, val value: T)
    private fun isValid(entry: CacheEntry<*>): Boolean =
        System.currentTimeMillis() - entry.timestamp < cacheTtlMs

    private var homeCache: CacheEntry<Pair<List<VideoCategory>, List<VideoItem>>>? = null
    private val categoryCache = java.util.concurrent.ConcurrentHashMap<String, CacheEntry<CategoryResult>>()
    private val searchCache = java.util.concurrent.ConcurrentHashMap<String, CacheEntry<List<VideoItem>>>()

    private val pyModule get() = moduleId.ifBlank { sourceId }

    private suspend fun call(func: String, vararg args: String): String? =
        withContext(Dispatchers.IO) {
            suspendCancellableCoroutine { cont ->
                val onResult: (String?) -> Unit = { result ->
                    if (cont.isActive) cont.resume(result)
                }
                val module = pyModule
                when (func) {
                    "home" -> HomeBridge.home(module, onResult, extend)
                    "category" -> HomeBridge.category(
                        module, args[0], args[1].toIntOrNull() ?: 1, onResult,
                        args.getOrElse(2) { "{}" }, extend,
                    )
                    "search" -> HomeBridge.search(module, args[0], onResult, extend)
                    "detail" -> HomeBridge.detail(module, args[0], onResult, extend)
                    "play" -> HomeBridge.play(
                        module, args[0], flag = args.getOrElse(1) { "" },
                        onResult = onResult, extend = extend,
                    )
                    else -> onResult(null)
                }
            }
        }.let { raw ->
            // 检查错误 JSON：callPluginFunc 返回 {"error":"..."} 时抛出异常
            if (raw != null && raw.contains("\"error\"")) {
                throw IllegalStateException(raw)
            }
            raw
        }

    override suspend fun home(): Pair<List<VideoCategory>, List<VideoItem>> {
        homeCache?.let { if (isValid(it)) return it.value }
        val json = call("home") ?: return Pair(emptyList(), emptyList())
        val result = PyResultParser.parseHome(json)
        if (result.first.isEmpty() && result.second.isEmpty() && json.contains("\"error\"")) {
            homeCache = null
            return result
        }
        homeCache = CacheEntry(System.currentTimeMillis(), result)
        return result
    }

    override suspend fun category(tid: String, pg: Int): CategoryResult {
        return category(tid, pg, emptyMap())
    }

    override suspend fun category(tid: String, pg: Int, filters: Map<String, String>): CategoryResult {
        val filtersJson = org.json.JSONObject(filters.toSortedMap()).toString()
        val key = "$tid|$pg|$filtersJson"
        categoryCache[key]?.let { if (isValid(it)) return it.value }
        val json = call("category", tid, pg.toString(), filtersJson) ?: return CategoryResult()
        val result = PyResultParser.parseCategory(json, pg)
        if (result.videos.isEmpty() && json.contains("\"error\"")) {
            categoryCache.remove(key)
            return result
        }
        categoryCache[key] = CacheEntry(System.currentTimeMillis(), result)
        return result
    }

    override suspend fun search(keyword: String, pg: Int): List<VideoItem> {
        val key = "$keyword|$pg"
        searchCache[key]?.let { if (isValid(it)) return it.value }
        val json = call("search", keyword) ?: return emptyList()
        val result = PyResultParser.parseVideoList(json)
        if (result.isEmpty() && json.contains("\"error\"")) {
            searchCache.remove(key)
            return result
        }
        searchCache[key] = CacheEntry(System.currentTimeMillis(), result)
        return result
    }

    override suspend fun detail(id: String): VideoDetail {
        val json = call("detail", id) ?: return VideoDetail(id = id, title = id)
        return PyResultParser.parseDetail(json, id)
    }

    override suspend fun play(url: String): PlayResult {
        return play(url, "")
    }

    override suspend fun play(url: String, flag: String): PlayResult {
        val json = call("play", url, flag) ?: return PlayResult(url)
        return PyResultParser.parsePlay(json, url)
    }

    override suspend fun danmaku(videoId: String): DanmakuList = DanmakuList()
}
