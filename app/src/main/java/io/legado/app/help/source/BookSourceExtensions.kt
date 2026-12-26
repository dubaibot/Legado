package io.legado.app.help.source

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.script.rhino.runScriptWithContext
import io.legado.app.constant.AppLog
import io.legado.app.constant.BookSourceType
import io.legado.app.constant.BookType
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.data.entities.rule.ExploreKind
import io.legado.app.data.entities.rule.FlexChildStyle
import io.legado.app.utils.ACache
import io.legado.app.utils.GSON
import io.legado.app.utils.MD5Utils
import io.legado.app.utils.fromJsonArray
import io.legado.app.utils.isJsonArray
import io.legado.app.utils.printOnDebug
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * 采用md5作为key可以在分类修改后自动重新计算,不需要手动刷新
 */

private val mutexMap by lazy { ConcurrentHashMap<String, Mutex>() }
private val exploreKindsMap by lazy { ConcurrentHashMap<String, List<ExploreKind>>() }
private val aCache by lazy { ACache.get("explore") }

private fun BookSource.getExploreKindsKey(): String {
    val sourceState = listOf(
        MD5Utils.md5Encode16(getVariable()),
        get("type"),
        get("order"),
        get("hostIndex"),
        get("host"),
        lastHost.orEmpty()
    ).joinToString("|")
    return MD5Utils.md5Encode(
        listOf(
            bookSourceUrl,
            exploreUrl.orEmpty(),
            jsLib.orEmpty(),
            lastUpdateTime.toString(),
            sourceState
        ).joinToString("\n")
    )
}

private fun BookSourcePart.getExploreKindsKey(): String {
    return getBookSource()!!.getExploreKindsKey()
}

/**
 * 校验发现分类规则串是否可用：trim 后非空且不为 null/undefined（忽略大小写）
 */
private fun String.isValidExploreKindsRule(): Boolean {
    val trimmed = trim()
    if (trimmed.isEmpty()) {
        return false
    }
    return when (trimmed.lowercase()) {
        "null", "undefined" -> false
        else -> true
    }
}

suspend fun BookSourcePart.exploreKinds(): List<ExploreKind> {
    return getBookSource()!!.exploreKinds()
}

suspend fun BookSource.exploreKinds(): List<ExploreKind> {
    val exploreKindsKey = getExploreKindsKey()
    exploreKindsMap[exploreKindsKey]?.let { return it }
    val exploreUrl = exploreUrl
    if (exploreUrl.isNullOrBlank()) return emptyList()
    val mutex = mutexMap.computeIfAbsent(bookSourceUrl) { Mutex() }
    mutex.withLock {
        exploreKindsMap[exploreKindsKey]?.let { return it }
        val kinds = arrayListOf<ExploreKind>()
        withContext(Dispatchers.IO) {
            kotlin.runCatching {
                val ruleStr = evalExploreKindsRule(exploreUrl, exploreKindsKey)
                if (!ruleStr.isValidExploreKindsRule()) return@runCatching
                val trimRule = ruleStr.trim().removePrefix("\uFEFF").trim()
                kinds.addAll(parseExploreKindsRule(trimRule))
            }.onFailure {
                AppLog.put("解析发现分类失败(${bookSourceName})", it)
            }
        }
        exploreKindsMap[exploreKindsKey] = kinds
        return kinds
    }
}

private suspend fun BookSource.evalExploreKindsRule(
    exploreUrl: String,
    cacheKey: String,
): String {
    val isJsRule = exploreUrl.startsWith("@js:", true) || exploreUrl.startsWith("<js>", true)
    if (!isJsRule) return exploreUrl
    val exploreInfoMap = obtainExploreInfoMap(bookSourceUrl)
    aCache.getAsString(cacheKey)
        ?.takeIf { it.isNotBlank() && exploreInfoMap.hasPersisted() }
        ?.let { return it }
    val jsBody = if (exploreUrl.startsWith("@js:", true)) {
        exploreUrl.substring(4)
    } else {
        val end = exploreUrl.lastIndexOf("</js>", ignoreCase = true)
        exploreUrl.substring(4, if (end >= 4) end else exploreUrl.length)
    }
    val evaluated = runScriptWithContext {
        evalJS(jsBody) { put("infoMap", exploreInfoMap) }
    }
    val ruleStr = when (evaluated) {
        is String -> evaluated.trim()
        null -> ""
        else -> runCatching { GSON.toJson(evaluated) }.getOrElse { evaluated.toString() }
    }.trim()
    if (ruleStr.isValidExploreKindsRule()) {
        aCache.put(cacheKey, ruleStr)
    }
    exploreInfoMap.saveNow()
    return ruleStr
}

private fun parseExploreKindsRule(rule: String): List<ExploreKind> {
    if (rule.startsWith("<usehtml>") || rule.startsWith("<useweb>")) {
        return listOf(
            ExploreKind(
                title = rule,
                type = ExploreKind.Type.html,
                style = FlexChildStyle(
                    layout_flexBasisPercent = 1F,
                    layout_wrapBefore = true,
                ),
            )
        )
    }
    if (rule.startsWith("[") && rule.endsWith("]")) {
        // 用 JsonParser（lenient）先过一遍，支持单引号/无引号键；再逐项兜底读取
        runCatching {
            val array = JsonParser.parseString(rule).asJsonArray
            return array.mapNotNull { el ->
                if (!el.isJsonObject) return@mapNotNull null
                val obj = el.asJsonObject
                fun str(name: String): String? = obj.get(name)
                    ?.takeIf { it.isJsonPrimitive }
                    ?.asString
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                fun num(json: JsonObject, name: String): Float? = json.get(name)
                    ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
                    ?.let { runCatching { it.asFloat }.getOrNull() }
                fun bool(json: JsonObject, name: String): Boolean? = json.get(name)
                    ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }
                    ?.let { runCatching { it.asBoolean }.getOrNull() }
                fun strArray(json: JsonObject, name: String): Array<String?>? {
                    val el = json.get(name) ?: return null
                    if (el.isJsonArray) {
                        return el.asJsonArray.map { item ->
                            when {
                                item.isJsonNull -> null
                                item.isJsonPrimitive -> item.asString
                                else -> item.toString()
                            }
                        }.toTypedArray()
                    }
                    if (el.isJsonPrimitive && el.asJsonPrimitive.isString) {
                        val parts: List<String?> = el.asString
                            .split(",")
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                        return parts.takeIf { it.isNotEmpty() }?.toTypedArray()
                    }
                    return null
                }
                ExploreKind(
                    title = str("title").orEmpty(),
                    url = str("url"),
                    type = str("type") ?: ExploreKind.Type.url,
                    action = str("action"),
                    default = str("default"),
                    viewName = str("viewName"),
                    group = str("group"),
                    chars = strArray(obj, "chars"),
                    style = obj.get("style")?.takeIf { it.isJsonObject }?.asJsonObject?.let { st ->
                        FlexChildStyle(
                            layout_flexGrow = num(st, "layout_flexGrow") ?: 0F,
                            layout_flexShrink = num(st, "layout_flexShrink") ?: 1F,
                            layout_alignSelf = st.get("layout_alignSelf")?.takeIf { it.isJsonPrimitive }?.asString ?: "auto",
                            layout_flexBasisPercent = num(st, "layout_flexBasisPercent") ?: -1F,
                            layout_wrapBefore = bool(st, "layout_wrapBefore") ?: false,
                            layout_justifySelf = st.get("layout_justifySelf")?.takeIf { it.isJsonPrimitive }?.asString ?: "auto",
                        )
                    },
                )
            }
        }.onFailure { AppLog.put("发现分类 JSON 解析失败，回退文本规则", it) }
    }
    return parseTextExploreKinds(rule)
}

private fun parseTextExploreKinds(rule: String): List<ExploreKind> =
    rule.split("(&&|\r?\n)+".toRegex())
        .map { it.trim().removePrefix("\uFEFF").trim() }
        .filter { it.isNotEmpty() }
        .mapNotNull { line ->
            val parts = line.split("::", limit = 2)
            val title = parts[0].trim()
            val url = parts.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
            if (title.isEmpty()) null else ExploreKind(title = title, url = url)
        }

suspend fun BookSourcePart.clearExploreKindsCache() {
    withContext(Dispatchers.IO) {
        val exploreKindsKey = getExploreKindsKey()
        aCache.remove(exploreKindsKey)
        exploreKindsMap.remove(exploreKindsKey)
    }
}

suspend fun BookSource.clearExploreKindsCache() {
    withContext(Dispatchers.IO) {
        val exploreKindsKey = getExploreKindsKey()
        aCache.remove(exploreKindsKey)
        exploreKindsMap.remove(exploreKindsKey)
    }
}

fun BookSource.exploreKindsJson(): String {
    val exploreKindsKey = getExploreKindsKey()
    return aCache.getAsString(exploreKindsKey)?.takeIf { it.isJsonArray() }
        ?: exploreUrl.takeIf { it.isJsonArray() }
        ?: ""
}

fun BookSource.getBookType(): Int {
    return when (bookSourceType) {
        BookSourceType.file -> BookType.text or BookType.webFile
        BookSourceType.image -> BookType.image
        BookSourceType.audio -> BookType.audio
        BookSourceType.video -> BookType.video
        else -> BookType.text
    }
}

/**
 * 视频身份统一判定（video-source-dual-track AD-02 / AD-05）
 *
 * 语义：**任一侧表态 video 即真**——运行时书籍类型的 video 位，或源静态声明的视频类型；
 * 两侧均不表态返回 false（回落非视频链路，文本/音频/图片/文件/本地书零误判）。
 *
 * 为什么不能只看静态声明：部分自定义源（以卷名为线路的写法）`bookSourceType = 0`，
 * 其视频身份由目录规则 JS 在运行时写入 `book.type = BookType.video`；若只看静态声明，
 * 判定会整链落空（目录不即时加载 → 线路不建立 → 播放报"未找到章节"）。
 *
 * 注意：`BookType` 是位标志、`BookSourceType` 是独立枚举——两者 video 数值同为 4 但语义不同，
 * 故位侧必须用位与、静态侧用等值比较，不可互换。
 *
 * @param bookType 调用方取到的运行时书籍类型（`Book.type` / `SearchBook.type`）；
 *                 取不到时传 null，退化为静态判定（不放大也不缩小语义）
 */
fun BookSource?.isVideoSource(bookType: Int?): Boolean {
    return ((bookType ?: 0) and BookType.video) > 0 ||
        this?.bookSourceType == BookSourceType.video
}
