package io.legado.app.model.localBook

import androidx.core.net.toUri
import io.legado.app.constant.BookType
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.help.book.isLocal
import io.legado.app.utils.FileDoc
import io.legado.app.utils.GSON
import io.legado.app.utils.list
import java.util.concurrent.ConcurrentHashMap

object LocalMediaDirectory {
    private const val MARKER = "localMediaDirectory"
    private const val MARKER_FLAT = "1"
    private const val MARKER_NESTED = "2"
    private const val ROOT_CHAPTER_TITLE = "根目录图片"
    private const val CACHE_TTL_MS = 30_000L

    private data class DirectoryEntry(
        val children: List<FileDoc>,
        val timestamp: Long,
    )

    private val listCache = ConcurrentHashMap<String, DirectoryEntry>()

    data class Discovery(
        val nested: Boolean,
        val media: List<FileDoc>,
        val directories: List<FileDoc>,
        val rootImages: Boolean = false,
    )

    fun clearCache() {
        listCache.clear()
    }

    private fun listCached(directory: FileDoc): List<FileDoc> {
        val key = directory.uri.toString()
        val now = System.currentTimeMillis()
        listCache[key]?.takeIf { now - it.timestamp < CACHE_TTL_MS }?.let { return it.children }
        val children = requireNotNull(directory.list()) { "无法读取目录，请重新授权" }
        listCache[key] = DirectoryEntry(children, now)
        return children
    }

    fun isDirectory(book: Book): Boolean {
        val marker = book.getVariable(MARKER)
        return book.isLocal && (marker == MARKER_FLAT || marker == MARKER_NESTED)
    }

    fun isNested(book: Book): Boolean =
        book.isLocal && book.getVariable(MARKER) == MARKER_NESTED

    fun mark(book: Book, nested: Boolean = false) {
        // Drafts must not call putVariable: it also updates the persisted big-variable store.
        book.variableMap[MARKER] = if (nested) MARKER_NESTED else MARKER_FLAT
        book.variable = GSON.toJson(book.variableMap)
    }

    fun directories(directory: FileDoc): List<FileDoc> = listCached(directory)
        .filter { it.isDir && it.name.isNotBlank() }
        .sortedWith(compareBy(LocalMediaNames.comparator) { it.name })

    fun files(directory: FileDoc): List<FileDoc> = listCached(directory)
        .filter { !it.isDir && LocalMediaNames.kind(it.name) != null }
        .sortedWith(compareBy(LocalMediaNames.comparator) { it.name })

    fun discover(directory: FileDoc): Discovery {
        val flatMedia = files(directory)
        val nestedDirectories = directories(directory).filter { dir ->
            files(dir).any { LocalMediaNames.kind(it.name) == LocalMediaNames.Kind.IMAGE }
        }
        if (nestedDirectories.isNotEmpty()) {
            val rootImages = flatMedia.any {
                LocalMediaNames.kind(it.name) == LocalMediaNames.Kind.IMAGE
            }
            return Discovery(true, emptyList(), nestedDirectories, rootImages)
        }
        return Discovery(false, flatMedia, emptyList())
    }

    fun files(book: Book, kind: LocalMediaNames.Kind? = null): List<FileDoc> {
        val uri = book.bookUrl.toUri()
        // Keep the document ID of nested SAF directories; fromTreeUri resolves the tree root.
        val directory = FileDoc(book.originName, true, 0, 0, uri)
        val selectedKind = kind ?: if (book.type and BookType.video != 0) LocalMediaNames.Kind.VIDEO else LocalMediaNames.Kind.IMAGE
        if (isNested(book) && selectedKind == LocalMediaNames.Kind.IMAGE) {
            val result = directories(directory).filter { dir ->
                files(dir).any { LocalMediaNames.kind(it.name) == LocalMediaNames.Kind.IMAGE }
            }.toMutableList()
            if (files(directory).any {
                    LocalMediaNames.kind(it.name) == LocalMediaNames.Kind.IMAGE
                }) {
                result.add(FileDoc(ROOT_CHAPTER_TITLE, true, 0, 0, uri))
            }
            return result
        }
        return files(directory).filter { LocalMediaNames.kind(it.name) == selectedKind }
    }

    fun cover(book: Book): String? {
        val kind = if (book.type and BookType.video != 0) LocalMediaNames.Kind.VIDEO else LocalMediaNames.Kind.IMAGE
        val items = files(book, kind)
        if (items.isEmpty()) return null
        if (isNested(book) && kind == LocalMediaNames.Kind.IMAGE) {
            items.forEach { dir ->
                files(dir).firstOrNull { LocalMediaNames.kind(it.name) == LocalMediaNames.Kind.IMAGE }
                    ?.let { return it.uri.toString() }
            }
            return null
        }
        return items.first().uri.toString()
    }

    fun contentSrc(book: Book, chapter: BookChapter): List<String> {
        if (!isNested(book)) return listOf(chapter.url)
        // Rebuild with the child document URI so list() keeps the SAF tree document ID.
        val directory = FileDoc(chapter.title, true, 0, 0, chapter.url.toUri())
        return files(directory)
            .filter { LocalMediaNames.kind(it.name) == LocalMediaNames.Kind.IMAGE }
            .map { it.uri.toString() }
    }

    fun chapters(book: Book, files: List<FileDoc> = files(book)): ArrayList<BookChapter> =
        files.mapIndexedTo(arrayListOf()) { index, file ->
            BookChapter(
                url = file.uri.toString(), title = file.name, bookUrl = book.bookUrl,
                baseUrl = book.bookUrl, index = index
            )
        }
}
