/**
 * 首页快捷入口源选择存储
 *
 * 文件作用：持久化用户从书源/订阅源/py源列表中勾选的源，以卡片形式显示在首页快捷入口。
 * 存储格式：私有 SharedPreferences 中的 JSON 数组。
 */
package io.legado.app.ui.main.homepage

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.gson.Gson
import splitties.init.appCtx
import java.io.File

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
    const val ICON_DIR_NAME = "homepage_quick_icons"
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

    /** 快捷入口自定义图标存放目录（不主动创建） */
    fun iconDir(context: Context? = null): File =
        File((context ?: appCtx).filesDir, ICON_DIR_NAME)

    /**
     * 把外部选择的图标复制进应用私有目录，返回持久有效的 file:// 路径。
     * 相比直接保存 content:// Uri，避免权限过期、重装或跨设备恢复后图标失效。
     */
    fun importIcon(context: Context? = null, sourceUri: Uri, oldIconUri: String? = null): String? {
        val ctx = context ?: appCtx
        val resolver = ctx.contentResolver
        runCatching {
            resolver.takePersistableUriPermission(sourceUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val ext = when (resolver.getType(sourceUri)?.substringAfterLast("/", "")?.lowercase()) {
            "png" -> "png"
            "jpeg", "jpg" -> "jpg"
            "webp" -> "webp"
            "gif" -> "gif"
            "svg" -> "svg"
            else -> "png"
        }
        val dir = iconDir(ctx).apply { mkdirs() }
        val target = File(dir, "icon_${System.currentTimeMillis()}_${(sourceUri.toString().hashCode() and 0x7fffffff).toString(16)}.$ext")
        return try {
            resolver.openInputStream(sourceUri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            if (!target.exists() || target.length() <= 0L) {
                runCatching { target.delete() }
                return null
            }
            if (!oldIconUri.isNullOrBlank()) {
                val oldFile = localIconFile(ctx, oldIconUri)
                if (oldFile != null && oldFile.parentFile == dir) {
                    runCatching { oldFile.delete() }
                }
            }
            Uri.fromFile(target).toString()
        } catch (_: Exception) {
            runCatching { target.delete() }
            null
        }
    }

    /** 解析本地图标文件；支持 file:// Uri、绝对路径或备份内的纯文件名 */
    fun localIconFile(context: Context? = null, iconUri: String?): File? {
        if (iconUri.isNullOrBlank() || iconUri.startsWith("content://")) return null
        val file = when {
            iconUri.startsWith("file:") -> {
                val path = Uri.parse(iconUri).path ?: return null
                File(path)
            }
            iconUri.startsWith("/") -> File(iconUri)
            !iconUri.contains("/") -> File(iconDir(context), iconUri)
            else -> return null
        }
        return if (file.isFile) file else null
    }

    private fun preferences(context: Context?) =
        (context ?: appCtx).getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
}
