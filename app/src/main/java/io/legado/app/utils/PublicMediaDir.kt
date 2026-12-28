package io.legado.app.utils

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File

/**
 * 公共存储标准目录（Pictures、DCIM、Download 等）的图片写入工具。
 *
 * Android 11+ 在未授予「所有文件访问」时，应用无法直接用 File API 在其它应用创建的公共子目录里建文件
 * （典型现象：输入 /storage/emulated/0/Pictures/某目录 提示目录无效或保存失败），
 * 但 MediaStore 允许按 relative_path 写入任意已存在的公共子目录并自动创建缺失的层级。
 */
object PublicMediaDir {

    private val standardDirs = setOf(
        "Pictures", "DCIM", "Download", "Documents", "Movies", "Music",
        "Alarms", "Notifications", "Podcasts", "Ringtones", "Audiobooks", "Screenshots",
    )

    /** 目录位于公共存储标准目录下时返回相对路径（如 Pictures/本地图集），否则返回 null */
    fun relativePath(dir: File): String? {
        val primary = Environment.getExternalStorageDirectory()
        return runCatching { relativeTo(primary, dir) }.getOrNull()
            ?: runCatching { relativeTo(File("/storage/emulated/0"), dir) }.getOrNull()
    }

    private fun relativeTo(root: File, dir: File): String? {
        val rootPath = root.canonicalPath.trimEnd('/')
        val dirPath = dir.canonicalPath.trimEnd('/')
        if (dirPath == rootPath) return null
        if (!dirPath.startsWith("$rootPath/")) return null
        val rel = dirPath.removePrefix("$rootPath/")
        if (rel.split('/').any { it.isEmpty() || it == ".." || it == "." }) return null
        if (rel.substringBefore('/') !in standardDirs) return null
        return rel
    }

    /**
     * 通过 MediaStore 把图片写入公共标准目录（目录不存在时由系统自动创建）。
     * 仅 Android 10+ 且目录位于标准目录下时可用，其它情况返回 false 交回给调用方回退。
     */
    fun writeImage(context: Context, dir: File, fileName: String, bytes: ByteArray): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val relative = relativePath(dir) ?: return false
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, relative)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = runCatching {
            resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        }.getOrNull() ?: return false
        val ok = runCatching {
            resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return@runCatching false
            true
        }.getOrDefault(false)
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        runCatching { resolver.update(uri, values, null, null) }
        if (!ok) runCatching { resolver.delete(uri, null, null) }
        return ok
    }
}
