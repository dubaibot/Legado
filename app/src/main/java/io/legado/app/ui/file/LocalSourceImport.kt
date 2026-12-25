package io.legado.app.ui.file

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.RssSource
import io.legado.app.help.python.PyLoader
import io.legado.app.help.source.SourceHelp
import io.legado.app.utils.GSON
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 本地书源 / 订阅源 / py 源统一导入，直接入库，不再回弹解析草稿 */
object LocalSourceImport {

    val allowExtensions = arrayOf("txt", "json", "py")

    data class ImportedSource(
        val type: String,
        val key: String,
        val name: String,
    )

    data class Summary(
        val bookCount: Int = 0,
        val rssCount: Int = 0,
        val pyCount: Int = 0,
        val failedCount: Int = 0,
        val imported: List<ImportedSource> = emptyList(),
    ) {
        val total: Int get() = bookCount + rssCount + pyCount

        fun message(): String = if (total == 0) {
            if (failedCount > 0) "导入失败：$failedCount 个文件无法识别" else "未选择有效文件"
        } else if (failedCount == 0) {
            "导入成功 $total 个源（书源 $bookCount / 订阅源 $rssCount / py 源 $pyCount）"
        } else {
            "导入成功 $total 个源，失败 $failedCount 个"
        }
    }

    suspend fun importUris(context: Context, uris: List<Uri>): Summary = withContext(Dispatchers.IO) {
        var bookCount = 0
        var rssCount = 0
        var pyCount = 0
        var failedCount = 0
        val books = ArrayList<BookSource>()
        val rssSources = ArrayList<RssSource>()
        val imported = ArrayList<ImportedSource>()

        uris.distinct().forEach { uri ->
            runCatching {
                val name = displayName(context, uri)
                val content = context.contentResolver.openInputStream(uri)?.use {
                    it.readBytes().toString(Charsets.UTF_8)
                }.orEmpty()
                if (isPy(name, content)) {
                    if (PyLoader.installFromUri(uri, name)) {
                        pyCount++
                        imported.add(ImportedSource("py", pyPluginId(uri, name), name))
                    } else {
                        failedCount++
                    }
                } else {
                    val parsed = parseSources(content)
                    books.addAll(parsed.first)
                    rssSources.addAll(parsed.second)
                    if (parsed.first.isEmpty() && parsed.second.isEmpty()) failedCount++
                }
            }.onFailure {
                failedCount++
            }
        }
        if (books.isNotEmpty()) {
            runCatching { SourceHelp.insertBookSource(*books.toTypedArray()) }
                .onSuccess {
                    bookCount += books.size
                    imported.addAll(books.map {
                        ImportedSource("book", "BOOK:${it.bookSourceUrl}", it.bookSourceName)
                    })
                }
                .onFailure { failedCount += books.size }
        }
        if (rssSources.isNotEmpty()) {
            runCatching { SourceHelp.insertRssSource(*rssSources.toTypedArray()) }
                .onSuccess {
                    rssCount += rssSources.size
                    imported.addAll(rssSources.map {
                        ImportedSource("rss", "RSS:${it.sourceUrl}", it.sourceName)
                    })
                }
                .onFailure { failedCount += rssSources.size }
        }
        Summary(bookCount, rssCount, pyCount, failedCount, imported)
    }

    private fun pyPluginId(uri: Uri, displayName: String): String {
        val name = uri.lastPathSegment?.substringAfterLast('/')
            ?: displayName.ifBlank { "plugin.py" }
        return name.substringBeforeLast('.').ifBlank { "plugin" }
    }

    private fun displayName(context: Context, uri: Uri): String = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()?.takeIf { it.isNotBlank() }
        ?: uri.lastPathSegment?.substringAfterLast('/') ?: "imported"

    private fun isPy(name: String, content: String): Boolean {
        if (name.endsWith(".py", ignoreCase = true)) return true
        if (content.isBlank()) return false
        val head = content.trimStart().take(200)
        return head.startsWith("#!") || head.contains("def ") || head.contains("import ") ||
            head.contains("class ") || head.contains("@app")
    }

    private fun parseSources(content: String): Pair<List<BookSource>, List<RssSource>> {
        val text = content.trim().removePrefix("\uFEFF")
        if (text.isBlank()) return emptyList<BookSource>() to emptyList()
        val element = runCatching { JsonParser.parseString(text) }.getOrNull()
            ?: return emptyList<BookSource>() to emptyList()
        val objects = when (element) {
            is JsonArray -> element.filterIsInstance<JsonObject>()
            is JsonObject -> listOf(element)
            else -> emptyList()
        }
        val books = ArrayList<BookSource>()
        val rssSources = ArrayList<RssSource>()
        objects.forEach { obj ->
            when {
                obj.has("bookSourceUrl") -> runCatching { GSON.fromJson(obj, BookSource::class.java) }
                    .getOrNull()?.let { books.add(it) }

                obj.has("sourceUrl") -> runCatching { GSON.fromJson(obj, RssSource::class.java) }
                    .getOrNull()?.let { rssSources.add(it) }
            }
        }
        return books to rssSources
    }
}
