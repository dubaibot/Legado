package io.legado.app.ui.main.homepage

import android.content.Context
import io.legado.app.data.video.SourceType
import io.legado.app.data.video.VideoSourceRegistry
import org.json.JSONArray
import org.json.JSONObject
import splitties.init.appCtx

/** Management metadata is separate from imported source files. */
object HomeSourceManagementStore {
    data class Source(
        val id: String,
        val name: String,
        val type: String,
        val enabled: Boolean = true,
    ) {
        val key: String get() = "$type:$id"
        val deletionKey: String get() = key
    }

    data class Groups(
        val names: List<String> = emptyList(),
        val assignments: Map<String, String> = emptyMap(),
    )

    private val preferences get() = appCtx.getSharedPreferences("homepage_source_management", Context.MODE_PRIVATE)

    fun sources(): List<Source> {
        val visible = VideoSourceRegistry.listSources()
            .filter { it.id != "test_video" }
            .map {
                Source(it.id, it.name, it.type.name, isEnabled("${it.type.name}:${it.id}"))
            }
        return visible.sortedBy { source ->
            val orderedKeys = JSONArray(preferences.getString("order:PY", null) ?: "[]")
            (0 until orderedKeys.length()).indexOfFirst { orderedKeys.getString(it) == source.key }
                .takeIf { it >= 0 } ?: Int.MAX_VALUE
        }
    }

    fun isEnabled(key: String): Boolean = preferences.getBoolean("enabled:$key", true)

    @Synchronized
    fun setEnabled(key: String, enabled: Boolean) {
        check(preferences.edit().putBoolean("enabled:$key", enabled).commit()) { "启用状态保存失败，请重试" }
    }

    @Synchronized
    fun saveOrder(type: String, keys: List<String>) {
        check(preferences.edit().putString("order:PY", JSONArray(keys).toString()).commit()) {
            "源顺序保存失败，请重试"
        }
    }

    fun groups(type: String? = null): Groups {
        val root = JSONObject(preferences.getString("groups", null) ?: "{}")
        val names = root.optJSONArray("names") ?: JSONArray()
        val assignments = root.optJSONObject("assignments") ?: JSONObject()
        val mapping = assignments.keys().asSequence().associateWith { assignments.getString(it) }
        val scopedNames = type?.let { preferences.getString("group_names:$it", null) }
        val visibleNames = when {
            type == null -> (0 until names.length()).map { names.getString(it) } +
                JSONArray(preferences.getString("group_names:PY", null) ?: "[]").let { scoped ->
                    (0 until scoped.length()).map { scoped.getString(it) }
                }
            scopedNames != null -> JSONArray(scopedNames).let { scoped ->
                (0 until scoped.length()).map { scoped.getString(it) }
            }
            else -> mapping.values.toList()
        }
        return Groups((visibleNames + mapping.values).distinct(), mapping)
    }

    @Synchronized
    fun saveGroups(groups: Groups, type: String? = null) {
        val names = groups.names
        val root = JSONObject().put("names", JSONArray(names))
            .put("assignments", JSONObject(groups.assignments))
        val editor = preferences.edit().putString("groups", root.toString())
        if (type != null) editor.putString("group_names:$type", JSONArray(groups.names).toString())
        check(editor.commit()) { "分组保存失败，请重试" }
    }

    fun affected(source: Source, sources: List<Source>): List<Source> =
        sources.filter { it.key == source.key }

    @Synchronized
    fun delete(source: Source, confirmed: List<Source> = listOf(source)) {
        val current = sources()
        val actual = affected(source, current)
        check(actual.map { it.key }.toSet() == confirmed.map { it.key }.toSet() && actual.size == 1) {
            "源列表已变化，请重新确认删除范围"
        }
        check(source.type == SourceType.PY.name) { "不支持的源类型" }
        val success = VideoSourceRegistry.deleteSource(
            VideoSourceRegistry.SourceInfo(source.id, source.name, SourceType.PY)
        )
        check(success) { "删除失败，请重试" }
        check(sources().none { it.deletionKey == source.deletionKey }) { "源文件删除未完成，请检查存储权限后重试" }
        actual.forEach { VideoSourceRegistry.invalidateSource(it.id) }
        check(preferences.edit().remove("enabled:${source.key}").commit()) { "启用状态清理失败" }
        val groups = groups()
        saveGroups(groups.copy(assignments = groups.assignments - actual.map { it.key }.toSet()))
    }
}
