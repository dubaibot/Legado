/**
 * 首页相关数据备份辅助
 *
 * 文件作用：打包与恢复首页组件代码目录、py 插件目录、首页快捷入口与推荐设置。
 */
package io.legado.app.help.storage

import android.net.Uri
import android.util.Base64
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.legado.app.help.python.PyLoader
import io.legado.app.ui.main.homepage.HomepageQuickSourceStore
import io.legado.app.ui.main.homepage.HomepageWidgetStore
import io.legado.app.utils.GSON
import io.legado.app.utils.defaultSharedPreferences
import splitties.init.appCtx
import java.io.File

object HomepageBackupHelper {

    const val WIDGETS_DIR_NAME = HomepageWidgetStore.BACKUP_DIR_NAME
    const val PLUGINS_DIR_NAME = "plugins"
    const val QUICK_SOURCES_FILE_NAME = "homepage_quick_sources.json"
    const val SEARCH_HOT_FILE_NAME = "search_hot.json"

    private val SEARCH_HOT_KEYS = listOf(
        "search_hot_selections",
        "search_hot_initialized",
        "search_hot_source_order",
        "search_hot_address_order",
    )

    private fun widgetDir(): File = File(appCtx.filesDir, WIDGETS_DIR_NAME)

    private fun pluginsDir(): File = File(appCtx.filesDir, PLUGINS_DIR_NAME)

    fun widgetCount(): Int = HomepageWidgetStore.allWidgets.count {
        HomepageWidgetStore.loadFiles(appCtx, it.id).hasCustomFiles
    }

    fun pluginCount(): Int = pluginsDir().listFiles()?.count { it.isDirectory } ?: 0

    fun widgetSize(): Long = dirSize(widgetDir())

    fun pluginsSize(): Long = dirSize(pluginsDir())

    fun quickSourcesSize(): Long =
        quickSourcesPayload().toByteArray(Charsets.UTF_8).size.toLong()

    fun searchHotSize(): Long = GSON.toJson(searchHotPayload()).length.toLong()

    fun stageWidgets(targetRoot: File) {
        copyDirectory(widgetDir(), File(targetRoot, WIDGETS_DIR_NAME))
    }

    fun stagePlugins(targetRoot: File) {
        copyDirectory(pluginsDir(), File(targetRoot, PLUGINS_DIR_NAME))
    }

    fun stageQuickSources(targetRoot: File) {
        val file = File(targetRoot, QUICK_SOURCES_FILE_NAME)
        file.parentFile?.mkdirs()
        file.writeText(quickSourcesPayload())
    }

    /**
     * 打包快捷入口源列表与自定义图标图片（Base64 内嵌）。
     * iconUri 在包内写为纯文件名，避免跨设备 / 不同应用包名下绝对路径失效。
     */
    private fun quickSourcesPayload(): String {
        val icons = JsonObject()
        val sources = HomepageQuickSourceStore.load(appCtx).map { source ->
            val iconFile = HomepageQuickSourceStore.localIconFile(appCtx, source.iconUri)
            if (iconFile != null) {
                val safeName = File(iconFile.name).name
                val encoded = runCatching {
                    Base64.encodeToString(iconFile.readBytes(), Base64.NO_WRAP)
                }.getOrNull()
                if (!encoded.isNullOrBlank()) {
                    icons.addProperty(safeName, encoded)
                    source.copy(iconUri = safeName)
                } else source
            } else source
        }
        return JsonObject().apply {
            add("sources", GSON.toJsonTree(sources))
            add("icons", icons)
        }.toString()
    }

    fun stageSearchHot(targetRoot: File) {
        val file = File(targetRoot, SEARCH_HOT_FILE_NAME)
        file.parentFile?.mkdirs()
        file.writeText(GSON.toJson(searchHotPayload()))
    }

    fun restoreWidgets(backupRoot: File) {
        restoreDirectory(File(backupRoot, WIDGETS_DIR_NAME), widgetDir())
    }

    fun restorePlugins(backupRoot: File) {
        if (restoreDirectory(File(backupRoot, PLUGINS_DIR_NAME), pluginsDir())) {
            runCatching { PyLoader.reload() }
        }
    }

    fun restoreQuickSources(backupRoot: File) {
        val file = File(backupRoot, QUICK_SOURCES_FILE_NAME)
        if (!file.exists()) return
        val root = runCatching { JsonParser.parseString(file.readText()) }.getOrNull() ?: return
        val array: JsonArray
        val iconsObj: JsonObject?
        if (root.isJsonArray) {
            // 兼容旧版仅含源数组、无内嵌图标的备份
            array = root.asJsonArray
            iconsObj = null
        } else if (root.isJsonObject) {
            val obj = root.asJsonObject
            array = runCatching { obj.getAsJsonArray("sources") }.getOrNull() ?: return
            iconsObj = runCatching { obj.getAsJsonObject("icons") }.getOrNull()
        } else return

        val restoredIcons = mutableMapOf<String, File>()
        if (iconsObj != null) {
            val dir = HomepageQuickSourceStore.iconDir(appCtx).apply { mkdirs() }
            iconsObj.entrySet().forEach { (rawName, element) ->
                val safeName = File(rawName).name
                if (safeName.isBlank() || safeName != rawName || !element.isJsonPrimitive) return@forEach
                val bytes = runCatching {
                    Base64.decode(element.asString, Base64.DEFAULT)
                }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return@forEach
                runCatching {
                    val target = File(dir, safeName)
                    target.writeBytes(bytes)
                    restoredIcons[safeName] = target
                }
            }
        }

        val list = array.mapNotNull { element ->
            runCatching {
                val obj = element.asJsonObject
                val type = obj.get("type")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
                val key = obj.get("key")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
                val name = obj.get("name")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
                if (type.isBlank() || key.isBlank()) {
                    null
                } else {
                    val rawIcon = obj.get("iconUri")?.takeIf { it.isJsonPrimitive }?.asString
                        ?.takeIf { it.isNotBlank() }
                    val iconName = rawIcon?.let {
                        runCatching { Uri.parse(it).lastPathSegment }.getOrNull() ?: it.substringAfterLast('/')
                    }?.let { File(it).name }
                    val resolvedIcon = iconName?.let { f -> restoredIcons[f]?.let { Uri.fromFile(it).toString() } } ?: rawIcon
                    HomepageQuickSourceStore.QuickSource(
                        type = type,
                        key = key,
                        name = name,
                        iconUri = resolvedIcon,
                    )
                }
            }.getOrNull()
        }
        HomepageQuickSourceStore.save(appCtx, list)
    }

    fun restoreSearchHot(backupRoot: File) {
        val file = File(backupRoot, SEARCH_HOT_FILE_NAME)
        if (!file.exists()) return
        val obj = runCatching {
            JsonParser.parseString(file.readText()).asJsonObject
        }.getOrNull() ?: return
        val edit = appCtx.defaultSharedPreferences.edit()
        SEARCH_HOT_KEYS.forEach { key ->
            val primitive = obj.get(key)?.takeIf { it.isJsonPrimitive }?.asJsonPrimitive ?: return@forEach
            when {
                primitive.isBoolean -> edit.putBoolean(key, primitive.asBoolean)
                primitive.isString -> edit.putString(key, primitive.asString)
            }
        }
        edit.apply()
    }

    private fun searchHotPayload(): Map<String, Any> {
        val all = appCtx.defaultSharedPreferences.all
        val payload = linkedMapOf<String, Any>()
        SEARCH_HOT_KEYS.forEach { key ->
            when (val value = all[key]) {
                is String -> payload[key] = value
                is Boolean -> payload[key] = value
            }
        }
        return payload
    }

    private fun dirSize(dir: File): Long =
        if (dir.exists()) dir.walkTopDown().filter { it.isFile }.sumOf { it.length() } else 0L

    private fun copyDirectory(source: File, target: File) {
        if (!source.exists() || !source.isDirectory) return
        runCatching {
            if (target.exists()) target.deleteRecursively()
            source.copyRecursively(target, overwrite = true)
        }
    }

    private fun restoreDirectory(source: File, target: File): Boolean {
        if (!source.exists() || !source.isDirectory) return false
        return runCatching {
            if (target.exists()) target.deleteRecursively()
            target.mkdirs()
            source.copyRecursively(target, overwrite = true)
            true
        }.getOrDefault(false)
    }
}
