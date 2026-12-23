package io.legado.app.ui.main.homepage

import io.legado.app.lib.theme.eInkGrayscale

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.ViewModule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.interaction.MutableInteractionSource
import io.legado.app.ui.association.ImportBookSourceDialog
import io.legado.app.ui.association.ImportRssSourceDialog
import io.legado.app.ui.book.search.HotExtraCardView
import io.legado.app.ui.book.search.HotSourcesDialog
import io.legado.app.ui.main.discovery.DiscoverSourceType
import io.legado.app.ui.main.discovery.DiscoverViewModel
import io.legado.app.ui.main.discovery.SourceManageActivity
import io.legado.app.ui.main.homepage.HomeSourceStore
import io.legado.app.ui.main.homepage.HomepageQuickSourceStore
import io.legado.app.ui.main.homepage.HomepageWidgetStore
import io.legado.app.ui.main.MainActivity
import io.legado.app.R
import io.legado.app.data.appDb
import io.legado.app.data.entities.RssStar
import io.legado.app.data.entities.SearchBook
import io.legado.app.domain.model.BookShelfState
import io.legado.app.domain.model.HomepageModuleType
import io.legado.app.ui.main.homepage.manage.HomepageModuleManageSheet
import io.legado.app.ui.main.homepage.modules.BannerModule
import io.legado.app.ui.main.homepage.modules.ButtonGroupModule
import io.legado.app.ui.main.homepage.modules.CardModule
import io.legado.app.ui.main.homepage.modules.GridModule
import io.legado.app.ui.main.homepage.modules.GridRankingModule
import io.legado.app.ui.main.homepage.modules.HomepageBookCover
import io.legado.app.ui.main.homepage.modules.HomepageModuleSkeleton
import io.legado.app.ui.book.read.ReadBookActivity
import io.legado.app.ui.book.search.SearchHotViewModel
import io.legado.app.ui.book.search.HotCard
import io.legado.app.ui.book.search.HotSourcesDialog
import io.legado.app.ui.book.search.SearchPill
import io.legado.app.ui.book.readRecord.ReadRecordActivity
import io.legado.app.ui.rss.read.ReadRssActivity
import io.legado.app.ui.main.homepage.modules.RankingModule
import io.legado.app.ui.main.homepage.modules.WaterfallItem
import io.legado.app.ui.theme.pageAccentColor
import io.legado.app.ui.theme.pageCardElevatedContainerColor
import io.legado.app.ui.theme.pageSecondaryTextColor
import io.legado.app.ui.theme.pageTopBarColors
import io.legado.app.ui.theme.pageTopBarBackground
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.book.source.manage.BookSourceActivity
import io.legado.app.ui.rss.source.manage.RssSourceActivity
import io.legado.app.ui.widget.components.BookBottomSheet
import io.legado.app.ui.widget.components.card.GlassCard
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.showHelp
import io.legado.app.utils.startActivity
import io.legado.app.utils.startActivityForBook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.legado.app.help.http.okHttpClient
import okhttp3.Request

/**
 * 首页主屏幕 Composable
 *
 * 负责展示首页模块列表，包括：
 * - 顶部栏（标题 + 模块管理入口）
 * - 空状态提示
 * - 各类型模块的内容渲染（Banner、卡片、网格、排行、瀑布流等）
 * - 模块管理底部弹窗
 *
 * @param viewModel 首页 ViewModel，提供 UI 状态和操作方法
 * @param onBookClick 书籍点击回调，传递书籍信息用于跳转详情页
 * @param onModuleHeaderClick 模块标题点击回调，用于跳转发现页
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomepageScreen(
    viewModel: HomepageViewModel = viewModel(),
    bottomPaddingPx: Int = 0,
    onBookClick: (name: String?, author: String?, bookUrl: String, origin: String?, coverPath: String?) -> Unit,
    onModuleHeaderClick: (title: String?, sourceUrl: String, exploreUrl: String?) -> Unit,
    onOpenQuickSource: (type: String, key: String) -> Unit = { _, _ -> },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val hotViewModel: SearchHotViewModel = viewModel()
    val context = LocalContext.current
    var showManageSheet by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // 搜索页显隐：默认显示首页组件内容，点击搜索框进入独立搜索页
    var showSearchPage by rememberSaveable { mutableStateOf(false) }

    // 书籍底部弹窗状态
    var showBookSheet by remember { mutableStateOf(false) }
    var selectedBook by remember { mutableStateOf<SearchBook?>(null) }
    var selectedBookShelfState by remember { mutableStateOf(BookShelfState.NOT_IN_SHELF) }

    LaunchedEffect(viewModel) {
        viewModel.effects.collectLatest { effect ->
            when (effect) {
                is HomepageEffect.NavigateToBookInfo ->
                    onBookClick(effect.name, effect.author, effect.bookUrl, effect.origin, effect.coverPath)

                is HomepageEffect.NavigateToExploreShow ->
                    onModuleHeaderClick(effect.title, effect.sourceUrl, effect.exploreUrl)

                is HomepageEffect.ShowSnackbar -> {
                    Toast.makeText(context, effect.message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // 构建管理操作回调
    val manageActions = remember(viewModel) {
        HomepageManageActions(
            onToggleSet = viewModel::toggleSet,
            onGetSourceModules = viewModel::getSourceModules,
            onSyncSourceModules = viewModel::syncSourceModules,
            onToggleModule = viewModel::toggleModule,
            onJoinModule = viewModel::joinModule,
            onAddCustomModule = viewModel::addCustomModule,
            onAddButtonGroupFromKinds = viewModel::addButtonGroupFromKinds,
            onGetExploreKinds = viewModel::getExploreKinds,
            onGetRssKinds = viewModel::getRssKinds,
            onAddRssCustomModule = viewModel::addRssCustomModule,
            onAddRssButtonGroupFromKinds = viewModel::addRssButtonGroupFromKinds,
            onAddRankingGroupFromKinds = viewModel::addRankingGroupFromKinds,
            onAddRssRankingGroupFromKinds = viewModel::addRssRankingGroupFromKinds,
            onUpdateModule = viewModel::updateModule,
            onDeleteModule = viewModel::deleteModule,
            onReorderModules = viewModel::reorderModules,
            onReorderSets = viewModel::reorderCustomSets,
            onSetCustomSetTitle = viewModel::setCustomSetTitle,
            onCreateCustomSet = viewModel::createCustomSet,
            onRenameCustomSet = viewModel::renameCustomSet,
            onDeleteCustomSet = viewModel::deleteCustomSet,
            onAssignModuleToCustomSet = viewModel::assignModuleToCustomSet,
        )
    }

    if (showSearchPage) {
        HomepageSearchScreen(
            hotViewModel = hotViewModel,
            shelfBooks = uiState.shelfBooks,
            bottomPaddingPx = bottomPaddingPx,
            showBack = true,
            requestFocusOnStart = true,
            initialHotBook = null,
            onInitialSearchConsumed = {},
            onBack = { showSearchPage = false },
            onBook = { book -> onBookClick(book.name, book.author, book.bookUrl, book.origin, book.coverUrl) },
            onEnterShelf = { context.startActivity<BookshelfActivity>() },
        )
    } else {
        HomepageHomeContent(
            viewModel = viewModel,
            hotViewModel = hotViewModel,
            uiState = uiState,
            bottomPaddingPx = bottomPaddingPx,
            onOpenSearch = { showSearchPage = true },
            onShowManageSheet = { showManageSheet = true },
            onBookClick = { book -> viewModel.onBookClick(book) },
            onShelfBookClick = { book ->
                scope.launch {
                    val entity = withContext(Dispatchers.IO) { appDb.bookDao.getBook(book.bookUrl) }
                    if (entity != null) {
                        context.startActivityForBook(entity)
                    } else {
                        viewModel.onBookClick(book)
                    }
                }
            },
            onEnterShelf = { context.startActivity<BookshelfActivity>() },
            onOpenReadRecord = { context.startActivity<ReadRecordActivity>() },
            onOpenQuickSource = onOpenQuickSource,
        )
    }

    // 模块管理弹窗
    HomepageModuleManageSheet(
        show = showManageSheet,
        onDismiss = { showManageSheet = false },
        state = uiState.manageState,
        actions = manageActions,
    )

    // 书籍底部弹窗
    val isRssArticle = remember(selectedBook) {
        selectedBook?.let { book ->
            appDb.rssSourceDao.has(book.origin)
        } ?: false
    }
    BookBottomSheet(
        show = showBookSheet,
        book = selectedBook,
        shelfState = selectedBookShelfState,
        onDismiss = { showBookSheet = false },
        onAddToShelf = { book -> viewModel.onAddToShelf(book) },
        onShowInfo = { book ->
            viewModel.onBookClick(book)
        },
        isRssArticle = isRssArticle,
        onAddToFavorites = if (isRssArticle) {
            { book ->
                kotlinx.coroutines.MainScope().launch {
                    withContext(kotlinx.coroutines.Dispatchers.IO) {
                        appDb.rssStarDao.insert(
                            RssStar(
                                origin = book.origin,
                                title = book.name,
                                link = book.bookUrl,
                                description = book.intro,
                                image = book.coverUrl,
                                pubDate = book.latestChapterTitle,
                            ),
                        )
                    }
                    Toast.makeText(context, R.string.added_to_favorites, Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            null
        },
        onViewContent = if (isRssArticle) {
            { book ->
                ReadRssActivity.start(
                    context,
                    false,
                    book.origin,
                    book.name,
                    book.bookUrl,
                )
            }
        } else {
            null
        },
    )
}

/**
 * 首页组件化主内容
 *
 * 顶栏：我的图标 + 搜索框（点击进入独立搜索页）+ 三点菜单（导入/源管理/推荐设置/编辑首页组件/日志）。
 * 组件区按 HomepageWidgetStore 配置的顺序渲染：书架、快捷入口（选中的源卡片）、推荐（热门榜单）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomepageHomeContent(
    viewModel: HomepageViewModel,
    hotViewModel: SearchHotViewModel,
    uiState: HomepageUiState,
    bottomPaddingPx: Int,
    onOpenSearch: () -> Unit,
    onShowManageSheet: () -> Unit,
    onBookClick: (SearchBook) -> Unit,
    onShelfBookClick: (SearchBook) -> Unit,
    onEnterShelf: () -> Unit,
    onOpenReadRecord: () -> Unit,
    onOpenQuickSource: (type: String, key: String) -> Unit,
) {
    val context = LocalContext.current
    var widgetConfigs by remember {
        mutableStateOf(HomepageWidgetStore.load(context))
    }
    var showEditDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showHotSettingsDialog by remember { mutableStateOf(false) }
    var showLogDialog by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .background(MaterialTheme.colorScheme.background),
    ) {
        // ---- 顶栏：我的 + 搜索框 + 三点菜单 ----
        val topBarColors = pageTopBarColors()
        Box(
            modifier = Modifier.pageTopBarBackground(topBarColors),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().height(48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 我的入口
                IconButton(onClick = { (context as? MainActivity)?.switchToMyTab() }) {
                    Icon(
                        imageVector = Icons.Default.AccountCircle,
                        contentDescription = "我的",
                        tint = topBarColors.contentColor,
                    )
                }
                // 伪搜索框：点击进入独立搜索页
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(topBarColors.contentColor.copy(alpha = 0.12f))
                        .clickable { onOpenSearch() }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = topBarColors.contentColor.copy(alpha = 0.7f),
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.search),
                        style = MaterialTheme.typography.bodyMedium,
                        color = topBarColors.contentColor.copy(alpha = 0.7f),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                Box {
                    IconButton(onClick = { showMoreMenu = true }) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "更多",
                            tint = topBarColors.contentColor,
                        )
                    }
                    DropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("导入") },
                            onClick = {
                                showMoreMenu = false
                                showImportDialog = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("源管理") },
                            onClick = {
                                showMoreMenu = false
                                context.startActivity<SourceManageActivity>()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("推荐设置") },
                            onClick = {
                                showMoreMenu = false
                                showHotSettingsDialog = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("编辑首页组件") },
                            onClick = {
                                showMoreMenu = false
                                showEditDialog = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("日志") },
                            onClick = {
                                showMoreMenu = false
                                showLogDialog = true
                            },
                        )
                    }
                }
            }
        }

        // ---- 组件区：按配置顺序渲染 ----
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = with(LocalDensity.current) { bottomPaddingPx.toDp() }),
        ) {
            widgetConfigs.forEach { (widget, visible) ->
                if (!visible) return@forEach
                val style = HomepageWidgetStore.parseStyle(
                    HomepageWidgetStore.template(context, widget.id),
                )
                when (widget.id) {
                    "shelf" -> HistoryAndShelfCard(
                        recentBooks = uiState.shelfBooks,
                        title = style.title ?: "我的书架",
                        onBookClick = onShelfBookClick,
                        onShelfClick = onEnterShelf,
                        onHistoryClick = onOpenReadRecord,
                        modifier = Modifier.padding(top = 8.dp),
                    )

                    "quick" -> HomepageQuickEntries(
                        onOpenQuickSource = onOpenQuickSource,
                        columns = (style.columns ?: 5).coerceIn(1, 5),
                        title = style.title,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )

                    "recommend" -> HomepageHotRecommendSection(
                        hotViewModel = hotViewModel,
                        onBookClick = onBookClick,
                        onSettings = { showHotSettingsDialog = true },
                        title = style.title ?: "推荐",
                        columns = (style.columns ?: 2).coerceIn(1, 4),
                    )
                }
            }
        }
    }

    if (showEditDialog) {
        HomepageWidgetEditDialog(
            configs = widgetConfigs,
            onDismiss = { showEditDialog = false },
            onConfirm = { updated ->
                widgetConfigs = updated
                HomepageWidgetStore.save(context, updated)
                showEditDialog = false
            },
        )
    }
    if (showImportDialog) {
        HomepageImportDialog(onDismiss = { showImportDialog = false })
    }
    if (showHotSettingsDialog) {
        HotSourcesDialog(hotViewModel) { showHotSettingsDialog = false }
    }
    if (showLogDialog) {
        (context as? AppCompatActivity)?.showDialogFragment<AppLogDialog>()
    }
}

/**
 * 推荐组件：与搜索页一致的热门榜单
 *
 * 榜单地址 Pills + 三列封面网格，点击书籍进入详情。
 */
@Composable
private fun HomepageHotRecommendSection(
    hotViewModel: SearchHotViewModel,
    onBookClick: (SearchBook) -> Unit,
    onSettings: () -> Unit,
    title: String,
    columns: Int,
) {
    val hotLoading = hotViewModel.loading
    if (hotViewModel.selections.isEmpty()) return
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier.clickable(onClick = onSettings).padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("设置", style = MaterialTheme.typography.bodyMedium, color = pageSecondaryTextColor())
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "推荐设置",
                    tint = pageSecondaryTextColor(),
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        ) {
            Row(
                Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                hotViewModel.selections.forEach { selection ->
                    val sourceName = hotViewModel.selectionSourceName(selection)
                    val pillTitle = if (hotViewModel.isExtraSelection(selection) ||
                        hotViewModel.selections.count { it.title == selection.title } > 1
                    ) {
                        "$sourceName · ${selection.title}"
                    } else {
                        selection.title
                    }
                    SearchPill(hotViewModel.activeSelection == selection, pillTitle) {
                        hotViewModel.selectAddress(selection)
                    }
                }
            }
        }
        val activeExtra = hotViewModel.activeSelection?.let {
            hotViewModel.isExtraSelection(it)
        } == true
        val extraList = if (activeExtra) hotViewModel.extraCards else emptyList()
        val bookList = if (activeExtra) emptyList() else hotViewModel.cards
        if (hotLoading && extraList.isEmpty() && bookList.isEmpty()) {
            Text(
                "加载热门榜单…",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        } else if (activeExtra) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(extraList.size) { index ->
                    Box(Modifier.width(120.dp)) {
                        HotExtraCardView(extraList[index], index + 1, onClick = {})
                    }
                }
            }
        } else {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                bookList.chunked(columns).forEachIndexed { rowIndex, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEachIndexed { colIndex, card ->
                            val rank = rowIndex * columns + colIndex + 1
                            Box(Modifier.weight(1f)) {
                                HomepageHotRankCard(card, rank, onClick = { onBookClick(card.book) })
                            }
                        }
                        repeat(columns - row.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomepageHotRankCard(card: HotCard, rank: Int, onClick: () -> Unit) {
    val book = card.book
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.width(78.dp)) {
            HomepageBookCover(
                name = book.name,
                author = book.author,
                coverUrl = book.coverUrl,
                identity = book.bookUrl,
                modifier = Modifier.fillMaxWidth().aspectRatio(0.75f),
            )
            Surface(
                color = when (rank) {
                    1 -> Color(0xFFE53935)
                    2 -> Color(0xFFFB8C00)
                    3 -> Color(0xFFFBC02D)
                    else -> Color(0xFF9E9E9E)
                },
                contentColor = Color.White,
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.align(Alignment.TopStart).padding(4.dp),
            ) {
                Text(
                    "$rank",
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
            Icon(
                Icons.Default.Search,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(16.dp),
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                book.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(
                book.kind?.takeIf { it.isNotBlank() },
                card.categoryName.takeIf { it.isNotBlank() },
            ).distinct().joinToString("·")
            if (meta.isNotBlank()) {
                Text(
                    meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = pageSecondaryTextColor(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                book.author.ifBlank { "佚名" },
                style = MaterialTheme.typography.bodySmall,
                color = pageSecondaryTextColor(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 快捷入口组件：用户从书源/订阅源/py源中勾选的源，以卡片显示，点击直接打开该源
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomepageQuickEntries(
    onOpenQuickSource: (type: String, key: String) -> Unit,
    columns: Int,
    title: String?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var quickSources by remember {
        mutableStateOf(HomepageQuickSourceStore.load(context))
    }
    var showSelectDialog by remember { mutableStateOf(false) }
    val perRow = columns.coerceIn(1, 5)

    Column(modifier.fillMaxWidth()) {
        if (quickSources.isEmpty()) {
            Text(
                text = "还没有选择源，点击添加",
                style = MaterialTheme.typography.bodySmall,
                color = pageSecondaryTextColor(),
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .clickable { showSelectDialog = true },
            )
        } else {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                quickSources.chunked(perRow).forEach { row ->
                    Row(Modifier.fillMaxWidth()) {
                        row.forEach { source ->
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .combinedClickable(
                                        onClick = { onOpenQuickSource(source.type, source.key) },
                                        onLongClick = { showSelectDialog = true },
                                    )
                                    .padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(pageAccentColor().copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = when (source.type) {
                                            "rss" -> Icons.Default.RssFeed
                                            "py" -> Icons.Default.SwapHoriz
                                            else -> Icons.Default.ViewModule
                                        },
                                        contentDescription = source.name,
                                        tint = pageAccentColor(),
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                                Text(
                                    text = source.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        repeat(perRow - row.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    if (showSelectDialog) {
        HomepageQuickSourceSelectDialog(
            onDismiss = { showSelectDialog = false },
            onConfirm = { selected ->
                quickSources = selected
                HomepageQuickSourceStore.save(context, selected)
                showSelectDialog = false
            },
        )
    }
}

/**
 * 快捷入口源选择弹窗：书源/订阅源/py源 三个类型标签 + 勾选列表
 */
@Composable
private fun HomepageQuickSourceSelectDialog(
    onDismiss: () -> Unit,
    onConfirm: (List<HomepageQuickSourceStore.QuickSource>) -> Unit,
) {
    val discoverViewModel: DiscoverViewModel = viewModel()
    val pyViewModel: PyHomepageViewModel = viewModel()
    val discoverSources by discoverViewModel.sources.collectAsStateWithLifecycle()
    val pySources by pyViewModel.sources.collectAsStateWithLifecycle()

    val bookItems = remember(discoverSources) {
        discoverSources.filter { it.type == DiscoverSourceType.BOOK }
            .map { HomepageQuickSourceStore.QuickSource("book", it.key, it.name) }
    }
    val rssItems = remember(discoverSources) {
        discoverSources.filter { it.type == DiscoverSourceType.RSS }
            .map { HomepageQuickSourceStore.QuickSource("rss", it.key, it.name) }
    }
    val pyItems = remember(pySources) {
        pySources.map { HomepageQuickSourceStore.QuickSource("py", it.id, it.name) }
    }

    val tabs = listOf("书源" to bookItems, "订阅源" to rssItems, "py源" to pyItems)
    var selectedTab by rememberSaveable { mutableStateOf(0) }
    val selected = remember {
        mutableStateMapOf<String, HomepageQuickSourceStore.QuickSource>()
    }
    LaunchedEffect(Unit) {
        HomepageQuickSourceStore.load().forEach { selected[it.key] = it }
    }
    var query by remember { mutableStateOf("") }
    val currentItems = tabs[selectedTab].second.filter { it.name.contains(query, ignoreCase = true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择快捷入口源") },
        text = {
            Column {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    tabs.forEachIndexed { index, (label, _) ->
                        FilterChip(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            label = { Text(label) },
                        )
                    }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    singleLine = true,
                    label = { Text("搜索源") },
                )
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(320.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(currentItems, key = { it.type + it.key }) { source ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (source.key in selected.keys) {
                                        selected.remove(source.key)
                                    } else {
                                        selected[source.key] = source
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = source.key in selected.keys,
                                onCheckedChange = { checked ->
                                    if (checked) selected[source.key] = source
                                    else selected.remove(source.key)
                                },
                            )
                            Text(
                                text = source.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
                Text(
                    text = "已选 ${selected.size} 个",
                    style = MaterialTheme.typography.labelSmall,
                    color = pageSecondaryTextColor(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selected.values.toList()) }) { Text("确定") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

/**
 * 组件编辑弹窗：勾选显隐 + 长按拖动调整顺序 + 每个组件可编辑 HTML 样式模板
 */
@Composable
private fun HomepageWidgetEditDialog(
    configs: List<Pair<HomepageWidget, Boolean>>,
    onDismiss: () -> Unit,
    onConfirm: (List<Pair<HomepageWidget, Boolean>>) -> Unit,
) {
    val context = LocalContext.current
    val items = remember(configs) {
        mutableStateOf(configs.map { (widget, visible) -> widget to visible })
    }
    var editingTemplateFor by remember { mutableStateOf<HomepageWidget?>(null) }

    // 拖动排序状态
    val rowHeightPx = with(LocalDensity.current) { 52.dp.toPx() }
    var draggingIndex by remember { mutableStateOf<Int?>(null) }
    var dragAccumulated by remember { mutableStateOf(0f) }

    fun moveItem(from: Int, to: Int) {
        if (from == to) return
        items.value = items.value.toMutableList().apply {
            val item = removeAt(from)
            add(to, item)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑首页组件") },
        text = {
            Column {
                Text(
                    text = "勾选显示组件，长按拖动调整顺序",
                    style = MaterialTheme.typography.labelSmall,
                    color = pageSecondaryTextColor(),
                )
                Spacer(Modifier.height(8.dp))
                items.value.forEachIndexed { index, (widget, visible) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .background(
                                if (draggingIndex == index) {
                                    MaterialTheme.colorScheme.surfaceVariant
                                } else {
                                    Color.Transparent
                                },
                            )
                            .pointerInput(widget.id) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        draggingIndex = index
                                        dragAccumulated = 0f
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        if (draggingIndex == index) {
                                            dragAccumulated += dragAmount.y
                                            while (dragAccumulated >= rowHeightPx &&
                                                items.value.getOrNull(index + 1) != null
                                            ) {
                                                moveItem(index, index + 1)
                                                dragAccumulated -= rowHeightPx
                                            }
                                            while (dragAccumulated <= -rowHeightPx && index > 0) {
                                                moveItem(index, index - 1)
                                                dragAccumulated += rowHeightPx
                                            }
                                        }
                                    },
                                    onDragEnd = {
                                        draggingIndex = null
                                        dragAccumulated = 0f
                                    },
                                    onDragCancel = {
                                        draggingIndex = null
                                        dragAccumulated = 0f
                                    },
                                )
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = visible,
                            onCheckedChange = { checked ->
                                items.value = items.value.toMutableList().apply {
                                    set(index, widget to checked)
                                }
                            },
                        )
                        Text(
                            text = widget.title,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        IconButton(onClick = { editingTemplateFor = widget }) {
                            Icon(Icons.Default.Edit, contentDescription = "编辑样式")
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(items.value) }) { Text("确定") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )

    editingTemplateFor?.let { widget ->
        HomepageWidgetTemplateDialog(
            widget = widget,
            initialHtml = HomepageWidgetStore.template(context, widget.id),
            onDismiss = { editingTemplateFor = null },
        )
    }
}

/**
 * 组件 HTML 样式模板编辑弹窗
 *
 * 仅支持以下样式属性（写在根节点上，书籍数据仍由系统填充）：
 * - data-title="自定义标题"：组件标题
 * - data-columns="3"：网格列数（快捷入口/推荐生效）
 */
@Composable
private fun HomepageWidgetTemplateDialog(
    widget: HomepageWidget,
    initialHtml: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var html by remember { mutableStateOf(initialHtml) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑「${widget.title}」样式模板") },
        text = {
            Column {
                Text(
                    text = "支持属性：data-title（标题）、data-columns（列数）",
                    style = MaterialTheme.typography.labelSmall,
                    color = pageSecondaryTextColor(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = html,
                    onValueChange = { html = it },
                    modifier = Modifier.fillMaxWidth().height(200.dp),
                    label = { Text("HTML 模板") },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                HomepageWidgetStore.saveTemplate(context, widget.id, html)
                onDismiss()
            }) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

/**
 * 首页导入弹窗：支持导入书源、订阅源、TVbox 接口、JS/JSON 脚本直链
 */
@Composable
private fun HomepageImportDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? AppCompatActivity
    val importTypes = listOf("书源" to 0, "订阅源" to 1, "TVbox 接口" to 2)
    var selectedType by rememberSaveable { mutableStateOf(0) }
    var url by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun import() {
        if (loading) return
        val target = url.trim()
        if (target.isBlank()) {
            message = "请填写链接"
            return
        }
        when (selectedType) {
            0 -> {
                activity?.showDialogFragment(ImportBookSourceDialog(target))
                onDismiss()
            }

            1 -> {
                activity?.showDialogFragment(ImportRssSourceDialog(target))
                onDismiss()
            }

            2 -> {
                scope.launch {
                    loading = true
                    message = null
                    try {
                        val content = withContext(Dispatchers.IO) {
                            fetchText(target)
                        }
                        val sites = io.legado.app.data.video.FongMiConfigParser.parse(content)
                        if (sites.isEmpty()) error("TVbox 接口内容为空或格式错误")
                        val sourceId = "tvbox_${target.hashCode().toUInt().toString(16)}"
                        val rootName = runCatching {
                            org.json.JSONObject(content).optString("name", "TVBox订阅")
                        }.getOrDefault("TVBox订阅")
                        val saved = HomeSourceStore.saveVideoSourceFromContent(
                            sourceId, rootName, "json", content,
                        )
                        message = if (saved) "导入成功：$rootName（${sites.size} 个站点）" else "保存失败"
                    } catch (e: Exception) {
                        message = e.message ?: "导入失败"
                    } finally {
                        loading = false
                    }
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!loading) onDismiss() },
        title = { Text("导入") },
        text = {
            Column {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    importTypes.forEach { (label, index) ->
                        FilterChip(
                            selected = selectedType == index,
                            onClick = { selectedType = index },
                            label = { Text(label) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(if (selectedType <= 1) "链接（可留空从文件选择）" else "直链地址") },
                )
                if (loading) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text("  导入中…", style = MaterialTheme.typography.bodySmall)
                    }
                }
                message?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { import() }, enabled = !loading) { Text("导入") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !loading) { Text("关闭") }
        },
    )
}

private suspend fun fetchText(url: String): String = withContext(Dispatchers.IO) {
    okHttpClient.newCall(
        Request.Builder().url(url).build(),
    ).execute().use { resp ->
        require(resp.isSuccessful) { "HTTP ${resp.code}" }
        resp.body?.string().orEmpty()
    }
}






