package io.legado.app.model.localBook

import android.content.Context
import android.net.Uri
import io.legado.app.data.entities.Book
import io.legado.app.utils.GSON
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.withContext

/**
 * 图集阅读器模板：独立于文本书正文样式（CustomContentStyle），
 * 通过 book.variableMap["galleryTemplate"] 与书籍绑定；全局模板库另存 shared_prefs。
 *
 * 默认策略：图片书（含本地图片目录）默认不绑定模板，直接使用阅读原生图片阅读器
 * （ReadView + ImageColumn 分页、原生翻页/菜单/上下章/PhotoDialog 预览）。
 * 只有用户主动绑定模板后，才切换到 GalleryReaderView 自定义渲染；
 * 清空模板即恢复原生，不需要改动书籍数据或重启阅读页。
 */
object GalleryTemplate {
    private const val KEY = "galleryTemplate"
    const val RUNTIME_ASSET = "web/gallery-reader/runtime.html"
    const val DEFAULT_PRESET_ID = "single"
    const val MAX_LENGTH = CustomContentStyle.MAX_LENGTH
    const val MAX_LABEL = CustomContentStyle.MAX_LABEL

    data class Preset(
        val id: String,
        val name: String,
        val desc: String,
        val asset: String,
    )

    val PRESETS = listOf(
        Preset("single", "单页漫画", "整页居中，左右点击/滑动切图，首末切章", "web/gallery-reader/presets/single.html"),
        Preset("strip", "条漫连续", "纵向连续滚动，滚动到底部切下一章", "web/gallery-reader/presets/strip.html"),
        Preset("grid", "网格缩略", "缩略图目录 + 已看描边 + 全屏看图", "web/gallery-reader/presets/grid.html"),
        Preset("waterfall", "瀑布流", "按真实宽高错落排布 + 全屏看图", "web/gallery-reader/presets/waterfall.html"),
        Preset("album", "画册杂志", "白边卡片、胶片条、双页对开", "web/gallery-reader/presets/album.html"),
    )

    fun get(book: Book?): String = book?.variableMap?.get(KEY).orEmpty()

    /** 是否启用自定义图集模板；false 表示使用阅读原生图片阅读器 */
    fun isEnabled(book: Book?): Boolean = get(book).isNotBlank()

    /** 恢复阅读原生图片阅读器：仅清除模板绑定，不动书籍内容与章节 */
    fun resetToNative(book: Book) = set(book, null)

    fun set(book: Book, code: String?) {
        val value = code.orEmpty()
        if (value.isBlank()) {
            book.variableMap.remove(KEY)
        } else {
            book.variableMap[KEY] = value
        }
        book.variable = GSON.toJson(book.variableMap)
    }

    fun presetCode(context: Context, id: String): String {
        val asset = PRESETS.firstOrNull { it.id == id }?.asset
            ?: PRESETS.first().asset
        return runCatching {
            context.applicationContext.assets.open(asset)
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull().orEmpty()
    }

    fun validate(code: String?): String? =
        CustomContentStyle.validate(code)?.replace("正文内容样式", "图集模板")

    fun isValid(code: String?): Boolean = CustomContentStyle.isValid(code)

    /** 把编辑器的 HTML / CSS / JS 三栏拼成单文件模板 */
    fun assemble(html: String, css: String, js: String): String = buildString {
        if (css.isNotBlank()) append("<style>\n").append(css).append("\n</style>\n")
        append(html.trim()).append('\n')
        if (js.isNotBlank()) append("<script>\n").append(js).append("\n</script>\n")
    }

    /** 把单文件模板拆成编辑器的三栏 */
    fun split(code: String): Triple<String, String, String> {
        var rest = code
        val styles = StringBuilder()
        val scripts = StringBuilder()
        val styleRegex = Regex("<style\\b[^>]*>([\\s\\S]*?)</style>", RegexOption.IGNORE_CASE)
        val scriptRegex = Regex("<script\\b[^>]*>([\\s\\S]*?)</script>", RegexOption.IGNORE_CASE)
        rest = styleRegex.replace(rest) { styles.append(it.groupValues[1]).append('\n'); "" }
        rest = scriptRegex.replace(rest) { scripts.append(it.groupValues[1]).append('\n'); "" }
        val bodyMatch = Regex("<body\\b[^>]*>([\\s\\S]*?)</body>", RegexOption.IGNORE_CASE).find(rest)
        val html = (bodyMatch?.groupValues?.get(1) ?: rest)
            .replace(Regex("<!doctype[^>]*>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("</?html\\b[^>]*>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("</?body\\b[^>]*>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("<head\\b[^>]*>[\\s\\S]*?</head>", RegexOption.IGNORE_CASE), "")
            .trim()
        return Triple(html, styles.toString().trim(), scripts.toString().trim())
    }

    suspend fun importFromUri(context: Context, uri: Uri): String = withContext(IO) {
        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)
            ?.use { it.readText() }.orEmpty()
    }

    suspend fun exportToUri(context: Context, uri: Uri, code: String) = withContext(IO) {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(code.toByteArray(Charsets.UTF_8))
        }
    }
}
