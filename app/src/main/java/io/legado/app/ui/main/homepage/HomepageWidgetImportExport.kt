package io.legado.app.ui.main.homepage

import android.content.Context
import android.net.Uri
import com.google.gson.Gson
import org.jsoup.Jsoup
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object HomepageWidgetImportExport {

    private const val MAX_ARCHIVE_BYTES = 2 * 1024 * 1024
    private const val MAX_CONTENT_BYTES = 2 * 1024 * 1024
    private val gson = Gson()

    private val reservedPatterns = listOf(
        Regex("""window\.__HP\s*="""),
        Regex("""window\.__HP_update\s*="""),
        Regex("""window\.__HP_apply\s*="""),
        Regex("""window\.__HP_REPORT_ERROR__\s*="""),
        Regex("""window\.__HP_BOOT__\s*="""),
        Regex("""window\.Android\s*="""),
        Regex("""id\s*=\s*["']hp-root["']"""),
        Regex("""id\s*=\s*["']hp-user-css["']"""),
    )

    /** 拒绝覆盖运行时保留标识的模板，避免导入后静默破坏沙箱 */
    fun validateReservedMarkers(files: HomepageWidgetFiles): String? {
        val code = files.html + "\n" + files.css + "\n" + files.js
        return reservedPatterns.firstOrNull { it.containsMatchIn(code) }
            ?.let { "模板代码占用运行时保留标识：${it.pattern}" }
    }

    fun readUriBytes(context: Context, uri: Uri): Result<ByteArray> = runCatching {
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                if (total > MAX_ARCHIVE_BYTES) error("文件不能超过 2MB")
                out.write(buffer, 0, read)
            }
            out.toByteArray()
        } ?: error("无法读取文件")
        if (bytes.size > MAX_ARCHIVE_BYTES) error("文件不能超过 2MB")
        bytes
    }

    fun writeUriBytes(context: Context, uri: Uri, bytes: ByteArray): Result<Unit> = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            ?: error("无法写入文件")
    }

    fun parseHtml(content: String): Result<HomepageWidgetFiles> = runCatching {
        if (content.isBlank()) error("HTML 内容为空")
        if (content.toByteArray(Charsets.UTF_8).size > MAX_CONTENT_BYTES) error("HTML 文件不能超过 2MB")
        val doc = Jsoup.parse(content)
        val css = doc.select("style").joinToString("\n") { it.data() }
        val html = doc.body()?.html().orEmpty()
        val scripts = doc.select("script:not([src])")
        val js = scripts.joinToString("\n") { it.data() }
        HomepageWidgetFiles(html = html, css = css, js = js)
            .also { files ->
                HomepageWidgetStore.validateFiles(files)?.let { error(it) }
                validateReservedMarkers(files)?.let { error(it) }
            }
    }

    fun parseZip(bytes: ByteArray, widgetId: String): Result<HomepageWidgetFiles> = runCatching {
        if (bytes.size > MAX_ARCHIVE_BYTES) error("压缩包不能超过 2MB")
        val entries = linkedMapOf<String, String>()
        var total = 0
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                if (entry.isDirectory) continue
                val rawName = entry.name.replace('\\', '/')
                if (rawName.startsWith("/") || rawName.contains("..") || rawName.contains(":")) {
                    error("压缩包包含非法路径")
                }
                val name = rawName.substringAfterLast('/')
                if (name !in setOf("index.html", "style.css", "app.js", "meta.json")) continue
                if (name in entries) error("压缩包包含重复文件")
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var entrySize = 0
                while (true) {
                    val read = zis.read(buffer)
                    if (read <= 0) break
                    entrySize += read
                    total += read
                    if (entrySize > HomepageWidgetStore.MAX_FILE_BYTES) error("单个文件不能超过 512KB")
                    if (total > MAX_ARCHIVE_BYTES) error("解压后总大小不能超过 2MB")
                    out.write(buffer, 0, read)
                }
                entries[name] = out.toByteArray().toString(Charsets.UTF_8)
            }
        }
        val html = entries["index.html"].orEmpty()
        val css = entries["style.css"].orEmpty()
        val js = entries["app.js"].orEmpty()
        val meta = entries["meta.json"]?.let { raw ->
            runCatching { gson.fromJson(raw, HomepageWidgetMeta::class.java) }.getOrNull()
        }?.copy(id = widgetId) ?: HomepageWidgetMeta(id = widgetId)
        HomepageWidgetFiles(html, css, js, meta).also {
            HomepageWidgetStore.validateFiles(it)?.let { message -> error(message) }
            validateReservedMarkers(it)?.let { message -> error(message) }
        }
    }

    fun buildExportHtml(files: HomepageWidgetFiles): ByteArray =
        HomepageWidgetHtmlBuilder.buildStandalone(files).toByteArray(Charsets.UTF_8)

    fun buildExportZip(files: HomepageWidgetFiles, meta: HomepageWidgetMeta): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            fun put(name: String, content: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            put("index.html", files.html)
            put("style.css", files.css)
            put("app.js", files.js)
            put("meta.json", gson.toJson(meta))
        }
        return out.toByteArray()
    }
}
