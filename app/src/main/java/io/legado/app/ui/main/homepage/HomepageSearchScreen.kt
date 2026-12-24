package io.legado.app.ui.main.homepage

import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.Observer
import io.legado.app.data.appDb
import io.legado.app.data.entities.SearchBook
import io.legado.app.data.entities.SearchKeyword
import io.legado.app.ui.book.search.HotCard
import io.legado.app.ui.book.search.HotExtraCard
import io.legado.app.ui.main.MainActivity
import io.legado.app.ui.rss.read.ReadRss
import io.legado.app.ui.rss.read.ReadRssActivity
import io.legado.app.ui.video.VideoPlayerActivity
import io.legado.app.constant.PreferKey
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.book.search.BookSearchScreen
import io.legado.app.ui.book.search.SearchContentType
import io.legado.app.ui.book.search.SearchHotViewModel
import io.legado.app.ui.book.search.SearchTypeBar
import io.legado.app.ui.book.search.SearchPreferences
import io.legado.app.ui.book.search.SearchViewModel
import io.legado.app.ui.book.search.UnifiedSearchResult
import io.legado.app.ui.book.search.UnifiedSearchViewModel
import io.legado.app.ui.book.source.manage.BookSourceActivity
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun HomepageSearchScreen(
    hotViewModel: SearchHotViewModel,
    shelfBooks: List<HomepageBookItemUi>,
    bottomPaddingPx: Int = 0,
    showBack: Boolean = false,
    requestFocusOnStart: Boolean = false,
    initialHotBook: HotCard?,
    onInitialSearchConsumed: () -> Unit,
    onBack: () -> Unit,
    onBook: (SearchBook) -> Unit,
    onEnterShelf: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scopeCoroutine = rememberCoroutineScope()
    val searchViewModel: SearchViewModel = viewModel()
    val unifiedViewModel: UnifiedSearchViewModel = viewModel()
    var query by remember { mutableStateOf("") }
    var books by remember { mutableStateOf<List<SearchBook>>(emptyList()) }
    var history by remember { mutableStateOf<List<SearchKeyword>>(emptyList()) }
    var groups by remember { mutableStateOf<List<String>>(emptyList()) }
    var scope by remember { mutableStateOf(searchViewModel.searchScope.toString()) }
    var searching by remember { mutableStateOf(false) }
    var hasMore by remember { mutableStateOf(false) }
    var submitted by remember { mutableStateOf(false) }
    var preferences by remember { mutableStateOf(SearchPreferences.read(context)) }
    val type = unifiedViewModel.type
    val effectiveSubmitted = if (type == SearchContentType.BOOK) submitted else unifiedViewModel.submitted
    val effectiveSearching = if (type == SearchContentType.BOOK) searching else unifiedViewModel.loading

    val submit: (String) -> Unit = { rawQuery ->
        val value = rawQuery.trim()
        if (value.isNotEmpty()) {
            query = value
            searchViewModel.saveSearchKey(value)
            if (unifiedViewModel.type == SearchContentType.BOOK) {
                submitted = true
                searching = true
                hasMore = true
                books = emptyList()
                searchViewModel.search(value)
            } else {
                submitted = false
                searching = false
                hasMore = false
                books = emptyList()
                searchViewModel.stop()
                unifiedViewModel.search(value)
            }
        }
    }
    val selectType: (SearchContentType) -> Unit = { newType ->
        if (unifiedViewModel.type != newType) {
            searchViewModel.stop()
            searching = false
            hasMore = false
            submitted = false
            books = emptyList()
            unifiedViewModel.selectType(newType)
            if (query.isNotBlank()) submit(query) else unifiedViewModel.refreshSources()
        }
    }
    DisposableEffect(searchViewModel) {
        val booksObserver = Observer<List<SearchBook>> { books = it.orEmpty() }
        val searchingObserver = Observer<Boolean> {
            searching = it == true
            hasMore = searchViewModel.hasMore
        }
        val scopeObserver = Observer<String> { updatedScope ->
            scope = updatedScope
        }
        searchViewModel.searchBookLiveData.observeForever(booksObserver)
        searchViewModel.isSearchLiveData.observeForever(searchingObserver)
        searchViewModel.searchScope.stateLiveData.observeForever(scopeObserver)
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> searchViewModel.resume()
                Lifecycle.Event.ON_PAUSE -> searchViewModel.pause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) searchViewModel.resume()
        onDispose {
            searchViewModel.searchBookLiveData.removeObserver(booksObserver)
            searchViewModel.isSearchLiveData.removeObserver(searchingObserver)
            searchViewModel.searchScope.stateLiveData.removeObserver(scopeObserver)
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            unifiedViewModel.stop()
            searchViewModel.stop()
            searchViewModel.searchBookLiveData.postValue(emptyList())
        }
    }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            launch { appDb.bookSourceDao.flowEnabledGroups().collect { groups = it } }
            launch {
                appDb.searchKeywordDao.flowByTime().catch { }.collect { history = it.take(20) }
            }
        }
    }

    LaunchedEffect(Unit) {
        unifiedViewModel.refreshSources()
    }

    LaunchedEffect(initialHotBook) {
        val card = initialHotBook ?: return@LaunchedEffect
        val sourceGroups = hotViewModel.sourceGroups(card.book)
        query = card.book.name
        scope = sourceGroups.joinToString(",")
        searchViewModel.searchScope.update(sourceGroups)
        submit(card.book.name)
        onInitialSearchConsumed()
    }

    val navigateBack: () -> Unit = {
        searchViewModel.stop()
        unifiedViewModel.stop()
        onBack()
    }
    val leadingContent: @Composable () -> Unit = if (showBack) {
        {
            IconButton(onClick = navigateBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回首页")
            }
        }
    } else {
        {
            TextButton(onClick = { (context as? MainActivity)?.switchToMyTab() }) {
                Text("我的")
            }
        }
    }

    BookSearchScreen(
        query = query,
        onQueryChange = {
            query = it
            if (it.isBlank()) {
                if (submitted) {
                    submitted = false
                    books = emptyList()
                    hasMore = false
                    searching = false
                    searchViewModel.stop()
                }
                unifiedViewModel.clear()
            }
        },
        books = books,
        history = history,
        groups = groups,
        scope = scope,
        searching = effectiveSearching,
        hasMore = hasMore,
        submitted = effectiveSubmitted,
        preferences = preferences,
        hotViewModel = hotViewModel,
        onSearch = { submit(query) },
        onScope = { selected ->
            searchViewModel.searchScope.update(selected)
            if (query.isNotBlank()) submit(query)
        },
        onScopeSource = { selected ->
            scope = selected
            searchViewModel.searchScope.update(selected)
            if (query.isNotBlank()) submit(query)
        },
        onPreferences = { updated ->
            val repeatSearch = preferences.precision != updated.precision ||
                preferences.hideNoCover != updated.hideNoCover ||
                preferences.status != updated.status || preferences.minWords != updated.minWords
            preferences = updated
            updated.save(context)
            if (repeatSearch && effectiveSubmitted) submit(searchViewModel.searchKey)
        },
        onHistory = { submit(it) },
        onDeleteHistory = searchViewModel::deleteHistory,
        onClearHistory = searchViewModel::clearHistory,
        onBook = onBook,
        isInBookshelf = searchViewModel::isInBookShelf,
        onManageSources = { context.startActivity<BookSourceActivity>() },
        onLog = { (context as? androidx.appcompat.app.AppCompatActivity)?.showDialogFragment<AppLogDialog>() },
        onRefresh = {
            hotViewModel.refresh()
            if (effectiveSubmitted) submit(if (type == SearchContentType.BOOK) searchViewModel.searchKey else query)
        },
        onLoadMore = {
            if (!searching && hasMore && searchViewModel.hasMore && searchViewModel.searchKey.isNotBlank()) {
                searching = true
                searchViewModel.search("")
            }
        },
        onStopSearch = {
            hasMore = false
            searchViewModel.hasMore = false
            searchViewModel.stop()
        },
        type = type,
        unifiedModel = unifiedViewModel,
        onUnifiedResult = { result: UnifiedSearchResult ->
            result.video?.let { video ->
                context.startActivity<VideoPlayerActivity> {
                    putExtra("videoTitle", video.title)
                    putExtra("pyPluginId", result.source.video?.id)
                    putExtra("pyVideoItemId", video.id.ifBlank { video.url })
                    putExtra(PreferKey.layoutModeOverride, 1)
                }
            }
            result.article?.let { article ->
                val articles = unifiedViewModel.results
                    .filter { it.source.key == result.source.key }
                    .mapNotNull { it.article }
                scopeCoroutine.launch {
                    try {
                        val current = withContext(Dispatchers.IO) {
                            val source = appDb.rssSourceDao.getByKey(article.origin) ?: error("订阅源已移除")
                            val current = article.copy(type = source.type)
                            appDb.rssArticleDao.insert(current)
                            current
                        }
                        val activity = context as? AppCompatActivity
                        if (activity != null) {
                            ReadRss.readRss(
                                activity,
                                current,
                                rssArticles = articles.map { it.copy(type = current.type) },
                                sortName = current.sort,
                            )
                        } else {
                            ReadRssActivity.start(
                                context,
                                current.origin,
                                current.title,
                                link = current.link,
                                sort = current.sort,
                            )
                        }
                    } catch (e: Exception) {
                        Toast.makeText(context, e.localizedMessage ?: "打开搜索结果失败", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        },
        typeBar = {
            SearchTypeBar(
                type = type,
                onType = selectType,
                types = listOf(
                    SearchContentType.ALL,
                    SearchContentType.BOOK,
                    SearchContentType.PY,
                    SearchContentType.RSS,
                ),
            )
        },
        bottomPaddingPx = bottomPaddingPx,
        requestFocusOnStart = requestFocusOnStart,
        onBack = navigateBack,
        leadingContent = leadingContent,
        onHotBook = { card ->
            val sourceGroups = hotViewModel.sourceGroups(card.book)
            query = card.book.name
            scope = sourceGroups.joinToString(",")
            searchViewModel.searchScope.update(sourceGroups)
            submit(card.book.name)
        },
        onHotExtraCard = { card: HotExtraCard ->
            when (card.type) {
                "rss" -> ReadRssActivity.start(context, true, card.sourceKey, card.title, card.url)
                else -> context.startActivity<VideoPlayerActivity> {
                    putExtra("videoTitle", card.title)
                    putExtra("pyPluginId", card.sourceKey)
                    putExtra("pyVideoItemId", card.url)
                    putExtra(PreferKey.layoutModeOverride, 1)
                }
            }
        },
        shelfContent = {
            // 搜索页不显示书架内容（书架在首页组件中展示）
        },
    )
}
