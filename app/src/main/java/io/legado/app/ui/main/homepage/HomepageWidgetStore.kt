package io.legado.app.ui.main.homepage

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.gson.Gson
import io.legado.app.help.storage.BackupConfig
import splitties.init.appCtx
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

data class HomepageWidget(
    val id: String,
    val title: String,
)

data class HomepageWidgetMeta(
    val schemaVersion: Int = 1,
    val id: String = "",
    val title: String? = null,
    val columns: Int? = null,
    val params: Map<String, String> = emptyMap(),
    val updatedAt: Long = 0L,
    val sourcePresetId: String? = null,
)

data class HomepageWidgetFiles(
    val html: String = "",
    val css: String = "",
    val js: String = "",
    val meta: HomepageWidgetMeta = HomepageWidgetMeta(),
) {
    val hasCustomFiles: Boolean
        get() = html.isNotBlank() || css.isNotBlank() || js.isNotBlank()
}

data class HomepageWidgetHistoryEntry(
    val name: String,
    val timestamp: Long,
    val files: HomepageWidgetFiles,
)

object HomepageWidgetStore {

    var revision by mutableStateOf(0)
        private set

    const val MAX_FILE_BYTES = 512 * 1024
    const val MAX_TOTAL_BYTES = 1024 * 1024
    const val MAX_HISTORY = 5
    const val BACKUP_DIR_NAME = "homepage_widgets"

    val allWidgets: List<HomepageWidget> = listOf(
        HomepageWidget("shelf", "我的书架"),
        HomepageWidget("quick", "快捷入口"),
        HomepageWidget("recommend", "推荐榜单"),
    )

    data class WidgetConfig(
        val id: String,
        val visible: Boolean = true,
    )

    data class WidgetStyle(
        val title: String? = null,
        val columns: Int? = null,
    )

    private const val PREFERENCES_NAME = "homepage_widgets"
    private const val KEY = "widgets"
    private const val MIGRATED_KEY_PREFIX = "homepage_widget_migrated_"
    private val gson = Gson()
    private val lock = Any()

    private fun preferences(context: Context?) =
        (context ?: appCtx).getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun load(context: Context? = null): List<Pair<HomepageWidget, Boolean>> {
        val prefs = preferences(context)
        val raw = prefs.getString(KEY, null) ?: return defaultConfigs()
        val saved = runCatching {
            gson.fromJson(raw, Array<WidgetConfig>::class.java).orEmpty().toList()
        }.getOrElse { return defaultConfigs() }
        val savedMap = saved.associateBy { it.id }
        return allWidgets.map { widget ->
            widget to (savedMap[widget.id]?.visible ?: true)
        }
    }

    fun save(context: Context?, configs: List<Pair<HomepageWidget, Boolean>>) {
        val payload = configs.map { (widget, visible) -> WidgetConfig(widget.id, visible) }
        preferences(context).edit()
            .putString(KEY, gson.toJson(payload))
            .apply()
    }

    fun template(context: Context?, widgetId: String): String {
        if (widgetId !in allWidgets.map { it.id }) return ""
        val files = loadFiles(context, widgetId)
        if (files.html.isNotBlank()) return files.html
        return preferences(context).getString(templateKey(widgetId), null).orEmpty()
    }

    fun saveTemplate(context: Context?, widgetId: String, html: String) {
        if (widgetId !in allWidgets.map { it.id }) return
        val current = loadFiles(context, widgetId)
        val style = parseStyle(html)
        val meta = current.meta.copy(
            title = style.title ?: current.meta.title,
            columns = style.columns ?: current.meta.columns,
        )
        saveFiles(
            context,
            widgetId,
            current.copy(html = html, meta = meta),
        )
        preferences(context).edit()
            .putBoolean(MIGRATED_KEY_PREFIX + widgetId, true)
            .apply()
    }

    fun parseStyle(html: String): WidgetStyle {
        if (html.isBlank()) return WidgetStyle()
        val title = Regex("data-title\\s*=\\s*[\"']([^\"']+)[\"']")
            .find(html)?.groupValues?.getOrNull(1)
        val columns = Regex("data-columns\\s*=\\s*[\"'](\\d+)[\"']")
            .find(html)?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 6)
        return WidgetStyle(title, columns)
    }

    fun loadFiles(context: Context? = null, widgetId: String): HomepageWidgetFiles {
        if (widgetId !in allWidgets.map { it.id }) return HomepageWidgetFiles()
        synchronized(lock) {
            val ctx = context ?: appCtx
            val dir = widgetDir(ctx, widgetId)
            if (!dir.exists()) {
                migrateLegacy(ctx, widgetId, dir)
            }
            if (!dir.exists()) {
                return HomepageWidgetFiles(meta = HomepageWidgetMeta(id = widgetId))
            }
            return readFiles(dir, widgetId)
        }
    }

    fun saveFiles(
        context: Context? = null,
        widgetId: String,
        files: HomepageWidgetFiles,
    ): Result<HomepageWidgetMeta> = synchronized(lock) {
        if (widgetId !in allWidgets.map { it.id }) {
            return Result.failure(IllegalArgumentException("未知组件"))
        }
        validateSizes(files)?.let { return Result.failure(IllegalArgumentException(it)) }
        val ctx = context ?: appCtx
        val dir = widgetDir(ctx, widgetId)
        try {
            dir.mkdirs()
            val previous = if (dir.exists()) readFiles(dir, widgetId) else null
            val unchanged = previous != null &&
                previous.html == files.html &&
                previous.css == files.css &&
                previous.js == files.js &&
                previous.meta.title == files.meta.title &&
                previous.meta.columns == files.meta.columns &&
                previous.meta.params == files.meta.params
            if (previous != null && previous.hasCustomFiles && !unchanged) {
                snapshotHistory(dir, previous)
            }
            atomicWrite(File(dir, "index.html"), files.html.toByteArray(Charsets.UTF_8))
            atomicWrite(File(dir, "style.css"), files.css.toByteArray(Charsets.UTF_8))
            atomicWrite(File(dir, "app.js"), files.js.toByteArray(Charsets.UTF_8))
            val meta = files.meta.copy(
                schemaVersion = 1,
                id = widgetId,
                updatedAt = System.currentTimeMillis(),
            )
            atomicWrite(File(dir, "meta.json"), gson.toJson(meta).toByteArray(Charsets.UTF_8))
            pruneHistory(dir)
            preferences(ctx).edit()
                .putBoolean(MIGRATED_KEY_PREFIX + widgetId, true)
                .apply()
            revision++
            Result.success(meta)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun reset(context: Context? = null, widgetId: String) {
        if (widgetId !in allWidgets.map { it.id }) return
        synchronized(lock) {
            val ctx = context ?: appCtx
            val dir = widgetDir(ctx, widgetId)
            if (dir.exists()) dir.deleteRecursively()
            preferences(ctx).edit()
                .remove(templateKey(widgetId))
                .putBoolean(MIGRATED_KEY_PREFIX + widgetId, true)
                .apply()
            revision++
        }
    }

    fun listHistory(context: Context? = null, widgetId: String): List<HomepageWidgetHistoryEntry> {
        if (widgetId !in allWidgets.map { it.id }) return emptyList()
        synchronized(lock) {
            val ctx = context ?: appCtx
            val historyDir = File(widgetDir(ctx, widgetId), "history")
            val dirs = historyDir.listFiles()
                ?.filter { it.isDirectory }
                ?.sortedByDescending { it.name }
                .orEmpty()
            return dirs.map { dir ->
                val files = readFiles(dir, widgetId)
                val ts = dir.name.substringBefore('-').toLongOrNull() ?: 0L
                HomepageWidgetHistoryEntry(dir.name, ts, files)
            }
        }
    }

    fun rollback(
        context: Context? = null,
        widgetId: String,
        entryName: String,
    ): Result<HomepageWidgetMeta> {
        if (widgetId !in allWidgets.map { it.id }) {
            return Result.failure(IllegalArgumentException("未知组件"))
        }
        synchronized(lock) {
            val ctx = context ?: appCtx
            val historyDir = File(widgetDir(ctx, widgetId), "history")
            val target = File(historyDir, entryName)
            if (!target.isDirectory) {
                return Result.failure(IllegalArgumentException("历史版本不存在"))
            }
            val files = readFiles(target, widgetId)
            val current = loadFiles(ctx, widgetId)
            return saveFiles(
                ctx,
                widgetId,
                files.copy(meta = current.meta.copy(
                    title = files.meta.title ?: current.meta.title,
                    columns = files.meta.columns ?: current.meta.columns,
                )),
            )
        }
    }

    fun validateFiles(files: HomepageWidgetFiles): String? = validateSizes(files)

    private fun validateSizes(files: HomepageWidgetFiles): String? {
        val sizes = listOf(files.html, files.css, files.js).map { it.toByteArray(Charsets.UTF_8).size.toLong() }
        if (sizes.any { it > MAX_FILE_BYTES }) return "单个文件不能超过 512KB"
        if (sizes.sum() > MAX_TOTAL_BYTES) return "组件文件总大小不能超过 1MB"
        return null
    }

    private fun migrateLegacy(ctx: Context, widgetId: String, dir: File) {
        val prefs = preferences(ctx)
        if (prefs.getBoolean(MIGRATED_KEY_PREFIX + widgetId, false)) return
        val old = prefs.getString(templateKey(widgetId), null).orEmpty()
        if (old.isNotBlank()) {
            val style = parseStyle(old)
            dir.mkdirs()
            val meta = HomepageWidgetMeta(
                id = widgetId,
                title = style.title,
                columns = style.columns,
            )
            val migrated = runCatching {
                atomicWrite(File(dir, "meta.json"), gson.toJson(meta).toByteArray(Charsets.UTF_8))
            }.isSuccess
            if (migrated) revision++
        }
        prefs.edit()
            .putBoolean(MIGRATED_KEY_PREFIX + widgetId, true)
            .apply()
    }

    private fun readFiles(dir: File, widgetId: String): HomepageWidgetFiles {
        val html = readLimited(File(dir, "index.html"))
        val css = readLimited(File(dir, "style.css"))
        val js = readLimited(File(dir, "app.js"))
        val meta = readMeta(dir, widgetId)
        return HomepageWidgetFiles(html, css, js, meta)
    }

    private fun readMeta(dir: File, widgetId: String): HomepageWidgetMeta {
        val file = File(dir, "meta.json")
        if (!file.exists() || file.length() > MAX_FILE_BYTES) return HomepageWidgetMeta(id = widgetId)
        return runCatching {
            gson.fromJson(file.readText(Charsets.UTF_8), HomepageWidgetMeta::class.java)
        }.getOrNull()?.let {
            it.copy(
                schemaVersion = it.schemaVersion.coerceAtLeast(1),
                id = widgetId,
                columns = it.columns?.coerceIn(1, 6),
                params = it.params.orEmpty(),
            )
        } ?: HomepageWidgetMeta(id = widgetId)
    }

    private fun readLimited(file: File): String {
        if (!file.exists() || !file.isFile) return ""
        if (file.length() > MAX_FILE_BYTES) return ""
        return runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
    }

    private fun atomicWrite(file: File, bytes: ByteArray) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        FileOutputStream(tmp).use {
            it.write(bytes)
            it.fd.sync()
        }
        try {
            Files.move(
                tmp.toPath(),
                file.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: Exception) {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun snapshotHistory(dir: File, files: HomepageWidgetFiles) {
        val historyDir = File(dir, "history")
        historyDir.mkdirs()
        val timestamp = System.currentTimeMillis()
        var seq = 0
        while (File(historyDir, "$timestamp-$seq").exists()) seq++
        val target = File(historyDir, "$timestamp-$seq")
        target.mkdirs()
        atomicWrite(File(target, "index.html"), files.html.toByteArray(Charsets.UTF_8))
        atomicWrite(File(target, "style.css"), files.css.toByteArray(Charsets.UTF_8))
        atomicWrite(File(target, "app.js"), files.js.toByteArray(Charsets.UTF_8))
        atomicWrite(File(target, "meta.json"), gson.toJson(files.meta).toByteArray(Charsets.UTF_8))
        pruneHistory(dir)
    }

    private fun pruneHistory(dir: File) {
        val historyDir = File(dir, "history")
        val dirs = historyDir.listFiles()
            ?.filter { it.isDirectory }
            ?.sortedByDescending { it.name }
            .orEmpty()
        dirs.drop(MAX_HISTORY).forEach { runCatching { it.deleteRecursively() } }
    }

    private fun widgetDir(ctx: Context, widgetId: String): File =
        File(File(ctx.filesDir, BACKUP_DIR_NAME), widgetId)

    private fun templateKey(widgetId: String) = "homepage_widget_template_$widgetId"

    private fun defaultConfigs(): List<Pair<HomepageWidget, Boolean>> =
        allWidgets.map { it to true }
}
