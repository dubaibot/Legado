package io.legado.app.ui.book.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.data.entities.SearchBook
import io.legado.app.data.entities.SearchKeyword
import io.legado.app.ui.main.homepage.HomeSourceManagementStore
import io.legado.app.constant.AppPattern
import io.legado.app.utils.splitNotBlank
import io.legado.app.utils.startActivity
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.pageTopBarBackground
import io.legado.app.ui.theme.pageTopBarColors
import io.legado.app.ui.widget.components.AppBookCover
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun BookSearchScreen(
    query: String, onQueryChange: (String) -> Unit,
    books: List<SearchBook>, history: List<SearchKeyword>, groups: List<String>, scope: String,
    searching: Boolean, hasMore: Boolean, submitted: Boolean,
    preferences: SearchPreferences, hotViewModel: SearchHotViewModel,
    onSearch: () -> Unit, onScope: (List<String>) -> Unit,
    onScopeSource: (String) -> Unit = {},
    onPreferences: (SearchPreferences) -> Unit, onHistory: (String) -> Unit,
    onDeleteHistory: (SearchKeyword) -> Unit, onClearHistory: () -> Unit,
    onBook: (SearchBook) -> Unit, isInBookshelf: (SearchBook) -> Boolean,
    onManageSources: () -> Unit, onLog: () -> Unit,
    onRefresh: () -> Unit, onLoadMore: () -> Unit, onStopSearch: () -> Unit,
    type: SearchContentType,
    unifiedModel: UnifiedSearchViewModel,
    onUnifiedResult: (UnifiedSearchResult) -> Unit,
    typeBar: @Composable () -> Unit = {},
    shelfContent: @Composable () -> Unit = {},
    bottomPaddingPx: Int = 0,
    requestFocusOnStart: Boolean = false,
    leadingContent: @Composable () -> Unit = {},
    onBack: (() -> Unit)? = null,
    onHotBook: (HotCard) -> Unit = { onHistory(it.book.name) },
    onHotExtraCard: (HotExtraCard) -> Unit = {},
) {
    val isBook = type == SearchContentType.BOOK
    val context = LocalContext.current
    val unifiedGroups = if (isBook) emptyList() else
        unifiedModel.searchableSources(type).flatMap { it.groups }.distinct().sorted()
    val unifiedSourceName = if (!isBook && unifiedModel.sourceKey.isNotEmpty())
        unifiedModel.searchableSources(type).firstOrNull { it.key == unifiedModel.sourceKey }?.name
    else null
    var menu by remember { mutableStateOf(false) }
    var dialog by rememberSaveable { mutableStateOf("") }
    var showRecommendations by rememberSaveable { mutableStateOf(false) }
    var searchStopped by rememberSaveable { mutableStateOf(false) }
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    val showSearchOptions = searchExpanded && !searching && !submitted
    LaunchedEffect(searching) {
        if (searching) {
            showRecommendations = false
            searchStopped = false
        }
    }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    BackHandler(enabled = onBack != null) { onBack?.invoke() }
    LaunchedEffect(requestFocusOnStart) {
        if (requestFocusOnStart) {
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }
    val selectedGroups = if (scope.contains("::")) emptyList() else scope.split(',').filter(String::isNotBlank)
    val orderedGroups = groups.sortedBy { if (it in selectedGroups) 0 else 1 }
    val toggleMulti = {
        val multi = !preferences.multiGroup
        onPreferences(preferences.copy(multiGroup = multi))
        if (multi) {
            dialog = "groupList"
        } else if (selectedGroups.size > 1) {
            onScope(selectedGroups.take(1))
        }
    }
    val submit = { focus.clearFocus(); searchExpanded = false; onSearch() }
    val visibleBooks = books.filter(preferences::accepts)
    // Multiples of three preserve discovery columns independently of result columns.
    val columns = if (preferences.grid) preferences.columns else 1
    val lanes = if (columns % 3 == 0) columns else columns * 3
    val gridState = rememberLazyGridState()
    val latestLoadMore by rememberUpdatedState(onLoadMore)
    val recommendationsVisible by rememberUpdatedState(showRecommendations)
    LaunchedEffect(gridState) {
        snapshotFlow {
            val info = gridState.layoutInfo
            Triple(
                info.visibleItemsInfo.lastOrNull()?.index == info.totalItemsCount - 1 &&
                    info.totalItemsCount > 0,
                gridState.isScrollInProgress,
                info.totalItemsCount
            )
        }.distinctUntilChanged().collect { atBottom ->
            if (atBottom.first && atBottom.second && !recommendationsVisible) latestLoadMore()
        }
    }
    val bottomPaddingDp = with(LocalDensity.current) { bottomPaddingPx.toDp() }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
        val topColors = pageTopBarColors()
        Column(Modifier.pageTopBarBackground(topColors).statusBarsPadding()) {
            CompositionLocalProvider(LocalContentColor provides topColors.contentColor) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    leadingContent()
                    Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Search, null, Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            BasicTextField(value = query, onValueChange = onQueryChange,
                                modifier = Modifier.weight(1f).focusRequester(focusRequester).padding(vertical = 4.dp)
                                    .onFocusChanged { if (it.isFocused) searchExpanded = true }, singleLine = true,
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { submit() }),
                                decorationBox = { field ->
                                    Box {
                                        if (query.isEmpty()) Text("书名/作者", style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        field()
                                    }
                                })
                            if (query.isNotEmpty()) IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Close, "清除输入", Modifier.size(16.dp))
                            }
                            Button(onClick = submit, shape = RoundedCornerShape(22.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp), modifier = Modifier.height(32.dp)) {
                                Text("搜索", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                    IconButton(onClick = { dialog = "groupList" }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.GridView, "指定源")
                    }
                    Box {
                        IconButton(onClick = { menu = true }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Default.MoreVert, "更多选项")
                        }
                        DropdownMenu(menu, { menu = false }) {
                            listOf("书源管理", "选择推荐分类", "视图设置", "搜索日志")
                                .forEachIndexed { index, title ->
                                    DropdownMenuItem(text = { Text(title) },
                                        onClick = {
                                            menu = false
                                            when (index) {
                                                0 -> onManageSources()
                                                1 -> context.startActivity<HotSourcesSettingsActivity>()
                                                2 -> dialog = "cards"
                                                3 -> onLog()
                                            }
                                        })
                                }
                        }
                    }
                }
            }
        }
        PullToRefreshBox(isRefreshing = false,
            onRefresh = onRefresh, modifier = Modifier.weight(1f)) {
            LazyVerticalGrid(columns = GridCells.Fixed(lanes), state = gridState,
                modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 3.dp, bottom = 8.dp + bottomPaddingDp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                item(key = "groups", span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable { onPreferences(preferences.copy(precision = !preferences.precision)) }) {
                                Text("精准搜索", style = MaterialTheme.typography.labelMedium)
                                Checkbox(preferences.precision, null, Modifier.size(32.dp))
                            }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { toggleMulti() }) {
                                Text("多组搜索", style = MaterialTheme.typography.labelMedium)
                                Checkbox(preferences.multiGroup, null, Modifier.size(32.dp))
                            }
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { dialog = "filters" }, contentPadding = PaddingValues(0.dp)) {
                                Text("高级筛选", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        Column(Modifier.fillMaxWidth().padding(top = 2.dp)) { typeBar() }
                        Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!isBook) {
                                SearchPill(unifiedModel.group.isEmpty() && unifiedSourceName == null, "全部") {
                                    if (unifiedModel.sourceKey.isNotEmpty()) unifiedModel.selectSource("")
                                    if (unifiedModel.group.isNotEmpty()) unifiedModel.selectGroup("")
                                    if (query.isNotBlank()) onSearch()
                                }
                                unifiedSourceName?.let { name ->
                                    SearchPill(true, name) {
                                        if (query.isNotBlank()) onSearch()
                                    }
                                }
                                unifiedGroups.forEach { group ->
                                    SearchPill(unifiedModel.group == group, group) {
                                        unifiedModel.selectGroup(group)
                                        if (query.isNotBlank()) onSearch()
                                    }
                                }
                            } else {
                            SearchPill(scope.isEmpty(), "全部") { onScope(emptyList()) }
                            if (scope.contains("::")) {
                                SearchPill(true, scope.substringBefore("::")) { onScope(emptyList()) }
                            }
                            orderedGroups.forEach { group ->
                                val selected = !scope.contains("::") && group in scope.split(',')
                                SearchPill(selected, group) {
                                    val next = if (preferences.multiGroup && !scope.contains("::")) {
                                        val current = scope.split(',').filter(String::isNotBlank)
                                        if (selected) current - group else current + group
                                    } else if (selected) emptyList() else listOf(group)
                                    onScope(next)
                                }
                            }
                            }
                        }
                        }
                        }
                    }
                if (showSearchOptions) item(key = "history", span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        SectionHeading("搜索历史", "清空") { dialog = "clear" }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            history.take(20).forEach { entry ->
                                Surface(shape = RoundedCornerShape(16.dp), shadowElevation = 1.dp,
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.combinedClickable(onClick = {
                                        searchExpanded = false
                                        focus.clearFocus()
                                        onHistory(entry.word)
                                    },
                                        onLongClickLabel = "删除搜索历史", onLongClick = { onDeleteHistory(entry) })) {
                                     Text(entry.word, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                         color = Color.Gray,
                                        style = MaterialTheme.typography.labelLarge,
                                        modifier = Modifier.widthIn(max = 200.dp).padding(horizontal = 10.dp, vertical = 6.dp))
                                }
                            }
                        }
                        if (history.isEmpty()) Text("暂无搜索历史", style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (!submitted) item(key = "homepageShelf", span = { GridItemSpan(maxLineSpan) }) {
                    val gridSidePadding = 20.dp
                    Box(
                        Modifier.fillMaxWidth().layout { measurable, constraints ->
                            val extra = gridSidePadding.roundToPx() * 2
                            val placeable = measurable.measure(
                                constraints.copy(
                                    minWidth = constraints.maxWidth + extra,
                                    maxWidth = constraints.maxWidth + extra,
                                ),
                            )
                            layout(constraints.maxWidth, placeable.height) {
                                placeable.place(-extra / 2, 0)
                            }
                        },
                    ) {
                        shelfContent()
                    }
                }
                if (isBook && submitted) item(key = "resultsTitle", span = { GridItemSpan(maxLineSpan) }) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("找到${visibleBooks.size}个搜索结果", style = MaterialTheme.typography.titleSmall)
                        if (searching) IconButton(onClick = { searchStopped = true; onStopSearch() }, modifier = Modifier.size(36.dp)) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { showRecommendations = !showRecommendations }) {
                            Icon(Icons.Default.AutoStories, if (showRecommendations) "切换搜索结果" else "切换推荐",
                                tint = if (showRecommendations) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onPreferences(preferences.copy(grid = !preferences.grid)) }) {
                            Icon(if (preferences.grid) Icons.Default.ViewList else Icons.Default.GridView, "切换布局")
                        }
                    }
                }
                val hotLoading = hotViewModel.loading
                if (isBook && (books.isEmpty() || showRecommendations) && hotViewModel.selections.isNotEmpty()) {
                    item(key = "hotTitle", span = { GridItemSpan(maxLineSpan) }) {
                        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("推荐", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            }
                             IconButton(onClick = { hotViewModel.refresh() }, enabled = !hotLoading) {
                                if (hotLoading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                else Icon(Icons.Default.Refresh, "刷新热门榜单")
                            }
                        }
                    }
                    item(key = "hotAddresses", span = { GridItemSpan(maxLineSpan) }) {
                        val tabListState = rememberLazyListState()
                        val activeIndex = hotViewModel.selections.indexOf(hotViewModel.activeSelection)
                        LaunchedEffect(activeIndex) {
                            if (activeIndex >= 0) tabListState.animateScrollToItem(activeIndex)
                        }
                        LazyRow(
                            state = tabListState,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(hotViewModel.selections) { selection ->
                                val sourceName = hotViewModel.selectionSourceName(selection)
                                val title = if (hotViewModel.isExtraSelection(selection) ||
                                    hotViewModel.selections.count { it.title == selection.title } > 1)
                                    "$sourceName · ${selection.title}" else selection.title
                                SearchPill(hotViewModel.activeSelection == selection, title) { hotViewModel.selectAddress(selection) }
                            }
                        }
                    }
                    val activeExtra = hotViewModel.activeSelection?.let {
                        hotViewModel.isExtraSelection(it)
                    } == true
                    val extraList = if (activeExtra) hotViewModel.extraCards else emptyList()
                    val bookList = if (activeExtra) emptyList() else hotViewModel.cards
                    if (!hotLoading && extraList.isEmpty() && bookList.isEmpty()) item(key = "hotEmpty", span = { GridItemSpan(maxLineSpan) }) {
                        Text("这个榜单暂时没有内容，试试其他发现地址", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (hotLoading && extraList.isEmpty() && bookList.isEmpty()) {
                        items(3, key = { "hotSkeleton:$it" }, span = { GridItemSpan(lanes / 3) }) {
                            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(Modifier.fillMaxWidth().aspectRatio(.72f)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.medium))
                                Box(Modifier.fillMaxWidth(.7f).height(14.dp)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.small))
                            }
                        }
                        item(key = "hotLoading", span = { GridItemSpan(maxLineSpan) }) {
                            Text("加载热门榜单…", style = MaterialTheme.typography.bodySmall)
                        }
                    } else if (activeExtra) {
                        items(extraList.size, key = { "hotExtra:$it:${extraList[it].url}" },
                            span = { GridItemSpan(lanes / 3) }) { index ->
                            val card = extraList[index]
                            HotExtraCardView(card, onClick = { onHotExtraCard(card) })
                        }
                    } else {
                        items(bookList.size, key = { "hot:$it:${bookList[it].book.primaryStr()}" },
                            span = { GridItemSpan(lanes / 3) }) { index ->
                            val card = bookList[index]
                            HotBookCard(card, onClick = { onHotBook(card) })
                        }
                    }
                }
                if (isBook && submitted && !showRecommendations) {
                items(visibleBooks.size, key = { "result:$it:${visibleBooks[it].primaryStr()}" },
                    span = { GridItemSpan(lanes / columns) }) { index ->
                    val book = visibleBooks[index]
                    SearchBookCard(book, compact = preferences.grid,
                        badge = "${book.originName} · ${book.origins.size} 个书源",
                        inShelf = isInBookshelf(book), onClick = { onBook(book) })
                }
                if (submitted) item(key = "footer", span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(when {
                            searching -> "正在搜索…"
                            searchStopped -> "搜索已停止"
                            visibleBooks.isEmpty() -> "暂无符合条件的结果"
                            hasMore -> "继续上滑加载更多"
                            else -> "已加载全部结果"
                        }, style = MaterialTheme.typography.bodySmall)
                        if (hasMore && !searching) TextButton(onClick = onLoadMore) { Text("加载更多") }
                    }
                }
                }
                if (!isBook) {
                    if (unifiedModel.loadingSources) {
                        item(key = "unifiedLoading", span = { GridItemSpan(maxLineSpan) }) {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                    }
                    if (unifiedModel.submitted) {
                        item(key = "unifiedTitle", span = { GridItemSpan(maxLineSpan) }) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("${unifiedModel.results.size} 个结果", Modifier.weight(1f),
                                    style = MaterialTheme.typography.titleSmall)
                                if (unifiedModel.loading) {
                                    Text("${unifiedModel.completed}/${unifiedModel.total}",
                                        style = MaterialTheme.typography.bodySmall)
                                    TextButton(onClick = unifiedModel::stop) { Text("停止") }
                                }
                            }
                        }
                        items(unifiedModel.errors.entries.toList(), key = { "unifiedError:${it.key}" },
                            span = { GridItemSpan(maxLineSpan) }) { entry ->
                            Text(entry.value, color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall)
                        }
                        items(unifiedModel.results,
                            key = { "unifiedResult:${it.source.key.length}:${it.source.key}:${it.identity}" },
                            span = { GridItemSpan(maxLineSpan) }) { result ->
                            Row(Modifier.fillMaxWidth().clickable { onUnifiedResult(result) },
                                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                AppBookCover(Modifier.width(64.dp).height(88.dp), name = result.title, author = null,
                                    coverPath = result.cover, galleryIdentity = result.source.key + result.identity,
                                    contentDescription = result.title, sourceOrigin = result.article?.origin)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(result.title, style = MaterialTheme.typography.titleMedium, maxLines = 2,
                                        overflow = TextOverflow.Ellipsis)
                                    Text(result.source.name, style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary)
                                    if (result.description.isNotBlank()) Text(result.description,
                                        style = MaterialTheme.typography.bodySmall, maxLines = 2,
                                        overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                    item(key = "unifiedFooter", span = { GridItemSpan(maxLineSpan) }) {
                        Text(when {
                            unifiedModel.loading -> "正在搜索…"
                            unifiedModel.stopped -> "搜索已停止"
                            !unifiedModel.submitted -> "输入关键词，选择搜索类型和源"
                            unifiedModel.results.isEmpty() -> "暂无搜索结果"
                            else -> "已完成首屏搜索"
                        }, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 8.dp))
                    }
                }
            }
        }
    }
    when (dialog) {
        "groupList" -> SearchScopeDialog(
            type = type,
            isBook = isBook,
            orderedGroups = orderedGroups,
            scope = scope,
            preferences = preferences,
            onPreferences = onPreferences,
            onScope = onScope,
            onScopeSource = onScopeSource,
            unifiedModel = unifiedModel,
            query = query,
            onSearch = onSearch,
            onDismiss = { dialog = "" },
        )
        "clear" -> AlertDialog(onDismissRequest = { dialog = "" }, title = { Text("清空搜索历史") },
            text = { Text("确定清空全部搜索历史？") },
            confirmButton = { TextButton(onClick = { onClearHistory(); dialog = "" }) { Text("清空") } },
            dismissButton = { TextButton(onClick = { dialog = "" }) { Text("取消") } })
        "cards", "groups", "filters" -> SearchSettingsDialog(dialog, preferences,
            onSave = { updated ->
                val multiEnabled = updated.multiGroup && !preferences.multiGroup
                onPreferences(updated)
                if (!updated.multiGroup && !scope.contains("::") && scope.split(',').size > 1) onScope(scope.split(',').take(1))
                dialog = if (multiEnabled) "groupList" else ""
            }, onDismiss = { dialog = "" })
    }
}

@Composable
internal fun SearchPill(
    selected: Boolean,
    title: String,
    modifier: Modifier = Modifier,
    centerText: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(18.dp), shadowElevation = 1.dp,
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface) {
        Text(title, Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            style = MaterialTheme.typography.labelLarge, maxLines = 1,
            textAlign = if (centerText) TextAlign.Center else null)
    }
}

@Composable
private fun SectionHeading(title: String, action: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        TextButton(onClick = onClick) { Text(action, style = MaterialTheme.typography.labelMedium) }
    }
}

@Composable
internal fun HotBookCard(
    card: HotCard,
    onClick: () -> Unit,
    onCoverLongClick: (() -> Unit)? = null,
    compactTitle: Boolean = false,
    authorColor: Color = Color.Unspecified,
) {
    // 与书架 BookPreview 一致：整块可点击，无外层卡片底色；长按仍可搜索该书
    val clickableModifier = if (onCoverLongClick != null) {
        Modifier.combinedClickable(
            onClick = onClick,
            onLongClickLabel = "搜索该书",
            onLongClick = onCoverLongClick,
        )
    } else {
        Modifier.clickable(onClick = onClick)
    }
    Column(modifier = Modifier.fillMaxWidth().then(clickableModifier)) {
        BookCover(
            book = card.book,
            modifier = Modifier.fillMaxWidth().aspectRatio(.75f),
            cornerRadius = 10.dp,
        )
        Text(
            card.book.name,
            modifier = Modifier.padding(top = 6.dp),
            style = MaterialTheme.typography.labelLarge,
            minLines = 1,
            maxLines = if (compactTitle) 1 else 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            card.book.author.ifBlank { "佚名" },
            modifier = Modifier.padding(top = 2.dp),
            style = MaterialTheme.typography.bodySmall,
            color = if (authorColor == Color.Unspecified) MaterialTheme.colorScheme.onSurfaceVariant else authorColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
internal fun HotExtraCardView(card: HotExtraCard, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(.75f)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
            if (card.coverUrl.isNotBlank()) {
                GlideImage(
                    model = card.coverUrl,
                    contentDescription = card.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(Icons.Default.AutoStories, null, Modifier.align(Alignment.Center).size(32.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(card.title, modifier = Modifier.padding(top = 6.dp),
            style = MaterialTheme.typography.labelLarge,
            minLines = 1, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(card.subtitle.ifBlank { "佚名" }, modifier = Modifier.padding(top = 2.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SearchBookCard(book: SearchBook, compact: Boolean, badge: String, inShelf: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        if (compact) {
            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                BookCover(book, Modifier.fillMaxWidth().aspectRatio(.72f))
                Text(book.name, style = MaterialTheme.typography.titleSmall, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(book.author.ifBlank { "佚名" }, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                Text(badge, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (inShelf) Text("已在书架", style = MaterialTheme.typography.labelSmall)
            }
        } else {
            Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BookCover(book, Modifier.width(76.dp).height(108.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(book.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(book.author, book.wordCount, book.kind).filter(String::isNotBlank).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(book.intro.orEmpty(), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(book.getDisplayLastChapterTitle(), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(badge + if (inShelf) " · 已在书架" else "", color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun BookCover(
    book: SearchBook,
    modifier: Modifier,
    cornerRadius: Dp = AppDimens.bookCoverCornerRadius,
) {
    AppBookCover(modifier = modifier, name = book.name, author = book.author,
        coverPath = book.coverUrl, galleryIdentity = book.bookUrl, contentDescription = book.name,
        sourceOrigin = book.origin, loadOnlyWifi = AppConfig.loadCoverOnlyWifi,
        cornerRadius = cornerRadius)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchScopeDialog(
    type: SearchContentType,
    isBook: Boolean,
    orderedGroups: List<String>,
    scope: String,
    preferences: SearchPreferences,
    onPreferences: (SearchPreferences) -> Unit,
    onScope: (List<String>) -> Unit,
    onScopeSource: (String) -> Unit,
    unifiedModel: UnifiedSearchViewModel,
    query: String,
    onSearch: () -> Unit,
    onDismiss: () -> Unit,
) {
    val unifiedGroups = if (isBook) emptyList() else
        unifiedModel.searchableSources(type).flatMap { it.groups }.distinct().sorted()
    val unifiedSources = if (isBook) emptyList() else unifiedModel.searchableSources(type)
    val bookSources by produceState(initialValue = emptyList<BookSourcePart>(), isBook) {
        if (isBook) appDb.bookSourceDao.flowEnabled().collect { value = it }
    }
    val selectedGroups = if (scope.contains("::")) emptyList() else scope.split(',').filter(String::isNotBlank)
    val multiGroup = isBook && preferences.multiGroup
    val bookSourcesInGroup = remember(bookSources, selectedGroups) {
        if (selectedGroups.isEmpty()) bookSources
        else bookSources.filter { part ->
            part.bookSourceGroup?.splitNotBlank(AppPattern.splitGroupRegex)
                ?.any { it in selectedGroups } == true
        }
    }
    val unifiedSourcesInGroup = if (unifiedModel.group.isEmpty()) unifiedSources
        else unifiedSources.filter { unifiedModel.group in it.groups }
    AlertDialog(onDismissRequest = onDismiss, title = {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("指定源", Modifier.weight(1f))
            if (isBook) {
                Row(Modifier.clickable {
                    val multi = !preferences.multiGroup
                    onPreferences(preferences.copy(multiGroup = multi))
                    if (!multi && selectedGroups.size > 1) onScope(selectedGroups.take(1))
                }, verticalAlignment = Alignment.CenterVertically) {
                    Text("多选", style = MaterialTheme.typography.labelLarge)
                    Checkbox(preferences.multiGroup, null, Modifier.size(32.dp))
                }
            }
        }
    }, text = {
        Column(Modifier.fillMaxWidth()) {
            Text("分组", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            if (multiGroup) {
                Column(Modifier.fillMaxWidth().heightIn(max = 360.dp).padding(top = 6.dp)
                    .verticalScroll(rememberScrollState())) {
                    FlowRow(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SearchPill(scope.isEmpty(), "全部") { onScope(emptyList()) }
                        orderedGroups.forEach { group ->
                            val selected = !scope.contains("::") && group in scope.split(',')
                            SearchPill(selected, group) {
                                val current = scope.split(',').filter(String::isNotBlank)
                                val next = if (selected) current - group else current + group
                                onScope(next)
                            }
                        }
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth().padding(top = 6.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isBook) {
                        SearchPill(scope.isEmpty(), "全部") { onScope(emptyList()) }
                        orderedGroups.forEach { group ->
                            val selected = !scope.contains("::") && group in scope.split(',')
                            SearchPill(selected, group) {
                                onScope(if (selected) emptyList() else listOf(group))
                            }
                        }
                    } else {
                        SearchPill(unifiedModel.group.isEmpty() && unifiedModel.sourceKey.isEmpty(), "全部") {
                            if (unifiedModel.sourceKey.isNotEmpty()) unifiedModel.selectSource("")
                            if (unifiedModel.group.isNotEmpty()) unifiedModel.selectGroup("")
                            if (query.isNotBlank()) onSearch()
                        }
                        unifiedGroups.forEach { group ->
                            SearchPill(unifiedModel.group == group, group) {
                                unifiedModel.selectGroup(group)
                                if (query.isNotBlank()) onSearch()
                            }
                        }
                    }
                }
                Text("源", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 12.dp))
                LazyVerticalGrid(columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(max = 300.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isBook) {
                        if (bookSourcesInGroup.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                            Text("暂无可用书源", style = MaterialTheme.typography.bodySmall)
                        }
                        val selectedSourceUrl = if (scope.contains("::")) scope.substringAfter("::") else null
                        items(bookSourcesInGroup, key = { it.bookSourceUrl }) { source ->
                            SearchPill(selectedSourceUrl == source.bookSourceUrl, source.bookSourceName,
                                modifier = Modifier.fillMaxWidth(), centerText = true) {
                                onScopeSource(SearchScope(source).toString())
                            }
                        }
                    } else {
                        if (unifiedSourcesInGroup.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                            Text("暂无可用源", style = MaterialTheme.typography.bodySmall)
                        }
                        items(unifiedSourcesInGroup, key = { it.key }) { source ->
                            SearchPill(unifiedModel.sourceKey == source.key, source.name,
                                modifier = Modifier.fillMaxWidth(), centerText = true) {
                                if (unifiedModel.group.isNotEmpty()) unifiedModel.selectGroup("")
                                unifiedModel.selectSource(source.key)
                                if (query.isNotBlank()) onSearch()
                            }
                        }
                    }
                }
            }
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("完成") } })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchSettingsDialog(kind: String, preferences: SearchPreferences,
    onSave: (SearchPreferences) -> Unit, onDismiss: () -> Unit) {
    var draft by remember(kind) { mutableStateOf(preferences) }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(when (kind) { "cards" -> "视图设置"; "groups" -> "分组设置"; else -> "高级筛选" }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                when (kind) {
                    "cards" -> {
                        SettingCheck("网格卡片视图", draft.grid) { draft = draft.copy(grid = it) }
                        Text("网格列数")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            (2..5).forEach { count -> FilterChip(draft.columns == count,
                                { draft = draft.copy(columns = count) }, { Text("$count 列") }) }
                        }
                    }
                    "groups" -> SettingCheck("多组搜索", draft.multiGroup) { draft = draft.copy(multiGroup = it) }
                    else -> {
                        SettingCheck("隐藏无封面书籍", draft.hideNoCover) { draft = draft.copy(hideNoCover = it) }
                        Text("连载状态（依据书源分类和最新章节标记）")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("全部", "连载", "完结").forEachIndexed { index, title ->
                                FilterChip(draft.status == index, { draft = draft.copy(status = index) }, { Text(title) })
                            }
                        }
                        Text("最低字数（字数未知时仅在不限档显示）")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0, 100000, 300000, 500000, 1000000, 2000000).forEach { words ->
                                FilterChip(draft.minWords == words, { draft = draft.copy(minWords = words) },
                                    { Text(if (words == 0) "不限" else "${words / 10000} 万") })
                            }
                        }
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = { onSave(draft) }) { Text("确定") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}

@Composable
private fun SettingCheck(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Checkbox(checked, onChange)
    }
}

internal data class HotSourceOption(
    val kind: String,
    val key: String,
    val name: String,
    val groups: List<String>,
)
