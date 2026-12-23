/**
 * 首页自定义组件配置存储
 *
 * 文件作用：持久化首页组件（书架/快捷入口/推荐）的显隐、排序与 HTML 样式模板。
 * 存储格式：私有 SharedPreferences 中的 JSON 数组（顺序+显隐）；
 *          每个组件的样式模板单独存储（homepage_widget_template_<id>）。
 */
package io.legado.app.ui.main.homepage

import android.content.Context
import com.google.gson.Gson
import splitties.init.appCtx

/**
 * 首页组件定义
 *
 * @property id 组件唯一标识
 * @property title 组件显示名称
 */
data class HomepageWidget(
    val id: String,
    val title: String,
)

object HomepageWidgetStore {

    /** 首页全部组件（默认顺序） */
    val allWidgets: List<HomepageWidget> = listOf(
        HomepageWidget("shelf", "书架"),
        HomepageWidget("quick", "快捷入口"),
        HomepageWidget("recommend", "推荐"),
    )

    /**
     * 单个组件的配置
     *
     * @property id 组件唯一标识
     * @property visible 是否显示
     */
    data class WidgetConfig(
        val id: String,
        val visible: Boolean = true,
    )

    /**
     * 从 HTML 样式模板解析出的样式参数
     *
     * @property title 自定义标题（data-title 属性），null 表示使用默认标题
     * @property columns 网格列数（data-columns 属性），null 表示使用默认列数
     */
    data class WidgetStyle(
        val title: String? = null,
        val columns: Int? = null,
    )

    private const val PREFERENCES_NAME = "homepage_widgets"
    private const val KEY = "widgets"
    private val gson = Gson()

    /** 读取组件配置：返回按用户排序的全量组件，附带显隐标记 */
    fun load(context: Context? = null): List<Pair<HomepageWidget, Boolean>> {
        val prefs = preferences(context)
        val raw = prefs.getString(KEY, null) ?: return defaultConfigs()
        val saved = runCatching {
            gson.fromJson(raw, Array<WidgetConfig>::class.java).orEmpty().toList()
        }.getOrElse { return defaultConfigs() }
        val savedMap = saved.associateBy { it.id }
        // 以 allWidgets 为准合并，防止版本变更后出现未知组件或丢失组件
        return allWidgets.map { widget ->
            widget to (savedMap[widget.id]?.visible ?: true)
        }
    }

    /** 保存组件顺序与显隐配置 */
    fun save(context: Context?, configs: List<Pair<HomepageWidget, Boolean>>) {
        val payload = configs.map { (widget, visible) -> WidgetConfig(widget.id, visible) }
        preferences(context).edit()
            .putString(KEY, gson.toJson(payload))
            .apply()
    }

    /** 读取组件的 HTML 样式模板 */
    fun template(context: Context?, widgetId: String): String =
        preferences(context).getString(templateKey(widgetId), null).orEmpty()

    /** 保存组件的 HTML 样式模板 */
    fun saveTemplate(context: Context?, widgetId: String, html: String) {
        preferences(context).edit()
            .putString(templateKey(widgetId), html)
            .apply()
    }

    /**
     * 解析 HTML 样式模板中的样式参数。
     *
     * 仅支持以下属性（写在根节点上）：
     * - data-title="自定义标题"
     * - data-columns="3"
     */
    fun parseStyle(html: String): WidgetStyle {
        if (html.isBlank()) return WidgetStyle()
        val title = Regex("data-title\\s*=\\s*[\"']([^\"']+)[\"']")
            .find(html)?.groupValues?.getOrNull(1)
        val columns = Regex("data-columns\\s*=\\s*[\"'](\\d+)[\"']")
            .find(html)?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 6)
        return WidgetStyle(title, columns)
    }

    private fun templateKey(widgetId: String) = "homepage_widget_template_$widgetId"

    private fun defaultConfigs(): List<Pair<HomepageWidget, Boolean>> =
        allWidgets.map { it to true }

    private fun preferences(context: Context?) =
        (context ?: appCtx).getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
}
