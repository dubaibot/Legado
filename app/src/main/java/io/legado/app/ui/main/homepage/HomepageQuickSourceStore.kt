/**
 * 首页快捷入口源选择存储
 *
 * 文件作用：持久化用户从书源/订阅源/py源列表中勾选的源，以卡片形式显示在首页快捷入口。
 * 存储格式：私有 SharedPreferences 中的 JSON 数组。
 */
package io.legado.app.ui.main.homepage

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.gson.Gson
import splitties.init.appCtx

object HomepageQuickSourceStore {

    var revision by mutableStateOf(0)
        private set

    /**
     * 快捷入口中选中的一个源
     *
     * @property type 源类型："book"=书源, "rss"=订阅源, "py"=py源
     * @property key 源标识（书源/订阅源为 sourceUrl，py源为 sourceId）
     * @property name 显示名称
     */
    data class QuickSource(
        val type: String,
        val key: String,
        val name: String,
        val iconUri: String? = null,
    )

    fun identity(source: QuickSource): String = "${source.type}:${source.key}"

    const val PREFERENCES_NAME = "homepage_quick_sources"
    private const val KEY = "sources"
    private val gson = Gson()

    /** 读取已选源列表 */
    fun load(context: Context? = null): List<QuickSource> {
        val raw = preferences(context).getString(KEY, null) ?: return emptyList()
        return runCatching {
            gson.fromJson(raw, Array<QuickSource>::class.java).orEmpty().toList()
        }.getOrDefault(emptyList())
    }

    /** 保存已选源列表 */
    fun save(context: Context?, sources: List<QuickSource>) {
        preferences(context).edit()
            .putString(KEY, gson.toJson(sources))
            .apply()
        revision++
    }

    private fun preferences(context: Context?) =
        (context ?: appCtx).getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
}
