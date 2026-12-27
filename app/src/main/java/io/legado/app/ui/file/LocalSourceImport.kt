package io.legado.app.ui.file

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.RssSource
import io.legado.app.ui.main.homepage.ImportSourceDraft
import io.legado.app.ui.main.homepage.buildPyDraft
import io.legado.app.utils.GSON
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 本地书源 / 订阅源 / py 源统一导入预处理，解析后回弹一次确认弹窗 */
object LocalSourceImport {

    val allowExtensions = arrayOf("txt", "json", "py")

    data class Prepared(
        val contents: List<String> = emptyList(),
        val sourceCount: Int = 0,
        val failedCount: Int = 0,
        val pyDrafts: List<ImportSourceDraft> = emptyList(),
    ) {
        val totalCount: Int get() = sourceCount + pyDrafts.size
    }

    suspend fun prepareUris(context: Context, uris: List<Uri>): Prepared =
        withContext(Dispatchers.IO) {
            var sourceCount = 0
            var failedCount = 0
            var draftKey = 0
            val contents = ArrayList<String>()
            val pyDrafts = ArrayList<ImportSourceDraft>()

            uris.distinct().forEach { uri ->
                runCatching {
                    val name = displayName(context, uri)
                    val content = context.contentResolver.openInputStream(uri)?.use {
                        it.readBytes().toString(Charsets.UTF_8)
                    }.orEmpty()
                    if (isPy(name, content)) {
                        val pluginId = name.substringBeforeLast('.')
                            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                            .ifBlank { "plugin" }
                        pyDrafts.add(buildPyDraft(content, pluginId, "", draftKey++))
                    } else {
                        val parsed = parseSources(content)
                        val count = parsed.first.size + parsed.second.size
                        if (count == 0) {
                            failedCount++
                        } else {
                            contents.add(content)
                            sourceCount += count
                        }
                    }
                }.onFailure {
                    failedCount++
                }
            }
            Prepared(contents, sourceCount, failedCount, pyDrafts)
        }

    private fun displayName(context: Context, uri: Uri): String = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()?.takeIf { it.isNotBlank() }
        ?: uri.lastPathSegment?.substringAfterLast('/') ?: "imported"

    private fun isPy(name: String, content: String): Boolean {
        if (name.endsWith(".py", ignoreCase = true)) return true
        if (content.isBlank()) return false
        val head = content.trimStart().removePrefix("\uFEFF").take(200)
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
