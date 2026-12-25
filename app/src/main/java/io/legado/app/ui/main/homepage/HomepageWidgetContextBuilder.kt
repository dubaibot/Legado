package io.legado.app.ui.main.homepage

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import io.legado.app.data.entities.SearchBook
import io.legado.app.ui.book.search.SearchHotViewModel

data class HomepageWidgetTheme(
    val isNight: Boolean,
    val primary: Color,
    val onPrimary: Color,
    val background: Color,
    val surface: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val surfaceVariant: Color,
)

data class HomepageWidgetLayout(
    val widthDp: Int,
    val screenWidthDp: Int,
    val fontScale: Float,
    val isLandscape: Boolean,
)

object HomepageWidgetContextBuilder {

    private val allowedQuickTypes = setOf("book", "rss", "py")

    fun buildJson(
        widgetId: String,
        meta: HomepageWidgetMeta,
        shelfBooks: List<SearchBook>,
        recentBooks: List<SearchBook>,
        quickSources: List<HomepageQuickSourceStore.QuickSource>,
        hotViewModel: SearchHotViewModel?,
        theme: HomepageWidgetTheme,
        layout: HomepageWidgetLayout,
        resourceUrl: (String) -> String = { it },
    ): String {
        val root = JsonObject()
        root.addProperty("widgetId", widgetId)

        root.add("widget", JsonObject().apply {
            addProperty("id", widgetId)
            meta.title?.let { addProperty("title", it) }
            meta.columns?.let { addProperty("columns", it) }
            add("params", JsonObject().apply {
                meta.params.forEach { (key, value) -> addProperty(key, value) }
            })
        })

        root.add("theme", JsonObject().apply {
            addProperty("isNight", theme.isNight)
            addProperty("primary", colorHex(theme.primary))
            addProperty("onPrimary", colorHex(theme.onPrimary))
            addProperty("background", colorHex(theme.background))
            addProperty("surface", colorHex(theme.surface))
            addProperty("onSurface", colorHex(theme.onSurface))
            addProperty("onSurfaceVariant", colorHex(theme.onSurfaceVariant))
            addProperty("surfaceVariant", colorHex(theme.surfaceVariant))
        })

        root.add("layout", JsonObject().apply {
            addProperty("widthDp", layout.widthDp)
            addProperty("screenWidthDp", layout.screenWidthDp)
            addProperty("fontScale", layout.fontScale)
            addProperty("isLandscape", layout.isLandscape)
        })

        root.add("shelf", JsonArray().apply {
            shelfBooks.forEach { add(bookJson(it, resourceUrl = resourceUrl)) }
        })

        root.add("recentBooks", JsonArray().apply {
            recentBooks.forEach { add(bookJson(it, resourceUrl = resourceUrl)) }
        })

        root.add("quick", JsonArray().apply {
            quickSources.forEach { source ->
                if (source.type in allowedQuickTypes && source.key.isNotEmpty()) {
                    add(JsonObject().apply {
                        addProperty("type", source.type)
                        addProperty("key", source.key)
                        addProperty("name", source.name)
                        source.iconUri?.let { addProperty("iconUri", resourceUrl(it)) }
                    })
                }
            }
        })

        root.add("recommend", recommendJson(hotViewModel, resourceUrl))
        return root.toString()
    }

    private fun recommendJson(
        viewModel: SearchHotViewModel?,
        resourceUrl: (String) -> String,
    ): JsonObject {
        val obj = JsonObject()
        val selections = JsonArray()
        val books = JsonArray()
        var activeTitle = ""
        var activeExtra = false
        if (viewModel != null) {
            viewModel.selections.forEach { selection ->
                selections.add(JsonObject().apply {
                    addProperty("title", selection.title)
                    addProperty("sourceName", viewModel.selectionSourceName(selection))
                    addProperty("isExtra", viewModel.isExtraSelection(selection))
                })
            }
            activeTitle = viewModel.activeSelection?.title.orEmpty()
            activeExtra = viewModel.activeSelection?.let { viewModel.isExtraSelection(it) } == true
            if (activeExtra) {
                viewModel.extraCards.forEachIndexed { index, card ->
                    books.add(JsonObject().apply {
                        addProperty("rank", index + 1)
                        addProperty("name", card.title)
                        addProperty("title", card.title)
                        addProperty("author", "")
                        addProperty("subtitle", card.subtitle)
                        addProperty("coverUrl", card.coverUrl.takeIf { it.isNotBlank() }?.let(resourceUrl).orEmpty())
                        addProperty("bookUrl", card.url)
                        addProperty("origin", card.sourceKey)
                        addProperty("url", card.url)
                        addProperty("sourceKey", card.sourceKey)
                        addProperty("type", card.type)
                        addProperty("sourceName", card.subtitle)
                        addProperty("categoryName", "")
                        addProperty("extra", true)
                    })
                }
            } else {
                viewModel.cards.forEachIndexed { index, card ->
                    books.add(bookJson(
                        book = card.book,
                        rank = index + 1,
                        sourceName = card.sourceName,
                        categoryName = card.categoryName,
                        resourceUrl = resourceUrl,
                    ))
                }
            }
        }
        obj.add("selections", selections)
        obj.addProperty("active", activeTitle)
        obj.add("books", books)
        return obj
    }

    private fun bookJson(
        book: SearchBook,
        rank: Int? = null,
        sourceName: String = "",
        categoryName: String = "",
        resourceUrl: (String) -> String = { it },
    ): JsonObject = JsonObject().apply {
        rank?.let { addProperty("rank", it) }
        addProperty("name", book.name.orEmpty())
        addProperty("author", book.author.orEmpty())
        addProperty("coverUrl", book.coverUrl?.takeIf { it.isNotBlank() }?.let(resourceUrl).orEmpty())
        addProperty("bookUrl", book.bookUrl.orEmpty())
        addProperty("origin", book.origin.orEmpty())
        addProperty("sourceName", sourceName)
        addProperty("categoryName", categoryName)
        addProperty("extra", false)
    }

    private fun colorHex(color: Color): String =
        String.format("#%06X", color.toArgb() and 0xFFFFFF)
}
